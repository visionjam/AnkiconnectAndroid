package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kamwithk.ankiconnectandroid.request_parsers.Parser
import fi.iki.elonen.NanoHTTPD
import java.net.InetAddress
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * API key handling, mirroring the desktop AnkiConnect add-on: a random key is generated and every
 * request from outside loopback must supply it. Apps on the phone (loopback) are exempt by default
 * so Yomitan keeps working without configuration; the user can opt into requiring the key from
 * loopback too.
 */
object ApiKey {
    const val PREF_API_KEY = "api_key"
    const val PREF_REQUIRE_API_KEY = "require_api_key"
    const val PREF_REQUIRE_API_KEY_FROM_LOOPBACK = "require_api_key_from_loopback"

    private const val ERROR_MESSAGE = "valid api key must be provided"
    private const val KEY_BYTES = 16
    private val RANDOM = SecureRandom()

    /** Returns the stored key, generating and persisting a new one the first time. */
    fun getOrCreateApiKey(context: Context): String {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        val key = preferences.getString(PREF_API_KEY, null)
        if (key.isNullOrEmpty()) {
            val generated = generateKey()
            preferences.edit().putString(PREF_API_KEY, generated).apply()
            return generated
        }
        return key
    }

    /** Replaces the stored key with a fresh random one and returns it. */
    fun regenerateApiKey(context: Context): String {
        val key = generateKey()
        PreferenceManager
            .getDefaultSharedPreferences(context)
            .edit()
            .putString(PREF_API_KEY, key)
            .apply()
        return key
    }

    fun generateKey(): String {
        val bytes = ByteArray(KEY_BYTES)
        RANDOM.nextBytes(bytes)
        val builder = StringBuilder(bytes.size * 2)
        for (byte in bytes) {
            builder.append(Character.forDigit((byte.toInt() shr 4) and 0xF, 16))
            builder.append(Character.forDigit(byte.toInt() and 0xF, 16))
        }
        return builder.toString()
    }

    /** Whether a request from this address must supply the key. */
    fun isRequired(
        context: Context,
        remoteIpAddress: String?,
    ): Boolean {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        if (!preferences.getBoolean(PREF_REQUIRE_API_KEY, true)) {
            return false
        }
        if (isLoopback(remoteIpAddress)) {
            return preferences.getBoolean(PREF_REQUIRE_API_KEY_FROM_LOOPBACK, false)
        }
        return true
    }

    /** Returns an error response when the request is not authorized, or `null` when it is. */
    fun verify(
        context: Context,
        session: NanoHTTPD.IHTTPSession,
        postData: String?,
    ): NanoHTTPD.Response? = verify(context, session.remoteIpAddress, session.headers, session.parameters, postData)

    fun verify(
        context: Context,
        remoteIpAddress: String?,
        headers: Map<String, String>?,
        parameters: Map<String, List<String>>?,
        postData: String?,
    ): NanoHTTPD.Response? {
        if (!isRequired(context, remoteIpAddress)) {
            return null
        }

        // Desktop AnkiConnect exempts requestPermission so a browser extension can discover whether
        // a key is needed before it has one; mirror that.
        if (isPermissionRequest(parameters, postData)) {
            return null
        }

        val expected = getOrCreateApiKey(context)
        val provided = extractKey(headers, parameters, postData)
        if (provided != null &&
            MessageDigest.isEqual(
                provided.toByteArray(StandardCharsets.UTF_8),
                expected.toByteArray(StandardCharsets.UTF_8),
            )
        ) {
            return null
        }
        return errorResponse()
    }

    /** Accepts the key as an `X-Api-Key` header, a `key` parameter, or a JSON field. */
    fun extractKey(
        headers: Map<String, String>?,
        parameters: Map<String, List<String>>?,
        postData: String?,
    ): String? {
        if (headers != null) {
            val header = headers["x-api-key"]
            if (!header.isNullOrEmpty()) {
                return header
            }
        }

        if (parameters != null) {
            val queryKey = parameters["key"]
            if (!queryKey.isNullOrEmpty()) {
                return queryKey[0]
            }
        }

        if (!postData.isNullOrEmpty()) {
            try {
                val key = JsonParser.parseString(postData).asJsonObject.get("key")
                if (key != null && !key.isJsonNull) {
                    return key.asString
                }
            } catch (_: RuntimeException) {
                // Body was not JSON; treat it as unauthenticated.
            }
        }

        return null
    }

    /** requestPermission is exempt from the key check, matching desktop AnkiConnect. */
    fun isPermissionRequest(
        parameters: Map<String, List<String>>?,
        postData: String?,
    ): Boolean {
        if (parameters != null) {
            val action = parameters["action"]
            if (action != null && action.contains("requestPermission")) {
                return true
            }
        }
        if (!postData.isNullOrEmpty()) {
            try {
                val action: JsonElement? = JsonParser.parseString(postData).asJsonObject.get("action")
                if (action != null && !action.isJsonNull && "requestPermission" == action.asString) {
                    return true
                }
            } catch (_: RuntimeException) {
                // Not JSON; not a permission request.
            }
        }
        return false
    }

    fun isLoopback(remoteIpAddress: String?): Boolean {
        if (remoteIpAddress.isNullOrEmpty()) {
            return false
        }
        return try {
            InetAddress.getByName(remoteIpAddress).isLoopbackAddress
        } catch (_: UnknownHostException) {
            false
        }
    }

    private fun errorResponse(): NanoHTTPD.Response {
        val error = JsonObject()
        error.add("result", null)
        error.addProperty("error", ERROR_MESSAGE)
        return NanoHTTPD.newFixedLengthResponse(
            NanoHTTPD.Response.Status.OK,
            "application/json",
            Parser.gson.toJson(error),
        )
    }
}
