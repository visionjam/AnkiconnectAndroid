package com.kamwithk.ankiconnectandroid

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.kamwithk.ankiconnectandroid.routing.ApiKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The copy-to-clipboard URLs must match the documented values exactly. */
@RunWith(RobolectricTestRunner::class)
class YomitanUrlsTest {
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
    fun ankiConnectUrlIsTheBaseAddress() {
        assertEquals("http://127.0.0.1:${Service.PORT}", YomitanUrls.ankiConnect())
    }

    @Test
    fun audioUrlsUseTheDocumentedTemplatesWithoutAKeyByDefault() {
        assertEquals(
            "http://localhost:${Service.PORT}/localaudio/get/?term={term}&reading={reading}",
            YomitanUrls.localAudio(context),
        )
        assertEquals(
            "http://localhost:${Service.PORT}/?term={term}&reading={reading}",
            YomitanUrls.forvo(context),
        )
    }

    @Test
    fun audioUrlsEmbedTheKeyWhenLoopbackRequiresIt() {
        val key = ApiKey.getOrCreateApiKey(context)
        PreferenceManager
            .getDefaultSharedPreferences(context)
            .edit()
            .putBoolean(ApiKey.PREF_REQUIRE_API_KEY_FROM_LOOPBACK, true)
            .commit()

        assertTrue(YomitanUrls.localAudio(context).endsWith("&key=$key"))
        assertTrue(YomitanUrls.forvo(context).endsWith("&key=$key"))
        // AnkiConnect never carries the key: Yomitan has a separate field for it.
        assertEquals("http://127.0.0.1:${Service.PORT}", YomitanUrls.ankiConnect())
    }
}
