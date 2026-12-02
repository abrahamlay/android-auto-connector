package com.aaconnector.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aaconnector.components.ConnectionCard
import com.aaconnector.connection.ConnectionManager
import com.aaconnector.connection.ConnectionState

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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                actions = {
                    IconButton(onClick = onNavigateDiagnostics) {
                        Icon(Icons.Default.Info, contentDescription = "Diagnostik")
                    }
                    IconButton(onClick = onNavigateSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Pengaturan")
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
            // Single connect button: tries USB first, falls back to wireless
            ConnectionCard(
                state = state,
                onConnect = {
                    // Auto-detect: try USB first, wireless as fallback
                    if (state is ConnectionState.Idle || state is ConnectionState.Error) {
                        onConnectUsb()
                    }
                },
                onDisconnect = onDisconnect
            )

            // Contextual tips based on current state
            ContextualTipCard(state)
        }
    }
}

@Composable
private fun ContextualTipCard(state: ConnectionState) {
    val tip = when (state) {
        is ConnectionState.Idle -> "Colokkan kabel USB dari HP ke head unit mobil Anda, lalu tekan \"Hubungkan Sekarang\"."
        is ConnectionState.SearchingForCar -> "Aplikasi sedang mencari head unit yang kompatibel..."
        is ConnectionState.ConnectingUsb -> "Koneksi USB terdeteksi. Jangan cabut kabel."
        is ConnectionState.ConnectingWireless -> "Menghubungkan via Wi-Fi Direct..."
        is ConnectionState.StartingAAServer -> "Menyiapkan layanan Android Auto..."
        is ConnectionState.Handshaking -> "Memverifikasi keamanan koneksi dengan head unit..."
        is ConnectionState.Connected -> "Berhasil! Layar HP Anda sekarang tampil di head unit."
        is ConnectionState.Error -> "Terjadi kesalahan. Periksa tips di atas atau coba lagi."
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Panduan",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = tip,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
