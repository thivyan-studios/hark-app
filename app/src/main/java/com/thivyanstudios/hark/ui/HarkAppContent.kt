package com.thivyanstudios.hark.ui

import com.thivyanstudios.hark.ui.screens.OnboardingScreen
import com.thivyanstudios.hark.ui.theme.LocalGlassTranslucency
import com.thivyanstudios.hark.ui.theme.LocalBackdropBlur
import androidx.compose.ui.draw.blur
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.thivyanstudios.hark.ui.screens.placedWhile
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.thivyanstudios.hark.R
import com.thivyanstudios.hark.ui.screens.BottomNavBar
import com.thivyanstudios.hark.ui.screens.HistoryScreen
import com.thivyanstudios.hark.ui.screens.HomeScreen
import com.thivyanstudios.hark.ui.screens.SettingsScreen
import com.thivyanstudios.hark.ui.screens.TranscribeScreen
import com.thivyanstudios.hark.ui.theme.HarkToast
import com.thivyanstudios.hark.ui.viewmodel.SettingsViewModel
import com.thivyanstudios.hark.util.Constants.Navigation
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HarkAppContent(
    uiState: MainUiState,
    snackbarHostState: SnackbarHostState,
    mainViewModel: com.thivyanstudios.hark.ui.viewmodel.MainViewModel,
    settingsViewModel: SettingsViewModel,
    onToggleStreaming: () -> Unit,
    onClearTranscription: () -> Unit,
    onShareTranscription: (String) -> Unit,
    onRequestBatteryOptimizationExemption: () -> Unit,
    onOnboardingFinished: () -> Unit,
) {
    val navController = rememberNavController()
    val navBackStackEntry = navController.currentBackStackEntryAsState().value

    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val navigationBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Shared between the screens (blur source) and the floating navbar (blur effect)
    val hazeState = rememberHazeState()

    // Blurred while a glass dialog (e.g. the transcript editor) is open over the app
    var backdropBlurred by remember { mutableStateOf(false) }
    val backdropBlurRadius by animateDpAsState(if (backdropBlurred) 20.dp else 0.dp, label = "BackdropBlur")
    // History's search field takes the navbar's place while it's open
    var historySearching by remember { mutableStateOf(false) }

    // Tablets (shortest side >= 600dp, in either orientation) get Home and the other
    // pages side by side. Phones keep the single-screen layout.
    val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600

    // Nothing to draw until the app knows its state (e.g. whether a speech model is
    // installed); the splash screen covers this. The start page below depends on it, and a
    // page can't be swapped for another once it's on screen without visibly flashing.
    if (uiState.isLoading) return

    // Brand-new install: the welcome guide comes before everything else
    if (uiState.showOnboarding) {
        LaunchedEffect(Unit) { mainViewModel.onboardingShown() }
        val model = settingsState.availableModels.firstOrNull()
        OnboardingScreen(
            headsetsAllowed = settingsState.enableBluetoothHeadsetSupport,
            onHeadsetsAllowedChange = settingsViewModel::setEnableBluetoothHeadsetSupport,
            modelSizeMb = ((model?.totalSizeBytes ?: 0L) / 1_000_000L).toInt(),
            isModelDownloaded = model != null && model.id in settingsState.downloadedModelIds,
            downloadProgress = model?.let { settingsState.downloadProgress[it.id] },
            onDownloadModel = { model?.let { settingsViewModel.downloadModel(it.id) } },
            hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
            onFinish = onOnboardingFinished,
        )
        return
    }

    // Tablets open on Transcribe (the mic is already on screen beside it), or on Settings when
    // there's no speech model yet (that's where it's downloaded). Phones open on Stream.
    // Decided once: the start page must stay the same for the whole session.
    val startRoute = remember(isTablet) {
        when {
            !isTablet -> Navigation.ROUTE_HOME
            uiState.isModelAvailable -> Navigation.ROUTE_TRANSCRIBE
            else -> Navigation.ROUTE_SETTINGS
        }
    }
    val currentRoute = navBackStackEntry?.destination?.route ?: startRoute

    val onNavigate: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val homeScreen: @Composable () -> Unit = {
        HomeScreen(
            isStreaming = uiState.isStreaming,
            onStreamButtonClick = onToggleStreaming,
            hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
            isModelAvailable = uiState.isModelAvailable,
        )
    }

    // The pages reachable from the navbar. On tablets Home lives in its own pane instead.
    val pages: @Composable (Modifier) -> Unit = { modifier ->
        NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = modifier.hazeSource(hazeState),
            // Back crossfades like switching tabs. Navigation's own Back animation shrinks the
            // page into the centre, and newer Android plays it for the navbar Back button too.
            predictivePopEnterTransition = { fadeIn(tween(PAGE_FADE_MS)) },
            predictivePopExitTransition = { fadeOut(tween(PAGE_FADE_MS)) },
        ) {
            if (!isTablet) {
                composable(Navigation.ROUTE_HOME) { homeScreen() }
            }
            composable(Navigation.ROUTE_TRANSCRIBE) {
                TranscribeScreen(
                    isStreaming = uiState.isStreaming,
                    transcription = uiState.transcription,
                    onClearTranscription = onClearTranscription,
                    onShareTranscription = onShareTranscription,
                    fontSize = settingsState.transcriptionFontSize,
                    hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
                    micOnSamePage = isTablet,
                )
            }
            composable(Navigation.ROUTE_HISTORY) {
                HistoryScreen(
                    history = uiState.history,
                    onDeleteAll = { mainViewModel.deleteAllHistory() },
                    onDeleteById = { id -> mainViewModel.deleteHistoryItem(id) },
                    onShare = onShareTranscription,
                    onEdit = { id, text -> mainViewModel.updateHistoryItem(id, text) },
                    hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
                    onSearchingChange = { historySearching = it },
                )
            }
            composable(Navigation.ROUTE_SETTINGS) {
                SettingsScreen(
                    settingsViewModel = settingsViewModel,
                    onRequestBatteryOptimizationExemption = onRequestBatteryOptimizationExemption
                )
            }
        }
    }

    CompositionLocalProvider(
        LocalBackdropBlur provides { backdropBlurred = it },
        LocalGlassTranslucency provides settingsState.glassTranslucency,
    ) {
        Scaffold(
            modifier = Modifier.blur(backdropBlurRadius),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 120.dp + navigationBarsPadding) // Lift above navbar
                ) { data ->
                    HarkToast(
                        snackbarData = data,
                        icon = Icons.Default.Info
                    )
                }
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            if (isTablet) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    Box(modifier = Modifier.weight(0.42f).fillMaxHeight()) {
                        homeScreen()
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                        pages(Modifier.fillMaxSize())
                        // With no transcription model, Settings is the only page, so no navbar is needed
                        if (uiState.isModelAvailable) {
                            NavBarVisibility(visible = { !historySearching }, modifier = Modifier.align(Alignment.BottomCenter)) {
                                BottomNavBar(
                                    currentRoute = currentRoute,
                                    onNavigate = onNavigate,
                                    hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
                                    isModelAvailable = uiState.isModelAvailable,
                                    hazeState = hazeState,
                                    showStreamTab = false,
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    pages(Modifier.fillMaxSize())
                    NavBarVisibility(visible = { !historySearching }, modifier = Modifier.align(Alignment.BottomCenter)) {
                        BottomNavBar(
                            currentRoute = currentRoute,
                            onNavigate = onNavigate,
                            hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
                            isModelAvailable = uiState.isModelAvailable,
                            hazeState = hazeState,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Slides the navbar down out of sight (and back up) when a page needs its spot. The navbar
 * stays built while hidden and only moves, so hiding and showing it rebuilds nothing.
 */
@Composable
private fun NavBarVisibility(visible: () -> Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    // Read here, not by the caller, so toggling it only touches the navbar
    val hidden = animateFloatAsState(
        targetValue = if (visible()) 0f else 1f,
        animationSpec = tween(NAVBAR_SLIDE_MS),
        label = "NavBarHidden",
    )
    Box(
        modifier = modifier
            .placedWhile { hidden.value < 1f }
            .graphicsLayer {
                translationY = size.height * hidden.value
                alpha = 1f - hidden.value
            }
    ) { content() }
}

private const val NAVBAR_SLIDE_MS = 250

/** Navigation's standard page crossfade length. */
private const val PAGE_FADE_MS = 700
