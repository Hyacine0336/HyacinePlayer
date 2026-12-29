// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.lyrics

import android.net.Uri
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.isKugou
import btm.m.auraplayer.data.kugouHash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fetch raw lyric text from the song's own provider for the credits page.
 * Kugou catalogue APIs don't expose a credits endpoint, so the
 * 作词/作曲/编曲/制作人 header lines in the lyric are the best native source.
 */
internal suspend fun loadOnlineLyricForCredits(song: Song): String? = withContext(Dispatchers.IO) {
    if (!song.isKugou) return@withContext null
    val kugouHash = song.kugouHash.takeIf { it.isNotBlank() }
    val kugouRef = runCatching { Uri.parse(song.uri).getQueryParameter("lyricRef") }.getOrNull()?.takeIf { it.isNotBlank() }
    if (kugouHash == null && kugouRef == null) return@withContext null
    val query = LyricQuery.build(song.title, song.artist, song.album, song.duration, kugouHash, kugouRef)
        ?: return@withContext null
    OnlineLyrics.ask(OnlineLyrics.Src.KUGOU, query)?.body
}