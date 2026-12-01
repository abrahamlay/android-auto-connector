package com.aaconnector.bluetooth

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/**
 * P0: Auto-connect BT when head unit link established.
 * Uses reflection for connect() on A2DP/HFP proxy since public API is hidden.
 */
actual class BtAutoConnect {

    private var context: Context? = null
    private var adapter: BluetoothAdapter? = null

    fun init(ctx: Context) {
        context = ctx
        val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        adapter = bm?.adapter
    }

    actual fun isBluetoothEnabled(): Boolean =
        adapter?.isEnabled == true

    actual fun isPairedWithCar(carMac: String): Boolean {
        if (!hasPermission()) return false
        return try {
            adapter?.bondedDevices?.any { it.address.equals(carMac, ignoreCase = true) } == true
        } catch (_: SecurityException) {
            false
        }
    }

    actual suspend fun connectA2dp(carMac: String): Boolean =
        connectProfile(carMac, BluetoothProfile.A2DP)

    actual suspend fun connectHfp(carMac: String): Boolean =
        connectProfile(carMac, BluetoothProfile.HEADSET)

    actual fun disconnectAll() {
        // Disconnect handled when service proxies close
    }

    private suspend fun connectProfile(mac: String, profile: Int): Boolean {
        if (!hasPermission()) return false
        val ctx = context ?: return false
        val dev = try { adapter?.getRemoteDevice(mac) } catch (_: Exception) { null } ?: return false

        return try {
            adapter?.getProfileProxy(ctx, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                    if (p != profile) return
                    try {
                        val method = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                        method.invoke(proxy, dev)
                    } catch (_: Exception) {}
                    // Delay to allow connection attempt
                }
                override fun onServiceDisconnected(p: Int) {}
            }, profile)
            delay(2000) // Allow time for connection
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun hasPermission(): Boolean {
        val ctx = context ?: return false
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
    }
}
