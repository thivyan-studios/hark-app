package com.thivyanstudios.hark.ui.screens

import com.mikepenz.aboutlibraries.ui.compose.variant.LibraryActionKind
import com.mikepenz.aboutlibraries.entity.Library
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.produceLibraries
import com.thivyanstudios.hark.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Settings → Open Source Licences: every library HARK ships, with its licence. Tapping one shows
 * the full licence text. The list is generated at build time by the AboutLibraries Gradle plugin
 * (see app/build.gradle.kts and app/config/libraries/).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicencesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var shownLicenceFor by remember { mutableStateOf<Library?>(null) }
    val libraries by produceLibraries {
        withContext(Dispatchers.IO) {
            context.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        shownLicenceFor?.let { library ->
            LicenceTextDialog(library = library, onDismiss = { shownLicenceFor = null })
        }
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.safeDrawingPadding()) {
                TopAppBar(
                    title = {
                        Text(
                            stringResource(R.string.licences_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.licences_close))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                Text(
                    text = stringResource(R.string.licences_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                LibrariesContainer(
                    libraries = libraries,
                    modifier = Modifier.fillMaxSize(),
                    // "View license" shows the licence text bundled in the app (works offline),
                    // instead of opening a website. Source and Website still open the browser.
                    onActionClick = { library, kind ->
                        if (kind == LibraryActionKind.License) {
                            shownLicenceFor = library
                            true
                        } else {
                            false
                        }
                    },
                )
            }
        }
    }
}

/** The full text of a library's licence(s), scrollable, from the copy bundled in the app. */
@Composable
private fun LicenceTextDialog(library: Library, onDismiss: () -> Unit) {
    val text = library.licenses.joinToString(separator = "\n\n") { licence ->
        licence.licenseContent?.takeIf { it.isNotBlank() } ?: licence.url.orEmpty()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(library.name, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.licences_close)) }
        },
    )
}

