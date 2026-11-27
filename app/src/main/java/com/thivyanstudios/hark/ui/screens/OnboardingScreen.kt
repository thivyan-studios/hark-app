package com.thivyanstudios.hark.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thivyanstudios.hark.R
import kotlin.math.roundToInt

private const val STEP_COUNT = 3

/**
 * First-launch welcome guide (brand-new installs only): what HARK does, how to connect
 * hearing aids or other headphones, and the one-time captions download. Skippable; everything
 * here can also be done later in Settings.
 */
@Composable
fun OnboardingScreen(
    headsetsAllowed: Boolean,
    onHeadsetsAllowedChange: (Boolean) -> Unit,
    modelSizeMb: Int,
    isModelDownloaded: Boolean,
    /** 0–1 while the captions model downloads, null otherwise. */
    downloadProgress: Float?,
    onDownloadModel: () -> Unit,
    hapticFeedbackEnabled: Boolean,
    onFinish: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val isLastStep = step == STEP_COUNT - 1

    // System Back goes to the previous step (and leaves the app as usual from the first one)
    BackHandler(enabled = step > 0) { step-- }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        if (!isLastStep) {
            TextButton(onClick = onFinish, modifier = Modifier.align(Alignment.TopEnd)) {
                Text(stringResource(R.string.onboarding_skip))
            }
        }

        // The step itself, centred, sliding left/right as you go forward/back
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 4 * direction } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 4 * direction } + fadeOut())
            },
            label = "OnboardingStep",
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(top = 48.dp, bottom = 96.dp),
        ) { shownStep ->
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (shownStep) {
                    0 -> StepHeader(
                        icon = Icons.Rounded.Hearing,
                        title = stringResource(R.string.onboarding_welcome_title),
                        body = stringResource(R.string.onboarding_welcome_body),
                    )
                    1 -> {
                        StepHeader(
                            icon = Icons.Rounded.Bluetooth,
                            title = stringResource(R.string.onboarding_connect_title),
                            body = stringResource(R.string.onboarding_connect_body),
                        )
                        Spacer(Modifier.height(24.dp))
                        // Same look as a Settings block, with the same switch. A Surface (not a plain
                        // background) so the row's text gets the right colour on it.
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        ) {
                          Column(modifier = Modifier.padding(16.dp)) {
                            SettingsSwitchRow(
                                text = stringResource(R.string.onboarding_headsets_switch),
                                icon = Icons.Rounded.Headphones,
                                checked = headsetsAllowed,
                                onCheckedChange = onHeadsetsAllowedChange,
                                hapticFeedbackEnabled = hapticFeedbackEnabled,
                            )
                            Text(
                                text = stringResource(R.string.onboarding_headsets_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                          }
                        }
                    }
                    else -> {
                        StepHeader(
                            icon = Icons.Rounded.ClosedCaption,
                            title = stringResource(R.string.onboarding_captions_title),
                            body = stringResource(R.string.onboarding_captions_body, modelSizeMb),
                        )
                        Spacer(Modifier.height(24.dp))
                        CaptionsDownload(isModelDownloaded, downloadProgress, onDownloadModel)
                    }
                }
            }
        }

        // Progress dots, and Back / Next
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(STEP_COUNT) { index ->
                    Box(
                        Modifier
                            .size(if (index == step) 10.dp else 8.dp)
                            .background(
                                if (index == step) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                                CircleShape,
                            )
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    TextButton(onClick = { step-- }) { Text(stringResource(R.string.onboarding_back)) }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = { if (isLastStep) onFinish() else step++ }) {
                    Text(
                        stringResource(if (isLastStep) R.string.onboarding_get_started else R.string.onboarding_next),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepHeader(icon: ImageVector, title: String, body: String) {
    Box(
        modifier = Modifier
            .size(96.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
    }
    Spacer(Modifier.height(28.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    Text(
        text = body,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** Download button, then a progress bar while it downloads, then a "ready" tick. */
@Composable
private fun CaptionsDownload(isModelDownloaded: Boolean, downloadProgress: Float?, onDownloadModel: () -> Unit) {
    when {
        isModelDownloaded -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.onboarding_captions_ready),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        downloadProgress != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LinearProgressIndicator(
                progress = { downloadProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.onboarding_captions_downloading, (downloadProgress * 100).roundToInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FilledTonalButton(onClick = onDownloadModel) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.onboarding_captions_download), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.onboarding_captions_later),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
