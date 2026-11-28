package com.thivyanstudios.hark.util

import android.content.Context
import android.util.Log
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.os.Build
import android.provider.Settings

/**
 * Logs to logcat and to a session log file people can share from Settings.
 *
 * File writes happen on one background thread that keeps the file open, so logging never
 * touches the disk on the caller's thread (often the main thread). Lines keep their order and
 * their timestamp from when they were logged.
 */
object HarkLog {
    private const val TAG = "HarkLog"
    private const val LOG_FILE_NAME = "hark_session_log.txt"
    private const val FLUSH_TIMEOUT_MS = 1_000L

    @Volatile private var logFile: File? = null
    // Only touched on the writer thread
    private var writer: BufferedWriter? = null
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())

    private val fileThread = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HarkLog").apply { isDaemon = true }
    }

    fun init(context: Context) {
        val file = File(context.filesDir, LOG_FILE_NAME)
        logFile = file
        // Each launch starts a fresh log
        fileThread.execute {
            try {
                writer?.close()
                writer = BufferedWriter(FileWriter(file, false))
            } catch (e: Exception) {
                Log.e(TAG, "Couldn't open the log file", e)
            }
        }
        i(TAG, "Logger initialized. New session started.")
        logSystemInfo(context)
    }

    private fun logSystemInfo(context: Context) {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter
        val bluetoothStatus = when {
            bluetoothAdapter == null -> "Not Supported"
            bluetoothAdapter.isEnabled -> "Enabled"
            else -> "Disabled"
        }

        val info = """
            --- System Info ---
            Device: ${Build.MANUFACTURER} ${Build.MODEL}
            Android Version: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
            Bluetooth Status: $bluetoothStatus
            Airplane Mode: ${if (isAirplaneModeOn(context)) "On" else "Off"}
            -------------------
        """.trimIndent()
        i(TAG, info)
    }

    private fun isAirplaneModeOn(context: Context): Boolean {
        return Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
    }

    fun d(tag: String, message: String) {
        Log.d(tag, message)
        writeToLogFile("DEBUG", tag, message)
    }

    fun i(tag: String, message: String) {
        Log.i(tag, message)
        writeToLogFile("INFO", tag, message)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(tag, message, throwable)
        val fullMessage = if (throwable != null) {
            "$message\n${Log.getStackTraceString(throwable)}"
        } else {
            message
        }
        writeToLogFile("ERROR", tag, fullMessage)
    }

    fun w(tag: String, message: String) {
        Log.w(tag, message)
        writeToLogFile("WARN", tag, message)
    }

    private fun writeToLogFile(level: String, tag: String, message: String) {
        if (logFile == null) return
        val timestamp = synchronized(dateFormat) { dateFormat.format(Date()) }
        val logEntry = "[$timestamp] $level/$tag: $message\n"
        fileThread.execute {
            try {
                writer?.apply {
                    write(logEntry)
                    // Flushed per line so the file is complete if the app is killed
                    flush()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write to log file", e)
            }
        }
    }

    /** The log file, once every line logged so far has been written to it. */
    fun getLogFile(): File? {
        val file = logFile ?: return null
        try {
            fileThread.submit { writer?.flush() }.get(FLUSH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            Log.w(TAG, "Log file may be missing its last lines", e)
        }
        return if (file.exists()) file else null
    }
}
