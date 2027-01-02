package com.trilogy.workspace

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.alarm.AlarmHelper
import com.trilogy.workspace.alarm.UnifiedReminderScheduler
import com.trilogy.workspace.cloud.LanSyncClient
import com.trilogy.workspace.cloud.PinSecurity
import com.trilogy.workspace.cloud.SecureStore
import com.trilogy.workspace.cloud.SupabaseClient
import com.trilogy.workspace.cloud.SyncForegroundService
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.data.TrilogyBundleBackup
import com.trilogy.workspace.data.TrilogySyncBridge
import com.trilogy.workspace.ui.components.DualRingClockSheet
import com.trilogy.workspace.ui.screens.CatatanScreen
import com.trilogy.workspace.ui.screens.AutomationsDialog
import com.trilogy.workspace.ui.screens.GlobalSearchDialog
import com.trilogy.workspace.ui.screens.SmartInsightsDialog
import com.trilogy.workspace.ui.screens.UnifiedCalendarDialog
import com.trilogy.workspace.ui.screens.HomeScreen
import com.trilogy.workspace.ui.screens.KeuanganScreen
import com.trilogy.workspace.ui.screens.PlanerScreen
import com.trilogy.workspace.ui.screens.SettingsScreen
import com.trilogy.workspace.ui.theme.TrilogyColors
import com.trilogy.workspace.ui.theme.TrilogyTheme
import com.trilogy.workspace.ui.theme.TrilogyThemes
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashPrefs = getSharedPreferences("trilogy_crash_prefs", Context.MODE_PRIVATE)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val trace = android.util.Log.getStackTraceString(throwable).take(2500)
                crashPrefs.edit().putString("last_crash", trace).commit()
            } catch (_: Exception) {
            }
            prevHandler?.uncaughtException(thread, throwable)
        }
        AlarmHelper.ensureChannel(this)
        handleIncomingSharedText()
        setContent {
            val context = LocalContext.current
            val store = remember { SecureStore(context) }
            var themePreset by remember { mutableStateOf(store.themePreset) }
            var lastCrash by remember { mutableStateOf(crashPrefs.getString("last_crash", "") ?: "") }
            TrilogyTheme(presetKey = themePreset) {
                if (lastCrash.isNotEmpty()) {
                    CrashRecoveryScreen(
                        trace = lastCrash,
                        onDismiss = {
                            crashPrefs.edit().remove("last_crash").apply()
                            lastCrash = ""
                        },
                        onResetCache = {
                            LocalRepository(context).clearAll()
                            store.lastSyncIso = ""
                            crashPrefs.edit().remove("last_crash").apply()
                            lastCrash = ""
                            android.widget.Toast.makeText(
                                context,
                                "Data lokal dihapus. Ketuk Sync untuk menarik ulang dari cloud.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    )
                } else {
                    TrilogyApp(
                        store = store,
                        themePreset = themePreset,
                        initialModule = intent?.getStringExtra("open_module"),
                        initialKeuTab = intent?.getIntExtra("open_keu_tab", 0) ?: 0,
                        initialKeuQuickAdd = intent?.getBooleanExtra("quick_add_tx", false) ?: false,
                        onThemeChanged = { nextKey ->
                            store.themePreset = nextKey
                            themePreset = nextKey
                        }
                    )
                }
            }
        }
    }

    private fun handleIncomingSharedText() {
        try {
            if (intent?.action != android.content.Intent.ACTION_SEND || intent?.type != "text/plain") return
            val shared = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (shared.isEmpty()) return
            val repo = LocalRepository(this)
            val now = java.time.Instant.now().toString()
            val nbs = repo.list("catatan", "notebooks")
            val inboxNb = nbs.firstOrNull {
                it.data.optString("title", it.data.optString("name", "")).equals("Inbox", true)
            } ?: run {
                val nbId = "nb-inbox"
                val nbObj = org.json.JSONObject()
                    .put("uid", nbId)
                    .put("title", "Inbox")
                    .put("name", "Inbox")
                    .put("is_locked", 0)
                    .put("updated_at", now)
                repo.upsertLocalEdit("catatan", "notebooks", nbId, nbObj)
                com.trilogy.workspace.data.LocalRecord("catatan", "notebooks", nbId, nbObj, now, true)
            }
            val notes = repo.list("catatan", "notes")
            val inboxNote = notes.firstOrNull {
                it.data.optString("notebook_uid", "") == inboxNb.syncId &&
                    it.data.optString("title", "").equals("Quick Notes", true)
            } ?: run {
                val nId = "note-inbox-quick"
                val nObj = org.json.JSONObject()
                    .put("uid", nId)
                    .put("title", "Quick Notes")
                    .put("notebook_uid", inboxNb.syncId)
                    .put("updated_at", now)
                repo.upsertLocalEdit("catatan", "notes", nId, nObj)
                com.trilogy.workspace.data.LocalRecord("catatan", "notes", nId, nObj, now, true)
            }
            val pTitle = shared.lineSequence().firstOrNull()?.take(36)?.ifBlank { "Dari Share" } ?: "Dari Share"
            val pId = "page-${java.util.UUID.randomUUID().toString().take(12)}"
            val pObj = org.json.JSONObject()
                .put("uid", pId)
                .put("title", pTitle)
                .put("content", shared)
                .put("content_text", shared)
                .put("note_uid", inboxNote.syncId)
                .put("notebook_uid", inboxNb.syncId)
                .put("status", "Draft")
                .put("updated_at", now)
            repo.upsertLocalEdit("catatan", "pages", pId, pObj)
            android.widget.Toast.makeText(this, "Teks disimpan ke Catatan → Inbox!", android.widget.Toast.LENGTH_LONG).show()
            intent.action = null
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun CrashRecoveryScreen(
    trace: String,
    onDismiss: () -> Unit,
    onResetCache: () -> Unit,
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrilogyColors.BgRoot)
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Aplikasi Sebelumnya Berhenti (Crash)", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Danger)
        Text(
            "Ketuk 'Salin Error' lalu kirim teksnya agar bisa diperbaiki. " +
                "Pilih 'Coba Buka Lagi' untuk tetap menyimpan data lokal, atau 'Hapus Data Lokal' jika terus crash " +
                "(data di cloud tetap aman — tinggal Sync ulang setelah terbuka).",
            fontSize = 12.sp,
            color = TrilogyColors.TextMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(trace))
                    android.widget.Toast.makeText(context, "Log error disalin!", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                modifier = Modifier.weight(1f)
            ) { Text("Salin Error", fontSize = 12.sp, maxLines = 1) }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            ) { Text("Coba Buka Lagi", fontSize = 12.sp, maxLines = 1) }
        }
        OutlinedButton(
            onClick = onResetCache,
            modifier = Modifier.fillMaxWidth(),
            border = androidx.compose.foundation.BorderStroke(1.dp, TrilogyColors.Danger.copy(alpha = 0.6f))
        ) { Text("Hapus Data Lokal (Perlu Sync Ulang)", fontSize = 12.sp, color = TrilogyColors.Danger, maxLines = 1) }
        Card(
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(trace, fontSize = 10.sp, color = TrilogyColors.TextPrimary, modifier = Modifier.padding(12.dp))
        }
    }
}

private enum class AppTab(val key: String, val label: String, val icon: ImageVector) {
    HOME("home", "Beranda", Icons.Filled.Home),
    PLANER("planer", "Planer", Icons.Filled.CheckCircle),
    KEUANGAN("keuangan", "Keuangan", Icons.Filled.AccountBalanceWallet),
    CATATAN("catatan", "Catatan", Icons.Filled.Book),
    AKUN("akun", "Setelan", Icons.Filled.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrilogyApp(
    store: SecureStore,
    themePreset: String,
    initialModule: String? = null,
    initialKeuTab: Int = 0,
    initialKeuQuickAdd: Boolean = false,
    onThemeChanged: (String) -> Unit,
) {
    val context = LocalContext.current
    val client = remember { SupabaseClient(store) }
    val repo = remember { LocalRepository(context) }
    val scope = rememberCoroutineScope()

    var activeTab by remember {
        mutableStateOf(
            when (initialModule?.lowercase()) {
                "planer" -> AppTab.PLANER
                "keuangan" -> AppTab.KEUANGAN
                "catatan" -> AppTab.CATATAN
                "akun", "settings" -> AppTab.AKUN
                else -> AppTab.HOME
            }
        )
    }
    var appMode by remember { mutableStateOf(store.appMode) }
    var signedIn by remember { mutableStateOf(store.isSignedIn()) }
    var userEmail by remember { mutableStateOf(store.userEmail) }
    var dataRevision by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf("Siap digunakan — offline-first & sync 2 arah aktif.") }
    var isLoading by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var showAuthWarning by remember { mutableStateOf(false) }
    var authWarningMsg by remember { mutableStateOf("") }
    var settingsInitialTab by remember { mutableIntStateOf(0) }
    var showBackupReminder by remember { mutableStateOf(store.isFullBackupDue()) }

    // Schedule unified daily reminder & refresh Planer + Keuangan home widgets automatically
    LaunchedEffect(dataRevision) {
        UnifiedReminderScheduler.scheduleDailySummary(context, repo)
        com.trilogy.workspace.widget.TrilogyPlanerWidget.refreshAll(context)
        runCatching {
            val awm = android.appwidget.AppWidgetManager.getInstance(context)
            val cn = android.content.ComponentName(context, com.trilogy.workspace.widget.TrilogyFinanceWidget::class.java)
            val ids = awm.getAppWidgetIds(cn)
            if (ids.isNotEmpty()) {
                val intent = android.content.Intent(context, com.trilogy.workspace.widget.TrilogyFinanceWidget::class.java).apply {
                    action = android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }

    // Receive live progress & completion events from SyncForegroundService
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: android.content.Intent?) {
                if (intent?.action != SyncForegroundService.ACTION_SYNC_EVENT) return
                val msg = intent.getStringExtra(SyncForegroundService.EXTRA_STATUS) ?: return
                val running = intent.getBooleanExtra(SyncForegroundService.EXTRA_RUNNING, false)
                val finished = intent.getBooleanExtra(SyncForegroundService.EXTRA_FINISHED, false)
                statusMsg = msg
                isLoading = running
                if (finished) {
                    repo.load()
                    dataRevision++
                }
            }
        }
        val filter = android.content.IntentFilter(SyncForegroundService.ACTION_SYNC_EVENT)
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

    // Auto-sync silently when app goes to background (ON_STOP) if dirty records exist
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP &&
                store.autoSyncOnBackground &&
                store.isSignedIn() &&
                repo.countDirty() > 0
            ) {
                try {
                    SyncForegroundService.start(context, forceFullPull = false)
                } catch (_: Exception) {
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Master PIN & Per-Module PIN enforcement (synced from PC)
    var masterUnlocked by remember { mutableStateOf(!PinSecurity.isMasterPinEnabled(repo)) }
    var unlockedModules by remember { mutableStateOf(setOf<String>()) }
    var pendingTab by remember { mutableStateOf<AppTab?>(null) }
    var pinError by remember { mutableStateOf("") }

    fun requestTab(target: AppTab) {
        val isModule = target in listOf(AppTab.PLANER, AppTab.KEUANGAN, AppTab.CATATAN)
        if (isModule && PinSecurity.isModulePinEnabled(repo, target.key) && !unlockedModules.contains(target.key)) {
            pinError = ""
            pendingTab = target
        } else {
            activeTab = target
        }
    }

    fun requestModuleByKey(key: String) {
        val target = AppTab.entries.firstOrNull { it.key == key } ?: AppTab.HOME
        requestTab(target)
    }

    fun triggerSync(forceFullPull: Boolean = false) {
        if (!store.isSignedIn()) {
            authWarningMsg = "Anda belum login ke akun Supabase. Silakan login terlebih dahulu untuk menyinkronkan data."
            showAuthWarning = true
            return
        }
        if (store.encryptRecords && store.passphrase.isEmpty()) {
            authWarningMsg = "Passphrase enkripsi TWENC1 belum diisi. Buka Keamanan & Cloud untuk mengisinya."
            showAuthWarning = true
            return
        }
        isLoading = true
        statusMsg = if (forceFullPull) "Memulai tarik ulang semua data di latar belakang…" else "Memulai sync di latar belakang…"
        try {
            SyncForegroundService.start(context, forceFullPull = forceFullPull)
        } catch (e: Exception) {
            // Fallback in-process if OS restricts foreground start
            scope.launch {
                val res = client.runFullSync(repo, store.passphrase, forceFullPull = forceFullPull) { progressText ->
                    scope.launch { statusMsg = progressText }
                }
                isLoading = false
                res.onSuccess {
                    store.lastSyncAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                    store.lastFullBackupMillis = System.currentTimeMillis()
                    runCatching { TrilogySyncBridge.syncFinanceToPlaner(repo) }
                    dataRevision++
                    statusMsg = if (it.decryptErrors > 0) {
                        "Tersinkron (↑${it.pushedCount}), tapi ${it.decryptErrors} record gagal dekripsi (cek passphrase)."
                    } else {
                        "Sync berhasil! ↑${it.pushedCount} push · Planer ${it.planerCount}, Keuangan ${it.keuanganCount}, Catatan ${it.catatanCount}."
                    }
                }.onFailure {
                    statusMsg = "Sync gagal: ${it.message}"
                }
            }
        }
    }

    // Wave 1: Smart BackHandler (returns to Beranda before exiting app)
    // Auto LAN Delta Sync silently on startup if paired PC is on the same Wi-Fi
    LaunchedEffect(Unit) {
        val lanClient = LanSyncClient(context)
        if (lanClient.isPaired) {
            val found = lanClient.discoverPcOnLan(timeoutMs = 3000)
            if (found != null && found.deviceId == lanClient.deviceId) {
                lanClient.runLanDeltaSync(repo, found.url).onSuccess { r ->
                    dataRevision++
                    statusMsg = "LAN Sync otomatis OK (${r.pulledRows} baris · 0 kuota)"
                    android.widget.Toast.makeText(
                        context,
                        "LAN Sync selesai · 0 kuota",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    BackHandler(enabled = activeTab != AppTab.HOME) {
        activeTab = AppTab.HOME
    }

    // Wave 1: Bottom Nav live badges (matching PC sidebar overdue / active debt indicators)
    val navTodayIso = remember { java.time.LocalDate.now().toString() }
    val planerOverdueBadge = remember(dataRevision) {
        repo.list("planer", "plans").count { r ->
            val st = r.data.optString("status", "")
            val dt = r.data.optString("target_datetime", "").take(10)
            st != "Done" && dt.length == 10 && dt < navTodayIso
        }
    }
    val keuanganDebtBadge = remember(dataRevision) {
        repo.list("keuangan", "debts").count { it.data.optString("status", "Aktif") == "Aktif" }
    }
    var showGlobalCalendar by remember { mutableStateOf(false) }
    var showGlobalInsights by remember { mutableStateOf(false) }
    var showGlobalAutomations by remember { mutableStateOf(false) }
    var showGlobalClock by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = TrilogyColors.BgRoot,
        floatingActionButton = {
            if (activeTab == AppTab.HOME) {
                FloatingActionButton(
                    onClick = { showQuickAdd = true },
                    containerColor = TrilogyColors.Accent,
                    contentColor = TrilogyColors.TextPrimary
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Quick Add")
                }
            }
        },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TrilogyColors.BgRoot,
                    titleContentColor = TrilogyColors.TextPrimary
                ),
                title = {
                    Column {
                        Text("Trilogy", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            if (signedIn) userEmail.ifEmpty { "Terhubung" } else "Belum login",
                            fontSize = 11.sp,
                            color = if (signedIn) TrilogyColors.Ok else TrilogyColors.Warn
                        )
                    }
                },
                actions = {
                    if (appMode == "Dalam") {
                        IconButton(onClick = { showGlobalSearch = true }) {
                            Icon(Icons.Filled.Search, contentDescription = "Cari lintas modul", tint = TrilogyColors.TextPrimary)
                        }
                    }
                    TextButton(onClick = { showModeMenu = true }) {
                        Text("Mode $appMode ▾", fontSize = 11.sp, color = TrilogyColors.Secondary, fontWeight = FontWeight.SemiBold)
                    }
                    DropdownMenu(
                        expanded = showModeMenu,
                        onDismissRequest = { showModeMenu = false }
                    ) {
                        listOf("Ringan", "Menengah", "Dalam").forEach { m ->
                            DropdownMenuItem(
                                text = { Text("Mode $m") },
                                onClick = {
                                    store.appMode = m
                                    appMode = m
                                    showModeMenu = false
                                }
                            )
                        }
                    }
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 12.dp),
                            color = TrilogyColors.Secondary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        IconButton(onClick = { triggerSync() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Sync", tint = TrilogyColors.Secondary)
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = TrilogyColors.BgSurface) {
                AppTab.entries.forEach { tab ->
                    val badgeCount = when (tab) {
                        AppTab.PLANER -> planerOverdueBadge
                        AppTab.KEUANGAN -> keuanganDebtBadge
                        else -> 0
                    }
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { requestTab(tab) },
                        icon = {
                            if (badgeCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = if (tab == AppTab.PLANER) TrilogyColors.PlanerRed else TrilogyColors.KeuanganOrange,
                                            contentColor = Color.White,
                                        ) {
                                            Text(if (badgeCount > 9) "9+" else "$badgeCount", fontSize = 9.sp)
                                        }
                                    }
                                ) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TrilogyColors.TextPrimary,
                            selectedTextColor = TrilogyColors.Secondary,
                            indicatorColor = TrilogyColors.Accent,
                            unselectedIconColor = TrilogyColors.TextMuted,
                            unselectedTextColor = TrilogyColors.TextMuted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TrilogyColors.BgRoot)
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                AppTab.HOME -> HomeScreen(
                    repo = repo,
                    revision = dataRevision,
                    signedIn = signedIn,
                    statusMsg = statusMsg,
                    appMode = appMode,
                    onSyncClick = { triggerSync() },
                    onOpenAccount = {
                        settingsInitialTab = 0
                        activeTab = AppTab.AKUN
                    },
                    onNavigateModule = { key -> requestModuleByKey(key) }
                )

                AppTab.PLANER -> PlanerScreen(
                    repo = repo,
                    revision = dataRevision,
                    onDataChanged = { msg ->
                        statusMsg = msg
                        dataRevision++
                    }
                )

                AppTab.KEUANGAN -> KeuanganScreen(
                    repo = repo,
                    revision = dataRevision,
                    initialSubTab = initialKeuTab,
                    initialQuickAdd = initialKeuQuickAdd,
                    onDataChanged = { msg ->
                        statusMsg = msg
                        dataRevision++
                    }
                )

                AppTab.CATATAN -> CatatanScreen(
                    repo = repo,
                    revision = dataRevision,
                    onDataChanged = { msg ->
                        statusMsg = msg
                        dataRevision++
                    },
                    onNavigateModule = { key -> requestModuleByKey(key) }
                )

                AppTab.AKUN -> SettingsScreen(
                    store = store,
                    client = client,
                    repo = repo,
                    revision = dataRevision,
                    signedIn = signedIn,
                    statusMsg = statusMsg,
                    appMode = appMode,
                    themePreset = themePreset,
                    initialTab = settingsInitialTab,
                    onModeChanged = { m ->
                        store.appMode = m
                        appMode = m
                    },
                    onThemeChanged = onThemeChanged,
                    onAuthChanged = { isNowSigned, email, msg ->
                        signedIn = isNowSigned
                        userEmail = email
                        statusMsg = msg
                    },
                    onSync = { triggerSync(forceFullPull = false) },
                    onFullSync = { triggerSync(forceFullPull = true) },
                    onDataChanged = { dataRevision++ }
                )
            }
        }
    }

    if (showQuickAdd) {
        var qTab by remember { mutableIntStateOf(0) } // 0=Rencana, 1=Transaksi, 2=Catatan
        var qTitle by remember { mutableStateOf("") }
        var qAmount by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showQuickAdd = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Quick Add", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Rencana", "Transaksi", "Catatan").forEachIndexed { idx, lbl ->
                            FilterChip(selected = qTab == idx, onClick = { qTab = idx }, label = { Text(lbl, fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(
                        value = qTitle,
                        onValueChange = { qTitle = it },
                        label = { Text(when (qTab) { 0 -> "Judul Rencana"; 1 -> "Nama Transaksi"; else -> "Judul Catatan" }) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (qTab == 1) {
                        OutlinedTextField(
                            value = qAmount,
                            onValueChange = { qAmount = it },
                            label = { Text("Nominal Pengeluaran (Rp)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = qTitle.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        val nowIso = java.time.Instant.now().toString()
                        val title = qTitle.trim()
                        when (qTab) {
                            0 -> {
                                val sid = "plan-q-${java.util.UUID.randomUUID().toString().take(10)}"
                                repo.upsertLocalEdit(
                                    "planer", "plans", sid,
                                    org.json.JSONObject().put("sync_id", sid).put("name", title).put("plan_type", "Tugas").put("status", "Not Started").put("progress", 0).put("target_datetime", nowStr.take(10))
                                )
                                statusMsg = "Rencana cepat '$title' ditambahkan!"
                            }
                            1 -> {
                                val amt = qAmount.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                                if (amt > 0.0) {
                                    val sid = "tx-q-${java.util.UUID.randomUUID().toString().take(10)}"
                                    repo.upsertLocalEdit(
                                        "keuangan", "transactions", sid,
                                        org.json.JSONObject().put("tx_type", "expense").put("currency", "Rp").put("amount", amt).put("amount_idr", amt).put("item_name", title).put("account_name", "Belum Ditentukan").put("occurred_at", nowStr).put("created_at", nowStr)
                                    )
                                    statusMsg = "Pengeluaran cepat '$title' ditambahkan!"
                                }
                            }
                            else -> {
                                val sid = "page-q-${java.util.UUID.randomUUID().toString().take(10)}"
                                val firstNb = repo.list("catatan", "notebooks").firstOrNull()?.syncId ?: ""
                                val firstNote = repo.list("catatan", "notes").firstOrNull()?.syncId ?: ""
                                repo.upsertLocalEdit(
                                    "catatan", "pages", sid,
                                    org.json.JSONObject().put("uid", sid).put("title", title).put("content", "").put("content_text", "").put("note_uid", firstNote).put("notebook_uid", firstNb).put("updated_at", nowIso)
                                )
                                statusMsg = "Catatan cepat '$title' ditambahkan!"
                            }
                        }
                        dataRevision++
                        showQuickAdd = false
                    }
                ) { Text("Tambah") }
            },
            dismissButton = {
                TextButton(onClick = { showQuickAdd = false }) { Text("Batal") }
            }
        )
    }

    if (showBackupReminder && signedIn) {
        AlertDialog(
            onDismissRequest = { showBackupReminder = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Pengingat Backup & Sync", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Sudah melewati interval ${store.reminderHours} jam sejak backup/sync terakhir. Ingin sinkronkan sekarang atau tunda?",
                    fontSize = 12.sp,
                    color = TrilogyColors.TextMuted
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        showBackupReminder = false
                        triggerSync(forceFullPull = false)
                    }
                ) { Text("Backup Sekarang") }
            },
            dismissButton = {
                TextButton(onClick = {
                    store.snoozeBackupReminder(2)
                    showBackupReminder = false
                }) { Text("Tunda 2 Jam") }
            }
        )
    }

    if (showAuthWarning) {
        AlertDialog(
            onDismissRequest = { showAuthWarning = false },
            containerColor = TrilogyColors.BgSurface,
            icon = {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = "Peringatan",
                    tint = TrilogyColors.Warn
                )
            },
            title = {
                Text(
                    if (!store.isSignedIn()) "Anda Belum Login" else "Passphrase Belum Diisi",
                    color = TrilogyColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(authWarningMsg, fontSize = 13.sp, color = TrilogyColors.TextMuted)
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        showAuthWarning = false
                        settingsInitialTab = 2 // Langsung ke tab Keamanan & Cloud (form login)
                        activeTab = AppTab.AKUN
                    }
                ) { Text(if (!store.isSignedIn()) "Login Sekarang" else "Isi Passphrase", color = TrilogyColors.TextPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showAuthWarning = false }) { Text("Nanti") }
            }
        )
    }

    if (showGlobalSearch) {
        GlobalSearchDialog(
            repo = repo,
            revision = dataRevision,
            onDismiss = { showGlobalSearch = false },
            onSelectModule = { key -> requestModuleByKey(key) },
            onDataChanged = { dataRevision++ },
            onOpenTool = { tool ->
                showGlobalSearch = false
                when (tool) {
                    "calendar" -> showGlobalCalendar = true
                    "insights" -> showGlobalInsights = true
                    "automations" -> showGlobalAutomations = true
                    "backup" -> TrilogyBundleBackup.exportBundle(context, repo)
                    "clock" -> showGlobalClock = true
                }
            }
        )
    }

    if (showGlobalCalendar) {
        UnifiedCalendarDialog(
            plans = repo.list("planer", "plans"),
            debts = repo.list("keuangan", "debts"),
            goals = repo.list("keuangan", "savings_goals"),
            pages = repo.list("catatan", "pages"),
            txs = repo.list("keuangan", "transactions"),
            repo = repo,
            onDataChanged = { dataRevision++ },
            onDismiss = { showGlobalCalendar = false },
            onNavigateModule = { mod ->
                showGlobalCalendar = false
                requestModuleByKey(mod)
            },
        )
    }
    if (showGlobalInsights) {
        val gTxs = remember(dataRevision) { repo.list("keuangan", "transactions") }
        val gNet = remember(gTxs) {
            var inc = 0.0
            var exp = 0.0
            gTxs.forEach { r ->
                val t = r.data.optString("tx_type", r.data.optString("type", "")).lowercase()
                val a = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
                if (t == "income" || t == "pemasukan") inc += a
                else if (t == "expense" || t == "pengeluaran") exp += a
            }
            inc - exp
        }
        SmartInsightsDialog(
            netBalance = gNet,
            txs = gTxs,
            plans = repo.list("planer", "plans"),
            pages = repo.list("catatan", "pages"),
            onDismiss = { showGlobalInsights = false },
        )
    }
    if (showGlobalClock) {
        DualRingClockSheet(
            initialTime = "09:00",
            onDismiss = { showGlobalClock = false },
            onSelect = { hhmm ->
                statusMsg = "Jam dipilih: $hhmm"
                showGlobalClock = false
            },
        )
    }
    if (showGlobalAutomations) {
        val aTxs = remember(dataRevision) { repo.list("keuangan", "transactions") }
        val aNet = remember(aTxs) {
            var inc = 0.0
            var exp = 0.0
            aTxs.forEach { r ->
                val t = r.data.optString("tx_type", r.data.optString("type", "")).lowercase()
                val a = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
                if (t == "income" || t == "pemasukan") inc += a
                else if (t == "expense" || t == "pengeluaran") exp += a
            }
            inc - exp
        }
        AutomationsDialog(
            netBalance = aNet,
            goals = repo.list("keuangan", "savings_goals"),
            overdueCount = planerOverdueBadge,
            onDismiss = { showGlobalAutomations = false },
            onNavigateModule = { mod ->
                showGlobalAutomations = false
                requestModuleByKey(mod)
            },
        )
    }

    // Master PIN Lock Dialog (if enabled in synced settings)
    if (!masterUnlocked && PinSecurity.isMasterPinEnabled(repo)) {
        var pinInput by remember { mutableStateOf("") }
        var showPin by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {},
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Kunci Master PIN Trilogy", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Masukkan Master PIN yang diatur di PC untuk membuka aplikasi.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it; pinError = "" },
                        label = { Text("Master PIN") },
                        singleLine = true,
                        visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPin = !showPin }) {
                                Icon(if (showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle PIN")
                            }
                        }
                    )
                    if (pinError.isNotEmpty()) Text(pinError, fontSize = 11.sp, color = TrilogyColors.Danger)
                    val ctxBio = LocalContext.current
                    val canBio = remember(ctxBio) {
                        BiometricManager.from(ctxBio).canAuthenticate(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
                        ) == BiometricManager.BIOMETRIC_SUCCESS
                    }
                    if (canBio && ctxBio is FragmentActivity) {
                        OutlinedButton(
                            onClick = {
                                val exec = ContextCompat.getMainExecutor(ctxBio)
                                val prompt = BiometricPrompt(
                                    ctxBio,
                                    exec,
                                    object : BiometricPrompt.AuthenticationCallback() {
                                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                            masterUnlocked = true
                                            pinError = ""
                                        }
                                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                            pinError = errString.toString()
                                        }
                                    }
                                )
                                val info = BiometricPrompt.PromptInfo.Builder()
                                    .setTitle("Buka Trilogy Workspace")
                                    .setSubtitle("Gunakan sidik jari atau wajah")
                                    .setNegativeButtonText("Pakai PIN")
                                    .build()
                                prompt.authenticate(info)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Sidik Jari / Face Unlock", fontSize = 12.sp, color = TrilogyColors.Secondary) }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (PinSecurity.verifyMasterPin(repo, pinInput)) {
                            masterUnlocked = true
                            pinError = ""
                        } else {
                            pinError = "Master PIN salah."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Buka") }
            }
        )
    }

    // Per-Subapplication PIN Dialog
    pendingTab?.let { target ->
        var pinInput by remember(target.key) { mutableStateOf("") }
        var showPin by remember(target.key) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pendingTab = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("PIN ${target.label}", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Subaplikasi ${target.label} dikunci. Masukkan PIN untuk melanjutkan.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it; pinError = "" },
                        label = { Text("PIN ${target.label}") },
                        singleLine = true,
                        visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPin = !showPin }) {
                                Icon(if (showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle PIN")
                            }
                        }
                    )
                    if (pinError.isNotEmpty()) Text(pinError, fontSize = 11.sp, color = TrilogyColors.Danger)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (PinSecurity.verifyModulePin(repo, target.key, pinInput)) {
                            unlockedModules = unlockedModules + target.key
                            activeTab = target
                            pendingTab = null
                            pinError = ""
                        } else {
                            pinError = "PIN ${target.label} salah."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Buka") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTab = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun AccountScreen(
    store: SecureStore,
    client: SupabaseClient,
    signedIn: Boolean,
    statusMsg: String,
    appMode: String,
    themePreset: String,
    onModeChanged: (String) -> Unit,
    onThemeChanged: (String) -> Unit,
    onAuthChanged: (Boolean, String, String) -> Unit,
    onSync: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(store.userEmail) }
    var password by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf(store.passphrase) }
    var showPw by remember { mutableStateOf(false) }
    var showPp by remember { mutableStateOf(false) }

    // 1. Akun & Cloud Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Akun Supabase & Android Keystore", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TrilogyColors.TextPrimary)
            Text(statusMsg, fontSize = 12.sp, color = TrilogyColors.TextMuted)

            if (!signedIn) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPw = !showPw }) {
                            Icon(if (showPw) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle password")
                        }
                    }
                )
                Button(
                    onClick = {
                        scope.launch {
                            val res = client.signIn(email, password)
                            res.onSuccess {
                                onAuthChanged(true, it, "Login berhasil sebagai $it")
                            }.onFailure {
                                onAuthChanged(false, "", "Login gagal: ${it.message}")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Login") }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(store.userEmail, color = TrilogyColors.Ok, fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = {
                        store.clearSession()
                        onAuthChanged(false, "", "Berhasil logout.")
                    }) { Text("Logout") }
                }
            }

            OutlinedTextField(
                value = passphrase,
                onValueChange = {
                    passphrase = it
                    store.passphrase = it
                },
                label = { Text("Passphrase Enkripsi TWENC1 (Disimpan di Keystore)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (showPp) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPp = !showPp }) {
                        Icon(if (showPp) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle passphrase")
                    }
                }
            )
            Text(
                "Cukup diisi 1× di HP ini — tersimpan terenkripsi di Android Keystore sehingga tidak perlu diketik ulang.",
                fontSize = 11.sp,
                color = TrilogyColors.TextMuted
            )

            Button(
                onClick = onSync,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
            ) { Text("Sinkron & Verifikasi Dekripsi") }
        }
    }

    // 2. Pengaturan Mode & Tema (mirroring PC Settings)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Mode Aplikasi & Tema", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TrilogyColors.TextPrimary)
            Text("Mode Penyatuan:", fontSize = 12.sp, color = TrilogyColors.TextMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Ringan", "Menengah", "Dalam").forEach { m ->
                    FilterChip(
                        selected = appMode == m,
                        onClick = { onModeChanged(m) },
                        label = { Text(m, fontSize = 12.sp) }
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text("Preset Tema Warna:", fontSize = 12.sp, color = TrilogyColors.TextMuted)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrilogyThemes.presets.forEach { preset ->
                    FilterChip(
                        selected = themePreset == preset.key,
                        onClick = { onThemeChanged(preset.key) },
                        label = { Text(preset.label, fontSize = 11.sp) }
                    )
                }
            }
        }
    }
}
