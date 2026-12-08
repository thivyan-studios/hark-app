package com.thivyanstudios.hark.util

import java.util.Locale

/**
 * The live transcript, punctuated by Sherpa's punctuation model ([punctuate]), or given plain
 * sentence casing if that model isn't available ([punctuate] is null).
 *
 * The speech model outputs bare upper-case words ("HOW ARE YOU"). The punctuation model only
 * decides the mark after a word once it can see the words that follow, so punctuating each
 * phrase on its own would never end it ("How are you", not "How are you?"). Instead the most
 * recent phrases are punctuated together, each time the text changes: a phrase's ending is
 * settled once the next one has started. Older text is fixed in place ("frozen") at a
 * sentence end, so only the last few dozen words are ever re-punctuated.
 *
 * The model returns exactly one word for each word it's given (checked on HARK's model),
 * which is what lets finished words be frozen by position. If it ever doesn't, that text gets
 * plain sentence casing instead, so the transcript never loses or repeats words.
 */
class PunctuatedTranscript(
    private val punctuate: ((String) -> String)?,
    // Roughly how many recent words keep being re-punctuated
    private val liveWords: Int = LIVE_WORDS,
) {
    // Punctuated words that no longer change
    private val frozen = mutableListOf<String>()
    // Lower-case words of finished phrases that are still re-punctuated with what follows
    private val live = mutableListOf<String>()

    /** A phrase ended (the speaker paused). Its words join the live text. */
    @Synchronized
    fun finishPhrase(raw: String) {
        live += words(raw)
        if (live.size > liveWords) freezeOldWords()
    }

    /**
     * The whole transcript to show, with [partialRaw] (words still being spoken) at the end.
     * The end gets a full stop (or ? or !) only once nothing is being spoken.
     */
    @Synchronized
    fun text(partialRaw: String = ""): String {
        val partial = words(partialRaw)
        val recent = live + partial
        if (recent.isEmpty()) return frozen.joinToString(" ")

        var punctuated = punctuateWords(recent).joinToString(" ")
        punctuated = if (partial.isEmpty()) {
            // Everything said so far is finished, so it ends a sentence
            val bare = punctuated.trimEnd(',', ';', ':')
            when (bare.lastOrNull()) {
                null -> ""
                '.', '?', '!' -> bare
                else -> "$bare."
            }
        } else {
            // Still being spoken: no full stop or comma at the end yet
            punctuated.trimEnd('.', ',', ';', ':')
        }
        return when {
            frozen.isEmpty() -> punctuated
            punctuated.isEmpty() -> frozen.joinToString(" ")
            else -> frozen.joinToString(" ") + " " + punctuated
        }
    }

    @Synchronized
    fun clear() {
        frozen.clear()
        live.clear()
    }

    /**
     * Moves the oldest live words into [frozen]: everything up to the last sentence end that
     * still leaves at least half of [liveWords] live (so their endings keep their context).
     * Cutting at a sentence end means the live text starts a new sentence, so its first
     * capital is right. If no sentence has ended in a long stretch, the older half is frozen.
     */
    private fun freezeOldWords() {
        val punctuated = punctuateWords(live)
        val lastSentenceEnd = (0 until live.size - liveWords / 2).lastOrNull { punctuated[it].last() in ".?!" }
        val count = when {
            lastSentenceEnd != null -> lastSentenceEnd + 1
            live.size >= liveWords * 2 -> live.size / 2
            else -> return
        }
        frozen += punctuated.subList(0, count)
        live.subList(0, count).clear()
    }

    /** One punctuated word for each of [words]: the model's, or plain casing if it can't give that. */
    private fun punctuateWords(words: List<String>): List<String> {
        val model = punctuate ?: return plainCasing(words)
        val punctuated = try {
            model(words.joinToString(" ")).trim().split(whitespace).filter { it.isNotEmpty() }
        } catch (e: Exception) {
            return plainCasing(words)
        }
        return if (punctuated.size == words.size) punctuated else plainCasing(words)
    }

    /**
     * No punctuation: capitalises "I" (I'm, I'll...), and the first word if it starts a
     * sentence. [words] always follow straight on from the frozen text.
     */
    private fun plainCasing(words: List<String>): List<String> {
        val startsSentence = frozen.lastOrNull()?.let { it.last() in ".?!" } ?: true
        return words.mapIndexed { i, word -> plainCase(word, capital = i == 0 && startsSentence) }
    }

    private fun plainCase(word: String, capital: Boolean): String =
        if (capital || word == "i" || word.startsWith("i'")) {
            word.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
        } else {
            word
        }

    private fun words(raw: String): List<String> =
        raw.trim().lowercase(Locale.ENGLISH).split(whitespace).filter { it.isNotEmpty() }

    private companion object {
        val whitespace = Regex("\\s+")
        const val LIVE_WORDS = 40
    }
}
