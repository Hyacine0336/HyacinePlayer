// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import btm.m.auraplayer.data.PROVIDER_KUGOU
import btm.m.auraplayer.data.Song

enum class PlaybackSource {
    ONLINE_KUGOU,
    LOCAL,
}

fun Song.isKugouCloud(): Boolean = cloud && provider == PROVIDER_KUGOU

fun Song.playbackSource(): PlaybackSource =
    if (cloud) PlaybackSource.ONLINE_KUGOU else PlaybackSource.LOCAL

fun filterSongsForSource(tracks: List<Song>, source: PlaybackSource): List<Song> = when (source) {
    PlaybackSource.ONLINE_KUGOU -> tracks.filter { it.isKugouCloud() }
    PlaybackSource.LOCAL -> tracks.filter { !it.cloud }
}

/** Strict filter for Kugou online queues/FM: never admits local tracks or non-Kugou cloud tracks. */
fun filterKugouOnlineOnly(tracks: List<Song>): List<Song> =
    tracks.filter { it.isKugouCloud() }

/**
 * Option B queue isolation: returns true when adding [incoming] into [currentQueue]
 * would mix playback sources (online vs local), signalling that the queue should be replaced.
 */
fun shouldReplaceQueueForSource(currentQueue: List<Song>, incoming: List<Song>): Boolean {
    if (currentQueue.isEmpty() || incoming.isEmpty()) return false
    val currentSource = currentQueue.first().playbackSource()
    return incoming.any { it.playbackSource() != currentSource }
}

/** Filters history candidates so previous-track navigation never jumps across playback sources. */
fun filterHistoryForSource(history: List<Song>, source: PlaybackSource?): List<Song> =
    if (source == null) history else history.filter { it.playbackSource() == source }
