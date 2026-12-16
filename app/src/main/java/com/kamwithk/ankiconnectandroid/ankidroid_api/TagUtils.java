package com.kamwithk.ankiconnectandroid.ankidroid_api;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * Tag helpers shared by the note-tag actions.
 *
 * <p>Anki stores a note's tags as one space-separated string in
 * {@link com.ichi2.anki.FlashCardsContract.Note#TAGS}. AnkiConnect's {@code addTags} /
 * {@code removeTags} take the same space-separated form, so the operations are set unions and
 * differences on that string.
 */
public final class TagUtils {
    private TagUtils() {}

    /** Splits a tag string, dropping blank entries and duplicates while keeping first-seen order. */
    public static LinkedHashSet<String> parseTags(String rawTags) {
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        if (rawTags == null) {
            return tags;
        }
        for (String tag : rawTags.trim().split("\\s+")) {
            if (!tag.isEmpty()) {
                tags.add(tag);
            }
        }
        return tags;
    }

    public static String joinTags(Collection<String> tags) {
        return String.join(" ", tags);
    }

    /** Existing tags plus the requested ones, in first-seen order. */
    public static String mergeTags(String existingTags, String addedTags) {
        LinkedHashSet<String> merged = parseTags(existingTags);
        merged.addAll(parseTags(addedTags));
        return joinTags(merged);
    }

    /** Existing tags minus the requested ones, keeping the original order of the rest. */
    public static String subtractTags(String existingTags, String removedTags) {
        Set<String> remaining = parseTags(existingTags);
        remaining.removeAll(parseTags(removedTags));
        return joinTags(remaining);
    }

    /** Every distinct tag, sorted so repeated calls are stable. */
    public static TreeSet<String> collectSorted(Collection<String> tagStrings) {
        TreeSet<String> allTags = new TreeSet<>();
        for (String tagString : tagStrings) {
            allTags.addAll(parseTags(tagString));
        }
        return allTags;
    }
}
