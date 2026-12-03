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
            {"id":"x","pf":"bilinmeyen","t":"C"}]}""")
        assertEquals(2, list.size)
        val a = list[0]
        assertEquals(StreamSource.Platform.NETFLIX, StreamSource.platformOf(a.url))
        assertEquals("Netflix", a.platforms)
        assertEquals("Aksiyon", a.group)
        assertTrue(a.isVod)
        assertTrue(a.url.endsWith("|https://www.netflix.com/title/81000001"))
        assertEquals("show", list[1].kind)
        assertEquals(StreamSource.Platform.HBOMAX, StreamSource.platformOf(list[1].url))
    }
}
