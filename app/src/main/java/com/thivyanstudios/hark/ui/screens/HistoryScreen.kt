package com.thivyanstudios.hark.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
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
) {
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    // Id of the transcript open in the editor (saveable so rotation keeps it open)
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingItem = history.firstOrNull { it.id == editingId }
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

    Scaffold(
        topBar = {
            MediumTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        // The list scrolls behind the floating Delete all pill, which blurs it like the navbar
        val hazeState = rememberHazeState()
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
            } else {
                Column(Modifier.fillMaxSize()) {
                    HistorySearchField(
                        query = query,
                        onQueryChange = { query = it },
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp),
                    )
                    if (shown.isEmpty()) {
                        NoSearchResults(query)
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .hazeSource(hazeState),
                            // Room to scroll the last card clear of the pill and navbar
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(shown, key = { it.id }) { item ->
                                HistoryItem(
                                    item = item,
                                    searchWords = searchWords,
                                    onOpen = { editingId = item.id },
                                )
                            }
                        }
                    }
                }
            }

            // Floating glass Delete all, in the same spot as Transcribe's action pill
            val navigationBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            AnimatedVisibility(
                // Hidden while searching, so it can't look like it only deletes the results
                visible = history.isNotEmpty() && searchWords.isEmpty(),
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 104.dp + navigationBarsPadding)
            ) {
                GlassActionBar(hazeState = hazeState) {
                    GlassActionButton(
                        icon = Icons.Rounded.DeleteSweep,
                        label = stringResource(R.string.cd_delete_all_history),
                        tint = MaterialTheme.colorScheme.error,
                        hapticFeedbackEnabled = hapticFeedbackEnabled,
                        onClick = { showDeleteAllDialog = true },
                    )
                }
            }
        }
    }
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
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DateChip(item.timestamp)
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Rounded.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        val highlight = MaterialTheme.colorScheme.primary
        val preview = remember(item.text, searchWords, highlight) {
            highlightMatches(previewText(item.text, searchWords), searchWords, highlight)
        }
        Text(
            text = preview,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 24.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** The search box above the list. Filters as you type. */
@Composable
private fun HistorySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.history_search_hint)) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.history_search_clear))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
    )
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
private fun DateChip(timestamp: Long) {
    val date = remember(timestamp) {
        val dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault())
        dateTime.format(DateTimeFormatter.ofPattern("MMM dd, yyyy • HH:mm", Locale.getDefault()))
    }
    Text(
        text = date,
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
