package com.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YoutubeSourceTest {
    @Test
    fun parsesPack() {
        val list = YoutubeSource.parse("""{"v":1,"items":[{"id":"abc123","t":"Hababam Sınıfı","c":"Arzu Film","g":"Yeşilçam","m":95,"v":12000000,"y":"2015","img":"https://i.ytimg.com/vi/abc123/maxresdefault.jpg","d":"Kemal Sunal'lı klasik."}]}""")
        val c = list.single()
        assertEquals("youtube://abc123", c.url)
        assertEquals("Yeşilçam", c.group)
        assertEquals(12000000L, c.views)
        assertEquals("tr", c.language)
        assertTrue(c.isVod)
        assertTrue(c.description!!.startsWith("Kanal: Arzu Film · 1 sa 35 dk"))
    }
}
