package com.aaconnector

import androidx.activity.compose.BackHandler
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
    onDisconnect: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(Screen.Home) }

    BackHandler(enabled = currentScreen != Screen.Home) {
        currentScreen = Screen.Home
    }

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
                onBack = { currentScreen = Screen.Home }
            )
            Screen.Diagnostics -> DiagnosticsScreen(
                onBack = { currentScreen = Screen.Home }
            )
        }
    }
}
