package com.personal.voidlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.personal.voidlauncher.data.AppInfo
import com.personal.voidlauncher.data.HomeFolder
import com.personal.voidlauncher.ui.components.AppIconView
import com.personal.voidlauncher.ui.components.ClockHeader
import com.personal.voidlauncher.ui.theme.VoidColors
import com.personal.voidlauncher.ui.theme.relaxedPressable

@Composable
fun HomeScreen(
    allApps: List<AppInfo>,
    pinnedApps: List<AppInfo>,
    folders: List<HomeFolder>,
    iconStyle: String,
    showLabels: Boolean,
    onOpenSettings: () -> Unit,
    onLaunchApp: (String) -> Unit,
    onUnpinApp: (String) -> Unit,
    onCreateFolder: (String, List<String>) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onToggleAppInFolder: (String, String) -> Unit,
    onSwipeUpDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appsByPkg = remember(allApps) { allApps.associateBy { it.packageName } }
    var openFolderId by remember { mutableStateOf<String?>(null) }
    var actionTargetApp by remember { mutableStateOf<AppInfo?>(null) }
    var createGroupSeedPkg by remember { mutableStateOf<String?>(null) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    val openFolder = remember(folders, openFolderId) { folders.firstOrNull { it.id == openFolderId } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VoidColors.Background.copy(alpha = 0.36f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                var totalDrag = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onVerticalDrag = { _, dragAmount -> totalDrag += dragAmount },
                    onDragEnd = { if (totalDrag < -90f) onSwipeUpDrawer() },
                )
            }
            .padding(horizontal = 24.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(14.dp))
            ClockHeader(onOpenSettings = onOpenSettings)

            Spacer(Modifier.weight(1f))

            if (folders.isNotEmpty() || pinnedApps.isNotEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(folders, key = { "folder:${it.id}" }) { folder ->
                        val previewApps = folder.packages.mapNotNull { appsByPkg[it] }.take(4)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(VoidColors.TileRadius))
                                .relaxedPressable(
                                    onClick = { openFolderId = folder.id },
                                    onLongClick = { openFolderId = folder.id },
                                )
                                .padding(vertical = 4.dp),
                        ) {
                            FolderPreviewTile(
                                previewApps = previewApps,
                                iconStyle = iconStyle,
                            )
                            if (showLabels) {
                                Spacer(Modifier.height(7.dp))
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    items(pinnedApps, key = { "app:${it.packageName}" }) { app ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(VoidColors.TileRadius))
                                .relaxedPressable(
                                    onClick = { onLaunchApp(app.packageName) },
                                    onLongClick = { actionTargetApp = app },
                                )
                                .padding(vertical = 4.dp),
                        ) {
                            AppIconView(
                                app = app,
                                iconStyle = iconStyle,
                                size = 56.dp,
                            )
                            if (showLabels) {
                                Spacer(Modifier.height(7.dp))
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(VoidColors.TileRadius))
                    .relaxedPressable(onClick = onSwipeUpDrawer)
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Open apps",
                    tint = VoidColors.TextMuted.copy(alpha = 0.8f),
                    modifier = Modifier.size(24.dp),
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    // Folder popup modal
    if (openFolder != null) {
        FolderOverlayDialog(
            folder = openFolder,
            allApps = allApps,
            appsByPkg = appsByPkg,
            iconStyle = iconStyle,
            onLaunchApp = { pkg ->
                openFolderId = null
                onLaunchApp(pkg)
            },
            onRename = { newName -> onRenameFolder(openFolder.id, newName) },
            onDelete = {
                openFolderId = null
                onDeleteFolder(openFolder.id)
            },
            onToggleApp = { pkg -> onToggleAppInFolder(openFolder.id, pkg) },
            onDismiss = { openFolderId = null },
        )
    }

    // Long-press app quick action sheet (create group / add to group / unpin)
    if (actionTargetApp != null) {
        val target = actionTargetApp!!
        Dialog(onDismissRequest = { actionTargetApp = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(VoidColors.SheetRadius))
                    .background(VoidColors.Surface)
                    .border(1.dp, VoidColors.Border, RoundedCornerShape(VoidColors.SheetRadius))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(target.label, style = MaterialTheme.typography.titleLarge)

                ActionPill("Create new group with this app") {
                    createGroupSeedPkg = target.packageName
                    actionTargetApp = null
                    showCreateGroupDialog = true
                }

                if (folders.isNotEmpty()) {
                    Text(
                        "Add / remove in existing group",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    folders.forEach { folder ->
                        val inside = target.packageName in folder.packages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (inside) VoidColors.CardElevated else VoidColors.Card)
                                .border(0.75.dp, if (inside) VoidColors.Accent.copy(alpha = 0.6f) else VoidColors.Border, RoundedCornerShape(18.dp))
                                .relaxedPressable(onClick = { onToggleAppInFolder(folder.id, target.packageName) })
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(folder.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (inside) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = VoidColors.Accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                ActionPill("Unpin from Home", isDanger = true) {
                    onUnpinApp(target.packageName)
                    actionTargetApp = null
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        var groupName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showCreateGroupDialog = false
                createGroupSeedPkg = null
            },
            containerColor = VoidColors.Surface,
            titleContentColor = VoidColors.TextPrimary,
            textContentColor = VoidColors.TextSecondary,
            shape = RoundedCornerShape(VoidColors.SheetRadius),
            title = { Text("New App Group") },
            text = {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    placeholder = { Text("e.g. Daily, Bank, Study") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VoidColors.Accent,
                        unfocusedBorderColor = VoidColors.Border,
                        focusedTextColor = VoidColors.TextPrimary,
                        unfocusedTextColor = VoidColors.TextPrimary,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val seed = createGroupSeedPkg?.let { listOf(it) } ?: emptyList()
                    onCreateFolder(groupName, seed)
                    showCreateGroupDialog = false
                    createGroupSeedPkg = null
                }) {
                    Text("Create", color = VoidColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateGroupDialog = false
                    createGroupSeedPkg = null
                }) {
                    Text("Cancel", color = VoidColors.TextMuted)
                }
            },
        )
    }
}

@Composable
private fun FolderPreviewTile(
    previewApps: List<AppInfo>,
    iconStyle: String,
) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(if (VoidColors.IsRelaxed) 20.dp else 14.dp))
            .background(VoidColors.Card.copy(alpha = 0.85f))
            .border(1.dp, VoidColors.Accent.copy(alpha = 0.65f), RoundedCornerShape(if (VoidColors.IsRelaxed) 20.dp else 14.dp))
            .padding(6.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                previewApps.getOrNull(0)?.let { AppIconView(it, iconStyle, size = 19.dp) } ?: Spacer(Modifier.size(19.dp))
                previewApps.getOrNull(1)?.let { AppIconView(it, iconStyle, size = 19.dp) } ?: Spacer(Modifier.size(19.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                previewApps.getOrNull(2)?.let { AppIconView(it, iconStyle, size = 19.dp) } ?: Spacer(Modifier.size(19.dp))
                previewApps.getOrNull(3)?.let { AppIconView(it, iconStyle, size = 19.dp) } ?: Spacer(Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun FolderOverlayDialog(
    folder: HomeFolder,
    allApps: List<AppInfo>,
    appsByPkg: Map<String, AppInfo>,
    iconStyle: String,
    onLaunchApp: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onToggleApp: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editingApps by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var draftName by remember(folder.name) { mutableStateOf(folder.name) }
    val folderApps = folder.packages.mapNotNull { appsByPkg[it] }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(VoidColors.SheetRadius))
                .background(VoidColors.Surface)
                .border(1.dp, VoidColors.Border, RoundedCornerShape(VoidColors.SheetRadius))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (renaming) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    IconButton(onClick = {
                        onRename(draftName)
                        renaming = false
                    }) {
                        Icon(Icons.Outlined.Check, contentDescription = "Save name", tint = VoidColors.Accent)
                    }
                } else {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { renaming = true }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = VoidColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { editingApps = !editingApps }) {
                        Icon(
                            imageVector = if (editingApps) Icons.Outlined.Check else Icons.Outlined.Add,
                            contentDescription = if (editingApps) "Done" else "Edit apps",
                            tint = VoidColors.Accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete group", tint = VoidColors.Danger, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (editingApps) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(allApps, key = { it.packageName }) { app ->
                        val inside = app.packageName in folder.packages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (inside) VoidColors.CardElevated else VoidColors.Surface)
                                .clickable { onToggleApp(app.packageName) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIconView(app, iconStyle, size = 34.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(app.label, style = MaterialTheme.typography.bodyMedium.copy(color = VoidColors.TextPrimary), modifier = Modifier.weight(1f))
                            if (inside) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = VoidColors.Accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            } else if (folderApps.isEmpty()) {
                Text(
                    "Tap + to add apps to this group.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                ) {
                    items(folderApps, key = { it.packageName }) { app ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .relaxedPressable(onClick = { onLaunchApp(app.packageName) })
                                .padding(vertical = 4.dp),
                        ) {
                            AppIconView(app, iconStyle, size = 50.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    label: String,
    isDanger: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium.copy(
            color = if (isDanger) VoidColors.Danger else VoidColors.TextPrimary,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(VoidColors.Card)
            .border(0.75.dp, if (isDanger) VoidColors.Danger.copy(alpha = 0.4f) else VoidColors.Border, RoundedCornerShape(18.dp))
            .relaxedPressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}
