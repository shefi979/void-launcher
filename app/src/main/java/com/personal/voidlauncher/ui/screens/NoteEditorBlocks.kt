package com.personal.voidlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.personal.voidlauncher.data.NoteItem
import com.personal.voidlauncher.data.TimeBlockMode
import com.personal.voidlauncher.ui.theme.VoidColors
import kotlinx.coroutines.delay

@Composable
internal fun TaskRow(
    item: NoteItem,
    isFocused: Boolean,
    dragHandleModifier: Modifier = Modifier,
    rowModifier: Modifier = Modifier,
    onFocus: () -> Unit,
    onToggleCheck: () -> Unit,
    onTextChange: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val highlightColor = remember(item.style.highlightColorHex) {
        item.style.highlightColorHex?.let { runCatching { Color(it.toColorInt()) }.getOrNull() }
    }
    val deco = remember(item.checked, item.style.underline) {
        when {
            item.checked && item.style.underline -> TextDecoration.combine(listOf(TextDecoration.LineThrough, TextDecoration.Underline))
            item.checked -> TextDecoration.LineThrough
            item.style.underline -> TextDecoration.Underline
            else -> TextDecoration.None
        }
    }

    Row(
        modifier = rowModifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    highlightColor != null -> highlightColor
                    isFocused -> VoidColors.CardElevated
                    else -> Color.Transparent
                }
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.DragIndicator,
            contentDescription = "Reorder task",
            tint = VoidColors.TextMuted.copy(alpha = 0.45f),
            modifier = dragHandleModifier
                .size(20.dp)
                .padding(start = 2.dp),
        )
        Checkbox(
            checked = item.checked,
            onCheckedChange = { onToggleCheck() },
            colors = CheckboxDefaults.colors(
                checkedColor = VoidColors.TextPrimary,
                uncheckedColor = VoidColors.TextMuted,
                checkmarkColor = VoidColors.Background,
            ),
            modifier = Modifier.size(36.dp),
        )
        BasicTextField(
            value = item.text,
            onValueChange = onTextChange,
            cursorBrush = SolidColor(VoidColors.TextPrimary),
            textStyle = TextStyle(
                color = if (item.checked) VoidColors.TextMuted else VoidColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (item.style.bold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (item.style.italic) FontStyle.Italic else FontStyle.Normal,
                textDecoration = deco,
            ),
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (item.text.isEmpty()) {
                        Text("Write task…", color = VoidColors.TextMuted.copy(alpha = 0.6f), fontSize = 14.sp)
                    }
                    inner()
                }
            },
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { if (it.isFocused) onFocus() }
                .padding(vertical = 8.dp, horizontal = 4.dp),
        )
        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Remove row",
                tint = VoidColors.TextMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
internal fun TimeBlockRow(
    item: NoteItem,
    dragHandleModifier: Modifier = Modifier,
    rowModifier: Modifier = Modifier,
    onClickModify: () -> Unit,
    onDelete: () -> Unit,
    onUpdateElapsed: (Long) -> Unit,
) {
    var running by remember { mutableStateOf(false) }
    var remainingSec by remember(item.timerSeconds) { mutableIntStateOf(item.timerSeconds) }
    var elapsedMs by remember(item.stopwatchElapsedMs) { mutableLongStateOf(item.stopwatchElapsedMs) }

    LaunchedEffect(running, item.timeMode) {
        if (!running) return@LaunchedEffect
        when (item.timeMode) {
            TimeBlockMode.TIMER -> {
                while (running && remainingSec > 0) {
                    delay(1000L)
                    remainingSec -= 1
                }
                running = false
            }
            TimeBlockMode.STOPWATCH -> {
                while (running) {
                    delay(200L)
                    elapsedMs += 200L
                    if (elapsedMs % 1000L == 0L) onUpdateElapsed(elapsedMs)
                }
            }
            TimeBlockMode.ALARM -> running = false
        }
    }

    val badgeText = when (item.timeMode) {
        TimeBlockMode.ALARM -> String.format("%02d:%02d", item.alarmHour, item.alarmMinute)
        TimeBlockMode.TIMER -> String.format("%02d:%02d", remainingSec / 60, remainingSec % 60)
        TimeBlockMode.STOPWATCH -> {
            val totalSec = elapsedMs / 1000L
            String.format("%02d:%02d", totalSec / 60, totalSec % 60)
        }
    }
    val modeIcon = when (item.timeMode) {
        TimeBlockMode.ALARM -> Icons.Outlined.Alarm
        TimeBlockMode.TIMER -> Icons.Outlined.Timer
        TimeBlockMode.STOPWATCH -> Icons.Outlined.Schedule
    }

    Row(
        modifier = rowModifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(VoidColors.Surface)
            .border(0.75.dp, VoidColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable { onClickModify() }
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.DragIndicator,
            contentDescription = "Reorder block",
            tint = VoidColors.TextMuted.copy(alpha = 0.45f),
            modifier = dragHandleModifier.size(20.dp),
        )
        Spacer(Modifier.width(4.dp))
        Icon(modeIcon, contentDescription = null, tint = VoidColors.TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.text.ifBlank { "Time block" },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "${item.timeMode.name.lowercase().replaceFirstChar { it.uppercase() }} · $badgeText",
                style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.StealthActive),
            )
        }

        if (item.timeMode == TimeBlockMode.TIMER || item.timeMode == TimeBlockMode.STOPWATCH) {
            IconButton(
                onClick = { running = !running },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (running) "Pause" else "Start",
                    tint = VoidColors.TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = {
                    running = false
                    if (item.timeMode == TimeBlockMode.TIMER) {
                        remainingSec = item.timerSeconds
                    } else {
                        elapsedMs = 0L
                        onUpdateElapsed(0L)
                    }
                },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Reset",
                    tint = VoidColors.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Remove", tint = VoidColors.TextMuted, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
internal fun FormatToggleBtn(
    icon: ImageVector,
    desc: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) VoidColors.CardElevated else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (active) VoidColors.TextPrimary else VoidColors.TextSecondary,
            modifier = Modifier.size(19.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeBlockModifierSheet(
    initialItem: NoteItem,
    onDismiss: () -> Unit,
    onSave: (NoteItem) -> Unit,
    onTriggerSystemAlarm: (String, Int, Int) -> Unit,
    onTriggerSystemTimer: (String, Int) -> Unit,
) {
    var mode by remember { mutableStateOf(initialItem.timeMode) }
    var label by remember { mutableStateOf(initialItem.text) }
    var hour by remember { mutableIntStateOf(initialItem.alarmHour) }
    var minute by remember { mutableIntStateOf(initialItem.alarmMinute) }
    var timerMin by remember { mutableIntStateOf((initialItem.timerSeconds / 60).coerceAtLeast(0)) }
    var timerSec by remember { mutableIntStateOf((initialItem.timerSeconds % 60).coerceIn(0, 59)) }
    val totalTimerSec = (timerMin * 60 + timerSec).coerceAtLeast(1)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = VoidColors.Surface,
        contentColor = VoidColors.TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Modify Clock Block", style = MaterialTheme.typography.titleLarge)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeBlockMode.entries.forEach { m ->
                    val active = m == mode
                    Text(
                        text = m.name.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (active) VoidColors.Background else VoidColors.TextSecondary,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) VoidColors.TextPrimary else VoidColors.Card)
                            .clickable { mode = m }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                placeholder = { Text("Task / alarm label", color = VoidColors.TextMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = VoidColors.Border,
                    unfocusedBorderColor = VoidColors.Border,
                    focusedTextColor = VoidColors.TextPrimary,
                    unfocusedTextColor = VoidColors.TextPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            when (mode) {
                TimeBlockMode.ALARM -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StepperPill("Hour", String.format("%02d", hour),
                            onMinus = { hour = (hour + 23) % 24 },
                            onPlus = { hour = (hour + 1) % 24 },
                        )
                        Spacer(Modifier.width(16.dp))
                        StepperPill("Min", String.format("%02d", minute),
                            onMinus = { minute = (minute + 55) % 60 },
                            onPlus = { minute = (minute + 5) % 60 },
                        )
                    }
                    Button(
                        onClick = { onTriggerSystemAlarm(label, hour, minute) },
                        colors = ButtonDefaults.buttonColors(containerColor = VoidColors.CardElevated, contentColor = VoidColors.TextPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Set Real Phone Alarm (${String.format("%02d:%02d", hour, minute)})")
                    }
                }
                TimeBlockMode.TIMER -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 25, 45, 60).forEach { m ->
                            Text(
                                text = "${m}m",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (timerMin == m && timerSec == 0) VoidColors.Background else VoidColors.TextSecondary,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (timerMin == m && timerSec == 0) VoidColors.TextPrimary else VoidColors.Card)
                                    .clickable {
                                        timerMin = m
                                        timerSec = 0
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StepperPill(
                            "Min",
                            String.format("%02d", timerMin),
                            onMinus = { timerMin = (timerMin - 1).coerceAtLeast(0) },
                            onPlus = { timerMin = (timerMin + 1).coerceAtMost(240) },
                        )
                        Spacer(Modifier.width(16.dp))
                        StepperPill(
                            "Sec",
                            String.format("%02d", timerSec),
                            onMinus = { timerSec = (timerSec + 55) % 60 },
                            onPlus = { timerSec = (timerSec + 5) % 60 },
                        )
                    }
                    Button(
                        onClick = { onTriggerSystemTimer(label, totalTimerSec) },
                        colors = ButtonDefaults.buttonColors(containerColor = VoidColors.CardElevated, contentColor = VoidColors.TextPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Start System Timer (${String.format("%02d:%02d", timerMin, timerSec)})")
                    }
                }
                TimeBlockMode.STOPWATCH -> {
                    Text(
                        text = "Adds a live Start / Pause / Reset stopwatch right inside this row.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Button(
                onClick = {
                    onSave(
                        initialItem.copy(
                            text = label.trim().ifBlank { mode.name.lowercase().replaceFirstChar { it.uppercase() } },
                            timeMode = mode,
                            alarmHour = hour,
                            alarmMinute = minute,
                            timerSeconds = totalTimerSec,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = VoidColors.TextPrimary, contentColor = VoidColors.Background),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save Clock Block")
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun StepperPill(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(VoidColors.Card)
                .border(0.75.dp, VoidColors.Border, RoundedCornerShape(12.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onMinus) { Text("-", color = VoidColors.TextPrimary, fontSize = 18.sp) }
            Text(value, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onPlus) { Text("+", color = VoidColors.TextPrimary, fontSize = 18.sp) }
        }
    }
}
