package btm.m.auraplayer.data

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

enum class AppFont(val prefValue: String, val displayName: String) {
    SYSTEM("system", "跟随系统"),
    MISANS("misans", "MiSans"),
    HARMONY_SANS("harmony_sans", "HarmonyOS Sans"),
    NOTO_SANS_CN("noto_sans_cn", "Noto Sans CN");

    companion object {
        fun fromPreference(raw: String?): AppFont =
            entries.firstOrNull {
                it.prefValue == raw || it.name.equals(raw, ignoreCase = true)
            } ?: SYSTEM
    }
}

enum class AppFontSource {
    SYSTEM_DEFAULT,
    SYSTEM_FILE,
    CACHED_FILE,
    DOWNLOADING,
    NOT_DOWNLOADED,
    ERROR,
}

data class AppFontResolved(
    val font: AppFont,
    val fontFamily: FontFamily?,
    val typeface: Typeface?,
    val source: AppFontSource,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val regularFile: File? = null,
    val isVariable: Boolean = false,
)

fun adjustedFontWeight(baseWeight: Int, offset: Int): Int =
    (baseWeight + offset).coerceIn(100, 900)

fun shiftFontWeight(weight: FontWeight?, offset: Int): FontWeight? {
    if (offset == 0) return weight
    return FontWeight(adjustedFontWeight((weight ?: FontWeight.Normal).weight, offset))
}

internal const val MIN_FONT_FILE_BYTES = 32 * 1024L
private const val NOTO_CJK_SC_TTC_INDEX = 2
private const val VF_MARKER_FILE = "is_variable_font"

internal fun validateFontHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 4) return false
    val b0 = bytes[0].toInt() and 0xFF
    val b1 = bytes[1].toInt() and 0xFF
    val b2 = bytes[2].toInt() and 0xFF
    val b3 = bytes[3].toInt() and 0xFF
    val isTrueType = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
    val isOpenType = b0 == 'O'.code && b1 == 'T'.code && b2 == 'T'.code && b3 == 'O'.code
    val isTrueTypeCollection = b0 == 't'.code && b1 == 't'.code && b2 == 'c'.code && b3 == 'f'.code
    val isAppleTrueType = b0 == 't'.code && b1 == 'r'.code && b2 == 'u'.code && b3 == 'e'.code
    return isTrueType || isOpenType || isTrueTypeCollection || isAppleTrueType
}

internal fun isValidFontFile(file: File): Boolean {
    if (!file.isFile || file.length() < MIN_FONT_FILE_BYTES) return false
    val header = ByteArray(4)
    val readCount = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
    return readCount == 4 && validateFontHeader(header)
}

internal data class MiSansZipSelection(
    val variableEntry: String? = null,
    val regularEntry: String? = null,
    val mediumEntry: String? = null,
) {
    val isUsable: Boolean get() = variableEntry != null || regularEntry != null
}

internal fun isSafeZipEntryName(entryName: String): Boolean {
    if (entryName.isBlank()) return false
    if (entryName.startsWith("/") || entryName.startsWith("\\")) return false
    if (entryName.contains(':')) return false
    val normalized = entryName.replace('\\', '/')
    val segments = normalized.split('/')
    return segments.none { it == ".." }
}

internal fun selectMiSansZipEntries(entryNames: Collection<String>): MiSansZipSelection {
    val candidates = entryNames
        .filter { name ->
            if (!isSafeZipEntryName(name)) return@filter false
            val normalized = name.replace('\\', '/')
            if (normalized.endsWith('/')) return@filter false
            if (normalized.contains("__MACOSX/", ignoreCase = true)) return@filter false
            val baseName = normalized.substringAfterLast('/')
            if (baseName.startsWith("._")) return@filter false
            true
        }
        .sortedBy { it.length }

    fun findByBaseName(target: String): String? =
        candidates.firstOrNull { name ->
            name.replace('\\', '/').substringAfterLast('/').equals(target, ignoreCase = true)
        }

    val vf = findByBaseName("MiSansVF.ttf")
    if (vf != null) {
        return MiSansZipSelection(variableEntry = vf)
    }
    val regular = findByBaseName("MiSans-Regular.ttf")
    val medium = findByBaseName("MiSans-Medium.ttf")
    return MiSansZipSelection(
        regularEntry = regular,
        mediumEntry = medium,
    )
}

private data class SystemFontCandidate(
    val regularPath: String,
    val mediumPaths: List<String> = emptyList(),
    val ttcIndex: Int? = null,
    val isVariable: Boolean = false,
)

private object FontDownloadUrls {
    const val HARMONY_REGULAR_PRIMARY =
        "https://v6.gh-proxy.org/https://github.com/iota9star/fonts/releases/download/1.0.0/HarmonyOS_Sans_SC_Regular.ttf"
    const val HARMONY_REGULAR_FALLBACK =
        "https://github.com/iota9star/fonts/releases/download/1.0.0/HarmonyOS_Sans_SC_Regular.ttf"
    const val HARMONY_MEDIUM_PRIMARY =
        "https://v6.gh-proxy.org/https://github.com/iota9star/fonts/releases/download/1.0.0/HarmonyOS_Sans_SC_Medium.ttf"
    const val HARMONY_MEDIUM_FALLBACK =
        "https://github.com/iota9star/fonts/releases/download/1.0.0/HarmonyOS_Sans_SC_Medium.ttf"
    const val MISANS_ZIP =
        "https://cdn.cnbj1.fds.api.mi-img.com/vipmlmodel/font/MiSans/MiSans.zip"
    const val NOTO_SC_REGULAR_PRIMARY =
        "https://cdn.jsdelivr.net/gh/notofonts/noto-cjk@main/Sans/OTF/SimplifiedChinese/NotoSansCJKsc-Regular.otf"
    const val NOTO_SC_REGULAR_FALLBACK =
        "https://v6.gh-proxy.org/https://github.com/notofonts/noto-cjk/raw/main/Sans/OTF/SimplifiedChinese/NotoSansCJKsc-Regular.otf"
}

object AppFontManager {
    private val systemDefaultResolved = AppFontResolved(
        font = AppFont.SYSTEM,
        fontFamily = null,
        typeface = null,
        source = AppFontSource.SYSTEM_DEFAULT,
        progress = 1f,
    )

    private val _states = MutableStateFlow<Map<AppFont, AppFontResolved>>(
        mapOf(AppFont.SYSTEM to systemDefaultResolved),
    )
    val states: StateFlow<Map<AppFont, AppFontResolved>> = _states.asStateFlow()

    private val resolvedCache = ConcurrentHashMap<AppFont, AppFontResolved>().apply {
        put(AppFont.SYSTEM, systemDefaultResolved)
    }
    private val shiftedFontFamilyCache = ConcurrentHashMap<Pair<String, Int>, FontFamily>()
    private val downloadMutexes = ConcurrentHashMap<AppFont, Mutex>()

    fun fontFamilyForWeightOffset(resolved: AppFontResolved, weightOffset: Int): FontFamily? {
        if (weightOffset == 0) return resolved.fontFamily
        val file = resolved.regularFile
        if (!resolved.isVariable || file == null) return resolved.fontFamily
        val key = file.absolutePath to weightOffset
        shiftedFontFamilyCache[key]?.let { return it }
        val built = runCatching {
            val weights = listOf(100, 200, 300, 400, 500, 600, 700, 800, 900)
            FontFamily(
                weights.map { w ->
                    Font(
                        file = file,
                        weight = FontWeight(w),
                        style = FontStyle.Normal,
                        variationSettings = FontVariation.Settings(
                            FontVariation.weight(adjustedFontWeight(w, weightOffset)),
                        ),
                    )
                },
            )
        }.getOrNull() ?: return resolved.fontFamily
        shiftedFontFamilyCache[key] = built
        return built
    }

    private val httpClient by lazy {
        CloudHttpClient.media.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private fun systemCandidates(font: AppFont): List<SystemFontCandidate> = when (font) {
        AppFont.SYSTEM -> emptyList()
        AppFont.MISANS -> listOf(
            SystemFontCandidate("/system/fonts/MiSansVF.ttf", isVariable = true),
            SystemFontCandidate("/product/fonts/MiSansVF.ttf", isVariable = true),
            SystemFontCandidate(
                regularPath = "/system/fonts/MiSans-Regular.ttf",
                mediumPaths = listOf("/system/fonts/MiSans-Medium.ttf"),
            ),
        )
        AppFont.HARMONY_SANS -> listOf(
            SystemFontCandidate(
                regularPath = "/system/fonts/HarmonyOS_Sans_SC_Regular.ttf",
                mediumPaths = listOf(
                    "/system/fonts/HarmonyOS_Sans_SC_Medium.ttf",
                    "/product/fonts/HarmonyOS_Sans_SC_Medium.ttf",
                ),
            ),
            SystemFontCandidate(
                regularPath = "/system/fonts/HarmonyOS_Sans_SC.ttf",
                mediumPaths = listOf("/system/fonts/HarmonyOS_Sans_SC_Medium.ttf"),
            ),
            SystemFontCandidate(
                regularPath = "/product/fonts/HarmonyOS_Sans_SC_Regular.ttf",
                mediumPaths = listOf("/product/fonts/HarmonyOS_Sans_SC_Medium.ttf"),
            ),
        )
        AppFont.NOTO_SANS_CN -> listOf(
            SystemFontCandidate(
                regularPath = "/system/fonts/NotoSansCJK-Regular.ttc",
                ttcIndex = NOTO_CJK_SC_TTC_INDEX,
            ),
            SystemFontCandidate("/system/fonts/NotoSansSC-Regular.otf"),
            SystemFontCandidate("/system/fonts/NotoSansSC-VF.ttf", isVariable = true),
        )
    }

    fun cacheDir(context: Context, font: AppFont): File =
        context.filesDir.resolve("fonts/${font.prefValue}")

    private fun publish(resolved: AppFontResolved) {
        if (resolved.source == AppFontSource.SYSTEM_DEFAULT ||
            resolved.source == AppFontSource.SYSTEM_FILE ||
            resolved.source == AppFontSource.CACHED_FILE
        ) {
            if (resolved.source == AppFontSource.CACHED_FILE) {
                resolved.regularFile?.let { file ->
                    shiftedFontFamilyCache.keys.removeAll { it.first == file.absolutePath }
                }
            }
            resolvedCache[resolved.font] = resolved
        }
        _states.update { it + (resolved.font to resolved) }
    }

    fun resolveImmediate(context: Context, font: AppFont): AppFontResolved {
        if (font == AppFont.SYSTEM) return systemDefaultResolved
        resolvedCache[font]?.let { return it }

        val systemResolved = tryResolveSystemFont(font)
        if (systemResolved != null) {
            publish(systemResolved)
            return systemResolved
        }

        val cachedResolved = tryResolveCachedFont(context, font)
        if (cachedResolved != null) {
            publish(cachedResolved)
            return cachedResolved
        }

        return _states.value[font] ?: AppFontResolved(
            font = font,
            fontFamily = null,
            typeface = null,
            source = AppFontSource.NOT_DOWNLOADED,
        )
    }

    suspend fun ensureAvailable(context: Context, font: AppFont): AppFontResolved = withContext(Dispatchers.IO) {
        if (font == AppFont.SYSTEM) return@withContext systemDefaultResolved
        val immediate = resolveImmediate(context, font)
        if (immediate.source == AppFontSource.SYSTEM_FILE || immediate.source == AppFontSource.CACHED_FILE) {
            return@withContext immediate
        }

        val mutex = downloadMutexes.getOrPut(font) { Mutex() }
        mutex.withLock {
            val rechecked = resolveImmediate(context, font)
            if (rechecked.source == AppFontSource.SYSTEM_FILE || rechecked.source == AppFontSource.CACHED_FILE) {
                return@withLock rechecked
            }

            publish(
                AppFontResolved(
                    font = font,
                    fontFamily = null,
                    typeface = null,
                    source = AppFontSource.DOWNLOADING,
                    progress = 0f,
                ),
            )

            val appContext = context.applicationContext
            val dir = cacheDir(appContext, font).apply { mkdirs() }
            try {
                when (font) {
                    AppFont.SYSTEM -> return@withLock systemDefaultResolved
                    AppFont.HARMONY_SANS -> downloadHarmonySans(font, dir)
                    AppFont.MISANS -> downloadMiSans(font, dir)
                    AppFont.NOTO_SANS_CN -> downloadNotoSansCn(font, dir)
                }
                val loaded = tryResolveCachedFont(appContext, font)
                    ?: throw FontDownloadException("字体文件校验失败，请重新下载")
                publish(loaded)
                loaded
            } catch (ce: CancellationException) {
                cleanupTempFiles(dir)
                publish(
                    AppFontResolved(
                        font = font,
                        fontFamily = null,
                        typeface = null,
                        source = AppFontSource.NOT_DOWNLOADED,
                    ),
                )
                throw ce
            } catch (e: FontDownloadException) {
                cleanupTempFiles(dir)
                val failed = AppFontResolved(
                    font = font,
                    fontFamily = null,
                    typeface = null,
                    source = AppFontSource.ERROR,
                    errorMessage = e.message ?: "字体下载失败，请稍后重试",
                )
                publish(failed)
                failed
            } catch (e: Exception) {
                cleanupTempFiles(dir)
                val failed = AppFontResolved(
                    font = font,
                    fontFamily = null,
                    typeface = null,
                    source = AppFontSource.ERROR,
                    errorMessage = "字体下载失败，请检查网络后重试",
                )
                publish(failed)
                failed
            }
        }
    }

    private fun tryResolveSystemFont(font: AppFont): AppFontResolved? {
        for (candidate in systemCandidates(font)) {
            val regularFile = File(candidate.regularPath)
            if (!isValidFontFile(regularFile)) continue
            val mediumFile = candidate.mediumPaths
                .map(::File)
                .firstOrNull(::isValidFontFile)
            val pair = buildFontPair(
                regularFile = regularFile,
                mediumFile = mediumFile,
                ttcIndex = candidate.ttcIndex,
                isVariable = candidate.isVariable,
            ) ?: continue
            return AppFontResolved(
                font = font,
                fontFamily = pair.first,
                typeface = pair.second,
                source = AppFontSource.SYSTEM_FILE,
                progress = 1f,
                regularFile = regularFile,
                isVariable = candidate.isVariable,
            )
        }
        return null
    }

    private fun tryResolveCachedFont(context: Context, font: AppFont): AppFontResolved? {
        val dir = cacheDir(context, font)
        if (!dir.isDirectory) return null
        val regularFile = listOf("regular.ttf", "regular.otf")
            .map { dir.resolve(it) }
            .firstOrNull(::isValidFontFile)
            ?: return null
        val mediumFile = listOf("medium.ttf", "medium.otf")
            .map { dir.resolve(it) }
            .firstOrNull(::isValidFontFile)
        val isVariable = dir.resolve(VF_MARKER_FILE).isFile
        val pair = buildFontPair(
            regularFile = regularFile,
            mediumFile = mediumFile,
            ttcIndex = null,
            isVariable = isVariable,
        ) ?: return null
        return AppFontResolved(
            font = font,
            fontFamily = pair.first,
            typeface = pair.second,
            source = AppFontSource.CACHED_FILE,
            progress = 1f,
            regularFile = regularFile,
            isVariable = isVariable,
        )
    }

    private fun buildFontPair(
        regularFile: File,
        mediumFile: File?,
        ttcIndex: Int?,
        isVariable: Boolean,
    ): Pair<FontFamily, Typeface>? {
        val typeface = runCatching {
            if (ttcIndex != null) {
                Typeface.Builder(regularFile).setTtcIndex(ttcIndex).build()
            } else {
                Typeface.createFromFile(regularFile)
            }
        }.getOrNull() ?: return null

        val fontFamily = runCatching {
            when {
                ttcIndex != null -> FontFamily(typeface)
                isVariable -> FontFamily(
                    Font(
                        file = regularFile,
                        weight = FontWeight.Normal,
                        style = FontStyle.Normal,
                        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
                    ),
                    Font(
                        file = regularFile,
                        weight = FontWeight.Medium,
                        style = FontStyle.Normal,
                        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
                    ),
                    Font(
                        file = regularFile,
                        weight = FontWeight.SemiBold,
                        style = FontStyle.Normal,
                        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
                    ),
                    Font(
                        file = regularFile,
                        weight = FontWeight.Bold,
                        style = FontStyle.Normal,
                        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
                    ),
                )
                mediumFile != null -> FontFamily(
                    Font(file = regularFile, weight = FontWeight.Normal, style = FontStyle.Normal),
                    Font(file = mediumFile, weight = FontWeight.Medium, style = FontStyle.Normal),
                )
                else -> FontFamily(
                    Font(file = regularFile, weight = FontWeight.Normal, style = FontStyle.Normal),
                )
            }
        }.getOrElse {
            FontFamily(typeface)
        }
        return fontFamily to typeface
    }

    private fun downloadHarmonySans(font: AppFont, dir: File) {
        val targetRegular = dir.resolve("regular.ttf")
        val tmpRegular = dir.resolve("regular.ttf.tmp")
        downloadWithFallback(
            font = font,
            urls = listOf(FontDownloadUrls.HARMONY_REGULAR_PRIMARY, FontDownloadUrls.HARMONY_REGULAR_FALLBACK),
            destination = tmpRegular,
            progressStart = 0f,
            progressEnd = 0.85f,
        )
        verifyAndPromote(tmpRegular, targetRegular, dir, listOf("regular.otf"))
        dir.resolve(VF_MARKER_FILE).delete()

        // Optional Medium weight: failure should not abort a valid Regular installation.
        val targetMedium = dir.resolve("medium.ttf")
        val tmpMedium = dir.resolve("medium.ttf.tmp")
        runCatching {
            downloadWithFallback(
                font = font,
                urls = listOf(FontDownloadUrls.HARMONY_MEDIUM_PRIMARY, FontDownloadUrls.HARMONY_MEDIUM_FALLBACK),
                destination = tmpMedium,
                progressStart = 0.85f,
                progressEnd = 0.99f,
            )
            verifyAndPromote(tmpMedium, targetMedium, dir, listOf("medium.otf"))
        }.onFailure {
            tmpMedium.delete()
        }
    }

    private fun downloadNotoSansCn(font: AppFont, dir: File) {
        val targetRegular = dir.resolve("regular.otf")
        val tmpRegular = dir.resolve("regular.otf.tmp")
        downloadWithFallback(
            font = font,
            urls = listOf(FontDownloadUrls.NOTO_SC_REGULAR_PRIMARY, FontDownloadUrls.NOTO_SC_REGULAR_FALLBACK),
            destination = tmpRegular,
            progressStart = 0f,
            progressEnd = 0.98f,
        )
        verifyAndPromote(tmpRegular, targetRegular, dir, listOf("regular.ttf", "medium.ttf", "medium.otf"))
        dir.resolve(VF_MARKER_FILE).delete()
    }

    private fun downloadMiSans(font: AppFont, dir: File) {
        val tmpZip = dir.resolve("misans.zip.tmp")
        try {
            downloadToFile(
                font = font,
                url = FontDownloadUrls.MISANS_ZIP,
                destination = tmpZip,
                progressStart = 0f,
                progressEnd = 0.82f,
            )
            reportProgress(font, 0.86f)
            val canonicalDir = dir.canonicalFile
            ZipFile(tmpZip).use { zip ->
                val entries = zip.entries().toList()
                val selection = selectMiSansZipEntries(entries.map { it.name })
                if (!selection.isUsable) {
                    throw FontDownloadException("下载的字体包中未找到可用的 MiSans 文件")
                }

                fun extractEntry(entryName: String, tmpName: String): File {
                    if (!isSafeZipEntryName(entryName)) {
                        throw FontDownloadException("字体包路径异常，已取消导入")
                    }
                    val entry = zip.getEntry(entryName)
                        ?: throw FontDownloadException("字体包内容不完整，请重试")
                    val outFile = dir.resolve(tmpName).canonicalFile
                    if (!outFile.path.startsWith(canonicalDir.path + File.separator)) {
                        throw FontDownloadException("字体包路径异常，已取消导入")
                    }
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        }
                    }
                    return outFile
                }

                val vfName = selection.variableEntry
                if (vfName != null) {
                    val tmpVf = extractEntry(vfName, "regular.ttf.tmp")
                    reportProgress(font, 0.95f)
                    verifyAndPromote(
                        tmpFile = tmpVf,
                        targetFile = dir.resolve("regular.ttf"),
                        dir = dir,
                        obsoleteNames = listOf("regular.otf", "medium.ttf", "medium.otf"),
                    )
                    dir.resolve(VF_MARKER_FILE).writeText("1")
                } else {
                    val regularName = selection.regularEntry
                        ?: throw FontDownloadException("下载的字体包中未找到 MiSans 常规字重")
                    val tmpRegular = extractEntry(regularName, "regular.ttf.tmp")
                    reportProgress(font, 0.92f)
                    verifyAndPromote(
                        tmpFile = tmpRegular,
                        targetFile = dir.resolve("regular.ttf"),
                        dir = dir,
                        obsoleteNames = listOf("regular.otf"),
                    )
                    dir.resolve(VF_MARKER_FILE).delete()

                    selection.mediumEntry?.let { mediumName ->
                        runCatching {
                            val tmpMedium = extractEntry(mediumName, "medium.ttf.tmp")
                            verifyAndPromote(
                                tmpFile = tmpMedium,
                                targetFile = dir.resolve("medium.ttf"),
                                dir = dir,
                                obsoleteNames = listOf("medium.otf"),
                            )
                        }.onFailure {
                            dir.resolve("medium.ttf.tmp").delete()
                        }
                    }
                }
            }
        } finally {
            tmpZip.delete()
        }
    }

    private fun downloadWithFallback(
        font: AppFont,
        urls: List<String>,
        destination: File,
        progressStart: Float,
        progressEnd: Float,
    ) {
        var lastError: Exception? = null
        for (url in urls) {
            try {
                downloadToFile(font, url, destination, progressStart, progressEnd)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                destination.delete()
                lastError = e
            }
        }
        throw lastError ?: FontDownloadException("字体下载失败，请检查网络后重试")
    }

    private fun downloadToFile(
        font: AppFont,
        url: String,
        destination: File,
        progressStart: Float,
        progressEnd: Float,
    ) {
        val request = Request.Builder().url(url).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty body")
            val totalBytes = body.contentLength()
            var downloaded = 0L
            var lastReported = progressStart
            body.byteStream().use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val ratio = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            val mapped = progressStart + (progressEnd - progressStart) * ratio
                            if (mapped - lastReported >= 0.02f || ratio >= 1f) {
                                lastReported = mapped
                                reportProgress(font, mapped)
                            }
                        }
                    }
                    output.flush()
                }
            }
        }
    }

    private fun verifyAndPromote(
        tmpFile: File,
        targetFile: File,
        dir: File,
        obsoleteNames: List<String>,
    ) {
        if (!isValidFontFile(tmpFile)) {
            tmpFile.delete()
            throw FontDownloadException("字体文件校验失败，请重新下载")
        }
        val typeface = runCatching { Typeface.createFromFile(tmpFile) }.getOrNull()
        if (typeface == null) {
            tmpFile.delete()
            throw FontDownloadException("字体文件无法解析，请重新下载")
        }
        if (targetFile.exists() && !targetFile.delete()) {
            tmpFile.delete()
            throw FontDownloadException("无法更新本地字体缓存")
        }
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
        obsoleteNames.forEach { name -> dir.resolve(name).delete() }
    }

    private fun reportProgress(font: AppFont, progress: Float) {
        _states.update { current ->
            val existing = current[font]
            if (existing?.source == AppFontSource.CACHED_FILE || existing?.source == AppFontSource.SYSTEM_FILE) {
                current
            } else {
                current + (font to AppFontResolved(
                    font = font,
                    fontFamily = null,
                    typeface = null,
                    source = AppFontSource.DOWNLOADING,
                    progress = progress.coerceIn(0f, 1f),
                ))
            }
        }
    }

    private fun cleanupTempFiles(dir: File) {
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".tmp")) file.delete()
        }
    }

    private class FontDownloadException(message: String) : IOException(message)
}
