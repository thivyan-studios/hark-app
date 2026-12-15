package com.thivyanstudios.hark.ui.screens

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BadgedBox
import com.thivyanstudios.hark.ui.theme.glassRim
import com.thivyanstudios.hark.ui.theme.rememberPanelGlassStyle
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thivyanstudios.hark.R
import com.thivyanstudios.hark.util.Constants.Navigation
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun BottomNavBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    hapticFeedbackEnabled: Boolean,
    isModelAvailable: Boolean,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    // Tablets keep Home on screen in its own pane, so the Stream tab isn't needed there
    showStreamTab: Boolean = true,
) {
    val shape = RoundedCornerShape(36.dp)
    // Frosted glass over whatever scrolls behind the bar (a little more blur than other panels)
    val glassStyle = rememberPanelGlassStyle(blurRadius = 28.dp)
    val rimBrush = glassRim()

    val navigationBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp + navigationBarsPadding, start = 20.dp, end = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .height(72.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.35f),
                )
                .clip(shape)
                .hazeBlur(input = HazeInput.Sources(hazeState), style = glassStyle)
                .border(1.dp, rimBrush, shape)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showStreamTab) {
                    AnimatedNavigationBarItem(
                        icon = Icons.Rounded.Mic,
                        labelResId = R.string.nav_stream,
                        tapAnimation = NavIconTapAnimation.Pulse,
                        selected = currentRoute == Navigation.ROUTE_HOME,
                        onClick = { onNavigate(Navigation.ROUTE_HOME) },
                        hapticFeedbackEnabled = hapticFeedbackEnabled
                    )
                }
                if (isModelAvailable) {
                    AnimatedNavigationBarItem(
                        icon = Icons.Rounded.RecordVoiceOver,
                        labelResId = R.string.nav_transcribe,
                        tapAnimation = NavIconTapAnimation.Nod,
                        selected = currentRoute == Navigation.ROUTE_TRANSCRIBE,
                        onClick = { onNavigate(Navigation.ROUTE_TRANSCRIBE) },
                        hapticFeedbackEnabled = hapticFeedbackEnabled
                    )
                    AnimatedNavigationBarItem(
                        icon = Icons.Rounded.History,
                        labelResId = R.string.nav_history,
                        tapAnimation = NavIconTapAnimation.Rewind,
                        selected = currentRoute == Navigation.ROUTE_HISTORY,
                        onClick = { onNavigate(Navigation.ROUTE_HISTORY) },
                        hapticFeedbackEnabled = hapticFeedbackEnabled
                    )
                }
                AnimatedNavigationBarItem(
                    icon = Icons.Rounded.Settings,
                    labelResId = R.string.nav_settings,
                    tapAnimation = NavIconTapAnimation.Turn,
                    selected = currentRoute == Navigation.ROUTE_SETTINGS,
                    onClick = { onNavigate(Navigation.ROUTE_SETTINGS) },
                    hapticFeedbackEnabled = hapticFeedbackEnabled,
                    // Live captions haven't been downloaded yet; the bubble in Settings offers them
                    showBadge = !isModelAvailable,
                )
            }
        }
    }
}

/** How a navbar icon moves when it's tapped, chosen to suit what the icon shows. */
enum class NavIconTapAnimation {
    /** The mic swells twice, like a sound level. */
    Pulse,
    /** The speaking head nods, as if talking. */
    Nod,
    /** The clock winds back a full turn. */
    Rewind,
    /** The gear turns half a turn, settling with a little overshoot. */
    Turn,
}

/** Drives an icon's tap animation; [play] starts it again from rest on every tap. */
private class NavIconMotion(private val scope: CoroutineScope) {
    val scale = Animatable(1f)
    val rotation = Animatable(0f)
    val offsetY = Animatable(0f)

    fun play(animation: NavIconTapAnimation) {
        scope.launch {
            awaitSmoothFrames()
            scale.snapTo(1f)
            rotation.snapTo(0f)
            offsetY.snapTo(0f)
            when (animation) {
                NavIconTapAnimation.Pulse -> repeat(2) {
                    scale.animateTo(1.22f, tween(110, easing = FastOutSlowInEasing))
                    scale.animateTo(1f, tween(140, easing = FastOutSlowInEasing))
                }
                NavIconTapAnimation.Nod -> {
                    launch {
                        repeat(2) {
                            offsetY.animateTo(-3f, tween(90))
                            offsetY.animateTo(1.5f, tween(90))
                        }
                        offsetY.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                    }
                    rotation.animateTo(-12f, tween(120))
                    rotation.animateTo(8f, tween(140))
                    rotation.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                }
                NavIconTapAnimation.Rewind ->
                    rotation.animateTo(-360f, tween(520, easing = FastOutSlowInEasing))
                NavIconTapAnimation.Turn ->
                    rotation.animateTo(
                        180f,
                        spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow),
                    )
            }
            // Back to rest, so the next tap starts from the same place
            rotation.snapTo(0f)
        }
    }

    /**
     * Waits out the slow frames a tap causes. Opening a page builds it in the next frame or
     * two, which can freeze the screen for over 300 ms (Settings and History especially). The
     * animations run by the clock, so starting at once would spend most of them while nothing
     * is drawn, and the gear's turn would look like a jump or not happen at all. Starts once
     * a frame arrives on time again, or after [MAX_START_WAIT_NANOS] at most.
     */
    private suspend fun awaitSmoothFrames() {
        val start = withFrameNanos { it }
        var previous = start
        while (true) {
            val now = withFrameNanos { it }
            if (now - previous <= SMOOTH_FRAME_NANOS || now - start >= MAX_START_WAIT_NANOS) return
            previous = now
        }
    }

    private companion object {
        // Two frames at 60 Hz: anything slower is still the page being built
        const val SMOOTH_FRAME_NANOS = 34_000_000L
        const val MAX_START_WAIT_NANOS = 600_000_000L
    }
}

@Composable
fun AnimatedNavigationBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    labelResId: Int,
    tapAnimation: NavIconTapAnimation,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hapticFeedbackEnabled: Boolean,
    // A small dot on the icon, like an app's notification badge
    showBadge: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ), label = "PressScale"
    )

    val iconColor by animateColorAsState(
        targetValue = if (selected) 
            MaterialTheme.colorScheme.onSecondaryContainer
        else 
            MaterialTheme.colorScheme.onSurfaceVariant,
        label = "IconColor"
    )

    val indicatorColor by animateColorAsState(
        targetValue = if (selected)
            MaterialTheme.colorScheme.secondaryContainer
        else
            Color.Transparent,
        label = "IndicatorColor"
    )

    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val motion = remember(scope) { NavIconMotion(scope) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) {
                if (hapticFeedbackEnabled && !selected) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                motion.play(tapAnimation)
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // M3 Active Indicator Pill around the Icon
            Box(
                modifier = Modifier
                    // Drawn rather than clipped, so the badge dot can sit over the pill's edge
                    .background(indicatorColor, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    },
                contentAlignment = Alignment.Center
            ) {
                BadgedBox(badge = { if (showBadge) NavBadgeDot() }) {
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(labelResId),
                        tint = iconColor,
                        // Only the icon moves, so the badge dot stays put
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = motion.scale.value
                                scaleY = motion.scale.value
                                rotationZ = motion.rotation.value
                                translationY = motion.offsetY.value * density
                            }
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(labelResId),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Material You style badge: a dot in the theme's accent colour (so it follows the wallpaper
 * colours on Android 12+), with a ring in the navbar's colour that cuts it out from the icon.
 */
@Composable
private fun NavBadgeDot() {
    Box(
        modifier = Modifier
            // Out to the icon's top-right corner, so it doesn't cover the icon itself
            .offset(x = 4.dp, y = (-4).dp)
            .size(12.dp)
            .background(MaterialTheme.colorScheme.surface, CircleShape)
            .padding(2.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
    )
}
