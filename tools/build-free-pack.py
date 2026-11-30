#!/usr/bin/env python3
"""Türkiye'de yasal olarak ÜCRETSİZ (reklamlı ya da reklamsız) izlenebilen filmlerin paketini (free.json.gz) üretir.

Kaynak: TMDB "nerede izlenir" verisi (JustWatch sağlar). Her film için Türkçe ad, özet, afiş, puan,
türler ve hangi platformda ücretsiz olduğu kaydedilir. Filmler o platformun kendi sitesinde/uygulamasında açılır;
uygulama hiçbir film dosyasını barındırmaz.
TMDB anahtarı ortamın ağ vekili tarafından eklenir (TMDB_TOKEN değişkeni varsa o kullanılır).
Kullanım: python3 tools/build-free-pack.py <çıktı.json.gz>
"""
import gzip, json, os, sys, time, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

OUT = sys.argv[1] if len(sys.argv) > 1 else "free.json.gz"
TOKEN = os.environ.get("TMDB_TOKEN")
API = "https://api.themoviedb.org/3/"
REGION = "TR"
# Ücretli platformlar: JustWatch bunları bazen "ücretsiz" (deneme/promosyon) diye işaretliyor; alınmaz.
PAID = {"Netflix", "Amazon Prime Video", "Amazon Video", "Disney Plus", "Apple TV Store", "HBO Max", "MUBI", "TOD TV",
        "Exxen", "TV+", "Tivibu", "D-Smart Go", "Shahid VIP", "Crunchyroll", "Sun Nxt", "YouTube Premium", "Hoichoi",
        "Curiosity Stream", "Magellan TV", "BroadwayHD", "Dekkoo", "WOW Presents Plus", "Eventive", "DOCSVILLE",
        "True Story", "DocAlliance Films"}


def get(path, **params):
    url = API + path + "?" + urllib.parse.urlencode(params)
    headers = {"Authorization": f"Bearer {TOKEN}"} if TOKEN else {}
    for i in range(6):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=60) as r:
                return json.loads(r.read())
        except urllib.error.HTTPError as e:
            if e.code == 429 or e.code >= 500:
                time.sleep(2 + i * 2); continue
            raise
        except Exception:
            time.sleep(2 + i * 2)
    return None


def discover(provider, mono):
    """Bir platformun Türkiye'de ücretsiz/reklamlı filmleri (en popülerden aza)."""
    out, page = [], 1
    while True:
        d = get("discover/movie", watch_region=REGION, with_watch_providers=provider, with_watch_monetization_types=mono,
                language="tr-TR", sort_by="popularity.desc", include_adult="false", page=page) or {}
        out += d.get("results", [])
        if page >= min(d.get("total_pages", 0), 500):
            return out
        page += 1


def main():
    genres = {g["id"]: g["name"] for g in (get("genre/movie/list", language="tr-TR") or {}).get("genres", [])}
    providers = [p for p in (get("watch/providers/movie", watch_region=REGION, language="tr-TR") or {}).get("results", [])
                 if p["provider_name"] not in PAID and "Amazon Channel" not in p["provider_name"]]
    films = {}
    jobs = [(p, m) for p in providers for m in ("free", "ads")]
    with ThreadPoolExecutor(8) as ex:
        for (p, mono), results in zip(jobs, ex.map(lambda j: discover(j[0]["provider_id"], j[1]), jobs)):
            for r in results:
                f = films.setdefault(r["id"], {"r": r, "p": {}})
                f["p"].setdefault(p["provider_name"], mono)
            if results:
                print(f"{p['provider_name']:<30} {mono:<5} {len(results)}")
    items = []
    for fid, f in films.items():
        r = f["r"]
        if (r.get("vote_count") or 0) < 1 and not r.get("poster_path"):
            continue  # bilgisi olmayan kayıtları alma
        items.append({
            "id": fid,
            "t": r.get("title") or r.get("original_title"),
            "o": r.get("original_title") if r.get("original_title") != r.get("title") else None,
            "y": int(r["release_date"][:4]) if (r.get("release_date") or "")[:4].isdigit() else None,
            "d": r.get("overview") or None,
            "p": r.get("poster_path"),
            "b": r.get("backdrop_path"),
            "v": round(r.get("vote_average") or 0, 1),
            "n": r.get("vote_count") or 0,
            "pop": round(r.get("popularity") or 0, 2),
            "l": r.get("original_language"),
            "g": [genres[g] for g in r.get("genre_ids", []) if g in genres],
            # platform -> "free" (reklamsız) / "ads" (reklamlı)
            "w": f["p"],
        })
    items.sort(key=lambda x: -x["pop"])
    pack = {"img": "https://image.tmdb.org/t/p/", "region": REGION, "made": int(time.time()),
            "source": "TMDB + JustWatch", "items": items}
    with gzip.open(OUT, "wt", encoding="utf-8") as fh:
        json.dump(pack, fh, ensure_ascii=False, separators=(",", ":"))
    recent = sum(1 for i in items if (i["y"] or 0) >= 2000)
    print(f"\n{len(items)} film ({recent} tanesi 2000 ve sonrası) -> {OUT}")


if __name__ == "__main__":
    main()
