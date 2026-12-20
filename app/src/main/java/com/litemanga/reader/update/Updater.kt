package com.litemanga.reader.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A newer release found on GitHub. */
class UpdateInfo(val version: String, val current: String, val notes: String, val url: String, val size: Long)

sealed interface UpdateUi {
    data object Idle : UpdateUi
    data object Checking : UpdateUi
    data object UpToDate : UpdateUi
    data object CheckFailed : UpdateUi
    data class Available(val info: UpdateInfo) : UpdateUi
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateUi
    data class Ready(val info: UpdateInfo, val file: File) : UpdateUi
    data class DownloadFailed(val info: UpdateInfo) : UpdateUi
}

/** True when [latest] ("1.2.0" or "v1.2.0") is a higher version than [current]. Missing parts count as 0. */
fun isNewer(latest: String, current: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

/**
 * Checks GitHub Releases for a newer APK, downloads it and hands it to the system package installer.
 * Same package name + same signing key as the installed app, so Android updates in place and keeps all data.
 */
class Updater(private val app: Application, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<UpdateUi>(UpdateUi.Idle)
    val state: StateFlow<UpdateUi> = _state

    private var job: Job? = null
    private var autoChecked = false

    private val current: String by lazy {
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "0"
    }

    /** Once per app launch, silent on failure. Called from the main screens only, never from the reader. */
    fun autoCheck() {
        if (autoChecked) return
        autoChecked = true
        checkForUpdate(manual = false)
    }

    fun checkForUpdate(manual: Boolean = true) {
        if (job?.isActive == true) return
        if (manual) _state.value = UpdateUi.Checking
        job = scope.launch {
            val found = try {
                withContext(Dispatchers.IO) { fetchLatest() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = if (manual) UpdateUi.CheckFailed else UpdateUi.Idle
                return@launch
            }
            _state.value = when {
                found != null && isNewer(found.version, current) -> UpdateUi.Available(found)
                manual -> UpdateUi.UpToDate
                else -> UpdateUi.Idle
            }
        }
    }

    /** "Later": hide the dialog; it comes back on the next app launch. */
    fun later() {
        job?.cancel()
        _state.value = UpdateUi.Idle
    }

    fun download() {
        val info = when (val s = _state.value) {
            is UpdateUi.Available -> s.info
            is UpdateUi.DownloadFailed -> s.info
            else -> return
        }
        _state.value = UpdateUi.Downloading(info, 0f)
        job?.cancel()
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { downloadApk(info) }
                _state.value = UpdateUi.Ready(info, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UpdateUi.DownloadFailed(info)
            }
        }
    }

    /** Opens the official system installer. If installs from this app are not yet allowed, opens that setting first. */
    fun install(ctx: Context, file: File) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "LiteMangaReader")
        }

    private fun fetchLatest(): UpdateInfo? {
        val c = open(LATEST_URL)
        try {
            if (c.responseCode == 404) return null // no release published yet
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val assets = j.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    return UpdateInfo(
                        version = j.getString("tag_name").removePrefix("v"),
                        current = current,
                        notes = j.optString("body").trim(),
                        url = a.getString("browser_download_url"),
                        size = a.optLong("size"),
                    )
                }
            }
            return null
        } finally {
            c.disconnect()
        }
    }

    private suspend fun downloadApk(info: UpdateInfo): File {
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val tmp = File(dir, "download.part")
        val out = File(dir, "LiteMangaReader-${info.version}.apk")
        val c = open(info.url)
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val total = c.contentLengthLong.takeIf { it > 0 } ?: info.size
            var done = 0L
            var lastPct = -1
            c.inputStream.use { input ->
                tmp.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        done += n
                        val pct = if (total > 0) (done * 100 / total).toInt() else 0
                        if (pct != lastPct) {
                            lastPct = pct
                            _state.value = UpdateUi.Downloading(info, pct / 100f)
                        }
                        currentCoroutineContext().ensureActive()
                    }
                }
            }
            check(tmp.length() > 0 && (total <= 0 || tmp.length() == total)) { "incomplete download" }
            check(tmp.renameTo(out)) { "rename failed" }
            return out
        } catch (e: Exception) {
            tmp.delete()
            throw e
        } finally {
            c.disconnect()
        }
    }

    companion object {
        const val LATEST_URL = "https://api.github.com/repos/na22802311-create/Lite-Manga-Reader/releases/latest"
    }
}
