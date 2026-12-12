package com.aaconnector.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

data class DiagnosticsData(
    val connection: String = "disconnected",
    val link: String = "none",
    val car: String = "--",
    val health: String = "Not connected",
    val mirrorFps: Int = 0,
    val mirrorKbps: Int = 0,
    val aaFps: Int = 0,
    val aaKbps: Int = 0,
    val framesDropped: Long = 0,
    val decoderMisses: Long = 0,
    val reconnects: Int = 0,
    val bytesRead: Long = 0,
    val lastError: String = "--",
    val history: List<String> = emptyList(),
    val testResults: List<String> = emptyList(),
    val testRunning: Boolean = false,
)

/** Live connection and performance diagnostics. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit,
    dataProvider: () -> DiagnosticsData = { DiagnosticsData() },
    onExportLogs: (() -> Unit)? = null,
    onTestConnection: (() -> Unit)? = null,
) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            tick++
        }
    }
    val data = remember(tick) { dataProvider() }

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
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiagRow("Connection", data.connection)
            DiagRow("Link", data.link)
            DiagRow("Car", data.car)
            DiagRow("Health", data.health)
            DiagRow("Mirror FPS", "${data.mirrorFps} fps")
            DiagRow("Mirror Bitrate", "${data.mirrorKbps} kbps")
            DiagRow("AA FPS", "${data.aaFps} fps")
            DiagRow("AA Bitrate", "${data.aaKbps} kbps")
            DiagRow("Frames Dropped", data.framesDropped.toString())
            DiagRow("Decoder Misses", data.decoderMisses.toString())
            DiagRow("Reconnects", data.reconnects.toString())
            DiagRow("Bytes read", data.bytesRead.toString())
            DiagRow("Last error", data.lastError)

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onTestConnection?.invoke() }, enabled = !data.testRunning) {
                    Text(if (data.testRunning) "Testing…" else "Test Connection")
                }
                OutlinedButton(onClick = { onExportLogs?.invoke() }) {
                    Text("Export Logs")
                }
            }
            if (data.testResults.isNotEmpty()) {
                Text("Connection test", style = MaterialTheme.typography.titleMedium)
                data.testResults.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            if (data.history.isNotEmpty()) {
                Text("Recent connections", style = MaterialTheme.typography.titleMedium)
                data.history.take(5).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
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
