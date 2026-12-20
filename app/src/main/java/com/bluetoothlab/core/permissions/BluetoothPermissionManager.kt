package com.bluetoothlab.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.bluetoothlab.data.logging.EventLogger
import com.bluetoothlab.domain.model.Severity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android 12+: BLUETOOTH_CONNECT + BLUETOOTH_ADVERTISE (no SCAN, no location: the app never scans).
 * Android 11 and lower: legacy BLUETOOTH/BLUETOOTH_ADMIN are install-time, nothing to request.
 */
class BluetoothPermissionManager(private val context: Context, private val logger: EventLogger) {
    val required: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        else emptyArray()

    private val _missing = MutableStateFlow(computeMissing())
    val missing: StateFlow<List<String>> = _missing.asStateFlow()

    fun missingNow(): List<String> = computeMissing()

    fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun refresh() {
        val old = _missing.value
        val now = computeMissing()
        if (old != now) {
            _missing.value = now
            if (now.isEmpty()) logger.log("PERMISSION", "BLUETOOTH PERMISSIONS GRANTED", Severity.SUCCESS)
            else logger.log("PERMISSION", "BLUETOOTH PERMISSIONS CHANGED: ${now.size} MISSING", Severity.WARNING)
        }
    }

    private fun computeMissing() = required.filter { !isGranted(it) }
}
