package com.example.ui.recovery

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import java.io.File

object StartupRecoveryHelper {
    /**
     * Safely clears corrupted local cache and temporary state files
     * while preserving core user data where possible.
     */
    fun resetAppCache(context: Context) {
        val appCtx = context.applicationContext
        runCatching {
            appCtx.cacheDir?.deleteRecursively()
            appCtx.codeCacheDir?.deleteRecursively()
            // Clear temporary SharedPreferences bootstrap cache if corrupted
            val prefsDir = File(appCtx.applicationInfo.dataDir, "shared_prefs")
            if (prefsDir.exists()) {
                prefsDir.listFiles()?.forEach { file ->
                    if (file.name.contains("bootstrap") || file.name.contains("cache")) {
                        file.delete()
                    }
                }
            }
        }
    }
}

/**
 * Crash Guard / Recovery Screen for startup errors:
 * Transparently informs the user rather than silently dropping back to the launcher.
 */
@Composable
fun CinetraStartupRecoveryScreen(
    error: Throwable,
    onRetry: () -> Unit,
    onResetAppCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentColor = Color.White
    val onAccentColor = Color(0xFF0A0A0E)
    val cardBg = Color(0xFF141418)
    val cardBorder = Color(0x33FFFFFF)
    val errorMessage = error.localizedMessage ?: error.message ?: error.javaClass.simpleName

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(24.dp)
            .testTag("startup_recovery_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Cinetra Logo
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .border(1.5.dp, accentColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher),
                    contentDescription = "Cinetra Logo",
                    modifier = Modifier.size(76.dp).clip(CircleShape),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "CINETRA RECOVERY",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 3.sp,
                color = accentColor,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Cinetra encountered an unexpected startup issue on your device. You can retry immediately or reset the app cache to self-heal.",
                fontSize = 13.sp,
                color = Color(0xFFC8C8D2),
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Diagnostic Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp),
            ) {
                Column {
                    Text(
                        text = "DIAGNOSTIC DETAILS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFA0A0AE),
                        letterSpacing = 1.sp,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMessage,
                        fontSize = 12.sp,
                        color = Color(0xFFFFB2B2),
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Action: Retry Launch
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = onAccentColor,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("recovery_retry_button"),
            ) {
                Text(
                    text = "Retry Launch",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action: Reset Cache
            OutlinedButton(
                onClick = onResetAppCache,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = accentColor,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("recovery_reset_cache_button"),
            ) {
                Text(
                    text = "Reset App Cache & Restart",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }
        }
    }
}
