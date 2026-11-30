package com.veyro.vpn

import android.app.Application
import android.system.Os
import android.system.OsConstants
import com.veyro.vpn.data.local.PreferencesManager
import com.veyro.vpn.data.local.VeyroDatabase
import com.veyro.vpn.data.repository.VeyroRepository
import com.veyro.vpn.sync.SubscriptionSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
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

    override fun onCreate() {
        super.onCreate()
        // Set XRAY_LOCATION_ASSET BEFORE libgojni.so is loaded by Go runtime
        runCatching {
            Os.setenv("XRAY_LOCATION_ASSET", filesDir.absolutePath, true)
            // Clean up any legacy plaintext config or probe files on disk
            File(filesDir, "config.json").delete()
            filesDir.listFiles { _, name -> name.startsWith("probe_") && name.endsWith(".json") }
                ?.forEach { it.delete() }
            val errLog = File(filesDir, "xray_stderr.log")
            if (BuildConfig.DEBUG) {
                val pfd = Os.open(
                    errLog.absolutePath,
                    OsConstants.O_WRONLY or OsConstants.O_CREAT or OsConstants.O_TRUNC,
                    0b110_100_000
                )
                Os.dup2(pfd, OsConstants.STDERR_FILENO)
                Os.close(pfd)
            } else {
                errLog.delete()
            }
        }

        database = VeyroDatabase.getInstance(this)
        preferencesManager = PreferencesManager(this)
        repository = VeyroRepository(this, database.veyroDao(), preferencesManager)

        appScope.launch {
            copyAssetsIfNeeded()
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
