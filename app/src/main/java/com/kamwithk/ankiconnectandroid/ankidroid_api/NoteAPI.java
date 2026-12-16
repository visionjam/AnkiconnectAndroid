package com.kamwithk.ankiconnectandroid.ankidroid_api;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.text.TextUtils;
import com.ichi2.anki.FlashCardsContract;
import com.ichi2.anki.api.AddContentApi;
import java.util.*;

public class NoteAPI {
    private Context context;
    private final ContentResolver resolver;
    private final AddContentApi api;

    private static final String[] MODEL_PROJECTION = {FlashCardsContract.Note.MID};
    private static final String[] NOTE_ID_PROJECTION = {FlashCardsContract.Note._ID};
    private static final String[] NOTES_INFO_PROJECTION = {
        FlashCardsContract.Note._ID,
        FlashCardsContract.Note.MID,
        FlashCardsContract.Note.TAGS,
        FlashCardsContract.Note.FLDS
    };
    private static final String[] NOTE_TAGS_PROJECTION = {FlashCardsContract.Note.TAGS};

    public NoteAPI(Context context) {
        this.context = context;
        this.resolver = context.getContentResolver();
        api = new AddContentApi(context);
    }

    static String escapeQueryStr(String s) {
        // first replace: \ -> \\
        // second replace: " -> \"
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /**
     * Add flashcards to AnkiDroid through instant add API
     *
     * @param data Map of (field name, field value) pairs
     */
    public Long addNote(final Map<String, String> data, Long deck_id, Long model_id, Set<String> tags)
            throws Exception {
        String[] allFieldNames = api.getFieldList(model_id);
        if (allFieldNames == null) {
            throw new Exception("Couldn't get fields");
        }

        // Get list in correct order
        String[] fields = new String[allFieldNames.length];

        for (int i = 0; i < allFieldNames.length; i++) {
            fields[i] = data.getOrDefault(allFieldNames[i], "");
        }

        return api.addNote(model_id, deck_id, fields, tags);
    }

    public String[] getNoteFields(long note_id) throws Exception {
        return api.getNote(note_id).getFields();
    }

    public boolean updateNoteFields(long note_id, final Map<String, String> data) throws Exception {
        long modelId = getNoteModelId(note_id);
        String[] allFieldNames = api.getFieldList(modelId);
        if (allFieldNames == null) {
            throw new Exception("Couldn't get fields");
        }

        // Get list in correct order
        String[] fields = new String[data.size()];
        for (int i = 0; i < data.size(); i++) {
            fields[i] = data.get(allFieldNames[i]);
        }

        return api.updateNoteFields(note_id, fields);
    }

    public Long getNoteModelId(long note_id) {
        // Manually queries the note with a specific projection to get the model ID
        // Code copied/pasted from getNote() in AddContentAPI:
        // https://github.com/ankidroid/Anki-Android/blob/1711e56c2b5515ab89c3424b60e60867bb65d492/api/src/main/java/com/ichi2/anki/api/AddContentApi.kt#L244

        Uri noteUri = Uri.withAppendedPath(FlashCardsContract.Note.CONTENT_URI, Long.toString(note_id));
        Cursor cursor = this.resolver.query(noteUri, MODEL_PROJECTION, null, null, null);

        if (cursor == null) {
            return null;
        }
        try {
            if (!cursor.moveToNext()) {
                return null;
            }
            int index = cursor.getColumnIndexOrThrow(FlashCardsContract.Note.MID);
            ;
            return cursor.getLong(index); // mid
        } finally {
            cursor.close();
        }
    }

    /**
     * Reads a note's tags as the single space-separated string AnkiDroid stores.
     *
     * @throws Exception when the note does not exist
     */
    public String getNoteTags(long note_id) throws Exception {
        try (Cursor cursor = resolver.query(noteUri(note_id), NOTE_TAGS_PROJECTION, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                throw new Exception("note was not found: " + note_id);
            }
            String tags = cursor.getString(0);
            return tags == null ? "" : tags;
        }
    }

    /**
     * Replaces a note's tags. The provider only accepts {@code FLDS} and {@code TAGS} on note
     * updates, so this writes exactly one column.
     */
    public void updateNoteTags(long note_id, String tags) throws Exception {
        ContentValues values = new ContentValues();
        values.put(FlashCardsContract.Note.TAGS, tags);

        int updated = resolver.update(noteUri(note_id), values, null, null);
        if (updated <= 0) {
            throw new Exception("note was not found: " + note_id);
        }
    }

    /** Adds tags to each note, keeping the existing ones. */
    public void addTags(ArrayList<Long> noteIds, String tags) throws Exception {
        for (long noteId : noteIds) {
            updateNoteTags(noteId, TagUtils.mergeTags(getNoteTags(noteId), tags));
        }
    }

    /** Removes the given tags from each note; other tags are left untouched. */
    public void removeTags(ArrayList<Long> noteIds, String tags) throws Exception {
        for (long noteId : noteIds) {
            updateNoteTags(noteId, TagUtils.subtractTags(getNoteTags(noteId), tags));
        }
    }

    /** Returns every distinct tag in the collection, sorted. */
    public ArrayList<String> getTags() {
        ArrayList<String> tagStrings = new ArrayList<>();
        try (Cursor cursor =
                resolver.query(FlashCardsContract.Note.CONTENT_URI, NOTE_TAGS_PROJECTION, null, null, null)) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    tagStrings.add(cursor.getString(0));
                }
            }
        }
        return new ArrayList<>(TagUtils.collectSorted(tagStrings));
    }

    /** Deletes notes (and their cards). AnkiDroid removes them for real, not just from a deck. */
    public void deleteNotes(ArrayList<Long> noteIds) throws Exception {
        for (long noteId : noteIds) {
            int deleted = resolver.delete(noteUri(noteId), null, null);
            if (deleted <= 0) {
                throw new Exception("note was not found: " + noteId);
            }
        }
    }

    private static Uri noteUri(long noteId) {
        return Uri.withAppendedPath(FlashCardsContract.Note.CONTENT_URI, Long.toString(noteId));
    }

    public ArrayList<Long> findNotes(String query) {
        ArrayList<Long> noteIds = new ArrayList<>();

        final Cursor cursor =
                this.resolver.query(FlashCardsContract.Note.CONTENT_URI, NOTE_ID_PROJECTION, query, null, null);

        if (cursor != null) {
            if (!cursor.moveToFirst()) {
                return noteIds;
            }
            for (int i = 0; i < cursor.getCount(); i++) {
                long id = cursor.getLong(0);
                noteIds.add(id);
                cursor.moveToNext();
            }
            cursor.close();
        }

        return noteIds;
    }

    static class NoteInfoField {
        private final String value;
        private final int order;

        public NoteInfoField(String value, int order) {
            this.value = value;
            this.order = order;
        }

        public String getValue() {
            return value;
        }

        public int getOrder() {
            return order;
        }
    }

    static class NoteInfo {
        private final long noteId;
        private final String modelName;
        private final List<String> tags;
        private final List<Long> cards;
        private final Map<String, NoteInfoField> fields;

        public NoteInfo(
                long noteId, String modelName, List<String> tags, List<Long> cards, Map<String, NoteInfoField> fields) {
            this.noteId = noteId;
            this.modelName = modelName;
            this.tags = tags;
            this.cards = cards;
            this.fields = fields;
        }

        public long getNoteId() {
            return noteId;
        }

        public String getModelName() {
            return modelName;
        }

        public List<String> getTags() {
            return tags;
        }

        public List<Long> getCards() {
            return cards;
        }

        public Map<String, NoteInfoField> getFields() {
            return fields;
        }
    }

    static class Model {
        private final long modelId;
        private final String modelName;
        private final String[] fieldNames;

        public Model(long modelId, String modelName, String[] fieldNames) {
            this.modelId = modelId;
            this.modelName = modelName;
            this.fieldNames = fieldNames;
        }

        public long getModelId() {
            return modelId;
        }

        public String getModelName() {
            return modelName;
        }

        public String[] getFieldNames() {
            return fieldNames;
        }
    }

    public List<NoteInfo> notesInfo(ArrayList<Long> noteIds) throws Exception {
        List<NoteInfo> notesInfoList = new ArrayList<>();
        String nidQuery = "nid:" + TextUtils.join(",", noteIds);
        Map<Long, Model> cache = new HashMap<>();

        Cursor cursor = this.resolver.query(
                FlashCardsContract.Note.CONTENT_URI, NOTES_INFO_PROJECTION, nidQuery, null, null, null);

        if (cursor == null) {
            return null;
        }

        try (cursor) {
            while (cursor.moveToNext()) {

                int idIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.Note._ID);
                int midIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.Note.MID);
                int tagsIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.Note.TAGS);
                int fldsIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.Note.FLDS);

                long id = cursor.getLong(idIdx);
                long mid = cursor.getLong(midIdx);
                List<String> tags = Arrays.asList(Utility.splitTags(cursor.getString(tagsIdx)));
                String[] fieldValues = Utility.splitFields(cursor.getString(fldsIdx));
                Model model = null;

                if (cache.containsKey(mid)) {
                    model = cache.get(mid);
                } else {
                    String[] fieldNames = api.getFieldList(mid);
                    String modelName = api.getModelName(mid);

                    model = new Model(mid, modelName, fieldNames);
                    cache.put(mid, model);
                }

                Map<String, NoteInfoField> fields = new HashMap<>();
                String[] fieldNames = model.getFieldNames();

                for (int i = 0; i < fieldNames.length; i++) {
                    String fieldName = fieldNames[i];
                    String fieldValue = fieldValues[i];
                    NoteInfoField noteInfoField = new NoteInfoField(fieldValue, i);
                    fields.put(fieldName, noteInfoField);
                }
                // AnkiDroid does not expose real card IDs to third-party apps, so Yomitan
                // gets an empty (but non-null) list. It must not be null: Gson serializes
                // nulls here, which Yomitan rejects.
                NoteInfo noteInfo = new NoteInfo(id, model.getModelName(), tags, Collections.emptyList(), fields);
                notesInfoList.add(noteInfo);
            }
        }
        return notesInfoList;
    }
}
