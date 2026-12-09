package com.beamdeck.phone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beamdeck.core.FileKind
import com.beamdeck.core.RemoteFileMeta
import com.beamdeck.phone.Hub
import com.beamdeck.phone.ui.theme.BrandAccent
import java.util.Locale

@Composable
fun FilesScreen(hub: Hub, onPickFile: () -> Unit) {
    val files by hub.files.collectAsStateWithLifecycle()
    val receivers by hub.receivers.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<RemoteFileMeta?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.size(12.dp))
        Text("الملفات المشتركة", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            if (receivers.isEmpty()) "لا توجد شاشة متصلة — الملفات ستظهر عند الاتصال"
            else "ستُبث الملفات إلى: ${receivers.firstOrNull()?.name ?: ""}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(12.dp))
        Button(onClick = onPickFile, modifier = Modifier.fillMaxWidth()) {
            Text("إضافة ملف أو APK من الهاتف")
        }
        Spacer(Modifier.size(12.dp))

        if (files.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("لا توجد ملفات بعد", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.size(6.dp))
                    Text(
                        "اختر فيديو أو صورة أو ملف APK من ذاكرة الهاتف. يبقى الملف على الهاتف وتقوم الشاشة بتحميله عبر الشبكة المحلية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(files, key = { it.id }) { file ->
                    FileRow(
                        file = file,
                        onPlay = { hub.playFile(file) },
                        onInstall = { hub.installApk(file) },
                        onDelete = { pendingDelete = file },
                    )
                }
            }
        }
    }

    pendingDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("حذف الملف") },
            text = { Text("سيتم حذف «${file.name}» من الهاتف. هل تريد المتابعة؟") },
            confirmButton = {
                TextButton(onClick = {
                    hub.fileStore.delete(file.id)
                    pendingDelete = null
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("إلغاء") }
            },
        )
    }
}

@Composable
private fun FileRow(
    file: RemoteFileMeta,
    onPlay: () -> Unit,
    onInstall: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = iconFor(file.kind),
                contentDescription = null,
                tint = BrandAccent,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    file.name,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${formatSize(file.size)} • ${labelFor(file.kind)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (file.kind == FileKind.APK) {
                Button(onClick = onInstall) { Text("تثبيت") }
            } else if (file.kind != FileKind.OTHER) {
                IconButton(onClick = onPlay) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "عرض على الشاشة", tint = BrandAccent)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "حذف")
            }
        }
    }
}

private fun iconFor(kind: String): ImageVector = when (kind) {
    FileKind.VIDEO -> Icons.Rounded.Movie
    FileKind.AUDIO -> Icons.Rounded.Audiotrack
    FileKind.IMAGE -> Icons.Rounded.Image
    FileKind.APK -> Icons.Rounded.Android
    else -> Icons.Rounded.InsertDriveFile
}

private fun labelFor(kind: String): String = when (kind) {
    FileKind.VIDEO -> "فيديو"
    FileKind.AUDIO -> "صوت"
    FileKind.IMAGE -> "صورة"
    FileKind.APK -> "تطبيق أندرويد"
    else -> "ملف"
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    return String.format(Locale.US, "%.1f %s", value, units[index])
}
