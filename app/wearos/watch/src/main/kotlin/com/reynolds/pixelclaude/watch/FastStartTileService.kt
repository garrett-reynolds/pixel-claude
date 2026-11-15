package com.reynolds.pixelclaude.watch

import android.util.Log
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.tiles.EventBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Fast start: one tap on this tile opens the app already listening. */
class FastStartTileService : TileService() {

    override fun onCreate() {
        super.onCreate()
        Log.i("PixelClaude", "[DEBUG-t44] tile service onCreate")
    }

    override fun onDestroy() {
        Log.i("PixelClaude", "[DEBUG-t44] tile service onDestroy")
        super.onDestroy()
    }

    override fun onTileEnterEvent(requestParams: EventBuilders.TileEnterEvent) {
        Log.i("PixelClaude", "[DEBUG-t44] tile enter id=${requestParams.tileId}")
    }

    override fun onTileLeaveEvent(requestParams: EventBuilders.TileLeaveEvent) {
        Log.i("PixelClaude", "[DEBUG-t44] tile leave id=${requestParams.tileId}")
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        Futures.immediateFuture(
            Log.i(
                "PixelClaude",
                "[DEBUG-t44] onTileRequest id=${requestParams.tileId} clicked=${requestParams.currentState.lastClickableId}",
            ).let {
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout()))
                .build()
            },
        )

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> {
        Log.i("PixelClaude", "[DEBUG-t44] onTileResourcesRequest id=${requestParams.tileId} version=${requestParams.version}")
        return Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION).build())
    }

    private fun layout(): LayoutElementBuilders.LayoutElement {
        val openListening = ModifiersBuilders.Clickable.Builder()
            .setId("fast_start")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(MainActivity::class.java.name)
                            .addKeyToExtraMapping(
                                MainActivity.EXTRA_START_VOICE,
                                ActionBuilders.AndroidBooleanExtra.Builder().setValue(true).build(),
                            )
                            .build(),
                    )
                    .build(),
            )
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(openListening).build())
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(text(getString(R.string.tile_label)))
                    .addContent(text("Pixel Claude"))
                    .build(),
            )
            .build()
    }

    private fun text(value: String) = LayoutElementBuilders.Text.Builder().setText(value).build()

    private companion object {
        const val RESOURCES_VERSION = "1"
    }
}
