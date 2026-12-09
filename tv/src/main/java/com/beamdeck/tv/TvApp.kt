package com.beamdeck.tv

import android.app.Application
import com.beamdeck.tv.net.HubClient
import com.beamdeck.tv.playback.PlayerController

class TvApp : Application() {

    lateinit var player: PlayerController
        private set

    lateinit var client: HubClient
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        player = PlayerController.get(this)
        client = HubClient(this, player)
        TvBackgroundService.start(this)
    }

    companion object {
        lateinit var instance: TvApp
            private set
    }
}
