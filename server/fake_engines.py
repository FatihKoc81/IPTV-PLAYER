"""Test için sahte motorlar: GPU/model olmadan dublaj hattını uçtan uca dener."""
import numpy as np

from dubber import SR


class FakeEngines:
    def transcribe(self, audio16k, language):
        dur = len(audio16k) / 16000
        segs, t = [], 1.0
        while t + 2 < dur:
            segs.append((t, t + 2.0, f"sentence at {t:.0f}"))
            t += 5.0
        return "en", segs

    def translate(self, texts, src):
        return [f"cümle {t}" for t in texts]

    def speak(self, text, reference):
        n = int(SR * (1.0 + 0.05 * len(text)))  # uzun metin -> uzun ses (hızlandırmayı da dener)
        return (0.3 * np.sin(2 * np.pi * 440 * np.arange(n) / SR)).astype(np.float32)
