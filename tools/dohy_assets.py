#!/usr/bin/env python3
"""Genere les ressources du contenu propre a DoHy (espace de noms `dohy`).

Le contenu repris de Paladium a son generateur (`palamod_assets.py`), qui lit
les textures du pack officiel. Ce qui ne vient pas de Paladium n'a pas de pack
ou puiser : ses textures sont **dessinees ici**, pixel par pixel, et rien n'est
copie d'un autre mod.

    python3 -I tools/dohy_assets.py

Le script ecrit dans `src/main/resources` : textures, modeles, etats de bloc,
definitions d'objet, tables de butin et recettes. Il est idempotent.

Une seule chose lui echappe : le tag `minecraft:mineable/pickaxe`, qui vit dans
un fichier que `palamod_assets.py` reecrit. C'est lui qui y inscrit les blocs
d'ici (chercher `dohy:` dans ce script).
"""

import json
import os
import struct
import zlib

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
NS = "dohy"


def write(path, payload):
    full = os.path.join(RES, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w", encoding="utf-8") as fh:
        json.dump(payload, fh, indent=2, ensure_ascii=False)
        fh.write("\n")


def write_png(path, rows):
    """Ecrit une PNG RGBA depuis des lignes de couleurs (r, g, b) ; None est transparent."""
    height = len(rows)
    width = len(rows[0])
    raw = bytearray()
    for row in rows:
        raw.append(0)
        for pixel in row:
            if pixel is None:
                raw.extend((0, 0, 0, 0))
            else:
                raw.extend((pixel[0], pixel[1], pixel[2], 255))

    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xFFFFFFFF)

    full = os.path.join(RES, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "wb") as fh:
        fh.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
                 + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b""))


def rgb(code):
    return ((code >> 16) & 255, (code >> 8) & 255, code & 255)


# -- Le serveur de trading ---------------------------------------------------------
#
# Une baie informatique : un chassis d'acier sombre, trois tiroirs en facade,
# chacun avec deux voyants, des ouies et une poignee. Allumee, les voyants
# passent au vert et a l'ambre.

EDGE = rgb(0x4B515C)      # l'arete du chassis
PANEL = rgb(0x3A3F48)     # la tole
SHADE = rgb(0x2B2F36)     # la tole dans l'ombre
DARK = rgb(0x1B1D22)      # le fond d'un tiroir, une ouie
SHINE = rgb(0x6A717D)     # un reflet, une poignee
RIVET = rgb(0x7C8490)
LED_OFF_A = rgb(0x1D3A24)
LED_OFF_B = rgb(0x4A3510)
LED_ON_A = rgb(0x3DFF6A)
LED_ON_B = rgb(0xFFB52E)
LED_ON_C = rgb(0x36A3FF)


def canvas(color):
    return [[color for _ in range(16)] for _ in range(16)]


def frame(rows):
    """Le cadre du chassis : une arete claire en haut et a gauche, sombre en bas et a droite."""
    for i in range(16):
        rows[0][i] = EDGE
        rows[i][0] = EDGE
        rows[15][i] = SHADE
        rows[i][15] = SHADE
    rows[0][15] = PANEL
    rows[15][0] = PANEL
    return rows


def server_front(lit):
    rows = frame(canvas(PANEL))
    for unit in range(3):
        top = 2 + unit * 4
        for y in range(top, top + 3):
            for x in range(2, 14):
                rows[y][x] = DARK
        # deux voyants a gauche
        first = (LED_ON_A if lit else LED_OFF_A)
        second = ((LED_ON_B if unit != 1 else LED_ON_C) if lit else LED_OFF_B)
        rows[top + 1][3] = first
        rows[top + 1][5] = second
        # les ouies : des traits clairs sur fond sombre
        for x in range(7, 12):
            rows[top][x] = SHADE
            rows[top + 2][x] = SHADE
            if x % 2 == 1:
                rows[top + 1][x] = PANEL
        # la poignee du tiroir
        rows[top][12] = SHINE
        rows[top + 1][12] = SHINE
        rows[top + 2][12] = SHINE
    return rows


def server_side():
    rows = frame(canvas(PANEL))
    for y in (4, 6, 8, 10):
        for x in range(3, 13):
            rows[y][x] = DARK
        for x in range(3, 13):
            rows[y + 1][x] = SHADE if y != 10 else rows[y + 1][x]
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        rows[y][x] = RIVET
    return rows


def server_top():
    rows = frame(canvas(PANEL))
    for y in range(3, 13):
        for x in range(3, 13):
            rows[y][x] = DARK if (x + y) % 2 == 0 else SHADE
    for i in range(2, 14):
        rows[2][i] = SHINE
        rows[13][i] = SHADE
        rows[i][2] = SHINE
        rows[i][13] = SHADE
    return rows


def trading_server():
    name = "trading_server"
    write_png("assets/%s/textures/block/%s_front.png" % (NS, name), server_front(False))
    write_png("assets/%s/textures/block/%s_front_on.png" % (NS, name), server_front(True))
    write_png("assets/%s/textures/block/%s_side.png" % (NS, name), server_side())
    write_png("assets/%s/textures/block/%s_top.png" % (NS, name), server_top())

    for suffix, front in (("", "_front"), ("_on", "_front_on")):
        write("assets/%s/models/block/%s%s.json" % (NS, name, suffix), {
            "parent": "minecraft:block/orientable",
            "textures": {
                "top": "%s:block/%s_top" % (NS, name),
                "front": "%s:block/%s%s" % (NS, name, front),
                "side": "%s:block/%s_side" % (NS, name),
            },
        })

    variants = {}
    for facing, angle in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for lit in (False, True):
            variant = {"model": "%s:block/%s%s" % (NS, name, "_on" if lit else "")}
            if angle:
                variant["y"] = angle
            variants["facing=%s,lit=%s" % (facing, "true" if lit else "false")] = variant
    write("assets/%s/blockstates/%s.json" % (NS, name), {"variants": variants})

    write("assets/%s/items/%s.json" % (NS, name), {
        "model": {"type": "minecraft:model", "model": "%s:block/%s" % (NS, name)},
    })

    write("data/%s/loot_table/blocks/%s.json" % (NS, name), {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "entries": [{"type": "minecraft:item", "name": "%s:%s" % (NS, name)}],
            "conditions": [{"condition": "minecraft:survives_explosion"}],
        }],
    })

    # Avec NTM NEXT : la machine s'assemble dans sa machine d'assemblage, avec ses pieces.
    # Le nom du fichier est celui que NTM donne a la recette ; il doit rester unique.
    write("data/%s/recipe/assembly_machine/ass.dohy_trading_server.json" % NS, {
        "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "hbm"}],
        "type": "hbm:assembly_machine",
        "duration": 600,
        "input_items": [
            {"count": 8, "ingredient": "#c:plates/steel"},
            {"count": 4, "ingredient": "hbm:circuit_advanced"},
            {"count": 2, "ingredient": "hbm:crt_display"},
            {"ingredient": "hbm:motor"},
            {"count": 4, "ingredient": "palamod:paladium_ingot"},
        ],
        "order": 60000,
        "output_items": ["%s:%s" % (NS, name)],
        "power": 500,
    })

    # Sans NTM NEXT : une recette d'etabli, pour que le bloc ne soit pas inaccessible.
    write("data/%s/recipe/%s.json" % (NS, name), {
        "neoforge:conditions": [{
            "type": "neoforge:not",
            "value": {"type": "neoforge:mod_loaded", "modid": "hbm"},
        }],
        "type": "minecraft:crafting_shaped",
        "category": "redstone",
        "pattern": ["IRI", "DPD", "IGI"],
        "key": {
            "I": "minecraft:iron_block",
            "R": "minecraft:redstone_block",
            "D": "minecraft:diamond",
            "P": "palamod:paladium_ingot",
            "G": "minecraft:gold_block",
        },
        "result": {"id": "%s:%s" % (NS, name), "count": 1},
    })


# -- L'agriculture -----------------------------------------------------------------
#
# Neuf cereales, chacune avec sa culture (huit stades), sa semence, son grain et
# sa farine ; dix pains ; deux produits d'elevage ; une mangeoire, un abreuvoir,
# une machine a OGM, un moulin, une machine a pain, un biogenerateur. Tous les
# sprites sont traces ici a partir de quelques couleurs par cereale : rien ne
# vient d'un autre mod.

# cle, nom francais, nom anglais, OGM, tige jeune, tige mure, epi, epi sombre, forme de l'epi
CEREALS = [
    ("corn", "Mais", "Corn", False, 0x4E9A3A, 0x7FA33C, 0xF2C230, 0xC8931E, "cob"),
    ("barley", "Orge", "Barley", False, 0x5FA544, 0xCDA945, 0xE3BE4E, 0xB08A2C, "awn"),
    ("oat", "Avoine", "Oat", False, 0x5AA548, 0xBFB36A, 0xE8DCA0, 0xBFB070, "drop"),
    ("rye", "Seigle", "Rye", False, 0x4F8F4A, 0xA89A5E, 0xC9B27A, 0x8F7A4A, "long"),
    ("sunflower", "Tournesol", "Sunflower", False, 0x4E9A3A, 0x6C9A3A, 0xF6C21E, 0x5E3F1A, "disk"),
    ("soy", "Soja", "Soy", False, 0x3F8E3B, 0x6C9A3A, 0x9BBF4A, 0x6E8F30, "pod"),
    ("fonio", "Fonio", "Fonio", True, 0x4CA36A, 0x9FC58A, 0xF1EEDC, 0xBFC0A8, "spray"),
    ("sorghum", "Sorgho", "Sorghum", True, 0x4A9440, 0x8E8A3C, 0xB2452F, 0x7C2A1E, "cluster"),
    ("kamut", "Kamut", "Kamut", True, 0x58A04A, 0xD0A040, 0xF0A63A, 0xB5741E, "big"),
]

# La couleur du ble, pour sa farine et le pain du mineur.
WHEAT_HEAD = 0xDCC27A

# Les pains : cle, nom francais, nom anglais, couleur de mie, brille (pain d'OGM), garniture.
BREADS = [
    ("corn_bread", "Pain de mais", "Cornbread", 0xF2C230, False, None),
    ("oat_bread", "Pain d'avoine", "Oat Bread", 0xE8DCA0, False, None),
    ("rye_bread", "Pain de seigle", "Rye Bread", 0x8F7A4A, False, None),
    ("barley_bread", "Pain d'orge", "Barley Bread", 0xE3BE4E, False, None),
    ("soy_bread", "Pain de soja", "Soy Bread", 0x9BBF4A, False, None),
    ("sunflower_bread", "Pain de tournesol", "Sunflower Bread", 0xF6C21E, False, 0x3A2A16),
    ("miner_bread", "Pain du mineur", "Miner's Bread", WHEAT_HEAD, False, 0x4FD0E0),
    ("gingerbread", "Pain d'epices", "Gingerbread", 0x7A3F12, False, 0xFFF3D6),
    ("fonio_bread", "Pain de fonio", "Fonio Bread", 0xF1EEDC, True, None),
    ("sorghum_bread", "Pain de sorgho", "Sorghum Bread", 0xB2452F, True, None),
    ("kamut_bread", "Pain de kamut", "Kamut Bread", 0xF0A63A, True, None),
]

# Les infobulles des pains (le code fait foi : agri/Bread.java).
BREAD_LORE_FR = {
    "corn_bread": ["Un pain simple"],
    "oat_bread": ["Un pain simple, plus nourrissant"],
    "rye_bread": ["Le plus nourrissant des pains simples"],
    "barley_bread": ["Rapidite I et Celerite I, 20 s  -  +1 coeur"],
    "soy_bread": ["Regeneration II, 5 s  -  +1,5 coeur"],
    "sunflower_bread": ["Vol de vigueur I, 1 min"],
    "miner_bread": ["Flair du mineur, 5 min"],
    "gingerbread": ["Regeneration I 10 s, Resistance I 1 min  -  +2 coeurs"],
    "fonio_bread": ["Absorption I et Dernier rempart, 30 s  -  +2 coeurs"],
    "sorghum_bread": ["Force II, Rapidite II, Absorption I, 2 min  -  +2 coeurs",
                      "Regeneration II 30 s  -  Vol de vigueur II 1 min"],
    "kamut_bread": ["Leve les effets nefastes, puis Immunite 2 min"],
}
BREAD_LORE_EN = {
    "corn_bread": ["A plain bread"],
    "oat_bread": ["A plain bread, more filling"],
    "rye_bread": ["The most filling plain bread"],
    "barley_bread": ["Speed I and Haste I, 20 s  -  +1 heart"],
    "soy_bread": ["Regeneration II, 5 s  -  +1.5 hearts"],
    "sunflower_bread": ["Life Steal I, 1 min"],
    "miner_bread": ["Prospecting, 5 min"],
    "gingerbread": ["Regeneration I 10 s, Resistance I 1 min  -  +2 hearts"],
    "fonio_bread": ["Absorption I and Last Stand, 30 s  -  +2 hearts"],
    "sorghum_bread": ["Strength II, Speed II, Absorption I, 2 min  -  +2 hearts",
                      "Regeneration II 30 s  -  Life Steal II 1 min"],
    "kamut_bread": ["Clears harmful effects, then Immunity 2 min"],
}


def blank():
    return [[None for _ in range(16)] for _ in range(16)]


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def shade(color, factor):
    return tuple(max(0, min(255, int(round(c * factor)))) for c in color)


def put(rows, x, y, color):
    if 0 <= x < 16 and 0 <= y < 16:
        rows[y][x] = color


STALKS = (2, 5, 8, 11, 14)
WOBBLE = (0, -1, 1, -1, 0)
HEIGHTS = (2, 4, 5, 7, 9, 11, 12, 13)


def crop_stage(cereal, stage):
    """Un stade de culture : cinq tiges qui montent, puis l'epi qui se forme et murit."""
    key, _, _, _, young, ripe, head, head_dark, shape = cereal
    young, ripe, head, head_dark = rgb(young), rgb(ripe), rgb(head), rgb(head_dark)
    rows = blank()
    ripeness = (0.0, 0.0, 0.0, 0.0, 0.1, 0.3, 0.65, 1.0)[stage]
    stalk = mix(young, ripe, ripeness)
    leaf = shade(stalk, 1.15)
    height_cap = 9 if shape == "pod" else 13
    for index, x in enumerate(STALKS):
        height = max(1, min(height_cap, HEIGHTS[stage] + WOBBLE[index]))
        top = 16 - height
        for y in range(top, 16):
            put(rows, x, y, stalk if (y + index) % 4 else shade(stalk, 0.85))
        # des feuilles, d'un cote puis de l'autre
        for step, y in enumerate(range(15, top + 1, -3)):
            side = -1 if (step + index) % 2 else 1
            put(rows, x + side, y - 1, leaf)
        if stage < 5:
            continue
        grown = stage - 4            # 1, 2, 3 : l'epi grossit
        tone = mix(mix(young, head, 0.5), head, (grown - 1) / 2.0)
        dark = mix(mix(young, head_dark, 0.5), head_dark, (grown - 1) / 2.0)
        if shape == "cob":
            # l'epi de mais pousse a mi-tige, dans sa gaine ; une aigrette en haut
            base = top + 4
            for dy in range(grown + 1):
                put(rows, x + 1, base + dy, tone if dy % 2 == 0 else dark)
            put(rows, x + 1, base - 1, leaf)
            put(rows, x, top - 1, shade(head, 1.1))
        elif shape == "drop":
            for dy in range(grown):
                put(rows, x + (1 if dy % 2 == 0 else -1), top + dy, tone if dy % 2 == 0 else dark)
        elif shape == "long":
            for dy in range(grown + 1):
                put(rows, x, top - 1 + dy, tone if dy % 2 == 0 else dark)
            put(rows, x, top - 2, dark)
        elif shape == "awn":
            for dy in range(grown):
                put(rows, x, top + dy, tone if dy % 2 == 0 else dark)
            put(rows, x - 1, top - 1, shade(head, 1.15))
            put(rows, x + 1, top - 1, shade(head, 1.15))
            if grown == 3:
                put(rows, x, top - 2, shade(head, 1.15))
        elif shape == "pod":
            for dy in range(grown):
                put(rows, x + (1 if index % 2 == 0 else -1), top + 2 + dy * 2, tone)
                put(rows, x + (1 if index % 2 == 0 else -1), top + 3 + dy * 2, dark)
        elif shape == "spray":
            put(rows, x, top - 1, tone)
            put(rows, x - 1, top, tone if grown > 1 else dark)
            put(rows, x + 1, top, tone if grown > 1 else dark)
            if grown == 3:
                put(rows, x - 1, top - 2, dark)
                put(rows, x + 1, top - 2, dark)
        elif shape == "cluster":
            for dy in range(grown):
                put(rows, x, top - 1 + dy, tone)
                put(rows, x - 1, top + dy, dark if dy % 2 else tone)
                put(rows, x + 1, top + dy, tone if dy % 2 else dark)
        elif shape == "disk":
            # le capitule du tournesol : un coeur sombre, des petales autour
            put(rows, x, top - 1, dark if grown > 1 else tone)
            if grown > 1:
                petal = head if grown == 3 else tone
                for (dx, dy) in ((-1, -1), (1, -1), (0, -2), (0, 0)):
                    put(rows, x + dx, top + dy, petal)
        else:  # big
            for dy in range(grown + 1):
                put(rows, x, top - 1 + dy, tone if dy % 2 == 0 else dark)
                put(rows, x + 1, top - 1 + dy, dark if dy % 2 == 0 else tone)
    return rows


OUTLINE = rgb(0x2A2118)


def seeds_icon(cereal):
    head, head_dark = rgb(cereal[6]), rgb(cereal[7])
    rows = blank()
    for (x, y) in ((4, 5), (9, 4), (6, 8), (11, 8), (4, 11), (9, 11)):
        put(rows, x, y, head)
        put(rows, x + 1, y, shade(head, 1.12))
        put(rows, x, y + 1, head_dark)
        put(rows, x + 1, y + 1, head)
        put(rows, x - 1, y + 1, OUTLINE)
        put(rows, x + 2, y + 1, OUTLINE)
        put(rows, x, y + 2, OUTLINE)
        put(rows, x + 1, y + 2, OUTLINE)
    return rows


def grain_icon(cereal):
    """Un epi en diagonale, sa tige en bas a gauche ; le mais et le soja ont leur forme."""
    ripe, head, head_dark, shape = rgb(cereal[5]), rgb(cereal[6]), rgb(cereal[7]), cereal[8]
    rows = blank()
    for i in range(5):                       # la tige
        put(rows, 2 + i, 13 - i, ripe)
        put(rows, 2 + i, 14 - i, shade(ripe, 0.75))
    if shape == "cob":
        for i in range(7):
            for w in (-1, 0, 1):
                put(rows, 7 + i + w, 8 - i, head if (i + w) % 2 == 0 else head_dark)
            put(rows, 7 + i - 2, 8 - i, OUTLINE)
            put(rows, 7 + i + 2, 8 - i, OUTLINE)
        put(rows, 5, 10, shade(ripe, 1.1))
        put(rows, 6, 11, shade(ripe, 1.1))
    elif shape == "disk":
        # un capitule vu de face : coeur sombre, couronne de petales
        for y in range(1, 12):
            for x in range(4, 15):
                dx, dy = x - 9, y - 6
                distance = dx * dx + dy * dy
                if distance <= 6:
                    put(rows, x, y, head_dark if (x + y) % 3 else shade(head_dark, 1.35))
                elif distance <= 26 and (abs(dx) != abs(dy) or distance <= 13):
                    put(rows, x, y, head if (x + y) % 2 == 0 else shade(head, 0.86))
    elif shape == "pod":
        for i in range(7):
            put(rows, 6 + i, 9 - i + (1 if i in (2, 3, 4) else 0), head)
            put(rows, 6 + i, 10 - i + (1 if i in (2, 3, 4) else 0), head_dark)
        for (x, y) in ((8, 8), (10, 6)):
            put(rows, x, y, shade(head, 1.2))
    else:
        for i in range(8):                   # les grains, de part et d'autre de l'axe
            put(rows, 6 + i, 9 - i, head_dark)
            if i % 2 == 0:
                put(rows, 5 + i, 8 - i, head)
                put(rows, 7 + i, 10 - i, head)
            else:
                put(rows, 5 + i, 8 - i, shade(head, 1.12))
                put(rows, 7 + i, 10 - i, shade(head, 0.9))
        if shape in ("awn", "spray", "long"):
            put(rows, 14, 0, shade(head, 1.15))
            put(rows, 13, 0, shade(head, 1.15))
            put(rows, 15, 2, shade(head, 1.15))
    return rows


def bread_icon(crumb, sparkle, topping):
    head = rgb(crumb)
    crust = mix(rgb(0xB8782E), head, 0.35)
    rows = blank()
    for y in range(5, 12):
        for x in range(2, 14):
            corner = (x in (2, 13) and y in (5, 11))
            if corner:
                continue
            edge = x in (2, 13) or y in (5, 11)
            color = shade(crust, 0.7) if edge else (shade(crust, 1.12) if y < 8 else crust)
            put(rows, x, y, color)
    for x in (5, 8, 11):                     # les entailles du boulanger
        put(rows, x, 7, shade(head, 1.15))
        put(rows, x - 1, 8, shade(head, 1.15))
    for x in range(3, 13):
        put(rows, x, 12, OUTLINE)
    if topping is not None:                  # des graines ou des eclats sur la croute
        for (x, y) in ((4, 6), (7, 9), (10, 6), (12, 9), (6, 10), (9, 7)):
            put(rows, x, y, rgb(topping))
    if sparkle:                              # un pain d'OGM brille
        for (x, y) in ((3, 3), (12, 4), (14, 9)):
            put(rows, x, y, rgb(0xFFFFFF))
        put(rows, 3, 2, rgb(0xCFF5D0))
        put(rows, 2, 3, rgb(0xCFF5D0))
        put(rows, 4, 3, rgb(0xCFF5D0))
        put(rows, 3, 4, rgb(0xCFF5D0))
    return rows


def flour_icon(color, sparkle):
    """Un sac de toile ouvert, la farine a ras bord, une pastille de la couleur du grain."""
    cloth, cloth_dark, cloth_light = rgb(0xC9B48A), rgb(0x8F7B55), rgb(0xE2D2AC)
    grain = rgb(color)
    flour = mix(rgb(0xFBF7EC), grain, 0.22)
    rows = blank()
    for y in range(5, 14):
        inset = 1 if y in (5, 13) else 0
        for x in range(3 + inset, 13 - inset):
            edge = x in (3 + inset, 12 - inset) or y == 13
            put(rows, x, y, cloth_dark if edge else (cloth_light if x < 6 else cloth))
    for x in range(4, 12):                   # la farine, bombee
        put(rows, x, 4, flour)
    for x in range(5, 11):
        put(rows, x, 3, flour if x % 2 else shade(flour, 0.93))
    for x in range(6, 10):
        put(rows, x, 2, flour)
    for x in range(4, 12):                   # l'ourlet du sac
        put(rows, x, 5, cloth_dark if x % 2 else cloth)
    for y in range(8, 11):                   # la pastille
        for x in range(6, 10):
            put(rows, x, y, grain if (x, y) not in ((6, 8), (9, 8), (6, 10), (9, 10)) else cloth)
    put(rows, 7, 9, shade(grain, 0.75))
    if sparkle:
        put(rows, 13, 2, rgb(0xFFFFFF))
        put(rows, 2, 7, rgb(0xCFF5D0))
    return rows


def effect_icon(kind):
    """Une icone d'effet, 18 x 18 comme celles du jeu."""
    rows = [[None for _ in range(18)] for _ in range(18)]

    def dot(x, y, color):
        if 0 <= x < 18 and 0 <= y < 18:
            rows[y][x] = rgb(color)

    if kind == "life_steal":                 # un coeur, une goutte qui y monte
        heart = ["..XX...XX..", ".XXXX.XXXX.", "XXXXXXXXXXX", "XXXXXXXXXXX", "XXXXXXXXXXX", ".XXXXXXXXX.",
                 "..XXXXXXX..", "...XXXXX...", "....XXX....", ".....X....."]
        for y, line in enumerate(heart):
            for x, cell in enumerate(line):
                if cell == "X":
                    dot(3 + x, 3 + y, 0xC2374B if (x + y) % 5 else 0xE0566A)
        for (x, y) in ((5, 5), (6, 4), (6, 5)):
            dot(x, y, 0xFFB3BF)
        for (x, y) in ((14, 13), (14, 14), (13, 15), (14, 15), (15, 15), (14, 16)):
            dot(x, y, 0xFF8496)
    elif kind == "last_stand":               # un bouclier fendu qui tient
        for y in range(2, 16):
            half = 6 if y < 9 else max(0, 6 - (y - 8))
            for x in range(9 - half, 9 + half):
                border = x in (9 - half, 9 + half - 1) or y == 2
                dot(x, y, 0x8A6A1C if border else (0xE8C34A if x < 9 else 0xC9A130))
        for (x, y) in ((9, 4), (8, 5), (9, 6), (10, 7), (9, 8), (8, 9), (9, 10)):
            dot(x, y, 0x3A2A08)
    elif kind == "immunity":                 # une croix dans un halo
        for y in range(1, 17):
            for x in range(1, 17):
                dx, dy = x - 8.5, y - 8.5
                distance = dx * dx + dy * dy
                if 42 <= distance <= 58:
                    dot(x, y, 0x7FD8C8)
        for y in range(4, 14):
            for x in range(4, 14):
                if 7 <= x <= 10 or 7 <= y <= 10:
                    dot(x, y, 0xF4FFFB if (7 <= x <= 10 and 7 <= y <= 10) else 0xB9F0E4)
    else:                                    # prospecting : une pioche et un eclat
        for i in range(9):
            dot(4 + i, 13 - i, 0x8B5A2B)
            dot(5 + i, 13 - i, 0x6A421C)
        for (x, y) in ((8, 3), (9, 3), (10, 3), (11, 4), (12, 4), (13, 5), (14, 6), (14, 7), (15, 8), (15, 9)):
            dot(x, y, 0xC9D2DA)
            dot(x, y + 1, 0x8E99A3)
        for (x, y) in ((3, 4), (4, 3), (4, 4), (4, 5), (5, 4)):
            dot(x, y, 0x8E7CC3)
        dot(4, 4, 0xE4DBFF)
        for (x, y) in ((13, 14), (14, 13), (14, 14), (14, 15), (15, 14)):
            dot(x, y, 0x4FD0E0)
    return rows


def enamel(color):
    """Une tole emaillee : la couleur, une arete claire en haut a gauche, sombre en bas a droite."""
    base = rgb(color)
    rows = [[base if (x * 5 + y * 3) % 17 else shade(base, 0.96) for x in range(16)] for y in range(16)]
    for i in range(16):
        rows[0][i] = shade(base, 1.18)
        rows[i][0] = shade(base, 1.18)
        rows[15][i] = shade(base, 0.62)
        rows[i][15] = shade(base, 0.62)
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        rows[y][x] = shade(base, 0.55)
    return rows


def machine_side(color):
    rows = enamel(color)
    base = rgb(color)
    for y in (5, 7, 9):                      # des ouies
        for x in range(4, 12):
            rows[y][x] = shade(base, 0.45)
            rows[y + 1][x] = shade(base, 1.12)
    return rows


def machine_top(color, kind):
    rows = enamel(color)
    base = rgb(color)
    if kind == "flour_mill":                 # la tremie : un entonnoir carre
        for y in range(3, 13):
            for x in range(3, 13):
                ring = min(x - 3, 12 - x, y - 3, 12 - y)
                rows[y][x] = shade(base, (0.5, 0.42, 0.34, 0.26, 0.2)[min(ring, 4)])
        for (x, y) in ((7, 7), (8, 8), (7, 8), (8, 7)):
            rows[y][x] = rgb(0xE8D9A8)
    elif kind == "bread_machine":            # une plaque chauffante
        for y in range(3, 13):
            for x in range(3, 13):
                rows[y][x] = rgb(0x2E2A28) if (x + y) % 2 else rgb(0x3A3532)
        for x in range(4, 12):
            rows[5][x] = rgb(0x5A4A40)
            rows[10][x] = rgb(0x5A4A40)
    else:                                    # le biogenerateur : une trappe et son joint
        for y in range(4, 12):
            for x in range(4, 12):
                dx, dy = x - 7.5, y - 7.5
                distance = dx * dx + dy * dy
                if distance <= 17:
                    rows[y][x] = shade(base, 0.5) if distance > 11 else rgb(0x2E4A2C)
        rows[7][7] = rgb(0x9BE08A)
        rows[8][8] = rgb(0x9BE08A)
    return rows


def machine_front(color, kind, lit):
    rows = enamel(color)
    base = rgb(color)
    dark = shade(base, 0.4)
    if kind == "flour_mill":
        # la meule, vue de face, et la goulotte ou tombe la farine
        stone, stone_dark = rgb(0xB8B4AA), rgb(0x7E7A70)
        for y in range(2, 12):
            for x in range(3, 13):
                dx, dy = x - 7.5, y - 6.5
                distance = dx * dx + dy * dy
                if distance <= 22:
                    spoke = (x + y) % 4 == (1 if lit else 0)
                    rows[y][x] = stone_dark if distance > 17 or spoke else stone
        rows[6][7] = dark
        rows[6][8] = dark
        rows[7][7] = dark
        rows[7][8] = dark
        for x in range(6, 10):
            rows[12][x] = dark
            rows[13][x] = rgb(0xF6EFD8) if lit else shade(base, 0.7)
    elif kind == "bread_machine":
        # la porte du four et sa vitre
        for y in range(3, 12):
            for x in range(3, 13):
                border = x in (3, 12) or y in (3, 11)
                if border:
                    rows[y][x] = dark
                elif lit:
                    rows[y][x] = rgb(0xFFB02E) if (x + y) % 3 else rgb(0xFFD76A)
                else:
                    rows[y][x] = rgb(0x231B18) if (x + y) % 3 else rgb(0x2E2420)
        for x in range(5, 11):                # la miche derriere la vitre
            rows[9][x] = rgb(0xB8782E) if lit else rgb(0x3A2A20)
        for x in range(6, 10):
            rows[8][x] = rgb(0xD99A48) if lit else rgb(0x40302A)
        for x in range(4, 12):                # la poignee
            rows[13][x] = rgb(0xD8DCE0)
    else:
        # la cuve vitree du biogenerateur, et son voyant
        liquid = rgb(0x8FE86A) if lit else rgb(0x3B6A34)
        liquid_dark = rgb(0x4FB83C) if lit else rgb(0x2A4A26)
        for y in range(3, 13):
            for x in range(3, 10):
                border = x in (3, 9) or y in (3, 12)
                if border:
                    rows[y][x] = dark
                elif y < 6:
                    rows[y][x] = rgb(0xBFE4EA)
                else:
                    rows[y][x] = liquid if (x * 3 + y) % 4 else liquid_dark
        if lit:
            for (x, y) in ((5, 8), (7, 10), (6, 6)):
                rows[y][x] = rgb(0xEAFFD8)
        bolt = rgb(0xFFE14A) if lit else shade(base, 0.55)
        for (x, y) in ((12, 4), (11, 5), (11, 6), (12, 6), (13, 6), (12, 7), (12, 8), (11, 9)):
            rows[y][x] = bolt
        rows[12][12] = rgb(0x3DFF6A) if lit else rgb(0x1D3A24)
    return rows


def cream_icon():
    rows = blank()
    bowl, bowl_dark, cream, cream_dark = rgb(0x9A6B3F), rgb(0x6E4A29), rgb(0xFFF6DF), rgb(0xE6D8B4)
    for y in range(8, 13):
        inset = (0, 0, 1, 2, 3)[y - 8]
        for x in range(2 + inset, 14 - inset):
            put(rows, x, y, bowl if y < 11 else bowl_dark)
    for x in range(2, 14):
        put(rows, x, 7, bowl_dark)
    for x in range(3, 13):
        put(rows, x, 6, cream)
    for x in range(4, 12):
        put(rows, x, 5, cream if x % 3 else cream_dark)
    for x in range(6, 10):
        put(rows, x, 4, cream)
    put(rows, 7, 3, cream)
    return rows


def lard_icon():
    rows = blank()
    fat, fat_dark, edge = rgb(0xFBEFE6), rgb(0xE9CFC0), rgb(0xB89684)
    for y in range(5, 12):
        for x in range(3, 13):
            border = x in (3, 12) or y in (5, 11)
            put(rows, x, y, edge if border else (fat if (x + y) % 5 else fat_dark))
    for x in range(4, 12):
        put(rows, x, 6, rgb(0xFFFFFF))
    return rows


def wood_texture(seed_color):
    base = rgb(seed_color)
    rows = [[base for _ in range(16)] for _ in range(16)]
    for y in range(16):
        for x in range(16):
            tone = 1.0
            if y % 4 == 3:
                tone = 0.72                  # le joint entre deux planches
            elif (x * 7 + y * 3) % 11 == 0:
                tone = 0.88                  # une veine
            elif (x + y * 5) % 13 == 0:
                tone = 1.1
            rows[y][x] = shade(base, tone)
    return rows


def stone_texture():
    base = rgb(0x8A8D91)
    rows = [[base for _ in range(16)] for _ in range(16)]
    for y in range(16):
        for x in range(16):
            tone = 1.0
            if y % 8 == 7 or (x + (4 if (y // 8) % 2 else 0)) % 8 == 7:
                tone = 0.7                   # le mortier
            elif (x * 5 + y * 9) % 7 == 0:
                tone = 0.9
            elif (x * 3 + y * 11) % 17 == 0:
                tone = 1.1
            rows[y][x] = shade(base, tone)
    return rows


def fill_texture(color, light):
    base, bright = rgb(color), rgb(light)
    rows = [[base for _ in range(16)] for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if (x * 3 + y * 7) % 9 == 0:
                rows[y][x] = bright
            elif (x * 5 + y * 2) % 11 == 0:
                rows[y][x] = shade(base, 0.82)
    return rows


def basin_model(shell, fill, level):
    """Un bac : un fond, quatre parois, et le contenu a la hauteur du niveau."""
    all_faces = {face: {"texture": "#shell"} for face in ("north", "south", "east", "west", "up", "down")}
    elements = [
        {"from": [0, 0, 0], "to": [16, 2, 16], "faces": all_faces},
        {"from": [0, 2, 0], "to": [16, 8, 2], "faces": all_faces},
        {"from": [0, 2, 14], "to": [16, 8, 16], "faces": all_faces},
        {"from": [0, 2, 2], "to": [2, 8, 14], "faces": all_faces},
        {"from": [14, 2, 2], "to": [16, 8, 14], "faces": all_faces},
    ]
    textures = {"shell": shell, "particle": shell}
    if level > 0:
        textures["fill"] = fill
        elements.append({"from": [2, 2, 2], "to": [14, 2 + level * 1.75, 14],
                         "faces": {"up": {"texture": "#fill"}}})
    return {"parent": "minecraft:block/block", "textures": textures, "elements": elements}


def gmo_textures():
    panel, edge, dark = rgb(0xD9DEE2), rgb(0xAEB6BD), rgb(0x6F7880)
    glass, liquid, liquid_light = rgb(0x9FD8E8), rgb(0x3FBF5A), rgb(0x8FE8A0)
    side = [[panel for _ in range(16)] for _ in range(16)]
    for i in range(16):
        side[0][i] = edge
        side[15][i] = dark
        side[i][0] = edge
        side[i][15] = dark
    for y in range(3, 13):                   # l'eprouvette
        for x in range(5, 11):
            border = x in (5, 10) or y in (3, 12)
            side[y][x] = dark if border else (glass if y < 7 else (liquid_light if (x + y) % 3 == 0 else liquid))
    for (x, y) in ((2, 3), (13, 3), (2, 12), (13, 12)):
        side[y][x] = dark
    side[5][12] = rgb(0x3DFF6A)
    side[7][12] = rgb(0xFFB52E)
    top = [[panel for _ in range(16)] for _ in range(16)]
    for i in range(16):
        top[0][i] = edge
        top[15][i] = dark
        top[i][0] = edge
        top[i][15] = dark
    for y in range(4, 12):                   # la boite de culture
        for x in range(4, 12):
            dx, dy = x - 7.5, y - 7.5
            distance = dx * dx + dy * dy
            if distance <= 16:
                top[y][x] = dark if distance > 10.5 else (liquid_light if (x * 3 + y) % 4 == 0 else liquid)
    bottom = [[shade(dark, 0.8) for _ in range(16)] for _ in range(16)]
    return side, top, bottom


def block_drops_itself(name, survives=True):
    entry = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "%s:%s" % (NS, name)}]}
    if survives:
        entry["conditions"] = [{"condition": "minecraft:survives_explosion"}]
    write("data/%s/loot_table/blocks/%s.json" % (NS, name), {"type": "minecraft:block", "pools": [entry]})


def generated_item(name):
    write("assets/%s/models/item/%s.json" % (NS, name), {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "%s:item/%s" % (NS, name)},
    })
    write("assets/%s/items/%s.json" % (NS, name), {
        "model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, name)},
    })


def agriculture():
    for cereal in CEREALS:
        key, gmo = cereal[0], cereal[3]
        crop = key + "_crop"
        # la culture : huit stades, huit textures, comme le ble
        variants = {}
        for stage in range(8):
            write_png("assets/%s/textures/block/%s_stage_%d.png" % (NS, crop, stage), crop_stage(cereal, stage))
            write("assets/%s/models/block/%s_stage_%d.json" % (NS, crop, stage), {
                "parent": "minecraft:block/crop",
                "textures": {"crop": "%s:block/%s_stage_%d" % (NS, crop, stage)},
            })
            variants["age=%d" % stage] = {"model": "%s:block/%s_stage_%d" % (NS, crop, stage)}
        write("assets/%s/blockstates/%s.json" % (NS, crop), {"variants": variants})

        # le butin. Une cereale naturelle : mure, un a deux grains ; la semence
        # revient toujours, et la culture mure en rend d'autres. Un OGM : mure,
        # deux a quatre grains et AUCUNE semence — elle ne revient que si la
        # culture est arrachee avant d'etre mure.
        mature = {"condition": "minecraft:block_state_property", "block": "%s:%s" % (NS, crop),
                  "properties": {"age": "7"}}
        grain_pool = {"rolls": 1, "conditions": [mature], "entries": [{
            "type": "minecraft:item", "name": "%s:%s" % (NS, key),
            "functions": [
                {"function": "minecraft:set_count",
                 "count": {"type": "minecraft:uniform", "min": 2 if gmo else 1, "max": 4 if gmo else 2}},
                {"function": "minecraft:explosion_decay"},
            ],
        }]}
        seed_entry = {"type": "minecraft:item", "name": "%s:%s_seeds" % (NS, key)}
        if gmo:
            pools = [grain_pool, {
                "rolls": 1, "conditions": [{"condition": "minecraft:inverted", "term": mature}],
                "entries": [seed_entry],
            }]
        else:
            pools = [grain_pool, {"rolls": 1, "entries": [seed_entry]}, {
                "rolls": 1, "conditions": [mature], "entries": [dict(seed_entry, functions=[{
                    "function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune",
                    "formula": "minecraft:binomial_with_bonus_count",
                    "parameters": {"extra": 2, "probability": 0.5714286},
                }, {"function": "minecraft:explosion_decay"}])],
            }]
        write("data/%s/loot_table/blocks/%s.json" % (NS, crop), {"type": "minecraft:block", "pools": pools})

        write_png("assets/%s/textures/item/%s_seeds.png" % (NS, key), seeds_icon(cereal))
        write_png("assets/%s/textures/item/%s.png" % (NS, key), grain_icon(cereal))
        write_png("assets/%s/textures/item/%s_flour.png" % (NS, key), flour_icon(cereal[6], gmo))
        for item in (key + "_seeds", key, key + "_flour"):
            generated_item(item)

    write_png("assets/%s/textures/item/wheat_flour.png" % NS, flour_icon(WHEAT_HEAD, False))
    generated_item("wheat_flour")

    # les pains : ils ne sortent que de la machine a pain, il n'y a donc pas de recette d'etabli
    for (key, _fr, _en, crumb, sparkle, topping) in BREADS:
        write_png("assets/%s/textures/item/%s.png" % (NS, key), bread_icon(crumb, sparkle, topping))
        generated_item(key)

    for effect in ("life_steal", "last_stand", "immunity", "prospecting"):
        write_png("assets/%s/textures/mob_effect/%s.png" % (NS, effect), effect_icon(effect))

    write_png("assets/%s/textures/item/cream.png" % NS, cream_icon())
    write_png("assets/%s/textures/item/lard.png" % NS, lard_icon())
    generated_item("cream")
    generated_item("lard")

    # la mangeoire et l'abreuvoir : le meme bac, en bois ou en pierre
    write_png("assets/%s/textures/block/trough.png" % NS, wood_texture(0x9A6B3F))
    write_png("assets/%s/textures/block/trough_feed.png" % NS, fill_texture(0xD9B24A, 0xF1D67C))
    write_png("assets/%s/textures/block/water_dispenser.png" % NS, stone_texture())
    write_png("assets/%s/textures/block/water_dispenser_water.png" % NS, fill_texture(0x3B6FD0, 0x6FA0EC))
    for name, fill in (("trough", "trough_feed"), ("water_dispenser", "water_dispenser_water")):
        variants = {}
        for level in range(4):
            write("assets/%s/models/block/%s_%d.json" % (NS, name, level),
                  basin_model("%s:block/%s" % (NS, name), "%s:block/%s" % (NS, fill), level))
            variants["fill=%d" % level] = {"model": "%s:block/%s_%d" % (NS, name, level)}
        write("assets/%s/blockstates/%s.json" % (NS, name), {"variants": variants})
        write("assets/%s/items/%s.json" % (NS, name), {
            "model": {"type": "minecraft:model", "model": "%s:block/%s_0" % (NS, name)},
        })
        block_drops_itself(name)

    write("data/%s/recipe/trough.json" % NS, {
        "type": "minecraft:crafting_shaped", "category": "misc",
        "pattern": ["P P", "PPP"], "key": {"P": "#minecraft:planks"},
        "result": {"id": "%s:trough" % NS, "count": 1},
    })
    write("data/%s/recipe/water_dispenser.json" % NS, {
        "type": "minecraft:crafting_shaped", "category": "misc",
        "pattern": ["S S", "SBS"], "key": {"S": "minecraft:cobblestone", "B": "minecraft:bucket"},
        "result": {"id": "%s:water_dispenser" % NS, "count": 1},
    })

    # la machine a OGM
    side, top, bottom = gmo_textures()
    write_png("assets/%s/textures/block/gmo_machine_side.png" % NS, side)
    write_png("assets/%s/textures/block/gmo_machine_top.png" % NS, top)
    write_png("assets/%s/textures/block/gmo_machine_bottom.png" % NS, bottom)
    write("assets/%s/models/block/gmo_machine.json" % NS, {
        "parent": "minecraft:block/cube_bottom_top",
        "textures": {
            "top": "%s:block/gmo_machine_top" % NS,
            "bottom": "%s:block/gmo_machine_bottom" % NS,
            "side": "%s:block/gmo_machine_side" % NS,
        },
    })
    write("assets/%s/blockstates/gmo_machine.json" % NS,
          {"variants": {"": {"model": "%s:block/gmo_machine" % NS}}})
    write("assets/%s/items/gmo_machine.json" % NS, {
        "model": {"type": "minecraft:model", "model": "%s:block/gmo_machine" % NS},
    })
    block_drops_itself("gmo_machine")
    write("data/%s/recipe/gmo_machine.json" % NS, {
        "type": "minecraft:crafting_shaped", "category": "misc",
        "pattern": ["IGI", "DBD", "IRI"],
        "key": {
            "I": "minecraft:iron_ingot", "G": "minecraft:glass", "D": "minecraft:diamond",
            "B": "minecraft:bone_block", "R": "minecraft:redstone_block",
        },
        "result": {"id": "%s:gmo_machine" % NS, "count": 1},
    })

    # le moulin, la machine a pain, le biogenerateur : trois toles emaillees, une facade chacune
    machines = (
        ("flour_mill", 0xCBBE9E, "minecraft:grindstone", "minecraft:smooth_stone"),
        ("bread_machine", 0xA65A45, "minecraft:furnace", "minecraft:bricks"),
        ("biogenerator", 0x5E8C5A, "minecraft:composter", "minecraft:glass"),
    )
    for order, (name, color, core, shell) in enumerate(machines):
        write_png("assets/%s/textures/block/%s_front.png" % (NS, name), machine_front(color, name, False))
        write_png("assets/%s/textures/block/%s_front_on.png" % (NS, name), machine_front(color, name, True))
        write_png("assets/%s/textures/block/%s_side.png" % (NS, name), machine_side(color))
        write_png("assets/%s/textures/block/%s_top.png" % (NS, name), machine_top(color, name))
        for suffix, front in (("", "_front"), ("_on", "_front_on")):
            write("assets/%s/models/block/%s%s.json" % (NS, name, suffix), {
                "parent": "minecraft:block/orientable",
                "textures": {
                    "top": "%s:block/%s_top" % (NS, name),
                    "front": "%s:block/%s%s" % (NS, name, front),
                    "side": "%s:block/%s_side" % (NS, name),
                },
            })
        variants = {}
        for facing, angle in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for lit in (False, True):
                variant = {"model": "%s:block/%s%s" % (NS, name, "_on" if lit else "")}
                if angle:
                    variant["y"] = angle
                variants["facing=%s,lit=%s" % (facing, "true" if lit else "false")] = variant
        write("assets/%s/blockstates/%s.json" % (NS, name), {"variants": variants})
        write("assets/%s/items/%s.json" % (NS, name), {
            "model": {"type": "minecraft:model", "model": "%s:block/%s" % (NS, name)},
        })
        block_drops_itself(name)

        # Avec NTM NEXT : la machine d'assemblage. Sans : l'etabli.
        write("data/%s/recipe/assembly_machine/ass.dohy_%s.json" % (NS, name), {
            "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "hbm"}],
            "type": "hbm:assembly_machine",
            "duration": 200,
            "input_items": [
                {"count": 6, "ingredient": "#c:plates/steel"},
                {"ingredient": "hbm:circuit_basic"},
                {"ingredient": "hbm:motor"},
                {"ingredient": core},
            ],
            "order": 60010 + order,
            "output_items": ["%s:%s" % (NS, name)],
            "power": 100,
        })
        write("data/%s/recipe/%s.json" % (NS, name), {
            "neoforge:conditions": [{
                "type": "neoforge:not",
                "value": {"type": "neoforge:mod_loaded", "modid": "hbm"},
            }],
            "type": "minecraft:crafting_shaped",
            "category": "redstone",
            "pattern": ["ISI", "SCS", "IRI"],
            "key": {"I": "minecraft:iron_ingot", "S": shell, "C": core, "R": "minecraft:redstone_block"},
            "result": {"id": "%s:%s" % (NS, name), "count": 1},
        })

    # les farines et les pains, pour les contrats de production ; les cultures de cereales, pour ceux de recolte
    write("data/%s/tags/item/flours.json" % NS, {
        "replace": False,
        "values": ["%s:wheat_flour" % NS] + ["%s:%s_flour" % (NS, cereal[0]) for cereal in CEREALS],
    })
    write("data/%s/tags/item/breads.json" % NS, {
        "replace": False,
        "values": ["%s:%s" % (NS, bread[0]) for bread in BREADS],
    })
    write("data/%s/tags/block/cereal_crops.json" % NS, {
        "replace": False,
        "values": ["%s:%s_crop" % (NS, cereal[0]) for cereal in CEREALS],
    })

    # ce qu'une mangeoire et un biogenerateur acceptent : les grains d'ici, et le ble
    write("data/%s/tags/item/cereals.json" % NS, {
        "replace": False,
        "values": ["minecraft:wheat"] + ["%s:%s" % (NS, cereal[0]) for cereal in CEREALS],
    })


# -- Le spawn ------------------------------------------------------------------------
#
# La dimension (type, biome, generateur vide), la borne et ses sept ecrans, le bloc
# invisible des etiquettes. Le lieu lui-meme est dessine par spawn/SpawnBuilder.java.

# service, couleur de l'ecran, pictogramme 8 x 8
TERMINALS = [
    ("shop", 0x3DFF6A, ["..XXXX..", ".X.XX.X.", ".X.XX...", "..XXXX..", "...XX.X.", ".X.XX.X.", "..XXXX..", "...XX..."]),
    ("boutique", 0xFAC400, ["........", ".XXX....", "X...X...", "X...XXXX", "X...X.XX", ".XXX..X.", "........", "........"]),
    ("market", 0xFFB52E, ["......X.", "......X.", "...X..X.", "...X..X.", "X..X..X.", "X..X..X.", "X..X..X.", "XXXXXXXX"]),
    ("bank", 0x36A3FF, ["..XXXX..", ".X....X.", "X..XX..X", "X.X....X", "X.X....X", "X..XX..X", ".X....X.", "..XXXX.."]),
    ("contracts", 0x7C9BFF, [".XXXXX..", ".X...XX.", ".X.XX.X.", ".X....X.", ".X.XX.X.", ".X....X.", ".X.XX.X.", ".XXXXXX."]),
    ("museum", 0xEC4FB5, ["...XX...", "..XXXX..", ".XXXXXX.", ".X.XX.X.", ".X.XX.X.", ".X.XX.X.", ".XXXXXX.", "XXXXXXXX"]),
    ("return", 0xFF5A4A, ["........", "...X....", "..XX....", ".XXXXXXX", ".XXXXXXX", "..XX....", "...X....", "........"]),
    # un paquet cadeau
    ("daily", 0xFFD83A, [".XX..XX.", "X..XX..X", ".XXXXXX.", "XXXXXXXX", "X..XX..X", "X..XX..X", "X..XX..X", "XXXXXXXX"]),
    # une arche et ses marches
    ("portals", 0xC77DFF, ["..XXXX..", ".X....X.", "X......X", "X..XX..X", "X.X..X.X", "X.X..X.X", "X.X..X.X", "XXX..XXX"]),
    # une pioche
    ("mine", 0x5FD8E8, ["..XXXX..", ".X.XX.X.", "X..XX..X", "...XX...", "...XX...", "...XX...", "...XX...", "...XX..."]),
    # une capuche et un regard : le receleur
    ("black_market", 0x9B6BFF, ["..XXXX..", ".XXXXXX.", "XX....XX", "X.X..X.X", "X......X", "XX....XX", ".XXXXXX.", "XXXXXXXX"]),
    # une flamme sur un autel : l'autel des offrandes
    ("job_altar", 0xFF8A3D, ["...X....", "..XX.X..", "..XXXX..", ".XXXXXX.", ".XX..XX.", "..XXXX..", "XXXXXXXX", ".XXXXXX."]),
]


def terminal_front(color, glyph):
    rows = canvas(PANEL)
    frame(rows)
    screen, glow = rgb(0x0E1114), rgb(color)
    for y in range(2, 12):                   # l'ecran
        for x in range(2, 14):
            border = x in (2, 13) or y in (2, 11)
            rows[y][x] = DARK if border else screen
    for y, line in enumerate(glyph):         # le pictogramme
        for x, cell in enumerate(line):
            if cell == "X":
                rows[3 + y][4 + x] = glow
    for x in range(3, 13):                   # la tablette et son voyant
        rows[13][x] = SHADE
    rows[13][12] = glow
    rows[13][3] = SHINE
    return rows


def terminal_side():
    rows = canvas(PANEL)
    frame(rows)
    for y in (4, 6, 8):
        for x in range(4, 12):
            rows[y][x] = DARK
            rows[y + 1][x] = SHINE
    return rows


def terminal_top():
    rows = canvas(PANEL)
    frame(rows)
    for y in range(4, 12):
        for x in range(4, 12):
            rows[y][x] = SHADE if (x + y) % 2 else DARK
    return rows


def spawn():
    sky = {"minecraft:visual/sky_color": "#7fa8e8", "minecraft:visual/fog_color": "#c9d8ee"}
    # L'herbe et les feuilles des plaines (0,8 / 0,4) : le village du spawn garde ses couleurs.
    write("data/%s/worldgen/biome/spawn.json" % NS, {
        "attributes": sky,
        "carvers": [],
        "downfall": 0.4,
        "effects": {"water_color": "#3f76e4"},
        "features": [],
        "has_precipitation": False,
        "spawn_costs": {},
        "spawners": {group: [] for group in (
            "ambient", "axolotls", "creature", "misc", "monster", "underground_water_creature",
            "water_ambient", "water_creature")},
        "temperature": 0.8,
    })
    # Le ciel de l'Overworld, son horloge et son cycle ; les nuages plus bas que la place.
    write("data/%s/dimension_type/spawn.json" % NS, {
        "ambient_light": 0.12,
        "attributes": dict(sky, **{
            "minecraft:gameplay/bed_rule": {"can_set_spawn": "never", "can_sleep": "never"},
            "minecraft:gameplay/can_start_raid": False,
            "minecraft:gameplay/respawn_anchor_works": False,
            "minecraft:visual/ambient_light_color": "#0a0a0a",
            "minecraft:visual/cloud_color": "#e6ffffff",
            "minecraft:visual/cloud_height": 168.33,
        }),
        "coordinate_scale": 1.0,
        "default_clock": "minecraft:overworld",
        "has_ceiling": False,
        "has_ender_dragon_fight": False,
        "has_skylight": True,
        "height": 384,
        "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 384,
        "min_y": 0,
        "monster_spawn_block_light_limit": 0,
        "monster_spawn_light_level": 0,
        "timelines": "#minecraft:in_overworld",
    })
    write("data/%s/dimension/spawn.json" % NS, {
        "type": "%s:spawn" % NS,
        "generator": {
            "type": "minecraft:flat",
            "settings": {
                "biome": "%s:spawn" % NS,
                "features": False,
                "lakes": False,
                "layers": [],
                "structure_overrides": [],
            },
        },
    })

    write_png("assets/%s/textures/block/terminal_side.png" % NS, terminal_side())
    write_png("assets/%s/textures/block/terminal_top.png" % NS, terminal_top())
    variants = {}
    for (kind, color, glyph) in TERMINALS:
        write_png("assets/%s/textures/block/terminal_%s.png" % (NS, kind), terminal_front(color, glyph))
        write("assets/%s/models/block/terminal_%s.json" % (NS, kind), {
            "parent": "minecraft:block/orientable",
            "textures": {
                "top": "%s:block/terminal_top" % NS,
                "front": "%s:block/terminal_%s" % (NS, kind),
                "side": "%s:block/terminal_side" % NS,
            },
        })
        for facing, angle in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            variant = {"model": "%s:block/terminal_%s" % (NS, kind)}
            if angle:
                variant["y"] = angle
            variants["facing=%s,kind=%s" % (facing, kind)] = variant
    write("assets/%s/blockstates/terminal.json" % NS, {"variants": variants})
    write("assets/%s/items/terminal.json" % NS, {
        "model": {"type": "minecraft:model", "model": "%s:block/terminal_shop" % NS},
    })
    block_drops_itself("terminal")

    # l'etiquette flottante : un bloc sans forme, il lui faut quand meme un modele
    write("assets/%s/models/block/hologram.json" % NS, {"textures": {"particle": "%s:block/terminal_top" % NS}})
    write("assets/%s/blockstates/hologram.json" % NS, {"variants": {"": {"model": "%s:block/hologram" % NS}}})


# -- Le tracteur, ses outils, le silo et la pompe ------------------------------------------

FARM_PALETTE = {
    ".": None,
    "B": rgb(0x267680), "b": rgb(0x1D5A62), "c": rgb(0xE4D6B6),   # carrosserie, ombre, filet creme
    "D": rgb(0x34363C), "P": rgb(0x585A60), "G": rgb(0x222428),   # arceau, echappement, calandre
    "T": rgb(0x1C1C1E), "t": rgb(0x35353A), "h": rgb(0xE4D6B6),   # pneu, crampon, jante
    "S": rgb(0x969CA4), "L": rgb(0xC4CAD0), "s": rgb(0x6E747C),   # acier, lame, acier sombre
    "O": rgb(0xC4582C), "o": rgb(0x8E3E1E), "Y": rgb(0xFFB028),   # outil, son ombre, gyrophare
}

FARM_ICONS = {
    "tractor": (
        "................",
        "..DDDDDY........",
        "..D...D..P......",
        "..D...D..P......",
        "..D..GD..P......",
        "..D.GG..BBBBBB..",
        ".BBBBBBBBccccBG.",
        ".BBBBBBBBBBBBBG.",
        ".TTTTbbbbbbbbbG.",
        "TTttTTbbbbbTTT..",
        "TthhtTDDDDTTtTT.",
        "TthhtTDDDDTthtT.",
        "TTttTT....TTtTT.",
        ".TTTT......TTT..",
        "................",
        "................",
    ),
    "tractor_plow": (
        "................",
        "................",
        ".DD.............",
        "..DD............",
        "...OOOOOOOOOOOO.",
        "...ooooooooooooo",
        "....S....S....S.",
        "....S....S....S.",
        "...LS...LS...LS.",
        "..LLLs.LLLs.LLLs",
        ".LLLs.LLLs.LLLs.",
        ".LLs..LLs..LLs..",
        "................",
        "................",
        "................",
        "................",
    ),
    "tractor_seeder": (
        "................",
        "................",
        ".SSSSSSSSSSSSSS.",
        ".OOOOOOOOOOOOOO.",
        ".OOOOOOOOOOOOOO.",
        ".oOOOOOOOOOOOOo.",
        "..oooooooooooo..",
        ".TT.P..P..P.TT..",
        "TttTP..P..PTttT.",
        "ThhTP..P..PThhT.",
        "TttT.......TttT.",
        ".TT.........TT..",
        "................",
        "................",
        "................",
        "................",
    ),
    "tractor_spreader": (
        "................",
        "...SSSSSSSSSS...",
        "...OOOOOOOOOO...",
        "...OOOOOOOOOO...",
        "...OOOOOOOOOO...",
        "....oOOOOOOo....",
        ".....oooooo.....",
        "..TT...PP...TT..",
        ".TttT..PP..TttT.",
        ".ThhT..PP..ThhT.",
        ".TttT.ssss.TttT.",
        "SSSSSSSSSSSSSSSS",
        ".L..L..L..L..L..",
        "................",
        "................",
        "................",
    ),
    "tractor_harvester": (
        "................",
        "................",
        "..S...S...S...S.",
        ".SSSSSSSSSSSSSSS",
        "..S...S...S...S.",
        ".DDDDDDDDDDDDDDD",
        "..S...S...S...S.",
        ".SSSSSSSSSSSSSSS",
        "OOOOOOOOOOOOOOOO",
        "OOOOOOOOOOOOOOOO",
        "oooooooooooooooo",
        "LLLLLLLLLLLLLLLL",
        "L.L.L.L.L.L.L.L.",
        "................",
        "................",
        "................",
    ),
}


def farm_icon(name):
    rows = []
    for line in FARM_ICONS[name]:
        assert len(line) == 16, (name, line)
        rows.append([FARM_PALETTE[ch] for ch in line])
    assert len(rows) == 16, name
    return rows


def corrugated(color, window=None):
    """Une tole ondulee : des nervures verticales ; `window` y ouvre un regard sur le grain."""
    base = rgb(color)
    rows = [[shade(base, (1.10, 1.0, 0.86, 0.94)[x % 4]) for x in range(16)] for _y in range(16)]
    for x in range(16):
        rows[0][x] = shade(base, 0.7)
        rows[15][x] = shade(base, 0.6)
    for y in (5, 10):                        # deux cerclages
        for x in range(16):
            rows[y][x] = shade(base, 0.72)
    if window is not None:
        grain, grain_light = rgb(window), shade(rgb(window), 1.2)
        for y in range(2, 14):
            rows[y][6] = shade(base, 0.5)
            rows[y][9] = shade(base, 0.5)
            for x in (7, 8):
                rows[y][x] = rgb(0x20262C) if y < 6 else (grain_light if (x + y) % 3 == 0 else grain)
        for x in range(6, 10):
            rows[1][x] = shade(base, 0.5)
            rows[14][x] = shade(base, 0.5)
    return rows


def silo_roof(color):
    """Le toit vu de dessus : des anneaux qui montent vers le chapeau."""
    base = rgb(color)
    rows = []
    for y in range(16):
        row = []
        for x in range(16):
            ring = min(x, 15 - x, y, 15 - y)
            row.append(shade(base, 0.78 + 0.05 * ring if ring % 2 else 0.70 + 0.05 * ring))
        rows.append(row)
    for (x, y) in ((7, 7), (8, 7), (7, 8), (8, 8)):
        rows[y][x] = shade(base, 0.5)
    return rows


def pump_front(lit_color):
    rows = enamel(0xE6DEC8)
    teal, dark = rgb(0x267680), rgb(0x23262A)
    for y in range(0, 3):                    # le bandeau
        for x in range(16):
            rows[y][x] = shade(teal, 1.1 if y == 0 else 1.0)
    for y in range(4, 9):                    # l'afficheur
        for x in range(5, 11):
            rows[y][x] = dark
    for (x, y) in ((6, 5), (7, 5), (9, 5), (6, 7), (8, 7), (9, 7)):
        rows[y][x] = rgb(lit_color)
    for y in range(10, 13):                  # la trappe
        for x in range(6, 10):
            rows[y][x] = shade(rgb(0xE6DEC8), 0.78)
    rows[11][9] = dark
    return rows


def pump_side():
    rows = enamel(0xE6DEC8)
    teal = rgb(0x267680)
    for y in range(0, 3):
        for x in range(16):
            rows[y][x] = shade(teal, 1.1 if y == 0 else 1.0)
    for y in range(5, 12, 2):                # des ouies
        for x in range(6, 10):
            rows[y][x] = shade(rgb(0xE6DEC8), 0.6)
    return rows


def farm_machine(name, order, plates, extras, pattern, key):
    """Les deux recettes d'un engin : la machine d'assemblage avec NTM NEXT, l'etabli sans."""
    write("data/%s/recipe/assembly_machine/ass.dohy_%s.json" % (NS, name), {
        "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "hbm"}],
        "type": "hbm:assembly_machine",
        "duration": 300,
        "input_items": [{"count": plates, "ingredient": "#c:plates/steel"}]
                       + [({"count": count, "ingredient": item} if count > 1 else {"ingredient": item})
                          for (item, count) in extras],
        "order": order,
        "output_items": ["%s:%s" % (NS, name)],
        "power": 100,
    })
    write("data/%s/recipe/%s.json" % (NS, name), {
        "neoforge:conditions": [{
            "type": "neoforge:not",
            "value": {"type": "neoforge:mod_loaded", "modid": "hbm"},
        }],
        "type": "minecraft:crafting_shaped",
        "category": "redstone",
        "pattern": pattern,
        "key": key,
        "result": {"id": "%s:%s" % (NS, name), "count": 1},
    })


def farming():
    for name in FARM_ICONS:
        write_png("assets/%s/textures/item/%s.png" % (NS, name), farm_icon(name))
        generated_item(name)

    # le silo : une cuve en tole ondulee sous un toit a gradins
    write_png("assets/%s/textures/block/silo_side.png" % NS, corrugated(0xAEB6BE, 0xD9B24A))
    write_png("assets/%s/textures/block/silo_roof.png" % NS, silo_roof(0xC2C9D0))
    write_png("assets/%s/textures/block/silo_base.png" % NS, corrugated(0x4A4E56))
    side, roof, base = ("%s:block/silo_%s" % (NS, part) for part in ("side", "roof", "base"))

    def box(start, end, texture, faces="nsewud"):
        names = {"n": "north", "s": "south", "e": "east", "w": "west", "u": "up", "d": "down"}
        return {"from": start, "to": end,
                "faces": {names[face]: {"texture": texture} for face in faces}}

    write("assets/%s/models/block/silo.json" % NS, {
        "parent": "minecraft:block/block",
        "textures": {"particle": side, "side": side, "roof": roof, "base": base},
        "elements": [
            box([1, 0, 1], [15, 1, 15], "#base"),
            box([2, 1, 2], [14, 12, 14], "#side", "nsew"),
            box([1, 12, 1], [15, 13, 15], "#roof"),
            box([3, 13, 3], [13, 14, 13], "#roof", "nsewu"),
            box([5, 14, 5], [11, 15, 11], "#roof", "nsewu"),
            box([7, 15, 7], [9, 16, 9], "#base", "nsewu"),
        ],
    })
    write("assets/%s/blockstates/silo.json" % NS, {"variants": {"": {"model": "%s:block/silo" % NS}}})
    write("assets/%s/items/silo.json" % NS, {
        "model": {"type": "minecraft:model", "model": "%s:block/silo" % NS},
    })
    block_drops_itself("silo")

    # la pompe a carburant : une borne creme a bandeau bleu petrole, son pistolet sur le flanc
    write_png("assets/%s/textures/block/fuel_pump_front.png" % NS, pump_front(0x7CF08A))
    write_png("assets/%s/textures/block/fuel_pump_side.png" % NS, pump_side())
    write_png("assets/%s/textures/block/fuel_pump_dark.png" % NS, corrugated(0x34363C))
    front, flank, dark = ("%s:block/fuel_pump_%s" % (NS, part) for part in ("front", "side", "dark"))
    write("assets/%s/models/block/fuel_pump.json" % NS, {
        "parent": "minecraft:block/block",
        "textures": {"particle": flank, "front": front, "side": flank, "dark": dark},
        "elements": [
            box([2, 0, 2], [14, 2, 14], "#dark"),
            {"from": [3, 2, 4], "to": [13, 16, 12], "faces": {
                "north": {"texture": "#front", "uv": [3, 0, 13, 14]},
                "south": {"texture": "#side", "uv": [3, 0, 13, 14]},
                "east": {"texture": "#side", "uv": [4, 0, 12, 14]},
                "west": {"texture": "#side", "uv": [4, 0, 12, 14]},
                "up": {"texture": "#side", "uv": [3, 0, 13, 3]},
            }},
            box([13, 7, 7], [15, 12, 9], "#dark"),          # le pistolet
            box([13, 3, 7.5], [14, 7, 8.5], "#dark", "nsewd"),  # son tuyau
        ],
    })
    variants = {}
    for facing, angle in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        variant = {"model": "%s:block/fuel_pump" % NS}
        if angle:
            variant["y"] = angle
        variants["facing=%s" % facing] = variant
    write("assets/%s/blockstates/fuel_pump.json" % NS, {"variants": variants})
    write("assets/%s/items/fuel_pump.json" % NS, {
        "model": {"type": "minecraft:model", "model": "%s:block/fuel_pump" % NS},
    })
    block_drops_itself("fuel_pump")

    iron = "minecraft:iron_ingot"
    farm_machine("tractor", 60020, 16,
                 [("hbm:motor", 2), ("hbm:circuit_basic", 1), ("minecraft:minecart", 1)],
                 ["IFI", "BMB", "I I"],
                 {"I": iron, "F": "minecraft:furnace", "B": "minecraft:iron_block", "M": "minecraft:minecart"})
    farm_machine("tractor_plow", 60021, 6, [("minecraft:iron_hoe", 3)],
                 ["III", "HHH"], {"I": iron, "H": "minecraft:iron_hoe"})
    farm_machine("tractor_seeder", 60022, 6, [("minecraft:hopper", 2)],
                 ["IHI", "III"], {"I": iron, "H": "minecraft:hopper"})
    farm_machine("tractor_spreader", 60023, 6, [("minecraft:cauldron", 1), ("hbm:motor", 1)],
                 ["ICI", "III"], {"I": iron, "C": "minecraft:cauldron"})
    farm_machine("tractor_harvester", 60024, 8, [("minecraft:shears", 3), ("hbm:motor", 1)],
                 ["SSS", "IRI", "III"], {"I": iron, "S": "minecraft:shears", "R": "minecraft:redstone_block"})
    farm_machine("silo", 60025, 8, [("minecraft:barrel", 2), ("minecraft:hopper", 1)],
                 ["III", "IBI", "IHI"], {"I": iron, "B": "minecraft:barrel", "H": "minecraft:hopper"})
    farm_machine("fuel_pump", 60026, 6, [("minecraft:bucket", 1), ("hbm:motor", 1)],
                 ["III", "IUI", "IRI"], {"I": iron, "U": "minecraft:bucket", "R": "minecraft:redstone_block"})


# Les douze reliques du pass mensuel (pass/Relic.java) : leurs noms. Leurs textures sont
# dessinees par tools/pass_assets.py.
RELICS = [
    ("relic_janvier", "Cristal de givre", "Frost Crystal"),
    ("relic_fevrier", "Coeur de cristal", "Crystal Heart"),
    ("relic_mars", "Trefle porte-bonheur", "Lucky Clover"),
    ("relic_avril", "Oeuf d'or", "Golden Egg"),
    ("relic_mai", "Brin de muguet", "Lily of the Valley"),
    ("relic_juin", "Lyre de l'ete", "Summer Lyre"),
    ("relic_juillet", "Coquillage des vacances", "Holiday Seashell"),
    ("relic_aout", "Soleil de plomb", "Scorching Sun"),
    ("relic_septembre", "Lanterne de la rentree", "Back-to-School Lantern"),
    ("relic_octobre", "Citrouille maudite", "Cursed Pumpkin"),
    ("relic_novembre", "Feuille d'automne", "Autumn Leaf"),
    ("relic_decembre", "Etoile de Noel", "Christmas Star"),
]


def lang():
    fr = {
        "itemGroup.dohy.machines": "DoHy — machines",
        "itemGroup.dohy.agriculture": "DoHy — agriculture",
        "block.dohy.trading_server": "Serveur de trading",
        "block.dohy.terminal": "Borne du spawn",
        "block.dohy.hologram": "Etiquette flottante",
        "block.dohy.trough": "Mangeoire",
        "block.dohy.water_dispenser": "Abreuvoir",
        "block.dohy.gmo_machine": "Machine a OGM",
        "item.dohy.cream": "Creme",
        "item.dohy.lard": "Saindoux",
    }
    en = {
        "itemGroup.dohy.machines": "DoHy — machines",
        "itemGroup.dohy.agriculture": "DoHy — farming",
        "block.dohy.trading_server": "Trading Server",
        "block.dohy.terminal": "Spawn Terminal",
        "block.dohy.hologram": "Floating Label",
        "block.dohy.trough": "Trough",
        "block.dohy.water_dispenser": "Water Dispenser",
        "block.dohy.gmo_machine": "GMO Machine",
        "item.dohy.cream": "Cream",
        "item.dohy.lard": "Lard",
    }
    fr.update({
        "block.dohy.flour_mill": "Moulin",
        "block.dohy.bread_machine": "Machine a pain",
        "block.dohy.biogenerator": "Biogenerateur",
        "item.dohy.wheat_flour": "Farine de ble",
        "effect.dohy.life_steal": "Vol de vigueur",
        "effect.dohy.last_stand": "Dernier rempart",
        "effect.dohy.immunity": "Immunite",
        "effect.dohy.prospecting": "Flair du mineur",
        "tooltip.dohy.climate.cold": "Climat froid : taiga, toundra, sommets",
        "tooltip.dohy.climate.temperate": "Climat tempere : plaines, forets, marais",
        "tooltip.dohy.climate.hot": "Climat chaud : jungle, savane, desert",
        "tooltip.dohy.climate.gmo": "OGM : pousse partout, ne rend aucune semence",
    })
    en.update({
        "block.dohy.flour_mill": "Flour Mill",
        "block.dohy.bread_machine": "Bread Machine",
        "block.dohy.biogenerator": "Biogenerator",
        "item.dohy.wheat_flour": "Wheat Flour",
        "effect.dohy.life_steal": "Life Steal",
        "effect.dohy.last_stand": "Last Stand",
        "effect.dohy.immunity": "Immunity",
        "effect.dohy.prospecting": "Prospecting",
        "tooltip.dohy.climate.cold": "Cold climate: taiga, tundra, peaks",
        "tooltip.dohy.climate.temperate": "Temperate climate: plains, forests, swamps",
        "tooltip.dohy.climate.hot": "Hot climate: jungle, savanna, desert",
        "tooltip.dohy.climate.gmo": "GMO: grows anywhere, never gives seeds back",
    })
    fr.update({
        "entity.dohy.tractor": "Tracteur",
        "item.dohy.tractor": "Tracteur",
        "item.dohy.tractor_plow": "Charrue",
        "item.dohy.tractor_seeder": "Semoir",
        "item.dohy.tractor_spreader": "Epandeur",
        "item.dohy.tractor_harvester": "Moissonneuse",
        "block.dohy.silo": "Silo",
        "block.dohy.fuel_pump": "Pompe a carburant",
        "block.dohy.palette": "Palette d'armement",
    })
    en.update({
        "entity.dohy.tractor": "Tractor",
        "item.dohy.tractor": "Tractor",
        "item.dohy.tractor_plow": "Plow",
        "item.dohy.tractor_seeder": "Seeder",
        "item.dohy.tractor_spreader": "Spreader",
        "item.dohy.tractor_harvester": "Harvester",
        "block.dohy.silo": "Silo",
        "block.dohy.fuel_pump": "Fuel Pump",
        "block.dohy.palette": "Ammunition Pallet",
    })
    # La guerre des nations (lot 22l), l'encyclopedie et les plans (lot 23a), le pass mensuel (lot 23b).
    fr.update({
        "entity.dohy.soldier": "Soldat",
        "item.dohy.plan": "Plan de construction",
        "item.dohy.plan.of": "Plan : %s",
        "item.dohy.plan.help.place": "Clic droit sur un bloc : poser le plan",
        "item.dohy.plan.help.turn": "Accroupi + clic droit : tourner d'un quart",
        "item.dohy.plan.help.menu": "Clic droit en l'air : le menu du plan",
        "key.dohy.encyclopedia": "Encyclopedie",
    })
    en.update({
        "entity.dohy.soldier": "Soldier",
        "item.dohy.plan": "Construction Plan",
        "item.dohy.plan.of": "Plan: %s",
        "item.dohy.plan.help.place": "Right-click a block: place the plan",
        "item.dohy.plan.help.turn": "Sneak + right-click: turn a quarter",
        "item.dohy.plan.help.menu": "Right-click in the air: plan menu",
        "key.dohy.encyclopedia": "Encyclopedia",
    })
    for (path, name_fr, name_en) in RELICS:
        fr["item.dohy.%s" % path] = name_fr
        en["item.dohy.%s" % path] = name_en
    for (key, name_fr, name_en, gmo, *_rest) in CEREALS:
        of = "d'" if name_fr[0] in "AEIOU" else "de "
        fr["block.dohy.%s_crop" % key] = "Culture %s%s" % (of, name_fr.lower())
        en["block.dohy.%s_crop" % key] = "%s Crop" % name_en
        fr["item.dohy.%s_seeds" % key] = "Semences %s%s" % (of, name_fr.lower())
        en["item.dohy.%s_seeds" % key] = "%s Seeds" % name_en
        fr["item.dohy.%s" % key] = name_fr
        en["item.dohy.%s" % key] = name_en
        fr["item.dohy.%s_flour" % key] = "Farine %s%s" % (of, name_fr.lower())
        en["item.dohy.%s_flour" % key] = "%s Flour" % name_en
    for (key, name_fr, name_en, *_rest) in BREADS:
        fr["item.dohy.%s" % key] = name_fr
        en["item.dohy.%s" % key] = name_en
        for index, line in enumerate(BREAD_LORE_FR[key]):
            fr["tooltip.dohy.%s.%d" % (key, index + 1)] = line
        for index, line in enumerate(BREAD_LORE_EN[key]):
            en["tooltip.dohy.%s.%d" % (key, index + 1)] = line
    write("assets/%s/lang/fr_fr.json" % NS, fr)
    write("assets/%s/lang/en_us.json" % NS, en)


# Les minerais de la Mine : ceux du jeu (emeraude comprise) et ceux du PalaMod a leur taux normal.
# La pepite d'endium reste propre a la dimension du Mineur.
MINE_ORES = [
    "minecraft:ore_dirt", "minecraft:ore_gravel", "minecraft:ore_granite_upper", "minecraft:ore_granite_lower",
    "minecraft:ore_diorite_upper", "minecraft:ore_diorite_lower", "minecraft:ore_andesite_upper",
    "minecraft:ore_andesite_lower", "minecraft:ore_tuff", "minecraft:ore_coal_upper", "minecraft:ore_coal_lower",
    "minecraft:ore_iron_upper", "minecraft:ore_iron_middle", "minecraft:ore_iron_small", "minecraft:ore_gold",
    "minecraft:ore_gold_lower", "minecraft:ore_redstone", "minecraft:ore_redstone_lower", "minecraft:ore_diamond",
    "minecraft:ore_diamond_medium", "minecraft:ore_diamond_large", "minecraft:ore_diamond_buried",
    "minecraft:ore_lapis", "minecraft:ore_lapis_buried", "minecraft:ore_copper", "minecraft:ore_emerald",
    "minecraft:underwater_magma", "minecraft:disk_sand", "minecraft:disk_clay", "minecraft:disk_gravel",
    "palamod:ore_amethyst", "palamod:ore_findium", "palamod:ore_paladium_green", "palamod:ore_paladium",
    "palamod:ore_titane", "palamod:ore_trixium", "palamod:ore_invoker", "palamod:xp_bush",
]

# Les minerais des mods, poses s'ils existent (entrees facultatives d'un tag) : le zinc de Create et
# les minerais du monde normal de NTM NEXT, releves dans ses sources (HbmPlacedFeatures).
# Les minerais des mods presents, en entrees facultatives. Ceux de NTM NEXT passent par les copies
# de `tools/mine_ntm_ores.py` (sans l'interrupteur `overworld_ores`, que le datapack de la Terre
# coupe), le gneiss avant les minerais qui le remplacent.
MINE_NTM_ORES = [
    "stratum_gneiss", "stratum_hematite", "stratum_bauxite", "stratum_malachite",
    "ore_cave_sulfur", "ore_cave_asbestos",
    "ore_uranium", "ore_thorium", "ore_titanium", "ore_sulfur", "ore_aluminium", "ore_fluorite",
    "ore_niter", "ore_tungsten", "ore_lead", "ore_beryllium", "ore_rare", "ore_lignite", "ore_asbestos",
    "ore_cinnabar", "ore_cobalt", "ore_coltan", "ore_alexandrite", "ore_limestone",
    "ore_gneiss_iron", "ore_gneiss_gold", "ore_gneiss_copper", "ore_gneiss_asbestos", "ore_gneiss_lithium",
    "ore_gneiss_uranium", "ore_gneiss_rare", "ore_gneiss_gas",
    "cluster_iron", "cluster_titanium", "cluster_aluminium", "cluster_copper",
    "deposit_iron", "deposit_titanium", "deposit_tungsten", "deposit_cinnabar", "deposit_zirconium",
    "deposit_borax", "deposit_coltan",
]
MINE_MOD_ORES = ["create:zinc_ore", "create:striated_ores_overworld"] + [
    "%s:mine/hbm/%s" % (NS, name) for name in MINE_NTM_ORES]


def mine():
    """La Mine (`dohy:mine`) : un monde tout en roche, sans surface, un seul biome, aucun monstre hors
    de ses salles a spawner.

    Demande du joueur (2026-11-13) : « uniquement sous terre, pas de surface ». Le terrain est plein
    du fond au plafond (densite constante) : pierre, ardoise des abimes sous y = 0 a 8, bedrock au
    fond et au plafond (y 123 a 127). Les galeries sont celles des carvers du jeu (cavernes, boyaux,
    ravins) ; la lave n'occupe que le bas des galeries les plus profondes, l'eau ne vient que des
    sources. Pas de ciel : aucune lumiere du jour, seulement celle des torches et du lichen.
    """
    write("data/%s/dimension_type/mine.json" % NS, {
        "ambient_light": 0.0,
        "attributes": {
            "minecraft:audio/ambient_sounds": {
                "mood": {"block_search_extent": 8, "offset": 2.0, "sound": "minecraft:ambient.cave",
                         "tick_delay": 6000},
            },
            "minecraft:gameplay/bed_rule": {"can_set_spawn": "never", "can_sleep": "never"},
            "minecraft:gameplay/can_start_raid": False,
            "minecraft:gameplay/respawn_anchor_works": False,
            "minecraft:visual/ambient_light_color": "#0a0a0a",
            "minecraft:visual/fog_color": "#101114",
        },
        "coordinate_scale": 1.0,
        "default_clock": "minecraft:overworld",
        "has_ceiling": True,
        "has_ender_dragon_fight": False,
        "has_skylight": False,
        "height": 192,
        "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 192,
        "min_y": -64,
        "monster_spawn_block_light_limit": 0,
        "monster_spawn_light_level": 0,
        "skybox": "none",
        "timelines": "#minecraft:in_overworld",
    })
    bedrock = {"type": "minecraft:block", "result_state": {"Name": "minecraft:bedrock"}}
    write("data/%s/worldgen/noise_settings/mine.json" % NS, {
        "aquifers_enabled": False,
        "default_block": {"Name": "minecraft:stone"},
        "default_fluid": {"Name": "minecraft:water", "Properties": {"level": "0"}},
        "disable_mob_generation": True,
        "legacy_random_source": False,
        "noise": {"height": 192, "min_y": -64, "size_horizontal": 1, "size_vertical": 2},
        # Une densite constante : de la roche partout ; les galeries viennent des carvers.
        "noise_router": {
            "barrier": 0.0, "continents": 0.0, "depth": 0.0, "erosion": 0.0, "final_density": 1.0,
            "fluid_level_floodedness": 0.0, "fluid_level_spread": 0.0, "lava": 0.0,
            "preliminary_surface_level": 0.0, "ridges": 0.0, "temperature": 0.0, "vegetation": 0.0,
            "vein_gap": 0.0, "vein_ridged": 0.0, "vein_toggle": 0.0,
        },
        "ore_veins_enabled": False,
        # Le niveau de la mer sous le monde : aucune galerie ne se remplit d'eau.
        "sea_level": -64,
        "spawn_target": [],
        "surface_rule": {"type": "minecraft:sequence", "sequence": [
            {"type": "minecraft:condition",
             "if_true": {"type": "minecraft:not", "invert": {
                 "type": "minecraft:vertical_gradient", "random_name": "minecraft:bedrock_roof",
                 "true_at_and_below": {"below_top": 5}, "false_at_and_above": {"below_top": 0}}},
             "then_run": bedrock},
            {"type": "minecraft:condition",
             "if_true": {"type": "minecraft:vertical_gradient", "random_name": "minecraft:bedrock_floor",
                         "true_at_and_below": {"above_bottom": 0}, "false_at_and_above": {"above_bottom": 5}},
             "then_run": bedrock},
            {"type": "minecraft:condition",
             "if_true": {"type": "minecraft:vertical_gradient", "random_name": "minecraft:deepslate",
                         "true_at_and_below": {"absolute": 0}, "false_at_and_above": {"absolute": 8}},
             "then_run": {"type": "minecraft:block",
                          "result_state": {"Name": "minecraft:deepslate", "Properties": {"axis": "y"}}}},
        ]},
    })
    write("data/%s/dimension/mine.json" % NS, {
        "type": "%s:mine" % NS,
        "generator": {
            "type": "minecraft:noise",
            "biome_source": {"type": "minecraft:fixed", "biome": "%s:mine" % NS},
            "settings": "%s:mine" % NS,
        },
    })
    write("data/%s/worldgen/biome/mine.json" % NS, {
        "carvers": ["minecraft:cave", "minecraft:cave_extra_underground", "minecraft:canyon"],
        "downfall": 0.4,
        "effects": {"water_color": "#3f76e4"},
        "features": [
            [],
            ["minecraft:lake_lava_underground"],
            ["minecraft:amethyst_geode"],
            # Les salles a spawner (MineSpawnerRoomFeature), au rang des structures souterraines.
            ["%s:mine/spawner_room" % NS],
            [],
            [],
            MINE_ORES,
            # Sous terre, rien de la surface : quelques stalactites, du lichen luisant.
            ["minecraft:pointed_dripstone"],
            ["minecraft:spring_water", "minecraft:spring_lava"],
            ["minecraft:glow_lichen"],
            [],
        ],
        "has_precipitation": False,
        "spawn_costs": {},
        "spawners": {kind: [] for kind in ("ambient", "axolotls", "creature", "misc", "monster",
                                           "underground_water_creature", "water_ambient", "water_creature")},
        "temperature": 0.8,
    })
    # Les salles a spawner (demande du 2026-11-28) : des monstres et des betes des metiers de
    # Chasseur et d'Alchimiste. Un essai par chunk a une chance sur six, que la roche valide presque
    # toujours (mesure : 142 salles sur 29 x 29 chunks, une tous les six chunks).
    write("data/%s/worldgen/configured_feature/mine_spawner_room.json" % NS,
          {"type": "%s:mine_spawner_room" % NS, "config": {}})
    write("data/%s/worldgen/placed_feature/mine/spawner_room.json" % NS, {
        "feature": "%s:mine_spawner_room" % NS,
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": 6},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:height_range", "height": {
                "type": "minecraft:uniform", "min_inclusive": {"absolute": -48}, "max_inclusive": {"absolute": 112}}},
            {"type": "minecraft:biome"},
        ],
    })
    write("data/%s/tags/worldgen/placed_feature/mine_mod_ores.json" % NS, {
        "values": [{"id": feature, "required": False} for feature in MINE_MOD_ORES],
    })
    write("data/%s/neoforge/biome_modifier/mine_mod_ores.json" % NS, {
        "type": "neoforge:add_features",
        "biomes": "%s:mine" % NS,
        "features": "#%s:mine_mod_ores" % NS,
        "step": "underground_ores",
    })



# -- Les palettes d'armement ---------------------------------------------------------
#
# Une palette de bois clair : cinq planches de dessus, neuf des, trois semelles.
# Les caisses qui s'y empilent sont dessinees par le rendu de l'entite, depuis
# une seule image : la caisse longue des obus (bois peint kaki, deux poignees de
# corde), la boite metallique des munitions (tole olive, poignee, levier), la
# caisse geante des missiles (bois sable cercle de fer, plaque de danger sur le
# troncon du milieu). Tout est dessine ici.

# Les objets de NTM NEXT par famille, releves dans son jar (hbm 1.0.3) ; entrees
# facultatives : sans le mod, elles ne font rien.
PALETTE_OBUS = (
    ["ammo_arty", "ammo_arty_cargo", "ammo_arty_chlorine", "ammo_arty_classic", "ammo_arty_he",
     "ammo_arty_mini_nuke", "ammo_arty_mini_nuke_multi", "ammo_arty_mustard_gas", "ammo_arty_nuke",
     "ammo_arty_phosgene", "ammo_arty_phosphorus", "ammo_arty_phosphorus_multi",
     "ammo_shell", "ammo_shell_apfsds_du", "ammo_shell_apfsds_t", "ammo_shell_explosive", "ammo_shell_w9"]
    + ["ammo_standard_nuke_%s" % k for k in ("balefire", "demo", "high", "hive", "standard", "tots")]
    + ["ammo_standard_rocket_%s" % k for k in ("demo", "he", "heat", "inc", "phosphorus")]
)
PALETTE_MUNITIONS = (
    ["ammo_standard_%s" % k for k in (
        "b75 b75_exp b75_inc bmg50_ap bmg50_du bmg50_fmj bmg50_he bmg50_jhp bmg50_sm bmg50_sp capacitor "
        "capacitor_ir capacitor_overcharge coil_ferrouranium coil_tungsten ct_hook ct_mortar ct_mortar_charge "
        "flame_balefire flame_diesel flame_gas flame_napalm g10 g10_du g10_explosive g10_shrapnel g10_slug g12 "
        "g12_bp g12_bp_magnum g12_bp_slug g12_explosive g12_flechette g12_magnum g12_phosphorus g12_slug "
        "g26_flare g26_flare_supply g26_flare_weapon g40_demo g40_he g40_heat g40_inc g40_phosphorus m357_ap "
        "m357_bp m357_express m357_fmj m357_jhp m357_sp m44_ap m44_bp m44_express m44_fmj m44_jhp m44_sp "
        "p22_ap p22_fmj p22_jhp p22_sp p45_ap p45_du p45_fmj p45_jhp p45_sp p9_ap p9_fmj p9_jhp p9_sp "
        "r556_ap r556_fmj r556_jhp r556_sp r762_ap r762_du r762_fmj r762_he r762_jhp r762_sp stone stone_ap "
        "stone_iron stone_shot tau_uranium").split()]
    + ["ammo_container", "ammo_container_alt", "ammo_dgk"]
    + ["ammo_secret_%s" % k for k in ("bmg50_black", "bmg50_equestrian", "folly_nuke", "folly_sm",
                                      "g12_equestrian", "m44_equestrian", "p35_800", "p35_800_bl")]
)
PALETTE_MISSILES = (
    ["ammo_himars_%s" % k for k in ("single", "single_tb", "standard", "standard_he", "standard_lava",
                                    "standard_mini_nuke", "standard_tb", "standard_wp")]
    + ["missile_%s" % k for k in (
        "anti_ballistic bhole burst buster buster_strong cluster cluster_strong custom decoy doomsday "
        "doomsday_rusted drill emp emp_strong generic incendiary incendiary_strong inferno micro nuclear "
        "nuclear_cluster rain schrabidium shuttle soyuz_0 soyuz_1 soyuz_2 soyuz_lander stealth strong taint "
        "test volcano").split()]
)


class Atlas:
    """Une image RGBA a dessiner au pixel ; None est transparent."""

    def __init__(self, width, height):
        self.width = width
        self.height = height
        self.rows = [[None for _ in range(width)] for _ in range(height)]

    def put(self, x, y, color):
        if 0 <= x < self.width and 0 <= y < self.height:
            self.rows[y][x] = color

    def fill(self, x0, y0, x1, y1, color):
        """Remplit le rectangle [x0, x1[ x [y0, y1[."""
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.put(x, y, color)

    def grain(self, x0, y0, x1, y1, base, seed, depth=0.06):
        """Du bois ou de la tole : la couleur de base, a peine variee pixel par pixel."""
        for y in range(y0, y1):
            for x in range(x0, x1):
                noise = ((x * 73856093) ^ (y * 19349663) ^ (seed * 83492791)) & 0xFF
                self.put(x, y, shade(base, 1.0 + depth * ((noise / 255.0) * 2.0 - 1.0)))

    def frame(self, x0, y0, x1, y1, color):
        for x in range(x0, x1):
            self.put(x, y0, color)
            self.put(x, y1 - 1, color)
        for y in range(y0, y1):
            self.put(x0, y, color)
            self.put(x1 - 1, y, color)


def pallet_wood(base, seed):
    """Le pin d'une palette : des fibres en longues trainees le long de x, un noeud."""
    color = rgb(base)
    rows = [[color for _ in range(16)] for _ in range(16)]
    for y in range(16):
        streak = ((y * 2654435761 + seed * 97) >> 7) % 4 == 0
        for x in range(16):
            noise = ((x * 7919) ^ (y * 104729) ^ seed) % 97
            tone = 1.0 + (noise - 48) / 48.0 * 0.04
            if streak and (x + y * 3 + seed) % 11 < 8:
                tone *= 0.86                  # une fibre
            rows[y][x] = shade(color, tone)
    if seed % 2 == 0:                         # un noeud, cerne d'un anneau plus clair que lui
        for (x, y) in ((4, 11), (5, 11), (4, 12), (5, 12)):
            rows[y][x] = shade(color, 0.62)
        for (x, y) in ((3, 11), (6, 12), (4, 10), (5, 13), (3, 12), (6, 11)):
            rows[y][x] = shade(color, 0.8)
    return rows


def crate_atlas():
    """Les trois caisses, deux texels par pixel de modele (voir PaletteRenderer)."""
    a = Atlas(128, 64)

    # -- La caisse longue des obus : bois peint kaki --------------------------------
    olive, olive_dark, olive_light = rgb(0x5E683A), rgb(0x424A28), rgb(0x78834D)
    edge, yellow, tan = rgb(0x363C21), rgb(0xD6B446), rgb(0xC4BA8C)
    rope, rope_dark, steel, steel_dark = rgb(0x9A7A46), rgb(0x6E5532), rgb(0x8C8E87), rgb(0x5A5C58)
    # flanc (0,0)-(28,10)
    a.grain(0, 0, 28, 10, olive, 1)
    a.fill(1, 5, 27, 6, olive_dark)                       # le joint des deux planches
    for x0 in (1, 24):
        a.grain(x0, 1, x0 + 3, 9, olive_light, 2)          # les tasseaux des bouts
    for x in (4, 23):
        a.fill(x, 1, x + 1, 9, olive_dark)
    a.fill(9, 2, 19, 3, yellow)                           # la bande jaune des explosifs
    for i, x in enumerate(range(8, 20)):
        if i % 4 != 3:
            a.put(x, 7, tan)                              # le marquage
    a.frame(0, 0, 28, 10, edge)
    for (x, y) in ((1, 1), (26, 1), (1, 8), (26, 8)):
        a.put(x, y, steel)
    # dessus (0,10)-(28,23)
    a.grain(0, 10, 28, 23, olive, 3)
    for y in (14, 18):
        a.fill(1, y, 27, y + 1, olive_dark)
    for x0 in (1, 24):
        a.grain(x0, 11, x0 + 3, 22, olive_light, 4)
    for x0 in (6, 20):                                    # les fermoirs
        a.fill(x0, 15, x0 + 2, 18, steel)
        a.fill(x0, 17, x0 + 2, 18, steel_dark)
    for x in range(11, 17):
        a.put(x, 12, tan)
        a.put(x, 20, tan)
    a.fill(13, 16, 15, 17, yellow)
    a.frame(0, 10, 28, 23, edge)
    # bout (28,0)-(41,10) : la poignee de corde
    a.grain(28, 0, 41, 10, olive, 5)
    a.fill(29, 5, 40, 6, olive_dark)
    a.fill(32, 3, 37, 4, rope)
    a.fill(32, 4, 33, 6, rope)
    a.fill(36, 4, 37, 6, rope)
    a.fill(33, 4, 36, 5, rope_dark)
    a.frame(28, 0, 41, 10, edge)
    for (x, y) in ((29, 1), (39, 1), (29, 8), (39, 8)):
        a.put(x, y, steel)

    # -- La boite metallique des munitions : tole olive ----------------------------------
    tin, tin_dark, tin_light = rgb(0x55602F), rgb(0x3A4220), rgb(0x707C42)
    stencil = rgb(0xE2C450)
    # flanc (0,24)-(13,33)
    a.grain(0, 24, 13, 33, tin, 6, 0.04)
    a.fill(1, 25, 12, 26, tin_light)                      # le bord du couvercle
    a.fill(1, 26, 12, 27, tin_dark)                       # la jointure
    a.frame(2, 28, 11, 32, tin_light)                     # le panneau embouti
    for x in range(3, 10):
        if x != 6:
            a.put(x, 29, stencil)
    a.put(4, 30, stencil)
    a.put(5, 30, stencil)
    a.frame(0, 24, 13, 33, tin_dark)
    # dessus (13,24)-(26,32) : la poignee
    a.grain(13, 24, 26, 32, tin, 7, 0.04)
    a.frame(13, 24, 26, 32, tin_light)
    a.fill(16, 27, 23, 29, steel_dark)
    a.fill(16, 27, 23, 28, steel)
    a.put(15, 28, tin_dark)
    a.put(23, 28, tin_dark)
    # bout (26,24)-(34,33) : le levier
    a.grain(26, 24, 34, 33, tin, 8, 0.04)
    a.fill(27, 26, 33, 27, tin_dark)
    a.fill(28, 27, 32, 29, steel)
    a.fill(28, 28, 32, 29, steel_dark)
    a.frame(26, 24, 34, 33, tin_dark)

    # -- La caisse geante des missiles : bois sable cercle de fer -------------------------
    sand, sand_dark, sand_light = rgb(0x9C8C5C), rgb(0x766842), rgb(0xB6A674)
    band, rivet, red, white, ink = rgb(0x343638), rgb(0x585A5E), rgb(0xB22E26), rgb(0xDEDACD), rgb(0x282622)

    def side(x0, marked, seed):
        a.grain(x0, 34, x0 + 32, 48, sand, seed)
        for y in (38, 43):
            a.fill(x0, y, x0 + 32, y + 1, sand_dark)
        a.fill(x0, 34, x0 + 32, 35, sand_dark)
        a.fill(x0, 47, x0 + 32, 48, sand_dark)
        for bx in (x0, x0 + 30):                          # les cercles de fer
            a.fill(bx, 34, bx + 2, 48, band)
            for y in (36, 41, 46):
                a.put(bx + (0 if bx == x0 else 1), y, rivet)
        if marked:                                        # la plaque de danger
            a.fill(x0 + 9, 37, x0 + 23, 45, white)
            a.frame(x0 + 9, 37, x0 + 23, 45, ink)
            for y in range(38, 44):
                for x in range(x0 + 10, x0 + 22):
                    if (x + y) % 4 < 2:
                        a.put(x, y, red)
            for x in range(x0 + 10, x0 + 22, 2):
                a.put(x, 46, ink)

    def top(x0, marked, seed):
        a.grain(x0, 0, x0 + 32, 28, sand, seed)
        for y in (4, 9, 14, 19, 24):
            a.fill(x0, y, x0 + 32, y + 1, sand_dark)
        a.frame(x0, 0, x0 + 32, 28, sand_dark)
        for bx in (x0, x0 + 30):
            a.fill(bx, 0, bx + 2, 28, band)
            for y in (2, 13, 25):
                a.put(bx + (0 if bx == x0 else 1), y, rivet)
        if marked:                                        # une fleche au pochoir, et le carre rouge
            a.fill(x0 + 10, 13, x0 + 21, 15, ink)
            for i in range(4):
                a.fill(x0 + 21 + i, 10 + i, x0 + 22 + i, 18 - i, ink)
            a.fill(x0 + 5, 12, x0 + 8, 16, red)

    side(0, False, 9)
    side(32, True, 10)
    top(64, False, 11)
    top(96, True, 12)
    # bout (64,34)-(92,48) : planches, une diagonale, des coins de fer
    a.grain(64, 34, 92, 48, sand, 13)
    for y in (38, 43):
        a.fill(64, y, 92, y + 1, sand_dark)
    for i in range(24):
        x = 66 + i
        y = 46 - (i * 11) // 23
        a.put(x, y, sand_light)
        a.put(x, y - 1, sand_light)
    a.frame(64, 34, 92, 48, sand_dark)
    for (x, y) in ((64, 34), (89, 34), (64, 45), (89, 45)):
        a.fill(x, y, x + 3, y + 3, band)
    return a.rows


def palettes():
    write_png("assets/%s/textures/block/palette.png" % NS, pallet_wood(0xCDAA70, 2))
    write_png("assets/%s/textures/block/palette_bloc.png" % NS, pallet_wood(0xA9824D, 5))
    write_png("assets/%s/textures/entity/palette/caisses.png" % NS, crate_atlas())

    def box(start, end, texture):
        return {"from": start, "to": end,
                "faces": {face: {"texture": texture}
                          for face in ("north", "south", "east", "west", "up", "down")}}

    elements = []
    for z in (0, 6.5, 13):                                # les trois semelles, le long de x
        elements.append(box([0, 0, z], [16, 1, z + 3], "#bloc"))
    for x in (0, 6.5, 13):                                # les neuf des
        for z in (0, 6.5, 13):
            elements.append(box([x, 1, z], [x + 3, 2, z + 3], "#bloc"))
    for z0 in (0, 3.375, 6.75, 10.125, 13.5):             # les cinq planches du dessus
        elements.append(box([0, 2, z0], [16, 3, z0 + 2.5], "#wood"))
    wood = "%s:block/palette" % NS
    write("assets/%s/models/block/palette.json" % NS, {
        "parent": "minecraft:block/block",
        "textures": {"particle": wood, "wood": wood, "bloc": "%s:block/palette_bloc" % NS},
        "elements": elements,
    })
    variants = {}
    for facing, angle in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        variant = {"model": "%s:block/palette" % NS}
        if angle:
            variant["y"] = angle
        variants["facing=%s" % facing] = variant
    write("assets/%s/blockstates/palette.json" % NS, {"variants": variants})
    write("assets/%s/items/palette.json" % NS, {
        "model": {"type": "minecraft:model", "model": "%s:block/palette" % NS},
    })
    block_drops_itself("palette")
    # Trois dalles et deux planches : deux palettes.
    write("data/%s/recipe/palette.json" % NS, {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "pattern": ["SSS", "P P"],
        "key": {"S": "#minecraft:wooden_slabs", "P": "#minecraft:planks"},
        "result": {"id": "%s:palette" % NS, "count": 2},
    })

    def family(name, ids, vanilla):
        write("data/%s/tags/item/palette/%s.json" % (NS, name), {
            "replace": False,
            "values": vanilla + [{"id": "hbm:%s" % item, "required": False} for item in ids],
        })

    family("obus", PALETTE_OBUS, ["minecraft:firework_rocket"])
    family("munitions", PALETTE_MUNITIONS, ["#minecraft:arrows"])
    family("missiles", PALETTE_MISSILES, [])
    # Create embarque les palettes chargees sur ses machines mobiles, contenu compris.
    write("data/create/tags/block/simple_mounted_storage.json", {
        "replace": False,
        "values": ["%s:palette" % NS],
    })

def main():
    trading_server()
    agriculture()
    farming()
    spawn()
    mine()
    palettes()
    lang()
    print("Ressources dohy ecrites.")


if __name__ == "__main__":
    main()
