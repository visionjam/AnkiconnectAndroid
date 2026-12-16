package com.kamwithk.ankiconnectandroid.request_parsers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ParserTest {
    @Test
    fun parsesAction() {
        val request = Parser.parse("{\"action\":\"findNotes\",\"params\":{\"query\":\"deck:Foo\"}}")
        assertEquals("findNotes", Parser.getAction(request))
    }

    @Test
    fun usesVersionFallbackWhenMissing() {
        val request = Parser.parse("{\"action\":\"version\"}")
        assertEquals(4, Parser.getVersion(request, 4))
    }

    @Test
    fun usesProvidedVersion() {
        val request = Parser.parse("{\"action\":\"version\",\"version\":6}")
        assertEquals(6, Parser.getVersion(request, 4))
    }

    @Test
    fun readsNoteQuery() {
        val request = Parser.parse("{\"action\":\"findCards\",\"params\":{\"query\":\"nid:123\"}}")
        assertEquals("nid:123", Parser.getNoteQuery(request))
    }

    @Test
    fun readsCardIds() {
        val request = Parser.parse("{\"action\":\"suspend\",\"params\":{\"cards\":[11,22,33]}}")
        assertEquals(listOf(11L, 22L, 33L), Parser.getCardIds(request))
    }

    @Test
    fun readsNoteIds() {
        val request = Parser.parse("{\"action\":\"notesInfo\",\"params\":{\"notes\":[5,6]}}")
        assertEquals(listOf(5L, 6L), Parser.getNoteIds(request))
    }

    @Test
    fun readsAddNoteFieldsDeckModelAndTags() {
        val json =
            "{\"action\":\"addNote\",\"params\":{\"note\":{" +
                "\"deckName\":\"Deck\",\"modelName\":\"Model\"," +
                "\"fields\":{\"Front\":\"a\"},\"tags\":[\"t1\",\"t2\"]}}}"
        val request = Parser.parse(json)

        assertEquals("Deck", Parser.getDeckName(request))
        assertEquals("Model", Parser.getModelName(request))
        val fields = Parser.getNoteValues(request)
        assertEquals("a", fields["Front"])
        val tags = Parser.getNoteTags(request)
        assertTrue(tags!!.contains("t1"))
        assertTrue(tags.contains("t2"))
    }

    @Test
    fun readsModelNameFromParam() {
        val request = Parser.parse("{\"action\":\"modelFieldNames\",\"params\":{\"modelName\":\"Basic\"}}")
        assertEquals("Basic", Parser.getModelNameFromParam(request))
    }

    @Test
    fun readsMultiActions() {
        val request =
            Parser.parse(
                "{\"action\":\"multi\",\"params\":{\"actions\":[" +
                    "{\"action\":\"version\"},{\"action\":\"deckNames\"}]}}",
            )
        assertEquals(2, Parser.getMultiActions(request).size())
    }

    @Test
    fun readsModelCssAndNameForUpdate() {
        val request =
            Parser.parse(
                "{\"action\":\"updateModelStyling\",\"params\":{\"model\":" +
                    "{\"name\":\"Basic\",\"css\":\".card { color: red; }\"}}}",
            )

        assertEquals("Basic", Parser.getModelNameFromModelParam(request))
        assertEquals(".card { color: red; }", Parser.getModelCss(request))
    }

    @Test
    fun missingModelObjectYieldsNull() {
        val request = Parser.parse("{\"action\":\"updateModelStyling\",\"params\":{}}")

        assertEquals(null, Parser.getModelNameFromModelParam(request))
        assertEquals(null, Parser.getModelCss(request))
        assertEquals(null, Parser.getModelTemplates(request))
    }

    @Test
    fun readsModelTemplates() {
        val request =
            Parser.parse(
                "{\"action\":\"updateModelTemplates\",\"params\":{\"model\":" +
                    "{\"name\":\"Basic\",\"templates\":{\"Card 1\":{\"Front\":\"Q\",\"Back\":\"A\"}}}}}",
            )

        val templates = Parser.getModelTemplates(request)!!
        assertEquals("Q", templates["Card 1"]!!.front)
        assertEquals("A", templates["Card 1"]!!.back)
    }

    @Test
    fun readsTagsAsString() {
        val request = Parser.parse("{\"action\":\"addTags\",\"params\":{\"notes\":[1],\"tags\":\"a b\"}}")
        assertEquals("a b", Parser.getTagsString(request))
    }

    @Test
    fun readsTagsAsArrayToo() {
        val request = Parser.parse("{\"action\":\"addTags\",\"params\":{\"notes\":[1],\"tags\":[\"a\",\"b\"]}}")
        assertEquals("a b", Parser.getTagsString(request))
    }

    @Test
    fun readsDeckParam() {
        val request = Parser.parse("{\"action\":\"deckStats\",\"params\":{\"deck\":\"Default\"}}")
        assertEquals("Default", Parser.getDeckParam(request))
    }

    @Test
    fun readsCreateModelParams() {
        val request =
            Parser.parse(
                "{\"action\":\"createModel\",\"params\":{" +
                    "\"modelName\":\"M\",\"inOrderFields\":[\"Front\",\"Back\"],\"css\":\".card{}\"," +
                    "\"cardTemplates\":[{\"Name\":\"Card 1\",\"Front\":\"{{Front}}\",\"Back\":\"{{Back}}\"}]}}",
            )

        assertEquals("M", Parser.getModelNameFromParam(request))
        assertEquals(listOf("Front", "Back"), Parser.getInOrderFields(request))
        assertEquals(".card{}", Parser.getCssParam(request))
        assertEquals(1, Parser.getCreateModelTemplates(request).size)
        assertEquals("Card 1", Parser.getCreateModelTemplates(request)[0].name)
    }
}
