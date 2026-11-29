package com.iptvplayer.app.data

import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Country(val code: String, val name: String, val flag: String)

/**
 * Hazır canlı TV: iptv-org (github.com/iptv-org/iptv) ülke listeleri.
 * Herkese açık, yasal yayınlar; her ülke ayrı M3U olarak çekilir.
 */
object LiveTv {
    const val PREFIX = "live:"

    /** Sık kullanılanlar önde, Türkçe adlarıyla. */
    val POPULAR = listOf(
        Country("TR", "Türkiye", "🇹🇷"), Country("AZ", "Azerbaycan", "🇦🇿"), Country("DE", "Almanya", "🇩🇪"),
        Country("US", "ABD", "🇺🇸"), Country("GB", "İngiltere", "🇬🇧"), Country("FR", "Fransa", "🇫🇷"),
        Country("NL", "Hollanda", "🇳🇱"), Country("IT", "İtalya", "🇮🇹"), Country("ES", "İspanya", "🇪🇸"),
        Country("RU", "Rusya", "🇷🇺"), Country("SA", "Suudi Arabistan", "🇸🇦"), Country("AE", "BAE", "🇦🇪"),
        Country("CY", "Kıbrıs", "🇨🇾"), Country("GR", "Yunanistan", "🇬🇷"), Country("BG", "Bulgaristan", "🇧🇬"),
        Country("INT", "Uluslararası", "🌐"),
    )

    private val CATEGORY_TR = mapOf(
        "general" to "Genel", "news" to "Haber", "sports" to "Spor", "documentary" to "Belgesel",
        "music" to "Müzik", "kids" to "Çocuk", "animation" to "Çizgi Film", "entertainment" to "Eğlence",
        "movies" to "Film", "series" to "Dizi", "religious" to "Dini", "education" to "Eğitim",
        "business" to "Ekonomi", "culture" to "Kültür", "lifestyle" to "Yaşam", "cooking" to "Yemek",
        "travel" to "Gezi", "comedy" to "Komedi", "classic" to "Klasik", "family" to "Aile",
        "legislative" to "Meclis", "weather" to "Hava Durumu", "science" to "Bilim", "shop" to "Alışveriş",
        "outdoor" to "Doğa", "auto" to "Otomobil", "relax" to "Rahatlama", "public" to "Kamu",
        "undefined" to "Diğer",
    )

    fun categoryTr(group: String): String {
        val first = group.split(';').map { it.trim() }.firstOrNull { it.isNotBlank() && !it.equals("Undefined", true) }
            ?: return "Diğer"
        return CATEGORY_TR[first.lowercase()] ?: first
    }

    fun source(code: String) = PREFIX + code.lowercase()
    fun codeOf(source: String) = source.removePrefix(PREFIX).uppercase(java.util.Locale.forLanguageTag("tr"))

    /** Kategori listesi (ör. "movies" = 7/24 ücretsiz film kanalları). */
    fun categoryUrl(cat: String) = "https://iptv-org.github.io/iptv/categories/$cat.m3u"

    fun playlistUrl(code: String) = "https://iptv-org.github.io/iptv/countries/${code.lowercase()}.m3u"

    /** Ülkenin kanalları: kategoriler Türkçeleştirilir, aynı kanalın yayınları birleştirilir. */
    fun channels(m3u: String): List<Channel> =
        M3uParser.mergeDuplicates(M3uParser.parse(m3u).map { it.copy(group = categoryTr(it.group)) })
            .sortedWith(compareBy({ it.group == "Diğer" }, { it.name.lowercase() }))

    /** Tüm ülkeler (iptv-org API); popülerler başta. */
    fun countries(): List<Country> {
        val arr = JSONArray(get("https://iptv-org.github.io/api/countries.json"))
        val popular = POPULAR.map { it.code }.toSet()
        val rest = (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { Country(it.optString("code"), it.optString("name"), it.optString("flag")) }
            .filter { it.code.isNotBlank() && it.code !in popular }
            .sortedBy { it.name }
        return POPULAR + rest
    }

    fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", PlaylistStore.USER_AGENT)
            if (c.responseCode == 404) throw IOException("Bu ülke için kanal listesi yok.")
            if (c.responseCode !in 200..299) throw IOException("Kanal listesi alınamadı (HTTP ${c.responseCode})")
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }
}
