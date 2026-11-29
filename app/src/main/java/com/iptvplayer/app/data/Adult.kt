package com.iptvplayer.app.data

import java.security.MessageDigest

/** Yetişkin içerik algılama ve şifre (PIN) yardımcıları. */
object Adult {
    private val pattern = Regex(
        "(?i)(\\bxxx\\b|\\badults?\\b|for adults|\\+18|18\\+|\\bporn|\\beroti[ck]|yeti[şs]kin|\\bnsfw\\b|\\bplayboy\\b|\\bhustler\\b|\\bbrazzers\\b|\\bpenthouse\\b|\\bredlight\\b|\\bprivate\\s*(tv|gold)\\b)"
    )

    fun isAdult(c: Channel) = pattern.containsMatchIn(c.group) || pattern.containsMatchIn(c.name)

    fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest(("f-iptv:" + pin).toByteArray()).joinToString("") { "%02x".format(it) }
}
