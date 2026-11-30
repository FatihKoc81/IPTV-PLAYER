"""Sunucu başlatıcı (Colab ve Kaggle): sunucuyu açar, Cloudflare ile https adresi alır, adresi eşleşme koduna yayınlar."""
import os
import re
import secrets
import string
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
from pathlib import Path

DATA = Path(os.environ["F_STUDIO_DATA"])
DATA.mkdir(parents=True, exist_ok=True)
code_file = DATA / "eslesme-kodu.txt"
if os.environ.get("F_STUDIO_PAIR_CODE"):  # Kaggle: kodu uygulama belirler
    code_file.write_text(os.environ["F_STUDIO_PAIR_CODE"].strip().lower())
if not code_file.exists():
    code_file.write_text("".join(secrets.choice(string.ascii_lowercase + string.digits) for _ in range(10)))
code = code_file.read_text().strip()
cloudflared = os.environ.get("CLOUDFLARED", "/content/cloudflared")

tunnel = subprocess.Popen([cloudflared, "tunnel", "--no-autoupdate", "--url", "http://127.0.0.1:7860"],
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
url = None
t_end = time.time() + 90
for line in tunnel.stdout:
    m = re.search(r"https://[a-z0-9-]+\.trycloudflare\.com", line)
    if m:
        url = m.group(0)
        break
    if time.time() > t_end:
        break
if not url:
    tunnel.kill()
    sys.exit("Cloudflare tüneli açılamadı. Tekrar başlatın.")

env = dict(os.environ, F_STUDIO_PUBLIC_URL=url, F_STUDIO_PAIR_CODE=code, HOST="127.0.0.1", PORT="7860")
server = subprocess.Popen([sys.executable, "app.py"], env=env)
threading.Thread(target=lambda: [None for _ in tunnel.stdout], daemon=True).start()  # tünel çıktısını tüket

# Sunucu cevap verince adresi yayınla (uygulama hazır olmayan adrese bağlanmasın)
for _ in range(180):
    if server.poll() is not None:
        tunnel.kill()
        sys.exit("Sunucu açılamadı (yukarıdaki hataya bakın).")
    try:
        urllib.request.urlopen("http://127.0.0.1:7860/api/health", timeout=5)
        break
    except urllib.error.HTTPError:  # 401 (şifre) de olsa sunucu ayakta
        break
    except Exception:
        time.sleep(2)

# Uygulama bu adresi eşleşme koduyla bulur (yalnızca adres yayınlanır, şifre değil)
try:
    urllib.request.urlopen(urllib.request.Request(f"https://ntfy.sh/fstudio-{code}", data=url.encode(), method="POST"), timeout=15)
except Exception as e:
    print("Uyarı: adres eşleşme koduna yayınlanamadı, uygulamaya adresi elle girin.", e)

print("\n" + "=" * 60)
print(f"  Kayıt ekranı (telefonda aç):  {url}")
print(f"  Eşleşme kodu (uygulamaya bir kez gir):  {code}")
print("  Kullanıcı adı: herhangi bir şey   Şifre: yazdığın şifre")
print("=" * 60 + "\n  Bu hücre çalıştığı sürece sunucu açık kalır.\n", flush=True)
rc = server.wait()
tunnel.kill()
print("Sunucu kapandı.", flush=True)
sys.exit(rc)
