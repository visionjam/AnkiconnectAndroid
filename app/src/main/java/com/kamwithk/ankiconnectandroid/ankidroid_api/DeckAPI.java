package com.kamwithk.ankiconnectandroid.ankidroid_api;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import com.ichi2.anki.FlashCardsContract;
import com.ichi2.anki.api.AddContentApi;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;

public class DeckAPI {
    private static final String[] DECK_STATS_PROJECTION = {
        FlashCardsContract.Deck.DECK_NAME, FlashCardsContract.Deck.DECK_ID, FlashCardsContract.Deck.DECK_COUNTS
    };

    private final AddContentApi api;
    private final ContentResolver resolver;

    public DeckAPI(Context context) {
        api = new AddContentApi(context);
        resolver = context.getContentResolver();
    }

    public String[] deckNames() throws Exception {
        Map<Long, String> decks = api.getDeckList();

        if (decks != null) {
            return decks.values().toArray(new String[0]);
        } else {
            throw new Exception("Couldn't get deck names");
        }
    }

    public Map<String, Long> deckNamesAndIds() throws Exception {
        Map<Long, String> temporary = api.getDeckList();
        Map<String, Long> decks = new HashMap<>();

        if (temporary != null) {
            // Reverse hashmap to get entries of (Name, ID)
            for (Map.Entry<Long, String> entry : temporary.entrySet()) {
                decks.put(entry.getValue(), entry.getKey());
            }

            return decks;
        } else {
            throw new Exception("Couldn't get deck names and IDs");
        }
    }

    public Long getDeckID(String name) throws Exception {
        for (Map.Entry<String, Long> entry : deckNamesAndIds().entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }

        // Can't find deck
        throw new Exception("Couldn't get deck ID");
    }

    /** Creates a deck and returns its ID. AnkiDroid rejects duplicate or invalid names. */
    public Long addDeck(String name) throws Exception {
        Long deckId = api.addNewDeck(name);
        if (deckId == null) {
            throw new Exception("Couldn't create deck: " + name);
        }
        return deckId;
    }

    /**
     * Returns due counts for one deck.
     *
     * <p>AnkiDroid's provider exposes {@link FlashCardsContract.Deck#DECK_COUNTS} as a JSON array
     * in the order {@code [learning, review, new]} (see {@code getDeckCountsFromDueTreeNode} in
     * CardContentProvider.kt). The counts include subdecks, like the deck picker.
     *
     * <p>{@code total_in_deck} is the number of cards Anki reports for the deck. The provider has
     * no direct "count cards in deck" route, so this uses the Anki search {@code deck:"name"} and
     * falls back to the due-count sum when the search returns nothing.
     */
    public DeckStats deckStats(String deckName) throws Exception {
        long deckId = getDeckID(deckName);

        int learning = 0;
        int review = 0;
        int newCount = 0;
        try (Cursor cursor =
                resolver.query(FlashCardsContract.Deck.CONTENT_ALL_URI, DECK_STATS_PROJECTION, null, null, null)) {
            if (cursor == null) {
                throw new Exception("Couldn't get decks");
            }
            int nameIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.Deck.DECK_NAME);
            int countsIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.Deck.DECK_COUNTS);

            while (cursor.moveToNext()) {
                if (!deckName.equalsIgnoreCase(cursor.getString(nameIdx))) {
                    continue;
                }
                String countsJson = cursor.getString(countsIdx);
                if (countsJson == null) {
                    break;
                }
                JSONArray counts = new JSONArray(countsJson);
                learning = counts.optInt(0);
                review = counts.optInt(1);
                newCount = counts.optInt(2);
                break;
            }
        } catch (JSONException e) {
            throw new Exception("Couldn't read deck counts: " + e.getMessage());
        }

        long totalInDeck = countCardsInDeck(deckName);
        if (totalInDeck == 0) {
            totalInDeck = (long) learning + review + newCount;
        }

        return new DeckStats(deckId, deckName, newCount, learning, review, totalInDeck);
    }

    private long countCardsInDeck(String deckName) {
        String escaped = deckName.replace("\\", "\\\\").replace("\"", "\\\"");
        try (Cursor cursor = resolver.query(
                FlashCardsContract.Card.CONTENT_URI,
                new String[] {FlashCardsContract.Card._ID},
                "deck:\"" + escaped + "\"",
                null,
                null)) {
            return cursor == null ? 0 : cursor.getCount();
        } catch (Exception e) {
            return 0;
        }
    }

    /** AnkiConnect-compatible {@code deckStats} payload. Field names are the JSON keys. */
    public static class DeckStats {
        private final long deck_id;
        private final String name;
        private final int new_count;
        private final int learn_count;
        private final int review_count;
        private final long total_in_deck;

        public DeckStats(
                long deck_id, String name, int new_count, int learn_count, int review_count, long total_in_deck) {
            this.deck_id = deck_id;
            this.name = name;
            this.new_count = new_count;
            this.learn_count = learn_count;
            this.review_count = review_count;
            this.total_in_deck = total_in_deck;
        }
    }
}
