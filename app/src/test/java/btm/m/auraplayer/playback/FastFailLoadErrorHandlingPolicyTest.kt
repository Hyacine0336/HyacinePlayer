package btm.m.auraplayer.playback

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastFailLoadErrorHandlingPolicyTest {
    @Test fun deterministicSourceFailureIsDetectedThroughCauseChain() {
        val wrapped = RuntimeException("wrapper", IOException("KUGOU_NO_URL"))
        assertTrue(isDeterministicSourceFailure(wrapped))
        assertEquals("KUGOU_NO_URL", deterministicSourceFailureLabel(wrapped))
    }

    @Test fun directSourceFailureCodeIsReported() {
        assertEquals("RESOLVE_TIMEOUT", deterministicSourceFailureLabel(IOException("RESOLVE_TIMEOUT")))
        assertEquals("UNAVAILABLE_SONG", deterministicSourceFailureLabel(IOException("UNAVAILABLE_SONG")))
    }

    @Test fun ordinaryIoErrorIsNotDeterministic() {
        val error = IOException("unexpected end of stream")
        assertFalse(isDeterministicSourceFailure(error))
        assertNull(deterministicSourceFailureLabel(error))
        assertNull(deterministicSourceFailureLabel(null))
    }
}