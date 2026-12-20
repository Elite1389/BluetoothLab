package com.bluetoothlab.domain.usecase

import com.bluetoothlab.core.utilities.ValueCodec
import com.bluetoothlab.domain.model.DeviceConfig
import com.bluetoothlab.domain.model.UuidUtil

data class ConfigIssue(val message: String, val blocking: Boolean)

/** Checks a configuration against real BLE packet limits (31-byte advertising / scan-response payloads). */
object ConfigValidator {
    fun validate(c: DeviceConfig): List<ConfigIssue> {
        val out = mutableListOf<ConfigIssue>()
        if (c.name.isBlank()) out += ConfigIssue("Device name must not be empty.", true)

        val parsed = c.advertisedUuids.map { UuidUtil.parse(it) }
        if (parsed.any { it == null }) out += ConfigIssue("One or more advertised UUIDs are invalid.", true)
        val uuids = parsed.filterNotNull()
        val n16 = uuids.count { UuidUtil.is16Bit(it) }
        val n128 = uuids.size - n16
        var advSize = 3 // flags
        if (n16 > 0) advSize += 2 + 2 * n16
        if (n128 > 0) advSize += 2 + 16 * n128
        if (advSize > 31) out += ConfigIssue(
            "Advertised UUIDs need $advSize bytes; the advertising packet holds 31. Remove UUIDs or use 16-bit ones.", true)

        var scanSize = 2 + c.name.toByteArray(Charsets.UTF_8).size
        if (c.manufacturerDataEnabled) {
            val bytes = ValueCodec.parseHex(c.manufacturerDataHex)
            if (bytes == null) out += ConfigIssue("Manufacturer data must be valid hex.", true)
            else scanSize += 4 + bytes.size
        }
        if (scanSize > 31) out += ConfigIssue(
            "Name plus manufacturer data need $scanSize bytes; the scan response holds 31. " +
                "Shorten the name or the manufacturer data; Android may reject this with DATA_TOO_LARGE.",
            c.manufacturerDataEnabled)

        if (!c.connectable) out += ConfigIssue("Non-connectable advertising: clients cannot open a GATT connection.", false)

        val charUuids = mutableListOf<java.util.UUID>()
        val svcUuids = mutableListOf<java.util.UUID>()
        for (s in c.services) {
            val su = UuidUtil.parse(s.uuid)
            if (su == null) out += ConfigIssue("Service '${s.name}' has an invalid UUID.", true) else svcUuids += su
            for (ch in s.characteristics) {
                val cu = UuidUtil.parse(ch.uuid)
                if (cu == null) out += ConfigIssue("Characteristic '${ch.name}' has an invalid UUID.", true) else charUuids += cu
            }
        }
        if (svcUuids.size != svcUuids.toSet().size) out += ConfigIssue("Duplicate service UUIDs.", true)
        if (charUuids.size != charUuids.toSet().size) out += ConfigIssue("Characteristic UUIDs must be unique across all services.", true)
        uuids.filter { it !in svcUuids }.forEach {
            out += ConfigIssue("Advertised UUID ${UuidUtil.display(it.toString())} is not a registered service.", false)
        }
        return out
    }
}
