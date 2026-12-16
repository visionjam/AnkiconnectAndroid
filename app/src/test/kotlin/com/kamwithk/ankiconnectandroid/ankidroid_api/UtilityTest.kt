package com.kamwithk.ankiconnectandroid.ankidroid_api

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UtilityTest {
    @Test
    fun splitTagsReturnsNullForNull() {
        assertNull(Utility.splitTags(null))
    }

    @Test
    fun splitTagsTrimsAndSplitsOnWhitespace() {
        assertArrayEquals(arrayOf("a", "b", "c"), Utility.splitTags("  a b   c "))
    }

    @Test
    fun splitFieldsReturnsNullForNull() {
        assertNull(Utility.splitFields(null))
    }

    @Test
    fun splitFieldsKeepsTrailingEmptyFields() {
        assertArrayEquals(
            arrayOf("a", "b", ""),
            Utility.splitFields("a" + FIELD_SEPARATOR + "b" + FIELD_SEPARATOR),
        )
    }

    @Test
    fun checksumIgnoresHtmlTags() {
        assertEquals(Utility.getFieldChecksum("word"), Utility.getFieldChecksum("<b>wo</b>rd"))
    }

    @Test
    fun checksumIgnoresScriptsAndStyles() {
        assertEquals(
            Utility.getFieldChecksum("word"),
            Utility.getFieldChecksum("<script>x()</script><style>.a{}</style>word"),
        )
    }

    @Test
    fun checksumIsStable() {
        assertEquals(Utility.getFieldChecksum("hello"), Utility.getFieldChecksum("hello"))
    }

    companion object {
        private const val FIELD_SEPARATOR = "\u001f"
    }
}
