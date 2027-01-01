package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionClassifierTest {
    private val classifier = ProtectionClassifier()

    private fun basePkg(
        name: String,
        uid: Int = 10350,
        isSystem: Boolean = false,
        isUpdatedSystem: Boolean = false,
        isEnabled: Boolean = true,
        isVmSafeMode: Boolean = false,
        isDebuggable: Boolean = false,
        isGame: Boolean = false,
        isKeyboard: Boolean = false,
        isAccessibility: Boolean = false,
        isWidget: Boolean = false,
        isActiveInstall: Boolean = false,
        isLauncherOrHome: Boolean = false,
        hasLaunchIntent: Boolean = true
    ) = RawPackageInfo(
        packageName = name,
        label = name,
        uid = uid,
        isSystem = isSystem,
        isUpdatedSystem = isUpdatedSystem,
        isEnabled = isEnabled,
        isVmSafeMode = isVmSafeMode,
        isDebuggable = isDebuggable,
        isGame = isGame,
        isKeyboard = isKeyboard,
        isAccessibilityService = isAccessibility,
        isWidgetProvider = isWidget,
        isActiveInstall = isActiveInstall,
        isLauncherOrHome = isLauncherOrHome,
        versionCode = 1L,
        lastUpdateTimeMs = 1L,
        firstInstallTimeMs = 1L,
        hasLaunchIntent = hasLaunchIntent
    )

    @Test
    fun protectsKnoxCoreSharedUidCriticalTelephonyAndUnsafeStates() {
        assertTrue(ProtectionReason.LAUNCHER_OR_CRITICAL in classifier.classify(basePkg("com.samsung.android.knox.containercore", isSystem = true), 1))
        assertTrue(ProtectionReason.LAUNCHER_OR_CRITICAL in classifier.classify(basePkg("com.samsung.android.rampart", isSystem = true), 1))
        assertTrue(ProtectionReason.LAUNCHER_OR_CRITICAL in classifier.classify(basePkg("com.google.android.gms", isSystem = true), 1))
        assertTrue(ProtectionReason.LAUNCHER_OR_CRITICAL in classifier.classify(basePkg("com.android.systemui", isSystem = true), 1))
        assertTrue(ProtectionReason.LAUNCHER_OR_CRITICAL in classifier.classify(basePkg("org.example.home", isLauncherOrHome = true), 1))
        assertTrue(ProtectionReason.SYSTEM_PACKAGE in classifier.classify(basePkg("com.android.background.sys", isSystem = true, hasLaunchIntent = false), 1))
        assertTrue(ProtectionReason.SAMSUNG_MODULE in classifier.classify(basePkg("com.samsung.android.bgmodule", isSystem = true, hasLaunchIntent = false), 1))
        assertTrue(ProtectionReason.CARRIER_OR_TELEPHONY in classifier.classify(basePkg("com.sec.imsservice", isSystem = true), 1))
        val game = basePkg("com.hasbro.riskbigscreen", isGame = true)
        assertTrue(classifier.classify(game, 1).isEmpty())
        assertTrue(ProtectionReason.DISABLED in classifier.classify(game.copy(isEnabled = false), 1))
        assertTrue(ProtectionReason.SHARED_UID_GROUP in classifier.classify(game, 2))
        assertTrue(ProtectionReason.DISABLED in classifier.classify(basePkg("com.sec.kidsplat.kidsbcg", isEnabled = false), 1))
        assertTrue(ProtectionReason.VM_SAFE_MODE in classifier.classify(basePkg("com.example.safe", isVmSafeMode = true), 1))
        assertTrue(ProtectionReason.DEBUGGABLE in classifier.classify(basePkg("com.example.debug", isDebuggable = true), 1))
        assertTrue(ProtectionReason.KEYBOARD_IME in classifier.classify(basePkg("com.example.ime", isKeyboard = true), 1))
        assertTrue(ProtectionReason.ACCESSIBILITY_SERVICE in classifier.classify(basePkg("com.example.a11y", isAccessibility = true), 1))
        assertTrue(ProtectionReason.ACTIVE_INSTALL_OR_STORE in classifier.classify(basePkg("com.android.vending", isSystem = true), 1))
        assertTrue(ProtectionReason.ACTIVE_INSTALL_OR_STORE in classifier.classify(basePkg("com.example.dl", isActiveInstall = true), 1))

        val sharedSystem = classifier.classify(basePkg("com.android.settings", uid = 1000, isSystem = true), sharedUidCount = 85)
        assertTrue(ProtectionReason.CORE_UID in sharedSystem)
        assertTrue(ProtectionReason.SHARED_UID_GROUP in sharedSystem)
        assertTrue(ProtectionReason.LAUNCHER_OR_CRITICAL in sharedSystem)
    }

    @Test
    fun allowsNormalWidgetsUserAppsAndStandaloneLauncherSystemApps() {
        assertEquals(emptyList<ProtectionReason>(), classifier.classify(basePkg("org.example.reader"), sharedUidCount = 1))
        assertEquals(emptyList<ProtectionReason>(), classifier.classify(basePkg("com.ihernux.glasswidgets", isWidget = true), sharedUidCount = 1))
        assertEquals(emptyList<ProtectionReason>(), classifier.classify(basePkg("com.vodafone.selfservis"), sharedUidCount = 1))
        assertEquals(emptyList<ProtectionReason>(), classifier.classify(basePkg("com.glucowise.app", isDebuggable = false), sharedUidCount = 1))
        assertEquals(
            emptyList<ProtectionReason>(),
            classifier.classify(
                basePkg("com.android.chrome", uid = 10259, isSystem = true, isUpdatedSystem = true, hasLaunchIntent = true),
                sharedUidCount = 1
            )
        )
        assertEquals(
            emptyList<ProtectionReason>(),
            classifier.classify(
                basePkg("com.sec.android.gallery3d", uid = 10120, isSystem = true, isUpdatedSystem = true, hasLaunchIntent = true),
                sharedUidCount = 1
            )
        )
    }
}
