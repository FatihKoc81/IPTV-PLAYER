"""Ses kalite kontrolü ve temizleme (sadece numpy + soundfile)."""
from __future__ import annotations

from dataclasses import dataclass, asdict, field
from pathlib import Path

import shutil
import subprocess
import wave

import numpy as np

try:  # masaüstü/Colab: soundfile; Termux: ffmpeg + wave (ek derleme gerekmez)
    import soundfile as sf
except Exception:  # pragma: no cover
    sf = None

FRAME_MS = 30


def _db(x: float) -> float:
    return float(20 * np.log10(max(x, 1e-10)))


def _ffmpeg_load(path: str | Path) -> tuple[np.ndarray, int]:
    if not shutil.which("ffmpeg"):
        raise RuntimeError("Bu ses biçimini okumak için ffmpeg gerekli (Termux: pkg install ffmpeg).")
    probe = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(path)], capture_output=True, text=True).stderr
    sr = 44100
    for tok in probe.split(","):
        if tok.strip().endswith(" Hz"):
            sr = int(tok.strip().split()[0])
            break
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-ac", "1", "-ar", str(sr),
                          "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, dtype="<f4").copy(), sr


def load_mono(path: str | Path) -> tuple[np.ndarray, int]:
    if sf is not None:
        try:
            data, sr = sf.read(str(path), dtype="float32", always_2d=True)
            return data.mean(axis=1), sr
        except Exception:
            pass  # m4a/webm/opus vb. -> ffmpeg
    return _ffmpeg_load(path)


def write_wav16(path: str | Path, x: np.ndarray, sr: int) -> None:
    pcm = (np.clip(x, -1, 1) * 32767).astype("<i2")
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(pcm.tobytes())


def _frame_rms(x: np.ndarray, sr: int) -> np.ndarray:
    n = max(1, int(sr * FRAME_MS / 1000))
    usable = len(x) // n * n
    if usable == 0:
        return np.array([np.sqrt(np.mean(x**2)) if len(x) else 0.0])
    frames = x[:usable].reshape(-1, n)
    return np.sqrt(np.mean(frames**2, axis=1))


@dataclass
class QCReport:
    sure_sn: float
    ornekleme_hz: int
    tepe_dbfs: float
    rms_dbfs: float
    gurultu_tabani_dbfs: float
    snr_db: float
    kirpilma_orani: float
    sessizlik_orani: float
    puan: int
    uyarilar: list[str] = field(default_factory=list)

    def to_dict(self) -> dict:
        return asdict(self)


def analyze(path: str | Path) -> QCReport:
    x, sr = load_mono(path)
    dur = len(x) / sr if sr else 0.0
    peak = float(np.max(np.abs(x))) if len(x) else 0.0
    rms = float(np.sqrt(np.mean(x**2))) if len(x) else 0.0
    fr = _frame_rms(x, sr)
    noise = float(np.percentile(fr, 10))
    speech = float(np.percentile(fr, 90))
    snr = _db(speech) - _db(noise)
    clip = float(np.mean(np.abs(x) >= 0.999)) if len(x) else 0.0
    silence = float(np.mean(fr < max(noise * 2, 10 ** (-50 / 20))))

    warn: list[str] = []
    score = 100
    if sr < 44100:
        warn.append(f"Örnekleme hızı düşük ({sr} Hz). 44.1 kHz veya 48 kHz ile kaydet.")
        score -= 15
    if clip > 0.0005:
        warn.append("Kırpılma (clipping) var: mikrofon kazancını düşür.")
        score -= 25
    if _db(peak) < -12:
        warn.append("Kayıt çok kısık. Mikrofona biraz yaklaş ya da kazancı artır.")
        score -= 10
    if _db(noise) > -55:
        warn.append(f"Arka plan gürültüsü yüksek ({_db(noise):.0f} dBFS). Daha sessiz/yumuşak bir oda dene (dolap içi, battaniye).")
        score -= 20
    if snr < 30:
        warn.append(f"Sinyal/gürültü oranı düşük ({snr:.0f} dB). Hedef: 40 dB üstü.")
        score -= 15
    if silence > 0.4:
        warn.append("Kayıtta çok fazla sessizlik var; 'Temizle' adımı kenarları kırpar.")
        score -= 5
    if dur < 5:
        warn.append("Çok kısa. Klonlama referansı için 10-30 sn ideal.")
        score -= 10

    return QCReport(
        sure_sn=round(dur, 2),
        ornekleme_hz=sr,
        tepe_dbfs=round(_db(peak), 1),
        rms_dbfs=round(_db(rms), 1),
        gurultu_tabani_dbfs=round(_db(noise), 1),
        snr_db=round(snr, 1),
        kirpilma_orani=round(clip, 5),
        sessizlik_orani=round(silence, 2),
        puan=max(0, score),
        uyarilar=warn,
    )


def clean(src: str | Path, dst: str | Path, target_rms_db: float = -20.0, peak_cap_db: float = -3.0) -> Path:
    """Mono'ya çevir, DC ofseti al, kenar sessizliklerini kırp (250 ms pay bırak),
    RMS'i hedefe getir, tepeyi sınırla. 16-bit WAV yazar."""
    x, sr = load_mono(src)
    x = x - np.mean(x)
    fr = _frame_rms(x, sr)
    n = max(1, int(sr * FRAME_MS / 1000))
    thr = max(np.percentile(fr, 10) * 3, 10 ** (-50 / 20))
    voiced = np.where(fr > thr)[0]
    if len(voiced):
        pad = int(0.25 * sr)
        start = max(0, voiced[0] * n - pad)
        end = min(len(x), (voiced[-1] + 1) * n + pad)
        x = x[start:end]
    rms = np.sqrt(np.mean(x**2)) if len(x) else 0
    if rms > 0:
        x = x * (10 ** (target_rms_db / 20) / rms)
    peak = np.max(np.abs(x)) if len(x) else 0
    cap = 10 ** (peak_cap_db / 20)
    if peak > cap:
        x = x * (cap / peak)
    dst = Path(dst)
    dst.parent.mkdir(parents=True, exist_ok=True)
    write_wav16(dst, x, sr)
    return dst
