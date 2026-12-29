package btm.m.auraplayer.playback

import androidx.media3.datasource.DataSpec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaybackAudioCacheTest {
    @get:Rule val folders = TemporaryFolder()

    @Test fun finiteStreamsWithoutAContentLengthStillWriteFragments() {
        val flags = playbackAudioCacheFlags(DataSpec.FLAG_DONT_CACHE_IF_LENGTH_UNKNOWN or DataSpec.FLAG_ALLOW_GZIP)
        assertEquals(DataSpec.FLAG_ALLOW_CACHE_FRAGMENTATION or DataSpec.FLAG_ALLOW_GZIP, flags)
    }

    @Test fun cloudCacheDistinguishesQualityForKugouAndIgnoresOthers() {
        assertEquals("aura://kugou/hash42?quality=lossless", playbackAudioCacheKey("kugou", "hash42", "lossless"))
        assertNotEquals(playbackAudioCacheKey("kugou", "hash42", "standard"), playbackAudioCacheKey("kugou", "hash42", "lossless"))
        assertEquals("aura://kugou/hash42?quality=lossless&scope=k10086", playbackAudioCacheKey("kugou", "hash42", "lossless", "k10086"))
        assertNull(playbackAudioCacheKey("netease", "42", "lossless"))
        assertNull(playbackAudioCacheKey("qqmusic", "test", "lossless"))
        assertNull(playbackAudioCacheKey("local", "42", "standard"))
    }

    @Test fun trialLengthHeuristicFlagsTinyPreviewEvenWhenBitrateIsZero() {
        // v90 log: anonymous NetEase 30 s preview (481115 bytes) for a 248.6 s track, StreamInfo bitrate=0.
        assertNotNull(looksLikeTrialAudioLength(481_115L, 248_607L, 0))
        // A normal 4 MB / 248 s track (~128 kbps) must pass.
        assertNull(looksLikeTrialAudioLength(4_000_000L, 248_607L, 0))
        assertNull(looksLikeTrialAudioLength(3_900_000L, 248_607L, 128_000))
        // Low-bitrate podcasts with a known bitrate are trusted instead of being flagged by implied bitrate.
        assertNull(looksLikeTrialAudioLength(720_000L, 240_000L, 24_000))
        // Short clips and unknown lengths are never classified from size alone.
        assertNull(looksLikeTrialAudioLength(200_000L, 30_000L, 0))
        assertNull(looksLikeTrialAudioLength(0L, 248_607L, 0))
    }

    @Test fun migrationKeepsMedia3UidAndAudioSpansTogether() {
        val legacy = folders.newFolder("legacy")
        val persistent = folders.root.resolve("persistent")
        legacy.resolve("123.uid").createNewFile()
        legacy.resolve("0").mkdirs()
        legacy.resolve("0/0.0.1.v3.exo").writeText("cached bytes")
        assertEquals(persistent, migratePlaybackAudioCache(legacy, persistent))
        assertTrue(persistent.resolve("123.uid").isFile)
        assertEquals("cached bytes", persistent.resolve("0/0.0.1.v3.exo").readText())
        assertFalse(legacy.exists())
        assertEquals(persistent, migratePlaybackAudioCache(legacy, persistent))
    }
}
