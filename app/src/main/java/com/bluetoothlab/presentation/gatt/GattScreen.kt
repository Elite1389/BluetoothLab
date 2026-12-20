package com.bluetoothlab.presentation.gatt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bluetoothlab.core.ui.*
import com.bluetoothlab.core.ui.LabColors as C
import com.bluetoothlab.core.utilities.ValueCodec
import com.bluetoothlab.data.bluetooth.AdvState
import com.bluetoothlab.data.bluetooth.GattServerState
import com.bluetoothlab.domain.model.*
import com.bluetoothlab.presentation.LabViewModel
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GattScreen(vm: LabViewModel) {
    val config by vm.config.collectAsStateWithLifecycle()
    val adv by vm.advState.collectAsStateWithLifecycle()
    val gattState by vm.gattState.collectAsStateWithLifecycle()
    val clients by vm.clients.collectAsStateWithLifecycle()
    val values by vm.values.collectAsStateWithLifecycle()
    val regSvc by vm.registeredServices.collectAsStateWithLifecycle()
    val regChr by vm.registeredCharacteristics.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tap = rememberTap(settings.haptics)

    val serverOpen = gattState != GattServerState.CLOSED
    val locked = serverOpen || (adv !is AdvState.Idle && adv !is AdvState.Failed)
    var addServiceOpen by remember { mutableStateOf(false) }
    var addCharFor by remember { mutableStateOf<ServiceConfig?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }

    ScreenColumn {
        ScreenTitle("GATT LAB", "SERVICES, CHARACTERISTICS AND CLIENTS")

        LabCard {
            SectionLabel("GATT SERVER OVERVIEW")
            InfoRow("Server status", gattState.name,
                valueColor = when (gattState) { GattServerState.READY -> C.Success; GattServerState.FAILED -> C.Error
                    GattServerState.REGISTERING -> C.Warning; else -> C.TextSecondary })
            InfoRow("Registered services", if (serverOpen) regSvc.toString() else "0 (configured: ${config.services.size})")
            InfoRow("Registered characteristics", if (serverOpen) regChr.toString() else "0 (configured: ${config.services.sumOf { it.characteristics.size }})")
            InfoRow("Active connections", clients.size.toString())
        }

        feedback?.let { Banner(it, C.Error, onDismiss = { feedback = null }) }
        if (locked) Banner("Services can only be edited while the peripheral is stopped. Values can still be updated live.", C.Warning)

        config.services.forEach { svc ->
            LabCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(svc.name, color = C.TextPrimary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text(UuidUtil.display(svc.uuid), color = C.Cyan, fontSize = 11.sp, fontFamily = MonoFamily)
                    }
                    GhostButton("REMOVE", { tap(); vm.removeService(svc.uuid) }, enabled = !locked, color = C.Error)
                }
                svc.characteristics.forEach { ch ->
                    CharacteristicRow(ch, values[ch.uuid], serverOpen, locked,
                        onRemove = { vm.removeCharacteristic(svc.uuid, ch.uuid) },
                        onApply = { text, notify -> feedback = vm.applyValue(ch, text, notify) })
                }
                GhostButton("ADD CHARACTERISTIC", { addCharFor = svc }, enabled = !locked)
            }
        }
        GhostButton("CREATE SERVICE", { addServiceOpen = true }, Modifier.fillMaxWidth(), enabled = !locked)

        LabCard {
            SectionLabel("CLIENT INTERACTION")
            if (clients.isEmpty()) Text("No client connected.", color = C.TextSecondary, fontSize = 13.sp)
            clients.forEach { cl ->
                InfoRow("Client", cl.name ?: cl.address)
                InfoRow("Address", cl.address)
                InfoRow("Subscriptions", if (cl.subscriptions.isEmpty()) "none"
                else cl.subscriptions.entries.joinToString { (u, t) -> "${UuidUtil.display(u).takeLast(4)}:${if (t == 1) "N" else "I"}" })
            }
            SectionLabel("RECENT GATT EVENTS")
            events.filter { it.category == "GATT" || it.category == "CLIENT" }.takeLast(6).reversed().forEach {
                Text(it.message, color = severityColor(it.severity), fontSize = 11.sp, fontFamily = MonoFamily)
            }
        }
    }

    if (addServiceOpen) AddServiceDialog({ addServiceOpen = false }) { n, u -> vm.addService(n, u) }
    addCharFor?.let { s -> AddCharDialog({ addCharFor = null }) { ch -> vm.addCharacteristic(s.uuid, ch) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacteristicRow(
    ch: CharacteristicConfig, runtime: ByteArray?, serverOpen: Boolean, locked: Boolean,
    onRemove: () -> Unit, onApply: (String, Boolean) -> Unit,
) {
    val current = if (runtime != null) ValueCodec.decode(runtime, ch.dataType) else ch.value
    var text by remember(current) { mutableStateOf(current) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = C.Border)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ch.name, color = C.TextPrimary, fontSize = 14.sp)
                Text(UuidUtil.display(ch.uuid), color = C.Cyan, fontSize = 11.sp, fontFamily = MonoFamily)
            }
            if (ch.isTestData) StatusBadge("TEST DATA", C.Indigo)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ch.read) StatusBadge("READ", C.Success)
            if (ch.write) StatusBadge("WRITE", C.Warning)
            if (ch.notify) StatusBadge("NOTIFY", C.Cyan)
            if (ch.indicate) StatusBadge("INDICATE", C.Indigo)
            StatusBadge(ch.dataType.name, C.TextSecondary)
        }
        LabTextField(text, { text = it }, "Current value (${ch.dataType.label})", mono = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton(if (serverOpen) "SET VALUE" else "SET INITIAL VALUE", { onApply(text, false) })
            if (serverOpen && (ch.notify || ch.indicate)) GhostButton("SET + NOTIFY", { onApply(text, true) })
            Spacer(Modifier.weight(1f))
            GhostButton("REMOVE", onRemove, enabled = !locked, color = C.Error)
        }
    }
}

@Composable
private fun AddServiceDialog(onDismiss: () -> Unit, onAdd: (String, String) -> String?) {
    var name by remember { mutableStateOf("") }
    var uuid by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Card,
        title = { Text("Create service", color = C.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabTextField(name, { name = it }, "Display name")
                LabTextField(uuid, { uuid = it; error = null }, "UUID", mono = true, isError = error != null)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LabChip("Battery 180F", false, { uuid = "180f" })
                    LabChip("Device Info 180A", false, { uuid = "180a" })
                    LabChip("Random", false, { uuid = UUID.randomUUID().toString() })
                }
                Text("Standard UUIDs only reserve the ID; the lab does not enforce their data formats.", color = C.TextSecondary, fontSize = 11.sp)
                error?.let { Text(it, color = C.Error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton({ error = onAdd(name, uuid); if (error == null) onDismiss() }) { Text("Add", color = C.Cyan) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = C.TextSecondary) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCharDialog(onDismiss: () -> Unit, onAdd: (CharacteristicConfig) -> String?) {
    var name by remember { mutableStateOf("") }
    var uuid by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var type by remember { mutableStateOf(DataType.TEXT) }
    var value by remember { mutableStateOf("") }
    var r by remember { mutableStateOf(true) }
    var w by remember { mutableStateOf(false) }
    var n by remember { mutableStateOf(false) }
    var i by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Card,
        title = { Text("Add characteristic", color = C.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabTextField(name, { name = it }, "Display name")
                LabTextField(uuid, { uuid = it; error = null }, "UUID", mono = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DataType.entries.forEach { dt -> LabChip(dt.name, type == dt, { type = dt }) }
                }
                LabTextField(value, { value = it }, "Initial value (test data)", mono = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.Center) {
                    PropBox("READ", r) { r = it }; PropBox("WRITE", w) { w = it }
                    PropBox("NOTIFY", n) { n = it }; PropBox("INDICATE", i) { i = it }
                }
                error?.let { Text(it, color = C.Error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton({
                error = onAdd(CharacteristicConfig(uuid, name, type, value, r, w, n, i, isTestData = true))
                if (error == null) onDismiss()
            }) { Text("Add", color = C.Cyan) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = C.TextSecondary) } },
    )
}

@Composable
private fun PropBox(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange, colors = CheckboxDefaults.colors(checkedColor = C.Cyan, uncheckedColor = C.TextSecondary, checkmarkColor = C.Bg))
        Text(label, color = C.TextPrimary, fontSize = 12.sp)
    }
}
