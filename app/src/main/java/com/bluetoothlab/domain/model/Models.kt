package com.bluetoothlab.domain.model

import java.util.UUID

enum class Severity { INFO, SUCCESS, WARNING, ERROR }

data class LogEvent(
    val id: Long,
    val timestampMs: Long,
    val category: String,
    val message: String,
    val severity: Severity,
)

enum class DeviceCategory(val label: String) {
    GENERIC("Generic Peripheral"), ACCESSORY("Smart Accessory"), SENSOR("Sensor"), CUSTOM("Custom")
}

/** Android exposes three advertising modes instead of a free interval. */
enum class AdvMode(val label: String, val interval: String) {
    LOW_POWER("Low power", "~1000 ms"),
    BALANCED("Balanced", "~250 ms"),
    LOW_LATENCY("Low latency", "~100 ms"),
}

enum class DataType(val label: String) {
    TEXT("Text (UTF-8)"), UINT8("Unsigned 8-bit"), HEX("Raw hex")
}

data class CharacteristicConfig(
    val uuid: String,
    val name: String,
    val dataType: DataType,
    val value: String,
    val read: Boolean,
    val write: Boolean,
    val notify: Boolean,
    val indicate: Boolean,
    val isTestData: Boolean = true,
)

data class ServiceConfig(
    val uuid: String,
    val name: String,
    val characteristics: List<CharacteristicConfig>,
)

const val DEFAULT_SERVICE_UUID = "6e0b1a00-7c3d-4f5a-9b1e-0c4d2a8f1b00"

fun defaultServices(): List<ServiceConfig> = listOf(
    ServiceConfig(
        DEFAULT_SERVICE_UUID, "Lab Test Service",
        listOf(
            CharacteristicConfig("6e0b1a01-7c3d-4f5a-9b1e-0c4d2a8f1b00", "Temperature", DataType.TEXT, "24.5",
                read = true, write = false, notify = true, indicate = false),
            CharacteristicConfig("6e0b1a02-7c3d-4f5a-9b1e-0c4d2a8f1b00", "Battery level", DataType.UINT8, "85",
                read = true, write = false, notify = true, indicate = false),
            CharacteristicConfig("6e0b1a03-7c3d-4f5a-9b1e-0c4d2a8f1b00", "Device status", DataType.TEXT, "READY",
                read = true, write = true, notify = false, indicate = false),
        ),
    )
)

data class DeviceConfig(
    val name: String = "ELITE BLE DEVICE",
    val description: String = "Experimental BLE Peripheral",
    val category: DeviceCategory = DeviceCategory.GENERIC,
    val advMode: AdvMode = AdvMode.BALANCED,
    val connectable: Boolean = true,
    val advertisedUuids: List<String> = listOf(DEFAULT_SERVICE_UUID),
    val manufacturerDataEnabled: Boolean = false,
    val manufacturerDataHex: String = "",
    val services: List<ServiceConfig> = defaultServices(),
)

data class AppSettings(
    val haptics: Boolean = true,
    val animations: Boolean = true,
    val autoCleanup: Boolean = true,
    val advTimeoutSec: Int = 0,
    val maxClients: Int = 1,
)

/** Why the peripheral cannot be started right now. */
enum class Blocker(val message: String) {
    NO_ADAPTER("Bluetooth adapter unavailable on this device."),
    NO_BLE("Bluetooth Low Energy hardware is not available."),
    PERMISSIONS("Bluetooth permissions are missing. Grant them to continue."),
    BT_OFF("Bluetooth is disabled. Turn it on to continue."),
    NO_ADVERTISER("This device does not support BLE peripheral advertising."),
}

data class ClientInfo(
    val address: String,
    val name: String?,
    val connectedAtMs: Long,
    /** characteristic UUID -> 1 (notifications) or 2 (indications) */
    val subscriptions: Map<String, Int>,
)

object UuidUtil {
    private const val BASE_SUFFIX = "-0000-1000-8000-00805f9b34fb"

    /** Accepts 4-digit, 8-digit or full 128-bit UUID text. */
    fun parse(input: String): UUID? {
        val s = input.trim().lowercase()
        return try {
            when {
                Regex("[0-9a-f]{4}").matches(s) -> UUID.fromString("0000$s$BASE_SUFFIX")
                Regex("[0-9a-f]{8}").matches(s) -> UUID.fromString("$s$BASE_SUFFIX")
                s.length == 36 -> UUID.fromString(s)
                else -> null
            }
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    fun is16Bit(u: UUID): Boolean = u.toString().let { it.startsWith("0000") && it.endsWith(BASE_SUFFIX) }

    fun display(uuid: String): String {
        val u = parse(uuid) ?: return uuid.uppercase()
        return if (is16Bit(u)) u.toString().substring(4, 8).uppercase() else u.toString().uppercase()
    }
}
