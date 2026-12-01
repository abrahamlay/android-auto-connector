package com.aaconnector.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aaconnector.components.ConnectionCard
import com.aaconnector.connection.ConnectionManager
import com.aaconnector.connection.ConnectionState

/**
 * P0: Unified home screen. One button, auto-detects AA vs CarPlay dongle.
 * Designed for non-technical users — no mode selection needed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    manager: ConnectionManager,
    onConnectUsb: () -> Unit,
    onConnectWireless: () -> Unit,
    onDisconnect: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateDiagnostics: () -> Unit
) {
    val state by manager.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Android Auto Connector") },
                actions = {
                    IconButton(onClick = onNavigateDiagnostics) {
                        Text("🔧")
                    }
                    IconButton(onClick = onNavigateSettings) {
                        Text("⚙️")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ConnectionCard(
                state = state,
                onConnectUsb = onConnectUsb,
                onConnectWireless = onConnectWireless,
                onDisconnect = onDisconnect
            )

            // Quick info card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("How it works", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "• Android phone: connects directly via Android Auto\n" +
                        "• iPhone: connect wirelessly to CarPlay USB dongle plugged into this phone\n" +
                        "• App auto-detects which mode and connects to your car screen",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
