#!/usr/bin/env python3
"""Türkiye'de yasal olarak ÜCRETSİZ (reklamlı ya da reklamsız) izlenebilen filmlerin paketini (free.json.gz) üretir.

Kaynak: TMDB "nerede izlenir" verisi (JustWatch sağlar). Her film için Türkçe ad, özet, afiş, puan,
türler ve hangi platformda ücretsiz olduğu kaydedilir. Filmler o platformun kendi sitesinde/uygulamasında açılır;
uygulama hiçbir film dosyasını barındırmaz.
TMDB anahtarı ortamın ağ vekili tarafından eklenir (TMDB_TOKEN değişkeni varsa o kullanılır).
Kullanım: python3 tools/build-free-pack.py <çıktı.json.gz> [--tv]   (--tv: filmler yerine diziler)
"""
import gzip, json, os, sys, time, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

ARGS = [a for a in sys.argv[1:] if not a.startswith("--")]
TV = "--tv" in sys.argv
KIND = "tv" if TV else "movie"
OUT = ARGS[0] if ARGS else ("free-tv.json.gz" if TV else "free.json.gz")
TOKEN = os.environ.get("TMDB_TOKEN")
API = "https://api.themoviedb.org/3/"
REGION = "TR"
MIN_DATE = os.environ.get("RELEASE_DATE_GTE", "1980-01-01")
MAX_DATE = os.environ.get("RELEASE_DATE_LTE", "2100-12-31")
LANGUAGE_PRIORITY = [x.strip().lower() for x in os.environ.get("LANGUAGE_PRIORITY", "tr,en").split(",") if x.strip()]
# Shahid ve Crunchyroll'un reklamlı ücretsiz katmanı var; yalnızca "ads" kayıtları alınır (abonelik değil).
# Ücretli platformlar: JustWatch bunları bazen "ücretsiz" (deneme/promosyon) diye işaretliyor; alınmaz.
PAID = {"Netflix", "Amazon Prime Video", "Amazon Video", "Disney Plus", "Apple TV Store", "HBO Max", "MUBI", "TOD TV",
        "Exxen", "TV+", "Tivibu", "D-Smart Go", "Sun Nxt", "YouTube Premium", "Hoichoi",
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
    """Bir platformun Türkiye'de ücretsiz/reklamlı filmleri ya da dizileri (en popülerden aza)."""
    out, page = [], 1
    while True:
        d = get(f"discover/{KIND}", watch_region=REGION, with_watch_providers=provider, with_watch_monetization_types=mono,
                language="tr-TR", sort_by="popularity.desc", include_adult="false", page=page) or {}
        out += d.get("results", [])
        if page >= min(d.get("total_pages", 0), 500):
            return out
        page += 1


def title(r): return r.get("title") or r.get("name") or orig(r)
def orig(r): return r.get("original_title") or r.get("original_name")
def date(r): return r.get("release_date") or r.get("first_air_date") or ""


def main():
    genres = {g["id"]: g["name"] for g in (get(f"genre/{KIND}/list", language="tr-TR") or {}).get("genres", [])}
    providers = [p for p in (get(f"watch/providers/{KIND}", watch_region=REGION, language="tr-TR") or {}).get("results", [])
                 if p["provider_name"] not in PAID and "Amazon Channel" not in p["provider_name"]]
    films = {}
    ads_only = {"Shahid VIP", "Crunchyroll"}
    jobs = [(p, m) for p in providers for m in ("free", "ads") if not (m == "free" and p["provider_name"] in ads_only)]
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
            "t": title(r),
            "o": orig(r) if orig(r) != title(r) else None,
            "y": int(date(r)[:4]) if date(r)[:4].isdigit() else None,
            "rd": date(r) or None,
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
    # Ayrıntılar: süre, oyuncular, yönetmen/yapımcı, Türkiye yaş sınırı (detay ekranında gösterilir)
    def detail(it):
        extra = "credits,content_ratings" if TV else "credits,release_dates"
        d = get(f"{KIND}/{it['id']}", language="tr-TR", append_to_response=extra) or {}
        if TV:
            rt = (d.get("episode_run_time") or [None])[0]
            boss = [c["name"] for c in d.get("created_by", [])][:2]
            rating = next((r.get("rating") for r in (d.get("content_ratings") or {}).get("results", []) if r.get("iso_3166_1") == "TR"), None)
            if d.get("number_of_seasons"): it["s"] = d["number_of_seasons"]
        else:
            rt = d.get("runtime")
            boss = [c["name"] for c in (d.get("credits") or {}).get("crew", []) if c.get("job") == "Director"][:2]
            rating = None
            for r in (d.get("release_dates") or {}).get("results", []):
                if r.get("iso_3166_1") in ("TR", "US"):
                    c = next((x.get("certification") for x in r.get("release_dates", []) if x.get("certification")), None)
                    if c and (rating is None or r["iso_3166_1"] == "TR"): rating = c
        if rt: it["r"] = rt
        cast = [c["name"] for c in (d.get("credits") or {}).get("cast", [])][:3]
        if cast: it["c"] = cast
        if boss: it["dr"] = boss
        if rating: it["a"] = rating
    with ThreadPoolExecutor(16) as ex:
        list(ex.map(detail, items))
    # Uygulama filtresi: yalnızca sağlayıcısı olan ve tarih aralığına uyan içerikler.
    items = [i for i in items if i.get("rd") and MIN_DATE <= i["rd"] <= MAX_DATE and i.get("w")]
    # Dil önceliği sıralamadır; Türkçe/İngilizce dışındaki diller katalogdan silinmez.
    lang_rank = {lang: idx for idx, lang in enumerate(LANGUAGE_PRIORITY)}
    items.sort(key=lambda x: (lang_rank.get((x.get("l") or "").lower(), len(lang_rank)), -x["pop"]))
    pack = {"img": "https://image.tmdb.org/t/p/", "region": REGION, "made": int(time.time()),
            "source": "TMDB + JustWatch",
            "filter": {"media_types": [KIND], "release_date_gte": MIN_DATE, "release_date_lte": MAX_DATE,
                       "language_priority": LANGUAGE_PRIORITY, "include_streamable_only": True, "include_free_sources": True},
            "items": items}
    with gzip.open(OUT, "wt", encoding="utf-8") as fh:
        json.dump(pack, fh, ensure_ascii=False, separators=(",", ":"))
    recent = sum(1 for i in items if (i["y"] or 0) >= 2000)
    print(f"\n{len(items)} {'dizi' if TV else 'film'} ({recent} tanesi 2000 ve sonrası) -> {OUT}")


if __name__ == "__main__":
    main()
