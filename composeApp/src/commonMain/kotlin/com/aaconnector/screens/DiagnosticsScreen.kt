package com.aaconnector.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * P0: Performance diagnostics overlay showing FPS, bitrate, latency, and drops.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostics") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("← Back") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiagRow("Mirror FPS", "--")
            DiagRow("Mirror Bitrate", "-- kbps")
            DiagRow("AA FPS", "--")
            DiagRow("AA Bitrate", "-- kbps")
            DiagRow("Frames Dropped", "0")
            DiagRow("Decoder Misses", "0")
            DiagRow("Reconnects", "0")
            DiagRow("Latency (est.)", "-- ms")
            DiagRow("Adaptive Bitrate", "Active")

            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = { /* export logs */ }) {
                Text("Export Logs")
            }
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}
