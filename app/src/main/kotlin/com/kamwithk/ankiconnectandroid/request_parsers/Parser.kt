package com.kamwithk.ankiconnectandroid.request_parsers

import android.util.Base64
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.lang.reflect.Type

object Parser {
    val gson: Gson = GsonBuilder().setPrettyPrinting().serializeNulls().create()
    val gsonNoSerialize: Gson = GsonBuilder().setPrettyPrinting().create()

    fun parse(rawData: String): JsonObject = JsonParser.parseString(rawData).asJsonObject

    fun getAction(data: JsonObject): String = data.get("action").asString

    fun getVersion(
        data: JsonObject,
        fallback: Int,
    ): Int = if (data.has("version")) data.get("version").asInt else fallback

    fun getDeckName(rawData: JsonObject): String =
        rawData
            .get("params")
            .asJsonObject
            .get("note")
            .asJsonObject
            .get("deckName")
            .asString

    fun getModelName(rawData: JsonObject): String =
        rawData
            .get("params")
            .asJsonObject
            .get("note")
            .asJsonObject
            .get("modelName")
            .asString

    fun getModelNameFromParam(rawData: JsonObject): String =
        rawData
            .get("params")
            .asJsonObject
            .get("modelName")
            .asString

    /**
     * Reads `params.model.name`, the shape used by `updateModelStyling` and
     * `updateModelTemplates`.
     */
    fun getModelNameFromModelParam(rawData: JsonObject): String? {
        val model = getModelObject(rawData) ?: return null
        if (!model.has("name") || model.get("name").isJsonNull) {
            return null
        }
        return model.get("name").asString
    }

    /** Reads `params.model.css` used by `updateModelStyling`. */
    fun getModelCss(rawData: JsonObject): String? {
        val model = getModelObject(rawData) ?: return null
        if (!model.has("css") || model.get("css").isJsonNull) {
            return null
        }
        return model.get("css").asString
    }

    /** Reads `params.model.templates` used by `updateModelTemplates`. */
    fun getModelTemplates(rawData: JsonObject): Map<String, TemplateRequest>? {
        val model = getModelObject(rawData) ?: return null
        if (!model.has("templates") || !model.get("templates").isJsonObject) {
            return null
        }
        val templateType: Type = object : TypeToken<Map<String, TemplateRequest>>() {}.type
        return gson.fromJson(model.get("templates"), templateType)
    }

    private fun getModelObject(rawData: JsonObject): JsonObject? {
        val params = rawData.get("params")?.takeUnless { it.isJsonNull }?.asJsonObject ?: return null
        if (!params.has("model") || !params.get("model").isJsonObject) {
            return null
        }
        return params.get("model").asJsonObject
    }

    /**
     * Reads `params.tags` for `addTags`/`removeTags`. AnkiConnect sends a space-separated string;
     * an array is accepted too because some clients send one.
     */
    fun getTagsString(rawData: JsonObject): String {
        val tags = rawData.get("params").asJsonObject.get("tags")
        if (tags == null || tags.isJsonNull) {
            return ""
        }
        if (tags.isJsonArray) {
            return tags.asJsonArray.joinToString(" ") { it.asString }
        }
        return tags.asString
    }

    fun getNoteValues(rawData: JsonObject): Map<String, String> {
        val fieldType: Type = object : TypeToken<Map<String, String>>() {}.type
        return gson.fromJson(
            rawData
                .get("params")
                .asJsonObject
                .get("note")
                .asJsonObject
                .get("fields"),
            fieldType,
        )
    }

    fun getNoteTags(rawData: JsonObject): Set<String>? {
        val fieldType: Type = object : TypeToken<Set<String>>() {}.type
        return gson.fromJson(
            rawData
                .get("params")
                .asJsonObject
                .get("note")
                .asJsonObject
                .get("tags"),
            fieldType,
        )
    }

    fun getNoteQuery(rawData: JsonObject): String =
        rawData
            .get("params")
            .asJsonObject
            .get("query")
            .asString

    fun getUpdateNoteFieldsId(rawData: JsonObject): Long =
        rawData
            .get("params")
            .asJsonObject
            .get("note")
            .asJsonObject
            .get("id")
            .asLong

    fun getUpdateNoteFieldsFields(rawData: JsonObject): Map<String, String> {
        val fieldType: Type = object : TypeToken<Map<String, String>>() {}.type
        return gson.fromJson(
            rawData
                .get("params")
                .asJsonObject
                .get("note")
                .asJsonObject
                .get("fields"),
            fieldType,
        )
    }

    /**
     * For each key ("audio", "video", "picture"), expect EITHER a list or a singular JSON object.
     * According to the official Anki-Connect docs, these keys should contain a single object or an
     * array of objects.
     */
    fun getNoteMediaRequests(rawData: JsonObject): ArrayList<MediaRequest> {
        val mediaTypes =
            linkedMapOf(
                "audio" to MediaRequest.MediaType.AUDIO,
                "video" to MediaRequest.MediaType.VIDEO,
                "picture" to MediaRequest.MediaType.PICTURE,
            )
        val noteJson =
            rawData
                .get("params")
                .asJsonObject
                .get("note")
                .asJsonObject

        val requestMedias = ArrayList<MediaRequest>()
        for ((key, type) in mediaTypes) {
            val mediaValue: JsonElement = noteJson.get(key) ?: continue
            when {
                mediaValue.isJsonArray -> {
                    for (element in mediaValue.asJsonArray) {
                        requestMedias.add(MediaRequest.fromJson(element, type))
                    }
                }

                mediaValue.isJsonObject -> {
                    requestMedias.add(MediaRequest.fromJson(mediaValue, type))
                }
            }
        }
        return requestMedias
    }

    /** Gets the first field of each note. */
    fun getNoteFront(rawData: JsonObject): ArrayList<NoteRequest> {
        val notes =
            rawData
                .get("params")
                .asJsonObject
                .get("notes")
                .asJsonArray
        val projections = ArrayList<NoteRequest>()
        for (element in notes) {
            projections.add(NoteRequest.fromJson(element))
        }
        return projections
    }

    fun getNoteTrues(rawData: JsonObject): BooleanArray {
        val numNotes =
            rawData
                .get("params")
                .asJsonObject
                .get("notes")
                .asJsonArray
                .size()
        return BooleanArray(numNotes) { true }
    }

    fun getNoteIds(rawData: JsonObject): ArrayList<Long> {
        val noteIds = ArrayList<Long>()
        val jsonNoteIds =
            rawData
                .get("params")
                .asJsonObject
                .get("notes")
                .asJsonArray
        for (noteId in jsonNoteIds) {
            noteIds.add(noteId.asLong)
        }
        return noteIds
    }

    /** Reads the `params.cards` array used by AnkiConnect's `suspend` action. */
    fun getCardIds(rawData: JsonObject): ArrayList<Long> {
        val cardIds = ArrayList<Long>()
        val jsonCardIds =
            rawData
                .get("params")
                .asJsonObject
                .get("cards")
                .asJsonArray
        for (cardId in jsonCardIds) {
            cardIds.add(cardId.asLong)
        }
        return cardIds
    }

    fun getMediaFilename(rawData: JsonObject): String =
        rawData
            .get("params")
            .asJsonObject
            .get("filename")
            .asString

    fun getMediaData(rawData: JsonObject): ByteArray {
        val encoded =
            rawData
                .get("params")
                .asJsonObject
                .get("data")
                .asString
        return Base64.decode(encoded, Base64.DEFAULT)
    }

    fun getMultiActions(rawData: JsonObject): JsonArray =
        rawData
            .get("params")
            .asJsonObject
            .get("actions")
            .asJsonArray

    /** Reads `params.deck` used by `deckStats`, `createDeck` and `changeDeck`. */
    fun getDeckParam(rawData: JsonObject): String? {
        val deck = rawData.get("params").asJsonObject.get("deck")
        if (deck == null || deck.isJsonNull) {
            return null
        }
        return deck.asString
    }

    /** Reads `params.inOrderFields` used by `createModel`. */
    fun getInOrderFields(rawData: JsonObject): ArrayList<String> {
        val fields = ArrayList<String>()
        val inOrderFields = rawData.get("params").asJsonObject.get("inOrderFields")
        if (inOrderFields == null || !inOrderFields.isJsonArray) {
            return fields
        }
        for (field in inOrderFields.asJsonArray) {
            fields.add(field.asString)
        }
        return fields
    }

    /** Reads `params.css` used by `createModel`; may be absent. */
    fun getCssParam(rawData: JsonObject): String? {
        val css = rawData.get("params").asJsonObject.get("css")
        if (css == null || css.isJsonNull) {
            return null
        }
        return css.asString
    }

    /** Reads `params.isCloze` used by `createModel`; defaults to false. */
    fun getIsCloze(rawData: JsonObject): Boolean {
        val isCloze = rawData.get("params").asJsonObject.get("isCloze")
        return isCloze != null && !isCloze.isJsonNull && isCloze.asBoolean
    }

    /** Reads `params.cardTemplates` used by `createModel`. */
    fun getCreateModelTemplates(rawData: JsonObject): ArrayList<CreateModelTemplate> {
        val templates = ArrayList<CreateModelTemplate>()
        val cardTemplates = rawData.get("params").asJsonObject.get("cardTemplates")
        if (cardTemplates == null || !cardTemplates.isJsonArray) {
            return templates
        }
        for (element in cardTemplates.asJsonArray) {
            val template = element.asJsonObject
            templates.add(
                CreateModelTemplate(
                    if (template.has("Name")) template.get("Name").asString else "Card 1",
                    if (template.has("Front")) template.get("Front").asString else "",
                    if (template.has("Back")) template.get("Back").asString else "",
                ),
            )
        }
        return templates
    }
}
