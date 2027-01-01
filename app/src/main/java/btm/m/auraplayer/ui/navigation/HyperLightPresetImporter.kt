package btm.m.auraplayer.ui.navigation

import org.json.JSONObject
import kotlin.math.roundToInt

data class HyperLightImportSummary(
    val material: NavigationMaterial,
    val presetName: String,
    val matchedKeyCount: Int,
    val ignoredKeyCount: Int,
)

sealed class HyperLightImportResult {
    data class Success(val summary: HyperLightImportSummary) : HyperLightImportResult()
    data class Failure(val reason: String) : HyperLightImportResult()
}

/**
 * 纯应用内 HyperLight 导出参数 JSON 解析器。
 * 仅依据公开 SOFT_GLASS_API.md 参数白名单做类型校验、范围钳制与自有材质映射，
 * 不接入任何系统模块、Provider 或 LSPosed。
 */
object HyperLightPresetImporter {
    const val MAX_JSON_BYTES = 64 * 1024

    val ALLOWED_KEYS: Set<String> = setOf(
        "soft_glass_enabled", "enable_soft_glass_material",
        "liquid_glass_enabled", "enable_real_liquid_glass",
        "force_under_theme", "force_soft_glass_under_theme",
        "soft_glass_global_blur_radius", "soft_glass_global_bg_blur_radius",
        "soft_glass_global_luminance_value_0", "soft_glass_global_luminance_value_1",
        "soft_glass_global_luminance_value_2", "soft_glass_global_luminance_value_3",
        "soft_glass_global_luminance", "soft_glass_global_saturation",
        "soft_glass_global_brightness", "soft_glass_global_darker",
        "soft_glass_global_darker_range_0", "soft_glass_global_darker_range_1",
        "soft_glass_global_inner_bottom",
        "soft_glass_global_inner_color_r", "soft_glass_global_inner_color_g", "soft_glass_global_inner_color_b",
        "soft_glass_global_alpha", "soft_glass_global_inner_color_white", "soft_glass_global_inner_color_mix",
        "soft_glass_global_color_pow", "soft_glass_global_overall_alpha",
        "soft_glass_global_shape_edge_px", "soft_glass_global_shape_edge_pow",
        "soft_glass_global_edge_thickness", "soft_glass_global_shape_reflect_offset",
        "soft_glass_global_reflection_lighten", "soft_glass_global_reflection",
        "soft_glass_global_dir_x", "soft_glass_global_dir_y", "soft_glass_global_dir_z",
        "soft_glass_global_directional_light", "soft_glass_global_dir_opposite",
        "soft_glass_global_dir_angle_range", "soft_glass_global_dir_edge_pow",
        "soft_glass_global_refraction", "soft_glass_global_bg_saturation",
        "soft_glass_global_bg_brightness", "soft_glass_global_burn", "soft_glass_global_unshade",
        "soft_glass_global_tint_enabled", "soft_glass_global_tint_color", "soft_glass_global_tint_strength",
        "soft_glass_global_lockscreen_brightness", "soft_glass_global_notification_brightness",
        "soft_glass_global_control_center_brightness", "soft_glass_global_aod_brightness",
        "soft_glass_global_heads_up_brightness",
    )

    private val WRAPPER_KEYS = listOf(
        "raw_params", "params", "preset", "data", "settings",
        "config", "preferences", "prefs", "shared_prefs", "values",
        "soft_glass", "glass", "hyperlight",
    )

    private val METADATA_KEYS = setOf(
        "preset_name", "name", "title", "version", "schema", "author", "description", "timestamp",
        "appname", "module", "items",
    )

    private fun camelToSnake(key: String): String {
        val sb = StringBuilder(key.length + 8)
        for (i in key.indices) {
            val c = key[i]
            if (c.isUpperCase()) {
                if (i > 0 && key[i - 1] != '_' && !key[i - 1].isUpperCase()) sb.append('_')
                sb.append(c.lowercaseChar())
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun canonicalizeKey(rawKey: String): String? {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed in ALLOWED_KEYS) return trimmed
        val snake = camelToSnake(trimmed).lowercase()
        return when {
            snake == "global_blur_radius" -> "soft_glass_global_bg_blur_radius"
            snake in ALLOWED_KEYS -> snake
            "soft_glass_global_$snake" in ALLOWED_KEYS -> "soft_glass_global_$snake"
            "soft_glass_$snake" in ALLOWED_KEYS -> "soft_glass_$snake"
            else -> null
        }
    }

    private fun collectParams(
        obj: JSONObject,
        recognized: LinkedHashMap<String, Any>,
        depth: Int,
        ignoredCounter: IntArray,
    ) {
        if (depth > 4) return
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.opt(key) ?: continue
            if (value == JSONObject.NULL) continue
            val canonical = canonicalizeKey(key)
            if (canonical != null) {
                recognized[canonical] = value
                continue
            }
            if (key.lowercase() in WRAPPER_KEYS && value is JSONObject) {
                collectParams(value, recognized, depth + 1, ignoredCounter)
                continue
            }
            if (value is org.json.JSONArray) {
                if (key.equals("presets", ignoreCase = true)) {
                    for (i in 0 until value.length()) {
                        val item = value.optJSONObject(i)
                        if (item != null) {
                            collectParams(item, recognized, depth + 1, ignoredCounter)
                            break
                        }
                    }
                    continue
                }
                for (i in 0 until value.length()) {
                    val item = value.optJSONObject(i) ?: continue
                    val itemKey = item.optString("key").trim()
                    if (itemKey.isNotEmpty()) {
                        val canonicalItemKey = canonicalizeKey(itemKey)
                        val itemValue = when {
                            item.has("value") && !item.isNull("value") -> item.opt("value")
                            item.has("val") && !item.isNull("val") -> item.opt("val")
                            else -> null
                        }
                        if (canonicalItemKey != null) {
                            if (itemValue != null && itemValue != JSONObject.NULL) {
                                recognized[canonicalItemKey] = itemValue
                            }
                        } else {
                            ignoredCounter[0]++
                        }
                    }
                }
                continue
            }
            if (key.lowercase() !in METADATA_KEYS) {
                ignoredCounter[0]++
            }
        }
    }

    fun parse(
        rawJson: String,
        base: NavigationMaterial = NavigationMaterialSettings.presetRecipe(HyperOsMaterialPreset.DEFAULT),
    ): HyperLightImportResult {
        val trimmed = rawJson.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return HyperLightImportResult.Failure("内容为空，请粘贴或选择有效的 JSON 参数文件")
        if (trimmed.toByteArray(Charsets.UTF_8).size > MAX_JSON_BYTES) {
            return HyperLightImportResult.Failure("文件过大（超过 64KB），请确认选对的是参数导出文件")
        }
        val root = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: return HyperLightImportResult.Failure("不是合法的 JSON 格式，请检查括号或引号是否完整")

        val presetName = listOf("preset_name", "name", "title")
            .firstNotNullOfOrNull { key -> root.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" } }
            ?: run {
                val appName = root.optString("appName").trim().takeIf { it.isNotEmpty() && it != "null" }
                val module = root.optString("module").trim().takeIf { it.isNotEmpty() && it != "null" }
                listOfNotNull(appName, module).joinToString(" · ")
            }

        val recognized = LinkedHashMap<String, Any>()
        val ignoredCounter = intArrayOf(0)
        collectParams(root, recognized, 0, ignoredCounter)
        val ignored = ignoredCounter[0]
        if (recognized.isEmpty()) {
            return HyperLightImportResult.Failure("未识别到有效的 HyperLight 玻璃参数")
        }

        fun unwrap(raw: Any?): Any? {
            if (raw is JSONObject) {
                if (raw.has("value") && !raw.isNull("value")) return raw.opt("value")
                if (raw.has("val") && !raw.isNull("val")) return raw.opt("val")
            }
            return raw
        }

        fun doubleOf(key: String): Double? {
            val v = unwrap(recognized[key]) ?: return null
            val d = when (v) {
                is Number -> v.toDouble()
                is String -> v.trim().toDoubleOrNull()
                else -> null
            } ?: return null
            return if (d.isFinite()) d else null
        }

        fun boolOf(key: String): Boolean? = when (val v = unwrap(recognized[key])) {
            is Boolean -> v
            is String -> when (v.trim().lowercase()) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
            is Number -> v.toInt() != 0
            else -> null
        }

        fun sliderFactor(key: String): Float? {
            val s = doubleOf(key)?.toFloat()?.coerceIn(-50f, 50f) ?: return null
            return (1f + s / 10f).coerceIn(0f, 6f)
        }

        var blur = base.blur.toFloat()
        doubleOf("soft_glass_global_blur_radius")?.let { r ->
            blur = (r.coerceIn(0.0, 200.0) / 100.0 * 115.0).toFloat()
        }
        doubleOf("soft_glass_global_bg_blur_radius")?.let { bg ->
            val bgMapped = (bg.coerceIn(0.0, 200.0) / 100.0 * 100.0).toFloat()
            blur = if (recognized.containsKey("soft_glass_global_blur_radius")) {
                blur * 0.7f + bgMapped * 0.3f
            } else {
                bgMapped
            }
        }

        var opacity = base.opacity.toFloat()
        val alphaFactor = sliderFactor("soft_glass_global_alpha")
        val overallFactor = sliderFactor("soft_glass_global_overall_alpha")
        val mixFactor = sliderFactor("soft_glass_global_inner_color_mix")
        if (alphaFactor != null || overallFactor != null || mixFactor != null) {
            var factor = 1f
            alphaFactor?.let { factor *= (0.4f + it * 0.6f).coerceIn(0.15f, 2.2f) }
            overallFactor?.let { factor *= it.coerceIn(0.15f, 2.0f) }
            mixFactor?.let { factor *= (0.7f + it * 0.3f).coerceIn(0.5f, 1.8f) }
            opacity = (base.opacity * factor)
        }

        var refraction = base.refraction.toFloat()
        sliderFactor("soft_glass_global_refraction")?.let { f ->
            refraction = (60f * f).coerceIn(0f, 200f)
        }

        var thickness = base.thickness.toFloat()
        val edgeThick = sliderFactor("soft_glass_global_edge_thickness")
        val edgePx = sliderFactor("soft_glass_global_shape_edge_px")
        if (edgeThick != null || edgePx != null) {
            val f = listOfNotNull(edgeThick, edgePx).average().toFloat()
            thickness = (90f * f).coerceIn(0f, 200f)
        }

        var highlight = base.highlight.toFloat()
        val dirLight = sliderFactor("soft_glass_global_directional_light")
        val reflect = sliderFactor("soft_glass_global_reflection")
        val dirOpp = sliderFactor("soft_glass_global_dir_opposite")
        if (dirLight != null || reflect != null || dirOpp != null) {
            val f = listOfNotNull(dirLight, reflect, dirOpp).average().toFloat()
            highlight = (100f * f).coerceIn(0f, 200f)
        }

        var innerGlow = base.innerGlow.toFloat()
        var innerGlowRange = base.innerGlowRange.toFloat()
        val innerBottom = sliderFactor("soft_glass_global_inner_bottom")
        val lum = sliderFactor("soft_glass_global_luminance")
        val innerWhite = sliderFactor("soft_glass_global_inner_color_white")
        if (innerBottom != null || lum != null || innerWhite != null) {
            val f = listOfNotNull(innerBottom, lum, innerWhite).average().toFloat()
            innerGlow = (100f * f).coerceIn(0f, 300f)
            innerGlowRange = (95f * (0.6f + f * 0.4f)).coerceIn(0f, 200f)
        }

        var shadow = base.shadow.toFloat()
        sliderFactor("soft_glass_global_darker")?.let { f ->
            shadow = (95f * f).coerceIn(0f, 200f)
        }

        // unshade: 0 保留完整光影，1 趋向纯色无光影
        val unshade = doubleOf("soft_glass_global_unshade")?.toFloat()?.coerceIn(0f, 1f) ?: 0f
        if (unshade > 0f) {
            val keep = 1f - unshade
            refraction *= keep
            highlight *= keep
            innerGlow *= keep
            shadow *= keep
        }

        val dispersion = boolOf("liquid_glass_enabled")
            ?: boolOf("enable_real_liquid_glass")
            ?: base.dispersion

        val mapped = base.copy(
            blur = blur.roundToInt(),
            opacity = opacity.roundToInt(),
            refraction = refraction.roundToInt(),
            thickness = thickness.roundToInt(),
            highlight = highlight.roundToInt(),
            innerGlow = innerGlow.roundToInt(),
            innerGlowRange = innerGlowRange.roundToInt(),
            shadow = shadow.roundToInt(),
            dispersion = dispersion,
        ).normalized()

        return HyperLightImportResult.Success(
            HyperLightImportSummary(
                material = mapped,
                presetName = presetName,
                matchedKeyCount = recognized.size,
                ignoredKeyCount = ignored,
            ),
        )
    }
}
