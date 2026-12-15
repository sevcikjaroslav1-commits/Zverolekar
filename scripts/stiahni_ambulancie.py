#!/usr/bin/env python3
"""Vyberie všetky veterinárne ambulancie na Slovensku z OpenStreetMap (denný výpis Geofabrik)
a uloží ich do app/src/main/assets/vets.json. Ručné opravy sú v data/opravy.json.
Potrebuje program osmium (apt install osmium-tool).
Údaje © prispievatelia OpenStreetMap, licencia ODbL."""
import datetime, json, math, pathlib, re, subprocess, tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/vets.json"
FIX = ROOT / "data/opravy.json"
PBF = ["https://download.geofabrik.de/europe/slovakia-latest.osm.pbf",
       "https://download.openstreetmap.fr/extracts/europe/slovakia-latest.osm.pbf",
       "https://download.openstreetmap.fr/extracts/europe/slovakia.osm.pbf"]
KRAJE = {"SK-BL": "BA", "SK-TA": "TT", "SK-TC": "TN", "SK-NI": "NR",
         "SK-ZI": "ZA", "SK-BC": "BB", "SK-PV": "PO", "SK-KI": "KE"}


def load():
    """Vráti (prvky ambulancií, sídla, hranice krajov)."""
    with tempfile.TemporaryDirectory() as tmp:
        t = pathlib.Path(tmp)
        for url in PBF:
            r = subprocess.run(["curl", "-fsSL4", "--retry", "4", "--retry-all-errors", "--retry-delay", "15", "--connect-timeout", "30",
                                "--speed-limit", "20000", "--speed-time", "60",
                                "-A", "Zverolekar-app/1.0 (VESPAL s. r. o.)", "-o", str(t / "sk.pbf"), url])
            if r.returncode == 0:
                print("Zdroj:", url, (t / "sk.pbf").stat().st_size >> 20, "MB", flush=True)
                break
        else:
            raise SystemExit("Výpis Slovenska sa nepodarilo stiahnuť.")

        def export(name, *filters):
            subprocess.run(["osmium", "tags-filter", "-O", "-o", t / f"{name}.pbf", t / "sk.pbf", *filters], check=True)
            subprocess.run(["osmium", "export", "-O", "-u", "type_id", "-f", "geojsonseq", "-x", "print_record_separator=false",
                            "-o", t / f"{name}.seq", t / f"{name}.pbf"], check=True)
            return [json.loads(x) for x in (t / f"{name}.seq").read_text("utf-8").splitlines() if x.strip()]

        feats = export("body", "nwr/amenity=veterinary", "n/place=city,town,village")
        borders = export("kraje", "r/ISO3166-2=" + ",".join(KRAJE))
    vets, places = {}, []
    for f in feats:
        g, p = f["geometry"], f["properties"]
        pts = list(points(g["coordinates"]))
        lon = (min(x for x, _ in pts) + max(x for x, _ in pts)) / 2
        lat = (min(y for _, y in pts) + max(y for _, y in pts)) / 2
        if p.get("amenity") == "veterinary":
            k, n = f["id"][0], int(f["id"][1:])
            typ, n = (("way", n // 2) if n % 2 == 0 else ("relation", n // 2)) if k == "a" else ({"n": "node", "w": "way", "r": "relation"}[k], n)
            vets[typ, n] = {"type": typ, "id": n, "lat": lat, "lon": lon, "tags": p}
        elif p.get("place") and p.get("name") and g["type"] == "Point":
            places.append((p["name"], lat, lon, p["place"]))
    regions = {}
    for f in borders:
        k = KRAJE.get(f["properties"].get("ISO3166-2"))
        g = f["geometry"]
        if k and g["type"] in ("Polygon", "MultiPolygon"):
            regions.setdefault(k, []).extend([g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"])
    if len(regions) != 8:
        raise SystemExit(f"Chýbajú hranice krajov, našli sa len: {sorted(regions)}")
    return list(vets.values()), places, regions


def points(c):
    if isinstance(c[0], (int, float)):
        yield c[0], c[1]
    else:
        for x in c:
            yield from points(x)


def inside(lon, lat, ring):
    r = False
    for (x1, y1, *_), (x2, y2, *_) in zip(ring, ring[1:]):
        if (y1 > lat) != (y2 > lat) and lon < (x2 - x1) * (lat - y1) / (y2 - y1) + x1:
            r = not r
    return r


def region(lon, lat, regions):
    for k, polys in regions.items():
        if any(inside(lon, lat, p[0]) and not any(inside(lon, lat, h) for h in p[1:]) for p in polys):
            return k
    return None


def km(a, b, c, d):
    p = math.pi / 180
    h = math.sin((c - a) * p / 2) ** 2 + math.cos(a * p) * math.cos(c * p) * math.sin((d - b) * p / 2) ** 2
    return 12742 * math.asin(math.sqrt(h))


def phone(t):
    for k in ("phone", "contact:phone", "mobile", "contact:mobile", "phone:mobile", "emergency:phone"):
        if t.get(k):
            n = re.split(r"[;,/]| or ", t[k])[0]
            n = re.sub(r"\(0\)", "", n)
            n = re.sub(r"[^\d+]", "", n)
            if n.startswith("00"):
                n = "+" + n[2:]
            elif n.startswith("0"):
                n = "+421" + n[1:]
            elif n.startswith("421"):
                n = "+" + n
            if len(n) >= 10:
                return n
    return ""


def convert(el, kraj, places):
    t = el.get("tags", {})
    la = el.get("lat") or el.get("center", {}).get("lat")
    lo = el.get("lon") or el.get("center", {}).get("lon")
    if la is None or lo is None or "disused" in t or t.get("access") == "private":
        return None
    city = t.get("addr:city") or t.get("addr:place") or ""
    if not city and places:
        city = min(places, key=lambda p: km(la, lo, p[1], p[2]))[0]
    street = t.get("addr:street", "")
    num = t.get("addr:streetnumber") or t.get("addr:housenumber") or t.get("addr:conscriptionnumber") or ""
    web = (t.get("website") or t.get("contact:website") or t.get("url") or "").split(";")[0].strip()
    if web and not web.startswith("http"):
        web = "https://" + web
    hours = t.get("opening_hours", "").strip()
    v = {"id": el["type"][0] + str(el["id"]), "n": (t.get("name:sk") or t.get("name") or t.get("operator") or "").strip(),
         "la": round(la, 6), "lo": round(lo, 6), "c": city, "a": f"{street} {num}".strip(), "k": kraj,
         "p": phone(t), "w": web, "h": hours}
    if t.get("emergency") == "yes" or hours.startswith("24/7"):
        v["e"] = 1
    return v


def main():
    els, places, regions = load()
    vets, towns = {}, []
    for name, lat, lon, kind in places:
        if kind in ("city", "town") and region(lon, lat, regions):
            towns.append([name, round(lat, 4), round(lon, 4)])
    for e in els:
        kraj = region(e["lon"], e["lat"], regions)  # výpis zasahuje kúsok za hranice
        v = convert(e, kraj, places) if kraj else None
        if v:
            vets[v["id"]] = v
    for k in KRAJE.values():
        print(f"{k}: {sum(v['k'] == k for v in vets.values())}")
    fix = json.loads(FIX.read_text("utf-8")) if FIX.exists() else {}
    for i in fix.get("skryt", []):
        vets.pop(i, None)
    for i, ch in fix.get("upravit", {}).items():
        if i in vets:
            vets[i].update(ch)
    for v in fix.get("pridat", []):
        vets[v["id"]] = v
    # rovnaká ambulancia zapísaná dvakrát (bod aj budova)
    items = []
    for v in sorted(vets.values(), key=lambda v: -sum(bool(x) for x in v.values())):
        same = next((o for o in items if km(v["la"], v["lo"], o["la"], o["lo"]) < 0.06
                     and (not v["n"] or v["n"].lower() == o["n"].lower())), None)
        if same is None:
            items.append(v)
        else:  # doplň, čo v lepšom zázname chýba (telefón, hodiny, pohotovosť)
            for k, x in v.items():
                if x and not same.get(k):
                    same[k] = x
    items = [{k: x for k, x in v.items() if x != ""} for v in sorted(items, key=lambda v: (v["k"], v["c"], v["n"]))]
    old = json.loads(OUT.read_text("utf-8")) if OUT.exists() else {"items": []}
    if len(items) < 50 or len(items) < 0.6 * len(old["items"]):
        raise SystemExit(f"Podozrivo málo ambulancií ({len(items)}), starý súbor nechávam.")
    towns.sort()
    if items == old["items"] and towns == old.get("towns"):
        print("Bez zmeny.")
        return
    OUT.parent.mkdir(parents=True, exist_ok=True)
    rows = ",\n".join(json.dumps(v, ensure_ascii=False, separators=(",", ":")) for v in items)
    OUT.write_text('{"updated":"%s",\n"towns":%s,\n"items":[\n%s\n]}\n' % (
        datetime.date.today().isoformat(), json.dumps(towns, ensure_ascii=False, separators=(",", ":")), rows), "utf-8")
    c = lambda f: sum(1 for v in items if f in v)
    print(f"Spolu {len(items)}: telefón {c('p')}, hodiny {c('h')}, web {c('w')}, pohotovosť {c('e')}")


if __name__ == "__main__":
    main()
