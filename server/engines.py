"""Gerçek modeller (Colab GPU): faster-whisper (yazıya dökme), NLLB-200 (çeviri), Chatterbox (klon ses)."""
from __future__ import annotations

import threading
from pathlib import Path

import numpy as np

import tts_engine
from dubber import SR, resample

# Whisper dil kodu -> NLLB dil kodu
NLLB = {
    "en": "eng_Latn", "de": "deu_Latn", "fr": "fra_Latn", "es": "spa_Latn", "it": "ita_Latn",
    "pt": "por_Latn", "nl": "nld_Latn", "pl": "pol_Latn", "ru": "rus_Cyrl", "uk": "ukr_Cyrl",
    "ar": "arb_Arab", "fa": "pes_Arab", "hi": "hin_Deva", "ja": "jpn_Jpan", "ko": "kor_Hang",
    "zh": "zho_Hans", "sv": "swe_Latn", "da": "dan_Latn", "no": "nob_Latn", "fi": "fin_Latn",
    "el": "ell_Grek", "ro": "ron_Latn", "hu": "hun_Latn", "cs": "ces_Latn", "bg": "bul_Cyrl",
    "sr": "srp_Cyrl", "hr": "hrv_Latn", "az": "azj_Latn", "ka": "kat_Geor", "he": "heb_Hebr",
    "id": "ind_Latn", "th": "tha_Thai", "vi": "vie_Latn", "ku": "kmr_Latn",
}


class RealEngines:
    def __init__(self):
        self._whisper = None
        self._nllb = None
        self._lock = threading.Lock()

    def _device(self):
        import torch
        return "cuda" if torch.cuda.is_available() else "cpu"

    def transcribe(self, audio16k, language):
        from faster_whisper import WhisperModel
        with self._lock:
            if self._whisper is None:
                dev = self._device()
                ct = "float16" if dev == "cuda" else "int8"
                try:
                    self._whisper = WhisperModel("large-v3-turbo", device=dev, compute_type=ct)
                except Exception:
                    self._whisper = WhisperModel("medium", device=dev, compute_type=ct)
        segs, info = self._whisper.transcribe(audio16k, language=language, vad_filter=True, beam_size=5,
                                              condition_on_previous_text=False)
        return info.language, [(s.start, s.end, s.text.strip()) for s in segs]

    def translate(self, texts, src):
        code = NLLB.get(src)
        if code is None:
            raise ValueError(f"'{src}' dilinden çeviri desteklenmiyor.")
        from transformers import AutoModelForSeq2SeqLM, AutoTokenizer
        with self._lock:
            if self._nllb is None:
                name = "facebook/nllb-200-distilled-600M"
                tok = AutoTokenizer.from_pretrained(name)
                model = AutoModelForSeq2SeqLM.from_pretrained(name).to(self._device())
                if self._device() == "cuda":
                    model = model.half()
                self._nllb = (tok, model)
        tok, model = self._nllb
        tok.src_lang = code
        out = []
        for i in range(0, len(texts), 16):
            batch = tok(texts[i:i + 16], return_tensors="pt", padding=True, truncation=True, max_length=256).to(model.device)
            gen = model.generate(**batch, forced_bos_token_id=tok.convert_tokens_to_ids("tur_Latn"),
                                 max_new_tokens=256, num_beams=4)
            out += tok.batch_decode(gen, skip_special_tokens=True)
        return out

    def speak(self, text: str, reference: Path) -> np.ndarray:
        wav, sr = tts_engine.generate_array(text, reference, "tr", exaggeration=0.5, cfg_weight=0.5)
        return resample(wav.astype(np.float32), sr, SR)
