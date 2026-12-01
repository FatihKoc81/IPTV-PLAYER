"""ElevenLabs katmanı: anahtar yoksa devre dışı, varsa ses bir kez klonlanır, kota dolunca kapanır."""
import io
import json
import os
import tempfile
import unittest
import urllib.error
import wave
from pathlib import Path
from unittest import mock

import tts_engine as te


class ElevenTests(unittest.TestCase):
    def setUp(self):
        te._eleven_off = False
        self.tmp = tempfile.TemporaryDirectory()
        self.ref = Path(self.tmp.name) / "ref.wav"
        self.ref.write_bytes(b"RIFFfake")
        self.env = mock.patch.dict(os.environ, {"ELEVENLABS_API_KEY": "k", "F_STUDIO_DATA": self.tmp.name})
        self.env.start()

    def tearDown(self):
        self.env.stop()
        self.tmp.cleanup()
        te._eleven_off = False

    def test_no_key(self):
        with mock.patch.dict(os.environ, {"ELEVENLABS_API_KEY": ""}):
            self.assertIsNone(te._eleven_pcm("merhaba", self.ref))

    def test_clone_once_and_speak(self):
        calls = []

        def fake(method, path, key, data=None, headers=None, timeout=120):
            calls.append(path)
            if path == "/voices/add":
                return json.dumps({"voice_id": "v1"}).encode()
            return b"\x00\x40" * 100  # 100 örnek

        with mock.patch.object(te, "_eleven_call", fake):
            a = te._eleven_pcm("merhaba", self.ref)
            b = te._eleven_pcm("dünya", self.ref)
            out = te.synthesize("selam", self.ref, Path(self.tmp.name) / "o.wav")
        self.assertEqual(len(a), 100)
        self.assertEqual(calls.count("/voices/add"), 1)
        with wave.open(str(out)) as w:
            self.assertEqual(w.getframerate(), te.ELEVEN_RATE)

    def test_quota_disables(self):
        def fake(method, path, key, data=None, headers=None, timeout=120):
            raise urllib.error.HTTPError("u", 401, "x", {}, io.BytesIO(b'{"detail":{"status":"quota_exceeded"}}'))

        with mock.patch.object(te, "_eleven_call", fake):
            self.assertIsNone(te._eleven_pcm("merhaba", self.ref))
        self.assertTrue(te._eleven_off)
        self.assertEqual(te._eleven_key(), "")


if __name__ == "__main__":
    unittest.main()
