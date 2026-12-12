package com.aaconnector.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.aaconnector.MainActivity
import com.aaconnector.R
import com.aaconnector.connection.ConnectionPhase
import com.aaconnector.connection.ConnectionSnapshot
import com.aaconnector.connection.WirelessPhase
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

    @SuppressLint("StartActivityAndCollapseDeprecated") // The Intent overload is used only below API 34.
    override fun onClick() {
        super.onClick()
        val snapshot = ConnectionStateHolder.snapshot
        if (canDisconnect(snapshot)) {
            stopService(Intent(this, UsbLinkForegroundService::class.java))
        } else {
            val launch = Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_WIDGET_CONNECT
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, launch,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(launch)
            }
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val connected = canDisconnect(ConnectionStateHolder.snapshot)
        tile.label = if (connected) getString(R.string.tile_disconnect) else getString(R.string.tile_connect)
        tile.contentDescription = tile.label
        tile.icon = Icon.createWithResource(this, android.R.drawable.ic_media_play)
        tile.state = if (connected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private fun canDisconnect(snapshot: ConnectionSnapshot): Boolean =
        snapshot.phase == ConnectionPhase.STREAMING || snapshot.phase == ConnectionPhase.ATTACHED ||
            snapshot.phase == ConnectionPhase.SNIFFING || snapshot.phase == ConnectionPhase.RECONNECTING ||
            snapshot.wireless in setOf(WirelessPhase.SEARCHING, WirelessPhase.CONNECTING, WirelessPhase.RECONNECTING)
}
