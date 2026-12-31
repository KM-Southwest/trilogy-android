package com.trilogy.workspace.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject
import java.io.File
import java.time.Instant

/**
 * Dialog perekam Memo Suara lokal (app-private .m4a) untuk blok `audio_memo` di Catatan.
 */
@Composable
fun VoiceMemoDialog(
    onDismiss: () -> Unit,
    onSave: (memoJson: String) -> Unit
) {
    val ctx = LocalContext.current
    var memoLabel by remember { mutableStateOf("Memo Suara") }
    var isRecording by remember { mutableStateOf(false) }
    var recordedPath by remember { mutableStateOf<String?>(null) }
    var recordStartMs by remember { mutableStateOf(0L) }
    var durationSec by remember { mutableStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopRecording() {
        if (isRecording && recordStartMs > 0L) {
            durationSec = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt().coerceAtLeast(1)
        }
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        isRecording = false
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        isPlaying = false
    }

    fun startRecording() {
        try {
            stopPlayback()
            val dir = File(ctx.filesDir, "voice_memos").apply { mkdirs() }
            val outFile = File(dir, "memo_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(outFile.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            recordedPath = outFile.absolutePath
            recordStartMs = System.currentTimeMillis()
            durationSec = 0
            isRecording = true
        } catch (e: Exception) {
            Toast.makeText(ctx, "Gagal merekam: ${e.message}", Toast.LENGTH_SHORT).show()
            stopRecording()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else Toast.makeText(ctx, "Izin mikrofon diperlukan untuk merekam memo suara.", Toast.LENGTH_SHORT).show()
    }

    DisposableEffect(Unit) {
        onDispose {
            stopRecording()
            stopPlayback()
        }
    }

    AlertDialog(
        onDismissRequest = {
            stopRecording()
            stopPlayback()
            onDismiss()
        },
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text("Memo Suara Lokal", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = memoLabel,
                    onValueChange = { memoLabel = it },
                    label = { Text("Judul Memo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isRecording) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Danger),
                            onClick = {
                                val hasPerm = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) startRecording()
                                else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Rekam", fontSize = 12.sp)
                        }
                    } else {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Warn),
                            onClick = { stopRecording() }
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Stop", fontSize = 12.sp)
                        }
                    }
                    if (!isRecording && recordedPath != null) {
                        OutlinedButton(onClick = {
                            if (isPlaying) {
                                stopPlayback()
                            } else {
                                try {
                                    val mp = MediaPlayer().apply {
                                        setDataSource(recordedPath)
                                        prepare()
                                        setOnCompletionListener { stopPlayback() }
                                        start()
                                    }
                                    player = mp
                                    isPlaying = true
                                } catch (e: Exception) {
                                    Toast.makeText(ctx, "Gagal memutar: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }) {
                            Icon(if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPlaying) "Berhenti" else "Putar", fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    when {
                        isRecording -> "Merekam… ketuk Stop bila selesai."
                        recordedPath != null -> "Rekaman siap disimpan ke halaman (lokal di perangkat)."
                        else -> "Simpan rekaman suara singkat langsung ke blok halaman."
                    },
                    fontSize = 11.sp,
                    color = TrilogyColors.TextMuted
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isRecording && recordedPath != null,
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                onClick = {
                    val obj = JSONObject()
                        .put("label", memoLabel.trim().ifEmpty { "Memo Suara" })
                        .put("path", recordedPath.orEmpty())
                        .put("duration_sec", durationSec)
                        .put("created_at", Instant.now().toString())
                    onSave(obj.toString())
                }
            ) { Text("Simpan Memo") }
        },
        dismissButton = {
            TextButton(onClick = {
                stopRecording()
                stopPlayback()
                onDismiss()
            }) { Text("Batal") }
        }
    )
}
