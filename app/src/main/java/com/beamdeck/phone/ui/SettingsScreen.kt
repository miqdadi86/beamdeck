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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beamdeck.core.Protocol
import com.beamdeck.phone.BuildConfig
import com.beamdeck.phone.Hub

@Composable
fun SettingsScreen(hub: Hub) {
    val hubName by hub.hubName.collectAsStateWithLifecycle()
    val port by hub.port.collectAsStateWithLifecycle()
    val pin by hub.pin.collectAsStateWithLifecycle()

    var nameDraft by remember(hubName) { mutableStateOf(hubName) }
    var portDraft by remember(port) { mutableStateOf(port.toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("الإعدادات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        item {
            SectionCard(title = "اسم الجهاز", subtitle = "يظهر للشاشات عند البحث التلقائي") {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { hub.setHubName(nameDraft) },
                    enabled = nameDraft.isNotBlank() && nameDraft != hubName,
                ) { Text("حفظ الاسم") }
            }
        }

        item {
            SectionCard(title = "منفذ الخادم", subtitle = "افتراضي ${Protocol.DEFAULT_PORT} — غيّره فقط عند التعارض") {
                OutlinedTextField(
                    value = portDraft,
                    onValueChange = { portDraft = it.filter(Char::isDigit) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val value = portDraft.toIntOrNull()
                        if (value == null || !hub.setPort(value)) {
                            hub.emit("منفذ غير صالح (1024-65535)", error = true)
                        }
                    },
                    enabled = portDraft.toIntOrNull() != port,
                ) { Text("تطبيق") }
            }
        }

        item {
            SectionCard(title = "الأمان والاقتران", subtitle = "رمز الاقتران الحالي: $pin") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { hub.regeneratePin() }) { Text("رمز جديد") }
                    TextButton(onClick = {
                        hub.revokeAllTokens()
                        hub.emit("تم إلغاء اقتران كل الشاشات")
                    }) { Text("إلغاء كل الأجهزة") }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "تغيير الرمز أو إلغاء الأجهزة يفصل الشاشات المتصلة، وتحتاج الشاشة لإدخال الرمز الجديد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard(title = "إعداد الشاشة", subtitle = "خطوات التشغيل لأول مرة") {
                GuideStep(1, "ثبّت تطبيق BeamDeck TV على أندرويد TV / Fire TV، أو افتح متصفح الشاشة الذكية.")
                GuideStep(2, "أدخل رمز الاقتران الظاهر في هذه الشاشة.")
                GuideStep(3, "فعّل خدمة إمكانية الوصول (Accessibility) في إعدادات أندرويد TV ليعمل الريموت والنقر.")
                GuideStep(4, "فعّل لوحة مفاتيح BeamDeck من إعدادات اللغة والإدخال لإرسال النصوص.")
                GuideStep(5, "امنح إذن الظهور فوق التطبيقات ليظهر مؤشر التحكم.")
            }
        }

        item {
            SectionCard(title = "عن التطبيق") {
                InfoRow("الإصدار", BuildConfig.VERSION_NAME)
                InfoRow("إصدار البروتوكول", Protocol.PROTOCOL_VERSION.toString())
                InfoRow("معرّف الجهاز", hub.hubId, mono = true)
                Spacer(Modifier.height(8.dp))
                Text(
                    "BeamDeck مفتوح المصدر تحت رخصة MIT. يعمل بالكامل على الشبكة المحلية دون أي سيرفر خارجي.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(
                    "تلميح: للحصول على أفضل أداء للفيديو 4K، استخدم تطبيق BeamDeck TV بدلاً من متصفح الشاشة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GuideStep(number: Int, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            "$number.",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(20.dp),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
