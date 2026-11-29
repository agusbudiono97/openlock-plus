package dev.abdullah.openlock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsSettingsGuardTest {
    @Test
    fun blocksOnlyOpenedPrivateDnsModeScreen() {
        assertTrue(
            DnsSettingsGuard.isPrivateDnsScreen(
                "com.android.settings",
                listOf(
                    ScreenNode("settings:id/title", "DNS Pribadi"),
                    ScreenNode("settings:id/title", "Pilih mode DNS pribadi"),
                    ScreenNode("settings:id/summary", "Otomatis"),
                    ScreenNode("settings:id/radio", "Nonaktif"),
                ),
            ),
        )
        assertTrue(
            DnsSettingsGuard.isPrivateDnsScreen(
                "com.android.settings",
                listOf(
                    ScreenNode("settings:id/title", "Private DNS"),
                    ScreenNode("settings:id/title", "Private DNS provider hostname"),
                ),
            ),
        )
    }

    @Test
    fun doesNotBlockParentConnectivityScreenContainingPrivateDnsRow() {
        assertFalse(
            DnsSettingsGuard.isPrivateDnsScreen(
                "com.android.settings",
                listOf(
                    ScreenNode("settings:id/title", "Koneksi Multi Perangkat"),
                    ScreenNode("settings:id/title", "DNS Pribadi"),
                    ScreenNode("settings:id/summary", "7m1.example-dns.com"),
                    ScreenNode("settings:id/title", "VPN"),
                ),
            ),
        )
    }

    @Test
    fun doesNotBlockMultiDeviceParentWithUnrelatedDisabledRowsAndDnsHostnameSummary() {
        assertFalse(
            DnsSettingsGuard.isPrivateDnsScreen(
                "com.android.settings",
                listOf(
                    ScreenNode("settings:id/title", "Koneksi Multi Perangkat"),
                    ScreenNode("settings:id/title", "Hotspot pribadi"),
                    ScreenNode("settings:id/summary", "Nonaktif"),
                    ScreenNode("settings:id/title", "NFC"),
                    ScreenNode("settings:id/summary", "Nonaktif"),
                    ScreenNode("settings:id/title", "VPN"),
                    ScreenNode("settings:id/summary", "Tidak ada"),
                    ScreenNode("settings:id/title", "DNS Pribadi"),
                    ScreenNode("settings:id/summary", "7m1qhqj9lo.cloudflare-gateway.com"),
                ),
            ),
        )
    }

    @Test
    fun doesNotBlockOtherSettingsOrNonSettingsApps() {
        assertFalse(
            DnsSettingsGuard.isPrivateDnsScreen(
                "com.android.settings",
                listOf(ScreenNode("settings:id/title", "Wi-Fi")),
            ),
        )
        assertFalse(
            DnsSettingsGuard.isPrivateDnsScreen(
                "com.android.systemui",
                listOf(ScreenNode("systemui:id/title", "DNS Pribadi")),
            ),
        )
    }

    @Test
    fun detectsOpenLockAccessibilityServiceSwitch() {
        assertTrue(
            DnsSettingsGuard.isOpenLockAccessibilitySettings(
                "com.android.settings",
                listOf(
                    ScreenNode("settings:id/title", "OpenLock protection service"),
                    ScreenNode("settings:id/switch_widget", "Gunakan OpenLock protection service", isChecked = true),
                ),
                "OpenLock",
            ),
        )
    }

    @Test
    fun ignoresAccessibilityListWithoutOpenLockSwitch() {
        assertFalse(
            DnsSettingsGuard.isOpenLockAccessibilitySettings(
                "com.android.settings",
                listOf(
                    ScreenNode("settings:id/title", "Aksesibilitas"),
                    ScreenNode("settings:id/title", "TalkBack"),
                    ScreenNode("settings:id/switch_widget", null, isChecked = true),
                ),
                "OpenLock",
            ),
        )
    }

    @Test
    fun detectsChromeSecureDnsSettingsPage() {
        assertTrue(
            DnsSettingsGuard.isBrowserSecureDnsScreen(
                "com.android.chrome",
                listOf(
                    ScreenNode("chrome:id/title", "Gunakan DNS aman"),
                    ScreenNode("chrome:id/option", "Gunakan penyedia layanan saat ini"),
                    ScreenNode("chrome:id/option", "Pilih penyedia lain"),
                ),
            ),
        )
    }

    @Test
    fun detectsQuettaSecureDnsSettingsPage() {
        assertTrue(
            DnsSettingsGuard.isBrowserSecureDnsScreen(
                "net.quetta.browser",
                listOf(
                    ScreenNode("quetta:id/title", "DNS Aman"),
                    ScreenNode(
                        "quetta:id/summary",
                        "Menentukan cara terhubung ke situs web melalui koneksi yang aman.",
                    ),
                ),
            ),
        )
    }

    @Test
    fun doesNotBlockOrdinaryBrowserPagesOrOtherApps() {
        val dnsText = listOf(
            ScreenNode("view:id/text", "DNS Aman"),
            ScreenNode("view:id/text", "Menentukan cara terhubung ke situs web melalui koneksi yang aman."),
        )
        assertFalse(
            DnsSettingsGuard.isBrowserSecureDnsScreen("net.quetta.browser", listOf(
                ScreenNode("view:id/text", "Halaman Awal"),
                ScreenNode("view:id/text", "Berita terbaru"),
            )),
        )
        assertFalse(
            DnsSettingsGuard.isBrowserSecureDnsScreen("com.android.chrome", dnsText),
        )
        assertFalse(
            DnsSettingsGuard.isBrowserSecureDnsScreen("com.example.otherbrowser", dnsText),
        )
    }

}
