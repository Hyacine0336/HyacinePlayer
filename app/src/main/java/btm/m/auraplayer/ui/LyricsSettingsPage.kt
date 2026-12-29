package btm.m.auraplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.playback.LyricCopyMode
import btm.m.auraplayer.playback.LyriconProviderConnection

@Composable
fun LyricsSettingsPage(
    padding: PaddingValues,
    open: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as AuraApplication
    val store = app.nowPlaying
    val libraryEntries by app.lyricLibrary.entriesState.collectAsState()
    val state by store.state.collectAsState()
    val superLyricStatus by app.superLyricController.status.collectAsState()
    val lyriconConnection by app.lyriconProviderController.connection.collectAsState()

    LifecycleResumeEffect(Unit) {
        app.superLyricController.refreshAvailability()
        onPauseOrDispose {}
    }

    val listState = rememberLazyListState()
    HandleSettingsHighlightScroll(listState) { targetId ->
        when (targetId) {
            "prefer_lyric_library", "lyric_library", "prefer_embedded_lyrics" -> 0
            "lyric_copy_mode" -> 1
            "super_lyric", "lyricon_lyrics" -> 2
            else -> null
        }
    }

    WheelLazyColumn(
        pageContentModifier(),
        state = listState,
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "lyrics_source_library") {
            Group(tr("lyrics_group_source_library", "来源与歌词库")) {
                SettingsHighlightItem("prefer_lyric_library") {
                    SwitchPreference(
                        title = tr("prefer_lyric_library", "优先使用歌词库内歌词"),
                        summary = tr(
                            "prefer_lyric_library_summary",
                            "开启后，歌词库匹配到歌曲时优先使用歌词库内的歌词，覆盖内置与网络歌词",
                        ),
                        checked = state.preferLyricLibrary,
                    ) { enabled ->
                        store.update { it.copy(preferLyricLibrary = enabled) }
                        app.lyricsRepository.clear()
                    }
                }
                SettingsHighlightItem("lyric_library") {
                    Preference(
                        title = tr("lyric_library", "歌词库"),
                        summary = if (libraryEntries.isNotEmpty()) {
                            tr("lyric_library_count_summary", "已管理 %d 首本地歌词").format(libraryEntries.size)
                        } else {
                            tr("lyric_library_empty_summary", "导入与管理本地 LRC / TTML 歌词文件，支持批量导出")
                        },
                    ) { open("lyric_library") }
                }
                SettingsHighlightItem("prefer_embedded_lyrics") {
                    SwitchPreference(
                        title = tr("player_prefer_embedded_lyrics", "优先显示音频内置歌词"),
                        summary = tr(
                            "player_prefer_embedded_lyrics_summary",
                            "本地歌曲包含内置歌词时优先显示，关闭后将优先匹配网络歌词",
                        ),
                        checked = state.preferEmbeddedLyrics,
                    ) { enabled ->
                        store.update { it.copy(preferEmbeddedLyrics = enabled) }
                        app.lyricsRepository.clear()
                    }
                }
            }
        }
        item(key = "lyrics_translation_interaction") {
            Group(tr("lyrics_group_translation_interaction", "翻译与交互")) {
                SettingsHighlightItem("lyric_copy_mode") {
                    GlassDropdownPreference(
                        title = tr("player_lyric_copy_mode", "歌词复制方式"),
                        items = lyricCopyModeLabels(),
                        selectedIndex = state.lyricCopyMode.ordinal,
                        backdrop = LocalToolbarBackdrop.current,
                    ) { index ->
                        store.update { it.copy(lyricCopyMode = LyricCopyMode.entries[index]) }
                    }
                }
            }
        }
        item(key = "lyrics_external_display") {
            Group(tr("lyrics_group_external_lyrics", "桌面与系统歌词")) {
                SettingsHighlightItem("super_lyric") {
                    SwitchPreference(
                        title = tr("super_lyric_title", "SuperLyric 系统歌词"),
                        summary = when {
                            !state.superLyricEnabled -> tr(
                                "super_lyric_disabled_summary",
                                "开启后会把当前歌词推送给 SuperLyric 模块，方便在状态栏等位置显示；关闭后停止推送",
                            )
                            superLyricStatus.state == btm.m.auraplayer.playback.SuperLyricPublishState.PUBLISHED -> {
                                val ver = if (superLyricStatus.serverApiVersion > 0) "v${superLyricStatus.serverApiVersion}" else "兼容模式"
                                tr("super_lyric_published_summary", "已推送至 SuperLyric（%s）· %s")
                                    .format(ver, superLyricStatus.lastTrackTitle)
                            }
                            superLyricStatus.available -> {
                                val ver = if (superLyricStatus.serverApiVersion > 0) "v${superLyricStatus.serverApiVersion}" else "兼容模式"
                                tr("super_lyric_ready_summary", "已检测到 SuperLyric 服务（%s），放歌时会自动同步歌词给状态栏等位置")
                                    .format(ver)
                            }
                            else -> tr(
                                "super_lyric_unavailable_summary",
                                "已开启，但没检测到 SuperLyric 服务；安装并启用模块后会自动推送歌词",
                            )
                        },
                        checked = state.superLyricEnabled,
                    ) { enabled ->
                        store.update { it.copy(superLyricEnabled = enabled) }
                    }
                }
                SettingsHighlightItem("lyricon_lyrics") {
                    SwitchPreference(
                        title = tr("lyricon_lyrics_title", "Lyricon 系统歌词"),
                        summary = when {
                            !state.lyriconEnabled -> tr(
                                "lyricon_lyrics_disabled_summary",
                                "开启后通过 Lyricon 协议同步歌词与播放状态给已安装的模块",
                            )
                            lyriconConnection == LyriconProviderConnection.CONNECTED -> tr(
                                "lyricon_lyrics_connected_summary",
                                "已连接到 Lyricon，放歌时会自动同步歌词",
                            )
                            lyriconConnection == LyriconProviderConnection.CONNECTING -> tr(
                                "lyricon_provider_connecting",
                                "正在连接 Lyricon 服务",
                            )
                            else -> tr(
                                "lyricon_lyrics_disconnected_summary",
                                "等待 Lyricon 服务，启用对应模块后会自动连接",
                            )
                        },
                        checked = state.lyriconEnabled,
                    ) { enabled ->
                        store.update { it.copy(lyriconEnabled = enabled) }
                    }
                }
                BlurAnimatedVisibility(
                    visible = state.lyriconEnabled,
                    label = "lyricon-options",
                ) {
                    Column {
                        val connectionLabel = when (lyriconConnection) {
                            LyriconProviderConnection.CONNECTED -> tr("lyricon_provider_connected", "已连接到 Lyricon")
                            LyriconProviderConnection.CONNECTING -> tr("lyricon_provider_connecting", "正在连接 Lyricon 服务")
                            LyriconProviderConnection.DISCONNECTED,
                            LyriconProviderConnection.DISABLED,
                            -> tr("lyricon_provider_disconnected", "等待 Lyricon 服务，点击重试")
                        }
                        Preference(
                            title = tr("lyricon_provider_status", "Lyricon 连接状态"),
                            summary = connectionLabel,
                        ) { app.lyriconProviderController.retryRegistration() }
                        SwitchPreference(
                            title = tr("lyricon_show_translation", "同步翻译歌词"),
                            summary = tr("lyricon_show_translation_summary", "将翻译歌词一并同步给 Lyricon 模块显示"),
                            checked = state.lyriconShowTranslation,
                        ) { show ->
                            store.update { it.copy(lyriconShowTranslation = show) }
                        }
                    }
                }
            }
        }
    }
}
