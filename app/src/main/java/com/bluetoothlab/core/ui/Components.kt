package com.bluetoothlab.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bluetoothlab.core.ui.LabColors as C
import com.bluetoothlab.domain.model.Severity
import kotlinx.coroutines.delay

@Composable
fun rememberTap(enabled: Boolean): () -> Unit {
    val h = LocalHapticFeedback.current
    return remember(enabled, h) { { if (enabled) h.performHapticFeedback(HapticFeedbackType.LongPress) } }
}

@Composable
fun rememberNow(active: Boolean): State<Long> = produceState(System.currentTimeMillis(), active) {
    if (active) while (true) { value = System.currentTimeMillis(); delay(1000) }
}

fun severityColor(s: Severity): Color = when (s) {
    Severity.INFO -> C.Cyan
    Severity.SUCCESS -> C.Success
    Severity.WARNING -> C.Warning
    Severity.ERROR -> C.Error
}

@Composable
fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content,
    )
}

@Composable
fun LabCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Card)
            .border(1.dp, C.Border, RoundedCornerShape(14.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = C.TextSecondary, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun ScreenTitle(title: String, subtitle: String) {
    Column {
        Text(title, color = C.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text(subtitle, color = C.TextSecondary, fontSize = 12.sp, letterSpacing = 1.sp)
    }
}

@Composable
fun InfoRow(label: String, value: String, mono: Boolean = true, valueColor: Color = C.TextPrimary) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            fontFamily = if (mono) MonoFamily else InterFamily, modifier = Modifier.weight(1.4f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
fun LabChip(text: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, color: Color = C.Cyan) {
    val bg = if (selected) color.copy(alpha = 0.16f) else C.Elevated
    val fg = if (selected) color else C.TextSecondary
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(bg)
            .border(1.dp, if (selected) color else C.Border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    ) { Text(text, color = if (enabled) fg else fg.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
}

@Composable
fun StatusBadge(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = MonoFamily, letterSpacing = 0.8.sp,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
fun Dot(color: Color, size: Int = 8) = Box(Modifier.size(size.dp).clip(CircleShape).background(color))

@Composable
fun LabTextField(
    value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    enabled: Boolean = true, mono: Boolean = false, singleLine: Boolean = true, isError: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) }, enabled = enabled,
        singleLine = singleLine, isError = isError, modifier = modifier.fillMaxWidth(),
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = if (mono) MonoFamily else InterFamily, fontSize = 14.sp, color = C.TextPrimary),
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = C.Cyan, unfocusedBorderColor = C.Border, disabledBorderColor = C.Border.copy(alpha = 0.5f),
            focusedLabelColor = C.Cyan, unfocusedLabelColor = C.TextSecondary, disabledLabelColor = C.TextSecondary.copy(alpha = 0.5f),
            cursorColor = C.Cyan, focusedTextColor = C.TextPrimary, unfocusedTextColor = C.TextPrimary,
            disabledTextColor = C.TextSecondary, errorBorderColor = C.Error,
        ),
    )
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = C.Cyan) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(48.dp), shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = C.Bg,
            disabledContainerColor = C.Elevated, disabledContentColor = C.TextSecondary.copy(alpha = 0.6f)),
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp) }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = C.Cyan) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier, shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (enabled) color.copy(alpha = 0.6f) else C.Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color, disabledContentColor = C.TextSecondary.copy(alpha = 0.5f)),
    ) { Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun Banner(message: String, color: Color, actionLabel: String? = null, onAction: (() -> Unit)? = null, onDismiss: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(message, color = C.TextPrimary, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (actionLabel != null && onAction != null) GhostButton(actionLabel, onAction, color = color)
            if (onDismiss != null) GhostButton("Dismiss", onDismiss, color = C.TextSecondary)
        }
    }
}
