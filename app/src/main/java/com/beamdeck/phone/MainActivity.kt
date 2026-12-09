package com.beamdeck.phone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.beamdeck.phone.service.HubService
import com.beamdeck.phone.ui.AppRoot
import com.beamdeck.phone.ui.theme.BeamDeckTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val hub by lazy { Hub.get(this) }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            HubService.startMirror(this, result.resultCode, data)
        } else {
            hub.emit("تم إلغاء إذن بث الشاشة", error = true)
        }
    }

    private val pickFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) importFile(uri)
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        askNotificationPermission()
        HubService.start(this)

        setContent {
            BeamDeckTheme {
                AppRoot(
                    hub = hub,
                    onPickFile = { pickFileLauncher.launch(arrayOf("*/*")) },
                    onRequestMirror = ::requestScreenMirror,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hub.refreshNetwork()
        HubService.refresh(this)
    }

    private fun requestScreenMirror() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    private fun importFile(uri: Uri) {
        lifecycleScope.launch {
            val meta = withContext(Dispatchers.IO) { hub.fileStore.import(uri) }
            if (meta != null) {
                hub.emit("أُضيف ${meta.name}")
            } else {
                hub.emit("تعذّر إضافة الملف", error = true)
            }
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
