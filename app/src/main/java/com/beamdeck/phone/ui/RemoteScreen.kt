package com.beamdeck.phone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beamdeck.core.GlobalAction
import com.beamdeck.core.Keys
import com.beamdeck.core.MouseAction
import com.beamdeck.phone.Hub
import com.beamdeck.phone.ui.theme.BrandAccent
import com.beamdeck.phone.ui.theme.BrandSurfaceHigh

@Composable
fun RemoteScreen(hub: Hub) {
    val receivers by hub.receivers.collectAsStateWithLifecycle()
    val selectedId by hub.selectedId.collectAsStateWithLifecycle()
    val target = receivers.firstOrNull { it.id == (selectedId ?: receivers.firstOrNull()?.id) }

    var sensitivity by rememberSaveable { mutableFloatStateOf(1.4f) }
    var text by rememberSaveable { mutableStateOf("") }
    var volume by remember { mutableFloatStateOf(50f) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("الريموت كنترول", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                target?.let { "يتحكم في: ${it.name}" } ?: "لا توجد شاشة متصلة — افتح تطبيق BeamDeck TV",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            SectionCard(
                title = "لوحة اللمس",
                subtitle = "اسحب للتحريك • اضغط للنقر • إصبعان للتمرير",
            ) {
                Touchpad(hub = hub, sensitivity = sensitivity)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الحساسية", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = sensitivity,
                        onValueChange = { sensitivity = it },
                        valueRange = 0.5f..3f,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Text(String.format("%.1fx", sensitivity), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            SectionCard(title = "أزرار التنقل", subtitle = "تعمل مع أندرويد TV وواجهات النظام") {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RemoteKey(Keys.UP, Icons.Rounded.KeyboardArrowUp, hub)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RemoteKey(Keys.LEFT, Icons.Rounded.KeyboardArrowLeft, hub)
                        RoundKey(Keys.ENTER, Icons.Rounded.KeyboardReturn, hub, accent = true)
                        RemoteKey(Keys.RIGHT, Icons.Rounded.KeyboardArrowRight, hub)
                    }
                    RemoteKey(Keys.DOWN, Icons.Rounded.KeyboardArrowDown, hub)
                }
            }
        }

        item {
            SectionCard(title = "لوحة المفاتيح", subtitle = "اكتب في أي حقل نصي على الشاشة") {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("نص لإرساله إلى الشاشة") },
                    minLines = 1,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (text.isNotEmpty()) hub.text(text)
                            text = ""
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("إرسال النص")
                    }
                    FilledTonalButton(onClick = { hub.key(Keys.ENTER) }) { Text("Enter") }
                    FilledTonalButton(onClick = { hub.key(Keys.BACKSPACE) }) {
                        Icon(Icons.Rounded.Backspace, contentDescription = "مسح")
                    }
                }
            }
        }

        item {
            SectionCard(title = "الوسائط والصوت") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    RoundKey(Keys.PLAY_PAUSE, Icons.Rounded.PlayArrow, hub)
                    RoundKey(Keys.VOLUME_DOWN, Icons.Rounded.VolumeDown, hub)
                    RoundKey(Keys.VOLUME_UP, Icons.Rounded.VolumeUp, hub)
                    RoundKey(Keys.MUTE, Icons.Rounded.VolumeOff, hub)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("مستوى الصوت", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = volume,
                        onValueChange = {
                            volume = it
                            hub.setVolume(it.toInt())
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Text("${volume.toInt()}%", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            SectionCard(title = "أزرار النظام") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    SystemKey(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") { hub.global(GlobalAction.BACK) }
                    SystemKey(Icons.Rounded.Apps, "التطبيقات") { hub.global(GlobalAction.RECENTS) }
                    SystemKey(Icons.Rounded.ArrowUpward, "الشاشة") { hub.global(GlobalAction.SCREEN_ON) }
                    SystemKey(Icons.Rounded.PowerSettingsNew, "إيقاف") { hub.global(GlobalAction.SCREEN_OFF) }
                    SystemKey(Icons.Rounded.Stop, "خروج") { hub.stopPlayback() }
                }
            }
        }
    }
}

@Composable
private fun Touchpad(hub: Hub, sensitivity: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(BrandSurfaceHigh)
            .pointerInput(sensitivity) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var last = down.position
                    var moved = false
                    var travelled = 0f
                    val startedAt = System.currentTimeMillis()

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (!moved) {
                                val duration = System.currentTimeMillis() - startedAt
                                if (duration >= 550) {
                                    hub.mouse(MouseAction.LONG_PRESS)
                                } else {
                                    hub.mouse(MouseAction.TAP)
                                }
                            }
                            break
                        }
                        val delta = change.position - last
                        last = change.position
                        travelled += delta.getDistance()
                        if (travelled > 14f) moved = true
                        if (moved) {
                            if (pressedCount >= 2) {
                                hub.mouse(MouseAction.SCROLL, 0f, delta.y * 0.8f)
                            } else {
                                hub.mouse(
                                    MouseAction.MOVE,
                                    delta.x * sensitivity,
                                    delta.y * sensitivity,
                                )
                            }
                        }
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Rounded.Mouse,
                contentDescription = null,
                tint = BrandAccent,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "اسحب لتحريك المؤشر\nنقرة = اختيار • نقرة مطوّلة = قائمة\nإصبعان = تمرير",
                textAlign = TextAlign.Center,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RemoteKey(key: String, icon: ImageVector, hub: Hub) {
    IconButton(
        onClick = { hub.key(key) },
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Icon(icon, contentDescription = key, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun RoundKey(key: String, icon: ImageVector, hub: Hub, accent: Boolean = false) {
    IconButton(
        onClick = { hub.key(key) },
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(if (accent) BrandAccent else MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Icon(
            icon,
            contentDescription = key,
            modifier = Modifier.size(30.dp),
            tint = if (accent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SystemKey(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Icon(icon, contentDescription = label)
        }
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
