"""Ses profilleri ve kayıtların disk üzerinde yönetimi.

Yapı:
  data/voices/<slug>/profile.json
  data/voices/<slug>/raw/<id>.<ext>      (orijinal yükleme)
  data/voices/<slug>/clean/<id>.wav      (temizlenmiş)
  data/voices/<slug>/outputs/<id>.wav    (üretilen sesler)
"""
from __future__ import annotations

import json
import os
import re
import shutil
import time
import uuid
import zipfile
from pathlib import Path

from audio_qc import analyze, clean

DATA = Path(os.environ.get("F_STUDIO_DATA", Path(__file__).parent / "data")) / "voices"
DATA.mkdir(parents=True, exist_ok=True)

TR_MAP = str.maketrans("çğıöşüÇĞİÖŞÜ", "cgiosuCGIOSU")


def slugify(name: str) -> str:
    s = re.sub(r"[^a-zA-Z0-9]+", "-", name.translate(TR_MAP)).strip("-").lower()
    return s or uuid.uuid4().hex[:8]


def _pdir(slug: str) -> Path:
    p = (DATA / slug).resolve()
    if DATA.resolve() not in p.parents:
        raise ValueError("Geçersiz profil adı")
    return p


def _load(slug: str) -> dict:
    f = _pdir(slug) / "profile.json"
    if not f.exists():
        raise KeyError(f"Profil bulunamadı: {slug}")
    return json.loads(f.read_text(encoding="utf-8"))


def _save(profile: dict) -> None:
    d = _pdir(profile["slug"])
    d.mkdir(parents=True, exist_ok=True)
    (d / "profile.json").write_text(json.dumps(profile, ensure_ascii=False, indent=2), encoding="utf-8")


def list_profiles() -> list[dict]:
    out = []
    for f in sorted(DATA.glob("*/profile.json")):
        out.append(json.loads(f.read_text(encoding="utf-8")))
    return out


def get_profile(slug: str) -> dict:
    return _load(slug)


def create_profile(name: str, description: str, owner: str, consent: bool, tags: str = "") -> dict:
    if not consent:
        raise ValueError("Sadece sana ait ya da yazılı izni olan bir sesi ekleyebilirsin. Onay kutusunu işaretle.")
    slug = slugify(name)
    if (_pdir(slug) / "profile.json").exists():
        raise ValueError(f"'{slug}' zaten var.")
    profile = {
        "slug": slug,
        "name": name,
        "description": description,
        "owner": owner,
        "tags": [t.strip() for t in tags.split(",") if t.strip()],
        "consent": {"confirmed": True, "at": time.strftime("%Y-%m-%d %H:%M:%S")},
        "samples": [],
        "reference_id": None,
        "created_at": time.strftime("%Y-%m-%d %H:%M:%S"),
    }
    _save(profile)
    return profile


def delete_profile(slug: str) -> None:
    shutil.rmtree(_pdir(slug), ignore_errors=True)


def add_sample(slug: str, src_path: str, note: str = "") -> dict:
    profile = _load(slug)
    d = _pdir(slug)
    sid = uuid.uuid4().hex[:10]
    ext = Path(src_path).suffix.lower() or ".wav"
    raw = d / "raw" / f"{sid}{ext}"
    raw.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy(src_path, raw)
    cleaned = clean(raw, d / "clean" / f"{sid}.wav")
    qc_raw = analyze(raw)
    qc_clean = analyze(cleaned)
    sample = {
        "id": sid,
        "note": note,
        "raw": str(raw.relative_to(d)),
        "clean": str(cleaned.relative_to(d)),
        "seconds": qc_clean.sure_sn,
        "qc": qc_raw.to_dict(),
        "added_at": time.strftime("%Y-%m-%d %H:%M:%S"),
    }
    profile["samples"].append(sample)
    # En iyi puanlı (5-60 sn) kayıt otomatik olarak klon referansı olur
    if 5 <= qc_clean.sure_sn <= 60:
        cur = next((x for x in profile["samples"] if x["id"] == profile["reference_id"]), None)
        if cur is None or not (5 <= cur["seconds"] <= 60) or qc_raw.puan > cur["qc"]["puan"]:
            profile["reference_id"] = sid
    _save(profile)
    return sample


def remove_sample(slug: str, sid: str) -> None:
    profile = _load(slug)
    d = _pdir(slug)
    keep = []
    for s in profile["samples"]:
        if s["id"] == sid:
            for k in ("raw", "clean"):
                (d / s[k]).unlink(missing_ok=True)
        else:
            keep.append(s)
    profile["samples"] = keep
    if profile["reference_id"] == sid:
        profile["reference_id"] = keep[0]["id"] if keep else None
    _save(profile)


def set_reference(slug: str, sid: str) -> None:
    profile = _load(slug)
    if not any(s["id"] == sid for s in profile["samples"]):
        raise KeyError("Kayıt bulunamadı")
    profile["reference_id"] = sid
    _save(profile)


def reference_path(slug: str) -> Path:
    profile = _load(slug)
    sid = profile["reference_id"]
    if not sid:
        raise ValueError("Bu profilde referans kayıt yok. Önce bir kayıt ekle.")
    s = next(s for s in profile["samples"] if s["id"] == sid)
    return _pdir(slug) / s["clean"]


def total_minutes(slug: str) -> float:
    return round(sum(s["seconds"] for s in _load(slug)["samples"]) / 60, 1)


def output_path(slug: str) -> Path:
    p = _pdir(slug) / "outputs" / f"{time.strftime('%Y%m%d-%H%M%S')}-{uuid.uuid4().hex[:6]}.wav"
    p.parent.mkdir(parents=True, exist_ok=True)
    return p


def export_dataset(slug: str, min_score: int = 60) -> Path:
    """ElevenLabs Professional Voice Clone için temiz kayıtları ZIP'ler."""
    profile = _load(slug)
    d = _pdir(slug)
    zpath = d / f"{slug}-pvc-dataset.zip"
    n = 0
    with zipfile.ZipFile(zpath, "w", zipfile.ZIP_DEFLATED) as z:
        for i, s in enumerate(profile["samples"], 1):
            if s["qc"]["puan"] < min_score:
                continue
            z.write(d / s["clean"], f"{slug}_{i:03d}.wav")
            n += 1
        z.writestr("BILGI.txt", f"Profil: {profile['name']}\nKayıt sayısı: {n}\nToplam dk: {total_minutes(slug)}\n")
    if n == 0:
        zpath.unlink(missing_ok=True)
        raise ValueError(f"Puanı {min_score} ve üstü kayıt yok.")
    return zpath


def export_bundle(slug: str) -> Path:
    """Profili (profile.json + temiz kayıtlar) tek ZIP yapar: telefondan Colab'a taşımak için."""
    _load(slug)
    d = _pdir(slug)
    zpath = d.parent / f".{slug}-profil.zip"
    with zipfile.ZipFile(zpath, "w", zipfile.ZIP_DEFLATED) as z:
        z.write(d / "profile.json", f"{slug}/profile.json")
        for f in sorted((d / "clean").glob("*.wav")):
            z.write(f, f"{slug}/clean/{f.name}")
    return zpath


def import_bundles(folder: str | Path) -> list[str]:
    """Klasördeki *-profil.zip dosyalarını açar (Colab tarafı). Var olan kayıtların üstüne yazmaz."""
    done = []
    for zp in sorted(Path(folder).glob("*-profil.zip")):
        with zipfile.ZipFile(zp) as z:
            names = [n for n in z.namelist() if not n.startswith("/") and ".." not in n]
            for n in names:
                target = DATA / n
                if n.endswith("profile.json") and target.exists():
                    old = json.loads(target.read_text(encoding="utf-8"))
                    new = json.loads(z.read(n))
                    ids = {s["id"] for s in old["samples"]}
                    old["samples"] += [s for s in new["samples"] if s["id"] not in ids]
                    old["reference_id"] = old["reference_id"] or new["reference_id"]
                    target.write_text(json.dumps(old, ensure_ascii=False, indent=2), encoding="utf-8")
                elif not target.exists():
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.write_bytes(z.read(n))
        done.append(zp.name)
    return done
