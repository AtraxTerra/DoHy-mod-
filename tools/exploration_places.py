#!/usr/bin/env python3
"""Les lieux des contrats d'exploration : des villes et des sites reels, pour la carte de la Terre.

    python3 -I tools/exploration_places.py --build <ne_10m_populated_places.geojson>
    python3 -I tools/exploration_places.py --check

Les villes viennent de Natural Earth (« Populated Places », 1:10 000 000, domaine public) : les
capitales des pays et les villes de rang 0 a 4 (celles qu'une carte du monde nomme ; le rang 4
apporte Marseille, Florence ou Manchester, et des villes du Grand Nord, la ou il n'y a rien
d'autre). Les sites (sommets, merveilles, chutes) sont choisis ici, avec leurs coordonnees. Le nom
francais de Natural Earth est garde, sans accents (regle des chaines du mod) ; deux villes du meme
nom dans le meme pays prennent leur region entre parentheses. Le pays du fichier n'est qu'un
repere : le jeu affiche celui que la grille de la carte donne au lieu.

Un lieu est donne en latitude et longitude : il vaut pour toute carte calee sur le globe. Le jeu
place le lieu sur sa carte et ne propose que ceux qui tombent sur une terre.
"""
import json
import os
import re
import sys
import unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "data", "exploration.json")

# Les reglages, ecrits avec les lieux : voir BALANCE.md, § des contrats d'exploration.
SETTINGS = {
    "daily": 3,
    "radius": 48,
    "per_block": 2.5,
    "minimum": 1500,
    "first_visit": 0.5,
    "bands": [
        {"id": "near", "label": "Proche", "min": 150, "max": 1000, "global_xp": 5, "color": "#22E558"},
        {"id": "mid", "label": "Lointaine", "min": 1000, "max": 3000, "global_xp": 10, "color": "#30C5FF"},
        {"id": "far", "label": "Expedition", "min": 3000, "max": 8000, "global_xp": 15, "color": "#B65BD9"},
    ],
    "milestones": [
        {"places": 10, "money": 20000},
        {"places": 25, "money": 60000},
        {"places": 50, "money": 150000},
        {"places": 100, "money": 400000},
        {"places": 200, "money": 1000000},
        {"places": 400, "money": 2500000},
    ],
}

# Les sites : un sommet, une merveille, une chute d'eau... (nom, latitude, longitude, pays).
SITES = [
    ("Mont Everest", 27.988, 86.925, "NPL"),
    ("Kilimandjaro", -3.067, 37.356, "TZA"),
    ("Mont Blanc", 45.833, 6.865, "FRA"),
    ("Mont Fuji", 35.361, 138.727, "JPN"),
    ("Grand Canyon", 36.107, -112.113, "USA"),
    ("Uluru", -25.344, 131.037, "AUS"),
    ("Machu Picchu", -13.163, -72.545, "PER"),
    ("Chutes du Niagara", 43.096, -79.038, "CAN"),
    ("Chutes Victoria", -17.924, 25.857, "ZWE"),
    ("Pyramides de Gizeh", 29.979, 31.134, "EGY"),
    ("Petra", 30.329, 35.444, "JOR"),
    ("Taj Mahal", 27.175, 78.042, "IND"),
    ("Angkor Vat", 13.413, 103.867, "KHM"),
    ("Grande Muraille", 40.359, 116.017, "CHN"),
    ("Stonehenge", 51.179, -1.826, "GBR"),
    ("Mont Saint-Michel", 48.636, -1.512, "FRA"),
    ("Mont Elbrouz", 43.350, 42.445, "RUS"),
    ("Aconcagua", -32.653, -70.011, "ARG"),
    ("Denali", 63.069, -151.007, "USA"),
    ("Erg Chebbi", 31.145, -4.020, "MAR"),
    ("Chichen Itza", 20.684, -88.568, "MEX"),
    ("Teotihuacan", 19.693, -98.844, "MEX"),
    ("Mont Kailash", 31.068, 81.312, "CHN"),
    ("Chutes d'Iguazu", -25.695, -54.437, "ARG"),
    ("Salar d'Uyuni", -20.134, -67.489, "BOL"),
    ("Cap de Bonne-Esperance", -34.357, 18.474, "ZAF"),
    ("Cap Nord", 71.173, 25.784, "NOR"),
    ("Mont Ararat", 39.702, 44.298, "TUR"),
    ("Mont Sinai", 28.539, 33.975, "EGY"),
    ("Borobudur", -7.608, 110.204, "IDN"),
    ("Neuschwanstein", 47.558, 10.750, "DEU"),
    ("Pompei", 40.746, 14.499, "ITA"),
    ("Cappadoce", 38.643, 34.829, "TUR"),
    ("Mont Olympe", 40.086, 22.358, "GRC"),
    ("Yellowstone", 44.428, -110.589, "USA"),
    ("Mont Rushmore", 43.879, -103.459, "USA"),
    ("Volcan Etna", 37.751, 14.993, "ITA"),
    ("Mont Kenya", -0.152, 37.308, "KEN"),
    ("Delta du Danube", 45.167, 29.333, "ROU"),
    ("Monument Valley", 36.998, -110.098, "USA"),
    ("Cervin", 45.976, 7.658, "CHE"),
    ("Fjord de Geiranger", 62.101, 7.094, "NOR"),
    ("Baie d'Ha Long", 20.910, 107.184, "VNM"),
    ("Lac Louise", 51.417, -116.216, "CAN"),
    ("Torres del Paine", -50.942, -73.407, "CHL"),
    ("Ile de Paques", -27.113, -109.350, "CHL"),
    ("Serengeti", -2.333, 34.833, "TZA"),
    ("Tassili n'Ajjer", 25.500, 9.000, "DZA"),
    ("Mont Cook", -43.595, 170.142, "NZL"),
    ("Lac Baikal", 51.853, 104.872, "RUS"),
    ("Kilauea", 19.407, -155.283, "USA"),
    ("Dune du Pilat", 44.589, -1.213, "FRA"),
    ("Gorges du Verdon", 43.750, 6.333, "FRA"),
    ("Grotte de Lascaux", 45.054, 1.168, "FRA"),
]

EXCLUDED = ("Scientific station", "Meteorological Station")
MAX_RANK = 4
MAX_LATITUDE = 75.0


def plain(text):
    text = text.replace("\u0153", "oe").replace("\u0152", "OE").replace("\u2019", "'").replace("\u00df", "ss")
    return "".join(ch for ch in unicodedata.normalize("NFKD", text) if not unicodedata.combining(ch)).strip()


def slug(text):
    return re.sub(r"[^a-z0-9]+", "_", plain(text).lower()).strip("_")


def render(data):
    """Le fichier : les reglages comme d'habitude, un lieu par ligne (1 200 lieux se relisent mieux ainsi)."""
    head = {key: value for key, value in data.items() if key != "places"}
    text = json.dumps(head, indent=2, ensure_ascii=False)
    lines = ",\n".join("    " + json.dumps(place, ensure_ascii=False) for place in data["places"])
    return text[:-2] + ',\n  "places": [\n' + lines + "\n  ]\n}\n"


def build(source):
    with open(source, encoding="utf-8") as handle:
        features = json.load(handle)["features"]
    found = []
    for feature in features:
        p = feature["properties"]
        capital = p.get("FEATURECLA") == "Admin-0 capital"
        if p.get("FEATURECLA") in EXCLUDED or not (capital or p.get("SCALERANK", 99) <= MAX_RANK):
            continue
        if abs(p["LATITUDE"]) > MAX_LATITUDE or not p.get("ADM0_A3"):
            continue
        name = plain(p.get("NAME_FR") or p.get("NAME") or "")
        if not name or not name.isascii():
            name = plain(p.get("NAME") or "")
        if not name or not name.isascii():
            continue
        found.append({"name": name, "region": plain(p.get("ADM1NAME") or ""), "country": p["ADM0_A3"],
                      "lat": round(p["LATITUDE"], 4), "lon": round(p["LONGITUDE"], 4),
                      "kind": "capital" if capital else "city"})
    # deux villes du meme nom dans le meme pays : la region les distingue
    same = {}
    for entry in found:
        same.setdefault((slug(entry["name"]), entry["country"]), []).append(entry)
    places = {}
    for (key, country), entries in same.items():
        for entry in entries:
            name = entry["name"]
            if len(entries) > 1 and entry["region"].isascii() and entry["region"]:
                name = name + " (" + entry["region"] + ")"
            ident = slug(name) + "_" + country.lower()
            if ident in places:
                continue
            places[ident] = {"id": ident, "name": name, "country": country, "lat": entry["lat"],
                             "lon": entry["lon"], "kind": entry["kind"]}
    for name, lat, lon, country in SITES:
        key = slug(name) + "_" + country.lower()
        places[key] = {"id": key, "name": name, "country": country, "lat": lat, "lon": lon, "kind": "site"}
    data = {
        "_comment": "Contrats d'exploration : trois destinations par jour sur la carte de la Terre, et le carnet "
                    "des lieux visites. Villes : Natural Earth, Populated Places 1:10m (domaine public), "
                    "capitales et rangs 0 a 4 ; sites choisis a la main. Genere par tools/exploration_places.py "
                    "--build ; relu au demarrage du monde.",
    }
    data.update(SETTINGS)
    data["places"] = sorted(places.values(), key=lambda place: place["id"])
    with open(OUT, "w", encoding="utf-8") as handle:
        handle.write(render(data))
    kinds = {}
    for place in data["places"]:
        kinds[place["kind"]] = kinds.get(place["kind"], 0) + 1
    print(f"{len(data['places'])} lieux : {kinds}")


def check():
    """Sans le fichier de Natural Earth (la CI ne l'a pas) : la forme, les reglages, et l'ecriture."""
    with open(OUT, encoding="utf-8") as handle:
        text = handle.read()
    data = json.loads(text)
    problems = []
    if render(data) != text:
        problems.append("data/exploration.json n'est pas ecrit comme --build l'ecrit")
    for key, value in SETTINGS.items():
        if data.get(key) != value:
            problems.append("reglage different du script : " + key)
    names = [name for name, _, _, _ in SITES]
    if len(names) != len(set(names)):
        problems.append("site en double dans le script")
    ids = [place["id"] for place in data["places"]]
    if len(ids) != len(set(ids)):
        problems.append("identifiants en double")
    for place in data["places"]:
        if plain(place["name"]) != place["name"] or not place["name"].isascii():
            problems.append("accent dans " + place["name"])
        if not (-90 <= place["lat"] <= 90 and -180 <= place["lon"] <= 180):
            problems.append("coordonnees hors du globe : " + place["id"])
    bands = data["bands"]
    if any(band["min"] >= band["max"] for band in bands):
        problems.append("une bande d'eloignement vide")
    if problems:
        print("\n".join(problems))
        sys.exit(1)
    print(f"Exploration : {len(data['places'])} lieux, {len(bands)} bandes, {len(data['milestones'])} paliers")


if __name__ == "__main__":
    if len(sys.argv) >= 3 and sys.argv[1] == "--build":
        build(sys.argv[2])
    elif len(sys.argv) >= 2 and sys.argv[1] == "--check":
        check()
    else:
        sys.exit(__doc__)
