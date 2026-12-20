package com.bluetoothlab

import android.app.Application
import com.bluetoothlab.core.permissions.BluetoothPermissionManager
import com.bluetoothlab.data.bluetooth.AdapterState
import com.bluetoothlab.data.bluetooth.AdvState
import com.bluetoothlab.data.bluetooth.BleAdvertiserManager
import com.bluetoothlab.data.bluetooth.GattServerManager
import com.bluetoothlab.data.bluetooth.GattServerState
import com.bluetoothlab.data.bluetooth.LabBluetoothManager
import com.bluetoothlab.data.logging.EventLogger
import com.bluetoothlab.data.repository.DeviceConfigurationRepository
import com.bluetoothlab.domain.model.Severity
import com.bluetoothlab.domain.usecase.StartPeripheralUseCase
import com.bluetoothlab.domain.usecase.StopPeripheralUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class LabApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual dependency container (keeps the project dependency-light). */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val logger = EventLogger()
    val repo = DeviceConfigurationRepository(app)
    val permissions = BluetoothPermissionManager(app, logger)
    val bt = LabBluetoothManager(app, logger)
    val advertiser = BleAdvertiserManager(bt, logger, scope)
    val gatt = GattServerManager(bt, logger)
    val startPeripheral = StartPeripheralUseCase(bt, permissions, advertiser, gatt, repo, logger)
    val stopPeripheral = StopPeripheralUseCase(advertiser, gatt)

    /** User-visible one-shot message (errors that need attention). */
    val message = MutableStateFlow<String?>(null)

    init {
        // Bluetooth turned off while active: tear everything down.
        scope.launch {
            bt.adapterState.collect { s ->
                if (s != AdapterState.ON && (advertiser.isBusy || gatt.isOpen)) {
                    logger.log("PERIPHERAL", "BLUETOOTH ADAPTER WENT OFFLINE: SESSION TERMINATED", Severity.WARNING)
                    stopPeripheral()
                    message.value = "Bluetooth was turned off. The peripheral session was stopped."
                }
            }
        }
        // Advertising failed asynchronously: do not leave a GATT server open.
        scope.launch {
            advertiser.state.collect { s ->
                if (s is AdvState.Failed) { gatt.close(); message.value = s.message }
            }
        }
        // GATT server failed after start: do not advertise a non-functional peripheral.
        scope.launch {
            gatt.state.collect { s ->
                if (s == GattServerState.FAILED && advertiser.isBusy) {
                    advertiser.stop()
                    message.value = "GATT server failed; advertising was stopped."
                }
            }
        }
    }
}
