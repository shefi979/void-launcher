package com.personal.voidlauncher.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.voidlauncher.service.CapturedNotification
import com.personal.voidlauncher.service.StealthMediaListenerService
import com.personal.voidlauncher.ui.components.StealthAudioPlayerCard
import com.personal.voidlauncher.ui.components.StealthMediaControlsCard
import com.personal.voidlauncher.ui.theme.VoidColors
import com.personal.voidlauncher.ui.theme.relaxedPressable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationsPanelScreen(
    notifications: List<CapturedNotification>,
    whatsAppOnlyLockScreen: Boolean,
    onDismissOne: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hasAccess = remember(notifications) {
        StealthMediaListenerService.isNotificationAccessGranted(context)
    }
    var useLocalPlayer by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Notifications", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (whatsAppOnlyLockScreen) "Lock screen: IG · WhatsApp · Gmail" else "All apps mirrored",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (notifications.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text("Clear all", color = VoidColors.TextMuted)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Switch between built-in Stealth Player (no lock-screen card) & external app controls
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(true to "Local Stealth", false to "Other Apps").forEach { (local, label) ->
                val selected = useLocalPlayer == local
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (selected) VoidColors.Background else VoidColors.TextSecondary,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) VoidColors.Accent else VoidColors.Card)
                        .border(0.75.dp, if (selected) VoidColors.Accent else VoidColors.Border, RoundedCornerShape(50))
                        .relaxedPressable(onClick = { useLocalPlayer = local })
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (useLocalPlayer) {
            StealthAudioPlayerCard()
            Spacer(Modifier.height(12.dp))
        } else if (hasAccess) {
            StealthMediaControlsCard()
            Spacer(Modifier.height(12.dp))
        }

        if (!hasAccess) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(VoidColors.CardRadius))
                    .background(VoidColors.Card)
                    .border(0.75.dp, VoidColors.Border, RoundedCornerShape(VoidColors.CardRadius))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Enable Notification Access", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Grant access once so all notifications appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VoidColors.TextPrimary,
                        contentColor = VoidColors.Background,
                    ),
                ) {
                    Text("Open Access Settings")
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (notifications.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No notifications yet.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = VoidColors.TextMuted),
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 80.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(notifications, key = { it.key }) { item ->
                    NotificationCard(
                        item = item,
                        isWhatsApp = item.packageName in StealthMediaListenerService.LOCKSCREEN_ALLOWED_PACKAGES,
                        onOpen = {
                            // Only open the app if the notification is still active in the top status bar
                            if (!item.isActiveInStatusBar) return@NotificationCard
                            val opened = runCatching { item.contentIntent?.send() }.isSuccess
                            if (!opened) {
                                runCatching {
                                    context.packageManager.getLaunchIntentForPackage(item.packageName)
                                        ?.let { context.startActivity(it) }
                                }
                            }
                        },
                        onDismiss = { onDismissOne(item.key) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(
    item: CapturedNotification,
    isWhatsApp: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val timeText = remember(item.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.timestamp))
    }
    val canOpen = item.isActiveInStatusBar

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (canOpen) 1f else 0.7f)
            .clip(RoundedCornerShape(VoidColors.TileRadius))
            .background(VoidColors.Card)
            .border(
                width = 0.75.dp,
                color = when {
                    canOpen && isWhatsApp -> VoidColors.StealthActive.copy(alpha = 0.55f)
                    canOpen -> VoidColors.Accent.copy(alpha = 0.4f)
                    else -> VoidColors.Border
                },
                shape = RoundedCornerShape(VoidColors.TileRadius),
            )
            .then(if (canOpen) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (canOpen) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isWhatsApp) VoidColors.StealthActive else VoidColors.Accent),
                    )
                }
                Text(
                    text = item.appName,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (isWhatsApp && canOpen) VoidColors.StealthActive else VoidColors.TextSecondary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Text(text = timeText, style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss",
                    tint = VoidColors.TextMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.text.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
