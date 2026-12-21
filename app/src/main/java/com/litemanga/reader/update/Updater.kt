package com.litemanga.reader.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A newer release found on GitHub. [url] is the APK download link. */
class UpdateInfo(val version: String, val current: String, val notes: String, val url: String)

sealed interface UpdateUi {
    data object Idle : UpdateUi
    data object Checking : UpdateUi
    data object UpToDate : UpdateUi
    data object CheckFailed : UpdateUi
    data class Available(val info: UpdateInfo) : UpdateUi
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
 * Checks GitHub Releases for a newer APK and opens its download link in the browser.
 * The app never installs anything itself (no install permission); the browser downloads the APK and the
 * user taps it. Same package name + same signing key, so Android updates in place and keeps all data.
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

    /** Opens the APK link in the browser. */
    fun download(ctx: Context) {
        val info = (_state.value as? UpdateUi.Available)?.info ?: return
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        _state.value = UpdateUi.Idle
    }

    private fun fetchLatest(): UpdateInfo? {
        val c = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "LiteMangaReader")
        }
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
                    )
                }
            }
            return null
        } finally {
            c.disconnect()
        }
    }

    companion object {
        const val LATEST_URL = "https://api.github.com/repos/na22802311-create/Lite-Manga-Reader/releases/latest"
    }
}
