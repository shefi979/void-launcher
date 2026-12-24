package com.personal.voidlauncher.ui.components

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.personal.voidlauncher.ui.theme.VoidColors
import kotlinx.coroutines.delay

/**
 * Minimal, title-free media controller inside the Swipe-Right panel.
 * Works directly through Android's MediaSessionManager (using Notification Access),
 * so you can turn Lark Player's notifications completely OFF and still control playback:
 *   Previous | -10s | Play/Pause | +10s | Next
 * Zero song name, zero artist, zero album art ever shown.
 */
@Composable
fun StealthMediaControlsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var activeController by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val component = ComponentName(context, StealthMediaListenerService::class.java)
        val mgr = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        while (true) {
            val ctrl = runCatching {
                mgr?.getActiveSessions(component)?.firstOrNull()
            }.getOrNull()
            activeController = ctrl
            val state = ctrl?.playbackState?.state
            isPlaying = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            delay(1000L)
        }
    }

    val ctrl = activeController ?: return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(VoidColors.Card)
            .border(0.75.dp, VoidColors.Border, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isPlaying) "Audio playing" else "Audio paused",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (isPlaying) VoidColors.StealthActive else VoidColors.TextMuted,
                ),
            )
            Text(
                text = "Details hidden",
                style = MaterialTheme.typography.labelMedium,
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { ctrl.transportControls.skipToPrevious() }) {
                Icon(Icons.Outlined.SkipPrevious, "Previous", tint = VoidColors.TextPrimary, modifier = Modifier.size(24.dp))
            }
            IconButton(onClick = {
                val pos = ctrl.playbackState?.position ?: 0L
                ctrl.transportControls.seekTo((pos - 10_000L).coerceAtLeast(0L))
            }) {
                Icon(Icons.Outlined.Replay10, "Back 10s", tint = VoidColors.TextSecondary, modifier = Modifier.size(22.dp))
            }
            IconButton(
                onClick = {
                    if (isPlaying) ctrl.transportControls.pause() else ctrl.transportControls.play()
                    isPlaying = !isPlaying
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(VoidColors.TextPrimary),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = VoidColors.Background,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = {
                val pos = ctrl.playbackState?.position ?: 0L
                ctrl.transportControls.seekTo(pos + 10_000L)
            }) {
                Icon(Icons.Outlined.Forward10, "Forward 10s", tint = VoidColors.TextSecondary, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = { ctrl.transportControls.skipToNext() }) {
                Icon(Icons.Outlined.SkipNext, "Next", tint = VoidColors.TextPrimary, modifier = Modifier.size(24.dp))
            }
        }
    }
}
