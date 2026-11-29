#!/usr/bin/env bash
# Yeni sürüm yayınla: APK derle -> GitLab paket deposuna yükle -> sürüm (release) oluştur.
# Kullanım: tools/release-gitlab.sh <surum_numarasi> "<notlar>"
# GitLab anahtarı ortamdaki ağ vekili tarafından eklenir (bu oturumda); başka yerde
# GITLAB_TOKEN değişkeni verilirse o kullanılır.
set -euo pipefail
N="$1"; NOTES="${2:-}"
PID=89623403
API=https://gitlab.com/api/v4/projects/$PID
AUTH=()
[ -n "${GITLAB_TOKEN:-}" ] && AUTH=(-H "PRIVATE-TOKEN: $GITLAB_TOKEN")
cd "$(dirname "$0")/.."
./gradlew --no-daemon -q assembleRelease -PversionCode="$N"
APK=app/build/outputs/apk/release/app-release.apk
cp "$APK" IPTV-Player.apk
curl -sSf "${AUTH[@]}" --upload-file "$APK" "$API/packages/generic/iptv-player/1.0.$N/IPTV-Player.apk" > /dev/null
URL="$API/packages/generic/iptv-player/1.0.$N/IPTV-Player.apk"
python3 - "$N" "$NOTES" "$URL" > /tmp/release.json <<'PY'
import json, sys
n, notes, url = sys.argv[1:]
print(json.dumps({"name": f"IPTV Player 1.0.{n}", "tag_name": f"v1.0.{n}", "ref": "main",
  "description": notes or f"Sürüm 1.0.{n}",
  "assets": {"links": [{"name": "IPTV-Player.apk", "url": url, "direct_asset_path": "/IPTV-Player.apk", "link_type": "package"}]}}))
PY
curl -sSf "${AUTH[@]}" -H "Content-Type: application/json" --data-binary @/tmp/release.json "$API/releases" \
  | python3 -c "import json,sys; d=json.load(sys.stdin); print('Yayınlandı:', d['tag_name'], d['_links']['self'])"
