"""Ücretsiz, yerel ses klonlama motoru: Chatterbox Multilingual (Resemble AI, MIT lisans).

Türkçe destekler, 10-30 sn referans sesle klonlar. Model ilk çalıştırmada
Hugging Face'ten indirilir (~2-3 GB). GPU varsa hızlı, CPU'da yavaş ama çalışır.
Kurulum:  pip install chatterbox-tts
"""
from __future__ import annotations

import hashlib
import json
import os
import threading
import urllib.error
import urllib.request
import wave
from pathlib import Path

_model = None
_lock = threading.Lock()

# ---------------------------------------------------------------- ElevenLabs (isteğe bağlı, sahip isteği 2026-12-01)
# ELEVENLABS_API_KEY varsa: kayıtlı sesinden ElevenLabs'te bir kez "anlık ses klonu" oluşturulur (kimliği saklanır,
# aynı kayıt için tekrar oluşturulmaz) ve satırlar onunla okunur (eleven_multilingual_v2, Türkçe).
# Anahtar geçersiz / kota doldu / hata: bu oturumda ElevenLabs kapatılır, ücretsiz Chatterbox devam eder.
ELEVEN_API = os.environ.get("ELEVENLABS_BASE_URL", "https://api.elevenlabs.io") + "/v1"
ELEVEN_RATE = 24000
_eleven_off = False


def _eleven_key() -> str:
    return "" if _eleven_off else os.environ.get("ELEVENLABS_API_KEY", "").strip()


def _voices_file() -> Path:
    return Path(os.environ.get("F_STUDIO_DATA", ".")) / "eleven_voices.json"


def _eleven_call(method, path, key, data=None, headers=None, timeout=120):
    req = urllib.request.Request(ELEVEN_API + path, data=data, method=method, headers={"xi-api-key": key, **(headers or {})})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def _eleven_voice(reference_wav, key) -> str:
    """Kayıttan ElevenLabs ses klonu (kimlik dosyada saklanır; aynı kayıt = aynı ses)."""
    ref = Path(reference_wav)
    digest = hashlib.sha1(ref.read_bytes()).hexdigest()
    f = _voices_file()
    known = json.loads(f.read_text()) if f.exists() else {}
    if digest in known:
        return known[digest]
    boundary = "----fstudio" + digest[:12]
    body = (("--%s\r\nContent-Disposition: form-data; name=\"name\"\r\n\r\nF-STUDIO %s\r\n" % (boundary, digest[:8])).encode()
            + ("--%s\r\nContent-Disposition: form-data; name=\"files\"; filename=\"ses.wav\"\r\nContent-Type: audio/wav\r\n\r\n" % boundary).encode()
            + ref.read_bytes() + ("\r\n--%s--\r\n" % boundary).encode())
    voice_id = json.loads(_eleven_call("POST", "/voices/add", key, body, {"content-type": "multipart/form-data; boundary=" + boundary}))["voice_id"]
    known[digest] = voice_id
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(known))
    return voice_id


def _eleven_pcm(text: str, reference_wav, exaggeration: float = 0.5):
    """ElevenLabs ile okur; numpy float32 dizi döndürür. Kullanılamıyorsa None (Chatterbox'a geçilir)."""
    global _eleven_off
    key = _eleven_key()
    if not key or not text.strip():
        return None
    try:
        import numpy as np
        voice = _eleven_voice(reference_wav, key)
        payload = {"text": text.strip()[:2500], "model_id": os.environ.get("ELEVENLABS_MODEL", "eleven_multilingual_v2"),
                   "voice_settings": {"stability": 0.45, "similarity_boost": 0.85, "style": max(0.0, min(1.0, (exaggeration - 0.25) / 1.25)),
                                      "use_speaker_boost": True}}
        raw = _eleven_call("POST", "/text-to-speech/%s?output_format=pcm_%d" % (voice, ELEVEN_RATE), key,
                           json.dumps(payload).encode(), {"content-type": "application/json"})
        return np.frombuffer(raw, dtype="<i2").astype(np.float32) / 32768.0
    except urllib.error.HTTPError as e:
        detail = e.read()[:300].decode(errors="replace")
        print("ElevenLabs hatası (HTTP %s), Chatterbox'a geçiliyor: %s" % (e.code, detail), flush=True)
        if e.code in (401, 402, 429) or "quota" in detail.lower() or "voice_limit" in detail.lower():
            _eleven_off = True
        return None
    except Exception as e:  # ağ vb.
        print("ElevenLabs kullanılamadı, Chatterbox'a geçiliyor: %s" % str(e)[:200], flush=True)
        return None


def available() -> tuple[bool, str]:
    if _eleven_key():
        return True, "ElevenLabs etkin (yedek: Chatterbox)."
    try:
        import chatterbox.mtl_tts  # noqa: F401
        return True, "Chatterbox kurulu."
    except Exception as e:  # pragma: no cover
        return False, f"Chatterbox yüklenemedi: {e.__class__.__name__}: {e}"


def _device() -> str:
    import torch
    if torch.cuda.is_available():
        return "cuda"
    if getattr(torch.backends, "mps", None) and torch.backends.mps.is_available():
        return "mps"
    return "cpu"


def _get_model():
    global _model
    with _lock:
        if _model is None:
            from chatterbox.mtl_tts import ChatterboxMultilingualTTS
            _model = ChatterboxMultilingualTTS.from_pretrained(device=_device())
    return _model


def synthesize(text: str, reference_wav: str | Path, out_path: str | Path,
               language: str = "tr", exaggeration: float = 0.5, cfg_weight: float = 0.5) -> Path:
    """exaggeration: duygu/vurgu (0.25 sakin - 1.0 dramatik)
    cfg_weight: tempo/sadakat (düşük = daha yavaş ve tok anlatım, davudi ses için 0.3-0.4 iyi)"""
    pcm = _eleven_pcm(text, reference_wav, exaggeration)
    if pcm is not None:
        out_path = Path(out_path)
        with wave.open(str(out_path), "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(ELEVEN_RATE)
            w.writeframes((pcm * 32767).clip(-32768, 32767).astype("<i2").tobytes())
        return out_path
    ok, msg = available()
    if not ok:
        raise RuntimeError(msg)
    import torchaudio as ta

    text = text.strip()
    if not text:
        raise ValueError("Metin boş.")
    model = _get_model()
    wav = model.generate(
        text,
        language_id=language,
        audio_prompt_path=str(reference_wav),
        exaggeration=exaggeration,
        cfg_weight=cfg_weight,
    )
    out_path = Path(out_path)
    ta.save(str(out_path), wav, model.sr)
    return out_path


def generate_array(text: str, reference_wav: str | Path, language: str = "tr",
                   exaggeration: float = 0.5, cfg_weight: float = 0.5):
    """Dublaj için: diske yazmadan (numpy float32 dizi, örnekleme hızı) döndürür."""
    pcm = _eleven_pcm(text, reference_wav, exaggeration)
    if pcm is not None:
        return pcm, ELEVEN_RATE
    ok, msg = available()
    if not ok:
        raise RuntimeError(msg)
    model = _get_model()
    with _lock:
        wav = model.generate(text.strip(), language_id=language, audio_prompt_path=str(reference_wav),
                             exaggeration=exaggeration, cfg_weight=cfg_weight)
    return wav.squeeze(0).detach().cpu().float().numpy(), model.sr
