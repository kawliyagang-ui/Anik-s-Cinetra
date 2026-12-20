"""
Cinetra AI Proxy — FastAPI APIRouter for PythonAnywhere panel.

Integration into /home/Cinetra/multi-drive-panel/app.py (add these 3 lines):
  1. import ai_proxy
  2. app.include_router(ai_proxy.router)
  3. Add r"^/ai-proxy(/.*)?$" to the alternatives in _PUBLIC_RE

Dependencies: fastapi, requests, cryptography, stdlib only (no PyJWT required).
Required env (from panel .env): GEMINI_API_KEY
Optional env: AI_DAILY_LIMIT (default 30)

Contract matches cloudflare/worker.js, functions/src/aiProxy.ts, and AiProxyClient.kt:
- POST /ai-proxy
- GET  /ai-proxy/health -> {"ok": true, "service": "cinetra-ai-proxy"}
- OPTIONS /ai-proxy, /ai-proxy/health
- Daily quota increments BEFORE calling Gemini (exact match with worker.js / aiProxy.ts).
- Strict fail-closed auth: missing/invalid Firebase ID token -> 401 unauthenticated;
  cert fetch failure -> 503 ai_unavailable.
- Never logs prompts, API keys, tokens, URLs, or user identifiers.
"""

from __future__ import annotations

import base64
import hashlib
import json
import logging
import os
import re
import sqlite3
import threading
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import requests
from cryptography import x509
from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.asymmetric import padding, rsa
from fastapi import APIRouter, Request, Response
from fastapi.responses import JSONResponse

try:
    from zoneinfo import ZoneInfo

    _DHAKA_TZ = ZoneInfo("Asia/Dhaka")
except Exception:
    # Asia/Dhaka has no DST (UTC+6 permanently)
    _DHAKA_TZ = timezone(timedelta(hours=6))

logger = logging.getLogger("cinetra_ai_proxy")

GEMINI_MODEL = "gemini-2.5-flash-lite"
GEMINI_ENDPOINT = (
    f"https://generativelanguage.googleapis.com/v1beta/models/{GEMINI_MODEL}:generateContent"
)
FIREBASE_PROJECT_ID = "gen-lang-client-0534089753"
FIREBASE_ISSUER = f"https://securetoken.google.com/{FIREBASE_PROJECT_ID}"
FIREBASE_CERTS_URL = (
    "https://www.googleapis.com/robot/v1/metadata/x509/"
    "securetoken@system.gserviceaccount.com"
)

DEFAULT_DAILY_LIMIT = 30
MAX_PAYLOAD_BYTES = 32_768
REQUEST_TIMEOUT_SECONDS = 18.0
CERT_FETCH_TIMEOUT_SECONDS = 10.0
DEFAULT_CERT_TTL_SECONDS = 3600

ALLOWED_ACTIONS = frozenset(
    {
        "search_intent",
        "recommendations",
        "chat",
        "bangla_summary",
        "channel_finder",
    }
)

_URL_PATTERN = re.compile(r"\bhttps?://\S+", re.IGNORECASE)
_MEDIA_SCHEME_PATTERN = re.compile(r"\b(?:m3u8|mpd|rtmp|rtsp)://\S+", re.IGNORECASE)
_WHITESPACE_CTRL_PATTERN = re.compile(r"[\r\n\t]+")
_SENSITIVE_KEY_PATTERN = re.compile(
    r"stream\s*url|admin\s*link|token|secret|password|\bpin\b|api[_\s-]?key|authorization",
    re.IGNORECASE,
)
_MAX_AGE_PATTERN = re.compile(r"max-age=(\d+)", re.IGNORECASE)
_CLIENT_ID_PATTERN = re.compile(r"^[a-zA-Z0-9._:-]{8,128}$")

_CORS_HEADERS = {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization, Accept",
    "Access-Control-Max-Age": "86400",
}

_RESPONSE_HEADERS = {
    "Cache-Control": "no-store",
    **_CORS_HEADERS,
}

# Thread-safe cert cache
_cert_lock = threading.Lock()
_cert_cache: Dict[str, Any] = {
    "certs": {},  # kid -> rsa.RSAPublicKey
    "expires_at": 0.0,
}

# Thread-safe SQLite quota store alongside this module
_DB_PATH = Path(__file__).resolve().parent / "ai_usage.db"
_db_lock = threading.Lock()
_db_initialized = False

router = APIRouter()


def _json_response(payload: Dict[str, Any], status_code: int = 200) -> JSONResponse:
    return JSONResponse(
        content=payload,
        status_code=status_code,
        headers=_RESPONSE_HEADERS,
    )


def _strip_urls_and_secrets(value: Any, max_len: int) -> str:
    if not isinstance(value, str):
        return ""
    cleaned = _URL_PATTERN.sub("", value)
    cleaned = _MEDIA_SCHEME_PATTERN.sub("", cleaned)
    cleaned = _WHITESPACE_CTRL_PATTERN.sub(" ", cleaned).strip()
    return cleaned[:max_len]


def _sanitize_channel_list(raw: Any, max_items: int = 120) -> List[Dict[str, str]]:
    if not isinstance(raw, list):
        return []
    out: List[Dict[str, str]] = []
    for item in raw:
        if len(out) >= max_items:
            break
        if not isinstance(item, dict):
            continue
        name = _strip_urls_and_secrets(item.get("name"), 80)
        group_raw = item.get("group")
        if group_raw is None:
            group_raw = item.get("groupTitle")
        group = _strip_urls_and_secrets(group_raw, 60) or "General"
        if not name or _SENSITIVE_KEY_PATTERN.search(name):
            continue
        out.append({"name": name, "group": group})
    return out


def _sanitize_catalog_list(raw: Any, max_items: int = 60) -> List[Dict[str, Any]]:
    if not isinstance(raw, list):
        return []
    out: List[Dict[str, Any]] = []
    for item in raw:
        if len(out) >= max_items:
            break
        if not isinstance(item, dict):
            continue
        raw_id = item.get("id")
        if isinstance(raw_id, (int, float)) and not isinstance(raw_id, bool) and raw_id > 0:
            item_id = int(raw_id)
        else:
            item_id = 0
        media_type = "tv" if item.get("mediaType") == "tv" else "movie"
        title = _strip_urls_and_secrets(item.get("title"), 100)
        genres = _strip_urls_and_secrets(item.get("genres"), 120)
        year = _strip_urls_and_secrets(item.get("year"), 10)
        if not title or _SENSITIVE_KEY_PATTERN.search(title):
            continue
        out.append(
            {
                "id": item_id,
                "mediaType": media_type,
                "title": title,
                "genres": genres,
                "year": year,
            }
        )
    return out


def _scrub_urls_deep(value: Any) -> Any:
    if isinstance(value, str):
        cleaned = _URL_PATTERN.sub("", value)
        cleaned = _MEDIA_SCHEME_PATTERN.sub("", cleaned)
        return cleaned.strip()
    if isinstance(value, list):
        return [_scrub_urls_deep(item) for item in value]
    if isinstance(value, dict):
        out: Dict[str, Any] = {}
        for k, v in value.items():
            if not isinstance(k, str) or _SENSITIVE_KEY_PATTERN.search(k):
                continue
            out[k] = _scrub_urls_deep(v)
        return out
    return value


def _extract_json_object(raw_text: str) -> Dict[str, Any]:
    cleaned = raw_text.strip()
    cleaned = re.sub(r"^```json\s*", "", cleaned, flags=re.IGNORECASE)
    cleaned = re.sub(r"^```\s*", "", cleaned)
    cleaned = re.sub(r"\s*```$", "", cleaned).strip()
    start = cleaned.find("{")
    end = cleaned.rfind("}")
    if start >= 0 and end > start:
        try:
            parsed = json.loads(cleaned[start : end + 1])
            if isinstance(parsed, dict):
                return _scrub_urls_deep(parsed)
        except Exception:
            pass
    return {"reply": _strip_urls_and_secrets(cleaned, 700)}


def _get_dhaka_date_key() -> str:
    return datetime.now(_DHAKA_TZ).strftime("%Y-%m-%d")


def _resolve_daily_limit() -> int:
    raw = os.environ.get("AI_DAILY_LIMIT", "").strip()
    if not raw:
        return DEFAULT_DAILY_LIMIT
    try:
        parsed = int(raw)
        if 1 <= parsed <= 200:
            return parsed
    except ValueError:
        pass
    return DEFAULT_DAILY_LIMIT


def _b64url_decode(segment: str) -> bytes:
    padded = segment + "=" * ((4 - len(segment) % 4) % 4)
    return base64.urlsafe_b64decode(padded.encode("ascii"))


class _CertFetchError(Exception):
    """Raised when Google's Firebase public x509 certificates cannot be fetched."""


def _fetch_firebase_public_keys(force_refresh: bool = False) -> Dict[str, rsa.RSAPublicKey]:
    now = time.time()
    with _cert_lock:
        cached_certs = _cert_cache.get("certs") or {}
        if not force_refresh and cached_certs and now < float(_cert_cache.get("expires_at", 0.0)):
            return dict(cached_certs)

    try:
        resp = requests.get(FIREBASE_CERTS_URL, timeout=CERT_FETCH_TIMEOUT_SECONDS)
    except Exception as exc:
        logger.warning("[cinetra-ai-proxy] firebase cert fetch failed (%s)", type(exc).__name__)
        raise _CertFetchError("cert_fetch_failed") from exc

    if resp.status_code != 200:
        logger.warning("[cinetra-ai-proxy] firebase cert fetch status=%d", resp.status_code)
        raise _CertFetchError("cert_fetch_status")

    try:
        raw_certs = resp.json()
        if not isinstance(raw_certs, dict) or not raw_certs:
            raise ValueError("empty certs")
        parsed_keys: Dict[str, rsa.RSAPublicKey] = {}
        for kid, pem in raw_certs.items():
            if not isinstance(kid, str) or not isinstance(pem, str):
                continue
            cert = x509.load_pem_x509_certificate(pem.encode("utf-8"))
            pub_key = cert.public_key()
            if isinstance(pub_key, rsa.RSAPublicKey):
                parsed_keys[kid] = pub_key
        if not parsed_keys:
            raise ValueError("no valid rsa certs")
    except Exception as exc:
        logger.warning("[cinetra-ai-proxy] firebase cert parse failed (%s)", type(exc).__name__)
        raise _CertFetchError("cert_parse_failed") from exc

    cache_control = resp.headers.get("Cache-Control", "")
    match = _MAX_AGE_PATTERN.search(cache_control)
    if match:
        ttl = max(60, min(int(match.group(1)), 21_600))
    else:
        ttl = DEFAULT_CERT_TTL_SECONDS

    with _cert_lock:
        _cert_cache["certs"] = parsed_keys
        _cert_cache["expires_at"] = time.time() + ttl

    return dict(parsed_keys)


def _verify_firebase_bearer_token(auth_header: str) -> str:
    """
    Verify Firebase ID token (RS256) strictly using cryptography (no PyJWT).
    Raises ValueError on any auth failure (-> 401), _CertFetchError on cert outage (-> 503).
    """
    if not auth_header or not auth_header.startswith("Bearer "):
        raise ValueError("missing_bearer")
    token = auth_header[7:].strip()
    if not (20 < len(token) < 4096):
        raise ValueError("invalid_token_length")

    parts = token.split(".")
    if len(parts) != 3:
        raise ValueError("invalid_jwt_format")
    header_b64, payload_b64, sig_b64 = parts

    try:
        header = json.loads(_b64url_decode(header_b64).decode("utf-8"))
        payload = json.loads(_b64url_decode(payload_b64).decode("utf-8"))
        signature = _b64url_decode(sig_b64)
    except Exception as exc:
        raise ValueError("invalid_jwt_encoding") from exc

    if not isinstance(header, dict) or not isinstance(payload, dict):
        raise ValueError("invalid_jwt_claims")

    if header.get("alg") != "RS256":
        raise ValueError("unsupported_alg")
    kid = header.get("kid")
    if not isinstance(kid, str) or not kid:
        raise ValueError("missing_kid")

    now_sec = int(time.time())
    exp = payload.get("exp")
    iat = payload.get("iat")
    aud = payload.get("aud")
    iss = payload.get("iss")
    sub = payload.get("sub")

    if aud != FIREBASE_PROJECT_ID or iss != FIREBASE_ISSUER:
        raise ValueError("invalid_aud_or_iss")
    if not isinstance(exp, (int, float)) or isinstance(exp, bool) or exp <= now_sec:
        raise ValueError("token_expired")
    if not isinstance(iat, (int, float)) or isinstance(iat, bool) or iat > now_sec + 300:
        raise ValueError("invalid_iat")
    if not isinstance(sub, str) or not sub or len(sub) > 128:
        raise ValueError("missing_sub")

    certs = _fetch_firebase_public_keys(force_refresh=False)
    pub_key = certs.get(kid)
    if pub_key is None:
        # Handle key rotation once
        certs = _fetch_firebase_public_keys(force_refresh=True)
        pub_key = certs.get(kid)
    if pub_key is None:
        raise ValueError("unknown_kid")

    signing_input = f"{header_b64}.{payload_b64}".encode("ascii")
    try:
        pub_key.verify(
            signature,
            signing_input,
            padding.PKCS1v15(),
            hashes.SHA256(),
        )
    except InvalidSignature as exc:
        raise ValueError("invalid_signature") from exc

    return sub


def _init_db() -> None:
    global _db_initialized
    if _db_initialized:
        return
    with sqlite3.connect(str(_DB_PATH), timeout=10.0) as conn:
        conn.execute("PRAGMA journal_mode=WAL;")
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS usage (
                user_hash TEXT NOT NULL,
                day TEXT NOT NULL,
                count INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (user_hash, day)
            )
            """
        )
        conn.commit()
    _db_initialized = True


def _consume_daily_quota(user_id: str, dhaka_day: str, limit: int) -> Tuple[bool, int, int]:
    """
    Atomically check and increment per-user daily count in SQLite (mirrors worker.js:
    increments before upstream Gemini call).
    Returns (allowed, used, remaining).
    """
    user_hash = hashlib.sha256(user_id.encode("utf-8")).hexdigest()
    with _db_lock:
        _init_db()
        conn = sqlite3.connect(str(_DB_PATH), timeout=10.0, isolation_level=None)
        try:
            conn.execute("PRAGMA journal_mode=WAL;")
            conn.execute("BEGIN IMMEDIATE;")
            row = conn.execute(
                "SELECT count FROM usage WHERE user_hash = ? AND day = ?",
                (user_hash, dhaka_day),
            ).fetchone()
            current = int(row[0]) if row else 0
            if current >= limit:
                conn.execute("COMMIT;")
                return False, current, 0
            next_count = current + 1
            if row:
                conn.execute(
                    "UPDATE usage SET count = ? WHERE user_hash = ? AND day = ?",
                    (next_count, user_hash, dhaka_day),
                )
            else:
                conn.execute(
                    "INSERT INTO usage (user_hash, day, count) VALUES (?, ?, ?)",
                    (user_hash, dhaka_day, next_count),
                )
            conn.execute("COMMIT;")
            return True, next_count, max(0, limit - next_count)
        except Exception:
            try:
                conn.execute("ROLLBACK;")
            except Exception:
                pass
            raise
        finally:
            conn.close()


def _flatten_titles_hint(value: Any, max_len: int) -> str:
    if isinstance(value, str):
        return _strip_urls_and_secrets(value, max_len)
    if isinstance(value, list):
        parts: List[str] = []
        for item in value:
            if isinstance(item, str):
                cleaned = _strip_urls_and_secrets(item, 80)
                if cleaned:
                    parts.append(cleaned)
            elif isinstance(item, dict):
                title = _strip_urls_and_secrets(item.get("title"), 80)
                if title:
                    parts.append(title)
            if len(parts) >= 20:
                break
        return ", ".join(parts)[:max_len]
    return ""


def _build_prompt(action: str, body: Dict[str, Any]) -> Tuple[str, str]:
    if action == "search_intent":
        query = _strip_urls_and_secrets(body.get("query"), 240)
        return (
            "You parse Bangla, Banglish, or English movie/TV search requests into strict JSON. "
            "Never include URLs, links, or stream sources. "
            'Return ONLY JSON: {"keywords":"string","mediaType":"all|movie|tv",'
            '"genres":["string"],"language":"string","yearHint":"string","explanation":"short plain line"}.',
            f"User query: {query}",
        )

    if action == "recommendations":
        preferred_genres = _strip_urls_and_secrets(body.get("preferredGenres"), 200)
        history_titles = _flatten_titles_hint(body.get("historyTitles"), 300)
        if not history_titles:
            fav_hint = _flatten_titles_hint(body.get("favourites"), 150)
            watch_hint = _flatten_titles_hint(body.get("watchHistory"), 150)
            history_titles = ", ".join(p for p in (fav_hint, watch_hint) if p)[:300]
        candidates = _sanitize_catalog_list(body.get("candidates") or body.get("catalog"), 50)
        return (
            "You recommend real movies/TV shows ONLY from the provided candidates list. "
            "Never invent titles or URLs. "
            'Return ONLY JSON: {"items":[{"id":123,"mediaType":"movie|tv",'
            '"title":"exact title from candidates","reason":"short 1-line reason"}]}. Max 8 items.',
            json.dumps(
                {
                    "preferredGenres": preferred_genres,
                    "historyTitles": history_titles,
                    "candidates": candidates,
                },
                ensure_ascii=False,
            ),
        )

    if action == "bangla_summary":
        title = _strip_urls_and_secrets(body.get("title"), 120)
        media_type = "TV Series" if body.get("mediaType") == "tv" else "Movie"
        year = _strip_urls_and_secrets(body.get("year"), 10)
        genres = _strip_urls_and_secrets(body.get("genres"), 120)
        overview = _strip_urls_and_secrets(body.get("overview"), 1400)
        return (
            "Write a concise, natural, spoiler-free summary in Bangla (বাংলা) based strictly "
            "on the provided metadata and overview. Keep it 2-4 sentences. Never invent plot details "
            'or include URLs. Return ONLY JSON: {"summaryBn":"Bangla summary text"}.',
            json.dumps(
                {
                    "title": title,
                    "mediaType": media_type,
                    "year": year,
                    "genres": genres,
                    "overview": overview,
                },
                ensure_ascii=False,
            ),
        )

    if action == "channel_finder":
        query = _strip_urls_and_secrets(body.get("query"), 240)
        channels = _sanitize_channel_list(body.get("channels"), 140)
        return (
            "You help users find matching published Live Sports channels in Bangla, Banglish, or English. "
            "Use ONLY channel names from the provided channels list. Never invent channels, fixtures, scores, "
            'or URLs. Return ONLY JSON: {"reply":"short plain message",'
            '"matchedChannels":[{"name":"exact channel name","group":"group","confidence":"high|medium"}],'
            '"note":"plain note if none confident"}.',
            json.dumps({"query": query, "channels": channels}, ensure_ascii=False),
        )

    # chat
    message = _strip_urls_and_secrets(body.get("message"), 500)
    raw_history = body.get("history")
    history: List[Dict[str, str]] = []
    if isinstance(raw_history, list):
        for entry in raw_history[-6:]:
            if not isinstance(entry, dict):
                continue
            role = "assistant" if entry.get("role") == "assistant" else "user"
            text = _strip_urls_and_secrets(entry.get("text"), 280)
            if text:
                history.append({"role": role, "text": text})
    catalog = _sanitize_catalog_list(body.get("catalog"), 40)
    channels = _sanitize_channel_list(body.get("channels"), 80)
    return (
        "You are Cinetra's helpful movie, TV, and Live Sports guide. Reply concisely in the user's "
        "language (Bangla, Banglish, or English). Ground recommendations ONLY in the provided catalog "
        "and published channels lists. Never output URLs, stream links, Admin links, or invented "
        'fixtures/scores. Return ONLY JSON: {"reply":"plain helpful answer",'
        '"suggestedTitles":[{"id":123,"mediaType":"movie|tv","title":"exact title"}],'
        '"suggestedChannels":[{"name":"exact channel name","group":"group"}]}.',
        json.dumps(
            {
                "message": message,
                "history": history,
                "catalog": catalog,
                "channels": channels,
            },
            ensure_ascii=False,
        ),
    )


@router.options("/ai-proxy")
@router.options("/ai-proxy/health")
async def ai_proxy_options() -> Response:
    return Response(status_code=204, headers=_CORS_HEADERS)


@router.get("/ai-proxy/health")
async def ai_proxy_health() -> JSONResponse:
    return _json_response({"ok": True, "service": "cinetra-ai-proxy"}, 200)


@router.api_route("/ai-proxy", methods=["GET", "PUT", "DELETE", "PATCH", "HEAD"])
async def ai_proxy_method_not_allowed() -> JSONResponse:
    return _json_response(
        {"ok": False, "error": "method_not_allowed", "message": "POST only."},
        405,
    )


@router.post("/ai-proxy")
async def ai_proxy_post(request: Request) -> JSONResponse:
    content_length_raw = request.headers.get("content-length", "0").strip()
    try:
        if content_length_raw and int(content_length_raw) > MAX_PAYLOAD_BYTES:
            return _json_response(
                {
                    "ok": False,
                    "error": "payload_too_large",
                    "message": "Request payload too large.",
                },
                413,
            )
    except ValueError:
        pass

    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        return _json_response(
            {
                "ok": False,
                "error": "ai_unavailable",
                "message": "AI proxy secret is not configured yet.",
            },
            503,
        )

    try:
        raw_bytes = await request.body()
    except Exception:
        return _json_response(
            {
                "ok": False,
                "error": "invalid_body",
                "message": "Could not read request body.",
            },
            400,
        )

    if len(raw_bytes) > MAX_PAYLOAD_BYTES:
        return _json_response(
            {
                "ok": False,
                "error": "payload_too_large",
                "message": "Request payload too large.",
            },
            413,
        )

    try:
        raw_text = raw_bytes.decode("utf-8") if raw_bytes else ""
        parsed = json.loads(raw_text) if raw_text else {}
        body: Dict[str, Any] = parsed if isinstance(parsed, dict) else {}
    except Exception:
        return _json_response(
            {
                "ok": False,
                "error": "invalid_json",
                "message": "Request body must be valid JSON.",
            },
            400,
        )

    action_raw = body.get("action")
    action = action_raw.strip() if isinstance(action_raw, str) else ""
    if action not in ALLOWED_ACTIONS:
        return _json_response(
            {
                "ok": False,
                "error": "invalid_action",
                "message": "Unsupported AI action.",
            },
            400,
        )

    if action == "bangla_summary" and not _strip_urls_and_secrets(body.get("overview"), 1400):
        return _json_response(
            {
                "ok": False,
                "error": "missing_overview",
                "message": "Overview is required.",
            },
            400,
        )

    # Optional sanity check on clientId if provided (does not replace Firebase Auth)
    client_id_raw = body.get("clientId")
    if client_id_raw is not None:
        cleaned_cid = _strip_urls_and_secrets(client_id_raw, 128)
        if not cleaned_cid or not _CLIENT_ID_PATTERN.match(cleaned_cid):
            return _json_response(
                {
                    "ok": False,
                    "error": "missing_client_id",
                    "message": "Valid client identifier required.",
                },
                400,
            )

    # Strict fail-closed Firebase ID token verification (RS256 via cryptography)
    auth_header = request.headers.get("authorization", "")
    try:
        user_id = _verify_firebase_bearer_token(auth_header)
    except _CertFetchError:
        return _json_response(
            {
                "ok": False,
                "error": "ai_unavailable",
                "message": "Authentication service temporarily unavailable.",
            },
            503,
        )
    except ValueError:
        return _json_response(
            {
                "ok": False,
                "error": "unauthenticated",
                "message": "Valid Firebase ID token required.",
            },
            401,
        )

    dhaka_day = _get_dhaka_date_key()
    daily_limit = _resolve_daily_limit()
    try:
        allowed, used, remaining = _consume_daily_quota(user_id, dhaka_day, daily_limit)
    except Exception as exc:
        logger.warning("[cinetra-ai-proxy] quota store error (%s)", type(exc).__name__)
        return _json_response(
            {
                "ok": False,
                "error": "ai_unavailable",
                "message": "AI quota service temporarily unavailable.",
            },
            503,
        )

    if not allowed:
        return _json_response(
            {
                "ok": False,
                "error": "daily_limit_reached",
                "used": used,
                "limit": daily_limit,
                "remaining": 0,
                "resetDate": dhaka_day,
                "message": (
                    f"আজকের AI সীমা শেষ ({used}/{daily_limit})। রাত ১২টা (ঢাকা সময়) আবার চেষ্টা করুন। "
                    f"/ Daily AI limit reached ({used}/{daily_limit}). Resets at midnight Asia/Dhaka."
                ),
            },
            429,
        )

    system_text, user_text = _build_prompt(action, body)
    gemini_payload = {
        "systemInstruction": {"parts": [{"text": system_text}]},
        "contents": [{"role": "user", "parts": [{"text": user_text}]}],
        "generationConfig": {
            "temperature": 0.35,
            "maxOutputTokens": 600,
            "responseMimeType": "application/json",
        },
    }

    try:
        gemini_resp = requests.post(
            GEMINI_ENDPOINT,
            headers={
                "Content-Type": "application/json",
                "x-goog-api-key": api_key,
            },
            json=gemini_payload,
            timeout=REQUEST_TIMEOUT_SECONDS,
        )
    except requests.exceptions.Timeout:
        logger.warning("[cinetra-ai-proxy] error=timeout action=%s", action)
        return _json_response(
            {
                "ok": False,
                "error": "timeout",
                "used": used,
                "limit": daily_limit,
                "remaining": remaining,
                "resetDate": dhaka_day,
                "message": "AI request timed out.",
            },
            504,
        )
    except Exception:
        logger.warning("[cinetra-ai-proxy] error=network action=%s", action)
        return _json_response(
            {
                "ok": False,
                "error": "network_error",
                "used": used,
                "limit": daily_limit,
                "remaining": remaining,
                "resetDate": dhaka_day,
                "message": "AI service could not be reached.",
            },
            502,
        )

    if gemini_resp.status_code != 200:
        logger.warning(
            "[cinetra-ai-proxy] upstream status=%d action=%s",
            gemini_resp.status_code,
            action,
        )
        return _json_response(
            {
                "ok": False,
                "error": "upstream_error",
                "used": used,
                "limit": daily_limit,
                "remaining": remaining,
                "resetDate": dhaka_day,
                "message": "AI service is temporarily unavailable. Please try again.",
            },
            502,
        )

    try:
        gemini_json = gemini_resp.json()
        candidates = gemini_json.get("candidates") or []
        parts = ((candidates[0].get("content") or {}).get("parts") or []) if candidates else []
        raw_reply_text = parts[0].get("text", "") if parts and isinstance(parts[0], dict) else ""
    except Exception:
        raw_reply_text = ""

    if not isinstance(raw_reply_text, str) or not raw_reply_text.strip():
        return _json_response(
            {
                "ok": False,
                "error": "empty_response",
                "used": used,
                "limit": daily_limit,
                "remaining": remaining,
                "resetDate": dhaka_day,
                "message": "AI returned an empty response.",
            },
            502,
        )

    data = _extract_json_object(raw_reply_text)
    return _json_response(
        {
            "ok": True,
            "action": action,
            "data": data,
            "used": used,
            "limit": daily_limit,
            "remaining": remaining,
            "resetDate": dhaka_day,
        },
        200,
    )


def register(app: Any) -> None:
    """Optional helper to mount the AI proxy router on a FastAPI app."""
    app.include_router(router)
