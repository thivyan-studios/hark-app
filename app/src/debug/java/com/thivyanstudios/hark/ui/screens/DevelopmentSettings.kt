package com.thivyanstudios.hark.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.thivyanstudios.hark.R
import com.thivyanstudios.hark.ui.viewmodel.SettingsUiState
import com.thivyanstudios.hark.ui.viewmodel.SettingsViewModel

/**
 * Settings → Development: tools for testing HARK. Debug builds only. This file and its text
 * (src/debug/res) aren't part of release, beta or profiling builds at all; those get the empty
 * version in src/nonDebug.
 */
@Composable
fun DevelopmentSettings(uiState: SettingsUiState, settingsViewModel: SettingsViewModel) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val addedMessage = stringResource(R.string.debug_samples_added)

    SettingsGroup(title = stringResource(R.string.settings_section_development)) {
        // Lets streaming start without a hearing aid connected. Needs Android's developer options.
        SettingsSwitchRow(
            text = stringResource(R.string.settings_bypass_bluetooth_checks),
            icon = Icons.Default.Bluetooth,
            checked = uiState.bypassBluetoothChecks,
            onCheckedChange = settingsViewModel::setBypassBluetoothChecks,
            hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
            enabled = uiState.isDeveloperOptionsEnabled
        )

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )

        // Fills History with made-up transcripts for testing
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (uiState.hapticFeedbackEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    settingsViewModel.addSampleTranscripts { count ->
                        Toast.makeText(context, String.format(addedMessage, count), Toast.LENGTH_SHORT).show()
                    }
                }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = stringResource(R.string.debug_add_samples),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
