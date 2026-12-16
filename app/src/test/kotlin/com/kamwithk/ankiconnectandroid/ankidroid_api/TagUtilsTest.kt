package com.kamwithk.ankiconnectandroid.ankidroid_api

import org.junit.Assert.assertEquals
import org.junit.Test

class TagUtilsTest {
    @Test
    fun parsesSpaceSeparatedTags() {
        assertEquals(
            listOf("alpha", "beta", "gamma"),
            TagUtils.parseTags("  alpha beta\tgamma  ").toList(),
        )
    }

    @Test
    fun parseDropsDuplicatesAndBlanks() {
        assertEquals(listOf("a", "b"), TagUtils.parseTags("a b a   b ").toList())
        assertEquals(emptyList<String>(), TagUtils.parseTags("   ").toList())
        assertEquals(emptyList<String>(), TagUtils.parseTags(null).toList())
    }

    @Test
    fun mergeKeepsExistingOrderThenAddsNew() {
        assertEquals("a b c", TagUtils.mergeTags("a b", "b c"))
        assertEquals("a", TagUtils.mergeTags("", "a"))
        assertEquals("a b", TagUtils.mergeTags("a b", ""))
    }

    @Test
    fun subtractRemovesOnlyRequestedTags() {
        assertEquals("a c", TagUtils.subtractTags("a b c", "b"))
        assertEquals("a c", TagUtils.subtractTags("a b c", "b d"))
        assertEquals("", TagUtils.subtractTags("a", "a"))
        assertEquals("a", TagUtils.subtractTags("a", "b"))
    }

    @Test
    fun collectSortedDeduplicatesAndSorts() {
        val tags = TagUtils.collectSorted(listOf("b a", null, "", "c b"))
        assertEquals(listOf("a", "b", "c"), tags.toList())
    }
}
