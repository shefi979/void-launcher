package com.personal.voidlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voidlauncher.data.AppInfo
import com.personal.voidlauncher.ui.components.AppIconView
import com.personal.voidlauncher.ui.theme.VoidColors
import com.personal.voidlauncher.ui.theme.relaxedPressable
import kotlinx.coroutines.launch

/**
 * Single full-screen App Drawer with A-Z edge scrubber for instant 1-second app jumps.
 */
@Composable
fun AppDrawerSheet(
    apps: List<AppInfo>,
    pinnedPackages: List<String>,
    query: String,
    iconStyle: String,
    autoFocusSearch: Boolean,
    onQueryChange: (String) -> Unit,
    onLaunchApp: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val letterIndexMap = remember(apps) {
        buildMap<Char, Int> {
            apps.forEachIndexed { idx, app ->
                val ch = app.label.trim().firstOrNull()?.uppercaseChar() ?: '#'
                val key = if (ch in 'A'..'Z') ch else '#'
                if (key !in this) put(key, idx)
            }
        }
    }
    val letters = remember(letterIndexMap) { letterIndexMap.keys.sorted() }
    var activeLetter by remember { mutableStateOf<Char?>(null) }

    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) {
            runCatching { focusRequester.requestFocus() }
        } else {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    fun jumpToLetter(letter: Char) {
        if (activeLetter != letter) {
            activeLetter = letter
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            letterIndexMap[letter]?.let { idx ->
                scope.launch { listState.scrollToItem(idx) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 20.dp, end = 6.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Close drawer",
                    tint = VoidColors.TextMuted,
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search or type initials…", color = VoidColors.TextMuted) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = VoidColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear",
                                tint = VoidColors.TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        apps.firstOrNull()?.let {
                            onLaunchApp(it.packageName)
                            onDismiss()
                        }
                    }
                ),
                shape = RoundedCornerShape(VoidColors.CardRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = VoidColors.Card,
                    unfocusedContainerColor = VoidColors.Card,
                    focusedBorderColor = VoidColors.Accent.copy(alpha = 0.65f),
                    unfocusedBorderColor = VoidColors.Border,
                    focusedTextColor = VoidColors.TextPrimary,
                    unfocusedTextColor = VoidColors.TextPrimary,
                    cursorColor = VoidColors.Accent,
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
            )
        }

        Spacer(Modifier.height(10.dp))

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize().padding(end = if (query.isEmpty() && letters.size > 3) 26.dp else 14.dp),
            ) {
                items(apps, key = { it.packageName }) { app ->
                    val isPinned = app.packageName in pinnedPackages
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(VoidColors.TileRadius))
                            .relaxedPressable(
                                onClick = {
                                    onLaunchApp(app.packageName)
                                    onDismiss()
                                },
                                onLongClick = { onTogglePin(app.packageName) },
                            )
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconView(
                            app = app,
                            iconStyle = iconStyle,
                            size = 44.dp,
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { onTogglePin(app.packageName) }) {
                            Icon(
                                imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (isPinned) "Unpin" else "Pin",
                                tint = if (isPinned) VoidColors.Accent else VoidColors.TextMuted.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // A–Z Edge Scrubber for instant thumb jumping
            if (query.isEmpty() && letters.size > 3) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight(0.88f)
                        .width(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(letters) {
                            detectTapGestures { offset ->
                                val idx = ((offset.y / size.height.coerceAtLeast(1)) * letters.size)
                                    .toInt()
                                    .coerceIn(0, letters.lastIndex)
                                jumpToLetter(letters[idx])
                                activeLetter = null
                            }
                        }
                        .pointerInput(letters) {
                            detectVerticalDragGestures(
                                onDragEnd = { activeLetter = null },
                                onDragCancel = { activeLetter = null },
                                onVerticalDrag = { change, _ ->
                                    change.consume()
                                    val idx = ((change.position.y / size.height.coerceAtLeast(1)) * letters.size)
                                        .toInt()
                                        .coerceIn(0, letters.lastIndex)
                                    jumpToLetter(letters[idx])
                                },
                            )
                        },
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    letters.forEach { ch ->
                        val isActive = ch == activeLetter
                        Text(
                            text = ch.toString(),
                            fontSize = if (isActive) 12.sp else 10.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = if (isActive) VoidColors.Accent else VoidColors.TextMuted.copy(alpha = 0.72f),
                        )
                    }
                }
            }

            // Floating active letter indicator bubble
            activeLetter?.let { ch ->
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Surface.copy(alpha = 0.94f))
                        .border(1.5.dp, VoidColors.Accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = ch.toString(),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VoidColors.Accent,
                    )
                }
            }
        }
    }
}
