package dev.abdullah.openlock

/**
 * Best-effort detector for Android Settings screens that expose the Private
 * DNS control. It deliberately requires the system Settings package and
 * explicit Private DNS wording; generic network settings remain untouched.
 */
internal object DnsSettingsGuard {
    private val settingsPackages = setOf(
        "com.android.settings",
        "com.android.settings.intelligence",
        "com.google.android.settings.intelligence",
    )

    private val privateDnsLabels = setOf(
        "dns pribadi",
        "private dns",
        "nama host penyedia dns pribadi",
        "private dns provider hostname",
        "pilih mode dns pribadi",
        "private dns mode",
    )

    fun isOpenLockAccessibilitySettings(
        packageName: String,
        nodes: List<ScreenNode>,
        ownLabel: String,
    ): Boolean {
        if (packageName !in settingsPackages) return false
        val texts = nodes.mapNotNull { it.text }.map { it.trim().lowercase() }
        val label = ownLabel.trim().lowercase()
        val mentionsOpenLockService = texts.any { text ->
            (label.isNotEmpty() && text.contains(label)) ||
                text.contains("openlock protection service") ||
                text.contains("layanan perlindungan openlock")
        }
        val identifiesServiceDetail = texts.any { text ->
            text.contains("protection service") ||
                text.contains("layanan perlindungan") ||
                text.contains("accessibility service") ||
                text.contains("layanan aksesibilitas") ||
                text.startsWith("gunakan openlock")
        }
        // The switch may be OFF, so do not depend on isChecked. Its resource
        // id remains available on XOS even when the control is unchecked.
        val hasServiceSwitch = nodes.any {
            it.viewId?.contains("switch", ignoreCase = true) == true ||
                it.viewId?.contains("toggle", ignoreCase = true) == true
        }
        return mentionsOpenLockService && identifiesServiceDetail && hasServiceSwitch
    }

    fun isPrivateDnsScreen(packageName: String, nodes: List<ScreenNode>): Boolean {
        if (packageName !in settingsPackages) return false
        val visibleText = nodes.mapNotNull { it.text }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (visibleText.isEmpty()) return false

        val namesPrivateDns = visibleText.any { text ->
            text in privateDnsLabels ||
                text.startsWith("dns pribadi ") ||
                text.startsWith("private dns ") ||
                text.contains("nama host penyedia dns pribadi") ||
                text.contains("private dns provider hostname")
        }
        if (!namesPrivateDns) return false

        // A parent page can contain unrelated rows whose values are
        // "Nonaktif" (Hotspot/NFC) or "Otomatis". Those values must never
        // identify a DNS detail page on their own. Require a DNS-specific
        // editor label or an explicit DNS-mode heading plus a mode option.
        val hasHostnameEditor = visibleText.any { text ->
            text.contains("nama host penyedia dns pribadi") ||
                text.contains("private dns provider hostname")
        }
        val hasDnsModeHeading = visibleText.any { text ->
            text == "pilih mode dns pribadi" ||
                text == "private dns mode" ||
                text == "mode dns pribadi"
        }
        val hasModeOption = visibleText.any { text ->
            text == "nonaktif" || text == "off" ||
                text == "otomatis" || text == "automatic"
        }
        return hasHostnameEditor || (hasDnsModeHeading && hasModeOption)
    }

    /**
     * Detects the dedicated secure-DNS settings pages inside supported
     * browsers. Package allowlisting prevents ordinary web content containing
     * similar wording from triggering the barrier.
     */
    fun isBrowserSecureDnsScreen(packageName: String, nodes: List<ScreenNode>): Boolean {
        val browser = when (packageName) {
            "com.android.chrome" -> "chrome"
            "net.quetta.browser" -> "quetta"
            else -> return false
        }
        val texts = nodes.mapNotNull { it.text }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        return when (browser) {
            "chrome" -> {
                val hasSecureDnsHeading = texts.any {
                    it == "gunakan dns aman" || it == "use secure dns"
                }
                val hasProviderChoices = texts.any {
                    it.contains("pilih penyedia lain") ||
                        it.contains("choose another provider") ||
                        it.contains("gunakan penyedia layanan saat ini") ||
                        it.contains("with your current service provider")
                }
                hasSecureDnsHeading && hasProviderChoices
            }
            "quetta" -> {
                val hasSecureDnsHeading = texts.any {
                    it == "dns aman" || it == "secure dns"
                }
                val hasSecureDnsDescription = texts.any {
                    it.contains("menentukan cara terhubung ke situs web") ||
                        it.contains("determine how to connect to websites") ||
                        it.contains("secure connection")
                }
                hasSecureDnsHeading && hasSecureDnsDescription
            }
            else -> false
        }
    }

    /**
     * Detects the master Secure DNS switch after Android/browser accessibility
     * reports a content change. The dedicated page labels plus a checked
     * switch-class node distinguish the master toggle from checked provider
     * radio buttons elsewhere on the page.
     */
    fun isBrowserSecureDnsEnabled(packageName: String, nodes: List<ScreenNode>): Boolean {
        if (!isBrowserSecureDnsScreen(packageName, nodes)) return false
        return nodes.any { node ->
            if (!node.isChecked) return@any false
            val className = node.className.orEmpty()
            val viewId = node.viewId.orEmpty()
            className.contains("switch", ignoreCase = true) ||
                className.contains("compoundbutton", ignoreCase = true) ||
                viewId.contains("switch", ignoreCase = true) ||
                viewId.contains("toggle", ignoreCase = true)
        }
    }

    /**
     * Detects an actual attempt to turn ON the master Secure DNS switch.
     * Opening the browser settings page alone is never sufficient.
     */
    fun isBrowserSecureDnsEnableAttempt(
        packageName: String,
        nodes: List<ScreenNode>,
        clickedViewId: String?,
        clickedClassName: String?,
        clickedIsChecked: Boolean,
    ): Boolean {
        if (!clickedIsChecked) return false
        val isSwitchControl =
            clickedClassName?.contains("switch", ignoreCase = true) == true ||
                clickedClassName?.contains("compoundbutton", ignoreCase = true) == true ||
                clickedViewId?.contains("switch", ignoreCase = true) == true ||
                clickedViewId?.contains("toggle", ignoreCase = true) == true
        if (!isSwitchControl) return false

        val texts = nodes.mapNotNull { it.text }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        return when (packageName) {
            "com.android.chrome" -> {
                val hasSecureDnsHeading = texts.any {
                    it == "gunakan dns aman" || it == "use secure dns"
                }
                val hasProviderChoices = texts.any {
                    it.contains("pilih penyedia lain") ||
                        it.contains("choose another provider") ||
                        it.contains("gunakan penyedia layanan saat ini") ||
                        it.contains("with your current service provider")
                }
                hasSecureDnsHeading && hasProviderChoices
            }
            "net.quetta.browser" -> {
                val hasSecureDnsHeading = texts.any {
                    it == "dns aman" || it == "secure dns"
                }
                val hasSecureDnsDescription = texts.any {
                    it.contains("menentukan cara terhubung ke situs web") ||
                        it.contains("determine how to connect to websites") ||
                        it.contains("secure connection")
                }
                hasSecureDnsHeading && hasSecureDnsDescription
            }
            else -> false
        }
    }

}
