package com.bluetoothlab.presentation.device

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bluetoothlab.core.ui.*
import com.bluetoothlab.core.ui.LabColors as C
import com.bluetoothlab.data.bluetooth.AdvState
import com.bluetoothlab.domain.model.*
import com.bluetoothlab.domain.usecase.ConfigValidator
import com.bluetoothlab.presentation.LabViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceScreen(vm: LabViewModel) {
    val config by vm.config.collectAsStateWithLifecycle()
    val adv by vm.advState.collectAsStateWithLifecycle()
    val adapter by vm.adapterState.collectAsStateWithLifecycle()
    val gattState by vm.gattState.collectAsStateWithLifecycle()
    val locked = adv !is AdvState.Idle && adv !is AdvState.Failed
    val issues = remember(config) { ConfigValidator.validate(config) }
    var uuidInput by remember { mutableStateOf("") }
    var uuidError by remember { mutableStateOf<String?>(null) }

    ScreenColumn {
        ScreenTitle("DEVICE", "CONFIGURE THE SIMULATED PERIPHERAL")
        if (locked) Banner("Stop advertising to edit the configuration.", C.Warning)
        issues.forEach { Banner(it.message, if (it.blocking) C.Error else C.Warning) }

        LabCard {
            SectionLabel("DEVICE IDENTITY")
            LabTextField(config.name, { v -> vm.updateConfig { it.copy(name = v) } }, "Device name (advertised local name)", enabled = !locked)
            LabTextField(config.description, { v -> vm.updateConfig { it.copy(description = v) } }, "Device description (local label only)", enabled = !locked)
            Text("Category (descriptive label only)", color = C.TextSecondary, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DeviceCategory.entries.forEach { cat ->
                    LabChip(cat.label, config.category == cat, { vm.updateConfig { it.copy(category = cat) } }, enabled = !locked)
                }
            }
            Text("The name is applied to the Bluetooth adapter for the duration of the session and restored when advertising stops.",
                color = C.TextSecondary, fontSize = 11.sp)
        }

        LabCard {
            SectionLabel("ADVERTISING")
            Text("Interval (Android offers three modes, not a free value)", color = C.TextSecondary, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdvMode.entries.forEach { m ->
                    LabChip("${m.label} ${m.interval}", config.advMode == m, { vm.updateConfig { it.copy(advMode = m) } }, enabled = !locked)
                }
            }
            ToggleRow("Connectable advertising", config.connectable, !locked) { v -> vm.updateConfig { it.copy(connectable = v) } }

            Text("Advertised service UUIDs", color = C.TextSecondary, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                config.advertisedUuids.forEach { u ->
                    LabChip("${UuidUtil.display(u)}  ✕", true, { vm.updateConfig { it.copy(advertisedUuids = it.advertisedUuids - u) } }, enabled = !locked)
                }
            }
            LabTextField(uuidInput, { uuidInput = it; uuidError = null }, "Add UUID (4 hex digits or 128-bit)", enabled = !locked, mono = true, isError = uuidError != null)
            uuidError?.let { Text(it, color = C.Error, fontSize = 12.sp) }
            GhostButton("ADD UUID", {
                val u = UuidUtil.parse(uuidInput)
                when {
                    u == null -> uuidError = "Invalid UUID."
                    config.advertisedUuids.any { UuidUtil.parse(it) == u } -> uuidError = "UUID already advertised."
                    else -> { vm.updateConfig { it.copy(advertisedUuids = it.advertisedUuids + u.toString()) }; uuidInput = "" }
                }
            }, enabled = !locked && uuidInput.isNotBlank())

            ToggleRow("Manufacturer data (test device, company ID 0xFFFF)", config.manufacturerDataEnabled, !locked) { v ->
                vm.updateConfig { it.copy(manufacturerDataEnabled = v) }
            }
            if (config.manufacturerDataEnabled) {
                LabTextField(config.manufacturerDataHex, { v -> vm.updateConfig { it.copy(manufacturerDataHex = v) } },
                    "Payload (hex)", enabled = !locked, mono = true)
            }
        }

        LabCard {
            SectionLabel("DEVICE INFORMATION")
            InfoRow("Bluetooth adapter", adapter.name)
            InfoRow("BLE hardware feature", if (vm.bleFeature()) "Present" else "Absent")
            InfoRow("BLE advertiser",
                when (vm.advertiserAvailable()) { true -> "Available"; false -> "Unavailable"; null -> "Unknown (Bluetooth off)" })
            InfoRow("Multiple advertisement", if (vm.multiAdvSupported()) "Supported" else "Not supported")
            InfoRow("GATT server", if (gattState.name == "CLOSED") "Verified when peripheral starts" else gattState.name)
            InfoRow("Android version", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            InfoRow("Manufacturer", Build.MANUFACTURER)
            InfoRow("Model", Build.MODEL)
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked, onChange, enabled = enabled, colors = SwitchDefaults.colors(
            checkedThumbColor = C.Bg, checkedTrackColor = C.Cyan, uncheckedThumbColor = C.TextSecondary, uncheckedTrackColor = C.Elevated))
    }
}
