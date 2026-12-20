package com.bluetoothlab.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.os.Build
import com.bluetoothlab.core.utilities.ValueCodec
import com.bluetoothlab.data.logging.EventLogger
import com.bluetoothlab.domain.model.CharacteristicConfig
import com.bluetoothlab.domain.model.ClientInfo
import com.bluetoothlab.domain.model.DataType
import com.bluetoothlab.domain.model.ServiceConfig
import com.bluetoothlab.domain.model.Severity
import com.bluetoothlab.domain.model.UuidUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class GattServerState { CLOSED, REGISTERING, READY, FAILED }

/**
 * Real GATT server. All UI-visible state comes from BluetoothGattServerCallback events.
 * Access control: per-characteristic READ/WRITE flags, CCCD validation against NOTIFY/INDICATE flags,
 * payload validation, no prepared writes, and a maximum number of simultaneous clients.
 */
@SuppressLint("MissingPermission") // permissions are verified by the start use case
class GattServerManager(private val bt: LabBluetoothManager, private val logger: EventLogger) {
    private val _state = MutableStateFlow(GattServerState.CLOSED)
    val state: StateFlow<GattServerState> = _state.asStateFlow()
    private val _clients = MutableStateFlow<List<ClientInfo>>(emptyList())
    val clients: StateFlow<List<ClientInfo>> = _clients.asStateFlow()
    private val _values = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    /** Runtime characteristic values (key = lower-case UUID string). */
    val values: StateFlow<Map<String, ByteArray>> = _values.asStateFlow()
    private val _registeredServices = MutableStateFlow(0)
    val registeredServices: StateFlow<Int> = _registeredServices.asStateFlow()
    private val _registeredChars = MutableStateFlow(0)
    val registeredCharacteristics: StateFlow<Int> = _registeredChars.asStateFlow()

    val isOpen: Boolean get() = _state.value != GattServerState.CLOSED

    private var server: BluetoothGattServer? = null
    private var maxClients = 1
    private val pending = ArrayDeque<BluetoothGattService>()
    private val charConfigs = ConcurrentHashMap<UUID, CharacteristicConfig>()
    private val gattChars = ConcurrentHashMap<UUID, BluetoothGattCharacteristic>()
    private val runtimeValues = ConcurrentHashMap<UUID, ByteArray>()
    private val devices = ConcurrentHashMap<String, BluetoothDevice>()
    private val connectedAt = ConcurrentHashMap<String, Long>()
    private val subs = ConcurrentHashMap<String, ConcurrentHashMap<UUID, Int>>()

    fun open(services: List<ServiceConfig>, maxClients: Int): Boolean {
        if (isOpen) return true
        this.maxClients = maxClients
        val s = try { bt.openGattServer(callback) } catch (e: SecurityException) {
            logger.log("GATT", "GATT SERVER INITIALIZATION FAILED: PERMISSION DENIED", Severity.ERROR); null
        }
        if (s == null) {
            _state.value = GattServerState.FAILED
            logger.log("GATT", "GATT SERVER INITIALIZATION FAILED", Severity.ERROR)
            return false
        }
        server = s
        logger.log("GATT", "BLE SERVER INITIALIZED", Severity.SUCCESS)
        charConfigs.clear(); gattChars.clear(); runtimeValues.clear(); pending.clear()
        _registeredServices.value = 0; _registeredChars.value = 0
        _state.value = GattServerState.REGISTERING

        for (cfg in services) {
            val svc = BluetoothGattService(UuidUtil.parse(cfg.uuid)!!, BluetoothGattService.SERVICE_TYPE_PRIMARY)
            for (ch in cfg.characteristics) {
                val cu = UuidUtil.parse(ch.uuid)!!
                var props = 0; var perms = 0
                if (ch.read) { props = props or BluetoothGattCharacteristic.PROPERTY_READ; perms = perms or BluetoothGattCharacteristic.PERMISSION_READ }
                if (ch.write) { props = props or BluetoothGattCharacteristic.PROPERTY_WRITE; perms = perms or BluetoothGattCharacteristic.PERMISSION_WRITE }
                if (ch.notify) props = props or BluetoothGattCharacteristic.PROPERTY_NOTIFY
                if (ch.indicate) props = props or BluetoothGattCharacteristic.PROPERTY_INDICATE
                val gc = BluetoothGattCharacteristic(cu, props, perms)
                if (ch.notify || ch.indicate) {
                    gc.addDescriptor(BluetoothGattDescriptor(CCCD_UUID,
                        BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
                }
                svc.addCharacteristic(gc)
                charConfigs[cu] = ch
                gattChars[cu] = gc
                runtimeValues[cu] = ValueCodec.encode(ch.value, ch.dataType).getOrDefault(ByteArray(0))
            }
            pending.add(svc)
        }
        publishValues()
        addNext()
        return true
    }

    private fun addNext() {
        val svc = pending.removeFirstOrNull()
        if (svc == null) {
            _state.value = GattServerState.READY
            logger.log("GATT", "ALL ${_registeredServices.value} SERVICE(S) REGISTERED", Severity.SUCCESS)
            return
        }
        val ok = try { server?.addService(svc) ?: false } catch (e: SecurityException) { false }
        if (!ok) fail("SERVICE REGISTRATION FAILED: ${UuidUtil.display(svc.uuid.toString())}")
    }

    private fun fail(msg: String) {
        _state.value = GattServerState.FAILED
        logger.log("GATT", msg, Severity.ERROR)
    }

    fun close() {
        val s = server ?: run { if (_state.value == GattServerState.FAILED) _state.value = GattServerState.CLOSED; return }
        try {
            devices.values.forEach { try { s.cancelConnection(it) } catch (_: Exception) { } }
            s.close()
        } catch (_: Exception) { }
        server = null
        pending.clear(); devices.clear(); connectedAt.clear(); subs.clear()
        _clients.value = emptyList()
        _registeredServices.value = 0; _registeredChars.value = 0
        _state.value = GattServerState.CLOSED
        logger.log("GATT", "GATT SERVER CLOSED")
    }

    /** Updates a characteristic's runtime value and optionally notifies subscribed clients. Returns clients notified. */
    fun setValue(char: CharacteristicConfig, text: String, notify: Boolean): Result<Int> {
        val uuid = UuidUtil.parse(char.uuid) ?: return Result.failure(IllegalArgumentException("Invalid UUID."))
        val bytes = ValueCodec.encode(text, char.dataType).getOrElse { return Result.failure(it) }
        if (bytes.size > MAX_VALUE_BYTES) return Result.failure(IllegalArgumentException("Value exceeds $MAX_VALUE_BYTES bytes."))
        runtimeValues[uuid] = bytes
        publishValues()
        logger.log("GATT", "VALUE SET LOCALLY: ${char.name.uppercase()} = ${ValueCodec.decode(bytes, char.dataType)}")
        if (!notify) return Result.success(0)
        val gc = gattChars[uuid] ?: return Result.success(0)
        var sent = 0
        for ((addr, map) in subs) {
            val type = map[uuid] ?: continue
            val dev = devices[addr] ?: continue
            val confirm = type == 2
            val ok = try {
                notifyCompat(dev, gc, confirm, bytes)
            } catch (e: SecurityException) { false }
            if (ok) sent++
        }
        logger.log("GATT", "${if (sent > 0) "NOTIFICATION" else "NO SUBSCRIBER FOR"} ${char.name.uppercase()} ($sent CLIENT(S))",
            if (sent > 0) Severity.SUCCESS else Severity.WARNING)
        return Result.success(sent)
    }

    @Suppress("DEPRECATION")
    private fun notifyCompat(dev: BluetoothDevice, gc: BluetoothGattCharacteristic, confirm: Boolean, bytes: ByteArray): Boolean {
        val s = server ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            s.notifyCharacteristicChanged(dev, gc, confirm, bytes) == BluetoothGatt.GATT_SUCCESS
        } else {
            gc.value = bytes
            s.notifyCharacteristicChanged(dev, gc, confirm)
        }
    }

    private fun publishValues() { _values.value = runtimeValues.entries.associate { it.key.toString() to it.value.copyOf() } }

    private fun publishClients() {
        _clients.value = devices.values.map { d ->
            ClientInfo(
                address = d.address,
                name = try { d.name } catch (e: SecurityException) { null },
                connectedAtMs = connectedAt[d.address] ?: 0L,
                subscriptions = subs[d.address]?.mapKeys { it.key.toString() }?.toMap() ?: emptyMap(),
            )
        }
    }

    private fun respond(dev: BluetoothDevice, id: Int, status: Int, offset: Int, value: ByteArray?) {
        try { server?.sendResponse(dev, id, status, offset, value) } catch (e: SecurityException) {
            logger.log("GATT", "RESPONSE FAILED: PERMISSION DENIED", Severity.ERROR)
        }
    }

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (devices.size >= maxClients && !devices.containsKey(device.address)) {
                        logger.log("CLIENT", "CONNECTION REJECTED: MAX CLIENTS ($maxClients) REACHED", Severity.WARNING)
                        try { server?.cancelConnection(device) } catch (_: Exception) { }
                        return
                    }
                    devices[device.address] = device
                    connectedAt[device.address] = System.currentTimeMillis()
                    publishClients()
                    logger.log("CLIENT", "CLIENT CONNECTED ${device.address}", Severity.SUCCESS)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (devices.remove(device.address) != null) {
                        connectedAt.remove(device.address); subs.remove(device.address)
                        publishClients()
                        logger.log("CLIENT", "CLIENT DISCONNECTED ${device.address} (status $status)", Severity.INFO)
                    }
                }
            }
        }

        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _registeredServices.value += 1
                _registeredChars.value += service.characteristics.size
                logger.log("GATT", "SERVICE REGISTERED ${UuidUtil.display(service.uuid.toString())}", Severity.SUCCESS)
                addNext()
            } else {
                pending.clear()
                fail("SERVICE REGISTRATION FAILED ${UuidUtil.display(service.uuid.toString())} (status $status)")
            }
        }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, ch: BluetoothGattCharacteristic) {
            val cfg = charConfigs[ch.uuid]
            if (cfg == null) { respond(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null); return }
            if (!cfg.read) {
                respond(device, requestId, BluetoothGatt.GATT_READ_NOT_PERMITTED, offset, null)
                logger.log("GATT", "READ DENIED: ${cfg.name.uppercase()}", Severity.WARNING); return
            }
            val v = runtimeValues[ch.uuid] ?: ByteArray(0)
            if (offset > v.size) { respond(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null); return }
            respond(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, v.copyOfRange(offset, v.size))
            logger.log("GATT", "CHARACTERISTIC READ ${cfg.name.uppercase()} = ${ValueCodec.decode(v, cfg.dataType)}")
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, ch: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
        ) {
            fun reply(status: Int) { if (responseNeeded) respond(device, requestId, status, offset, null) }
            val cfg = charConfigs[ch.uuid]
            when {
                cfg == null -> reply(BluetoothGatt.GATT_FAILURE)
                !cfg.write -> {
                    reply(BluetoothGatt.GATT_WRITE_NOT_PERMITTED)
                    logger.log("GATT", "WRITE DENIED: ${cfg.name.uppercase()}", Severity.WARNING)
                }
                preparedWrite -> {
                    reply(BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED)
                    logger.log("GATT", "PREPARED WRITE NOT SUPPORTED: ${cfg.name.uppercase()}", Severity.WARNING)
                }
                offset != 0 -> reply(BluetoothGatt.GATT_INVALID_OFFSET)
                value == null || value.size > MAX_VALUE_BYTES || (cfg.dataType == DataType.UINT8 && value.size != 1) -> {
                    reply(BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH)
                    logger.log("GATT", "WRITE REJECTED (BAD LENGTH): ${cfg.name.uppercase()}", Severity.WARNING)
                }
                else -> {
                    runtimeValues[ch.uuid] = value.copyOf()
                    publishValues()
                    reply(BluetoothGatt.GATT_SUCCESS)
                    logger.log("GATT", "CHARACTERISTIC WRITE ${cfg.name.uppercase()} = ${ValueCodec.decode(value, cfg.dataType)}", Severity.SUCCESS)
                }
            }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
        ) {
            fun reply(status: Int) { if (responseNeeded) respond(device, requestId, status, offset, null) }
            val cu = descriptor.characteristic.uuid
            val cfg = charConfigs[cu]
            if (descriptor.uuid != CCCD_UUID || cfg == null || preparedWrite || value == null || value.size != 2) {
                reply(BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED); return
            }
            val v = (value[0].toInt() and 0xFF) or ((value[1].toInt() and 0xFF) shl 8)
            val map = subs.getOrPut(device.address) { ConcurrentHashMap() }
            when {
                v == 0 -> { map.remove(cu); logger.log("GATT", "UNSUBSCRIBED ${cfg.name.uppercase()}") }
                v == 1 && cfg.notify -> { map[cu] = 1; logger.log("GATT", "SUBSCRIBED (NOTIFY) ${cfg.name.uppercase()}", Severity.SUCCESS) }
                v == 2 && cfg.indicate -> { map[cu] = 2; logger.log("GATT", "SUBSCRIBED (INDICATE) ${cfg.name.uppercase()}", Severity.SUCCESS) }
                else -> { reply(BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED); return }
            }
            publishClients()
            reply(BluetoothGatt.GATT_SUCCESS)
        }

        override fun onDescriptorReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, descriptor: BluetoothGattDescriptor) {
            val cu = descriptor.characteristic.uuid
            val v = subs[device.address]?.get(cu) ?: 0
            val bytes = byteArrayOf(v.toByte(), 0)
            if (offset > bytes.size) respond(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null)
            else respond(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, bytes.copyOfRange(offset, bytes.size))
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS)
                logger.log("GATT", "NOTIFICATION DELIVERY FAILED (status $status)", Severity.ERROR)
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            logger.log("CLIENT", "MTU NEGOTIATED: $mtu")
        }
    }

    private companion object {
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val MAX_VALUE_BYTES = 512
    }
}
