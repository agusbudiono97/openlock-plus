package dev.abdullah.openlock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenLockSelfProtectionGuardTest {
    private val label = "OpenLock"
    private val pkg = "dev.abdullah.openlock"

    @Test
    fun identifiesOnlyTheBuiltInXHidePackage() {
        assertTrue(OpenLockSelfProtectionGuard.isXHidePackage("com.xui.xhide"))
        assertFalse(OpenLockSelfProtectionGuard.isXHidePackage("com.transsion.zahooc"))
        assertFalse(OpenLockSelfProtectionGuard.isXHidePackage("com.transsion.launcher3"))
    }

    @Test
    fun detectsOpenLockSelectedInXHidePicker() {
        assertTrue(
            OpenLockSelfProtectionGuard.isXHideSelectionForOwnApp(
                listOf(
                    ScreenNode(null, "1 Dipilih"),
                    ScreenNode(null, "OpenLock", isChecked = true),
                    ScreenNode(null, "Oke"),
                ),
                label,
                pkg,
            ),
        )
    }

    @Test
    fun doesNotBlockXHideWhenOpenLockIsNotSelected() {
        assertFalse(
            OpenLockSelfProtectionGuard.isXHideSelectionForOwnApp(
                listOf(
                    ScreenNode(null, "Tidak Ada yang Dipilih"),
                    ScreenNode(null, "OpenLock"),
                    ScreenNode(null, "Oke"),
                ),
                label,
                pkg,
            ),
        )
    }

    @Test
    fun detectsExternalXHideAuthenticationTransitionButNotAppInfoOrLauncher() {
        assertTrue(
            OpenLockSelfProtectionGuard.isExternalHideFlowWindow(
                "com.xui.xhide", pkg,
            ),
        )
        assertTrue(
            OpenLockSelfProtectionGuard.isExternalHideFlowWindow(
                "com.transsion.zahooc", pkg,
            ),
        )
        assertFalse(
            OpenLockSelfProtectionGuard.isExternalHideFlowWindow(
                "com.android.settings", pkg,
            ),
        )
        assertFalse(
            OpenLockSelfProtectionGuard.isExternalHideFlowWindow(
                "com.transsion.launcher3", pkg,
            ),
        )
        assertFalse(
            OpenLockSelfProtectionGuard.isExternalHideFlowWindow(pkg, pkg),
        )
    }

    @Test
    fun detectsHideAndAppInfoActionsFromOwnLauncherMenu() {
        val nodes = listOf(ScreenNode(null, "OpenLock"))
        assertTrue(
            OpenLockSelfProtectionGuard.isLauncherProtectionActionForOwnApp(
                nodes, "Sembunyikan Aplikasi Ini", label, pkg,
            ),
        )
        assertTrue(
            OpenLockSelfProtectionGuard.isLauncherProtectionActionForOwnApp(
                nodes, "Info aplikasi", label, pkg,
            ),
        )
    }

    @Test
    fun doesNotBlockUnrelatedLauncherActionsOrOtherApps() {
        assertFalse(
            OpenLockSelfProtectionGuard.isLauncherProtectionActionForOwnApp(
                listOf(ScreenNode(null, "OpenLock")),
                "Hapus",
                label,
                pkg,
            ),
        )
        assertFalse(
            OpenLockSelfProtectionGuard.isLauncherProtectionActionForOwnApp(
                listOf(ScreenNode(null, "Chrome")),
                "Info aplikasi",
                label,
                pkg,
            ),
        )
    }
}
