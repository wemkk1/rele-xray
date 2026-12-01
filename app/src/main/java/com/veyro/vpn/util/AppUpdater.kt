package com.veyro.vpn.util

import android.content.Context
import android.content.pm.PackageManager
import com.veyro.vpn.BuildConfig
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

internal object AppUpdater {
    private const val REPO = "https://github.com/wemkk1/veyro-xray/releases/download/"
    private const val MAX_BYTES = 160L * 1024 * 1024

    private fun connect(raw: String): HttpsURLConnection {
        var url = URL(raw)
        repeat(6) {
            require(url.protocol == "https" && url.userInfo == null &&
                url.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"))
            val connection = (url.openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Veyro-Android")
            }
            if (connection.responseCode in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                require(!location.isNullOrBlank()) { "Invalid download redirect" }
                url = URL(url, location)
            } else {
                if (connection.responseCode != 200) {
                    connection.disconnect()
                    error("Download failed")
                }
                return connection
            }
        }
        error("Too many redirects")
    }

    fun download(context: Context): File {
        val metadata = connect("https://api.github.com/repos/wemkk1/veyro-xray/releases/latest")
        val root = try {
            val text = metadata.inputStream.use { it.readImportText(2 * 1024 * 1024) }
            JSONObject(text)
        } finally { metadata.disconnect() }
        require(!root.optBoolean("draft") && !root.optBoolean("prerelease"))
        val assets = root.getJSONArray("assets")
        val asset = (0 until assets.length()).map { assets.getJSONObject(it) }.single {
            it.getString("name").endsWith("-universal.apk") &&
                !it.getString("name").contains("debug", true)
        }
        val url = asset.getString("browser_download_url")
        require(url.startsWith(REPO) && asset.getLong("size") in 1..MAX_BYTES)
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val connection = connect(url)
        val file = File.createTempFile("release-universal-", ".apk", folder)
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_BYTES) { "APK too large" }
                        output.write(buffer, 0, count)
                    }
                    require(total == asset.getLong("size")) { "Incomplete APK" }
                }
            }
            val pm = context.packageManager
            val archive = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: error("Invalid APK")
            val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            require(archive.packageName == BuildConfig.APPLICATION_ID &&
                archive.longVersionCode > installed.longVersionCode) { "Unexpected APK version or package" }
            val trusted = installed.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
            val downloaded = archive.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
            require(!trusted.isNullOrEmpty() && trusted == downloaded) { "APK signature mismatch" }
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        } finally { connection.disconnect() }
    }
}
