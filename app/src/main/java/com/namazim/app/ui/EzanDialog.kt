package com.namazim.app.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.namazim.app.notify.EZAN_VOICES
import com.namazim.app.notify.Recording

/** Plays a recording once, so a voice can be heard before it is chosen. Only one plays at a time. */
class EzanPreview(private val context: Context) {
    private var player: MediaPlayer? = null

    /** The recording heard now, if any. */
    var playing by mutableStateOf<Recording?>(null)
        private set

    fun toggle(recording: Recording) {
        val was = playing
        stop()
        if (was == recording) return
        val next = runCatching {
            MediaPlayer.create(
                context, recording.raw,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
                android.media.AudioManager.AUDIO_SESSION_ID_GENERATE,
            )
        }.getOrNull() ?: return
        next.setOnCompletionListener { if (player === next) stop() }
        player = next
        playing = recording
        next.start()
    }

    fun stop() {
        player?.let { runCatching { it.release() } }
        player = null
        playing = null
    }
}

/** Which ezan is heard when a vakit is set to "Sesli", each with a button to hear it first. */
@Composable
fun EzanDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val preview = remember { EzanPreview(context) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ezan sesi") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "“Sesli” seçtiğiniz vakitlerde çalar. Ses, telefonun bildirim ses seviyesindedir; " +
                        "bildirimi kaydırırsanız durur. Güneş vaktinde ezan okunmaz.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Choice("Telefonun bildirim sesi", "Kısa, her telefondaki gibi", selected.isEmpty(), onClick = {
                    onPick("")
                    onDismiss()
                })
                EZAN_VOICES.forEach { voice ->
                    Choice(
                        voice.name,
                        "${voice.credit} · ${voice.licence}" + if (voice.hasSabah) " · sabah ezanı ayrı" else "",
                        selected == voice.id,
                        onClick = {
                            onPick(voice.id)
                            onDismiss()
                        },
                    ) {
                        Listen("Dinle", preview, voice.normal)
                        voice.sabah?.let { Listen("Sabah", preview, it) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun Choice(
    title: String,
    detail: String,
    chosen: Boolean,
    onClick: () -> Unit,
    listen: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = chosen, onClick = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (listen != null) {
            Row(Modifier.padding(start = 36.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listen() }
        }
    }
}

@Composable
private fun Listen(label: String, preview: EzanPreview, recording: Recording) {
    val on = preview.playing == recording
    TextButton(onClick = { preview.toggle(recording) }, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(if (on) Icons.Filled.Stop else Icons.Filled.PlayArrow, null)
        Spacer(Modifier.width(6.dp))
        Text(if (on) "Durdur" else label)
    }
}
