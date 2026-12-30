package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.ui.ExpressiveModeColors
import com.kinetix.pulse.ui.KinetixMobileUiState
import com.kinetix.pulse.ui.components.WorkoutDayAnatomyDialog
import com.kinetix.pulse.ui.rememberYskHaptics

/**
 * Dedicated Workouts Tab:
 * Clean, editorial full-width workout cards with direct Upper A / Upper B quick-launch pills,
 * schedule tags, live completion state, and 1-tap studio 3D muscle map inspection for every workout.
 */
@Composable
fun WorkoutsScreen(
    uiState: KinetixMobileUiState,
    contentPadding: PaddingValues,
    onSelectMode: (WorkoutMode, UpperBodySplit?) -> Unit,
    onOpenCustomWorkout: () -> Unit,
    onResumeActiveWorkout: () -> Unit
) {
    val haptics = rememberYskHaptics()
    var anatomyDialogTarget by remember { mutableStateOf<Pair<WorkoutMode, UpperBodySplit>?>(null) }
    val todayPlan = uiState.todaySchedulePlan
    val recommendedSplit = uiState.recommendedUpperSplit
    val (upperDone, upperTotal) = remember(uiState.allExercises, uiState.completedSetsToday, recommendedSplit) {
        uiState.completedExerciseCountForModeToday(WorkoutMode.UPPER_BODY)
    }
    val (lowerDone, lowerTotal) = remember(uiState.allExercises, uiState.completedSetsToday) {
        uiState.completedExerciseCountForModeToday(WorkoutMode.LOWER_BODY)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 14.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // Editorial Header
        item(key = "workouts_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "TRAINING LIBRARY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Workouts",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = if (todayPlan.isRestDay) "Rest Day" else "Today · ${todayPlan.compactLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (todayPlan.isRestDay) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Active Workout Resume Banner (if user backed out mid-session)
        if (uiState.activePlan != null || uiState.liveTelemetry != null) {
            item(key = "active_resume", contentType = "banner") {
                ActiveWorkoutResumeBanner(
                    modeName = (uiState.activePlan?.mode ?: uiState.liveTelemetry?.mode)?.displayName.orEmpty(),
                    onResume = onResumeActiveWorkout
                )
            }
        }

        // 1. Upper Body Card (with 1-tap Upper A & Upper B quick split pills)
        item(key = "card_upper_body", contentType = "workout_card") {
            val isDoneToday = WorkoutMode.UPPER_BODY in uiState.completedModesToday
            val isScheduledToday = todayPlan.primaryMode == WorkoutMode.UPPER_BODY
            UpperBodyWorkoutCard(
                recommendedSplit = recommendedSplit,
                completedCount = upperDone,
                totalCount = upperTotal,
                isCompletedToday = isDoneToday,
                isScheduledToday = isScheduledToday,
                onOpenSplit = { split ->
                    haptics.tap()
                    onSelectMode(WorkoutMode.UPPER_BODY, split)
                },
                onOpenAnatomy = {
                    haptics.tap()
                    anatomyDialogTarget = Pair(WorkoutMode.UPPER_BODY, recommendedSplit)
                }
            )
        }

        // 2. Lower Body Card
        item(key = "card_lower_body", contentType = "workout_card") {
            val isDoneToday = WorkoutMode.LOWER_BODY in uiState.completedModesToday
            val isScheduledToday = todayPlan.primaryMode == WorkoutMode.LOWER_BODY
            ModernWorkoutCard(
                title = "Lower Body",
                scheduleTag = "Tue · Fri",
                subtitle = "4 leg machines + Seated Ab Crunch · 5 lifts",
                metaLine = when {
                    isDoneToday -> "Completed today"
                    lowerDone > 0 -> "$lowerDone/$lowerTotal exercises done today"
                    else -> "1-tap sets on Pixel Watch"
                },
                accent = ExpressiveModeColors.LowerBody,
                icon = Icons.Rounded.FitnessCenter,
                isCompletedToday = isDoneToday,
                isScheduledToday = isScheduledToday,
                onClick = {
                    haptics.tap()
                    onSelectMode(WorkoutMode.LOWER_BODY, null)
                },
                onOpenAnatomy = {
                    haptics.tap()
                    anatomyDialogTarget = Pair(WorkoutMode.LOWER_BODY, UpperBodySplit.UPPER_A)
                }
            )
        }

        // 3. Cardio + Battle Ropes Card
        item(key = "card_cardio_ropes", contentType = "workout_card") {
            val isDoneToday = WorkoutMode.ONLY_CARDIO in uiState.completedModesToday
            val isScheduledToday = todayPlan.primaryMode == WorkoutMode.ONLY_CARDIO
            ModernWorkoutCard(
                title = "Cardio + Battle Ropes",
                scheduleTag = "Wed",
                subtitle = "35m incline walk + HIIT ropes + opt. Ab Crunch",
                metaLine = if (isDoneToday) "Completed today" else "Configurable warm-up, walk & cool-down",
                accent = ExpressiveModeColors.OnlyCardio,
                icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                isCompletedToday = isDoneToday,
                isScheduledToday = isScheduledToday,
                onClick = {
                    haptics.tap()
                    onSelectMode(WorkoutMode.ONLY_CARDIO, null)
                },
                onOpenAnatomy = {
                    haptics.tap()
                    anatomyDialogTarget = Pair(WorkoutMode.ONLY_CARDIO, UpperBodySplit.UPPER_A)
                }
            )
        }

        // 4. Swimming Card
        item(key = "card_swimming", contentType = "workout_card") {
            val isDoneToday = WorkoutMode.CARDIO_SWIMMING in uiState.completedModesToday
            val isScheduledToday = todayPlan.secondaryMode == WorkoutMode.CARDIO_SWIMMING
            ModernWorkoutCard(
                title = "Swimming",
                scheduleTag = "Wed Option",
                subtitle = "25m pool laps · Wear Health Services",
                metaLine = if (isDoneToday) "Completed today" else "Auto Water Lock on Pixel Watch",
                accent = ExpressiveModeColors.Swimming,
                icon = Icons.Rounded.Pool,
                isCompletedToday = isDoneToday,
                isScheduledToday = isScheduledToday,
                onClick = {
                    haptics.tap()
                    onSelectMode(WorkoutMode.CARDIO_SWIMMING, null)
                },
                onOpenAnatomy = {
                    haptics.tap()
                    anatomyDialogTarget = Pair(WorkoutMode.CARDIO_SWIMMING, UpperBodySplit.UPPER_A)
                }
            )
        }

        // 5. Custom / Freestyle Workout Card
        item(key = "card_custom_freestyle", contentType = "workout_card") {
            ModernWorkoutCard(
                title = "Custom / Freestyle",
                scheduleTag = "Anytime",
                subtitle = "Mix any lifts, treadmill or ropes — pick next as you go",
                metaLine = "Build your own or start open picker",
                accent = Color(0xFF56CCF2),
                icon = Icons.Rounded.Shuffle,
                isCompletedToday = false,
                isScheduledToday = false,
                onClick = {
                    haptics.tap()
                    onOpenCustomWorkout()
                },
                onOpenAnatomy = null
            )
        }

        // Quiet Weekly Split Reference Pill
        item(key = "split_footer", contentType = "footer") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "WEEKLY ROTATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Mon Upper A  ·  Tue Lower  ·  Wed Cardio / Swim  ·  Thu Upper B  ·  Fri Lower",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.background)
                .align(Alignment.TopCenter)
        )
    }

    anatomyDialogTarget?.let { (targetMode, initialSplit) ->
        WorkoutDayAnatomyDialog(
            mode = targetMode,
            initialUpperSplit = initialSplit,
            allowSplitToggle = targetMode == WorkoutMode.UPPER_BODY,
            onDismiss = { anatomyDialogTarget = null }
        )
    }
}

@Composable
private fun UpperBodyWorkoutCard(
    recommendedSplit: UpperBodySplit,
    completedCount: Int,
    totalCount: Int,
    isCompletedToday: Boolean,
    isScheduledToday: Boolean,
    onOpenSplit: (UpperBodySplit) -> Unit,
    onOpenAnatomy: () -> Unit
) {
    val accent = ExpressiveModeColors.UpperBody
    val baseColor = MaterialTheme.colorScheme.surfaceContainer
    val borderColor = if (isScheduledToday || isCompletedToday) {
        accent.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
    }

    Card(
        onClick = { onOpenSplit(recommendedSplit) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = baseColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isScheduledToday) 0.14f else 0.08f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FitnessCenter,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Upper Body",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                ScheduleTagChip(
                                    label = "Mon · Thu",
                                    highlighted = isScheduledToday,
                                    accent = accent
                                )
                            }
                            Text(
                                text = when {
                                    isCompletedToday -> "Completed today"
                                    completedCount > 0 -> "$completedCount/$totalCount exercises done · 6-lift split"
                                    else -> "6-lift hypertrophy splits · Manual set tracking"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isCompletedToday) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Completed today",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onOpenAnatomy,
                            modifier = Modifier.size(34.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.75f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Muscles worked in Upper Body",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Direct 1-tap Upper A & Upper B launch pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UpperSplitQuickTile(
                        title = "Upper A",
                        subtitle = "Chest · Lats · Shoulders",
                        isRecommended = recommendedSplit == UpperBodySplit.UPPER_A,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenSplit(UpperBodySplit.UPPER_A) }
                    )
                    UpperSplitQuickTile(
                        title = "Upper B",
                        subtitle = "Back · Rear Delts · Arms",
                        isRecommended = recommendedSplit == UpperBodySplit.UPPER_B,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenSplit(UpperBodySplit.UPPER_B) }
                    )
                }
            }
        }
    }
}

@Composable
private fun UpperSplitQuickTile(
    title: String,
    subtitle: String,
    isRecommended: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (isRecommended) {
            accent.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (isRecommended) BorderStroke(1.dp, accent.copy(alpha = 0.45f)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isRecommended) "$title ★" else title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isRecommended) accent else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = if (isRecommended) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ModernWorkoutCard(
    title: String,
    scheduleTag: String,
    subtitle: String,
    metaLine: String,
    accent: Color,
    icon: ImageVector,
    isCompletedToday: Boolean,
    isScheduledToday: Boolean,
    onClick: () -> Unit,
    onOpenAnatomy: (() -> Unit)?
) {
    val borderColor = if (isScheduledToday || isCompletedToday) {
        accent.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isScheduledToday) 0.14f else 0.08f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(23.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ScheduleTagChip(
                                label = scheduleTag,
                                highlighted = isScheduledToday,
                                accent = accent
                            )
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCompletedToday) MaterialTheme.colorScheme.primary else accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isCompletedToday) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Completed today",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (onOpenAnatomy != null) {
                        FilledTonalIconButton(
                            onClick = onOpenAnatomy,
                            modifier = Modifier.size(34.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.75f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Muscles worked in $title",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleTagChip(
    label: String,
    highlighted: Boolean,
    accent: Color
) {
    Surface(
        shape = CircleShape,
        color = if (highlighted) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
internal fun ActiveWorkoutResumeBanner(
    modeName: String,
    onResume: () -> Unit
) {
    Card(
        onClick = onResume,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Column {
                    Text(
                        text = "Live · $modeName",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap to return to active tracking",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                    )
                }
            }
            Text(
                text = "Resume →",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
