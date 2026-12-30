package com.kinetix.pulse.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.kinetix.pulse.R
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WeeklySchedule
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.ui.WearModeAccents
import java.time.LocalDate

/**
 * High-performance Material 3 Expressive launcher for Pixel Watch 4 using TransformingLazyColumn.
 * Highlights today's scheduled workout from WeeklySchedule with local XML vector drawables.
 */
@Composable
fun WearIdleScreen(
    onStartQuickWorkout: (WorkoutMode, UpperBodySplit) -> Unit,
    onStartCustomWorkout: () -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val todayPlan = remember { WeeklySchedule.forDate(LocalDate.now()) }

    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding
        ) {
            item(key = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "YSK Fitness",
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${todayPlan.shortDay}: ${todayPlan.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item(key = "upper_a") {
                val isToday = todayPlan.primaryMode == WorkoutMode.UPPER_BODY &&
                    todayPlan.upperSplit == UpperBodySplit.UPPER_A
                WearModeActionItem(
                    title = if (isToday) "Upper A ★" else "Upper A",
                    subtitle = if (isToday) "Today's Plan · 6 lifts" else "Push & Machines · 6",
                    accent = WearModeAccents.UpperBody,
                    iconRes = R.drawable.ic_wear_fitness,
                    highlighted = isToday,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    onClick = { onStartQuickWorkout(WorkoutMode.UPPER_BODY, UpperBodySplit.UPPER_A) }
                )
            }

            item(key = "upper_b") {
                val isToday = todayPlan.primaryMode == WorkoutMode.UPPER_BODY &&
                    todayPlan.upperSplit == UpperBodySplit.UPPER_B
                WearModeActionItem(
                    title = if (isToday) "Upper B ★" else "Upper B",
                    subtitle = if (isToday) "Today's Plan · 6 lifts" else "Pull & DB Arms · 6",
                    accent = WearModeAccents.UpperBody,
                    iconRes = R.drawable.ic_wear_fitness,
                    highlighted = isToday,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    onClick = { onStartQuickWorkout(WorkoutMode.UPPER_BODY, UpperBodySplit.UPPER_B) }
                )
            }

            item(key = "lower") {
                val isToday = todayPlan.primaryMode == WorkoutMode.LOWER_BODY
                WearModeActionItem(
                    title = if (isToday) "Lower Body ★" else "Lower Body",
                    subtitle = if (isToday) "Today's Plan · 4 lifts" else "1-tap sets · 4 lifts",
                    accent = WearModeAccents.LowerBody,
                    iconRes = R.drawable.ic_wear_fitness,
                    highlighted = isToday,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    onClick = { onStartQuickWorkout(WorkoutMode.LOWER_BODY, UpperBodySplit.UPPER_A) }
                )
            }

            item(key = "cardio") {
                val isToday = todayPlan.primaryMode == WorkoutMode.ONLY_CARDIO
                WearModeActionItem(
                    title = if (isToday) "Cardio + Ropes ★" else "Cardio + Ropes",
                    subtitle = if (isToday) "Today's Plan · 35m + Ropes" else "35m (2+30+3) + Ropes",
                    accent = WearModeAccents.OnlyCardio,
                    iconRes = R.drawable.ic_wear_run,
                    highlighted = isToday,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    onClick = { onStartQuickWorkout(WorkoutMode.ONLY_CARDIO, UpperBodySplit.UPPER_A) }
                )
            }

            item(key = "swim") {
                val isToday = todayPlan.secondaryMode == WorkoutMode.CARDIO_SWIMMING ||
                    todayPlan.primaryMode == WorkoutMode.CARDIO_SWIMMING
                WearModeActionItem(
                    title = if (isToday) "Swimming ★" else "Swimming",
                    subtitle = if (isToday) "Today's Option · 25m" else "25m pool · Water Lock",
                    accent = WearModeAccents.Swimming,
                    iconRes = R.drawable.ic_wear_pool,
                    highlighted = isToday,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    onClick = { onStartQuickWorkout(WorkoutMode.CARDIO_SWIMMING, UpperBodySplit.UPPER_A) }
                )
            }

            item(key = "custom_freestyle") {
                WearModeActionItem(
                    title = "Custom / Freestyle",
                    subtitle = "Pick any exercise next",
                    accent = Color(0xFF56CCF2),
                    iconRes = R.drawable.ic_wear_swap,
                    highlighted = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    onClick = onStartCustomWorkout
                )
            }
        }
    }
}

@Composable
private fun WearModeActionItem(
    title: String,
    subtitle: String,
    accent: Color,
    @DrawableRes iconRes: Int,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    transformation: SurfaceTransformation,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        transformation = transformation,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (highlighted) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            contentColor = if (highlighted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            secondaryContentColor = if (highlighted) {
                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            iconColor = if (highlighted) MaterialTheme.colorScheme.primary else accent
        ),
        icon = {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = title,
                modifier = Modifier.size(20.dp)
            )
        },
        label = {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        secondaryLabel = {
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}
