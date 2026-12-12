package com.aaconnector.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aaconnector.connection.ConnectionMode
import com.aaconnector.connection.ConnectionState

@Composable
fun StatusIndicator(state: ConnectionState, modifier: Modifier = Modifier) {
    val (color, label) = statusInfo(state)

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isInProgress(state)) 0.3f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Row(
        modifier = modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = alpha))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun isInProgress(state: ConnectionState): Boolean = when (state) {
    ConnectionState.Reconnecting,
    is ConnectionState.SearchingForCar,
    is ConnectionState.ConnectingUsb,
    is ConnectionState.ConnectingWireless,
    is ConnectionState.StartingAAServer,
    is ConnectionState.Handshaking -> true
    else -> false
}

private fun statusInfo(state: ConnectionState): Pair<Color, String> = when (state) {
    ConnectionState.Reconnecting -> Color(0xFFFFA000) to "Menghubungkan ulang…"
    is ConnectionState.Idle -> Color.Gray to "Siap terhubung"
    is ConnectionState.SearchingForCar -> Color(0xFFFFA000) to "Mencari head unit..."
    is ConnectionState.ConnectingUsb -> Color(0xFF0288D1) to "Menghubungkan via USB..."
    is ConnectionState.ConnectingWireless -> Color(0xFF0288D1) to "Menghubungkan via Wi-Fi..."
    is ConnectionState.StartingAAServer -> Color(0xFF7B1FA2) to "Menyiapkan server Android Auto..."
    is ConnectionState.Handshaking -> Color(0xFF1976D2) to "Verifikasi koneksi dengan head unit..."
    is ConnectionState.Connected -> Color(0xFF388E3C) to "Terhubung ke ${state.carName} (${modeLabel(state.mode)})"
    is ConnectionState.Error -> Color(0xFFD32F2F) to "Gagal: ${state.message}"
}

private fun modeLabel(mode: ConnectionMode): String = when (mode) {
    ConnectionMode.ANDROID_AUTO_USB -> "USB"
    ConnectionMode.ANDROID_AUTO_WIRELESS -> "Wi-Fi"
    ConnectionMode.CARPLAY_DONGLE_USB -> "CarPlay"
    ConnectionMode.UNKNOWN -> ""
}
