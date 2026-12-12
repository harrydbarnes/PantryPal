package com.example.pantrypal.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.pantrypal.BuildConfig
import kotlinx.coroutines.*
import org.json.JSONArray
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val REPO = "harrydbarnes/PantryPal"
private const val LIMIT = 160 * 1024 * 1024
private data class Update(val name: String, val url: String, val digest: String, val notes: String)

private fun <T> readHttps(url: String, block: (java.io.InputStream) -> T): T {
    val connection = URL(url).openConnection() as HttpsURLConnection
    return try {
        connection.connectTimeout = 10000
        connection.readTimeout = 30000
        connection.setRequestProperty("User-Agent", "PantryPal/${BuildConfig.VERSION_NAME}")
        check(connection.responseCode == 200)
        connection.inputStream.use(block)
    } finally {
        connection.disconnect()
    }
}

private fun findUpdate(): Update? {
    val releases = readHttps("https://api.github.com/repos/$REPO/releases?per_page=100") {
        JSONArray(it.bufferedReader().readText())
    }
    val preview = BuildConfig.BUILD_TYPE == "preview"
    val suffix = if (preview) "-preview" else ""
    val pattern = Regex("""PantryPal-1\.1\.(\d+)${suffix}\.apk""")
    var best = BuildConfig.VERSION_CODE
    var update: Update? = null
    for (i in 0 until releases.length()) {
        val release = releases.getJSONObject(i)
        if (release.getBoolean("draft") || release.getBoolean("prerelease") != preview) continue
        val assets = release.getJSONArray("assets")
        for (j in 0 until assets.length()) {
            val asset = assets.getJSONObject(j)
            val name = asset.getString("name")
            val match = pattern.matchEntire(name) ?: continue
            val number = match.groupValues[1].toIntOrNull() ?: continue
            if (number !in 1..2000000000 || number + 1000 <= best) continue
            val url = asset.getString("browser_download_url")
            require(url.startsWith("https://github.com/$REPO/releases/download/"))
            val digest = asset.optString("digest").removePrefix("sha256:")
            require(digest.matches(Regex("[a-f0-9]{64}")))
            update = Update(name, url, digest, release.optString("body").take(600))
            best = number + 1000
        }
    }
    return update
}

@Suppress("DEPRECATION", "PackageManagerGetSignatures")
private suspend fun download(context: Context, update: Update): Uri {
    val folder = File(context.cacheDir, "updates").apply { mkdirs() }
    folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86400000L }
        ?.forEach { it.delete() }
    val file = File.createTempFile("install-", ".apk", folder)
    try {
        val hash = MessageDigest.getInstance("SHA-256")
        val job = currentCoroutineContext()
        readHttps(update.url) { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(65536)
                var total = 0
                while (true) {
                    job.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= LIMIT)
                    hash.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
            }
        }
        require(hash.digest().joinToString("") { "%02x".format(it) } == update.digest)
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName, flags)
        val apk = requireNotNull(pm.getPackageArchiveInfo(file.path, flags))
        require(apk.packageName == context.packageName && update.name == "PantryPal-${apk.versionName}.apk")
        require(PackageInfoCompat.getLongVersionCode(apk) > BuildConfig.VERSION_CODE)
        fun signers(info: android.content.pm.PackageInfo) =
            if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners.orEmpty().toSet()
            else info.signatures.orEmpty().toSet()
        require(signers(apk).isNotEmpty() && signers(apk) == signers(installed))
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (e: Exception) {
        file.delete()
        throw e
    }
}

@Composable
internal fun UpdateControls() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("launch", Context.MODE_PRIVATE) }
    var resume by remember { mutableStateOf(prefs.getBoolean("resume", false)) }
    Text("Reopen the last main tab on launch")
    Switch(checked = resume, onCheckedChange = {
        resume = it
        prefs.edit().putBoolean("resume", it).apply()
    })
    if (BuildConfig.DEBUG) return
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<Update?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf<Uri?>(null) }
    val candidate = update
    if (candidate != null) Text(candidate.notes)
    Button(enabled = !busy, onClick = {
        busy = true
        scope.launch {
            try {
                if (candidate == null) {
                    status = "Checking GitHub…"
                    update = withContext(Dispatchers.IO) { findUpdate() }
                    status = update?.name ?: "No newer build found for this channel."
                } else if (!context.packageManager.canRequestPackageInstalls()) {
                    status = "Allow installs from PantryPal, then tap again."
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                } else {
                    status = "Downloading and verifying…"
                    val uri = ready ?: withContext(Dispatchers.IO) { download(context, candidate) }
                    ready = uri
                    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    status = "Confirm installation in Android."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ready = null
                update = null
                status = "Could not check or verify this update. Please retry."
            } finally {
                busy = false
            }
        }
    }) {
        Text(if (candidate == null) "Check for updates" else if (ready == null) "Download update" else "Open installer")
    }
    if (status.isNotBlank()) Text(status)
}
