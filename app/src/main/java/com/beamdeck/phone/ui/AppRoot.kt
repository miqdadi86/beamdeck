package com.beamdeck.phone.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.beamdeck.phone.Hub
import com.beamdeck.phone.ui.theme.BrandSurface

enum class Tab(val label: String, val icon: ImageVector) {
    Home("الرئيسية", Icons.Rounded.Home),
    Files("الملفات", Icons.Rounded.FolderOpen),
    Cast("البث", Icons.Rounded.Cast),
    Remote("الريموت", Icons.Rounded.Mouse),
    Settings("الإعدادات", Icons.Rounded.Settings),
}

@Composable
fun AppRoot(
    hub: Hub,
    onPickFile: () -> Unit,
    onRequestMirror: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        hub.events.collect { event -> snackbar.showSnackbar(event.message) }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = BrandSurface) {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    Tab.Home -> HomeScreen(
                        hub = hub,
                        onPickFile = {
                            tab = Tab.Files
                            onPickFile()
                        },
                        onOpenCast = { tab = Tab.Cast },
                        onOpenRemote = { tab = Tab.Remote },
                    )

                    Tab.Files -> FilesScreen(hub = hub, onPickFile = onPickFile)
                    Tab.Cast -> CastScreen(hub = hub, onRequestMirror = onRequestMirror)
                    Tab.Remote -> RemoteScreen(hub = hub)
                    Tab.Settings -> SettingsScreen(hub = hub)
                }
            }
        }
    }
}
