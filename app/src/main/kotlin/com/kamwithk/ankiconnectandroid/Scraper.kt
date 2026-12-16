package com.kamwithk.ankiconnectandroid

import android.content.Context
import android.util.Base64
import androidx.preference.PreferenceManager
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

// Regular expressions and method source - https://github.com/jamesnicolas/yomichan-forvo-server
class Scraper(
    private val context: Context,
) {
    private val serverHost = "https://forvo.com"
    private val audioHttpHost = "https://audio00.forvo.com"
    private val defaultForvoLanguage = "ja"

    fun scrape(
        word: String,
        reading: String,
    ): ArrayList<HashMap<String, String>> {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        val forvoLanguage = preferences.getString("forvo_language", defaultForvoLanguage) ?: defaultForvoLanguage

        var audioSources = scrapeWord(word, forvoLanguage)

        // Get similar words audio if exact word isn't found.
        if (audioSources.isEmpty()) {
            audioSources = scrapeWord(reading, forvoLanguage)
        }
        if (audioSources.isEmpty()) {
            audioSources = scrapeSearch(word, forvoLanguage)
        }
        if (audioSources.isEmpty()) {
            audioSources = scrapeSearch(reading, forvoLanguage)
        }

        return audioSources
    }

    private fun scrapeWord(
        word: String,
        language: String,
    ): ArrayList<HashMap<String, String>> {
        val document =
            Jsoup
                .connect("$serverHost/word/${strip(word)}/")
                .timeout(TIMEOUT_MS)
                .get()
        val elements = document.select("#language-container-$language>article>ul>li:not(.li-ad)")

        val audioSources = ArrayList<HashMap<String, String>>()
        for (element in elements) {
            val play = element.selectFirst(".play") ?: continue
            val url = extractUrl(play)

            val userDetails = HashMap<String, String>()
            userDetails["name"] = "Forvo (${extractUsername(element.text())})"
            userDetails["url"] = url
            audioSources.add(userDetails)
        }
        return audioSources
    }

    private fun scrapeSearch(
        input: String,
        language: String,
    ): ArrayList<HashMap<String, String>> {
        val document =
            Jsoup
                .connect("$serverHost/search/${strip(input)}/$language/")
                .timeout(TIMEOUT_MS)
                .get()
        val elements = document.select("ul.word-play-list-icon-size-l>li>.play")

        val audioSources = ArrayList<HashMap<String, String>>()
        for (element in elements) {
            val userDetails = HashMap<String, String>()
            userDetails["name"] = "Forvo Search"
            userDetails["url"] = extractUrl(element)
            audioSources.add(userDetails)
        }
        return audioSources
    }

    // Helper method to get rid of leading/trailing spaces.
    private fun strip(input: String): String = input.replace(Regex("^[ \t]+|[ \t]+$"), "")

    private fun extractUrl(span: Element): String {
        val play = span.attr("onclick")
        val matcher = Pattern.compile("([^',\\(\\)]+)").matcher(play)

        // Go to third occurrence.
        matcher.find()
        matcher.find()
        matcher.find()

        val file = String(Base64.decode(matcher.group(), Base64.DEFAULT), StandardCharsets.UTF_8)
        return "$audioHttpHost/mp3/$file"
    }

    private fun extractUsername(text: String): String {
        val matcher = Pattern.compile("Pronunciation by([^(]+)\\(").matcher(strip(text))
        matcher.find()
        return strip(matcher.group(1) ?: "")
    }

    companion object {
        // Jsoup defaults to 30s per request and scraping can issue up to four requests, so cap each
        // one to keep a slow/unreachable Forvo from holding the radio awake for minutes.
        private const val TIMEOUT_MS = 10_000
    }
}
