// SPDX-License-Identifier: AGPL-3.0-or-later
// Adapted from HyperChanger NavigationMaterialPage; Aura owns its local settings and preview.
package btm.m.auraplayer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.R
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.ui.navigation.MAX_NAVIGATION_MATERIAL_BLUR
import btm.m.auraplayer.ui.navigation.MAX_NAVIGATION_MATERIAL_OPACITY
import btm.m.auraplayer.ui.player.PlayerNavigationGeometry
import btm.m.auraplayer.ui.player.miniPlayerMaterial
import btm.m.auraplayer.ui.navigation.HyperLightImportResult
import btm.m.auraplayer.ui.navigation.HyperLightImportSummary
import btm.m.auraplayer.ui.navigation.HyperLightPresetImporter
import btm.m.auraplayer.ui.navigation.HyperOsMaterialPreset
import btm.m.auraplayer.ui.navigation.NavigationMaterialSettings
import btm.m.auraplayer.ui.navigation.NavigationStyle
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
internal fun NavigationMaterialPage(model: AuraViewModel, padding: PaddingValues) {
    val style = NavigationStyle.fromPreference(model.settings.value.navigation)
    if (style !in NavigationMaterialSettings.styles) return
    val store = model.app.navigationMaterial
    val materials by store.state.collectAsState()
    val material = materials[style] ?: NavigationMaterialSettings.defaults(style)
    val defaults = NavigationMaterialSettings.defaults(style)
    val activePreset = HyperOsMaterialPreset.fromPreference(model.settings.value.hyperOsPreset)
    val presetDefaults = if (style == NavigationStyle.HYPER_OS) NavigationMaterialSettings.presetRecipe(activePreset) else defaults
    val cover = rememberRandomLocalCover(model)
    val mochi = style.followsLiquidGlassVersion && usesMochiGlass(followAppGlassMaterial = false)
    val softGlass = style == NavigationStyle.HYPER_OS
    val adjustableLens = !mochi && style != NavigationStyle.HYPER_OS && !softGlass
    var confirmReset by remember(style) { mutableStateOf(false) }
    var advancedExpanded by rememberSaveable(style.preferenceValue) { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<HyperLightImportSummary?>(null) }
    val importContext = LocalContext.current
    val importPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val readResult = runCatching {
            importContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("无法读取所选文件")
        }
        val raw = readResult.getOrElse { err ->
            pendingImport = null
            importError = err.message ?: "读取文件失败"
            return@rememberLauncherForActivityResult
        }
        importText = raw
        when (val res = HyperLightPresetImporter.parse(raw, presetDefaults)) {
            is HyperLightImportResult.Success -> {
                pendingImport = res.summary
                importError = ""
            }
            is HyperLightImportResult.Failure -> {
                pendingImport = null
                importError = res.reason
            }
        }
    }
    DisposableEffect(store) { onDispose { store.save() } }

    WheelLazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "preview") {
            NavigationMaterialPreview(model, style, cover)
        }
        if (style == NavigationStyle.HYPER_OS) {
            item(key = "hyper_os_presets") {
                Group(tr("hyperos_material_presets", "HyperOS 材质预设")) {
                    HyperOsMaterialPreset.entries.forEach { preset ->
                        val selected = preset == activePreset
                        Preference(
                            title = if (selected) "${preset.displayName}（当前）" else preset.displayName,
                            summary = preset.summary,
                            onClick = {
                                val recipe = NavigationMaterialSettings.presetRecipe(preset)
                                model.updateSettings {
                                    it.copy(
                                        hyperOsPreset = preset.preferenceValue,
                                        navigation = NavigationStyle.HYPER_OS.preferenceValue,
                                    )
                                }
                                store.update(NavigationStyle.HYPER_OS) { recipe }
                                store.save()
                            },
                        )
                    }
                }
            }
        }
        item(key = "translucency") {
            SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                EditableSliderPreference(
                    title = tr("nav_material_translucency", "通透度"),
                    value = material.translucencyPosition(defaults).toFloat(),
                    valueText = null,
                    valueRange = 0f..100f,
                    steps = 99,
                    defaultValue = 50f,
                    editable = false,
                    onValueChange = { position ->
                        store.update(style) { it.withTranslucencyPosition(position.roundToInt(), defaults) }
                    },
                    onValueChangeFinished = store::save,
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(tr("nav_material_most_transparent", "最通透"), color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
                    Text(tr("nav_material_most_opaque", "最不透明"), color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
                }
                Preference(
                    title = tr("hyperlight_import_title", "导入 HyperLight 参数"),
                    summary = tr("hyperlight_import_summary", "粘贴 JSON 或选择导出的参数文件，自动映射为当前玻璃效果"),
                    onClick = {
                        importError = ""
                        pendingImport = null
                        showImportDialog = true
                    },
                )
                Preference(
                    title = tr("nav_material_advanced_default", "高级参数模式"),
                    onClick = { advancedExpanded = !advancedExpanded },
                )
            }
        }
        item(key = style.preferenceValue) {
            BlurAnimatedVisibility(advancedExpanded, label = "navigation-material-advanced-parameters") {
                Group(tr("nav_material_parameters", "参数调整")) {
                    MaterialPercent(tr("nav_material_blur", "模糊度"), material.blur, MAX_NAVIGATION_MATERIAL_BLUR, defaults.blur,
                        { store.update(style) { value -> value.copy(blur = it) } }, store::save)
                    MaterialPercent(tr("nav_material_opacity", "背景不透明度"), material.opacity, MAX_NAVIGATION_MATERIAL_OPACITY, defaults.opacity,
                        { store.update(style) { value -> value.copy(opacity = it) } }, store::save)
                    if (adjustableLens || softGlass) {
                        MaterialPercent(tr("nav_material_refraction", "折射强度"), material.refraction, 200, defaults.refraction,
                            { store.update(style) { value -> value.copy(refraction = it) } }, store::save)
                    }
                    if (adjustableLens) {
                        MaterialPercent(tr("nav_material_thickness", "折射厚度"), material.thickness, 200, defaults.thickness,
                            { store.update(style) { value -> value.copy(thickness = it) } }, store::save)
                    }
                    if (!mochi && (!softGlass || style == NavigationStyle.HYPER_OS)) {
                        MaterialPercent(tr("nav_material_highlight", "高光强度"), material.highlight, 200, defaults.highlight,
                            { store.update(style) { value -> value.copy(highlight = it) } }, store::save)
                    }
                    MaterialPercent(tr("nav_material_shadow", "阴影"), material.shadow, 200, defaults.shadow,
                        { store.update(style) { value -> value.copy(shadow = it) } }, store::save)
                    if (style == NavigationStyle.HYPER_OS_FLOATING || softGlass) {
                        MaterialPercent(tr("nav_material_selection", "选中胶囊不透明度"), material.selectionOpacity, 300, defaults.selectionOpacity,
                            { store.update(style) { value -> value.copy(selectionOpacity = it) } }, store::save)
                    } else if (adjustableLens) {
                        MaterialPercent(tr("nav_material_press", "按压折射增强"), material.pressBoost, 200, defaults.pressBoost,
                            { store.update(style) { value -> value.copy(pressBoost = it) } }, store::save)
                    }
                    if (adjustableLens) {
                        SwitchPreference(tr("nav_material_dispersion", "色散"), checked = material.dispersion ?: (style == NavigationStyle.LIQUID_GLASS),
                            onCheckedChange = { checked -> store.update(style) { it.copy(dispersion = checked) }; store.save() })
                    }
                    if (style == NavigationStyle.HYPER_OS) {
                        MaterialPercent(tr("nav_material_inner_glow", "内晕光"), material.innerGlow, 300, presetDefaults.innerGlow,
                            { store.update(style) { value -> value.copy(innerGlow = it) } }, store::save)
                        MaterialPercent(tr("nav_material_inner_glow_range", "内晕光范围"), material.innerGlowRange, 200, presetDefaults.innerGlowRange,
                            { store.update(style) { value -> value.copy(innerGlowRange = it) } }, store::save)
                        MaterialPercent(tr("nav_material_follow_light", "跟手光"), material.followLight, 200, presetDefaults.followLight,
                            { store.update(style) { value -> value.copy(followLight = it) } }, store::save)
                    }
                    Preference(tr("nav_material_reset", "恢复当前预设默认值")) { confirmReset = true }
                }
            }
        }
    }
    WindowDialog(confirmReset, title = tr("nav_material_reset", "恢复当前预设默认值"),
        summary = tr("nav_material_reset_confirm", "确定将参数恢复为「%s」预设的默认数值吗？").format(activePreset.displayName),
        titleTextAlign = TextAlign.Start, summaryTextAlign = TextAlign.Start,
        onDismissRequest = { confirmReset = false }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ confirmReset = false }, Modifier.weight(1f)) { Text(tr("cancel", "取消")) }
            GlassDialogButton({
                if (mochi) {
                    store.update(style) {
                        it.copy(blur = defaults.blur, opacity = defaults.opacity)
                    }
                    store.save()
                } else if (style == NavigationStyle.HYPER_OS) {
                    store.update(style) { presetDefaults }
                    store.save()
                } else store.reset(style)
                confirmReset = false
            }, Modifier.weight(1f)) { Text(tr("reset", "恢复默认")) }
        }
    }
    WindowDialog(
        show = showImportDialog,
        title = tr("hyperlight_import_title", "导入 HyperLight 参数"),
        summary = tr("hyperlight_import_dialog_summary", "不会接入系统模块，仅读取导出的 JSON 参数并应用到本应用内"),
        titleTextAlign = TextAlign.Start,
        summaryTextAlign = TextAlign.Start,
        onDismissRequest = { showImportDialog = false },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AuraTextField(
                value = importText,
                onValueChange = {
                    importText = it
                    val trimmed = it.removePrefix("\uFEFF").trim()
                    if (trimmed.startsWith("{")) {
                        when (val res = HyperLightPresetImporter.parse(it, presetDefaults)) {
                            is HyperLightImportResult.Success -> {
                                pendingImport = res.summary
                                importError = ""
                            }
                            is HyperLightImportResult.Failure -> {
                                pendingImport = null
                                importError = res.reason
                            }
                        }
                    } else {
                        importError = ""
                        pendingImport = null
                    }
                },
                label = tr("hyperlight_import_paste_label", "粘贴 HyperLight 导出的 JSON"),
                singleLine = false,
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 180.dp),
            )
            if (importError.isNotBlank()) {
                Text(importError, color = MiuixTheme.colorScheme.error, fontSize = 12.sp)
            }
            pendingImport?.let { summary ->
                val m = summary.material
                val title = summary.presetName.ifBlank { tr("hyperlight_import_unnamed", "未命名参数") }
                Text(
                    "已识别「$title」：匹配 ${summary.matchedKeyCount} 项，忽略 ${summary.ignoredKeyCount} 项\n" +
                        "模糊 ${m.blur}% · 不透明 ${m.opacity}% · 折射 ${m.refraction}% · 高光 ${m.highlight}%",
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 12.sp,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassDialogButton(
                    { importPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    Modifier.weight(1f),
                ) { Text(tr("choose_file", "选择文件")) }
                GlassDialogButton(
                    {
                        when (val res = HyperLightPresetImporter.parse(importText, presetDefaults)) {
                            is HyperLightImportResult.Success -> {
                                pendingImport = res.summary
                                importError = ""
                            }
                            is HyperLightImportResult.Failure -> {
                                pendingImport = null
                                importError = res.reason
                            }
                        }
                    },
                    Modifier.weight(1f),
                ) { Text(tr("parse_preview", "解析预览")) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassDialogButton({ showImportDialog = false }, Modifier.weight(1f)) {
                    Text(tr("cancel", "取消"))
                }
                GlassDialogButton(
                    {
                        val summary = pendingImport ?: when (val res = HyperLightPresetImporter.parse(importText, presetDefaults)) {
                            is HyperLightImportResult.Success -> res.summary
                            is HyperLightImportResult.Failure -> {
                                importError = res.reason
                                return@GlassDialogButton
                            }
                        }
                        store.update(style) { summary.material }
                        store.save()
                        val name = summary.presetName.ifBlank { tr("hyperlight_import_unnamed", "未命名参数") }
                        android.widget.Toast.makeText(
                            importContext,
                            "已应用「$name」（匹配 ${summary.matchedKeyCount} 项）",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                        showImportDialog = false
                    },
                    Modifier.weight(1f),
                    enabled = pendingImport != null || importText.isNotBlank(),
                ) { Text(tr("apply", "应用参数")) }
            }
        }
    }
}

@Composable
private fun MaterialPercent(title: String, value: Int, max: Int, default: Int, change: (Int) -> Unit, save: () -> Unit) {
    EditableSliderPreference(title = title, value = value.toFloat(), valueText = tr("nav_material_percent", "%d%%").format(value),
        valueRange = 0f..max.toFloat(), steps = max - 1, defaultValue = default.toFloat(),
        onValueChange = { change(it.roundToInt()) }, onValueChangeFinished = save)
}

private data class LocalCoverPreview(val song: Song, val image: ImageBitmap)

@Composable
private fun rememberRandomLocalCover(model: AuraViewModel): LocalCoverPreview? {
    val context = LocalContext.current
    // Randomize once per visit, never when a slider changes. Retry missing artwork
    // with other local albums, using Coil's existing bounded decoding/cache pipeline.
    val candidates = remember(model.songs) {
        model.songs.asSequence().filter { !it.cloud && it.artwork.isNotBlank() }
            .toList().shuffled().distinctBy { it.artwork }.take(32)
    }
    val cover by produceState<LocalCoverPreview?>(null, candidates, context) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            val loader = SingletonImageLoader.get(context)
            for (song in candidates) {
                currentCoroutineContext().ensureActive()
                val result = loader.execute(ImageRequest.Builder(context).data(song.artwork).size(960).allowHardware(false).build())
                if (result is SuccessResult) return@withContext LocalCoverPreview(song, result.image.toBitmap().asImageBitmap())
            }
            null
        }
    }
    return cover
}

@Composable
private fun NavigationMaterialPreview(model: AuraViewModel, style: NavigationStyle, cover: LocalCoverPreview?) {
    val backdrop = rememberLayerBackdrop()
    val navigationBackdrop = if (style == NavigationStyle.HYPER_OS) rememberMiuixBackdropFromKyant(backdrop) else null
    val selected = remember { mutableIntStateOf(0) }
    var searchPressed by remember { mutableStateOf(false) }
    val surface = MiuixTheme.colorScheme.surfaceContainer
    SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxWidth().height(310.dp).clip(RoundedCornerShape(22.5.dp))) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(surface)) {
                val image = cover
                if (image != null) Image(image.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Text(tr("nav_material_no_cover", "暂无可用的本地音乐封面"),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp), textAlign = TextAlign.Center,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
            if (searchPressed) Text(tr("nav_material_search_preview", "搜索按钮已响应"),
                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp).background(surface, RoundedCornerShape(12.dp)).padding(12.dp))
            if (cover != null) {
                val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                    PlayerNavigationGeometry.bottomSpacing + PlayerNavigationGeometry.barHeight + PlayerNavigationGeometry.miniGap
                MaterialMiniPlayerPreview(cover, backdrop, style.preferenceValue,
                    Modifier.align(Alignment.BottomCenter).offset(y = -model.settings.value.navigationOffsetDp.dp)
                        .padding(bottom = bottom).padding(horizontal = PlayerNavigationGeometry.outerInset),
                    navigationBackdrop = navigationBackdrop,
                )
            }
            AuraBottomBar(selected, model, backdrop, Modifier.align(Alignment.BottomCenter),
                searchMounted = false, searchProgress = { 0f }, secondaryProgress = { 0f },
                onSearch = { searchPressed = !searchPressed }, onPositioned = {}, navigationStyle = style.preferenceValue,
                miuixBackdrop = navigationBackdrop)
        }
    }
}

@Composable
private fun MaterialMiniPlayerPreview(
    cover: LocalCoverPreview,
    backdrop: com.kyant.backdrop.Backdrop,
    style: String,
    modifier: Modifier,
    navigationBackdrop: MiuixBackdrop?,
) {
    val color = if (MiuixTheme.colorScheme.surface.luminance() < .5f) Color.White else Color.Black
    val shape = RoundedCornerShape(PlayerNavigationGeometry.miniHeight / 2)
    BoxWithConstraints(modifier.fillMaxWidth().height(PlayerNavigationGeometry.miniHeight)) {
        val glassBackdrop = if (style == NavigationStyle.LIQUID_GLASS.preferenceValue &&
            usesMochiGlass(followAppGlassMaterial = false)
        ) {
            NavigationBlurredBackdrop(
                backdrop, rememberModuleNavigationMaterial(style).blur, maxWidth, maxHeight, Modifier.matchParentSize(),
            )
        } else backdrop
        Row(
            Modifier.fillMaxSize().miniPlayerMaterial(glassBackdrop, style, shape, navigationBackdrop = navigationBackdrop)
                .clip(shape).padding(start = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(cover.image, null, Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(cover.song.title, color = color, fontSize = 14.sp, lineHeight = 17.5.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(cover.song.artist, color = color.copy(alpha = .8f), fontSize = 11.2.sp, lineHeight = 14.7.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // Decorative controls: the preview never changes the real playback session.
            Spacer(Modifier.width(10.dp))
            for (icon in listOf(R.drawable.ic_player_play, R.drawable.ic_player_next)) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Image(painterResource(icon), null, Modifier.size(38.dp * .8f * .92f * .85f), colorFilter = ColorFilter.tint(color))
                }
                if (icon == R.drawable.ic_player_play) Spacer(Modifier.width(10.dp))
            }
        }
    }
}
