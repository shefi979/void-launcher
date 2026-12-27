package com.personal.voidlauncher.ui.screens

import android.content.Intent
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.personal.voidlauncher.config.CustomIconConfig
import com.personal.voidlauncher.data.DrawingStroke
import com.personal.voidlauncher.data.Note
import com.personal.voidlauncher.data.NoteItem
import com.personal.voidlauncher.data.NoteItemType
import com.personal.voidlauncher.data.NoteSection
import com.personal.voidlauncher.data.StrokePoint
import com.personal.voidlauncher.data.TimeBlockMode
import com.personal.voidlauncher.ui.theme.VoidColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val DRAW_COLORS = listOf(
    "#F4F4F5", // Soft white
    "#FFE066", // Warm highlighter yellow
    "#34D399", // Mint green
    "#60A5FA", // Sky blue
    "#F87171", // Coral red
)

@Composable
fun NoteEditorScreen(
    initialNote: Note,
    onSaveAndClose: (Note) -> Unit,
    onMoveToTrash: (Note) -> Unit,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(initialNote.title) }
    var isPinned by remember { mutableStateOf(initialNote.isPinned) }
    var selectedTags by remember { mutableStateOf(initialNote.tags.toSet()) }
    var sections by remember { mutableStateOf(initialNote.sections.ifEmpty { Note.defaultSections() }) }
    var strokes by remember { mutableStateOf(initialNote.drawingStrokes) }

    // Focused row tracking for the Bold/Italic/Underline/Highlight toolbar
    var activeSectionId by remember { mutableStateOf(sections.firstOrNull()?.id) }
    var activeItemId by remember { mutableStateOf<String?>(null) }

    // Drawing overlay mode
    var drawMode by remember { mutableStateOf(false) }
    var selectedColorHex by remember { mutableStateOf(DRAW_COLORS.first()) }
    var isHighlighter by remember { mutableStateOf(false) }
    var currentPoints by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }

    // Time block editor sheet state
    var editingTimeTarget by remember { mutableStateOf<Pair<String, NoteItem>?>(null) }

    // Draggable Clock icon state
    var isDraggingClock by remember { mutableStateOf(false) }
    var clockOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var clockDragOffset by remember { mutableStateOf(Offset.Zero) }
    val sectionBounds = remember { mutableStateMapOf<String, Rect>() }
    var hoveredSectionId by remember { mutableStateOf<String?>(null) }

    // Custom section creation & 5s hold-to-delete state
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var newSectionName by remember { mutableStateOf("") }
    var holdingDeleteSectionId by remember { mutableStateOf<String?>(null) }
    var holdDeleteProgress by remember { mutableStateOf(0f) }

    LaunchedEffect(holdingDeleteSectionId) {
        val targetId = holdingDeleteSectionId ?: run {
            holdDeleteProgress = 0f
            return@LaunchedEffect
        }
        val totalMs = 5000L
        val stepMs = 50L
        var elapsed = 0L
        while (holdingDeleteSectionId == targetId && elapsed < totalMs) {
            delay(stepMs)
            elapsed += stepMs
            holdDeleteProgress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        }
        if (holdingDeleteSectionId == targetId && elapsed >= totalMs) {
            sections = sections.filterNot { it.id == targetId }
            Toast.makeText(context, "Section deleted", Toast.LENGTH_SHORT).show()
            holdingDeleteSectionId = null
            holdDeleteProgress = 0f
        }
    }

    val scrollState = rememberScrollState()

    fun buildCurrentNote(): Note = initialNote.copy(
        title = title.trim(),
        isPinned = isPinned,
        tags = selectedTags.toList(),
        sections = sections,
        drawingStrokes = strokes,
    )

    fun updateItem(sectionId: String, itemId: String, transform: (NoteItem) -> NoteItem) {
        sections = sections.map { sec ->
            if (sec.id != sectionId) sec
            else sec.copy(items = sec.items.map { if (it.id == itemId) transform(it) else it })
        }
    }

    fun addItem(sectionId: String, item: NoteItem) {
        sections = sections.map { sec ->
            if (sec.id != sectionId) sec
            else sec.copy(items = sec.items + item)
        }
    }

    fun removeItem(sectionId: String, itemId: String) {
        sections = sections.map { sec ->
            if (sec.id != sectionId) sec
            else sec.copy(items = sec.items.filterNot { it.id == itemId })
        }
    }

    fun activeItem(): NoteItem? {
        val sid = activeSectionId ?: return null
        val iid = activeItemId ?: return null
        return sections.firstOrNull { it.id == sid }?.items?.firstOrNull { it.id == iid }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onSaveAndClose(buildCurrentNote()) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Save and go back",
                        tint = VoidColors.TextPrimary,
                    )
                }
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    cursorBrush = SolidColor(VoidColors.TextPrimary),
                    textStyle = MaterialTheme.typography.titleLarge.copy(color = VoidColors.TextPrimary),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (title.isEmpty()) {
                                Text("Sheet title…", style = MaterialTheme.typography.titleLarge.copy(color = VoidColors.TextMuted))
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { isPinned = !isPinned }) {
                    Icon(
                        imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = "Pin sheet",
                        tint = if (isPinned) VoidColors.TextPrimary else VoidColors.TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = { onMoveToTrash(buildCurrentNote()) }) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Move to Trash",
                        tint = VoidColors.TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Tag selector strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CustomIconConfig.defaultTags.forEach { tag ->
                    val active = tag in selectedTags
                    Text(
                        text = "#$tag",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (active) VoidColors.Background else VoidColors.TextSecondary,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) VoidColors.TextPrimary else VoidColors.Card)
                            .border(0.75.dp, if (active) VoidColors.TextPrimary else VoidColors.Border, RoundedCornerShape(50))
                            .clickable {
                                selectedTags = if (active) selectedTags - tag else selectedTags + tag
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            if (drawMode) {
                DrawingToolbar(
                    selectedColorHex = selectedColorHex,
                    isHighlighter = isHighlighter,
                    canUndo = strokes.isNotEmpty(),
                    onSelectColor = { selectedColorHex = it },
                    onToggleHighlighter = { isHighlighter = !isHighlighter },
                    onUndo = { if (strokes.isNotEmpty()) strokes = strokes.dropLast(1) },
                    onClear = { strokes = emptyList() },
                )
            }

            // Main Note Sheet + Transparent Drawing Overlay directly over the text
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState, enabled = !drawMode)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    sections.forEach { section ->
                        val isDropTarget = isDraggingClock && hoveredSectionId == section.id
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    sectionBounds[section.id] = coords.boundsInRoot()
                                }
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isDropTarget) VoidColors.CardElevated else VoidColors.Card)
                                .border(
                                    width = if (isDropTarget) 1.5.dp else 0.75.dp,
                                    color = if (isDropTarget) VoidColors.StealthActive else VoidColors.Border,
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .padding(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = section.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = when {
                                            holdingDeleteSectionId == section.id -> VoidColors.Danger
                                            section.title.equals("Today", true) -> VoidColors.TextPrimary
                                            else -> VoidColors.TextSecondary
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .pointerInput(section.id) {
                                            detectTapGestures(
                                                onPress = {
                                                    holdingDeleteSectionId = section.id
                                                    tryAwaitRelease()
                                                    if (holdingDeleteSectionId == section.id) {
                                                        holdingDeleteSectionId = null
                                                    }
                                                },
                                            )
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                                if (isDropTarget) {
                                    Text(
                                        text = "Drop Clock here",
                                        style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.StealthActive),
                                    )
                                } else {
                                    Text(
                                        text = "+ Task",
                                        style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextMuted),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                val newItem = NoteItem(type = NoteItemType.TASK, text = "")
                                                addItem(section.id, newItem)
                                                activeSectionId = section.id
                                                activeItemId = newItem.id
                                            }
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }

                            if (holdingDeleteSectionId == section.id) {
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { holdDeleteProgress },
                                    color = VoidColors.Danger,
                                    trackColor = VoidColors.Border,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(99)),
                                )
                                Text(
                                    text = "Hold 5s to delete section…",
                                    style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.Danger),
                                    fontSize = 11.sp,
                                )
                            }

                            Spacer(Modifier.height(6.dp))

                            section.items.forEach { item ->
                                if (item.type == NoteItemType.TIME) {
                                    TimeBlockRow(
                                        item = item,
                                        onClickModify = { editingTimeTarget = section.id to item },
                                        onDelete = { removeItem(section.id, item.id) },
                                        onUpdateElapsed = { ms ->
                                            updateItem(section.id, item.id) { it.copy(stopwatchElapsedMs = ms) }
                                        },
                                    )
                                } else {
                                    TaskRow(
                                        item = item,
                                        isFocused = activeItemId == item.id,
                                        onFocus = {
                                            activeSectionId = section.id
                                            activeItemId = item.id
                                        },
                                        onToggleCheck = {
                                            updateItem(section.id, item.id) { it.copy(checked = !it.checked) }
                                        },
                                        onTextChange = { txt ->
                                            updateItem(section.id, item.id) { it.copy(text = txt) }
                                        },
                                        onDelete = { removeItem(section.id, item.id) },
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(VoidColors.Card)
                            .border(0.75.dp, VoidColors.Border, RoundedCornerShape(14.dp))
                            .clickable {
                                newSectionName = ""
                                showAddSectionDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Add section",
                            tint = VoidColors.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Add custom section",
                            style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextSecondary),
                        )
                    }

                    Spacer(Modifier.height(80.dp))
                }

                // Transparent freehand drawing layer ON TOP of text
                DrawingOverlay(
                    strokes = strokes,
                    currentPoints = currentPoints,
                    currentColorHex = selectedColorHex,
                    currentIsHighlighter = isHighlighter,
                    drawEnabled = drawMode,
                    onStrokeStart = { pt -> currentPoints = listOf(pt) },
                    onStrokeMove = { pt -> currentPoints = currentPoints + pt },
                    onStrokeEnd = {
                        if (currentPoints.isNotEmpty()) {
                            strokes = strokes + DrawingStroke(
                                colorHex = selectedColorHex,
                                widthDp = if (isHighlighter) 16f else 2.8f,
                                isHighlighter = isHighlighter,
                                points = currentPoints,
                            )
                        }
                        currentPoints = emptyList()
                    },
                )
            }

            // Bottom Formatting + Items Bar (B / I / U / Highlight / Draw / Draggable Clock)
            val focused = activeItem()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(VoidColors.Surface)
                    .border(0.75.dp, VoidColors.Border)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    FormatToggleBtn(
                        icon = Icons.Outlined.FormatBold,
                        desc = "Bold",
                        active = focused?.style?.bold == true,
                        onClick = {
                            val sid = activeSectionId ?: return@FormatToggleBtn
                            val iid = activeItemId ?: return@FormatToggleBtn
                            updateItem(sid, iid) { it.copy(style = it.style.copy(bold = !it.style.bold)) }
                        },
                    )
                    FormatToggleBtn(
                        icon = Icons.Outlined.FormatItalic,
                        desc = "Italic",
                        active = focused?.style?.italic == true,
                        onClick = {
                            val sid = activeSectionId ?: return@FormatToggleBtn
                            val iid = activeItemId ?: return@FormatToggleBtn
                            updateItem(sid, iid) { it.copy(style = it.style.copy(italic = !it.style.italic)) }
                        },
                    )
                    FormatToggleBtn(
                        icon = Icons.Outlined.FormatUnderlined,
                        desc = "Underline",
                        active = focused?.style?.underline == true,
                        onClick = {
                            val sid = activeSectionId ?: return@FormatToggleBtn
                            val iid = activeItemId ?: return@FormatToggleBtn
                            updateItem(sid, iid) { it.copy(style = it.style.copy(underline = !it.style.underline)) }
                        },
                    )
                    // Highlight button (warm yellow translucent pill)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (focused?.style?.highlightColorHex != null) Color(0x55FFE066)
                                else Color.Transparent
                            )
                            .clickable {
                                val sid = activeSectionId ?: return@clickable
                                val iid = activeItemId ?: return@clickable
                                updateItem(sid, iid) {
                                    val next = if (it.style.highlightColorHex != null) null else "#4DFFE066"
                                    it.copy(style = it.style.copy(highlightColorHex = next))
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "H",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = if (focused?.style?.highlightColorHex != null) Color(0xFFFFE066) else VoidColors.TextSecondary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Draw over text toggle
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (drawMode) VoidColors.TextPrimary else VoidColors.Card)
                            .border(0.75.dp, VoidColors.Border, RoundedCornerShape(10.dp))
                            .clickable { drawMode = !drawMode }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Brush,
                            contentDescription = "Draw over text",
                            tint = if (drawMode) VoidColors.Background else VoidColors.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (drawMode) "Done" else "Draw",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (drawMode) VoidColors.Background else VoidColors.TextPrimary,
                            ),
                        )
                    }

                    // Draggable Clock item (drag onto any section OR tap to insert!)
                    Row(
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                val b = coords.boundsInRoot()
                                clockOriginInRoot = Offset(b.center.x, b.center.y)
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(VoidColors.CardElevated)
                            .border(0.75.dp, VoidColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable {
                                val targetSid = activeSectionId ?: sections.first().id
                                val newTime = NoteItem(
                                    type = NoteItemType.TIME,
                                    text = "Focus session",
                                    timeMode = TimeBlockMode.ALARM,
                                    alarmHour = 9,
                                    alarmMinute = 0,
                                )
                                addItem(targetSid, newTime)
                                editingTimeTarget = targetSid to newTime
                            }
                            .pointerInput(sections) {
                                detectDragGestures(
                                    onDragStart = {
                                        isDraggingClock = true
                                        clockDragOffset = Offset.Zero
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        clockDragOffset += dragAmount
                                        val finger = clockOriginInRoot + clockDragOffset
                                        hoveredSectionId = sectionBounds.entries.firstOrNull { it.value.contains(finger) }?.key
                                    },
                                    onDragCancel = {
                                        isDraggingClock = false
                                        clockDragOffset = Offset.Zero
                                        hoveredSectionId = null
                                    },
                                    onDragEnd = {
                                        val targetSid = hoveredSectionId
                                        if (targetSid != null) {
                                            val newTime = NoteItem(
                                                type = NoteItemType.TIME,
                                                text = "Scheduled task",
                                                timeMode = TimeBlockMode.ALARM,
                                                alarmHour = 9,
                                                alarmMinute = 0,
                                            )
                                            addItem(targetSid, newTime)
                                            editingTimeTarget = targetSid to newTime
                                        }
                                        isDraggingClock = false
                                        clockDragOffset = Offset.Zero
                                        hoveredSectionId = null
                                    },
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = "Drag Clock to any section",
                            tint = VoidColors.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Clock",
                            style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextPrimary),
                        )
                    }
                }
            }
        }

        // Floating pill preview while dragging Clock icon
        if (isDraggingClock) {
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (clockOriginInRoot.x + clockDragOffset.x - 42f).roundToInt(),
                            (clockOriginInRoot.y + clockDragOffset.y - 120f).roundToInt(),
                        )
                    }
                    .clip(RoundedCornerShape(50))
                    .background(VoidColors.TextPrimary)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Schedule, null, tint = VoidColors.Background, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Drop on section", style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.Background))
                }
            }
        }
    }

    if (showAddSectionDialog) {
        AlertDialog(
            onDismissRequest = { showAddSectionDialog = false },
            containerColor = VoidColors.Surface,
            titleContentColor = VoidColors.TextPrimary,
            textContentColor = VoidColors.TextPrimary,
            title = { Text("New section") },
            text = {
                OutlinedTextField(
                    value = newSectionName,
                    onValueChange = { newSectionName = it },
                    singleLine = true,
                    placeholder = { Text("e.g. Gym, BANM, 5-Year Plan", color = VoidColors.TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VoidColors.Border,
                        unfocusedBorderColor = VoidColors.Border,
                        focusedTextColor = VoidColors.TextPrimary,
                        unfocusedTextColor = VoidColors.TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = newSectionName.trim()
                        if (clean.isNotEmpty()) {
                            val newSec = NoteSection(
                                title = clean,
                                items = listOf(NoteItem(type = NoteItemType.TASK, text = "")),
                            )
                            sections = sections + newSec
                            activeSectionId = newSec.id
                        }
                        showAddSectionDialog = false
                    },
                ) {
                    Text("Add", color = VoidColors.TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSectionDialog = false }) {
                    Text("Cancel", color = VoidColors.TextMuted)
                }
            },
        )
    }

    // Time Block Modifier Bottom Sheet (Alarm / Timer / Stopwatch)
    editingTimeTarget?.let { (sectionId, item) ->
        TimeBlockModifierSheet(
            initialItem = item,
            onDismiss = { editingTimeTarget = null },
            onSave = { updated ->
                updateItem(sectionId, item.id) { updated }
                editingTimeTarget = null
            },
            onTriggerSystemAlarm = { label, h, m ->
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, h)
                    putExtra(AlarmClock.EXTRA_MINUTES, m)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "VoidLauncher Task" })
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    Toast.makeText(context, "Could not open Clock app", Toast.LENGTH_SHORT).show()
                }
            },
            onTriggerSystemTimer = { label, seconds ->
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "VoidLauncher Timer" })
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    Toast.makeText(context, "Could not open Clock app", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

@Composable
private fun TaskRow(
    item: NoteItem,
    isFocused: Boolean,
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
        modifier = Modifier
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
private fun TimeBlockRow(
    item: NoteItem,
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(VoidColors.Surface)
            .border(0.75.dp, VoidColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable { onClickModify() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
private fun DrawingOverlay(
    strokes: List<DrawingStroke>,
    currentPoints: List<StrokePoint>,
    currentColorHex: String,
    currentIsHighlighter: Boolean,
    drawEnabled: Boolean,
    onStrokeStart: (StrokePoint) -> Unit,
    onStrokeMove: (StrokePoint) -> Unit,
    onStrokeEnd: () -> Unit,
) {
    val gestureMod = if (drawEnabled) {
        Modifier.pointerInput(currentColorHex, currentIsHighlighter) {
            detectDragGestures(
                onDragStart = { offset ->
                    val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onStrokeStart(StrokePoint(nx, ny))
                },
                onDrag = { change, _ ->
                    change.consume()
                    val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onStrokeMove(StrokePoint(nx, ny))
                },
                onDragEnd = { onStrokeEnd() },
                onDragCancel = { onStrokeEnd() },
            )
        }
    } else {
        Modifier
    }

    Canvas(modifier = Modifier.fillMaxSize().then(gestureMod)) {
        fun drawStroke(points: List<StrokePoint>, colorHex: String, widthDp: Float, highlighter: Boolean) {
            if (points.size < 2) return
            val path = Path().apply {
                moveTo(points.first().x * size.width, points.first().y * size.height)
                for (i in 1 until points.size) {
                    lineTo(points[i].x * size.width, points[i].y * size.height)
                }
            }
            val rawColor = runCatching { Color(colorHex.toColorInt()) }.getOrDefault(Color.White)
            drawPath(
                path = path,
                color = if (highlighter) rawColor.copy(alpha = 0.35f) else rawColor,
                style = Stroke(
                    width = widthDp.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        strokes.forEach { st -> drawStroke(st.points, st.colorHex, st.widthDp, st.isHighlighter) }
        if (currentPoints.size >= 2) {
            drawStroke(
                currentPoints,
                currentColorHex,
                if (currentIsHighlighter) 16f else 2.8f,
                currentIsHighlighter,
            )
        }
    }
}

@Composable
private fun DrawingToolbar(
    selectedColorHex: String,
    isHighlighter: Boolean,
    canUndo: Boolean,
    onSelectColor: (String) -> Unit,
    onToggleHighlighter: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(VoidColors.Card)
            .border(0.75.dp, VoidColors.Border)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            DRAW_COLORS.forEach { hex ->
                val c = Color(hex.toColorInt())
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(
                            width = if (selectedColorHex == hex) 2.dp else 0.75.dp,
                            color = if (selectedColorHex == hex) VoidColors.Background else VoidColors.Border,
                            shape = CircleShape,
                        )
                        .clickable { onSelectColor(hex) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (isHighlighter) "Marker" else "Pen",
                style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextPrimary),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(VoidColors.CardElevated)
                    .clickable(onClick = onToggleHighlighter)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Outlined.Undo, "Undo", tint = if (canUndo) VoidColors.TextPrimary else VoidColors.TextMuted, modifier = Modifier.size(18.dp))
            }
            TextButton(onClick = onClear) {
                Text("Clear", color = VoidColors.Danger, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun FormatToggleBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
private fun TimeBlockModifierSheet(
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
    var timerMin by remember { mutableIntStateOf((initialItem.timerSeconds / 60).coerceAtLeast(1)) }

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
                                    color = if (timerMin == m) VoidColors.Background else VoidColors.TextSecondary,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (timerMin == m) VoidColors.TextPrimary else VoidColors.Card)
                                    .clickable { timerMin = m }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                    Button(
                        onClick = { onTriggerSystemTimer(label, timerMin * 60) },
                        colors = ButtonDefaults.buttonColors(containerColor = VoidColors.CardElevated, contentColor = VoidColors.TextPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Start System Timer (${timerMin}m)")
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
                            timerSeconds = timerMin * 60,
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
