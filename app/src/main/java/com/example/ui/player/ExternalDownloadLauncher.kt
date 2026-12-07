package com.example.ui.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import com.cinetra.shared.util.UrlValidator

object ExternalDownloadLauncher {

    fun openDownloadPage(
        context: Context,
        url: String,
        onError: (String) -> Unit,
    ) {
        val trimmed = url.trim()
        if (!UrlValidator.isValidHttpsUrl(trimmed)) {
            onError("Invalid download URL. Only HTTPS sources are supported.")
            return
        }
        val uri = try {
            Uri.parse(trimmed)
        } catch (_: Exception) {
            onError("Unable to parse download link.")
            return
        }

        val darkScheme = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(0xFF141418.toInt())
            .setNavigationBarColor(0xFF0A0A0D.toInt())
            .setSecondaryToolbarColor(0xFF1A1A20.toInt())
            .build()

        val customTabsIntent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(darkScheme)
            .setShowTitle(true)
            .setUrlBarHidingEnabled(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .build()

        try {
            customTabsIntent.launchUrl(context, uri)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (_: ActivityNotFoundException) {
                onError("No browser found on this device to open the download page.")
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Failed to open external download page.")
            }
        }
    }
}
