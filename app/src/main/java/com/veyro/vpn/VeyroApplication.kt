package com.veyro.vpn

import android.app.Application
import android.system.Os
import com.veyro.vpn.data.local.PreferencesManager
import com.veyro.vpn.data.local.VeyroDatabase
import com.veyro.vpn.data.repository.VeyroRepository
import com.veyro.vpn.sync.SubscriptionSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class VeyroApplication : Application() {

    lateinit var database: VeyroDatabase
        private set

    lateinit var preferencesManager: PreferencesManager
        private set

    lateinit var repository: VeyroRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal val protectedStorageReady = appScope.async(start = CoroutineStart.LAZY) {
        try {
            database.veyroDao().getAllSubscriptions()
            database.veyroDao().getAllServers()
            preferencesManager.settings.first()
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Set XRAY_LOCATION_ASSET BEFORE libgojni.so is loaded by Go runtime
        runCatching {
            Os.setenv("XRAY_LOCATION_ASSET", filesDir.absolutePath, true)
            // Clean up any legacy plaintext config or probe files on disk
            File(filesDir, "config.json").delete()
            filesDir.listFiles { _, name -> name.startsWith("probe_") && name.endsWith(".json") }
                ?.forEach { it.delete() }
            File(filesDir, "xray_stderr.log").delete()
        }

        database = VeyroDatabase.getInstance(this)
        preferencesManager = PreferencesManager(this)
        repository = VeyroRepository(this, database.veyroDao(), preferencesManager)

        appScope.launch {
            copyAssetsIfNeeded()
            if (!protectedStorageReady.await()) return@launch
            repository.observeSubscriptions()
                .distinctUntilChanged()
                .collect { subs ->
                    SubscriptionSyncScheduler.schedule(this@VeyroApplication, subs)
                }
        }
    }

    fun copyAssetsIfNeeded() {
        val assetFiles = listOf("geoip.dat", "geosite.dat")
        for (fileName in assetFiles) {
            val outFile = File(filesDir, fileName)
            if (!outFile.exists() || outFile.length() == 0L) {
                runCatching {
                    assets.open(fileName).use { input ->
                        outFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        }
    }
}
