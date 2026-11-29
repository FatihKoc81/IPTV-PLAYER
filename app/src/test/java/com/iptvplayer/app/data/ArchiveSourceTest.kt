package com.iptvplayer.app.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) // gerçek org.json için
@Config(sdk = [34])
class ArchiveSourceTest {

    @Test
    fun docsBecomeParsableM3u() {
        val docs = JSONArray(
            """[
              {"identifier":"night_of_the_living_dead","title":"Night of the Living Dead","year":1968,"collection":["SciFi_Horror","feature_films"]},
              {"identifier":"his_girl_friday","title":"His Girl Friday, 1940","year":"1940","collection":"comedy_films"},
              {"identifier":"x_no_year","title":"","collection":["moviesandfilms"]},
              {"identifier":"night_of_the_living_dead","title":"dup"}
            ]"""
        )
        val sb = StringBuilder("#EXTM3U\n")
        val n = ArchiveSource.appendDocs(docs, sb, HashSet(), 100)
        assertEquals(3, n)
        val ch = M3uParser.parse(sb.toString())
        assertEquals(3, ch.size)
        assertEquals("Night of the Living Dead (1968)", ch[0].name)
        assertEquals("Bilim Kurgu & Korku", ch[0].group)
        assertEquals("archive://night_of_the_living_dead", ch[0].url)
        assertEquals("https://archive.org/services/img/night_of_the_living_dead", ch[0].logo)
        assertEquals("His Girl Friday  1940 (1940)", ch[1].name)
        assertEquals("Komedi", ch[1].group)
        assertEquals("x_no_year", ch[2].name)
        assertEquals("Klasik Filmler", ch[2].group)
    }

    @Test
    fun picksLargestH264Mp4() {
        val json = """{"result":[
            {"name":"film.ogv","format":"Ogg Video","size":"900000000"},
            {"name":"film_512kb.mp4","format":"h.264","size":"300000000"},
            {"name":"film.mp4","format":"h.264 IA","size":"700000000"},
            {"name":"film.gif","format":"Animated GIF","size":"100"}
        ]}"""
        val url = ArchiveSource.pickFile("my film", json)
        assertEquals("https://archive.org/download/my%20film/film.mp4", url)
        assertTrue(ArchiveSource.isArchive("archive://abc"))
    }
}
