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
    fun blocksChromeOnlyWhenSecureDnsMasterSwitchIsTurnedOn() {
        val page = listOf(
            ScreenNode("chrome:id/title", "Gunakan DNS aman"),
            ScreenNode("chrome:id/option", "Gunakan penyedia layanan saat ini"),
            ScreenNode("chrome:id/option", "Pilih penyedia lain"),
        )
        assertTrue(
            DnsSettingsGuard.isBrowserSecureDnsEnableAttempt(
                "com.android.chrome", page, "chrome:id/switch", "android.widget.Switch", true,
            ),
        )
        assertFalse(
            DnsSettingsGuard.isBrowserSecureDnsEnableAttempt(
                "com.android.chrome", page, "chrome:id/switch", "android.widget.Switch", false,
            ),
        )
        assertFalse(
            DnsSettingsGuard.isBrowserSecureDnsEnableAttempt(
                "com.android.chrome", page, "chrome:id/other", "android.widget.TextView", true,
            ),
        )
    }

    @Test
    fun blocksQuettaOnlyWhenSecureDnsMasterSwitchIsTurnedOn() {
        val page = listOf(
            ScreenNode("quetta:id/title", "DNS Aman"),
            ScreenNode(
                "quetta:id/summary",
                "Menentukan cara terhubung ke situs web melalui koneksi yang aman.",
            ),
        )
        assertTrue(
            DnsSettingsGuard.isBrowserSecureDnsEnableAttempt(
                "net.quetta.browser", page, "quetta:id/toggle", "android.widget.Switch", true,
            ),
        )
        assertFalse(
            DnsSettingsGuard.isBrowserSecureDnsEnableAttempt(
                "net.quetta.browser", page, "quetta:id/toggle", "android.widget.Switch", false,
            ),
        )
    }

    @Test
    fun detectsEnabledMasterSecureDnsSwitchOnContentChange() {
        val chrome = listOf(
            ScreenNode("chrome:id/title", "Gunakan DNS aman"),
            ScreenNode("chrome:id/option", "Gunakan penyedia layanan saat ini"),
            ScreenNode("chrome:id/option", "Pilih penyedia lain"),
            ScreenNode("chrome:id/switch", null, isChecked = true, className = "android.widget.Switch"),
        )
        assertTrue(DnsSettingsGuard.isBrowserSecureDnsEnabled("com.android.chrome", chrome))

        val quetta = listOf(
            ScreenNode("quetta:id/title", "DNS Aman"),
            ScreenNode("quetta:id/summary", "Menentukan cara terhubung ke situs web melalui koneksi yang aman."),
            ScreenNode("quetta:id/toggle", null, isChecked = true, className = "android.widget.Switch"),
        )
        assertTrue(DnsSettingsGuard.isBrowserSecureDnsEnabled("net.quetta.browser", quetta))
    }

    @Test
    fun checkedProviderRadioDoesNotCountAsEnabledMasterSwitch() {
        val page = listOf(
            ScreenNode("chrome:id/title", "Gunakan DNS aman"),
            ScreenNode("chrome:id/option", "Gunakan penyedia layanan saat ini"),
            ScreenNode("chrome:id/option", "Pilih penyedia lain"),
            ScreenNode("chrome:id/provider_radio", "Penyedia pilihan", isChecked = true, className = "android.widget.RadioButton"),
        )
        assertFalse(DnsSettingsGuard.isBrowserSecureDnsEnabled("com.android.chrome", page))
    }

    @Test
    fun doesNotBlockOtherBrowserSettingsOrUnsupportedBrowsers() {
        val unrelated = listOf(
            ScreenNode("view:id/title", "DNS Aman"),
            ScreenNode("view:id/summary", "Menentukan cara terhubung ke situs web melalui koneksi yang aman."),
        )
        assertFalse(
            DnsSettingsGuard.isBrowserSecureDnsEnableAttempt(
                "net.quetta.browser",
                listOf(ScreenNode("view:id/title", "Pengaturan Unduhan")),
                "view:id/switch", "android.widget.Switch", true,
            ),
        )
        assertFalse(
            DnsSettingsGuard.isBrowserSecureDnsEnableAttempt(
                "com.example.otherbrowser", unrelated,
                "view:id/switch", "android.widget.Switch", true,
            ),
        )
    }

}
