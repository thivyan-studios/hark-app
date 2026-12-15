package com.thivyanstudios.hark.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code HARK runs on the journeys people take most: opening the app and visiting
 * each tab, including scrolling Settings. That code is then compiled ahead of time when HARK
 * is installed, instead of running uncompiled the first few times.
 *
 * Run it with `./gradlew :app:generateBaselineProfile` (phone connected). The result
 * is written to app/src/main/generated/baselineProfiles/ and should be committed.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        // Passed in by the Baseline Profile plugin: the app ID of the build being profiled
        val packageName = InstrumentationRegistry.getArguments().getString("targetAppId")
            ?: error("targetAppId wasn't passed; run this through the Gradle task above")

        rule.collect(packageName = packageName, includeInStartupProfile = true) {
            pressHome()
            startActivityAndWait()

            // Each run starts from a fresh install, so the welcome guide shows first
            device.wait(Until.findObject(By.text("Skip")), 3_000)?.let {
                it.click()
                device.waitForIdle()
            }

            // The tabs, by their labels. Transcribe and History only exist once live captions
            // are downloaded, so any that aren't there are skipped.
            for (tab in listOf("Transcribe", "History", "Settings")) {
                val button = device.findObject(By.text(tab)) ?: continue
                button.click()
                device.waitForIdle()
                if (tab == "Settings") {
                    device.findObject(By.scrollable(true))?.let { list ->
                        list.fling(Direction.DOWN)
                        device.waitForIdle()
                        list.fling(Direction.UP)
                        device.waitForIdle()
                    }
                }
            }
            device.findObject(By.text("Stream"))?.click()
            device.waitForIdle()
        }
    }
}
