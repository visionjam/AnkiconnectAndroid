package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.kamwithk.ankiconnectandroid.ankidroid_api.IntegratedAPI
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.newFixedLengthResponse
import fi.iki.elonen.router.RouterNanoHTTPD
import java.io.IOException

class RouteHandler : RouterNanoHTTPD.DefaultHandler() {
    private var apiHandler: APIHandler? = null

    override fun getText(): String = "not implemented"

    override fun getMimeType(): String = "text/json"

    override fun getStatus(): NanoHTTPD.Response.IStatus = NanoHTTPD.Response.Status.OK

    override fun get(
        uriResource: RouterNanoHTTPD.UriResource,
        urlParams: Map<String, String>,
        session: NanoHTTPD.IHTTPSession,
    ): NanoHTTPD.Response {
        val context = uriResource.initParameter(0, Context::class.java)

        // Enforce UTF-8 encoding (the response doesn't always contain it by default).
        session.headers["content-type"] = Router.contentType

        val files = HashMap<String, String>()
        try {
            session.parseBody(files)
        } catch (e: IOException) {
            e.printStackTrace()
        } catch (e: NanoHTTPD.ResponseException) {
            e.printStackTrace()
        }

        // Requests from outside loopback must carry the API key (unless disabled in the settings).
        val unauthorized = ApiKey.verify(context, session, files["postData"])
        if (unauthorized != null) {
            addCorsHeaders(context, unauthorized)
            return unauthorized
        }

        if (apiHandler == null) {
            apiHandler = APIHandler(IntegratedAPI(context), context)
        }

        val parameters = session.parameters
        if (parameters == null || (parameters.isEmpty() && files["postData"] == null)) {
            // No data was provided in the POST request, so return a simple response.
            val response = newFixedLengthResponse("Ankiconnect Android is running.")
            addCorsHeaders(context, response)
            return response
        }

        val response = apiHandler!!.chooseAPI(files["postData"], parameters)

        // Include this header so that if a public origin is included in the whitelist, browsers
        // won't fail due to the private network access check.
        if (session.headers[PRIVATE_NETWORK_ACCESS_REQUEST]?.toBoolean() == true) {
            response.addHeader(PRIVATE_NETWORK_ACCESS_RESPONSE, "true")
        }

        addCorsHeaders(context, response)
        return response
    }

    private fun addCorsHeaders(
        context: Context,
        response: NanoHTTPD.Response,
    ) {
        // Add a CORS header if it is set in the preferences.
        val sharedPreferences: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
        val corsHost = sharedPreferences.getString("cors_host", "").orEmpty()

        if (corsHost.trim().isNotEmpty()) {
            response.addHeader("Access-Control-Allow-Origin", corsHost)
            response.addHeader("Access-Control-Allow-Headers", "*")
        }
    }

    companion object {
        private const val PRIVATE_NETWORK_ACCESS_REQUEST = "Access-Control-Request-Private-Network"
        private const val PRIVATE_NETWORK_ACCESS_RESPONSE = "Access-Control-Allow-Private-Network"
    }
}
