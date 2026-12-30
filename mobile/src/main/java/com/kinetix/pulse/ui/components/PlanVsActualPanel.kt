package com.kinetix.pulse.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kinetix.pulse.ui.DayPlanVsActual
import com.kinetix.pulse.ui.ExpressiveModeColors
import com.kinetix.pulse.ui.TodayPlanOutcome
import com.kinetix.pulse.ui.rememberYskHaptics
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val AchievedBg = Color(0xFF133A27)
private val AchievedBorder = Color(0xFF39B97A)
private val AchievedText = Color(0xFFD6FDE6)
private val AchievedAccent = Color(0xFF5EE89D)

private val MissedBg = Color(0xFF3D191B)
private val MissedBorder = Color(0xFFE57373)
private val MissedText = Color(0xFFFFDAD6)
private val MissedAccent = Color(0xFFFF8A80)

private val InProgressBg = Color(0xFF3A2C12)
private val InProgressBorder = Color(0xFFFFB74D)
private val InProgressText = Color(0xFFFFE0B2)

private val HEADER_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
private val SHORT_MONTH_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

/**
 * Reusable Planned vs Actual comparison panel showing:
 * - Planned workout + Planned Calories (kcal)
 * - Actual workout + Actual Calories (kcal)
 * - Calorie target progress bar (Actual / Planned kcal + %)
 * - Explicit Achieved / Bonus Done / In Progress / Missed / Upcoming / Rest Day / Not Achieved badge
 */
@Composable
fun PlanVsActualPanel(
    item: DayPlanVsActual,
    accent: Color,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    overrideActualDetail: String? = null,
    showJumpToToday: Boolean = false,
    onJumpToToday: (() -> Unit)? = null
) {
    val haptics = rememberYskHaptics()
    val isAchieved = item.outcome == TodayPlanOutcome.ACHIEVED || item.outcome == TodayPlanOutcome.BONUS_ACHIEVED
    val isNegative = item.outcome == TodayPlanOutcome.NOT_ACHIEVED || item.outcome == TodayPlanOutcome.MISSED

    val badgeBg = when (item.outcome) {
        TodayPlanOutcome.ACHIEVED, TodayPlanOutcome.BONUS_ACHIEVED -> AchievedBg
        TodayPlanOutcome.IN_PROGRESS -> InProgressBg
        TodayPlanOutcome.REST_DAY, TodayPlanOutcome.UPCOMING -> MaterialTheme.colorScheme.surfaceContainerHighest
        TodayPlanOutcome.NOT_ACHIEVED, TodayPlanOutcome.MISSED -> MissedBg
    }
    val badgeBorder = when (item.outcome) {
        TodayPlanOutcome.ACHIEVED, TodayPlanOutcome.BONUS_ACHIEVED -> AchievedBorder.copy(alpha = 0.7f)
        TodayPlanOutcome.IN_PROGRESS -> InProgressBorder.copy(alpha = 0.65f)
        TodayPlanOutcome.REST_DAY, TodayPlanOutcome.UPCOMING -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        TodayPlanOutcome.NOT_ACHIEVED, TodayPlanOutcome.MISSED -> MissedBorder.copy(alpha = 0.55f)
    }
    val badgeTextColor = when (item.outcome) {
        TodayPlanOutcome.ACHIEVED, TodayPlanOutcome.BONUS_ACHIEVED -> AchievedText
        TodayPlanOutcome.IN_PROGRESS -> InProgressText
        TodayPlanOutcome.REST_DAY, TodayPlanOutcome.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant
        TodayPlanOutcome.NOT_ACHIEVED, TodayPlanOutcome.MISSED -> MissedText
    }

    val dayHeading = when (item.date) {
        today -> "TODAY · ${item.date.format(SHORT_MONTH_DAY_FMT).uppercase(Locale.getDefault())}"
        today.minusDays(1) -> "YESTERDAY · ${item.date.format(SHORT_MONTH_DAY_FMT).uppercase(Locale.getDefault())}"
        today.plusDays(1) -> "TOMORROW · ${item.date.format(SHORT_MONTH_DAY_FMT).uppercase(Locale.getDefault())}"
        else -> item.date.format(HEADER_DATE_FMT).uppercase(Locale.getDefault())
    }

    val calTargetRatio = when {
        item.plannedCalories > 0 -> (item.actualCalories.toFloat() / item.plannedCalories.toFloat()).coerceIn(0f, 1f)
        item.actualCalories > 0 -> 1f
        else -> 0f
    }
    val animatedCalProgress by animateFloatAsState(
        targetValue = calTargetRatio,
        animationSpec = tween(360),
        label = "plan_vs_actual_kcal"
    )
    val calPercent = if (item.plannedCalories > 0) {
        ((item.actualCalories.toDouble() / item.plannedCalories.toDouble()) * 100.0).roundToInt()
    } else 0

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Day label + optional "Today" reset + Achieved/Not Achieved/Missed badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = dayHeading,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (showJumpToToday && onJumpToToday != null) {
                        Surface(
                            onClick = {
                                haptics.tabSelect()
                                onJumpToToday()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f))
                        ) {
                            Text(
                                text = "↩ Today",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    border = BorderStroke(1.dp, badgeBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isAchieved) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = AchievedAccent,
                                modifier = Modifier.size(13.dp)
                            )
                        } else if (isNegative) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = MissedAccent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = item.statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeTextColor
                        )
                    }
                }
            }

            // 2-Column Planned vs Actual Workouts & Calories
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                // PLANNED column
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "PLANNED",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                    Text(
                        text = item.plannedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (item.plannedCalories > 0) "~${item.plannedCalories} kcal target" else "Rest · 0 kcal",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (item.plannedCalories > 0) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.plannedSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(68.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                )

                // ACTUAL column
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (item.date == today) "ACTUAL TODAY" else "ACTUAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isAchieved -> AchievedAccent
                            item.hasAnyActivity -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = item.actualTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isAchieved -> AchievedAccent
                            item.hasAnyActivity -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.actualCalories} kcal burned",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            item.actualCalories >= item.plannedCalories && item.actualCalories > 0 -> AchievedAccent
                            item.actualCalories > 0 -> ExpressiveModeColors.OnlyCardio
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = overrideActualDetail ?: item.actualDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Calorie Target Comparison Bar
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
            )

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (isAchieved || (item.plannedCalories > 0 && item.actualCalories >= item.plannedCalories)) {
                                AchievedAccent
                            } else {
                                ExpressiveModeColors.OnlyCardio
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Calorie Goal",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = when {
                            item.plannedCalories > 0 -> "${item.actualCalories} / ${item.plannedCalories} kcal ($calPercent%)"
                            item.actualCalories > 0 -> "${item.actualCalories} kcal bonus"
                            else -> "Recovery day"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            item.plannedCalories > 0 && item.actualCalories >= item.plannedCalories -> AchievedAccent
                            item.plannedCalories == 0 && item.actualCalories > 0 -> AchievedAccent
                            item.actualCalories > 0 -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedCalProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    strokeCap = StrokeCap.Round,
                    color = when {
                        item.plannedCalories > 0 && item.actualCalories >= item.plannedCalories -> AchievedAccent
                        item.plannedCalories == 0 && item.actualCalories > 0 -> AchievedAccent
                        else -> MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        }
    }
}
