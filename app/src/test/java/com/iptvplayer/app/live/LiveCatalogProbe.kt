package com.iptvplayer.app.live

import com.iptvplayer.app.data.ArchiveSource
import com.iptvplayer.app.data.M3uParser
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveCatalogProbe {
    @Test
    fun probe() {
        Assume.assumeTrue(System.getenv("LIVE_PROBE") != null)
        val films = M3uParser.parse(ArchiveSource.buildM3u(maxItems = 25000))
        println("FILMS ${films.size}")
        films.groupingBy { it.group }.eachCount().entries.sortedByDescending { it.value }.forEach { println("  G ${it.key}: ${it.value}") }
        println("  desc ${films.count { it.description != null }}  lang ${films.groupingBy { it.language }.eachCount()}")
        films.take(5).forEach { println("  F ${it.name} | ${it.group} | ${it.year} | ${it.views}") }
        val series = M3uParser.parse(ArchiveSource.buildM3u(maxItems = 20, series = true))
        println("SERIES ${series.size}")
        series.take(8).forEach { println("  S ${it.name} | ${it.group} | ${it.url}") }
        val eps = ArchiveSource.episodes(series.first().url.removePrefix(ArchiveSource.SERIES_SCHEME), series.first().name)
        println("EPS ${eps.size}"); eps.take(4).forEach { println("  E ${it.name} | ${it.group}") }
        films.take(8).forEach { f -> println("RESOLVE ${f.url} -> " + runCatching { ArchiveSource.resolve(f.url) }.getOrElse { "HATA " + it }) }
    }
}
