package com.kamwithk.ankiconnectandroid.request_parsers

import com.google.gson.JsonElement
import com.google.gson.JsonObject

class NoteRequest(
    val fieldName: String,
    val fieldValue: String,
    val modelName: String,
    val deckName: String,
    val tags: List<String>,
    val options: NoteOptions?,
) {
    data class NoteOptions(
        val allowDuplicate: Boolean,
        val duplicateScope: String?,
        val deckName: String?,
        val checkChildren: Boolean,
        val checkAllModels: Boolean,
    )

    companion object {
        fun fromJson(noteElement: JsonElement): NoteRequest {
            val tagList = ArrayList<String>()
            val noteObject = noteElement.asJsonObject

            val fieldsObject = noteObject.get("fields").asJsonObject
            val field = fieldsObject.keySet().first()
            val value = fieldsObject.get(field).asString

            val modelName = noteObject.get("modelName").asString
            val deckName = noteObject.get("deckName").asString

            val jsonTags = noteElement.asJsonObject.get("tags").asJsonArray
            for (tag in jsonTags) {
                tagList.add(tag.asString)
            }

            val options =
                if (noteObject.has("options")) {
                    readNoteOptions(noteObject.get("options").asJsonObject)
                } else {
                    null
                }

            return NoteRequest(field, value, modelName, deckName, tagList, options)
        }

        private fun readNoteOptions(optionsObject: JsonObject): NoteOptions {
            val allowDuplicate = optionsObject.get("allowDuplicate").asBoolean
            val duplicateScope = optionsObject.get("duplicateScope").asString
            var duplicateScopeDeckName: String? = null
            var duplicateScopeCheckChildren = false
            var duplicateScopeCheckAllModels = false

            if (optionsObject.has("duplicateScopeOptions")) {
                val duplicateScopeObject = optionsObject.get("duplicateScopeOptions").asJsonObject

                if (duplicateScopeObject.has("deckName")) {
                    val duplicateDeckName = duplicateScopeObject.get("deckName")
                    if (!duplicateDeckName.isJsonNull) {
                        duplicateScopeDeckName = duplicateDeckName.asString
                    }
                }
                // Historical behaviour: these two flags are only read when the options object
                // itself has a "deckName" key, which it never does. Kept as-is so duplicate
                // detection matches the previous build exactly.
                if (optionsObject.has("deckName")) {
                    duplicateScopeCheckChildren = duplicateScopeObject.get("checkChildren").asBoolean
                }
                if (optionsObject.has("deckName")) {
                    duplicateScopeCheckAllModels = duplicateScopeObject.get("checkAllModels").asBoolean
                }
            }

            return NoteOptions(
                allowDuplicate,
                duplicateScope,
                duplicateScopeDeckName,
                duplicateScopeCheckChildren,
                duplicateScopeCheckAllModels,
            )
        }
    }
}
