package com.thivyanstudios.hark.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PunctuatedTranscriptTest {

    /**
     * Stands in for Sherpa's punctuation model, which (like the real one) never marks the
     * last word it's given: "how are you" → "How are you", but "how are you i am fine" →
     * "How are you? I am fine". Ends a sentence after "you" and "fine", capitalises after.
     */
    private val inputs = mutableListOf<String>()
    private val fakeModel: (String) -> String = { text ->
        inputs += text
        val words = text.split(" ")
        var capital = true
        words.mapIndexed { i, word ->
            val shown = if (capital || word == "i") word.replaceFirstChar { it.uppercase() } else word
            val last = i == words.lastIndex
            capital = false
            when {
                last -> shown
                word == "you" -> { capital = true; "$shown?" }
                word == "fine" -> { capital = true; "$shown." }
                else -> shown
            }
        }.joinToString(" ")
    }

    @Test
    fun `model is given clean lower-case words`() {
        PunctuatedTranscript(fakeModel).text("  HOW   ARE YOU ")
        assertEquals("how are you", inputs.last())
    }

    @Test
    fun `words still being spoken get no end mark`() {
        assertEquals("How are", PunctuatedTranscript(fakeModel).text("HOW ARE"))
    }

    @Test
    fun `a finished phrase with nothing after it ends with a full stop`() {
        val transcript = PunctuatedTranscript(fakeModel)
        transcript.finishPhrase("HOW ARE YOU")
        assertEquals("How are you.", transcript.text())
    }

    @Test
    fun `a phrase's ending is settled once the next one starts`() {
        val transcript = PunctuatedTranscript(fakeModel)
        transcript.finishPhrase("HOW ARE YOU")
        assertEquals("How are you? I am", transcript.text("I AM"))
        transcript.finishPhrase("I AM FINE")
        assertEquals("How are you? I am fine.", transcript.text())
    }

    @Test
    fun `a trailing comma becomes a full stop when nothing follows`() {
        val transcript = PunctuatedTranscript({ "In the sky," })
        transcript.finishPhrase("IN THE SKY")
        assertEquals("In the sky.", transcript.text())
    }

    @Test
    fun `old sentences are frozen and only recent words are punctuated again`() {
        val transcript = PunctuatedTranscript(fakeModel, liveWords = 6)
        transcript.finishPhrase("HOW ARE YOU")
        transcript.finishPhrase("I AM FINE")
        transcript.finishPhrase("AND HOW ARE YOU")
        assertEquals("How are you? I am fine. And how are you.", transcript.text())
        // Only the words after the frozen sentence end went to the model this time
        assertEquals("and how are you", inputs.last())
    }

    @Test
    fun `without a punctuation model, text gets plain sentence casing`() {
        val transcript = PunctuatedTranscript(null)
        transcript.finishPhrase("I THINK I'M FINE")
        assertEquals("I think I'm fine.", transcript.text())
    }

    @Test
    fun `a model that drops or adds words is ignored rather than misaligning the text`() {
        val transcript = PunctuatedTranscript({ "Just one" }, liveWords = 4)
        transcript.finishPhrase("HOW ARE YOU")
        transcript.finishPhrase("I AM FINE")
        transcript.finishPhrase("AND YOU")
        assertEquals("How are you I am fine and you.", transcript.text())
    }

    @Test
    fun `a model that returns nothing doesn't crash`() {
        val transcript = PunctuatedTranscript({ "" })
        transcript.finishPhrase("HELLO")
        assertEquals("Hello.", transcript.text())
    }

    @Test
    fun `clear empties the transcript`() {
        val transcript = PunctuatedTranscript(fakeModel)
        transcript.finishPhrase("HOW ARE YOU")
        transcript.clear()
        assertEquals("", transcript.text())
    }
}
