package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GamingAudioPcmMixerTest {
    private fun pcm(vararg samples: Int): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder()).apply {
            samples.forEach { putShort(it.toShort()) }
            flip()
        }

    private fun samples(buffer: ByteBuffer, count: Int): List<Int> {
        val copy = buffer.duplicate().order(ByteOrder.nativeOrder())
        return (0 until count).map { copy.getShort(it * 2).toInt() }
    }

    @Test
    fun mixesMicrophoneAndGameAudio() {
        val output = pcm(1000, -1000, 300, -300)
        val game = pcm(500, -500, -100, 100)

        GamingAudioPcmMixer.mix(output, game, 8, 8, microphoneEnabled = true)

        assertEquals(listOf(1500, -1500, 200, -200), samples(output, 4))
    }

    @Test
    fun saturatesPositiveAndNegativeOverflow() {
        val output = pcm(30000, -30000)
        val game = pcm(10000, -10000)

        GamingAudioPcmMixer.mix(output, game, 4, 4, microphoneEnabled = true)

        assertEquals(listOf(Short.MAX_VALUE.toInt(), Short.MIN_VALUE.toInt()), samples(output, 2))
    }

    @Test
    fun mutedMicrophoneKeepsGameAudioOnly() {
        val output = pcm(12000, -9000, 500)
        val game = pcm(2000, -3000, 700)

        GamingAudioPcmMixer.mix(output, game, 6, 6, microphoneEnabled = false)

        assertEquals(listOf(2000, -3000, 700), samples(output, 3))
    }

    @Test
    fun partialGameAudioDoesNotEraseRemainingMicrophoneSamples() {
        val output = pcm(100, 200, 300)
        val game = pcm(10)

        GamingAudioPcmMixer.mix(output, game, 6, 2, microphoneEnabled = true)

        assertEquals(listOf(110, 200, 300), samples(output, 3))
    }

    @Test
    fun mutedMicrophoneStaysMutedWhenNoGameSamplesArrive() {
        val output = pcm(100, -200, 300)
        val game = pcm()

        GamingAudioPcmMixer.mix(output, game, 6, 0, microphoneEnabled = false)

        assertEquals(listOf(0, 0, 0), samples(output, 3))
    }
}
