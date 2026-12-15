package com.thivyanstudios.hark.util

import java.util.Locale

/**
 * The live transcript as bare words: lower case, single spaces, no punctuation or capitals.
 *
 * The speech model outputs upper-case words ("HOW ARE YOU"); each finished phrase (the
 * speaker paused) is kept, and the words still being spoken follow on after them.
 */
class BareTranscript {
    private val finished = mutableListOf<String>()

    /** A phrase ended (the speaker paused). Its words join the finished text. */
    @Synchronized
    fun finishPhrase(raw: String) {
        finished += words(raw)
    }

    /** The whole transcript to show, with [partialRaw] (words still being spoken) at the end. */
    @Synchronized
    fun text(partialRaw: String = ""): String = (finished + words(partialRaw)).joinToString(" ")

    @Synchronized
    fun clear() {
        finished.clear()
    }

    private fun words(raw: String): List<String> =
        raw.trim().lowercase(Locale.ENGLISH).split(whitespace).filter { it.isNotEmpty() }

    private companion object {
        val whitespace = Regex("\\s+")
    }
}
