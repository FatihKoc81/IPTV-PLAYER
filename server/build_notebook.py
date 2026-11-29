"""server/*.py dosyalarını tek bir Colab not defterine (F-STUDIO-IPTV.ipynb) gömer.

Kullanım:  python build_notebook.py
"""
import json
from pathlib import Path

HERE = Path(__file__).parent
FILES = ["app.py", "dubber.py", "engines.py", "tts_engine.py", "voice_store.py", "audio_qc.py", "scripts_tr.py",
         "run_colab.py"]
files = {f: (HERE / f).read_text(encoding="utf-8") for f in FILES}

intro = """# 🎙️ F-STUDIO · IPTV Dublaj (Colab)

Filmleri **kendi sesinle Türkçe** dublajlar. Telefonda **Chrome**'da aç, menü (⋮) → **Masaüstü sitesi** işaretli olsun.

1. Üstte **Çalışma zamanı → Çalışma zamanı türünü değiştir → T4 GPU** seç, kaydet.
2. **1. hücreyi** çalıştır (▶). Google Drive izni ister, ver. Kurulum 5-8 dk sürer.
3. **2. hücreye** bir şifre yaz, çalıştır. Çıkan `https://....trycloudflare.com` linkine dokun
   (kullanıcı adı: herhangi bir şey, şifre: yazdığın şifre).
4. **İlk sefer:** Kayıt sekmesinde profil oluştur (ör. *Benim Sesim*), 2-3 tane 15-30 sn'lik kayıt ekle.
5. **IPTV Player** → ⚙ Ayarlar → Dublaj sunucusu: ekrandaki **eşleşme kodunu**, şifreni ve ses adını gir.
6. Bir filme **uzun bas → Dublajlı izle**.

Sesin, kayıtların ve dublajlanmış filmler **Google Drive → F-STUDIO** klasöründe saklanır.
Colab kapanınca sadece 1. ve 2. hücreleri yeniden çalıştır; eşleşme kodu aynı kalır, uygulama yeni adresi kendi bulur.
"""

setup = f"""#@title 1 · Kurulum (Drive bağla + uygulamayı yükle)
import os, subprocess, pathlib, json
from google.colab import drive
DATA = '/content/drive/MyDrive/F-STUDIO'
if not os.path.isdir('/content/drive/MyDrive'):
    try:
        drive.mount('/content/drive', force_remount=True)
    except Exception as e:
        print('⚠️ Google Drive bağlanamadı:', e)
        print('   Çözüm: soldaki Dosyalar (klasör) simgesi -> üstteki Drive simgesine dokun, izin ver,')
        print('   sonra bu hücreyi tekrar çalıştır. Şimdilik kayıtlar geçici klasöre yazılacak (Colab kapanınca silinir).')
        DATA = '/content/F-STUDIO'
os.makedirs(DATA, exist_ok=True)
open('/content/fstudio-data-path.txt', 'w').write(DATA)
print('Kayıt klasörü:', DATA)
APP = pathlib.Path('/content/f-studio'); APP.mkdir(exist_ok=True)
FILES = json.loads({json.dumps(json.dumps(files, ensure_ascii=False), ensure_ascii=False)})
for name, text in FILES.items():
    (APP / name).write_text(text, encoding='utf-8')
gpu = subprocess.run(['nvidia-smi', '-L'], capture_output=True, text=True).stdout.strip()
print('GPU:', gpu or 'YOK! Çalışma zamanı türünü T4 GPU yap (yoksa dublaj çok yavaş olur).')
if not os.path.exists('/content/cloudflared'):
    subprocess.run('wget -q -O /content/cloudflared https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-amd64 && chmod +x /content/cloudflared', shell=True)
print('Paketler kuruluyor, 5-8 dk sürebilir...')
ok = True
for cmd in ['pip install -q chatterbox-tts torchvision==0.21.0', 'pip install -q faster-whisper sentencepiece soundfile']:
    r = subprocess.run(cmd, shell=True, capture_output=True, text=True)
    if r.returncode:
        ok = False
        print('❌', cmd)
        print((r.stdout + r.stderr)[-2000:])
chk = subprocess.run(['python', '-c', 'import chatterbox.mtl_tts, faster_whisper, gradio, transformers'],
                     capture_output=True, text=True)
if chk.returncode:
    ok = False
    print('❌ Paket yüklenemedi:')
    print(chk.stderr[-2000:])
print('✅ Kurulum tamam. Şimdi 2. hücreye geç.' if ok else '⚠️ Kurulum eksik. Bu çıktının ekran görüntüsünü gönder.')
"""

start = """#@title 2 · Sunucuyu başlat (link ve eşleşme kodu aşağıda çıkacak)
#@markdown Link internete açıktır; sesini başkası kullanamasın diye **şifre zorunlu** (en az 6 karakter).
SIFRE = "" #@param {type:"string"}
import os, sys, subprocess
if len(SIFRE) < 6:
    raise SystemExit('Lütfen en az 6 karakterlik bir şifre yaz ve hücreyi tekrar çalıştır.')
DATA = open('/content/fstudio-data-path.txt').read().strip()
env = dict(os.environ, F_STUDIO_DATA=DATA, F_STUDIO_PASS=SIFRE, PYTHONUNBUFFERED='1')
p = subprocess.Popen([sys.executable, 'run_colab.py'], cwd='/content/f-studio', env=env,
                     stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
for line in p.stdout:
    if 'INFO:' in line and ('GET' in line or 'POST' in line):
        continue
    print(line, end='')
"""


def cell(kind, src):
    c = {"cell_type": kind, "metadata": {}, "source": src.splitlines(keepends=True)}
    if kind == "code":
        c.update(outputs=[], execution_count=None)
    return c


nb = {
    "nbformat": 4, "nbformat_minor": 0,
    "metadata": {"colab": {"provenance": []}, "accelerator": "GPU",
                 "kernelspec": {"name": "python3", "display_name": "Python 3"}},
    "cells": [cell("markdown", intro), cell("code", setup), cell("code", start)],
}
(HERE / "F-STUDIO-IPTV.ipynb").write_text(json.dumps(nb, ensure_ascii=False, indent=1), encoding="utf-8")
print("F-STUDIO-IPTV.ipynb yazıldı")
