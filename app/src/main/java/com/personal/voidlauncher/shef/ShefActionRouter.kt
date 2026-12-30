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
        val isEn = ShefLang.isEnglish(rawInput)
        val offlineActions = ShefOfflineParser.parse(rawInput)
        val actions = offlineActions.ifEmpty {
            val screen = ShefStepRunner.lastScreenText.takeIf { it.isNotBlank() }
            aiBrain.plan(rawInput, screen)
        }
        return actions.map { execute(it, confirmed = false, isEnglish = isEn) }
    }

    suspend fun execute(
        action: ShefAction,
        confirmed: Boolean = false,
        isEnglish: Boolean = false,
    ): ShefResult = when (action) {
        is ShefAction.LaunchApp -> launchApp(action.query, isEnglish)
        is ShefAction.UninstallApp -> uninstallApp(action.query, confirmed || !action.confirmRequired, isEnglish)
        is ShefAction.OpenSettings -> openSettings(action.target, isEnglish)
        is ShefAction.SetVolumePercent -> setVolume(action.percent, isEnglish)
        is ShefAction.AdjustVolume -> adjustVolume(action.deltaPercent, action.mute, isEnglish)
        is ShefAction.SetFlashlight -> setFlashlight(action.enabled, isEnglish)
        is ShefAction.SetTimer -> setTimer(action.seconds, action.label, isEnglish)
        is ShefAction.SetAlarm -> setAlarm(action.hour, action.minute, action.label, isEnglish)
        is ShefAction.OpenStopwatch -> openStopwatch(isEnglish)
        is ShefAction.MusicControl -> handleMusic(action, isEnglish)
        is ShefAction.DeviceStatus -> deviceStatus(action.target, isEnglish)
        is ShefAction.QuickCalc -> ShefResult(true, "${action.expression} = ${action.result}")
        is ShefAction.ShowOfflineHelp -> offlineHelp(isEnglish)
        is ShefAction.SuggestCommand -> {
            val prompt = if (action.isEnglish) {
                "Did you mean \"${action.label}\"?"
            } else {
                "Bunu demək istəyirdin: \"${action.label}\"?"
            }
            ShefResult(
                ok = true,
                message = prompt,
                needsConfirmation = true,
                pendingAction = action.target,
            )
        }
        is ShefAction.DraftMessage -> buildMessageDraft(action)
        is ShefAction.NoteAdd -> notesController.addTask(action.text, action.sectionTitle)
        is ShefAction.NoteCheck -> notesController.setCheckedByQuery(action.query, action.checked)
        is ShefAction.NoteDelete -> notesController.deleteByQuery(action.query, confirmed || !action.confirmRequired)
        is ShefAction.NoteAddSection -> notesController.addSection(action.sectionTitle)
        is ShefAction.NoteDeleteSection -> notesController.deleteSectionByQuery(action.sectionTitle, confirmed || !action.confirmRequired)
        is ShefAction.NoteListToday -> notesController.listTodaySummary()
        is ShefAction.AskAiBackground -> {
            val screen = if (action.includeScreenText) {
                ShefStepRunner.readCurrentScreenText().takeIf { it.isNotBlank() }
            } else null
            ShefResult(true, aiBrain.askBackground(action.prompt, screen))
        }
        is ShefAction.SendPromptToAiApp -> sendPromptToAiApp(action.targetPackage, action.prompt)
        is ShefAction.ReadScreenSummary -> {
            val screen = ShefStepRunner.readCurrentScreenText()
            if (screen.isBlank()) {
                ShefResult(false, if (isEnglish) "No readable text found on screen." else "Ekrandan oxuna bilən mətn tapılmadı.")
            } else {
                ShefResult(true, aiBrain.askBackground(action.question, screen))
            }
        }
        is ShefAction.Reply -> ShefResult(true, action.message)
    }

    private fun handleMusic(action: ShefAction.MusicControl, en: Boolean): ShefResult {
        val state = StealthAudioService.state.value
        return when (action.command) {
            MusicAction.PLAY_FAVORITES -> {
                val count = StealthAudioService.playFavorites(context)
                if (count == 0) {
                    ShefResult(
                        false,
                        if (en) "No favorite songs found. Tap the heart icon in the audio player first."
                        else "Favorit mahnı tapılmadı. Audio pleyerdə mahnıya ürək işarəsi qoy.",
                    )
                } else {
                    ShefResult(
                        true,
                        if (en) "Playing favorites ($count tracks)."
                        else "Favorit mahnılar oxunur ($count mahnı).",
                    )
                }
            }
            MusicAction.PLAY_QUERY -> {
                val match = StealthAudioService.playTrackByQuery(context, action.query)
                if (match == null) {
                    ShefResult(
                        false,
                        if (en) "Local track not found: \"${action.query}\""
                        else "\"${action.query}\" adlı yerli mahnı tapılmadı.",
                    )
                } else {
                    ShefResult(true, if (en) "Playing: ${match.title}" else "Oxunur: ${match.title}")
                }
            }
            MusicAction.PLAY -> {
                if (state.tracks.isEmpty()) StealthAudioService.ensureLibraryLoaded(context)
                if (StealthAudioService.state.value.tracks.isEmpty()) {
                    ShefResult(false, if (en) "No local tracks found." else "Yerli mahnı tapılmadı.")
                } else if (state.isPlaying) {
                    ShefResult(true, if (en) "Already playing." else "Artıq oxunur.")
                } else {
                    StealthAudioService.togglePlayPause(context)
                    val title = StealthAudioService.state.value.tracks.getOrNull(
                        StealthAudioService.state.value.currentIndex
                    )?.title
                    val msg = if (en) {
                        if (title != null) "Playing: $title" else "Playback started."
                    } else {
                        if (title != null) "Oxunur: $title" else "Musiqi başladı."
                    }
                    ShefResult(true, msg)
                }
            }
            MusicAction.PAUSE -> {
                if (!state.isPlaying) {
                    ShefResult(true, if (en) "Music is already paused." else "Musiqi artıq dayandırılıb.")
                } else {
                    StealthAudioService.togglePlayPause(context)
                    ShefResult(true, if (en) "Music paused." else "Musiqi pauzaya qoyuldu.")
                }
            }
            MusicAction.PLAY_PAUSE -> {
                StealthAudioService.togglePlayPause(context)
                val msg = if (en) {
                    if (state.isPlaying) "Music paused." else "Playback resumed."
                } else {
                    if (state.isPlaying) "Musiqi pauzaya qoyuldu." else "Musiqi davam edir."
                }
                ShefResult(true, msg)
            }
            MusicAction.STOP -> {
                StealthAudioService.stopPlayback(context)
                ShefResult(true, if (en) "Audio player stopped." else "Audio pleyer dayandırıldı.")
            }
            MusicAction.NEXT -> {
                if (state.tracks.isEmpty()) StealthAudioService.ensureLibraryLoaded(context)
                if (StealthAudioService.state.value.tracks.isEmpty()) {
                    ShefResult(false, if (en) "No local tracks found." else "Yerli mahnı tapılmadı.")
                } else {
                    StealthAudioService.next(context)
                    ShefResult(true, if (en) "Skipped to next track." else "Növbəti mahnıya keçildi.")
                }
            }
            MusicAction.PREVIOUS -> {
                if (state.tracks.isEmpty()) StealthAudioService.ensureLibraryLoaded(context)
                if (StealthAudioService.state.value.tracks.isEmpty()) {
                    ShefResult(false, if (en) "No local tracks found." else "Yerli mahnı tapılmadı.")
                } else {
                    StealthAudioService.previous(context)
                    ShefResult(true, if (en) "Skipped to previous track." else "Əvvəlki mahnıya keçildi.")
                }
            }
            MusicAction.SHUFFLE_ON -> {
                StealthAudioService.setShuffle(context, true)
                ShefResult(true, if (en) "Shuffle turned on." else "Qarışıq (shuffle) rejimi aktiv edildi.")
            }
            MusicAction.SHUFFLE_OFF -> {
                StealthAudioService.setShuffle(context, false)
                ShefResult(true, if (en) "Shuffle turned off." else "Qarışıq (shuffle) rejimi bağlandı.")
            }
            MusicAction.SEEK_FORWARD -> {
                StealthAudioService.seekBy(context, action.seconds * 1000L)
                ShefResult(true, if (en) "Forwarded +${action.seconds}s." else "+${action.seconds} san irəli sarıldı.")
            }
            MusicAction.SEEK_BACK -> {
                StealthAudioService.seekBy(context, -action.seconds * 1000L)
                ShefResult(true, if (en) "Rewound -${action.seconds}s." else "-${action.seconds} san geri sarıldı.")
            }
            MusicAction.NOW_PLAYING -> {
                val track = state.tracks.getOrNull(state.currentIndex)
                if (track == null) {
                    ShefResult(true, if (en) "No track selected right now." else "Hazırda seçili mahnı yoxdur.")
                } else {
                    val status = if (en) {
                        if (state.isPlaying) "Playing" else "Paused"
                    } else {
                        if (state.isPlaying) "Oxunur" else "Pauzada"
                    }
                    val fav = if (track.uri.toString() in state.favorites) " ♥" else ""
                    ShefResult(true, "$status: ${track.title}$fav")
                }
            }
        }
    }

    private fun deviceStatus(target: DeviceStatusTarget, en: Boolean): ShefResult {
        return when (target) {
            DeviceStatusTarget.BATTERY -> ShefResult(true, batteryLine(en))
            DeviceStatusTarget.TIME -> ShefResult(true, timeLine(en))
            DeviceStatusTarget.STORAGE -> ShefResult(true, storageLine(en))
            DeviceStatusTarget.VOLUME -> ShefResult(true, volumeLine(en))
            DeviceStatusTarget.BLUETOOTH -> ShefResult(true, bluetoothLine(en))
            DeviceStatusTarget.ALL -> {
                val lines = listOf(
                    timeLine(en),
                    batteryLine(en),
                    storageLine(en),
                    volumeLine(en),
                    bluetoothLine(en),
                )
                ShefResult(true, lines.joinToString("\n"))
            }
        }
    }

    private fun batteryLine(en: Boolean): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent == null) return if (en) "Battery: unavailable." else "Batareya: məlumat yoxdur."
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) ((level * 100f) / scale).roundToInt() else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val tempC = if (tempTenths > 0) " • %.1f°C".format(tempTenths / 10f) else ""
        val stateText = if (en) {
            if (charging) "charging" else "on battery"
        } else {
            if (charging) "şarj olur" else "batareyada"
        }
        val label = if (en) "Battery" else "Batareya"
        return if (pct >= 0) "$label: $pct% ($stateText)$tempC" else "$label: unavailable."
    }

    private fun timeLine(en: Boolean): String {
        val locale = if (en) Locale.ENGLISH else Locale("az")
        val fmt = SimpleDateFormat("HH:mm • dd.MM.yyyy (EEEE)", locale)
        return "${if (en) "Time" else "Saat"}: ${fmt.format(Date())}"
    }

    private fun storageLine(en: Boolean): String = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        if (en) "Storage: %.1f GB free / %.1f GB".format(freeGb, totalGb)
        else "Yaddaş: %.1f GB boş / %.1f GB".format(freeGb, totalGb)
    }.getOrDefault(if (en) "Storage: unavailable." else "Yaddaş: məlumat oxunmadı.")

    private fun volumeLine(en: Boolean): String {
        val pct = ShefVolumeLimiter.currentMusicPercent(context)
        return if (en) "Media volume: $pct%" else "Media səsi: $pct%"
    }

    private fun bluetoothLine(en: Boolean): String {
        val names = ShefVolumeLimiter.connectedBluetoothNames(context)
        return if (en) {
            if (names.isEmpty()) "Bluetooth audio: none connected."
            else "Bluetooth audio: ${names.joinToString()}"
        } else {
            if (names.isEmpty()) "Bluetooth audio: qoşulu cihaz yoxdur."
            else "Bluetooth audio: ${names.joinToString()}"
        }
    }

    private fun offlineHelp(en: Boolean): ShefResult = ShefResult(
        true,
        if (en) {
            """
            Offline commands (0 ms, no internet):
            • Music: "play favorites", "next song", "previous song", "play heat waves", "pause", "shuffle on", "forward 15"
            • Status: "status", "battery", "time", "storage", "earbuds"
            • Calc: "25 * 4", "20% of 500", "150 / 3"
            • Device: "volume 40%", "volume up", "volume down", "mute", "turn on flashlight", "display", "wifi"
            • Time: "timer 5 min", "alarm 07:30", "stopwatch"
            • Notes: "today tasks", "note: study SQL", "tomorrow: lecture"
            • Apps: "open <name>", "settings apps", "delete this app"
            """.trimIndent()
        } else {
            """
            Oflayn rejim əmrləri (0 ms, internetsiz):
            • Musiqi: "favorit mahnıları oxut", "mahnını dəyiş", "əvvəlki mahnı", "heat waves oxut", "pauza", "shuffle aç", "15 saniyə irəli"
            • Status: "status", "batareya neçə faizdir", "saat neçədir", "yaddaş", "qulaqcıq"
            • Kalkulyator: "25 * 4", "20% of 500", "150 / 3"
            • Səs & cihaz: "səs 40%", "səsi artır", "səsi azalt", "mute", "fənəri yandır/söndür", "ekran", "wifi"
            • Vaxt: "5 dəqiqəlik taymer", "07:30 alarm", "stopwatch"
            • Notlar: "bugünkü işlər", "not: SQL təkrar", "sabah: dərs", "SQL bitdi"
            • Tətbiq: "<ad> aç", "settings apps", "bu tətbiqi sil"
            """.trimIndent()
        },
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

    private fun launchApp(query: String, en: Boolean): ShefResult {
        val (pkg, label) = resolvePackage(query)
            ?: return ShefResult(false, if (en) "App not found: \"$query\"" else "Tətbiq tapılmadı: \"$query\"")
        val intent = pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return ShefResult(false, if (en) "Could not open $label." else "$label açıla bilmədi.")
        context.startActivity(intent)
        return ShefResult(true, if (en) "Opening $label." else "$label açılır.")
    }

    private fun uninstallApp(query: String, confirmed: Boolean, en: Boolean): ShefResult {
        val (pkg, label) = resolvePackage(query)
            ?: return ShefResult(false, if (en) "App not found: \"$query\"" else "Silinəcək tətbiq tapılmadı: \"$query\"")
        if (pkg == context.packageName) {
            return ShefResult(false, if (en) "Safety: Shef cannot uninstall itself." else "Təhlükəsizlik: Shef özünü silə bilmir.")
        }
        if (!confirmed) {
            return ShefResult(
                ok = true,
                message = if (en) "Uninstall \"$label\"?" else "\"$label\" tətbiqini silməyə əminsən?",
                needsConfirmation = true,
                pendingAction = ShefAction.UninstallApp(pkg, confirmRequired = false),
            )
        }
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return ShefResult(
            true,
            if (en) "Opened uninstall dialog for $label." else "$label üçün silmə pəncərəsi açıldı.",
        )
    }

    private fun openSettings(target: SettingsTarget, en: Boolean): ShefResult {
        val action = when (target) {
            SettingsTarget.WIFI -> Settings.Panel.ACTION_WIFI
            SettingsTarget.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            SettingsTarget.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
            SettingsTarget.SOUND -> Settings.ACTION_SOUND_SETTINGS
            SettingsTarget.BATTERY -> Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
            SettingsTarget.ACCESSIBILITY -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            SettingsTarget.APP_INFO -> Settings.ACTION_APPLICATION_SETTINGS
        }
        val msg = if (en) {
            when (target) {
                SettingsTarget.APP_INFO -> "Opened Apps settings."
                SettingsTarget.DISPLAY -> "Opened Display settings."
                SettingsTarget.SOUND -> "Opened Sound settings."
                else -> "Opened Settings."
            }
        } else {
            when (target) {
                SettingsTarget.APP_INFO -> "Tətbiqlər bölməsi açıldı."
                SettingsTarget.DISPLAY -> "Ekran ayarları açıldı."
                SettingsTarget.SOUND -> "Səs ayarları açıldı."
                else -> "Parametrlər açıldı."
            }
        }
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return ShefResult(true, msg)
    }

    private fun setVolume(percent: Int, en: Boolean): ShefResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val step = (max * (percent.coerceIn(0, 100) / 100f)).roundToInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, AudioManager.FLAG_SHOW_UI)
        return ShefResult(true, if (en) "Media volume set to $percent%." else "Media səsi $percent% edildi.")
    }

    private fun adjustVolume(deltaPercent: Int, mute: Boolean, en: Boolean): ShefResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (mute) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
            return ShefResult(true, if (en) "Media volume muted (0%)." else "Media səsi bağlandı (0%).")
        }
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val curPct = ((cur * 100f) / max).roundToInt()
        val nextPct = (curPct + deltaPercent).coerceIn(0, 100)
        val nextStep = (max * (nextPct / 100f)).roundToInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, nextStep, AudioManager.FLAG_SHOW_UI)
        val actualPct = ((nextStep * 100f) / max).roundToInt()
        return ShefResult(true, if (en) "Media volume: $actualPct%." else "Media səsi: $actualPct%.")
    }

    private fun setFlashlight(enabled: Boolean, en: Boolean): ShefResult {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.first { camId ->
                cm.getCameraCharacteristics(camId).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.setTorchMode(id, enabled)
            val msg = if (en) {
                if (enabled) "Flashlight turned on." else "Flashlight turned off."
            } else {
                if (enabled) "Fənər yandı." else "Fənər söndü."
            }
            ShefResult(true, msg)
        }.getOrElse {
            ShefResult(false, if (en) "Could not toggle flashlight." else "Fənər idarə edilə bilmədi.")
        }
    }

    private fun setTimer(seconds: Int, label: String, en: Boolean): ShefResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            val labelTime = when {
                seconds >= 3600 && seconds % 3600 == 0 -> "${seconds / 3600} ${if (en) "h" else "saat"}"
                seconds >= 60 && seconds % 60 == 0 -> "${seconds / 60} ${if (en) "min" else "dəq"}"
                else -> "$seconds ${if (en) "s" else "san"}"
            }
            ShefResult(true, if (en) "Timer set for $labelTime." else "$labelTime taymer quruldu.")
        }.getOrElse {
            ShefResult(false, if (en) "Could not set timer." else "Taymer qurula bilmədi.")
        }
    }

    private fun setAlarm(hour: Int, minute: Int, label: String, en: Boolean): ShefResult {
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
            ShefResult(true, if (en) "Alarm set for $formatted." else "$formatted üçün alarm quruldu.")
        }.getOrElse {
            ShefResult(false, if (en) "Could not set alarm." else "Alarm qurula bilmədi.")
        }
    }

    private fun openStopwatch(en: Boolean): ShefResult {
        val timersIntent = Intent(AlarmClock.ACTION_SHOW_TIMERS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(timersIntent)
            ShefResult(true, if (en) "Clock app opened." else "Saat tətbiqi açıldı (stopwatch / taymer).")
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                ShefResult(true, if (en) "Clock app opened." else "Saat tətbiqi açıldı.")
            }.getOrElse {
                ShefResult(false, if (en) "Could not open Clock app." else "Saat tətbiqi açıla bilmədi.")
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
