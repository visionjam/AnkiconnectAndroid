package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.kamwithk.ankiconnectandroid.Scraper
import com.kamwithk.ankiconnectandroid.request_parsers.Parser
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.newFixedLengthResponse
import java.io.IOException
import java.lang.reflect.Type

class ForvoAPIRouting(
    context: Context,
) {
    private val scraper = Scraper(context)

    // Term can also be named expression (older versions).
    private fun getTerm(
        term: List<String>?,
        expression: List<String>?,
    ): String {
        if (!term.isNullOrEmpty()) {
            return term[0]
        }
        return expression!![0]
    }

    @Throws(IOException::class)
    fun getAudio(
        word: String,
        reading: String,
    ): NanoHTTPD.Response {
        val audioSources = scraper.scrape(word, reading)
        val typeToken: Type = object : TypeToken<ArrayList<HashMap<String, String>>>() {}.type

        val response = JsonObject()
        response.addProperty("type", "audioSourceList")
        response.add("audioSources", Parser.gson.toJsonTree(audioSources, typeToken))

        return newFixedLengthResponse(
            NanoHTTPD.Response.Status.OK,
            "text/json",
            Parser.gson.toJson(response),
        )
    }

    fun getAudioHandleError(
        term: List<String>?,
        expression: List<String>?,
        reading: String,
    ): NanoHTTPD.Response =
        try {
            getAudio(getTerm(term, expression), reading)
        } catch (e: IOException) {
            Log.d("Error Scraping", e.toString())
            val response = JsonObject()
            response.add("result", null)
            response.addProperty("error", e.toString())
            newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/json", Parser.gson.toJson(response))
        }
}
