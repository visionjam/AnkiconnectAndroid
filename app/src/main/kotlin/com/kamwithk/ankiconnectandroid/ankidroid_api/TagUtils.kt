package com.kamwithk.ankiconnectandroid.ankidroid_api

import java.util.TreeSet

/**
 * Tag helpers shared by the note-tag actions.
 *
 * <p>Anki stores a note's tags as one space-separated string in
 * [com.ichi2.anki.FlashCardsContract.Note.TAGS]. AnkiConnect's `addTags` / `removeTags` take the
 * same space-separated form, so the operations are set unions and differences on that string.
 */
object TagUtils {
    /** Splits a tag string, dropping blank entries and duplicates while keeping first-seen order. */
    fun parseTags(rawTags: String?): LinkedHashSet<String> {
        val tags = LinkedHashSet<String>()
        if (rawTags == null) {
            return tags
        }
        for (tag in rawTags.trim().split(Regex("\\s+"))) {
            if (tag.isNotEmpty()) {
                tags.add(tag)
            }
        }
        return tags
    }

    fun joinTags(tags: Collection<String>): String = tags.joinToString(" ")

    /** Existing tags plus the requested ones, in first-seen order. */
    fun mergeTags(
        existingTags: String,
        addedTags: String,
    ): String {
        val merged = parseTags(existingTags)
        merged.addAll(parseTags(addedTags))
        return joinTags(merged)
    }

    /** Existing tags minus the requested ones, keeping the original order of the rest. */
    fun subtractTags(
        existingTags: String,
        removedTags: String,
    ): String {
        val remaining = parseTags(existingTags)
        remaining.removeAll(parseTags(removedTags))
        return joinTags(remaining)
    }

    /** Every distinct tag, sorted so repeated calls are stable. */
    fun collectSorted(tagStrings: Collection<String?>): TreeSet<String> {
        val allTags = TreeSet<String>()
        for (tagString in tagStrings) {
            allTags.addAll(parseTags(tagString))
        }
        return allTags
    }
}
