package dev.abdullah.openlock

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Temporary, local-only diagnostics for the XOS launcher self-protection flow.
 * Stores only event metadata and nodes containing OpenLock / XHide / action
 * keywords; it never records arbitrary screen text.
 */
object SelfProtectionDiagnostics {
    private const val PREFS = "openlock_self_protection_diagnostics"
    private const val KEY = "events"
    private const val MAX_EVENTS = 160

    @Synchronized
    fun record(
        context: Context,
        eventType: Int,
        eventPackage: String?,
        eventClass: String?,
        rootPackage: String?,
        rootClass: String?,
        nodes: List<ScreenNode>,
        clickedSource: AccessibilityNodeInfo?,
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val events = runCatching {
            JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        }.getOrDefault(JSONArray())
        val selected = nodes.mapNotNull { node ->
            val value = node.text?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val relevant = value.contains("openlock", true) ||
                value.contains("xhide", true) ||
                value.contains("sembunyikan", true) ||
                value.contains("hide", true) ||
                value.contains("info aplikasi", true) ||
                value.contains("app info", true)
            if (!relevant) return@mapNotNull null
            JSONObject().apply {
                put("text", value.take(100))
                put("viewId", node.viewId ?: "")
                put("class", node.className ?: "")
                put("checked", node.isChecked)
                put("selected", node.isSelected)
                put("insideSelectedContainer", node.insideSelectedContainer)
            }
        }.take(24)
        val rect = Rect()
        val source = clickedSource?.let {
            it.getBoundsInScreen(rect)
            JSONObject().apply {
                put("text", it.text?.toString()?.take(100) ?: "")
                put("description", it.contentDescription?.toString()?.take(100) ?: "")
                put("class", it.className?.toString() ?: "")
                put("viewId", it.viewIdResourceName ?: "")
                put("bounds", "${rect.left},${rect.top},${rect.right},${rect.bottom}")
                put("clickable", it.isClickable)
                put("enabled", it.isEnabled)
            }
        } ?: JSONObject.NULL
        events.put(JSONObject().apply {
            put("time", SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date()))
            put("eventType", eventType)
            put("eventName", when (eventType) {
                1 -> "TYPE_VIEW_CLICKED"
                32 -> "TYPE_WINDOW_STATE_CHANGED"
                2048 -> "TYPE_WINDOW_CONTENT_CHANGED"
                else -> "OTHER"
            })
            put("eventPackage", eventPackage ?: "")
            put("eventClass", eventClass ?: "")
            put("rootPackage", rootPackage ?: "")
            put("rootClass", rootClass ?: "")
            put("clickedSource", source)
            put("relevantNodes", JSONArray(selected))
        })
        val trimmed = JSONArray()
        val start = (events.length() - MAX_EVENTS).coerceAtLeast(0)
        for (i in start until events.length()) trimmed.put(events.get(i))
        prefs.edit().putString(KEY, trimmed.toString()).apply()
    }

    @Synchronized
    fun read(context: Context): String {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"
        return JSONObject().apply {
            put("report", "OpenLock XOS launcher accessibility diagnostics")
            put("generatedAt", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            put("events", JSONArray(raw))
        }.toString(2)
    }

    @Synchronized
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
