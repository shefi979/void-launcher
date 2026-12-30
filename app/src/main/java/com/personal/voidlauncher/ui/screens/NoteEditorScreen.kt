package com.personal.voidlauncher.ui.screens

import android.content.Intent
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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

@Composable
fun NoteEditorScreen(
    initialNote: Note,
    onSaveAndClose: (Note) -> Unit,
    onMoveToTrash: (Note) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    var title by remember { mutableStateOf(initialNote.title) }
    var isPinned by remember { mutableStateOf(initialNote.isPinned) }
    var selectedTags by remember { mutableStateOf(initialNote.tags.toSet()) }
    var sections by remember { mutableStateOf(initialNote.sections.ifEmpty { Note.defaultSections() }) }
    var strokes by remember { mutableStateOf(initialNote.drawingStrokes) }

    var activeSectionId by remember { mutableStateOf(sections.firstOrNull()?.id) }
    var activeItemId by remember { mutableStateOf<String?>(null) }

    var drawMode by remember { mutableStateOf(false) }
    var selectedColorHex by remember { mutableStateOf(DRAW_COLORS.first()) }
    var isHighlighter by remember { mutableStateOf(false) }
    var currentPoints by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }

    var editingTimeTarget by remember { mutableStateOf<Pair<String, NoteItem>?>(null) }

    var isDraggingClock by remember { mutableStateOf(false) }
    var clockOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var clockDragOffset by remember { mutableStateOf(Offset.Zero) }
    val sectionBounds = remember { mutableStateMapOf<String, Rect>() }
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }
    var scrollContainerBounds by remember { mutableStateOf(Rect.Zero) }
    var hoveredSectionId by remember { mutableStateOf<String?>(null) }

    // Section & subtask drag-to-reorder state (finger-tracked, immune to height differences)
    var draggingSectionId by remember { mutableStateOf<String?>(null) }
    var draggingSectionOffsetY by remember { mutableStateOf(0f) }
    var draggingSectionFingerY by remember { mutableStateOf(0f) }

    var draggingItemSectionId by remember { mutableStateOf<String?>(null) }
    var draggingItemId by remember { mutableStateOf<String?>(null) }
    var draggingItemOffsetY by remember { mutableStateOf(0f) }
    var draggingItemFingerY by remember { mutableStateOf(0f) }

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
    val sectionSpacingPx = with(density) { 14.dp.toPx() }
    val edgeScrollZonePx = with(density) { 96.dp.toPx() }

    // Gentle edge auto-scroll so large blocks can be dragged smoothly across the whole note in one gesture
    LaunchedEffect(draggingSectionId, draggingItemId) {
        if (draggingSectionId == null && draggingItemId == null) return@LaunchedEffect
        while (draggingSectionId != null || draggingItemId != null) {
            val vp = scrollContainerBounds
            if (vp != Rect.Zero) {
                val fy = if (draggingSectionId != null) draggingSectionFingerY else draggingItemFingerY
                val scrollStep = when {
                    fy < vp.top + edgeScrollZonePx -> -18f
                    fy > vp.bottom - edgeScrollZonePx -> 18f
                    else -> 0f
                }
                if (scrollStep != 0f) {
                    val scrolled = scrollState.scrollBy(scrollStep)
                    if (scrolled != 0f) {
                        if (draggingSectionId != null) draggingSectionOffsetY += scrolled
                        if (draggingItemId != null) draggingItemOffsetY += scrolled
                    }
                }
            }
            delay(16L)
        }
    }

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

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        scrollContainerBounds = coords.boundsInRoot()
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState, enabled = !drawMode)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    sections.forEach { section ->
                        // key() keeps pointerInput alive across reorders so drags never stall halfway
                        key(section.id) {
                            val isDropTarget = isDraggingClock && hoveredSectionId == section.id
                            val isDraggingThisSection = draggingSectionId == section.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    // Placed BEFORE graphicsLayer so boundsInRoot() stays in untranslated slot coords
                                    .onGloballyPositioned { coords ->
                                        sectionBounds[section.id] = coords.boundsInRoot()
                                    }
                                    .zIndex(if (isDraggingThisSection) 2f else if (draggingItemSectionId == section.id) 1f else 0f)
                                    .graphicsLayer {
                                        if (isDraggingThisSection) {
                                            translationY = draggingSectionOffsetY
                                            scaleX = 1.015f
                                            scaleY = 1.015f
                                            alpha = 0.96f
                                        }
                                    }
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isDropTarget || isDraggingThisSection) VoidColors.CardElevated else VoidColors.Card)
                                    .border(
                                        width = if (isDropTarget || isDraggingThisSection) 1.5.dp else 0.75.dp,
                                        color = if (isDropTarget || isDraggingThisSection) VoidColors.StealthActive else VoidColors.Border,
                                        shape = RoundedCornerShape(16.dp),
                                    )
                                    .padding(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.DragIndicator,
                                            contentDescription = "Reorder section",
                                            tint = VoidColors.TextMuted.copy(alpha = 0.65f),
                                            modifier = Modifier
                                                .size(28.dp)
                                                .padding(4.dp)
                                                .pointerInput(section.id) {
                                                    detectDragGestures(
                                                        onDragStart = { localOffset ->
                                                            draggingSectionId = section.id
                                                            draggingSectionOffsetY = 0f
                                                            val startRect = sectionBounds[section.id]
                                                            draggingSectionFingerY = (startRect?.top ?: 0f) + localOffset.y
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            draggingSectionOffsetY += dragAmount.y
                                                            draggingSectionFingerY += dragAmount.y
                                                            val currentIdx = sections.indexOfFirst { it.id == section.id }
                                                            if (currentIdx == -1) return@detectDragGestures
                                                            val fingerY = draggingSectionFingerY

                                                            // Only swap with adjacent neighbor when crossing its midpoint
                                                            val targetIdx = when {
                                                                currentIdx > 0 && sectionBounds[sections[currentIdx - 1].id]?.let { fingerY < it.center.y } == true -> currentIdx - 1
                                                                currentIdx < sections.lastIndex && sectionBounds[sections[currentIdx + 1].id]?.let { fingerY > it.center.y } == true -> currentIdx + 1
                                                                else -> -1
                                                            }

                                                            if (targetIdx != -1) {
                                                                val targetRect = sectionBounds[sections[targetIdx].id]
                                                                val mutable = sections.toMutableList()
                                                                val moved = mutable.removeAt(currentIdx)
                                                                mutable.add(targetIdx, moved)
                                                                sections = mutable
                                                                if (targetRect != null) {
                                                                    val shift = targetRect.height + sectionSpacingPx
                                                                    draggingSectionOffsetY += if (targetIdx > currentIdx) -shift else shift
                                                                }
                                                            }
                                                        },
                                                        onDragEnd = {
                                                            draggingSectionId = null
                                                            draggingSectionOffsetY = 0f
                                                        },
                                                        onDragCancel = {
                                                            draggingSectionId = null
                                                            draggingSectionOffsetY = 0f
                                                        },
                                                    )
                                                },
                                        )
                                        Spacer(Modifier.width(4.dp))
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
                                    }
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
                                    key(item.id) {
                                        val isDraggingThisItem = draggingItemSectionId == section.id && draggingItemId == item.id
                                        val itemDragHandleMod = Modifier.pointerInput(section.id, item.id) {
                                            detectDragGestures(
                                                onDragStart = { localOffset ->
                                                    draggingItemSectionId = section.id
                                                    draggingItemId = item.id
                                                    draggingItemOffsetY = 0f
                                                    val startRect = itemBounds[item.id]
                                                    draggingItemFingerY = (startRect?.top ?: 0f) + localOffset.y
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    draggingItemOffsetY += dragAmount.y
                                                    draggingItemFingerY += dragAmount.y
                                                    val currentSec = sections.firstOrNull { it.id == section.id } ?: return@detectDragGestures
                                                    val currentIdx = currentSec.items.indexOfFirst { it.id == item.id }
                                                    if (currentIdx == -1) return@detectDragGestures
                                                    val fingerY = draggingItemFingerY

                                                    val targetIdx = when {
                                                        currentIdx > 0 && itemBounds[currentSec.items[currentIdx - 1].id]?.let { fingerY < it.center.y } == true -> currentIdx - 1
                                                        currentIdx < currentSec.items.lastIndex && itemBounds[currentSec.items[currentIdx + 1].id]?.let { fingerY > it.center.y } == true -> currentIdx + 1
                                                        else -> -1
                                                    }

                                                    if (targetIdx != -1) {
                                                        val targetRect = itemBounds[currentSec.items[targetIdx].id]
                                                        val mutableItems = currentSec.items.toMutableList()
                                                        val moved = mutableItems.removeAt(currentIdx)
                                                        mutableItems.add(targetIdx, moved)
                                                        sections = sections.map { s ->
                                                            if (s.id == section.id) s.copy(items = mutableItems) else s
                                                        }
                                                        if (targetRect != null) {
                                                            val shift = targetRect.height
                                                            draggingItemOffsetY += if (targetIdx > currentIdx) -shift else shift
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    draggingItemSectionId = null
                                                    draggingItemId = null
                                                    draggingItemOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingItemSectionId = null
                                                    draggingItemId = null
                                                    draggingItemOffsetY = 0f
                                                },
                                            )
                                        }
                                        val itemRowMod = Modifier
                                            .onGloballyPositioned { coords ->
                                                itemBounds[item.id] = coords.boundsInRoot()
                                            }
                                            .zIndex(if (isDraggingThisItem) 2f else 0f)
                                            .graphicsLayer {
                                                if (isDraggingThisItem) {
                                                    translationY = draggingItemOffsetY
                                                    scaleX = 1.015f
                                                    scaleY = 1.015f
                                                    alpha = 0.96f
                                                }
                                            }

                                        if (item.type == NoteItemType.TIME) {
                                            TimeBlockRow(
                                                item = item,
                                                dragHandleModifier = itemDragHandleMod,
                                                rowModifier = itemRowMod,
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
                                                dragHandleModifier = itemDragHandleMod,
                                                rowModifier = itemRowMod,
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

            // Bottom formatting + Draw + Clock toolbar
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
