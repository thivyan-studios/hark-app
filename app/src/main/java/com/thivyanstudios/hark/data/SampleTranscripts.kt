package com.thivyanstudios.hark.data

import com.thivyanstudios.hark.data.local.TranscriptionEntity
import java.util.concurrent.TimeUnit

/**
 * Made-up transcripts for testing History in debug builds (Settings → Add sample transcripts).
 * Only reachable when BuildConfig.DEBUG is true, so release builds strip it out.
 *
 * They're chosen to exercise History: dates from minutes to months ago, a long lecture that's
 * cut off on its card (search "exam" to see the preview jump to the match), words shared
 * between transcripts ("budget", "lecture", "Photosynthesis"), and awkward text (accents,
 * symbols, an emoji, line breaks).
 */
object SampleTranscripts {

    fun create(now: Long = System.currentTimeMillis()): List<TranscriptionEntity> {
        fun ago(days: Long = 0, hours: Long = 0, minutes: Long = 0) =
            now - TimeUnit.DAYS.toMillis(days) - TimeUnit.HOURS.toMillis(hours) - TimeUnit.MINUTES.toMillis(minutes)

        return listOf(
            ago(minutes = 20) to "Can you pass me the salt please? Thanks. So what time does the train leave tomorrow?",
            ago(hours = 2) to "The meeting is moved to Thursday at three o'clock. Please bring the budget figures " +
                "for next year and the updated timeline. Sarah will present the marketing plan.",
            ago(hours = 5) to LECTURE,
            ago(days = 1, hours = 1) to "Doctor: How have you been sleeping? Any dizziness when you stand up? We'll " +
                "keep the dose the same for now and check your blood pressure again in two weeks.",
            ago(days = 1, hours = 6) to "Your order number is 4 4 7 1 9. It should arrive between Tuesday and " +
                "Wednesday. Is there anything else I can help you with today?",
            ago(days = 3) to "Happy birthday! We got you a cake from the bakery on Main Street. Make a wish!",
            ago(days = 4, hours = 3) to "Attention passengers, the 7:45 service to Cape Town is delayed by " +
                "approximately twenty minutes. We apologise for the inconvenience.",
            ago(days = 5) to "Okay, so the budget is tight this quarter. We can't approve new hires until " +
                "January, but the training budget is still available.",
            ago(days = 21) to "Short one.",
            ago(days = 30) to "Café, naïve, résumé — testing accented words. Numbers: 3.14, 100%, R250. " +
                "Symbols: & / @ # and an emoji 🙂.",
            ago(days = 45) to "Line one of a multi-line note.\nLine two continues here.\n\nAnd a final line after a blank one.",
            ago(days = 60) to "The lecture on Photosynthesis was cancelled, so we covered the Krebs cycle " +
                "instead. Remember the exam is in December.",
        ).map { (timestamp, text) -> TranscriptionEntity(text = text, timestamp = timestamp) }
    }

    private const val LECTURE =
        "Good morning everyone, let's get started. Today we're continuing with cell biology, and I want to " +
            "begin by recapping where we left off last week. We talked about the structure of the cell " +
            "membrane, the phospholipid bilayer, and how proteins are embedded in it. Some of those proteins " +
            "act as channels, some as pumps, and some as receptors. Remember that the membrane is selectively " +
            "permeable, which means small non-polar molecules pass through easily while ions need help. Now, " +
            "moving on to today's topic. We're going to look at how cells make energy, and the big idea here " +
            "is photosynthesis in plants and cellular respiration in nearly everything. Photosynthesis happens " +
            "in the chloroplast. The light-dependent reactions take place in the thylakoid membranes, and the " +
            "Calvin cycle takes place in the stroma. The Calvin cycle uses ATP and NADPH from the light " +
            "reactions to fix carbon dioxide into sugar. This will definitely be in the exam, so make sure you " +
            "can draw the cycle and label the inputs and outputs. For next week, please read chapter seven and " +
            "attempt the practice questions at the end."
}
