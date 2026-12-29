package com.personal.voidlauncher.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.personal.voidlauncher.config.CustomIconConfig
import com.personal.voidlauncher.data.Note
import com.personal.voidlauncher.data.NotesRepository
import com.personal.voidlauncher.data.RewardItem
import com.personal.voidlauncher.ui.theme.VoidColors
import kotlinx.coroutines.launch

private enum class NotesTab(val label: String) {
    NOTES("Notes"),
    REWARDS("Rewards"),
    TRASH("Trash"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesPanelScreen(
    activeNotes: List<Note>,
    trashedNotes: List<Note>,
    todayProgress: Pair<Int, Int>,
    rewards: List<RewardItem>,
    syncStatus: NotesRepository.SyncStatus,
    onSaveNote: (Note) -> Unit,
    onMoveToTrash: (Note) -> Unit,
    onRestoreFromTrash: (Note) -> Unit,
    onDeleteForever: (String) -> Unit,
    onEmptyTrash: () -> Unit,
    onTogglePin: (Note) -> Unit,
    onReorderNotes: (List<String>) -> Unit,
    onSaveReward: (RewardItem) -> Unit,
    onToggleClaimReward: (RewardItem) -> Unit,
    onDeleteReward: (String) -> Unit,
    onOpenShef: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var currentTab by remember { mutableStateOf(NotesTab.NOTES) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var editingNote by remember { mutableStateOf<Note?>(null) }
    var showAddReward by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    // Full-screen rich note editor (Today / Tomorrow / To Do + Formatting + Clock + Draw)
    if (editingNote != null) {
        NoteEditorScreen(
            initialNote = editingNote!!,
            onSaveAndClose = { updated ->
                val hasContent = updated.title.isNotBlank() ||
                    updated.drawingStrokes.isNotEmpty() ||
                    updated.sections.any { sec -> sec.items.any { it.text.isNotBlank() } }
                if (hasContent) onSaveNote(updated)
                editingNote = null
            },
            onMoveToTrash = { note ->
                onMoveToTrash(note)
                editingNote = null
            },
        )
        return
    }

    val allTags = remember(activeNotes) {
        (CustomIconConfig.defaultTags + activeNotes.flatMap { it.tags }).distinct()
    }
    val visibleNotes = remember(activeNotes, selectedTag) {
        if (selectedTag == null) activeNotes else activeNotes.filter { selectedTag in it.tags }
    }

    val listState = rememberLazyListState()
    val localNotes = remember { mutableStateListOf<Note>() }
    var draggingNoteId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visibleNotes, draggingNoteId) {
        if (draggingNoteId == null) {
            localNotes.clear()
            localNotes.addAll(visibleNotes)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(VoidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = VoidColors.Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            when (currentTab) {
                NotesTab.NOTES -> FloatingActionButton(
                    onClick = { editingNote = Note() },
                    containerColor = VoidColors.TextPrimary,
                    contentColor = VoidColors.Background,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "New sheet")
                }
                NotesTab.REWARDS -> FloatingActionButton(
                    onClick = { showAddReward = true },
                    containerColor = VoidColors.TextPrimary,
                    contentColor = VoidColors.Background,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add reward")
                }
                NotesTab.TRASH -> Unit
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Void Notes", style = MaterialTheme.typography.titleLarge)
                    Text(syncStatus.label, style = MaterialTheme.typography.labelMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (selectedTag == null && localNotes.size > 1) "Hold to reorder" else "",
                        style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextMuted.copy(alpha = 0.7f)),
                    )
                    IconButton(
                        onClick = onOpenShef,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Open Shef",
                            tint = VoidColors.Accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Top tab switcher: Notes | Rewards | Trash (count)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NotesTab.entries.forEach { tab ->
                    val label = if (tab == NotesTab.TRASH && trashedNotes.isNotEmpty()) {
                        "Trash (${trashedNotes.size})"
                    } else tab.label
                    TabPill(
                        label = label,
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            when (currentTab) {
                NotesTab.NOTES -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TabPill(label = "All", selected = selectedTag == null, onClick = { selectedTag = null })
                        allTags.forEach { tag ->
                            TabPill(
                                label = "#$tag",
                                selected = selectedTag == tag,
                                onClick = { selectedTag = if (selectedTag == tag) null else tag },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    if (localNotes.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Tap + to open a Today / Tomorrow / To Do sheet.",
                                style = MaterialTheme.typography.bodyMedium.copy(color = VoidColors.TextMuted),
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 96.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(selectedTag, activeNotes.size) {
                                    if (selectedTag != null) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { offset ->
                                            val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                                offset.y >= info.offset && offset.y <= info.offset + info.size
                                            }
                                            if (hit != null && hit.index in localNotes.indices) {
                                                draggingNoteId = localNotes[hit.index].id
                                                dragOffsetY = 0f
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            val currentId = draggingNoteId ?: return@detectDragGesturesAfterLongPress
                                            change.consume()
                                            dragOffsetY += dragAmount.y

                                            val currentIndex = localNotes.indexOfFirst { it.id == currentId }
                                            if (currentIndex == -1) return@detectDragGesturesAfterLongPress

                                            val draggedInfo = listState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.index == currentIndex } ?: return@detectDragGesturesAfterLongPress
                                            val draggedCenter = draggedInfo.offset + dragOffsetY + draggedInfo.size / 2f

                                            val targetInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                                info.index != currentIndex &&
                                                    info.index in localNotes.indices &&
                                                    draggedCenter in info.offset.toFloat()..(info.offset + info.size).toFloat()
                                            }

                                            if (targetInfo != null) {
                                                val moved = localNotes.removeAt(currentIndex)
                                                localNotes.add(targetInfo.index, moved)
                                                dragOffsetY += (draggedInfo.offset - targetInfo.offset).toFloat()
                                            }
                                        },
                                        onDragEnd = {
                                            if (draggingNoteId != null) {
                                                onReorderNotes(localNotes.map { it.id })
                                            }
                                            draggingNoteId = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggingNoteId = null
                                            dragOffsetY = 0f
                                        },
                                    )
                                },
                        ) {
                            itemsIndexed(localNotes, key = { _, it -> it.id }) { _, note ->
                                val isDragging = draggingNoteId == note.id
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { value ->
                                        if (value == SwipeToDismissBoxValue.EndToStart && draggingNoteId == null) {
                                            onMoveToTrash(note)
                                            scope.launch {
                                                val res = snackbarHostState.showSnackbar(
                                                    message = "Moved to Trash (30 days)",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short,
                                                )
                                                if (res == SnackbarResult.ActionPerformed) {
                                                    onRestoreFromTrash(note)
                                                }
                                            }
                                            true
                                        } else false
                                    }
                                )
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    enableDismissFromEndToStart = draggingNoteId == null,
                                    modifier = Modifier
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .graphicsLayer {
                                            if (isDragging) {
                                                translationY = dragOffsetY
                                                scaleX = 1.02f
                                                scaleY = 1.02f
                                                alpha = 0.96f
                                            }
                                        },
                                    backgroundContent = {
                                        val bg by animateColorAsState(
                                            if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                                VoidColors.Danger.copy(alpha = 0.25f)
                                            } else VoidColors.Background,
                                            label = "trashSwipeBg",
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(bg)
                                                .padding(end = 20.dp),
                                            contentAlignment = Alignment.CenterEnd,
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, "Move to Trash", tint = VoidColors.Danger)
                                        }
                                    },
                                ) {
                                    NoteSummaryCard(
                                        note = note,
                                        onClick = { editingNote = note },
                                        onTogglePin = { onTogglePin(note) },
                                    )
                                }
                            }
                        }
                    }
                }

                NotesTab.REWARDS -> {
                    val (done, total) = todayProgress
                    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f

                    // Today Progress Banner
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(VoidColors.Card)
                            .border(0.75.dp, VoidColors.Border, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.EmojiEvents, null, tint = VoidColors.StealthActive, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Today's Progress", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "$done / $total done",
                                style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.StealthActive),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { fraction },
                            color = VoidColors.StealthActive,
                            trackColor = VoidColors.CardElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(rewards, key = { it.id }) { reward ->
                            val unlocked = done >= reward.requiredTodayTasks
                            RewardCard(
                                reward = reward,
                                unlocked = unlocked,
                                currentDone = done,
                                onToggleClaim = { onToggleClaimReward(reward) },
                                onDelete = { onDeleteReward(reward.id) },
                            )
                        }
                    }
                }

                NotesTab.TRASH -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Deleted notes expire in 30 days.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (trashedNotes.isNotEmpty()) {
                            TextButton(onClick = onEmptyTrash) {
                                Text("Empty", color = VoidColors.Danger)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    if (trashedNotes.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Trash is empty.", style = MaterialTheme.typography.bodyMedium.copy(color = VoidColors.TextMuted))
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 96.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(trashedNotes, key = { it.id }) { note ->
                                TrashedNoteCard(
                                    note = note,
                                    onRestore = { onRestoreFromTrash(note) },
                                    onDeleteForever = { onDeleteForever(note.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddReward) {
        AddRewardDialog(
            onDismiss = { showAddReward = false },
            onSave = { item ->
                onSaveReward(item)
                showAddReward = false
            },
        )
    }
}

@Composable
private fun NoteSummaryCard(
    note: Note,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val (done, total) = note.todayCompletedCount()
    val preview = remember(note) { note.previewText() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(VoidColors.Card)
            .border(
                width = 0.75.dp,
                color = if (note.isPinned) VoidColors.Accent.copy(alpha = 0.35f) else VoidColors.Border,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = note.title.ifBlank { "Untitled sheet" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onTogglePin, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = "Pin",
                    tint = if (note.isPinned) VoidColors.TextPrimary else VoidColors.TextMuted.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (preview.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = preview,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (total > 0) {
                Text(
                    text = "Today $done/$total",
                    style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.StealthActive),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(VoidColors.StealthActive.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (note.drawingStrokes.isNotEmpty()) {
                Text(
                    text = "Sketch",
                    style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextSecondary),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(VoidColors.TagBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            note.tags.forEach { tag ->
                Text(
                    text = "#$tag",
                    style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextSecondary),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(VoidColors.TagBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun RewardCard(
    reward: RewardItem,
    unlocked: Boolean,
    currentDone: Int,
    onToggleClaim: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(VoidColors.Card)
            .border(
                width = 0.75.dp,
                color = when {
                    reward.isClaimed -> VoidColors.StealthActive.copy(alpha = 0.45f)
                    unlocked -> VoidColors.Accent.copy(alpha = 0.5f)
                    else -> VoidColors.Border
                },
                shape = RoundedCornerShape(14.dp),
            )
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = reward.rewardTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "After: ${reward.condition}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Outlined.DeleteOutline, "Delete reward", tint = VoidColors.TextMuted, modifier = Modifier.size(16.dp))
            }
        }

        if (reward.assistantNote.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Assistant: ${reward.assistantNote}",
                style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextSecondary),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(VoidColors.Surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    reward.isClaimed -> "Claimed"
                    unlocked -> "Unlocked!"
                    else -> "$currentDone / ${reward.requiredTodayTasks} Today tasks"
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (unlocked || reward.isClaimed) VoidColors.StealthActive else VoidColors.TextMuted,
                ),
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (reward.isClaimed) VoidColors.StealthActive.copy(alpha = 0.2f) else VoidColors.CardElevated)
                    .clickable(onClick = onToggleClaim)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = if (reward.isClaimed) VoidColors.StealthActive else VoidColors.TextPrimary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (reward.isClaimed) "Done" else "Claim",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (reward.isClaimed) VoidColors.StealthActive else VoidColors.TextPrimary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun TrashedNoteCard(
    note: Note,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val daysLeft = note.daysLeftInTrash()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(VoidColors.Card)
            .border(0.75.dp, VoidColors.Border, RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = note.title.ifBlank { "Untitled sheet" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${daysLeft}d left",
                style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.Danger),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onRestore) {
                Icon(Icons.Outlined.RestoreFromTrash, null, tint = VoidColors.TextPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Restore", color = VoidColors.TextPrimary)
            }
            TextButton(onClick = onDeleteForever) {
                Icon(Icons.Outlined.DeleteForever, null, tint = VoidColors.Danger, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Delete forever", color = VoidColors.Danger)
            }
        }
    }
}

@Composable
private fun TabPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            color = if (selected) VoidColors.Background else VoidColors.TextSecondary,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) VoidColors.TextPrimary else VoidColors.Card)
            .border(
                width = 0.75.dp,
                color = if (selected) VoidColors.TextPrimary else VoidColors.Border,
                shape = RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun AddRewardDialog(
    onDismiss: () -> Unit,
    onSave: (RewardItem) -> Unit,
) {
    var condition by remember { mutableStateOf("") }
    var rewardTitle by remember { mutableStateOf("") }
    var requiredTasks by remember { mutableIntStateOf(2) }
    var assistantNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VoidColors.Surface,
        title = { Text("Add Reward", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = condition,
                    onValueChange = { condition = it },
                    placeholder = { Text("Goal (e.g. Finish SQL practice)", color = VoidColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = VoidColors.Border, unfocusedBorderColor = VoidColors.Border, focusedTextColor = VoidColors.TextPrimary, unfocusedTextColor = VoidColors.TextPrimary),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = rewardTitle,
                    onValueChange = { rewardTitle = it },
                    placeholder = { Text("Reward (e.g. Next anime episode)", color = VoidColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = VoidColors.Border, unfocusedBorderColor = VoidColors.Border, focusedTextColor = VoidColors.TextPrimary, unfocusedTextColor = VoidColors.TextPrimary),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = assistantNote,
                    onValueChange = { assistantNote = it },
                    placeholder = { Text("Feedback note (optional)", color = VoidColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = VoidColors.Border, unfocusedBorderColor = VoidColors.Border, focusedTextColor = VoidColors.TextPrimary, unfocusedTextColor = VoidColors.TextPrimary),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Today tasks needed:", style = MaterialTheme.typography.labelMedium)
                    listOf(1, 2, 3, 4).forEach { n ->
                        TabPill(label = "$n", selected = requiredTasks == n, onClick = { requiredTasks = n })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (rewardTitle.isNotBlank()) {
                        onSave(
                            RewardItem(
                                condition = condition.trim().ifBlank { "Complete Today's tasks" },
                                rewardTitle = rewardTitle.trim(),
                                requiredTodayTasks = requiredTasks,
                                assistantNote = assistantNote.trim(),
                            )
                        )
                    }
                }
            ) {
                Text("Save", color = VoidColors.TextPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = VoidColors.TextMuted) }
        },
    )
}
