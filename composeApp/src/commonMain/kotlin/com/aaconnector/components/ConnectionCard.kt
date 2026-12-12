package com.aaconnector.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aaconnector.connection.ConnectionState

@Composable
fun ConnectionCard(
    state: ConnectionState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
    requestingUsb: Boolean = false
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Koneksi Head Unit",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(16.dp))

            when {
                requestingUsb -> {
                    Text("Menunggu izin aksesori USB di HP…")
                    TextButton(onClick = onDisconnect) { Text("Batalkan") }
                }
                state is ConnectionState.Idle -> IdleStep(onConnect)
                state is ConnectionState.Error -> ErrorStep(state, onConnect, onDisconnect)
                state is ConnectionState.Connected -> ConnectedStep(state, onDisconnect)
                else -> ProgressStep(state, onDisconnect)
            }
        }
    }
}

@Composable
private fun IdleStep(onConnect: () -> Unit) {
    StepHeader(step = 1, title = "Persiapan")
    Spacer(Modifier.height(8.dp))

    InstructionText("1. Buka CarbitLink atau QDLink di head unit.")
    InstructionText("2. Aktifkan Start head unit server di pengaturan Android Auto.")
    InstructionText("3. Gunakan kabel USB data atau Wi-Fi Direct CarbitLink.")

    Spacer(Modifier.height(20.dp))

    Button(
        onClick = onConnect,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary
        )
    ) {
        Text("Uji Koneksi", style = MaterialTheme.typography.titleMedium)
    }

    Spacer(Modifier.height(8.dp))
    Text(
        text = "Aplikasi akan otomatis mendeteksi apakah head unit terhubung via USB atau Wi-Fi.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ProgressStep(state: ConnectionState, onDisconnect: () -> Unit) {
    val stepInfo = progressInfo(state)

    StepHeader(step = stepInfo.first, title = stepInfo.second)
    Spacer(Modifier.height(12.dp))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 3.dp,
            color = MaterialTheme.colorScheme.primary
        )
        StatusIndicator(state)
    }

    Spacer(Modifier.height(12.dp))
    Text(
        text = stepInfo.third,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    TextButton(onClick = onDisconnect) { Text("Batalkan") }
}

@Composable
private fun ConnectedStep(state: ConnectionState.Connected, onDisconnect: () -> Unit) {
    StepHeader(step = 4, title = "Terhubung!")
    Spacer(Modifier.height(8.dp))

    StatusIndicator(state)

    Spacer(Modifier.height(8.dp))
    Text(
        text = "Bridge sedang mengirim video ke head unit.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(Modifier.height(16.dp))
    OutlinedButton(
        onClick = onDisconnect,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.error
        )
    ) {
        Text("Putuskan Koneksi")
    }
}

@Composable
private fun ErrorStep(
    state: ConnectionState.Error,
    onRetry: () -> Unit,
    onDisconnect: () -> Unit
) {
    Text(
        text = "Koneksi Gagal",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.error,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(8.dp))

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
        )
    ) {
        Text(
            text = state.message,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }

    Spacer(Modifier.height(12.dp))
    Text(
        text = troubleshootingTips(state.message),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(Modifier.height(16.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.recoverable) {
            Button(
                onClick = onRetry,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Coba Lagi")
            }
        }
        OutlinedButton(
            onClick = onDisconnect,
            modifier = Modifier.weight(1f).height(48.dp)
        ) {
            Text("Kembali")
        }
    }
}

@Composable
private fun StepHeader(step: Int, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "$step",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun InstructionText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

private fun progressInfo(state: ConnectionState): Triple<Int, String, String> = when (state) {
    ConnectionState.Reconnecting -> Triple(2, "Menghubungkan ulang", "Menunggu head unit merespons.")
    is ConnectionState.SearchingForCar -> Triple(
        2, "Mencari Head Unit",
        "Pastikan head unit menyala dan dalam mode CarbitLink/QDLink."
    )
    is ConnectionState.ConnectingUsb -> Triple(
        2, "Menghubungkan USB",
        "Jangan cabut kabel selama proses ini."
    )
    is ConnectionState.ConnectingWireless -> Triple(
        2, "Menghubungkan Wi-Fi",
        "Pastikan HP dan head unit berada dalam jangkauan Wi-Fi yang sama."
    )
    is ConnectionState.StartingAAServer -> Triple(
        3, "Menyiapkan Server",
        "Memulai layanan Android Auto di latar belakang..."
    )
    is ConnectionState.Handshaking -> Triple(
        3, "Verifikasi Koneksi",
        "Berkomunikasi dengan head unit untuk konfirmasi keamanan..."
    )
    else -> Triple(2, "Memproses...", "Mohon tunggu.")
}

private fun troubleshootingTips(errorMessage: String): String {
    val lower = errorMessage.lowercase()
    return when {
        "usb" in lower || "accessory" in lower ->
            "Tips:\n\u2022 Coba cabut dan colok ulang kabel USB\n\u2022 Gunakan kabel data asli (bukan kabel charging saja)\n\u2022 Pastikan port USB head unit berfungsi"
        "wireless" in lower || "wifi" in lower || "wi-fi" in lower ->
            "Tips:\n\u2022 Pastikan Wi-Fi HP menyala\n\u2022 Dekatkan HP ke head unit\n\u2022 Restart Wi-Fi di HP Anda"
        "permission" in lower || "izin" in lower ->
            "Tips:\n\u2022 Buka Pengaturan HP \u2192 Aplikasi \u2192 Android Auto Connector \u2192 Izin\n\u2022 Aktifkan semua izin yang diminta"
        "timeout" in lower || "waktu" in lower ->
            "Tips:\n\u2022 Head unit mungkin sibuk, coba lagi dalam beberapa detik\n\u2022 Restart head unit jika masalah berlanjut"
        else ->
            "Tips:\n\u2022 Cabut dan colok ulang kabel USB\n\u2022 Restart aplikasi ini\n\u2022 Pastikan head unit mendukung CarbitLink/QDLink"
    }
}
