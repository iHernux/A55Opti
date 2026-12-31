package com.ihernux.a55opti.engine

class ProtectionClassifier(
    private val extraProtectedPackages: Set<String> = emptySet()
) {
    private val healthPackages = setOf(
        "com.glucowise.app",
        "com.sec.android.app.shealth"
    )

    private val healthPrefixes = listOf(
        "com.abbott.",
        "com.freestylelibre.",
        "com.sibionics.",
        "com.dexcom.",
        "com.medtronic.",
        "com.lifescan."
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

        if (pkg.isSystem || pkg.isUpdatedSystem) {
            reasons += ProtectionReason.SYSTEM_PACKAGE
        }
        if (pkg.uid < 10_000) {
            reasons += ProtectionReason.CORE_UID
        }
        if (sharedUidCount > 1) {
            reasons += ProtectionReason.SHARED_UID_GROUP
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
        if (pkg.isKeyboard) {
            reasons += ProtectionReason.KEYBOARD_IME
        }
        if (pkg.isWidgetProvider) {
            reasons += ProtectionReason.WIDGET_PROVIDER
        }
        if (pkg.isAccessibilityService) {
            reasons += ProtectionReason.ACCESSIBILITY_SERVICE
        }
        if (pkg.isLauncherOrHome) {
            reasons += ProtectionReason.LAUNCHER_OR_CRITICAL
        }
        if (pkg.isActiveInstall || name in storeAndDownloadPackages) {
            reasons += ProtectionReason.ACTIVE_INSTALL_OR_STORE
        }
        if (name in healthPackages || name in extraProtectedPackages || healthPrefixes.any { name.startsWith(it) }) {
            reasons += ProtectionReason.HEALTH_APP
        }
        if (isCarrierOrTelephony(name, pkg)) {
            reasons += ProtectionReason.CARRIER_OR_TELEPHONY
        }
        if (samsungModulePrefixes.any { name.startsWith(it) }) {
            reasons += ProtectionReason.SAMSUNG_MODULE
        }

        return reasons.distinct()
    }

    private fun isCarrierOrTelephony(lowerName: String, pkg: RawPackageInfo): Boolean {
        if (lowerName == "com.vodafone.selfservis") return true
        if (carrierKeywords.any { lowerName.contains(it) }) return true
        if ((pkg.isSystem || pkg.isUpdatedSystem) && (
                lowerName.contains(".ims") ||
                    lowerName.contains("stk") ||
                    lowerName.contains("ril") ||
                    lowerName.contains("carrier")
                )
        ) {
            return true
        }
        return false
    }
}
