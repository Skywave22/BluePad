package com.aeropad.console.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.aeropad.console.domain.NearbyScanner
import com.aeropad.console.model.RemoteDevice
import com.aeropad.console.permission.PermissionManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import com.aeropad.console.diagnostics.Timber

/**
 * Classic Bluetooth discovery as a cold Flow.
 *
 * Collect → discovery starts and devices stream in.
 * Cancel  → receiver unregistered and discovery cancelled (no leaks).
 * All framework interactions are exception-guarded.
 */

@SuppressLint("MissingPermission") // permission checked before any call
class BluetoothDeviceScanner constructor(
    private val context: Context,
    private val permissionManager: PermissionManager
) : NearbyScanner {

    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    override fun scan(): Flow<RemoteDevice> = callbackFlow {
        if (!permissionManager.hasAllBluetoothPermissions() || adapter == null) {
            close(IllegalStateException(if(adapter==null)"No Bluetooth adapter is available." else "Allow nearby devices access before scanning."))
            return@callbackFlow
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if(intent?.action==BluetoothAdapter.ACTION_DISCOVERY_FINISHED) {
                    if(!runCatching { adapter.isDiscovering }.getOrDefault(false))close()
                    return
                }
                if (intent?.action != BluetoothDevice.ACTION_FOUND) return
                val device: BluetoothDevice? =
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                val remote = device?.let {
                    runCatching {
                        RemoteDevice(
                            address = it.address,
                            name = it.name ?: "Unknown device",
                            isPaired = it.bondState == BluetoothDevice.BOND_BONDED
                        )
                    }.getOrNull()
                }
                remote?.let { trySend(it) }
            }
        }

        runCatching {
            // Bluetooth broadcasts originate from a privileged system app, not our UID.
            androidx.core.content.ContextCompat.registerReceiver(
                context, receiver, IntentFilter(BluetoothDevice.ACTION_FOUND).apply { addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED) },
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure {
            Timber.e(it, "registerReceiver failed")
            close(IllegalStateException("Could not listen for nearby devices.",it)); return@callbackFlow
        }

        val started = runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
        }.getOrDefault(false)
        Timber.i("discovery started=%s", started)
        if (!started) close(IllegalStateException("Bluetooth discovery could not start. Check that Bluetooth is enabled."))

        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
            runCatching { adapter.cancelDiscovery() }
            Timber.i("discovery stopped")
        }
    }
}
