package com.thivyanstudios.hark.ui.screens

import androidx.compose.runtime.Composable
import com.thivyanstudios.hark.ui.viewmodel.SettingsUiState
import com.thivyanstudios.hark.ui.viewmodel.SettingsViewModel

/**
 * Release, beta and profiling builds have no Development section. The real one (debug builds
 * only) is in src/debug.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DevelopmentSettings(uiState: SettingsUiState, settingsViewModel: SettingsViewModel) = Unit
