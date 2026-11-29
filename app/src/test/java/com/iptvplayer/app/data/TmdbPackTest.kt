package com.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TmdbPackTest {
    @Test
    fun enrichFilm() {
        val pack = TmdbPack.parse("""{"v":1,"img":"https://image.tmdb.org/t/p/","items":{
            "his_girl_friday":{"id":3085,"t":"Cuma Kızı","p":"/p.jpg","b":"/b.jpg","v":7.4,"n":900,"g":["Komedi","Romantik"],"y":1940,"d":"Chicago’da bir gazete editörü..."},
            "az_oylu":{"t":"Az","p":null,"b":null,"v":9.0,"n":1,"g":[],"y":null}}}""")
        val c = TmdbPack.enrich(Channel(name = "His Girl Friday (1940)", url = "archive://his_girl_friday", group = "Klasik Filmler"), pack)
        assertEquals("Cuma Kızı", c.name)
        assertEquals("His Girl Friday (1940)", c.originalName)
        assertEquals("https://image.tmdb.org/t/p/w342/p.jpg", c.logo)
        assertEquals("https://image.tmdb.org/t/p/w1280/b.jpg", c.backdrop)
        assertEquals(7.4, c.score!!, 0.01)
        assertEquals("Komedi", c.group)
        assertEquals("Chicago’da bir gazete editörü...", c.description)
        val z = TmdbPack.enrich(Channel(name = "Az", url = "archive://az_oylu", logo = "eski.jpg"), pack)
        assertEquals("eski.jpg", z.logo)
        assertNull(z.score) // 3'ten az oyla puan gösterilmez
        val series = TmdbPack.enrich(Channel(name = "Dizi", url = "archive-series://his_girl_friday", group = "1950'ler"), pack)
        assertEquals("1950'ler", series.group)
    }
}
