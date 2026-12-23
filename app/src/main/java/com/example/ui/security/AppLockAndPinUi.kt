package com.example.ui.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.example.security.PinAttemptState
import com.example.security.PinSecurityHelper
import com.example.viewmodel.PinActionResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PinDialogMode {
    CREATE,
    VERIFY,
    CHANGE,
}

fun canUseDeviceBiometric(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    val bm = context.getSystemService(BiometricManager::class.java) ?: return false
    return bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
}

fun launchPlatformBiometricPrompt(
    context: Context,
    title: String,
    subtitle: String,
    onAuthenticated: () -> Unit,
    onError: (String) -> Unit,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        onError("Biometric prompt requires Android 9 or newer.")
        return
    }
    val activity = context.unwrapActivity()
    if (activity == null) {
        onError("Unable to attach biometric prompt.")
        return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val signal = CancellationSignal()
    val prompt = BiometricPrompt.Builder(activity)
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButton("Use PIN", executor) { _, _ -> }
        .build()
    prompt.authenticate(
        signal,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                onAuthenticated()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                val msg = errString?.toString().orEmpty()
                if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED &&
                    msg.isNotBlank()
                ) {
                    onError(msg)
                }
            }
        },
    )
}

private tailrec fun Context?.unwrapActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.unwrapActivity()
    else -> null
}

@Composable
fun AppLockOverlay(
    biometricEnabled: Boolean,
    attemptState: PinAttemptState,
    onVerifyPin: suspend (String) -> PinActionResult,
    onBiometricSuccess: () -> Unit,
    onRecoverWithCode: suspend (String) -> Boolean,
    onEmergencyReset: () -> Unit,
) {
    BackHandler { /* Consume back while app lock is active */ }

    val palette = CinetraTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pinInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var cooldownSeconds by remember(attemptState) {
        mutableIntStateOf(attemptState.remainingCooldownSeconds())
    }

    LaunchedEffect(cooldownSeconds) {
        if (cooldownSeconds > 0) {
            delay(1000L)
            cooldownSeconds = (cooldownSeconds - 1).coerceAtLeast(0)
        }
    }

    val biometricAvailable = remember(context) { canUseDeviceBiometric(context) }

    LaunchedEffect(biometricEnabled, biometricAvailable) {
        if (biometricEnabled && biometricAvailable) {
            launchPlatformBiometricPrompt(
                context = context,
                title = "Unlock Cinetra",
                subtitle = "Confirm your identity to continue",
                onAuthenticated = onBiometricSuccess,
                onError = { msg -> errorMessage = msg },
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A0A0C), Color(0xFF050507))
                )
            )
            .padding(24.dp)
            .testTag("app_lock_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f))
                    .border(1.5.dp, palette.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "App Locked",
                    tint = palette.accentBright,
                    modifier = Modifier.size(30.dp),
                )
            }

            Text(
                text = "Cinetra Locked",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                text = if (cooldownSeconds > 0) {
                    "Too many incorrect attempts. Wait ${cooldownSeconds}s or recover below."
                } else {
                    "Enter your 4-digit App Lock PIN"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
            )

            PinDotIndicator(length = 4, filled = pinInput.length)

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.roseError,
                    textAlign = TextAlign.Center,
                )
            }

            NumericPinPad(
                enabled = cooldownSeconds == 0,
                onDigit = { digit ->
                    if (pinInput.length < 4) {
                        errorMessage = null
                        val next = pinInput + digit
                        pinInput = next
                        if (next.length == 4) {
                            scope.launch {
                                val res = onVerifyPin(next)
                                when (res) {
                                    is PinActionResult.Success -> {
                                        pinInput = ""
                                    }
                                    is PinActionResult.Failed -> {
                                        pinInput = ""
                                        errorMessage = res.message
                                        if (res.cooldownSeconds > 0) {
                                            cooldownSeconds = res.cooldownSeconds
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                onBackspace = {
                    if (pinInput.isNotEmpty()) {
                        pinInput = pinInput.dropLast(1)
                    }
                },
            )

            if (biometricEnabled && biometricAvailable) {
                GlassButton(
                    onClick = {
                        launchPlatformBiometricPrompt(
                            context = context,
                            title = "Unlock Cinetra",
                            subtitle = "Use biometrics to unlock",
                            onAuthenticated = onBiometricSuccess,
                            onError = { msg -> errorMessage = msg },
                        )
                    },
                    accentGlow = false,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("app_lock_biometric_button"),
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = palette.accentBright)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unlock with Biometrics", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            TextButton(
                onClick = { showRecoveryDialog = true },
                modifier = Modifier.height(48.dp).testTag("app_lock_recover_button"),
            ) {
                Text("Forgot PIN? Safe Recovery", color = palette.accentBright, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showRecoveryDialog) {
        AppLockRecoveryDialog(
            onDismiss = { showRecoveryDialog = false },
            onRecoverWithCode = onRecoverWithCode,
            onEmergencyReset = {
                showRecoveryDialog = false
                onEmergencyReset()
            },
        )
    }
}

@Composable
private fun AppLockRecoveryDialog(
    onDismiss: () -> Unit,
    onRecoverWithCode: suspend (String) -> Boolean,
    onEmergencyReset: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF17171B),
        title = { Text("Recover App Lock", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your 8-character recovery code saved when App Lock was created, or reset local security locks so you are never locked out.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase().take(12)
                        err = null
                    },
                    label = { Text("Recovery Code (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("app_lock_recovery_code_input"),
                )
                if (!err.isNullOrBlank()) {
                    Text(err!!, color = palette.roseError, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        if (code.isNotBlank()) {
                            val ok = onRecoverWithCode(code)
                            if (ok) {
                                onDismiss()
                            } else {
                                err = "Invalid recovery code. You can use Reset Locks below."
                            }
                        } else {
                            onEmergencyReset()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CinetraColorMath.solidAccentContainer(palette),
                    contentColor = CinetraColorMath.solidAccentContent(palette),
                ),
            ) {
                Text(if (code.isNotBlank()) "Verify & Unlock" else "Safe Reset Locks")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textSecondary)
            }
        },
    )
}

@Composable
fun PinSetupVerifyDialog(
    title: String,
    subtitle: String,
    mode: PinDialogMode,
    attemptState: PinAttemptState = PinAttemptState(),
    showRecoveryResetHint: Boolean = false,
    onEmergencyReset: (() -> Unit)? = null,
    onConfirmCreate: (suspend (String) -> PinActionResult)? = null,
    onConfirmVerify: (suspend (String) -> PinActionResult)? = null,
    onConfirmChange: (suspend (String, String) -> PinActionResult)? = null,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val scope = rememberCoroutineScope()

    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var step by remember(mode) {
        mutableIntStateOf(
            when (mode) {
                PinDialogMode.CREATE -> 1 // 1=enter new, 2=confirm new
                PinDialogMode.VERIFY -> 0 // 0=verify current
                PinDialogMode.CHANGE -> 0 // 0=verify old, 1=enter new, 2=confirm new
            }
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var cooldown by remember(attemptState) { mutableIntStateOf(attemptState.remainingCooldownSeconds()) }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000L)
            cooldown = (cooldown - 1).coerceAtLeast(0)
        }
    }

    val activeValue = when (step) {
        0 -> currentPin
        1 -> newPin
        else -> confirmPin
    }

    val stepLabel = when (step) {
        0 -> subtitle
        1 -> if (mode == PinDialogMode.CHANGE) "Enter new 4-digit PIN" else subtitle
        else -> "Re-enter 4-digit PIN to confirm"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (cooldown > 0) "Cooldown active: ${cooldown}s remaining" else stepLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                )

                PinDotIndicator(length = 4, filled = activeValue.length)

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.roseError,
                        textAlign = TextAlign.Center,
                    )
                }

                NumericPinPad(
                    enabled = cooldown == 0,
                    onDigit = { d ->
                        errorMsg = null
                        val updated = (activeValue + d).take(4)
                        when (step) {
                            0 -> currentPin = updated
                            1 -> newPin = updated
                            else -> confirmPin = updated
                        }
                        if (updated.length == 4) {
                            when (step) {
                                0 -> {
                                    if (mode == PinDialogMode.VERIFY) {
                                        scope.launch {
                                            when (val res = onConfirmVerify?.invoke(updated) ?: PinActionResult.Success) {
                                                is PinActionResult.Success -> onDismiss()
                                                is PinActionResult.Failed -> {
                                                    currentPin = ""
                                                    errorMsg = res.message
                                                    if (res.cooldownSeconds > 0) cooldown = res.cooldownSeconds
                                                }
                                            }
                                        }
                                    } else {
                                        step = 1
                                    }
                                }
                                1 -> step = 2
                                2 -> {
                                    if (newPin != updated) {
                                        confirmPin = ""
                                        errorMsg = "PINs did not match. Try confirming again."
                                    } else {
                                        scope.launch {
                                            val res = if (mode == PinDialogMode.CHANGE) {
                                                onConfirmChange?.invoke(currentPin, newPin) ?: PinActionResult.Success
                                            } else {
                                                onConfirmCreate?.invoke(newPin) ?: PinActionResult.Success
                                            }
                                            when (res) {
                                                is PinActionResult.Success -> onDismiss()
                                                is PinActionResult.Failed -> {
                                                    confirmPin = ""
                                                    newPin = ""
                                                    if (mode == PinDialogMode.CHANGE) {
                                                        currentPin = ""
                                                        step = 0
                                                    } else {
                                                        step = 1
                                                    }
                                                    errorMsg = res.message
                                                    if (res.cooldownSeconds > 0) cooldown = res.cooldownSeconds
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onBackspace = {
                        when (step) {
                            0 -> currentPin = currentPin.dropLast(1)
                            1 -> newPin = newPin.dropLast(1)
                            else -> confirmPin = confirmPin.dropLast(1)
                        }
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showRecoveryResetHint && onEmergencyReset != null) {
                        TextButton(
                            onClick = {
                                onEmergencyReset()
                                onDismiss()
                            },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Reset Forgotten PIN", color = palette.accentBright)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                        Text("Cancel", color = palette.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PinDotIndicator(length: Int, filled: Int) {
    val palette = CinetraTheme.palette
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(length) { idx ->
            val isFilled = idx < filled
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (isFilled) palette.accent else Color.Transparent)
                    .border(
                        width = 1.5.dp,
                        color = if (isFilled) palette.accentBright else palette.glassBorder,
                        shape = CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun NumericPinPad(
    enabled: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { rowDigits ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                rowDigits.forEach { d ->
                    PinKeyButton(label = d, enabled = enabled, onClick = { onDigit(d) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(modifier = Modifier.size(64.dp))
            PinKeyButton(label = "0", enabled = enabled, onClick = { onDigit("0") })
            IconButton(
                onClick = onBackspace,
                enabled = enabled,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, palette.glassBorder, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = palette.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Color.White.copy(alpha = if (palette.isDark) 0.09f else 0.72f),
        border = androidx.compose.foundation.BorderStroke(1.dp, palette.glassBorder),
        modifier = Modifier.size(64.dp).testTag("pin_key_$label"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
        }
    }
}
