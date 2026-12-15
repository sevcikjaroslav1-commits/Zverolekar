#!/usr/bin/env python3
"""Stiahne všetky veterinárne ambulancie na Slovensku z OpenStreetMap (Overpass API)
a uloží ich do app/src/main/assets/vets.json. Ručné opravy sú v data/opravy.json.
Údaje © prispievatelia OpenStreetMap, licencia ODbL."""
import datetime, json, math, pathlib, re, sys, time, urllib.parse, urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/vets.json"
FIX = ROOT / "data/opravy.json"
SERVERS = ["https://overpass-api.de/api/interpreter",
           "https://overpass.kumi.systems/api/interpreter",
           "https://overpass.private.coffee/api/interpreter"]
KRAJE = {"SK-BL": "BA", "SK-TA": "TT", "SK-TC": "TN", "SK-NI": "NR",
         "SK-ZI": "ZA", "SK-BC": "BB", "SK-PV": "PO", "SK-KI": "KE"}
QUERY = """[out:json][timeout:180];
area["ISO3166-2"="%s"]["boundary"="administrative"]->.a;
nwr["amenity"="veterinary"](area.a);out center tags;
node["place"~"^(city|town|village)$"]["name"](area.a);out;"""


def overpass(q):
    err = None
    for attempt in range(6):
        url = SERVERS[attempt % len(SERVERS)]
        try:
            req = urllib.request.Request(url, urllib.parse.urlencode({"data": q}).encode(),
                                         {"User-Agent": "Zverolekar-app/1.0 (VESPAL s. r. o.)"})
            with urllib.request.urlopen(req, timeout=200) as r:
                d = json.load(r)
            if d.get("remark"):
                raise RuntimeError(d["remark"])
            return d["elements"]
        except Exception as e:  # preťažený server: skús ďalší
            err = e
            print(f"  {url}: {e}", file=sys.stderr)
            time.sleep(10 + 10 * attempt)
    raise SystemExit(f"Overpass nedostupný: {err}")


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
    vets, towns = {}, []
    for iso, kraj in KRAJE.items():
        els = overpass(QUERY % iso)
        places = [(e["tags"]["name"], e["lat"], e["lon"]) for e in els if "place" in e.get("tags", {})]
        towns += [[e["tags"]["name"], round(e["lat"], 4), round(e["lon"], 4)] for e in els
                  if e.get("tags", {}).get("place") in ("city", "town")]
        n = 0
        for e in els:
            if e.get("tags", {}).get("amenity") == "veterinary":
                v = convert(e, kraj, places)
                if v:
                    vets[v["id"]] = v
                    n += 1
        print(f"{kraj}: {n}")
        time.sleep(4)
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
