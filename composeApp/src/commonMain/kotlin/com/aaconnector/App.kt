package com.aaconnector

import androidx.compose.runtime.*
import com.aaconnector.connection.ConnectionManager
import com.aaconnector.screens.DiagnosticsScreen
import com.aaconnector.screens.HomeScreen
import com.aaconnector.screens.SettingsScreen
import com.aaconnector.settings.SettingsStore
import com.aaconnector.theme.AppTheme

enum class Screen { Home, Settings, Diagnostics }

@Composable
fun App(
    connectionManager: ConnectionManager,
    settingsStore: SettingsStore,
    hasPermissions: () -> Boolean,
    onRequestPermissions: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    diagnosticsData: () -> com.aaconnector.screens.DiagnosticsData = { com.aaconnector.screens.DiagnosticsData() },
    onExportLogs: (() -> Unit)? = null,
    onOpenBatterySettings: (() -> Unit)? = null,
    onTestConnection: (() -> Unit)? = null,
) {
    var currentScreen by remember { mutableStateOf(Screen.Home) }

    AppTheme {
        when (currentScreen) {
            Screen.Home -> HomeScreen(
                manager = connectionManager,
                hasPermissions = hasPermissions,
                onRequestPermissions = onRequestPermissions,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onNavigateSettings = { currentScreen = Screen.Settings },
                onNavigateDiagnostics = { currentScreen = Screen.Diagnostics }
            )
            Screen.Settings -> SettingsScreen(
                store = settingsStore,
                onBack = { currentScreen = Screen.Home },
                onOpenBatterySettings = { onOpenBatterySettings?.invoke() },
            )
            Screen.Diagnostics -> DiagnosticsScreen(
                onBack = { currentScreen = Screen.Home },
                dataProvider = diagnosticsData,
                onExportLogs = onExportLogs,
                onTestConnection = onTestConnection,
            )
        }
    }
}
