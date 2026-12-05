package dev.abdullah.openlock

/** One node of the active window's accessibility tree: its resource id (e.g.
 *  `com.android.settings:id/entity_header_title`) and its visible text or
 *  content description. */
data class ScreenNode(
    val viewId: String?,
    val text: String?,
    val isChecked: Boolean = false,
    val isSelected: Boolean = false,
    val insideSelectedContainer: Boolean = false,
    val className: String? = null,
)

/**
 * Detects OS screens that can remove or deactivate OpenLock. Package-installer
 * windows must explicitly show uninstall intent; merely naming OpenLock is
 * insufficient because Android also names the app in a normal update prompt.
 */
object UninstallGuard {

    const val SETTINGS_PACKAGE = "com.android.settings"

    private val HEADER_ID_SUFFIXES = listOf(
        ":id/entity_header_title",
        ":id/admin_name",
    )

    private const val DEVICE_ADMIN_ADD_CLASS = "deviceadminadd"

    /** Visible phrases that indicate an actual uninstall/removal confirmation. */
    private val UNINSTALL_INTENT_PHRASES = listOf(
        "uninstall",
        "uninstal",
        "remove app",
        "remove this app",
        "delete app",
        "delete this app",
        "hapus aplikasi",
        "menghapus aplikasi",
        "copot pemasangan",
        "copot aplikasi",
        "pencopotan",
    )

    /** Packages whose windows can host a screen that removes OpenLock. */
    fun isCandidatePackage(pkg: String): Boolean =
        pkg == SETTINGS_PACKAGE || isPackageInstaller(pkg)

    fun isPackageInstaller(pkg: String): Boolean =
        pkg == "com.android.packageinstaller" ||
            pkg == "com.google.android.packageinstaller" ||
            pkg.endsWith(".packageinstaller")

    fun isAboutOwnApp(
        windowPackage: String,
        windowClass: String?,
        nodes: List<ScreenNode>,
        ownLabel: String,
        ownPackage: String,
    ): Boolean {
        if (isPackageInstaller(windowPackage)) {
            val namesOpenLock = nodes.any { mentions(it.text, ownLabel, ownPackage) }
            val confirmsUninstall = nodes.any { node ->
                val text = node.text?.lowercase()?.trim().orEmpty()
                UNINSTALL_INTENT_PHRASES.any { phrase -> text.contains(phrase) }
            }
            // Update/install prompts also mention the app. Only an explicit
            // uninstall/removal phrase may activate this anti-uninstall guard.
            return namesOpenLock && confirmsUninstall
        }
        if (windowPackage != SETTINGS_PACKAGE) return false

        val headerNamesUs = nodes.any { node ->
            val id = node.viewId ?: return@any false
            HEADER_ID_SUFFIXES.any { id.endsWith(it) } &&
                node.text != null &&
                (sameText(node.text, ownLabel) || node.text.trim() == ownPackage)
        }
        if (headerNamesUs) return true

        val isDeviceAdminAdd =
            windowClass?.lowercase()?.contains(DEVICE_ADMIN_ADD_CLASS) == true
        return isDeviceAdminAdd && nodes.any { mentions(it.text, ownLabel, ownPackage) }
    }

    private fun sameText(text: String, label: String): Boolean =
        text.trim().equals(label.trim(), ignoreCase = true)

    /** [text] names the app: its package name, or its label as a whole word. */
    private fun mentions(text: String?, label: String, pkg: String): Boolean {
        if (text.isNullOrEmpty()) return false
        if (text.contains(pkg)) return true
        val needle = label.trim()
        if (needle.isEmpty()) return false
        var from = 0
        while (true) {
            val i = text.indexOf(needle, from, ignoreCase = true)
            if (i < 0) return false
            val end = i + needle.length
            val before = if (i == 0) null else text[i - 1]
            val after = if (end >= text.length) null else text[end]
            if ((before == null || !before.isLetterOrDigit()) &&
                (after == null || !after.isLetterOrDigit())
            ) {
                return true
            }
            from = i + 1
        }
    }
}
