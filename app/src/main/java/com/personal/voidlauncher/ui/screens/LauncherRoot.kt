package com.personal.voidlauncher.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.voidlauncher.service.StealthMediaListenerService
import com.personal.voidlauncher.ui.theme.VoidPalettes
import com.personal.voidlauncher.ui.viewmodel.LauncherViewModel
import kotlinx.coroutines.launch

@Composable
fun LauncherRoot(viewModel: LauncherViewModel) {
    val allApps by viewModel.allApps.collectAsStateWithLifecycle()
    val pinnedApps by viewModel.pinnedApps.collectAsStateWithLifecycle()
    val homeFolders by viewModel.homeFolders.collectAsStateWithLifecycle()
    val filteredApps by viewModel.filteredApps.collectAsStateWithLifecycle()
    val pinnedPackages by viewModel.pinnedPackages.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()

    val activeNotes by viewModel.activeNotes.collectAsStateWithLifecycle()
    val trashedNotes by viewModel.trashedNotes.collectAsStateWithLifecycle()
    val todayProgress by viewModel.todayProgress.collectAsStateWithLifecycle()
    val rewards by viewModel.rewards.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()

    val whatsAppOnlyLockScreen by viewModel.stealthMusicEnabled.collectAsStateWithLifecycle()
    val themePaletteId by viewModel.themePaletteId.collectAsStateWithLifecycle()
    val uiStyle by viewModel.uiStyle.collectAsStateWithLifecycle()
    val volumeBarStyle by viewModel.volumeBarStyle.collectAsStateWithLifecycle()
    val iconStyle by viewModel.iconStyle.collectAsStateWithLifecycle()
    val autoFocusSearch by viewModel.autoFocusSearch.collectAsStateWithLifecycle()
    val showLabelsOnHome by viewModel.showLabelsOnHome.collectAsStateWithLifecycle()

    val shefMessages by viewModel.shefMessages.collectAsStateWithLifecycle()
    val shefPendingAction by viewModel.shefPendingAction.collectAsStateWithLifecycle()
    val shefBusy by viewModel.shefBusy.collectAsStateWithLifecycle()
    val shefApiKey by viewModel.shefGeminiApiKey.collectAsStateWithLifecycle()
    val shefEarbudsName by viewModel.shefEarbudsName.collectAsStateWithLifecycle()
    val shefEarbudsMaxPct by viewModel.shefEarbudsMaxPercent.collectAsStateWithLifecycle()
    val shefEarbudsEnabled by viewModel.shefEarbudsLimitEnabled.collectAsStateWithLifecycle()
    val shefContacts by viewModel.shefContacts.collectAsStateWithLifecycle()
    val isFlashlightOn by viewModel.isFlashlightOn.collectAsStateWithLifecycle()

    var showDrawer by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showShef by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val pal = remember(themePaletteId) { VoidPalettes.byId(themePaletteId) }

    BackHandler(enabled = showShef || showDrawer || showSettings || pagerState.currentPage != 1) {
        when {
            showShef -> showShef = false
            showDrawer -> showDrawer = false
            showSettings -> showSettings = false
            pagerState.currentPage != 1 -> scope.launch { pagerState.animateScrollToPage(1) }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (showDrawer) {
            AppDrawerSheet(
                apps = filteredApps,
                pinnedPackages = pinnedPackages,
                query = query,
                iconStyle = iconStyle,
                autoFocusSearch = autoFocusSearch,
                onQueryChange = viewModel::updateSearchQuery,
                onLaunchApp = viewModel::launchApp,
                onTogglePin = viewModel::togglePinned,
                onDismiss = {
                    viewModel.updateSearchQuery("")
                    showDrawer = false
                },
            )
        } else {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 0,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                when (page) {
                    0 -> NotesPanelScreen(
                        activeNotes = activeNotes,
                        trashedNotes = trashedNotes,
                        todayProgress = todayProgress,
                        rewards = rewards,
                        syncStatus = syncStatus,
                        onSaveNote = viewModel::saveNote,
                        onMoveToTrash = viewModel::moveToTrash,
                        onRestoreFromTrash = viewModel::restoreFromTrash,
                        onDeleteForever = viewModel::deleteForever,
                        onEmptyTrash = viewModel::emptyTrash,
                        onTogglePin = viewModel::togglePinNote,
                        onReorderNotes = viewModel::saveNotesOrder,
                        onSaveReward = viewModel::saveReward,
                        onToggleClaimReward = viewModel::toggleClaimReward,
                        onDeleteReward = viewModel::deleteReward,
                        onOpenShef = { showShef = true },
                    )
                    1 -> HomeScreen(
                        allApps = allApps,
                        pinnedApps = pinnedApps,
                        folders = homeFolders,
                        iconStyle = iconStyle,
                        showLabels = showLabelsOnHome,
                        onOpenSettings = { showSettings = true },
                        onLaunchApp = viewModel::launchApp,
                        onUnpinApp = viewModel::togglePinned,
                        onCreateFolder = viewModel::createFolder,
                        onRenameFolder = viewModel::renameFolder,
                        onDeleteFolder = viewModel::deleteFolder,
                        onToggleAppInFolder = viewModel::toggleAppInFolder,
                        onSwipeUpDrawer = { showDrawer = true },
                    )
                    2 -> {
                        val capturedNotifications by StealthMediaListenerService.notifications.collectAsStateWithLifecycle()
                        NotificationsPanelScreen(
                            notifications = capturedNotifications,
                            whatsAppOnlyLockScreen = whatsAppOnlyLockScreen,
                            onDismissOne = StealthMediaListenerService::removeByKey,
                            onClearAll = StealthMediaListenerService::clearAll,
                        )
                    }
                }
            }

            if (!showSettings && !showShef && pagerState.currentPage != 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = 14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(pal.surface.copy(alpha = 0.92f))
                        .border(1.dp, pal.border, RoundedCornerShape(50))
                        .clickable { showShef = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Shef",
                        tint = pal.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Shef",
                        color = pal.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        if (showSettings) {
            SettingsSheet(
                themePaletteId = themePaletteId,
                uiStyle = uiStyle,
                volumeBarStyle = volumeBarStyle,
                iconStyle = iconStyle,
                whatsAppOnlyLockScreen = whatsAppOnlyLockScreen,
                autoFocusSearch = autoFocusSearch,
                showLabelsOnHome = showLabelsOnHome,
                onThemePaletteChange = viewModel::setThemePaletteId,
                onUiStyleChange = viewModel::setUiStyle,
                onVolumeBarStyleChange = viewModel::setVolumeBarStyle,
                onIconStyleChange = viewModel::setIconStyle,
                onWhatsAppOnlyChange = viewModel::setStealthMusicEnabled,
                onAutoFocusChange = viewModel::setAutoFocusSearch,
                onShowLabelsChange = viewModel::setShowLabelsOnHome,
                onCreateFolder = { name -> viewModel.createFolder(name, emptyList()) },
                onDismiss = { showSettings = false },
            )
        }

        if (showShef) {
            ShefSheet(
                themePaletteId = themePaletteId,
                messages = shefMessages,
                pendingAction = shefPendingAction,
                isBusy = shefBusy,
                isFlashlightOn = isFlashlightOn,
                apiKey = shefApiKey,
                earbudsName = shefEarbudsName,
                earbudsMaxPercent = shefEarbudsMaxPct,
                earbudsLimitEnabled = shefEarbudsEnabled,
                contacts = shefContacts,
                onAddContact = viewModel::addShefContact,
                onDeleteContact = viewModel::deleteShefContact,
                onSend = viewModel::sendShefCommand,
                onToggleFlashlight = viewModel::toggleFlashlight,
                onSelectMessageTone = viewModel::selectShefMessageTone,
                onOpenDraftPrefilled = viewModel::openShefDraftPrefilled,
                onSendDraftDirect = viewModel::sendShefDraftDirect,
                onConfirmPending = viewModel::confirmPendingShefAction,
                onCancelPending = viewModel::cancelPendingShefAction,
                onEmergencyStop = viewModel::emergencyStopShef,
                onSaveApiKey = viewModel::saveShefApiKey,
                onSaveEarbudsConfig = viewModel::saveShefEarbudsConfig,
                onDismiss = { showShef = false },
            )
        }
    }
}
