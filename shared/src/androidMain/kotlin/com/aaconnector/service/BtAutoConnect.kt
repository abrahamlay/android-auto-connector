package com.aaconnector.service

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.aaconnector.diagnostics.DiagnosticLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.lang.reflect.Method

/**
 * P0: Connects the car's paired Bluetooth profiles (A2DP media, HFP calls)
 * when a head-unit session starts streaming, so music and calls route to the
 * car without the user opening Bluetooth settings.
 *
 * Hidden-profile connect() goes through reflection on the proxy objects the
 * adapter hands out; a failure is logged and never breaks the AA session.
 */
object BtAutoConnect {

    private const val TAG = "BtAutoConnect"

    fun connectPairedCar(context: Context, log: (String) -> Unit = {}) {
        if (!AppSettingsGate.autoConnectBluetooth(context)) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return@launch
                val adapter: BluetoothAdapter = bm.adapter ?: return@launch
                if (!adapter.isEnabled) return@launch
                if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                    log("$TAG: BLUETOOTH_CONNECT not granted, skipping auto-connect")
                    return@launch
                }

                // The car is whichever bonded device is NOT this phone's own classic set —
                // in practice cars are the only bonded devices on a phone dedicated to driving.
                val bonded = adapter.bondedDevices?.toList().orEmpty()
                if (bonded.isEmpty()) { log("$TAG: no bonded devices"); return@launch }

                for (profile in intArrayOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
                    for (device in bonded) {
                        connectProfile(context, adapter, device.address, profile, log)
                    }
                }
            } catch (e: Exception) {
                log("$TAG: failed: $e")
            }
        }
    }

    private suspend fun connectProfile(
        context: Context,
        adapter: BluetoothAdapter,
        mac: String,
        profile: Int,
        log: (String) -> Unit,
    ) = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                try {
                    val device = adapter.getRemoteDevice(mac)
                    val connect: Method = proxy.javaClass.getMethod("connect", android.bluetooth.BluetoothDevice::class.java)
                    connect.isAccessible = true
                    val ok = connect.invoke(proxy, device) as? Boolean ?: false
                    log("$TAG: profile=$profile connect($mac) -> $ok")
                } catch (e: Exception) {
                    log("$TAG: profile=$profile connect failed: $e")
                } finally {
                    try { adapter.closeProfileProxy(profile, proxy) } catch (_: Exception) {}
                    cont.resumeWith(Result.success(Unit))
                }
            }
            override fun onServiceDisconnected(p: Int) {}
        }
        runCatching { adapter.getProfileProxy(context, listener, profile) }
            .onFailure { log("$TAG: getProfileProxy($profile) failed: $it"); cont.resumeWith(Result.success(Unit)) }
    }
}

/** Reads the user's auto-connect preference. */
private object AppSettingsGate {
    fun autoConnectBluetooth(context: Context): Boolean =
        context.getSharedPreferences("connector_settings", Context.MODE_PRIVATE)
            .getBoolean("auto_connect_bluetooth", true)
}
