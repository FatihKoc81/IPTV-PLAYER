"""Sunucu testleri (GPU/model yok): python -m unittest test_server  (server/ klasöründe)."""
import io
import os
import sys
import tempfile
import unittest
import wave
from pathlib import Path

import numpy as np

os.environ["F_STUDIO_FAKE_ENGINES"] = "1"
os.environ["F_STUDIO_PASS"] = "gizli123"
os.environ["F_STUDIO_DATA"] = tempfile.mkdtemp()
sys.path.insert(0, str(Path(__file__).parent))

from fastapi.testclient import TestClient  # noqa: E402

import app as server  # noqa: E402
import tts_engine  # noqa: E402

H = {"X-Api-Key": "gizli123"}


def tone(seconds=12.0, sr=24000):
    t = np.arange(int(seconds * sr)) / sr
    x = (0.3 * np.sin(2 * np.pi * 180 * t) * (1 + 0.5 * np.sin(2 * np.pi * 3 * t))).astype(np.float32)
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes((x * 32767).astype("<i2").tobytes())
    return buf.getvalue()


class ServerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.c = TestClient(server.app)

    def test_password_required(self):
        self.assertEqual(self.c.get("/api/voices").status_code, 401)
        self.assertEqual(self.c.get("/api/voices", headers=H).status_code, 200)

    def test_tts_with_profile(self):
        r = self.c.post("/api/voices", json={"name": "Test Ses", "consent": True}, headers=H)
        self.assertEqual(r.status_code, 200, r.text)
        slug = r.json()["slug"]
        r = self.c.post(f"/api/voices/{slug}/samples?ext=wav&note=deneme", content=tone(), headers=H)
        self.assertEqual(r.status_code, 200, r.text)
        self.assertIsNotNone(r.json()["reference_id"])
        orig = tts_engine.generate_array
        tts_engine.generate_array = lambda text, ref, lang, **kw: (np.zeros(24000, np.float32), 24000)
        try:
            r = self.c.post("/api/tts", json={"text": "Merhaba dünya", "voice": slug}, headers=H)
        finally:
            tts_engine.generate_array = orig
        self.assertEqual(r.status_code, 200, r.text)
        self.assertEqual(r.headers["content-type"], "audio/wav")
        with wave.open(io.BytesIO(r.content)) as w:
            self.assertEqual((w.getframerate(), w.getnframes()), (24000, 24000))

    def test_tts_errors(self):
        self.assertEqual(self.c.post("/api/tts", json={"text": " ", "voice": "x"}, headers=H).status_code, 400)
        self.assertEqual(self.c.post("/api/tts", json={"text": "a", "voice": "yok"}, headers=H).status_code, 404)

    def test_health_reports_idle(self):
        r = self.c.get("/api/health", headers=H)
        self.assertEqual(r.status_code, 200)
        self.assertIn("idle_min", r.json())


if __name__ == "__main__":
    unittest.main()
