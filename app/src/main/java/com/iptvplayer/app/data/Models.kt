package com.iptvplayer.app.data

data class Channel(
    val name: String,
    val url: String,
    val logo: String? = null,
    val group: String = M3uParser.NO_GROUP,
    val tvgId: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
    /** Aynı kanalın yedek yayın adresleri (ilki açılmazsa sırayla denenir). */
    val alternatives: List<String> = emptyList(),
) {
    val allUrls: List<String> get() = listOf(url) + alternatives
}

data class Playlist(
    val id: String,
    val name: String,
    /** http(s) adresi ya da content:// dosya adresi */
    val source: String,
    val updatedAt: Long,
    val channelCount: Int,
)
