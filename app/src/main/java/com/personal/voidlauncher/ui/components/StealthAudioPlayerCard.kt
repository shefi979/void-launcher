package com.personal.voidlauncher.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.voidlauncher.service.StealthAudioService
import com.personal.voidlauncher.ui.theme.VoidColors
import com.personal.voidlauncher.ui.theme.relaxedPressable

@Composable
fun StealthAudioPlayerCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by StealthAudioService.state.collectAsStateWithLifecycle()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var showTitles by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var lyricsExpanded by remember { mutableStateOf(false) }
    var showLyricsEditor by remember { mutableStateOf(false) }
    var savedLyrics by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted
        if (granted) StealthAudioService.scanDeviceAudio(context)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            StealthAudioService.loadPickedUris(context, uris)
            StealthAudioService.state.value.tracks.firstOrNull()?.let {
                StealthAudioService.playTrack(context, it)
            }
        }
    }

    LaunchedEffect(hasAudioPermission) {
        StealthAudioService.loadPrefs(context)
        if (hasAudioPermission && state.tracks.isEmpty()) {
            StealthAudioService.scanDeviceAudio(context)
        }
    }

    val visibleTracks = state.visibleTracks
    val currentTrack = state.tracks.getOrNull(state.currentIndex)
    val currentUriStr = currentTrack?.uri?.toString().orEmpty()
    val isCurrentFav = currentUriStr.isNotEmpty() && currentUriStr in state.favorites
    val displayDurationMs = if (state.durationMs > 0L) state.durationMs else (currentTrack?.durationMs ?: 0L)

    LaunchedEffect(currentUriStr) {
        savedLyrics = if (currentUriStr.isNotEmpty()) {
            StealthAudioService.getLyrics(context, currentUriStr)
        } else ""
    }

    val headerLabel = when {
        visibleTracks.isEmpty() && state.onlyFavorites -> "No favorite songs yet"
        visibleTracks.isEmpty() -> "No music loaded"
        showTitles && currentTrack != null -> currentTrack.title
        state.currentIndex >= 0 -> {
            val pos = visibleTracks.indexOfFirst { it.uri == currentTrack?.uri }.takeIf { it >= 0 } ?: 0
            "Track ${pos + 1} / ${visibleTracks.size}"
        }
        else -> "${visibleTracks.size} songs ready"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(VoidColors.CardRadius))
                .background(VoidColors.Card)
                .border(0.75.dp, VoidColors.Border, RoundedCornerShape(VoidColors.CardRadius))
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headerLabel,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (state.musicOnlyFilter) "Music only · No lock-screen card" else "All audio · No lock-screen card",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (currentTrack != null) {
                    IconButton(
                        onClick = { StealthAudioService.toggleFavorite(context, currentUriStr) },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = if (isCurrentFav) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isCurrentFav) VoidColors.Accent else VoidColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = { showLyricsEditor = true },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lyrics,
                            contentDescription = "Add or edit lyrics",
                            tint = if (savedLyrics.isNotBlank()) VoidColors.Accent else VoidColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (state.tracks.isNotEmpty()) {
                    IconButton(onClick = { showTitles = !showTitles }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = if (showTitles) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showTitles) "Hide names" else "Show names",
                            tint = VoidColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = { showQueue = !showQueue }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.QueueMusic,
                            contentDescription = "Playlist",
                            tint = if (showQueue) VoidColors.Accent else VoidColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = { filePickerLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = "Pick files",
                        tint = VoidColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (state.tracks.isNotEmpty() || state.onlyFavorites) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChipPill(
                        label = if (state.musicOnlyFilter) "Music Only" else "All Audio",
                        selected = state.musicOnlyFilter,
                        onClick = { StealthAudioService.setMusicOnlyFilter(context, !state.musicOnlyFilter) },
                    )
                    FilterChipPill(
                        label = "Favorites (${state.favorites.size})",
                        selected = state.onlyFavorites,
                        onClick = { StealthAudioService.toggleOnlyFavorites() },
                    )
                    FilterChipPill(
                        label = "Rescan",
                        selected = false,
                        onClick = {
                            if (hasAudioPermission) StealthAudioService.scanDeviceAudio(context)
                            else permissionLauncher.launch(audioPermission)
                        },
                    )
                }
            }

            if (state.tracks.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (hasAudioPermission) "Scan music" else "Allow & scan music",
                        style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.Background),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(VoidColors.Accent)
                            .relaxedPressable(
                                onClick = {
                                    if (hasAudioPermission) StealthAudioService.scanDeviceAudio(context)
                                    else permissionLauncher.launch(audioPermission)
                                },
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                    Text(
                        text = "Pick files",
                        style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextPrimary),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(VoidColors.CardElevated)
                            .border(0.75.dp, VoidColors.Border, RoundedCornerShape(50))
                            .relaxedPressable(onClick = { filePickerLauncher.launch(arrayOf("audio/*")) })
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            } else {
                if (displayDurationMs > 0L) {
                    Slider(
                        value = state.positionMs.toFloat().coerceIn(0f, displayDurationMs.toFloat()),
                        onValueChange = { StealthAudioService.seekTo(context, it.toLong()) },
                        valueRange = 0f..displayDurationMs.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = VoidColors.Accent,
                            activeTrackColor = VoidColors.Accent,
                            inactiveTrackColor = VoidColors.Border,
                        ),
                        modifier = Modifier.fillMaxWidth().height(26.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatMs(state.positionMs), style = MaterialTheme.typography.labelMedium)
                        Text(formatMs(displayDurationMs), style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { StealthAudioService.toggleShuffle(context) }) {
                        Icon(
                            imageVector = Icons.Outlined.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (state.shuffle) VoidColors.Accent else VoidColors.TextMuted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = { StealthAudioService.previous(context) }) {
                        Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous", tint = VoidColors.TextPrimary)
                    }
                    IconButton(onClick = { StealthAudioService.seekBy(context, -10_000L) }) {
                        Icon(Icons.Outlined.Replay10, contentDescription = "-10s", tint = VoidColors.TextSecondary)
                    }
                    IconButton(
                        onClick = { StealthAudioService.togglePlayPause(context) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(VoidColors.Accent),
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = VoidColors.Background,
                        )
                    }
                    IconButton(onClick = { StealthAudioService.seekBy(context, 10_000L) }) {
                        Icon(Icons.Outlined.Forward10, contentDescription = "+10s", tint = VoidColors.TextSecondary)
                    }
                    IconButton(onClick = { StealthAudioService.next(context) }) {
                        Icon(Icons.Outlined.SkipNext, contentDescription = "Next", tint = VoidColors.TextPrimary)
                    }
                }

                if (showQueue) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(VoidColors.Surface)
                            .padding(vertical = 4.dp),
                    ) {
                        if (state.hiddenUris.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${state.hiddenUris.size} hidden", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "Restore hidden",
                                    style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.Accent),
                                    modifier = Modifier.clickable { StealthAudioService.resetHiddenTracks(context) },
                                )
                            }
                        }
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                            itemsIndexed(visibleTracks, key = { _, t -> t.uri.toString() }) { idx, track ->
                                val uriStr = track.uri.toString()
                                val active = currentTrack?.uri == track.uri
                                val fav = uriStr in state.favorites
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (active) VoidColors.CardElevated else VoidColors.Surface)
                                        .clickable { StealthAudioService.playTrack(context, track) }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (showTitles) track.title else "Track ${idx + 1}",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = if (active) VoidColors.Accent else VoidColors.TextPrimary,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (track.durationMs > 0L) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = formatMs(track.durationMs),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    IconButton(
                                        onClick = { StealthAudioService.toggleFavorite(context, uriStr) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (fav) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = "Favorite",
                                            tint = if (fav) VoidColors.Accent else VoidColors.TextMuted.copy(alpha = 0.6f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { StealthAudioService.hideTrack(context, uriStr) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Remove from player",
                                            tint = VoidColors.TextMuted.copy(alpha = 0.7f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Inline collapsible Lyrics panel right below the player block
        if (currentTrack != null && savedLyrics.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(VoidColors.TileRadius))
                    .background(VoidColors.Card)
                    .border(0.75.dp, VoidColors.Border, RoundedCornerShape(VoidColors.TileRadius))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { lyricsExpanded = !lyricsExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lyrics,
                        contentDescription = null,
                        tint = VoidColors.Accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (lyricsExpanded) "Hide lyrics" else "Show lyrics",
                        style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextPrimary),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { showLyricsEditor = true },
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit lyrics",
                            tint = VoidColors.TextMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Icon(
                        imageVector = if (lyricsExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = if (lyricsExpanded) "Close lyrics" else "Open lyrics",
                        tint = VoidColors.TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                AnimatedVisibility(visible = lyricsExpanded) {
                    Text(
                        text = savedLyrics,
                        style = MaterialTheme.typography.bodyMedium.copy(color = VoidColors.TextPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }
        }
    }

    if (showLyricsEditor && currentTrack != null) {
        var draft by remember(currentUriStr, savedLyrics) { mutableStateOf(savedLyrics) }
        AlertDialog(
            onDismissRequest = { showLyricsEditor = false },
            containerColor = VoidColors.Surface,
            titleContentColor = VoidColors.TextPrimary,
            shape = RoundedCornerShape(VoidColors.SheetRadius),
            title = { Text(if (showTitles) currentTrack.title else "Lyrics") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Paste or write lyrics offline…") },
                    minLines = 6,
                    maxLines = 12,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VoidColors.Accent,
                        unfocusedBorderColor = VoidColors.Border,
                        focusedTextColor = VoidColors.TextPrimary,
                        unfocusedTextColor = VoidColors.TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    StealthAudioService.saveLyrics(context, currentUriStr, draft)
                    savedLyrics = draft
                    if (draft.isNotBlank()) lyricsExpanded = true
                    showLyricsEditor = false
                }) {
                    Text("Save", color = VoidColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLyricsEditor = false }) {
                    Text("Cancel", color = VoidColors.TextMuted)
                }
            },
        )
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            color = if (selected) VoidColors.Background else VoidColors.TextSecondary,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) VoidColors.Accent else VoidColors.CardElevated)
            .border(0.75.dp, if (selected) VoidColors.Accent else VoidColors.Border, RoundedCornerShape(50))
            .relaxedPressable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
