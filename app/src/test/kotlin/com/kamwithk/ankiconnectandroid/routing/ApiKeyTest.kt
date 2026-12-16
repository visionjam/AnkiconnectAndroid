package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.gson.JsonObject
import fi.iki.elonen.NanoHTTPD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * API key behaviour: a key is generated on demand, requests from outside loopback must present it,
 * and loopback is exempt until the user opts in.
 */
@RunWith(RobolectricTestRunner::class)
class ApiKeyTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PreferenceManager
            .getDefaultSharedPreferences(context)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun generatesAStableKey() {
        val first = ApiKey.getOrCreateApiKey(context)

        assertEquals(32, first.length)
        assertEquals(first, ApiKey.getOrCreateApiKey(context))
    }

    @Test
    fun regeneratingReplacesTheKey() {
        val first = ApiKey.getOrCreateApiKey(context)
        val second = ApiKey.regenerateApiKey(context)

        assertNotEquals(first, second)
        assertEquals(second, ApiKey.getOrCreateApiKey(context))
    }

    @Test
    fun detectsLoopbackAddresses() {
        assertTrue(ApiKey.isLoopback("127.0.0.1"))
        assertTrue(ApiKey.isLoopback("::1"))
        assertTrue(ApiKey.isLoopback("0:0:0:0:0:0:0:1"))
        assertTrue(ApiKey.isLoopback("::ffff:127.0.0.1"))
        assertFalse(ApiKey.isLoopback("192.168.1.20"))
        assertFalse(ApiKey.isLoopback(null))
    }

    @Test
    fun extractsTheKeyFromEverySupportedSource() {
        assertEquals("header", ApiKey.extractKey(mapOf("x-api-key" to "header"), emptyMap(), null))
        assertEquals("query", ApiKey.extractKey(emptyMap(), mapOf("key" to listOf("query")), null))

        val json =
            JsonObject().apply {
                addProperty("action", "version")
                addProperty("key", "body")
            }
        assertEquals("body", ApiKey.extractKey(emptyMap(), emptyMap(), json.toString()))

        assertNull(ApiKey.extractKey(emptyMap(), emptyMap(), null))
        assertNull(ApiKey.extractKey(emptyMap(), emptyMap(), "not json"))
    }

    @Test
    fun requiresTheKeyFromNonLoopbackByDefault() {
        val key = ApiKey.getOrCreateApiKey(context)
        assertTrue(ApiKey.isRequired(context, "192.168.1.20"))
        assertFalse(ApiKey.isRequired(context, "127.0.0.1"))

        val missing =
            ApiKey.verify(
                context,
                "192.168.1.20",
                emptyMap(),
                emptyMap(),
                "{\"action\":\"version\"}",
            )
        assertNotNull(missing)
        assertEquals(NanoHTTPD.Response.Status.OK, missing!!.status)

        val correct =
            ApiKey.verify(
                context,
                "192.168.1.20",
                emptyMap(),
                emptyMap(),
                "{\"action\":\"version\",\"key\":\"$key\"}",
            )
        assertNull(correct)

        assertNull(ApiKey.verify(context, "127.0.0.1", emptyMap(), emptyMap(), null))
    }

    @Test
    fun requestPermissionIsExemptFromTheKey() {
        assertNull(
            ApiKey.verify(
                context,
                "192.168.1.20",
                emptyMap(),
                emptyMap(),
                "{\"action\":\"requestPermission\",\"version\":6}",
            ),
        )
    }

    @Test
    fun canRequireTheKeyFromLoopbackToo() {
        PreferenceManager
            .getDefaultSharedPreferences(context)
            .edit()
            .putBoolean(ApiKey.PREF_REQUIRE_API_KEY_FROM_LOOPBACK, true)
            .commit()

        assertTrue(ApiKey.isRequired(context, "127.0.0.1"))
        assertNotNull(ApiKey.verify(context, "127.0.0.1", emptyMap(), emptyMap(), null))

        val key = ApiKey.getOrCreateApiKey(context)
        assertNull(ApiKey.verify(context, "127.0.0.1", mapOf("x-api-key" to key), emptyMap(), null))
    }

    @Test
    fun requirementCanBeDisabledEntirely() {
        PreferenceManager
            .getDefaultSharedPreferences(context)
            .edit()
            .putBoolean(ApiKey.PREF_REQUIRE_API_KEY, false)
            .commit()

        assertFalse(ApiKey.isRequired(context, "192.168.1.20"))
        assertNull(ApiKey.verify(context, "192.168.1.20", emptyMap(), emptyMap(), null))
    }
}
