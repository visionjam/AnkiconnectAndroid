package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import com.kamwithk.ankiconnectandroid.ankidroid_api.IntegratedAPI
import com.kamwithk.ankiconnectandroid.request_parsers.Parser
import fi.iki.elonen.NanoHTTPD

class APIHandler(
    integratedAPI: IntegratedAPI,
    context: Context,
) {
    private val ankiAPIRouting = AnkiAPIRouting(integratedAPI, context)
    private val forvoAPIRouting = ForvoAPIRouting(context)

    fun chooseAPI(
        jsonString: String?,
        parameters: Map<String, List<String>>?,
    ): NanoHTTPD.Response {
        if (parameters != null &&
            (parameters.containsKey("term") || parameters.containsKey("expression")) &&
            parameters.containsKey("reading")
        ) {
            val reading = parameters.getValue("reading")[0]
            return forvoAPIRouting.getAudioHandleError(
                parameters["term"],
                parameters["expression"],
                reading,
            )
        }

        val rawJson = Parser.parse(jsonString.orEmpty())
        return ankiAPIRouting.findRouteHandleError(rawJson)
    }
}
