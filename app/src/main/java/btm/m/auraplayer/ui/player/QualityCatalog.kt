package btm.m.auraplayer.ui.player

import btm.m.auraplayer.data.PROVIDER_KUGOU
import btm.m.auraplayer.playback.StreamQuality

/**
 * 音质选项的唯一来源。
 *
 * 酷狗只有三档真实可用：128 MP3 / 320 MP3 / FLAC（qualityDetails 逐档探测得出），
 * 顺序固定为码率从低到高，文案统一走 [qualityName]。
 */
internal fun qualityCatalog(provider: String): List<StreamQuality> = when (provider) {
    PROVIDER_KUGOU -> listOf(
        StreamQuality.STANDARD,
        StreamQuality.HIGHER,
        StreamQuality.LOSSLESS,
    )
    else -> listOf(
        StreamQuality.STANDARD,
        StreamQuality.HIGHER,
        StreamQuality.LOSSLESS,
    )
}

/**
 * 按目录顺序排列接口返回的音质。单曲可用音质由接口决定，
 * 但相对顺序必须和设置页一致，否则同一个下拉框在不同入口读起来像两套东西。
 */
internal fun canonicalQualityOrder(levels: List<btm.m.auraplayer.playback.CloudQuality>) =
    levels.distinctBy { it.quality }.sortedBy { it.quality.ordinal }

/** 酷狗完整音质目录。 */
internal fun kugouQualityCatalog(): List<StreamQuality> = qualityCatalog(PROVIDER_KUGOU)