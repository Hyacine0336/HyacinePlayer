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
import java.util.concurrent.ConcurrentHashMap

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

    private val fontFamilyCache = ConcurrentHashMap<Pair<AppFont, Int>, FontFamily>()
    private val typefaceCache = ConcurrentHashMap<Triple<AppFont, Int, Boolean>, Typeface>()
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
                            Font(
                                path = path,
                                assetManager = assets,
                                weight = FontWeight(w),
                                style = FontStyle.Normal,
                                variationSettings = FontVariation.Settings(
                                    FontVariation.weight(adjustedFontWeight(w, weightOffset)),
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
                    runCatching {
                        Typeface.Builder(context.assets, path)
                            .setFontVariationSettings("'wght' $clamped")
                            .setWeight(clamped)
                            .setItalic(italic)
                            .build()
                    }.getOrNull() ?: Typeface.create(
                        Typeface.createFromAsset(context.assets, path),
                        clamped,
                        italic,
                    )
                }
                AppFont.HARMONY_SANS -> {
                    val base = Typeface.createFromAsset(context.assets, harmonyWeightAssetPath(clamped))
                    if (italic) Typeface.create(base, Typeface.ITALIC) else base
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
