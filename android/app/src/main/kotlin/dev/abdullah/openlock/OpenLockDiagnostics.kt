package dev.abdullah.openlock

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local, bounded diagnostics for Accessibility/XOS navigation.
 * Never stores node text, content descriptions, PINs, patterns, or credentials.
 */
object OpenLockDiagnostics {
    private const val PREFS = "openlock_diagnostics"
    private const val KEY_EVENTS = "events"
    private const val MAX_EVENTS = 300

    @Synchronized
    fun record(
        context: Context,
        eventType: Int,
        eventPackage: String?,
        eventClass: String?,
        rootPackage: String?,
        strictActive: Boolean,
        dnsGuardActive: Boolean,
        preventUninstall: Boolean,
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val events = runCatching { JSONArray(prefs.getString(KEY_EVENTS, "[]")) }
            .getOrElse { JSONArray() }
        val now = System.currentTimeMillis()
        val signature = "${eventType}|${eventPackage.orEmpty()}|${eventClass.orEmpty()}|${rootPackage.orEmpty()}"
        val previous = events.optJSONObject(events.length() - 1)
        if (previous != null) {
            val previousSignature = "${previous.optInt("type")}|${previous.optString("package")}|${previous.optString("class")}|${previous.optString("rootPackage")}"
            if (previousSignature == signature && now - previous.optLong("time") < 750L) return
        }
        val entry = JSONObject().apply {
            put("time", now)
            put("type", eventType)
            put("package", eventPackage ?: "")
            put("class", eventClass ?: "")
            put("rootPackage", rootPackage ?: "")
            put("strict", strictActive)
            put("dnsGuard", dnsGuardActive)
            put("preventUninstall", preventUninstall)
        }
        events.put(entry)
        val trimmed = JSONArray()
        val start = (events.length() - MAX_EVENTS).coerceAtLeast(0)
        for (i in start until events.length()) trimmed.put(events.getJSONObject(i))
        prefs.edit().putString(KEY_EVENTS, trimmed.toString()).apply()
    }

    fun report(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val events = runCatching { JSONArray(prefs.getString(KEY_EVENTS, "[]")) }
            .getOrElse { JSONArray() }
        val accessibilityEnabled = isAccessibilityEnabled(context)
        val adminActive = runCatching {
            val manager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            manager.isAdminActive(android.content.ComponentName(context, OpenLockDeviceAdminReceiver::class.java))
        }.getOrDefault(false)
        val output = StringBuilder()
        output.appendLine("OPENLOCK XOS DIAGNOSTICS")
        output.appendLine("Generated: ${System.currentTimeMillis()}")
        output.appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        output.appendLine("Accessibility enabled: $accessibilityEnabled")
        output.appendLine("Device Admin active: $adminActive")
        output.appendLine("Recorded events: ${events.length()}")
        output.appendLine("NOTE: UI text and credentials are never recorded.")
        output.appendLine()
        for (i in 0 until events.length()) {
            output.appendLine(events.optJSONObject(i)?.toString() ?: "{}")
        }
        return output.toString()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_EVENTS).apply()
    }

    private fun isAccessibilityEnabled(context: Context): Boolean {
        val expected = android.content.ComponentName(
            context, OpenLockGuardAccessibilityService::class.java
        )
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any {
            android.content.ComponentName.unflattenFromString(it) == expected
        }
    }
}
