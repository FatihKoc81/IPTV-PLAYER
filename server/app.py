"""F-STUDIO IPTV: sesini kaydet/klonla + IPTV Player için film/dizi dublaj sunucusu.

Çalıştır:  F_STUDIO_PASS=sifre python app.py   ->  http://localhost:7860
  /            ses kayıt arayüzü (tarayıcıda şifre sorar)
  /api/...     IPTV Player uygulamasının kullandığı uç noktalar (X-Api-Key başlığı = şifre)
"""
from __future__ import annotations

import base64
import os
import secrets
import threading
import time
from pathlib import Path

import gradio as gr
from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import FileResponse, JSONResponse, Response
from pydantic import BaseModel

import tts_engine
import voice_store as vs
from audio_qc import analyze
from dubber import Dubber
from scripts_tr import READING_SCRIPTS, RECORDING_TIPS

PASSWORD = os.environ.get("F_STUDIO_PASS", "")
PUBLIC_URL = os.environ.get("F_STUDIO_PUBLIC_URL", "")
PAIR_CODE = os.environ.get("F_STUDIO_PAIR_CODE", "")

IDLE_MIN = float(os.environ.get("F_STUDIO_IDLE_MIN") or 0)  # Kaggle: istek gelmezse kapan (GPU kotası)
_last_request = [time.time()]

api = FastAPI(title="F-STUDIO IPTV", docs_url="/api/docs", openapi_url="/api/openapi.json")


def _idle_watch():
    while True:
        time.sleep(30)
        if time.time() - _last_request[0] > IDLE_MIN * 60:
            print(f"{IDLE_MIN:g} dk boyunca istek gelmedi, sunucu kapanıyor.", flush=True)
            os._exit(0)


if IDLE_MIN > 0:
    threading.Thread(target=_idle_watch, daemon=True).start()


@api.middleware("http")
async def auth(request: Request, call_next):
    _last_request[0] = time.time()
    if not PASSWORD:
        return await call_next(request)
    path = request.url.path
    if path.startswith("/api/"):
        key = request.headers.get("x-api-key") or request.query_params.get("key")
        if not (key and secrets.compare_digest(key, PASSWORD)):
            return JSONResponse({"detail": "Şifre hatalı"}, status_code=401)
    else:
        ok = False
        h = request.headers.get("authorization", "")
        if h.lower().startswith("basic "):
            try:
                pw = base64.b64decode(h[6:]).decode().split(":", 1)[1]
                ok = secrets.compare_digest(pw, PASSWORD)
            except Exception:
                ok = False
        if not ok:
            return Response("Şifre gerekli", status_code=401, headers={"WWW-Authenticate": 'Basic realm="F-STUDIO"'})
    return await call_next(request)


def _engines():
    if os.environ.get("F_STUDIO_FAKE_ENGINES"):  # yalnızca test için
        from fake_engines import FakeEngines
        return FakeEngines()
    from engines import RealEngines
    return RealEngines()


dubber = Dubber(vs.DATA.parent / "dubs", _engines(), vs.reference_path)


# ---------------------------------------------------------------- REST API
class DubReq(BaseModel):
    url: str
    voice: str
    user_agent: str | None = None
    referrer: str | None = None
    position: float = 0.0


class SeekReq(BaseModel):
    position: float


@api.get("/api/health")
def health():
    ok, msg = tts_engine.available()
    return {"ok": True, "tts": ok, "message": msg, "idle_min": IDLE_MIN}


class TtsReq(BaseModel):
    text: str
    voice: str
    exaggeration: float = 0.5
    cfg_weight: float = 0.5
    speed: float = 1.0  # 1.0-1.6: satır süresine sığsın diye hızlandırma (perde bozulmaz)


@api.post("/api/tts")
def tts(req: TtsReq):
    """Tek bir Türkçe cümleyi klon sesle okur (DublajTR "Benim sesim" bunu kullanır). WAV döner."""
    import io
    import wave

    import numpy as np
    text = req.text.strip()[:600]
    if not text:
        raise HTTPException(400, "Metin boş.")
    try:
        ref = vs.reference_path(req.voice)
    except (KeyError, ValueError) as e:
        raise HTTPException(404, str(e).strip("'\""))
    try:
        wav, sr = tts_engine.generate_array(text, ref, "tr", exaggeration=max(0.25, min(req.exaggeration, 1.5)),
                                            cfg_weight=max(0.0, min(req.cfg_weight, 1.0)))
    except Exception as e:
        raise HTTPException(500, f"Seslendirme hatası: {e}")
    speed = max(1.0, min(req.speed, 1.6))
    if speed > 1.01:
        from dubber import SR, resample, stretch
        wav, sr = stretch(resample(wav.astype(np.float32), sr, SR), speed), SR
    pcm = (np.clip(wav, -1, 1) * 32767).astype("<i2").tobytes()
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(pcm)
    return Response(buf.getvalue(), media_type="audio/wav")


@api.post("/api/stop")
def stop():
    """Uygulamadaki "Sunucuyu kapat": Kaggle GPU süresi boşa gitmesin."""
    threading.Timer(1.0, lambda: os._exit(0)).start()
    return {"ok": True}


@api.get("/api/voices")
def voices():
    return [{"slug": p["slug"], "name": p["name"], "ready": p["reference_id"] is not None,
             "minutes": vs.total_minutes(p["slug"])} for p in vs.list_profiles()]


# ---- Ses stüdyosu (uygulamadan kayıt)
class NewVoice(BaseModel):
    name: str
    consent: bool = False


def _profile_json(slug: str) -> dict:
    p = vs.get_profile(slug)
    return {
        "slug": p["slug"], "name": p["name"], "minutes": vs.total_minutes(slug),
        "reference_id": p["reference_id"],
        "samples": [{"id": s["id"], "seconds": s["seconds"], "score": s["qc"]["puan"],
                     "warnings": s["qc"]["uyarilar"], "note": s["note"]} for s in p["samples"]],
    }


@api.post("/api/voices")
def voice_create(req: NewVoice):
    try:
        p = vs.create_profile(req.name, "", "", req.consent)
    except ValueError as e:
        raise HTTPException(400, str(e))
    return _profile_json(p["slug"])


@api.get("/api/voices/{slug}")
def voice_get(slug: str):
    try:
        return _profile_json(slug)
    except (KeyError, ValueError) as e:
        raise HTTPException(404, str(e).strip("'\""))


@api.post("/api/voices/{slug}/samples")
async def voice_add_sample(slug: str, request: Request, ext: str = "wav", note: str = ""):
    import tempfile
    try:
        vs.get_profile(slug)
    except (KeyError, ValueError) as e:
        raise HTTPException(404, str(e).strip("'\""))
    data = await request.body()
    if len(data) < 1000:
        raise HTTPException(400, "Kayıt boş görünüyor.")
    ext = "".join(c for c in ext if c.isalnum())[:5] or "wav"
    with tempfile.NamedTemporaryFile(suffix="." + ext, delete=False) as f:
        f.write(data)
        tmp = f.name
    try:
        s = vs.add_sample(slug, tmp, note)
    except Exception as e:
        raise HTTPException(400, f"Kayıt işlenemedi: {e}")
    finally:
        os.unlink(tmp)
    out = _profile_json(slug)
    out["added"] = {"id": s["id"], "seconds": s["seconds"], "score": s["qc"]["puan"], "warnings": s["qc"]["uyarilar"]}
    return out


@api.delete("/api/voices/{slug}/samples/{sid}")
def voice_delete_sample(slug: str, sid: str):
    vs.remove_sample(slug, sid)
    return _profile_json(slug)


@api.post("/api/voices/{slug}/reference/{sid}")
def voice_reference(slug: str, sid: str):
    try:
        vs.set_reference(slug, sid)
    except KeyError as e:
        raise HTTPException(404, str(e).strip("'\""))
    return _profile_json(slug)


@api.get("/api/voices/{slug}/samples/{sid}.wav")
def voice_sample_audio(slug: str, sid: str):
    p = vs.get_profile(slug)
    s = next((s for s in p["samples"] if s["id"] == sid), None)
    if not s:
        raise HTTPException(404, "Kayıt yok")
    return FileResponse(vs._pdir(slug) / s["clean"], media_type="audio/wav")


@api.post("/api/dub/start")
def dub_start(req: DubReq):
    try:
        job = dubber.start(req.url, req.voice, req.user_agent, req.referrer, req.position)
    except (KeyError, ValueError) as e:
        raise HTTPException(400, str(e).strip("'\""))
    return job.status()


def _job(jid: str):
    try:
        return dubber.get(jid)
    except KeyError:
        raise HTTPException(404, "Dublaj işi bulunamadı (sunucu yeniden başlamış olabilir)")


@api.get("/api/dub/{jid}")
def dub_status(jid: str):
    return _job(jid).status()


@api.post("/api/dub/{jid}/seek")
def dub_seek(jid: str, req: SeekReq):
    _job(jid)
    return dubber.seek(jid, req.position).status()


@api.get("/api/dub/{jid}/chunk/{k}")
def dub_chunk(jid: str, k: int):
    job = _job(jid)
    if k not in job.ready:
        raise HTTPException(404, "Parça henüz hazır değil")
    return FileResponse(job.chunk_path(k), media_type="audio/wav")


# ---------------------------------------------------------------- Arayüz (F-STUDIO kayıt ekranı)
def _choices():
    return [(f"{p['name']} ({p['slug']})", p["slug"]) for p in vs.list_profiles()]


def _sample_choices(slug):
    if not slug:
        return []
    p = vs.get_profile(slug)
    return [(f"{'⭐ ' if s['id'] == p['reference_id'] else ''}{s['id']} · {s['seconds']:.0f} sn · puan {s['qc']['puan']}"
             f"{' · ' + s['note'] if s['note'] else ''}", s["id"]) for s in p["samples"]]


def _summary(slug):
    if not slug:
        return "Bir profil seç ya da oluştur."
    p = vs.get_profile(slug)
    ok = "✅ Dublaja hazır" if p["reference_id"] else "⚠️ Henüz kayıt yok"
    return (f"### {p['name']}\n{p['description']}\n\n{ok} · {len(p['samples'])} kayıt · {vs.total_minutes(slug)} dk\n\n"
            f"IPTV Player'da bu sesi seçmek için ad: **{p['slug']}**")


def _qc_md(qc: dict) -> str:
    lines = [f"**Kalite puanı: {qc['puan']}/100**",
             f"Süre {qc['sure_sn']} sn · {qc['ornekleme_hz']} Hz · tepe {qc['tepe_dbfs']} dBFS · "
             f"gürültü {qc['gurultu_tabani_dbfs']} dBFS · SNR {qc['snr_db']} dB"]
    lines += [f"- {w}" for w in qc["uyarilar"]] or ["- Harika, sorun yok 👌"]
    return "\n".join(lines)


def refresh(slug=None):
    choices = _choices()
    if slug not in [c[1] for c in choices]:
        slug = choices[0][1] if choices else None
    return (gr.update(choices=choices, value=slug), gr.update(choices=choices, value=slug),
            gr.update(choices=_sample_choices(slug), value=None), _summary(slug))


def on_create(name, desc, tags, consent):
    try:
        p = vs.create_profile(name, desc, "", consent, tags)
        gr.Info(f"'{p['name']}' oluşturuldu")
        return refresh(p["slug"])
    except ValueError as e:
        raise gr.Error(str(e))


def on_add(slug, audio, note):
    if not slug:
        raise gr.Error("Önce profil seç.")
    if not audio:
        raise gr.Error("Kayıt yap ya da dosya yükle.")
    s = vs.add_sample(slug, audio, note or "")
    return gr.update(choices=_sample_choices(slug), value=s["id"]), _summary(slug), _qc_md(s["qc"]), None


def on_sample(slug, sid):
    if not (slug and sid):
        return None, ""
    p = vs.get_profile(slug)
    s = next((s for s in p["samples"] if s["id"] == sid), None)
    if not s:
        return None, ""
    return str(vs._pdir(slug) / s["clean"]), _qc_md(s["qc"])


def on_ref(slug, sid):
    if slug and sid:
        vs.set_reference(slug, sid)
    return gr.update(choices=_sample_choices(slug), value=sid), _summary(slug)


def on_del_sample(slug, sid):
    if slug and sid:
        vs.remove_sample(slug, sid)
    return gr.update(choices=_sample_choices(slug), value=None), _summary(slug), None, ""


def on_del_profile(slug):
    if slug:
        vs.delete_profile(slug)
    return refresh(None)


def on_synth(slug, text, exaggeration, cfg):
    if not slug:
        raise gr.Error("Profil seç.")
    try:
        return str(tts_engine.synthesize(text, vs.reference_path(slug), vs.output_path(slug), "tr", exaggeration, cfg))
    except Exception as e:
        raise gr.Error(str(e))


def on_quick_qc(audio):
    return _qc_md(analyze(audio).to_dict()) if audio else ""


CONNECT = f"""
## IPTV Player'ı bağla
Uygulamada **Ayarlar (⚙) → Dublaj sunucusu** bölümüne şunları gir:

- **Eşleşme kodu:** `{PAIR_CODE or '-'}`  (bir kez girmen yeter; Colab her açıldığında yeni adres otomatik bulunur)
- ya da doğrudan **adres:** `{PUBLIC_URL or 'bu sayfanın adresi'}`
- **Şifre:** Colab'da yazdığın şifre
- **Ses:** Kayıt sekmesinde oluşturduğun profilin adı (ör. `benim-sesim`)

Sonra bir film/diziye **uzun bas → Dublajlı izle**.
"""

with gr.Blocks(title="F-STUDIO IPTV") as ui:
    gr.Markdown("# 🎙️ F-STUDIO · IPTV Dublaj\nSesini kaydet, klonla; IPTV Player filmleri senin sesinle Türkçe dublajlasın.")
    ok, msg = tts_engine.available()
    gr.Markdown(f"**Klonlama motoru:** {'🟢' if ok else '🟠'} {msg}")

    with gr.Tab("🎙️ Kayıt"):
        with gr.Row():
            with gr.Column(scale=1):
                with gr.Accordion("➕ Yeni ses profili", open=not vs.list_profiles()):
                    n_name = gr.Textbox(label="Ad", placeholder="Benim Sesim")
                    n_desc = gr.Textbox(label="Açıklama", placeholder="Dublaj için kendi sesim")
                    n_tags = gr.Textbox(label="Etiketler (virgülle)", placeholder="dublaj, film")
                    n_consent = gr.Checkbox(label="Bu ses bana ait ya da sahibinden yazılı iznim var.")
                    n_btn = gr.Button("Oluştur", variant="primary")
                profile = gr.Dropdown(label="Profil", choices=_choices())
                summary = gr.Markdown()
                del_profile = gr.Button("🗑️ Profili sil", variant="stop", size="sm")
            with gr.Column(scale=2):
                gr.Markdown("Aşağıdaki **okuma metinlerinden** birini 10-30 sn boyunca sakin ve net oku. "
                            "Birkaç kayıt ekleyip en iyisini ⭐ referans yap.")
                audio_in = gr.Audio(label="Kayıt yap ya da dosya yükle", sources=["microphone", "upload"], type="filepath")
                note = gr.Textbox(label="Not (ör. 'sakin ton')")
                add_btn = gr.Button("Kaydı ekle (otomatik temizlenir)", variant="primary")
                samples = gr.Dropdown(label="Kayıtlar (⭐ = klon referansı)", choices=[])
                with gr.Row():
                    ref_btn = gr.Button("⭐ Referans yap")
                    del_s = gr.Button("Kaydı sil", variant="stop")
                preview = gr.Audio(label="Temizlenmiş kayıt", interactive=False)
                qc_out = gr.Markdown()
        with gr.Accordion("📜 Okuma metinleri ve kayıt ipuçları", open=True):
            gr.Markdown(RECORDING_TIPS)
            for title, lines in READING_SCRIPTS.items():
                gr.Markdown(f"**{title}**\n\n" + "\n\n".join(f"> {l}" for l in lines))

    with gr.Tab("🗣️ Dene"):
        profile2 = gr.Dropdown(label="Ses", choices=_choices())
        text = gr.Textbox(label="Metin", lines=4, value="Merhaba! Bu film artık benim sesimle Türkçe.")
        with gr.Row():
            exa = gr.Slider(0.25, 1.0, 0.5, step=0.05, label="Duygu / vurgu")
            cfg = gr.Slider(0.1, 1.0, 0.5, step=0.05, label="Tempo (düşük = yavaş, tok)")
        synth_btn = gr.Button("Seslendir", variant="primary")
        synth_out = gr.Audio(label="Sonuç", interactive=False)

    with gr.Tab("✅ Mikrofon testi"):
        q_audio = gr.Audio(label="Mikrofonunu/odanı test et", sources=["microphone", "upload"], type="filepath")
        q_out = gr.Markdown()
        q_audio.change(on_quick_qc, q_audio, q_out)

    with gr.Tab("📺 IPTV bağlantısı"):
        gr.Markdown(CONNECT)

    outs = [profile, profile2, samples, summary]
    n_btn.click(on_create, [n_name, n_desc, n_tags, n_consent], outs)
    profile.change(lambda s: refresh(s), profile, outs)
    del_profile.click(on_del_profile, profile, outs)
    add_btn.click(on_add, [profile, audio_in, note], [samples, summary, qc_out, audio_in])
    samples.change(on_sample, [profile, samples], [preview, qc_out])
    ref_btn.click(on_ref, [profile, samples], [samples, summary])
    del_s.click(on_del_sample, [profile, samples], [samples, summary, preview, qc_out])
    synth_btn.click(on_synth, [profile2, text, exa, cfg], synth_out)
    ui.load(lambda: refresh(None), None, outs)

app = gr.mount_gradio_app(api, ui, path="/", allowed_paths=[str(vs.DATA)])

if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host=os.environ.get("HOST", "127.0.0.1"), port=int(os.environ.get("PORT", 7860)))
