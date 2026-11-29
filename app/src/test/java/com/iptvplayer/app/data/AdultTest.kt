package com.iptvplayer.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdultTest {
    @Test
    fun detection() {
        assertTrue(Adult.isAdult(Channel("Kanal", "u", group = "XXX")))
        assertTrue(Adult.isAdult(Channel("Kanal", "u", group = "Canlı • For Adults")))
        assertTrue(Adult.isAdult(Channel("Gece +18", "u")))
        assertTrue(Adult.isAdult(Channel("Kanal", "u", group = "Yetişkin")))
        assertFalse(Adult.isAdult(Channel("TRT 1", "u", group = "Ulusal")))
        assertFalse(Adult.isAdult(Channel("Sexy Beast", "u", group = "Film")))
        assertFalse(Adult.isAdult(Channel("Adulthood (2008)", "u", group = "Dram")))
    }

    @Test
    fun hiddenEverywhereButVault() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        File(ctx.filesDir, "playlists").mkdirs()
        File(ctx.filesDir, "playlists/p1.m3u").writeText(
            "#EXTM3U\n#EXTINF:-1 group-title=\"Ulusal\",TRT 1\nhttp://a/1\n#EXTINF:-1 group-title=\"XXX\",Gizli\nhttp://a/2\n"
        )
        val arr = JSONArray().put(JSONObject().put("id", "p1").put("name", "L").put("source", "http://x").put("updatedAt", 1).put("count", 2))
        ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().putString("playlists", arr.toString()).commit()
        val store = PlaylistStore(ctx)
        val p = store.playlists().single()
        assertEquals(listOf("TRT 1"), store.channels(p).map { it.name })
        assertEquals(listOf("Gizli"), store.adultChannels().map { it.name })
        store.addRecentChannel(Channel("Gizli", "http://a/2", group = "XXX"))
        store.addRecentChannel(Channel("TRT 1", "http://a/1", group = "Ulusal"))
        assertEquals(listOf("TRT 1"), store.recentChannels().map { it.name })
        assertFalse("http://a/2" in store.recent())
        store.setAdultPin("1234")
        assertEquals(Adult.hash("1234"), store.adultPinHash())
        assertFalse(store.adultPinHash() == Adult.hash("0000"))
    }
}
