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
    onConnectUsb: () -> Unit,
    onConnectWireless: () -> Unit,
    onDisconnect: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(Screen.Home) }

    // Handle system back button: go to Home instead of exiting app
    BackHandler(enabled = currentScreen != Screen.Home) {
        currentScreen = Screen.Home
    }

    AppTheme {
        when (currentScreen) {
            Screen.Home -> HomeScreen(
                manager = connectionManager,
                onConnectUsb = onConnectUsb,
                onConnectWireless = onConnectWireless,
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
