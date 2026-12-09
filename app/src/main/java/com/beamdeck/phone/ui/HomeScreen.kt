package com.beamdeck.phone.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beamdeck.core.ConnectedReceiver
import com.beamdeck.phone.Hub
import com.beamdeck.phone.service.HubService
import com.beamdeck.phone.ui.theme.BrandAccent
import com.beamdeck.phone.ui.theme.BrandSurfaceHigh
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    hub: Hub,
    onPickFile: () -> Unit,
    onOpenCast: () -> Unit,
    onOpenRemote: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val running by hub.running.collectAsStateWithLifecycle()
    val ip by hub.localIp.collectAsStateWithLifecycle()
    val port by hub.port.collectAsStateWithLifecycle()
    val pin by hub.pin.collectAsStateWithLifecycle()
    val receivers by hub.receivers.collectAsStateWithLifecycle()
    val selectedId by hub.selectedId.collectAsStateWithLifecycle()
    val mirroring by hub.mirroring.collectAsStateWithLifecycle()

    val address = if (ip != null) "http://$ip:$port" else "لا يوجد اتصال بالشبكة"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text("BeamDeck", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = BrandAccent)
                Text(
                    "ملفات وAPK وبث مباشر وتحكم كامل من هاتفك إلى أي شاشة",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard(
                title = if (running) "الخادم يعمل" else "الخادم متوقف",
                subtitle = address,
                trailing = {
                    Switch(
                        checked = running,
                        onCheckedChange = { enabled ->
                            if (enabled) HubService.start(context) else HubService.stop(context)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = BrandAccent),
                    )
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(running)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            !running -> "شغّل الخادم لتظهر الشاشات"
                            receivers.isEmpty() -> "بانتظار اتصال شاشة…"
                            else -> "${receivers.size} شاشة متصلة"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (mirroring) {
                    Spacer(Modifier.height(8.dp))
                    Text("بث الشاشة جارٍ الآن", color = BrandAccent, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            SectionCard(
                title = "الاقتران مع الشاشة",
                subtitle = "افتح العنوان في متصفح التلفاز أو في تطبيق BeamDeck TV",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "أدخل رمز الاقتران",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        PinBadge(pin)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (ip != null) "$address/tv" else "—",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                                    clipboard?.setPrimaryClip(
                                        android.content.ClipData.newPlainText("BeamDeck", "$address/tv"),
                                    )
                                    hub.emit("تم نسخ عنوان الشاشة")
                                }
                            },
                        ) { Text("نسخ العنوان") }
                    }
                    QrCode(data = if (ip != null) "$address/tv" else "beamdeck://offline")
                }
            }
        }

        item {
            SectionCard(
                title = "الشاشات المتصلة",
                subtitle = if (receivers.isEmpty()) "لم تتصل أي شاشة بعد" else "اختر الشاشة التي تريد التحكم بها",
            ) {
                if (receivers.isEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(BrandSurfaceHigh)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Cast, contentDescription = null, tint = BrandAccent)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "ثبّت تطبيق BeamDeck TV على أندرويد TV، أو افتح صفحة /tv في متصفح الشاشة الذكية.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        receivers.forEach { receiver ->
                            ReceiverRow(
                                receiver = receiver,
                                selected = receiver.id == (selectedId ?: receivers.first().id),
                                onClick = { hub.selectReceiver(receiver.id) },
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "إجراءات سريعة") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickAction("إضافة ملف", Icons.Rounded.Add, Modifier.weight(1f), onPickFile)
                    QuickAction("بث رابط", Icons.Rounded.Cast, Modifier.weight(1f), onOpenCast)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickAction("الريموت", Icons.Rounded.Mouse, Modifier.weight(1f), onOpenRemote)
                    QuickAction("بث الشاشة", Icons.Rounded.ScreenShare, Modifier.weight(1f), onOpenCast)
                }
            }
        }

        item {
            Text(
                "نصيحة: يجب أن يكون الهاتف والشاشة على نفس شبكة Wi-Fi. بعض الشبكات تمنع الأجهزة من رؤية بعضها (AP isolation).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun ReceiverRow(receiver: ConnectedReceiver, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        FilterChip(
            selected = true,
            onClick = onClick,
            label = {
                Text("${receiver.name}  •  ${if (receiver.state.playing) "يعرض الآن" else "جاهز"}")
            },
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        AssistChip(
            onClick = onClick,
            label = { Text(receiver.name) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun QuickAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = BrandSurfaceHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp)
    }
}
