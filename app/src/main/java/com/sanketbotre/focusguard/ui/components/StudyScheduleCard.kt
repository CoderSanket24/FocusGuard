package com.sanketbotre.focusguard.ui.components

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sanketbotre.focusguard.R
import com.sanketbotre.focusguard.data.StudySchedule
import com.sanketbotre.focusguard.ui.theme.focusSemanticColors
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private data class SchedulePreset(
    val label: String,
    val start: LocalTime,
    val end: LocalTime
)

private val SCHEDULE_PRESETS = listOf(
    SchedulePreset("Morning", LocalTime.of(6, 0), LocalTime.of(11, 0)),
    SchedulePreset("Workday", LocalTime.of(9, 0), LocalTime.of(18, 0)),
    SchedulePreset("Evening", LocalTime.of(18, 0), LocalTime.of(23, 0))
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyScheduleCard(
    schedule: StudySchedule,
    isWithinSchedule: Boolean,
    onScheduleEnabledChange: (Boolean) -> Unit,
    onTimesChanged: (LocalTime, LocalTime) -> Unit,
    onDaysChanged: (Set<DayOfWeek>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    val semantic = focusSemanticColors()

    val badgeText = when {
        !schedule.enabled -> "ALWAYS ON"
        isWithinSchedule -> "IN FOCUS"
        else -> "OUTSIDE HOURS"
    }
    val badgeBg = when {
        !schedule.enabled -> MaterialTheme.colorScheme.secondaryContainer
        isWithinSchedule -> semantic.successBg
        else -> semantic.warningBg
    }
    val badgeFg = when {
        !schedule.enabled -> MaterialTheme.colorScheme.onSecondaryContainer
        isWithinSchedule -> semantic.successFg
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(11.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_schedule),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.schedule_title),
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
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.schedule_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Switch(
                    checked = schedule.enabled,
                    onCheckedChange = onScheduleEnabledChange
                )
            }

            AnimatedVisibility(visible = schedule.enabled) {
                Column {
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SCHEDULE_PRESETS.forEach { preset ->
                            val isSelected =
                                schedule.startTime == preset.start && schedule.endTime == preset.end
                            SelectableOptionChip(
                                label = preset.label,
                                selected = isSelected,
                                onClick = { onTimesChanged(preset.start, preset.end) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "ACTIVE DAYS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SelectableOptionChip(
                            label = "Every Day",
                            selected = schedule.isDaily,
                            onClick = { onDaysChanged(StudySchedule.ALL_DAYS) },
                            modifier = Modifier.weight(1f)
                        )
                        SelectableOptionChip(
                            label = "Weekdays",
                            selected = schedule.isWeekdaysOnly,
                            onClick = { onDaysChanged(StudySchedule.WEEKDAYS) },
                            modifier = Modifier.weight(1f)
                        )
                        SelectableOptionChip(
                            label = "Weekends",
                            selected = schedule.isWeekendsOnly,
                            onClick = { onDaysChanged(StudySchedule.WEEKENDS) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DayOfWeek.entries.forEach { day ->
                            val isDaySelected = day in schedule.activeDays
                            SelectableOptionChip(
                                label = day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                selected = isDaySelected,
                                onClick = {
                                    val nextDays = if (isDaySelected) {
                                        schedule.activeDays - day
                                    } else {
                                        schedule.activeDays + day
                                    }
                                    if (nextDays.isNotEmpty()) {
                                        onDaysChanged(nextDays)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TimeSelectorTile(
                            label = "START TIME",
                            formattedTime = schedule.startTime.format(timeFormatter),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        onTimesChanged(LocalTime.of(hour, minute), schedule.endTime)
                                    },
                                    schedule.startTime.hour,
                                    schedule.startTime.minute,
                                    DateFormat.is24HourFormat(context)
                                ).show()
                            }
                        )
                        TimeSelectorTile(
                            label = "END TIME",
                            formattedTime = schedule.endTime.format(timeFormatter),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        onTimesChanged(schedule.startTime, LocalTime.of(hour, minute))
                                    },
                                    schedule.endTime.hour,
                                    schedule.endTime.minute,
                                    DateFormat.is24HourFormat(context)
                                ).show()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Active window: ${schedule.formatWindow()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeSelectorTile(
    label: String,
    formattedTime: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
