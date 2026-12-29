package com.personal.voidlauncher.shef

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShefOfflineCoreTest {

    @Test
    fun calculator_evaluatesArithmeticAndPercentages() {
        assertEquals("100", ShefOfflineCalculator.evaluate("25 * 4")?.second)
        assertEquals("20", ShefOfflineCalculator.evaluate("(2 + 3) * 4")?.second)
        assertEquals("100", ShefOfflineCalculator.evaluate("20% of 500")?.second)
        assertEquals("100", ShefOfflineCalculator.evaluate("500-un 20%")?.second)
        assertEquals("3.5", ShefOfflineCalculator.evaluate("7 / 2")?.second)
        assertEquals("50", ShefOfflineCalculator.evaluate("hesabla 150 / 3")?.second)
        assertNull(ShefOfflineCalculator.evaluate("07:30 alarm qur"))
        assertNull(ShefOfflineCalculator.evaluate("10 / 0"))
    }

    @Test
    fun parser_handlesMusicCommandsOffline() {
        val fav = ShefOfflineParser.parse("favori mahnıları oxut").singleOrNull()
        assertEquals(ShefAction.MusicControl(MusicAction.PLAY_FAVORITES), fav)

        val next = ShefOfflineParser.parse("mahnını dəyiş").singleOrNull()
        assertEquals(ShefAction.MusicControl(MusicAction.NEXT), next)

        val prev = ShefOfflineParser.parse("əvvəlki mahnı").singleOrNull()
        assertEquals(ShefAction.MusicControl(MusicAction.PREVIOUS), prev)

        val pause = ShefOfflineParser.parse("pauza").singleOrNull()
        assertEquals(ShefAction.MusicControl(MusicAction.PAUSE), pause)

        val shuffleOn = ShefOfflineParser.parse("shuffle aç").singleOrNull()
        assertEquals(ShefAction.MusicControl(MusicAction.SHUFFLE_ON), shuffleOn)

        val seek = ShefOfflineParser.parse("15 saniyə irəli").singleOrNull()
        assertEquals(ShefAction.MusicControl(MusicAction.SEEK_FORWARD, seconds = 15), seek)

        val query = ShefOfflineParser.parse("heat waves oxut").singleOrNull()
        assertEquals(ShefAction.MusicControl(MusicAction.PLAY_QUERY, query = "heat waves"), query)
    }

    @Test
    fun parser_handlesDeviceStatusAndVolumeSteps() {
        assertEquals(
            ShefAction.DeviceStatus(DeviceStatusTarget.ALL),
            ShefOfflineParser.parse("status").singleOrNull(),
        )
        assertEquals(
            ShefAction.DeviceStatus(DeviceStatusTarget.BATTERY),
            ShefOfflineParser.parse("batareya neçə faizdir?").singleOrNull(),
        )
        assertEquals(
            ShefAction.DeviceStatus(DeviceStatusTarget.STORAGE),
            ShefOfflineParser.parse("yaddaş").singleOrNull(),
        )
        assertEquals(
            ShefAction.DeviceStatus(DeviceStatusTarget.TIME),
            ShefOfflineParser.parse("saat neçədir?").singleOrNull(),
        )
        assertEquals(
            ShefAction.OpenSettings(SettingsTarget.BATTERY),
            ShefOfflineParser.parse("batareya ayarlarını aç").singleOrNull(),
        )
        assertEquals(
            ShefAction.AdjustVolume(deltaPercent = 10, mute = false),
            ShefOfflineParser.parse("səsi artır").singleOrNull(),
        )
        assertEquals(
            ShefAction.AdjustVolume(deltaPercent = -10, mute = false),
            ShefOfflineParser.parse("səsi azalt").singleOrNull(),
        )
        assertEquals(
            ShefAction.AdjustVolume(deltaPercent = 0, mute = true),
            ShefOfflineParser.parse("mute").singleOrNull(),
        )
        assertEquals(
            ShefAction.SetVolumePercent(40),
            ShefOfflineParser.parse("səs 40%").singleOrNull(),
        )
    }

    @Test
    fun parser_handlesNotesHelpStopwatchAndRegressions() {
        assertEquals(ShefAction.NoteListToday, ShefOfflineParser.parse("bugünkü işlər").singleOrNull())
        assertEquals(ShefAction.ShowOfflineHelp, ShefOfflineParser.parse("kömək").singleOrNull())
        assertEquals(ShefAction.OpenStopwatch, ShefOfflineParser.parse("saniyəölçən").singleOrNull())
        assertEquals(ShefAction.SetFlashlight(false), ShefOfflineParser.parse("fənəri söndür").singleOrNull())
        assertEquals(ShefAction.SetAlarm(7, 30), ShefOfflineParser.parse("07:30 alarm qur").singleOrNull())
        assertEquals(ShefAction.SetTimer(300), ShefOfflineParser.parse("5 dəqiqəlik taymer").singleOrNull())
        assertEquals(ShefAction.OpenSettings(SettingsTarget.APP_INFO), ShefOfflineParser.parse("settings apps").singleOrNull())

        val msg = ShefOfflineParser.parse("adəmə yaz salam").singleOrNull()
        assertNotNull(msg)
        assertTrue(msg is ShefAction.DraftMessage)
    }
}
