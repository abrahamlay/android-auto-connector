package com.aaconnector

import androidx.compose.runtime.*
import com.aaconnector.connection.ConnectionState
import com.aaconnector.screens.DiagnosticsScreen
import com.aaconnector.screens.HomeScreen
import com.aaconnector.screens.SettingsScreen
import com.aaconnector.settings.SettingsStore
import com.aaconnector.theme.AppTheme

enum class Screen { Home, Settings, Diagnostics }

@Composable
fun App(
    screen: Screen,
    onNavigate: (Screen) -> Unit,
    state: ConnectionState,
    projectionStatus: String?,
    peers: List<Pair<String, String>>,
    onSelectHeadUnit: (String) -> Unit,
    settingsStore: SettingsStore,
    missingPermissions: List<String>,
    requestingUsb: Boolean,
    onOpenAppSettings: () -> Unit,
    onOpenAndroidAutoSettings: () -> Unit,
    onRequestPermissions: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    diagnosticsData: () -> com.aaconnector.screens.DiagnosticsData = { com.aaconnector.screens.DiagnosticsData() },
    onExportLogs: (() -> Unit)? = null,
    onOpenBatterySettings: (() -> Unit)? = null,
    onTestConnection: (() -> Unit)? = null,
) {
    AppTheme {
        when (screen) {
            Screen.Home -> HomeScreen(
                state = state,
                projectionStatus = projectionStatus,
                peers = peers,
                onSelectHeadUnit = onSelectHeadUnit,
                requestingUsb = requestingUsb,
                missingPermissions = missingPermissions,
                onOpenAppSettings = onOpenAppSettings,
                onOpenAndroidAutoSettings = onOpenAndroidAutoSettings,
                onRequestPermissions = onRequestPermissions,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onNavigateSettings = { onNavigate(Screen.Settings) },
                onNavigateDiagnostics = { onNavigate(Screen.Diagnostics) }
            )
            Screen.Settings -> SettingsScreen(
                store = settingsStore,
                onBack = { onNavigate(Screen.Home) },
                onOpenBatterySettings = { onOpenBatterySettings?.invoke() },
            )
            Screen.Diagnostics -> DiagnosticsScreen(
                onBack = { onNavigate(Screen.Home) },
                dataProvider = diagnosticsData,
                onExportLogs = onExportLogs,
                onTestConnection = onTestConnection,
            )
        }
    }
}
