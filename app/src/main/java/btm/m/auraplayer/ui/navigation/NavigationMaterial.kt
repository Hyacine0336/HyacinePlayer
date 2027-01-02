package btm.m.auraplayer.ui.navigation

import kotlin.math.roundToInt

internal const val MAX_NAVIGATION_MATERIAL_BLUR = 300
internal const val MAX_NAVIGATION_MATERIAL_OPACITY = 250

/** HyperOS 主题下的三套内置材质预设（遵循 MiuiX 规范，同时支持自定义调参）。 */
enum class HyperOsMaterialPreset(
    val preferenceValue: String,
    val displayName: String,
    val summary: String,
) {
    DEFAULT("default", "默认", "标准 HyperOS / MiuiX 柔光磨砂，通透克制"),
    ALIVE("alive", "Alive", "对齐原版 AliveSMusic 通透玻璃：多层柔雾磨砂、贴边内晕光、跟手光与橡皮筋触感"),
    HARMONY_OS("harmony_os", "Harmony OS Style", "对齐华为 HarmonyOS 沉浸光感规范：高半径雾化模糊、2.5D 定向边缘高光与指尖点光扩散");

    companion object {
        @JvmStatic
        fun fromPreference(value: String?): HyperOsMaterialPreset =
            entries.firstOrNull { it.preferenceValue == value } ?: DEFAULT
    }
}

/** Shared recipe multipliers; 100 preserves the renderer's original per-style defaults. */
data class NavigationMaterial(
    val blur: Int = 100,
    val opacity: Int = 100,
    val refraction: Int = 100,
    val thickness: Int = 100,
    val highlight: Int = 100,
    val dispersion: Boolean? = null,
    val selectionOpacity: Int = 100,
    val pressBoost: Int = 100,
    /** 内缘白光强度；0 关闭，100 为默认，300 可到纯白。独立于高光。 */
    val innerGlow: Int = 100,
    /** 内晕光向内的扩散范围；100 为默认，200 为两倍。 */
    val innerGlowRange: Int = 100,
    /** 选中滑块跟手光强度；0 关闭。 */
    val followLight: Int = 100,
    /** 材质阴影强度；0 关闭，100 为默认。 */
    val shadow: Int = 100,
) {
    fun normalized() = copy(blur = blur.coerceIn(0, MAX_NAVIGATION_MATERIAL_BLUR), opacity = opacity.coerceIn(0, MAX_NAVIGATION_MATERIAL_OPACITY),
        refraction = refraction.coerceIn(0, 200), thickness = thickness.coerceIn(0, 200),
        highlight = highlight.coerceIn(0, 200), selectionOpacity = selectionOpacity.coerceIn(0, 300), pressBoost = pressBoost.coerceIn(0, 200),
        innerGlow = innerGlow.coerceIn(0, 300), innerGlowRange = innerGlowRange.coerceIn(0, 200),
        followLight = followLight.coerceIn(0, 200),
        shadow = shadow.coerceIn(0, 200))
    /** 内晕光独立强度：100 为默认，300 可达到纯白边缘。 */
    fun innerGlowScale(): Float = innerGlow / 100f
    fun innerGlowRangeScale(): Float = innerGlowRange / 100f
    fun shadowScale(): Float = (shadow / 100f).coerceIn(0f, 2f)
    fun alpha(original: Float): Float = (original * opacity / 100f).coerceIn(0f, 1f)
    fun light(original: Float): Float = (original * highlight / 100f).coerceIn(0f, 1f)

    internal fun withTranslucencyPosition(position: Int, defaults: NavigationMaterial): NavigationMaterial = copy(
        blur = interpolateMaterialDensity(position, defaults.blur, MAX_NAVIGATION_MATERIAL_BLUR),
        opacity = interpolateMaterialDensity(position, defaults.opacity, MAX_NAVIGATION_MATERIAL_OPACITY),
    )

    internal fun translucencyPosition(defaults: NavigationMaterial): Int {
        val density = backgroundDensity()
        val defaultDensity = defaults.backgroundDensity()
        val position = if (density <= defaultDensity) {
            50f * density / defaultDensity
        } else {
            50f + 50f * (density - defaultDensity) / (1f - defaultDensity)
        }
        return position.roundToInt().coerceIn(0, 100)
    }

    // Weight the two controls equally after normalizing their different ranges.
    private fun backgroundDensity(): Float =
        (blur.toFloat() / MAX_NAVIGATION_MATERIAL_BLUR + opacity.toFloat() / MAX_NAVIGATION_MATERIAL_OPACITY) / 2f
}

// The center reproduces the active style's default material values.
private fun interpolateMaterialDensity(position: Int, default: Int, max: Int): Int {
    val progress = position.coerceIn(0, 100) / 50f
    return if (progress <= 1f) (default * progress).roundToInt()
    else (default + (max - default) * (progress - 1f)).roundToInt()
}

object NavigationMaterialSettings {
    const val PREFIX = "navigation_material_"
    const val KEY_FOLLOW = "navigation_material_use_global"
    const val KEY_MODULE = "${PREFIX}module_enabled"
    const val PREVIEW_FILE = "navigation_material/preview.jpg"
    /** 只保留两套材质：HyperOS 底部（兼柔光玻璃）与液态玻璃。 */
    val styles = listOf(
        NavigationStyle.HYPER_OS,
        NavigationStyle.LIQUID_GLASS,
    )
    private val fields = listOf(
        "blur", "opacity", "refraction", "thickness", "highlight", "dispersion",
        "selection_opacity", "press_boost", "inner_glow", "inner_glow_range", "follow_light", "shadow",
    )
    fun presetRecipe(preset: HyperOsMaterialPreset): NavigationMaterial = when (preset) {
        HyperOsMaterialPreset.DEFAULT -> NavigationMaterial(
            blur = 100, opacity = 100, refraction = 100, thickness = 100,
            highlight = 100, dispersion = false, selectionOpacity = 169,
            pressBoost = 100, innerGlow = 100, innerGlowRange = 100,
            followLight = 100, shadow = 100,
        )
        HyperOsMaterialPreset.ALIVE -> NavigationMaterial(
            blur = 100, opacity = 84, refraction = 115, thickness = 100,
            highlight = 115, dispersion = false, selectionOpacity = 128,
            pressBoost = 115, innerGlow = 125, innerGlowRange = 85,
            followLight = 135, shadow = 100,
        )
        HyperOsMaterialPreset.HARMONY_OS -> NavigationMaterial(
            blur = 175, opacity = 78, refraction = 65, thickness = 115,
            highlight = 135, dispersion = false, selectionOpacity = 135,
            pressBoost = 120, innerGlow = 55, innerGlowRange = 75,
            followLight = 145, shadow = 72,
        )
    }

    fun defaults(style: NavigationStyle): NavigationMaterial = when (style) {
        NavigationStyle.HYPER_OS_FLOATING -> NavigationMaterial(
            blur = 244, opacity = 42, refraction = 0, thickness = 0,
            highlight = 160, selectionOpacity = 169, dispersion = false,
        )
        NavigationStyle.HARMONY_OS_FLOATING -> NavigationMaterial(
            blur = 160, opacity = 110, refraction = 61, thickness = 140,
            highlight = 155, dispersion = true,
        )
        // HyperOS 底部接管柔光玻璃：沿用原柔光玻璃的选中块浓度。
        NavigationStyle.HYPER_OS -> NavigationMaterial(selectionOpacity = 169)
        // ColorOS 胶囊：比 HyperOS 悬浮更实一点、高光更弱，选中块更明显
        // 流畅材质：固定纯色半透明配方，关闭模糊、折射、高光、内晕光、跟手光与阴影。
        NavigationStyle.SMOOTH -> NavigationMaterial(
            blur = 0, opacity = 100, refraction = 0, thickness = 0, highlight = 0,
            selectionOpacity = 100, pressBoost = 0, innerGlow = 0, innerGlowRange = 0,
            followLight = 0, shadow = 0,
        )
        NavigationStyle.COUI -> NavigationMaterial(
            blur = 200, opacity = 70, refraction = 40, thickness = 90,
            highlight = 120, selectionOpacity = 190, dispersion = false,
        )
        else -> NavigationMaterial()
    }
}
