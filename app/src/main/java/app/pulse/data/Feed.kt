package app.pulse.data

import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

object Feed {
    fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun parseDuration(s: String?): Long {
        if (s.isNullOrBlank()) return 0
        val t = s.trim()
        return if (t.contains(":")) {
            val parts = t.split(":").map { it.toLongOrNull() ?: 0L }
            parts.fold(0L) { acc, v -> acc * 60 + v } * 1000
        } else (t.toDoubleOrNull()?.toLong() ?: 0L) * 1000
    }

    private val dateFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss z",
        "EEE, d MMM yyyy HH:mm:ss Z", "dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm Z",
    )

    fun parseDate(s: String?): Long {
        if (s.isNullOrBlank()) return 0
        for (f in dateFormats) {
            try { return SimpleDateFormat(f, Locale.US).parse(s.trim())?.time ?: continue } catch (_: Exception) {}
        }
        return 0
    }

    fun stripHtml(s: String): String =
        s.replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ").replace("&amp;", "&")
            .replace("&quot;", "\"").replace("&#39;", "'").replace(Regex("\\s+"), " ").trim()

    /** Parses an RSS podcast feed. Streaming, so large feeds stay cheap. */
    fun parse(feedUrl: String, input: InputStream, maxEpisodes: Int = 150): Pair<Podcast, List<Episode>> {
        val p = XmlPullParserFactory.newInstance().newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(input, null)
        var title = ""; var author = ""; var art: String? = null; var desc = ""
        var inItem = false; var inImage = false
        var iTitle = ""; var iAudio: String? = null; var iDate = 0L; var iDur = 0L; var iDesc = ""; var iGuid = ""
        val raw = mutableListOf<List<Any?>>()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.name) {
                    "item" -> { inItem = true; iTitle = ""; iAudio = null; iDate = 0; iDur = 0; iDesc = ""; iGuid = "" }
                    "image" -> if (!inItem) inImage = true
                    "url" -> { val t = p.nextText(); if (inImage && art == null) art = t.trim() }
                    "title" -> { val t = p.nextText().trim(); if (inItem) iTitle = t else if (title.isEmpty() && !inImage) title = t }
                    "itunes:author" -> { val t = p.nextText().trim(); if (!inItem && author.isEmpty()) author = t }
                    "itunes:image" -> {
                        val h = p.getAttributeValue(null, "href")
                        if (!inItem && art == null && !h.isNullOrBlank()) art = h
                    }
                    "enclosure" -> if (inItem) iAudio = p.getAttributeValue(null, "url")
                    "pubDate" -> { val t = p.nextText(); if (inItem) iDate = parseDate(t) }
                    "itunes:duration" -> { val t = p.nextText(); if (inItem) iDur = parseDuration(t) }
                    "guid" -> { val t = p.nextText(); if (inItem) iGuid = t.trim() }
                    "description" -> { val t = p.nextText(); if (inItem) iDesc = stripHtml(t) else if (desc.isEmpty()) desc = stripHtml(t) }
                }
            } else if (ev == XmlPullParser.END_TAG) {
                if (p.name == "item") {
                    inItem = false
                    val a = iAudio
                    if (!a.isNullOrBlank() && raw.size < maxEpisodes) raw.add(listOf(iTitle, a, iDate, iDur, iDesc, iGuid))
                } else if (p.name == "image") inImage = false
            }
            ev = p.next()
        }
        val podTitle = title.ifBlank { feedUrl }
        val pod = Podcast(feedUrl, podTitle, author, art, desc.take(500))
        val eps = raw.map {
            val a = it[1] as String
            val g = (it[5] as String).ifBlank { a }
            Episode(
                id = "e:" + md5(feedUrl + "|" + g), feedUrl = feedUrl, podcastTitle = podTitle, artUrl = art,
                title = (it[0] as String).ifBlank { "Épisode" }, audioUrl = a, pubDate = it[2] as Long,
                durationMs = it[3] as Long, description = (it[4] as String).take(600),
            )
        }
        return pod to eps
    }

    fun parseSearch(json: String): List<Podcast> {
        val arr = JSONObject(json).optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<Podcast>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val feed = o.optString("feedUrl")
            if (feed.isBlank()) continue
            out.add(
                Podcast(
                    feedUrl = feed, title = o.optString("collectionName", o.optString("trackName", feed)),
                    author = o.optString("artistName"), artUrl = o.optString("artworkUrl600").ifBlank { null },
                    description = o.optString("primaryGenreName"),
                )
            )
        }
        return out
    }
}
