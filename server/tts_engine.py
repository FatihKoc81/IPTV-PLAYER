"""Ücretsiz, yerel ses klonlama motoru: Chatterbox Multilingual (Resemble AI, MIT lisans).

Türkçe destekler, 10-30 sn referans sesle klonlar. Model ilk çalıştırmada
Hugging Face'ten indirilir (~2-3 GB). GPU varsa hızlı, CPU'da yavaş ama çalışır.
Kurulum:  pip install chatterbox-tts
"""
from __future__ import annotations

import threading
from pathlib import Path

_model = None
_lock = threading.Lock()


def available() -> tuple[bool, str]:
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
    ok, msg = available()
    if not ok:
        raise RuntimeError(msg)
    model = _get_model()
    with _lock:
        wav = model.generate(text.strip(), language_id=language, audio_prompt_path=str(reference_wav),
                             exaggeration=exaggeration, cfg_weight=cfg_weight)
    return wav.squeeze(0).detach().cpu().float().numpy(), model.sr
