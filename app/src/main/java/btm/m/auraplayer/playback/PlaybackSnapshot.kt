// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import btm.m.auraplayer.data.Song

/** Lightweight playback state snapshot shared by PlaybackService, HyperIsland, SuperLyric, etc. */
data class PlaybackSnapshot(
    val song: Song?,
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val playbackSpeed: Float = 1f,
)
