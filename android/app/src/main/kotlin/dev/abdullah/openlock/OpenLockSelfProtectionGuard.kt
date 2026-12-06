package dev.abdullah.openlock

/**
 * Protects OpenLock against XOS self-hide flows without blocking XHide,
 * Phone Master, or launcher menus globally. A match always requires the
 * OpenLock identity in the same visible window.
 */
object OpenLockSelfProtectionGuard {
    private val selectionMarkers = listOf(
        "xhide",
        "tidak ada yang dipilih",
        "dipilih",
        "selected",
        "pilih aplikasi",
        "select apps",
        "sembunyikan aplikasi",
        "hide apps",
        "privasi",
    )

    private val hideActions = listOf(
        "sembunyikan aplikasi ini",
        "sembunyikan aplikasi",
        "hide this app",
        "hide app",
    )

    private val appInfoActions = listOf(
        "info aplikasi",
        "info app",
        "app info",
        "application info",
    )

    /**
     * Detects the XOS XHide / app-picker confirmation window only after
     * OpenLock's own row has actually become selected. Merely opening XHide
     * or browsing its list remains allowed.
     */
    fun isXHideSelectionForOwnApp(
        nodes: List<ScreenNode>,
        ownLabel: String,
        ownPackage: String,
        ownRowSelected: Boolean = false,
    ): Boolean {
        val texts = nodes.mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
        val normalized = texts.map(::normalize)
        val ownSelected = nodes.any { node ->
            val text = node.text?.trim() ?: return@any false
            isOwnIdentity(text, ownLabel, ownPackage) &&
                (node.isChecked || node.isSelected || node.insideSelectedContainer)
        }
        if (!ownSelected && !ownRowSelected) return false

        val hasSelectionContext = normalized.any { text ->
            selectionMarkers.any { marker -> text.contains(marker) }
        }
        val hasConfirmAction = normalized.any { it == "oke" || it == "ok" || it == "done" }
        return hasSelectionContext && hasConfirmAction
    }

    /**
     * Identifies the XOS launcher long-press popup for OpenLock while the
     * "Hide this app" action is visible. This only arms a short-lived
     * transition detector; it does not block the popup itself.
     */
    fun isLauncherHideMenuForOwnApp(
        nodes: List<ScreenNode>,
        ownLabel: String,
        ownPackage: String,
    ): Boolean {
        val hasOwnIdentity = nodes.any { node ->
            val text = node.text?.trim() ?: return@any false
            isOwnIdentity(text, ownLabel, ownPackage)
        }
        if (!hasOwnIdentity) return false
        return nodes.any { node ->
            val text = normalize(node.text ?: return@any false)
            hideActions.any { text.contains(it) }
        }
    }

    /**
     * Detects the XOS XHide hand-off page opened specifically for OpenLock.
     *
     * On some XOS launchers, tapping "Hide this app" does not expose a
     * TYPE_VIEW_CLICKED event to Accessibility. Instead it opens an
     * intermediate XHide page whose heading names the app being hidden.
     * Block that narrowly-scoped hand-off page before the user can continue;
     * merely opening XHide or browsing its general app list remains allowed.
     */
    fun isXHideHandoffForOwnApp(
        nodes: List<ScreenNode>,
        ownLabel: String,
        ownPackage: String,
    ): Boolean {
        val texts = nodes.mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
        val hasOwnIdentity = texts.any { isOwnIdentity(it, ownLabel, ownPackage) }
        if (!hasOwnIdentity) return false

        val normalized = texts.map(::normalize)
        val hasXHideContext = normalized.any { text ->
            text.contains("xhide") || text.contains("x hide")
        }
        val hasHideIntent = normalized.any { text ->
            text.contains("sembunyikan") || text.contains("hide")
        }
        return hasXHideContext && hasHideIntent
    }

    /**
     * Detects a launcher context-menu action against OpenLock's icon.
     * The caller passes the clicked menu item's text, and the active window
     * must also contain OpenLock's own label/package.
     */
    fun isLauncherProtectionActionForOwnApp(
        nodes: List<ScreenNode>,
        clickedAction: String?,
        ownLabel: String,
        ownPackage: String,
    ): Boolean {
        val action = normalize(clickedAction ?: return false)
        val isProtectedAction = (hideActions + appInfoActions).any { action.contains(it) }
        if (!isProtectedAction) return false

        return nodes.any { node ->
            val text = node.text?.trim() ?: return@any false
            isOwnIdentity(text, ownLabel, ownPackage)
        }
    }

    private fun isOwnIdentity(text: String, label: String, pkg: String): Boolean =
        text == pkg || text.equals(label, ignoreCase = true)

    private fun normalize(value: String): String =
        value.lowercase().replace(Regex("\\s+"), " ").trim()
}
