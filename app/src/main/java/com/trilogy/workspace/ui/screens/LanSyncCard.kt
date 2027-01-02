package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.trilogy.workspace.cloud.LanSyncClient
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import kotlinx.coroutines.launch

@Composable
fun LanSyncCard(
    repo: LocalRepository,
    onDataChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    val client = remember { LanSyncClient(ctx) }
    val scope = rememberCoroutineScope()

    var pairedDevice by remember { mutableStateOf(client.deviceId) }
    var pcUrl by remember { mutableStateOf(client.lastUrl.ifBlank { "http://192.168.1." }) }
    var syncPin by remember { mutableStateOf("") }
    var qrInput by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf(if (client.isPaired) "Terpasang dengan ${client.deviceId} (${client.lastUrl})" else "Belum di-pair dengan PC") }
    var busy by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(client.getSyncHistory()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.Secondary.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Wi-Fi / QR Auto Delta Sync (0 Kuota)",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TrilogyColors.Secondary,
            )
            Text(msg, fontSize = 11.sp, color = TrilogyColors.TextMuted)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            msg = "Mencari PC di Wi-Fi (UDP Beacon 5059)..."
                            val found = client.discoverPcOnLan(4500)
                            if (found != null) {
                                pcUrl = found.url
                                msg = "Ditemukan: ${found.deviceId} di ${found.url}"
                            } else {
                                msg = "PC belum terdeteksi. Pastikan QR Sync aktif di tab Transfer PC."
                            }
                            busy = false
                        }
                    },
                ) { Text("Cari PC (Auto)", fontSize = 11.sp, color = TrilogyColors.TextPrimary, maxLines = 1) }

                if (pairedDevice.isNotBlank()) {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrilogyColors.Accent,
                            contentColor = TrilogyColors.TextPrimary,
                        ),
                        onClick = {
                            scope.launch {
                                busy = true
                                msg = "Menjalankan LAN Delta Sync..."
                                client.runLanDeltaSync(repo, pcUrl).onSuccess { r ->
                                    onDataChanged()
                                    history = client.getSyncHistory()
                                    msg = "LAN Sync OK! (${r.pulledRows} baris • ${r.url})"
                                }.onFailure { err ->
                                    msg = "Gagal: ${err.message}"
                                }
                                busy = false
                            }
                        },
                    ) { Text("Sync LAN", fontSize = 11.sp, maxLines = 1) }
                }
            }

            if (pairedDevice.isBlank()) {
                OutlinedTextField(
                    value = pcUrl,
                    onValueChange = { pcUrl = it },
                    label = { Text("URL PC (mis. http://192.168.1.231:5050)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = syncPin,
                    onValueChange = { syncPin = it },
                    label = { Text("PIN QR Sync (jika diatur di PC)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TrilogyColors.Accent,
                        contentColor = TrilogyColors.TextPrimary,
                    ),
                    onClick = {
                        scope.launch {
                            busy = true
                            client.pairWithPc(pcUrl, syncPin).onSuccess { did ->
                                pairedDevice = did
                                msg = "Berhasil pair 1× dengan $did! Selanjutnya otomatis."
                            }.onFailure { err ->
                                msg = "Pair gagal: ${err.message}"
                            }
                            busy = false
                        }
                    },
                ) { Text("Pair 1× via URL + PIN Sync", fontSize = 12.sp) }

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TrilogyColors.Accent,
                        contentColor = TrilogyColors.TextPrimary,
                    ),
                    onClick = {
                        val opts = GmsBarcodeScannerOptions.Builder()
                            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                            .enableAutoZoom()
                            .build()
                        val scanner = GmsBarcodeScanning.getClient(ctx, opts)
                        scanner.startScan()
                            .addOnSuccessListener { barcode ->
                                val raw = barcode.rawValue ?: ""
                                client.pairFromQrJson(raw).onSuccess { (did, url) ->
                                    pairedDevice = did
                                    pcUrl = url
                                    msg = "Pairing QR kamera berhasil dengan $did!"
                                }.onFailure { err ->
                                    msg = "QR tidak valid: ${err.message}"
                                }
                            }
                            .addOnFailureListener { err ->
                                msg = "Scanner kamera batal / gagal: ${err.message}"
                            }
                    },
                ) { Text("📷 Scan QR Pairing (Kamera)", fontSize = 12.sp) }

                OutlinedTextField(
                    value = qrInput,
                    onValueChange = { qrInput = it },
                    label = { Text("Atau tempel teks QR Pairing dari PC", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        client.pairFromQrJson(qrInput).onSuccess { (did, url) ->
                            pairedDevice = did
                            pcUrl = url
                            qrInput = ""
                            msg = "Pairing QR berhasil dengan $did!"
                        }.onFailure { err ->
                            msg = "QR tidak valid: ${err.message}"
                        }
                    },
                ) { Text("Simpan Data QR Pairing", fontSize = 11.sp, color = TrilogyColors.TextPrimary) }
            } else {
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        client.unpair()
                        pairedDevice = ""
                        msg = "Pairing dihapus. Pair ulang untuk Auto LAN Sync."
                    },
                ) { Text("Reset / Cabut Pairing", fontSize = 11.sp, color = TrilogyColors.Danger) }
            }
            if (history.isNotEmpty()) {
                Text("Riwayat 5 LAN Sync Terakhir:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.Secondary)
                history.forEach { h ->
                    Text("• $h", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                }
            }
        }
    }
}
