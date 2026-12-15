package com.thivyanstudios.hark.util

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.result.ActivityResultLauncher
import androidx.core.content.ContextCompat
import androidx.core.content.edit

/**
 * Asks for permissions only when they're needed: when the mic is tapped to start streaming,
 * never at launch. Asking for everything up front, and again on every launch until it was all
 * granted, made a first impression of a pile of system prompts before HARK had done anything.
 */
class PermissionManager(
    private val activity: Activity,
    private val requestPermissionLauncher: ActivityResultLauncher<Array<String>>,
) {
    private val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // When the request in progress was made. Once a permission has been declined twice,
    // Android shows no prompt and answers "denied" within a fraction of a second (about 130 ms
    // measured), far quicker than anyone could read and answer a prompt.
    private var requestedAt = 0L

    /** Everything streaming can't work without. */
    fun hasStreamingPermissions(): Boolean = STREAMING_PERMISSIONS.all(::isGranted)

    /**
     * Asks for the streaming permissions, plus notifications (the ongoing notification with
     * its Stop button) while we're asking anyway. Notifications are optional: streaming works
     * without them.
     */
    fun requestStreamingPermissions() {
        val missing = (STREAMING_PERMISSIONS + OPTIONAL_PERMISSIONS).filterNot(::isGranted)
        if (missing.isEmpty()) return
        requestedAt = SystemClock.elapsedRealtime()
        requestPermissionLauncher.launch(missing.toTypedArray())
    }

    /**
     * Call when the result arrives. True if Android didn't show its prompt at all, so the
     * permissions can only be allowed from HARK's page in Settings now: the answer came back
     * too fast for anyone to have seen a prompt, and Android says it won't explain again.
     * (Neither alone is enough: "won't explain" is also the state of a permission that has
     * never been asked, for example after Android resets the permissions of an unused app.)
     */
    fun wasPromptBlocked(): Boolean {
        val answeredInstantly = SystemClock.elapsedRealtime() - requestedAt < INSTANT_ANSWER_MS
        return answeredInstantly && STREAMING_PERMISSIONS.any {
            !isGranted(it) && !activity.shouldShowRequestPermissionRationale(it)
        }
    }

    /** True the first time it's called, so a one-off prompt (battery) is only ever shown once. */
    fun firstTimeFor(key: String): Boolean {
        if (prefs.getBoolean(key, false)) return false
        prefs.edit { putBoolean(key, true) }
        return true
    }

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val KEY_ASKED_FOR_BATTERY = "asked_for_battery_optimization"
        private const val PREFS_NAME = "permission_prompts"
        private const val INSTANT_ANSWER_MS = 600L

        private val STREAMING_PERMISSIONS = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            // Needed to find and stream to the hearing aids on Android 12+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
        }

        private val OPTIONAL_PERMISSIONS = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
