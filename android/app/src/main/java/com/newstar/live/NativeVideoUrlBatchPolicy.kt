package com.newstar.live

/**
 * Pure request-shaping policy for the video-url Edge Function.
 * The server accepts at most 50 UUIDs per invocation.
 */
internal object NativeVideoUrlBatchPolicy {
    const val MAX_IDS_PER_REQUEST = 50

    fun batches(videoIds: List<String>): List<List<String>> =
        videoIds.asSequence()
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
            .chunked(MAX_IDS_PER_REQUEST)
}
