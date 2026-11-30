package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeMuxChunkUploaderTest {
    @Test
    fun progressStartsAtFivePercentAndEndsAtNinetyFivePercent() {
        assertEquals(5, NativeMuxChunkUploader.progressPercent(0L, 100L))
        assertEquals(50, NativeMuxChunkUploader.progressPercent(50L, 100L))
        assertEquals(95, NativeMuxChunkUploader.progressPercent(100L, 100L))
    }

    @Test
    fun progressClampsInvalidOffsetsToTheTransferRange() {
        assertEquals(5, NativeMuxChunkUploader.progressPercent(-10L, 100L))
        assertEquals(95, NativeMuxChunkUploader.progressPercent(150L, 100L))
        assertEquals(5, NativeMuxChunkUploader.progressPercent(50L, 0L))
    }

    @Test
    fun largeVideoProgressUsesLongArithmeticWithoutOverflow() {
        val total = 5L * 1024L * 1024L * 1024L
        assertEquals(50, NativeMuxChunkUploader.progressPercent(total / 2L, total))
        assertEquals(95, NativeMuxChunkUploader.progressPercent(total, total))
    }

    @Test
    fun shortVideosUseMuxRecommendedEightMegabyteChunksAndLargeVideosUseFour() {
        assertEquals(8L * 1024L * 1024L, NativeMuxChunkUploader.chunkSizeBytes(20L * 1024L * 1024L))
        assertEquals(4L * 1024L * 1024L, NativeMuxChunkUploader.chunkSizeBytes(100L * 1024L * 1024L))
    }

    @Test
    fun contentRangeUsesInclusiveEndAndWholeFileLength() {
        assertEquals(
            "bytes 0-8388607/16777216",
            NativeMuxChunkUploader.contentRange(0L, 8L * 1024L * 1024L - 1L, 16L * 1024L * 1024L)
        )
    }

    @Test
    fun mux308WithCompleteRangeAcknowledgesChunk() {
        assertTrue(NativeMuxChunkUploader.isSuccessfulChunkResponse(308, "bytes=0-8388607", 8388607L))
        assertFalse(NativeMuxChunkUploader.isIncompleteChunkResponse(308, "bytes=0-8388607", 8388607L))
    }

    @Test
    fun mux308WithPartialRangeRetriesCurrentChunk() {
        assertFalse(NativeMuxChunkUploader.isSuccessfulChunkResponse(308, "bytes=0-4194303", 8388607L))
        assertTrue(NativeMuxChunkUploader.isIncompleteChunkResponse(308, "bytes=0-4194303", 8388607L))
    }

    @Test
    fun finalMuxResponsesAreAccepted() {
        listOf(200, 201, 202, 204).forEach { status ->
            assertTrue(NativeMuxChunkUploader.isSuccessfulChunkResponse(status, null, 99L))
        }
    }
}
