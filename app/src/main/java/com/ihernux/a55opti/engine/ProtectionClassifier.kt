package com.ihernux.a55opti.engine

class ProtectionClassifier(
    private val extraProtectedPackages: Set<String> = emptySet()
) {
    private val criticalSystemPackages = setOf(
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.systemui",
        "com.sec.android.app.launcher",
        "com.samsung.android.rampart",
        "com.android.settings"
    )

    private val knoxKeywords = listOf(
        "knox",
        "klms",
        "securitylogagent",
        "vaultkeeper",
        "keychain",
        "samsungpass",
        "authfw",
        "tima",
        "mdm"
    )

    private val knoxPrefixes = listOf(
        "com.sec.enterprise.",
        "com.samsung.knox.",
        "com.samsung.android.knox.",
        "com.samsung.android.biometrics.",
        "com.samsung.android.bio."
    )

    private val storeAndDownloadPackages = setOf(
        "com.android.vending",
        "com.sec.android.app.samsungapps",
        "com.android.providers.downloads",
        "com.android.providers.downloads.ui",
        "com.google.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.android.packageinstaller"
    )

    private val samsungModulePrefixes = listOf(
        "com.samsung.",
        "com.sec.",
        "com.android.samsung."
    )

    private val carrierKeywords = listOf(
        "carrierconfig",
        "carrierdefault",
        "telephony",
        "imsservice",
        "entitlement",
        "simsettings",
        "simtoolkit"
    )

    fun classify(
        pkg: RawPackageInfo,
        sharedUidCount: Int
    ): List<ProtectionReason> {
        val reasons = mutableListOf<ProtectionReason>()
        val name = pkg.packageName.lowercase()
        val isSys = pkg.isSystem || pkg.isUpdatedSystem

        if (pkg.uid < 10_000) {
            reasons += ProtectionReason.CORE_UID
        }
        if (sharedUidCount > 1) {
            reasons += ProtectionReason.SHARED_UID_GROUP
        }
        if (name == "com.ihernux.a55opti" || pkg.isLauncherOrHome || name in criticalSystemPackages || isKnoxOrSecurity(name) || name in extraProtectedPackages) {
            reasons += ProtectionReason.LAUNCHER_OR_CRITICAL
        }
        if (isSys && !pkg.hasLaunchIntent) {
            reasons += ProtectionReason.SYSTEM_PACKAGE
        }
        if (samsungModulePrefixes.any { name.startsWith(it) } && !pkg.hasLaunchIntent) {
            reasons += ProtectionReason.SAMSUNG_MODULE
        }
        if (isCarrierOrTelephony(name, isSys)) {
            reasons += ProtectionReason.CARRIER_OR_TELEPHONY
        }
        if (pkg.isActiveInstall || name in storeAndDownloadPackages) {
            reasons += ProtectionReason.ACTIVE_INSTALL_OR_STORE
        }
        if (pkg.isKeyboard) {
            reasons += ProtectionReason.KEYBOARD_IME
        }
        if (pkg.isAccessibilityService) {
            reasons += ProtectionReason.ACCESSIBILITY_SERVICE
        }
        if (!pkg.isEnabled) {
            reasons += ProtectionReason.DISABLED
        }
        if (pkg.isVmSafeMode) {
            reasons += ProtectionReason.VM_SAFE_MODE
        }
        if (pkg.isDebuggable) {
            reasons += ProtectionReason.DEBUGGABLE
        }
        if (pkg.isGame) {
            reasons += ProtectionReason.GAME
        }

        return reasons.distinct()
    }

    private fun isKnoxOrSecurity(lowerName: String): Boolean {
        if (knoxPrefixes.any { lowerName.startsWith(it) }) return true
        return knoxKeywords.any { lowerName.contains(it) }
    }

    private fun isCarrierOrTelephony(lowerName: String, isSystem: Boolean): Boolean {
        if (!isSystem) return false
        if (carrierKeywords.any { lowerName.contains(it) }) return true
        return lowerName.contains(".ims") ||
            lowerName.contains("stk") ||
            lowerName.contains("ril") ||
            lowerName.contains("carrier") ||
            lowerName.contains("telephony") ||
            lowerName.contains("sim")
    }
}
