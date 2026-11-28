package com.thivyanstudios.hark.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.thivyanstudios.hark.R
import com.thivyanstudios.hark.data.local.TranscriptionEntity
import com.thivyanstudios.hark.ui.theme.GlassActionBar
import com.thivyanstudios.hark.ui.theme.GlassActionButton
import com.thivyanstudios.hark.ui.theme.LocalBackdropBlur
import com.thivyanstudios.hark.ui.theme.glassSurface
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    history: List<TranscriptionEntity>,
    onDeleteAll: () -> Unit,
    onDeleteById: (Long) -> Unit,
    onShare: (String) -> Unit,
    onEdit: (id: Long, text: String) -> Unit,
    hapticFeedbackEnabled: Boolean = false,
    // Told when search opens and closes, so the app can hide its navbar meanwhile
    onSearchingChange: (Boolean) -> Unit = {},
) {
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    // Id of the transcript open in the editor (saveable so rotation keeps it open)
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingItem = history.firstOrNull { it.id == editingId }
    // Search lives in the bottom pill: Search turns it into a field above the keyboard
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val searchWords = remember(query) { searchWords(query) }
    val shown = remember(history, searchWords) {
        if (searchWords.isEmpty()) history else history.filter { matchesAll(it.text, searchWords) }
    }
    val copy = rememberCopyToClipboard()

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.history_delete_all_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.history_delete_all_message),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAll()
                        showDeleteAllDialog = false
                    }
                ) {
                    Text(
                        text = stringResource(R.string.history_delete_all_confirm),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    if (editingItem != null) {
        TranscriptEditorDialog(
            item = editingItem,
            hapticFeedbackEnabled = hapticFeedbackEnabled,
            onSave = { text -> onEdit(editingItem.id, text) },
            onCopy = copy,
            onShare = onShare,
            onDelete = {
                onDeleteById(editingItem.id)
                editingId = null
            },
            onClose = { editingId = null },
        )
    }

    val focusManager = LocalFocusManager.current
    val closeSearch = {
        query = ""
        searching = false
        focusManager.clearFocus()
    }
    // Back ends a search before it leaves the page (the first Back just hides the keyboard)
    BackHandler(enabled = searching, onBack = closeSearch)
    // The navbar makes way for the search field while searching
    LaunchedEffect(searching) { onSearchingChange(searching) }
    DisposableEffect(Unit) { onDispose { onSearchingChange(false) } }

    // The big title shrinks into a small bar as the list scrolls, giving the list the room
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumTopAppBar(
                title = {
                    // Delete all sits at the far end of the title's row, out of the way on
                    // purpose (and it still asks first). Part of the title so it lines up with
                    // it, big or collapsed, instead of floating in the bar's top row.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.history_title),
                            style = lerp(
                                MaterialTheme.typography.headlineMedium,
                                MaterialTheme.typography.titleLarge,
                                scrollBehavior.state.collapsedFraction,
                            ).copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (history.isNotEmpty()) {
                            // Hidden while searching, but its space is kept so the title doesn't jump
                            val showDeleteAll = !searching
                            IconButton(
                                onClick = { showDeleteAllDialog = true },
                                enabled = showDeleteAll,
                                // Lines the icon's right edge up with the cards' (the button's
                                // touch area is wider than the icon)
                                modifier = Modifier
                                    .offset(x = (-8).dp)
                                    .alpha(if (showDeleteAll) 1f else 0f),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = stringResource(R.string.cd_delete_all_history),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
                scrollBehavior = scrollBehavior,
            )
        }
    ) { paddingValues ->
        // The list scrolls behind the floating pill, which blurs it like the navbar
        val hazeState = rememberHazeState()
        // The Search pill sits above the navbar. While searching the navbar is hidden and the
        // search field takes its place (centred where the 72dp navbar was, 16dp up), rising
        // above the keyboard while typing (see liftAboveKeyboard).
        val navigationBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val pillPadding = 104.dp + navigationBarsPadding
        val searchFieldPadding = 16.dp + (72.dp - SEARCH_FIELD_HEIGHT) / 2
        // Room under the list's last card, clear of the pill and navbar. The same while
        // searching, and not tied to the keyboard: changing it re-lays out the whole list.
        val listBottomPadding = pillPadding + 72.dp
        // 0 = the Search pill showing, 1 = the search field. Only read while drawing and
        // placing, so the switch is a fade, not a rebuild of the page each frame.
        val searchShown = animateFloatAsState(
            targetValue = if (searching) 1f else 0f,
            animationSpec = tween(SEARCH_SWITCH_MS),
            label = "SearchShown",
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (history.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier.size(72.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            } else if (shown.isEmpty()) {
                NoSearchResults(query)
            } else {
                // Newest first, under a heading for each day
                val days = remember(shown) { shown.groupBy { localDate(it.timestamp) } }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(hazeState),
                    // Room to scroll the last card clear of the pill (or keyboard) and navbar
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = listBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (searchWords.isNotEmpty()) {
                        item(key = "results") {
                            Text(
                                text = pluralStringResource(R.plurals.history_search_results, shown.size, shown.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    days.forEach { (day, items) ->
                        stickyHeader(key = "day-$day") { DayHeader(day) }
                        items(items, key = { it.id }) { item ->
                            HistoryItem(
                                item = item,
                                searchWords = searchWords,
                                onOpen = { editingId = item.id },
                            )
                        }
                    }
                }
            }

            // A lone glass Search pill in the same spot as Transcribe's. Opening it hides the
            // navbar and puts the search field there instead; closing it brings both back.
            // Both stay built the whole time and just cross-fade: building the search field
            // (and tearing it down) as it opened and closed made each switch stall.
            if (history.isNotEmpty()) {
                GlassActionBar(
                    hazeState = hazeState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = pillPadding)
                        .placedWhile { searchShown.value < 1f }
                        .graphicsLayer {
                            val shown = searchShown.value
                            alpha = 1f - shown
                            scaleX = 1f - 0.08f * shown
                            scaleY = scaleX
                        },
                ) {
                    GlassActionButton(
                        icon = Icons.Rounded.Search,
                        label = stringResource(R.string.history_search),
                        hapticFeedbackEnabled = hapticFeedbackEnabled,
                        onClick = { searching = true },
                    )
                }
            }
            BottomSearchField(
                active = searching,
                isShowing = { searchShown.value > 0f },
                query = query,
                onQueryChange = { query = it },
                onClose = closeSearch,
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .liftAboveKeyboard(restingPadding = searchFieldPadding)
                    .padding(start = 20.dp, end = 20.dp, bottom = searchFieldPadding)
                    .placedWhile { searchShown.value > 0f }
                    .graphicsLayer {
                        val shown = searchShown.value
                        alpha = shown
                        scaleX = 0.92f + 0.08f * shown
                        scaleY = scaleX
                    },
            )
        }
    }
}

private fun localDate(timestamp: Long): LocalDate =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()

/** "Today", "Yesterday", a weekday for the last week, then the date. Stays put while scrolling. */
@Composable
private fun DayHeader(day: LocalDate) {
    val today = LocalDate.now()
    val locale = currentLocale()
    val label = when {
        day == today -> stringResource(R.string.history_today)
        day == today.minusDays(1) -> stringResource(R.string.history_yesterday)
        day.isAfter(today.minusDays(7)) -> day.format(DateTimeFormatter.ofPattern("EEEE", locale))
        day.year == today.year -> day.format(DateTimeFormatter.ofPattern("EEE d MMMM", locale))
        else -> day.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))
    }
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
fun HistoryItem(
    item: TranscriptionEntity,
    onOpen: () -> Unit,
    searchWords: List<String> = emptyList(),
) {
    // Solid card, matching the blocks in Settings
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape)
            .clickable(onClickLabel = stringResource(R.string.history_edit_transcript), onClick = onOpen)
            .padding(16.dp)
    ) {
        // The day is in the heading above, so the card only needs the time
        TimeChip(item.timestamp)

        Spacer(modifier = Modifier.height(10.dp))

        val highlight = MaterialTheme.colorScheme.primary
        val preview = remember(item.text, searchWords, highlight) {
            highlightMatches(previewText(item.text, searchWords), searchWords, highlight)
        }
        Text(
            text = preview,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 24.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * The glass search field that replaces the bottom pill, within thumb reach. Filters as you
 * type. ← ends the search; ✕ clears the words but keeps searching.
 */
@Composable
private fun BottomSearchField(
    active: Boolean,
    isShowing: () -> Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    // Opening search brings up the keyboard, once the field is on screen to take it. Coming
    // back to a search in progress doesn't.
    LaunchedEffect(active) {
        if (active && query.isEmpty()) {
            snapshotFlow(isShowing).first { it }
            withFrameNanos { }
            focusRequester.requestFocus()
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(28.dp), hazeState)
            .height(SEARCH_FIELD_HEIGHT)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.history_search_close))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.history_search_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                // Switched off while search is closed, so the hidden field can't take focus
                enabled = active,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = {
                onQueryChange("")
                focusRequester.requestFocus()
            }) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.history_search_clear))
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

private val SEARCH_FIELD_HEIGHT: Dp = 56.dp

/** How long the Search pill and search field take to swap. */
private const val SEARCH_SWITCH_MS = 250

/**
 * Leaves the element out (not drawn, can't be tapped) unless [placed] says otherwise,
 * while keeping it built so showing it again costs nothing. Read while placing, so a change
 * doesn't rebuild anything.
 */
internal fun Modifier.placedWhile(placed: () -> Boolean): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {
        if (placed()) placeable.place(0, 0)
    }
}

/**
 * Moves the search field up so it sits 12dp above the keyboard, following it as it slides.
 * The keyboard's height is read only while placing the field, so each frame of the slide
 * just moves the field; nothing on the page is rebuilt or measured again. [restingPadding]
 * is how far up the field already sits. The page sits above Android's navbar, so that's
 * taken off the keyboard's height.
 */
@Composable
private fun Modifier.liftAboveKeyboard(restingPadding: Dp): Modifier {
    val keyboard = WindowInsets.ime
    val systemNavBar = WindowInsets.navigationBars
    return offset {
        val keyboardAbovePage = (keyboard.getBottom(this) - systemNavBar.getBottom(this)).coerceAtLeast(0)
        val lift = keyboardAbovePage + 12.dp.roundToPx() - restingPadding.roundToPx()
        IntOffset(0, -lift.coerceAtLeast(0))
    }
}

@Composable
private fun NoSearchResults(query: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 64.dp, start = 32.dp, end = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Rounded.SearchOff,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.history_search_no_results, query.trim()),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
    }
}

// --- Search matching ---

/** The words typed into search, lower-cased. Every one has to appear in a transcript. */
internal fun searchWords(query: String): List<String> =
    query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()

internal fun matchesAll(text: String, words: List<String>): Boolean {
    val lower = text.lowercase()
    return words.all { lower.contains(it) }
}

/**
 * The card shows the first few lines. When the first match is further in, start the preview
 * just before it (at a word boundary) so the match is visible.
 */
internal fun previewText(text: String, words: List<String>): String {
    if (words.isEmpty()) return text
    val lower = text.lowercase()
    val first = words.mapNotNull { w -> lower.indexOf(w).takeIf { it >= 0 } }.minOrNull() ?: return text
    if (first < PREVIEW_LEAD_CHARS * 3) return text
    val start = text.lastIndexOf(' ', first - PREVIEW_LEAD_CHARS).let { if (it < 0) 0 else it + 1 }
    return "…" + text.substring(start)
}

/** Bold, tinted matches, so it's clear why each transcript is in the results. */
private fun highlightMatches(text: String, words: List<String>, color: Color): AnnotatedString {
    if (words.isEmpty()) return AnnotatedString(text)
    val lower = text.lowercase()
    val ranges = words.flatMap { w ->
        generateSequence(lower.indexOf(w).takeIf { it >= 0 }) { i -> lower.indexOf(w, i + w.length).takeIf { it >= 0 } }
            .map { it until it + w.length }
            .toList()
    }.sortedBy { it.first }
    return buildAnnotatedString {
        var pos = 0
        for (r in ranges) {
            if (r.last < pos) continue // inside a match already highlighted
            val from = maxOf(r.first, pos)
            append(text.substring(pos, from))
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold, background = color.copy(alpha = 0.15f))) {
                append(text.substring(from, r.last + 1))
            }
            pos = r.last + 1
        }
        append(text.substring(pos))
    }
}

private const val PREVIEW_LEAD_CHARS = 40

@Composable
private fun DateChip(timestamp: Long) = Chip(rememberFormatted(timestamp, "MMM dd, yyyy • HH:mm"))

@Composable
private fun TimeChip(timestamp: Long) = Chip(rememberFormatted(timestamp, "HH:mm"))

@Composable
private fun rememberFormatted(timestamp: Long, pattern: String): String {
    val locale = currentLocale()
    return remember(timestamp, pattern, locale) {
        LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern(pattern, locale))
    }
}

/** The phone's language, read so that dates update if it's changed while HARK is open. */
@Composable
private fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
private fun Chip(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    )
}

/**
 * Full-screen glass editor for one transcript. The app behind it is blurred (Android 12+)
 * and dimmed. Edits are saved when you tap Done or close the editor; a blank edit is ignored
 * so a transcript can't be wiped by accident.
 */
@Composable
private fun TranscriptEditorDialog(
    item: TranscriptionEntity,
    onSave: (String) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    hapticFeedbackEnabled: Boolean,
) {
    var text by rememberSaveable(item.id) { mutableStateOf(item.text) }
    val changed = text != item.text
    val closeAndSave = {
        if (changed && text.isNotBlank()) onSave(text)
        onClose()
    }

    Dialog(
        onDismissRequest = closeAndSave,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BlurAppBehind()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .fillMaxSize()
                    // Translucent over the blurred app; nearly solid where blur isn't available
                    .glassSurface(
                        RoundedCornerShape(28.dp),
                        elevation = 24.dp,
                        paneAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.8f else 0.96f,
                    )
                    .padding(20.dp)
            ) {
                // Header: what's being edited, and Done
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.history_edit_transcript),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        DateChip(item.timestamp)
                    }
                    FilledTonalButton(onClick = closeAndSave, enabled = text.isNotBlank()) {
                        Text(stringResource(if (changed) R.string.action_save else R.string.action_done), fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(16.dp))

                // The editor, with the same floating glass pill as Transcribe over its bottom
                // edge. The text area is the pill's blur source.
                val editorHaze = rememberHazeState()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 28.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxSize()
                            .hazeSource(editorHaze)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
                            // Bottom room so the last lines can sit clear of the pill
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
                    )

                    GlassActionBar(
                        hazeState = editorHaze,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp),
                    ) {
                        GlassActionButton(
                            icon = Icons.Rounded.ContentCopy, label = stringResource(R.string.action_copy),
                            onClick = { onCopy(text) }, hapticFeedbackEnabled = hapticFeedbackEnabled,
                        )
                        GlassActionButton(
                            icon = Icons.Rounded.Share, label = stringResource(R.string.action_share),
                            tint = MaterialTheme.colorScheme.tertiary,
                            onClick = { onShare(text) }, hapticFeedbackEnabled = hapticFeedbackEnabled,
                        )
                        if (changed) {
                            GlassActionButton(
                                icon = Icons.AutoMirrored.Rounded.Undo, label = stringResource(R.string.action_undo_edits),
                                tint = MaterialTheme.colorScheme.secondary,
                                onClick = { text = item.text }, hapticFeedbackEnabled = hapticFeedbackEnabled,
                            )
                        }
                        GlassActionButton(
                            icon = Icons.Rounded.Delete, label = stringResource(R.string.delete),
                            tint = MaterialTheme.colorScheme.error,
                            onClick = onDelete, hapticFeedbackEnabled = hapticFeedbackEnabled,
                        )
                    }
                }
            }
        }
    }
}

/** Blurs (Android 12+) and dims the app behind the dialog while it's open. */
@Composable
private fun BlurAppBehind() {
    val setBackdropBlur = LocalBackdropBlur.current
    DisposableEffect(Unit) {
        setBackdropBlur(true)
        onDispose { setBackdropBlur(false) }
    }
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0.35f)
    }
}

/** Copies text, with a short confirmation on Android versions that don't show their own. */
@Composable
private fun rememberCopyToClipboard(): (String) -> Unit {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    // Read through Compose, so it updates if the language changes while the app is open
    val copiedMessage = stringResource(R.string.copied_to_clipboard)
    return remember(clipboard, context, copiedMessage) {
        { text: String ->
            clipboard.setText(AnnotatedString(text))
            // Android 13+ shows its own clipboard confirmation
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
