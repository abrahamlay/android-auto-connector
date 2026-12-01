package com.aaconnector.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aaconnector.connection.ConnectionState

@Composable
fun ConnectionCard(
    state: ConnectionState,
    onConnectUsb: () -> Unit,
    onConnectWireless: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Head Unit Connection", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            StatusIndicator(state)
            Spacer(Modifier.height(16.dp))

            when (state) {
                is ConnectionState.Idle, is ConnectionState.Error -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onConnectUsb) {
                            Text("Connect USB")
                        }
                        OutlinedButton(onClick = onConnectWireless) {
                            Text("Connect Wireless")
                        }
                    }
                }
                is ConnectionState.Connected -> {
                    Text("Connected to ${state.carName}", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onDisconnect, colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )) {
                        Text("Disconnect")
                    }
                }
                else -> {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}
