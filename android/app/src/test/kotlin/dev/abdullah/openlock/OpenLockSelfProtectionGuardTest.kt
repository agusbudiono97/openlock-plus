package dev.abdullah.openlock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenLockSelfProtectionGuardTest {
    private val label = "OpenLock"
    private val pkg = "dev.abdullah.openlock"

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
    fun armsOnlyForOwnLauncherMenuContainingHideAction() {
        assertTrue(
            OpenLockSelfProtectionGuard.isLauncherHideMenuForOwnApp(
                listOf(
                    ScreenNode(null, "OpenLock"),
                    ScreenNode(null, "Sembunyikan Aplikasi Ini"),
                    ScreenNode(null, "Info aplikasi"),
                ),
                label,
                pkg,
            ),
        )
        assertFalse(
            OpenLockSelfProtectionGuard.isLauncherHideMenuForOwnApp(
                listOf(
                    ScreenNode(null, "Chrome"),
                    ScreenNode(null, "Sembunyikan Aplikasi Ini"),
                ),
                label,
                pkg,
            ),
        )
        assertFalse(
            OpenLockSelfProtectionGuard.isLauncherHideMenuForOwnApp(
                listOf(ScreenNode(null, "OpenLock"), ScreenNode(null, "Info aplikasi")),
                label,
                pkg,
            ),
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
