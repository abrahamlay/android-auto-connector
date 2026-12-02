package com.aaconnector

import android.app.Application
import com.aaconnector.connection.ConnectionManager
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
    }
}
