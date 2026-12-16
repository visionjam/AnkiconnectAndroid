package com.kamwithk.ankiconnectandroid.ankidroid_api

import android.text.Html
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.regex.Pattern

object Utility {
    private val STYLE_PATTERN = Pattern.compile("(?s)<style.*?>.*?</style>")
    private val SCRIPT_PATTERN = Pattern.compile("(?s)<script.*?>.*?</script>")
    private val TAG_PATTERN = Pattern.compile("<.*?>")
    private val IMG_PATTERN = Pattern.compile("<img src=[\"']?([^\"'>]+)[\"']? ?/?>")
    private val HTML_ENTITIES_PATTERN = Pattern.compile("&#?\\w+;")
    private const val FIELD_SEPARATOR = "\u001f"
    private const val SHA1_ZEROES = "0000000000000000000000000000000000000000"

    // Taken from AnkiDroid.
    fun splitTags(tags: String?): Array<String>? = tags?.trim()?.split(Regex("\\s+"))?.toTypedArray()

    fun splitFields(fields: String?): Array<String>? = fields?.split(FIELD_SEPARATOR)?.toTypedArray()

    fun getFieldChecksum(data: String): Long {
        val strippedData = stripHtmlMedia(data)

        try {
            val digest = MessageDigest.getInstance("SHA1").digest(strippedData.toByteArray(StandardCharsets.UTF_8))
            var result = BigInteger(1, digest).toString(16)
            if (result.length < 40) {
                result = SHA1_ZEROES.substring(0, SHA1_ZEROES.length - result.length) + result
            }
            return result.substring(0, 8).toLong(16)
        } catch (e: Exception) {
            throw IllegalStateException(
                "Error making field checksum with SHA1 algorithm and UTF-8 encoding",
                e,
            )
        }
    }

    private fun stripHtmlMedia(s: String): String {
        val imgMatcher = IMG_PATTERN.matcher(s)
        return stripHtml(imgMatcher.replaceAll(" $1 "))
    }

    private fun stripHtml(s: String): String {
        var strRep = STYLE_PATTERN.matcher(s).replaceAll("")
        strRep = SCRIPT_PATTERN.matcher(strRep).replaceAll("")
        strRep = TAG_PATTERN.matcher(strRep).replaceAll("")
        return entsToTxt(strRep)
    }

    @Suppress("DEPRECATION")
    private fun entsToTxt(html: String): String {
        val htmlReplaced = html.replace("&nbsp;", " ")
        val htmlEntities = HTML_ENTITIES_PATTERN.matcher(htmlReplaced)
        val sb = StringBuffer()
        while (htmlEntities.find()) {
            htmlEntities.appendReplacement(sb, Html.fromHtml(htmlEntities.group()).toString())
        }
        htmlEntities.appendTail(sb)
        return sb.toString()
    }
}
