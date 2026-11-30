"""Kaggle'da F-STUDIO sunucusu (IPTV Player'daki "Kaggle'da başlat" düğmesi çalıştırır).

Uygulama, kullanıcının Kaggle hesabında özel bir not defteri (GPU + internet) açar; o not defteri bu depoyu
indirip bu dosyayı çalıştırır. Ayarlar ortam değişkenlerinden gelir:
  F_STUDIO_PASS       şifre (uygulama üretir)
  F_STUDIO_PAIR_CODE  eşleşme kodu (uygulama üretir; adres ntfy.sh/fstudio-<kod> ile bulunur)
  F_STUDIO_IDLE_MIN   bu kadar dakika istek gelmezse kapanır (GPU kotası boşa gitmesin)
Sesler telefonda saklanır; sunucu her açılışta boş başlar, uygulama kayıtları yeniden yükler.
"""
import glob
import os
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
W = "/tmp/fstudio"
VENV = W + "/venv"
os.makedirs(W, exist_ok=True)
t0 = time.time()


def sh(cmd, check=True):
    print("$", " ".join(cmd)[:200], flush=True)
    return subprocess.run(cmd, check=check)


print("GPU:", subprocess.run(["nvidia-smi", "-L"], capture_output=True, text=True).stdout.strip() or "YOK", flush=True)
if subprocess.run(["which", "ffmpeg"], capture_output=True).returncode:
    sh(["bash", "-c", "apt-get -qq update && apt-get -qq install -y ffmpeg > /dev/null"], check=False)
sh(["bash", "-c", "curl -sSL -o %s/cloudflared https://github.com/cloudflare/cloudflared/releases/latest/download/"
                  "cloudflared-linux-amd64 && chmod +x %s/cloudflared" % (W, W)])
# Chatterbox kendi torch/transformers sürümlerini ister; Kaggle'ın ortamını bozmamak için ayrı sanal ortam.
# setuptools<81: perth (Chatterbox filigranı) pkg_resources ister (APEX dub-kaggle tarifi, 2026-11-27).
sh([sys.executable, "-m", "pip", "install", "-q", "virtualenv"])
sh([sys.executable, "-m", "virtualenv", "-q", VENV])
sh([VENV + "/bin/pip", "install", "-q", "chatterbox-tts==0.1.7", "setuptools<81", "faster-whisper", "sentencepiece",
    "soundfile", "fastapi", "uvicorn", "gradio", "requests"])
env = dict(os.environ, F_STUDIO_DATA=W + "/data", CLOUDFLARED=W + "/cloudflared", PYTHONUNBUFFERED="1",
           HF_HOME=W + "/hf")
# faster-whisper (CTranslate2) CUDA 12 cuBLAS/cuDNN 9 ister: torch ile gelen kitaplıklar
libs = glob.glob(VENV + "/lib/python3*/site-packages/nvidia/*/lib")
env["LD_LIBRARY_PATH"] = ":".join(libs + [env.get("LD_LIBRARY_PATH", "")]).strip(":")
chk = subprocess.run([VENV + "/bin/python", "-c", "import chatterbox.mtl_tts, faster_whisper, gradio, transformers"],
                     capture_output=True, text=True)
if chk.returncode:
    sys.exit("Paket yüklenemedi:\n" + chk.stderr[-3000:])
# Modelleri önceden indir: ilk film beklemesin (~4 GB, Kaggle'da 1-2 dk)
subprocess.run([VENV + "/bin/python", "-c", "from huggingface_hub import snapshot_download as d; "
                "from faster_whisper import download_model as w; d('ResembleAI/chatterbox'); "
                "d('facebook/nllb-200-distilled-600M', allow_patterns=['*.json', '*.model', '*.bin']); "
                "w('large-v3-turbo')"], env=env)
print("Kurulum tamam (%d sn). Sunucu açılıyor..." % (time.time() - t0), flush=True)
server = subprocess.Popen([VENV + "/bin/python", "run_colab.py"], cwd=HERE, env=env)
if os.environ.get("F_STUDIO_SELFTEST"):  # geliştirici denemesi: uçtan uca GPU testi, sonra kapanır
    subprocess.call([VENV + "/bin/python", os.path.join(HERE, "selftest.py")], env=env)
sys.exit(server.wait())
