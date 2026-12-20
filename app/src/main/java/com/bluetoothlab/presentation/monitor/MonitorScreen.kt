package com.bluetoothlab.presentation.monitor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bluetoothlab.core.navigation.UiActions
import com.bluetoothlab.core.ui.*
import com.bluetoothlab.core.ui.LabColors as C
import com.bluetoothlab.core.utilities.formatDuration
import com.bluetoothlab.core.utilities.formatTime
import com.bluetoothlab.domain.model.LogEvent
import com.bluetoothlab.presentation.LabViewModel

@Composable
fun MonitorScreen(vm: LabViewModel, actions: UiActions) {
    val live by vm.events.collectAsStateWithLifecycle()
    val clients by vm.clients.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tap = rememberTap(settings.haptics)
    // Pause freezes the *display*; the logger keeps recording real events.
    var snapshot by remember { mutableStateOf<List<LogEvent>?>(null) }
    val shown = snapshot ?: live
    val now by rememberNow(clients.isNotEmpty())

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ScreenTitle("LIVE MONITOR", "REAL-TIME GATT DIAGNOSTICS") }
        item {
            LabCard {
                SectionLabel("CONNECTION MONITORING")
                val cl = clients.firstOrNull()
                InfoRow("Connection status", if (cl == null) "NO CLIENT" else "CONNECTED", valueColor = if (cl == null) C.TextSecondary else C.Success)
                if (cl != null) {
                    InfoRow("Client", cl.name ?: "unnamed")
                    InfoRow("Address", cl.address)
                    InfoRow("Connection duration", formatDuration(now - cl.connectedAtMs))
                    InfoRow("Subscriptions", cl.subscriptions.size.toString())
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GhostButton("CLEAR LOG", { tap(); vm.clearLog(); snapshot = snapshot?.let { emptyList() } })
                GhostButton("EXPORT LOG", { tap(); actions.shareText(vm.exportText()) }, enabled = live.isNotEmpty())
                GhostButton(if (snapshot == null) "PAUSE" else "RESUME", { tap(); snapshot = if (snapshot == null) live else null },
                    color = if (snapshot == null) C.Cyan else C.Warning)
            }
        }
        if (snapshot != null) item { StatusBadge("PAUSED · ${live.size - (snapshot?.size ?: 0)} NEW EVENT(S) RECORDED", C.Warning) }
        if (shown.isEmpty()) item { Text("No events recorded.", color = C.TextSecondary, fontSize = 13.sp) }
        items(shown.asReversed(), key = { it.id }) { e ->
            Row(
                Modifier.fillMaxWidth().background(C.Card).padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.padding(top = 4.dp)) { Dot(severityColor(e.severity)) }
                Column {
                    Text("[${formatTime(e.timestampMs)}] ${e.message}", color = C.TextPrimary, fontSize = 12.sp, fontFamily = MonoFamily)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusBadge(e.severity.name, severityColor(e.severity))
                        StatusBadge(e.category, C.TextSecondary)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}
