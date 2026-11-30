package com.example

import android.app.ActivityManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.os.Process
import com.example.browser.GeckoEngineManager
import com.example.data.local.AnomahDatabase
import com.example.data.local.LibraryRepository
import com.example.data.prefs.PreferencesRepository
import com.example.media.AnomahMediaService
import com.example.tor.AnomahTorService
import com.example.tor.TorManager

class AnomahApplication : Application() {

    lateinit var database: AnomahDatabase
        private set
    lateinit var libraryRepository: LibraryRepository
        private set
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var torManager: TorManager
        private set
    lateinit var geckoEngineManager: GeckoEngineManager
        private set

    override fun onCreate() {
        super.onCreate()
        // GeckoView spawns separate child processes (:tabN, :gpu, :socket, :utility).
        // Skip Room, DataStore, NotificationChannel, and Tor setup in child processes.
        if (!isMainProcess()) return

        createNotificationChannels()
        database = AnomahDatabase.getInstance(this)
        libraryRepository = LibraryRepository(
            bookmarkDao = database.bookmarkDao(),
            shortcutDao = database.shortcutDao()
        )
        preferencesRepository = PreferencesRepository(this)
        torManager = TorManager(this)
        geckoEngineManager = GeckoEngineManager(this)
    }

    private fun isMainProcess(): Boolean {
        val currentName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = Process.myPid()
            val am = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
            am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }
        return currentName.isNullOrEmpty() || currentName == packageName
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return

            val torChannel = NotificationChannel(
                AnomahTorService.CHANNEL_ID,
                getString(R.string.channel_tor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_tor_desc)
                setShowBadge(false)
            }

            val mediaChannel = NotificationChannel(
                AnomahMediaService.CHANNEL_ID,
                getString(R.string.channel_media_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_media_desc)
                setShowBadge(false)
            }

            nm.createNotificationChannel(torChannel)
            nm.createNotificationChannel(mediaChannel)
        }
    }
}
