"""Kaggle'da uçtan uca deneme (F_STUDIO_SELFTEST=1): profil + kayıt + /api/tts + 1 parça dublaj, sonra /api/stop.

Referans ses F_STUDIO_SELFTEST_REF (base64 wav) ile gelir; yoksa sentetik ton kullanılır. Sonuçlar günlüğe yazılır.
"""
import base64
import json
import os
import time
import urllib.error
import urllib.request

B = "http://127.0.0.1:7860"
H = {"X-Api-Key": os.environ["F_STUDIO_PASS"]}
VIDEO = os.environ.get("F_STUDIO_SELFTEST_VIDEO",
                       "https://raw.githubusercontent.com/FatihKoc81/APEX/main/media/tests/fixtures/dub_sample_en.mp4")


def call(method, path, body=None, raw=None, timeout=900):
    data = json.dumps(body).encode() if body is not None else raw
    h = dict(H, **({"Content-Type": "application/json"} if body is not None else {}))
    r = urllib.request.urlopen(urllib.request.Request(B + path, data=data, method=method, headers=h), timeout=timeout)
    b = r.read()
    return json.loads(b) if r.headers.get("content-type", "").startswith("application/json") else b


def log(*a):
    print("SELFTEST", *a, flush=True)


try:
    for _ in range(300):
        try:
            call("GET", "/api/health", timeout=5)
            break
        except (urllib.error.URLError, ConnectionError, OSError):
            time.sleep(2)
    ref = os.environ.get("F_STUDIO_SELFTEST_REF")  # base64 wav ya da dosya yolu
    if ref and os.path.isfile(ref):
        wav = open(ref, "rb").read()
    elif ref:
        wav = base64.b64decode(ref)
    else:
        import io, math, struct, wave
        buf = io.BytesIO()
        with wave.open(buf, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(24000)
            w.writeframes(b"".join(struct.pack("<h", int(8000 * math.sin(i * 0.047))) for i in range(24000 * 12)))
        wav = buf.getvalue()
    p = call("POST", "/api/voices", {"name": "Deneme Ses", "consent": True})
    p = call("POST", "/api/voices/%s/samples?ext=wav&note=deneme" % p["slug"], raw=wav)
    log("profil", p["slug"], "referans", p["reference_id"], "puan", p["samples"][0]["score"])
    t = time.time()
    out = call("POST", "/api/tts", {"text": "Merhaba, bu benim klonlanmış sesimle bir deneme cümlesidir.", "voice": p["slug"]})
    open("/kaggle/working/selftest_tts.wav", "wb").write(out)
    log("tts", len(out), "bayt", "%.1f sn" % (time.time() - t))
    t = time.time()
    st = call("POST", "/api/dub/start", {"url": VIDEO, "voice": p["slug"], "position": 0})
    while not st.get("ready") and not st.get("error") and time.time() - t < 1200:
        time.sleep(5)
        st = call("GET", "/api/dub/" + st["id"])
    log("dublaj", json.dumps({k: st.get(k) for k in ("duration", "chunks", "ready", "error")}), "%.1f sn" % (time.time() - t))
    if st.get("ready"):
        chunk = call("GET", "/api/dub/%s/chunk/0" % st["id"])
        open("/kaggle/working/selftest_dub.wav", "wb").write(chunk)
        log("parca0", len(chunk), "bayt")
    log("BASARILI" if st.get("ready") and len(out) > 10000 else "BASARISIZ")
except Exception as e:
    import traceback
    log("HATA", repr(e))
    traceback.print_exc()
finally:
    try:
        call("POST", "/api/stop", {}, timeout=10)
    except Exception:
        pass
