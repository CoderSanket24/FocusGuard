package com.sanketbotre.focusguard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sanketbotre.focusguard.data.StrictModeConfig
import com.sanketbotre.focusguard.data.StrictPinHelper
import com.sanketbotre.focusguard.data.StrictUnlockMethod
import kotlinx.coroutines.delay

private data class PauseOption(
    val minutes: Int,
    val title: String,
    val hint: String
)

private val PAUSE_OPTIONS = listOf(
    PauseOption(5, "5 minutes", "Quick lookup, then auto-resume"),
    PauseOption(15, "15 minutes", "Short break"),
    PauseOption(30, "30 minutes", "Half-hour break"),
    PauseOption(60, "1 hour", "Longer break, then auto-resume"),
    PauseOption(0, "Until I resume", "Stays paused until turned back on")
)

/**
 * Lets the user pick an auto-resuming timed pause window or indefinite pause.
 */
@Composable
fun PauseDurationDialog(
    onSelectDurationMinutes: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Pause Protection",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Timed pauses resume protection automatically so you don't stay unprotected by mistake.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                PAUSE_OPTIONS.forEach { option ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectDurationMinutes(option.minutes) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = option.hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep Protected")
            }
        }
    )
}

/**
 * Guards actions that weaken blocking when Strict Mode is enforced.
 */
@Composable
fun StrictModeChallengeDialog(
    actionDescription: String,
    strictConfig: StrictModeConfig,
    onVerifyPin: (String) -> Boolean,
    onUnlockConfirmed: () -> Unit,
    onDismiss: () -> Unit
) {
    val effectiveMethod = strictConfig.effectiveUnlockMethod()
    var useEmergencyWait by remember(actionDescription) { mutableStateOf(false) }

    val waitSecondsTotal = if (useEmergencyWait) {
        StrictModeConfig.EMERGENCY_FORGOT_PIN_WAIT_SECONDS
    } else {
        StrictModeConfig.MINDFUL_WAIT_SECONDS
    }

    var secondsRemaining by remember(actionDescription, useEmergencyWait, effectiveMethod) {
        mutableIntStateOf(waitSecondsTotal)
    }

    val needsCountdown = effectiveMethod == StrictUnlockMethod.WAIT_DELAY || useEmergencyWait
    LaunchedEffect(actionDescription, useEmergencyWait, effectiveMethod) {
        if (!needsCountdown) return@LaunchedEffect
        secondsRemaining = waitSecondsTotal
        while (secondsRemaining > 0) {
            delay(1_000L)
            secondsRemaining--
        }
    }

    var pinInput by remember(actionDescription) { mutableStateOf("") }
    var pinError by remember(actionDescription) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Strict Mode Guard",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "Requested action: $actionDescription",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }

                if (needsCountdown) {
                    Text(
                        text = if (useEmergencyWait) {
                            "Emergency PIN reset bypass active. Wait ${waitSecondsTotal}s before continuing."
                        } else {
                            "Take a brief mindful pause before weakening your focus boundaries."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val progress = 1f - (secondsRemaining.toFloat() / waitSecondsTotal.coerceAtLeast(1).toFloat())
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )

                    Text(
                        text = if (secondsRemaining > 0) {
                            "Unlock available in ${secondsRemaining}s"
                        } else {
                            "Wait complete — you can confirm below or stay focused."
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Enter your 4-digit Strict Mode PIN to continue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }.take(StrictPinHelper.PIN_LENGTH)
                            pinInput = filtered
                            pinError = null
                        },
                        label = { Text("4-Digit PIN") },
                        singleLine = true,
                        isError = pinError != null,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Text(
                            text = pinError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    TextButton(
                        onClick = { useEmergencyWait = true },
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Text("Forgot PIN? Use 60s mindful wait")
                    }
                }
            }
        },
        confirmButton = {
            if (needsCountdown) {
                Button(
                    onClick = onUnlockConfirmed,
                    enabled = secondsRemaining == 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    )
                ) {
                    Text(if (secondsRemaining > 0) "Wait (${secondsRemaining}s)" else "Continue")
                }
            } else {
                Button(
                    onClick = {
                        if (!StrictPinHelper.isValidPinFormat(pinInput)) {
                            pinError = "Enter all 4 digits"
                        } else if (onVerifyPin(pinInput)) {
                            onUnlockConfirmed()
                        } else {
                            pinError = "Incorrect PIN"
                            pinInput = ""
                        }
                    },
                    enabled = pinInput.length == StrictPinHelper.PIN_LENGTH
                ) {
                    Text("Verify")
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Stay Focused")
            }
        }
    )
}

/**
 * Prompts the user to create a local 4-digit Strict Mode PIN.
 */
@Composable
fun SetupStrictPinDialog(
    onSavePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Set 4-Digit Strict PIN",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Stored securely offline via salted SHA-256 on this device only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        pin = raw.filter { it.isDigit() }.take(StrictPinHelper.PIN_LENGTH)
                        errorText = null
                    },
                    label = { Text("Enter 4-digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { raw ->
                        confirmPin = raw.filter { it.isDigit() }.take(StrictPinHelper.PIN_LENGTH)
                        errorText = null
                    },
                    label = { Text("Confirm 4-digit PIN") },
                    singleLine = true,
                    isError = errorText != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        !StrictPinHelper.isValidPinFormat(pin) -> errorText = "PIN must be 4 digits"
                        pin != confirmPin -> errorText = "PINs do not match"
                        else -> onSavePin(pin)
                    }
                },
                enabled = pin.length == StrictPinHelper.PIN_LENGTH && confirmPin.length == StrictPinHelper.PIN_LENGTH
            ) {
                Text("Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Lets the user start a custom-length Deep Focus Timer sprint (5 to 180 minutes).
 */
@Composable
fun CustomFocusDurationDialog(
    onStartMinutes: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var minutesInput by remember { mutableStateOf("45") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Custom Focus Timer",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose any session length between 5 and 180 minutes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { raw ->
                        minutesInput = raw.filter { it.isDigit() }.take(3)
                        errorText = null
                    },
                    label = { Text("Duration (minutes)") },
                    singleLine = true,
                    isError = errorText != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = minutesInput.toIntOrNull()
                    if (value == null || value !in 5..180) {
                        errorText = "Enter 5 to 180 minutes"
                    } else {
                        onStartMinutes(value)
                    }
                }
            ) {
                Text("Start Focus")
            }
        },
        dismissButton = {
            Row {
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
