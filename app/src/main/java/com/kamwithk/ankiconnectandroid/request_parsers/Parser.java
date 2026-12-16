package com.kamwithk.ankiconnectandroid.request_parsers;

import android.util.Base64;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

public class Parser {
    public static Gson gson =
            new GsonBuilder().setPrettyPrinting().serializeNulls().create();
    public static Gson gsonNoSerialize = new GsonBuilder().setPrettyPrinting().create();

    public static JsonObject parse(String raw_data) {
        return JsonParser.parseString(raw_data).getAsJsonObject();
    }

    public static String get_action(JsonObject data) {
        return data.get("action").getAsString();
    }

    public static int get_version(JsonObject data, int fallback) {
        if (data.has("version")) {
            return data.get("version").getAsInt();
        }
        return fallback;
    }

    public static String getDeckName(JsonObject raw_data) {
        return raw_data.get("params")
                .getAsJsonObject()
                .get("note")
                .getAsJsonObject()
                .get("deckName")
                .getAsString();
    }

    public static String getModelName(JsonObject raw_data) {
        return raw_data.get("params")
                .getAsJsonObject()
                .get("note")
                .getAsJsonObject()
                .get("modelName")
                .getAsString();
    }

    public static String getModelNameFromParam(JsonObject raw_data) {
        return raw_data.get("params").getAsJsonObject().get("modelName").getAsString();
    }

    /**
     * Reads {@code params.model.name}, the shape used by {@code updateModelStyling} and
     * {@code updateModelTemplates}.
     */
    public static String getModelNameFromModelParam(JsonObject raw_data) {
        JsonObject model = getModelObject(raw_data);
        if (model == null || !model.has("name") || model.get("name").isJsonNull()) {
            return null;
        }
        return model.get("name").getAsString();
    }

    /** Reads {@code params.model.css} used by {@code updateModelStyling}. */
    public static String getModelCss(JsonObject raw_data) {
        JsonObject model = getModelObject(raw_data);
        if (model == null || !model.has("css") || model.get("css").isJsonNull()) {
            return null;
        }
        return model.get("css").getAsString();
    }

    /** Reads {@code params.model.templates} used by {@code updateModelTemplates}. */
    public static Map<String, TemplateRequest> getModelTemplates(JsonObject raw_data) {
        JsonObject model = getModelObject(raw_data);
        if (model == null || !model.has("templates") || !model.get("templates").isJsonObject()) {
            return null;
        }
        Type templateType = new TypeToken<Map<String, TemplateRequest>>() {}.getType();
        return gson.fromJson(model.get("templates"), templateType);
    }

    private static JsonObject getModelObject(JsonObject raw_data) {
        JsonObject params =
                raw_data.get("params") == null ? null : raw_data.get("params").getAsJsonObject();
        if (params == null || !params.has("model") || !params.get("model").isJsonObject()) {
            return null;
        }
        return params.get("model").getAsJsonObject();
    }

    /**
     * Reads {@code params.tags} for {@code addTags}/{@code removeTags}. AnkiConnect sends a
     * space-separated string; an array is accepted too because some clients send one.
     */
    public static String getTagsString(JsonObject raw_data) {
        JsonElement tags = raw_data.get("params").getAsJsonObject().get("tags");
        if (tags == null || tags.isJsonNull()) {
            return "";
        }
        if (tags.isJsonArray()) {
            StringBuilder joined = new StringBuilder();
            for (JsonElement tag : tags.getAsJsonArray()) {
                if (joined.length() > 0) {
                    joined.append(' ');
                }
                joined.append(tag.getAsString());
            }
            return joined.toString();
        }
        return tags.getAsString();
    }

    public static Map<String, String> getNoteValues(JsonObject raw_data) {
        Type fieldType = new TypeToken<Map<String, String>>() {}.getType();
        return gson.fromJson(
                raw_data.get("params")
                        .getAsJsonObject()
                        .get("note")
                        .getAsJsonObject()
                        .get("fields"),
                fieldType);
    }

    public static Set<String> getNoteTags(JsonObject raw_data) {
        Type fieldType = new TypeToken<Set<String>>() {}.getType();
        return gson.fromJson(
                raw_data.get("params")
                        .getAsJsonObject()
                        .get("note")
                        .getAsJsonObject()
                        .get("tags"),
                fieldType);
    }

    public static String getNoteQuery(JsonObject raw_data) {
        return raw_data.get("params").getAsJsonObject().get("query").getAsString();
    }

    public static long getUpdateNoteFieldsId(JsonObject raw_data) {
        return raw_data.get("params")
                .getAsJsonObject()
                .get("note")
                .getAsJsonObject()
                .get("id")
                .getAsLong();
    }

    public static Map<String, String> getUpdateNoteFieldsFields(JsonObject raw_data) {
        Type fieldType = new TypeToken<Map<String, String>>() {}.getType();
        return gson.fromJson(
                raw_data.get("params")
                        .getAsJsonObject()
                        .get("note")
                        .getAsJsonObject()
                        .get("fields"),
                fieldType);
    }

    /**
     * For each key ("audio", "video", "picture"), expect EITHER a list or singular json object!
     * According to the official Anki-Connect docs:
     * > If you choose to include [audio, video, picture keys], they should contain a single object
     * > or an array of objects
     */
    public static ArrayList<MediaRequest> getNoteMediaRequests(JsonObject raw_data) {
        Map<String, MediaRequest.MediaType> media_types = Map.of(
                "audio", MediaRequest.MediaType.AUDIO,
                "video", MediaRequest.MediaType.VIDEO,
                "picture", MediaRequest.MediaType.PICTURE);
        JsonObject note_json =
                raw_data.get("params").getAsJsonObject().get("note").getAsJsonObject();

        ArrayList<MediaRequest> request_medias = new ArrayList<>();
        for (Map.Entry<String, MediaRequest.MediaType> entry : media_types.entrySet()) {
            JsonElement media_value = note_json.get(entry.getKey());
            if (media_value == null) {
                continue;
            }
            if (media_value.isJsonArray()) {
                for (JsonElement media_element : media_value.getAsJsonArray()) {
                    JsonObject media_object = media_element.getAsJsonObject();
                    MediaRequest requestMedia = MediaRequest.fromJson(media_object, entry.getValue());
                    request_medias.add(requestMedia);
                }
            } else if (media_value.isJsonObject()) {
                JsonObject media_object = media_value.getAsJsonObject();
                MediaRequest requestMedia = MediaRequest.fromJson(media_object, entry.getValue());
                request_medias.add(requestMedia);
            }
        }
        return request_medias;
    }

    /**
     * Gets the first field of the note
     */
    public static ArrayList<NoteRequest> getNoteFront(JsonObject raw_data) {
        JsonArray notes = raw_data.get("params").getAsJsonObject().get("notes").getAsJsonArray();
        ArrayList<NoteRequest> projections = new ArrayList<>();

        for (JsonElement jsonElement : notes) {
            projections.add(NoteRequest.fromJson(jsonElement));
        }

        return projections;
    }

    public static boolean[] getNoteTrues(JsonObject raw_data) {
        int num_notes = raw_data.get("params")
                .getAsJsonObject()
                .get("notes")
                .getAsJsonArray()
                .size();
        boolean[] array = new boolean[num_notes];
        Arrays.fill(array, true);

        return array;
    }

    public static ArrayList<Long> getNoteIds(JsonObject raw_data) {
        ArrayList<Long> noteIds = new ArrayList<>();
        JsonArray jsonNoteIds =
                raw_data.get("params").getAsJsonObject().get("notes").getAsJsonArray();
        for (JsonElement noteId : jsonNoteIds) {
            noteIds.add(noteId.getAsLong());
        }
        return noteIds;
    }

    /** Reads the {@code params.cards} array used by AnkiConnect's {@code suspend} action. */
    public static ArrayList<Long> getCardIds(JsonObject raw_data) {
        ArrayList<Long> cardIds = new ArrayList<>();
        JsonArray jsonCardIds =
                raw_data.get("params").getAsJsonObject().get("cards").getAsJsonArray();
        for (JsonElement cardId : jsonCardIds) {
            cardIds.add(cardId.getAsLong());
        }
        return cardIds;
    }

    public static String getMediaFilename(JsonObject raw_data) {
        return raw_data.get("params").getAsJsonObject().get("filename").getAsString();
    }

    public static byte[] getMediaData(JsonObject raw_data) {
        String encoded = raw_data.get("params").getAsJsonObject().get("data").getAsString();
        return Base64.decode(encoded, Base64.DEFAULT);
    }

    public static JsonArray getMultiActions(JsonObject raw_data) {
        return raw_data.get("params").getAsJsonObject().get("actions").getAsJsonArray();
    }

    /** Reads {@code params.deck} used by {@code deckStats}, {@code createDeck} and {@code changeDeck}. */
    public static String getDeckParam(JsonObject raw_data) {
        JsonElement deck = raw_data.get("params").getAsJsonObject().get("deck");
        if (deck == null || deck.isJsonNull()) {
            return null;
        }
        return deck.getAsString();
    }

    /** Reads {@code params.inOrderFields} used by {@code createModel}. */
    public static ArrayList<String> getInOrderFields(JsonObject raw_data) {
        ArrayList<String> fields = new ArrayList<>();
        JsonElement inOrderFields = raw_data.get("params").getAsJsonObject().get("inOrderFields");
        if (inOrderFields == null || !inOrderFields.isJsonArray()) {
            return fields;
        }
        for (JsonElement field : inOrderFields.getAsJsonArray()) {
            fields.add(field.getAsString());
        }
        return fields;
    }

    /** Reads {@code params.css} used by {@code createModel}; may be absent. */
    public static String getCssParam(JsonObject raw_data) {
        JsonElement css = raw_data.get("params").getAsJsonObject().get("css");
        if (css == null || css.isJsonNull()) {
            return null;
        }
        return css.getAsString();
    }

    /** Reads {@code params.isCloze} used by {@code createModel}; defaults to false. */
    public static boolean getIsCloze(JsonObject raw_data) {
        JsonElement isCloze = raw_data.get("params").getAsJsonObject().get("isCloze");
        return isCloze != null && !isCloze.isJsonNull() && isCloze.getAsBoolean();
    }

    /** Reads {@code params.cardTemplates} used by {@code createModel}. */
    public static ArrayList<CreateModelTemplate> getCreateModelTemplates(JsonObject raw_data) {
        ArrayList<CreateModelTemplate> templates = new ArrayList<>();
        JsonElement cardTemplates = raw_data.get("params").getAsJsonObject().get("cardTemplates");
        if (cardTemplates == null || !cardTemplates.isJsonArray()) {
            return templates;
        }
        for (JsonElement element : cardTemplates.getAsJsonArray()) {
            JsonObject template = element.getAsJsonObject();
            templates.add(new CreateModelTemplate(
                    template.has("Name") ? template.get("Name").getAsString() : "Card 1",
                    template.has("Front") ? template.get("Front").getAsString() : "",
                    template.has("Back") ? template.get("Back").getAsString() : ""));
        }
        return templates;
    }
}
