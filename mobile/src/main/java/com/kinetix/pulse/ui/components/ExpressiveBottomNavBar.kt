package com.kinetix.pulse.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinetix.pulse.ui.MobileTab
import com.kinetix.pulse.ui.rememberYskHaptics

private data class NavTabItem(
    val tab: MobileTab,
    val label: String,
    val icon: ImageVector
)

private val NAV_TAB_ITEMS = listOf(
    NavTabItem(MobileTab.HOME, "Home", Icons.Rounded.Home),
    NavTabItem(MobileTab.WORKOUTS, "Workouts", Icons.Rounded.FitnessCenter),
    NavTabItem(MobileTab.PROGRESS, "Progress", Icons.Rounded.Insights),
    NavTabItem(MobileTab.SETTINGS, "Settings", Icons.Rounded.Settings)
)

/**
 * Expressive animated bottom navigation bar with:
 * - Smooth spring-gliding highlight pill that tracks the selected tab
 * - Exact equal-width slot geometry so every icon, label, and highlight stays dead-center
 * - Crisp Pixel haptic feedback on every tab selection
 */
@Composable
fun ExpressiveBottomNavBar(
    selectedTab: MobileTab,
    onSelectTab: (MobileTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberYskHaptics()
    val selectedIndex = NAV_TAB_ITEMS.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .height(58.dp)
            ) {
                val itemCount = NAV_TAB_ITEMS.size
                val slotWidth = maxWidth / itemCount
                val pillHorizontalInset = 3.dp
                val pillWidth = (slotWidth - pillHorizontalInset * 2).coerceAtLeast(0.dp)

                val indicatorOffsetX by animateDpAsState(
                    targetValue = slotWidth * selectedIndex + pillHorizontalInset,
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = 440f
                    ),
                    label = "bottom_nav_pill_slide"
                )

                // Gliding highlight pill sitting dead-center behind the active tab
                Surface(
                    modifier = Modifier
                        .offset(x = indicatorOffsetX)
                        .width(pillWidth)
                        .fillMaxHeight()
                        .align(Alignment.CenterStart),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                    )
                ) {}

                // Equal-width interactive tab slots centered perfectly inside the pill geometry
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NAV_TAB_ITEMS.forEach { item ->
                        val isSelected = item.tab == selectedTab
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.10f else 1.0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "nav_icon_scale_${item.tab.name}"
                        )
                        val iconTint by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(180),
                            label = "nav_icon_tint_${item.tab.name}"
                        )
                        val labelColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(180),
                            label = "nav_label_color_${item.tab.name}"
                        )

                        val interactionSource = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .width(slotWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(20.dp))
                                .semantics { selected = isSelected }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab
                                ) {
                                    if (!isSelected) {
                                        haptics.tabSelect()
                                        onSelectTab(item.tab)
                                    } else {
                                        haptics.tick()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = iconTint,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = labelColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
