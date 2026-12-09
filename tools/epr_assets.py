#!/usr/bin/env python3
"""Le reacteur EPR : un multibloc de 5 x 5 x 15 dans l'esprit des grosses machines de NTM.

    python3 -I tools/epr_assets.py                  ecrit les assets et le code genere
    python3 -I tools/epr_assets.py --check          verifie qu'ils sont a jour (CI)
    python3 -I tools/epr_assets.py --preview DOSSIER
                                                    ecrit aussi des apercus (textures, reacteur)

L'EPR (Framatome, EDF, Siemens) est un reacteur a eau sous pression de troisieme generation :
4590 MW thermiques, quatre boucles, 155 bar. DoHy le dessine en ecorche, comme une maquette de
salle des machines : on voit tout le circuit primaire.

  - le radier de beton (deux blocs) : le recuperateur de corium derriere ses hublots (ils
    luisent quand le corium y est), la porte du sas (le bloc de commande), les piquages d'eau
    alimentaire sur les flancs ;
  - le puits de cuve, et la cuve qui en sort : ceinture des tubulures, bride et goujons,
    couvercle, la foret des mecanismes de grappes, la dalle anti-missile et le palonnier ;
  - quatre generateurs de vapeur aux coins, en ailes de moulin avec leurs quatre pompes
    primaires : branche chaude (rouge, en diagonale), branche en U, branche froide (bleue) ;
  - le pressuriseur, a l'arriere ;
  - les lignes de vapeur principales, qui descendent aux quatre coins vers leurs vannes
    d'isolement (les piquages de vapeur) ;
  - quatre poteaux, quatre passerelles et, au sommet, le pont polaire jaune.

Tout est decrit ici en boites (pixels, 16 par bloc), dans le repere de la machine : x vers la
droite vue de face, y vers le haut, z vers l'arriere ; la face avant regarde le nord. Le script
en tire un modele de bloc par case (5 x 15 x 5), les etats des blocs (commande et parties,
tournes selon facing), le modele d'objet (la machine en miniature) et les boites de collision
(EprShapes.java). Les textures sont dessinees ici, pixel par pixel, dans l'esprit de NTM NEXT,
de NTM: Cursed et de NTM: Space (acier rivete, bandes orange, rayures jaune et noir) : rien
n'est copie de ces mods.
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
except ImportError:  # la CI n'a pas Pillow : --check verifie alors le JSON et le Java, pas les images
    Image = None

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
RES = os.path.join(ROOT, "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "dohy")
JAVA = os.path.join(ROOT, "src", "main", "java", "fr", "atraxterra", "dohy", "nuclear", "epr")

DIR = "block/epr"  # sous textures/ et models/
SIZE = (5, 15, 5)  # cases : largeur, hauteur, profondeur
CONTROLLER = (2, 0, 0)  # la porte du sas, au pied de la face avant
W, H, D = (s * 16 for s in SIZE)
CX, CZ = 40, 40  # l'axe de la cuve

# --------------------------------------------------------------------------------------------
# Les textures : 16 x 16, dessinees ici
# --------------------------------------------------------------------------------------------


def rgb(hex_color):
    hex_color = hex_color.lstrip("#")
    return tuple(int(hex_color[i:i + 2], 16) for i in (0, 2, 4))


def shade(color, f):
    return tuple(max(0, min(255, int(round(c * f)))) for c in color[:3])


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


# La palette : des gris d'acier un peu bleutes, le beton clair, l'orange et le jaune de NTM.
CONCRETE = [rgb("a9a9a3"), rgb("b2b2ac"), rgb("a0a09a"), rgb("bbbbb5"), rgb("979791")]
STEEL_HI = rgb("c9ced4")
STEEL_LT = rgb("a7adb5")
STEEL = rgb("8e949c")
STEEL_MD = rgb("757b83")
STEEL_DK = rgb("5d6269")
DARK_HI = rgb("727880")
DARK = rgb("50555c")
DARK_MD = rgb("43474d")
DARK_DK = rgb("33363b")
SILVER_HI = rgb("eef0f2")
SILVER = rgb("d3d7db")
SILVER_MD = rgb("b9bec4")
SILVER_DK = rgb("8f959c")
ORANGE_HI = rgb("f29a3e")
ORANGE = rgb("d8731f")
ORANGE_DK = rgb("a65412")
YELLOW_HI = rgb("f6d655")
YELLOW = rgb("e2b624")
YELLOW_DK = rgb("a98416")
BLACK = rgb("1f2023")
INK = rgb("17181a")


class Tex:
    def __init__(self, name):
        self.img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.rng = random.Random(int(hashlib.md5(name.encode()).hexdigest()[:8], 16))

    def px(self, x, y, color, jitter=0, alpha=255):
        if not (0 <= x < 16 and 0 <= y < 16):
            return
        j = self.rng.randint(-jitter, jitter) if jitter else 0
        self.img.putpixel((x, y), tuple(max(0, min(255, c + j)) for c in color[:3]) + (alpha,))

    def get(self, x, y):
        return self.img.getpixel((x % 16, y % 16))[:3]

    def rect(self, x0, y0, x1, y1, color, jitter=0):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.px(x, y, color, jitter)

    def noise(self, palette, weights=None, jitter=0, region=(0, 0, 16, 16)):
        x0, y0, x1, y1 = region
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.px(x, y, self.rng.choices(palette, weights=weights)[0], jitter)

    def bevel(self, x0, y0, x1, y1, light, dark):
        """Un cadre en relief : clair en haut et a gauche, sombre en bas et a droite."""
        for x in range(x0, x1):
            self.px(x, y0, light)
            self.px(x, y1 - 1, dark)
        for y in range(y0, y1):
            self.px(x0, y, light)
            self.px(x1 - 1, y, dark)

    def rivet(self, x, y, light=STEEL_HI, dark=STEEL_DK):
        self.px(x, y, light)
        self.px(x + 1, y + 1, dark)
        self.px(x + 1, y, mix(light, dark, 0.5))
        self.px(x, y + 1, mix(light, dark, 0.5))

    def glyph(self, x, y, rows, color):
        for dy, row in enumerate(rows):
            for dx, c in enumerate(row):
                if c == "#":
                    self.px(x + dx, y + dy, color)

    def shade_region(self, region, f):
        x0, y0, x1, y1 = region
        for y in range(y0, y1):
            for x in range(x0, x1):
                r, g, b, a = self.img.getpixel((x, y))
                self.img.putpixel((x, y), shade((r, g, b), f) + (a,))


GLYPHS = {
    "E": ["####", "#...", "###.", "#...", "#...", "####"],
    "P": ["###.", "#..#", "###.", "#...", "#...", "#..."],
    "R": ["###.", "#..#", "###.", "#.#.", "#..#", "#..#"],
    "1": [".#.", "##.", ".#.", ".#.", ".#.", "###"],
    "2": ["###", "..#", "###", "#..", "#..", "###"],
    "3": ["###", "..#", "###", "..#", "..#", "###"],
    "4": ["#.#", "#.#", "###", "..#", "..#", "..#"],
}


def concrete(t, holes=True):
    """Le beton : un gris clair mouchete, deux trous de banche par dalle."""
    t.noise(CONCRETE, [5, 3, 3, 1, 1], 2)
    for _ in range(4):
        x, y = t.rng.randrange(16), t.rng.randrange(16)
        t.px(x, y, rgb("8c8c86"))
    if holes:
        for x, y in ((3, 4), (11, 12)):
            t.px(x, y, rgb("6a6a65"))
            t.px(x + 1, y, rgb("777772"))
            t.px(x, y + 1, rgb("7d7d78"))
            t.px(x + 1, y + 1, rgb("c4c4be"))


def tex_beton(t):
    concrete(t)


def tex_dalle(t):
    """Le dessus du radier : des dalles, joints sombres, une ligne de securite jaune."""
    concrete(t, holes=False)
    for i in range(16):
        t.px(i, 15, rgb("8a8a84"), 3)
        t.px(15, i, rgb("8a8a84"), 3)
        t.px(i, 0, rgb("c0c0ba"), 2)
        t.px(0, i, rgb("c0c0ba"), 2)


def tex_rayures(t):
    """Les rayures de danger, jaune et noir, en diagonale (periode 8)."""
    for y in range(16):
        for x in range(16):
            on = ((x + y) // 4) % 2 == 0
            t.px(x, y, YELLOW if on else BLACK, 6 if on else 3)
    for x in range(16):
        for y in range(16):
            if ((x + y) % 4) == 0 and ((x + y) // 4) % 2 == 0:
                t.px(x, y, YELLOW_HI, 4)


def tex_isolant(t):
    """Le calorifuge metallique de la cuve : des tolles d'inox, joints et rivets."""
    t.noise([SILVER, SILVER, SILVER_MD, rgb("dde1e4")], None, 3)
    for x in range(16):
        t.px(x, 7, SILVER_DK, 3)
        t.px(x, 8, SILVER_HI, 2)
        t.px(x, 15, SILVER_DK, 3)
        t.px(x, 0, SILVER_HI, 2)
    for y in range(1, 7):
        t.px(0, y, SILVER_HI, 2)
        t.px(15, y, SILVER_DK, 3)
    for y in range(9, 15):
        t.px(7, y, SILVER_DK, 3)
        t.px(8, y, SILVER_HI, 2)
    for x, y in ((3, 2), (11, 2), (3, 12), (12, 12)):
        t.rivet(x, y, SILVER_HI, SILVER_DK)


def tex_acier(t):
    """Une tole d'acier sombre : bord en relief, quatre rivets."""
    t.noise([DARK, DARK, DARK_MD, rgb("565b62")], None, 3)
    t.bevel(0, 0, 16, 16, DARK_HI, DARK_DK)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        t.rivet(x, y, DARK_HI, DARK_DK)


def tex_acier_clair(t):
    """L'acier clair des enveloppes : viroles soudees, une ligne de rivets."""
    t.noise([STEEL, STEEL, STEEL_LT, rgb("989ea6")], None, 3)
    for x in range(16):
        t.px(x, 0, STEEL_HI, 2)
        t.px(x, 15, STEEL_DK, 3)
        t.px(x, 14, STEEL_MD, 3)
    for x in range(1, 16, 4):
        t.rivet(x, 2, STEEL_HI, STEEL_DK)
        t.rivet(x + 2, 11, STEEL_HI, STEEL_DK)
    for y in range(4, 10):
        t.px(9, y, STEEL_MD, 2)
        t.px(10, y, STEEL_LT, 2)


def tex_fonte(t):
    """La volute des pompes : de la fonte sombre, granuleuse, une nervure."""
    t.noise([DARK_MD, DARK, DARK_DK, rgb("4a4e54")], [3, 3, 1, 2], 4)
    for x in range(16):
        t.px(x, 4, DARK_HI, 3)
        t.px(x, 5, DARK_DK, 2)
        t.px(x, 11, DARK_HI, 3)
        t.px(x, 12, DARK_DK, 2)
    for x in (3, 11):
        t.rivet(x, 7, DARK_HI, DARK_DK)


def tex_goujons(t):
    """La bride de cuve : des goujons et leurs ecrous, serres tout autour."""
    t.noise([DARK_MD, DARK, DARK_DK], [3, 2, 1], 3)
    for x0 in range(0, 16, 4):
        for y in range(16):
            t.px(x0 + 1, y, STEEL_LT, 3)
            t.px(x0 + 2, y, STEEL_MD, 3)
        for y0 in (3, 11):
            t.rect(x0, y0, x0 + 4, y0 + 3, STEEL)
            for x in range(x0, x0 + 4):
                t.px(x, y0, STEEL_HI)
                t.px(x, y0 + 2, STEEL_DK)
            t.px(x0 + 3, y0 + 1, STEEL_MD)


def tex_bande(t):
    """La bande orange de NTM."""
    t.noise([ORANGE, ORANGE, rgb("dd7b27"), rgb("cf6c1b")], None, 3)
    for _ in range(3):
        x, y = t.rng.randrange(16), t.rng.randrange(16)
        t.px(x, y, ORANGE_DK)


def tex_bande_n(n):
    def draw(t):
        tex_bande(t)
        t.glyph(7 - (1 if n != "1" else 1), 1, GLYPHS[n], INK)
        for y in range(16):
            t.px(0, y, ORANGE_HI, 2)
            t.px(15, y, ORANGE_DK, 2)
    return draw


def pipe(t, base, hi, dk, ring, horizontal):
    """Un tuyau : la peinture et une bride tous les seize pixels, dans le sens du tuyau."""
    t.noise([base, base, shade(base, 1.06), shade(base, 0.94)], None, 2)
    for i in range(16):
        if horizontal:  # le tuyau court selon u : la bride est une colonne
            t.px(0, i, ring[0], 2)
            t.px(1, i, ring[1], 2)
            t.px(2, i, ring[2], 2)
        else:  # le tuyau court selon v : la bride est une ligne
            t.px(i, 0, ring[0], 2)
            t.px(i, 1, ring[1], 2)
            t.px(i, 2, ring[2], 2)
    for k in range(5, 16, 5):
        if horizontal:
            t.px(k, 4, hi)
            t.px(k + 1, 11, dk)
        else:
            t.px(4, k, hi)
            t.px(11, k + 1, dk)


RING = (STEEL_HI, STEEL, STEEL_DK)


def tex_chaud(horizontal):
    def draw(t):
        pipe(t, rgb("a33b2e"), rgb("c95a49"), rgb("6f2219"), RING, horizontal)
    return draw


def tex_froid(horizontal):
    def draw(t):
        pipe(t, rgb("3b5f8c"), rgb("5c84b3"), rgb("26405f"), RING, horizontal)
    return draw


def tex_vapeur(horizontal):
    """Les lignes de vapeur : le calorifuge d'aluminium, ses joints, un liseré rouge fin."""
    def draw(t):
        pipe(t, rgb("d3d6d3"), SILVER_HI, SILVER_DK, (SILVER_MD, SILVER_DK, SILVER_HI), horizontal)
        for i in range(16):
            for k, c in ((8, SILVER_DK), (11, rgb("b5372a")), (12, rgb("8a2a20"))):
                if horizontal:
                    t.px(k, i, c, 2)
                else:
                    t.px(i, k, c, 2)
    return draw


def tex_moteur(t):
    """Le moteur des pompes primaires : vert de gris, ailettes de refroidissement."""
    base, hi, dk = rgb("5e6b5f"), rgb("7b8a78"), rgb("414b43")
    for y in range(16):
        for x in range(16):
            k = x % 4
            c = hi if k == 0 else dk if k == 3 else base
            t.px(x, y, c, 3)
    for x in range(16):
        t.px(x, 5, dk, 2)
        t.px(x, 6, hi, 2)


def tex_mecanisme(t):
    """Un mecanisme de grappe : le tube d'acier et les bobines empilees."""
    for y in range(16):
        c = STEEL_LT
        if y % 4 == 0:
            c = STEEL_DK
        elif y % 4 == 1:
            c = STEEL_HI
        elif y % 4 == 3:
            c = STEEL_MD
        for x in range(16):
            t.px(x, y, c, 2)


def tex_grille(t):
    """Le caillebotis des passerelles : des barreaux, des trous."""
    for y in range(16):
        for x in range(16):
            bar_x = x % 4 == 0
            bar_y = y % 4 == 0
            if bar_x or bar_y:
                c = DARK_HI if bar_y and not bar_x else DARK if bar_x and not bar_y else DARK_MD
                t.px(x, y, c, 3)
            elif x % 4 == 1 and y % 4 == 1:
                t.px(x, y, DARK_DK, 0, 255)


def tex_jaune(t):
    """La peinture jaune du pont : boulons, une coulure, un peu d'usure."""
    t.noise([YELLOW, YELLOW, rgb("dcae1f"), rgb("e6bd30")], None, 3)
    for x in range(16):
        t.px(x, 0, YELLOW_HI, 2)
        t.px(x, 15, YELLOW_DK, 2)
    for x in range(2, 16, 4):
        t.px(x, 2, YELLOW_DK)
        t.px(x, 13, YELLOW_DK)
    for _ in range(3):
        x, y = t.rng.randrange(1, 15), t.rng.randrange(3, 12)
        t.px(x, y, rgb("9d9d8a"))


def tex_poutre(t):
    """Les poteaux : acier gris, rivets en colonne, joint tous les huit pixels."""
    t.noise([STEEL_MD, STEEL_MD, STEEL, rgb("6e747c")], None, 3)
    for x in range(16):
        t.px(x, 7, STEEL_DK, 2)
        t.px(x, 8, STEEL_LT, 2)
    for y in (2, 12):
        for x in range(0, 16, 2):
            t.px(x, y, STEEL_HI)
            t.px(x, y + 1, STEEL_DK)


def tex_porte(t):
    """La porte du sas : cadre a rayures, porte blindee, ecran, voyants, poignee."""
    tex_rayures(t)
    t.rect(2, 2, 14, 16, STEEL_MD, 3)
    t.noise([STEEL_MD, STEEL, rgb("7c828a")], None, 3, (3, 3, 13, 16))
    t.bevel(2, 2, 14, 16, STEEL_LT, STEEL_DK)
    for y in range(3, 16):
        t.px(7, y, STEEL_DK, 2)
        t.px(8, y, STEEL_LT, 2)
    # l'ecran et les voyants
    t.rect(9, 4, 13, 7, rgb("0c1410"))
    for x, y in ((9, 5), (10, 5), (11, 4), (12, 6)):
        t.px(x, y, rgb("2fd25a"))
    t.px(10, 8, rgb("33e05e"))
    t.px(12, 8, rgb("e23a2a"))
    # la poignee
    t.rect(4, 9, 6, 13, YELLOW)
    t.px(4, 9, YELLOW_HI)
    t.px(5, 12, YELLOW_DK)
    for x, y in ((3, 3), (11, 14), (3, 14)):
        t.px(x, y, STEEL_HI)


def tex_hublot(t):
    """Un hublot sur le recuperateur de corium : cadre boulonne, verre epais, la chambre
    d'etalement derriere (briques de zircone, beton sacrificiel)."""
    t.rect(0, 0, 16, 16, DARK)
    t.bevel(0, 0, 16, 16, DARK_HI, DARK_DK)
    t.bevel(1, 1, 15, 15, DARK_DK, DARK_HI)
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13), (7, 1), (7, 13)):
        t.rivet(x, y, STEEL_LT, DARK_DK)
    for y in range(3, 13):
        for x in range(3, 13):
            g = (y - 3) / 9.0
            c = mix(rgb("1c3138"), rgb("0e1a1e"), g)
            if y >= 9:
                brick = ((x + (2 if (y // 2) % 2 else 0)) % 4 == 0) or y % 2 == 1
                c = mix(rgb("6b5a4e"), rgb("3d332c"), 0.4 if brick else 0.0)
                c = mix(c, rgb("10191c"), 0.45)
            t.px(x, y, c, 2)
    for k in range(4):
        t.px(4 + k, 7 - k, rgb("6f9aa4"))
    t.px(9, 5, rgb("4f7781"))
    t.px(10, 4, rgb("4f7781"))


def tex_hublot_corium(t):
    """Le meme hublot, le corium dans le recuperateur : un bain d'oxydes fondus qui luit, croute de
    noir par endroits, et la chambre au-dessus qui rougeoie (decor lumineux, devant le hublot)."""
    t.rect(0, 0, 16, 16, DARK)
    t.bevel(0, 0, 16, 16, DARK_HI, DARK_DK)
    t.bevel(1, 1, 15, 15, DARK_DK, DARK_HI)
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13), (7, 1), (7, 13)):
        t.rivet(x, y, STEEL_LT, DARK_DK)
    for y in range(3, 13):
        for x in range(3, 13):
            if y == 8:
                c = rgb("ffe08a")
            elif y > 8:
                c = mix(rgb("ffb347"), rgb("d8461a"), (y - 9) / 3.0)
                if (x * 7 + y * 3) % 11 == 0 or (x + 2 * y) % 13 == 0:
                    c = mix(c, rgb("4a160b"), 0.75)
            else:
                c = mix(rgb("ff8a2a"), rgb("6e2410"), (7 - y) / 4.0)
            t.px(x, y, c, 6)
    for k in range(4):
        t.px(4 + k, 7 - k, rgb("ffc58a"))
    t.px(9, 5, rgb("ffa860"))
    t.px(10, 4, rgb("ffa860"))


def tex_logo(t):
    """La plaque EPR : lettres jaunes sur tole sombre."""
    t.rect(0, 3, 16, 13, DARK_MD)
    t.bevel(0, 3, 16, 13, DARK_HI, DARK_DK)
    x = 1
    for ch in "EPR":
        t.glyph(x, 5, GLYPHS[ch], YELLOW)
        x += 5
    for x0, y0 in ((1, 4), (14, 4), (1, 11), (14, 11)):
        t.px(x0, y0, STEEL_LT)


def tex_trefle(t):
    """Le panneau de danger : trefle noir sur fond jaune, cadre noir."""
    t.rect(2, 2, 14, 14, YELLOW)
    t.bevel(2, 2, 14, 14, BLACK, BLACK)
    t.bevel(3, 3, 13, 13, YELLOW_HI, YELLOW_DK)
    cx, cy = 7.5, 7.5
    for y in range(4, 12):
        for x in range(4, 12):
            dx, dy = x + 0.5 - (cx + 0.5), (cy + 0.5) - (y + 0.5)
            r = math.hypot(dx, dy)
            a = math.degrees(math.atan2(dy, dx)) % 360
            blade = any(abs(((a - c + 180) % 360) - 180) <= 30 for c in (30, 150, 270))
            if r <= 1.0 or (1.9 <= r <= 3.9 and blade):
                t.px(x, y, BLACK)


def tex_voyants(t):
    """Le tableau des voyants au-dessus du sas : vert, jaune, rouge."""
    t.rect(1, 4, 15, 12, DARK_MD)
    t.bevel(1, 4, 15, 12, DARK_HI, DARK_DK)
    for x, col in ((3, rgb("35d35f")), (7, rgb("f0c22c")), (11, rgb("e23b2b"))):
        t.rect(x, 6, x + 2, 8, col)
        t.px(x, 6, mix(col, (255, 255, 255), 0.5))
        for k in range(2):
            t.px(x + k, 10, STEEL_LT)


def tex_vanne(t):
    """Le corps des vannes d'isolement vapeur : fonte grise, boulons de couvercle."""
    t.noise([STEEL_MD, STEEL_DK, rgb("686e76")], None, 4)
    t.bevel(0, 0, 16, 16, STEEL, DARK)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        t.rivet(x, y, STEEL_HI, DARK_DK)


def port(t, ring_hi, ring, ring_dk):
    """Un piquage : bride boulonnee, couronne de couleur, la bouche au centre (8 x 8 au centre)."""
    tex_vanne(t)
    t.rect(4, 4, 12, 12, STEEL)
    t.bevel(4, 4, 12, 12, STEEL_HI, STEEL_DK)
    for x, y in ((4, 4), (11, 4), (4, 11), (11, 11)):
        t.px(x, y, DARK_DK)
    t.rect(5, 5, 11, 11, ring)
    t.bevel(5, 5, 11, 11, ring_hi, ring_dk)
    t.rect(6, 6, 10, 10, DARK_DK)
    t.px(6, 6, BLACK)
    t.px(9, 9, DARK)


def tex_port_eau(t):
    port(t, rgb("74a6e0"), rgb("3d71b3"), rgb("244a7c"))


def tex_port_vapeur(t):
    port(t, rgb("e47a6a"), rgb("b8392b"), rgb("7d2219"))


def tex_feu(t):
    """Un feu d'obstacle : un verre rouge vif, plus clair au centre."""
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) / 10.6
            t.px(x, y, mix(rgb("ff6a50"), rgb("b3160c"), min(1.0, d)), 4)


def tex_ecran(etat):
    """L'ecran et les deux voyants de la porte, selon l'etat (en u 9 a 13, v 4 a 9)."""
    def draw(t):
        if etat == "marche":
            t.rect(9, 4, 13, 7, rgb("0b1a10"))
            for x, y in ((9, 5), (10, 5), (11, 4), (12, 6), (10, 6)):
                t.px(x, y, rgb("3cf06a"))
            t.px(10, 8, rgb("4dff78"))
            t.px(12, 8, rgb("3a1512"))
        elif etat == "alarme":
            t.rect(9, 4, 13, 7, rgb("7a0f0b"))
            t.px(10, 4, rgb("ffd7d0"))
            t.px(10, 5, rgb("ffd7d0"))
            t.px(10, 6, rgb("ff5a48"))
            t.px(12, 5, rgb("ff8a7a"))
            t.px(10, 8, rgb("123018"))
            t.px(12, 8, rgb("ff3b2b"))
        else:
            t.rect(9, 4, 13, 7, rgb("14181c"))
            t.px(10, 5, rgb("c98a2b"))
            t.px(11, 5, rgb("c98a2b"))
            t.px(10, 8, rgb("123018"))
            t.px(12, 8, rgb("3a1512"))
        for x in range(9, 13):
            t.px(x, 7, rgb("5a5f66"))
        t.px(9, 8, rgb("5a5f66"))
        t.px(11, 8, rgb("5a5f66"))
    return draw


def tex_chauffage(t):
    """Le fond du pressuriseur : les cannes chauffantes, cuivre sur acier sombre."""
    t.noise([DARK, DARK_MD], None, 3)
    for y in range(1, 16, 3):
        for x in range(1, 16, 3):
            t.px(x, y, rgb("c9773d"))
            t.px(x + 1, y + 1, rgb("7c4320"))


TEXTURES = {
    "beton": tex_beton,
    "dalle": tex_dalle,
    "rayures": tex_rayures,
    "isolant": tex_isolant,
    "acier": tex_acier,
    "acier_clair": tex_acier_clair,
    "fonte": tex_fonte,
    "goujons": tex_goujons,
    "bande": tex_bande,
    "bande_1": tex_bande_n("1"),
    "bande_2": tex_bande_n("2"),
    "bande_3": tex_bande_n("3"),
    "bande_4": tex_bande_n("4"),
    "chaud": tex_chaud(True),
    "chaud_z": tex_chaud(False),
    "froid": tex_froid(True),
    "froid_z": tex_froid(False),
    "vapeur": tex_vapeur(False),
    "vapeur_x": tex_vapeur(True),
    "moteur": tex_moteur,
    "mecanisme": tex_mecanisme,
    "grille": tex_grille,
    "jaune": tex_jaune,
    "poutre": tex_poutre,
    "porte": tex_porte,
    "hublot": tex_hublot,
    "hublot_corium": tex_hublot_corium,
    "logo": tex_logo,
    "trefle": tex_trefle,
    "voyants": tex_voyants,
    "vanne": tex_vanne,
    "port_eau": tex_port_eau,
    "port_vapeur": tex_port_vapeur,
    "chauffage": tex_chauffage,
    "feu": tex_feu,
    "ecran_arret": tex_ecran("arret"),
    "ecran_marche": tex_ecran("marche"),
    "ecran_alarme": tex_ecran("alarme"),
}

CUTOUT = {"grille", "logo", "trefle", "voyants"}


def texture_images():
    images = {}
    for name, draw in TEXTURES.items():
        t = Tex(name)
        draw(t)
        images[name] = t.img
    return images


# --------------------------------------------------------------------------------------------
# Les boites
# --------------------------------------------------------------------------------------------

FACES = ("north", "south", "west", "east", "up", "down")


class Box:
    """Une boite du modele, en pixels du repere de la machine.

    tex : la texture de toutes les faces ; faces : texture par face (None retire la face) ;
    rot : angle autour de y (-45 ou 45), autour du centre de la boite : une boite tournee
    n'est pas coupee, elle va entiere dans la case de son centre ; uv : uv explicites par face
    (un decor : il ne doit pas etre coupe) ; mini : False la retire de la miniature ;
    solid : False la retire des boites de collision (rambardes, cables) ; light : la lumiere propre
    de ses faces (0 a 15), rendues claires meme la nuit (voyants, feux d'obstacle).
    """

    def __init__(self, x0, y0, z0, x1, y1, z1, tex, faces=None, rot=None, uv=None, mini=True, solid=True,
                 light=0):
        self.a = (min(x0, x1), min(y0, y1), min(z0, z1))
        self.b = (max(x0, x1), max(y0, y1), max(z0, z1))
        self.tex = tex
        self.faces = faces or {}
        self.rot = rot
        self.uv = uv or {}
        self.mini = mini
        self.solid = solid
        self.light = light

    def face_tex(self, face):
        if face in self.faces:
            return self.faces[face]
        return self.tex

    def center(self):
        return tuple((self.a[i] + self.b[i]) / 2.0 for i in range(3))


def box(x0, y0, z0, x1, y1, z1, tex, **kw):
    return [Box(x0, y0, z0, x1, y1, z1, tex, **kw)]


def steps(r, n):
    """Les demi-largeurs d'un cercle en marches : n paires (a, b), a decroissant."""
    out = []
    for i in range(n):
        th = math.radians((i + 0.5) * 90.0 / n)
        a = max(1, int(round(r * math.cos(th))))
        b = max(1, int(round(r * math.sin(th))))
        if out and (a, b) == out[-1]:
            continue
        out.append((a, b))
    return out


def cyl(cx, cz, y0, y1, r, tex, n=None, faces=None, mini=True):
    """Un cylindre vertical en marches : des tranches disjointes, sans faces cachees en double."""
    if n is None:
        n = 2 if r <= 4 else 3 if r <= 8 else 4
    st = steps(r, n)
    boxes = []
    a_in, b_in = st[-1]
    boxes.append(Box(cx - a_in, y0, cz - b_in, cx + a_in, y1, cz + b_in, tex, faces=faces, mini=mini))
    for i in range(len(st) - 1):
        a, b = st[i]
        a_next = st[i + 1][0]
        for sgn in (-1, 1):
            xa, xb = (cx + a_next, cx + a) if sgn > 0 else (cx - a, cx - a_next)
            f = dict(faces or {})
            f["west" if sgn > 0 else "east"] = None  # contre la tranche interieure : cachee
            boxes.append(Box(xa, y0, cz - b, xb, y1, cz + b, tex, faces=f, mini=mini))
    return boxes


def pipe_x(x0, x1, cy, cz, r, tex, **kw):
    """Un tuyau le long de x, de section presque ronde (deux boites en croix)."""
    return [Box(x0, cy - r, cz - r + 1, x1, cy + r, cz + r - 1, tex, **kw),
            Box(x0, cy - r + 1, cz - r, x1, cy + r - 1, cz + r, tex, **kw)]


def pipe_z(z0, z1, cx, cy, r, tex, tex_top, **kw):
    faces = {"up": tex_top, "down": tex_top}
    return [Box(cx - r + 1, cy - r, z0, cx + r - 1, cy + r, z1, tex, faces=faces, **kw),
            Box(cx - r, cy - r + 1, z0, cx + r, cy + r - 1, z1, tex, faces=faces, **kw)]


def pipe_y(x0, z0, y0, y1, w, tex, **kw):
    """Un tuyau vertical de section w x w, coins abattus."""
    return [Box(x0, y0, z0 + 1, x0 + w, y1, z0 + w - 1, tex, **kw),
            Box(x0 + 1, y0, z0, x0 + w - 1, y1, z0 + w, tex, **kw)]


def pipe_diag(p0, p1, cy, r, tex, **kw):
    """Un tuyau en diagonale (45 degres autour de y) entre deux points du plan (x, z)."""
    (x0, z0), (x1, z1) = p0, p1
    mx, mz = (x0 + x1) / 2.0, (z0 + z1) / 2.0
    length = math.hypot(x1 - x0, z1 - z0)
    # +45 tourne l'axe x vers -z : la diagonale x = -z ; -45 la diagonale x = z
    angle = -45 if (x1 - x0) * (z1 - z0) > 0 else 45
    half = length / 2.0
    return [Box(mx - half, cy - r, mz - r + 1, mx + half, cy + r, mz + r - 1, tex, rot=angle, **kw),
            Box(mx - half, cy - r + 1, mz - r, mx + half, cy + r - 1, mz + r, tex, rot=angle, **kw)]


def decal(face, x0, y0, z0, x1, y1, z1, tex, uv=(0, 0, 16, 16), mini=False, light=0):
    """Un decor plaque sur une face : une boite fine, une seule face, uv explicites."""
    faces = {f: None for f in FACES}
    faces[face] = tex
    return [Box(x0, y0, z0, x1, y1, z1, tex, faces=faces, uv={face: list(uv)}, mini=mini, light=light)]


# --------------------------------------------------------------------------------------------
# Le reacteur
# --------------------------------------------------------------------------------------------

# Les generateurs de vapeur, numerotes vus de face : 1 a l'avant gauche, 2 a l'avant droit, 3 a
# l'arriere droit, 4 a l'arriere gauche (vu de face, la gauche est le cote des x hauts). Chacun a sa
# pompe au milieu du cote suivant, en ailes de moulin.
SG = [(65, 15), (15, 15), (15, 65), (65, 65)]
PUMPS = [(40, 15), (15, 40), (40, 65), (65, 40)]
LEG_Y = 93  # l'axe des branches du circuit primaire
LEG_R = 3
E = 0.15  # l'epaisseur d'un decor (assez pour ne pas scintiller)


def basemat():
    """Le radier : deux blocs de beton, la porte du sas, hublots, plaques, piquages d'eau."""
    out = []
    out += box(0, 0, 0, W, 32, D, "beton", faces={"up": "dalle"})
    # la bande de danger en haut du radier, sur les quatre flancs
    out += [Box(0, 28, -E, W, 32, 0, "rayures", faces={f: None for f in FACES if f != "north"}, mini=False),
            Box(0, 28, D, W, 32, D + E, "rayures", faces={f: None for f in FACES if f != "south"}, mini=False),
            Box(-E, 28, 0, 0, 32, D, "rayures", faces={f: None for f in FACES if f != "west"}, mini=False),
            Box(W, 28, 0, W + E, 32, D, "rayures", faces={f: None for f in FACES if f != "east"}, mini=False)]
    # la face avant : la porte du sas (la commande), le tableau, les hublots, la plaque, le trefle
    out += decal("north", 32, 0, -E, 48, 16, 0, "porte")
    out += decal("north", 34, 16, -E, 46, 26, 0, "voyants", uv=(2, 3, 14, 13), light=10)
    out += decal("north", 17, 16, -E, 31, 28, 0, "hublot", uv=(1, 2, 15, 14))
    out += decal("north", 49, 16, -E, 63, 28, 0, "hublot", uv=(1, 2, 15, 14))
    out += decal("north", 65, 17, -E, 79, 27, 0, "logo", uv=(1, 3, 15, 13))
    out += decal("north", 2, 16, -E, 14, 28, 0, "trefle", uv=(2, 2, 14, 14))
    # les piquages d'eau alimentaire : gauche, droite, arriere (au milieu du flanc)
    out += decal("west", -E, 18, 36, 0, 26, 44, "port_eau", uv=(4, 4, 12, 12))
    out += decal("east", W, 18, 36, W + E, 26, 44, "port_eau", uv=(4, 4, 12, 12))
    out += decal("south", 36, 18, D, 44, 26, D + E, "port_eau", uv=(4, 4, 12, 12))
    return out


def vessel():
    """Le puits de cuve, la cuve, son couvercle, les mecanismes de grappes et le palonnier."""
    out = []
    out += cyl(CX, CZ, 32, 84, 22, "beton", n=3, faces={"down": None})
    out += decal("north", 35, 64, CZ - 21 - E, 45, 74, CZ - 21, "trefle", uv=(2, 2, 14, 14))
    out += cyl(CX, CZ, 84, 136, 14, "isolant", faces={"down": None})
    out += cyl(CX, CZ, 88, 98, 15, "acier", faces={"down": None, "up": None})  # la ceinture des tubulures
    out += cyl(CX, CZ, 136, 144, 16, "goujons", faces={"up": "acier", "down": "acier"})
    out += cyl(CX, CZ, 144, 148, 14, "acier", faces={"down": None})
    out += cyl(CX, CZ, 148, 152, 12, "acier", faces={"down": None})
    out += cyl(CX, CZ, 152, 155, 9, "acier", faces={"down": None})
    # la foret des mecanismes de grappes
    for dx in (-8, -4, 0, 4, 8):
        for dz in (-8, -4, 0, 4, 8):
            if dx * dx + dz * dz > 100:
                continue
            x, z = CX + dx, CZ + dz
            out += box(x - 1, 152, z - 1, x + 1, 186, z + 1, "mecanisme", faces={"down": None}, mini=False)
            out += box(x - 1, 186, z - 1, x + 1, 188, z + 1, "acier", faces={"down": None}, mini=False)
    # le cadre de maintien des mecanismes
    out += box(27, 170, 27, 53, 172, 29, "jaune", mini=False)
    out += box(27, 170, 51, 53, 172, 53, "jaune", mini=False)
    out += box(27, 170, 29, 29, 172, 51, "jaune", mini=False)
    out += box(51, 170, 29, 53, 172, 51, "jaune", mini=False)
    # la dalle anti-missile et le palonnier
    out += box(28, 188, 28, 52, 192, 52, "acier", faces={"north": "rayures", "south": "rayures",
                                                         "east": "rayures", "west": "rayures"})
    for x, z in ((29, 29), (49, 29), (29, 49), (49, 49)):
        out += box(x, 192, z, x + 2, 204, z + 2, "poutre", faces={"down": None})
    out += box(28, 204, 38, 52, 207, 42, "jaune")
    out += box(38, 204, 28, 42, 207, 38, "jaune")
    out += box(38, 204, 42, 42, 207, 52, "jaune")
    out += box(38, 207, 38, 42, 210, 42, "acier", faces={"down": None})
    return out


def steam_generator(i):
    """Un generateur de vapeur : boite a eau, faisceau, cone, ballon, dome, sortie vapeur."""
    cx, cz = SG[i]
    out = []
    for dx, dz in ((-6, -6), (3, -6), (-6, 3), (3, 3)):  # les bequilles
        out += box(cx + dx, 32, cz + dz, cx + dx + 3, 86, cz + dz + 3, "poutre", faces={"down": None})
    out += cyl(cx, cz, 84, 88, 7, "acier")
    out += cyl(cx, cz, 88, 100, 9, "acier", faces={"down": "fonte"})
    out += cyl(cx, cz, 100, 150, 9, "acier_clair", faces={"down": None, "up": None})
    out += cyl(cx, cz, 116, 124, 10, "bande")
    out += cyl(cx, cz, 150, 154, 10, "acier_clair", faces={"down": "acier"})
    out += cyl(cx, cz, 154, 158, 11, "acier_clair", faces={"down": "acier"})
    out += cyl(cx, cz, 158, 200, 12, "acier_clair", faces={"down": "acier"})
    out += cyl(cx, cz, 188, 192, 12.5, "rayures", faces={"up": None, "down": None})
    out += cyl(cx, cz, 200, 204, 10, "acier", faces={"down": None})
    out += cyl(cx, cz, 204, 207, 7, "acier", faces={"down": None})
    # le numero, sur les deux faces qui regardent dehors
    n = str(i + 1)
    out_x = cx < CX
    out_z = cz < CZ
    # la face nord (ou sud) de la bande : la tranche du milieu va de cx - 3 a cx + 3
    face_z = "north" if out_z else "south"
    z_face = cz - 10 if out_z else cz + 10
    zz = (z_face - E, z_face) if out_z else (z_face, z_face + E)
    u0 = 11 if out_x else 1  # le chiffre au plus pres du coin, sans passer la limite de case
    xs = (cx - 3, cx + 1) if out_x else (cx - 1, cx + 3)
    out += decal(face_z, xs[0], 117, zz[0], xs[1], 123, zz[1], "bande_" + n, uv=(6, 1, 10, 7))
    face_x = "west" if out_x else "east"
    x_face = cx - 10 if out_x else cx + 10
    xx = (x_face - E, x_face) if out_x else (x_face, x_face + E)
    zs = (cz - 3, cz + 1) if out_z else (cz - 1, cz + 3)
    out += decal(face_x, xx[0], 117, zs[0], xx[1], 123, zs[1], "bande_" + n, uv=(6, 1, 10, 7))
    # la sortie vapeur et la ligne de vapeur principale, jusqu'au coin
    out += cyl(cx, cz, 207, 211, 3, "acier", faces={"down": None})
    kx = 1 if cx < CX else W - 6
    kz = 1 if cz < CZ else D - 6
    corner = (kx + 2.5, kz + 2.5)
    out += pipe_diag((cx, cz), corner, 210, 2, "vapeur_x")
    out += pipe_y(kx, kz, 44, 213, 5, "vapeur", faces={"down": None})
    out += box(kx - 0.5, 210, kz - 0.5, kx + 5.5, 214, kz + 5.5, "acier")
    # la vanne d'isolement vapeur au pied, sur le radier : ses deux faces dehors sont les piquages
    vx0 = 0 if cx < CX else W - 8
    vz0 = 0 if cz < CZ else D - 8
    valve_faces = {"down": None, "up": "acier"}
    port_uv = {}
    if cx < CX:
        valve_faces["west"] = "port_vapeur"
        port_uv["west"] = [4, 4, 12, 12]
    else:
        valve_faces["east"] = "port_vapeur"
        port_uv["east"] = [4, 4, 12, 12]
    if cz < CZ:
        valve_faces["north"] = "port_vapeur"
        port_uv["north"] = [4, 4, 12, 12]
    else:
        valve_faces["south"] = "port_vapeur"
        port_uv["south"] = [4, 4, 12, 12]
    out.append(Box(vx0, 32, vz0, vx0 + 8, 40, vz0 + 8, "vanne", faces=valve_faces, uv=port_uv))
    out += box(vx0 + 2, 40, vz0 + 2, vx0 + 6, 44, vz0 + 6, "jaune", faces={"down": None})
    return out


def pump(i):
    """Une pompe primaire : pieds, volute, accouplement, moteur a ailettes, chapeau."""
    px, pz = PUMPS[i]
    out = []
    out += cyl(px, pz, 32, 80, 5, "beton", faces={"down": None, "up": None})  # le socle
    out += cyl(px, pz, 80, 84, 7, "acier", faces={"down": "acier"})
    out += cyl(px, pz, 84, 100, 8, "fonte")
    out += cyl(px, pz, 100, 106, 4, "acier", faces={"down": None})
    out += cyl(px, pz, 106, 108, 7, "acier", faces={"down": "acier"})
    out += cyl(px, pz, 108, 126, 7, "moteur", faces={"down": None, "up": None})
    out += cyl(px, pz, 126, 130, 7, "acier", faces={"down": None})
    out += cyl(px, pz, 130, 133, 4, "acier", faces={"down": None})
    return out


def loops():
    """Les quatre boucles : branche chaude (cuve -> GV), en U (GV -> pompe), froide (pompe -> cuve)."""
    out = []
    for i in range(4):
        sx, sz = SG[i]
        px, pz = PUMPS[i]
        # la branche chaude, en diagonale, de la ceinture de la cuve a la boite a eau du GV
        ux, uz = (sx - CX) / abs(sx - CX), (sz - CZ) / abs(sz - CZ)
        a = (CX + ux * 9.0, CZ + uz * 9.0)
        b = (sx - ux * 5.0, sz - uz * 5.0)
        out += pipe_diag(a, b, LEG_Y, LEG_R, "chaud")
        # la branche en U, le long du bord, du GV a la pompe
        if sx == px:
            z0, z1 = sorted((sz, pz))
            out += pipe_z(z0 + 6, z1 - 6, sx, LEG_Y, LEG_R, "chaud_z", "chaud")
        else:
            x0, x1 = sorted((sx, px))
            out += pipe_x(x0 + 6, x1 - 6, LEG_Y, sz, LEG_R, "chaud")
        # la branche froide, de la pompe a la cuve
        if px == CX:
            z0, z1 = sorted((pz, CZ))
            out += pipe_z(z0 + 6, z1 - 12, px, LEG_Y, LEG_R, "froid_z", "froid") if pz < CZ else \
                pipe_z(z0 + 12, z1 - 6, px, LEG_Y, LEG_R, "froid_z", "froid")
        else:
            x0, x1 = sorted((px, CX))
            out += pipe_x(x0 + 6, x1 - 12, LEG_Y, pz, LEG_R, "froid") if px < CX else \
                pipe_x(x0 + 12, x1 - 6, LEG_Y, pz, LEG_R, "froid")
    return out


def pressurizer():
    """Le pressuriseur, a l'arriere : deux pieds, cannes chauffantes, bande, ligne d'expansion."""
    x, z = 40, 73
    out = []
    for dx in (-5, 3):
        out += box(x + dx, 32, 77, x + dx + 2, 142, 79, "poutre", faces={"down": None})
    out += box(x - 5, 138, 75, x + 5, 140, 79, "acier")
    out += cyl(x, z, 140, 144, 4, "acier", faces={"down": "chauffage"})
    out += cyl(x, z, 144, 206, 6, "isolant", faces={"down": "acier", "up": None})
    out += cyl(x, z, 174, 180, 6.5, "bande", faces={"up": None, "down": None})
    out += cyl(x, z, 206, 210, 4, "acier", faces={"down": None})
    out += cyl(x, z, 210, 214, 1.5, "acier", faces={"down": None})
    out += box(x - 1, 100, 72, x + 2, 140, 75, "chaud_z", faces={"down": None, "up": None}, mini=False)
    return out


COLUMNS = [(0, 26), (51, 0), (77, 51), (26, 77)]


def frame():
    """Les poteaux, les passerelles du plancher de service et le pont polaire."""
    out = []
    for x, z in COLUMNS:
        out += box(x, 32, z, x + 3, 222, z + 3, "poutre", faces={"down": None})
    walk = [(3, 24, 24, 32), (48, 3, 56, 24), (56, 48, 77, 56), (24, 56, 32, 77)]
    floor = 134
    for x0, z0, x1, z1 in walk:
        out += box(x0, floor, z0, x1, floor + 2, z1, "grille", faces={"north": "acier", "south": "acier",
                                                              "east": "acier", "west": "acier"}, mini=False)
        along_x = (x1 - x0) > (z1 - z0)
        if along_x:
            for zz in (z0, z1 - 0.5):
                out += box(x0, floor + 7, zz, x1, floor + 8, zz + 0.5, "jaune", mini=False, solid=False)
            for xx in range(int(x0) + 2, int(x1), 7):
                for zz in (z0, z1 - 0.5):
                    out += box(xx, floor + 2, zz, xx + 0.5, floor + 7, zz + 0.5, "jaune", mini=False, solid=False)
        else:
            for xx in (x0, x1 - 0.5):
                out += box(xx, floor + 7, z0, xx + 0.5, floor + 8, z1, "jaune", mini=False, solid=False)
            for zz in range(int(z0) + 2, int(z1), 7):
                for xx in (x0, x1 - 0.5):
                    out += box(xx, floor + 2, zz, xx + 0.5, floor + 7, zz + 0.5, "jaune", mini=False, solid=False)
    # la poutre de roulement, en couronne
    out += box(0, 222, 0, W, 228, 4, "jaune", faces={"up": "rayures"})
    out += box(0, 222, D - 4, W, 228, D, "jaune", faces={"up": "rayures"})
    out += box(0, 222, 4, 4, 228, D - 4, "jaune", faces={"up": "rayures"})
    out += box(W - 4, 222, 4, W, 228, D - 4, "jaune", faces={"up": "rayures"})
    # les feux d'obstacle, rouges, aux quatre coins du chemin de roulement
    for x, z in ((0.5, 0.5), (W - 2.5, 0.5), (0.5, D - 2.5), (W - 2.5, D - 2.5)):
        out += box(x, 228, z, x + 2, 230, z + 2, "feu", faces={"down": None}, light=15, mini=False)
    # le pont : deux poutres, deux sommiers, le chariot, le crochet
    out += box(0, 228, 32, 6, 234, 48, "jaune", faces={"north": "rayures", "south": "rayures"})
    out += box(W - 6, 228, 32, W, 234, 48, "jaune", faces={"north": "rayures", "south": "rayures"})
    out += box(6, 229, 34, W - 6, 236, 37, "jaune")
    out += box(6, 229, 43, W - 6, 236, 46, "jaune")
    out += box(33, 236, 33, 47, 240, 47, "acier")
    out += box(35, 233, 37, 45, 236, 43, "acier", faces={"up": None})
    for x in (38.5, 41):
        out += box(x, 221, 39.5, x + 0.5, 233, 40.5, "acier", mini=False, solid=False)
    out += box(36, 215, 37, 44, 221, 43, "jaune", faces={"north": "rayures", "south": "rayures"})
    out += box(39, 211, 39, 41, 215, 41, "acier")
    return out


def reactor():
    out = basemat() + vessel() + loops() + pressurizer() + frame()
    for i in range(4):
        out += steam_generator(i)
        out += pump(i)
    return out


BOXES = reactor()


# --------------------------------------------------------------------------------------------
# La coupe en cases
# --------------------------------------------------------------------------------------------

def r6(v):
    """Un nombre propre pour le JSON (pas de 3.0000000004)."""
    v = round(v, 4)
    return int(v) if v == int(v) else v


def cell_of(point):
    """La case d'un point (un decor peut deborder d'un rien hors de la machine)."""
    c = []
    for i in range(3):
        k = int(math.floor(point[i] / 16.0))
        c.append(min(max(k, 0), SIZE[i] - 1))
    return tuple(c)


def cut(boxes):
    """Les morceaux de chaque case : {(cx, cy, cz): [(from, to, faces, rot, mini), ...]}."""
    cells = {}
    for bx in boxes:
        whole = bx.rot is not None or bool(bx.uv)
        if whole:
            # une boite tournee ou un decor : entier, dans la case de son centre
            cell = cell_of(bx.center())
            origin = [cell[i] * 16 for i in range(3)]
            frm = [bx.a[i] - origin[i] for i in range(3)]
            to = [bx.b[i] - origin[i] for i in range(3)]
            for v in frm + to:
                if v < -16 or v > 32:
                    raise SystemExit(f"une boite tournee ou un decor sort de la portee de sa case {cell}")
            if bx.uv and bx.rot is None:
                for i in range(3):
                    lo, hi = math.floor(bx.a[i] / 16.0), math.ceil(bx.b[i] / 16.0) - 1
                    inside = (bx.a[i] >= origin[i] - 0.5) and (bx.b[i] <= origin[i] + 16.5)
                    if not inside and lo != hi:
                        raise SystemExit(f"un decor a uv explicites est coupe ({bx.a} {bx.b})")
            faces = {f: (bx.face_tex(f), bx.uv.get(f)) for f in FACES if bx.face_tex(f)}
            rot = None
            if bx.rot is not None:
                c = bx.center()
                rot = {"angle": bx.rot, "axis": "y", "origin": [r6(c[i] - origin[i]) for i in range(3)]}
            cells.setdefault(cell, []).append((frm, to, faces, rot, bx))
            continue
        lo = [int(math.floor(bx.a[i] / 16.0)) for i in range(3)]
        hi = [int(math.ceil(bx.b[i] / 16.0)) - 1 for i in range(3)]
        for i in range(3):
            if bx.a[i] == bx.b[i]:
                lo[i] = hi[i] = min(int(math.floor(bx.a[i] / 16.0)), SIZE[i] - 1)
            lo[i] = max(lo[i], 0)
            hi[i] = min(hi[i], SIZE[i] - 1)
        for cx in range(lo[0], hi[0] + 1):
            for cy in range(lo[1], hi[1] + 1):
                for cz in range(lo[2], hi[2] + 1):
                    c0 = (cx * 16, cy * 16, cz * 16)
                    c1 = (c0[0] + 16, c0[1] + 16, c0[2] + 16)
                    # une boite qui deborde d'un rien hors de la machine garde son debord
                    a = [bx.a[i] if (bx.a[i] < c0[i] and (cx, cy, cz)[i] == 0) else max(bx.a[i], c0[i])
                         for i in range(3)]
                    b = [bx.b[i] if (bx.b[i] > c1[i] and (cx, cy, cz)[i] == SIZE[i] - 1) else min(bx.b[i], c1[i])
                         for i in range(3)]
                    if any(b[i] < a[i] for i in range(3)):
                        continue
                    if any(b[i] == a[i] and bx.a[i] != bx.b[i] for i in range(3)):
                        continue
                    exterior = {
                        "west": a[0] == bx.a[0], "east": b[0] == bx.b[0],
                        "down": a[1] == bx.a[1], "up": b[1] == bx.b[1],
                        "north": a[2] == bx.a[2], "south": b[2] == bx.b[2],
                    }
                    faces = {f: (bx.face_tex(f), None) for f in FACES if exterior[f] and bx.face_tex(f)}
                    if not faces:
                        continue
                    frm = [a[i] - c0[i] for i in range(3)]
                    to = [b[i] - c0[i] for i in range(3)]
                    cells.setdefault((cx, cy, cz), []).append((frm, to, faces, None, bx))
    for cell in cells:
        for i in range(3):
            if not 0 <= cell[i] < SIZE[i]:
                raise SystemExit(f"une boite deborde de la machine (case {cell})")
    return cells


def tex_ref(key):
    return f"dohy:{DIR}/{key}"


def cell_model(pieces):
    textures = {}
    elements = []
    cutout = False
    for frm, to, faces, rot, bx in pieces:
        el = {"from": [r6(v) for v in frm], "to": [r6(v) for v in to], "faces": {}}
        if rot:
            el["rotation"] = rot
        if bx.light:
            el["light_emission"] = bx.light
        for f in FACES:
            if f not in faces:
                continue
            key, uv = faces[f]
            textures[key] = tex_ref(key)
            face = {"texture": "#" + key}
            if uv:
                face["uv"] = [r6(v) for v in uv]
            el["faces"][f] = face
            if key in CUTOUT:
                cutout = True
        elements.append(el)
    textures["particle"] = tex_ref("acier")
    model = {"textures": dict(sorted(textures.items())), "elements": elements}
    if cutout:
        model = {"render_type": "minecraft:cutout", **model}
    return model


def cell_boxes(pieces, limit=10):
    """Les boites de collision d'une case : celles de ses morceaux (les tournees par leur
    enveloppe), bornees a la case ; les decors (trop fins) et les fils n'en ont pas."""
    found = []
    for frm, to, faces, rot, bx in pieces:
        if not bx.solid:
            continue
        lo = list(frm)
        hi = list(to)
        if rot:
            c = [(frm[i] + to[i]) / 2.0 for i in range(3)]
            hx, hz = (to[0] - frm[0]) / 2.0, (to[2] - frm[2]) / 2.0
            ext = (hx + hz) * math.sqrt(0.5)
            lo[0], hi[0] = c[0] - ext, c[0] + ext
            lo[2], hi[2] = c[2] - ext, c[2] + ext
        lo = [max(0.0, v) for v in lo]
        hi = [min(16.0, v) for v in hi]
        if any(hi[i] - lo[i] < 0.5 for i in range(3)):
            continue
        found.append([round(v * 2) / 2.0 for v in lo] + [round(v * 2) / 2.0 for v in hi])
    found.sort(key=lambda b: -(b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]))
    merged = []
    for b in found:
        if any(all(m[i] <= b[i] and b[i + 3] <= m[i + 3] for i in range(3)) for m in merged):
            continue
        merged.append(b)
    return merged[:limit]


# --------------------------------------------------------------------------------------------
# Les etats, l'objet
# --------------------------------------------------------------------------------------------

FACING_Y = {"north": 0, "east": 90, "south": 180, "west": 270}


def part_blockstate():
    variants = {}
    for facing, yrot in FACING_Y.items():
        for x in range(SIZE[0]):
            for y in range(SIZE[1]):
                for z in range(SIZE[2]):
                    key = f"facing={facing},x={x},y={y},z={z}"
                    if (x, y, z) == CONTROLLER:
                        v = {"model": f"dohy:{DIR}/empty"}
                    else:
                        v = {"model": f"dohy:{DIR}/{x}_{y}_{z}"}
                        if yrot:
                            v["y"] = yrot
                    variants[key] = v
    return {"variants": variants}


ETATS = ("arret", "marche", "alarme")
# Les hublots du recuperateur, de part et d'autre de la porte (voir basemat)
HUBLOTS = ((17, 16, 31, 28), (49, 16, 63, 28))


def door_name(etat, corium):
    return f"porte_{etat}_corium" if corium else f"porte_{etat}"


def controller_blockstate():
    """La commande : sa case, l'ecran de la porte selon l'etat (arret, marche, alarme), et les
    hublots du radier quand le corium est dans le recuperateur."""
    variants = {}
    for corium in (False, True):
        for etat in ETATS:
            for facing, yrot in FACING_Y.items():
                v = {"model": f"dohy:{DIR}/{door_name(etat, corium)}"}
                if yrot:
                    v["y"] = yrot
                variants[f"corium={'true' if corium else 'false'},etat={etat},facing={facing}"] = v
    return {"variants": variants}


def door_model(pieces, etat, corium=False):
    """La case de la commande, et par-dessus l'ecran et les voyants de la porte, lumineux ; le
    corium dans le recuperateur, ses deux hublots luisent (dans les cases voisines, le modele de la
    commande peut deborder d'une case)."""
    extra = [Box(35, 7, -2 * E, 39, 12, -E, "ecran_" + etat, light=12)]
    faces = [{"north": ("ecran_" + etat, [9, 4, 13, 9])}]
    if corium:
        for x0, y0, x1, y1 in HUBLOTS:
            extra.append(Box(x0, y0, -2 * E, x1, y1, -E, "hublot_corium", light=15))
            faces.append({"north": ("hublot_corium", [1, 2, 15, 14])})
    origin = [CONTROLLER[i] * 16 for i in range(3)]
    out = list(pieces)
    for bx, face in zip(extra, faces):
        frm = [bx.a[i] - origin[i] for i in range(3)]
        to = [bx.b[i] - origin[i] for i in range(3)]
        out.append((frm, to, face, None, bx))
    return cell_model(out)


def mini_uv(face, a, b):
    if face in ("north", "south"):
        du, dv = b[0] - a[0], b[1] - a[1]
    elif face in ("east", "west"):
        du, dv = b[2] - a[2], b[1] - a[1]
    else:
        du, dv = b[0] - a[0], b[2] - a[2]
    return [0, 0, r6(max(1, min(16, du))), r6(max(1, min(16, dv)))]


MINI_SCALE = 0.1


def miniature():
    """L'objet : le reacteur entier, au dixieme (8 x 24 x 8 pixels)."""
    s = MINI_SCALE
    ox, oz = 8 - W * s / 2.0, 8 - D * s / 2.0
    oy = 8 - H * s / 2.0
    textures = {}
    elements = []
    for bx in BOXES:
        if not bx.mini:
            continue
        frm = [ox + bx.a[0] * s, oy + bx.a[1] * s, oz + bx.a[2] * s]
        to = [ox + bx.b[0] * s, oy + bx.b[1] * s, oz + bx.b[2] * s]
        el = {"from": [r6(v) for v in frm], "to": [r6(v) for v in to], "faces": {}}
        if bx.rot is not None:
            c = bx.center()
            el["rotation"] = {"angle": bx.rot, "axis": "y",
                              "origin": [r6(ox + c[0] * s), r6(oy + c[1] * s), r6(oz + c[2] * s)]}
        for f in FACES:
            key = bx.face_tex(f)
            if not key:
                continue
            textures[key] = tex_ref(key)
            el["faces"][f] = {"texture": "#" + key, "uv": bx.uv.get(f) or mini_uv(f, bx.a, bx.b)}
        if el["faces"]:
            elements.append(el)
    textures["particle"] = tex_ref("acier")
    model = {"textures": dict(sorted(textures.items())), "elements": elements,
             "display": {
                 "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.85, 0.62, 0.85]},
                 "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.25, 0.25, 0.25]},
                 "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.45, 0.45, 0.45]},
                 "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0],
                                           "scale": [0.22, 0.22, 0.22]},
                 "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0],
                                          "scale": [0.22, 0.22, 0.22]},
                 "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [1, 2, 0],
                                           "scale": [0.24, 0.24, 0.24]},
                 "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [1, 2, 0],
                                          "scale": [0.24, 0.24, 0.24]}}}
    if any(k in CUTOUT for k in textures):
        model = {"render_type": "minecraft:cutout", **model}
    return model


def shapes_java(cells):
    out = []
    out.append("package fr.atraxterra.dohy.nuclear.epr;")
    out.append("")
    out.append("/**")
    out.append(" * GENERE par tools/epr_assets.py. Ne pas modifier a la main : relancer le script.")
    out.append(" *")
    out.append(" * <p>Les cases du reacteur EPR, dans le repere de la machine (x vers la droite vue de face,")
    out.append(" * y vers le haut, z vers l'arriere, la face avant au nord) : pour chacune, une ligne de nombres")
    out.append(" * separes d'un espace, x, y, z de la case puis ses boites de collision en pixels, six nombres")
    out.append(" * par boite (x0, y0, z0, x1, y1, z1). Une case sans boite ne gene pas le passage. Des chaines,")
    out.append(" * pas un tableau de nombres : un tableau de cette taille depasse ce qu'une classe peut")
    out.append(" * initialiser (64 Ko de code).")
    out.append(" */")
    out.append("public final class EprShapes {")
    out.append("")
    out.append("    /** La taille en cases (largeur, hauteur, profondeur) puis la case de commande. */")
    out.append(f"    public static final int[] SIZE = {{{SIZE[0]}, {SIZE[1]}, {SIZE[2]}, "
               f"{CONTROLLER[0]}, {CONTROLLER[1]}, {CONTROLLER[2]}}};")
    out.append("")
    out.append("    public static final String[] CELLS = {")
    for x in range(SIZE[0]):
        for y in range(SIZE[1]):
            for z in range(SIZE[2]):
                boxes = cell_boxes(cells.get((x, y, z), []))
                vals = [x, y, z] + [r6(v) for b in boxes for v in b]
                text = " ".join(str(v) for v in vals)
                pieces = []
                while len(text) > 96:
                    cut_at = text.rfind(" ", 0, 96)
                    pieces.append(text[:cut_at + 1])
                    text = text[cut_at + 1:]
                pieces.append(text)
                if len(pieces) == 1:
                    out.append(f'            "{pieces[0]}",')
                else:
                    out.append(f'            "{pieces[0]}"')
                    for k, piece in enumerate(pieces[1:]):
                        end = "," if k == len(pieces) - 2 else ""
                        out.append(f'                    + "{piece}"{end}')
    out.append("    };")
    out.append("")
    out.append("    private EprShapes() {")
    out.append("    }")
    out.append("}")
    return "\n".join(out) + "\n"


# --------------------------------------------------------------------------------------------
# L'apercu : un rayon par pixel (numpy), vue de trois quarts
# --------------------------------------------------------------------------------------------

def preview(boxes, tex_images, scale=3, direction=(-1.0, -0.75, 1.0), crop=None):
    import numpy as np

    f = np.array(direction, dtype=float)
    f /= np.linalg.norm(f)
    right = np.cross(f, [0.0, 1.0, 0.0])
    right /= np.linalg.norm(right)
    up = np.cross(right, f)
    center = np.array([W / 2.0, H / 2.0, D / 2.0])
    radius = math.sqrt(W * W + H * H + D * D) / 2.0 + 4
    n = int(2 * radius * scale)
    jj, ii = np.mgrid[0:n, 0:n]
    sx = (ii - n / 2.0) / scale
    sy = (n / 2.0 - jj) / scale
    origin = center[None, None, :] + sx[..., None] * right + sy[..., None] * up - f * (radius * 3)
    best_t = np.full((n, n), np.inf)
    out = np.zeros((n, n, 4), dtype=np.uint8)
    out[...] = (52, 54, 60, 255)
    light = {"north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6, "up": 1.0, "down": 0.5}
    for bx in boxes:
        a_ = np.array(bx.a, dtype=float)
        b_ = np.array(bx.b, dtype=float)
        o = origin
        d = np.broadcast_to(f, origin.shape)
        if bx.rot is not None:
            c = np.array(bx.center())
            th = math.radians(-bx.rot)  # dans le repere de la boite
            ct, st = math.cos(th), math.sin(th)

            def rot(v):
                x, y, z = v[..., 0], v[..., 1], v[..., 2]
                return np.stack([x * ct + z * st, y, -x * st + z * ct], axis=-1)
            o = rot(origin - c) + c
            d = rot(np.broadcast_to(f, origin.shape))
        inv = 1.0 / np.where(np.abs(d) < 1e-9, 1e-9, d)
        t1 = (a_ - o) * inv
        t2 = (b_ - o) * inv
        tmin = np.minimum(t1, t2)
        tmax = np.maximum(t1, t2)
        tn = tmin.max(axis=2)
        tf = tmax.min(axis=2)
        axis = tmin.argmax(axis=2)
        hit = (tn <= tf) & (tf > 0) & (tn < best_t)
        if not hit.any():
            continue
        p = o + tn[..., None] * d
        for ax in range(3):
            sel = hit & (axis == ax)
            if not sel.any():
                continue
            dsel = d[sel][:, ax]
            for sign, face in ((1, {0: "west", 1: "down", 2: "north"}[ax]), (-1, {0: "east", 1: "up", 2: "south"}[ax])):
                fs = sel.copy()
                fs[sel] = (dsel > 0) if sign > 0 else (dsel <= 0)
                if not fs.any():
                    continue
                key = bx.face_tex(face)
                if key is None:
                    continue
                tile = np.array(tex_images[key]).astype(float)
                u, v = auto_uv(p, face, bx)
                ui = np.clip(u.astype(int), 0, 15)
                vi = np.clip(v.astype(int), 0, 15)
                alpha = tile[vi, ui, 3]
                ok = fs & (alpha >= 128)
                col = tile[vi, ui, :3] * light[face]
                out[ok, :3] = np.clip(col[ok], 0, 255).astype(np.uint8)
                best_t = np.where(ok, tn, best_t)
    img = Image.fromarray(out, "RGBA")
    mask = Image.fromarray((np.isfinite(best_t) * 255).astype(np.uint8))
    bbox = mask.getbbox()
    if bbox:
        img = img.crop((max(0, bbox[0] - 8), max(0, bbox[1] - 8), min(n, bbox[2] + 8), min(n, bbox[3] + 8)))
    return img


def auto_uv(p, face, bx):
    """Les uv d'un point d'une face, comme le jeu : explicites (decor) ou calees sur la grille."""
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    explicit = bx.uv.get(face)
    if explicit:
        u0, v0, u1, v1 = explicit
        w = max(1e-9, bx.b[0] - bx.a[0])
        h = max(1e-9, bx.b[1] - bx.a[1])
        dz = max(1e-9, bx.b[2] - bx.a[2])
        if face == "north":
            fu, fv = (bx.b[0] - x) / w, (bx.b[1] - y) / h
        elif face == "south":
            fu, fv = (x - bx.a[0]) / w, (bx.b[1] - y) / h
        elif face == "east":
            fu, fv = (bx.b[2] - z) / dz, (bx.b[1] - y) / h
        elif face == "west":
            fu, fv = (z - bx.a[2]) / dz, (bx.b[1] - y) / h
        elif face == "up":
            fu, fv = (x - bx.a[0]) / w, (z - bx.a[2]) / dz
        else:
            fu, fv = (x - bx.a[0]) / w, (bx.b[2] - z) / dz
        return u0 + np.clip(fu, 0, 0.999) * (u1 - u0), v0 + np.clip(fv, 0, 0.999) * (v1 - v0)
    if face == "north":
        return (16 - (x % 16)) % 16, (16 - (y % 16)) % 16
    if face == "south":
        return x % 16, (16 - (y % 16)) % 16
    if face == "east":
        return (16 - (z % 16)) % 16, (16 - (y % 16)) % 16
    if face == "west":
        return z % 16, (16 - (y % 16)) % 16
    if face == "up":
        return x % 16, z % 16
    return x % 16, (16 - (z % 16)) % 16


try:
    import numpy as np  # l'apercu seul en a besoin
except ImportError:
    np = None


# --------------------------------------------------------------------------------------------
# L'ecriture
# --------------------------------------------------------------------------------------------

def png_bytes(img):
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def json_bytes(data):
    return (json.dumps(data, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def outputs(images=True):
    """Tous les fichiers ecrits par ce script : {chemin: octets ou image}."""
    files = {}
    tex_images = texture_images() if images else {}
    for name, img in tex_images.items():
        files[os.path.join(ASSETS, "textures", DIR, name + ".png")] = img
    files[os.path.join(ASSETS, "models", DIR, "empty.json")] = json_bytes(
        {"textures": {"particle": tex_ref("acier")}, "elements": []})
    cells = cut(BOXES)
    if CONTROLLER not in cells:
        raise SystemExit(f"la case de commande {CONTROLLER} est vide")
    for x in range(SIZE[0]):
        for y in range(SIZE[1]):
            for z in range(SIZE[2]):
                path = os.path.join(ASSETS, "models", DIR, f"{x}_{y}_{z}.json")
                files[path] = json_bytes(cell_model(cells.get((x, y, z), [])))
    for etat in ETATS:
        for corium in (False, True):
            files[os.path.join(ASSETS, "models", DIR, door_name(etat, corium) + ".json")] = json_bytes(
                door_model(cells[CONTROLLER], etat, corium))
    files[os.path.join(ASSETS, "blockstates", "epr_part.json")] = json_bytes(part_blockstate())
    files[os.path.join(ASSETS, "blockstates", "epr.json")] = json_bytes(controller_blockstate())
    files[os.path.join(ASSETS, "models", "item", "epr.json")] = json_bytes(miniature())
    files[os.path.join(ASSETS, "items", "epr.json")] = json_bytes(
        {"model": {"type": "minecraft:model", "model": "dohy:item/epr"}})
    files[os.path.join(JAVA, "EprShapes.java")] = shapes_java(cells).encode("utf-8")
    return files, tex_images, cells


def same(path, data):
    """Le fichier sur le disque est-il celui qu'on ecrirait ? Une image se compare pixel a pixel."""
    if not os.path.exists(path):
        return False
    if isinstance(data, bytes):
        return open(path, "rb").read() == data
    on_disk = Image.open(path).convert("RGBA")
    return on_disk.size == data.size and on_disk.tobytes() == data.convert("RGBA").tobytes()


def main():
    args = sys.argv[1:]
    images = Image is not None
    if not images and "--check" not in args:
        raise SystemExit("Pillow manque : il faut 'pip install pillow' pour ecrire les textures.")
    files, tex_images, cells = outputs(images)
    if "--check" in args:
        stale = [os.path.relpath(path, ROOT) for path, data in files.items() if not same(path, data)]
        if stale:
            for path in stale:
                print(f"::error file={path}::pas a jour : relancer 'python3 -I tools/epr_assets.py'")
            sys.exit(1)
        note = "" if images else " (sans Pillow : JSON et Java seulement, pas les textures)"
        print(f"reacteur EPR : {len(files)} fichiers a jour{note}")
        return
    for path, data in files.items():
        os.makedirs(os.path.dirname(path), exist_ok=True)
        if not same(path, data):
            with open(path, "wb") as fh:
                fh.write(data if isinstance(data, bytes) else png_bytes(data))
    used = sum(1 for c in cells if cells[c])
    print(f"reacteur EPR : {len(files)} fichiers ecrits, {used} cases dessinees sur "
          f"{SIZE[0] * SIZE[1] * SIZE[2]}, {len(BOXES)} boites")
    if "--preview" in args:
        folder = args[args.index("--preview") + 1]
        os.makedirs(folder, exist_ok=True)
        sheet = Image.new("RGBA", (16 * 8 * 6, 16 * 8 * ((len(tex_images) + 5) // 6)), (40, 40, 40, 255))
        for k, (name, img) in enumerate(tex_images.items()):
            sheet.paste(img.resize((112, 112), Image.NEAREST), ((k % 6) * 128 + 8, (k // 6) * 128 + 8))
        sheet.save(os.path.join(folder, "epr_textures.png"))
        preview(BOXES, tex_images).save(os.path.join(folder, "epr_avant_gauche.png"))
        preview(BOXES, tex_images, direction=(1.0, -0.75, -1.0)).save(os.path.join(folder, "epr_arriere.png"))
        print("apercus :", folder)


if __name__ == "__main__":
    main()
