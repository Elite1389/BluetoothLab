package com.bluetoothlab.data.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.bluetoothlab.data.logging.EventLogger
import com.bluetoothlab.domain.model.Blocker
import com.bluetoothlab.domain.model.Severity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AdapterState { UNAVAILABLE, OFF, TURNING_ON, ON, TURNING_OFF }

/** Wraps the Android BluetoothAdapter and mirrors its real state. (Named to avoid clashing with android.bluetooth.BluetoothManager.) */
class LabBluetoothManager(private val context: Context, private val logger: EventLogger) {
    private val system = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter: BluetoothAdapter? = system?.adapter
    val hasBleFeature: Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)

    private val _adapterState = MutableStateFlow(readState())
    val adapterState: StateFlow<AdapterState> = _adapterState.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            val old = _adapterState.value
            val now = readState()
            _adapterState.value = now
            if (now == AdapterState.ON && old != AdapterState.ON) logger.log("BLUETOOTH", "BLUETOOTH ENABLED", Severity.SUCCESS)
            if (now == AdapterState.OFF && old != AdapterState.OFF) logger.log("BLUETOOTH", "BLUETOOTH DISABLED", Severity.WARNING)
        }
    }

    init {
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun readState(): AdapterState = when (adapter?.state) {
        null -> AdapterState.UNAVAILABLE
        BluetoothAdapter.STATE_ON -> AdapterState.ON
        BluetoothAdapter.STATE_TURNING_ON -> AdapterState.TURNING_ON
        BluetoothAdapter.STATE_TURNING_OFF -> AdapterState.TURNING_OFF
        else -> AdapterState.OFF
    }

    /** null = cannot know (adapter is off); the advertiser object only exists while Bluetooth is on. */
    fun advertiserAvailable(): Boolean? =
        if (adapter == null) false
        else if (_adapterState.value != AdapterState.ON) null
        else adapter.bluetoothLeAdvertiser != null

    fun multipleAdvertisementSupported(): Boolean = adapter?.isMultipleAdvertisementSupported == true

    fun blocker(state: AdapterState, permissionsMissing: Boolean): Blocker? = when {
        adapter == null || state == AdapterState.UNAVAILABLE -> Blocker.NO_ADAPTER
        !hasBleFeature -> Blocker.NO_BLE
        permissionsMissing -> Blocker.PERMISSIONS
        state != AdapterState.ON -> Blocker.BT_OFF
        adapter.bluetoothLeAdvertiser == null || !adapter.isMultipleAdvertisementSupported -> Blocker.NO_ADVERTISER
        else -> null
    }

    @android.annotation.SuppressLint("MissingPermission") // permission is verified by the start use case
    fun openGattServer(callback: BluetoothGattServerCallback): BluetoothGattServer? =
        system?.openGattServer(context, callback)
}
