package com.sanketbotre.focusguard.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sanketbotre.focusguard.R
import com.sanketbotre.focusguard.data.DailyAllowanceState
import com.sanketbotre.focusguard.data.HabitDurationFormatter
import com.sanketbotre.focusguard.ui.theme.focusSemanticColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MindfulAllowanceCard(
    allowanceState: DailyAllowanceState,
    onSelectLimitMinutes: (Int) -> Unit,
    onStrictInFocusSessionChange: (Boolean) -> Unit,
    onResetUsageToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = focusSemanticColors()
    val remainingMs = allowanceState.remainingMs()

    val badgeText = when {
        !allowanceState.isEnabled -> "STRICT (0m)"
        remainingMs > 0L -> "${HabitDurationFormatter.formatCompactRemaining(remainingMs)} LEFT"
        else -> "USED UP"
    }
    val badgeBg = when {
        !allowanceState.isEnabled -> MaterialTheme.colorScheme.secondaryContainer
        remainingMs > 0L -> semantic.successBg
        else -> semantic.warningBg
    }
    val badgeFg = when {
        !allowanceState.isEnabled -> MaterialTheme.colorScheme.onSecondaryContainer
        remainingMs > 0L -> semantic.successFg
        else -> semantic.warningFg
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(11.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_shield_tile),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.allowance_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeBg
                        ) {
                            Text(
                                text = badgeText,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.allowance_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DailyAllowanceState.PRESET_MINUTES.forEach { preset ->
                    val label = if (preset == 0) "Strict" else "${preset}m"
                    SelectableOptionChip(
                        label = label,
                        selected = allowanceState.dailyLimitMinutes == preset,
                        onClick = { onSelectLimitMinutes(preset) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            AnimatedVisibility(visible = allowanceState.isEnabled) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Used today: ${HabitDurationFormatter.formatSecondsAsDuration(allowanceState.usedMsToday)} / ${allowanceState.dailyLimitMinutes}m",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (allowanceState.usedMsToday > 0L) {
                            TextButton(onClick = onResetUsageToday) {
                                Text("Reset Quota")
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { allowanceState.progressFractionUsed() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Enforce 0m strict block during Deep Focus Timer",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        )
                        Switch(
                            checked = allowanceState.enforceStrictInFocusSession,
                            onCheckedChange = onStrictInFocusSessionChange
                        )
                    }
                }
            }
        }
    }
}
