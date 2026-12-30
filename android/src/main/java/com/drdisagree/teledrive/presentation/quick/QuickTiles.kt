package com.drdisagree.teledrive.presentation.quick

import android.annotation.SuppressLint
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class UploadTileService : QuickTileService(QuickAction.UPLOAD)

class ScanTileService : QuickTileService(QuickAction.SCAN)

class TalkTileService : QuickTileService(QuickAction.TALK)

abstract class QuickTileService internal constructor(private val action: QuickAction) : TileService() {

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        if (isLocked) unlockAndRun(::open) else open()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(action.pendingIntent(this))
        } else {
            startActivityAndCollapse(action.intent(this))
        }
    }
}
