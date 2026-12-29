package btm.m.auraplayer.ui

import btm.m.auraplayer.data.CutoutRingContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CutoutRingPolicyTest {
    @Test
    fun disabledOrScreenOffOrBackgroundedNeverPollsOrTapsAudio() {
        val cases = listOf(
            CutoutRingPollingPolicy.resolve(false, true, true, false, CutoutRingContent.AUDIO_LEVEL, true, false, true),
            CutoutRingPollingPolicy.resolve(true, false, true, false, CutoutRingContent.AUDIO_LEVEL, true, false, true),
            CutoutRingPollingPolicy.resolve(true, true, false, false, CutoutRingContent.SONG_PROGRESS, true, false, true),
            CutoutRingPollingPolicy.resolve(true, true, true, true, CutoutRingContent.SONG_PROGRESS, true, false, true),
        )
        for (schedule in cases) {
            assertNull(schedule.pollIntervalMs)
            assertFalse(schedule.needsAudioLevel)
        }
    }

    @Test
    fun volumeModeIsPurelyEventDrivenWithZeroPolling() {
        val schedule = CutoutRingPollingPolicy.resolve(
            enabled = true,
            screenInteractive = true,
            activeSurface = true,
            hideForLandscape = false,
            content = CutoutRingContent.VOLUME,
            isPlaying = true,
            calibrationPreview = false,
            sleepTimerActive = false,
        )
        assertNull(schedule.pollIntervalMs)
        assertFalse(schedule.needsAudioLevel)
    }

    @Test
    fun songProgressPollsOnlyWhilePlayingAtReducedRate() {
        val playing = CutoutRingPollingPolicy.resolve(
            true, true, true, false, CutoutRingContent.SONG_PROGRESS, isPlaying = true, false, false,
        )
        assertEquals(CutoutRingPollingPolicy.PROGRESS_POLL_MS, playing.pollIntervalMs)
        assertFalse(playing.needsAudioLevel)

        val paused = CutoutRingPollingPolicy.resolve(
            true, true, true, false, CutoutRingContent.SONG_PROGRESS, isPlaying = false, false, false,
        )
        assertNull(paused.pollIntervalMs)
        assertFalse(paused.needsAudioLevel)
    }

    @Test
    fun audioLevelOnlyTapsPcmWhilePlayingOrCalibrating() {
        val playing = CutoutRingPollingPolicy.resolve(
            true, true, true, false, CutoutRingContent.AUDIO_LEVEL, isPlaying = true, false, false,
        )
        assertEquals(CutoutRingPollingPolicy.AUDIO_LEVEL_POLL_MS, playing.pollIntervalMs)
        assertTrue(playing.needsAudioLevel)

        val paused = CutoutRingPollingPolicy.resolve(
            true, true, true, false, CutoutRingContent.AUDIO_LEVEL, isPlaying = false, false, false,
        )
        assertNull(paused.pollIntervalMs)
        assertFalse(paused.needsAudioLevel)

        val preview = CutoutRingPollingPolicy.resolve(
            true, true, true, false, CutoutRingContent.AUDIO_LEVEL, isPlaying = false, calibrationPreview = true, false,
        )
        assertEquals(CutoutRingPollingPolicy.AUDIO_LEVEL_POLL_MS, preview.pollIntervalMs)
        assertTrue(preview.needsAudioLevel)
    }

    @Test
    fun sleepTimerPollsAt1HzOnlyWhenActive() {
        val active = CutoutRingPollingPolicy.resolve(
            true, true, true, false, CutoutRingContent.SLEEP_TIMER, false, false, sleepTimerActive = true,
        )
        assertEquals(CutoutRingPollingPolicy.SLEEP_TIMER_POLL_MS, active.pollIntervalMs)
        assertFalse(active.needsAudioLevel)

        val inactive = CutoutRingPollingPolicy.resolve(
            true, true, true, false, CutoutRingContent.SLEEP_TIMER, false, false, sleepTimerActive = false,
        )
        assertNull(inactive.pollIntervalMs)
        assertFalse(inactive.needsAudioLevel)
    }
}
