package dev.abdullah.openlock

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Independent enforcement path for Strict Mode. Android binds this service
 * through Accessibility even when the OpenLock launcher task is absent from
 * Recents or the foreground monitor service has been stopped.
 *
 * It also recognises Settings / installer screens that refer specifically to
 * OpenLock, and the XOS running-apps panel when it exposes a Stop action for
 * OpenLock. Window contents are inspected in memory only.
 */
class OpenLockGuardAccessibilityService : AccessibilityService() {

    private var windowPackage: String? = null
    private var windowClass: String? = null
    private var lastBarrierKey: String? = null
    private var lastBarrierAt = 0L
    private var lastDnsGuardKey: String? = null
    private var lastDnsGuardBackAt = 0L
    private var lastSelfProtectionKey: String? = null
    private var lastSelfProtectionAt = 0L
    // Correlates the OpenLock long-press menu with the next XHide hand-off.
    // XOS may omit TYPE_VIEW_CLICKED for the Hide row and may show an
    // intermediate authentication window before the final XHide page.
    private var pendingOwnAppXHideUntil = 0L
    private lateinit var store: ConfigStore

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = ConfigStore.get(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val type = event.eventType
        val eventPkg = event.packageName?.toString()
        XHideDiagnostics.recordEvent(
            context = this,
            eventType = type,
            eventPackage = eventPkg,
            eventClass = event.className?.toString(),
            strictMode = store.strictModeActive(),
            dnsGuard = store.dnsGuardActive(),
            uninstallProtection = store.preventUninstall(),
            deviceAdmin = runCatching {
                (getSystemService(android.content.Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager)
                    .isAdminActive(android.content.ComponentName(this, OpenLockDeviceAdminReceiver::class.java))
            }.getOrDefault(false),
        )

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            windowPackage = eventPkg
            windowClass = event.className?.toString()

            // Second enforcement path: do not depend on UsageStats polling or
            // the launcher task remaining alive. Only act on window changes,
            // not content changes, to avoid repeatedly opening the barrier.
            if (eventPkg != null && eventPkg != packageName &&
                store.strictModeActive() &&
                store.strictModePackages().contains(eventPkg)
            ) {
                showStrictBarrier(eventPkg, eventPkg)
                return
            }
        } else if (type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            type != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            return
        }

        // Inspect all visible windows, not only Settings. XOS exposes its
        // "Aplikasi yang Sedang Berjalan" panel from the system UI, and the
        // Stop button can terminate OpenLock before the monitor can recover.
        // Raising the Strict Mode barrier as soon as that panel appears gives
        // the user no opportunity to reach the Stop action in normal use.
        val root = rootInActiveWindow
        val rootPkg = root?.packageName?.toString()
        if (root == null || rootPkg == null) {
            return
        }

        // Hard block the XHide application itself while any OpenLock
        // self-protection mode is active. This is intentionally broader than
        // the old own-row detector: opening XHide for any purpose is denied,
        // so the user cannot reach its app-hiding workflow at all.
        val xhideProtectionActive = store.strictModeActive() || store.dnsGuardActive() ||
            (store.pinHash() != null && store.preventUninstall())
        if (xhideProtectionActive &&
            OpenLockSelfProtectionGuard.isXHidePackage(rootPkg)
        ) {
            showSelfProtectionBarrier("xos-xhide-global-block")
            return
        }

        val nodes = flatten(root)
        val ownLabel = applicationInfo.loadLabel(packageManager).toString()
        val selfProtectionActive = store.strictModeActive() || store.dnsGuardActive() ||
            (store.pinHash() != null && store.preventUninstall())

        val nowElapsed = SystemClock.elapsedRealtime()
        if (pendingOwnAppXHideUntil > 0L && nowElapsed > pendingOwnAppXHideUntil) {
            pendingOwnAppXHideUntil = 0L
        }

        // Arm only for the long-press menu belonging to OpenLock itself.
        // Do not block merely because the menu is visible: the user may still
        // choose App info or dismiss it.
        val ownHideMenuVisible = rootPkg != packageName && selfProtectionActive &&
            OpenLockSelfProtectionGuard.isLauncherHideMenuForOwnApp(
                nodes = nodes,
                ownLabel = ownLabel,
                ownPackage = packageName,
            )
        if (ownHideMenuVisible) {
            pendingOwnAppXHideUntil = nowElapsed + OWN_APP_XHIDE_PENDING_MS
        } else if (type == AccessibilityEvent.TYPE_VIEW_CLICKED &&
            pendingOwnAppXHideUntil > 0L
        ) {
            val clicked = resolveClickedLauncherAction(event, root)
            val clickedHide = clicked?.let {
                it.contains("sembunyikan", ignoreCase = true) ||
                    it.contains("hide", ignoreCase = true)
            } == true
            if (clickedHide && selfProtectionActive) {
                pendingOwnAppXHideUntil = 0L
                showSelfProtectionBarrier("xos-launcher-hide-own-app")
                return
            }
            // The Info aplikasi route is explicitly allowed to continue to
            // Android Settings. Other clearly identified menu actions also
            // cancel this correlation rather than being mistaken for XHide.
            if (clicked != null) pendingOwnAppXHideUntil = 0L
        }

        // Critical XOS behavior: Hide may jump first to a pattern/PIN screen
        // whose package is not the final XHide package. Intercept the first
        // external window transition after the OpenLock menu disappears.
        // Keep the correlation through unknown intermediate windows instead
        // of clearing it on the first package we do not recognize.
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            pendingOwnAppXHideUntil >= nowElapsed &&
            pendingOwnAppXHideUntil > 0L &&
            !ownHideMenuVisible &&
            OpenLockSelfProtectionGuard.isExternalHideFlowWindow(
                rootPackage = rootPkg,
                ownPackage = packageName,
            ) &&
            selfProtectionActive
        ) {
            pendingOwnAppXHideUntil = 0L
            showSelfProtectionBarrier("xos-xhide-pre-authentication")
            return
        }
        // XOS renders the app label and its checkbox as separate sibling
        // nodes. Resolve selection from their nearest common row container,
        // rather than requiring the label node itself to be checked.
        val ownXHideRowSelected = selfProtectionActive &&
            rootPkg != packageName &&
            isOwnAppRowSelected(root, ownLabel, packageName)

        // Some XOS launcher versions do not expose the long-press menu
        // selection as TYPE_VIEW_CLICKED. They hand off directly to an
        // intermediate XHide page naming the app being hidden. Intercept
        // that exact OpenLock + XHide + hide-intent screen on window/content
        // events, before the user can confirm the hide operation.
        if (rootPkg != packageName && selfProtectionActive &&
            OpenLockSelfProtectionGuard.isXHideHandoffForOwnApp(
                nodes = nodes,
                ownLabel = ownLabel,
                ownPackage = packageName,
            )
        ) {
            showSelfProtectionBarrier("xos-xhide-handoff-own-app")
            return
        }

        // XHide / Phone Master: browsing remains allowed. Intercept only when
        // the checkbox in OpenLock's own row is checked and a confirmation
        // action is present in the selection window.
        if (rootPkg != packageName && selfProtectionActive &&
            OpenLockSelfProtectionGuard.isXHideSelectionForOwnApp(
                nodes = nodes,
                ownLabel = ownLabel,
                ownPackage = packageName,
                ownRowSelected = ownXHideRowSelected,
            )
        ) {
            showSelfProtectionBarrier("xos-xhide-own-app-selected")
            return
        }

        // Launcher long-press menu: intercept only the Hide-this-app and
        // App-info actions when the menu belongs to OpenLock's own icon.
        // Other apps and other launcher menu actions remain untouched.
        if (rootPkg != packageName && selfProtectionActive &&
            type == AccessibilityEvent.TYPE_VIEW_CLICKED
        ) {
            // XOS launcher context-menu items can expose no label on the
            // clicked node itself. Inspect its parent chain and, as a
            // fallback, match the clicked screen position to the visible
            // action item's bounds. Do not infer the action merely because
            // Hide is present elsewhere in the open menu (e.g. Share click).
            val clickedAction = resolveClickedLauncherAction(
                event = event,
                root = root,
            )
            if (OpenLockSelfProtectionGuard.isLauncherProtectionActionForOwnApp(
                    nodes = nodes,
                    clickedAction = clickedAction,
                    ownLabel = ownLabel,
                    ownPackage = packageName,
                )
            ) {
                val key = if (clickedAction?.let {
                        it.contains("sembunyikan", ignoreCase = true) ||
                            it.contains("hide", ignoreCase = true)
                    } == true
                ) "xos-launcher-hide-own-app" else "xos-launcher-app-info-own-app"
                showSelfProtectionBarrier(key)
                return
            }
        }

        // During DNS Guard, put the full-screen commitment barrier over
        // OpenLock's own Accessibility service detail page. The detail page
        // must be identified by its service title and switch, not the general
        // Accessibility list, so other accessibility services remain usable.
        if ((store.strictModeActive() || store.dnsGuardActive()) &&
            DnsSettingsGuard.isOpenLockAccessibilitySettings(
                rootPkg,
                nodes,
                applicationInfo.loadLabel(packageManager).toString(),
            )
        ) {
            // Never let a debounce from another guarded screen delay this
            // barrier. Trigger immediately on entry; only suppress repeated
            // events for this exact screen for a short 250 ms window.
            showDnsGuardBarrier("dns-guard-accessibility-disable")
            return
        }

        // Independent DNS Guard: return only after the Private DNS row has
        // opened its mode/hostname screen. The parent connectivity page and
        // unrelated Settings categories remain usable.
        if (store.dnsGuardActive() &&
            DnsSettingsGuard.isPrivateDnsScreen(rootPkg, nodes)
        ) {
            // The first Private DNS screen event must raise the barrier
            // immediately; a prior Accessibility-settings event must not
            // consume this screen's protection window.
            showDnsGuardBarrier("dns-guard-private-dns")
            return
        }

        // Browser-owned DNS-over-HTTPS settings bypass Android Private DNS.
        // If Secure DNS is already enabled, guard the entire dedicated settings
        // page: reopening it, changing provider mode, or touching another DNS
        // option must raise the barrier immediately. This also closes the
        // one-interaction window after returning to Quetta.
        val clickedNode = event.source
        val secureDnsPage = DnsSettingsGuard.isBrowserSecureDnsScreen(rootPkg, nodes)
        val secureDnsAlreadyEnabled = secureDnsPage &&
            DnsSettingsGuard.isBrowserSecureDnsEnabled(rootPkg, nodes)
        val browserSecureDnsEnableDetected = store.dnsGuardActive() && when (type) {
            AccessibilityEvent.TYPE_VIEW_CLICKED ->
                secureDnsAlreadyEnabled ||
                    DnsSettingsGuard.isBrowserSecureDnsEnableAttempt(
                        packageName = rootPkg,
                        nodes = nodes,
                        clickedViewId = clickedNode?.viewIdResourceName,
                        clickedClassName = clickedNode?.className?.toString(),
                        clickedIsChecked = clickedNode?.isChecked == true,
                    )
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> secureDnsAlreadyEnabled
            else -> false
        }
        if (browserSecureDnsEnableDetected) {
            // Do not apply the generic debounce/relaunch throttle here: when
            // the user reopens a browser DNS page, it must be blocked on entry.
            showStrictBarrier(
                "dns-guard-browser-secure-dns-enable",
                packageName,
                bypassThrottle = true,
            )
            return
        }
        if (rootPkg != packageName && (store.strictModeActive() || store.dnsGuardActive()) &&
            RunningAppStopGuard.isStopActionForOwnApp(
                nodes = nodes,
                ownLabel = applicationInfo.loadLabel(packageManager).toString(),
                ownPackage = packageName,
            )
        ) {
            showStrictBarrier("xos-running-apps-stop", packageName)
            return
        }

        // Best-effort guard for XOS App Freezer / app-freezing screens.
        // Only react when the same visible window identifies OpenLock AND
        // exposes an explicit freeze action; never block generic freezer UI.
        if (rootPkg != packageName && (store.strictModeActive() || store.dnsGuardActive()) &&
            FreezeGuard.isFreezeActionForOwnApp(
                nodes = nodes,
                ownLabel = applicationInfo.loadLabel(packageManager).toString(),
                ownPackage = packageName,
            )
        ) {
            showStrictBarrier("xos-freeze-own-app", packageName)
            return
        }

        if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            (eventPkg == null || !UninstallGuard.isCandidatePackage(eventPkg))
        ) {
            // The running-apps check above intentionally runs before this
            // Settings/installer-only filter.
            return
        }

        if (!UninstallGuard.isCandidatePackage(rootPkg)) {
            GuardedScreen.clear()
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                rootPkg != packageName
            ) {
                lastBarrierKey = null
            }
            return
        }

        val aboutOpenLock = UninstallGuard.isAboutOwnApp(
            windowPackage = rootPkg,
            windowClass = if (windowPackage == rootPkg) windowClass else null,
            nodes = nodes,
            ownLabel = applicationInfo.loadLabel(packageManager).toString(),
            ownPackage = packageName,
        )

        if (aboutOpenLock) {
            GuardedScreen.set(rootPkg)
            // Strict Mode guards our own App info and the Device Admin
            // deactivate screen, not merely the apps selected in the blocklist.
            if (store.strictModeActive() || store.dnsGuardActive()) {
                showStrictBarrier(rootPkg, packageName)
            }
        } else {
            GuardedScreen.clear()
        }
    }

    /**
     * XOS XHide places the app label and checkbox in separate child nodes.
     * Walk up from the exact OpenLock label and inspect only small ancestor
     * containers; this avoids mistaking another app's checked box elsewhere
     * in the scrolling list for OpenLock being selected.
     */
    private fun isOwnAppRowSelected(
        root: AccessibilityNodeInfo,
        ownLabel: String,
        ownPackage: String,
    ): Boolean {
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        pending.addLast(root)
        var visited = 0
        while (pending.isNotEmpty() && visited < MAX_NODES) {
            val node = pending.removeLast()
            visited++
            val text = node.text?.toString() ?: node.contentDescription?.toString()
            if (text != null &&
                (text.trim().equals(ownLabel, ignoreCase = true) ||
                    text.trim() == ownPackage)
            ) {
                var ancestor = node.parent
                var depth = 0
                while (ancestor != null && depth < 5) {
                    if (subtreeHasOwnIdentityAndChecked(
                            ancestor, ownLabel, ownPackage, MAX_ROW_NODES
                        )
                    ) return true
                    ancestor = ancestor.parent
                    depth++
                }
                if (node.isChecked || node.isSelected) return true
            }
            for (index in node.childCount - 1 downTo 0) {
                node.getChild(index)?.let { pending.addLast(it) }
            }
        }
        return false
    }

    private fun subtreeHasOwnIdentityAndChecked(
        container: AccessibilityNodeInfo,
        ownLabel: String,
        ownPackage: String,
        maxNodes: Int,
    ): Boolean {
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        pending.addLast(container)
        var visited = 0
        var hasOwnIdentity = false
        var hasCheckedControl = false
        while (pending.isNotEmpty()) {
            if (visited >= maxNodes) return false
            val node = pending.removeLast()
            visited++
            val text = (node.text?.toString() ?: node.contentDescription?.toString())
                ?.trim()
            if (text != null &&
                (text.equals(ownLabel, ignoreCase = true) || text == ownPackage)
            ) hasOwnIdentity = true
            if (node.isChecked || node.isSelected) hasCheckedControl = true
            if (hasOwnIdentity && hasCheckedControl) return true
            for (index in node.childCount - 1 downTo 0) {
                node.getChild(index)?.let { pending.addLast(it) }
            }
        }
        return false
    }

    private fun resolveClickedLauncherAction(
        event: AccessibilityEvent,
        root: AccessibilityNodeInfo,
    ): String? {
        val source = event.source
        val sourceTexts = ArrayList<String>()
        var current = source
        var depth = 0
        while (current != null && depth < 5) {
            current.text?.toString()?.takeIf(String::isNotBlank)?.let(sourceTexts::add)
            current.contentDescription?.toString()?.takeIf(String::isNotBlank)?.let(sourceTexts::add)
            current = current.parent
            depth++
        }
        event.text?.forEach { value ->
            value?.toString()?.takeIf(String::isNotBlank)?.let(sourceTexts::add)
        }
        val actionPattern = Regex(
            "sembunyikan aplikasi ini|sembunyikan aplikasi|hide this app|hide app|info aplikasi|info app|app info|application info",
            RegexOption.IGNORE_CASE,
        )
        sourceTexts.firstOrNull { actionPattern.containsMatchIn(it) }?.let { return it }

        // Some XOS launcher versions report a textless clicked child while
        // keeping the visible label on a sibling/accessibility wrapper.
        // Resolve only the action node whose bounds contain the tap point.
        val clicked = source ?: return null
        val clickBounds = android.graphics.Rect()
        clicked.getBoundsInScreen(clickBounds)
        if (clickBounds.isEmpty) return null
        val centerX = clickBounds.centerX()
        val centerY = clickBounds.centerY()
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        pending.addLast(root)
        var visited = 0
        while (pending.isNotEmpty() && visited < MAX_NODES) {
            val node = pending.removeLast()
            visited++
            val label = node.text?.toString()
                ?: node.contentDescription?.toString()
            if (label != null && actionPattern.containsMatchIn(label)) {
                val actionBounds = android.graphics.Rect()
                node.getBoundsInScreen(actionBounds)
                if (actionBounds.contains(centerX, centerY)) return label
            }
            for (index in node.childCount - 1 downTo 0) {
                node.getChild(index)?.let(pending::addLast)
            }
        }
        return null
    }

    private fun showSelfProtectionBarrier(key: String) {
        val now = SystemClock.elapsedRealtime()
        if (key == lastSelfProtectionKey &&
            now - lastSelfProtectionAt < SELF_PROTECTION_REPEAT_SUPPRESSION_MS
        ) return
        lastSelfProtectionKey = key
        lastSelfProtectionAt = now
        // Do not wait behind the general activity relaunch throttle. The
        // first attempt to hide or inspect OpenLock must be blocked at once.
        showStrictBarrier(key, packageName, bypassThrottle = true)
    }

    private fun showDnsGuardBarrier(key: String) {
        val now = SystemClock.elapsedRealtime()
        if (key == lastDnsGuardKey &&
            now - lastDnsGuardBackAt < DNS_GUARD_REPEAT_SUPPRESSION_MS
        ) return
        lastDnsGuardKey = key
        lastDnsGuardBackAt = now
        // Bypass the general relaunch throttle: DNS protection is an
        // enforcement path and must not wait behind another screen's launch.
        showStrictBarrier(key, packageName, bypassThrottle = true)
    }

    private fun showStrictBarrier(
        key: String,
        displayedPackage: String,
        bypassThrottle: Boolean = false,
    ) {
        val now = SystemClock.elapsedRealtime()
        if (!bypassThrottle && key == lastBarrierKey &&
            now - lastBarrierAt < RELAUNCH_GUARD_MS
        ) return
        lastBarrierKey = key
        lastBarrierAt = now
        XHideDiagnostics.recordBarrier(
            context = this,
            reason = key,
            displayedPackage = displayedPackage,
            strictMode = store.strictModeActive(),
            dnsGuard = store.dnsGuardActive(),
            uninstallProtection = store.preventUninstall(),
            deviceAdmin = runCatching {
                (getSystemService(android.content.Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager)
                    .isAdminActive(android.content.ComponentName(this, OpenLockDeviceAdminReceiver::class.java))
            }.getOrDefault(false),
        )

        val intent = Intent(this, StrictModeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(StrictModeActivity.EXTRA_PACKAGE, displayedPackage)
        }
        runCatching { startActivity(intent) }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        GuardedScreen.clear()
        super.onDestroy()
    }

    private fun flatten(root: AccessibilityNodeInfo): List<ScreenNode> {
        val out = ArrayList<ScreenNode>()
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Boolean>>()
        stack.addLast(root to false)
        while (stack.isNotEmpty() && out.size < MAX_NODES) {
            val (node, inheritedSelected) = stack.removeLast()
            val selectedHere = inheritedSelected || node.isChecked || node.isSelected
            val text = node.text?.toString() ?: node.contentDescription?.toString()
            out.add(
                ScreenNode(
                    viewId = node.viewIdResourceName,
                    text = text,
                    isChecked = node.isChecked,
                    isSelected = node.isSelected,
                    insideSelectedContainer = inheritedSelected,
                    className = node.className?.toString(),
                ),
            )
            for (i in node.childCount - 1 downTo 0) {
                node.getChild(i)?.let { stack.addLast(it to selectedHere) }
            }
        }
        return out
    }

    private companion object {
        const val MAX_NODES = 600
        const val MAX_ROW_NODES = 32
        const val RELAUNCH_GUARD_MS = 1_200L
        const val DNS_GUARD_REPEAT_SUPPRESSION_MS = 250L
        const val SELF_PROTECTION_REPEAT_SUPPRESSION_MS = 250L
        const val OWN_APP_XHIDE_PENDING_MS = 5_000L
    }
}

/**
 * The candidate window (Settings / package installer) currently showing a
 * screen about OpenLock, as last seen by [OpenLockGuardAccessibilityService].
 */
object GuardedScreen {
    @Volatile private var pkg: String? = null

    fun set(windowPackage: String) {
        pkg = windowPackage
    }

    fun clear() {
        pkg = null
    }

    fun isShowing(windowPackage: String): Boolean = pkg == windowPackage
}
