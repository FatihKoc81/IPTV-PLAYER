#!/usr/bin/env python3
"""Arşiv kataloğunu TMDB ile eşleştirip bilgi paketi (tmdb.json.gz) üretir.

Uygulamadaki ArchiveSource ile aynı aramaları yapar; her film/dizi için TMDB'de arar ve
afiş, arka plan, Türkçe ad, Türkçe özet, türler ve puanı kaydeder.
TMDB anahtarı ortamın ağ vekili tarafından eklenir (TMDB_TOKEN değişkeni varsa o kullanılır).
Kullanım: python3 tools/build-tmdb-pack.py <çıktı.json.gz>
"""
import gzip, json, os, re, sys, time, threading, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

OUT = sys.argv[1] if len(sys.argv) > 1 else "tmdb.json.gz"
TOKEN = os.environ.get("TMDB_TOKEN")
LEGAL = "(year:[1890 TO 1977] OR licenseurl:*creativecommons* OR licenseurl:*publicdomain*)"
FILM_Q = ("mediatype:movies AND collection:(Film_Noir OR SciFi_Horror OR Comedy_Films OR animationandcartoons OR "
          "silent_films OR feature_films) AND NOT collection:(classic_tv) AND " + LEGAL)
SERIES_Q = "mediatype:movies AND collection:(classic_tv) AND " + LEGAL


def get(url, headers=None, tries=5):
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers=headers or {})
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.loads(r.read())
        except urllib.error.HTTPError as e:
            if e.code == 429 or e.code >= 500:
                time.sleep(2 + i * 2); continue
            if e.code == 404:
                return None
            raise
        except Exception:
            time.sleep(2 + i * 2)
    return None


def archive(q, max_items):
    """Sayfa sınırı olmayan tarama servisi; en çok izlenenden aza sıralar."""
    out, cursor = [], None
    while True:
        url = ("https://archive.org/services/search/v1/scrape?q=" + urllib.parse.quote(q) +
               "&fields=identifier,title,year,downloads&count=10000" + (f"&cursor={cursor}" if cursor else ""))
        d = get(url) or {}
        out += d.get("items", [])
        cursor = d.get("cursor")
        if not cursor:
            break
    out.sort(key=lambda x: -int(x.get("downloads") or 0))
    return out[:max_items]


def tmdb(path, **params):
    params.setdefault("language", "tr-TR")
    url = "https://api.themoviedb.org/3" + path + "?" + urllib.parse.urlencode(params)
    h = {"Accept": "application/json"}
    if TOKEN:
        h["Authorization"] = "Bearer " + TOKEN
    return get(url, h)


def norm(s):
    s = s.lower()
    s = re.sub(r"\(.*?\)|\[.*?\]", " ", s)
    s = re.sub(r"[^a-z0-9çğıöşü ]", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def clean_title(t, series):
    t = re.sub(r"(?i)\b(public domain episodes|complete series|tv show|tv series|full episodes|episodes|full movie|"
               r"feature film|colorized|restored|hd|1080p|720p|dvdrip)\b", " ", t)
    t = re.sub(r"\(\s*\d{4}\s*\)", " ", t)
    t = re.sub(r"\s*[-–|:]\s*$", "", t)
    if series:
        t = re.split(r"\s+[-–:]\s+|\s+(?:S\d+E\d+|Season \d+|Episode \d+)", t, maxsplit=1, flags=re.I)[0]
    return re.sub(r"\s+", " ", t).strip(" -–:|.")


def year_of(d):
    y = str(d.get("year") or "")[:4]
    if y.isdigit():
        return int(y)
    m = re.search(r"\b(18|19|20)\d{2}\b", d.get("title") or "")
    return int(m.group(0)) if m else None


def match(d, series, genres):
    title = d.get("title") or ""
    if isinstance(title, list):
        title = title[0]
    q = clean_title(title, series)
    if len(q) < 2:
        return None
    y = year_of(d)
    kind = "tv" if series else "movie"
    params = {"query": q, "include_adult": "false"}
    if y and not series:
        params["year"] = y
    res = (tmdb("/search/" + kind, **params) or {}).get("results") or []
    if not res and y and not series:
        res = (tmdb("/search/" + kind, query=q, include_adult="false") or {}).get("results") or []
        res = [r for r in res if abs(int((r.get("release_date") or "0")[:4] or 0) - y) <= 1]
    if not res:
        return None
    r = res[0]
    orig = r.get("original_title") or r.get("original_name") or ""
    tname = r.get("title") or r.get("name") or ""
    # Yılsız aramada isim tutmuyorsa alma (yanlış eşleşmeyi önle)
    if not y and norm(q) not in (norm(orig), norm(tname)):
        return None
    if not r.get("poster_path") and not r.get("overview"):
        return None
    rd = r.get("release_date") or r.get("first_air_date") or ""
    out = {
        "id": r.get("id"),
        "t": tname, "p": r.get("poster_path"), "b": r.get("backdrop_path"),
        "v": round(r.get("vote_average") or 0, 1), "n": r.get("vote_count") or 0,
        "g": [genres[kind].get(g) for g in r.get("genre_ids", []) if genres[kind].get(g)],
        "y": int(rd[:4]) if rd[:4].isdigit() else None,
        "l": r.get("original_language"),
    }
    ov = r.get("overview") or ""
    if not ov:  # Türkçe özet yoksa İngilizce
        en = tmdb("/" + kind + "/%d" % r["id"], language="en-US") or {}
        ov = en.get("overview") or ""
    if ov:
        out["d"] = ov[:400]
    return out


def main():
    genres = {k: {g["id"]: g["name"] for g in (tmdb("/genre/%s/list" % k) or {}).get("genres", [])} for k in ("movie", "tv")}
    films = archive(FILM_Q, 22000)
    series = archive(SERIES_Q, 8000)
    print(f"arşiv: {len(films)} film, {len(series)} dizi", flush=True)
    pack, lock, done = {}, threading.Lock(), [0]
    jobs = [(d, False) for d in films] + [(d, True) for d in series]

    def work(job):
        d, s = job
        try:
            m = match(d, s, genres)
        except Exception:
            m = None
        with lock:
            done[0] += 1
            if m:
                pack[d["identifier"]] = m
            if done[0] % 1000 == 0:
                print(f"{done[0]}/{len(jobs)} işlendi, {len(pack)} eşleşti", flush=True)

    with ThreadPoolExecutor(12) as ex:
        list(ex.map(work, jobs))
    data = {"v": 1, "built": int(time.time()), "img": "https://image.tmdb.org/t/p/", "items": pack}
    with gzip.open(OUT, "wt", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
    print(f"bitti: {len(pack)} eşleşme -> {OUT} ({os.path.getsize(OUT)//1024} KB)", flush=True)


if __name__ == "__main__":
    main()
