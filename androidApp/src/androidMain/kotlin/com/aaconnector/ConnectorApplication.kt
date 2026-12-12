package com.aaconnector

import android.app.Application
import android.content.ComponentName
import android.service.quicksettings.TileService
import android.os.Handler
import android.os.Looper
import com.aaconnector.connection.ConnectionStateHolder
import com.aaconnector.settings.PreferencesSettingsStore
import com.aaconnector.settings.SettingsStore

class ConnectorApplication : Application() {

    lateinit var settingsStore: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        settingsStore = PreferencesSettingsStore(this)
        val main = Handler(Looper.getMainLooper())
        val refresh = Runnable {
            runCatching { com.aaconnector.widget.ConnectionWidgetProvider.updateAll(this) }
            runCatching {
                TileService.requestListeningState(
                    this,
                    ComponentName(this, com.aaconnector.tile.ConnectionTileService::class.java),
                )
            }
        }
        ConnectionStateHolder.addListener {
            main.removeCallbacks(refresh)
            main.post(refresh)
        }
    }
}
