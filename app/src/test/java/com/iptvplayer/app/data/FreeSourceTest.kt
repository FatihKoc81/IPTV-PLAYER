package com.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreeSourceTest {
    @Test
    fun parsesPack() {
        val list = FreeSource.parse("""{"img":"https://image.tmdb.org/t/p/","items":[{"id":12345,"t":"Hell House LLC","o":null,"y":2015,"d":"Belgesel ekibi...","p":"/a.jpg","b":"/b.jpg","v":6.4,"n":900,"pop":12.1,"l":"en","g":["Korku","Gerilim"],"w":{"FOUND TV":"ads","Filmzie":"free"}}]}""")
        val c = list.single()
        assertEquals("free://12345", c.url)
        assertEquals("Korku", c.group)
        assertEquals(2015, c.year)
        assertEquals("https://image.tmdb.org/t/p/w342/a.jpg", c.logo)
        assertTrue(c.isVod)
        assertTrue(FreeSource.isFree(c.url))
        assertTrue(c.description!!.startsWith("Ücretsiz izle: FOUND TV (reklamlı), Filmzie"))
        assertEquals("https://www.themoviedb.org/movie/12345/watch?locale=TR", FreeSource.watchPage(c))
    }

    @Test
    fun parsesSeriesPack() {
        val s = FreeSource.parse("""{"items":[{"id":777,"t":"Uzak Şehir","y":2024,"v":7.2,"n":40,"l":"tr","g":["Dram"],"w":{"puhutv":"ads"}}]}""",
            FreeSource.TV_SCHEME).single()
        assertEquals("free-tv://777", s.url)
        assertEquals("show", s.kind)
        assertTrue(s.isVod && FreeSource.isFree(s.url))
        assertTrue(s.description!!.startsWith("Ücretsiz izle: puhutv (reklamlı)"))
        assertEquals("https://www.themoviedb.org/tv/777/watch?locale=TR", FreeSource.watchPage(s))
    }
}
