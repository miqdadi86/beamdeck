package com.beamdeck.phone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beamdeck.phone.Hub
import com.beamdeck.phone.mirror.MirrorSettings
import com.beamdeck.phone.ui.theme.BrandAccent
import java.util.Locale

@Composable
fun CastScreen(hub: Hub, onRequestMirror: () -> Unit) {
    val receivers by hub.receivers.collectAsStateWithLifecycle()
    val selectedId by hub.selectedId.collectAsStateWithLifecycle()
    val mirroring by hub.mirroring.collectAsStateWithLifecycle()
    val preset by hub.mirrorPreset.collectAsStateWithLifecycle()

    val target = receivers.firstOrNull { it.id == (selectedId ?: receivers.firstOrNull()?.id) }
    val state = target?.state

    var url by rememberSaveable { mutableStateOf("") }
    var draggedPosition by remember { mutableStateOf<Float?>(null) }
    var volume by remember { mutableFloatStateOf(50f) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("البث على الشاشة", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                target?.let { "الشاشة الحالية: ${it.name}" } ?: "لا توجد شاشة متصلة",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            SectionCard(title = "رابط فيديو أو بث مباشر", subtitle = "MP4 • HLS (m3u8) • DASH (mpd) • روابط مباشرة") {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://example.com/live.m3u8") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = { hub.castUrl(url) }),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { hub.castUrl(url) },
                    enabled = url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("بث على الشاشة")
                }
            }
        }

        item {
            SectionCard(
                title = "التحكم بالعرض",
                subtitle = state?.title?.takeIf { it.isNotBlank() } ?: "لا يوجد محتوى قيد التشغيل",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (state?.playing == true) hub.pause() else hub.resume() }) {
                        Icon(
                            if (state?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "تشغيل/إيقاف مؤقت",
                            tint = BrandAccent,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    IconButton(onClick = { hub.stopPlayback() }) {
                        Icon(Icons.Rounded.Stop, contentDescription = "إيقاف", modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${formatTime(state?.positionMs ?: 0)} / ${formatTime(state?.durationMs ?: 0)}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (state?.buffering == true) {
                        Text("جارٍ التحميل…", color = BrandAccent, style = MaterialTheme.typography.bodySmall)
                    }
                }
                val duration = (state?.durationMs ?: 0L).coerceAtLeast(1L)
                val position = draggedPosition ?: ((state?.positionMs ?: 0L).toFloat())
                Slider(
                    value = position.coerceIn(0f, duration.toFloat()),
                    onValueChange = { draggedPosition = it },
                    onValueChangeFinished = {
                        draggedPosition?.let { hub.seek(it.toLong()) }
                        draggedPosition = null
                    },
                    valueRange = 0f..duration.toFloat(),
                    enabled = duration > 1L,
                )
            }
        }

        item {
            SectionCard(title = "صوت الشاشة") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { hub.setMuted(!(state?.muted ?: false)) }) {
                        Icon(
                            if (state?.muted == true) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = "كتم",
                        )
                    }
                    Slider(
                        value = volume,
                        onValueChange = {
                            volume = it
                            hub.setVolume(it.toInt())
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${volume.toInt()}%", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            SectionCard(
                title = "بث شاشة الهاتف",
                subtitle = "نقل شاشة الهاتف مباشرة إلى التلفاز — مناسب للعروض والتطبيقات",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MirrorSettings.PRESETS.forEachIndexed { index, settings ->
                        FilterChip(
                            selected = preset == index,
                            onClick = { hub.mirrorPreset.value = index },
                            label = { Text("${settings.maxWidth}p") },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (mirroring) {
                    OutlinedButton(onClick = { hub.stopMirror() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("إيقاف بث الشاشة")
                    }
                } else {
                    Button(onClick = onRequestMirror, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("بدء بث الشاشة")
                    }
                }
            }
        }

        item {
            Text(
                "ملاحظات: بث الشاشة يرسل إطارات مضغوطة كل ثانية، لذا قد تلاحظ تأخراً بسيطاً — مناسب للعروض لا للألعاب. "
                    + "روابط YouTube تحتاج تطبيق YouTube الرسمي على الشاشة لأن النظام لا يسمح باستخراج البث المباشر.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

fun formatTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
