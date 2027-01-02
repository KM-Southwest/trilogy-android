package com.trilogy.workspace.ui.screens

import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.cloud.PinSecurity
import com.trilogy.workspace.cloud.SecureStore
import com.trilogy.workspace.cloud.SupabaseClient
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import com.trilogy.workspace.ui.theme.TrilogyThemes
import kotlinx.coroutines.launch

/**
 * Pengaturan Trilogy Workspace (4 Tab) — identik dengan dialog Pengaturan PC `.exe`:
 * 1. Umum & Mode
 * 2. Tema
 * 3. Keamanan & Cloud
 * 4. Backup & Sistem
 */
@Composable
fun SettingsScreen(
    store: SecureStore,
    client: SupabaseClient,
    repo: LocalRepository,
    revision: Int,
    signedIn: Boolean,
    statusMsg: String,
    appMode: String,
    themePreset: String,
    initialTab: Int = 0,
    onModeChanged: (String) -> Unit,
    onThemeChanged: (String) -> Unit,
    onAuthChanged: (Boolean, String, String) -> Unit,
    onSync: () -> Unit,
    onFullSync: () -> Unit = onSync,
    onDataChanged: () -> Unit = {},
) {
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val tabs = listOf("Umum & Mode", "Tema", "Keamanan & Cloud", "Backup & Sistem")
    val tabScroll = rememberScrollState()

    LaunchedEffect(activeTab) {
        if (activeTab >= 2) {
            tabScroll.animateScrollTo(tabScroll.maxValue)
        } else {
            tabScroll.animateScrollTo(0)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(
                "Pengaturan Trilogy Workspace",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TrilogyColors.TextPrimary
            )
            Text(
                "Atur mode aplikasi, tema, keamanan, cloud backup, dan sinkronisasi.",
                fontSize = 11.sp,
                color = TrilogyColors.TextMuted
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(tabScroll),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                FilterChip(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    label = { Text(label, fontSize = 12.sp) }
                )
            }
        }

        when (activeTab) {
            0 -> GeneralModeTab(appMode = appMode, onModeChanged = onModeChanged)
            1 -> ThemeTab(themePreset = themePreset, onThemeChanged = onThemeChanged)
            2 -> SecurityCloudTab(
                store = store,
                client = client,
                repo = repo,
                revision = revision,
                signedIn = signedIn,
                statusMsg = statusMsg,
                onAuthChanged = onAuthChanged,
                onSync = onSync,
                onDataChanged = onDataChanged
            )
            else -> BackupSystemTab(
                store = store,
                repo = repo,
                revision = revision,
                onSync = onSync,
                onFullSync = onFullSync,
                onDataChanged = onDataChanged
            )
        }
    }
}

@Composable
private fun GeneralModeTab(appMode: String, onModeChanged: (String) -> Unit) {
    val modes = listOf(
        Triple("Ringan", "Mode Ringan", "Fokus & minimalis: pindah mulus antar Planer, Keuangan, dan Catatan."),
        Triple("Menengah", "Mode Menengah", "Terhubung: Mode Ringan + Beranda Gabungan (ringkasan harian 3 aplikasi)."),
        Triple("Dalam", "Mode Dalam", "Penuh (Super-App): Mode Menengah + Cari global & sinkronisasi lintas modul."),
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Mode Penyatuan Aplikasi",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TrilogyColors.TextPrimary
            )
            modes.forEach { (key, title, desc) ->
                val selected = appMode == key
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) TrilogyColors.BgCard else TrilogyColors.BgRoot.copy(alpha = 0.4f))
                        .clickable { onModeChanged(key) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = { onModeChanged(key) })
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TrilogyColors.TextPrimary)
                        Text(desc, fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeTab(themePreset: String, onThemeChanged: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Preset Tema Warna", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TrilogyColors.TextPrimary)
            TrilogyThemes.presets.forEach { preset ->
                val selected = themePreset == preset.key
                Card(
                    onClick = { onThemeChanged(preset.key) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = preset.bgSurface),
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) preset.accentBright else preset.bgCard),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(preset.accent))
                            Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(preset.secondary))
                            Text(preset.label, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary, fontSize = 13.sp)
                        }
                        if (selected) {
                            Text("Aktif", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Ok)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityCloudTab(
    store: SecureStore,
    client: SupabaseClient,
    repo: LocalRepository,
    revision: Int,
    signedIn: Boolean,
    statusMsg: String,
    onAuthChanged: (Boolean, String, String) -> Unit,
    onSync: () -> Unit,
    onDataChanged: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(store.userEmail) }
    var password by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf(store.passphrase) }
    var syncLocked by remember { mutableStateOf(store.syncLockedNotebooks) }
    var showPw by remember { mutableStateOf(false) }
    var showPp by remember { mutableStateOf(false) }
    var pinEditTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val ctx = LocalContext.current

    val masterOn = remember(revision) { PinSecurity.isMasterPinEnabled(repo) }
    val planerPinOn = remember(revision) { PinSecurity.isModulePinEnabled(repo, "planer") }
    val keuanganPinOn = remember(revision) { PinSecurity.isModulePinEnabled(repo, "keuangan") }
    val catatanPinOn = remember(revision) { PinSecurity.isModulePinEnabled(repo, "catatan") }

    // Render Cloud/Login card FIRST when signed out so user immediately sees login form!
    val cloudCard: @Composable () -> Unit = {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("CLOUD SYNC & BACKUP (SUPABASE)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
            Text(statusMsg, fontSize = 11.sp, color = TrilogyColors.Secondary)

            if (!signedIn) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Supabase") },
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
                    Text(store.userEmail, color = TrilogyColors.Ok, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedButton(onClick = {
                        store.clearSession()
                        onAuthChanged(false, "", "Berhasil logout.")
                    }) { Text("Logout", fontSize = 11.sp) }
                }
            }

            OutlinedTextField(
                value = passphrase,
                onValueChange = {
                    passphrase = it
                    store.passphrase = it
                },
                label = { Text("Passphrase Enkripsi TWENC1 (Keystore)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (showPp) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPp = !showPp }) {
                        Icon(if (showPp) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle passphrase")
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tampilkan Notebook Terkunci", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                    Text("Tetap terenkripsi TWENC1 & terkunci password.", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                }
                Switch(
                    checked = syncLocked,
                    onCheckedChange = {
                        syncLocked = it
                        store.syncLockedNotebooks = it
                    }
                )
            }

            Button(
                onClick = onSync,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
            ) {
                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sinkronkan Sekarang")
            }
        }
    }
    }

    val pinCards: @Composable () -> Unit = {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("KUNCI UTAMA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
                PinStatusRow(
                    icon = Icons.Filled.Lock,
                    title = "Master PIN Trilogy",
                    subtitle = "Diatur di PC/HP & otomatis tersinkron 2 arah.",
                    enabled = masterOn,
                    onClick = { pinEditTarget = "master" to "Master PIN Trilogy" }
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PIN PER SUBAPLIKASI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
                PinStatusRow(Icons.Filled.CheckCircle, "Planer", "Walk the Talk", planerPinOn) { pinEditTarget = "planer" to "Planer" }
                PinStatusRow(Icons.Filled.AccountBalanceWallet, "Keuangan", "Rise with Purpose", keuanganPinOn) { pinEditTarget = "keuangan" to "Keuangan" }
                PinStatusRow(Icons.Filled.Book, "Catatan", "Rebound with Pride · kunci per notebook tetap aktif", catatanPinOn) { pinEditTarget = "catatan" to "Catatan" }
            }
        }
    }

    pinEditTarget?.let { (key, label) ->
        var newPin by remember(key) { mutableStateOf("") }
        var showPin by remember(key) { mutableStateOf(false) }
        val isOn = if (key == "master") masterOn else PinSecurity.isModulePinEnabled(repo, key)
        AlertDialog(
            onDismissRequest = { pinEditTarget = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Atur $label", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Minimal 4 karakter. Otomatis disinkronkan ke PC saat Sync.", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it },
                        label = { Text("PIN Baru") },
                        singleLine = true,
                        visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPin = !showPin }) {
                                Icon(if (showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle PIN")
                            }
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newPin.trim().length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        if (key == "master") PinSecurity.setMasterPin(repo, newPin.trim())
                        else PinSecurity.setModulePin(repo, key, newPin.trim())
                        pinEditTarget = null
                        onDataChanged()
                        Toast.makeText(ctx, "$label diaktifkan & siap sync!", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                Row {
                    if (isOn) {
                        TextButton(onClick = {
                            if (key == "master") PinSecurity.disableMasterPin(repo)
                            else PinSecurity.disableModulePin(repo, key)
                            pinEditTarget = null
                            onDataChanged()
                            Toast.makeText(ctx, "$label dimatikan.", Toast.LENGTH_SHORT).show()
                        }) { Text("Matikan", color = TrilogyColors.Danger) }
                    }
                    TextButton(onClick = { pinEditTarget = null }) { Text("Batal") }
                }
            }
        )
    }

    if (!signedIn) {
        cloudCard()
        pinCards()
    } else {
        pinCards()
        cloudCard()
    }
}

@Composable
private fun BackupSystemTab(
    store: SecureStore,
    repo: LocalRepository,
    revision: Int,
    onSync: () -> Unit,
    onFullSync: () -> Unit = onSync,
    onDataChanged: () -> Unit = {},
) {
    val dirtyCount = remember(revision) { repo.countDirty() }
    val plansCount = remember(revision) { repo.list("planer", "plans").size }
    val txCount = remember(revision) { repo.list("keuangan", "transactions").size }
    val pagesCount = remember(revision) { repo.list("catatan", "pages").size }
    var hoursText by remember { mutableStateOf(store.reminderHours.toString()) }
    var autoSyncBg by remember { mutableStateOf(store.autoSyncOnBackground) }
    val ctx = LocalContext.current

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val json = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val cnt = repo.importJsonString(json)
                onDataChanged()
                Toast.makeText(ctx, "Restore berhasil: $cnt record dimuat!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Gagal restore: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("STATUS DATA LOKAL & SYNC", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
            Text("Sync terakhir: ${store.lastSyncAt.ifEmpty { "Belum pernah" }}", fontSize = 12.sp, color = TrilogyColors.TextPrimary)
            Text("Mode: Incremental Delta Sync (< 1 dtk setelah sync pertama)", fontSize = 10.sp, color = TrilogyColors.Ok)
            Text("Antrean upload (isDirty): $dirtyCount record", fontSize = 12.sp, color = if (dirtyCount > 0) TrilogyColors.Warn else TrilogyColors.Ok)
            Text("Cache lokal: $plansCount rencana · $txCount transaksi · $pagesCount halaman", fontSize = 11.sp, color = TrilogyColors.TextMuted)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Sync Saat Aplikasi Ditutup", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                    Text("Otomatis unggah perubahan lokal saat ke background.", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                }
                Switch(checked = autoSyncBg, onCheckedChange = { autoSyncBg = it; store.autoSyncOnBackground = it })
            }
            OutlinedTextField(
                value = hoursText,
                onValueChange = { raw ->
                    hoursText = raw.filter { it.isDigit() }
                    hoursText.toIntOrNull()?.let { store.reminderHours = it }
                },
                label = { Text("Interval Pengingat Backup Penuh (jam)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onSync,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Delta Sync", fontSize = 12.sp) }
                OutlinedButton(onClick = onFullSync, modifier = Modifier.weight(1f)) {
                    Text("Tarik Ulang Semua", fontSize = 11.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        try {
                            val bytes = repo.exportJsonString().toByteArray(Charsets.UTF_8)
                            val fileName = "Trilogy_Snapshot_${LocalDate.now()}.json"
                            val path = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val cv = ContentValues().apply {
                                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                                }
                                val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                                    ?: throw IllegalStateException("Gagal membuat snapshot.")
                                ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                "Downloads/$fileName"
                            } else {
                                val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: ctx.filesDir
                                val target = File(dir, fileName)
                                FileOutputStream(target).use { it.write(bytes) }
                                target.absolutePath
                            }
                            store.lastFullBackupMillis = System.currentTimeMillis()
                            Toast.makeText(ctx, "Backup tersimpan: $path", Toast.LENGTH_LONG).show()
                        } catch (e: Exception) {
                            Toast.makeText(ctx, "Gagal backup: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                ) { Text("Backup Snapshot", fontSize = 11.sp) }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) }
                ) { Text("Restore Snapshot", fontSize = 11.sp) }
            }
        }
    }

    LanSyncCard(repo = repo, onDataChanged = onDataChanged)

    var showResetDialog by remember { mutableStateOf(false) }
    var resetBusy by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.Danger.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Zona Berbahaya — Reset Data Subaplikasi", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TrilogyColors.Danger)
            Text(
                "Hapus permanen data 1 subaplikasi saja. Wajib konfirmasi ketik 'RESET' + password akun Supabase sebelum penghapusan dijalankan.",
                fontSize = 11.sp,
                color = TrilogyColors.TextMuted
            )
            OutlinedButton(
                onClick = { showResetDialog = true },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, TrilogyColors.Danger.copy(alpha = 0.6f))
            ) {
                Text("Reset Data Subaplikasi…", fontSize = 12.sp, color = TrilogyColors.Danger, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showResetDialog) {
        val signedIn = store.isSignedIn()
        var selectedMod by remember { mutableStateOf("keuangan") }
        var alsoCloud by remember { mutableStateOf(signedIn) }
        var confirmTxt by remember { mutableStateOf("") }
        var pwTxt by remember { mutableStateOf("") }
        var errMsg by remember { mutableStateOf("") }
        val modOptions = listOf(
            "planer" to "Planer",
            "keuangan" to "Keuangan",
            "catatan" to "Catatan"
        )
        AlertDialog(
            onDismissRequest = { if (!resetBusy) showResetDialog = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Reset Data — Konfirmasi Ganda", color = TrilogyColors.Danger, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih subaplikasi yang akan direset:", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        modOptions.forEach { (k, lbl) ->
                            FilterChip(
                                selected = selectedMod == k,
                                onClick = { selectedMod = k },
                                label = { Text(lbl, fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = alsoCloud,
                            onCheckedChange = { alsoCloud = it },
                            enabled = signedIn
                        )
                        Text(
                            if (signedIn) "Hapus juga data modul ini di Supabase" else "Cloud tidak aktif (belum login)",
                            fontSize = 11.sp,
                            color = TrilogyColors.TextPrimary
                        )
                    }
                    OutlinedTextField(
                        value = confirmTxt,
                        onValueChange = { confirmTxt = it; errMsg = "" },
                        label = { Text("Ketik persis: RESET") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (signedIn) {
                        OutlinedTextField(
                            value = pwTxt,
                            onValueChange = { pwTxt = it; errMsg = "" },
                            label = { Text("Password Akun Supabase") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (errMsg.isNotBlank()) {
                        Text(errMsg, fontSize = 11.sp, color = TrilogyColors.Danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !resetBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Danger, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        if (confirmTxt.trim() != "RESET") {
                            errMsg = "Wajib ketik persis kata 'RESET'."
                            return@Button
                        }
                        if (signedIn && pwTxt.isEmpty()) {
                            errMsg = "Password akun Supabase wajib diisi."
                            return@Button
                        }
                        resetBusy = true
                        errMsg = ""
                        scope.launch {
                            try {
                                val client = SupabaseClient(store)
                                if (signedIn) {
                                    val authRes = client.signIn(store.userEmail, pwTxt)
                                    if (authRes.isFailure) {
                                        errMsg = "Password Supabase salah atau gagal verifikasi."
                                        resetBusy = false
                                        return@launch
                                    }
                                    if (alsoCloud) {
                                        val delRes = client.deleteModuleRecords(selectedMod)
                                        if (delRes.isFailure) {
                                            errMsg = delRes.exceptionOrNull()?.message ?: "Gagal menghapus data cloud."
                                            resetBusy = false
                                            return@launch
                                        }
                                    }
                                }
                                repo.clearModule(selectedMod)
                                store.lastSyncIso = ""
                                val scopeLbl = if (signedIn && alsoCloud) "lokal + Supabase" else "lokal"
                                Toast.makeText(ctx, "Data $selectedMod ($scopeLbl) berhasil direset.", Toast.LENGTH_LONG).show()
                                onDataChanged()
                                resetBusy = false
                                showResetDialog = false
                            } catch (e: Exception) {
                                errMsg = e.message ?: "Gagal reset data."
                                resetBusy = false
                            }
                        }
                    }
                ) { Text(if (resetBusy) "Memproses…" else "Reset Permanen") }
            },
            dismissButton = {
                TextButton(enabled = !resetBusy, onClick = { showResetDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun PinStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = TrilogyColors.Secondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TrilogyColors.TextPrimary)
                Text(subtitle, fontSize = 10.sp, color = TrilogyColors.TextMuted)
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (enabled) TrilogyColors.Ok.copy(alpha = 0.2f) else TrilogyColors.BgCard)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                if (enabled) "Aktif" else "Off",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) TrilogyColors.Ok else TrilogyColors.TextMuted
            )
        }
    }
}
