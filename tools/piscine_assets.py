#!/usr/bin/env python3
"""Le ratelier de piscine : le fut de piscine de NTM NEXT (hbm:machine_waste_drum) en 3D.

    python3 -I tools/piscine_assets.py                  ecrit les textures, modeles et etats
    python3 -I tools/piscine_assets.py --check          verifie qu'ils sont a jour (CI)
    python3 -I tools/piscine_assets.py --preview DOSSIER
                                                        ecrit aussi des apercus (textures, ratelier)

Le bloc de NTM NEXT est un cube texture. DoHy le redessine en ratelier de stockage, comme ceux
des piscines de combustible use : un caisson d'acier borate ouvert par le haut, fait de seize tubes
carres ; les quatre d'angle portent l'oeil de levage, les douze autres sont les alveoles, une par
case de son inventaire. Chaque alveole pleine montre
un assemblage de combustible (crayons, grilles, tete et anse) ; la propriete `fill` (0 a 12),
ajoutee au bloc de NTM par DoHy, dit combien il y en a.

Sous l'eau, du combustible chaud luit en bleu (la lueur de Tcherenkov) : la propriete `glow` (0 a 3)
allume un voile bleu translucide et lumineux dans chaque alveole pleine.

Tout est decrit ici en boites (pixels, 16 par bloc), avec les uv automatiques du jeu. Le script
ecrit les textures (dessinees pixel par pixel, rien n'est copie de NTM), les modeles du ratelier
et des douze assemblages, l'etat du bloc (multipart, sous assets/hbm : il remplace celui de NTM)
et la definition de l'objet ; et l'echangeur de piscine de DoHy (textures, modele, etat, objet).

Le fut d'origine et son fonctionnement sont l'oeuvre de l'equipe de NTM NEXT (HBM, movblock et
les contributeurs de Warfactory) ; DoHy n'en change que l'apparence et le rend noyable.
"""

import hashlib
import io
import json
import math
import os
import random
import sys

try:
    from PIL import Image
except ImportError:  # la CI n'a pas Pillow : --check verifie alors le JSON, pas les images
    Image = None

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
RES = os.path.join(ROOT, "src", "main", "resources")
ASSETS = os.path.join(RES, "assets")
DIR = "block/piscine"  # sous textures/ et models/ de dohy

# --------------------------------------------------------------------------------------------
# Les textures : 16 x 16, dessinees ici
# --------------------------------------------------------------------------------------------


def rgb(hex_color):
    hex_color = hex_color.lstrip("#")
    return tuple(int(hex_color[i:i + 2], 16) for i in (0, 2, 4))


# L'acier borate des rateliers : un gris un peu bleute, brosse en long.
STEEL_HI = rgb("cfd6da")
STEEL_LT = rgb("b7c0c5")
STEEL = rgb("a2acb1")
STEEL_MD = rgb("8d979c")
STEEL_DK = rgb("737d82")
STEEL_DD = rgb("5b6368")
STEEL_XD = rgb("41484c")
HOLE = rgb("23292c")
# Les assemblages : le zircaloy des crayons, les grilles d'espacement, l'acier des tetes.
ZIRC_HI = rgb("e4e6dd")
ZIRC = rgb("c9ccc0")
ZIRC_DK = rgb("8f9488")
ZIRC_XD = rgb("666b60")
# Le jaune des yeux de levage.
HAZARD_Y = rgb("d9a92b")
HAZARD_K = rgb("2b2a26")


class Tex:
    def __init__(self, name):
        self.img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.rng = random.Random(int(hashlib.md5(name.encode()).hexdigest()[:8], 16))

    def px(self, x, y, color, jitter=0, alpha=255):
        j = self.rng.randint(-jitter, jitter) if jitter else 0
        self.img.putpixel((x % 16, y % 16), tuple(max(0, min(255, c + j)) for c in color[:3]) + (alpha,))

    def rect(self, x0, y0, x1, y1, color, jitter=0):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.px(x, y, color, jitter)

    def brushed(self, colors, jitter=3):
        """De l'acier brosse : chaque colonne garde sa teinte, a peine variee en long."""
        for x in range(16):
            base = self.rng.choice(colors)
            for y in range(16):
                self.px(x, y, base, jitter)


def tex_acier(t):
    """L'acier des cloisons, du fond et des chants."""
    t.brushed([STEEL, STEEL, STEEL_LT, STEEL_MD])


def tex_paroi(t):
    """Le flanc du ratelier, fait des tubes des alveoles soudes cote a cote : une soudure tous les
    4 pixels, le bord du haut, une plaque d'identification, et en bas une lumiere par alveole pour
    que l'eau circule de bas en haut."""
    t.brushed([STEEL, STEEL_LT, STEEL_MD])
    for x in range(16):
        t.px(x, 0, STEEL_HI)
        t.px(x, 1, STEEL_DK)
    for seam in (0, 4, 8, 12):
        for y in range(2, 16):
            t.px(seam, y, STEEL_DK, 2)
            t.px(seam + 1, y, STEEL_HI if y % 3 else STEEL_LT, 2)
    for x0 in (1, 5, 9, 13):
        for dx in (0, 1):
            t.px(x0 + dx, 10, STEEL_DK)
            t.px(x0 + dx, 11, STEEL_XD)
            t.px(x0 + dx, 12, HOLE)
    plate = rgb("d8d2b8")
    t.rect(9, 4, 12, 6, plate)
    t.px(10, 4, rgb("b9b39a"))
    for x in (9, 10, 11):
        t.px(x, 6, STEEL_DK)
    for x in range(16):
        t.px(x, 13, STEEL_DK, 2)


def tex_capot(t):
    """Le capot des alveoles d'angle (les quatre coins de 4 x 4) : une plaque, et l'oeil ou
    s'accroche la pince de levage."""
    t.brushed([STEEL, STEEL_LT])
    for ox in (0, 12):
        for oz in (0, 12):
            for i in range(4):
                t.px(ox + i, oz, STEEL_HI)
                t.px(ox, oz + i, STEEL_HI)
                t.px(ox + i, oz + 3, STEEL_DK)
                t.px(ox + 3, oz + i, STEEL_DK)
            t.px(ox + 1, oz + 1, HAZARD_Y)
            t.px(ox + 2, oz + 1, HOLE)
            t.px(ox + 1, oz + 2, HOLE)
            t.px(ox + 2, oz + 2, HAZARD_Y)


def tex_fond(t):
    """Le fond des alveoles : de l'acier sombre, un trou d'ecoulement au milieu de chacune."""
    t.brushed([STEEL_DK, STEEL_DD, STEEL_DK], 2)
    for cx in (2, 6, 10, 14):
        for cz in (2, 6, 10, 14):
            t.px(cx - 1, cz - 1, HOLE)
            t.px(cx, cz - 1, HOLE)
            t.px(cx - 1, cz, HOLE)
            t.px(cx, cz, STEEL_XD)


def tex_dessous(t):
    """Le dessous du caisson."""
    t.brushed([STEEL_DD, STEEL_DK], 2)


def tex_assemblage(t):
    """Le flanc d'un assemblage : des crayons de zircaloy (une colonne sur deux), deux grilles
    d'espacement, et l'embout du bas en acier."""
    for x in range(16):
        rod = ZIRC if x % 2 == 0 else ZIRC_DK
        for y in range(16):
            t.px(x, y, rod, 2)
    for grid in (5, 9):
        for x in range(16):
            t.px(x, grid, ZIRC_HI, 2)
            t.px(x, grid + 1, ZIRC_XD if x % 2 else ZIRC_DK)
    for y in (12, 13):
        for x in range(16):
            t.px(x, y, STEEL_DK if y == 12 else STEEL_DD, 2)


def tex_assemblage_tete(t):
    """La tete d'un assemblage, vue de dessus (un motif tous les 4 pixels, centre sur chaque
    alveole) et de cote : une plaque claire, un lisere sombre, quatre trous de passage d'eau ; c'est
    elle qu'on voit du bord de la piscine, au fond de chaque alveole pleine."""
    for y in range(16):
        for x in range(16):
            tx, ty = x % 4, y % 4
            edge = tx in (0, 3) or ty in (0, 3)
            t.px(x, y, STEEL_LT if edge else ZIRC_HI, 2)
    for cx in (2, 6, 10, 14):
        for cz in (2, 6, 10, 14):
            t.px(cx - 1, cz - 1, STEEL_DK)
            t.px(cx, cz, STEEL_DK)


COLD_BLUE = rgb("3f7fd8")
COLD_DARK = rgb("27508c")
HOT_RED = rgb("c8432f")
HOT_DARK = rgb("7f2a1e")


def tex_echangeur_cote(t):
    """Le flanc de l'echangeur : un cadre d'acier, les plaques d'echange en lames sombres, et deux
    brides de tuyau, la bleue (caloporteur froid, en haut) et la rouge (chaud, en bas)."""
    t.brushed([STEEL, STEEL_LT, STEEL_MD])
    for i in range(16):
        t.px(i, 0, STEEL_HI)
        t.px(0, i, STEEL_HI)
        t.px(i, 15, STEEL_DD)
        t.px(15, i, STEEL_DD)
    for y in range(3, 13):
        for x in range(3, 13):
            t.px(x, y, STEEL_XD if y % 2 else STEEL_DK, 2)
    for x in range(2, 14):
        t.px(x, 2, STEEL_DD)
        t.px(x, 13, STEEL_HI)
    for y in range(2, 14):
        t.px(2, y, STEEL_DD)
        t.px(13, y, STEEL_HI)
    for (cx, cy, color, dark) in ((5, 5, COLD_BLUE, COLD_DARK), (10, 10, HOT_RED, HOT_DARK)):
        for dx in range(-2, 2):
            for dy in range(-2, 2):
                edge = dx in (-2, 1) or dy in (-2, 1)
                t.px(cx + dx, cy + dy, color if edge else HOLE)
        t.px(cx - 2, cy - 2, dark)
        t.px(cx + 1, cy + 1, dark)


def tex_echangeur_haut(t):
    """Le dessus de l'echangeur : une plaque boulonnee et la grille de la boite a eau."""
    t.brushed([STEEL, STEEL_LT])
    for i in range(16):
        t.px(i, 0, STEEL_HI)
        t.px(0, i, STEEL_HI)
        t.px(i, 15, STEEL_DD)
        t.px(15, i, STEEL_DD)
    for y in range(4, 12):
        for x in range(4, 12):
            t.px(x, y, HOLE if (x + y) % 2 else STEEL_XD)
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        t.px(x, y, STEEL_XD)
    for x in range(4, 12):
        t.px(x, 3, COLD_BLUE if x < 8 else HOT_RED)


def tex_tcherenkov(level):
    """La lueur bleue de Tcherenkov dans l'eau autour des assemblages chauds : un bleu electrique
    translucide, presque blanc au coeur, plus dense en bas (ou est le combustible), en voiles
    verticaux ; trois intensites."""
    base = {1: (96, 168, 255), 2: (128, 196, 255), 3: (172, 222, 255)}[level]
    low, high = {1: (70, 150), 2: (100, 190), 3: (130, 228)}[level]

    def draw(t):
        for y in range(16):
            ramp = low + (high - low) * (y / 15.0)
            for x in range(16):
                veil = 1.0 + 0.12 * math.sin((x + 0.5) * 1.3 + y * 0.15)
                alpha = int(max(0, min(255, ramp * veil + t.rng.randint(-6, 6))))
                t.px(x, y, base, 4, alpha)
    return draw


TEXTURES = {
    "acier": tex_acier,
    "paroi": tex_paroi,
    "capot": tex_capot,
    "fond": tex_fond,
    "dessous": tex_dessous,
    "assemblage": tex_assemblage,
    "assemblage_tete": tex_assemblage_tete,
    "echangeur_cote": tex_echangeur_cote,
    "echangeur_haut": tex_echangeur_haut,
    "tcherenkov_1": tex_tcherenkov(1),
    "tcherenkov_2": tex_tcherenkov(2),
    "tcherenkov_3": tex_tcherenkov(3),
}


def texture_images():
    images = {}
    for name, draw in TEXTURES.items():
        t = Tex(name)
        draw(t)
        images[name] = t.img
    return images


# --------------------------------------------------------------------------------------------
# La geometrie : des boites en pixels
# --------------------------------------------------------------------------------------------

FACES = ("north", "south", "east", "west", "up", "down")


class Box:
    """Une boite (pixels) et la texture de chacune de ses faces (None : pas de face)."""

    def __init__(self, a, b, faces, cull=True, uv=None, light=0):
        self.a = tuple(float(v) for v in a)
        self.b = tuple(float(v) for v in b)
        self.faces = faces
        self.cull = cull
        self.uv = uv or {}
        self.light = light

    def face_tex(self, face):
        return self.faces.get(face)

    def element(self):
        faces = {}
        for face in FACES:
            key = self.faces.get(face)
            if key is None:
                continue
            entry = {"texture": "#" + key}
            if face in self.uv:
                entry["uv"] = [num(v) for v in self.uv[face]]
            border = self.on_border(face)
            if self.cull and border:
                entry["cullface"] = face
            faces[face] = entry
        element = {"from": [num(v) for v in self.a], "to": [num(v) for v in self.b], "faces": faces}
        if self.light:
            # Une lumiere propre (0 a 15), sans l'ombre du bloc : la lueur se voit dans le noir.
            element["light_emission"] = self.light
            element["shade"] = False
        return element

    def on_border(self, face):
        return {"north": self.a[2] == 0, "south": self.b[2] == 16, "west": self.a[0] == 0,
                "east": self.b[0] == 16, "down": self.a[1] == 0, "up": self.b[1] == 16}[face]


def num(v):
    return int(v) if float(v).is_integer() else round(v, 4)


def sides(key):
    return {face: key for face in ("north", "south", "east", "west")}


# Le caisson : 16 x 16, ouvert par le haut, fait de seize tubes carres de 4 px. Les quatre tubes
# d'angle sont fermes par un capot (l'oeil de levage) ; les douze autres sont les alveoles. Le fond
# est a 2..3 px, sur quatre pieds (on voit le sol dessous) ; les parois font 0,5 px.
WALL = 0.5
FOOT = 3.0
FLOOR = (2.0, 3.0)
DIVIDER_TOP = 15.9  # un rien sous le bord : pas de faces confondues avec les flancs
CAP = (15.0, 15.9)
# Les ouvertures des tubes, par colonne (et par rangee, c'est la meme grille).
OPENINGS = [(0.5, 3.75), (4.25, 7.75), (8.25, 11.75), (12.25, 15.5)]
CORNERS = [(0, 0), (3, 0), (0, 3), (3, 3)]
# Les douze alveoles, dans l'ordre ou elles se remplissent : le centre d'abord, puis le tour.
CELLS = [(1, 1), (2, 1), (1, 2), (2, 2), (1, 0), (2, 0), (3, 1), (3, 2), (2, 3), (1, 3), (0, 2), (0, 1)]


def rack_boxes():
    boxes = []
    for x0 in (WALL, 16 - WALL - FOOT):
        for z0 in (WALL, 16 - WALL - FOOT):
            faces = sides("acier")
            faces["down"] = "dessous"
            boxes.append(Box((x0, 0, z0), (x0 + FOOT, FLOOR[0], z0 + FOOT), faces))
    boxes.append(Box((WALL, FLOOR[0], WALL), (16 - WALL, FLOOR[1], 16 - WALL), {"up": "fond", "down": "dessous"}))
    # Les quatre flancs : la tole dehors, l'acier dedans ; le nord et le sud vont d'un bout a
    # l'autre, l'est et l'ouest s'arretent contre eux.
    boxes.append(Box((0, FLOOR[0], 0), (16, 16, WALL),
                     {"north": "paroi", "south": "acier", "east": "paroi", "west": "paroi",
                      "up": "acier", "down": "dessous"}))
    boxes.append(Box((0, FLOOR[0], 16 - WALL), (16, 16, 16),
                     {"south": "paroi", "north": "acier", "east": "paroi", "west": "paroi",
                      "up": "acier", "down": "dessous"}))
    boxes.append(Box((0, FLOOR[0], WALL), (WALL, 16, 16 - WALL),
                     {"west": "paroi", "east": "acier", "up": "acier", "down": "dessous"}))
    boxes.append(Box((16 - WALL, FLOOR[0], WALL), (16, 16, 16 - WALL),
                     {"east": "paroi", "west": "acier", "up": "acier", "down": "dessous"}))
    # Les cloisons entre les tubes : en long sur toute la profondeur, en travers entre elles.
    divider = {"north": "acier", "south": "acier", "east": "acier", "west": "acier", "up": "acier"}
    half = WALL / 2
    for x in (4.0, 8.0, 12.0):
        boxes.append(Box((x - half, FLOOR[1], WALL), (x + half, DIVIDER_TOP, 16 - WALL), dict(divider)))
    for z in (4.0, 8.0, 12.0):
        for lo, hi in OPENINGS:
            boxes.append(Box((lo, FLOOR[1], z - half), (hi, DIVIDER_TOP, z + half), dict(divider)))
    # Les capots des tubes d'angle.
    for cx, cz in CORNERS:
        (x0, x1), (z0, z1) = OPENINGS[cx], OPENINGS[cz]
        faces = sides("acier")
        faces["up"] = "capot"
        boxes.append(Box((x0, CAP[0], z0), (x1, CAP[1], z1), faces))
    return boxes


def center(cell):
    (x0, x1), (z0, z1) = OPENINGS[cell[0]], OPENINGS[cell[1]]
    return (x0 + x1) / 2, (z0 + z1) / 2


def assembly_boxes(cell):
    """Un assemblage dans son alveole : le faisceau de crayons, la tete, l'anse de manutention."""
    cx, cz = center(cell)
    body = Box((cx - 1.25, FLOOR[1], cz - 1.25), (cx + 1.25, 14, cz + 1.25), sides("assemblage"), cull=False)
    head_faces = sides("assemblage_tete")
    head_faces["up"] = "assemblage_tete"
    head_faces["down"] = "assemblage_tete"
    head = Box((cx - 1.5, 14, cz - 1.5), (cx + 1.5, 15, cz + 1.5), head_faces, cull=False)
    bail = Box((cx - 1.25, 15, cz - 0.25), (cx + 1.25, 15.75, cz + 0.25),
               dict(head_faces), cull=False)
    return [body, head, bail]


# La lueur de Tcherenkov : un voile bleu dans l'alveole, du fond jusqu'au-dessus de la tete de
# l'assemblage ; sa lumiere est propre (le bloc entier en donne aussi, selon glow).
GLOW_TOP = 15.5
GLOW_LIGHT = {1: 9, 2: 12, 3: 15}


def glow_boxes(cell, level):
    (x0, x1), (z0, z1) = OPENINGS[cell[0]], OPENINGS[cell[1]]
    inset = 0.05
    key = f"tcherenkov_{level}"
    faces = sides(key)
    faces["up"] = key
    # Le dessus lit une ligne du bas de la texture, la plus dense : vue d'en haut, l'alveole luit.
    uv = {"up": (0, 13, 16, 14)}
    return [Box((x0 + inset, FLOOR[1] + 0.01, z0 + inset), (x1 - inset, GLOW_TOP, z1 - inset), faces,
                cull=False, uv=uv, light=GLOW_LIGHT[level])]


# --------------------------------------------------------------------------------------------
# Les fichiers
# --------------------------------------------------------------------------------------------

def tex_ref(key):
    return f"dohy:{DIR}/{key}"


def model(boxes, particle="acier", render=None):
    used = sorted({key for bx in boxes for key in bx.faces.values() if key})
    textures = {key: tex_ref(key) for key in used}
    textures["particle"] = tex_ref(particle)
    data = {"parent": "minecraft:block/block", "textures": textures,
            "elements": [bx.element() for bx in boxes]}
    if render:
        # Une lueur : sans l'ombre des coins (elle eclaire, elle n'est pas eclairee).
        data = {"render_type": render, "ambientocclusion": False, **data}
    return data


def blockstate():
    parts = [{"apply": {"model": f"dohy:{DIR}/ratelier"}}]
    for index in range(1, len(CELLS) + 1):
        values = "|".join(str(n) for n in range(index, len(CELLS) + 1))
        parts.append({"when": {"fill": values}, "apply": {"model": f"dohy:{DIR}/assemblage_{index}"}})
    for level in (1, 2, 3):
        for index in range(1, len(CELLS) + 1):
            values = "|".join(str(n) for n in range(index, len(CELLS) + 1))
            parts.append({"when": {"glow": str(level), "fill": values},
                          "apply": {"model": f"dohy:{DIR}/tcherenkov_{level}_{index}"}})
    return {"multipart": parts}


def item_definition():
    """L'objet : le ratelier plein, ses douze assemblages en place."""
    models = [{"type": "minecraft:model", "model": f"dohy:{DIR}/ratelier"}]
    for index in range(1, len(CELLS) + 1):
        models.append({"type": "minecraft:model", "model": f"dohy:{DIR}/assemblage_{index}"})
    return {"model": {"type": "minecraft:composite", "models": models}}


def json_bytes(data):
    return (json.dumps(data, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def png_bytes(img):
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def outputs(images=True):
    files = {}
    tex_images = texture_images() if images else {}
    for name, img in tex_images.items():
        files[os.path.join(ASSETS, "dohy", "textures", DIR, name + ".png")] = img
    models_dir = os.path.join(ASSETS, "dohy", "models", DIR)
    files[os.path.join(models_dir, "ratelier.json")] = json_bytes(model(rack_boxes()))
    for index, cell in enumerate(CELLS, 1):
        files[os.path.join(models_dir, f"assemblage_{index}.json")] = json_bytes(
            model(assembly_boxes(cell), particle="assemblage"))
        for level in (1, 2, 3):
            files[os.path.join(models_dir, f"tcherenkov_{level}_{index}.json")] = json_bytes(
                model(glow_boxes(cell, level), particle="tcherenkov_1", render="minecraft:translucent"))
    files[os.path.join(models_dir, "echangeur.json")] = json_bytes({
        "parent": "minecraft:block/cube_bottom_top",
        "textures": {"side": tex_ref("echangeur_cote"), "top": tex_ref("echangeur_haut"),
                     "bottom": tex_ref("dessous"), "particle": tex_ref("echangeur_cote")}})
    files[os.path.join(ASSETS, "dohy", "blockstates", "pool_exchanger.json")] = json_bytes(
        {"variants": {"": {"model": f"dohy:{DIR}/echangeur"}}})
    files[os.path.join(ASSETS, "dohy", "items", "pool_exchanger.json")] = json_bytes(
        {"model": {"type": "minecraft:model", "model": f"dohy:{DIR}/echangeur"}})
    files[os.path.join(ASSETS, "hbm", "blockstates", "machine_waste_drum.json")] = json_bytes(blockstate())
    files[os.path.join(ASSETS, "hbm", "items", "machine_waste_drum.json")] = json_bytes(item_definition())
    return files, tex_images


def same(path, data):
    """Le fichier sur le disque est-il celui qu'on ecrirait ? Une image se compare pixel a pixel
    (deux versions de Pillow ne compressent pas pareil)."""
    if not os.path.exists(path):
        return False
    if isinstance(data, bytes):
        return open(path, "rb").read() == data
    on_disk = Image.open(path).convert("RGBA")
    return on_disk.size == data.size and on_disk.tobytes() == data.convert("RGBA").tobytes()


# --------------------------------------------------------------------------------------------
# L'apercu : un rayon par pixel, vue de trois quarts d'en haut
# --------------------------------------------------------------------------------------------

def preview(boxes, tex_images, scale=24, direction=(-1.0, -1.1, 1.0)):
    import numpy as np

    f = np.array(direction, dtype=float)
    f /= np.linalg.norm(f)
    right = np.cross(f, [0.0, 1.0, 0.0])
    right /= np.linalg.norm(right)
    up = np.cross(right, f)
    middle = np.array([8.0, 8.0, 8.0])
    radius = 15.0
    n = int(2 * radius * scale / 4)
    jj, ii = np.mgrid[0:n, 0:n]
    sx = (ii - n / 2.0) / (scale / 4)
    sy = (n / 2.0 - jj) / (scale / 4)
    origin = middle[None, None, :] + sx[..., None] * right + sy[..., None] * up - f * 60
    inv = 1.0 / np.where(np.abs(f) < 1e-9, 1e-9, f)
    best_t = np.full((n, n), np.inf)
    best_box = np.full((n, n), -1)
    best_axis = np.zeros((n, n), dtype=int)
    names = {0: ("west" if f[0] > 0 else "east"), 1: ("down" if f[1] > 0 else "up"),
             2: ("north" if f[2] > 0 else "south")}
    for k, bx in enumerate(boxes):
        a_ = np.array(bx.a)
        b_ = np.array(bx.b)
        t1 = (a_ - origin) * inv
        t2 = (b_ - origin) * inv
        tmin = np.minimum(t1, t2)
        tmax = np.maximum(t1, t2)
        tn = tmin.max(axis=2)
        tf = tmax.min(axis=2)
        axis = tmin.argmax(axis=2)
        hit = (tn <= tf) & (tf > 0) & (tn < best_t)
        for ax, face in names.items():
            if bx.face_tex(face) is None:
                hit &= ~(axis == ax)
        best_t = np.where(hit, tn, best_t)
        best_box = np.where(hit, k, best_box)
        best_axis = np.where(hit, axis, best_axis)
    out = np.zeros((n, n, 4), dtype=np.uint8)
    out[...] = (40, 70, 110, 255)
    p = origin + np.where(np.isfinite(best_t), best_t, 0)[..., None] * f
    light = {"north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6, "up": 1.0, "down": 0.5}
    for k, bx in enumerate(boxes):
        for ax, face in names.items():
            sel = (best_box == k) & (best_axis == ax)
            if not sel.any():
                continue
            tile = np.array(tex_images[bx.face_tex(face)]).astype(float)
            u, v = auto_uv(p, face)
            col = tile[np.clip(v.astype(int), 0, 15), np.clip(u.astype(int), 0, 15), :3] * light[face]
            out[sel, :3] = np.clip(col[sel], 0, 255).astype(np.uint8)
    return Image.fromarray(out, "RGBA")


def auto_uv(p, face):
    """Les uv automatiques du jeu pour un point d'une face."""
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    if face == "north":
        return 16 - x, 16 - y
    if face == "south":
        return x, 16 - y
    if face == "east":
        return 16 - z, 16 - y
    if face == "west":
        return z, 16 - y
    if face == "up":
        return x, z
    return x, 16 - z


def main():
    args = sys.argv[1:]
    images = Image is not None
    if not images and "--check" not in args:
        raise SystemExit("Pillow manque : il faut 'pip install pillow' pour ecrire les textures.")
    files, tex_images = outputs(images)
    if "--check" in args:
        stale = [os.path.relpath(path, ROOT) for path, data in files.items() if not same(path, data)]
        if stale:
            for path in stale:
                print(f"::error file={path}::pas a jour : relancer 'python3 -I tools/piscine_assets.py'")
            sys.exit(1)
        note = "" if images else " (sans Pillow : JSON seulement, pas les textures)"
        print(f"ratelier de piscine : {len(files)} fichiers a jour{note}")
        return
    for path, data in files.items():
        os.makedirs(os.path.dirname(path), exist_ok=True)
        if not same(path, data):
            with open(path, "wb") as fh:
                fh.write(data if isinstance(data, bytes) else png_bytes(data))
    print(f"ratelier de piscine : {len(files)} fichiers ecrits")
    if "--preview" in args:
        folder = args[args.index("--preview") + 1]
        os.makedirs(folder, exist_ok=True)
        sheet = Image.new("RGBA", (16 * 8 * len(tex_images), 16 * 8), (0, 0, 0, 0))
        for i, (name, img) in enumerate(tex_images.items()):
            sheet.paste(img.resize((128, 128), Image.NEAREST), (i * 128, 0))
        sheet.save(os.path.join(folder, "textures.png"))
        rack = rack_boxes()
        full = rack + [bx for cell in CELLS for bx in assembly_boxes(cell)]
        half = rack + [bx for cell in CELLS[:5] for bx in assembly_boxes(cell)]
        preview(rack, tex_images).save(os.path.join(folder, "ratelier_vide.png"))
        preview(full, tex_images).save(os.path.join(folder, "ratelier_plein.png"))
        preview(half, tex_images).save(os.path.join(folder, "ratelier_cinq.png"))
        preview(full, tex_images, direction=(-1.0, -0.35, 0.8)).save(os.path.join(folder, "ratelier_cote.png"))
        print("apercus :", folder)


if __name__ == "__main__":
    main()
