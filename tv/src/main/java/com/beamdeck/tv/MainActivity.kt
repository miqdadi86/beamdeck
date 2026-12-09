package com.beamdeck.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.beamdeck.tv.net.HubDiscovery
import com.beamdeck.tv.ui.BeamTvTheme
import com.beamdeck.tv.ui.TvRoot

class MainActivity : ComponentActivity() {

    private lateinit var discovery: HubDiscovery

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        discovery = HubDiscovery(this)
        val client = (application as TvApp).client

        setContent {
            BeamTvTheme {
                TvRoot(client, discovery)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        discovery.start()
    }

    override fun onStop() {
        super.onStop()
        discovery.stop()
    }
}
