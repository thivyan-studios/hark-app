package com.thivyanstudios.hark.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistorySearchTest {

    @Test
    fun `search words are lower-cased, split on spaces and de-duplicated`() {
        assertEquals(listOf("hello", "world"), searchWords("  Hello   WORLD hello "))
        assertEquals(emptyList<String>(), searchWords("   "))
    }

    @Test
    fun `every word must appear, in any order and case`() {
        val text = "The lecture covered Photosynthesis and the Calvin cycle"
        assertTrue(matchesAll(text, searchWords("calvin photo")))
        assertFalse(matchesAll(text, searchWords("calvin krebs")))
    }

    @Test
    fun `preview is unchanged when the match is near the start`() {
        val text = "Meeting about the budget for next year"
        assertEquals(text, previewText(text, searchWords("budget")))
    }

    @Test
    fun `preview starts just before a match that is far into the text`() {
        val filler = "word ".repeat(100)
        val text = filler + "here is the important part"
        val preview = previewText(text, searchWords("important"))
        assertTrue(preview.startsWith("…"))
        assertTrue(preview.contains("important"))
        assertTrue(preview.length < text.length)
    }
}
