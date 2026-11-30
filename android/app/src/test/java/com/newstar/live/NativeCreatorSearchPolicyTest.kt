package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeCreatorSearchPolicyTest {
    @Test
    fun keepsPlainTextAndNormalizesWhitespace() {
        assertEquals("new star creator", sanitizeNativeCreatorSearchTerm("  new   star   creator  "))
    }

    @Test
    fun stripsPostgrestFilterSyntaxAndWildcards() {
        assertEquals("alice bob or 1", sanitizeNativeCreatorSearchTerm("alice*,(bob),or=1"))
    }

    @Test
    fun supportsUnicodeNames() {
        assertEquals("राम कुमार", sanitizeNativeCreatorSearchTerm("राम कुमार"))
    }

    @Test
    fun returnsEmptyWhenInputContainsOnlyOperators() {
        assertEquals("", sanitizeNativeCreatorSearchTerm("(*,())"))
    }
}
