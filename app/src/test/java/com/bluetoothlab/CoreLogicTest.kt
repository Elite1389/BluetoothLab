package com.bluetoothlab

import com.bluetoothlab.core.utilities.ValueCodec
import com.bluetoothlab.domain.model.*
import com.bluetoothlab.domain.usecase.ConfigValidator
import org.junit.Assert.*
import org.junit.Test

class CoreLogicTest {
    @Test fun uint8_roundTrip() {
        assertEquals("85", ValueCodec.decode(ValueCodec.encode("85", DataType.UINT8).getOrThrow(), DataType.UINT8))
        assertTrue(ValueCodec.encode("256", DataType.UINT8).isFailure)
    }

    @Test fun hex_parsing() {
        assertArrayEquals(byteArrayOf(0x01, 0xAB.toByte()), ValueCodec.parseHex("01 ab"))
        assertNull(ValueCodec.parseHex("0"))
        assertNull(ValueCodec.parseHex("zz"))
    }

    @Test fun uuid_parsing() {
        assertEquals("0000180f-0000-1000-8000-00805f9b34fb", UuidUtil.parse("180F")?.toString())
        assertNull(UuidUtil.parse("not-a-uuid"))
        assertEquals("180F", UuidUtil.display("0000180f-0000-1000-8000-00805f9b34fb"))
    }

    @Test fun defaultConfig_hasNoBlockingIssues() {
        assertTrue(ConfigValidator.validate(DeviceConfig()).none { it.blocking })
    }

    @Test fun twoLong128BitUuids_exceedAdvertisingPacket() {
        val c = DeviceConfig(advertisedUuids = listOf(DEFAULT_SERVICE_UUID, "6e0b1a99-7c3d-4f5a-9b1e-0c4d2a8f1b00"))
        assertTrue(ConfigValidator.validate(c).any { it.blocking })
    }

    @Test fun duplicateCharacteristicUuids_areRejected() {
        val ch = defaultServices().first().characteristics.first()
        val c = DeviceConfig(services = listOf(ServiceConfig(DEFAULT_SERVICE_UUID, "A", listOf(ch, ch))))
        assertTrue(ConfigValidator.validate(c).any { it.blocking })
    }
}
