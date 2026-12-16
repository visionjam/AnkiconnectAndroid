package com.kamwithk.ankiconnectandroid.request_parsers

import com.google.gson.annotations.SerializedName

/**
 * One card template from AnkiConnect's `updateModelTemplates` action.
 *
 * <p>AnkiConnect sends `{"Front": "...", "Back": "..."}` keyed by the template name (for example
 * `"Card 1"`). The serialized names match the JSON keys so Gson can deserialize them directly.
 */
class TemplateRequest(
    @SerializedName("Front") val front: String?,
    @SerializedName("Back") val back: String?,
)
