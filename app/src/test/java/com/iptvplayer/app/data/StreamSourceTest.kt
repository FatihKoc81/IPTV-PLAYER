package com.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StreamSourceTest {
    @Test
    fun parsesPack() {
        val list = StreamSource.parse("""{"items":[
            {"id":"tm1","pf":"netflix","k":"movie","t":"Film A","y":2021,"g":["Aksiyon","Dram"],"v":7.4,"n":1000,"u":"https://www.netflix.com/title/81000001","p":"https://images.justwatch.com/poster/1/s332/a.jpg"},
            {"id":"ts2","pf":"hbomax","k":"show","t":"Dizi B","u":"https://play.hbomax.com/show/x"},
            {"id":"tm3","pf":"prime","k":"movie","t":"Film P","u":"https://app.primevideo.com/detail?gti=amzn1.dv.gti.1"},
            {"id":"tm4","pf":"disney","k":"movie","t":"Film D","u":"https://www.disneyplus.com/movies/x/1"},
            {"id":"tm5","pf":"mubi","k":"movie","t":"Film M","u":"https://mubi.com/films/x"},
            {"id":"x","pf":"bilinmeyen","t":"C"}]}""")
        assertEquals(5, list.size)
        assertEquals(StreamSource.Platform.MUBI, StreamSource.platformOf(list[4].url))
        assertEquals(20, StreamSource.Platform.values().count { !it.free })
        assertTrue(StreamSource.Platform.FILMZIE.free)
        assertEquals(StreamSource.Platform.values().size, StreamSource.Platform.values().map { it.scheme }.toSet().size)
        assertEquals(StreamSource.Platform.PRIME, StreamSource.platformOf(list[2].url))
        assertEquals("Prime Video", list[2].platforms)
        assertEquals(StreamSource.Platform.DISNEY, StreamSource.platformOf(list[3].url))
        val a = list[0]
        assertEquals(StreamSource.Platform.NETFLIX, StreamSource.platformOf(a.url))
        assertEquals("Netflix", a.platforms)
        assertEquals("Aksiyon", a.group)
        assertTrue(a.isVod)
        assertTrue(a.url.endsWith("|https://www.netflix.com/title/81000001"))
        assertEquals("show", list[1].kind)
        assertEquals(StreamSource.Platform.HBOMAX, StreamSource.platformOf(list[1].url))
    }

    @Test
    fun hboLinks() {
        val id = "17fd1230-1457-4ec2-a5a1-31c5c8ed7708"
        assertEquals("https://play.hbomax.com/movie/$id", StreamSource.links(StreamSource.Platform.HBOMAX, "https://www.hbomax.com/tr/en/movie/$id").first())
        assertEquals("https://play.hbomax.com/show/$id", StreamSource.links(StreamSource.Platform.HBOMAX, "https://www.hbomax.com/tr/en/shows/jasmine/$id").first())
        assertEquals(listOf("https://www.netflix.com/title/1"), StreamSource.links(StreamSource.Platform.NETFLIX, "https://www.netflix.com/title/1"))
    }
}
