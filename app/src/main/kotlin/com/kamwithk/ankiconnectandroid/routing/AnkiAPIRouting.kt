package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import androidx.preference.PreferenceManager
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kamwithk.ankiconnectandroid.ankidroid_api.BinaryFile
import com.kamwithk.ankiconnectandroid.ankidroid_api.DeckAPI
import com.kamwithk.ankiconnectandroid.ankidroid_api.IntegratedAPI
import com.kamwithk.ankiconnectandroid.ankidroid_api.MediaAPI
import com.kamwithk.ankiconnectandroid.ankidroid_api.ModelAPI
import com.kamwithk.ankiconnectandroid.request_parsers.MediaRequest
import com.kamwithk.ankiconnectandroid.request_parsers.NoteRequest
import com.kamwithk.ankiconnectandroid.request_parsers.Parser
import com.kamwithk.ankiconnectandroid.request_parsers.TemplateRequest
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.newFixedLengthResponse
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter

class AnkiAPIRouting(
    private val integratedAPI: IntegratedAPI,
    private val context: Context,
) {
    private val deckAPI: DeckAPI = integratedAPI.deckAPI
    private val modelAPI: ModelAPI = integratedAPI.modelAPI
    private val mediaAPI: MediaAPI = integratedAPI.mediaAPI

    @Throws(Exception::class)
    private fun findRoute(rawJson: JsonObject): String {
        val action = Parser.getAction(rawJson)
        return when (action) {
            "requestPermission" -> {
                requestPermission()
            }

            "version" -> {
                version()
            }

            "deckNames" -> {
                deckNames()
            }

            "deckNamesAndIds" -> {
                deckNamesAndIds()
            }

            "modelNames" -> {
                modelNames()
            }

            "modelNamesAndIds" -> {
                modelNamesAndIds()
            }

            "modelFieldNames" -> {
                modelFieldNames(rawJson)
            }

            "modelStyling" -> {
                modelStyling(rawJson)
            }

            "updateModelStyling" -> {
                updateModelStyling(rawJson)
            }

            "modelTemplates" -> {
                modelTemplates(rawJson)
            }

            "updateModelTemplates" -> {
                updateModelTemplates(rawJson)
            }

            "createModel" -> {
                createModel(rawJson)
            }

            "findNotes" -> {
                findNotes(rawJson)
            }

            "guiBrowse" -> {
                guiBrowse(rawJson)
            }

            "canAddNotes" -> {
                canAddNotes(rawJson)
            }

            "canAddNotesWithErrorDetail" -> {
                canAddNotesWithErrorDetail(rawJson)
            }

            "addNote" -> {
                addNote(rawJson)
            }

            "updateNoteFields" -> {
                updateNoteFields(rawJson)
            }

            "storeMediaFile" -> {
                storeMediaFile(rawJson)
            }

            "notesInfo" -> {
                notesInfo(rawJson)
            }

            "getTags" -> {
                getTags()
            }

            "addTags" -> {
                addTags(rawJson)
            }

            "removeTags" -> {
                removeTags(rawJson)
            }

            "deleteNotes" -> {
                deleteNotes(rawJson)
            }

            "deckStats" -> {
                deckStats(rawJson)
            }

            "createDeck" -> {
                createDeck(rawJson)
            }

            "findCards" -> {
                findCards(rawJson)
            }

            "cardsInfo" -> {
                cardsInfo(rawJson)
            }

            "suspend" -> {
                suspend(rawJson)
            }

            "areSuspended" -> {
                areSuspended(rawJson)
            }

            "changeDeck" -> {
                changeDeck(rawJson)
            }

            "multi" -> {
                multi(rawJson)
            }

            else -> {
                // AnkiConnect answers unknown actions with a JSON error object. Returning the
                // plain-text "AnkiConnect v.6" here used to make callers fail with
                // MalformedJsonException when they re-parsed the response as JSON.
                throw Exception("Unsupported action: $action")
            }
        }
    }

    private fun multi(rawJson: JsonObject): String {
        val actions = Parser.getMultiActions(rawJson)
        val results = JsonArray()

        for (jsonElement in actions) {
            val version = Parser.getVersion(jsonElement.asJsonObject, 4)
            val routeResult = findRoute(jsonElement.asJsonObject)

            val routeResultJson = JsonParser.parseString(routeResult)
            val response = formatSuccessReply(routeResultJson, version)
            results.add(response)
        }

        return Parser.gson.toJson(results)
    }

    // taken from anki-connect's web.py: format_success_reply
    fun formatSuccessReply(
        rawJson: JsonElement,
        version: Int,
    ): JsonElement {
        if (version <= 4) {
            return rawJson
        }
        val reply = JsonObject()
        reply.add("result", rawJson)
        reply.add("error", null)
        return reply
    }

    fun findRouteHandleError(rawJson: JsonObject): NanoHTTPD.Response =
        try {
            val version = Parser.getVersion(rawJson, 4)
            val response = formatSuccessReply(JsonParser.parseString(findRoute(rawJson)), version).toString()
            returnResponse(response)
        } catch (e: Exception) {
            val response = JsonObject()
            response.add("result", JsonNull.INSTANCE)

            val stringWriter = StringWriter()
            try {
                PrintWriter(stringWriter).use { e.printStackTrace(it) }
            } finally {
                try {
                    stringWriter.close()
                } catch (ex: IOException) {
                    ex.printStackTrace()
                }
            }
            response.addProperty("error", (e.message ?: "") + stringWriter)
            newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/json", Parser.gson.toJson(response))
        }

    private fun returnResponse(response: String): NanoHTTPD.Response =
        newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/json", response)

    private fun version(): String = "6"

    /**
     * AnkiDroid has no API-key/permission concept, so permission is always granted, matching the
     * shape of desktop AnkiConnect's response.
     */
    private fun requestPermission(): String {
        val result = JsonObject()
        result.addProperty("permission", "granted")
        // Field name and casing match desktop AnkiConnect ("requireApikey").
        result.addProperty(
            "requireApikey",
            PreferenceManager
                .getDefaultSharedPreferences(context)
                .getBoolean(ApiKey.PREF_REQUIRE_API_KEY, true),
        )
        result.addProperty("version", 6)
        return Parser.gson.toJson(result)
    }

    private fun deckNames(): String = Parser.gson.toJson(deckAPI.deckNames())

    private fun deckNamesAndIds(): String = Parser.gson.toJson(deckAPI.deckNamesAndIds())

    private fun modelNames(): String = Parser.gson.toJson(modelAPI.modelNames())

    private fun modelNamesAndIds(): String = Parser.gson.toJson(modelAPI.modelNamesAndIds(0))

    private fun modelFieldNames(rawJson: JsonObject): String {
        val modelName = Parser.getModelNameFromParam(rawJson)
        if (modelName.isNotEmpty()) {
            val modelId = modelAPI.getModelID(modelName, 0)
            return Parser.gson.toJson(modelAPI.modelFieldNames(modelId))
        }
        val response = JsonObject()
        response.add("result", JsonNull.INSTANCE)
        response.addProperty("error", "model was not found: ")
        return Parser.gson.toJson(response)
    }

    private fun modelStyling(rawJson: JsonObject): String {
        val modelId = requireModelId(Parser.getModelNameFromParam(rawJson))

        val result = JsonObject()
        result.addProperty("css", modelAPI.modelStyling(modelId))
        return Parser.gson.toJson(result)
    }

    private fun updateModelStyling(rawJson: JsonObject): String {
        val modelName = Parser.getModelNameFromModelParam(rawJson)
        val css =
            Parser.getModelCss(rawJson)
                ?: throw Exception("updateModelStyling: model.css is required")

        modelAPI.updateModelStyling(requireModelId(modelName), css)
        return "null"
    }

    private fun modelTemplates(rawJson: JsonObject): String {
        val modelId = requireModelId(Parser.getModelNameFromParam(rawJson))

        val result = JsonObject()
        for ((name, templateInfo) in modelAPI.modelTemplates(modelId)) {
            val template = JsonObject()
            template.addProperty("Front", templateInfo.front)
            template.addProperty("Back", templateInfo.back)
            result.add(name, template)
        }
        return Parser.gson.toJson(result)
    }

    private fun updateModelTemplates(rawJson: JsonObject): String {
        val modelName = Parser.getModelNameFromModelParam(rawJson)
        val templates = Parser.getModelTemplates(rawJson)
        if (templates.isNullOrEmpty()) {
            throw Exception("updateModelTemplates: model.templates is required")
        }

        modelAPI.updateModelTemplates(requireModelId(modelName), templates)
        return "null"
    }

    private fun createModel(rawJson: JsonObject): String {
        val modelName = Parser.getModelNameFromParam(rawJson)
        if (modelName.isEmpty()) {
            throw Exception("createModel: modelName is required")
        }

        val modelId =
            modelAPI.createModel(
                modelName,
                Parser.getInOrderFields(rawJson),
                Parser.getCssParam(rawJson),
                Parser.getIsCloze(rawJson),
                Parser.getCreateModelTemplates(rawJson),
            )
        return Parser.gson.toJson(modelId)
    }

    @Throws(Exception::class)
    private fun requireModelId(modelName: String?): Long {
        if (modelName.isNullOrEmpty()) {
            throw Exception("model was not found: $modelName")
        }
        return try {
            modelAPI.getModelID(modelName, 0)
        } catch (_: Exception) {
            throw Exception("model was not found: $modelName")
        }
    }

    private fun findNotes(rawJson: JsonObject): String = Parser.gson.toJson(integratedAPI.noteAPI.findNotes(Parser.getNoteQuery(rawJson)))

    private fun guiBrowse(rawJson: JsonObject): String {
        val query = Parser.getNoteQuery(rawJson)
        return Parser.gson.toJson(integratedAPI.guiBrowse(query))
    }

    private fun canAddNotes(rawJson: JsonObject): String {
        val notesToTest: ArrayList<NoteRequest> = Parser.getNoteFront(rawJson)
        return Parser.gson.toJson(integratedAPI.canAddNotes(notesToTest))
    }

    private fun canAddNotesWithErrorDetail(rawJson: JsonObject): String {
        val notesToTest: ArrayList<NoteRequest> = Parser.getNoteFront(rawJson)
        return Parser.gsonNoSerialize.toJson(integratedAPI.canAddNotesWithErrorDetail(notesToTest))
    }

    /**
     * Add a new note to Anki. The note can include media files, which will be downloaded.
     * AnkiConnect desktop also supports other formats, but this method only supports downloadable
     * media files.
     */
    private fun addNote(rawJson: JsonObject): String {
        val noteValues = Parser.getNoteValues(rawJson).toMutableMap()

        val mediaRequests: ArrayList<MediaRequest> = Parser.getNoteMediaRequests(rawJson)
        integratedAPI.addMedia(noteValues, mediaRequests)

        return integratedAPI
            .addNote(
                noteValues,
                Parser.getDeckName(rawJson),
                Parser.getModelName(rawJson),
                Parser.getNoteTags(rawJson),
            ).toString()
    }

    private fun updateNoteFields(rawJson: JsonObject): String {
        integratedAPI.updateNoteFields(
            Parser.getUpdateNoteFieldsId(rawJson),
            Parser.getUpdateNoteFieldsFields(rawJson),
            Parser.getNoteMediaRequests(rawJson),
        )
        return "null"
    }

    private fun storeMediaFile(rawJson: JsonObject): String {
        val binaryFile =
            BinaryFile().apply {
                filename = Parser.getMediaFilename(rawJson)
                data = Parser.getMediaData(rawJson)
            }
        return Parser.gson.toJson(integratedAPI.storeMediaFile(binaryFile))
    }

    private fun notesInfo(rawJson: JsonObject): String {
        val noteIds = Parser.getNoteIds(rawJson)
        return Parser.gson.toJson(integratedAPI.noteAPI.notesInfo(noteIds))
    }

    private fun getTags(): String = Parser.gson.toJson(integratedAPI.noteAPI.getTags())

    private fun addTags(rawJson: JsonObject): String {
        val noteIds = Parser.getNoteIds(rawJson)
        if (noteIds.isEmpty()) {
            return "null"
        }
        integratedAPI.noteAPI.addTags(noteIds, Parser.getTagsString(rawJson))
        return "null"
    }

    private fun removeTags(rawJson: JsonObject): String {
        val noteIds = Parser.getNoteIds(rawJson)
        if (noteIds.isEmpty()) {
            return "null"
        }
        integratedAPI.noteAPI.removeTags(noteIds, Parser.getTagsString(rawJson))
        return "null"
    }

    private fun deleteNotes(rawJson: JsonObject): String {
        val noteIds = Parser.getNoteIds(rawJson)
        if (noteIds.isEmpty()) {
            return "null"
        }
        integratedAPI.noteAPI.deleteNotes(noteIds)
        return "null"
    }

    private fun deckStats(rawJson: JsonObject): String {
        val deckName = Parser.getDeckParam(rawJson) ?: throw Exception("deckStats: deck is required")
        return Parser.gson.toJson(deckAPI.deckStats(deckName))
    }

    private fun createDeck(rawJson: JsonObject): String {
        val deckName = Parser.getDeckParam(rawJson) ?: throw Exception("createDeck: deck is required")
        return Parser.gson.toJson(deckAPI.addDeck(deckName))
    }

    private fun findCards(rawJson: JsonObject): String = Parser.gson.toJson(integratedAPI.cardAPI.findCards(Parser.getNoteQuery(rawJson)))

    private fun cardsInfo(rawJson: JsonObject): String = Parser.gson.toJson(integratedAPI.cardAPI.cardsInfo(Parser.getCardIds(rawJson)))

    /**
     * AnkiConnect's `suspend` action, used by Yomitan's "Suspend new cards" setting. Card IDs are
     * the real IDs returned by [findCards].
     */
    private fun suspend(rawJson: JsonObject): String = Parser.gson.toJson(integratedAPI.cardAPI.suspendCards(Parser.getCardIds(rawJson)))

    private fun areSuspended(rawJson: JsonObject): String =
        Parser.gson.toJson(integratedAPI.cardAPI.areSuspended(Parser.getCardIds(rawJson)))

    private fun changeDeck(rawJson: JsonObject): String {
        val cardIds = Parser.getCardIds(rawJson)
        val deckName = Parser.getDeckParam(rawJson) ?: throw Exception("changeDeck: deck is required")
        if (cardIds.isEmpty()) {
            return "null"
        }
        integratedAPI.cardAPI.changeDeck(cardIds, deckName)
        return "null"
    }
}
