package app.pulse

import app.pulse.data.Feed
import org.junit.Assert.*
import org.junit.Test

class FeedTest {
    private val rss = """<?xml version="1.0"?>
<rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" version="2.0"><channel>
<title>Mon Podcast</title><description><![CDATA[<p>Super &amp; podcast</p>]]></description>
<itunes:author>Alice</itunes:author><itunes:image href="https://x.test/cover.jpg"/>
<image><url>https://x.test/other.png</url><title>img title</title></image>
<item><title>Épisode 2</title><enclosure url="https://x.test/2.mp3" type="audio/mpeg"/>
<pubDate>Mon, 02 Mar 2026 10:00:00 +0000</pubDate><itunes:duration>01:02:03</itunes:duration><guid>g2</guid>
<description><![CDATA[<b>Deux</b>]]></description></item>
<item><title>Épisode 1</title><enclosure url="https://x.test/1.mp3" type="audio/mpeg"/>
<pubDate>Mon, 01 Mar 2026 10:00:00 GMT</pubDate><itunes:duration>754</itunes:duration></item>
<item><title>Sans audio</title></item>
</channel></rss>"""

    @Test fun parsesChannelAndEpisodes() {
        val (pod, eps) = Feed.parse("https://x.test/feed", rss.byteInputStream())
        assertEquals("Mon Podcast", pod.title)
        assertEquals("Alice", pod.author)
        assertEquals("https://x.test/cover.jpg", pod.artUrl)
        assertEquals("Super & podcast", pod.description)
        assertEquals(2, eps.size)
        assertEquals("Épisode 2", eps[0].title)
        assertEquals("https://x.test/2.mp3", eps[0].audioUrl)
        assertEquals((3600 + 120 + 3) * 1000L, eps[0].durationMs)
        assertEquals(754_000L, eps[1].durationMs)
        assertTrue(eps[0].pubDate > eps[1].pubDate)
        assertEquals("Deux", eps[0].description)
        assertNotEquals(eps[0].id, eps[1].id)
        assertTrue(eps[0].id.startsWith("e:"))
    }

    @Test fun parsesItunesSearch() {
        val json = """{"resultCount":2,"results":[
          {"collectionName":"A","artistName":"X","feedUrl":"https://a.test/f","artworkUrl600":"https://a.test/i.jpg"},
          {"collectionName":"NoFeed","artistName":"Y"}]}"""
        val r = Feed.parseSearch(json)
        assertEquals(1, r.size)
        assertEquals("A", r[0].title)
    }

    @Test fun durations() {
        assertEquals(90_000L, Feed.parseDuration("1:30"))
        assertEquals(0L, Feed.parseDuration(null))
        assertEquals(61_000L, Feed.parseDuration("61"))
    }
}
