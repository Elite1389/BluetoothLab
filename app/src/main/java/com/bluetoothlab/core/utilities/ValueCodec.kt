package com.bluetoothlab.core.utilities

import com.bluetoothlab.domain.model.DataType

object ValueCodec {
    fun parseHex(text: String): ByteArray? {
        val s = text.replace(" ", "").replace(":", "")
        if (s.length % 2 != 0 || !s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    fun encode(text: String, type: DataType): Result<ByteArray> = when (type) {
        DataType.TEXT -> Result.success(text.toByteArray(Charsets.UTF_8))
        DataType.UINT8 -> {
            val n = text.trim().toIntOrNull()
            if (n != null && n in 0..255) Result.success(byteArrayOf(n.toByte()))
            else Result.failure(IllegalArgumentException("Unsigned 8-bit values must be 0-255."))
        }
        DataType.HEX -> parseHex(text)?.let { Result.success(it) }
            ?: Result.failure(IllegalArgumentException("Hex values need an even number of hex digits."))
    }

    fun decode(bytes: ByteArray, type: DataType): String = when (type) {
        DataType.TEXT -> String(bytes, Charsets.UTF_8)
        DataType.UINT8 -> if (bytes.isEmpty()) "" else (bytes[0].toInt() and 0xFF).toString()
        DataType.HEX -> bytes.joinToString(" ") { "%02X".format(it) }
    }
}
