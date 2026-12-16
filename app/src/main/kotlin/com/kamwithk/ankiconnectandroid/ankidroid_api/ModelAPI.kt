package com.kamwithk.ankiconnectandroid.ankidroid_api

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import com.ichi2.anki.FlashCardsContract
import com.ichi2.anki.api.AddContentApi
import com.kamwithk.ankiconnectandroid.request_parsers.CreateModelTemplate
import com.kamwithk.ankiconnectandroid.request_parsers.TemplateRequest

class ModelAPI(
    context: Context,
) {
    private val api = AddContentApi(context)
    private val resolver = context.contentResolver

    @Throws(Exception::class)
    fun modelNames(): Array<String> {
        val models = api.getModelList(0) ?: throw Exception("Couldn't get model names")
        return models.values.toTypedArray()
    }

    @Throws(Exception::class)
    fun modelNamesAndIds(numFields: Int): Map<String, Long> {
        val temporary = api.getModelList(numFields) ?: throw Exception("Couldn't get models names and IDs")
        val models = HashMap<String, Long>()
        // Reverse the map to get entries of (name, id).
        for ((id, name) in temporary) {
            models[name] = id
        }
        return models
    }

    fun modelFieldNames(modelId: Long): Array<String>? = api.getFieldList(modelId)

    @Throws(Exception::class)
    fun getModelID(
        modelName: String,
        numFields: Int,
    ): Long {
        for ((name, id) in modelNamesAndIds(numFields)) {
            if (name == modelName) {
                return id // first model wins
            }
        }
        throw Exception("Couldn't get model ID")
    }

    /**
     * Returns the CSS shared by every card template of a note type.
     *
     * <p>Backed by `models/<mid>` and the [FlashCardsContract.Model.CSS] column. The content
     * provider only allows writing this column (no bulk updates), so callers must pass a single
     * model ID.
     */
    @Throws(Exception::class)
    fun modelStyling(modelId: Long): String {
        resolver.query(modelUri(modelId), MODEL_CSS_PROJECTION, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                throw Exception("model was not found: $modelId")
            }
            return cursor.getString(0) ?: ""
        }
        throw Exception("model was not found: $modelId")
    }

    /**
     * Replaces the CSS of one note type. Only [FlashCardsContract.Model.CSS] is written; adding any
     * other column (notably `FIELD_NAMES`) makes AnkiDroid's provider throw.
     */
    @Throws(Exception::class)
    fun updateModelStyling(
        modelId: Long,
        css: String,
    ) {
        val values = ContentValues().apply { put(FlashCardsContract.Model.CSS, css) }
        val updated = resolver.update(modelUri(modelId), values, null, null)
        if (updated <= 0) {
            throw Exception("model was not found: $modelId")
        }
    }

    /**
     * Returns the card templates of a note type keyed by template name, e.g.
     * `{"Card 1": {Front, Back}}`.
     */
    @Throws(Exception::class)
    fun modelTemplates(modelId: Long): Map<String, TemplateInfo> {
        val templates = LinkedHashMap<String, TemplateInfo>()
        val templatesUri = Uri.withAppendedPath(modelUri(modelId), "templates")

        resolver.query(templatesUri, TEMPLATE_PROJECTION, null, null, null)?.use { cursor ->
            val ordIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.CardTemplate.ORD)
            val nameIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.CardTemplate.NAME)
            val frontIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.CardTemplate.QUESTION_FORMAT)
            val backIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.CardTemplate.ANSWER_FORMAT)

            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIdx) ?: ""
                templates[name] =
                    TemplateInfo(
                        cursor.getInt(ordIdx),
                        cursor.getString(frontIdx) ?: "",
                        cursor.getString(backIdx) ?: "",
                    )
            }
            return templates
        }
        throw Exception("model was not found: $modelId")
    }

    /**
     * Updates the question/answer format of existing card templates, matched by template name.
     *
     * <p>AnkiDroid's provider refuses bulk template updates and refuses `MODEL_ID`/`ORD` in the
     * values, so each template is written through `models/<mid>/templates/<ord>` with only the
     * format columns.
     */
    @Throws(Exception::class)
    fun updateModelTemplates(
        modelId: Long,
        templates: Map<String, TemplateRequest>?,
    ) {
        if (templates.isNullOrEmpty()) {
            return
        }

        val ordsByName = HashMap<String, Int>()
        for ((name, info) in modelTemplates(modelId)) {
            ordsByName[name] = info.ord
        }

        val templatesUri = Uri.withAppendedPath(modelUri(modelId), "templates")
        for ((name, template) in templates) {
            val ord = ordsByName[name] ?: throw Exception("card template was not found: $name")

            val values = ContentValues()
            if (template.front != null) {
                values.put(FlashCardsContract.CardTemplate.QUESTION_FORMAT, template.front)
            }
            if (template.back != null) {
                values.put(FlashCardsContract.CardTemplate.ANSWER_FORMAT, template.back)
            }
            if (values.size() == 0) {
                continue
            }

            val templateUri = Uri.withAppendedPath(templatesUri, ord.toString())
            val updated = resolver.update(templateUri, values, null, null)
            if (updated <= 0) {
                throw Exception("card template was not found: $name")
            }
        }
    }

    /**
     * Creates a note type from field names and card templates.
     *
     * <p>AnkiDroid's `addNewCustomModel` cannot create cloze note types, so `isCloze` is rejected
     * instead of silently creating a normal model.
     */
    @Throws(Exception::class)
    fun createModel(
        modelName: String,
        fieldNames: List<String>,
        css: String?,
        isCloze: Boolean,
        templates: List<CreateModelTemplate>,
    ): Long {
        if (modelNamesAndIds(0).containsKey(modelName)) {
            throw Exception("model already exists: $modelName")
        }
        if (isCloze) {
            throw Exception("createModel: cloze note types are not supported by AnkiDroid's API")
        }
        if (fieldNames.isEmpty()) {
            throw Exception("createModel: inOrderFields must not be empty")
        }
        if (templates.isEmpty()) {
            throw Exception("createModel: cardTemplates must not be empty")
        }

        val cards = Array(templates.size) { templates[it].name }
        val qfmt = Array(templates.size) { templates[it].front }
        val afmt = Array(templates.size) { templates[it].back }

        val modelId =
            api.addNewCustomModel(
                modelName,
                fieldNames.toTypedArray(),
                cards,
                qfmt,
                afmt,
                css,
                null,
                0,
            ) ?: throw Exception("Couldn't create model: $modelName")
        return modelId
    }

    /** One card template as exposed by AnkiDroid. */
    data class TemplateInfo(
        val ord: Int,
        val front: String,
        val back: String,
    )

    private fun modelUri(modelId: Long): Uri = Uri.withAppendedPath(FlashCardsContract.Model.CONTENT_URI, modelId.toString())

    companion object {
        private val MODEL_CSS_PROJECTION = arrayOf(FlashCardsContract.Model.CSS)
        private val TEMPLATE_PROJECTION =
            arrayOf(
                FlashCardsContract.CardTemplate.ORD,
                FlashCardsContract.CardTemplate.NAME,
                FlashCardsContract.CardTemplate.QUESTION_FORMAT,
                FlashCardsContract.CardTemplate.ANSWER_FORMAT,
            )
    }
}
