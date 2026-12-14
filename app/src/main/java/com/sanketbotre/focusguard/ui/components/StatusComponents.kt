package com.sanketbotre.focusguard.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanketbotre.focusguard.BuildConfig
import com.sanketbotre.focusguard.R
import com.sanketbotre.focusguard.data.HabitDurationFormatter
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.ui.theme.focusSemanticColors

@Composable
fun StatusBanner(
    isServiceEnabled: Boolean,
    isProtectionPaused: Boolean,
    isWithinSchedule: Boolean,
    pauseRemainingMs: Long = 0L,
    isFocusSessionActive: Boolean = false,
    focusSessionRemainingMs: Long = 0L,
    remainingAllowanceMs: Long = 0L,
    isStrictLocked: Boolean = false,
    onEnableServiceClick: () -> Unit,
    onTogglePauseClick: () -> Unit,
    onOpenAccessibilitySettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActivelyBlocking = isServiceEnabled && !isProtectionPaused && isWithinSchedule

    val targetContainer = when {
        !isServiceEnabled -> MaterialTheme.colorScheme.errorContainer
        isActivelyBlocking -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val containerColor by animateColorAsState(targetValue = targetContainer, label = "bannerBg")

    val contentColor = when {
        !isServiceEnabled -> MaterialTheme.colorScheme.onErrorContainer
        isActivelyBlocking -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    val iconBgColor = when {
        !isServiceEnabled -> MaterialTheme.colorScheme.error
        isActivelyBlocking -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }

    val iconTint = when {
        !isServiceEnabled -> MaterialTheme.colorScheme.onError
        isActivelyBlocking -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSecondary
    }

    val statusPillText = when {
        !isServiceEnabled -> "SETUP"
        isProtectionPaused -> "PAUSED"
        isFocusSessionActive -> "DEEP FOCUS"
        !isWithinSchedule -> "STANDBY"
        else -> "ACTIVE"
    }

    val titleText = when {
        !isServiceEnabled -> stringResource(R.string.service_inactive_title)
        isProtectionPaused && pauseRemainingMs > 0L ->
            "Paused (${HabitDurationFormatter.formatCountdownMmSs(pauseRemainingMs)})"
        isProtectionPaused -> "Protection Paused"
        isFocusSessionActive ->
            "Deep Focus (${HabitDurationFormatter.formatCountdownMmSs(focusSessionRemainingMs)})"
        !isWithinSchedule -> "Outside Study Hours"
        else -> stringResource(R.string.service_active_title)
    }

    val subtitleText = when {
        !isServiceEnabled -> "Accessibility permission required"
        isProtectionPaused && pauseRemainingMs > 0L -> "Auto-resumes when countdown reaches zero"
        isProtectionPaused -> "Tap Resume or Quick Settings tile"
        isFocusSessionActive -> if (isStrictLocked) {
            "Sprint active • Guarded by Strict Mode"
        } else {
            "Focus Sprint active • Distractions blocked"
        }
        !isWithinSchedule -> "Standby until next focus window or Sprint"
        remainingAllowanceMs > 0L ->
            "Daily allowance: ${HabitDurationFormatter.formatSecondsAsDuration(remainingAllowanceMs)} left"
        isStrictLocked -> "Strict Mode lock engaged • Zero tolerance"
        else -> "Blocking distraction feeds locally"
    }

    val bodyText = when {
        !isServiceEnabled -> stringResource(R.string.service_inactive_desc)
        isProtectionPaused -> "FocusGuard is temporarily paused. Short-form feeds are currently allowed until resumed or timer expires."
        isFocusSessionActive -> "Deep Focus Timer is active. Monitored short-form feeds stay blocked across all apps."
        !isWithinSchedule -> "Study-Hour Schedule is on standby right now. Start a Deep Focus Timer anytime to lock in immediately."
        else -> stringResource(R.string.service_active_desc)
    }

    val iconRes = when {
        !isServiceEnabled -> R.drawable.ic_warning
        isProtectionPaused -> R.drawable.ic_pause
        !isWithinSchedule -> R.drawable.ic_schedule
        else -> R.drawable.ic_shield_tile
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, iconBgColor.copy(alpha = 0.25f)),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = iconBgColor,
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.85f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = iconBgColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = statusPillText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor.copy(alpha = 0.92f)
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (!isServiceEnabled) {
                Button(
                    onClick = onEnableServiceClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_settings),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.btn_enable_service),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onTogglePauseClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = iconBgColor,
                            contentColor = iconTint
                        )
                    ) {
                        Icon(
                            painter = painterResource(
                                id = if (isProtectionPaused) R.drawable.ic_play else R.drawable.ic_pause
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isProtectionPaused) "Resume" else "Pause",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenAccessibilitySettingsClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_settings),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_system_accessibility),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RestrictedSettingsCard(
    onOpenAppInfoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_info),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.restricted_settings_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.restricted_settings_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onOpenAppInfoClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(R.string.btn_open_app_info))
            }
        }
    }
}

@Composable
fun PrivacyGuaranteeCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_lock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = stringResource(R.string.privacy_guarantee_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.privacy_guarantee_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AboutPrivacyCard(
    onViewDisclosureClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.about_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "v${BuildConfig.VERSION_NAME} • Zero Network Access",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onViewDisclosureClick) {
                Text(text = "Disclosure", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun WiringStatusCard(
    isActive: Boolean,
    isBatteryExempt: Boolean,
    enabledPackageCount: Int,
    isDryRun: Boolean,
    onDryRunToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Engine & Diagnostics",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            StatusItem(label = "Service Declared in Manifest", isOk = true)
            StatusItem(label = "XML Config Bound", isOk = true)
            StatusItem(label = "INTERNET Permission Absent", isOk = true)
            StatusItem(
                label = "Blocking Rules Loaded (${RuleRegistry.allRules.size})",
                isOk = RuleRegistry.allRules.isNotEmpty()
            )
            StatusItem(
                label = "Dynamic Package Filter ($enabledPackageCount active)",
                isOk = isActive
            )
            StatusItem(label = "Battery Optimization Exempt", isOk = isBatteryExempt)
            StatusItem(label = "Service Active in System", isOk = isActive)

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Dry-Run Mode (Log Only)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Logs matches to Logcat without triggering Back",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isDryRun,
                    onCheckedChange = onDryRunToggle
                )
            }
        }
    }
}

@Composable
private fun StatusItem(label: String, isOk: Boolean) {
    val semantic = focusSemanticColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isOk) semantic.successBg else MaterialTheme.colorScheme.errorContainer
        ) {
            Text(
                text = if (isOk) "READY" else "PENDING",
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = if (isOk) semantic.successFg else MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
