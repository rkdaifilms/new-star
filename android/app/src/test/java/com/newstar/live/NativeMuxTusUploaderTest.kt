package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeMuxTusUploaderTest {
    @Test
    fun progressStartsAtFivePercentAndEndsAtNinetyFivePercent() {
        assertEquals(5, NativeMuxTusUploader.progressPercent(0L, 100L))
        assertEquals(50, NativeMuxTusUploader.progressPercent(50L, 100L))
        assertEquals(95, NativeMuxTusUploader.progressPercent(100L, 100L))
    }

    @Test
    fun progressClampsInvalidOffsetsToTheTransferRange() {
        assertEquals(5, NativeMuxTusUploader.progressPercent(-10L, 100L))
        assertEquals(95, NativeMuxTusUploader.progressPercent(150L, 100L))
        assertEquals(5, NativeMuxTusUploader.progressPercent(50L, 0L))
    }

    @Test
    fun largeVideoProgressUsesLongArithmeticWithoutOverflow() {
        val total = 5L * 1024L * 1024L * 1024L
        assertEquals(50, NativeMuxTusUploader.progressPercent(total / 2L, total))
        assertEquals(95, NativeMuxTusUploader.progressPercent(total, total))
    }
}
