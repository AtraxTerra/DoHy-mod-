#!/usr/bin/env python3
"""PalaFoundry : la Fonderie ancestrale, son modele, son ecran, ses sons et sa cinematique.

    python3 -I tools/palafoundry_assets.py --import PalaFoundry-1.5.0.pala [--preview DOSSIER]
    python3 -I tools/palafoundry_assets.py --check

Le modele, les images de l'ecran, les sons et la video d'ouverture viennent du jar PalaFoundry 1.5.0
(Paladium Games), fourni par le joueur ; credit dans le README (« Credits des textures »). Le jar n'est
pas dans le depot : --import ne sert qu'a les reprendre, la CI ne fait que --check.

Ce que --import reprend :

  - le modele Bedrock de la forge (models/blocks/foundry_forge : geometrie copiee telle quelle, lue
    par client/rpg/BedrockModel ; il n'a pas d'animation) et sa texture ;
  - l'icone d'objet de la forge (32 x 32), rendue ici en logiciel depuis sa geometrie (le rendu de
    tools/palapet_assets.py) ;
  - les images de l'ecran : le fond quadrille, les boutons FORGER et RECUPERER, le titre OBJET FORGE
    et son reflet ;
  - les sons de l'ecran (ouverture, musique, forge, recuperation, quatre souffles), stereo : ils se
    jouent dans l'interface, pas dans le monde ;
  - la video d'ouverture (foundry_intro.mp4, 960 x 1080 : l'image en haut, son masque en bas), passee
    par ffmpeg en 149 images de 160 x 90 a 30 images par seconde (le dessin est en pixels de 6 x 6 :
    160 x 90 est sa vraie taille), l'image et son masque reunis en RGBA, rangees en planche de 12
    colonnes (textures/gui/foundry/intro.png, 1920 x 1170).

Ecrit aussi les JSON de la forge et de ses parties (etats, modeles reduits a leurs particules : la
forge est dessinee par son rendu, les parties sont invisibles), de l'objet et du butin, et verifie
les sons declares a la main dans sounds.json et les deux blocs dans le tag mineable/pickaxe.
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
JAR = "assets/palafoundry/"

FORGE = "foundry_forge"
PART = "foundry_forge_part"
ICON = 32
PARTICLE = "minecraft:block/polished_blackstone_bricks"

# Les images de l'ecran : (nom dans le jar et ici, taille attendue)
GUI = [("background", (1569, 898)), ("forge", (396, 65)), ("recover", (396, 65)), ("forged", (462, 150)),
       ("forged_shine", (462, 150))]
SOUNDS = ["open", "music", "forge", "recover", "whoosh1", "whoosh2", "whoosh3", "whoosh4"]
SOUND_EVENTS = {
    "foundry.open": ["foundry/open"],
    "foundry.music": ["foundry/music"],
    "foundry.navigate": ["foundry/whoosh1", "foundry/whoosh2", "foundry/whoosh3", "foundry/whoosh4"],
    "foundry.forge": ["foundry/forge"],
    "foundry.recover": ["foundry/recover"],
}

# La cinematique : 30 images par seconde, 160 x 90, 12 colonnes.
INTRO_FPS = 30
INTRO_FRAMES = 149
INTRO_W = 160
INTRO_H = 90
INTRO_COLUMNS = 12
INTRO_ROWS = (INTRO_FRAMES + INTRO_COLUMNS - 1) // INTRO_COLUMNS
INTRO_SIZE = (INTRO_W * INTRO_COLUMNS, INTRO_H * INTRO_ROWS)


def copies():
    """(chemin dans le jar, chemin sous assets/palamod, verification) des fichiers copies tels quels."""
    pairs = [(JAR + "models/blocks/foundry_forge/model.json", "foundry/forge/model.json", "json"),
             (JAR + "models/blocks/foundry_forge/texture.png", "textures/foundry/forge.png", (256, 256))]
    for name, size in GUI:
        pairs.append((JAR + "textures/gui/foundry/%s.png" % name, "textures/gui/foundry/%s.png" % name, size))
    for name in SOUNDS:
        pairs.append((JAR + "sounds/gui/foundry/%s.ogg" % name, "sounds/foundry/%s.ogg" % name, "ogg"))
    return pairs


def rendered():
    return ["textures/item/%s.png" % FORGE, "textures/gui/foundry/intro.png"]


def imported_paths():
    return [target for _s, target, _c in copies()] + rendered()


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


def intro_atlas(video, scratch):
    """La video en planche : l'image (moitie haute) et son masque (moitie basse) reunis en RGBA."""
    from PIL import Image

    ffmpeg = shutil.which("ffmpeg")
    if ffmpeg is None:
        raise SystemExit("ffmpeg introuvable : il decoupe la video d'ouverture en images")
    source = os.path.join(scratch, "intro.mp4")
    with open(source, "wb") as handle:
        handle.write(video)
    frames = os.path.join(scratch, "frames")
    os.makedirs(frames, exist_ok=True)
    for half, offset in (("color", 0), ("alpha", 540)):
        subprocess.run([ffmpeg, "-loglevel", "error", "-y", "-i", source, "-vf",
                        "fps=%d,crop=960:540:0:%d,scale=%d:%d:flags=area" % (INTRO_FPS, offset, INTRO_W, INTRO_H),
                        os.path.join(frames, half + "_%03d.png")], check=True)
    atlas = Image.new("RGBA", INTRO_SIZE, (0, 0, 0, 0))
    for index in range(INTRO_FRAMES):
        color_path = os.path.join(frames, "color_%03d.png" % (index + 1))
        alpha_path = os.path.join(frames, "alpha_%03d.png" % (index + 1))
        if not os.path.exists(color_path):
            # La video s'arrete une image plus tot : la derniere se repete (elle est transparente).
            color_path = os.path.join(frames, "color_%03d.png" % index)
            alpha_path = os.path.join(frames, "alpha_%03d.png" % index)
        color = Image.open(color_path).convert("RGB")
        alpha = Image.open(alpha_path).convert("L")
        frame = color.convert("RGBA")
        frame.putalpha(alpha)
        column = index % INTRO_COLUMNS
        row = index // INTRO_COLUMNS
        atlas.paste(frame, (column * INTRO_W, row * INTRO_H))
    return atlas


def import_from(jar, preview):
    from PIL import Image

    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import palapet_assets  # le rendu logiciel des geometries Bedrock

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
            elif check == "ogg":
                if data[:4] != b"OggS":
                    raise SystemExit("%s : ce n'est pas un Ogg" % source)
            elif png_size(data) != check:
                raise SystemExit("%s : %s au lieu de %s" % (source, png_size(data), check))
            if isinstance(check, tuple) and source.endswith("background.png"):
                # Le fond fait un mega-octet : recompresse sans perte.
                data = png_bytes(Image.open(io.BytesIO(data)).convert("RGBA"))
            write_bytes(target, data)

        geometry = json.loads(read(JAR + "models/blocks/foundry_forge/model.json").decode("utf-8"))[
            "minecraft:geometry"][0]
        texture = Image.open(io.BytesIO(read(JAR + "models/blocks/foundry_forge/texture.png"))).convert("RGBA")
        # De biais : la forge fait cinq blocs de large, de face elle tiendrait sur huit pixels de haut.
        icon = palapet_assets.render(geometry, texture, ICON, yaw=-60.0, pitch=30.0, margin=1)
        write_bytes("textures/item/%s.png" % FORGE, png_bytes(icon))

        atlas = intro_atlas(read(JAR + "videos/foundry_intro.mp4"), scratch)
        write_bytes("textures/gui/foundry/intro.png", png_bytes(atlas))

        if preview:
            os.makedirs(preview, exist_ok=True)
            icon.resize((ICON * 8, ICON * 8), Image.NEAREST).save(os.path.join(preview, FORGE + ".png"))
            atlas.save(os.path.join(preview, "intro.png"))
    print("PalaFoundry : %d fichiers repris de %s" % (len(imported_paths()), os.path.basename(jar)))


# -- JSON ----------------------------------------------------------------------------------------

def outputs():
    files = {}

    def put(root, path, payload):
        files[os.path.join(root, path)] = json.dumps(payload, indent=2, ensure_ascii=False) + "\n"

    # La forge et ses parties n'ont que leurs particules : la forge est dessinee par son rendu, ses
    # parties ne se voient pas (elles portent les collisions du modele).
    put(ASSETS, "models/block/%s.json" % FORGE, {"textures": {"particle": PARTICLE}})
    variants = {"facing=%s" % facing: {"model": "%s:block/%s" % (NS, FORGE)}
                for facing in ("north", "south", "west", "east")}
    put(ASSETS, "blockstates/%s.json" % FORGE, {"variants": variants})
    put(ASSETS, "blockstates/%s.json" % PART, {"variants": {"": {"model": "%s:block/%s" % (NS, FORGE)}}})
    put(ASSETS, "models/item/%s.json" % FORGE, {"parent": "minecraft:item/generated",
                                                "textures": {"layer0": "%s:item/%s" % (NS, FORGE)}})
    put(ASSETS, "items/%s.json" % FORGE, {"model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, FORGE)}})
    put(DATA, "loot_table/blocks/%s.json" % FORGE, {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": "%s:%s" % (NS, FORGE)}],
        "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    # Une partie ne lache rien : casser une partie casse la forge, qui tombe depuis son bloc.
    put(DATA, "loot_table/blocks/%s.json" % PART, {"type": "minecraft:block", "pools": []})
    return files


def check_sounds():
    problems = []
    declared = json.load(open(os.path.join(ASSETS, "sounds.json"), encoding="utf-8"))
    for event, sounds in SOUND_EVENTS.items():
        entry = declared.get(event)
        expected = ["%s:%s" % (NS, sound) for sound in sounds]
        names = [item if isinstance(item, str) else item.get("name") for item in (entry or {}).get("sounds", [])]
        if names != expected:
            problems.append("sounds.json : %s -> %s" % (event, ", ".join(expected)))
    return problems


def check_pickaxe():
    path = os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json")
    values = json.load(open(path, encoding="utf-8"))["values"]
    return ["%s:%s manque a mineable/pickaxe" % (NS, block) for block in (FORGE, PART)
            if "%s:%s" % (NS, block) not in values]


def check_sizes():
    """Les images reprises gardent leur taille : l'ecran et la planche de la cinematique en dependent."""
    problems = []
    expected = {target: check for _s, target, check in copies() if isinstance(check, tuple)}
    expected["textures/item/%s.png" % FORGE] = (ICON, ICON)
    expected["textures/gui/foundry/intro.png"] = INTRO_SIZE
    for relative, size in expected.items():
        path = os.path.join(ASSETS, relative)
        if not os.path.exists(path):
            continue
        with open(path, "rb") as handle:
            actual = png_size(handle.read(24))
        if actual != size:
            problems.append("%s : %s au lieu de %s" % (relative, actual, size))
    return problems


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
            stale.append("%s absent (--import PalaFoundry-1.5.0.pala)" % relative)
    stale += check_sizes()
    stale += check_sounds()
    stale += check_pickaxe()
    if stale:
        for line in stale:
            print("::error::PalaFoundry : %s n'est pas a jour. Lance 'python3 -I tools/palafoundry_assets.py'." % line)
        sys.exit(1)
    print("PalaFoundry : forge, ecran, cinematique (%d images) et %d sons a jour" % (INTRO_FRAMES, len(SOUNDS)))


if __name__ == "__main__":
    main()
