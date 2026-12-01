#!/usr/bin/env python3
"""Yggdrasil : l'Atelier des maitrises, le Grand cristal d'Arcanium et l'ecran des maitrises.

    python3 -I tools/yggdrasil_assets.py --import Yggdrasil-1.11.0.pala [--preview DOSSIER]
    python3 -I tools/yggdrasil_assets.py --check

Les modeles, textures, sons et icones viennent du jar Yggdrasil 1.11.0 (Paladium Games), fourni par
le joueur ; credit dans le README (« Credits des textures »). Le jar n'est pas dans le depot :
--import ne sert qu'a les reprendre, la CI ne fait que --check.

Ce que --import reprend :

  - les deux modeles Bedrock (models/blocks/crystal et seat : geometrie copiee telle quelle, lue par
    client/rpg/BedrockModel) et leurs animations, normalisees par tools/rpg_entities.py ;
  - leurs textures ;
  - les icones d'objet des deux blocs (32 x 32), rendues ici en logiciel depuis leur geometrie (le
    rendu de tools/palapet_assets.py) ; les particules sont les petites textures du jar ;
  - les sons de l'atelier (idle, open), passes en mono par ffmpeg ;
  - les icones de l'ecran (gemme, cadenas, coche, fleche) et les formes des maitrises (losange,
    carre, etoile : fond, bord, contour), des SVG rendus en PNG blancs par rsvg-convert, teintes par
    l'ecran.

Ecrit aussi les JSON des deux blocs (etats, modeles reduits a leurs particules : ils sont dessines
par leurs rendus), des objets et du butin, et verifie les sons declares a la main dans sounds.json
et les deux blocs dans le tag mineable/pickaxe.
"""
import io
import json
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "palamod")
DATA = os.path.join(RES, "data", "palamod")
NS = "palamod"
JAR = "assets/yggdrasil/"

# (identifiant, dossier du modele dans le jar, cote de la texture du modele)
BLOCKS = [("yggdrasil_crystal", "crystal", 720), ("yggdrasil_seat", "seat", 96)]
ICON = 32
SOUNDS = ["idle", "open"]
SOUND_EVENTS = {"yggdrasil.seat.%s" % name: "yggdrasil/seat/%s" % name for name in SOUNDS}
# Les icones de l'ecran : (svg du jar, nom, cote en pixels)
UI_ICONS = [("home/icon/gem.svg", "gem", 64), ("home/icon/lock.svg", "lock", 32), ("home/icon/check.svg", "check", 32),
            ("home/icon/unlock.svg", "unlock", 32), ("home/icon/arrow.svg", "arrow", 32)]
SHAPES = ["simple", "square", "star"]
SHAPE_PARTS = ["fill", "edge", "stroke"]
SHAPE_SIZE = 64


def copies():
    """(chemin dans le jar, chemin sous assets/palamod, verification) des fichiers copies tels quels."""
    pairs = []
    for block, folder, side in BLOCKS:
        pairs.append((JAR + "models/blocks/%s/model.json" % folder, "yggdrasil/%s/model.json" % folder, "json"))
        pairs.append((JAR + "models/blocks/%s/texture.png" % folder, "textures/yggdrasil/%s.png" % folder, (side, side)))
        pairs.append((JAR + "textures/blocks/%s.png" % folder, "textures/block/%s.png" % block, (16, 16)))
    return pairs


def svgs():
    """(svg du jar, png sous assets/palamod, cote) des images rendues par rsvg-convert."""
    icons = [(JAR + "textures/ui/" + source, "textures/gui/yggdrasil/%s.png" % name, side)
             for source, name, side in UI_ICONS]
    for shape in SHAPES:
        for part in SHAPE_PARTS:
            icons.append((JAR + "textures/ui/home/tree/%s_%s.svg" % (shape, part),
                          "textures/gui/yggdrasil/%s_%s.png" % (shape, part), SHAPE_SIZE))
    return icons


def rendered():
    names = ["yggdrasil/%s/animation.json" % folder for _b, folder, _s in BLOCKS]
    names += ["textures/item/%s.png" % block for block, _f, _s in BLOCKS]
    return names + ["sounds/yggdrasil/seat/%s.ogg" % name for name in SOUNDS]


def imported_paths():
    return [target for _s, target, _c in copies()] + [target for _s, target, _c in svgs()] + rendered()


def png_size(data):
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", data[16:24])


def png_bytes(image):
    buffer = io.BytesIO()
    image.save(buffer, format="PNG", optimize=True)
    return buffer.getvalue()


def write_bytes(relative, data):
    path = os.path.join(ASSETS, relative)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as handle:
        handle.write(data)


def mono(data, scratch, name):
    """Le son en mono (ffmpeg), meme qualite Vorbis : un son stereo ne se place pas dans le monde."""
    ffmpeg = shutil.which("ffmpeg")
    if ffmpeg is None:
        raise SystemExit("ffmpeg introuvable : il faut passer les sons de l'atelier en mono")
    source = os.path.join(scratch, name + "_stereo.ogg")
    target = os.path.join(scratch, name + ".ogg")
    with open(source, "wb") as handle:
        handle.write(data)
    subprocess.run([ffmpeg, "-loglevel", "error", "-y", "-i", source, "-ac", "1", "-c:a", "libvorbis", "-q:a", "4",
                    "-map_metadata", "-1", target], check=True)
    with open(target, "rb") as handle:
        return handle.read()


def import_from(jar, preview):
    from PIL import Image

    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import palapet_assets  # le rendu logiciel des geometries Bedrock
    import rpg_entities  # la normalisation des animations Bedrock

    rsvg = shutil.which("rsvg-convert")
    if rsvg is None:
        raise SystemExit("rsvg-convert introuvable : il rend les icones de l'ecran (SVG) en PNG")
    with zipfile.ZipFile(jar) as archive, tempfile.TemporaryDirectory() as scratch:
        names = set(archive.namelist())

        def read(source):
            if source not in names:
                raise SystemExit("%s absent du jar %s" % (source, jar))
            return archive.read(source)

        for source, target, check in copies():
            data = read(source)
            if check == "json":
                json.loads(data.decode("utf-8"))
            elif png_size(data) != check:
                raise SystemExit("%s : %s au lieu de %s" % (source, png_size(data), check))
            write_bytes(target, data)

        icons = {}
        for block, folder, _side in BLOCKS:
            raw = os.path.join(scratch, "animation.json")
            with open(raw, "wb") as handle:
                handle.write(read(JAR + "models/blocks/%s/animation.json" % folder))
            converted = rpg_entities.convert_animations(raw)
            write_bytes("yggdrasil/%s/animation.json" % folder,
                        (json.dumps(converted, separators=(",", ":")) + "\n").encode("utf-8"))
            geometry = json.loads(read(JAR + "models/blocks/%s/model.json" % folder).decode("utf-8"))[
                "minecraft:geometry"][0]
            texture = Image.open(io.BytesIO(read(JAR + "models/blocks/%s/texture.png" % folder))).convert("RGBA")
            # Le cristal fait trente-six blocs de large avec ses chaines : l'icone ne garde que le cristal.
            body = dict(geometry)
            body["bones"] = [bone for bone in geometry["bones"]
                             if not bone["name"].startswith(("chain", "ground_anchor"))]
            icon = palapet_assets.render(body, texture, ICON, yaw=-30.0, pitch=14.0, margin=1)
            write_bytes("textures/item/%s.png" % block, png_bytes(icon))
            icons[block] = icon

        for source, target, side in svgs():
            svg = os.path.join(scratch, "icon.svg")
            png = os.path.join(scratch, "icon.png")
            with open(svg, "wb") as handle:
                handle.write(read(source))
            subprocess.run([rsvg, "-w", str(side), "-h", str(side), "-a", "-o", png, svg], check=True)
            image = Image.open(png).convert("RGBA")
            # Centre dans un carre (rsvg garde les proportions du SVG) : l'ecran les pose en carre.
            square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
            square.alpha_composite(image, ((side - image.width) // 2, (side - image.height) // 2))
            write_bytes(target, png_bytes(square))

        for name in SOUNDS:
            write_bytes("sounds/yggdrasil/seat/%s.ogg" % name,
                        mono(read(JAR + "sounds/blocks/seat/%s.ogg" % name), scratch, name))

        if preview:
            os.makedirs(preview, exist_ok=True)
            for block, icon in icons.items():
                icon.resize((ICON * 8, ICON * 8), Image.NEAREST).save(os.path.join(preview, block + ".png"))
    print("Yggdrasil : %d fichiers repris de %s" % (len(imported_paths()), os.path.basename(jar)))


# -- JSON ----------------------------------------------------------------------------------------

def outputs():
    files = {}

    def put(root, path, payload):
        files[os.path.join(root, path)] = json.dumps(payload, indent=2, ensure_ascii=False) + "\n"

    for block, _folder, _side in BLOCKS:
        # Les deux blocs n'ont que leurs particules : ils sont dessines par leurs rendus.
        put(ASSETS, "models/block/%s.json" % block, {"textures": {"particle": "%s:block/%s" % (NS, block)}})
        variants = {"facing=%s" % facing: {"model": "%s:block/%s" % (NS, block)}
                    for facing in ("north", "south", "west", "east")}
        put(ASSETS, "blockstates/%s.json" % block, {"variants": variants})
        put(ASSETS, "models/item/%s.json" % block, {"parent": "minecraft:item/generated",
                                                    "textures": {"layer0": "%s:item/%s" % (NS, block)}})
        put(ASSETS, "items/%s.json" % block, {"model": {"type": "minecraft:model",
                                                         "model": "%s:item/%s" % (NS, block)}})
        put(DATA, "loot_table/blocks/%s.json" % block, {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": "%s:%s" % (NS, block)}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    return files


def check_sounds():
    problems = []
    declared = json.load(open(os.path.join(ASSETS, "sounds.json"), encoding="utf-8"))
    for event, sound in SOUND_EVENTS.items():
        entry = declared.get(event)
        expected = "%s:%s" % (NS, sound)
        names = [item if isinstance(item, str) else item.get("name") for item in (entry or {}).get("sounds", [])]
        if names != [expected]:
            problems.append("sounds.json : %s -> %s" % (event, expected))
    return problems


def check_pickaxe():
    path = os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json")
    values = json.load(open(path, encoding="utf-8"))["values"]
    return ["%s:%s manque a mineable/pickaxe" % (NS, block) for block, _f, _s in BLOCKS
            if "%s:%s" % (NS, block) not in values]


def main():
    check = "--check" in sys.argv
    jar = sys.argv[sys.argv.index("--import") + 1] if "--import" in sys.argv else None
    preview = sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None
    stale = []
    for path, content in outputs().items():
        current = open(path, encoding="utf-8").read() if os.path.exists(path) else None
        if current == content:
            continue
        if check:
            stale.append(os.path.relpath(path, ROOT))
            continue
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(content)
    if jar and not check:
        import_from(jar, preview)
    for relative in imported_paths():
        if not os.path.exists(os.path.join(ASSETS, relative)):
            stale.append("%s absent (--import Yggdrasil-1.11.0.pala)" % relative)
    stale += check_sounds()
    stale += check_pickaxe()
    if stale:
        for line in stale:
            print("::error::Yggdrasil : %s n'est pas a jour. Lance 'python3 -I tools/yggdrasil_assets.py'." % line)
        sys.exit(1)
    print("Yggdrasil : atelier, cristal, %d sons, icones et formes de l'ecran a jour" % len(SOUNDS))


if __name__ == "__main__":
    main()
