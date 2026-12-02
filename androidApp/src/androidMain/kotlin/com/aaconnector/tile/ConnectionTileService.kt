package com.aaconnector.tile

import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.aaconnector.MainActivity
import com.aaconnector.R
import com.aaconnector.connection.ConnectionPhase
import com.aaconnector.connection.ConnectionStateHolder
import com.aaconnector.service.UsbLinkForegroundService

/** Quick Settings control for starting and stopping the head-unit connection. */
class ConnectionTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val snapshot = ConnectionStateHolder.snapshot
        if (snapshot.phase == ConnectionPhase.STREAMING ||
            snapshot.phase == ConnectionPhase.ATTACHED ||
            snapshot.phase == ConnectionPhase.RECONNECTING
        ) {
            startService(Intent(this, UsbLinkForegroundService::class.java).setAction(UsbLinkForegroundService.ACTION_STOP))
        } else {
            val launch = Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_WIDGET_CONNECT
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivityAndCollapse(launch)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val connected = ConnectionStateHolder.snapshot.phase == ConnectionPhase.STREAMING
        tile.label = if (connected) getString(R.string.tile_disconnect) else getString(R.string.tile_connect)
        tile.contentDescription = tile.label
        tile.icon = Icon.createWithResource(this, android.R.drawable.ic_media_play)
        tile.state = if (connected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
