package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionClassifierTest {
    private val classifier = ProtectionClassifier()
    @Test
    fun carrierBoundVodafoneIsProtected() {
        assertTrue(ProtectionReason.CARRIER_OR_TELEPHONY in
            classifier.classify(basePkg("com.vodafone.selfservis"), 1))
    }

    private fun basePkg(
        name: String,
        uid: Int = 10350,
        isSystem: Boolean = false,
        isEnabled: Boolean = true,
        isVmSafeMode: Boolean = false,
        isGame: Boolean = false,
        isKeyboard: Boolean = false,
        isAccessibility: Boolean = false,
        isWidget: Boolean = false,
        isActiveInstall: Boolean = false
    ) = RawPackageInfo(
        packageName = name,
        label = name,
        uid = uid,
        isSystem = isSystem,
        isUpdatedSystem = false,
        isEnabled = isEnabled,
        isVmSafeMode = isVmSafeMode,
        isDebuggable = false,
        isGame = isGame,
        isKeyboard = isKeyboard,
        isAccessibilityService = isAccessibility,
        isWidgetProvider = isWidget,
        isActiveInstall = isActiveInstall,
        isLauncherOrHome = false,
        versionCode = 1L,
        lastUpdateTimeMs = 1L,
        firstInstallTimeMs = 1L,
        hasLaunchIntent = true
    )

    @Test
    fun protectsHealthWidgetGameSamsungAndSystemCategories() {
        assertTrue(ProtectionReason.HEALTH_APP in classifier.classify(basePkg("com.glucowise.app"), 1))
        assertTrue(ProtectionReason.WIDGET_PROVIDER in classifier.classify(basePkg("com.ihernux.glasswidgets", isWidget = true), 1))
        assertTrue(ProtectionReason.GAME in classifier.classify(basePkg("com.hasbro.riskbigscreen", isGame = true), 1))
        assertTrue(ProtectionReason.SAMSUNG_MODULE in classifier.classify(basePkg("com.samsung.android.soundassistant"), 1))
        assertTrue(ProtectionReason.DISABLED in classifier.classify(basePkg("com.sec.kidsplat.kidsbcg", isEnabled = false), 1))
        assertTrue(ProtectionReason.VM_SAFE_MODE in classifier.classify(basePkg("com.example.safe", isVmSafeMode = true), 1))
        assertTrue(ProtectionReason.KEYBOARD_IME in classifier.classify(basePkg("com.example.ime", isKeyboard = true), 1))
        assertTrue(ProtectionReason.ACCESSIBILITY_SERVICE in classifier.classify(basePkg("com.example.a11y", isAccessibility = true), 1))
        assertTrue(ProtectionReason.ACTIVE_INSTALL_OR_STORE in classifier.classify(basePkg("com.android.vending"), 1))
        assertTrue(ProtectionReason.ACTIVE_INSTALL_OR_STORE in classifier.classify(basePkg("com.example.dl", isActiveInstall = true), 1))

        val sharedSystem = classifier.classify(basePkg("com.android.settings", uid = 1000, isSystem = true), sharedUidCount = 85)
        assertTrue(ProtectionReason.SYSTEM_PACKAGE in sharedSystem)
        assertTrue(ProtectionReason.CORE_UID in sharedSystem)
        assertTrue(ProtectionReason.SHARED_UID_GROUP in sharedSystem)
    }

    @Test
    fun ordinaryThirdPartyPackageHasNoProtectionReasons() {
        val reasons = classifier.classify(basePkg("org.example.reader"), sharedUidCount = 1)
        assertEquals(emptyList<ProtectionReason>(), reasons)
    }
}
