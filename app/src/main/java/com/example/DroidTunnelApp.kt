package com.example

import android.app.Application
import com.example.data.local.DroidTunnelDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.DroidTunnelRepository

class DroidTunnelApp : Application() {
    val database: DroidTunnelDatabase by lazy { DroidTunnelDatabase.getInstance(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val repository: DroidTunnelRepository by lazy {
        DroidTunnelRepository(this, database, settingsDataStore)
    }
}
