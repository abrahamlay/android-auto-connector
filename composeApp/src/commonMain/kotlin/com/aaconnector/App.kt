package com.aaconnector

import androidx.compose.runtime.*
import com.aaconnector.connection.ConnectionManager
import com.aaconnector.screens.DiagnosticsScreen
import com.aaconnector.screens.HomeScreen
import com.aaconnector.screens.SettingsScreen
import com.aaconnector.settings.SettingsStore
import com.aaconnector.theme.AppTheme

/**
 * Navigation destinations for the single-activity architecture.
 */
enum class Screen { Home, Settings, Diagnostics }

/**
 * Root composable handling all screen navigation.
 * Replaces the broken startActivity()-based navigation.
 */
@Composable
fun App(
    connectionManager: ConnectionManager,
    settingsStore: SettingsStore,
    onConnectUsb: () -> Unit,
    onConnectWireless: () -> Unit,
    onDisconnect: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(Screen.Home) }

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
