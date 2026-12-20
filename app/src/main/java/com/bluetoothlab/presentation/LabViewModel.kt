package com.bluetoothlab.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bluetoothlab.AppContainer
import com.bluetoothlab.domain.model.*
import com.bluetoothlab.domain.usecase.StartResult
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class LabViewModel(private val c: AppContainer) : ViewModel() {
    val config = c.repo.config
    val settings = c.repo.settings
    val adapterState = c.bt.adapterState
    val advState = c.advertiser.state
    val gattState = c.gatt.state
    val clients = c.gatt.clients
    val values = c.gatt.values
    val registeredServices = c.gatt.registeredServices
    val registeredCharacteristics = c.gatt.registeredCharacteristics
    val events = c.logger.events
    val missingPermissions = c.permissions.missing
    val message = c.message

    private val _starting = MutableStateFlow(false)
    /** True between pressing Start and the first advertiser state change (GATT registration phase). */
    val starting = _starting.asStateFlow()

    private val _permanentlyDenied = MutableStateFlow(false)
    val permanentlyDenied = _permanentlyDenied.asStateFlow()

    val blocker: StateFlow<Blocker?> = combine(adapterState, missingPermissions) { a, m ->
        c.bt.blocker(a, m.isNotEmpty())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // --- device info (real values, nothing fabricated) ---
    fun bleFeature() = c.bt.hasBleFeature
    fun advertiserAvailable() = c.bt.advertiserAvailable()
    fun multiAdvSupported() = c.bt.multipleAdvertisementSupported()

    fun refreshPermissions() = c.permissions.refresh()
    fun onPermissionResult(permanentlyDenied: Boolean) {
        c.permissions.refresh()
        _permanentlyDenied.value = permanentlyDenied && c.permissions.missingNow().isNotEmpty()
    }

    fun dismissMessage() { c.message.value = null }

    fun start() {
        if (_starting.value || c.advertiser.isBusy) return
        _starting.value = true
        viewModelScope.launch {
            try {
                when (val r = c.startPeripheral()) {
                    is StartResult.Rejected -> c.message.value = r.reason
                    StartResult.Requested -> c.message.value = null
                }
            } finally {
                _starting.value = false
            }
        }
    }

    fun stop() { c.stopPeripheral() }

    fun updateConfig(t: (DeviceConfig) -> DeviceConfig) = c.repo.updateConfig(t)
    fun updateSettings(t: (AppSettings) -> AppSettings) = c.repo.updateSettings(t)

    // --- GATT Lab ---
    fun addService(name: String, uuidText: String): String? {
        val u = UuidUtil.parse(uuidText) ?: return "Invalid UUID. Use 4 hex digits or a full 128-bit UUID."
        if (name.isBlank()) return "Name is required."
        if (config.value.services.any { UuidUtil.parse(it.uuid) == u }) return "A service with this UUID already exists."
        c.repo.updateConfig { it.copy(services = it.services + ServiceConfig(u.toString(), name.trim(), emptyList())) }
        return null
    }

    fun removeService(uuid: String) {
        c.repo.updateConfig { cfg ->
            cfg.copy(services = cfg.services.filterNot { it.uuid == uuid }, advertisedUuids = cfg.advertisedUuids.filterNot { it == uuid })
        }
    }

    fun addCharacteristic(serviceUuid: String, ch: CharacteristicConfig): String? {
        val u = UuidUtil.parse(ch.uuid) ?: return "Invalid UUID."
        if (ch.name.isBlank()) return "Name is required."
        if (!ch.read && !ch.write && !ch.notify && !ch.indicate) return "Select at least one property."
        if (config.value.services.flatMap { it.characteristics }.any { UuidUtil.parse(it.uuid) == u })
            return "Characteristic UUIDs must be unique across all services."
        com.bluetoothlab.core.utilities.ValueCodec.encode(ch.value, ch.dataType).exceptionOrNull()?.let { return it.message }
        val fixed = ch.copy(uuid = u.toString(), name = ch.name.trim())
        c.repo.updateConfig { cfg ->
            cfg.copy(services = cfg.services.map { if (it.uuid == serviceUuid) it.copy(characteristics = it.characteristics + fixed) else it })
        }
        return null
    }

    fun removeCharacteristic(serviceUuid: String, charUuid: String) {
        c.repo.updateConfig { cfg ->
            cfg.copy(services = cfg.services.map {
                if (it.uuid == serviceUuid) it.copy(characteristics = it.characteristics.filterNot { ch -> ch.uuid == charUuid }) else it
            })
        }
    }

    /** Returns an error message or null. While the server is open the value is runtime-only; otherwise it becomes the initial value. */
    fun applyValue(ch: CharacteristicConfig, text: String, notify: Boolean): String? {
        if (c.gatt.isOpen) {
            val r = c.gatt.setValue(ch, text, notify)
            return r.exceptionOrNull()?.message
        }
        com.bluetoothlab.core.utilities.ValueCodec.encode(text, ch.dataType).exceptionOrNull()?.let { return it.message }
        c.repo.updateConfig { cfg ->
            cfg.copy(services = cfg.services.map { s ->
                s.copy(characteristics = s.characteristics.map { if (it.uuid == ch.uuid) it.copy(value = text) else it })
            })
        }
        return null
    }

    fun clearLog() = c.logger.clear()
    fun exportText(): String = c.logger.exportText()

    override fun onCleared() {
        if (settings.value.autoCleanup) {
            c.stopPeripheral()
            c.logger.log("PERIPHERAL", "AUTOMATIC CLEANUP ON APPLICATION CLOSE")
        }
    }

    class Factory(private val c: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LabViewModel(c) as T
    }
}
