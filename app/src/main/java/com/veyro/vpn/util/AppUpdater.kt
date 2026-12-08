package com.veyro.vpn.util

import android.content.Context
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import android.content.pm.PackageManager
import com.veyro.vpn.BuildConfig
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

internal object AppUpdater {
    private const val REPO = "https://github.com/wemkk1/rele-xray/releases/download/"
    private const val MAX_BYTES = 160L * 1024 * 1024

    private fun connect(raw: String): HttpsURLConnection {
        var url = URL(raw)
        repeat(6) {
            require(url.protocol == "https" && url.userInfo == null && (url.port == -1 || url.port == 443) &&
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

    fun download(context: Context, onProgress: (Int) -> Unit): File {
        val metadata = connect("https://api.github.com/repos/wemkk1/rele-xray/releases/latest")
        val root = try {
            val text = metadata.inputStream.use { it.readImportText(2 * 1024 * 1024) }
            JSONObject(text)
        } finally { metadata.disconnect() }
        require(!root.optBoolean("draft") && !root.optBoolean("prerelease"))
        val tag = root.getString("tag_name")
        require(Regex("v[0-9]+(?:[.][0-9]+){2,3}").matches(tag)) { "Invalid release tag" }
        val assets = root.getJSONArray("assets")
        val releaseAssets = (0 until assets.length()).map { assets.getJSONObject(it) }
        val assetName = UpdateAssetSelector.select(releaseAssets.map { it.getString("name") }, tag, BuildConfig.DEBUG)
        val asset = releaseAssets.single { it.getString("name") == assetName }
        val url = asset.getString("browser_download_url")
        val expectedSize = asset.getLong("size")
        require(url == "$REPO$tag/$assetName" && expectedSize in 1..MAX_BYTES)
        val digest = MessageDigest.getInstance("SHA-256")
        val expectedDigest = asset.optString("digest", "").takeUnless { it.isBlank() || it == "null" }
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val connection = connect(url)
        val file = File.createTempFile("release-universal-", ".apk", folder)
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    var percent = 0
                    val deadline = android.os.SystemClock.elapsedRealtime() + 10 * 60 * 1000L
                    while (true) {
                        require(android.os.SystemClock.elapsedRealtime() < deadline) { "APK download timed out" }
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= expectedSize) { "APK exceeds declared size" }
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        val next = (total * 100 / expectedSize).toInt().coerceAtMost(99)
                        if (next != percent) {
                            percent = next
                            onProgress(percent)
                        }
                    }
                    require(total == expectedSize) { "Incomplete APK" }
                }
            }
            if (expectedDigest != null) {
                val actualDigest = digest.digest().joinToString("") { "%02x".format(it) }
                require(expectedDigest == "sha256:$actualDigest") { "APK digest mismatch" }
            }
            val pm = context.packageManager
            val signatureFlags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val archive = pm.getPackageArchiveInfo(file.path, signatureFlags)
                ?: error("Invalid APK")
            val installed = pm.getPackageInfo(context.packageName, signatureFlags)
            require(archive.packageName == BuildConfig.APPLICATION_ID &&
                archive.versionName == tag.removePrefix("v") &&
                PackageInfoCompat.getLongVersionCode(archive) > PackageInfoCompat.getLongVersionCode(installed)) { "Unexpected APK version or package" }
            val trusted = if (Build.VERSION.SDK_INT >= 28) installed.signingInfo?.apkContentsSigners else installed.signatures
            val downloaded = if (Build.VERSION.SDK_INT >= 28) archive.signingInfo?.apkContentsSigners else archive.signatures
            require(!trusted.isNullOrEmpty() && trusted.toSet() == downloaded?.toSet()) { "APK signature mismatch" }
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        } finally { connection.disconnect() }
    }
}
