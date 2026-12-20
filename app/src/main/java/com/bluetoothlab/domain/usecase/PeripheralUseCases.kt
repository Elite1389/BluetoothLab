package com.bluetoothlab.domain.usecase

import com.bluetoothlab.core.permissions.BluetoothPermissionManager
import com.bluetoothlab.data.bluetooth.BleAdvertiserManager
import com.bluetoothlab.data.bluetooth.GattServerManager
import com.bluetoothlab.data.bluetooth.GattServerState
import com.bluetoothlab.data.bluetooth.LabBluetoothManager
import com.bluetoothlab.data.logging.EventLogger
import com.bluetoothlab.data.repository.DeviceConfigurationRepository
import com.bluetoothlab.domain.model.Severity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

sealed interface StartResult {
    /** Advertising was requested. Success is confirmed later by AdvertiseCallback. */
    data object Requested : StartResult
    data class Rejected(val reason: String) : StartResult
}

/** Order: checks -> GATT server -> service registration -> advertising. */
class StartPeripheralUseCase(
    private val bt: LabBluetoothManager,
    private val perms: BluetoothPermissionManager,
    private val advertiser: BleAdvertiserManager,
    private val gatt: GattServerManager,
    private val repo: DeviceConfigurationRepository,
    private val logger: EventLogger,
) {
    suspend operator fun invoke(): StartResult {
        bt.blocker(bt.adapterState.value, perms.missingNow().isNotEmpty())?.let { return reject(it.message) }
        if (advertiser.isBusy) {
            logger.log("ADVERTISER", "START IGNORED: ADVERTISING ALREADY ACTIVE", Severity.WARNING)
            return StartResult.Rejected("Advertising is already active.")
        }
        val config = repo.config.value
        ConfigValidator.validate(config).firstOrNull { it.blocking }?.let { return reject(it.message) }

        if (!gatt.open(config.services, repo.settings.value.maxClients))
            return reject("GATT server initialization failed. See the event log.")
        val gattResult = withTimeoutOrNull(5_000) {
            gatt.state.first { it == GattServerState.READY || it == GattServerState.FAILED }
        }
        if (gattResult != GattServerState.READY) {
            gatt.close()
            return reject(if (gattResult == null) "Service registration timed out." else "Service registration failed. See the event log.")
        }
        val r = advertiser.start(config, repo.settings.value.advTimeoutSec)
        if (r.isFailure) {
            gatt.close()
            return StartResult.Rejected(r.exceptionOrNull()?.message ?: "Advertising failed to start.")
        }
        return StartResult.Requested
    }

    private fun reject(msg: String): StartResult {
        logger.log("PERIPHERAL", "START REJECTED: ${msg.uppercase()}", Severity.ERROR)
        return StartResult.Rejected(msg)
    }
}

class StopPeripheralUseCase(private val advertiser: BleAdvertiserManager, private val gatt: GattServerManager) {
    operator fun invoke() {
        advertiser.stop()
        gatt.close()
    }
}
