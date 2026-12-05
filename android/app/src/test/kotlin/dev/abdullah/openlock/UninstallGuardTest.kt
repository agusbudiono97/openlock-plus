package dev.abdullah.openlock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UninstallGuardTest {
    private val installer = "com.google.android.packageinstaller"
    private val label = "OpenLock"
    private val ownPackage = "dev.abdullah.openlock"

    @Test
    fun allowsNormalOpenLockUpdatePrompt() {
        assertFalse(
            UninstallGuard.isAboutOwnApp(
                installer,
                null,
                listOf(
                    ScreenNode(null, "OpenLock ingin mengupdate aplikasi ini?"),
                    ScreenNode(null, "Batal"),
                    ScreenNode(null, "Update"),
                ),
                label,
                ownPackage,
            ),
        )
    }

    @Test
    fun allowsInstallerWindowThatOnlyMentionsOpenLock() {
        assertFalse(
            UninstallGuard.isAboutOwnApp(
                installer,
                null,
                listOf(ScreenNode(null, "OpenLock")),
                label,
                ownPackage,
            ),
        )
    }

    @Test
    fun blocksExplicitUninstallConfirmationForOpenLock() {
        assertTrue(
            UninstallGuard.isAboutOwnApp(
                installer,
                null,
                listOf(
                    ScreenNode(null, "Do you want to uninstall this app? OpenLock"),
                    ScreenNode(null, "Uninstall"),
                ),
                label,
                ownPackage,
            ),
        )
    }

    @Test
    fun blocksIndonesianRemoveConfirmationForOpenLock() {
        assertTrue(
            UninstallGuard.isAboutOwnApp(
                installer,
                null,
                listOf(
                    ScreenNode(null, "Apakah Anda ingin menghapus aplikasi OpenLock?"),
                    ScreenNode(null, "Batal"),
                    ScreenNode(null, "Hapus"),
                ),
                label,
                ownPackage,
            ),
        )
    }

    @Test
    fun keepsSettingsAppInfoAndDeviceAdminScreensProtected() {
        assertTrue(
            UninstallGuard.isAboutOwnApp(
                UninstallGuard.SETTINGS_PACKAGE,
                "com.android.settings.applications.InstalledAppDetails",
                listOf(ScreenNode("com.android.settings:id/entity_header_title", label)),
                label,
                ownPackage,
            ),
        )
        assertTrue(
            UninstallGuard.isAboutOwnApp(
                UninstallGuard.SETTINGS_PACKAGE,
                "com.android.settings.DeviceAdminAdd",
                listOf(ScreenNode(null, "OpenLock")),
                label,
                ownPackage,
            ),
        )
    }
}
