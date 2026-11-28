#!/usr/bin/env python3
"""PalaLoyalty : le Gashapon, la piece doree et l'ecran de fidelite.

    python3 -I tools/palaloyalty_assets.py --import PalaLoyalty-1.7.0.pala [--preview DOSSIER]
    python3 -I tools/palaloyalty_assets.py --check

Le Gashapon, la piece doree, les sons et les images de l'ecran de fidelite viennent du jar
PalaLoyalty 1.7.0 (Paladium Games), fourni par le joueur ; credit dans le README (« Credits des
textures »). Le jar n'est pas dans le depot : --import ne sert qu'a les reprendre, la CI ne fait
que --check.

Ce que --import reprend :

  - la geometrie GeckoLib du Gashapon (gecko/model, copiee telle quelle : c'est la geometrie
    Bedrock que lit client/rpg/BedrockModel) et ses cinq animations (idle, open_green, open_blue,
    open_purple, open_gold), normalisees par tools/rpg_entities.py ;
  - sa texture, une bande animee de 31 images (gecko/textures/gashapon.png et son .mcmeta, deux
    ticks par image) : decoupee ici en 31 textures, que GashaponRenderer fait defiler (le moteur
    des modeles ne lit pas les .mcmeta) ;
  - l'icone du Gashapon (32 x 32, comme la cage des familiers), rendue ici en logiciel depuis sa
    geometrie (le rendu de tools/palapet_assets.py) ; les particules du Gashapon sont un carre de
    sa texture, reduit a 16 x 16 ;
  - l'icone de la piece doree (16 x 16) : sa face orange et son anneau dore, poses l'un sur l'autre
    comme sur le modele du jar (TOKEN_FACE, TOKEN_RING), doubles ;
  - les cinq sons du Gashapon, passes en mono par ffmpeg (un son stereo ne se place pas dans le
    monde : on l'entendrait partout pareil) ;
  - les images de l'ecran de fidelite : les rubans des jours (gris, vert, rouge, et ceux du
    septieme jour), le cadenas et le motif du septieme jour (une bande a la forme de sa carte,
    PATTERN_BAND, reduite de moitie).

Ecrit aussi les JSON du Gashapon (etats de bloc sur deux blocs de haut, modele reduit a ses
particules : il est dessine par GashaponRenderer), de la piece doree, le butin et la recette.
Verifie enfin ce qui s'ecrit a la main : les sons dans sounds.json, et le Gashapon dans le tag
mineable/pickaxe (sans lui, il ne tomberait pas).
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
JAR = "assets/palaloyalty/"

FRAMES = 31
FRAME = 256
GASHAPON_ICON = 32
# La piece doree, dans sa texture (64 x 64) : la face orange, et l'anneau dore au centre ajoure.
TOKEN_FACE = (10, 0, 18, 8)
TOKEN_RING = (19, 0, 27, 8)
# Les particules : la vitre du dome, dans la premiere image de la texture (reduite a 16 x 16).
PARTICLE = (0, 0, 32, 32)
SOUNDS = ["idle", "open_green", "open_blue", "open_purple", "open_gold"]
RIBBONS = ["gray", "green", "red", "day7", "day7_green", "day7_red"]
# La bande du motif du septieme jour (1 093 x 1 195) : a la forme de sa carte, sous le rayon de lumiere.
PATTERN_BAND = (0, 330, 1093, 503)
# Les evenements sonores (declares a la main dans sounds.json, verifies ici).
SOUND_EVENTS = {"loyalty.gashapon.%s" % name: "loyalty/gashapon/%s" % name for name in SOUNDS}


def copies():
    """(chemin dans le jar, chemin sous assets/palamod, verification) des fichiers copies tels quels."""
    pairs = [(JAR + "gecko/model/gashapon.geo.json", "loyalty/gashapon/model.json", "json")]
    for ribbon in RIBBONS:
        pairs.append((JAR + "textures/gui/dailyreward/ribbon/%s.png" % ribbon,
                      "textures/gui/loyalty/ribbon_%s.png" % ribbon, "png"))
    pairs.append((JAR + "textures/gui/dailyreward/locked.png", "textures/gui/loyalty/locked.png", "png"))
    return pairs


def frames():
    return ["textures/loyalty/gashapon/frame_%02d.png" % index for index in range(FRAMES)]


def rendered():
    """Les fichiers produits ici depuis le jar (images decoupees, rendues, reduites ; sons en mono)."""
    names = frames() + ["textures/item/gashapon.png", "textures/block/gashapon.png",
                        "textures/item/gold_token.png", "textures/gui/loyalty/day7_pattern.png",
                        "loyalty/gashapon/animation.json"]
    return names + ["sounds/loyalty/gashapon/%s.ogg" % name for name in SOUNDS]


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


def mono(data, scratch, name):
    """Le son en mono (ffmpeg), meme qualite Vorbis : un son stereo ne se place pas dans le monde."""
    ffmpeg = shutil.which("ffmpeg")
    if ffmpeg is None:
        raise SystemExit("ffmpeg introuvable : il faut passer les sons du Gashapon en mono")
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
            elif png_size(data) is None:
                raise SystemExit("%s : pas un PNG" % source)
            write_bytes(target, data)

        raw = os.path.join(scratch, "animation.json")
        with open(raw, "wb") as handle:
            handle.write(read(JAR + "gecko/animation/gashapon.animations.json"))
        converted = rpg_entities.convert_animations(raw)
        write_bytes("loyalty/gashapon/animation.json",
                    (json.dumps(converted, separators=(",", ":")) + "\n").encode("utf-8"))

        strip = Image.open(io.BytesIO(read(JAR + "gecko/textures/gashapon.png"))).convert("RGBA")
        if strip.size != (FRAME, FRAME * FRAMES):
            raise SystemExit("texture du Gashapon : %s au lieu de %s" % (strip.size, (FRAME, FRAME * FRAMES)))
        meta = json.loads(read(JAR + "gecko/textures/gashapon.png.mcmeta").decode("utf-8"))
        if meta.get("animation", {}).get("frametime") != 2:
            raise SystemExit("texture du Gashapon : deux ticks par image attendus, lu %s" % meta)
        images = [strip.crop((0, index * FRAME, FRAME, (index + 1) * FRAME)) for index in range(FRAMES)]
        for index, image in enumerate(images):
            write_bytes(frames()[index], png_bytes(image))

        geometry = json.loads(read(JAR + "gecko/model/gashapon.geo.json").decode("utf-8"))["minecraft:geometry"][0]
        # L'icone : la machine seule (les lumieres et les lettres du jackpot sont des effets).
        body = dict(geometry)
        body["bones"] = [bone for bone in geometry["bones"]
                         if bone["name"] not in ("vfx", "light_1", "light_2", "light_3", "light_4", "vfx_win",
                                                 "j", "a", "t", "c", "k", "o", "p")]
        icon = palapet_assets.render(body, images[0], GASHAPON_ICON, yaw=-30.0, pitch=12.0, margin=1)
        write_bytes("textures/item/gashapon.png", png_bytes(icon))
        write_bytes("textures/block/gashapon.png",
                    png_bytes(images[0].crop(PARTICLE).resize((16, 16), Image.LANCZOS)))

        token_texture = Image.open(io.BytesIO(read(JAR + "textures/item/texture.png"))).convert("RGBA")
        if token_texture.size != (64, 64):
            raise SystemExit("texture de la piece doree : %s au lieu de (64, 64)" % (token_texture.size,))
        face = token_texture.crop(TOKEN_FACE)
        token = Image.alpha_composite(face, token_texture.crop(TOKEN_RING)).resize((16, 16), Image.NEAREST)
        write_bytes("textures/item/gold_token.png", png_bytes(token))

        pattern = Image.open(io.BytesIO(read(JAR + "textures/gui/dailyreward/day7_pattern.png"))).convert("RGBA")
        if pattern.size != (1093, 1195):
            raise SystemExit("motif du septieme jour : %s au lieu de (1093, 1195)" % (pattern.size,))
        band = pattern.crop(PATTERN_BAND)
        half = band.resize((band.width // 2, band.height // 2), Image.LANCZOS)
        write_bytes("textures/gui/loyalty/day7_pattern.png", png_bytes(half))

        for name in SOUNDS:
            write_bytes("sounds/loyalty/gashapon/%s.ogg" % name,
                        mono(read(JAR + "sounds/gashapon/%s.ogg" % name), scratch, name))

        if preview:
            os.makedirs(preview, exist_ok=True)
            icon.resize((GASHAPON_ICON * 4, GASHAPON_ICON * 4), Image.NEAREST).save(
                os.path.join(preview, "gashapon.png"))
            token.resize((16 * 16, 16 * 16), Image.NEAREST).save(os.path.join(preview, "gold_token.png"))
    print("PalaLoyalty : %d fichiers repris de %s" % (len(imported_paths()), os.path.basename(jar)))


# -- JSON ----------------------------------------------------------------------------------------

def outputs():
    files = {}

    def put(root, path, payload):
        files[os.path.join(root, path)] = json.dumps(payload, indent=2, ensure_ascii=False) + "\n"

    # Le Gashapon n'a que ses particules : il est dessine par GashaponRenderer, sur deux blocs de haut.
    put(ASSETS, "models/block/gashapon.json", {"textures": {"particle": "%s:block/gashapon" % NS}})
    put(ASSETS, "blockstates/gashapon.json", {"variants": {
        "facing=%s,half=%s" % (facing, half): {"model": "%s:block/gashapon" % NS}
        for facing in ("north", "south", "west", "east") for half in ("lower", "upper")}})
    for item in ("gashapon", "gold_token"):
        put(ASSETS, "models/item/%s.json" % item, {"parent": "minecraft:item/generated",
                                                    "textures": {"layer0": "%s:item/%s" % (NS, item)}})
        put(ASSETS, "items/%s.json" % item, {"model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, item)}})
    # Le Gashapon tombe de sa moitie basse seulement.
    put(DATA, "loot_table/blocks/gashapon.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": "%s:gashapon" % NS}],
        "conditions": [{"condition": "minecraft:survives_explosion"},
                       {"condition": "minecraft:block_state_property", "block": "%s:gashapon" % NS,
                        "properties": {"half": "lower"}}]}]})
    # PalaLoyalty n'en donne pas (le Gashapon est pose au spawn de Paladium) : la notre. Un dome de
    # verre, des capsules (les blocs d'or), un distributeur pour la poignee.
    put(DATA, "recipe/gashapon.json", {
        "type": "minecraft:crafting_shaped", "category": "misc",
        "pattern": ["GGG", "GOG", "RDR"],
        "key": {"G": "minecraft:glass", "O": "minecraft:gold_block", "R": "minecraft:red_concrete",
                "D": "minecraft:dispenser"},
        "result": {"id": "%s:gashapon" % NS, "count": 1}})
    return files


def check_sounds():
    """Chaque evenement du Gashapon est declare dans sounds.json et pointe vers son fichier."""
    problems = []
    path = os.path.join(ASSETS, "sounds.json")
    declared = json.load(open(path, encoding="utf-8"))
    for event, sound in SOUND_EVENTS.items():
        entry = declared.get(event)
        expected = "%s:%s" % (NS, sound)
        names = [item if isinstance(item, str) else item.get("name") for item in (entry or {}).get("sounds", [])]
        if names != [expected]:
            problems.append("sounds.json : %s -> %s" % (event, expected))
    return problems


def check_pickaxe():
    """Le Gashapon se casse a la pioche : sans le tag, il ne tomberait pas (requiresCorrectToolForDrops)."""
    path = os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json")
    values = json.load(open(path, encoding="utf-8"))["values"]
    return [] if "%s:gashapon" % NS in values else ["%s:gashapon manque a mineable/pickaxe" % NS]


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
            stale.append("%s absent (--import PalaLoyalty-1.7.0.pala)" % relative)
    stale += check_sounds()
    stale += check_pickaxe()
    if stale:
        for line in stale:
            print("::error::PalaLoyalty : %s n'est pas a jour. Lance 'python3 -I tools/palaloyalty_assets.py'." % line)
        sys.exit(1)
    print("PalaLoyalty : Gashapon (%d images), piece doree, %d sons, ecran de fidelite a jour"
          % (FRAMES, len(SOUNDS)))


if __name__ == "__main__":
    main()
