package dev.abdullah.openlock

import android.content.Context
import android.view.accessibility.AccessibilityEvent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Privacy-preserving local trace for XOS/XHide investigations.
 * Records event type, package/class and protection state only. Never records
 * accessibility node text, PINs, patterns, passwords or screen contents.
 */
object XHideDiagnostics {
    private const val FILE_NAME = "xhide-diagnostics.log"
    private const val MAX_LINES = 1200
    private val lock = Any()
    private var lastKey: String? = null
    private var lastAt = 0L

    fun recordEvent(
        context: Context,
        eventType: Int,
        eventPackage: String?,
        eventClass: String?,
        strictMode: Boolean,
        dnsGuard: Boolean,
        uninstallProtection: Boolean,
        deviceAdmin: Boolean,
    ) {
        val type = when (eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "WINDOW"
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> "CONTENT"
            AccessibilityEvent.TYPE_VIEW_CLICKED -> "CLICK"
            else -> "EVENT_$eventType"
        }
        val key = "$type|$eventPackage|$eventClass|$strictMode|$dnsGuard|$uninstallProtection|$deviceAdmin"
        val now = android.os.SystemClock.elapsedRealtime()
        synchronized(lock) {
            if (key == lastKey && now - lastAt < 200L) return
            lastKey = key
            lastAt = now
        }
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "$timestamp | $type | eventPkg=${safe(eventPackage)} | " +
            "class=${safe(eventClass)} | strict=$strictMode | dns=$dnsGuard | " +
            "uninstall=$uninstallProtection | admin=$deviceAdmin\n"
        synchronized(lock) {
            val file = File(context.filesDir, FILE_NAME)
            runCatching {
                file.appendText(line)
                if (file.length() > 128 * 1024) {
                    val lines = file.readLines()
                    file.writeText(lines.takeLast(MAX_LINES).joinToString("\n", postfix = "\n"))
                }
            }
        }
    }

    fun recordBarrier(
        context: Context,
        reason: String,
        displayedPackage: String,
        strictMode: Boolean,
        dnsGuard: Boolean,
        uninstallProtection: Boolean,
        deviceAdmin: Boolean,
    ) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "$timestamp | BARRIER | reason=${safe(reason)} | target=${safe(displayedPackage)} | " +
            "strict=$strictMode | dns=$dnsGuard | uninstall=$uninstallProtection | admin=$deviceAdmin\\n"
        synchronized(lock) {
            val file = File(context.filesDir, FILE_NAME)
            runCatching {
                file.appendText(line)
                if (file.length() > 128 * 1024) {
                    val lines = file.readLines()
                    file.writeText(lines.takeLast(MAX_LINES).joinToString("\\n", postfix = "\\n"))
                }
            }
        }
    }

    fun read(context: Context): String = synchronized(lock) {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) "Belum ada peristiwa Accessibility yang tercatat." else file.readText()
    }

    fun clear(context: Context) = synchronized(lock) {
        File(context.filesDir, FILE_NAME).delete()
        Unit
    }

    private fun safe(value: String?): String =
        value.orEmpty().replace(Regex("[\\r\\n|]"), "_").take(180).ifBlank { "-" }
}
