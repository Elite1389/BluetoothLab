package com.bluetoothlab.presentation.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bluetoothlab.core.navigation.UiActions
import com.bluetoothlab.core.ui.*
import com.bluetoothlab.core.ui.LabColors as C
import com.bluetoothlab.core.utilities.formatDuration
import com.bluetoothlab.core.utilities.formatTime
import com.bluetoothlab.data.bluetooth.AdapterState
import com.bluetoothlab.data.bluetooth.AdvState
import com.bluetoothlab.domain.model.Blocker
import com.bluetoothlab.presentation.LabViewModel

@Composable
fun DashboardScreen(vm: LabViewModel, actions: UiActions, openSettings: () -> Unit) {
    val adv by vm.advState.collectAsStateWithLifecycle()
    val busy by vm.starting.collectAsStateWithLifecycle()
    val blocker by vm.blocker.collectAsStateWithLifecycle()
    val adapter by vm.adapterState.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val clients by vm.clients.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val denied by vm.permanentlyDenied.collectAsStateWithLifecycle()
    val registered by vm.registeredServices.collectAsStateWithLifecycle()
    val tap = rememberTap(settings.haptics)

    val shown: AdvState = if (busy && adv is AdvState.Idle) AdvState.Starting else adv
    val active = shown is AdvState.Advertising
    val now by rememberNow(active)
    val canStart = blocker == null && (shown is AdvState.Idle || shown is AdvState.Failed)
    val canStop = shown is AdvState.Advertising || (shown is AdvState.Starting && !busy)

    ScreenColumn {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(C.Elevated).border(1.dp, C.Cyan.copy(alpha = .6f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Bluetooth, null, tint = C.Cyan) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("BLUETOOTH LAB", color = C.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.sp)
                Text("BLE PERIPHERAL CONTROL CENTER", color = C.TextSecondary, fontSize = 10.sp, letterSpacing = 1.2.sp)
            }
            Icon(
                if (adapter == AdapterState.ON) Icons.Filled.Bluetooth else Icons.Filled.BluetoothDisabled, "Bluetooth status",
                tint = if (adapter == AdapterState.ON) C.Cyan else C.TextSecondary,
            )
            IconButton(onClick = { tap(); openSettings() }) { Icon(Icons.Filled.Settings, "Settings", tint = C.TextSecondary) }
        }

        when (blocker) {
            Blocker.PERMISSIONS -> Banner(Blocker.PERMISSIONS.message, C.Warning,
                if (denied) "Open app settings" else "Grant permissions", if (denied) actions.openAppSettings else actions.requestPermissions)
            Blocker.BT_OFF -> Banner(Blocker.BT_OFF.message, C.Warning, "Turn on Bluetooth", actions.enableBluetooth)
            null -> {}
            else -> Banner(blocker!!.message, C.Error)
        }
        message?.let { Banner(it, C.Error, onDismiss = vm::dismissMessage) }

        LabCard {
            SectionLabel("DEVICE STATUS")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { StatusRing(shown, settings.animations) }
            val (title, color, sub) = when (val s = shown) {
                is AdvState.Advertising -> Triple("ADVERTISING", C.Cyan, "Your BLE peripheral is discoverable.")
                AdvState.Starting -> Triple("STARTING", C.Warning, "Waiting for Android to confirm advertising…")
                is AdvState.Failed -> Triple("ERROR", C.Error, s.message)
                AdvState.Idle -> Triple("INACTIVE", C.TextSecondary, "Advertising is currently stopped.")
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, color = color, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 2.sp)
                Text(sub, color = C.TextSecondary, fontSize = 13.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("START ADVERTISING", { tap(); vm.start() }, Modifier.weight(1f), enabled = canStart)
                PrimaryButton("STOP ADVERTISING", { tap(); vm.stop() }, Modifier.weight(1f), enabled = canStop, color = C.Error)
            }
        }

        LabCard {
            SectionLabel("DEVICE SUMMARY")
            InfoRow("Device name", config.name)
            InfoRow("Advertising mode", "${config.advMode.label} ${config.advMode.interval}")
            InfoRow("Advertised services", config.advertisedUuids.size.toString())
            InfoRow("Registered GATT services", registered.toString())
            InfoRow("Advertising duration",
                (shown as? AdvState.Advertising)?.let { formatDuration(now - it.startedAtWallMs) } ?: "--:--:--")
            InfoRow("Connection state",
                if (clients.isEmpty()) "No client connected" else "${clients.size} client(s) connected",
                valueColor = if (clients.isEmpty()) C.TextSecondary else C.Success)
        }

        LabCard {
            SectionLabel("ACTIVITY OVERVIEW")
            if (events.isEmpty()) Text("No events yet.", color = C.TextSecondary, fontSize = 13.sp)
            events.takeLast(6).reversed().forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dot(severityColor(e.severity))
                    Text(formatTime(e.timestampMs), color = C.TextSecondary, fontSize = 11.sp, fontFamily = MonoFamily)
                    Text(e.message, color = C.TextPrimary, fontSize = 12.sp, maxLines = 1, fontFamily = MonoFamily)
                }
            }
        }
    }
}

/** Ring reflects confirmed state only: pulse/sweep run when AdvertiseCallback.onStartSuccess has fired. */
@Composable
private fun StatusRing(state: AdvState, animationsOn: Boolean) {
    val active = state is AdvState.Advertising
    val tint by animateColorAsState(
        when (state) {
            is AdvState.Advertising -> C.Cyan
            AdvState.Starting -> C.Warning
            is AdvState.Failed -> C.Error
            AdvState.Idle -> C.TextSecondary.copy(alpha = 0.55f)
        }, label = "tint",
    )
    val t = rememberInfiniteTransition(label = "ring")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "pulse")
    val sweep by t.animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "sweep")
    Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            val outer = size.minDimension / 2
            val r = outer * 0.7f
            val c = center
            drawCircle(C.Border, radius = r, style = Stroke(stroke))
            if (active && animationsOn) {
                drawCircle(C.Cyan.copy(alpha = (1 - pulse) * 0.35f), radius = r + (outer - r) * pulse, style = Stroke(2.dp.toPx()))
            }
            when {
                active && animationsOn -> drawArc(tint, sweep, 90f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                active -> drawCircle(tint, radius = r, style = Stroke(stroke))
                state is AdvState.Starting -> drawArc(tint, sweep, 90f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                state is AdvState.Failed -> drawCircle(tint, radius = r, style = Stroke(stroke))
                else -> {}
            }
        }
        Icon(if (state is AdvState.Failed) Icons.Filled.BluetoothDisabled else Icons.Filled.Bluetooth, null, tint = tint, modifier = Modifier.size(52.dp))
    }
}
