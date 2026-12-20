package com.bluetoothlab.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.os.ParcelUuid
import com.bluetoothlab.core.utilities.ValueCodec
import com.bluetoothlab.data.logging.EventLogger
import com.bluetoothlab.domain.model.AdvMode
import com.bluetoothlab.domain.model.DeviceConfig
import com.bluetoothlab.domain.model.Severity
import com.bluetoothlab.domain.model.UuidUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AdvState {
    data object Idle : AdvState
    data object Starting : AdvState
    /** Only entered after AdvertiseCallback.onStartSuccess. */
    data class Advertising(val startedAtWallMs: Long) : AdvState
    data class Failed(val message: String) : AdvState
}

@SuppressLint("MissingPermission") // permissions are verified by the start use case; SecurityException is still handled
class BleAdvertiserManager(
    private val bt: LabBluetoothManager,
    private val logger: EventLogger,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<AdvState>(AdvState.Idle)
    val state: StateFlow<AdvState> = _state.asStateFlow()
    val isBusy: Boolean get() = _state.value is AdvState.Starting || _state.value is AdvState.Advertising

    private var advertiser: BluetoothLeAdvertiser? = null
    private var timeoutJob: Job? = null
    private var originalName: String? = null

    private val callback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            _state.value = AdvState.Advertising(System.currentTimeMillis())
            logger.log("ADVERTISER", "ADVERTISING STARTED", Severity.SUCCESS)
        }

        override fun onStartFailure(errorCode: Int) {
            val msg = when (errorCode) {
                AdvertiseCallback.ADVERTISE_FAILED_DATA_TOO_LARGE -> "Advertising data too large (31-byte limit)."
                AdvertiseCallback.ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "Too many advertisers are already active on this device."
                AdvertiseCallback.ADVERTISE_FAILED_ALREADY_STARTED -> "Advertising already active."
                AdvertiseCallback.ADVERTISE_FAILED_INTERNAL_ERROR -> "Advertising failed: internal Bluetooth stack error."
                AdvertiseCallback.ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "BLE advertising is not supported on this device."
                else -> "Advertising failed (error $errorCode)."
            }
            restoreName()
            _state.value = AdvState.Failed(msg)
            logger.log("ADVERTISER", "ADVERTISING FAILED: $msg", Severity.ERROR)
        }
    }

    fun start(config: DeviceConfig, timeoutSec: Int): Result<Unit> {
        if (isBusy) {
            logger.log("ADVERTISER", "START IGNORED: ADVERTISING ALREADY ACTIVE", Severity.WARNING)
            return Result.failure(IllegalStateException("Advertising already active."))
        }
        val adapter = bt.adapter ?: return fail("Bluetooth adapter unavailable.")
        val adv = adapter.bluetoothLeAdvertiser ?: return fail("BLE advertising is not supported or Bluetooth is off.")
        advertiser = adv
        return try {
            // The advertised local name is the adapter name on Android; set it for the session and restore it on stop.
            val current = adapter.name
            if (current != config.name) {
                if (adapter.setName(config.name)) {
                    originalName = current
                    logger.log("ADVERTISER", "ADAPTER NAME SET TO \"${config.name}\" FOR THIS SESSION")
                } else logger.log("ADVERTISER", "COULD NOT CHANGE ADAPTER NAME; ADVERTISING \"$current\"", Severity.WARNING)
            }
            val mode = when (config.advMode) {
                AdvMode.LOW_POWER -> AdvertiseSettings.ADVERTISE_MODE_LOW_POWER
                AdvMode.BALANCED -> AdvertiseSettings.ADVERTISE_MODE_BALANCED
                AdvMode.LOW_LATENCY -> AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY
            }
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(mode)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                .setConnectable(config.connectable)
                .setTimeout(0) // timeout is handled below so the UI state stays truthful
                .build()
            val data = AdvertiseData.Builder().setIncludeDeviceName(false).setIncludeTxPowerLevel(false).apply {
                config.advertisedUuids.mapNotNull { UuidUtil.parse(it) }.forEach { addServiceUuid(ParcelUuid(it)) }
            }.build()
            val scanResponse = AdvertiseData.Builder().setIncludeDeviceName(true).apply {
                if (config.manufacturerDataEnabled) {
                    // 0xFFFF is the company ID reserved for testing.
                    ValueCodec.parseHex(config.manufacturerDataHex)?.let { addManufacturerData(0xFFFF, it) }
                }
            }.build()

            _state.value = AdvState.Starting
            logger.log("ADVERTISER", "ADVERTISING REQUESTED (${config.advMode.label.uppercase()})")
            adv.startAdvertising(settings, data, scanResponse, callback)
            if (timeoutSec > 0) {
                timeoutJob?.cancel()
                timeoutJob = scope.launch {
                    delay(timeoutSec * 1000L)
                    if (stop()) logger.log("ADVERTISER", "ADVERTISING TIMEOUT REACHED (${timeoutSec}s)", Severity.INFO)
                }
            }
            Result.success(Unit)
        } catch (e: SecurityException) {
            restoreName()
            fail("Missing Bluetooth permission: ${e.message}")
        } catch (e: IllegalStateException) {
            restoreName()
            fail("Advertising could not start: ${e.message}")
        }
    }

    /** @return true if an advertising session was active or pending. */
    fun stop(): Boolean {
        val wasBusy = isBusy
        timeoutJob?.cancel(); timeoutJob = null
        try { advertiser?.stopAdvertising(callback) } catch (_: Exception) { /* adapter may already be off */ }
        advertiser = null
        restoreName()
        if (wasBusy || _state.value is AdvState.Failed) {
            _state.value = AdvState.Idle
            if (wasBusy) logger.log("ADVERTISER", "ADVERTISING STOPPED")
        }
        return wasBusy
    }

    private fun restoreName() {
        val name = originalName ?: return
        originalName = null
        try {
            if (bt.adapter?.setName(name) == true) logger.log("ADVERTISER", "ADAPTER NAME RESTORED TO \"$name\"")
        } catch (_: SecurityException) { }
    }

    private fun fail(msg: String): Result<Unit> {
        _state.value = AdvState.Failed(msg)
        logger.log("ADVERTISER", msg.uppercase(), Severity.ERROR)
        return Result.failure(IllegalStateException(msg))
    }
}
