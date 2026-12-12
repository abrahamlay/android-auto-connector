package com.aaconnector.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Attempts media reconnection only when one paired device identifies itself as car audio. */
@SuppressLint("MissingPermission") // adapter() checks BLUETOOTH_CONNECT before access on API 31+.
object BtAutoConnect {
    fun isCarAudioDevice(context: Context, device: BluetoothDevice?): Boolean =
        device != null && runCatching { adapter(context)?.pairedCar() == device }.getOrDefault(false)

    fun connectPairedCar(context: Context, log: (String) -> Unit): Job? {
        val adapter = adapter(context) ?: return null
        return CoroutineScope(Dispatchers.IO).launch {
            try {
                val car = adapter.pairedCar()
                if (car == null) {
                    log("Bluetooth: no unique paired car audio device; leaving the audio route to Android")
                    return@launch
                }
                withTimeoutOrNull(3_000L) { connectMedia(context, adapter, car, log) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                log("Bluetooth: media reconnect failed: $error")
            }
        }
    }

    private fun adapter(context: Context): BluetoothAdapter? {
        if (!PreferenceManager.getDefaultSharedPreferences(context).getBoolean("auto_connect_bluetooth", true)) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return null
        return context.getSystemService(BluetoothManager::class.java)?.adapter
    }

    private fun BluetoothAdapter.pairedCar(): BluetoothDevice? =
        bondedDevices?.singleOrNull { it.bluetoothClass?.deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO }

    private suspend fun connectMedia(
        context: Context,
        adapter: BluetoothAdapter,
        car: BluetoothDevice,
        log: (String) -> Unit,
    ) = suspendCancellableCoroutine { continuation ->
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                try {
                    if (!continuation.isActive) return
                    if (proxy.getConnectionState(car) != BluetoothProfile.STATE_DISCONNECTED ||
                        proxy.connectedDevices.isNotEmpty()) {
                        log("Bluetooth: preserving the existing A2DP connection")
                        return
                    }
                    // Some OEMs expose profile connect(). Android retains control when it is unavailable.
                    val connect = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                    val accepted = connect.invoke(proxy, car) as? Boolean ?: false
                    log("Bluetooth: car A2DP connect accepted=$accepted")
                } catch (error: Exception) {
                    log("Bluetooth: car A2DP connect unavailable: $error")
                } finally {
                    runCatching { adapter.closeProfileProxy(profile, proxy) }
                    if (continuation.isActive) continuation.resumeWith(Result.success(Unit))
                }
            }

            override fun onServiceDisconnected(profile: Int) = Unit
        }
        val requested = runCatching { adapter.getProfileProxy(context, listener, BluetoothProfile.A2DP) }
            .onFailure { log("Bluetooth: A2DP profile unavailable: $it") }
            .getOrDefault(false)
        if (!requested && continuation.isActive) continuation.resumeWith(Result.success(Unit))
    }
}
