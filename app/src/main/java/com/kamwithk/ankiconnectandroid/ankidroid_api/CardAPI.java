package com.kamwithk.ankiconnectandroid.ankidroid_api;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import com.ichi2.anki.FlashCardsContract;
import com.ichi2.anki.api.AddContentApi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Implements the card-level AnkiConnect actions against AnkiDroid's content provider.
 *
 * <p>Unlike the older upstream fork, this version uses the real card IDs exposed by the
 * {@code cards} route ({@link FlashCardsContract.Card#_ID}) instead of synthesising
 * {@code noteId << 10 | ord}. The provider's {@code cards} query accepts Anki search syntax and
 * returns the same IDs Anki desktop uses.
 */
public class CardAPI {
    private static final String[] CARD_ID_PROJECTION = {FlashCardsContract.Card._ID};
    private static final String[] CARD_NOTE_PROJECTION = {
        FlashCardsContract.Card.NOTE_ID, FlashCardsContract.Card.CARD_ORD
    };
    private static final String[] CARD_INFO_PROJECTION = {
        FlashCardsContract.Card._ID,
        FlashCardsContract.Card.NOTE_ID,
        FlashCardsContract.Card.CARD_ORD,
        FlashCardsContract.Card.DECK_ID,
        FlashCardsContract.Card.QUESTION,
        FlashCardsContract.Card.ANSWER,
        FlashCardsContract.Card.RAW_QUEUE,
        FlashCardsContract.Card.RAW_DUE,
        FlashCardsContract.Card.INTERVAL,
        FlashCardsContract.Card.RAW_SM2_FACTOR,
        FlashCardsContract.Card.REPS,
        FlashCardsContract.Card.LAPSES,
        FlashCardsContract.Card.RAW_LEFT,
        FlashCardsContract.Card.TYPE
    };

    private final ContentResolver resolver;
    private final NoteAPI noteAPI;
    private final ModelAPI modelAPI;
    private final DeckAPI deckAPI;
    private final AddContentApi api;

    public CardAPI(Context context, NoteAPI noteAPI, ModelAPI modelAPI, DeckAPI deckAPI) {
        this.resolver = context.getContentResolver();
        this.noteAPI = noteAPI;
        this.modelAPI = modelAPI;
        this.deckAPI = deckAPI;
        this.api = new AddContentApi(context);
    }

    /**
     * Returns the real card IDs matching an Anki search query.
     *
     * <p>The provider runs {@code col.findCards(query)} for the {@code cards} route and accepts
     * Anki search syntax (not SQL). Note that the provider renders every matching card even when
     * only {@code _id} is requested, so very broad queries are slower than on desktop.
     */
    public ArrayList<Long> findCards(String query) {
        ArrayList<Long> cardIds = new ArrayList<>();
        try (Cursor cursor =
                resolver.query(FlashCardsContract.Card.CONTENT_URI, CARD_ID_PROJECTION, query, null, null)) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    cardIds.add(cursor.getLong(0));
                }
            }
        }
        return cardIds;
    }

    /**
     * Returns AnkiConnect-shaped card information for the given card IDs.
     *
     * <p>Unknown card IDs are skipped (matching the desktop behaviour of only reporting cards
     * that still exist).
     */
    public ArrayList<CardInfo> cardsInfo(ArrayList<Long> cardIds) throws Exception {
        ArrayList<CardInfo> result = new ArrayList<>();
        if (cardIds.isEmpty()) {
            return result;
        }

        ArrayList<Long> noteIds = new ArrayList<>();
        List<CardRow> rows = new ArrayList<>();
        for (long cardId : cardIds) {
            CardRow row;
            try {
                row = readCardRow(cardId);
            } catch (IllegalArgumentException e) {
                // AnkiDroid throws for an unknown card id; AnkiConnect only reports cards that exist.
                row = null;
            }
            if (row != null) {
                rows.add(row);
                noteIds.add(row.noteId);
            }
        }

        Map<Long, NoteAPI.NoteInfo> notes = new HashMap<>();
        List<NoteAPI.NoteInfo> noteInfos = noteIds.isEmpty() ? null : noteAPI.notesInfo(noteIds);
        if (noteInfos != null) {
            for (NoteAPI.NoteInfo noteInfo : noteInfos) {
                notes.put(noteInfo.getNoteId(), noteInfo);
            }
        }

        Map<Long, String> deckNames = new HashMap<>();
        Map<String, String> modelCss = new HashMap<>();

        for (CardRow row : rows) {
            NoteAPI.NoteInfo noteInfo = notes.get(row.noteId);
            String modelName = noteInfo == null ? null : noteInfo.getModelName();
            Map<String, NoteAPI.NoteInfoField> fields = noteInfo == null ? new HashMap<>() : noteInfo.getFields();

            String deckName = deckNames.get(row.deckId);
            if (deckName == null) {
                try {
                    deckName = api.getDeckName(row.deckId);
                } catch (Exception e) {
                    deckName = null;
                }
                deckNames.put(row.deckId, deckName);
            }

            String css = "";
            if (modelName != null) {
                css = modelCss.get(modelName);
                if (css == null) {
                    try {
                        css = modelAPI.modelStyling(modelAPI.getModelID(modelName, 0));
                    } catch (Exception e) {
                        css = "";
                    }
                    modelCss.put(modelName, css);
                }
            }

            result.add(new CardInfo(
                    row.cardId,
                    row.noteId,
                    row.ord,
                    deckName,
                    modelName,
                    fields,
                    row.question,
                    row.answer,
                    css,
                    row.factor,
                    row.interval,
                    row.type,
                    row.queue,
                    row.due,
                    row.reps,
                    row.lapses,
                    row.left));
        }

        return result;
    }

    /** Suspends every given (real) card ID. Returns true only if every card was suspended. */
    public boolean suspendCards(ArrayList<Long> cardIds) {
        boolean allSuspended = true;
        for (long cardId : cardIds) {
            try {
                CardRef ref = readCardRef(cardId);
                if (ref == null) {
                    allSuspended = false;
                    continue;
                }
                ContentValues values = new ContentValues();
                values.put(FlashCardsContract.ReviewInfo.NOTE_ID, ref.noteId);
                values.put(FlashCardsContract.ReviewInfo.CARD_ORD, ref.ord);
                values.put(FlashCardsContract.ReviewInfo.SUSPEND, 1);
                int updated = resolver.update(FlashCardsContract.ReviewInfo.CONTENT_URI, values, null, null);
                allSuspended = allSuspended && updated > 0;
            } catch (Exception e) {
                allSuspended = false;
            }
        }
        return allSuspended;
    }

    /** Reports whether each given card is suspended (queue {@code -1}). */
    public ArrayList<Boolean> areSuspended(ArrayList<Long> cardIds) {
        ArrayList<Boolean> suspended = new ArrayList<>(cardIds.size());
        for (long cardId : cardIds) {
            boolean isSuspended = false;
            try {
                Uri cardUri = Uri.withAppendedPath(FlashCardsContract.Card.CONTENT_URI, Long.toString(cardId));
                try (Cursor cursor =
                        resolver.query(cardUri, new String[] {FlashCardsContract.Card.RAW_QUEUE}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        isSuspended = cursor.getInt(0) == -1;
                    }
                }
            } catch (Exception e) {
                isSuspended = false;
            }
            suspended.add(isSuspended);
        }
        return suspended;
    }

    /**
     * Moves every given card into {@code deckName}.
     *
     * <p>AnkiDroid only allows card-level updates of {@code DECK_ID} and {@code FLAGS}, and
     * refuses filtered decks.
     */
    public void changeDeck(ArrayList<Long> cardIds, String deckName) throws Exception {
        Long deckId = deckAPI.getDeckID(deckName);
        for (long cardId : cardIds) {
            CardRef ref = readCardRef(cardId);
            if (ref == null) {
                throw new Exception("card was not found: " + cardId);
            }

            ContentValues values = new ContentValues();
            values.put(FlashCardsContract.Card.DECK_ID, deckId);
            int updated = resolver.update(cardUri(ref.noteId, ref.ord), values, null, null);
            if (updated <= 0) {
                throw new Exception("card was not found: " + cardId);
            }
        }
    }

    private CardRow readCardRow(long cardId) {
        Uri cardUri = Uri.withAppendedPath(FlashCardsContract.Card.CONTENT_URI, Long.toString(cardId));
        try (Cursor cursor = resolver.query(cardUri, CARD_INFO_PROJECTION, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                return null;
            }
            CardRow row = new CardRow();
            row.cardId = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card._ID));
            row.noteId = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.NOTE_ID));
            row.ord = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.CARD_ORD));
            row.deckId = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.DECK_ID));
            row.question = cursor.getString(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.QUESTION));
            row.answer = cursor.getString(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.ANSWER));
            row.queue = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.RAW_QUEUE));
            row.due = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.RAW_DUE));
            row.interval = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.INTERVAL));
            row.factor = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.RAW_SM2_FACTOR));
            row.reps = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.REPS));
            row.lapses = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.LAPSES));
            row.left = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.RAW_LEFT));
            row.type = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.TYPE));
            return row;
        }
    }

    private CardRef readCardRef(long cardId) {
        Uri cardUri = Uri.withAppendedPath(FlashCardsContract.Card.CONTENT_URI, Long.toString(cardId));
        try (Cursor cursor = resolver.query(cardUri, CARD_NOTE_PROJECTION, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                return null;
            }
            CardRef ref = new CardRef();
            ref.noteId = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.NOTE_ID));
            ref.ord = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.CARD_ORD));
            return ref;
        }
    }

    private static Uri cardUri(long noteId, int ord) {
        return Uri.withAppendedPath(
                Uri.withAppendedPath(
                        Uri.withAppendedPath(FlashCardsContract.Note.CONTENT_URI, Long.toString(noteId)), "cards"),
                Integer.toString(ord));
    }

    private static class CardRow {
        long cardId;
        long noteId;
        int ord;
        long deckId;
        String question;
        String answer;
        int queue;
        long due;
        long interval;
        int factor;
        int reps;
        int lapses;
        int left;
        int type;
    }

    private static class CardRef {
        long noteId;
        int ord;
    }

    /** AnkiConnect-compatible card information object. Field names are the JSON keys. */
    public static class CardInfo {
        private final long cardId;
        private final long note;
        private final int ord;
        private final int fieldOrder;
        private final String deckName;
        private final String modelName;
        private final Map<String, NoteAPI.NoteInfoField> fields;
        private final String question;
        private final String answer;
        private final String css;
        private final int factor;
        private final long interval;
        private final int type;
        private final int queue;
        private final long due;
        private final int reps;
        private final int lapses;
        private final int left;
        private final long mod = 0;

        public CardInfo(
                long cardId,
                long note,
                int ord,
                String deckName,
                String modelName,
                Map<String, NoteAPI.NoteInfoField> fields,
                String question,
                String answer,
                String css,
                int factor,
                long interval,
                int type,
                int queue,
                long due,
                int reps,
                int lapses,
                int left) {
            this.cardId = cardId;
            this.note = note;
            this.ord = ord;
            this.fieldOrder = ord;
            this.deckName = deckName;
            this.modelName = modelName;
            this.fields = fields;
            this.question = question;
            this.answer = answer;
            this.css = css;
            this.factor = factor;
            this.interval = interval;
            this.type = type;
            this.queue = queue;
            this.due = due;
            this.reps = reps;
            this.lapses = lapses;
            this.left = left;
        }

        public long getCardId() {
            return cardId;
        }

        public long getNote() {
            return note;
        }

        public int getOrd() {
            return ord;
        }
    }
}
