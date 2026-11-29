"""Colab başlatıcı: sunucuyu açar, Cloudflare ile https adresi alır, adresi eşleşme koduna yayınlar."""
import os
import re
import secrets
import string
import subprocess
import sys
import time
import urllib.request
from pathlib import Path

DATA = Path(os.environ["F_STUDIO_DATA"])
DATA.mkdir(parents=True, exist_ok=True)
code_file = DATA / "eslesme-kodu.txt"
if not code_file.exists():
    code_file.write_text("".join(secrets.choice(string.ascii_lowercase + string.digits) for _ in range(10)))
code = code_file.read_text().strip()

tunnel = subprocess.Popen(["/content/cloudflared", "tunnel", "--no-autoupdate", "--url", "http://127.0.0.1:7860"],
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
    sys.exit("Cloudflare tüneli açılamadı. Hücreyi tekrar çalıştırın.")

# Uygulama bu adresi eşleşme koduyla bulur (yalnızca adres yayınlanır, şifre değil)
try:
    urllib.request.urlopen(urllib.request.Request(f"https://ntfy.sh/fstudio-{code}", data=url.encode(), method="POST"), timeout=15)
except Exception as e:
    print("Uyarı: adres eşleşme koduna yayınlanamadı, uygulamaya adresi elle girin.", e)

env = dict(os.environ, F_STUDIO_PUBLIC_URL=url, F_STUDIO_PAIR_CODE=code, HOST="127.0.0.1", PORT="7860")
server = subprocess.Popen([sys.executable, "app.py"], env=env)
print("\n" + "=" * 60)
print(f"  Kayıt ekranı (telefonda aç):  {url}")
print(f"  Eşleşme kodu (uygulamaya bir kez gir):  {code}")
print("  Kullanıcı adı: herhangi bir şey   Şifre: yazdığın şifre")
print("=" * 60 + "\n  Bu hücre çalıştığı sürece sunucu açık kalır.\n", flush=True)
for line in tunnel.stdout:  # tünel çıktısını tüket (bloklanmasın)
    pass
server.wait()
