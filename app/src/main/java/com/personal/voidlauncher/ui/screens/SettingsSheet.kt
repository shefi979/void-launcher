package com.personal.voidlauncher.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.personal.voidlauncher.service.StealthMediaListenerService
import com.personal.voidlauncher.service.VolumeAccessibilityService
import com.personal.voidlauncher.ui.theme.VoidColors
import com.personal.voidlauncher.ui.theme.VoidPalettes
import com.personal.voidlauncher.ui.theme.relaxedPressable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    themePaletteId: String,
    uiStyle: String,
    volumeBarStyle: String,
    iconStyle: String,
    whatsAppOnlyLockScreen: Boolean,
    autoFocusSearch: Boolean,
    showLabelsOnHome: Boolean,
    onThemePaletteChange: (String) -> Unit,
    onUiStyleChange: (String) -> Unit,
    onVolumeBarStyleChange: (String) -> Unit,
    onIconStyleChange: (String) -> Unit,
    onWhatsAppOnlyChange: (Boolean) -> Unit,
    onAutoFocusChange: (Boolean) -> Unit,
    onShowLabelsChange: (Boolean) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var hasNotifAccess by remember {
        mutableStateOf(StealthMediaListenerService.isNotificationAccessGranted(context))
    }
    var hasVolumeService by remember {
        mutableStateOf(VolumeAccessibilityService.isEnabledInSettings(context))
    }
    var showNewGroupDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VoidColors.Surface,
        contentColor = VoidColors.TextPrimary,
        shape = RoundedCornerShape(topStart = VoidColors.SheetRadius, topEnd = VoidColors.SheetRadius),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.titleLarge)

            SectionLabel("Design Feel")
            ChoiceRow(
                options = listOf(
                    "relaxed" to "Relaxed (Soft & Tactile)",
                    "classic" to "Default (Classic)",
                ),
                selectedId = uiStyle,
                onSelect = onUiStyleChange,
            )

            SectionLabel("Theme Palette")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VoidPalettes.all.forEach { pal ->
                    val selected = pal.id == themePaletteId
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) VoidColors.CardElevated else VoidColors.Card)
                            .border(if (selected) 1.5.dp else 0.75.dp, if (selected) pal.accent else VoidColors.Border, RoundedCornerShape(50))
                            .relaxedPressable(onClick = { onThemePaletteChange(pal.id) })
                            .padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(14.dp).clip(CircleShape).background(pal.accent).border(1.dp, pal.background, CircleShape),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(pal.name, style = MaterialTheme.typography.labelMedium.copy(color = if (selected) VoidColors.TextPrimary else VoidColors.TextSecondary))
                    }
                }
            }

            SectionLabel("Home Groups")
            ActionRow(
                title = "Create new app group on Home",
                subtitle = "Long-press any Home app to add/move it into groups, or tap a group to manage it.",
                highlight = false,
                onClick = { showNewGroupDialog = true },
            )

            SectionLabel("App Icon Style")
            ChoiceRow(
                options = listOf(
                    "floating" to "Floating",
                    "original" to "Original",
                    "soft_tint" to "Soft Tint",
                    "mono_box" to "Mono Box",
                ),
                selectedId = iconStyle,
                onSelect = onIconStyleChange,
            )

            SectionLabel("Volume Bar Style")
            ChoiceRow(
                options = listOf(
                    "vertical_pill" to "Vertical Pill",
                    "top_bar" to "Top Bar",
                    "compact_badge" to "Compact %",
                    "system" to "Phone Default",
                ),
                selectedId = volumeBarStyle,
                onSelect = onVolumeBarStyleChange,
            )
            ActionRow(
                title = if (hasVolumeService) "Volume Bar in Other Apps: Active" else "Enable Volume Bar in Other Apps",
                subtitle = "Turn on 'VoidLauncher Volume Bar' in Accessibility Settings so your custom bar works inside every app.",
                highlight = !hasVolumeService && volumeBarStyle != "system",
                onClick = {
                    hasVolumeService = VolumeAccessibilityService.isEnabledInSettings(context)
                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                },
            )

            SectionLabel("Notifications & Lock Screen")
            SettingToggleRow(
                title = "IG, WhatsApp & Gmail only on lock screen",
                subtitle = "Keeps IG, WhatsApp & Gmail on lock screen. Everything else still appears in your Swipe-Right panel.",
                checked = whatsAppOnlyLockScreen,
                onCheckedChange = { enabled ->
                    hasNotifAccess = StealthMediaListenerService.isNotificationAccessGranted(context)
                    if (enabled && !hasNotifAccess) {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                    onWhatsAppOnlyChange(enabled)
                },
            )
            ActionRow(
                title = if (hasNotifAccess) "Notification Access: Granted" else "Grant Notification Access",
                subtitle = "Required for Swipe-Right Notifications & title-free media controls.",
                highlight = !hasNotifAccess,
                onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            )

            SectionLabel("Appearance")
            SettingToggleRow(
                title = "Show app labels on Home",
                subtitle = "Toggle off for an icon-only grid.",
                checked = showLabelsOnHome,
                onCheckedChange = onShowLabelsChange,
            )
            SettingToggleRow(
                title = "Auto-focus drawer search",
                subtitle = "Keep OFF so keyboard never pops up on unlock or Recents.",
                checked = autoFocusSearch,
                onCheckedChange = onAutoFocusChange,
            )

            SectionLabel("Phone Settings")
            ActionRow(
                title = "Set as Default Home App",
                subtitle = "Choose VoidLauncher or switch back to System launcher.",
                highlight = false,
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
                        .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                },
            )
            ActionRow(
                title = "Lock Screen & Notifications",
                subtitle = "Open Xiaomi / Android notification privacy controls.",
                highlight = false,
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS)) }
                        .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                },
            )
            ActionRow(
                title = "Wallpaper & Display",
                subtitle = "Open phone wallpaper and display settings.",
                highlight = false,
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
                        .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                },
            )
            ActionRow(
                title = "All Phone Settings",
                subtitle = "Open Android / HyperOS Settings directly.",
                highlight = false,
                onClick = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) },
            )

            Spacer(Modifier.height(8.dp))
            Text(
                text = "VoidLauncher v${com.personal.voidlauncher.BuildConfig.VERSION_NAME} (${com.personal.voidlauncher.BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(14.dp))
        }
    }

    if (showNewGroupDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewGroupDialog = false },
            containerColor = VoidColors.Surface,
            titleContentColor = VoidColors.TextPrimary,
            shape = RoundedCornerShape(VoidColors.SheetRadius),
            title = { Text("New Home Group") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("e.g. Study, Bank, Daily") },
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
                    onCreateFolder(name)
                    showNewGroupDialog = false
                }) {
                    Text("Create", color = VoidColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewGroupDialog = false }) {
                    Text("Cancel", color = VoidColors.TextMuted)
                }
            },
        )
    }
}

@Composable
private fun ChoiceRow(
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (id, label) ->
            val selected = id == selectedId
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (selected) VoidColors.Background else VoidColors.TextSecondary,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) VoidColors.Accent else VoidColors.Card)
                    .border(0.75.dp, if (selected) VoidColors.Accent else VoidColors.Border, RoundedCornerShape(50))
                    .relaxedPressable(onClick = { onSelect(id) })
                    .padding(horizontal = 13.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
    )
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VoidColors.CardRadius))
            .background(VoidColors.Card)
            .border(0.75.dp, VoidColors.Border, RoundedCornerShape(VoidColors.CardRadius))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidColors.Background,
                checkedTrackColor = VoidColors.Accent,
                uncheckedThumbColor = VoidColors.TextMuted,
                uncheckedTrackColor = VoidColors.Background,
            ),
        )
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    highlight: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VoidColors.CardRadius))
            .background(if (highlight) VoidColors.CardElevated else VoidColors.Card)
            .border(0.75.dp, if (highlight) VoidColors.Accent.copy(alpha = 0.6f) else VoidColors.Border, RoundedCornerShape(VoidColors.CardRadius))
            .relaxedPressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium)
    }
}
