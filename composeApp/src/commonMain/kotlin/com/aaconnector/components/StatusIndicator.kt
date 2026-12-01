package com.aaconnector.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aaconnector.connection.ConnectionMode
import com.aaconnector.connection.ConnectionState

@Composable
fun StatusIndicator(state: ConnectionState, modifier: Modifier = Modifier) {
    val (color, label) = when (state) {
        is ConnectionState.Idle -> Color.Gray to "Idle"
        is ConnectionState.SearchingForCar -> Color.Yellow to "Searching..."
        is ConnectionState.ConnectingUsb -> Color.Cyan to "Connecting USB..."
        is ConnectionState.ConnectingWireless -> Color.Cyan to "Connecting WiFi..."
        is ConnectionState.StartingAAServer -> Color.Magenta to "Starting AA Server..."
        is ConnectionState.Handshaking -> Color.Blue to "Handshaking..."
        is ConnectionState.Connected -> Color.Green to "Connected (${modeLabel(state.mode)})"
        is ConnectionState.Error -> Color.Red to "Error: ${state.message}"
    }

    Row(
        modifier = modifier.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun modeLabel(mode: ConnectionMode): String = when (mode) {
    ConnectionMode.ANDROID_AUTO_USB -> "AA USB"
    ConnectionMode.ANDROID_AUTO_WIRELESS -> "AA Wireless"
    ConnectionMode.CARPLAY_DONGLE_USB -> "CarPlay"
    ConnectionMode.UNKNOWN -> "Unknown"
}
