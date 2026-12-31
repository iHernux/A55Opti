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
import androidx.compose.material3.TextButton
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
import com.ihernux.a55opti.collector.AutoBlockerHelper
import com.ihernux.a55opti.collector.AutoBlockerState
import com.ihernux.a55opti.collector.PostRebootAutoBlocker
import com.ihernux.a55opti.collector.ShizukuStatus
import com.ihernux.a55opti.data.A55OptiRepository
import com.ihernux.a55opti.data.StoredMeasurement
import com.ihernux.a55opti.engine.AnalysisReport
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

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
        if (requestCode == REQ_SHIZUKU) {
            refreshTick++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        repository = A55OptiRepository(this)
        handleAutoBlockerIntent(intent)
        try {
            Shizuku.addRequestPermissionResultListener(permissionListener)
        } catch (_: Throwable) {
            // Shizuku kurulu olmayabilir.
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
                            AutoBlockerHelper.setWirelessAdbEnabled(this, true)
                        }
                        AutoBlockerHelper.openShizukuApp(this)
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
        try {
            Shizuku.removeRequestPermissionResultListener(permissionListener)
        } catch (_: Throwable) {
            // Sessizce gec.
        }
        super.onDestroy()
    }
}

private enum class AppTab(val title: String, val icon: ImageVector) {
    OPTIMIZE("Optimize", OptiIcons.Bolt),
    APPS("Uygulamalar", OptiIcons.Apps),
    MEASURE("Ölçüm", OptiIcons.Pulse)
}

private enum class AppFilter(val label: String, val descriptionTr: String) {
    ALL("Tümü", "Cihazdaki tüm kurulu sistem ve üçüncü taraf paketler."),
    CANDIDATE("Aday", "Sık kullanılan, korumasız ve hâlâ derlenmemiş (verify) paketler; asıl optimizasyon hedefi."),
    SPLIT_VERIFY("Split verify", "Ana APK derli (speed-profile), ancak ek bir alt modül (split) verify kalmış."),
    ALREADY_OPTIMIZED("Derli", "Zaten speed-profile/speed durumunda; tekrar derlemek fayda sağlamaz."),
    LOW_USAGE("Düşük", "Verify durumda ama son 14 günde neredeyse hiç açılmamış paketler."),
    PROTECTED("Korunan", "Sistem, One UI, oyun, klavye, widget, operatör veya sağlık/CGM paketleri; dokunulmaz."),
    SHARED_UID("Ortak UID", "Aynı Linux kimliğini paylaşan sistem grupları; tekil müdahale risklidir.")
}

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

    var activeTab by remember { mutableStateOf(AppTab.OPTIMIZE) }
    var report by remember { mutableStateOf<AnalysisReport?>(null) }
    var measurements by remember { mutableStateOf<List<StoredMeasurement>>(emptyList()) }
    var dbSizeBytes by remember { mutableStateOf(0L) }

    var isBusy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<OptimizationProgress?>(null) }
    var lastSummary by remember { mutableStateOf<OptimizationSummary?>(null) }
    var statusNote by remember { mutableStateOf<String?>(null) }
    var returnToAutoBlockerAfter by remember { mutableStateOf(true) }
    var showMaintenanceDialog by remember { mutableStateOf(false) }
    var includeBgDexopt by remember { mutableStateOf(true) }
    var showRebootDialog by remember { mutableStateOf(false) }
    var pendingAutoBlockerAfterReboot by remember {
        mutableStateOf(PostRebootAutoBlocker.isPending(context))
    }

    val usageGranted = remember(refreshKey) { repository.hasUsageAccess() }
    val shizukuStatus = remember(refreshKey) { repository.shizukuStatus() }
    val canToggleWirelessAdb = remember(refreshKey) { AutoBlockerHelper.canToggleWirelessAdb(context) }
    val autoBlockerState = remember(refreshKey, report) {
        AutoBlockerHelper.readState(context, report?.meta?.autoBlockerRawState)
    }
    val rebootAdvice = remember(report, lastSummary) {
        RebootAdvisor.evaluate(
            hw = report?.meta?.hardwareHealth,
            systemUiGfx = report?.meta?.systemUiGfx,
            bgDexoptRan = lastSummary?.bgDexoptRan == true
        )
    }

    fun executeRebootNow() {
        scope.launch {
            if (returnToAutoBlockerAfter) {
                PostRebootAutoBlocker.setPending(context, true)
                pendingAutoBlockerAfterReboot = true
            }
            statusNote = "Yeniden başlatma başlatılıyor..."
            val ok = repository.rebootDevice()
            if (!ok) {
                PostRebootAutoBlocker.clearPending(context)
                pendingAutoBlockerAfterReboot = false
                statusNote = "Yeniden başlatma başarısız oldu; Shizuku iznini kontrol et."
            }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Izin verilmese bile uygulama icinde ust uyari bandi calisir.
        executeRebootNow()
    }

    LaunchedEffect(refreshKey) {
        pendingAutoBlockerAfterReboot = PostRebootAutoBlocker.isPending(context)
    }

    LaunchedEffect(Unit) {
        report = repository.loadLatestReport()
        measurements = repository.loadMeasurements()
        dbSizeBytes = repository.databaseSizeBytes()
    }

    fun startFlow(mode: OptimizationMode, runBgDexopt: Boolean) {
        scope.launch {
            isBusy = true
            lastSummary = null
            progress = null
            statusNote = "Paketler ve ART durumu taranıyor..."
            try {
                val scanned = repository.runReadOnlyScan()
                report = scanned
                dbSizeBytes = repository.databaseSizeBytes()

                val targets = OptimizationEngine.selectTargets(scanned, mode)
                if (scanned.meta.accessMode.name == "SHIZUKU_READ_ONLY" && (targets.isNotEmpty() || runBgDexopt)) {
                    statusNote = "${targets.size} uygulama kontrol ediliyor..."
                    val summary = repository.runControlledOptimization(
                        report = scanned,
                        mode = mode,
                        runBgDexopt = runBgDexopt,
                        onProgress = { progress = it }
                    )
                    lastSummary = summary
                    val refreshed = repository.runReadOnlyScan()
                    report = refreshed
                    dbSizeBytes = repository.databaseSizeBytes()
                    statusNote = if (summary.stoppedByThermal) {
                        "Isı güvenlik sınırında durduruldu (${summary.verifiedCompiled} derlendi)."
                    } else {
                        "Tamamlandı · ${summary.verifiedCompiled} doğrulandı · ${summary.noTransitionCount} değişmedi"
                    }
                    if (returnToAutoBlockerAfter) {
                        val postAdvice = RebootAdvisor.evaluate(
                            hw = refreshed.meta.hardwareHealth,
                            systemUiGfx = refreshed.meta.systemUiGfx,
                            bgDexoptRan = summary.bgDexoptRan
                        )
                        if (postAdvice.verdict == RebootVerdict.RECOMMENDED || summary.bgDexoptRan) {
                            showRebootDialog = true
                        } else {
                            delay(1000)
                            onOpenAutoBlocker()
                        }
                    }
                } else {
                    statusNote = when {
                        scanned.meta.accessMode.name != "SHIZUKU_READ_ONLY" ->
                            "Tarama bitti (${scanned.meta.scanDurationMs} ms). Derleme için Shizuku gerekli."
                        else -> "Her şey zaten optimize · işlem gerekmedi (${scanned.meta.scanDurationMs} ms)."
                    }
                }
            } catch (e: Throwable) {
                statusNote = "Hata: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                progress = null
                isBusy = false
            }
        }
    }

    if (showRebootDialog) {
        AlertDialog(
            onDismissRequest = { showRebootDialog = false },
            containerColor = palette.tier1Mid,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Yeniden Başlatma Önerisi", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(rebootAdvice.summaryTr, style = MaterialTheme.typography.bodySmall, color = palette.ink)
                    Text(
                        "Yeniden başlattıktan sonra Android 17 arka plandan otomatik açılmaya izin vermez; kilit açılınca gelen tek dokunuşluk bildirim (veya uygulama içi üst kart) seni doğrudan Otomatik Engelleyiciye götürür.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.ctaBg)
                        .clickable {
                            showRebootDialog = false
                            if (returnToAutoBlockerAfter &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !PostRebootAutoBlocker.hasNotificationPermission(context)
                            ) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                executeRebootNow()
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text("Yeniden Başlat", color = palette.ctaInk, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRebootDialog = false
                        onOpenAutoBlocker()
                    }
                ) {
                    Text("Oto Engelleyiciye Git", color = palette.inkSecondary)
                }
            }
        )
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
            title = { Text("Güncelleme Bakımı", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Korumasız üçüncü taraf verify paketlerini ($maintenanceTargets aday) speed-profile ile derler. Sistem, oyun, sağlık ve widget paketlerine dokunmaz; 40 C üstünde otomatik durur.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceSubtle)
                            .clickable { includeBgDexopt = !includeBgDexopt }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Checkbox(checked = includeBgDexopt, onCheckedChange = { includeBgDexopt = it })
                        Text(
                            "Android arka plan dexopt işini de çalıştır (uzun sürebilir)",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink
                        )
                    }
                }
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.ctaBg)
                        .clickable {
                            showMaintenanceDialog = false
                            startFlow(OptimizationMode.UPDATE_MAINTENANCE, includeBgDexopt)
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text("Başlat", color = palette.ctaInk, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMaintenanceDialog = false }) {
                    Text("Vazgeç", color = palette.inkSecondary)
                }
            }
        )
    }

    val navItems = remember { AppTab.entries.map { OptiNavItem(it.title, it.icon) } }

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
                    progress = progress,
                    lastSummary = lastSummary,
                    statusNote = statusNote,
                    returnToAutoBlocker = returnToAutoBlockerAfter,
                    onToggleReturnAutoBlocker = { returnToAutoBlockerAfter = it },
                    onOpenAutoBlocker = onOpenAutoBlocker,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onRequestShizuku = onRequestShizuku,
                    onPrepareWirelessShizuku = onPrepareWirelessShizuku,
                    onSmartOptimize = { startFlow(OptimizationMode.SELECTIVE_FAST, false) },
                    onOpenMaintenance = { showMaintenanceDialog = true },
                    onOpenRebootDialog = { showRebootDialog = true },
                    onOpenAllApps = { activeTab = AppTab.APPS }
                )
                AppTab.APPS -> AppsScreen(report = report)
                AppTab.MEASURE -> MeasureScreen(
                    report = report,
                    rebootAdvice = rebootAdvice,
                    dbSizeBytes = dbSizeBytes,
                    measurements = measurements,
                    onImportJson = { raw ->
                        scope.launch {
                            try {
                                val eval = repository.importMeasurementJson(raw)
                                measurements = repository.loadMeasurements()
                                statusNote = "${eval.packageName}: ${eval.verdict.labelTr}"
                            } catch (e: Throwable) {
                                statusNote = "JSON hatası: ${e.message ?: e.javaClass.simpleName}"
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
    report: AnalysisReport?,
    rebootAdvice: RebootAdvice,
    pendingAutoBlockerAfterReboot: Boolean,
    onResolvePendingAutoBlocker: () -> Unit,
    usageGranted: Boolean,
    shizukuStatus: ShizukuStatus,
    autoBlockerState: AutoBlockerState,
    canToggleWirelessAdb: Boolean,
    isBusy: Boolean,
    progress: OptimizationProgress?,
    lastSummary: OptimizationSummary?,
    statusNote: String?,
    returnToAutoBlocker: Boolean,
    onToggleReturnAutoBlocker: (Boolean) -> Unit,
    onOpenAutoBlocker: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onRequestShizuku: () -> Unit,
    onPrepareWirelessShizuku: () -> Unit,
    onSmartOptimize: () -> Unit,
    onOpenMaintenance: () -> Unit,
    onOpenRebootDialog: () -> Unit,
    onOpenAllApps: () -> Unit
) {
    val palette = LocalOptiPalette.current

    val ringFraction = when {
        progress != null && progress.totalCount > 0 ->
            (progress.currentIndex.toFloat() / progress.totalCount.toFloat()).coerceIn(0.06f, 1f)
        isBusy -> 0.32f
        report != null && report.isHealthyNoOp -> 1f
        report != null -> 0.74f
        else -> 0.08f
    }
    val ringColor = when {
        autoBlockerState == AutoBlockerState.ENABLED -> palette.amber
        progress != null || isBusy -> palette.blue
        report?.isHealthyNoOp == true -> palette.green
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
                    AutoBlockerState.ENABLED -> "Engelleyici: Açık"
                    AutoBlockerState.DISABLED -> "Engelleyici: Kapalı"
                    AutoBlockerState.UNKNOWN -> "Engelleyici"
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
                                "Yeniden başlatma tamamlandı",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.amber
                            )
                            Text(
                                "Otomatik Engelleyiciyi geri açmak için dokun.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                        StatusPill("Aç", palette.amber, palette.amberSoft)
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
                        if (progress?.currentPackage != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            ) {
                                OriginalAppIcon(
                                    packageName = progress.currentPackage,
                                    label = progress.currentLabel ?: progress.currentPackage,
                                    size = 56.dp,
                                    cornerRadius = 15.dp
                                )
                                Text(
                                    text = progress.currentLabel ?: progress.currentPackage,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${progress.currentIndex} / ${progress.totalCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.inkSecondary
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val bigText = when {
                                    isBusy -> "Taranıyor"
                                    report == null -> "Hazır"
                                    report.isHealthyNoOp -> "Temiz"
                                    else -> "${report.candidateCount} Aday"
                                }
                                val subText = when {
                                    isBusy -> "ART durumu okunuyor"
                                    report == null -> "Tek dokunuşla analiz"
                                    report.isHealthyNoOp -> "${report.speedProfileTotal} derli · 0 aday"
                                    else -> "${report.verifyThirdParty} 3.t verify"
                                }
                                Text(
                                    text = bigText,
                                    style = MaterialTheme.typography.displayMedium,
                                    color = palette.ink
                                )
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary
                                )
                            }
                        }
                    }

                    if (statusNote != null) {
                        Text(
                            text = statusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp)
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
                            label = "Derli",
                            value = report?.speedProfileTotal?.toString() ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                        Box(Modifier.width(0.75.dp).height(26.dp).background(palette.hairline))
                        HeroMetricCell(
                            label = "Aday",
                            value = report?.candidateCount?.toString() ?: "--",
                            valueColor = if ((report?.candidateCount ?: 0) > 0) palette.amber else palette.ink,
                            modifier = Modifier.weight(1f)
                        )
                        Box(Modifier.width(0.75.dp).height(26.dp).background(palette.hairline))
                        HeroMetricCell(
                            label = "Sıcaklık",
                            value = report?.meta?.batteryTempC?.let { "${"%.1f".format(it)}°C" } ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Primary CTA + 2-column secondary actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OptiPrimaryButton(
                    text = if (isBusy) "İşlem sürüyor..." else "Akıllı Tara ve Optimize Et",
                    onClick = onSmartOptimize,
                    enabled = !isBusy,
                    leadingIcon = OptiIcons.Bolt
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OptiSecondaryButton(
                        text = "Güncelleme Bakımı",
                        onClick = onOpenMaintenance,
                        enabled = !isBusy && shizukuStatus == ShizukuStatus.Ready,
                        leadingIcon = OptiIcons.Wrench,
                        modifier = Modifier.weight(1f)
                    )
                    OptiSecondaryButton(
                        text = "Oto Engelleyici",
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
                            "İş bitince Oto Engelleyiciye git",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.ink
                        )
                        Text(
                            "Bitince güvenlik ayarına yönlendirir",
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
                                "Yeniden Başlatma Önerisi",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            StatusPill(rebootAdvice.verdict.labelTr, pillColor, pillBg)
                        }
                        Text(
                            rebootAdvice.summaryTr,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        if (rebootAdvice.verdict != RebootVerdict.NOT_NEEDED && shizukuStatus == ShizukuStatus.Ready) {
                            OptiSecondaryButton(
                                text = "Yeniden Başlat",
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
                            "Bağlantı ve İzinler",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.ink
                        )
                        if (!usageGranted) {
                            ActionRow(
                                title = "Kullanım Erişimi",
                                subtitle = "14 günlük ön plan süresini okur",
                                actionLabel = "Aç",
                                onClick = onOpenUsageAccess
                            )
                        }
                        if (shizukuStatus != ShizukuStatus.Ready) {
                            if (!usageGranted) HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)
                            val title = if (shizukuStatus is ShizukuStatus.PermissionRequired) "Shizuku İzni" else "Shizuku Servisi"
                            val subtitle = when {
                                shizukuStatus is ShizukuStatus.PermissionRequired -> "Salt okunur ve derleme bağlantısına izin ver"
                                canToggleWirelessAdb -> "Kablosuz hata ayıklamayı açıp Shizuku'ya geç"
                                else -> "ART okuma ve derleme için Shizuku'yu başlat"
                            }
                            ActionRow(
                                title = title,
                                subtitle = subtitle,
                                actionLabel = if (shizukuStatus is ShizukuStatus.PermissionRequired) "İzin Ver" else "Başlat",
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
                SectionHeaderRow(title = "Optimize Edilenler", trailing = "${liveItems.size} işlem")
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
                                    text = item.outcome.labelTr,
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
                    title = "Öne Çıkan Uygulamalar",
                    trailing = "Tümünü gör",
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
                                        humanReadableSummary(app),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DecisionBadge(app.outcome, app.hasVerifySplit)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun humanReadableSummary(app: DecisionRecord): String {
    val mins = app.foregroundMs14d / 60_000L
    return when {
        app.hasVerifySplit && mins > 0 -> "Split verify · $mins dk"
        app.hasVerifySplit -> "Split verify"
        app.outcome == DecisionOutcome.CANDIDATE -> "Optimizasyon adayı · $mins dk"
        app.outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED && mins > 0 -> "Derli · 14g aktif ($mins dk)"
        app.outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED -> "Derli · ${app.artStatus.raw}"
        app.outcome == DecisionOutcome.DO_NOTHING_LOW_USAGE -> "Düşük kullanım"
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
private fun DecisionBadge(outcome: DecisionOutcome, hasVerifySplit: Boolean) {
    val palette = LocalOptiPalette.current
    val (label, fg, bg) = when {
        outcome == DecisionOutcome.CANDIDATE -> Triple("Aday", palette.amber, palette.amberSoft)
        hasVerifySplit -> Triple("Split", palette.amber, palette.amberSoft)
        outcome == DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED -> Triple("Derli", palette.green, palette.greenSoft)
        outcome == DecisionOutcome.DO_NOTHING_LOW_USAGE -> Triple("Düşük", palette.inkSecondary, palette.surfaceSubtle)
        else -> Triple("Korunan", palette.inkSecondary, palette.surfaceSubtle)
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
private fun AppsScreen(report: AnalysisReport?) {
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
                "Önce Optimize sekmesinden tarama başlat.",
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
            Text("Uygulamalar", style = MaterialTheme.typography.titleLarge, color = palette.ink)
            StatusPill(
                text = "${report.totalPackages} paket",
                color = palette.inkSecondary,
                bgColor = palette.surfaceSubtle
            )
        }

        Spacer(Modifier.height(12.dp))
        OptiSearchBar(
            query = query,
            onQueryChange = { query = it },
            placeholder = "Uygulama veya paket ara"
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
                        text = f.label,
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
            text = filter.descriptionTr,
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
                    SharedUidGroupCard(group)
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
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalOptiPalette.current
    val mins = item.foregroundMs14d / 60_000L
    val summaryLine = buildString {
        if (item.hasVerifySplit) append("Split verify") else append(item.artStatus.raw)
        if (mins > 0) append(" · $mins dk")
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
                DecisionBadge(item.outcome, item.hasVerifySplit)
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
                    Text(
                        item.rationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedUidGroupCard(group: SharedUidGroupSummary) {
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
                    text = "${group.packages.size} paket",
                    color = palette.inkSecondary,
                    bgColor = palette.surfaceSubtle
                )
            }
            Text(
                "verify:${group.verifyCount} · speed-profile:${group.speedProfileCount} · eksik:${group.missingOrUnknownCount}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary
            )
            HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)
            Text(
                group.packages.take(10).joinToString("\n") +
                    if (group.packages.size > 10) "\n... (+${group.packages.size - 10} paket daha)" else "",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary
            )
        }
    }
}

@Composable
private fun MeasureScreen(
    report: AnalysisReport?,
    rebootAdvice: RebootAdvice,
    dbSizeBytes: Long,
    measurements: List<StoredMeasurement>,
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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Ölçüm", style = MaterialTheme.typography.titleLarge, color = palette.ink)
                Text(
                    "Gerçek kare süreleri ve tarama bütçesi",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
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
                            Text("Canlı gfxinfo kare dağılımı", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                        }
                        if (gfx != null) {
                            val isHigh = gfx.jankyPercent > 5.0
                            StatusPill(
                                text = "%${"%.2f".format(gfx.jankyPercent)} jank",
                                color = if (isHigh) palette.amber else palette.green,
                                bgColor = if (isHigh) palette.amberSoft else palette.greenSoft
                            )
                        }
                    }

                    if (gfx == null) {
                        Text(
                            "Henüz veri yok. Shizuku açıkken Optimize sekmesinden tarama yapınca canlı gfxinfo buraya gelir.",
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

                        Text(
                            "${gfx.totalFrames} kare · ${gfx.jankyFrames} takılan · Slow UI: ${gfx.slowUiThread ?: "-"} · Missed Vsync: ${gfx.missedVsync ?: "-"} · Slow Draw: ${gfx.slowDraw ?: "-"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkSecondary
                        )
                    }

                    HorizontalDivider(color = palette.hairline, thickness = 0.75.dp)
                    Text(
                        "One UI 9 Quick Panel sıçramaları SystemUI Compose ölçüm maliyetinden kaynaklanır; App Booster bunu değiştirmez.",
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
                            Text("Donanım ve Bellek Durumu", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                            StatusPill(rebootAdvice.verdict.labelTr, pillColor, pillBg)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric("Açık Kalma", hw.uptimeFormattedTr, Modifier.weight(1f))
                            BentoMetric(
                                "Boş RAM",
                                hw.ramAvailablePercent?.let { "%${it.toInt()}" } ?: "--",
                                Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric(
                                "zRAM Dolu",
                                hw.swapUsedPercent?.let { "%${it.toInt()}" } ?: "--",
                                Modifier.weight(1f)
                            )
                            BentoMetric(
                                "SystemUI Swap",
                                hw.systemUiSwapPssMb?.let { "$it MB" } ?: "--",
                                Modifier.weight(1f)
                            )
                        }
                        Text(
                            rebootAdvice.summaryTr,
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
            val dateText = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("tr-TR"))
                .format(Date(report.meta.timestampMs))
            item {
                OptiCard {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Tarama Bütçesi ve Gizlilik", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                            Text(dateText, style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric("Tarama", "${report.meta.scanDurationMs} ms", Modifier.weight(1f))
                            BentoMetric("Veritabanı", "$dbKb KB", Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BentoMetric(
                                "Erişim",
                                if (report.meta.accessMode.name == "SHIZUKU_READ_ONLY") "Shizuku" else "Normal",
                                Modifier.weight(1f)
                            )
                            BentoMetric("Gizlilik", "Offline · 0 Servis", Modifier.weight(1f))
                        }
                    }
                }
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
                            Text("A-B-A Ölçüm İçe Aktar", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                            Text("Harici JSON ölçüm çıktısını değerlendir", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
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
                                placeholder = { Text("A-B-A JSON çıktısını yapıştır...", style = MaterialTheme.typography.bodySmall, color = palette.inkMuted) },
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
                                    text = "Şablon",
                                    onClick = { jsonText = MeasurementJsonParser.sampleTemplateJson() },
                                    modifier = Modifier.weight(1f)
                                )
                                OptiPrimaryButton(
                                    text = "Kaydet",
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
                            text = m.verdict.labelTr,
                            color = if (isValid) palette.green else palette.red,
                            bgColor = if (isValid) palette.greenSoft else palette.redSoft
                        )
                    }
                    Text(
                        "A1:${m.a1MedianMs?.let { "%.1f".format(it) } ?: "-"} · B:${m.bMedianMs?.let { "%.1f".format(it) } ?: "-"} · A2:${m.a2MedianMs?.let { "%.1f".format(it) } ?: "-"} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkSecondary
                    )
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
