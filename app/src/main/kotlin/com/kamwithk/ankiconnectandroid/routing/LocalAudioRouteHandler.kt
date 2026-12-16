package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.MIME_PLAINTEXT
import fi.iki.elonen.NanoHTTPD.newFixedLengthResponse
import fi.iki.elonen.router.RouterNanoHTTPD

class LocalAudioRouteHandler : RouterNanoHTTPD.DefaultHandler() {
    private var routing: LocalAudioAPIRouting? = null

    override fun getText(): String = "not implemented"

    override fun getMimeType(): String = "text/json"

    override fun getStatus(): NanoHTTPD.Response.IStatus = NanoHTTPD.Response.Status.OK

    override fun get(
        uriResource: RouterNanoHTTPD.UriResource,
        urlParams: Map<String, String>,
        session: NanoHTTPD.IHTTPSession,
    ): NanoHTTPD.Response {
        val context = uriResource.initParameter(0, Context::class.java)
        if (routing == null) {
            routing = LocalAudioAPIRouting(context)
        }

        // Requests from outside loopback must carry the API key (unless disabled in the settings).
        val keyRequired = ApiKey.isRequired(context, session.remoteIpAddress)
        val unauthorized = ApiKey.verify(context, session, null)
        if (unauthorized != null) {
            return unauthorized
        }

        val uri = session.uri
        if (uri == "/localaudio/get/") {
            // When the caller needed a key, embed it in the generated file URLs so fetching the
            // audio itself stays authorized too (relevant when the key is required from loopback).
            val urlKey = if (keyRequired) ApiKey.getOrCreateApiKey(context) else null
            return routing!!.getAudioSourcesHandleError(session.parameters, urlKey)
        }

        // Otherwise it's the actual audio file: /localaudio/SOURCE/FILE_NAME.
        val uriComponents = uri.split("/", limit = 4)
        if (uriComponents.size != 4) {
            return newFixedLengthResponse(
                NanoHTTPD.Response.Status.BAD_REQUEST,
                MIME_PLAINTEXT,
                "Invalid uri: $uri",
            )
        }
        return routing!!.getAudioHandleError(uriComponents[2], uriComponents[3])
    }
}
