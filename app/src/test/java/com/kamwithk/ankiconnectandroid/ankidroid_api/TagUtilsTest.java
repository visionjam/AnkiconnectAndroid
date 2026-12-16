package com.kamwithk.ankiconnectandroid.ankidroid_api;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.TreeSet;
import org.junit.Test;

public class TagUtilsTest {

    @Test
    public void parsesSpaceSeparatedTags() {
        assertEquals(
                Arrays.asList("alpha", "beta", "gamma"),
                new java.util.ArrayList<>(TagUtils.parseTags("  alpha beta\tgamma  ")));
    }

    @Test
    public void parseDropsDuplicatesAndBlanks() {
        assertEquals(Arrays.asList("a", "b"), new java.util.ArrayList<>(TagUtils.parseTags("a b a   b ")));
        assertEquals(Collections.emptyList(), new java.util.ArrayList<>(TagUtils.parseTags("   ")));
        assertEquals(Collections.emptyList(), new java.util.ArrayList<>(TagUtils.parseTags(null)));
    }

    @Test
    public void mergeKeepsExistingOrderThenAddsNew() {
        assertEquals("a b c", TagUtils.mergeTags("a b", "b c"));
        assertEquals("a", TagUtils.mergeTags("", "a"));
        assertEquals("a b", TagUtils.mergeTags("a b", ""));
    }

    @Test
    public void subtractRemovesOnlyRequestedTags() {
        assertEquals("a c", TagUtils.subtractTags("a b c", "b"));
        assertEquals("a c", TagUtils.subtractTags("a b c", "b d"));
        assertEquals("", TagUtils.subtractTags("a", "a"));
        assertEquals("a", TagUtils.subtractTags("a", "b"));
    }

    @Test
    public void collectSortedDeduplicatesAndSorts() {
        TreeSet<String> tags = TagUtils.collectSorted(Arrays.asList("b a", null, "", "c b"));
        assertEquals(Arrays.asList("a", "b", "c"), new java.util.ArrayList<>(tags));
    }
}
