// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import btm.m.auraplayer.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

internal enum class UpdateChannel(val prefValue: String) {
    GITHUB("github"),
    CLOUD_DISK("cloud_disk"),
    ;

    companion object {
        fun fromPref(raw: String?): UpdateChannel = when (raw) {
            CLOUD_DISK.prefValue -> CLOUD_DISK
            else -> GITHUB
        }
    }
}

internal data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val releaseNoteUrl: String,
    val apkUrl: String,
    val apkSize: Long,
    val releaseNotes: String = "",
    val sha256: String = "",
)

internal object AppUpdateManager {
    private const val PREFS_NAME = "software_update"
    private const val KEY_UPDATE_CHANNEL = "update_channel"
    private const val GITHUB_LATEST_RELEASE_API = "https://api.github.com/repos/Hyacine0336/HyacinePlayer/releases/latest"
    private const val MIRROR_PREFIX = "https://v6.gh-proxy.org/"
    private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")
    private val SHA256_LINE_REGEX = Regex("^([0-9a-fA-F]{64})\\s+\\*?(.+)$")

    @Volatile
    var startupUpdateChecked: Boolean = false

    @Volatile
    var startupUpdatePending: UpdateInfo? = null

    fun getUpdateChannel(context: Context): UpdateChannel {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return UpdateChannel.fromPref(prefs.getString(KEY_UPDATE_CHANNEL, null))
    }

    fun setUpdateChannel(context: Context, channel: UpdateChannel) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_UPDATE_CHANNEL, channel.prefValue)
            .apply()
    }

    fun fetchUpdateInfo(channel: UpdateChannel = UpdateChannel.GITHUB): UpdateInfo {
        val useMirror = channel == UpdateChannel.CLOUD_DISK
        val urls = if (useMirror) {
            listOf(GITHUB_LATEST_RELEASE_API, MIRROR_PREFIX + GITHUB_LATEST_RELEASE_API)
        } else {
            listOf(GITHUB_LATEST_RELEASE_API)
        }
        var lastError: Throwable? = null
        for (url in urls) {
            val attempt = runCatching {
                val raw = httpGet(url, acceptJson = true)
                val info = parseGithubRelease(raw, useMirror = useMirror)
                if (info.sha256.isNotBlank()) {
                    info
                } else {
                    val sumsInfo = extractApkAndSumsAsset(raw)
                    val resolvedSha256 = if (sumsInfo != null) {
                        val (apkName, sumsUrl) = sumsInfo
                        fetchSha256FromSums(sumsUrl, apkName, useMirror = useMirror)
                    } else {
                        ""
                    }
                    if (resolvedSha256.isNotBlank()) info.copy(sha256 = resolvedSha256) else info
                }
            }
            if (attempt.isSuccess) return attempt.getOrThrow()
            lastError = attempt.exceptionOrNull()
        }
        throw lastError ?: IllegalStateException("Unable to fetch update info")
    }

    fun parseGithubRelease(raw: String, useMirror: Boolean = false): UpdateInfo {
        val json = JSONObject(raw)
        val tagName = json.getString("tag_name").trim()
        val versionName = tagName.removePrefix("v").removePrefix("V")
        val releaseNotes = json.optString("body", "")
        val releaseNoteUrl = json.optString("html_url", "")
        val assets = json.optJSONArray("assets")

        var apkUrl = ""
        var apkSize = 0L
        var sha256 = ""
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val downloadUrl = asset.optString("browser_download_url", "")
                if (apkUrl.isBlank() && name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    apkUrl = downloadUrl
                    apkSize = asset.optLong("size", 0L)
                    val digest = asset.optString("digest", "").trim()
                    if (digest.startsWith("sha256:", ignoreCase = true)) {
                        val candidate = digest.substringAfter(':').lowercase(Locale.US)
                        if (SHA256_HEX_REGEX.matches(candidate)) {
                            sha256 = candidate
                        }
                    }
                    break
                }
            }
        }

        check(apkUrl.isNotBlank()) { "No APK asset found in release $tagName" }
        val resolvedApkUrl = applyMirrorIfNeeded(apkUrl, useMirror)
        val versionCode = if (compareSemver(versionName, BuildConfig.VERSION_NAME) > 0) {
            BuildConfig.VERSION_CODE.toLong() + 1L
        } else {
            BuildConfig.VERSION_CODE.toLong()
        }
        return UpdateInfo(
            versionCode = versionCode,
            versionName = versionName,
            releaseNoteUrl = releaseNoteUrl,
            apkUrl = resolvedApkUrl,
            apkSize = apkSize,
            releaseNotes = releaseNotes,
            sha256 = sha256,
        )
    }

    fun parseUpdateInfo(raw: String): UpdateInfo {
        val json = JSONObject(raw)
        val versionCode = json.optString("VersionCode").toLongOrNull() ?: json.optLong("VersionCode", 0L)
        val sha256 = json.optString("SHA256", "").trim().lowercase(Locale.US)
            .takeIf { SHA256_HEX_REGEX.matches(it) } ?: ""
        return UpdateInfo(
            versionCode = versionCode,
            versionName = json.getString("VersionName"),
            releaseNoteUrl = json.getString("ReleaseNoteURL"),
            apkUrl = json.getString("APKURL"),
            apkSize = json.optLong("APKSize", 0L),
            releaseNotes = json.optString("ReleaseNotes", ""),
            sha256 = sha256,
        )
    }

    fun compareSemver(a: String, b: String): Int {
        val (aCore, aPre) = splitSemver(a)
        val (bCore, bPre) = splitSemver(b)
        val maxCore = maxOf(aCore.size, bCore.size)
        for (i in 0 until maxCore) {
            val av = aCore.getOrElse(i) { 0 }
            val bv = bCore.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        if (aPre.isEmpty() && bPre.isEmpty()) return 0
        if (aPre.isEmpty()) return 1
        if (bPre.isEmpty()) return -1
        val maxPre = maxOf(aPre.size, bPre.size)
        for (i in 0 until maxPre) {
            if (i >= aPre.size) return -1
            if (i >= bPre.size) return 1
            val ai = aPre[i]
            val bi = bPre[i]
            if (ai == bi) continue
            val an = ai.toIntOrNull()
            val bn = bi.toIntOrNull()
            return when {
                an != null && bn != null -> an.compareTo(bn)
                an != null -> -1
                bn != null -> 1
                else -> ai.compareTo(bi)
            }
        }
        return 0
    }

    fun isUpdateAvailable(
        info: UpdateInfo,
        currentVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
        currentVersionName: String = BuildConfig.VERSION_NAME,
    ): Boolean = info.versionCode > currentVersionCode ||
        (info.versionName.isNotBlank() && compareSemver(info.versionName, currentVersionName) > 0)

    fun verifyDownloadedApkSha256(
        context: Context,
        downloadId: Long,
        expectedSha256: String,
    ): Boolean {
        val expected = expectedSha256.trim().lowercase(Locale.US)
        if (!SHA256_HEX_REGEX.matches(expected)) return false
        return runCatching {
            val manager = context.getSystemService(DownloadManager::class.java) ?: return@runCatching false
            val pfd = manager.openDownloadedFile(downloadId) ?: return@runCatching false
            val digest = MessageDigest.getInstance("SHA-256")
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            MessageDigest.isEqual(
                actual.toByteArray(Charsets.US_ASCII),
                expected.toByteArray(Charsets.US_ASCII),
            )
        }.getOrDefault(false)
    }

    fun fetchReleaseNote(url: String): String {
        val primary = runCatching { httpGet(url, acceptJson = false).trim() }
        if (primary.isSuccess) return primary.getOrThrow()
        throw primary.exceptionOrNull() ?: IllegalStateException("Unable to fetch release note")
    }

    internal fun parseSha256ForAsset(sumsContent: String, assetName: String): String {
        for (rawLine in sumsContent.lineSequence()) {
            val match = SHA256_LINE_REGEX.matchEntire(rawLine.trim()) ?: continue
            val hash = match.groupValues[1].lowercase(Locale.US)
            val fileToken = match.groupValues[2].trim().substringAfterLast('/')
            if (fileToken.equals(assetName, ignoreCase = true)) {
                return hash
            }
        }
        return ""
    }

    private fun extractApkAndSumsAsset(raw: String): Pair<String, String>? {
        val assets = JSONObject(raw).optJSONArray("assets") ?: return null
        var apkName = ""
        var sumsUrl = ""
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val url = asset.optString("browser_download_url", "")
            if (apkName.isBlank() && name.endsWith(".apk", ignoreCase = true)) {
                apkName = name
            } else if (sumsUrl.isBlank() && name.equals("SHA256SUMS.txt", ignoreCase = true) && url.isNotBlank()) {
                sumsUrl = url
            }
        }
        return if (apkName.isNotBlank() && sumsUrl.isNotBlank()) apkName to sumsUrl else null
    }

    private fun fetchSha256FromSums(sumsUrl: String, apkName: String, useMirror: Boolean): String {
        val candidates = if (useMirror) {
            listOf(applyMirrorIfNeeded(sumsUrl, true), sumsUrl).distinct()
        } else {
            listOf(sumsUrl)
        }
        for (candidate in candidates) {
            val result = runCatching {
                parseSha256ForAsset(httpGet(candidate, acceptJson = false), apkName)
            }.getOrDefault("")
            if (result.isNotBlank()) return result
        }
        return ""
    }

    private fun applyMirrorIfNeeded(url: String, useMirror: Boolean): String =
        if (useMirror && url.isNotBlank() && !url.startsWith(MIRROR_PREFIX)) {
            MIRROR_PREFIX + url
        } else {
            url
        }

    private fun splitSemver(raw: String): Pair<List<Int>, List<String>> {
        val normalized = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('+')
        val corePart = normalized.substringBefore('-')
        val prePart = if ('-' in normalized) normalized.substringAfter('-') else ""
        val core = corePart.split('.').map { it.toIntOrNull() ?: 0 }
        val pre = if (prePart.isBlank()) emptyList() else prePart.split('.')
        return core to pre
    }

    fun stripMarkdown(value: String): String = value
        .replace(Regex("^\\s{0,3}#{1,6}\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("[*_~`]+"), "")
        .replace(Regex("!\\[([^]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("^\\s*[-+*]\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("^\\s*\\d+[.)]\\s+", RegexOption.MULTILINE), "")

    fun formatApkSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024f)
        else -> "$bytes B"
    }

    fun hasRootAccess(): Boolean = runCatching {
        Runtime.getRuntime().exec(arrayOf("su", "-c", "id")).let { process ->
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.errorStream.close()
            process.waitFor(2, TimeUnit.SECONDS) && output.contains("uid=0")
        }
    }.getOrDefault(false)

    fun installDownloadedApk(context: Context, downloadId: Long): Boolean = runCatching {
        val manager = context.getSystemService(DownloadManager::class.java) ?: return@runCatching false
        val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId)) ?: return@runCatching false
        val uri = cursor.use {
            if (!it.moveToFirst()) return@use null
            it.getString(it.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
        } ?: return@runCatching false
        val path = Uri.parse(uri).path ?: return@runCatching false
        val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "pm install -r $path"))
        process.inputStream.close()
        process.errorStream.close()
        process.waitFor() == 0
    }.getOrDefault(false)

    private fun httpGet(url: String, acceptJson: Boolean): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            requestMethod = "GET"
            if (acceptJson) setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "HyacinePlayer/${BuildConfig.VERSION_NAME}")
        }
        return try {
            check(connection.responseCode in 200..299) { "HTTP ${connection.responseCode}" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
