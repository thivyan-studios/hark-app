package com.thivyanstudios.hark.util

import org.junit.Assert.assertEquals
import org.junit.Test

class BareTranscriptTest {

    @Test
    fun `words are lower case with single spaces`() {
        assertEquals("how are you", BareTranscript().text("  HOW   ARE YOU "))
    }

    @Test
    fun `no punctuation is added to finished phrases`() {
        val transcript = BareTranscript()
        transcript.finishPhrase("HOW ARE YOU")
        transcript.finishPhrase("I AM FINE")
        assertEquals("how are you i am fine", transcript.text())
    }

    @Test
    fun `words still being spoken follow the finished ones`() {
        val transcript = BareTranscript()
        transcript.finishPhrase("HELLO THERE")
        assertEquals("hello there how", transcript.text("HOW"))
    }

    @Test
    fun `blank phrases add nothing`() {
        val transcript = BareTranscript()
        transcript.finishPhrase("   ")
        assertEquals("", transcript.text())
        assertEquals("", transcript.text("  "))
    }

    @Test
    fun `clear empties the transcript`() {
        val transcript = BareTranscript()
        transcript.finishPhrase("HELLO")
        transcript.clear()
        assertEquals("", transcript.text())
    }
}
