package com.aaconnector

import android.app.Application
import android.content.ComponentName
import android.service.quicksettings.TileService
import com.aaconnector.connection.ConnectionManager
import com.aaconnector.connection.ConnectionStateHolder
import com.aaconnector.connection.ProtocolRouter
import com.aaconnector.router.AndroidProtocolRouter
import com.aaconnector.settings.PreferencesSettingsStore
import com.aaconnector.settings.SettingsStore

class ConnectorApplication : Application() {

    lateinit var connectionManager: ConnectionManager
        private set
    lateinit var settingsStore: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        val router: ProtocolRouter = AndroidProtocolRouter(this)
        connectionManager = ConnectionManager(router)
        settingsStore = PreferencesSettingsStore(this)
        ConnectionStateHolder.addListener {
            runCatching {
                TileService.requestListeningState(
                    this,
                    ComponentName(this, com.aaconnector.tile.ConnectionTileService::class.java),
                )
            }
        }
    }
}
