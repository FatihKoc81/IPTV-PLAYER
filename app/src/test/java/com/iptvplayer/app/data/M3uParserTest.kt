package com.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M3uParserTest {

    @Test
    fun parsesStandardEntries() {
        val text = """
            #EXTM3U x-tvg-url="http://epg.example/guide.xml"
            #EXTINF:-1 tvg-id="trt1.tr" tvg-name="TRT 1" tvg-logo="http://logo/trt1.png" group-title="Ulusal",TRT 1 HD
            http://stream.example/trt1.m3u8
            #EXTINF:-1 tvg-logo="" group-title="Haber, Gündem",Haber Kanalı
            #EXTVLCOPT:http-user-agent=MyAgent
            #EXTVLCOPT:http-referrer=http://ref.example/
            https://stream.example/haber.m3u8
        """.trimIndent()
        val list = M3uParser.parse(text)
        assertEquals(2, list.size)
        assertEquals("TRT 1 HD", list[0].name)
        assertEquals("Ulusal", list[0].group)
        assertEquals("http://logo/trt1.png", list[0].logo)
        assertEquals("trt1.tr", list[0].tvgId)
        assertEquals("Haber, Gündem", list[1].group)
        assertNull(list[1].logo)
        assertEquals("MyAgent", list[1].userAgent)
        assertEquals("http://ref.example/", list[1].referrer)
        assertNull(list[0].userAgent)
    }

    @Test
    fun parsesKodiHeadersAndExtGrp() {
        val text = "﻿#EXTM3U\r\n#EXTINF:-1,Kanal\r\n#EXTGRP:Spor\r\nhttp://a/b.ts|User-Agent=UA1&Referer=http://r/\r\n"
        val ch = M3uParser.parse(text).single()
        assertEquals("http://a/b.ts", ch.url)
        assertEquals("Spor", ch.group)
        assertEquals("UA1", ch.userAgent)
        assertEquals("http://r/", ch.referrer)
    }

    @Test
    fun plainUrlListWithoutExtinf() {
        val list = M3uParser.parse("http://x/one.m3u8\nhttp://x/live/two\n")
        assertEquals(listOf("one.m3u8", "two"), list.map { it.name })
        assertEquals(M3uParser.NO_GROUP, list[0].group)
    }

    @Test
    fun fallsBackToTvgNameWhenTitleEmpty() {
        val ch = M3uParser.parse("#EXTINF:-1 tvg-name=\"İsim\",\nhttp://x/1").single()
        assertEquals("İsim", ch.name)
    }

    @Test
    fun liveTvMergesQualitiesAndTranslatesCategories() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="TRT1.tr@SD" tvg-logo="http://l/trt1.png" group-title="General",TRT 1 (720p)
            http://a/trt1_720.m3u8
            #EXTINF:-1 tvg-id="TRT1.tr@HD" tvg-logo="" group-title="General",TRT 1 (1080p)
            http://a/trt1_1080.m3u8
            #EXTINF:-1 tvg-id="HaberX.tr@SD" group-title="News;General",Haber X [Not 24/7]
            http://a/haber.m3u8
            #EXTINF:-1 tvg-id="" group-title="Undefined",Yerel Kanal (480p) [Geo-blocked]
            http://a/yerel.m3u8
        """.trimIndent()
        val ch = LiveTv.channels(m3u)
        assertEquals(3, ch.size)
        val trt = ch.first { it.name == "TRT 1" }
        assertEquals("Genel", trt.group)
        assertEquals("http://a/trt1_720.m3u8", trt.url)
        assertEquals(listOf("http://a/trt1_1080.m3u8"), trt.alternatives)
        assertEquals("http://l/trt1.png", trt.logo)
        assertEquals("Haber", ch.first { it.name == "Haber X" }.group)
        assertEquals("Diğer", ch.last().group)
        assertEquals("Yerel Kanal", ch.last().name)
    }
}
