package btm.m.auraplayer.data

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Collections
import java.util.LinkedHashMap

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
    BUNDLED_ASSET,
}

data class AppFontResolved(
    val font: AppFont,
    val fontFamily: FontFamily?,
    val typeface: Typeface?,
    val source: AppFontSource,
    val progress: Float = 1f,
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

private val miSansWeightAnchors = arrayOf(
    100 to 150,
    200 to 200,
    300 to 250,
    400 to 330,
    500 to 380,
    600 to 450,
    700 to 520,
    800 to 630,
    900 to 700,
)

/**
 * MiSansVF.ttf exposes a non-CSS `wght` axis in 150..700 (Regular=330, Bold=630, Heavy=700).
 * Map standard CSS weights 100..900 onto MiSans's actual axis with piecewise-linear interpolation.
 */
internal fun mapMiSansWeight(cssWeight: Int): Int {
    val w = cssWeight.coerceIn(100, 900)
    for (i in 0 until miSansWeightAnchors.lastIndex) {
        val (c0, m0) = miSansWeightAnchors[i]
        val (c1, m1) = miSansWeightAnchors[i + 1]
        if (w <= c1) {
            val t = (w - c0).toFloat() / (c1 - c0).toFloat()
            return (m0 + (m1 - m0) * t).toInt()
        }
    }
    return 700
}

internal const val MIN_FONT_FILE_BYTES = 32 * 1024L

internal fun harmonyWeightAssetPath(targetWeight: Int): String = when {
    targetWeight <= 175 -> "fonts/HarmonyOS_Sans_SC_Thin.ttf"
    targetWeight <= 350 -> "fonts/HarmonyOS_Sans_SC_Light.ttf"
    targetWeight <= 425 -> "fonts/HarmonyOS_Sans_SC_Regular.ttf"
    targetWeight <= 575 -> "fonts/HarmonyOS_Sans_SC_Medium.ttf"
    targetWeight <= 775 -> "fonts/HarmonyOS_Sans_SC_Bold.ttf"
    else -> "fonts/HarmonyOS_Sans_SC_Black.ttf"
}

internal fun bundledFontAssetPath(font: AppFont, weight: Int = 400): String? = when (font) {
    AppFont.SYSTEM -> null
    AppFont.MISANS -> "fonts/MiSansVF.ttf"
    AppFont.NOTO_SANS_CN -> "fonts/NotoSansSC-VF.ttf"
    AppFont.HARMONY_SANS -> harmonyWeightAssetPath(weight)
}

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

object AppFontManager {
    private val systemDefaultResolved = AppFontResolved(
        font = AppFont.SYSTEM,
        fontFamily = null,
        typeface = null,
        source = AppFontSource.SYSTEM_DEFAULT,
        progress = 1f,
    )

    private val _states = MutableStateFlow(
        mapOf(
            AppFont.SYSTEM to systemDefaultResolved,
            AppFont.MISANS to AppFontResolved(AppFont.MISANS, null, null, AppFontSource.BUNDLED_ASSET, isVariable = true),
            AppFont.HARMONY_SANS to AppFontResolved(AppFont.HARMONY_SANS, null, null, AppFontSource.BUNDLED_ASSET, isVariable = false),
            AppFont.NOTO_SANS_CN to AppFontResolved(AppFont.NOTO_SANS_CN, null, null, AppFontSource.BUNDLED_ASSET, isVariable = true),
        ),
    )
    val states: StateFlow<Map<AppFont, AppFontResolved>> = _states.asStateFlow()

    private val fontFamilyCache: MutableMap<Pair<AppFont, Int>, FontFamily> = Collections.synchronizedMap(
        object : LinkedHashMap<Pair<AppFont, Int>, FontFamily>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<AppFont, Int>, FontFamily>?): Boolean =
                size > 6
        },
    )
    private val typefaceCache: MutableMap<Triple<AppFont, Int, Boolean>, Typeface> = Collections.synchronizedMap(
        object : LinkedHashMap<Triple<AppFont, Int, Boolean>, Typeface>(28, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Triple<AppFont, Int, Boolean>, Typeface>?): Boolean =
                size > 24
        },
    )
    private val allWeights = listOf(100, 200, 300, 400, 500, 600, 700, 800, 900)

    fun fontFamilyForWeightOffset(context: Context, font: AppFont, weightOffset: Int): FontFamily? {
        if (font == AppFont.SYSTEM) return null
        val key = font to weightOffset
        fontFamilyCache[key]?.let { return it }
        val built = runCatching {
            val assets = context.assets
            when (font) {
                AppFont.SYSTEM -> return null
                AppFont.MISANS, AppFont.NOTO_SANS_CN -> {
                    val path = bundledFontAssetPath(font) ?: return null
                    FontFamily(
                        allWeights.map { w ->
                            val shifted = adjustedFontWeight(w, weightOffset)
                            val axisWeight = if (font == AppFont.MISANS) mapMiSansWeight(shifted) else shifted
                            Font(
                                path = path,
                                assetManager = assets,
                                weight = FontWeight(w),
                                style = FontStyle.Normal,
                                variationSettings = FontVariation.Settings(
                                    FontVariation.weight(axisWeight),
                                ),
                            )
                        },
                    )
                }
                AppFont.HARMONY_SANS -> {
                    FontFamily(
                        allWeights.map { w ->
                            Font(
                                path = harmonyWeightAssetPath(adjustedFontWeight(w, weightOffset)),
                                assetManager = assets,
                                weight = FontWeight(w),
                                style = FontStyle.Normal,
                            )
                        },
                    )
                }
            }
        }.getOrNull() ?: return null
        fontFamilyCache[key] = built
        return built
    }

    fun typefaceForWeight(
        context: Context,
        font: AppFont,
        targetWeight: Int,
        italic: Boolean = false,
    ): Typeface {
        val clamped = targetWeight.coerceIn(100, 900)
        val key = Triple(font, clamped, italic)
        typefaceCache[key]?.let { return it }
        val built = runCatching {
            when (font) {
                AppFont.SYSTEM -> Typeface.create(Typeface.DEFAULT, clamped, italic)
                AppFont.MISANS, AppFont.NOTO_SANS_CN -> {
                    val path = bundledFontAssetPath(font) ?: return@runCatching Typeface.create(Typeface.DEFAULT, clamped, italic)
                    val axisWeight = if (font == AppFont.MISANS) mapMiSansWeight(clamped) else clamped
                    val upright = runCatching {
                        Typeface.Builder(context.assets, path)
                            .setFontVariationSettings("'wght' $axisWeight")
                            .setWeight(clamped)
                            .setItalic(false)
                            .build()
                    }.getOrNull() ?: Typeface.create(
                        Typeface.createFromAsset(context.assets, path),
                        clamped,
                        false,
                    )
                    if (italic) Typeface.create(upright, clamped, true) else upright
                }
                AppFont.HARMONY_SANS -> {
                    val base = Typeface.createFromAsset(context.assets, harmonyWeightAssetPath(clamped))
                    if (italic) Typeface.create(base, clamped, true) else base
                }
            }
        }.getOrElse {
            Typeface.create(Typeface.DEFAULT, clamped, italic)
        }
        typefaceCache[key] = built
        return built
    }

    fun resolveImmediate(context: Context, font: AppFont): AppFontResolved {
        if (font == AppFont.SYSTEM) return systemDefaultResolved
        return AppFontResolved(
            font = font,
            fontFamily = fontFamilyForWeightOffset(context, font, 0),
            typeface = typefaceForWeight(context, font, 400, false),
            source = AppFontSource.BUNDLED_ASSET,
            progress = 1f,
            isVariable = font == AppFont.MISANS || font == AppFont.NOTO_SANS_CN,
        )
    }

    suspend fun ensureAvailable(context: Context, font: AppFont): AppFontResolved =
        resolveImmediate(context, font)
}
