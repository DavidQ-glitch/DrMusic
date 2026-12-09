package com.drmusic.player.playback

import com.drmusic.player.playback.QueueOps.ErrorAction
import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorRecoveryTest {
    @Test fun audioOutputErrorRetriesSamePoint() {
        // 5001 = AudioTrack no pudo iniciar, 5002 = falló al escribir (Bluetooth que se cae)
        assertEquals(ErrorAction.RETRY, QueueOps.errorAction(5001, 1, hasNext = true))
        assertEquals(ErrorAction.RETRY, QueueOps.errorAction(5002, 3, hasNext = false))
    }

    @Test fun unknownErrorRetries() {
        assertEquals(ErrorAction.RETRY, QueueOps.errorAction(1000, 1, hasNext = true))
    }

    @Test fun brokenFileSkipsToNext() {
        assertEquals(ErrorAction.SKIP, QueueOps.errorAction(2005, 1, hasNext = true)) // archivo no encontrado
        assertEquals(ErrorAction.SKIP, QueueOps.errorAction(3001, 1, hasNext = true)) // formato dañado
        assertEquals(ErrorAction.SKIP, QueueOps.errorAction(4003, 1, hasNext = true)) // no se pudo decodificar
    }

    @Test fun brokenLastFileStops() {
        assertEquals(ErrorAction.GIVE_UP, QueueOps.errorAction(4003, 1, hasNext = false))
    }

    @Test fun decoderInitIsRetried() {
        assertEquals(ErrorAction.RETRY, QueueOps.errorAction(4001, 1, hasNext = true))
    }

    @Test fun givesUpAfterTooManyErrors() {
        assertEquals(ErrorAction.RETRY, QueueOps.errorAction(5001, QueueOps.MAX_ERROR_RETRIES, hasNext = true))
        assertEquals(ErrorAction.GIVE_UP, QueueOps.errorAction(5001, QueueOps.MAX_ERROR_RETRIES + 1, hasNext = true))
    }

    @Test fun retryDelayGrows() {
        assertEquals(1_000L, QueueOps.errorRetryDelayMs(1))
        assertEquals(3_000L, QueueOps.errorRetryDelayMs(3))
        assertEquals(6_000L, QueueOps.errorRetryDelayMs(50))
    }
}
