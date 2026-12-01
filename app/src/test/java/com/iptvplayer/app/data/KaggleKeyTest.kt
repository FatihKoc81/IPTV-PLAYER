package com.iptvplayer.app.data

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KaggleKeyTest {
    @Test
    fun detectsSwappedKeys() {
        assertTrue(KaggleServer.keyProblem(DubConfig(kaggleUser = "u", kaggleKey = "sk_abc123"))!!.contains("ElevenLabs"))
        assertNull(KaggleServer.keyProblem(DubConfig(kaggleUser = "u", kaggleKey = "0123456789abcdef0123456789abcdef")))
        assertNull(KaggleServer.keyProblem(DubConfig(kaggleUser = "u", kaggleKey = "KGAT_xyz")))
        assertNotNull(KaggleServer.keyProblem(DubConfig(kaggleUser = "u", kaggleKey = "yanlis")))
    }
}
