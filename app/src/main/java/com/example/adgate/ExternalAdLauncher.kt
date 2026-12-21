package com.example.adgate

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

enum class ExternalAdLaunchResult {
    LAUNCHED_CHROME,
    LAUNCHED_DEFAULT_BROWSER,
    INVALID_URL,
    NO_BROWSER,
}

/**
 * Launches the Smart Link ad strictly outside the app:
 * 1) Validates http/https URL
 * 2) Targets Chrome (com.android.chrome) via ACTION_VIEW
 * 3) Falls back to the device default browser if Chrome is missing/disabled
 * Never uses in-app WebView or Custom Tabs.
 */
object ExternalAdLauncher {

    fun launch(context: Context, rawUrl: String): ExternalAdLaunchResult {
        val trimmed = rawUrl.trim()
        if (!ExternalAdGateLogic.isValidHttpUrl(trimmed)) {
            return ExternalAdLaunchResult.INVALID_URL
        }
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            ?: return ExternalAdLaunchResult.INVALID_URL

        val chromeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            setPackage(ExternalAdGateLogic.CHROME_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chromeLaunched = try {
            context.startActivity(chromeIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (chromeLaunched) {
            return ExternalAdLaunchResult.LAUNCHED_CHROME
        }

        val defaultBrowserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val defaultLaunched = try {
            context.startActivity(defaultBrowserIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
        return if (defaultLaunched) {
            ExternalAdLaunchResult.LAUNCHED_DEFAULT_BROWSER
        } else {
            ExternalAdLaunchResult.NO_BROWSER
        }
    }
}
