package com.personal.voidlauncher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.core.content.ContextCompat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LocalAudioTrack(
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val folderPath: String = "",
)

data class StealthAudioState(
    val tracks: List<LocalAudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val shuffle: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val favorites: Set<String> = emptySet(),
    val hiddenUris: Set<String> = emptySet(),
    val onlyFavorites: Boolean = false,
    val musicOnlyFilter: Boolean = true,
) {
    val visibleTracks: List<LocalAudioTrack>
        get() = tracks.filter { t ->
            val key = t.uri.toString()
            key !in hiddenUris && (!onlyFavorites || key in favorites)
        }
}

/**
 * Local MP3/audio player designed specifically so Android / HyperOS never renders
 * a lock-screen media card: NO MediaSession and NO MediaStyle notification.
 */
class StealthAudioService : Service() {

    companion object {
        private const val PREFS_NAME = "void_stealth_audio_prefs"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_HIDDEN = "hidden_uris"
        private const val KEY_MUSIC_ONLY = "music_only"
        private const val KEY_LYRICS_PREFIX = "lyrics_"

        private const val CHANNEL_ID = "void_stealth_audio_silent"
        private const val NOTIF_ID = 4301

        private const val ACTION_PLAY_URI = "action_play_uri"
        private const val ACTION_TOGGLE_PLAY = "action_toggle_play"
        private const val ACTION_NEXT = "action_next"
        private const val ACTION_PREV = "action_prev"
        private const val ACTION_SEEK_BY = "action_seek_by"
        private const val ACTION_SEEK_TO = "action_seek_to"
        private const val ACTION_TOGGLE_SHUFFLE = "action_toggle_shuffle"
        private const val ACTION_SET_SHUFFLE = "action_set_shuffle"
        private const val ACTION_STOP = "action_stop"

        private const val EXTRA_URI = "extra_uri"
        private const val EXTRA_MS = "extra_ms"
        private const val EXTRA_BOOL = "extra_bool"

        private val EXCLUDED_FOLDER_KEYWORDS = listOf(
            "audiobook", "audio book", "books", "listening", "podcast",
            "recording", "recordings", "voice", "whatsapp", "telegram",
            "callrec", "call_rec", "alarm", "alarms", "ringtone", "ringtones",
            "notification", "notifications",
        )

        private val _state = MutableStateFlow(StealthAudioState())
        val state: StateFlow<StealthAudioState> = _state.asStateFlow()

        private fun prefs(context: Context) =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun loadPrefs(context: Context) {
            val p = prefs(context)
            _state.value = _state.value.copy(
                favorites = p.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet(),
                hiddenUris = p.getStringSet(KEY_HIDDEN, emptySet())?.toSet() ?: emptySet(),
                musicOnlyFilter = p.getBoolean(KEY_MUSIC_ONLY, true),
            )
        }

        fun setMusicOnlyFilter(context: Context, enabled: Boolean) {
            prefs(context).edit().putBoolean(KEY_MUSIC_ONLY, enabled).apply()
            _state.value = _state.value.copy(musicOnlyFilter = enabled)
            scanDeviceAudio(context)
        }

        fun toggleOnlyFavorites() {
            _state.value = _state.value.copy(onlyFavorites = !_state.value.onlyFavorites)
        }

        fun toggleFavorite(context: Context, uriString: String) {
            val next = _state.value.favorites.toMutableSet()
            if (!next.add(uriString)) next.remove(uriString)
            prefs(context).edit().putStringSet(KEY_FAVORITES, next).apply()
            _state.value = _state.value.copy(favorites = next)
        }

        fun hideTrack(context: Context, uriString: String) {
            val next = _state.value.hiddenUris.toMutableSet()
            next.add(uriString)
            prefs(context).edit().putStringSet(KEY_HIDDEN, next).apply()
            val current = _state.value
            val currentUri = current.tracks.getOrNull(current.currentIndex)?.uri?.toString()
            _state.value = current.copy(hiddenUris = next)
            if (currentUri == uriString) next(context)
        }

        fun resetHiddenTracks(context: Context) {
            prefs(context).edit().remove(KEY_HIDDEN).apply()
            _state.value = _state.value.copy(hiddenUris = emptySet())
        }

        fun getLyrics(context: Context, uriString: String): String =
            prefs(context).getString(KEY_LYRICS_PREFIX + uriString.hashCode(), "") ?: ""

        fun saveLyrics(context: Context, uriString: String, lyrics: String) {
            prefs(context).edit().putString(KEY_LYRICS_PREFIX + uriString.hashCode(), lyrics).apply()
        }

        fun scanDeviceAudio(context: Context): Int {
            loadPrefs(context)
            val musicOnly = _state.value.musicOnlyFilter
            val found = mutableListOf<LocalAudioTrack>()

            val projection = buildList {
                add(MediaStore.Audio.Media._ID)
                add(MediaStore.Audio.Media.DISPLAY_NAME)
                add(MediaStore.Audio.Media.DURATION)
                add(MediaStore.Audio.Media.IS_MUSIC)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                }
            }.toTypedArray()

            // Strict music filter avoids audiobooks, listening books, voice notes & recordings.
            val selection = if (musicOnly) {
                "${MediaStore.Audio.Media.IS_MUSIC} != 0"
            } else {
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 15000"
            }
            val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

            runCatching {
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    null,
                    sortOrder,
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                    } else -1

                    while (cursor.moveToNext()) {
                        val relPath = if (pathCol >= 0) (cursor.getString(pathCol) ?: "") else ""
                        val lowerPath = relPath.lowercase()
                        val rawName = cursor.getString(nameCol) ?: "Audio"
                        val lowerName = rawName.lowercase()

                        if (musicOnly) {
                            val isExcludedFolder = EXCLUDED_FOLDER_KEYWORDS.any { kw -> lowerPath.contains(kw) }
                            val isExcludedName = lowerName.contains("chapter") || lowerName.contains("audiobook") || lowerName.contains("unit ")
                            val dur = cursor.getLong(durCol).coerceAtLeast(0L)
                            // Skip tracks longer than 15 minutes (typical audiobook / podcast chapters)
                            val tooLongForSong = dur > 15L * 60L * 1000L
                            if (isExcludedFolder || isExcludedName || tooLongForSong) continue
                        }

                        val id = cursor.getLong(idCol)
                        val dur = cursor.getLong(durCol).coerceAtLeast(0L)
                        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                        val cleanTitle = rawName.substringBeforeLast('.')
                        found.add(LocalAudioTrack(uri = uri, title = cleanTitle, durationMs = dur, folderPath = relPath))
                    }
                }
            }

            val current = _state.value
            val prevUri = current.tracks.getOrNull(current.currentIndex)?.uri
            val nextIdx = if (prevUri != null) {
                found.indexOfFirst { it.uri == prevUri }.takeIf { it >= 0 } ?: if (found.isEmpty()) -1 else 0
            } else {
                if (found.isEmpty()) -1 else 0
            }
            _state.value = current.copy(tracks = found, currentIndex = nextIdx)
            return found.size
        }

        fun loadPickedUris(context: Context, uris: List<Uri>) {
            loadPrefs(context)
            val picked = uris.mapNotNull { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                val name = queryDisplayName(context, uri) ?: "Audio"
                val durMs = runCatching {
                    val mmr = android.media.MediaMetadataRetriever()
                    mmr.setDataSource(context, uri)
                    val d = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    mmr.release()
                    d
                }.getOrDefault(0L)
                LocalAudioTrack(uri = uri, title = name.substringBeforeLast('.'), durationMs = durMs)
            }
            if (picked.isNotEmpty()) {
                _state.value = _state.value.copy(
                    tracks = picked,
                    currentIndex = 0,
                    positionMs = 0L,
                    durationMs = 0L,
                    onlyFavorites = false,
                )
            }
        }

        private fun queryDisplayName(context: Context, uri: Uri): String? {
            return runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()
        }

        fun playTrack(context: Context, track: LocalAudioTrack) = send(context, ACTION_PLAY_URI) {
            putExtra(EXTRA_URI, track.uri.toString())
        }

        fun togglePlayPause(context: Context) = send(context, ACTION_TOGGLE_PLAY)
        fun next(context: Context) = send(context, ACTION_NEXT)
        fun previous(context: Context) = send(context, ACTION_PREV)
        fun seekBy(context: Context, deltaMs: Long) = send(context, ACTION_SEEK_BY) {
            putExtra(EXTRA_MS, deltaMs)
        }
        fun seekTo(context: Context, positionMs: Long) = send(context, ACTION_SEEK_TO) {
            putExtra(EXTRA_MS, positionMs)
        }
        fun toggleShuffle(context: Context) = send(context, ACTION_TOGGLE_SHUFFLE)
        fun setShuffle(context: Context, enabled: Boolean) = send(context, ACTION_SET_SHUFFLE) {
            putExtra(EXTRA_BOOL, enabled)
        }
        fun stopPlayback(context: Context) = send(context, ACTION_STOP)

        fun ensureLibraryLoaded(context: Context): List<LocalAudioTrack> {
            loadPrefs(context)
            if (_state.value.tracks.isEmpty()) {
                scanDeviceAudio(context)
            }
            return _state.value.tracks
        }

        fun playFavorites(context: Context): Int {
            ensureLibraryLoaded(context)
            val current = _state.value
            val favTracks = current.tracks.filter {
                val key = it.uri.toString()
                key !in current.hiddenUris && key in current.favorites
            }
            if (favTracks.isEmpty()) return 0
            _state.value = current.copy(onlyFavorites = true)
            val currentUri = current.tracks.getOrNull(current.currentIndex)?.uri?.toString()
            val pick = if (currentUri != null && currentUri in current.favorites) {
                favTracks.firstOrNull { it.uri.toString() == currentUri } ?: favTracks.first()
            } else {
                if (current.shuffle && favTracks.size > 1) favTracks.random() else favTracks.first()
            }
            playTrack(context, pick)
            return favTracks.size
        }

        fun playTrackByQuery(context: Context, query: String): LocalAudioTrack? {
            ensureLibraryLoaded(context)
            val current = _state.value
            val pool = current.tracks.filter { it.uri.toString() !in current.hiddenUris }
            if (pool.isEmpty()) return null
            val match = com.personal.voidlauncher.shef.ShefFuzzyMatcher.bestMatch(
                query = query,
                items = pool,
                threshold = 0.45,
                label = { it.title },
            ) ?: return null
            if (current.onlyFavorites && match.uri.toString() !in current.favorites) {
                _state.value = current.copy(onlyFavorites = false)
            }
            playTrack(context, match)
            return match
        }

        private fun send(context: Context, action: String, block: Intent.() -> Unit = {}) {
            val intent = Intent(context, StealthAudioService::class.java).apply {
                this.action = action
                block()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && action != ACTION_STOP) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: MediaPlayer? = null
    private var progressJob: Job? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pausePlaybackNow()
            }
        }
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> pausePlaybackNow()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startQuietForeground()
        when (intent?.action) {
            ACTION_PLAY_URI -> {
                val uriStr = intent.getStringExtra(EXTRA_URI)
                val idx = _state.value.tracks.indexOfFirst { it.uri.toString() == uriStr }
                if (idx >= 0) playTrackAt(idx)
            }
            ACTION_TOGGLE_PLAY -> handleTogglePlay()
            ACTION_NEXT -> playNext()
            ACTION_PREV -> playPrevious()
            ACTION_SEEK_BY -> {
                val delta = intent.getLongExtra(EXTRA_MS, 0L)
                player?.let { mp ->
                    val next = (mp.currentPosition + delta).toInt().coerceIn(0, mp.duration.coerceAtLeast(0))
                    mp.seekTo(next)
                    _state.value = _state.value.copy(positionMs = next.toLong())
                }
            }
            ACTION_SEEK_TO -> {
                val target = intent.getLongExtra(EXTRA_MS, 0L)
                player?.let { mp ->
                    val clamped = target.toInt().coerceIn(0, mp.duration.coerceAtLeast(0))
                    mp.seekTo(clamped)
                    _state.value = _state.value.copy(positionMs = clamped.toLong())
                }
            }
            ACTION_TOGGLE_SHUFFLE -> {
                _state.value = _state.value.copy(shuffle = !_state.value.shuffle)
            }
            ACTION_SET_SHUFFLE -> {
                val enabled = intent.getBooleanExtra(EXTRA_BOOL, false)
                _state.value = _state.value.copy(shuffle = enabled)
            }
            ACTION_STOP -> {
                releasePlayer()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun pausePlaybackNow() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            stopProgressTicker()
            unregisterNoisyReceiver()
            _state.value = _state.value.copy(isPlaying = false, positionMs = mp.currentPosition.toLong())
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            ContextCompat.registerReceiver(this, becomingNoisyReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        noisyReceiverRegistered = false
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setOnAudioFocusChangeListener(audioFocusChangeListener)
            .build()
            .also { focusRequest = it }
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        focusRequest?.let { runCatching { am.abandonAudioFocusRequest(it) } }
    }

    private fun handleTogglePlay() {
        val current = _state.value
        val mp = player
        if (mp != null) {
            if (mp.isPlaying) {
                pausePlaybackNow()
                abandonAudioFocus()
            } else {
                if (requestAudioFocus()) {
                    registerNoisyReceiver()
                    mp.start()
                    startProgressTicker()
                    _state.value = current.copy(isPlaying = true)
                }
            }
        } else {
            val pool = current.visibleTracks
            if (pool.isNotEmpty()) {
                val idx = current.tracks.indexOfFirst { it.uri == pool.first().uri }.coerceAtLeast(0)
                playTrackAt(idx)
            }
        }
    }

    private fun playNext() {
        val current = _state.value
        val pool = current.visibleTracks
        if (pool.isEmpty()) return
        val currentUri = current.tracks.getOrNull(current.currentIndex)?.uri
        val poolIdx = pool.indexOfFirst { it.uri == currentUri }.coerceAtLeast(0)
        val nextPoolIdx = if (current.shuffle && pool.size > 1) {
            var r = pool.indices.random()
            if (r == poolIdx) r = (r + 1) % pool.size
            r
        } else {
            (poolIdx + 1) % pool.size
        }
        val targetIdx = current.tracks.indexOfFirst { it.uri == pool[nextPoolIdx].uri }
        if (targetIdx >= 0) playTrackAt(targetIdx)
    }

    private fun playPrevious() {
        val current = _state.value
        val pool = current.visibleTracks
        if (pool.isEmpty()) return
        val mp = player
        if (mp != null && mp.currentPosition > 3500) {
            mp.seekTo(0)
            _state.value = current.copy(positionMs = 0L)
            return
        }
        val currentUri = current.tracks.getOrNull(current.currentIndex)?.uri
        val poolIdx = pool.indexOfFirst { it.uri == currentUri }.coerceAtLeast(0)
        val prevPoolIdx = if (poolIdx <= 0) pool.lastIndex else poolIdx - 1
        val targetIdx = current.tracks.indexOfFirst { it.uri == pool[prevPoolIdx].uri }
        if (targetIdx >= 0) playTrackAt(targetIdx)
    }

    private fun playTrackAt(index: Int) {
        val tracks = _state.value.tracks
        if (tracks.isEmpty()) return
        val safeIdx = index.coerceIn(0, tracks.lastIndex)
        val track = tracks[safeIdx]

        releasePlayer()
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(applicationContext, track.uri)
                setOnPreparedListener { ready ->
                    if (!requestAudioFocus()) {
                        _state.value = _state.value.copy(isPlaying = false)
                        return@setOnPreparedListener
                    }
                    registerNoisyReceiver()
                    ready.start()
                    _state.value = _state.value.copy(
                        currentIndex = safeIdx,
                        isPlaying = true,
                        positionMs = 0L,
                        durationMs = ready.duration.toLong().coerceAtLeast(0L),
                    )
                    startProgressTicker()
                }
                setOnCompletionListener { playNext() }
                setOnErrorListener { _, _, _ ->
                    _state.value = _state.value.copy(isPlaying = false)
                    stopProgressTicker()
                    true
                }
                prepareAsync()
            }
            player = mp
        }.onFailure {
            _state.value = _state.value.copy(isPlaying = false)
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        progressJob = scope.launch {
            while (isActive) {
                val interactive = pm?.isInteractive ?: true
                if (interactive) {
                    player?.let { mp ->
                        if (mp.isPlaying) {
                            _state.value = _state.value.copy(
                                positionMs = mp.currentPosition.toLong(),
                                durationMs = mp.duration.toLong().coerceAtLeast(0L),
                            )
                        }
                    }
                    delay(500L)
                } else {
                    // Screen is off: MediaPlayer plays in hardware; avoid waking UI/StateFlow
                    delay(1500L)
                }
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releasePlayer() {
        stopProgressTicker()
        unregisterNoisyReceiver()
        abandonAudioFocus()
        player?.runCatching {
            if (isPlaying) stop()
            release()
        }
        player = null
        _state.value = _state.value.copy(isPlaying = false)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Background service",
                    NotificationManager.IMPORTANCE_MIN,
                ).apply {
                    description = "Keeps local audio active without a lock-screen card."
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun startQuietForeground() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Active")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setSilent(true)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    override fun onDestroy() {
        releasePlayer()
        scope.cancel()
        super.onDestroy()
    }
}
