package com.kamwithk.ankiconnectandroid.ankidroid_api;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

/**
 * Guards the JSON shape AnkiConnect clients expect from {@code cardsInfo} and {@code deckStats}.
 * Gson serialises private fields, so renaming a field silently changes the wire format.
 */
public class AnkiConnectJsonShapeTest {

    @Test
    public void cardInfoUsesAnkiConnectKeys() {
        Map<String, NoteAPI.NoteInfoField> fields = new LinkedHashMap<>();
        fields.put("Front", new NoteAPI.NoteInfoField("hello", 0));

        CardAPI.CardInfo info = new CardAPI.CardInfo(
                111L,
                222L,
                0,
                "Default",
                "Basic",
                fields,
                "<b>hello</b>",
                "<i>world</i>",
                ".card{}",
                2500,
                12L,
                2,
                2,
                180L,
                5,
                1,
                0);

        JsonObject json = JsonParser.parseString(new Gson().toJson(info)).getAsJsonObject();

        assertTrue(json.has("cardId"));
        assertTrue(json.has("note"));
        assertTrue(json.has("ord"));
        assertTrue(json.has("fieldOrder"));
        assertTrue(json.has("fields"));
        assertTrue(json.has("question"));
        assertTrue(json.has("answer"));
        assertTrue(json.has("modelName"));
        assertTrue(json.has("deckName"));
        assertTrue(json.has("queue"));
        assertTrue(json.has("due"));
        assertTrue(json.has("interval"));
        assertTrue(json.has("factor"));
        assertTrue(json.has("reps"));
        assertTrue(json.has("lapses"));
        assertTrue(json.has("left"));
        assertFalse("deckId is not part of AnkiConnect's cardsInfo", json.has("deckId"));
    }

    @Test
    public void deckStatsUsesAnkiConnectKeys() {
        DeckAPI.DeckStats stats = new DeckAPI.DeckStats(1L, "Default", 3, 2, 1, 42L);

        JsonObject json = JsonParser.parseString(new Gson().toJson(stats)).getAsJsonObject();

        assertTrue(json.has("deck_id"));
        assertTrue(json.has("name"));
        assertTrue(json.has("new_count"));
        assertTrue(json.has("learn_count"));
        assertTrue(json.has("review_count"));
        assertTrue(json.has("total_in_deck"));
    }
}
