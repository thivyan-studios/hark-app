package com.thivyanstudios.hark.data.model

import com.thivyanstudios.hark.util.Constants

data class UserPreferences(
    val hapticFeedbackEnabled: Boolean = false,
    val keepScreenOn: Boolean = false,
    val enableBluetoothHeadsetSupport: Boolean = false,
    val microphoneGain: Float = Constants.Preferences.DEFAULT_GAIN,
    val noiseSuppressionEnabled: Boolean = false,
    val dynamicsProcessingEnabled: Boolean = true, // safety limiter on unless the user turns it off
    val trebleBoostEnabled: Boolean = false,
    val bypassBluetoothChecks: Boolean = false,
    val transcriptModeEnabled: Boolean = false,
    val sttThreads: Int = 4,
    val transcriptionFontSize: Float = 22f,
    // 1 = the full glass look (most see-through), 0 = solid panels
    val glassTranslucency: Float = 1f,
    // Whether the first-launch welcome guide has been finished (or skipped)
    val onboardingCompleted: Boolean = false,
    val selectedModelId: String = "ggml-base-q8_0"
)
