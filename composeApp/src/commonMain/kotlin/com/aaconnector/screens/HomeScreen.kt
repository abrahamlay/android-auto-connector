package com.aaconnector.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aaconnector.components.ConnectionCard
import com.aaconnector.connection.ConnectionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: ConnectionState,
    projectionStatus: String?,
    peers: List<Pair<String, String>>,
    missingPermissions: List<String>,
    requestingUsb: Boolean,
    onSelectHeadUnit: (String) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenAndroidAutoSettings: () -> Unit,
    onRequestPermissions: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateDiagnostics: () -> Unit
) {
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
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ConnectionCard(
                    state = state,
                    onConnect = onConnect,
                    onDisconnect = onDisconnect,
                    requestingUsb = requestingUsb,
                )
            }
            projectionStatus?.let { status -> item { Text(status) } }
            if (peers.isNotEmpty()) {
                item { Text("Pilih head unit CarbitLink", style = MaterialTheme.typography.titleMedium) }
                items(peers, key = { it.first }) { (address, name) ->
                    OutlinedButton(onClick = { onSelectHeadUnit(address) }, modifier = Modifier.fillMaxWidth()) {
                        Text(name)
                    }
                }
            }
            item {
                Text("Izin di HP", style = MaterialTheme.typography.titleMedium)
                if (missingPermissions.isEmpty()) {
                    Text("Semua izin fitur tersedia.")
                } else {
                    Text("Belum diizinkan · ${missingPermissions.joinToString()}")
                    Text(
                        "Wi-Fi Direct memerlukan izin perangkat sekitar, atau lokasi presisi pada Android 12 ke bawah. " +
                            "Mikrofon, Bluetooth, dan notifikasi dapat diaktifkan sesuai kebutuhan.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRequestPermissions) { Text("Periksa izin") }
                        TextButton(onClick = onOpenAppSettings) { Text("Pengaturan izin") }
                    }
                }
            }
            item {
                OutlinedButton(onClick = onOpenAndroidAutoSettings) { Text("Pengaturan Android Auto") }
            }
            item {
                Text("USB, video, sentuhan, dan cabut-pasang kabel sudah diuji di satu HUD CarbitLink.")
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Coming Soon", style = MaterialTheme.typography.titleMedium)
                        Text("QDLink, streaming Wi-Fi Direct, audio dan mikrofon, GPS, serta pemulihan video setelah gangguan tanpa cabut kabel.")
                        Text("Gunakan tombol uji koneksi untuk mencoba bridge di head unit yang kompatibel.",
                            style = MaterialTheme.typography.bodySmall)
                        Text("CarPlay dongle, auto-start server, widget, dan pintasan Quick Settings.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
