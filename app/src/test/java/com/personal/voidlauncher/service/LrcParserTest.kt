package com.personal.voidlauncher.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parse_readsSyncedTimestampsAndSortsLines() {
        val raw = """
            [ti:Sample Track]
            [01:05.50]Second line
            [00:12.00]First line
            [02:00.123]Third line
        """.trimIndent()

        val lines = LrcParser.parse(raw)

        assertEquals(3, lines.size)
        assertEquals(12_000L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(65_500L, lines[1].timeMs)
        assertEquals("Second line", lines[1].text)
        assertEquals(120_123L, lines[2].timeMs)
        assertEquals("Third line", lines[2].text)
    }

    @Test
    fun isSynced_returnsFalseForPlainLyrics() {
        assertFalse(LrcParser.isSynced("Just plain lyrics\nwith no timestamps"))
        assertTrue(LrcParser.isSynced("[00:05.00]Hello"))
    }

    @Test
    fun findActiveIndex_returnsMatchingLineWithLeadWindow() {
        val lines = listOf(
            LyricLine(5_000L, "Line 1"),
            LyricLine(10_000L, "Line 2"),
            LyricLine(20_000L, "Line 3"),
        )

        assertEquals(-1, LrcParser.findActiveIndex(lines, 1_000L))
        assertEquals(0, LrcParser.findActiveIndex(lines, 4_900L))
        assertEquals(1, LrcParser.findActiveIndex(lines, 12_000L))
        assertEquals(2, LrcParser.findActiveIndex(lines, 25_000L))
    }

    @Test
    fun cleanQuery_stripsBracketNoiseAndUnderscores() {
        val cleaned = LrcLibFetcher.cleanQuery("Artist_-_Track_Name (Official Audio) [4K]")
        assertEquals("Artist Track Name", cleaned)
    }

    @Test
    fun buildSearchQueries_handlesSplitArtistNames() {
        val queries = LrcLibFetcher.buildSearchQueries("Group love - Tongue Tied.mp3")
        assertTrue(queries.contains("Group love Tongue Tied"))
        assertTrue(queries.contains("Grouplove Tongue Tied"))
        assertTrue(queries.contains("Tongue Tied"))
    }
}
