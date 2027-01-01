package com.ihernux.a55opti.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import com.ihernux.a55opti.engine.WorkProgress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ihernux.a55opti.collector.AppLanguagePrefs
import com.ihernux.a55opti.collector.AutoBlockerHelper
import com.ihernux.a55opti.collector.AutoBlockerState
import com.ihernux.a55opti.collector.PostRebootAutoBlocker
import com.ihernux.a55opti.collector.ShizukuStatus
import com.ihernux.a55opti.data.A55OptiRepository
import com.ihernux.a55opti.data.ScanPhase
import com.ihernux.a55opti.data.StoredMeasurement
import com.ihernux.a55opti.engine.AccessMode
import com.ihernux.a55opti.engine.AnalysisReport
import com.ihernux.a55opti.engine.AppLanguageMode
import com.ihernux.a55opti.engine.AppLocale
import com.ihernux.a55opti.engine.DecisionOutcome
import com.ihernux.a55opti.engine.DecisionRecord
import com.ihernux.a55opti.engine.MeasurementJsonParser
import com.ihernux.a55opti.engine.MeasurementVerdict
import com.ihernux.a55opti.engine.OptimizationEngine
import com.ihernux.a55opti.engine.OptimizationMode
import com.ihernux.a55opti.engine.OptimizationProgress
import com.ihernux.a55opti.engine.OptimizationSummary
import com.ihernux.a55opti.engine.PackageOptOutcome
import com.ihernux.a55opti.engine.RebootAdvice
import com.ihernux.a55opti.engine.RebootAdvisor
import com.ihernux.a55opti.engine.RebootVerdict
import com.ihernux.a55opti.engine.SharedUidGroupSummary
import com.ihernux.a55opti.ui.components.OptiCard
import com.ihernux.a55opti.ui.components.OptiFloatingBottomBar
import com.ihernux.a55opti.ui.components.OptiLanguagePill
import com.ihernux.a55opti.ui.components.OptiNavItem
import com.ihernux.a55opti.ui.components.OptiPrecisionRing
import com.ihernux.a55opti.ui.components.OptiPrimaryButton
import com.ihernux.a55opti.ui.components.OptiSearchBar
import com.ihernux.a55opti.ui.components.OptiSecondaryButton
import com.ihernux.a55opti.ui.components.OptiSwitch
import com.ihernux.a55opti.ui.theme.A55OptiTheme
import com.ihernux.a55opti.ui.theme.LocalOptiDarkTheme
import com.ihernux.a55opti.ui.theme.LocalOptiPalette
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val REQ_SHIZUKU = 4550
private val NAV_BOTTOM_CLEARANCE = 104.dp

class MainActivity : ComponentActivity() {
    private lateinit var repository: A55OptiRepository
    private var refreshTick by mutableIntStateOf(0)

    private val binderListener = Shizuku.OnBinderReceivedListener { refreshTick++ }
    private val binderDied = Shizuku.OnBinderDeadListener { refreshTick++ }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
        if (requestCode == REQ_SHIZUKU) {
            refreshTick++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AppLanguagePrefs.sync(this)
        repository = A55OptiRepository(this)
        handleAutoBlockerIntent(intent)
        try {
            Shizuku.addRequestPermissionResultListener(permissionListener)
            Shizuku.addBinderReceivedListenerSticky(binderListener)
            Shizuku.addBinderDeadListener(binderDied)
        } catch (_: Throwable) {
            // Shizuku may not be installed.
        }

        setContent {
            A55OptiTheme {
                A55OptiApp(
                    repository = repository,
                    refreshKey = refreshTick,
                    onOpenUsageAccess = {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    },
                    onRequestShizuku = {
                        repository.shizukuBridge.requestPermission(REQ_SHIZUKU)
                    },
                    onOpenAutoBlocker = {
                        AutoBlockerHelper.openAutoBlockerSettings(this)
                    },
                    onPrepareWirelessShizuku = {
                        val wifiOn = AutoBlockerHelper.isWifiOn(this)
                        if (wifiOn && AutoBlockerHelper.canToggleWirelessAdb(this)) {
                            AutoBlockerHelper.prepare(this)
                        }
                        if (!AutoBlockerHelper.openShizukuApp(this)) AutoBlockerHelper.restore(this)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutoBlockerIntent(intent)
    }

    private fun handleAutoBlockerIntent(targetIntent: Intent?) {
        if (targetIntent?.getBooleanExtra(PostRebootAutoBlocker.EXTRA_OPEN_AUTO_BLOCKER, false) == true) {
            targetIntent.removeExtra(PostRebootAutoBlocker.EXTRA_OPEN_AUTO_BLOCKER)
            PostRebootAutoBlocker.clearPending(this)
            AutoBlockerHelper.openAutoBlockerSettings(this)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick++
    }

    override fun onDestroy() {
        if (isFinishing) AutoBlockerHelper.restore(this)
        try {
            Shizuku.removeRequestPermissionResultListener(permissionListener)
            Shizuku.removeBinderReceivedListener(binderListener)
            Shizuku.removeBinderDeadListener(binderDied)
        } catch (_: Throwable) {
            // Ignore cleanup failure.
        }
        super.onDestroy()
    }
}

private enum class AppTab(val titleTr: String, val titleEn: String, val icon: ImageVector) {
    OPTIMIZE("Optimize", "Optimize", OptiIcons.Bolt),
    APPS("Uygulamalar", "Apps", OptiIcons.Apps),
    MEASURE("Ölçüm", "Measure", OptiIcons.Pulse);

    fun title(isTr: Boolean): String = if (isTr) titleTr else titleEn
}

private enum class AppFilter(
    val labelTr: String,
    val labelEn: String,
    val descriptionTr: String,
    val descriptionEn: String
) {
    ALL(
        "Tümü", "All",
        "Cihazdaki tüm kurulu sistem ve üçüncü taraf paketler.",
        "All installed system and third-party packages on this device."
    ),
    CANDIDATE(
        "Aday", "Candidates",
        "Kullanım eşiğini geçen verify veya kurulum profilli uygulamalar.",
        "Verify and install-profile apps meeting usage thresholds."
    ),
    SPLIT_VERIFY(
        "Split verify", "Split verify",
        "Ana APK derli (speed-profile), ancak ek bir alt modül (split) verify kalmış.",
        "Base APK is compiled (speed-profile), but an extra split module remains verify."
    ),
    ALREADY_OPTIMIZED(
        "Derli", "Compiled",
        "Zaten speed-profile/speed durumunda; tekrar derlemek fayda sağlamaz.",
        "Already compiled with speed-profile/speed; recompiling gives no benefit."
    ),
    LOW_USAGE(
        "Düşük", "Low use",
        "Verify durumda ama son 14 günde neredeyse hiç açılmamış paketler.",
        "In verify state, but barely opened in the last 14 days."
    ),
    PROTECTED(
        "Korunan", "Protected",
        "Knox, çekirdek sistem, ortak UID, GMS, başlatıcı, oyun, klavye, şebeke veya hata ayıklama paketleri; dokunulmaz.",
        "Knox, core system, shared UID, GMS, launcher, games, IMEs, telephony, or debuggable packages; never touched."
    ),
    SHARED_UID(
        "Ortak UID", "Shared UID",
        "Aynı Linux kimliğini paylaşan sistem grupları; tekil müdahale risklidir.",
        "System groups sharing the same Linux UID; individual changes are risky."
    );

    fun label(isTr: Boolean): String = if (isTr) labelTr else labelEn
    fun description(isTr: Boolean): String = if (isTr) descriptionTr else descriptionEn
}

private fun formatTemp(tempC: Double, isTr: Boolean): String {
    val locale = if (isTr) Locale.forLanguageTag("tr-TR") else Locale.US
    return String.format(locale, "%.1f°C", tempC)
}

private fun formatPct(pct: Double, isTr: Boolean): String {
    val locale = if (isTr) Locale.forLanguageTag("tr-TR") else Locale.US
    val num = String.format(locale, "%.2f", pct)
    return if (isTr) "%$num jank" else "$num% jank"
}

private fun formatInt(value: Int, isTr: Boolean): String =
    if (isTr) value.toString() else String.format(Locale.US, "%,d", value)

@Composable
private fun A55OptiApp(
    repository: A55OptiRepository,
    refreshKey: Int,
    onOpenUsageAccess: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenAutoBlocker: () -> Unit,
    onPrepareWirelessShizuku: () -> Unit
) {
    val palette = LocalOptiPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hazeState = rememberHazeState()

    var langMode by remember { mutableStateOf(AppLanguagePrefs.sync(context)) }
    val isTr = remember(langMode, refreshKey) { AppLocale.isTurkish() }

    var activeTab by remember { mutableStateOf(AppTab.OPTIMIZE) }
    var report by remember { mutableStateOf<AnalysisReport?>(null) }
    var measurements by remember { mutableStateOf<List<StoredMeasurement>>(emptyList()) }
    var dbSizeBytes by remember { mutableStateOf(0L) }

    var isBusy by remember { mutableStateOf(false) }
    var scanPhase by remember { mutableStateOf<ScanPhase?>(null) }
    var progress by remember { mutableStateOf<OptimizationProgress?>(null) }
    var lastSummary by remember { mutableStateOf<OptimizationSummary?>(null) }
    var statusNote by remember { mutableStateOf<String?>(null) }
    var returnToAutoBlockerAfter by remember { mutableStateOf(true) }
    var showMaintenanceDialog by remember { mutableStateOf(false) }
    var showRebootDialog by remember { mutableStateOf(false) }
    var pendingAutoBlockerAfterReboot by remember {
        mutableStateOf(PostRebootAutoBlocker.isPending(context))
    }
    var initialScanStarted by remember { mutableStateOf(false) }
    var lastShizukuReady by remember { mutableStateOf(false) }
    var lastUsageGranted by remember { mutableStateOf(false) }

    val usageGranted = remember(refreshKey) { repository.hasUsageAccess() }
    val shizukuStatus = remember(refreshKey) { repository.shizukuStatus() }
    val canToggleWirelessAdb = remember(refreshKey) { AutoBlockerHelper.canToggleWirelessAdb(context) }
    val autoBlockerState = remember(refreshKey, report) {
        AutoBlockerHelper.readState(context, report?.meta?.autoBlockerRawState)
    }
    val rebootAdvice = remember(report, lastSummary, isTr) {
        RebootAdvisor.evaluate(
            hw = report?.meta?.hardwareHealth,
            systemUiGfx = report?.meta?.systemUiGfx,
            bgDexoptRan = lastSummary?.bgDexoptRan == true,
            isTr = isTr
        )
    }

    fun executeRebootNow() {
        scope.launch {
            if (returnToAutoBlockerAfter) {
                PostRebootAutoBlocker.setPending(context, true)
                pendingAutoBlockerAfterReboot = true
            }
            statusNote = AppLocale.t(isTr, "Yeniden başlatma başlatılıyor...", "Initiating reboot...")
            val ok = repository.rebootDevice()
            if (!ok) {
                PostRebootAutoBlocker.clearPending(context)
                pendingAutoBlockerAfterReboot = false
                statusNote = AppLocale.t(
                    isTr,
                    "Yeniden başlatma başarısız oldu; Shizuku iznini kontrol et.",
                    "Reboot failed; check Shizuku permission."
                )
            }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        executeRebootNow()
    }

    LaunchedEffect(refreshKey) {
        pendingAutoBlockerAfterReboot = PostRebootAutoBlocker.isPending(context)
    }

    fun runScanOnly() {
        if (isBusy) return
        isBusy = true
        scope.launch {
            progress = null
            lastSummary = null
            scanPhase = ScanPhase.PACKAGES
            statusNote = null
            try {
                val scanned = repository.runReadOnlyScan { phase ->
                    scanPhase = phase
                }
                report = scanned
                dbSizeBytes = repository.databaseSizeBytes()
                statusNote = when {
                    scanned.meta.accessMode != AccessMode.SHIZUKU_READ_ONLY -> AppLocale.t(
                        isTr,
                        "Normal mod · ${scanned.totalPackages} paket tarandı (${scanned.meta.scanDurationMs} ms). ART için Shizuku gerekli.",
                        "Normal mode · ${scanned.totalPackages} packages scanned (${scanned.meta.scanDurationMs} ms). Shizuku required for ART."
                    )
                    !scanned.meta.usageAccessGranted -> AppLocale.t(isTr,
                        "Kullanım erişimi eksik. Aday değerlendirmesi yapılamadı.",
                        "Usage access missing. Candidates could not be evaluated.")
                    scanned.candidateCount > 0 -> AppLocale.t(
                        isTr,
                        "${scanned.candidateCount} aday bulundu (${scanned.meta.scanDurationMs} ms). Optimize etmek için dokun.",
                        "${scanned.candidateCount} candidates found (${scanned.meta.scanDurationMs} ms). Tap to optimize."
                    )
                    else -> AppLocale.t(
                        isTr,
                        "${scanned.totalPackages} paket tarandı · ${scanned.verifyTotal} verify · seçici derleme adayı yok.",
                        "${scanned.totalPackages} packages scanned · ${scanned.verifyTotal} verify · no selective candidates."
                    )
                }
            } catch (e: Throwable) {
                statusNote = "${AppLocale.t(isTr, "Hata", "Error")}: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                if (!AutoBlockerHelper.restore(context)) statusNote += " Kablosuz hata ayıklamayı kapat."
                scanPhase = null
                isBusy = false
            }
        }
    }

    fun runOptimizeOnly(mode: OptimizationMode, runBgDexopt: Boolean) {
        if (isBusy) return
        isBusy = true
        scope.launch {
            lastSummary = null
            progress = null
            try {
                val current = checkNotNull(report) { AppLocale.t(isTr, "Önce tara.", "Scan first.") }
                val targets = OptimizationEngine.selectTargets(current, mode)
                if (current.meta.accessMode == AccessMode.SHIZUKU_READ_ONLY && (targets.isNotEmpty() || runBgDexopt)) {
                    statusNote = AppLocale.t(
                        isTr,
                        "${targets.size} uygulama kontrol ediliyor...",
                        "Checking ${targets.size} apps..."
                    )
                    val summary = repository.runControlledOptimization(
                        report = current,
                        mode = mode,
                        runBgDexopt = runBgDexopt,
                        onProgress = { progress = it }
                    )
                    lastSummary = summary
                    scanPhase = ScanPhase.PACKAGES
                    val refreshed = repository.runReadOnlyScan { phase -> scanPhase = phase }
                    scanPhase = null
                    report = refreshed
                    dbSizeBytes = repository.databaseSizeBytes()
                    val failures = summary.items.count { it.outcome == PackageOptOutcome.FAILED }
                    val seconds = summary.totalDurationMs / 1000.0
                    val counts = AppLocale.t(isTr,
                        "${summary.verifiedCompiled} derlendi · ${summary.noTransitionCount} değişmedi · $failures hata",
                        "${summary.verifiedCompiled} compiled · ${summary.noTransitionCount} unchanged · $failures failed")
                    val reason = when {
                        summary.stoppedByThermal -> AppLocale.t(isTr, "Isı yüksek veya ölçüm eksik. ", "High or missing temperature. ")
                        runBgDexopt && !summary.bgDexoptRan -> AppLocale.t(isTr, "Android bakımı tamamlanmadı. ", "Android maintenance unconfirmed. ")
                        summary.bgDexoptRan -> AppLocale.t(isTr, "Android bakımı tamamlandı. ", "Android maintenance finished. ")
                        else -> ""
                    }
                    statusNote = reason + counts + " · %.1f s".format(seconds)
                    if (returnToAutoBlockerAfter && !summary.stoppedByThermal && failures == 0 && (!runBgDexopt || summary.bgDexoptRan)) {
                        onOpenAutoBlocker()
                    }
                } else {
                    statusNote = if (current.meta.accessMode != AccessMode.SHIZUKU_READ_ONLY) {
                        AppLocale.t(
                            isTr,
                            "Derleme için Shizuku gerekli.",
                            "Shizuku required to compile."
                        )
                    } else {
                        AppLocale.t(
                            isTr,
                            "Optimize edilecek aday yok.",
                            "No eligible candidates to optimize."
                        )
                    }
                }
            } catch (e: Throwable) {
                statusNote = "${AppLocale.t(isTr, "Hata", "Error")}: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                if (!AutoBlockerHelper.restore(context)) statusNote += " Kablosuz hata ayıklamayı kapat."
                scanPhase = null
                progress = null
                isBusy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        report = repository.loadLatestReport()
        measurements = repository.loadMeasurements()
        dbSizeBytes = repository.databaseSizeBytes()
        lastShizukuReady = (shizukuStatus == ShizukuStatus.Ready)
        lastUsageGranted = usageGranted
        initialScanStarted = true
        runScanOnly()
    }

    LaunchedEffect(shizukuStatus, usageGranted, initialScanStarted, isBusy) {
        if (!initialScanStarted || isBusy) return@LaunchedEffect
        val nowShizuku = (shizukuStatus == ShizukuStatus.Ready)
        val changed = nowShizuku != lastShizukuReady || usageGranted != lastUsageGranted
        lastShizukuReady = nowShizuku
        lastUsageGranted = usageGranted
        if (changed) runScanOnly()
    }

    if (showRebootDialog) {
        AlertDialog(
            onDismissRequest = { showRebootDialog = false },
            containerColor = palette.tier1Mid,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSecondary,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    AppLocale.t(isTr, "Yeniden Başlatma Önerisi", "Reboot Advisor"),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(rebootAdvice.summaryTr, style = MaterialTheme.typography.bodySmall, color = palette.ink)
                    Text(
                        AppLocale.t(
                            isTr,
                            "Yeniden başlattıktan sonra Android 17 arka plandan otomatik açılmaya izin vermez; kilit açılınca gelen tek dokunuşluk bildirim (veya uygulama içi üst kart) seni doğrudan Otomatik Engelleyiciye götürür.",
                            "Android 17 blocks silent background launches after boot; once unlocked, a one-tap notification (or in-app top banner) takes you straight to Auto Blocker."
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                DialogActions(
                    dismiss = AppLocale.t(isTr, "Oto Engelleyici", "Auto Blocker"),
                    confirm = AppLocale.t(isTr, "Yeniden Başlat", "Reboot Now"),
                    onDismiss = { showRebootDialog = false; onOpenAutoBlocker() },
                    onConfirm = {
                        showRebootDialog = false
                        if (returnToAutoBlockerAfter &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !PostRebootAutoBlocker.hasNotificationPermission(context)
                        ) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else executeRebootNow()
                    }
                )
            }
        )
    }

    var showPolicy by remember { mutableStateOf(false) }
    if (showPolicy) PolicyDialog(repository.settings, isTr, { showPolicy = false }) {
        showPolicy = false
        runScanOnly()
    }
    if (showMaintenanceDialog) {
        val maintenanceTargets = report?.let {
            OptimizationEngine.selectTargets(it, OptimizationMode.UPDATE_MAINTENANCE).size
        } ?: 0
        AlertDialog(
            onDismissRequest = { showMaintenanceDialog = false },
            containerColor = palette.tier1Mid,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSecondary,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    AppLocale.t(isTr, "Güncelleme Bakımı", "Update Maintenance"),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        AppLocale.t(
                            isTr,
                            "Yalnızca kullanım eşiğini geçen adayları ($maintenanceTargets aday) speed-profile ile derler. Knox, çekirdek sistem, ortak UID, GMS, başlatıcı ve oyunlara dokunmaz; 40 °C’de veya sıcaklık okunamazsa durur.",
                            "Compiles only usage-qualified apps ($maintenanceTargets candidates) with speed-profile. Skips Knox, core system, shared UID, GMS, launcher, and games; stops at 40 °C or when temperature is unavailable."
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )

                }
            },
            confirmButton = {
                val allowed = maintenanceTargets > 0
                DialogActions(
                    dismiss = AppLocale.t(isTr, "Vazgeç", "Cancel"),
                    confirm = if (allowed) AppLocale.t(isTr, "Başlat", "Start")
                        else AppLocale.t(isTr, "Aday yok", "No targets"),
                    enabled = allowed,
                    onDismiss = { showMaintenanceDialog = false },
                    onConfirm = {
                        showMaintenanceDialog = false
                        runOptimizeOnly(OptimizationMode.UPDATE_MAINTENANCE, false)
                    }
                )
            }
        )
    }

    val navItems = remember(isTr) { AppTab.entries.map { OptiNavItem(it.title(isTr), it.icon) } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .statusBarsPadding()
        ) {
            when (activeTab) {
                AppTab.OPTIMIZE -> OptimizeScreen(
                    isTr = isTr,
                    report = report,
                    rebootAdvice = rebootAdvice,
                    pendingAutoBlockerAfterReboot = pendingAutoBlockerAfterReboot,
                    onResolvePendingAutoBlocker = {
                        PostRebootAutoBlocker.clearPending(context)
                        pendingAutoBlockerAfterReboot = false
                        onOpenAutoBlocker()
                    },
                    usageGranted = usageGranted,
                    shizukuStatus = shizukuStatus,
                    autoBlockerState = autoBlockerState,
                    canToggleWirelessAdb = canToggleWirelessAdb,
                    isBusy = isBusy,
                    scanPhase = scanPhase,
                    progress = progress,
                    lastSummary = lastSummary,
                    statusNote = statusNote,
                    returnToAutoBlocker = returnToAutoBlockerAfter,
                    onToggleReturnAutoBlocker = { returnToAutoBlockerAfter = it },
                    onOpenAutoBlocker = onOpenAutoBlocker,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onRequestShizuku = onRequestShizuku,
                    onPrepareWirelessShizuku = onPrepareWirelessShizuku,
                    onOptimizeCandidates = { runOptimizeOnly(OptimizationMode.SELECTIVE_FAST, false) },
                    onRescan = { runScanOnly() },
                    onSettings = { showPolicy = true },
                    onOpenMaintenance = { showMaintenanceDialog = true },
                    onOpenRebootDialog = { showRebootDialog = true },
                    onOpenAllApps = { activeTab = AppTab.APPS }
                )
                AppTab.APPS -> AppsScreen(isTr = isTr, report = report)
                AppTab.MEASURE -> MeasureScreen(
                    isTr = isTr,
                    langMode = langMode,
                    onSelectLanguage = { newMode ->
                        AppLanguagePrefs.save(context, newMode)
                        langMode = newMode
                        statusNote = null
                    },
                    report = report,
                    rebootAdvice = rebootAdvice,
                    dbSizeBytes = dbSizeBytes,
                    measurements = measurements,
                    busy = isBusy,
                    onMeasure = { name ->
                        val current = report
                        if (!isBusy && current != null) {
                            isBusy = true
                            scope.launch {
                                try {
                                    statusNote = "$name · A-B-A"
                                    val result = repository.measure(current, name)
                                    measurements = repository.loadMeasurements()
                                    statusNote = "$name · " + result.verdict.label(isTr)
                                } catch (e: Exception) {
                                    statusNote = "A-B-A · " + e.message
                                } finally {
                                    runCatching { repository.runReadOnlyScan { } }.onSuccess { report = it }
                                    if (!AutoBlockerHelper.restore(context)) statusNote += " Kablosuz hata ayıklamayı kapat."
                                    isBusy = false
                                }
                            }
                        }
                    },
                    onImportJson = submit@{ raw ->
                        if (isBusy) return@submit
                        isBusy = true
                        scope.launch {
                            try {
                                val eval = repository.importMeasurementJson(raw)
                                measurements = repository.loadMeasurements()
                                if (eval.shouldTriggerCooldown) report = repository.runReadOnlyScan()
                                statusNote = "${eval.packageName}: ${eval.verdict.label(isTr)}"
                            } catch (e: Throwable) {
                                statusNote = "${AppLocale.t(isTr, "JSON hatası", "JSON error")}: ${e.message ?: e.javaClass.simpleName}"
                            } finally {
                                isBusy = false
                            }
                        }
                    },
                    feedbackMessage = statusNote
                )
            }
        }

        OptiFloatingBottomBar(
            items = navItems,
            selectedIndex = activeTab.ordinal,
            onSelect = { idx -> activeTab = AppTab.entries[idx] },
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun OptimizeScreen(
    isTr: Boolean,
    report: AnalysisReport?,
    rebootAdvice: RebootAdvice,
    pendingAutoBlockerAfterReboot: Boolean,
    onResolvePendingAutoBlocker: () -> Unit,
    usageGranted: Boolean,
    shizukuStatus: ShizukuStatus,
    autoBlockerState: AutoBlockerState,
    canToggleWirelessAdb: Boolean,
    isBusy: Boolean,
    scanPhase: ScanPhase?,
    progress: OptimizationProgress?,
    lastSummary: OptimizationSummary?,
    statusNote: String?,
    returnToAutoBlocker: Boolean,
    onToggleReturnAutoBlocker: (Boolean) -> Unit,
    onOpenAutoBlocker: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onRequestShizuku: () -> Unit,
    onPrepareWirelessShizuku: () -> Unit,
    onOptimizeCandidates: () -> Unit,
    onRescan: () -> Unit,
    onSettings: () -> Unit,
    onOpenMaintenance: () -> Unit,
    onOpenRebootDialog: () -> Unit,
    onOpenAllApps: () -> Unit
) {
    val palette = LocalOptiPalette.current
    val isNormalOnly = report?.meta?.accessMode == AccessMode.NORMAL_ONLY

    val work = when {
        scanPhase != null -> scanPhase.work
        progress?.currentPackage != null && progress.totalCount > 0 ->
            WorkProgress(progress.completed.size, progress.totalCount)
        else -> null
    }
    val ringFraction = when {
        isBusy -> work?.fraction
        report == null -> 0f
        else -> 1f
    }
    val caption = when {
        scanPhase != null -> scanPhase.label(isTr)
        progress?.currentPackage != null -> progress.currentLabel ?: progress.currentPackage
        progress != null -> AppLocale.t(isTr, "Android bakımı sürüyor…", "Android maintenance in progress…")
        isBusy -> AppLocale.t(isTr, "Hazırlanıyor…", "Preparing…")
        else -> statusNote
    }
    val ringColor = when {
        progress != null || scanPhase != null || isBusy -> palette.blue
        isNormalOnly -> palette.blue
        report?.isHealthyNoOp == true -> palette.green
        autoBlockerState == AutoBlockerState.ENABLED -> palette.amber
        report != null && report.candidateCount > 0 -> palette.amber
        else -> palette.blue
    }
    val previewApps = remember(report) {
        if (report == null) {
            emptyList()
        } else {
            val candidates = report.decisions.filter { it.outcome == DecisionOutcome.CANDIDATE }
            val splitVerify = report.decisions.filter { it.hasVerifySplit && it.outcome != DecisionOutcome.CANDIDATE }
            val heavyOptimized = report.decisions
                .filter { it.outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED && !it.hasVerifySplit }
                .sortedByDescending { it.foregroundMs14d }
            (candidates + splitVerify + heavyOptimized).distinctBy { it.packageName }.take(5)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = NAV_BOTTOM_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Auto Blocker status pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("A55Opti", style = MaterialTheme.typography.titleLarge, color = palette.ink)
                    Text(
                        "Galaxy A55 · One UI 9",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
                val isAbOn = autoBlockerState == AutoBlockerState.ENABLED
                val dotColor = when (autoBlockerState) {
                    AutoBlockerState.ENABLED -> palette.amber
                    AutoBlockerState.DISABLED -> palette.green
                    AutoBlockerState.UNKNOWN -> palette.inkMuted
                }
                val pillLabel = when (autoBlockerState) {
                    AutoBlockerState.ENABLED -> AppLocale.t(isTr, "Engelleyici: Açık", "Auto Blocker: On")
                    AutoBlockerState.DISABLED -> AppLocale.t(isTr, "Engelleyici: Kapalı", "Auto Blocker: Off")
                    AutoBlockerState.UNKNOWN -> AppLocale.t(isTr, "Engelleyici", "Auto Blocker")
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isAbOn) palette.amberSoft else palette.surfaceMid)
                        .border(
                            0.75.dp,
                            if (isAbOn) palette.amber.copy(alpha = 0.45f) else palette.hairline,
                            CircleShape
                        )
                        .clickable { onOpenAutoBlocker() }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isAbOn) palette.amber else palette.ink
                    )
                }
            }
        }

        // Post-reboot pending Auto Blocker banner
        if (pendingAutoBlockerAfterReboot) {
            item {
                OptiCard(tintColor = palette.amber) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onResolvePendingAutoBlocker() }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                AppLocale.t(isTr, "Yeniden başlatma tamamlandı", "Reboot complete"),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.amber
                            )
                            Text(
                                AppLocale.t(
                                    isTr,
                                    "Otomatik Engelleyiciyi geri açmak için dokun.",
                                    "Tap to re-enable Auto Blocker."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                        StatusPill(AppLocale.t(isTr, "Aç", "Open"), palette.amber, palette.amberSoft)
                    }
                }
            }
        }

        // Hero Card: Precision Dial + Tabular Metric Strip
        item {
            OptiCard(tier1 = true) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    OptiPrecisionRing(
                        fraction = ringFraction,
                        accentColor = ringColor,
                        size = 196.dp
                    ) {
                        val headline = when {
                            work != null -> if (isTr) "%${work.percent}" else "${work.percent}%"
                            isBusy -> AppLocale.t(isTr, "Bekle", "Working")
                            report == null -> AppLocale.t(isTr, "Hazır", "Ready")
                            isNormalOnly -> AppLocale.t(isTr, "Kısıtlı", "Limited")
                            !report.meta.usageAccessGranted -> AppLocale.t(isTr, "Eksik", "Limited")
                            else -> AppLocale.t(isTr, "${report.candidateCount} aday", "${report.candidateCount} eligible")
                        }
                        val subline = when {
                            work != null && scanPhase != null -> AppLocale.t(isTr, "Paket taraması", "Package scan")
                            work != null -> "${work.completed} / ${work.total}"
                            scanPhase != null -> AppLocale.t(isTr, "Taranıyor", "Scanning")
                            isBusy -> AppLocale.t(isTr, "İşleniyor", "Processing")
                            report == null -> AppLocale.t(isTr, "Tarama bekliyor", "Ready to scan")
                            else -> AppLocale.t(isTr, "${report.totalPackages} paket", "${report.totalPackages} packages")
                        }
                        Column(
                            modifier = Modifier.width(122.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (scanPhase == null && progress?.currentPackage != null) {
                                OriginalAppIcon(packageName = progress.currentPackage,
                                    label = progress.currentLabel ?: progress.currentPackage, size = 32.dp, cornerRadius = 9.dp)
                            }
                            FitLabel(headline, 35, 31, palette.ink)
                            FitLabel(subline, 20, 14, palette.inkSecondary)
                        }
                    }
                    if (caption != null) {
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    } else {
                        Spacer(Modifier.height(18.dp))
                    }

                    HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, start = 12.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeroMetricCell(
                            label = AppLocale.t(isTr, "Derli", "Compiled"),
                            value = if (report == null || isNormalOnly) "--" else report.speedProfileTotal.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        Box(Modifier.width(0.75.dp).height(26.dp).background(palette.hairline))
                        HeroMetricCell(
                            label = AppLocale.t(isTr, "Aday", "Candidates"),
                            value = if (report == null || isNormalOnly) "--" else report.candidateCount.toString(),
                            valueColor = if (!isNormalOnly && (report?.candidateCount ?: 0) > 0) palette.amber else palette.ink,
                            modifier = Modifier.weight(1f)
                        )
                        Box(Modifier.width(0.75.dp).height(26.dp).background(palette.hairline))
                        HeroMetricCell(
                            label = AppLocale.t(isTr, "Sıcaklık", "Temp"),
                            value = report?.meta?.batteryTempC?.let { formatTemp(it, isTr) } ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        report?.meta?.thermalStatus?.let { level ->
            if (level >= android.os.PowerManager.THERMAL_STATUS_SEVERE) {
                item {
                    Text(AppLocale.t(isTr, "Termal durum $level · Ciddi ısı, derleme durdu.",
                        "Thermal level $level · Severe heat, compilation paused."), color = palette.red)
                }
            }
        }

        // Primary CTA + 2-column secondary actions
        item {
            val count = report?.candidateCount ?: 0
            val ready = shizukuStatus == ShizukuStatus.Ready
            val scannedArt = report?.meta?.accessMode == AccessMode.SHIZUKU_READ_ONLY
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OptiSecondaryButton(
                    text = if (isBusy && scanPhase != null) AppLocale.t(isTr, "Taranıyor…", "Scanning…")
                        else AppLocale.t(isTr, "Uygulamaları Tara", "Scan Apps"),
                    onClick = onRescan,
                    enabled = !isBusy,
                    leadingIcon = OptiIcons.Pulse,
                    modifier = Modifier.fillMaxWidth()
                )
                OptiPrimaryButton(
                    text = when {
                        progress != null && isBusy -> AppLocale.t(isTr, "Optimize ediliyor…", "Optimizing…")
                        !scannedArt || !ready -> AppLocale.t(isTr, "Optimize Et", "Optimize")
                        count == 0 -> AppLocale.t(isTr, "Optimize Et · 0 aday", "Optimize · 0 eligible")
                        else -> AppLocale.t(isTr, "Optimize Et · $count aday", "Optimize · $count eligible")
                    },
                    onClick = onOptimizeCandidates,
                    enabled = !isBusy && ready && scannedArt && usageGranted && count > 0,
                    leadingIcon = OptiIcons.Bolt
                )
                OptiSecondaryButton(
                    text = AppLocale.t(isTr, "Ayarlar", "Settings"),
                    onClick = onSettings, enabled = !isBusy, leadingIcon = OptiIcons.Wrench,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!ready) {
                    val needsPermission = shizukuStatus is ShizukuStatus.PermissionRequired
                    OptiSecondaryButton(
                        text = if (needsPermission) AppLocale.t(isTr, "Shizuku İzni Ver", "Allow Shizuku")
                            else AppLocale.t(isTr, "Shizuku'yu Başlat", "Start Shizuku"),
                        onClick = if (needsPermission) onRequestShizuku else onPrepareWirelessShizuku,
                        enabled = !isBusy,
                        leadingIcon = OptiIcons.Shield,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OptiSecondaryButton(
                        text = AppLocale.t(isTr, "Güncelleme Bakımı", "Maintenance"),
                        onClick = onOpenMaintenance,
                        enabled = !isBusy && ready && scannedArt && usageGranted,
                        leadingIcon = OptiIcons.Wrench,
                        modifier = Modifier.weight(1f)
                    )
                    OptiSecondaryButton(
                        text = AppLocale.t(isTr, "Oto Engelleyici", "Auto Blocker"),
                        onClick = onOpenAutoBlocker,
                        leadingIcon = OptiIcons.Shield,
                        highlightAmber = autoBlockerState == AutoBlockerState.ENABLED,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Compact Auto Blocker post-run card
        item {
            OptiCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            AppLocale.t(isTr, "İş bitince Oto Engelleyiciye git", "Return to Auto Blocker after"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.ink
                        )
                        Text(
                            AppLocale.t(
                                isTr,
                                "Bitince güvenlik ayarına yönlendirir",
                                "Opens security settings when finished"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                    }
                    OptiSwitch(
                        checked = returnToAutoBlocker,
                        onCheckedChange = onToggleReturnAutoBlocker
                    )
                }
            }
        }

        // Hardware-driven Reboot Advisor Card
        if (report?.meta?.hardwareHealth != null) {
            item {
                val (pillColor, pillBg) = when (rebootAdvice.verdict) {
                    RebootVerdict.RECOMMENDED -> palette.amber to palette.amberSoft
                    RebootVerdict.OPTIONAL -> palette.blue to palette.blue.copy(alpha = 0.16f)
                    RebootVerdict.NOT_NEEDED -> palette.green to palette.greenSoft
                }
                OptiCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                AppLocale.t(isTr, "Yeniden Başlatma Önerisi", "Reboot Advisor"),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            StatusPill(rebootAdvice.verdict.label(isTr), pillColor, pillBg)
                        }
                        Text(
                            rebootAdvice.summaryTr,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        if (rebootAdvice.verdict != RebootVerdict.NOT_NEEDED && shizukuStatus == ShizukuStatus.Ready) {
                            OptiSecondaryButton(
                                text = AppLocale.t(isTr, "Yeniden Başlat", "Reboot Now"),
                                onClick = onOpenRebootDialog,
                                highlightAmber = rebootAdvice.verdict == RebootVerdict.RECOMMENDED,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Permissions / Connection card (only when needed)
        if (!usageGranted || shizukuStatus != ShizukuStatus.Ready) {
            item {
                OptiCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            AppLocale.t(isTr, "Bağlantı ve İzinler", "Access & Permissions"),
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.ink
                        )
                        if (!usageGranted) {
                            ActionRow(
                                title = AppLocale.t(isTr, "Kullanım Erişimi", "Usage Access"),
                                subtitle = AppLocale.t(isTr, "14 günlük ön plan süresini okur", "Reads 14-day foreground usage"),
                                actionLabel = AppLocale.t(isTr, "Aç", "Open"),
                                onClick = onOpenUsageAccess
                            )
                        }
                        if (shizukuStatus != ShizukuStatus.Ready) {
                            if (!usageGranted) HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)
                            val title = if (shizukuStatus is ShizukuStatus.PermissionRequired) {
                                AppLocale.t(isTr, "Shizuku İzni", "Shizuku Permission")
                            } else {
                                AppLocale.t(isTr, "Shizuku Servisi", "Shizuku Service")
                            }
                            val subtitle = when {
                                shizukuStatus is ShizukuStatus.PermissionRequired -> AppLocale.t(
                                    isTr,
                                    "Salt okunur ve derleme bağlantısına izin ver",
                                    "Allow read-only and selective compile bridge"
                                )
                                canToggleWirelessAdb -> AppLocale.t(
                                    isTr,
                                    "Kablosuz hata ayıklamayı açıp Shizuku'ya geç",
                                    "Enable Wireless Debugging and open Shizuku"
                                )
                                else -> AppLocale.t(
                                    isTr,
                                    "ART okuma ve derleme için Shizuku'yu başlat",
                                    "Start Shizuku to read ART status and compile"
                                )
                            }
                            ActionRow(
                                title = title,
                                subtitle = subtitle,
                                actionLabel = if (shizukuStatus is ShizukuStatus.PermissionRequired) {
                                    AppLocale.t(isTr, "İzin Ver", "Allow")
                                } else {
                                    AppLocale.t(isTr, "Başlat", "Start")
                                },
                                onClick = {
                                    if (shizukuStatus is ShizukuStatus.PermissionRequired) onRequestShizuku()
                                    else onPrepareWirelessShizuku()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Live Optimization Stream or Featured Unthemed Apps
        val liveItems = progress?.completed ?: lastSummary?.items
        if (!liveItems.isNullOrEmpty()) {
            item {
                SectionHeaderRow(
                    title = AppLocale.t(isTr, "Optimize Edilenler", "Optimized Apps"),
                    trailing = AppLocale.t(isTr, "${liveItems.size} işlem", "${liveItems.size} items")
                )
            }
            item {
                OptiCard {
                    Column {
                        liveItems.take(20).forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = palette.hairline,
                                    thickness = 0.75.dp,
                                    modifier = Modifier.padding(start = 70.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OriginalAppIcon(item.packageName, item.label, size = 42.dp, cornerRadius = 12.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        item.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusPill(
                                    text = item.outcome.label(isTr),
                                    color = if (item.outcome == PackageOptOutcome.COMPILED_VERIFIED) palette.green else palette.amber,
                                    bgColor = if (item.outcome == PackageOptOutcome.COMPILED_VERIFIED) palette.greenSoft else palette.amberSoft
                                )
                            }
                        }
                    }
                }
            }
        } else if (previewApps.isNotEmpty()) {
            item {
                SectionHeaderRow(
                    title = AppLocale.t(isTr, "Öne Çıkan Uygulamalar", "Featured Apps"),
                    trailing = AppLocale.t(isTr, "Tümünü gör", "View all"),
                    onTrailingClick = onOpenAllApps
                )
            }
            item {
                OptiCard {
                    Column {
                        previewApps.forEachIndexed { idx, app ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = palette.hairline,
                                    thickness = 0.75.dp,
                                    modifier = Modifier.padding(start = 70.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OriginalAppIcon(app.packageName, app.label, size = 42.dp, cornerRadius = 12.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        app.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        humanReadableSummary(app, isTr),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DecisionBadge(app.outcome, app.hasVerifySplit, isTr)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun humanReadableSummary(app: DecisionRecord, isTr: Boolean): String {
    val mins = app.foregroundMs14d / 60_000L
    val minUnit = if (isTr) "dk" else "min"
    return when {
        app.hasVerifySplit && mins > 0 -> "Split verify · $mins $minUnit"
        app.hasVerifySplit -> "Split verify"
        app.outcome == DecisionOutcome.CANDIDATE -> AppLocale.t(
            isTr,
            "Optimizasyon adayı · $mins dk",
            "Optimization candidate · $mins min"
        )
        app.outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED && mins > 0 -> AppLocale.t(
            isTr,
            "Derli · 14g aktif ($mins dk)",
            "Compiled · 14d active ($mins min)"
        )
        app.outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED -> AppLocale.t(
            isTr,
            "Derli · ${app.artStatus.raw}",
            "Compiled · ${app.artStatus.raw}"
        )
        app.outcome == DecisionOutcome.DO_NOTHING_LOW_USAGE -> AppLocale.t(isTr, "Düşük kullanım", "Low usage")
        else -> app.artStatus.raw
    }
}

@Composable
private fun HeroMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = LocalOptiPalette.current.ink
) {
    val palette = LocalOptiPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.inkSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    trailing: String,
    onTrailingClick: (() -> Unit)? = null
) {
    val palette = LocalOptiPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = palette.ink)
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelMedium,
            color = if (onTrailingClick != null) palette.blue else palette.inkSecondary,
            modifier = if (onTrailingClick != null) {
                Modifier
                    .clip(CircleShape)
                    .clickable { onTrailingClick() }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            } else {
                Modifier
            }
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    color: Color,
    bgColor: Color
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun DecisionBadge(outcome: DecisionOutcome, hasVerifySplit: Boolean, isTr: Boolean) {
    val palette = LocalOptiPalette.current
    val (label, fg, bg) = when {
        outcome == DecisionOutcome.CANDIDATE -> Triple(AppLocale.t(isTr, "Aday", "Candidate"), palette.amber, palette.amberSoft)
        hasVerifySplit -> Triple("Split", palette.amber, palette.amberSoft)
        outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED -> Triple(AppLocale.t(isTr, "Derli", "Compiled"), palette.green, palette.greenSoft)
        outcome == DecisionOutcome.DO_NOTHING_LOW_USAGE -> Triple(AppLocale.t(isTr, "Düşük", "Low use"), palette.inkSecondary, palette.surfaceSubtle)
        else -> Triple(AppLocale.t(isTr, "Korunan", "Protected"), palette.inkSecondary, palette.surfaceSubtle)
    }
    StatusPill(text = label, color = fg, bgColor = bg)
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    val palette = LocalOptiPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = palette.ink
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(palette.ctaBg)
                .clickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                actionLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.ctaInk
            )
        }
    }
}

@Composable
private fun AppsScreen(isTr: Boolean, report: AnalysisReport?) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilter.ALL) }
    var expandedPkg by remember { mutableStateOf<String?>(null) }

    if (report == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = NAV_BOTTOM_CLEARANCE),
            contentAlignment = Alignment.Center
        ) {
            Text(
                AppLocale.t(
                    isTr,
                    "Önce Optimize sekmesinden tarama başlat.",
                    "Run a scan from the Optimize tab first."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.inkSecondary,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val filtered = remember(report, filter, query) {
        val q = query.trim().lowercase()
        report.decisions.filter { item ->
            val matchFilter = when (filter) {
                AppFilter.ALL -> true
                AppFilter.CANDIDATE -> item.outcome == DecisionOutcome.CANDIDATE
                AppFilter.SPLIT_VERIFY -> item.hasVerifySplit
                AppFilter.ALREADY_OPTIMIZED -> item.outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED
                AppFilter.LOW_USAGE -> item.outcome == DecisionOutcome.DO_NOTHING_LOW_USAGE
                AppFilter.PROTECTED -> item.outcome == DecisionOutcome.DO_NOTHING_PROTECTED
                AppFilter.SHARED_UID -> false
            }
            val matchQuery = q.isEmpty() ||
                item.packageName.lowercase().contains(q) ||
                item.label.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(AppLocale.t(isTr, "Uygulamalar", "Apps"), style = MaterialTheme.typography.titleLarge, color = palette.ink)
            StatusPill(
                text = AppLocale.t(isTr, "${report.totalPackages} paket", "${report.totalPackages} packages"),
                color = palette.inkSecondary,
                bgColor = palette.surfaceSubtle
            )
        }

        Spacer(Modifier.height(12.dp))
        OptiSearchBar(
            query = query,
            onQueryChange = { query = it },
            placeholder = AppLocale.t(isTr, "Uygulama veya paket ara", "Search app or package"),
            clearContentDescription = AppLocale.t(isTr, "Temizle", "Clear")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppFilter.entries.forEach { f ->
                val count = when (f) {
                    AppFilter.ALL -> report.decisions.size
                    AppFilter.CANDIDATE -> report.decisions.count { it.outcome == DecisionOutcome.CANDIDATE }
                    AppFilter.SPLIT_VERIFY -> report.decisions.count { it.hasVerifySplit }
                    AppFilter.ALREADY_OPTIMIZED -> report.decisions.count { it.outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED }
                    AppFilter.LOW_USAGE -> report.decisions.count { it.outcome == DecisionOutcome.DO_NOTHING_LOW_USAGE }
                    AppFilter.PROTECTED -> report.decisions.count { it.outcome == DecisionOutcome.DO_NOTHING_PROTECTED }
                    AppFilter.SHARED_UID -> report.sharedUidGroups.size
                }
                val selected = filter == f
                val chipBg = if (selected) palette.ctaBg else if (darkTheme) Color(0xFF17171C) else Color(0xFFFFFFFF)
                val chipFg = if (selected) palette.ctaInk else palette.ink
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(chipBg)
                        .border(0.75.dp, if (selected) Color.Transparent else palette.hairline, CircleShape)
                        .clickable {
                            filter = f
                            expandedPkg = null
                        }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = f.label(isTr),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = chipFg
                    )
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) palette.ctaInk.copy(alpha = 0.72f) else palette.inkSecondary
                    )
                }
            }
        }

        Text(
            text = filter.description(isTr),
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp)
                .padding(bottom = 8.dp)
        )

        if (filter == AppFilter.SHARED_UID) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = NAV_BOTTOM_CLEARANCE),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(report.sharedUidGroups, key = { it.uid }) { group ->
                    SharedUidGroupCard(group, isTr)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = NAV_BOTTOM_CLEARANCE),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(filtered, key = { it.packageName }) { item ->
                    AppDecisionCard(
                        item = item,
                        isTr = isTr,
                        expanded = expandedPkg == item.packageName,
                        onToggle = {
                            expandedPkg = if (expandedPkg == item.packageName) null else item.packageName
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppDecisionCard(
    item: DecisionRecord,
    isTr: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalOptiPalette.current
    val mins = item.foregroundMs14d / 60_000L
    val minUnit = if (isTr) "dk" else "min"
    val summaryLine = buildString {
        if (item.hasVerifySplit) append("Split verify") else append(item.artStatus.raw)
        if (mins > 0) append(" · $mins $minUnit")
    }

    OptiCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OriginalAppIcon(item.packageName, item.label, size = 44.dp, cornerRadius = 12.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        item.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        summaryLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DecisionBadge(item.outcome, item.hasVerifySplit, isTr)
                Icon(
                    imageVector = if (expanded) OptiIcons.ChevronDown else OptiIcons.ChevronRight,
                    contentDescription = null,
                    tint = palette.inkMuted,
                    modifier = Modifier.size(16.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)
                    Spacer(Modifier.height(2.dp))
                    Text(item.packageName, style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
                    Text(
                        buildString {
                            append("ART: ${item.artStatus.raw}")
                            if (item.artReason.isNotBlank()) append(" (${item.artReason})")
                            if (item.hasVerifySplit) append(" · split=verify")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.ink
                    )
                    val detailText = if (item.protectionReasons.isNotEmpty()) {
                        val list = item.protectionReasons.joinToString(", ") { it.label(isTr) }
                        AppLocale.t(
                            isTr,
                            "Sert koruma nedeniyle dokunulmuyor: $list.",
                            "Skipped due to hard protection: $list."
                        )
                    } else {
                        item.rationale
                    }
                    Text(
                        detailText,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedUidGroupCard(group: SharedUidGroupSummary, isTr: Boolean) {
    val palette = LocalOptiPalette.current
    OptiCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("UID ${group.uid}", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                StatusPill(
                    text = AppLocale.t(isTr, "${group.packages.size} paket", "${group.packages.size} packages"),
                    color = palette.inkSecondary,
                    bgColor = palette.surfaceSubtle
                )
            }
            Text(
                AppLocale.t(
                    isTr,
                    "verify:${group.verifyCount} · speed-profile:${group.speedProfileCount} · eksik:${group.missingOrUnknownCount}",
                    "verify:${group.verifyCount} · speed-profile:${group.speedProfileCount} · missing:${group.missingOrUnknownCount}"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary
            )
            HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)
            Text(
                group.packages.take(10).joinToString("\n") +
                    if (group.packages.size > 10) {
                        AppLocale.t(
                            isTr,
                            "\n... (+${group.packages.size - 10} paket daha)",
                            "\n... (+${group.packages.size - 10} more packages)"
                        )
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary
            )
        }
    }
}

@Composable
private fun MeasureScreen(
    isTr: Boolean,
    langMode: AppLanguageMode,
    onSelectLanguage: (AppLanguageMode) -> Unit,
    report: AnalysisReport?,
    rebootAdvice: RebootAdvice,
    dbSizeBytes: Long,
    measurements: List<StoredMeasurement>,
    busy: Boolean,
    onMeasure: (String) -> Unit,
    onImportJson: (String) -> Unit,
    feedbackMessage: String?
) {
    val palette = LocalOptiPalette.current
    val gfx = report?.meta?.systemUiGfx
    var jsonExpanded by remember { mutableStateOf(false) }
    var jsonText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = NAV_BOTTOM_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(AppLocale.t(isTr, "Ölçüm", "Measure"), style = MaterialTheme.typography.titleLarge, color = palette.ink)
                    Text(
                        AppLocale.t(
                            isTr,
                            "Gerçek kare süreleri ve tarama bütçesi",
                            "Live frame timings and scan budget"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
                OptiLanguagePill(
                    mode = langMode,
                    isTr = isTr,
                    onSelect = onSelectLanguage,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // SystemUI / Quick Panel Card
        item {
            OptiCard(tier1 = true) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("SystemUI · Quick Panel", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                            Text(
                                AppLocale.t(isTr, "Canlı gfxinfo kare dağılımı", "Live gfxinfo frame distribution"),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                        if (gfx != null) {
                            val isHigh = gfx.jankyPercent > 5.0
                            StatusPill(
                                text = formatPct(gfx.jankyPercent, isTr),
                                color = if (isHigh) palette.amber else palette.green,
                                bgColor = if (isHigh) palette.amberSoft else palette.greenSoft
                            )
                        }
                    }

                    if (gfx == null) {
                        Text(
                            AppLocale.t(
                                isTr,
                                "Henüz veri yok. Shizuku açıkken Optimize sekmesinden tarama yapınca canlı gfxinfo buraya gelir.",
                                "No data yet. Run a scan on the Optimize tab with Shizuku active to load live gfxinfo."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric("P50", "${gfx.p50Ms ?: "-"} ms", Modifier.weight(1f))
                            BentoMetric("P90", "${gfx.p90Ms ?: "-"} ms", Modifier.weight(1f))
                            BentoMetric("P95", "${gfx.p95Ms ?: "-"} ms", Modifier.weight(1f))
                            BentoMetric("P99", "${gfx.p99Ms ?: "-"} ms", Modifier.weight(1f))
                        }

                        val ratio = (gfx.jankyPercent / 100.0).toFloat().coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceSubtle)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio.coerceAtLeast(0.02f))
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(if (gfx.jankyPercent > 5.0) palette.amber else palette.green)
                            )
                        }

                        val frameLine = if (isTr) {
                            "${gfx.totalFrames} kare · ${gfx.jankyFrames} takılan · Slow UI: ${gfx.slowUiThread ?: "-"} · Missed Vsync: ${gfx.missedVsync ?: "-"} · Slow Draw: ${gfx.slowDraw ?: "-"}"
                        } else {
                            "${formatInt(gfx.totalFrames, false)} frames · ${formatInt(gfx.jankyFrames, false)} janky · Slow UI: ${gfx.slowUiThread?.let { formatInt(it, false) } ?: "-"} · Missed Vsync: ${gfx.missedVsync?.let { formatInt(it, false) } ?: "-"} · Slow Draw: ${gfx.slowDraw?.let { formatInt(it, false) } ?: "-"}"
                        }
                        Text(
                            frameLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkSecondary
                        )
                    }

                    HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)
                    Text(
                        AppLocale.t(
                            isTr,
                            "One UI 9 Quick Panel sıçramaları SystemUI Compose ölçüm maliyetinden kaynaklanır; App Booster bunu değiştirmez.",
                            "One UI 9 Quick Panel spikes come from SystemUI Compose measure cost; App Booster does not change this."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
            }
        }

        // Hardware & Memory Pressure Card
        val hw = report?.meta?.hardwareHealth
        if (hw != null) {
            item {
                val (pillColor, pillBg) = when (rebootAdvice.verdict) {
                    RebootVerdict.RECOMMENDED -> palette.amber to palette.amberSoft
                    RebootVerdict.OPTIONAL -> palette.blue to palette.blue.copy(alpha = 0.16f)
                    RebootVerdict.NOT_NEEDED -> palette.green to palette.greenSoft
                }
                OptiCard {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                AppLocale.t(isTr, "Donanım ve Bellek Durumu", "Hardware & Memory Health"),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.ink
                            )
                            StatusPill(rebootAdvice.verdict.label(isTr), pillColor, pillBg)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric(AppLocale.t(isTr, "Açık Kalma", "Uptime"), hw.uptimeFormatted(isTr), Modifier.weight(1f))
                            BentoMetric(
                                AppLocale.t(isTr, "Boş RAM", "Free RAM"),
                                hw.ramAvailablePercent?.let { if (isTr) "%${it.toInt()}" else "${it.toInt()}%" } ?: "--",
                                Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric(
                                AppLocale.t(isTr, "zRAM Dolu", "zRAM Used"),
                                hw.swapUsedPercent?.let { if (isTr) "%${it.toInt()}" else "${it.toInt()}%" } ?: "--",
                                Modifier.weight(1f)
                            )
                            BentoMetric(
                                "SystemUI Swap",
                                hw.systemUiSwapPssMb?.let { "$it MB" } ?: "--",
                                Modifier.weight(1f)
                            )
                        }
                        Text(
                            "PSI % (10s / 60s) · some " + (hw.psiMemSomeAvg10 ?: "—") + " / " +
                                (hw.psiMemSomeAvg60 ?: "—") + " · full " + (hw.psiMemFullAvg10 ?: "—") +
                                " / " + (hw.psiMemFullAvg60 ?: "—") + "\n" + rebootAdvice.summaryTr,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                    }
                }
            }
        }

        // Scan budget & privacy 2x2 bento grid
        if (report != null) {
            val dbKb = dbSizeBytes / 1024L
            val dateLocale = if (isTr) Locale.forLanguageTag("tr-TR") else Locale.US
            val datePattern = if (isTr) "dd MMM HH:mm" else "MMM dd HH:mm"
            val dateText = SimpleDateFormat(datePattern, dateLocale).format(Date(report.meta.timestampMs))
            item {
                OptiCard {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                AppLocale.t(isTr, "Tarama Bütçesi ve Gizlilik", "Scan Budget & Privacy"),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.ink
                            )
                            Text(dateText, style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric(AppLocale.t(isTr, "Tarama", "Scan Time"), "${report.meta.scanDurationMs} ms", Modifier.weight(1f))
                            BentoMetric(AppLocale.t(isTr, "Veritabanı", "Database"), "$dbKb KB", Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric(
                                AppLocale.t(isTr, "Erişim", "Access"),
                                if (report.meta.accessMode.name == "SHIZUKU_READ_ONLY") "Shizuku" else "Normal",
                                Modifier.weight(1f)
                            )
                            BentoMetric(
                                AppLocale.t(isTr, "Gizlilik", "Privacy"),
                                AppLocale.t(isTr, "Offline · 0 Servis", "Offline · 0 Services"),
                                Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            Column {
                MeasurementPicker(isTr, report, busy, onMeasure)
                if (feedbackMessage != null && feedbackMessage.startsWith("A-B-A"))
                    Text(feedbackMessage, color = palette.ink, modifier = Modifier.padding(12.dp))
            }
        }

        // Collapsible A-B-A JSON import
        item {
            OptiCard {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { jsonExpanded = !jsonExpanded }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                AppLocale.t(isTr, "A-B-A Ölçüm İçe Aktar", "Import A-B-A Measurement"),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            Text(
                                AppLocale.t(isTr, "Harici JSON ölçüm çıktısını değerlendir", "Evaluate external JSON benchmark output"),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                        Icon(
                            imageVector = if (jsonExpanded) OptiIcons.ChevronDown else OptiIcons.ChevronRight,
                            contentDescription = null,
                            tint = palette.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = jsonExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)
                            OutlinedTextField(
                                value = jsonText,
                                onValueChange = { jsonText = it },
                                modifier = Modifier.fillMaxWidth().height(120.dp),
                                placeholder = {
                                    Text(
                                        AppLocale.t(isTr, "A-B-A JSON çıktısını yapıştır...", "Paste A-B-A JSON output..."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkMuted
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.blue,
                                    unfocusedBorderColor = palette.hairline,
                                    focusedTextColor = palette.ink,
                                    unfocusedTextColor = palette.ink
                                )
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OptiSecondaryButton(
                                    text = AppLocale.t(isTr, "Şablon", "Template"),
                                    onClick = { jsonText = MeasurementJsonParser.sampleTemplateJson() },
                                    modifier = Modifier.weight(1f)
                                )
                                OptiPrimaryButton(
                                    text = AppLocale.t(isTr, "Kaydet", "Save"),
                                    onClick = { if (jsonText.isNotBlank()) onImportJson(jsonText) },
                                    enabled = jsonText.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (feedbackMessage != null) {
                                Text(feedbackMessage, style = MaterialTheme.typography.bodySmall, color = palette.blue)
                            }
                        }
                    }
                }
            }
        }

        items(measurements, key = { it.id }) { m ->
            OptiCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(m.packageName, style = MaterialTheme.typography.labelSmall, color = palette.ink, modifier = Modifier.weight(1f).padding(end = 8.dp))
                        val isValid = m.verdict == MeasurementVerdict.VALID_IMPROVEMENT
                        StatusPill(
                            text = m.verdict.label(isTr),
                            color = if (isValid) palette.green else palette.red,
                            bgColor = if (isValid) palette.greenSoft else palette.redSoft
                        )
                    }
                    Text(
                        AppLocale.t(isTr, "Medyan", "Median") + " · A1:${m.a1MedianMs?.let { "%.1f".format(it) } ?: "-"} · B:${m.bMedianMs?.let { "%.1f".format(it) } ?: "-"} · A2:${m.a2MedianMs?.let { "%.1f".format(it) } ?: "-"} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkSecondary
                    )
                    Text("IQR A1 / B / A2 · " + m.spreads.joinToString(" / ") { it?.toString() ?: "—" } + " ms",
                        style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
                    Text(m.reasons, style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                }
            }
        }
    }
}

@Composable
private fun BentoMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalOptiPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceSubtle)
            .border(0.75.dp, palette.hairline, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.inkSecondary,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = palette.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FitLabel(value: String, height: Int, maxSp: Int, color: Color) {
    Box(Modifier.fillMaxWidth().height(height.dp), contentAlignment = Alignment.Center) {
        BasicText(
            text = value,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium.copy(
                color = color, fontWeight = FontWeight.SemiBold,
                lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                textAlign = TextAlign.Center
            ),
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = maxSp.sp, stepSize = 1.sp)
        )
    }
}

@Composable
private fun DialogActions(
    dismiss: String,
    confirm: String,
    enabled: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val palette = LocalOptiPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.weight(1f).height(48.dp).clip(CircleShape)
                .background(palette.surfaceSubtle).clickable(onClick = onDismiss).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) { FitLabel(dismiss, 26, 14, palette.ink) }
        Box(
            Modifier.weight(1f).height(48.dp).clip(CircleShape)
                .background(if (enabled) palette.ctaBg else palette.surfaceSubtle)
                .clickable(enabled = enabled, onClick = onConfirm).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) { FitLabel(confirm, 26, 14, if (enabled) palette.ctaInk else palette.inkSecondary) }
    }
}
