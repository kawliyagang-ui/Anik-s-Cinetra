package com.example.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.securityPrefsDataStore by preferencesDataStore(name = "cinetra_security_prefs")

data class SecurityPreferencesState(
    val kidsProfileEnabled: Boolean = false,
    val hasKidsPin: Boolean = false,
    val appLockEnabled: Boolean = false,
    val hasAppLockPin: Boolean = false,
    val appLockBiometricEnabled: Boolean = false,
    val appLockRecoveryHash: String = "",
    val restrictAdultEnabled: Boolean = false,
    val hasAdultRestrictionPin: Boolean = false,
    val showPrivateZone: Boolean = false,
    val lockPrivateZoneWithPin: Boolean = true,
    val hasPrivateZonePin: Boolean = false,
    val lastBackgroundedAtMs: Long = 0L,
    val appLockAttempts: PinAttemptState = PinAttemptState(),
    val kidsPinAttempts: PinAttemptState = PinAttemptState(),
    val adultPinAttempts: PinAttemptState = PinAttemptState(),
    val privateZonePinAttempts: PinAttemptState = PinAttemptState(),
)

object SafetyMigrationPolicy {
    fun shouldAutoResetAdultRestrictionOnUpgrade(
        hasAdultPin: Boolean,
        restrictAdultEnabled: Boolean,
        alreadyMigrated: Boolean,
    ): Boolean = !alreadyMigrated && !hasAdultPin && restrictAdultEnabled

    fun shouldSelfHealEmptyHome(
        rawMovieCount: Int,
        visibleMovieCount: Int,
        kidsProfileEnabled: Boolean,
        restrictAdultEnabled: Boolean,
        hasKidsPin: Boolean,
        hasAdultPin: Boolean,
        alreadySelfHealed: Boolean,
    ): Boolean {
        if (alreadySelfHealed || rawMovieCount <= 0 || visibleMovieCount > 0) return false
        val unpinnedKidsBlocking = kidsProfileEnabled && !hasKidsPin
        val unpinnedAdultBlocking = restrictAdultEnabled && !hasAdultPin
        return unpinnedKidsBlocking || unpinnedAdultBlocking
    }
}

enum class SecurityPinScope {
    APP_LOCK,
    KIDS_PROFILE,
    ADULT_RESTRICTION,
    PRIVATE_ZONE,
}

class SecurityPreferencesStore(private val context: Context) {

    val stateFlow: Flow<SecurityPreferencesState> = context.securityPrefsDataStore.data.map { prefs ->
        SecurityPreferencesState(
            kidsProfileEnabled = prefs[KEY_KIDS_ENABLED] ?: false,
            hasKidsPin = !prefs[KEY_KIDS_PIN_HASH].isNullOrBlank(),
            appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: false,
            hasAppLockPin = !prefs[KEY_APP_LOCK_PIN_HASH].isNullOrBlank(),
            appLockBiometricEnabled = prefs[KEY_APP_LOCK_BIOMETRIC] ?: false,
            appLockRecoveryHash = prefs[KEY_APP_LOCK_RECOVERY_HASH].orEmpty(),
            restrictAdultEnabled = prefs[KEY_RESTRICT_ADULT_ENABLED] ?: false,
            hasAdultRestrictionPin = !prefs[KEY_ADULT_PIN_HASH].isNullOrBlank(),
            showPrivateZone = prefs[KEY_SHOW_PRIVATE_ZONE] ?: false,
            lockPrivateZoneWithPin = prefs[KEY_LOCK_PRIVATE_ZONE_PIN] ?: true,
            hasPrivateZonePin = !prefs[KEY_PRIVATE_ZONE_PIN_HASH].isNullOrBlank(),
            lastBackgroundedAtMs = prefs[KEY_LAST_BACKGROUND_AT_MS] ?: 0L,
            appLockAttempts = PinAttemptState(
                failedAttempts = prefs[KEY_APP_LOCK_FAILS] ?: 0,
                lockedUntilEpochMs = prefs[KEY_APP_LOCK_LOCK_UNTIL] ?: 0L,
            ),
            kidsPinAttempts = PinAttemptState(
                failedAttempts = prefs[KEY_KIDS_FAILS] ?: 0,
                lockedUntilEpochMs = prefs[KEY_KIDS_LOCK_UNTIL] ?: 0L,
            ),
            adultPinAttempts = PinAttemptState(
                failedAttempts = prefs[KEY_ADULT_FAILS] ?: 0,
                lockedUntilEpochMs = prefs[KEY_ADULT_LOCK_UNTIL] ?: 0L,
            ),
            privateZonePinAttempts = PinAttemptState(
                failedAttempts = prefs[KEY_PRIVATE_ZONE_FAILS] ?: 0,
                lockedUntilEpochMs = prefs[KEY_PRIVATE_ZONE_LOCK_UNTIL] ?: 0L,
            ),
        )
    }

    suspend fun setKidsPin(pin: String): Boolean {
        if (!PinSecurityHelper.isValidFourDigitPin(pin)) return false
        val salt = PinSecurityHelper.generateSaltHex()
        val hash = PinSecurityHelper.hashPin(pin, salt)
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_KIDS_PIN_SALT] = salt
            prefs[KEY_KIDS_PIN_HASH] = hash
            prefs[KEY_KIDS_FAILS] = 0
            prefs[KEY_KIDS_LOCK_UNTIL] = 0L
        }
        return true
    }

    suspend fun removeKidsPin() {
        context.securityPrefsDataStore.edit { prefs ->
            prefs.remove(KEY_KIDS_PIN_SALT)
            prefs.remove(KEY_KIDS_PIN_HASH)
            prefs[KEY_KIDS_ENABLED] = false
            prefs[KEY_KIDS_FAILS] = 0
            prefs[KEY_KIDS_LOCK_UNTIL] = 0L
        }
    }

    suspend fun setKidsProfileEnabled(enabled: Boolean) {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_KIDS_ENABLED] = enabled
        }
    }

    suspend fun setAppLockPin(pin: String, enableImmediately: Boolean = true): String? {
        if (!PinSecurityHelper.isValidFourDigitPin(pin)) return null
        val salt = PinSecurityHelper.generateSaltHex()
        val hash = PinSecurityHelper.hashPin(pin, salt)
        val recoveryCode = PinSecurityHelper.generateRecoveryCode()
        val recoverySalt = PinSecurityHelper.generateSaltHex()
        val recoveryHash = PinSecurityHelper.hashPin(recoveryCode, recoverySalt)
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_PIN_SALT] = salt
            prefs[KEY_APP_LOCK_PIN_HASH] = hash
            prefs[KEY_APP_LOCK_RECOVERY_SALT] = recoverySalt
            prefs[KEY_APP_LOCK_RECOVERY_HASH] = recoveryHash
            prefs[KEY_APP_LOCK_ENABLED] = enableImmediately
            prefs[KEY_APP_LOCK_FAILS] = 0
            prefs[KEY_APP_LOCK_LOCK_UNTIL] = 0L
        }
        return recoveryCode
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setAppLockBiometricEnabled(enabled: Boolean) {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_BIOMETRIC] = enabled
        }
    }

    suspend fun removeAppLock() {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_ENABLED] = false
            prefs.remove(KEY_APP_LOCK_PIN_HASH)
            prefs.remove(KEY_APP_LOCK_PIN_SALT)
            prefs.remove(KEY_APP_LOCK_RECOVERY_HASH)
            prefs.remove(KEY_APP_LOCK_RECOVERY_SALT)
            prefs[KEY_APP_LOCK_BIOMETRIC] = false
            prefs[KEY_APP_LOCK_FAILS] = 0
            prefs[KEY_APP_LOCK_LOCK_UNTIL] = 0L
        }
    }

    suspend fun verifyAppLockRecoveryCode(code: String): Boolean {
        val prefs = context.securityPrefsDataStore.data.first()
        val hash = prefs[KEY_APP_LOCK_RECOVERY_HASH].orEmpty()
        val salt = prefs[KEY_APP_LOCK_RECOVERY_SALT].orEmpty()
        val normalized = code.trim().uppercase()
        if (hash.isNotBlank() && PinSecurityHelper.verifyPin(normalized, hash, salt)) {
            removeAppLock()
            return true
        }
        return false
    }

    /**
     * Safe recovery fallback: allows resetting Kids/Adult/App Lock protection if forgotten
     * so users never hit an unrecoverable permanent lockout.
     */
    suspend fun resetAllSecurityLocksSafely() {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_ENABLED] = false
            prefs[KEY_APP_LOCK_BIOMETRIC] = false
            prefs[KEY_APP_LOCK_FAILS] = 0
            prefs[KEY_APP_LOCK_LOCK_UNTIL] = 0L
            prefs.remove(KEY_APP_LOCK_PIN_HASH)
            prefs.remove(KEY_APP_LOCK_PIN_SALT)
            prefs[KEY_KIDS_ENABLED] = false
            prefs[KEY_KIDS_FAILS] = 0
            prefs[KEY_KIDS_LOCK_UNTIL] = 0L
            prefs.remove(KEY_KIDS_PIN_HASH)
            prefs.remove(KEY_KIDS_PIN_SALT)
            prefs[KEY_RESTRICT_ADULT_ENABLED] = false
            prefs[KEY_ADULT_FAILS] = 0
            prefs[KEY_ADULT_LOCK_UNTIL] = 0L
            prefs.remove(KEY_ADULT_PIN_HASH)
            prefs.remove(KEY_ADULT_PIN_SALT)
            prefs[KEY_SHOW_PRIVATE_ZONE] = false
            prefs[KEY_PRIVATE_ZONE_FAILS] = 0
            prefs[KEY_PRIVATE_ZONE_LOCK_UNTIL] = 0L
            prefs.remove(KEY_PRIVATE_ZONE_PIN_HASH)
            prefs.remove(KEY_PRIVATE_ZONE_PIN_SALT)
        }
    }

    suspend fun setShowPrivateZone(enabled: Boolean) {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_SHOW_PRIVATE_ZONE] = enabled
        }
    }

    suspend fun setLockPrivateZoneWithPin(enabled: Boolean) {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_LOCK_PRIVATE_ZONE_PIN] = enabled
        }
    }

    suspend fun setPrivateZonePin(pin: String): Boolean {
        if (!PinSecurityHelper.isValidFourDigitPin(pin)) return false
        val salt = PinSecurityHelper.generateSaltHex()
        val hash = PinSecurityHelper.hashPin(pin, salt)
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_PRIVATE_ZONE_PIN_SALT] = salt
            prefs[KEY_PRIVATE_ZONE_PIN_HASH] = hash
            prefs[KEY_LOCK_PRIVATE_ZONE_PIN] = true
            prefs[KEY_PRIVATE_ZONE_FAILS] = 0
            prefs[KEY_PRIVATE_ZONE_LOCK_UNTIL] = 0L
        }
        return true
    }

    suspend fun removePrivateZonePin() {
        context.securityPrefsDataStore.edit { prefs ->
            prefs.remove(KEY_PRIVATE_ZONE_PIN_HASH)
            prefs.remove(KEY_PRIVATE_ZONE_PIN_SALT)
            prefs[KEY_LOCK_PRIVATE_ZONE_PIN] = false
            prefs[KEY_PRIVATE_ZONE_FAILS] = 0
            prefs[KEY_PRIVATE_ZONE_LOCK_UNTIL] = 0L
        }
    }

    suspend fun setAdultRestrictionPin(pin: String): Boolean {
        if (!PinSecurityHelper.isValidFourDigitPin(pin)) return false
        val salt = PinSecurityHelper.generateSaltHex()
        val hash = PinSecurityHelper.hashPin(pin, salt)
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_ADULT_PIN_SALT] = salt
            prefs[KEY_ADULT_PIN_HASH] = hash
            prefs[KEY_ADULT_FAILS] = 0
            prefs[KEY_ADULT_LOCK_UNTIL] = 0L
        }
        return true
    }

    suspend fun setRestrictAdultEnabled(enabled: Boolean) {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_RESTRICT_ADULT_ENABLED] = enabled
        }
    }

    suspend fun removeAdultRestrictionPin() {
        context.securityPrefsDataStore.edit { prefs ->
            prefs.remove(KEY_ADULT_PIN_HASH)
            prefs.remove(KEY_ADULT_PIN_SALT)
            prefs[KEY_RESTRICT_ADULT_ENABLED] = false
            prefs[KEY_ADULT_FAILS] = 0
            prefs[KEY_ADULT_LOCK_UNTIL] = 0L
        }
    }

    /**
     * One-time v1.8.4 migration: previous versions defaulted `restrict_adult_enabled` to true.
     * For existing users without an explicit 18+ PIN lock, reset it to false once on upgrade.
     */
    suspend fun migrateSafetyDefaultsIfNeeded(): Boolean {
        var changed = false
        context.securityPrefsDataStore.edit { prefs ->
            val alreadyMigrated = prefs[KEY_SAFETY_DEFAULTS_MIGRATED_V184] ?: false
            val hasAdultPin = !prefs[KEY_ADULT_PIN_HASH].isNullOrBlank()
            val storedRestrict = prefs[KEY_RESTRICT_ADULT_ENABLED]
            if (SafetyMigrationPolicy.shouldAutoResetAdultRestrictionOnUpgrade(
                    hasAdultPin = hasAdultPin,
                    restrictAdultEnabled = storedRestrict ?: false,
                    alreadyMigrated = alreadyMigrated,
                )
            ) {
                prefs[KEY_RESTRICT_ADULT_ENABLED] = false
                changed = true
            }
            if (!alreadyMigrated) {
                prefs[KEY_SAFETY_DEFAULTS_MIGRATED_V184] = true
            }
        }
        return changed
    }

    /**
     * One-time self-heal if raw Home catalog has movies/series yet safety filters leave 0 visible titles.
     */
    suspend fun selfHealSafetyForEmptyHomeOnce(
        rawMovieCount: Int,
        visibleMovieCount: Int,
    ): Boolean {
        var healed = false
        context.securityPrefsDataStore.edit { prefs ->
            val alreadySelfHealed = prefs[KEY_HOME_EMPTY_SELF_HEALED_V184] ?: false
            val kidsEnabled = prefs[KEY_KIDS_ENABLED] ?: false
            val restrictAdult = prefs[KEY_RESTRICT_ADULT_ENABLED] ?: false
            val hasKidsPin = !prefs[KEY_KIDS_PIN_HASH].isNullOrBlank()
            val hasAdultPin = !prefs[KEY_ADULT_PIN_HASH].isNullOrBlank()
            if (SafetyMigrationPolicy.shouldSelfHealEmptyHome(
                    rawMovieCount = rawMovieCount,
                    visibleMovieCount = visibleMovieCount,
                    kidsProfileEnabled = kidsEnabled,
                    restrictAdultEnabled = restrictAdult,
                    hasKidsPin = hasKidsPin,
                    hasAdultPin = hasAdultPin,
                    alreadySelfHealed = alreadySelfHealed,
                )
            ) {
                if (kidsEnabled && !hasKidsPin) prefs[KEY_KIDS_ENABLED] = false
                if (restrictAdult && !hasAdultPin) prefs[KEY_RESTRICT_ADULT_ENABLED] = false
                prefs[KEY_HOME_EMPTY_SELF_HEALED_V184] = true
                healed = true
            }
        }
        return healed
    }

    suspend fun recordBackgroundedAt(nowMs: Long = System.currentTimeMillis()) {
        context.securityPrefsDataStore.edit { prefs ->
            prefs[KEY_LAST_BACKGROUND_AT_MS] = nowMs
        }
    }

    suspend fun verifyScopedPin(
        scope: SecurityPinScope,
        candidatePin: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val prefs = context.securityPrefsDataStore.data.first()
        val (hashKey, saltKey, failsKey, lockUntilKey) = when (scope) {
            SecurityPinScope.APP_LOCK -> Tuple4(KEY_APP_LOCK_PIN_HASH, KEY_APP_LOCK_PIN_SALT, KEY_APP_LOCK_FAILS, KEY_APP_LOCK_LOCK_UNTIL)
            SecurityPinScope.KIDS_PROFILE -> Tuple4(KEY_KIDS_PIN_HASH, KEY_KIDS_PIN_SALT, KEY_KIDS_FAILS, KEY_KIDS_LOCK_UNTIL)
            SecurityPinScope.ADULT_RESTRICTION -> Tuple4(KEY_ADULT_PIN_HASH, KEY_ADULT_PIN_SALT, KEY_ADULT_FAILS, KEY_ADULT_LOCK_UNTIL)
            SecurityPinScope.PRIVATE_ZONE -> Tuple4(KEY_PRIVATE_ZONE_PIN_HASH, KEY_PRIVATE_ZONE_PIN_SALT, KEY_PRIVATE_ZONE_FAILS, KEY_PRIVATE_ZONE_LOCK_UNTIL)
        }
        val attemptState = PinAttemptState(
            failedAttempts = prefs[failsKey] ?: 0,
            lockedUntilEpochMs = prefs[lockUntilKey] ?: 0L,
        )
        if (attemptState.isLockedOut(nowMs)) return false

        val expectedHash = prefs[hashKey].orEmpty()
        val salt = prefs[saltKey].orEmpty()
        val matched = PinSecurityHelper.verifyPin(candidatePin, expectedHash, salt)

        context.securityPrefsDataStore.edit { editPrefs ->
            if (matched) {
                editPrefs[failsKey] = 0
                editPrefs[lockUntilKey] = 0L
            } else {
                val next = PinAttemptLimiter.recordFailure(attemptState, nowMs)
                editPrefs[failsKey] = next.failedAttempts
                editPrefs[lockUntilKey] = next.lockedUntilEpochMs
            }
        }
        return matched
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private companion object {
        val KEY_KIDS_ENABLED = booleanPreferencesKey("kids_enabled")
        val KEY_KIDS_PIN_HASH = stringPreferencesKey("kids_pin_hash")
        val KEY_KIDS_PIN_SALT = stringPreferencesKey("kids_pin_salt")
        val KEY_KIDS_FAILS = intPreferencesKey("kids_fails")
        val KEY_KIDS_LOCK_UNTIL = longPreferencesKey("kids_lock_until")

        val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val KEY_APP_LOCK_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val KEY_APP_LOCK_PIN_SALT = stringPreferencesKey("app_lock_pin_salt")
        val KEY_APP_LOCK_RECOVERY_HASH = stringPreferencesKey("app_lock_recovery_hash")
        val KEY_APP_LOCK_RECOVERY_SALT = stringPreferencesKey("app_lock_recovery_salt")
        val KEY_APP_LOCK_BIOMETRIC = booleanPreferencesKey("app_lock_biometric")
        val KEY_APP_LOCK_FAILS = intPreferencesKey("app_lock_fails")
        val KEY_APP_LOCK_LOCK_UNTIL = longPreferencesKey("app_lock_lock_until")
        val KEY_LAST_BACKGROUND_AT_MS = longPreferencesKey("last_background_at_ms")

        val KEY_RESTRICT_ADULT_ENABLED = booleanPreferencesKey("restrict_adult_enabled")
        val KEY_ADULT_PIN_HASH = stringPreferencesKey("adult_pin_hash")
        val KEY_ADULT_PIN_SALT = stringPreferencesKey("adult_pin_salt")
        val KEY_ADULT_FAILS = intPreferencesKey("adult_fails")
        val KEY_ADULT_LOCK_UNTIL = longPreferencesKey("adult_lock_until")

        val KEY_SHOW_PRIVATE_ZONE = booleanPreferencesKey("show_private_zone")
        val KEY_LOCK_PRIVATE_ZONE_PIN = booleanPreferencesKey("lock_private_zone_pin")
        val KEY_PRIVATE_ZONE_PIN_HASH = stringPreferencesKey("private_zone_pin_hash")
        val KEY_PRIVATE_ZONE_PIN_SALT = stringPreferencesKey("private_zone_pin_salt")
        val KEY_PRIVATE_ZONE_FAILS = intPreferencesKey("private_zone_fails")
        val KEY_PRIVATE_ZONE_LOCK_UNTIL = longPreferencesKey("private_zone_lock_until")
        val KEY_SAFETY_DEFAULTS_MIGRATED_V184 = booleanPreferencesKey("safety_defaults_migrated_v184")
        val KEY_HOME_EMPTY_SELF_HEALED_V184 = booleanPreferencesKey("home_empty_self_healed_v184")
    }
}
