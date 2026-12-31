package dev.bot3.player

import dev.bot3.player.data.SessionCache
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.data.xtream.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class PlaybackTest {
    private val account = XtreamCredentials("https://panel.invalid/", "demo", "sample")

    @Test fun panelIdsAndExtensions() {
        val episode = Json.decodeFromString<Episode>("""{"episode_id":471,"id":"9","container_extension":" .MKV "}""")
        assertEquals("471", episode.playbackId)
        assertEquals("https://panel.invalid/series/demo/sample/471.mkv",
            XtreamUrls.seriesEpisode(account, episode.playbackId!!, episode.containerExtension))
        assertEquals("43", Episode(id = "43").playbackId)
        assertEquals("77", Episode(streamId = "77").playbackId)
        assertNull(Episode(id = "0").playbackId)
    }

    @Test fun escapedPathAndFallback() {
        assertEquals("https://panel.invalid/series/a%2Fb/c%23d/23.mp4",
            XtreamUrls.seriesEpisode(account.copy(username = "a/b", password = "c#d"), "23", ""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun seriesIsNotAnEpisode() {
        XtreamUrls.forTarget(account, PlaybackTarget(ContentType.SERIES, "88", "test", seriesId = 88))
    }

    @Test fun liveAndMoviePaths() {
        assertEquals("https://panel.invalid/live/demo/sample/2.m3u8", XtreamUrls.live(account, 2))
        assertEquals("https://panel.invalid/movie/demo/sample/42.mkv", XtreamUrls.vod(account, 42, "mkv"))
    }

    private fun request(code: Int, range: String? = null, other: Boolean = false, retryCode: Int = 206) {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(code))
            server.enqueue(MockResponse().setResponseCode(retryCode).setBody("demo"))
            val url = server.url("/series/demo/sample/471.mp4")
            val client = OkHttpClient.Builder().addInterceptor(EpisodeRequest(url.toString())).build()
            val builder = Request.Builder().url(if (other) server.url("/live/segment.ts") else url)
            if (range != null) builder.header("Range", range)
            val retry = code == 406 && !other
            client.newCall(builder.build()).execute().use {
                assertEquals(if (retry) retryCode else code, it.code)
                if (retry) assertEquals("demo", it.body!!.string())
            }
            assertEquals(if (retry) 2 else 1, server.requestCount)
            val first = server.takeRequest()
            if (!other) assertEquals("*/*", first.getHeader("Accept"))
            if (retry) {
                val second = server.takeRequest()
                assertEquals(first.path, second.path)
                assertEquals(range ?: "bytes=0-", second.getHeader("Range"))
                assertTrue(second.getHeader("Accept")!!.contains("video/*"))
            }
        }
    }

    @Test fun retry406() = request(406)
    @Test fun seekPreserved() = request(406, "bytes=120-")
    @Test fun permanent406Stops() = request(406, retryCode = 406)
    @Test fun noAuthRetry() = request(403)
    @Test fun unrelatedRequest() = request(406, other = true)
    @Test fun firstSuccess() = request(200)

    @Test fun singleLoadPerSection() = runBlocking {
        val cache = SessionCache<ContentType, List<String>>()
        var calls = 0
        coroutineScope {
            repeat(4) {
                ContentType.entries.forEach { type ->
                    launch { cache.get(type) { calls++; delay(5); emptyList() } }
                }
            }
        }
        assertEquals(3, calls)
        val fresh = SessionCache<ContentType, List<String>>()
        fresh.get(ContentType.LIVE) { calls++; emptyList() }
        assertEquals(4, calls)
    }

    @Test fun failedLoadCanRetry() = runBlocking {
        val cache = SessionCache<Int, String>()
        assertTrue(runCatching { cache.get(1) { error("offline") } }.isFailure)
        assertEquals("ok", cache.get(1) { "ok" })
    }

    @Test fun categoryLookupReusesResultsForLargeCatalogues() = runBlocking {
        val rows = List(50000) { index ->
            dev.bot3.player.data.BrowseItem(index, "Item $index", "", (index % 100).toString(), ContentType.VOD, index)
        }
        val catalogue = dev.bot3.player.data.Catalogue(rows)
        assertSame(rows, catalogue.inCategory(null))
        val group = catalogue.inCategory("17")
        assertEquals(500, group.size)
        repeat(1000) { assertSame(group, catalogue.inCategory("17")) }
        assertTrue(catalogue.inCategory("missing").isEmpty())
        assertEquals(49999, catalogue.matching("item 49999").single().id)
    }
}
