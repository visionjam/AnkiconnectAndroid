package com.kamwithk.ankiconnectandroid.ankidroid_api;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import com.ichi2.anki.FlashCardsContract;
import com.ichi2.anki.api.AddContentApi;
import com.kamwithk.ankiconnectandroid.request_parsers.CreateModelTemplate;
import com.kamwithk.ankiconnectandroid.request_parsers.TemplateRequest;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ModelAPI {
    private final AddContentApi api;
    private final ContentResolver resolver;

    private static final String[] MODEL_CSS_PROJECTION = {FlashCardsContract.Model.CSS};
    private static final String[] TEMPLATE_PROJECTION = {
        FlashCardsContract.CardTemplate.ORD,
        FlashCardsContract.CardTemplate.NAME,
        FlashCardsContract.CardTemplate.QUESTION_FORMAT,
        FlashCardsContract.CardTemplate.ANSWER_FORMAT
    };

    public ModelAPI(Context context) {
        api = new AddContentApi(context);
        resolver = context.getContentResolver();
    }

    public String[] modelNames() throws Exception {
        Map<Long, String> models = api.getModelList(0);

        if (models != null) {
            return models.values().toArray(new String[0]);
        } else {
            throw new Exception("Couldn't get model names");
        }
    }

    public Map<String, Long> modelNamesAndIds(Integer numFields) throws Exception {
        Map<Long, String> temporary = api.getModelList(numFields);
        Map<String, Long> models = new HashMap<>();

        if (temporary != null) {
            // Reverse hashmap to get entries of (Name, ID)
            for (Map.Entry<Long, String> entry : temporary.entrySet()) {
                models.put(entry.getValue(), entry.getKey());
            }

            return models;
        } else {
            throw new Exception("Couldn't get models names and IDs");
        }
    }

    public String[] modelFieldNames(Long model_id) {
        return api.getFieldList(model_id);
    }

    public Long getModelID(String modelName, Integer numFields) throws Exception {
        Map<String, Long> modelList = modelNamesAndIds(numFields);
        for (Map.Entry<String, Long> entry : modelList.entrySet()) {
            if (entry.getKey().equals(modelName)) {
                return entry.getValue(); // first model wins
            }
        }

        // Can't find model
        throw new Exception("Couldn't get model ID");
    }

    /**
     * Returns the CSS shared by every card template of a note type.
     *
     * <p>Backed by {@code models/<mid>} and the {@link FlashCardsContract.Model#CSS} column. The
     * content provider only allows writing this column (no bulk updates), so callers must pass a
     * single model ID.
     */
    public String modelStyling(long modelId) throws Exception {
        Uri modelUri = modelUri(modelId);
        try (Cursor cursor = resolver.query(modelUri, MODEL_CSS_PROJECTION, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                throw new Exception("model was not found: " + modelId);
            }
            String css = cursor.getString(0);
            return css == null ? "" : css;
        }
    }

    /**
     * Replaces the CSS of one note type. Only {@link FlashCardsContract.Model#CSS} is written;
     * adding any other column (notably {@code FIELD_NAMES}) makes AnkiDroid's provider throw.
     */
    public void updateModelStyling(long modelId, String css) throws Exception {
        ContentValues values = new ContentValues();
        values.put(FlashCardsContract.Model.CSS, css);

        int updated = resolver.update(modelUri(modelId), values, null, null);
        if (updated <= 0) {
            throw new Exception("model was not found: " + modelId);
        }
    }

    /**
     * Returns the card templates of a note type keyed by template name, e.g.
     * {@code {"Card 1": {Front, Back}}}.
     */
    public Map<String, TemplateInfo> modelTemplates(long modelId) throws Exception {
        Map<String, TemplateInfo> templates = new LinkedHashMap<>();
        Uri templatesUri = Uri.withAppendedPath(modelUri(modelId), "templates");

        try (Cursor cursor = resolver.query(templatesUri, TEMPLATE_PROJECTION, null, null, null)) {
            if (cursor == null) {
                throw new Exception("model was not found: " + modelId);
            }
            int ordIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.CardTemplate.ORD);
            int nameIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.CardTemplate.NAME);
            int frontIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.CardTemplate.QUESTION_FORMAT);
            int backIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.CardTemplate.ANSWER_FORMAT);

            while (cursor.moveToNext()) {
                String name = cursor.getString(nameIdx);
                templates.put(
                        name,
                        new TemplateInfo(cursor.getInt(ordIdx), cursor.getString(frontIdx), cursor.getString(backIdx)));
            }
        }

        return templates;
    }

    /**
     * Updates the question/answer format of existing card templates, matched by template name.
     *
     * <p>AnkiDroid's provider refuses bulk template updates and refuses {@code MODEL_ID}/{@code ORD}
     * in the values, so each template is written through {@code models/<mid>/templates/<ord>} with
     * only the format columns.
     */
    public void updateModelTemplates(long modelId, Map<String, TemplateRequest> templates) throws Exception {
        if (templates == null || templates.isEmpty()) {
            return;
        }

        Map<String, Integer> ordsByName = new HashMap<>();
        for (Map.Entry<String, TemplateInfo> entry : modelTemplates(modelId).entrySet()) {
            ordsByName.put(entry.getKey(), entry.getValue().getOrd());
        }

        Uri templatesUri = Uri.withAppendedPath(modelUri(modelId), "templates");
        for (Map.Entry<String, TemplateRequest> entry : templates.entrySet()) {
            Integer ord = ordsByName.get(entry.getKey());
            if (ord == null) {
                throw new Exception("card template was not found: " + entry.getKey());
            }

            TemplateRequest template = entry.getValue();
            ContentValues values = new ContentValues();
            if (template.getFront() != null) {
                values.put(FlashCardsContract.CardTemplate.QUESTION_FORMAT, template.getFront());
            }
            if (template.getBack() != null) {
                values.put(FlashCardsContract.CardTemplate.ANSWER_FORMAT, template.getBack());
            }
            if (values.size() == 0) {
                continue;
            }

            Uri templateUri = Uri.withAppendedPath(templatesUri, Integer.toString(ord));
            int updated = resolver.update(templateUri, values, null, null);
            if (updated <= 0) {
                throw new Exception("card template was not found: " + entry.getKey());
            }
        }
    }

    private static Uri modelUri(long modelId) {
        return Uri.withAppendedPath(FlashCardsContract.Model.CONTENT_URI, Long.toString(modelId));
    }

    /**
     * Creates a note type from field names and card templates.
     *
     * <p>AnkiDroid's {@code addNewCustomModel} cannot create cloze note types, so {@code isCloze}
     * is rejected instead of silently creating a normal model.
     */
    public long createModel(
            String modelName, List<String> fieldNames, String css, boolean isCloze, List<CreateModelTemplate> templates)
            throws Exception {
        if (modelNamesAndIds(0).containsKey(modelName)) {
            throw new Exception("model already exists: " + modelName);
        }
        if (isCloze) {
            throw new Exception("createModel: cloze note types are not supported by AnkiDroid's API");
        }
        if (fieldNames.isEmpty()) {
            throw new Exception("createModel: inOrderFields must not be empty");
        }
        if (templates.isEmpty()) {
            throw new Exception("createModel: cardTemplates must not be empty");
        }

        String[] cards = new String[templates.size()];
        String[] qfmt = new String[templates.size()];
        String[] afmt = new String[templates.size()];
        for (int i = 0; i < templates.size(); i++) {
            CreateModelTemplate template = templates.get(i);
            cards[i] = template.getName();
            qfmt[i] = template.getFront();
            afmt[i] = template.getBack();
        }

        Long modelId =
                api.addNewCustomModel(modelName, fieldNames.toArray(new String[0]), cards, qfmt, afmt, css, null, 0);
        if (modelId == null) {
            throw new Exception("Couldn't create model: " + modelName);
        }
        return modelId;
    }

    /** One card template as exposed by AnkiDroid. */
    public static class TemplateInfo {
        private final int ord;
        private final String front;
        private final String back;

        public TemplateInfo(int ord, String front, String back) {
            this.ord = ord;
            this.front = front;
            this.back = back;
        }

        public int getOrd() {
            return ord;
        }

        public String getFront() {
            return front;
        }

        public String getBack() {
            return back;
        }
    }
}
