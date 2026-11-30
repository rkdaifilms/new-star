package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeVideoUrlBatchPolicyTest {
    @Test
    fun returnsNoRequestsForEmptyOrBlankIds() {
        assertEquals(emptyList<List<String>>(), NativeVideoUrlBatchPolicy.batches(emptyList()))
        assertEquals(emptyList<List<String>>(), NativeVideoUrlBatchPolicy.batches(listOf("", "  ")))
    }

    @Test
    fun keepsFiftyIdsInOneRequest() {
        val ids = (1..50).map { "video-$it" }
        assertEquals(listOf(ids), NativeVideoUrlBatchPolicy.batches(ids))
    }

    @Test
    fun splitsMoreThanFiftyIdsWithoutLosingOrder() {
        val ids = (1..121).map { "video-$it" }
        val batches = NativeVideoUrlBatchPolicy.batches(ids)
        assertEquals(listOf(50, 50, 21), batches.map { it.size })
        assertEquals(ids, batches.flatten())
    }

    @Test
    fun removesBlankAndDuplicateIdsBeforeBatching() {
        assertEquals(
            listOf(listOf("a", "b", "c")),
            NativeVideoUrlBatchPolicy.batches(listOf("a", "", "b", "a", "  ", "c"))
        )
    }
}
