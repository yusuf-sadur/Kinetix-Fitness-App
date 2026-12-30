package com.kinetix.pulse.tile

import android.graphics.Color
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.Chip
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.tiles.SuspendingTileService
import com.kinetix.pulse.MainActivity

/**
 * Horologist-powered Wear OS Quick-Launch Tile for Google Pixel Watch 4.
 */
@OptIn(ExperimentalHorologistApi::class)
class KinetixTileService : SuspendingTileService() {

    override suspend fun resourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ResourceBuilders.Resources {
        return ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .build()
    }

    override suspend fun tileRequest(
        requestParams: RequestBuilders.TileRequest
    ): TileBuilders.Tile {
        val launchMainAction = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .build()
            )
            .build()

        val clickable = ModifiersBuilders.Clickable.Builder()
            .setId("launch_kinetix")
            .setOnClick(launchMainAction)
            .build()

        val chipColors = ChipColors(
            argb(Color.parseColor("#1D1719")),
            argb(Color.parseColor("#FF5A66"))
        )

        val primaryChip = Chip.Builder(this, clickable, requestParams.deviceConfiguration)
            .setPrimaryLabelContent("Start Workout")
            .setSecondaryLabelContent("Upper · Lower · 42m · Swim")
            .setChipColors(chipColors)
            .build()

        val contentColumn = LayoutElementBuilders.Column.Builder()
            .setWidth(expand())
            .addContent(
                Text.Builder(this, "YSK Fitness")
                    .setTypography(Typography.TYPOGRAPHY_TITLE3)
                    .setColor(argb(Color.parseColor("#FF5A66")))
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Spacer.Builder().setHeight(dp(8f)).build()
            )
            .addContent(primaryChip)
            .build()

        val rootLayout = PrimaryLayout.Builder(requestParams.deviceConfiguration)
            .setContent(contentColumn)
            .build()

        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(
                        LayoutElementBuilders.Layout.Builder()
                            .setRoot(rootLayout)
                            .build()
                    )
                    .build()
            )
            .build()

        return TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(timeline)
            .build()
    }

    companion object {
        private const val RESOURCES_VERSION = "1"
    }
}
