"""Film/dizi dublaj hattı: yayın sesi -> yazıya dökme -> Türkçeye çevirme -> klon sesle okuma.

Video 60 sn'lik parçalara bölünür. Her parça için hazır bir WAV üretilir: orijinal ses
(konuşma anlarında kısılmış, müzik/efekt duyulur) + senin sesinle Türkçe dublaj.
Uygulama parçaları videoyla eşzamanlı çalar. Parçalar Drive'da kalır; aynı film tekrar
açıldığında yeniden işlenmez.
"""
from __future__ import annotations

import hashlib
import json
import shutil
import subprocess
import threading
import time
import traceback
import wave
from dataclasses import dataclass, field
from pathlib import Path
from typing import Protocol

import numpy as np

CHUNK = 60.0       # parça uzunluğu (sn)
LOOKAHEAD = 15.0   # parça sonunda yarım kalan cümle için fazladan dinlenen süre
SR = 24000         # çıkış örnekleme hızı
MAX_SPEEDUP = 1.45 # Türkçe metin süreye sığmazsa en fazla bu kadar hızlandırılır
DUCK = 0.12        # konuşma anlarında orijinal ses seviyesi
BED = 0.7          # konuşma olmayan anlarda orijinal ses seviyesi


class Engines(Protocol):
    def transcribe(self, audio16k: np.ndarray, language: str | None) -> tuple[str, list[tuple[float, float, str]]]: ...
    def translate(self, texts: list[str], src: str) -> list[str]: ...
    def speak(self, text: str, reference: Path) -> np.ndarray: ...  # SR Hz, float32


@dataclass
class Job:
    id: str
    url: str
    user_agent: str | None
    referrer: str | None
    voice: str
    dir: Path
    duration: float = 0.0
    ready: set[int] = field(default_factory=set)
    covered: dict[int, float] = field(default_factory=dict)  # parça -> son işlenen cümlenin bitişi (mutlak sn)
    language: str | None = None
    error: str | None = None
    cursor: int = 0
    working_on: int | None = None
    carry: dict[int, np.ndarray] = field(default_factory=dict)
    started: float = field(default_factory=time.time)

    @property
    def chunks(self) -> int:
        return max(1, int(np.ceil(self.duration / CHUNK)))

    def chunk_path(self, k: int) -> Path:
        return self.dir / f"chunk_{k:04d}.wav"

    def save(self) -> None:
        meta = {"url": self.url, "voice": self.voice, "duration": self.duration, "ready": sorted(self.ready),
                "covered": {str(k): v for k, v in self.covered.items()}, "language": self.language}
        (self.dir / "meta.json").write_text(json.dumps(meta, ensure_ascii=False), encoding="utf-8")

    def load(self) -> bool:
        f = self.dir / "meta.json"
        if not f.exists():
            return False
        m = json.loads(f.read_text(encoding="utf-8"))
        self.duration = m["duration"]
        self.ready = {k for k in m["ready"] if self.chunk_path(k).exists()}
        self.covered = {int(k): v for k, v in m.get("covered", {}).items()}
        self.language = m.get("language")
        return True

    def next_chunk(self) -> int | None:
        order = list(range(self.cursor, self.chunks)) + list(range(0, min(self.cursor, self.chunks)))
        return next((k for k in order if k not in self.ready), None)

    def status(self) -> dict:
        return {
            "id": self.id, "duration": self.duration, "chunk_sec": CHUNK, "chunks": self.chunks,
            "ready": sorted(self.ready), "working_on": self.working_on, "language": self.language,
            "error": self.error, "done": len(self.ready) >= self.chunks,
        }


# ---------------------------------------------------------------- ffmpeg yardımcıları
def _http_args(ua: str | None, ref: str | None) -> list[str]:
    args = []
    if ua:
        args += ["-user_agent", ua]
    if ref:
        args += ["-headers", f"Referer: {ref}\r\n"]
    return args


def probe_duration(url: str, ua: str | None = None, ref: str | None = None) -> float:
    r = subprocess.run(["ffprobe", "-v", "error", *_http_args(ua, ref), "-show_entries", "format=duration",
                        "-of", "csv=p=0", url], capture_output=True, text=True, timeout=90)
    try:
        d = float(r.stdout.strip().splitlines()[0])
    except (ValueError, IndexError):
        raise ValueError("Videonun süresi okunamadı. Canlı yayınlar dublajlanamaz; film/dizi seçin."
                         + (f" ({r.stderr.strip()[-200:]})" if r.stderr.strip() else ""))
    if not d or d <= 0 or d != d:
        raise ValueError("Videonun süresi okunamadı. Canlı yayınlar dublajlanamaz; film/dizi seçin.")
    return d


def extract_audio(url: str, start: float, length: float, ua: str | None, ref: str | None) -> np.ndarray:
    r = subprocess.run(["ffmpeg", "-nostdin", "-v", "error", *_http_args(ua, ref), "-ss", f"{start:.3f}",
                        "-t", f"{length:.3f}", "-i", url, "-vn", "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"],
                       capture_output=True, timeout=600)
    if r.returncode != 0:
        raise RuntimeError("Ses alınamadı: " + r.stderr.decode(errors="replace")[-300:])
    x = np.frombuffer(r.stdout, dtype="<f4").copy()
    if len(x) < SR * min(1.0, length * 0.5):
        raise RuntimeError("Videodan ses alınamadı: " + (r.stderr.decode(errors="replace")[-300:] or "boş çıktı"))
    return x


def stretch(x: np.ndarray, factor: float) -> np.ndarray:
    """Perdeyi bozmadan hızlandırır (ffmpeg atempo)."""
    if abs(factor - 1) < 0.02 or len(x) == 0:
        return x
    r = subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-",
                        "-filter:a", f"atempo={factor:.4f}", "-f", "f32le", "-"],
                       input=x.astype("<f4").tobytes(), capture_output=True, check=True)
    return np.frombuffer(r.stdout, dtype="<f4").copy()


def resample(x: np.ndarray, src: int, dst: int) -> np.ndarray:
    if src == dst or len(x) == 0:
        return x
    n = int(len(x) * dst / src)
    return np.interp(np.linspace(0, len(x) - 1, n), np.arange(len(x)), x).astype(np.float32)


def write_wav(path: Path, x: np.ndarray) -> None:
    tmp = path.with_suffix(".tmp")
    with wave.open(str(tmp), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype("<i2").tobytes())
    shutil.move(tmp, path)


def duck_gain(n: int, segments: list[tuple[float, float]]) -> np.ndarray:
    gain = np.full(n, BED, dtype=np.float32)
    ramp = int(0.15 * SR)
    for s, e in segments:
        a = max(0, int((s - 0.1) * SR))
        b = min(n, int((e + 0.1) * SR))
        if b <= a:
            continue
        gain[a:b] = DUCK
        # yumuşak geçişler
        ra = np.linspace(BED, DUCK, ramp, dtype=np.float32)
        lo = max(0, a - ramp)
        gain[lo:a] = np.minimum(gain[lo:a], ra[ramp - (a - lo):])
        hi = min(n, b + ramp)
        gain[b:hi] = np.minimum(gain[b:hi], ra[::-1][: hi - b])
    return gain


# ---------------------------------------------------------------- Dublaj yöneticisi
class Dubber:
    def __init__(self, root: Path, engines: Engines, reference_for):
        self.root = Path(root)
        self.root.mkdir(parents=True, exist_ok=True)
        self.engines = engines
        self.reference_for = reference_for  # ses profili adı -> referans wav yolu
        self.jobs: dict[str, Job] = {}
        self.active: Job | None = None
        self._wake = threading.Event()
        self._lock = threading.Lock()
        threading.Thread(target=self._loop, daemon=True).start()

    @staticmethod
    def job_id(url: str, voice: str) -> str:
        return hashlib.sha1(f"{url}|{voice}".encode()).hexdigest()[:16]

    def start(self, url: str, voice: str, user_agent: str | None = None, referrer: str | None = None,
              position: float = 0.0) -> Job:
        self.reference_for(voice)  # profil/referans yoksa hemen hata ver
        jid = self.job_id(url, voice)
        with self._lock:
            job = self.jobs.get(jid)
            if job is None:
                job = Job(jid, url, user_agent, referrer, voice, self.root / jid)
                job.dir.mkdir(parents=True, exist_ok=True)
                if not job.load():
                    job.duration = probe_duration(url, user_agent, referrer)
                    job.save()
                self.jobs[jid] = job
            job.error = None
            job.cursor = min(job.chunks - 1, max(0, int(position // CHUNK)))
            self.active = job
        self._wake.set()
        return job

    def seek(self, jid: str, position: float) -> Job:
        job = self.jobs[jid]
        job.cursor = min(job.chunks - 1, max(0, int(position // CHUNK)))
        self.active = job
        self._wake.set()
        return job

    def get(self, jid: str) -> Job:
        return self.jobs[jid]

    def _loop(self) -> None:
        while True:
            self._wake.wait(1.0)
            self._wake.clear()
            job = self.active
            if job is None or job.error:
                continue
            k = job.next_chunk()
            if k is None:
                continue
            job.working_on = k
            try:
                self.process(job, k)
            except Exception as e:  # pragma: no cover - hata durumu uygulamaya iletilir
                traceback.print_exc()
                job.error = str(e)[:500]
            finally:
                job.working_on = None
            self._wake.set()

    def process(self, job: Job, k: int) -> None:
        t0 = k * CHUNK
        length = min(CHUNK, job.duration - t0)
        window = min(length + LOOKAHEAD, job.duration - t0)
        n = int(round(length * SR))

        orig = extract_audio(job.url, t0, window, job.user_agent, job.referrer)
        lang, segs = self.engines.transcribe(resample(orig, SR, 16000), job.language)
        if job.language is None and segs:
            job.language = lang

        prev_cover = job.covered.get(k - 1)
        kept = [(s, e, t) for s, e, t in segs
                if t.strip() and s < length and not (prev_cover is not None and t0 + e <= prev_cover + 0.5)]

        texts = [t for _, _, t in kept]
        src = job.language or lang
        if texts and src != "tr":
            texts = self.engines.translate(texts, src)

        dub = np.zeros(n + int(LOOKAHEAD * SR) + SR, dtype=np.float32)
        carry = job.carry.pop(k, None)
        if carry is not None:
            dub[: len(carry)] += carry[: len(dub)]

        ref = self.reference_for(job.voice)
        for i, ((s, e, _), text) in enumerate(zip(kept, texts)):
            if not text.strip():
                continue
            nxt = kept[i + 1][0] if i + 1 < len(kept) else e + 1.0
            slot = max(e - s, nxt - s - 0.05, 0.3)
            clip = self.engines.speak(text, ref)
            if len(clip) > slot * SR:
                clip = stretch(clip, min(len(clip) / (slot * SR), MAX_SPEEDUP))
            a = max(0, int(s * SR))
            b = min(len(dub), a + len(clip))
            dub[a:b] += clip[: b - a]

        base = np.zeros(n, dtype=np.float32)
        m = min(n, len(orig))
        base[:m] = orig[:m]
        out = base * duck_gain(n, [(s, e) for s, e, _ in kept]) + dub[:n]
        peak = float(np.max(np.abs(out))) if n else 0
        if peak > 0.98:
            out *= 0.98 / peak

        rest = dub[n:]
        if np.any(np.abs(rest) > 1e-4) and k + 1 < job.chunks and (k + 1) not in job.ready:
            last = int(np.max(np.nonzero(np.abs(rest) > 1e-4)[0])) + 1
            job.carry[k + 1] = rest[:last].copy()

        write_wav(job.chunk_path(k), out)
        job.ready.add(k)
        job.covered[k] = t0 + max([e for _, e, _ in kept], default=(prev_cover or t0) - t0)
        job.save()
