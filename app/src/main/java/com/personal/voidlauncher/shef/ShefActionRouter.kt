package com.personal.voidlauncher.shef

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import com.personal.voidlauncher.service.StealthAudioService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class ShefActionRouter(
    private val context: Context,
    private val notesController: ShefNotesController,
    private val aiBrain: ShefAiBrain,
    private val contactsProvider: () -> List<ShefContact> = { emptyList() },
) {
    private val pm: PackageManager = context.packageManager

    suspend fun handleCommand(rawInput: String): List<ShefResult> {
        val offlineActions = ShefOfflineParser.parse(rawInput)
        val actions = offlineActions.ifEmpty {
            aiBrain.plan(rawInput, ShefStepRunner.lastScreenText.takeIf { it.isNotBlank() })
        }
        return actions.map { execute(it, confirmed = false) }
    }

    suspend fun execute(action: ShefAction, confirmed: Boolean = false): ShefResult = when (action) {
        is ShefAction.LaunchApp -> launchApp(action.query)
        is ShefAction.UninstallApp -> uninstallApp(action.query, confirmed || !action.confirmRequired)
        is ShefAction.OpenSettings -> openSettings(action.target)
        is ShefAction.SetVolumePercent -> setVolume(action.percent)
        is ShefAction.AdjustVolume -> adjustVolume(action.deltaPercent, action.mute)
        is ShefAction.SetFlashlight -> setFlashlight(action.enabled)
        is ShefAction.SetTimer -> setTimer(action.seconds, action.label)
        is ShefAction.SetAlarm -> setAlarm(action.hour, action.minute, action.label)
        is ShefAction.OpenStopwatch -> openStopwatch()
        is ShefAction.MusicControl -> handleMusic(action)
        is ShefAction.DeviceStatus -> deviceStatus(action.target)
        is ShefAction.QuickCalc -> ShefResult(true, "${action.expression} = ${action.result}")
        is ShefAction.ShowOfflineHelp -> offlineHelp()
        is ShefAction.DraftMessage -> buildMessageDraft(action)
        is ShefAction.NoteAdd -> notesController.addTask(action.text, action.sectionTitle)
        is ShefAction.NoteCheck -> notesController.setCheckedByQuery(action.query, action.checked)
        is ShefAction.NoteDelete -> notesController.deleteByQuery(action.query, confirmed || !action.confirmRequired)
        is ShefAction.NoteAddSection -> notesController.addSection(action.sectionTitle)
        is ShefAction.NoteDeleteSection -> notesController.deleteSectionByQuery(action.sectionTitle, confirmed || !action.confirmRequired)
        is ShefAction.NoteListToday -> notesController.listTodaySummary()
        is ShefAction.AskAiBackground -> {
            val screen = if (action.includeScreenText) ShefStepRunner.lastScreenText else null
            ShefResult(true, aiBrain.askBackground(action.prompt, screen))
        }
        is ShefAction.SendPromptToAiApp -> sendPromptToAiApp(action.targetPackage, action.prompt)
        is ShefAction.ReadScreenSummary -> {
            val screen = ShefStepRunner.lastScreenText
            if (screen.isBlank()) ShefResult(false, "Ekrandan oxuna bilən mətn tapılmadı.")
            else ShefResult(true, aiBrain.askBackground(action.question, screen))
        }
        is ShefAction.Reply -> ShefResult(true, action.message)
    }

    private fun handleMusic(action: ShefAction.MusicControl): ShefResult {
        val state = StealthAudioService.state.value
        return when (action.command) {
            MusicAction.PLAY_FAVORITES -> {
                val count = StealthAudioService.playFavorites(context)
                if (count == 0) {
                    ShefResult(false, "Favori mahnı tapılmadı. Audio pleyerdə mahnıya ürək işarəsi qoy.")
                } else {
                    ShefResult(true, "Favori mahnılar oxunur ($count mahnı).")
                }
            }
            MusicAction.PLAY_QUERY -> {
                val match = StealthAudioService.playTrackByQuery(context, action.query)
                if (match == null) {
                    ShefResult(false, "\"${action.query}\" adlı yerli mahnı tapılmadı.")
                } else {
                    ShefResult(true, "Oxunur: ${match.title}")
                }
            }
            MusicAction.PLAY -> {
                if (state.tracks.isEmpty()) StealthAudioService.ensureLibraryLoaded(context)
                if (StealthAudioService.state.value.tracks.isEmpty()) {
                    ShefResult(false, "Yerli mahnı tapılmadı.")
                } else if (state.isPlaying) {
                    ShefResult(true, "Artıq oxunur.")
                } else {
                    StealthAudioService.togglePlayPause(context)
                    val title = StealthAudioService.state.value.tracks.getOrNull(
                        StealthAudioService.state.value.currentIndex
                    )?.title
                    ShefResult(true, if (title != null) "Oxunur: $title" else "Musiqi başladı.")
                }
            }
            MusicAction.PAUSE -> {
                if (!state.isPlaying) {
                    ShefResult(true, "Musiqi artıq dayandırılıb.")
                } else {
                    StealthAudioService.togglePlayPause(context)
                    ShefResult(true, "Musiqi pauzaya qoyuldu.")
                }
            }
            MusicAction.PLAY_PAUSE -> {
                StealthAudioService.togglePlayPause(context)
                ShefResult(true, if (state.isPlaying) "Musiqi pauzaya qoyuldu." else "Musiqi davam edir.")
            }
            MusicAction.STOP -> {
                StealthAudioService.stopPlayback(context)
                ShefResult(true, "Audio pleyer dayandırıldı.")
            }
            MusicAction.NEXT -> {
                if (state.tracks.isEmpty()) StealthAudioService.ensureLibraryLoaded(context)
                if (StealthAudioService.state.value.tracks.isEmpty()) {
                    ShefResult(false, "Yerli mahnı tapılmadı.")
                } else {
                    StealthAudioService.next(context)
                    ShefResult(true, "Növbəti mahnıya keçildi.")
                }
            }
            MusicAction.PREVIOUS -> {
                if (state.tracks.isEmpty()) StealthAudioService.ensureLibraryLoaded(context)
                if (StealthAudioService.state.value.tracks.isEmpty()) {
                    ShefResult(false, "Yerli mahnı tapılmadı.")
                } else {
                    StealthAudioService.previous(context)
                    ShefResult(true, "Əvvəlki mahnıya keçildi.")
                }
            }
            MusicAction.SHUFFLE_ON -> {
                StealthAudioService.setShuffle(context, true)
                ShefResult(true, "Qarışıq (shuffle) rejimi aktiv edildi.")
            }
            MusicAction.SHUFFLE_OFF -> {
                StealthAudioService.setShuffle(context, false)
                ShefResult(true, "Qarışıq (shuffle) rejimi bağlandı.")
            }
            MusicAction.SEEK_FORWARD -> {
                StealthAudioService.seekBy(context, action.seconds * 1000L)
                ShefResult(true, "+${action.seconds} san irəli sarıldı.")
            }
            MusicAction.SEEK_BACK -> {
                StealthAudioService.seekBy(context, -action.seconds * 1000L)
                ShefResult(true, "-${action.seconds} san geri sarıldı.")
            }
            MusicAction.NOW_PLAYING -> {
                val track = state.tracks.getOrNull(state.currentIndex)
                if (track == null) {
                    ShefResult(true, "Hazırda seçili mahnı yoxdur.")
                } else {
                    val status = if (state.isPlaying) "Oxunur" else "Pauzada"
                    val fav = if (track.uri.toString() in state.favorites) " ♥" else ""
                    ShefResult(true, "$status: ${track.title}$fav")
                }
            }
        }
    }

    private fun deviceStatus(target: DeviceStatusTarget): ShefResult {
        return when (target) {
            DeviceStatusTarget.BATTERY -> ShefResult(true, batteryLine())
            DeviceStatusTarget.TIME -> ShefResult(true, timeLine())
            DeviceStatusTarget.STORAGE -> ShefResult(true, storageLine())
            DeviceStatusTarget.VOLUME -> ShefResult(true, volumeLine())
            DeviceStatusTarget.BLUETOOTH -> ShefResult(true, bluetoothLine())
            DeviceStatusTarget.ALL -> {
                val lines = listOf(
                    timeLine(),
                    batteryLine(),
                    storageLine(),
                    volumeLine(),
                    bluetoothLine(),
                )
                ShefResult(true, lines.joinToString("\n"))
            }
        }
    }

    private fun batteryLine(): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent == null) return "Batareya: məlumat yoxdur."
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) ((level * 100f) / scale).roundToInt() else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val tempC = if (tempTenths > 0) " • %.1f°C".format(tempTenths / 10f) else ""
        val stateText = if (charging) "şarj olur" else "batareyada"
        return if (pct >= 0) "Batareya: $pct% ($stateText)$tempC" else "Batareya: məlumat yoxdur."
    }

    private fun timeLine(): String {
        val fmt = SimpleDateFormat("HH:mm • dd.MM.yyyy (EEEE)", Locale("az"))
        return "Saat: ${fmt.format(Date())}"
    }

    private fun storageLine(): String = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        "Yaddaş: %.1f GB boş / %.1f GB".format(freeGb, totalGb)
    }.getOrDefault("Yaddaş: məlumat oxunmadı.")

    private fun volumeLine(): String {
        val pct = ShefVolumeLimiter.currentMusicPercent(context)
        return "Media səsi: $pct%"
    }

    private fun bluetoothLine(): String {
        val names = ShefVolumeLimiter.connectedBluetoothNames(context)
        return if (names.isEmpty()) "Bluetooth audio: qoşulu cihaz yoxdur."
        else "Bluetooth audio: ${names.joinToString()}"
    }

    private fun offlineHelp(): ShefResult = ShefResult(
        true,
        """
        Oflayn rejim əmrləri (0 ms, internetsiz):
        • Musiqi: "favori mahnıları oxut", "mahnını dəyiş", "əvvəlki mahnı", "heat waves oxut", "pauza", "shuffle aç", "15 saniyə irəli"
        • Status: "status", "batareya neçə faizdir", "saat neçədir", "yaddaş", "qulaqcıq"
        • Kalkulyator: "25 * 4", "20% of 500", "150 / 3"
        • Səs & cihaz: "səs 40%", "səsi artır", "səsi azalt", "mute", "fənəri yandır/söndür", "ekran", "wifi"
        • Vaxt: "5 dəqiqəlik taymer", "07:30 alarm", "stopwatch"
        • Notlar: "bugünkü işlər", "not: SQL təkrar", "sabah: dərs", "SQL bitdi"
        • Tətbiq: "<ad> aç", "settings apps", "bu tətbiqi sil"
        """.trimIndent(),
    )

    private suspend fun buildMessageDraft(action: ShefAction.DraftMessage): ShefResult {
        val pool = contactsProvider()
        val matched = ShefContactCodec.findInPool(action.recipientName, pool)
            ?: return ShefResult(
                ok = false,
                message = if (pool.isEmpty()) {
                    "Kontakt havuzun boşdur. Shef ayarları (Tune) → Kontakt Havuzu-ndan gündəlik danışdığın insanları/qrupları əlavə et."
                } else {
                    "\"${action.recipientName}\" kontakt havuzunda tapılmadı. Mesaj yalnız havuzdakı insan/qruplara göndərilir."
                },
            )

        val variants = aiBrain.generateMessageVariants(matched.name, action.rawText)
        val replyTarget = ShefNotificationReplyStore.findBestMatch(matched.app, matched.name)
        val initialTone = if (action.defaultTone == MessageTone.RAW) MessageTone.RAW else matched.defaultTone

        val draft = SmartMessageDraft(
            recipientName = matched.name,
            target = matched.target,
            isGroup = matched.isGroup,
            app = matched.app,
            variants = variants,
            replyTarget = replyTarget,
            selectedTone = initialTone,
        )
        return ShefResult(
            ok = true,
            message = "${draft.recipientName} (${draft.app.label}) üçün mesaj hazırdır:",
            messageDraft = draft,
        )
    }

    private fun resolvePackage(query: String): Pair<String, String>? {
        if (query == "__FOREGROUND__") {
            val fg = ShefStepRunner.lastForegroundPackage ?: return null
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(fg, 0)).toString()
            }.getOrDefault(fg)
            return fg to label
        }

        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launchIntent, 0).map {
            val pkg = it.activityInfo.packageName
            val label = it.loadLabel(pm).toString()
            pkg to label
        }
        return ShefFuzzyMatcher.bestMatch(query, apps, threshold = 0.50) { it.second }
    }

    private fun launchApp(query: String): ShefResult {
        val (pkg, label) = resolvePackage(query)
            ?: return ShefResult(false, "Tətbiq tapılmadı: \"$query\"")
        val intent = pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return ShefResult(false, "$label açıla bilmədi.")
        context.startActivity(intent)
        return ShefResult(true, "$label açılır.")
    }

    private fun uninstallApp(query: String, confirmed: Boolean): ShefResult {
        val (pkg, label) = resolvePackage(query)
            ?: return ShefResult(false, "Silinəcək tətbiq tapılmadı: \"$query\"")
        if (pkg == context.packageName) {
            return ShefResult(false, "Təhlükəsizlik: Shef özünü silə bilmir.")
        }
        if (!confirmed) {
            return ShefResult(
                ok = true,
                message = "\"$label\" tətbiqini silməyə əminsən?",
                needsConfirmation = true,
                pendingAction = ShefAction.UninstallApp(pkg, confirmRequired = false),
            )
        }
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return ShefResult(true, "$label üçün silmə pəncərəsi açıldı.")
    }

    private fun openSettings(target: SettingsTarget): ShefResult {
        val action = when (target) {
            SettingsTarget.WIFI -> Settings.Panel.ACTION_WIFI
            SettingsTarget.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            SettingsTarget.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
            SettingsTarget.SOUND -> Settings.ACTION_SOUND_SETTINGS
            SettingsTarget.BATTERY -> Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
            SettingsTarget.ACCESSIBILITY -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            SettingsTarget.APP_INFO -> Settings.ACTION_APPLICATION_SETTINGS
        }
        val msg = when (target) {
            SettingsTarget.APP_INFO -> "Tətbiqlər bölməsi açıldı."
            SettingsTarget.DISPLAY -> "Ekran ayarları açıldı."
            SettingsTarget.SOUND -> "Səs ayarları açıldı."
            else -> "Parametrlər açıldı."
        }
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return ShefResult(true, msg)
    }

    private fun setVolume(percent: Int): ShefResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val step = (max * (percent.coerceIn(0, 100) / 100f)).roundToInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, AudioManager.FLAG_SHOW_UI)
        return ShefResult(true, "Media səsi $percent% edildi.")
    }

    private fun adjustVolume(deltaPercent: Int, mute: Boolean): ShefResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (mute) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
            return ShefResult(true, "Media səsi bağlandı (0%).")
        }
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val curPct = ((cur * 100f) / max).roundToInt()
        val nextPct = (curPct + deltaPercent).coerceIn(0, 100)
        val nextStep = (max * (nextPct / 100f)).roundToInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, nextStep, AudioManager.FLAG_SHOW_UI)
        val actualPct = ((nextStep * 100f) / max).roundToInt()
        return ShefResult(true, "Media səsi: $actualPct%.")
    }

    private fun setFlashlight(enabled: Boolean): ShefResult {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.first { camId ->
                cm.getCameraCharacteristics(camId).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.setTorchMode(id, enabled)
            ShefResult(true, if (enabled) "Fənər yandı." else "Fənər söndü.")
        }.getOrElse {
            ShefResult(false, "Fənər idarə edilə bilmədi.")
        }
    }

    private fun setTimer(seconds: Int, label: String): ShefResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            val labelTime = when {
                seconds >= 3600 && seconds % 3600 == 0 -> "${seconds / 3600} saat"
                seconds >= 60 && seconds % 60 == 0 -> "${seconds / 60} dəq"
                else -> "$seconds san"
            }
            ShefResult(true, "$labelTime taymer quruldu.")
        }.getOrElse {
            ShefResult(false, "Taymer qurula bilmədi.")
        }
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ShefResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            val formatted = "%02d:%02d".format(hour, minute)
            ShefResult(true, "$formatted üçün alarm quruldu.")
        }.getOrElse {
            ShefResult(false, "Alarm qurula bilmədi.")
        }
    }

    private fun openStopwatch(): ShefResult {
        val timersIntent = Intent(AlarmClock.ACTION_SHOW_TIMERS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(timersIntent)
            ShefResult(true, "Saat tətbiqi açıldı (stopwatch / taymer).")
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                ShefResult(true, "Saat tətbiqi açıldı.")
            }.getOrElse {
                ShefResult(false, "Saat tətbiqi açıla bilmədi.")
            }
        }
    }

    private fun sendPromptToAiApp(targetPackage: String, prompt: String): ShefResult {
        if (!ShefAllowlist.isAiAppAllowed(targetPackage)) {
            return ShefResult(false, "Bloklandı: yalnız Gemini və Claude allowlist-dədir.")
        }
        if (!ShefStepRunner.queuePromptToAiApp(targetPackage, prompt)) {
            return ShefResult(false, "Addım növbəyə düşmədi.")
        }
        val launch = pm.getLaunchIntentForPackage(targetPackage)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: run {
                ShefStepRunner.stop()
                return ShefResult(false, "AI tətbiqi quraşdırılmayıb: $targetPackage")
            }
        context.startActivity(launch)
        return ShefResult(true, "Prompt AI tətbiqinə göndərilir (dayandırmaq üçün STOP bas).")
    }
}
