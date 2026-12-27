package com.hafif.launcher.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import com.hafif.launcher.R
import java.io.File
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashRecorder {
    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_CHARS = 12_000
    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
                val report = buildString {
                    appendLine("Time: $ts")
                    appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                    appendLine("Thread: ${thread.name}")
                    appendLine()
                    append(sw.toString())
                }.take(MAX_CHARS)
                File(appContext.filesDir, FILE_NAME).writeText(report, Charsets.UTF_8)
            } catch (_: IOException) {
                // Kayıt hatası asıl çökmeyi gizlemesin.
            } catch (_: SecurityException) {
                // Kayıt hatası asıl çökmeyi gizlemesin.
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun read(context: Context): String? = try {
        val f = File(context.filesDir, FILE_NAME)
        if (f.exists() && f.length() > 0L) f.readText(Charsets.UTF_8) else null
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    fun clear(context: Context) {
        try {
            val f = File(context.filesDir, FILE_NAME)
            if (f.exists()) f.delete()
        } catch (_: IOException) {
            // Sessizce geç.
        } catch (_: SecurityException) {
            // Sessizce geç.
        }
    }

    fun copyToClipboard(context: Context, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        val label = context.getString(R.string.crash_log_clipboard_label)
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
