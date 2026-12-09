package com.beamdeck.tv.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.SurfaceView
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.beamdeck.core.Protocol
import com.beamdeck.tv.input.RemoteAccessibilityService
import com.beamdeck.tv.mirror.MirrorSink
import com.beamdeck.tv.net.HubClient
import com.beamdeck.tv.net.HubDiscovery
import com.beamdeck.tv.playback.PlayerController
import kotlinx.coroutines.delay

@Composable
fun TvRoot(client: HubClient, discovery: HubDiscovery) {
    val status by client.status.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        val host = client.lastHost
        if (host != null && client.status.value is HubClient.Status.Idle) {
            client.connect(host, client.lastPort)
        }
    }

    when (val current = status) {
        is HubClient.Status.Connected -> ConnectedScreen(client, current)
        else -> PairingScreen(client, discovery, current)
    }
}

// ---------------------------------------------------------------- pairing

@Composable
fun PairingScreen(client: HubClient, discovery: HubDiscovery, status: HubClient.Status) {
    val hubs by discovery.hubs.collectAsStateWithLifecycle()
    var host by remember { mutableStateOf<String?>(null) }
    var port by remember { mutableIntStateOf(Protocol.DEFAULT_PORT) }
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var manualHost by remember { mutableStateOf("") }
    var showIpKeypad by remember { mutableStateOf(false) }

    LaunchedEffect(hubs) {
        if (host == null && hubs.isNotEmpty()) {
            val first = hubs.first()
            host = first.host
            port = first.port
            name = first.name
        }
    }

    Row(
        Modifier
            .fillMaxSize()
            .background(TvBackground)
            .padding(horizontal = 56.dp, vertical = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(48.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("BeamDeck", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = TvAccent)
            Text(
                "استقبل الملفات وAPK، شاهد البث المباشر، وتحكّم بالشاشة من هاتفك",
                fontSize = 20.sp,
                color = TvMuted,
            )
            Spacer(Modifier.height(36.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = TvAccent)
                Spacer(Modifier.width(10.dp))
                Text("الهواتف المتاحة على الشبكة", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(14.dp))

            if (hubs.isEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(TvSurface)
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, tint = TvMuted)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "جارٍ البحث… شغّل تطبيق BeamDeck على الهاتف وتأكد من اتصاله بنفس شبكة Wi-Fi.",
                        color = TvMuted,
                        fontSize = 18.sp,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    hubs.forEach { hub ->
                        val selected = hub.host == host && hub.port == port
                        OutlinedButton(
                            onClick = {
                                host = hub.host
                                port = hub.port
                                name = hub.name
                            },
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) TvSurfaceHigh else TvSurface,
                                contentColor = TvText,
                            ),
                        ) {
                            Icon(
                                if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.Cast,
                                contentDescription = null,
                                tint = if (selected) TvAccent else TvMuted,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(hub.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                Text("${hub.host}:${hub.port}", fontSize = 14.sp, color = TvMuted)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
            when (status) {
                is HubClient.Status.Connecting -> Text("جارٍ الاتصال…", color = TvAccent, fontSize = 18.sp)
                is HubClient.Status.Failed -> Text(status.message, color = TvDanger, fontSize = 18.sp)
                else -> Unit
            }

            Spacer(Modifier.weight(1f))
            Text(
                "يعمل الاستقبال والاتصال تلقائيًا في الخلفية بعد أول اقتران. "
                    + "فعّل خدمة إمكانية الوصول ليعمل الريموت والنقر. "
                    + "يمكن أيضاً فتح صفحة الشاشة من متصفح التلفاز بدل هذا التطبيق.",
                fontSize = 15.sp,
                color = TvMuted,
            )
        }

        Column(
            Modifier.width(430.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (name.isBlank()) "اختر هاتفاً" else name,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text("رمز الاقتران الظاهر على الهاتف", fontSize = 16.sp, color = TvMuted)
            Spacer(Modifier.height(18.dp))
            PinDisplay(pin)
            Spacer(Modifier.height(24.dp))
            PinKeypad(
                onDigit = { if (pin.length < 6) pin += it },
                onDelete = { pin = pin.dropLast(1) },
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { host?.let { client.connect(it, port, pin) } },
                enabled = pin.length == 6 && host != null,
                modifier = Modifier.fillMaxWidth().height(62.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("اتصال", fontSize = 20.sp)
            }
            Spacer(Modifier.height(18.dp))
            Text("إذا لم يظهر الهاتف تلقائيًا، أدخل عنوان IP", fontSize = 14.sp, color = TvMuted)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = manualHost,
                onValueChange = { manualHost = it.filter { char -> char.isDigit() || char == '.' } },
                singleLine = true,
                label = { Text("IP الهاتف مثل 192.168.1.20") },
                readOnly = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showIpKeypad = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("فتح لوحة أرقام IP", fontSize = 17.sp) }
            if (showIpKeypad) {
                AlertDialog(
                    onDismissRequest = { showIpKeypad = false },
                    title = { Text("أدخل عنوان IP الهاتف") },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(manualHost.ifBlank { "—" }, fontSize = 24.sp, color = TvAccent)
                            Spacer(Modifier.height(10.dp))
                            IpKeypad(
                                onDigit = { if (manualHost.length < 15) manualHost += it },
                                onDot = { if (manualHost.isNotEmpty() && manualHost.last() != '.') manualHost += '.' },
                                onDelete = { manualHost = manualHost.dropLast(1) },
                            )
                        }
                    },
                    confirmButton = {
                        Button(onClick = { showIpKeypad = false }) { Text("تم") }
                    },
                )
            }
            OutlinedButton(
                onClick = { client.connect(manualHost.trim(), Protocol.DEFAULT_PORT, pin) },
                enabled = pin.length == 6 && manualHost.count { it == '.' } == 3,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("اتصال بعنوان IP", fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun PinDisplay(pin: String) {
    val boxes = (0 until 6).map { index -> pin.getOrNull(index)?.toString() ?: "" }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        boxes.forEach { digit ->
            Box(
                Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (digit.isEmpty()) TvSurface else TvSurfaceHigh)
                    .border(2.dp, if (digit.isEmpty()) Color(0xFF334155) else TvAccent, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    digit,
                    fontSize = 26.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TvAccent,
                )
            }
        }
    }
}

@Composable
private fun PinKeypad(onDigit: (Char) -> Unit, onDelete: () -> Unit) {
    val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { digit ->
                    KeypadButton(digit.toString()) { onDigit(digit) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.size(76.dp))
            KeypadButton("0") { onDigit('0') }
            KeypadButton("⌫", onDelete)
        }
    }
}

@Composable
private fun IpKeypad(onDigit: (Char) -> Unit, onDot: () -> Unit, onDelete: () -> Unit) {
    val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { digit -> KeypadButton(digit.toString()) { onDigit(digit) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeypadButton(".", onDot)
            KeypadButton("0") { onDigit('0') }
            KeypadButton("⌫", onDelete)
        }
    }
}

@Composable
private fun KeypadButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.size(76.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = TvSurface, contentColor = TvText),
    ) {
        Text(label, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
    }
}

// -------------------------------------------------------------- connected

@Composable
fun ConnectedScreen(client: HubClient, status: HubClient.Status.Connected) {
    val context = LocalContext.current
    val mirroring by client.mirroring.collectAsStateWithLifecycle()
    val playing by client.nowPlaying.collectAsStateWithLifecycle()
    val frame by MirrorSink.frame.collectAsStateWithLifecycle()
    val player = remember(context) { (context.applicationContext as com.beamdeck.tv.TvApp).player }

    var accessibilityOn by remember { mutableStateOf(RemoteAccessibilityService.isEnabled(context)) }
    var imeOn by remember { mutableStateOf(isImeEnabled(context)) }
    var controlsVisible by remember { mutableStateOf(true) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = RemoteAccessibilityService.isEnabled(context)
                imeOn = isImeEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(playing, mirroring) {
        controlsVisible = true
        if (playing.isNotBlank() || mirroring) {
            delay(9000)
            controlsVisible = false
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            mirroring && frame != null -> Image(
                bitmap = frame!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )

            playing.isNotBlank() -> VideoSurface(player, Modifier.fillMaxSize())

            else -> IdlePanel(status.hubName)
        }

        Row(
            Modifier
                .align(Alignment.TopStart)
                .padding(24.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x99000000))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(TvSuccess))
            Spacer(Modifier.width(10.dp))
            Text("متصل بـ ${status.hubName}", color = TvText, fontSize = 16.sp)
            if (playing.isNotBlank()) {
                Spacer(Modifier.width(18.dp))
                Text(playing, color = TvMuted, fontSize = 16.sp)
            }
            if (mirroring) {
                Spacer(Modifier.width(18.dp))
                Text("بث الشاشة", color = TvAccent, fontSize = 16.sp)
            }
        }

        if (controlsVisible) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xCC000000))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            ) {
                Text(
                    "تحكّم من هاتفك: لوحة اللمس للتحريك والنقر، ولوحة المفاتيح للكتابة",
                    color = TvMuted,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SetupButton(
                        label = if (accessibilityOn) "التحكم مفعّل" else "تمكين التحكم",
                        enabled = accessibilityOn,
                        icon = Icons.Rounded.Accessibility,
                    ) {
                        context.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                    SetupButton(
                        label = if (imeOn) "لوحة المفاتيح مفعّلة" else "تمكين لوحة المفاتيح",
                        enabled = imeOn,
                        icon = Icons.Rounded.Keyboard,
                    ) {
                        context.startActivity(
                            Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                    SetupButton(label = "تثبيت التطبيقات", enabled = false, icon = Icons.Rounded.CheckCircle) {
                        val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}"),
                            )
                        } else {
                            Intent(Settings.ACTION_APPLICATION_SETTINGS)
                        }
                        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    SetupButton(label = "قطع الاتصال", enabled = false, icon = Icons.Rounded.Close) {
                        client.disconnect()
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupButton(
    label: String,
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (enabled) TvSurfaceHigh else TvSurface,
            contentColor = if (enabled) TvSuccess else TvText,
        ),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 15.sp)
    }
}

@Composable
private fun IdlePanel(hubName: String) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("جاهز للاستقبال", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = TvText)
        Spacer(Modifier.height(10.dp))
        Text(
            "من $hubName اختر ملفاً أو رابط بث أو ابدأ بث الشاشة",
            fontSize = 18.sp,
            color = TvMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HintTile("📁", "ملفات وAPK")
            HintTile("📺", "بث مباشر")
            HintTile("🖱️", "ريموت كنترول")
        }
    }
}

@Composable
private fun HintTile(emoji: String, label: String) {
    Column(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(TvSurface)
            .padding(horizontal = 26.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, fontSize = 26.sp)
        Spacer(Modifier.height(6.dp))
        Text(label, color = TvMuted, fontSize = 15.sp)
    }
}

// ----------------------------------------------------------------- video

@Composable
fun VideoSurface(player: PlayerController, modifier: Modifier = Modifier) {
    val videoSize by player.videoSize.collectAsStateWithLifecycle()
    BoxWithConstraints(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val containerWidth = constraints.maxWidth.toFloat()
        val containerHeight = constraints.maxHeight.toFloat()
        val width = videoSize.first
        val height = videoSize.second

        val (targetWidth, targetHeight) = remember(width, height, containerWidth, containerHeight) {
            if (width <= 0 || height <= 0) {
                containerWidth to containerHeight
            } else {
                val scale = minOf(containerWidth / width, containerHeight / height)
                (width * scale) to (height * scale)
            }
        }

        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also { surface -> player.attachSurface(surface) }
            },
            modifier = Modifier.size(
                with(density) { targetWidth.toDp() },
                with(density) { targetHeight.toDp() },
            ),
        )
    }
}

fun isImeEnabled(context: Context): Boolean {
    @Suppress("DEPRECATION")
    val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        ?: return false
    return manager.enabledInputMethodList.any { it.packageName == context.packageName }
}
