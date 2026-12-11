#!/usr/bin/env python3
"""Le reacteur EPR : un multibloc de 5 x 5 x 15, la cuve du reacteur, en maillage lisse ; et son
pupitre de conduite, un second multibloc de 5 x 3 x 2.

    python3 -I tools/epr_assets.py                  ecrit les assets et le code genere
    python3 -I tools/epr_assets.py --check          verifie qu'ils sont a jour (CI)
    python3 -I tools/epr_assets.py --preview DOSSIER
                                                    ecrit aussi des apercus (textures, reacteur)

L'EPR (Framatome, EDF, Siemens) est un reacteur a eau sous pression de troisieme generation :
4590 MW thermiques, quatre boucles, 155 bar. DoHy en montre la cuve, nue, ronde et lisse, comme sur
les deux images donnees par le joueur (une planche en coupe, une image de synthese) :

  - le puits de cuve : un socle carre de beton, sa bande de danger, son rebord d'acier, la porte du
    sas (le bloc de commande, son ecran d'etat) entre deux hublots ronds sur le recuperateur de
    corium (ils luisent quand le corium y est, et le fond du puits avec eux) ;
  - quatre colonnes et une ceinture d'appui, qui laissent voir le fond de cuve ;
  - la cuve : le fond hemispherique (sans traversee, comme sur l'EPR), la virole et ses deux
    soudures, la virole porte-tubulures, plus epaisse ;
  - huit tubulures forgees, deux par face (quatre boucles) : leur bride est bleue pour les froides
    (l'eau alimentaire y entre), rouge pour les chaudes (la vapeur dense en sort) ;
  - les brides de la cuve et du couvercle, leur joint, la couronne de goujons ;
  - le couvercle bombe, ses oreilles de levage et la foret des 89 mecanismes de grappes, ranges
    comme les 89 grappes du coeur (voir EprRods) : adaptateur, bobines, tube de course.

Tout est decrit ici en surfaces de revolution, le socle en bloc carre (pixels, 16 par bloc), dans
le repere de la machine : x vers la droite vue de face, y vers le haut, z vers l'arriere ; la face
avant regarde le nord. Le script en tire un maillage par case (5 x 15 x 5), au format OBJ que charge
NeoForge ("loader": "neoforge:obj"), les etats des blocs (commande et parties, tournes selon
facing), le modele d'objet (la machine au dixieme, moins de facettes) et les boites de collision
(EprShapes.java).

La cuve est ronde : 48 facettes par tour, des fonds en vraies calottes. Elle est lisse : chaque
matiere est une image de sa couleur sous la lumiere, rangee par direction (la longitude et la
latitude de la normale), et chaque sommet y prend le point de sa normale lissee ; d'une facette a
l'autre l'eclairage glisse sans marche, reflet compris, et le jeu ne l'ombre plus lui-meme
("shade_quads": false). La lumiere vient d'en haut, devant, a gauche ; elle tourne avec la machine.

Les decors (la porte, ses ecrans, les hublots, les rayures, le bain de corium) sont peints ici,
dans l'esprit de NTM NEXT. Rien n'est copie de NTM ni des images donnees.

Le pupitre de conduite (voir plus bas) est fait de meme : un pupitre incline de cinq modules,
l'arret d'urgence au milieu, devant un mur d'ecrans ; ses cases, ses ecrans peints par etat (eteint,
arret, marche, alarme), son objet, et EprConsoleShapes.java (ses boites de collision, la place de ses
ecrans pour le rendu vivant du jeu).
"""

import hashlib
import io
import json
import math
import os
import sys

try:
    from PIL import Image, ImageDraw, ImageFont
except ImportError:  # la CI n'a pas Pillow : --check verifie alors le JSON, l'OBJ et le Java, pas les images
    Image = ImageDraw = ImageFont = None

try:
    import numpy as np  # les textures et l'apercu en ont besoin
except ImportError:
    np = None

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
# Les decors : 128 x 128, peints ici, lisses
# --------------------------------------------------------------------------------------------
#
# Chaque decor se peint en unites de texture (0 a 16, comme les uv du jeu) sur une toile
# surechantillonnee, puis reduite : les bords sont lisses.

TEX_RES = 128  # chaque decor : 128 x 128 pour 16 pixels de modele
SS = 2  # peint deux fois plus grand, puis reduit : des bords lisses


def hexc(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)])


class HD:
    def __init__(self, name, res=TEX_RES):
        self.res = res
        self.n = res * SS
        self.rgb = np.zeros((self.n, self.n, 3))
        self.alpha = np.ones((self.n, self.n))
        seed = int(hashlib.md5(name.encode()).hexdigest()[:8], 16)
        self.rs = np.random.RandomState(seed)
        g = (np.arange(self.n) + 0.5) / self.n * 16.0
        self.U, self.V = np.meshgrid(g, g)

    # -- les remplissages ---------------------------------------------------------------------

    def fill(self, color):
        self.rgb[...] = hexc(color) if isinstance(color, str) else color

    def vgrad(self, top, bottom, v0=0.0, v1=16.0, mask=None):
        t = np.clip((self.V - v0) / max(1e-6, v1 - v0), 0, 1)[..., None]
        col = hexc(top) * (1 - t) + hexc(bottom) * t
        self.paint(mask if mask is not None else np.ones_like(self.U), col)

    def smooth_noise(self, scale):
        """Un bruit lisse de moyenne nulle, d'ecart type 1, qui se raccorde sur les bords."""
        white = self.rs.standard_normal((self.n, self.n))
        f = np.fft.fftfreq(self.n)
        fx, fy = np.meshgrid(f, f)
        sigma = 1.0 / max(1e-6, scale * self.n / 16.0)
        low = np.exp(-(fx * fx + fy * fy) / (2 * sigma * sigma))
        out = np.real(np.fft.ifft2(np.fft.fft2(white) * low))
        return (out - out.mean()) / (out.std() + 1e-9)

    def noise(self, amount, scale=2.0, mask=None):
        k = 1.0 + amount * self.smooth_noise(scale)
        if mask is None:
            self.rgb *= k[..., None]
        else:
            m = mask[..., None]
            self.rgb = self.rgb * (1 - m) + self.rgb * k[..., None] * m
        self.rgb = np.clip(self.rgb, 0, 1)

    def streaks(self, amount, period=0.5, horizontal=True):
        """Des stries d'usinage tres fines."""
        coord = self.V if horizontal else self.U
        jitter = self.smooth_noise(4.0) * 0.15
        k = 1.0 + amount * np.sin((coord + jitter) * 2 * math.pi / period)
        self.rgb = np.clip(self.rgb * k[..., None], 0, 1)

    # -- les formes ---------------------------------------------------------------------------

    def rect_mask(self, u0, v0, u1, v1):
        return ((self.U >= u0) & (self.U < u1) & (self.V >= v0) & (self.V < v1)).astype(float)

    def round_rect_mask(self, u0, v0, u1, v1, r):
        cu = np.clip(self.U, u0 + r, u1 - r)
        cv = np.clip(self.V, v0 + r, v1 - r)
        inside = (self.U >= u0) & (self.U < u1) & (self.V >= v0) & (self.V < v1)
        return (inside & ((self.U - cu) ** 2 + (self.V - cv) ** 2 <= r * r)).astype(float)

    def circle_mask(self, cu, cv, r):
        return (((self.U - cu) ** 2 + (self.V - cv) ** 2) <= r * r).astype(float)

    def ring_mask(self, cu, cv, r0, r1):
        d2 = (self.U - cu) ** 2 + (self.V - cv) ** 2
        return ((d2 <= r1 * r1) & (d2 >= r0 * r0)).astype(float)

    def paint(self, mask, color, opacity=1.0):
        col = hexc(color) if isinstance(color, str) else np.asarray(color)
        m = (mask * opacity)[..., None]
        self.rgb = self.rgb * (1 - m) + col * m

    def shade(self, mask, factor):
        m = mask[..., None]
        self.rgb = np.clip(self.rgb * (1 - m) + self.rgb * factor * m, 0, 1)

    def rect(self, u0, v0, u1, v1, color, opacity=1.0):
        self.paint(self.rect_mask(u0, v0, u1, v1), color, opacity)

    def bevel(self, u0, v0, u1, v1, w=0.5, light=1.25, dark=0.65):
        """Un relief : bords clairs en haut et a gauche, sombres en bas et a droite."""
        top = self.rect_mask(u0, v0, u1, v0 + w)
        left = self.rect_mask(u0, v0, u0 + w, v1)
        bottom = self.rect_mask(u0, v1 - w, u1, v1)
        right = self.rect_mask(u1 - w, v0, u1, v1)
        self.shade(np.clip(top + left, 0, 1) * (1 - np.clip(bottom + right, 0, 1)), light)
        self.shade(np.clip(bottom + right, 0, 1), dark)

    def seam_h(self, v, w=0.25, dark=0.55, light=1.2):
        self.shade(self.rect_mask(0, v - w, 16, v), dark)
        self.shade(self.rect_mask(0, v, 16, v + w), light)

    def seam_v(self, u, w=0.25, dark=0.55, light=1.2):
        self.shade(self.rect_mask(u - w, 0, u, 16), dark)
        self.shade(self.rect_mask(u, 0, u + w, 16), light)

    def bolt(self, cu, cv, r=0.55, color="#8c949c"):
        """Une tete de boulon : ombre portee, corps, reflet en haut a gauche."""
        self.shade(self.circle_mask(cu + 0.15, cv + 0.15, r * 1.05), 0.55)
        base = hexc(color)
        d = np.sqrt((self.U - cu + r * 0.35) ** 2 + (self.V - cv + r * 0.35) ** 2) / (r * 1.6)
        col = base[None, None, :] * (1.25 - 0.6 * np.clip(d, 0, 1))[..., None]
        m = self.circle_mask(cu, cv, r)[..., None]
        self.rgb = self.rgb * (1 - m) + np.clip(col, 0, 1) * m

    def stripes(self, period, c0, c1, angle=45.0, mask=None, soft=0.12):
        """Des bandes en biais (rayures de danger), aux bords adoucis."""
        a = math.radians(angle)
        s = (self.U * math.cos(a) + self.V * math.sin(a)) / period
        frac = s - np.floor(s)
        t = np.clip((np.abs(frac - 0.5) - 0.25) / soft + 0.5, 0, 1)
        col = hexc(c0)[None, None, :] * t[..., None] + hexc(c1)[None, None, :] * (1 - t[..., None])
        m = (mask if mask is not None else np.ones_like(self.U))[..., None]
        self.rgb = self.rgb * (1 - m) + col * m

    def glow(self, cu, cv, r, color, strength=1.0):
        d = np.sqrt((self.U - cu) ** 2 + (self.V - cv) ** 2) / r
        k = np.clip(1 - d, 0, 1) ** 2 * strength
        self.rgb = np.clip(self.rgb + hexc(color)[None, None, :] * k[..., None], 0, 1)

    def text(self, s, cu, cv, height, color, bold=True):
        """Du texte centre, rasterise grand puis reduit."""
        big = self.n * 2
        img = Image.new("L", (big, big), 0)
        d = ImageDraw.Draw(img)
        px = int(height / 16.0 * big)
        font = ImageFont.truetype("DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf", px)
        box = d.textbbox((0, 0), s, font=font)
        w, h = box[2] - box[0], box[3] - box[1]
        x = cu / 16.0 * big - w / 2.0 - box[0]
        y = cv / 16.0 * big - h / 2.0 - box[1]
        d.text((x, y), s, fill=255, font=font)
        mask = np.asarray(img.resize((self.n, self.n), Image.LANCZOS)).astype(float) / 255.0
        self.paint(mask, color)

    def polygon_mask(self, points):
        big = self.n * 2
        img = Image.new("L", (big, big), 0)
        ImageDraw.Draw(img).polygon([(u / 16.0 * big, v / 16.0 * big) for u, v in points], fill=255)
        return np.asarray(img.resize((self.n, self.n), Image.LANCZOS)).astype(float) / 255.0

    def image(self):
        r = self.res
        rgb = np.clip(self.rgb, 0, 1).reshape(r, SS, r, SS, 3).mean(axis=(1, 3))
        a = self.alpha.reshape(r, SS, r, SS).mean(axis=(1, 3))
        out = np.concatenate([rgb, a[..., None]], axis=-1)
        return Image.fromarray((out * 255 + 0.5).astype(np.uint8), "RGBA")


def porte(t):
    """La porte du sas : cadre a rayures, vantail d'acier renforce, volant jaune, la place de l'ecran."""
    t.fill("#444450")
    t.stripes(2.8, DANGER[0], DANGER[1], 45.0, t.rect_mask(0, 0, 16, 16))
    t.rect(1.2, 1.2, 14.8, 16, "#5f5f68")
    t.noise(0.04, 2.0, t.rect_mask(1.2, 1.2, 14.8, 16))
    t.bevel(1.2, 1.2, 14.8, 16, 0.5, 1.25, 0.6)
    for v in (11.5, 14.0):
        t.rect(1.7, v, 14.3, v + 0.9, "#52525e")
        t.seam_h(v, 0.2, 1.3, 1.0)
    # l'ecran (u 9 a 13, v 4 a 9) dans son cadre
    t.rect(8.4, 3.4, 13.6, 9.6, "#23272c")
    t.bevel(8.4, 3.4, 13.6, 9.6, 0.35, 0.7, 1.3)
    # le volant
    t.shade(t.ring_mask(4.6, 7.0, 2.0, 2.7), 0.6)
    t.paint(t.ring_mask(4.4, 6.8, 1.9, 2.5), "#d6a32a")
    for ang in (0, 60, 120):
        a = math.radians(ang)
        pts = [(4.4 + 2.2 * math.cos(a) + 0.25 * math.sin(a), 6.8 + 2.2 * math.sin(a) - 0.25 * math.cos(a)),
               (4.4 + 2.2 * math.cos(a) - 0.25 * math.sin(a), 6.8 + 2.2 * math.sin(a) + 0.25 * math.cos(a)),
               (4.4 - 2.2 * math.cos(a) - 0.25 * math.sin(a), 6.8 - 2.2 * math.sin(a) + 0.25 * math.cos(a)),
               (4.4 - 2.2 * math.cos(a) + 0.25 * math.sin(a), 6.8 - 2.2 * math.sin(a) - 0.25 * math.cos(a))]
        t.paint(t.polygon_mask(pts), "#c39424")
    t.bolt(4.4, 6.8, 0.6, "#8c8c94")
    for v in (3.0, 9.6):
        t.rect(13.9, v, 14.8, v + 1.6, "#2e2e36")



def ecran(etat):
    """L'ecran de la porte (u 9 a 13, v 4 a 9) selon l'etat : arret, marche, alarme."""
    def draw(t):
        t.fill("#101316")
        t.vgrad("#0f1a14" if etat == "marche" else "#1a1510" if etat == "arret" else "#220c0c", "#07090a",
                4, 9)
        if etat == "marche":
            for i, h in enumerate((2.2, 3.0, 3.6, 3.9)):
                t.rect(9.5 + i * 0.85, 8.4 - h, 10.1 + i * 0.85, 8.4, "#46e07a")
            t.rect(9.4, 4.5, 12.6, 4.9, "#9af5b8")
        elif etat == "arret":
            t.rect(9.6, 6.1, 12.4, 6.9, "#f2b134")
            t.rect(9.4, 4.5, 11.0, 4.9, "#f7d48a")
        else:
            tri = t.polygon_mask([(11.0, 4.6), (12.6, 8.2), (9.4, 8.2)])
            t.paint(tri, "#ef4b3c")
            t.rect(10.85, 5.7, 11.15, 7.2, "#220c0c")
            t.rect(10.85, 7.5, 11.15, 7.8, "#220c0c")
        t.glow(11.0, 6.5, 3.5, "#ffffff", 0.08)
    return draw


def hublot_base(t):
    """Un hublot rond : sa couronne d'acier boulonnee ; rend la vitre (rayon 6,2 sur 8)."""
    t.fill("#444450")
    d = np.sqrt((t.U - 8.0) ** 2 + (t.V - 8.0) ** 2)
    # la couronne, bombee : claire en haut a gauche, sombre en bas a droite
    lit = np.clip(0.5 - ((t.U - 8.0) + (t.V - 8.0)) / 16.0, 0.0, 1.0)
    crown = hexc("#5f5f68")[None, None, :] * (0.72 + 0.5 * lit)[..., None]
    t.paint(t.ring_mask(8, 8, 6.2, 8.2), np.clip(crown, 0, 1))
    t.shade(t.ring_mask(8, 8, 7.7, 8.2), 0.72)
    t.shade(t.ring_mask(8, 8, 6.2, 6.6), 0.6)
    for k in range(8):
        a = math.radians(22.5 + 45.0 * k)
        t.bolt(8 + 7.15 * math.cos(a), 8 + 7.15 * math.sin(a), 0.42, "#9b9ba3")
    return (d <= 6.2).astype(float)


def hublot(t):
    """Un hublot sur le recuperateur : verre epais, la chambre d'etalement dans l'ombre."""
    glass = hublot_base(t)
    t.vgrad("#1d323b", "#0b1317", 2.0, 14.0, glass)
    floor = glass * t.rect_mask(0, 10.0, 16, 16)
    t.paint(floor, "#2b2722", 0.85)
    for k, w in ((0.0, 0.32), (1.3, 0.18)):
        band = t.polygon_mask([(3.6 + k, 12.2), (4.3 + k, 12.2), (10.4 + k, 3.4), (9.7 + k, 3.4)])
        t.paint(band * glass, "#9fc3cf", w)
    t.shade((glass - t.circle_mask(8, 8, 5.8)).clip(0, 1), 0.6)


def hublot_corium(t):
    """Le meme hublot, le corium dans le recuperateur : un bain d'oxydes qui luit, croute de noir."""
    glass = hublot_base(t)
    t.vgrad("#5a1608", "#ff8a24", 2.0, 9.0, glass)
    pool = glass * t.rect_mask(0, 9.0, 16, 16)
    t.vgrad("#ffe9a8", "#e2541a", 9.0, 14.2, pool)
    crust = (t.smooth_noise(0.35) > 1.0).astype(float) * pool
    t.paint(crust, "#4a170c", 0.85)
    t.paint(glass * t.rect_mask(0, 8.8, 16, 9.3), "#fff2c4", 0.9)
    band = t.polygon_mask([(3.6, 12.2), (4.3, 12.2), (10.4, 3.4), (9.7, 3.4)])
    t.paint(band * glass, "#ffd9a8", 0.3)


def corium(t):
    """Le bain de corium au fond du puits : un metal en fusion, sa croute noire qui se fend."""
    t.fill("#ff9a2e")
    hot = t.smooth_noise(1.6)
    t.paint(np.clip(0.5 + 0.5 * hot, 0, 1), "#ffe08a", 0.75)
    t.paint(np.clip(-0.35 - 0.6 * hot, 0, 1), "#c9340f", 0.9)
    crust = t.smooth_noise(0.7)
    t.paint((crust > 0.55).astype(float), "#3a120a", 0.9)
    t.paint(((crust > 0.42) & (crust <= 0.55)).astype(float), "#8a2a10", 0.8)


def coulee(t):
    """La coulee du corium qui tombe du fond perce : un metal en fusion etire de haut en bas, plus clair
    en ses filets, quelques grumeaux de croute ; elle se raccorde en haut et en bas (le jeu la fait
    defiler vers le bas)."""
    t.fill("#ff8a24")

    def stretched(scale, reach):
        n = t.smooth_noise(scale)
        out = sum(np.roll(n, k, axis=0) for k in range(-reach, reach + 1)) / (2.0 * reach + 1.0)
        return (out - out.mean()) / (out.std() + 1e-9)

    flow = stretched(0.5, 18)
    t.paint(np.clip(0.35 + 0.55 * flow, 0, 1), "#ffe9a0", 0.85)
    t.paint(np.clip(-0.55 - 0.5 * flow, 0, 1), "#c4360e", 0.85)
    lumps = stretched(0.35, 5)
    t.paint((lumps > 1.35).astype(float), "#5a1a0a", 0.8)


def puits(t):
    """Le fond du puits de cuve, sans corium : du beton refractaire dans l'ombre, sa rigole."""
    t.fill("#15171a")
    t.noise(0.10, 1.2)
    t.paint(t.ring_mask(8, 8, 5.2, 5.5), "#0b0c0e", 0.8)
    t.glow(8, 8, 9.0, "#2a2f36", 0.35)


# -- Le pupitre de conduite : ses deux modules, le grand ecran et les six petits ----------------

P_ETATS = ("eteint", "arret", "marche", "alarme")
# le fond de l'ecran, un assemblage, le centre du coeur, l'accent
P_COLORS = {
    "eteint": ("#06080a", "#0b0f13", "#0d1217", "#0d1217"),
    "arret": ("#08121a", "#223c54", "#3c6a8c", "#f2b134"),
    "marche": ("#06141c", "#1c7c9c", "#c4f4ff", "#46e07a"),
    "alarme": ("#1a0707", "#9c2a21", "#ffb49e", "#ef4b3c"),
}


def tableau_fond(t):
    t.fill("#2a2e34")
    t.noise(0.03, 2.5)
    t.bevel(0, 0, 16, 16, 0.35, 1.35, 0.6)


def petit_ecran(t, u0, v0, u1, v1, bars):
    t.rect(u0, v0, u1, v1, "#0b1013")
    t.bevel(u0, v0, u1, v1, 0.25, 0.6, 1.5)
    for k, (w, c) in enumerate(bars):
        t.rect(u0 + 0.6, v0 + 0.7 + k * 0.9, u0 + 0.6 + w, v0 + 1.1 + k * 0.9, c, 0.85)


def touche(t, u, v, size, color):
    t.rect(u - 0.15, v - 0.15, u + size + 0.15, v + size + 0.15, "#14171a")
    t.rect(u, v, u + size, v + size, color)
    t.bevel(u, v, u + size, v + size, 0.3, 1.2, 0.6)


def tableau(t):
    """Un module du pupitre : un petit ecran, la place d'un cadran, deux rangees de touches, deux
    curseurs."""
    tableau_fond(t)
    petit_ecran(t, 1.3, 1.5, 8.6, 6.0, ((5.2, "#3fd8ec"), (3.6, "#46e07a"), (4.4, "#3fd8ec"), (2.2, "#f2b134")))
    t.paint(t.circle_mask(12.2, 3.8, 2.5), "#16191d")
    t.paint(t.ring_mask(12.2, 3.8, 2.2, 2.5), "#7d858e")
    caps = ("#46e07a", "#e9edf0", "#e9edf0", "#f2b134", "#e9edf0", "#ef4b3c")
    for row, v in enumerate((7.6, 10.2)):
        for i in range(6):
            touche(t, 1.5 + i * 2.25, v, 1.6, caps[(i + 2 * row) % 6])
    for v, at in ((13.2, 5.0), (14.5, 10.5)):
        t.rect(1.6, v, 14.4, v + 0.35, "#0b0c0e")
        t.rect(at, v - 0.35, at + 1.0, v + 0.7, "#aab2ba")
        t.bevel(at, v - 0.35, at + 1.0, v + 0.7, 0.2, 1.25, 0.6)


def tableau_au(t):
    """Le module du milieu : la place de l'arret d'urgence dans son carre raye, deux ecrans, deux cles,
    une rangee de touches."""
    tableau_fond(t)
    t.stripes(1.6, "#e3b326", "#1f2024", 45.0, t.round_rect_mask(4.5, 4.4, 11.5, 11.4, 0.9))
    t.paint(t.circle_mask(8.0, 7.9, 2.7), "#1b1d21")
    petit_ecran(t, 1.2, 1.2, 6.6, 3.6, ((3.8, "#46e07a"), (2.6, "#3fd8ec")))
    petit_ecran(t, 9.4, 1.2, 14.8, 3.6, ((3.2, "#f2b134"), (4.0, "#3fd8ec")))
    for u in (2.6, 13.4):
        t.shade(t.circle_mask(u + 0.15, 8.05, 1.2), 0.55)
        t.paint(t.circle_mask(u, 7.9, 1.1), "#8c949c")
        t.rect(u - 0.15, 7.1, u + 0.15, 8.7, "#1b1d21")
    caps = ("#e9edf0", "#46e07a", "#e9edf0", "#f2b134", "#e9edf0", "#ef4b3c", "#e9edf0")
    for i, c in enumerate(caps):
        touche(t, 1.4 + i * 1.95, 12.8, 1.5, c)


def carte(etat):
    """Le grand ecran du mur (34 x 25 pixels de modele) : la carte du coeur, ses 241 assemblages, un
    point sur ceux qui portent une grappe, et deux colonnes de jauges."""
    bg, cell, hot, accent = P_COLORS[etat]

    def draw(t):
        sx, sy = 16.0 / 34.0, 16.0 / 25.0

        def r(x0, y0, x1, y1, color, opacity=1.0):
            t.rect(x0 * sx, y0 * sy, x1 * sx, y1 * sy, color, opacity)

        t.fill(bg)
        pitch = 1.3
        x_map, y_map = (34.0 - 17 * pitch) / 2.0, (25.0 - 17 * pitch) / 2.0 + 0.35
        rods = set(RODS)
        for row, count in enumerate(CORE_ROWS):
            off = (17 - count) // 2
            for i in range(count):
                col = off + i
                d = min(1.0, math.hypot(row - 8, col - 8) / 9.0 * 1.15)
                color = hexc(hot) * (1 - d) + hexc(cell) * d
                x, y = x_map + col * pitch, y_map + row * pitch
                r(x, y, x + pitch - 0.3, y + pitch - 0.3, color)
                if (row - 8, col - 8) in rods and etat != "eteint":
                    r(x + 0.3, y + 0.3, x + pitch - 0.6, y + pitch - 0.6, bg, 0.55)
        for k in range(5):
            w = (2.6, 1.6, 3.0, 2.2, 1.2)[k]
            r(1.0, 4.0 + k * 4.0, 4.6, 6.6 + k * 4.0, cell, 0.35)
            r(1.3, 4.5 + k * 4.0, 1.3 + w, 5.2 + k * 4.0, accent)
            r(1.3, 5.6 + k * 4.0, 1.3 + w * 0.6, 6.0 + k * 4.0, hot, 0.7)
            h = (1.6, 2.4, 1.1, 2.0, 2.8)[k]
            r(29.4, 4.0 + k * 4.0, 33.0, 6.6 + k * 4.0, cell, 0.35)
            for j in range(4):
                hj = h * (0.5 + 0.5 * ((j * 7 + k * 3) % 5) / 4.0) * 0.8
                r(29.8 + j * 0.8, 6.3 + k * 4.0 - hj, 30.3 + j * 0.8, 6.3 + k * 4.0, accent)
        r(1.0, 1.2, 10.0, 2.0, accent)
        r(24.0, 1.2, 33.0, 2.0, cell)
        if etat != "eteint":
            t.glow(8.0, 8.3, 7.5, hot, 0.10)
    return draw


def ecrans(etat):
    """Les six petits ecrans du mur, deux colonnes de trois (17 x 8 pixels de modele chacun) : une
    courbe, des barres, des jauges."""
    bg, cell, hot, accent = P_COLORS[etat]

    def draw(t):
        t.fill(bg)
        for col in range(2):
            for row in range(3):
                u0, v0 = col * 8.0, row * 16.0 / 3.0
                kind = col * 3 + row
                t.rect(u0 + 0.35, v0 + 0.35, u0 + 3.6, v0 + 0.85, accent if kind % 2 == 0 else cell)
                if kind in (0, 4):
                    for j in range(14):
                        x = u0 + 0.5 + j * 0.5
                        y = v0 + 4.6 - 3.0 * (1.0 - math.exp(-j / 4.0)) * (1.0 if kind == 0 else 0.6) \
                            - 0.25 * math.sin(j * 1.7 + kind)
                        t.rect(x, y, x + 0.42, y + 0.3, hot)
                        t.rect(x, y + 0.3, x + 0.42, v0 + 4.9, cell, 0.5)
                elif kind in (1, 5):
                    for j in range(4):
                        w = (5.6, 3.4, 4.6, 2.2)[(j + kind) % 4]
                        t.rect(u0 + 0.5, v0 + 1.4 + j * 0.9, u0 + 0.5 + w, v0 + 1.9 + j * 0.9,
                               accent if j == 0 else cell)
                else:
                    for j in range(6):
                        h = (2.6, 1.4, 3.2, 2.0, 2.9, 1.1)[(j + kind) % 6]
                        t.rect(u0 + 0.6 + j * 1.2, v0 + 4.8 - h, u0 + 1.4 + j * 1.2, v0 + 4.8,
                               hot if j == 2 else cell)
    return draw


DECORS = {
    "porte": porte, "hublot": hublot, "hublot_corium": hublot_corium, "corium": corium, "coulee": coulee,
    "puits": puits,
    "ecran_arret": ecran("arret"), "ecran_marche": ecran("marche"), "ecran_alarme": ecran("alarme"),
    "tableau": tableau, "tableau_au": tableau_au,
}
for _etat in P_ETATS:
    DECORS["carte_" + _etat] = carte(_etat)
    DECORS["ecrans_" + _etat] = ecrans(_etat)
# les ecrans du mur sont grands : deux fois plus de points
DECOR_RES = {name: 256 for name in DECORS if name.startswith(("carte_", "ecrans_"))}

# --------------------------------------------------------------------------------------------
# Les matieres : la couleur sous la lumiere, rangee par direction
# --------------------------------------------------------------------------------------------
#
# Une image par matiere : en travers la longitude de la normale (de -180 a 270 degres, un tour et
# un quart, pour qu'une facette a cheval sur la couture trouve sa place), de haut en bas sa
# latitude (de 90 a -90). Longitude 0 : la normale regarde le nord (devant) ; 90 : l'est.

LIGHT = (0.45, 0.75, -0.50)   # la lumiere : d'en haut, devant, a gauche (vue de face)
FILL = (-0.60, 0.15, 0.78)    # un contre-jour faible, pour que le dos ne soit pas plat
LON0, LON_SPAN = -180.0, 450.0
MAT_W, MAT_H = 512, 256

# nom : (couleur, brillant, largeur du reflet). Les aciers prennent la palette des blocs du
# reacteur a eau pressurisee de NTM NEXT (pwr_casing, pwr_block, pwr_control) : un gris d'ardoise a
# peine bleu-violet ; le beton, celui de son concrete ; la bande du socle, son concrete_ext_hazard.
# Seules les couleurs moyennes en sont lues (le releve est dans PROGRESS) : rien n'est copie.
MATIERES = {
    "cuve": ("#62626c", 0.22, 14.0),          # l'acier de cuve : le gris des pwr_casing
    "fond": ("#5a5a66", 0.26, 14.0),          # le fond de cuve, un ton plus sombre (pwr_block)
    "forge": ("#787884", 0.30, 20.0),         # les pieces forgees usinees : le clair des pwr_block
    "soudure": ("#3f3f4b", 0.10, 10.0),       # les cordons de soudure : leur sombre
    "acier": ("#a7a7ae", 0.45, 28.0),         # l'acier poli : goujons, tiges (le clair des pwr_control)
    "acier_sombre": ("#444450", 0.22, 16.0),  # l'acier brut : appuis, ecrous, cadres
    "mecanisme": ("#939399", 0.45, 28.0),     # les tubes des mecanismes de grappes (pwr_control)
    "bobine": ("#3b464f", 0.18, 12.0),        # leurs bobines : le bleu-gris des pwr_control
    "froid": ("#2f69bd", 0.30, 18.0),         # la bride des tubulures froides
    "chaud": ("#bf3a2c", 0.30, 18.0),         # celle des tubulures chaudes
    "beton": ("#7d7d7d", 0.00, 8.0),          # le beton du socle : celui de NTM
    "noir": ("#131518", 0.05, 8.0),           # l'ombre d'un alesage
    "pupitre": ("#39414b", 0.20, 14.0),       # la tole peinte du pupitre de conduite
    "jaune": ("#d6a32a", 0.25, 16.0),         # le socle de son arret d'urgence
    "tige": ("#ffffff", 0.30, 24.0),          # les tiges des grappes, dessinees par le jeu (teintees)
    "brule": ("#4d3f3b", 0.06, 8.0),          # l'acier roussi autour de la breche du fond de cuve
    "rougi": ("#8c3a1e", 0.08, 10.0),         # au bord de la breche, l'acier encore rouge
    "incandescent": ("#ff7a22", 0.10, 10.0),  # ses levres, chauffees a blanc par le corium
}

# Les couleurs de danger de NTM (concrete_ext_hazard) : la bande du socle, le cadre de la porte.
DANGER = ("#f3cc00", "#262626")

RAYURES_W, RAYURES_H = 512, 64
RAYURES_PAIRS = 12  # paires de rayures par face du socle

def unit(v):
    n = math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
    return (v[0] / n, v[1] / n, v[2] / n)


def shade_np(n):
    """La lumiere recue par des normales (tableau ... x 3) : le ciel, la lampe, le contre-jour."""
    light = np.array(unit(LIGHT))
    fill = np.array(unit(FILL))
    sky = 0.5 + 0.5 * n[..., 1]
    return 0.40 + 0.15 * sky + 0.52 * np.clip(n @ light, 0, 1) + 0.10 * np.clip(n @ fill, 0, 1)


def gloss_np(n, strength, power):
    """Le reflet de la lampe : une tache douce, tiree vers l'horizon."""
    lx, ly, lz = unit(LIGHT)
    flat = unit((lx, 0.0, lz))
    half = np.array(unit((lx + flat[0], ly, lz + flat[2])))
    return strength * np.clip(n @ half, 0, 1) ** power


def normals_grid(w, h, lat=None):
    lon = np.radians(LON0 + LON_SPAN * (np.arange(w) + 0.5) / w)
    la = np.radians(90.0 - 180.0 * (np.arange(h) + 0.5) / h) if lat is None else np.full(h, math.radians(lat))
    lo, la = np.meshgrid(lon, la)
    return np.stack([np.cos(la) * np.sin(lo), np.sin(la), -np.cos(la) * np.cos(lo)], axis=-1)


def matiere_image(name):
    color, strength, power = MATIERES[name]
    n = normals_grid(MAT_W, MAT_H)
    rgb = hexc(color)[None, None, :] * shade_np(n)[..., None] + gloss_np(n, strength, power)[..., None]
    out = np.concatenate([np.clip(rgb, 0, 1), np.ones((MAT_H, MAT_W, 1))], axis=-1)
    return Image.fromarray((out * 255 + 0.5).astype(np.uint8), "RGBA")


def rayures_image():
    """La bande de danger du socle : une rangee par face (nord, est, sud, ouest, de haut en bas),
    chacune eclairee selon sa face ; en travers la face d'un coin a l'autre, de haut en bas la bande.
    Les rayures se suivent d'une face a la suivante en tournant."""
    w, h = RAYURES_W * SS, RAYURES_H * SS
    rows = h // len(SIDES)
    u = ((np.arange(w) + 0.5) / w)[None, :]
    v = ((np.arange(rows) + 0.5) / rows)[:, None]
    slant = (COLLAR[1] - COLLAR[0]) * RAYURES_PAIRS / (2.0 * BASE_LIP)  # des rayures a 45 degres
    s = u * RAYURES_PAIRS + v * slant
    frac = s - np.floor(s)
    t = np.clip((np.abs(frac - 0.5) - 0.25) / 0.06 + 0.5, 0, 1)[..., None]
    stripes = hexc(DANGER[0])[None, None, :] * t + hexc(DANGER[1])[None, None, :] * (1 - t)
    parts = []
    for radial, _ in SIDES:
        n = np.array(radial)[None, None, :]
        parts.append(stripes * shade_np(n)[..., None] + gloss_np(n, 0.15, 14.0)[..., None])
    rgb = np.concatenate(parts, axis=0)
    rgb = np.clip(rgb, 0, 1).reshape(RAYURES_H, SS, RAYURES_W, SS, 3).mean(axis=(1, 3))
    out = np.concatenate([rgb, np.ones((RAYURES_H, RAYURES_W, 1))], axis=-1)
    return Image.fromarray((out * 255 + 0.5).astype(np.uint8), "RGBA")

def texture_images(names):
    images = {}
    for name in sorted(names):
        if name in MATIERES:
            images[name] = matiere_image(name)
        elif name == "rayures":
            images[name] = rayures_image()
        elif name in DECORS:
            t = HD(name, DECOR_RES.get(name, TEX_RES))
            DECORS[name](t)
            images[name] = t.image()
        else:
            raise SystemExit(f"texture inconnue : {name}")
    return images


# --------------------------------------------------------------------------------------------
# Le maillage
# --------------------------------------------------------------------------------------------

def vadd(a, b):
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def vsub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def vmul(a, s):
    return (a[0] * s, a[1] * s, a[2] * s)


def vdot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def vcross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def vnorm(a, fallback=(0.0, 1.0, 0.0)):
    n = math.sqrt(vdot(a, a))
    return (a[0] / n, a[1] / n, a[2] / n) if n > 1e-12 else fallback


class Face:
    """Une facette : trois ou quatre sommets (pixels, repere de la machine), vus de dehors dans le
    sens inverse des aiguilles ; une normale lissee par sommet ; sa matiere. uv : None pour une
    matiere (les uv se tirent des normales), sinon un uv par sommet (0 a 16) pour un decor ; light :
    sa lumiere propre (0 a 15)."""

    __slots__ = ("v", "n", "mat", "uv", "light")

    def __init__(self, v, n, mat, uv=None, light=0):
        self.v = v
        self.n = n
        self.mat = mat
        self.uv = uv
        self.light = light

    def centroid(self):
        k = float(len(self.v))
        return (sum(p[0] for p in self.v) / k, sum(p[1] for p in self.v) / k, sum(p[2] for p in self.v) / k)


def add_face(out, v, n, mat, uv=None, light=0):
    """Ajoute une facette, retournee s'il le faut pour que sa face visible soit celle de ses normales."""
    v = list(v)
    n = list(n)
    uv = list(uv) if uv is not None else None
    g = vcross(vsub(v[1], v[0]), vsub(v[2], v[0]))
    if len(v) == 4:
        g = vadd(g, vcross(vsub(v[2], v[0]), vsub(v[3], v[0])))
    avg = (sum(q[0] for q in n), sum(q[1] for q in n), sum(q[2] for q in n))
    if vdot(g, avg) < 0.0:
        v.reverse()
        n.reverse()
        if uv is not None:
            uv.reverse()
    out.append(Face(v, n, mat, uv, light))


def frame(axis):
    """Deux vecteurs u, v perpendiculaires a l'axe, avec u x v = axe."""
    a = vnorm(axis)
    helper = (0.0, 0.0, 1.0) if abs(a[2]) < 0.9 else (1.0, 0.0, 0.0)
    u = vnorm(vsub(helper, vmul(a, vdot(helper, a))))
    return a, u, vcross(a, u)


def lathe(out, profile, n, mat, origin, axis=(0.0, 1.0, 0.0), phase=0.0, smooth=40.0, split=True, uv=None,
          light=0):
    """Une surface de revolution autour d'un axe passant par origin.

    profile : des points (r, t) ou (r, t, matiere) ; r le rayon, t la cote le long de l'axe ; une
    matiere vaut a partir de son point. Le profil se parcourt la matiere a main gauche : de bas en
    haut pour un dehors, de haut en bas pour un alesage ; r = 0 ferme un bout. Deux segments qui font
    moins de {@code smooth} degres sont lisses l'un dans l'autre, sinon l'arete est vive. split : coupe
    les segments aux limites des cases le long de l'axe. uv : None (matiere), ou une fonction
    (point, r, t, angle) -> (u, v) pour un decor.
    """
    a, u, w = frame(axis)
    base = vdot(origin, a)
    pts = []
    mats = []
    current = mat
    for p in profile:
        if len(p) > 2:
            current = p[2]
        if pts and abs(p[0] - pts[-1][0]) < 1e-9 and abs(p[1] - pts[-1][1]) < 1e-9:
            mats[-1] = current
            continue
        pts.append((float(p[0]), float(p[1])))
        mats.append(current)
    segs = []
    for k in range(len(pts) - 1):
        dr, dt = pts[k + 1][0] - pts[k][0], pts[k + 1][1] - pts[k][1]
        length = math.hypot(dr, dt)
        segs.append((dt / length, -dr / length))
    limit = math.cos(math.radians(smooth))
    starts = list(segs)
    ends = list(segs)
    for k in range(1, len(segs)):
        p, q = segs[k - 1], segs[k]
        if p[0] * q[0] + p[1] * q[1] >= limit:
            s = (p[0] + q[0], p[1] + q[1])
            length = math.hypot(s[0], s[1])
            ends[k - 1] = starts[k] = (s[0] / length, s[1] / length)
    # un pole lisse : la normale y suit l'axe
    if pts[0][0] < 1e-9 and abs(segs[0][1]) >= limit:
        starts[0] = (0.0, 1.0 if segs[0][1] > 0 else -1.0)
    if pts[-1][0] < 1e-9 and abs(segs[-1][1]) >= limit:
        ends[-1] = (0.0, 1.0 if segs[-1][1] > 0 else -1.0)

    def point(r, t, ang):
        c, s = math.cos(ang), math.sin(ang)
        return (origin[0] + a[0] * t + (u[0] * c + w[0] * s) * r,
                origin[1] + a[1] * t + (u[1] * c + w[1] * s) * r,
                origin[2] + a[2] * t + (u[2] * c + w[2] * s) * r)

    def normal(nr, nt, ang):
        c, s = math.cos(ang), math.sin(ang)
        return vnorm((a[0] * nt + (u[0] * c + w[0] * s) * nr,
                      a[1] * nt + (u[1] * c + w[1] * s) * nr,
                      a[2] * nt + (u[2] * c + w[2] * s) * nr))

    for k, seg in enumerate(segs):
        (r0, t0), (r1, t1) = pts[k], pts[k + 1]
        cuts = [0.0, 1.0]
        if split and abs(t1 - t0) > 1e-9:
            lo, hi = sorted((base + t0, base + t1))
            edge = math.floor(lo / 16.0) * 16.0 + 16.0
            while edge < hi - 1e-6:
                if edge > lo + 1e-6:
                    cuts.append((edge - base - t0) / (t1 - t0))
                edge += 16.0
            cuts.sort()
        for c0, c1 in zip(cuts, cuts[1:]):
            ra, ta = r0 + (r1 - r0) * c0, t0 + (t1 - t0) * c0
            rb, tb = r0 + (r1 - r0) * c1, t0 + (t1 - t0) * c1
            na = (starts[k][0] + (ends[k][0] - starts[k][0]) * c0, starts[k][1] + (ends[k][1] - starts[k][1]) * c0)
            nb = (starts[k][0] + (ends[k][0] - starts[k][0]) * c1, starts[k][1] + (ends[k][1] - starts[k][1]) * c1)
            for j in range(n):
                a0 = phase + 2.0 * math.pi * j / n
                a1 = phase + 2.0 * math.pi * (j + 1) / n
                am = (a0 + a1) / 2.0
                if ra < 1e-9 and rb < 1e-9:
                    continue
                if ra < 1e-9:
                    corners = [(ra, ta, am, na), (rb, tb, a1, nb), (rb, tb, a0, nb)]
                elif rb < 1e-9:
                    corners = [(ra, ta, a0, na), (ra, ta, a1, na), (rb, tb, am, nb)]
                else:
                    corners = [(ra, ta, a0, na), (ra, ta, a1, na), (rb, tb, a1, nb), (rb, tb, a0, nb)]
                vs = [point(r, t, ang) for r, t, ang, _ in corners]
                ns = [normal(nn[0], nn[1], ang) for _, _, ang, nn in corners]
                uvs = [uv(vs[i], corners[i][0], corners[i][1], corners[i][2]) for i in range(len(vs))] \
                    if uv else None
                add_face(out, vs, ns, mats[k], uvs, light)


def panel(out, corners, tex, uv, normal, light=0):
    """Un decor plat : quatre coins dans l'ordre haut-gauche, haut-droite, bas-droite, bas-gauche (vu
    de face), et le rectangle (u0, v0, u1, v1) de sa texture."""
    u0, v0, u1, v1 = uv
    add_face(out, corners, [normal] * 4, tex, [(u0, v0), (u1, v0), (u1, v1), (u0, v1)], light)


def slab_box(out, x0, y0, z0, x1, y1, z1, mat, skip=()):
    """Une boite a faces plates, d'une matiere (skip : les faces a ne pas faire)."""
    quads = {
        "north": ([(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)], (0.0, 0.0, -1.0)),
        "south": ([(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)], (0.0, 0.0, 1.0)),
        "west": ([(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)], (-1.0, 0.0, 0.0)),
        "east": ([(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)], (1.0, 0.0, 0.0)),
        "up": ([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], (0.0, 1.0, 0.0)),
        "down": ([(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)], (0.0, -1.0, 0.0)),
    }
    for name, (corners, normal) in quads.items():
        if name not in skip:
            add_face(out, corners, [normal] * 4, mat)


def grid_cuts(lo, hi):
    """Les limites de cases strictement entre lo et hi."""
    found = []
    k = math.floor(lo / 16.0) + 1
    while k * 16.0 < hi - 1e-6:
        if k * 16.0 > lo + 1e-6:
            found.append(k * 16.0)
        k += 1
    return found


def clip_half(poly, axis, limit, keep_low):
    """Un polygone coupe par une droite : ce qui reste du cote demande (Sutherland-Hodgman)."""
    out = []
    for i, p in enumerate(poly):
        q = poly[(i + 1) % len(poly)]
        inside_p = p[axis] <= limit + 1e-9 if keep_low else p[axis] >= limit - 1e-9
        inside_q = q[axis] <= limit + 1e-9 if keep_low else q[axis] >= limit - 1e-9
        if inside_p:
            out.append(p)
        if inside_p != inside_q:
            t = (limit - p[axis]) / (q[axis] - p[axis])
            out.append((p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t))
    return out


def add_split(out, corners, normal, mat, uv=None, light=0):
    """Un rectangle plat (ses quatre coins dans l'ordre, les uv de meme), coupe aux limites des
    cases. Ses deux cotes ne doivent pas avancer le long d'un meme axe."""
    c0, c1, _, c3 = corners
    es, et = vsub(c1, c0), vsub(c3, c0)

    def cuts(edge):
        found = {0.0, 1.0}
        for axis in range(3):
            if abs(edge[axis]) < 1e-9:
                continue
            for limit in grid_cuts(min(c0[axis], c0[axis] + edge[axis]), max(c0[axis], c0[axis] + edge[axis])):
                found.add((limit - c0[axis]) / edge[axis])
        return sorted(found)

    if any(abs(es[axis]) > 1e-9 and abs(et[axis]) > 1e-9 for axis in range(3)):
        raise SystemExit("add_split : un rectangle de travers")

    def point(a, b):
        return vadd(c0, vadd(vmul(es, a), vmul(et, b)))

    def tex(a, b):
        top = (uv[0][0] + (uv[1][0] - uv[0][0]) * a, uv[0][1] + (uv[1][1] - uv[0][1]) * a)
        low = (uv[3][0] + (uv[2][0] - uv[3][0]) * a, uv[3][1] + (uv[2][1] - uv[3][1]) * a)
        return (top[0] + (low[0] - top[0]) * b, top[1] + (low[1] - top[1]) * b)

    sa, ta = cuts(es), cuts(et)
    for a0, a1 in zip(sa, sa[1:]):
        for b0, b1 in zip(ta, ta[1:]):
            quad = ((a0, b0), (a1, b0), (a1, b1), (a0, b1))
            add_face(out, [point(a, b) for a, b in quad], [normal] * 4, mat,
                     [tex(a, b) for a, b in quad] if uv is not None else None, light)


def box_split(out, x0, y0, z0, x1, y1, z1, mat, skip=()):
    """Une boite a faces plates, coupee aux limites des cases (skip : les faces a ne pas faire)."""
    quads = {
        "north": ([(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)], (0.0, 0.0, -1.0)),
        "south": ([(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)], (0.0, 0.0, 1.0)),
        "west": ([(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)], (-1.0, 0.0, 0.0)),
        "east": ([(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)], (1.0, 0.0, 0.0)),
        "up": ([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], (0.0, 1.0, 0.0)),
        "down": ([(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)], (0.0, -1.0, 0.0)),
    }
    for name, (corners, normal) in quads.items():
        if name not in skip:
            add_split(out, corners, normal, mat)


def lonlat(n):
    """La longitude (None au pole) et la latitude d'une normale, en degres."""
    lat = math.degrees(math.asin(max(-1.0, min(1.0, n[1]))))
    if math.hypot(n[0], n[2]) < 1e-4:
        return None, lat
    return math.degrees(math.atan2(n[0], -n[2])), lat


def face_uv(face):
    """Les uv d'une facette, de 0 a 1, v vers le bas : ceux de son decor, ou le point de chaque
    normale dans l'image de sa matiere. Les longitudes d'une facette se suivent sans sauter la couture."""
    if face.uv is not None:
        return [(p[0] / 16.0, p[1] / 16.0) for p in face.uv]
    pairs = [lonlat(n) for n in face.n]
    known = [lon for lon, _ in pairs if lon is not None]
    if not known:
        lons = [0.0] * len(pairs)
    else:
        ref = known[0]
        fixed = []
        for lon in known:
            while lon - ref > 180.0:
                lon -= 360.0
            while lon - ref < -180.0:
                lon += 360.0
            fixed.append(lon)
        mean = sum(fixed) / len(fixed)
        it = iter(fixed)
        lons = [next(it) if lon is not None else mean for lon, _ in pairs]
        if min(lons) < LON0:
            lons = [lon + 360.0 for lon in lons]
        elif max(lons) > LON0 + LON_SPAN:
            lons = [lon - 360.0 for lon in lons]
    uvs = [((lon - LON0) / LON_SPAN, (90.0 - lat) / 180.0) for lon, (_, lat) in zip(lons, pairs)]
    if all(abs(p[0] - uvs[0][0]) < 1e-7 and abs(p[1] - uvs[0][1]) < 1e-7 for p in uvs):
        # une face plate : un seul point de l'image ; un rien d'etendue, pour qu'elle garde une aire
        e = 0.25 / MAT_W
        spread = ((-e, -e), (e, -e), (e, e), (-e, e))
        uvs = [(min(1.0, max(0.0, p[0] + spread[i][0])), min(1.0, max(0.0, p[1] + spread[i][1])))
               for i, p in enumerate(uvs)]
    return uvs


# --------------------------------------------------------------------------------------------
# Le reacteur
# --------------------------------------------------------------------------------------------

BASE_HALF = 38.5      # le socle : un bloc carre de beton, de 77 pixels de cote
BASE_LIP = 39.25      # sa plinthe et sa bande de danger, un rien en saillie
BASE_TOP = 26
COLLAR = (19.5, 24.5)  # la bande de danger, jaune et noire
BASE_EDGE = 37.0      # le rebord d'acier de la dalle, tout autour
PIT_R = 21            # l'ouverture du puits, sous le fond de cuve
PIT_FLOOR = 21
LEG_RHO = 31.5        # les quatre colonnes d'appui, sur les diagonales
LEG_R = 3.0
GIRDLE = (64, 70)     # la ceinture d'appui, au pied de la virole
SHELL_R = 30          # la virole
DOME_C = 64           # l'equateur du fond de cuve (le fond descend jusqu'a 34)
SEAMS = (88, 112)     # les soudures circonferentielles de la virole
SHELL_TOP = 136
BELT_R = 33           # la virole porte-tubulures, plus epaisse
BELT_Y = (141, 164)
FLANGE_R = 37         # les brides de la cuve et du couvercle
FLANGE_JOINT = 176    # leur joint
FLANGE_TOP = 186
STUDS = 44            # les goujons du couvercle
STUD_RHO = 33.6
HEAD_R = 31           # le couvercle : une calotte de rayon 31, bombee de 19
HEAD_RISE = 19
HEAD_SPHERE = (HEAD_R * HEAD_R + HEAD_RISE * HEAD_RISE) / (2.0 * HEAD_RISE)
HEAD_CENTER = FLANGE_TOP + HEAD_RISE - HEAD_SPHERE
CRDM_PITCH = 2.7      # le pas des mecanismes : celui des assemblages
CRDM_COILS = (207.5, 217.5)
CRDM_TOP = 226.0      # le bouchon des mecanismes : leurs tiges en sortent (le jeu les dessine)
ROD_TRAVEL = 12.0     # la course d'une tige au-dessus de son bouchon, grappe sortie : 238, sous le haut
NOZZLE_Y = 152        # l'axe des tubulures : leur bride tient dans la dixieme rangee de cases
NOZZLE_OFF = 16       # deux tubulures par face, a 16 pixels de part et d'autre du milieu
PORTHOLES = ((24.0, 13.0), (56.0, 13.0))  # les hublots du recuperateur, sous les tubulures de devant
PORTHOLE_R = 5.6
PORTHOLE_Z = 0.6       # la vitre, en saillie de la face du socle (z = 1,5)

# Les huit tubulures, deux par face, froide puis chaude en tournant (vu de dessus) : les froides
# prennent l'eau alimentaire, les chaudes rendent la vapeur dense (voir EprPorts).
NOZZLES = (("north", CX + NOZZLE_OFF, "froid"), ("north", CX - NOZZLE_OFF, "chaud"),
           ("west", CZ - NOZZLE_OFF, "froid"), ("west", CZ + NOZZLE_OFF, "chaud"),
           ("south", CX - NOZZLE_OFF, "froid"), ("south", CX + NOZZLE_OFF, "chaud"),
           ("east", CZ + NOZZLE_OFF, "froid"), ("east", CZ - NOZZLE_OFF, "chaud"))

# Les rangees du coeur : 241 assemblages en 17 rangees (comme EprScreen.ROWS).
CORE_ROWS = (7, 11, 13, 15, 15, 17, 17, 17, 17, 17, 17, 17, 15, 15, 13, 11, 7)
AXIS = (CX, 0.0, CZ)


def rod_cells():
    """Les 89 grappes de commande, en (rangee, colonne) comptees du centre (-8 a 8) : une case sur
    deux dans les deux sens (61), plus 28 cases impaires pres du centre. Le meme rangement que
    EprRods, qui le verifie contre EprShapes.RODS."""
    cells = []
    for i in range(-8, 9):
        half = (CORE_ROWS[i + 8] - 1) // 2
        for j in range(-half, half + 1):
            even = i % 2 == 0 and j % 2 == 0
            odd = (abs(i), abs(j)) in ((1, 1), (1, 3), (3, 1), (3, 3), (1, 5), (5, 1), (5, 5))
            if even or odd:
                cells.append((i, j))
    return cells


RODS = rod_cells()


def arc(cx, cy, radius, a0, a1, steps):
    """Des points (r, t) sur un arc de cercle du profil, de l'angle a0 a a1 (degres, 0 vers r)."""
    return [(cx + radius * math.cos(math.radians(a0 + (a1 - a0) * k / steps)),
             cy + radius * math.sin(math.radians(a0 + (a1 - a0) * k / steps))) for k in range(steps + 1)]


def head_height(rho):
    """La hauteur du couvercle a la distance rho de l'axe."""
    return HEAD_CENTER + math.sqrt(max(0.0, HEAD_SPHERE * HEAD_SPHERE - rho * rho))


def clip_poly(poly, axis, limit, keep_low):
    """Un polygone de points (x, y, z, ...) coupe par le plan axe = limit : ce qui reste du cote
    demande. Les coordonnees en plus (les uv) suivent."""
    out = []
    for i, p in enumerate(poly):
        q = poly[(i + 1) % len(poly)]
        inside_p = p[axis] <= limit + 1e-9 if keep_low else p[axis] >= limit - 1e-9
        inside_q = q[axis] <= limit + 1e-9 if keep_low else q[axis] >= limit - 1e-9
        if inside_p:
            out.append(p)
        if inside_p != inside_q:
            t = (limit - p[axis]) / (q[axis] - p[axis])
            out.append(tuple(a + (b - a) * t for a, b in zip(p, q)))
    return out


def add_poly_split(out, poly, normal, mat, uv=None, light=0):
    """Un polygone plat et convexe (ses coins dans l'ordre, un uv par coin ou None), coupe aux
    limites des cases, pose en quadrilateres (un triangle au bout s'il le faut)."""
    pieces = [[tuple(p) + (tuple(uv[i]) if uv is not None else ()) for i, p in enumerate(poly)]]
    for axis in range(3):
        cut_pieces = []
        for piece in pieces:
            rest = piece
            for limit in grid_cuts(min(p[axis] for p in piece), max(p[axis] for p in piece)):
                low = clip_poly(rest, axis, limit, True)
                rest = clip_poly(rest, axis, limit, False)
                if len(low) >= 3:
                    cut_pieces.append(low)
            if len(rest) >= 3:
                cut_pieces.append(rest)
        pieces = cut_pieces
    for piece in pieces:
        pts = []
        for p in piece:
            if not pts or max(abs(p[i] - pts[-1][i]) for i in range(3)) > 1e-7:
                pts.append(p)
        if len(pts) > 1 and max(abs(pts[0][i] - pts[-1][i]) for i in range(3)) <= 1e-7:
            pts.pop()
        # les coins alignes ne servent a rien
        kept = []
        for i, p in enumerate(pts):
            a, c = pts[i - 1], pts[(i + 1) % len(pts)]
            turn = vcross(vsub(p[:3], a[:3]), vsub(c[:3], p[:3]))
            if abs(turn[0]) + abs(turn[1]) + abs(turn[2]) > 1e-9:
                kept.append(p)
        if len(kept) < 3:
            continue
        k = 1
        while k < len(kept) - 1:
            group = [kept[0]] + kept[k:k + 3] if k + 2 < len(kept) else [kept[0], kept[k], kept[k + 1]]
            k += len(group) - 2
            add_face(out, [p[:3] for p in group], [normal] * len(group), mat,
                     [p[3:5] for p in group] if uv is not None else None, light)


# Les quatre faces d'un bloc carre, en tournant (vu de dessus) : nord, est, sud, ouest ; pour
# chacune, sa normale et le sens ou on la parcourt (d'un coin au suivant).
SIDES = (((0.0, 0.0, -1.0), (1.0, 0.0, 0.0)), ((1.0, 0.0, 0.0), (0.0, 0.0, 1.0)),
         ((0.0, 0.0, 1.0), (-1.0, 0.0, 0.0)), ((-1.0, 0.0, 0.0), (0.0, 0.0, -1.0)))


def square_lathe(out, profile, mat, uv=None):
    """Comme lathe, mais carre : un profil de points (d, y) ou (d, y, matiere), d le demi-cote, tire
    sur les quatre faces d'un bloc centre sur l'axe de la cuve ; il se parcourt de meme (la matiere a
    main gauche). Aretes vives partout, tout est coupe aux limites des cases. uv : pour un decor, une
    fonction (face, s, y) -> (u, v), s allant de -1 a 1 d'un coin de la face a l'autre."""
    pts, mats = [], []
    current = mat
    for p in profile:
        if len(p) > 2:
            current = p[2]
        pts.append((float(p[0]), float(p[1])))
        mats.append(current)
    for k in range(len(pts) - 1):
        (d0, y0), (d1, y1) = pts[k], pts[k + 1]
        length = math.hypot(d1 - d0, y1 - y0)
        nr, ny = (y1 - y0) / length, -(d1 - d0) / length
        for side, (radial, tangent) in enumerate(SIDES):
            def corner(d, y, s):
                return (CX + (radial[0] + tangent[0] * s) * d, y, CZ + (radial[2] + tangent[2] * s) * d)

            ends = ((d0, y0, -1.0), (d0, y0, 1.0), (d1, y1, 1.0), (d1, y1, -1.0))
            tex = [uv(side, e[2], e[1]) for e in ends] if mats[k] not in MATIERES else None
            add_poly_split(out, [corner(*e) for e in ends], (radial[0] * nr, ny, radial[2] * nr), mats[k], tex)


def square_ring(out, y, d, r, n, mat):
    """Le dessus d'un bloc carre (demi-cote d) perce d'un trou rond (rayon r), en n secteurs (n
    multiple de 8 : les coins tombent entre deux secteurs). Les points du cercle sont ceux de lathe."""
    def on_square(ang):
        c, s = math.cos(ang), math.sin(ang)
        k = d / max(abs(c), abs(s))
        return (CX + k * s, y, CZ + k * c)

    for j in range(n):
        a0, a1 = 2.0 * math.pi * j / n, 2.0 * math.pi * (j + 1) / n
        add_poly_split(out, [(CX + r * math.sin(a0), y, CZ + r * math.cos(a0)), on_square(a0), on_square(a1),
                             (CX + r * math.sin(a1), y, CZ + r * math.cos(a1))], (0.0, 1.0, 0.0), mat)


def band_uv(side, s, y):
    """La place d'un point de la bande de danger dans son image : la rangee de sa face, un rien en
    retrait de ses bords (le filtrage n'y prend pas la rangee voisine)."""
    v = (COLLAR[1] - y) / (COLLAR[1] - COLLAR[0])
    return (8.0 + 8.0 * s, 4.0 * side + 0.125 + 3.75 * v)


def pit(out, n):
    """Le socle carre et le puits de cuve : la plinthe, le bloc de beton, la bande de danger, le
    rebord d'acier, la dalle, l'ouverture ronde et son fond."""
    n = 8 * math.ceil(n / 8)
    square_lathe(out, [(BASE_LIP, 0.0, "beton"), (BASE_LIP, 2.5), (BASE_HALF, 3.25), (BASE_HALF, COLLAR[0] - 0.75),
                       (BASE_LIP, COLLAR[0], "rayures"), (BASE_LIP, COLLAR[1], "acier_sombre"),
                       (BASE_LIP - 0.5, BASE_TOP), (BASE_EDGE, BASE_TOP)], "beton", uv=band_uv)
    square_ring(out, BASE_TOP, BASE_EDGE, PIT_R + 1.6, n, "beton")
    lathe(out, [(PIT_R + 1.6, BASE_TOP, "acier_sombre"), (PIT_R, BASE_TOP), (PIT_R, PIT_FLOOR)], n, "acier_sombre",
          AXIS)

    def floor(point, r, t, ang):
        return (8.0 + (point[0] - CX) * 8.0 / PIT_R, 8.0 + (point[2] - CZ) * 8.0 / PIT_R)

    lathe(out, [(PIT_R, PIT_FLOOR), (0.0, PIT_FLOOR)], n, "puits", AXIS, uv=floor)

def supports(out, n):
    """Quatre colonnes sur les diagonales et la ceinture d'appui au pied de la virole."""
    for k in range(4):
        ang = math.radians(45.0 + 90.0 * k)
        foot = (CX + LEG_RHO * math.cos(ang), 0.0, CZ + LEG_RHO * math.sin(ang))
        lathe(out, [(LEG_R + 2.0, BASE_TOP), (LEG_R + 2.0, BASE_TOP + 1.5), (LEG_R, BASE_TOP + 3.0),
                    (LEG_R, GIRDLE[0] - 3.0), (LEG_R + 1.5, GIRDLE[0] + 0.5)], max(8, n // 4), "acier_sombre", foot)
    lathe(out, [(SHELL_R - 0.5, GIRDLE[0] - 2.5), (LEG_RHO + LEG_R + 0.5, GIRDLE[0]),
                (LEG_RHO + LEG_R + 0.5, GIRDLE[1] - 1.0), (LEG_RHO + LEG_R - 0.5, GIRDLE[1]),
                (SHELL_R - 0.5, GIRDLE[1])], n, "acier_sombre", AXIS)


def vessel(out, n, dome_steps=12, broken=False):
    """Le fond hemispherique, la virole et ses soudures, la virole porte-tubulures, les brides et
    leur joint, le couvercle bombe : un seul profil, de pole a pole. broken : le fond est perce
    (broken_dome), le profil part de l'equateur."""
    if broken:
        # le dernier rang du fond reste au profil : la virole s'y raccorde comme sur la cuve entiere
        broken_dome(out, n, dome_steps)
        last = arc(0.0, DOME_C, SHELL_R, -90.0, 0.0, dome_steps)[dome_steps - 1]
        profile = [(last[0], last[1], "fond"), (SHELL_R, DOME_C, "cuve")]
    else:
        profile = [(p[0], p[1], "fond") for p in arc(0.0, DOME_C, SHELL_R, -90.0, 0.0, dome_steps)]
        profile[0] = (0.0, DOME_C - SHELL_R, "fond")
        profile.append((SHELL_R, DOME_C, "cuve"))
    for seam in SEAMS:
        profile += [(SHELL_R, seam - 1.0, "soudure"), (SHELL_R + 0.45, seam - 0.5), (SHELL_R + 0.45, seam + 0.5),
                    (SHELL_R, seam + 1.0, "cuve")]
    profile += [(SHELL_R, SHELL_TOP), (BELT_R, BELT_Y[0]), (BELT_R, BELT_Y[1], "forge"),
                (FLANGE_R - 1.0, BELT_Y[1] + 1.5), (FLANGE_R, BELT_Y[1] + 2.5),
                (FLANGE_R, FLANGE_JOINT - 1.0, "acier_sombre"), (FLANGE_R - 0.8, FLANGE_JOINT - 0.7),
                (FLANGE_R - 0.8, FLANGE_JOINT + 0.7), (FLANGE_R, FLANGE_JOINT + 1.0, "forge"),
                (FLANGE_R, FLANGE_TOP - 1.0), (FLANGE_R - 1.0, FLANGE_TOP), (HEAD_R, FLANGE_TOP, "cuve")]
    rim = math.degrees(math.asin(HEAD_R / HEAD_SPHERE))
    cap = arc(0.0, HEAD_CENTER, HEAD_SPHERE, 90.0 - rim, 90.0, dome_steps - 2)
    cap[-1] = (0.0, HEAD_CENTER + HEAD_SPHERE)
    profile += cap[1:]
    lathe(out, profile, n, "cuve", AXIS)


SHELL_T = 1.5          # l'epaisseur de la cuve, qu'on ne voit qu'a la breche
CEILING_Y = DOME_C - 0.2  # au-dessus de la breche, le bain de corium reste dans la cuve
PETALS = ((3, 5.5), (12, 6.5), (21, 4.5), (30, 6.0), (40, 5.0))  # les lambeaux : secteur de depart, longueur
CRACK_ANGLES = (0.6, 2.75, 4.45)  # les dechirures qui remontent le fond (radians, comme lathe : x = sin, z = cos)


def hole_steps(n, steps):
    """La breche du fond, secteur par secteur : le nombre de pas de l'arc (depuis le pole) qui ont
    fondu. Un trou dechiquete d'une trentaine de degres autour du pole, et trois dechirures qui
    remontent le long de la cuve."""
    out = []
    for j in range(n):
        theta = 2.0 * math.pi * (j + 0.5) / n
        psi = 28.0 + 5.0 * math.sin(3.0 * theta + 0.7) + 3.5 * math.sin(5.0 * theta + 2.1) \
            + 2.5 * math.sin(11.0 * theta + 0.4)
        for crack in CRACK_ANGLES:
            gap = abs((theta - crack + math.pi) % (2.0 * math.pi) - math.pi)
            psi += 24.0 * max(0.0, 1.0 - gap / 0.12)
        out.append(max(2, min(steps - 2, int(round(psi / (90.0 / steps))))))
    return out


def broken_dome(out, n, steps):
    """Le fond de cuve perce par le corium : ce qui reste du fond (roussi au bord de la breche), les
    levres et les flancs des dechirures, chauffes a blanc, l'interieur qui luit, le bain de corium
    au-dessus, et des lambeaux d'acier arraches qui pendent."""
    holes = hole_steps(n, steps)
    inner = SHELL_R - SHELL_T

    def lat(k):
        return math.radians(-90.0 + 90.0 * k / steps)

    def ang(j):
        return 2.0 * math.pi * j / n

    def radial(phi, a):
        return (math.cos(phi) * math.sin(a), math.sin(phi), math.cos(phi) * math.cos(a))

    def point(r, phi, a):
        u = radial(phi, a)
        return (CX + r * u[0], DOME_C + r * u[1], CZ + r * u[2])

    def meridian(phi, a):
        """La tangente au meridien, vers l'equateur."""
        return (-math.sin(phi) * math.sin(a), math.cos(phi), -math.sin(phi) * math.cos(a))

    def planar(p):
        return (8.0 + (p[0] - CX) * 8.0 / SHELL_R, 8.0 + (p[2] - CZ) * 8.0 / SHELL_R)

    for j in range(n):
        a0, a1 = ang(j), ang(j + 1)
        h = holes[j]
        for k in range(h, steps):
            p0, p1 = lat(k), lat(k + 1)
            corners = [(p0, a0), (p0, a1), (p1, a1), (p1, a0)]
            # dehors : l'acier du fond, rouge puis roussi au bord de la breche (le dernier rang est celui
            # du profil)
            if k < steps - 1:
                add_face(out, [point(SHELL_R, f, a) for f, a in corners], [radial(f, a) for f, a in corners],
                         "rougi" if k == h else "brule" if k == h + 1 else "fond", light=8 if k == h else 0)
            # dedans : la paroi qui luit
            vs = [point(inner, f, a) for f, a in corners]
            add_face(out, vs, [vmul(radial(f, a), -1.0) for f, a in corners], "corium", [planar(v) for v in vs],
                     light=12)
        # la levre de la breche
        ph = lat(h)
        down = vmul(meridian(ph, (a0 + a1) / 2.0), -1.0)
        add_face(out, [point(SHELL_R, ph, a0), point(SHELL_R, ph, a1), point(inner, ph, a1), point(inner, ph, a0)],
                 [down] * 4, "incandescent", light=15)
        # le flanc d'une dechirure, entre ce secteur et le suivant
        nxt = holes[(j + 1) % n]
        if nxt != h:
            lo, hi = min(h, nxt), max(h, nxt)
            side = (math.cos(a1), 0.0, -math.sin(a1))
            facing = side if h < nxt else vmul(side, -1.0)
            for k in range(lo, hi):
                add_face(out, [point(SHELL_R, lat(k), a1), point(SHELL_R, lat(k + 1), a1),
                               point(inner, lat(k + 1), a1), point(inner, lat(k), a1)], [facing] * 4,
                         "incandescent", light=15)
    # le bain de corium, au-dessus de la breche
    lathe(out, [(0.0, CEILING_Y), (inner, CEILING_Y)], n, "corium", AXIS, light=15, split=False,
          uv=lambda pt, r, t, a: planar(pt))
    # les lambeaux arraches : trois secteurs chacun, qui pendent vers le puits
    for start, length in PETALS:
        if n != 48:
            break
        for j in range(start, start + 3):
            a0, a1 = ang(j), ang(j + 1)
            ph = lat(holes[j])
            mid = (a0 + a1) / 2.0
            out_dir = (math.sin(mid), 0.0, math.cos(mid))
            reach = length * (1.0 - 0.25 * abs(j - start - 1))
            drop = vmul(vnorm(vadd((0.0, -1.0, 0.0), vmul(out_dir, 0.35))), reach)
            top = [point(SHELL_R - SHELL_T / 2.0, ph, a0), point(SHELL_R - SHELL_T / 2.0, ph, a1)]
            tip = [vadd(top[1], vmul(drop, 0.9)), vadd(top[0], drop)]
            normal = vnorm(vcross(vsub(top[1], top[0]), drop))
            if vdot(normal, out_dir) < 0.0:
                normal = vmul(normal, -1.0)
            quad = [top[0], top[1], tip[0], tip[1]]
            add_face(out, quad, [normal] * 4, "rougi", light=8)
            add_face(out, quad, [vmul(normal, -1.0)] * 4, "incandescent", light=12)


def studs(out):
    """La couronne de goujons : un ecrou a six pans et le bout du goujon."""
    for k in range(STUDS):
        ang = 2.0 * math.pi * (k + 0.5) / STUDS
        foot = (CX + STUD_RHO * math.cos(ang), 0.0, CZ + STUD_RHO * math.sin(ang))
        lathe(out, [(1.3, FLANGE_TOP, "acier_sombre"), (1.3, FLANGE_TOP + 2.2), (0.75, FLANGE_TOP + 2.2, "acier"),
                    (0.75, FLANGE_TOP + 3.8), (0.0, FLANGE_TOP + 3.8)], 6, "acier_sombre", foot, phase=ang,
              split=False)


def lugs(out):
    """Quatre oreilles de levage, sur les diagonales du couvercle."""
    for k in range(4):
        ang = math.radians(45.0 + 90.0 * k)
        rho = 25.5
        radial = (math.cos(ang), 0.0, math.sin(ang))
        tangent = (-math.sin(ang), 0.0, math.cos(ang))
        center = vadd((CX + rho * radial[0], head_height(rho) + 1.2, CZ + rho * radial[2]), vmul(tangent, -0.9))
        lathe(out, [(0.0, 0.0), (2.9, 0.0), (2.9, 1.8), (0.0, 1.8)], 12, "forge", center, axis=tangent,
              split=False)


def crdms(out, tubes=None, n=6):
    """La foret des mecanismes de grappes, un par grappe du coeur : l'adaptateur soude au couvercle,
    le tube, les bobines (toutes a la meme hauteur), le tube de course et son bouchon. Les tiges qui
    en sortent, et montent ou descendent avec leur grappe, sont dessinees par le jeu (EprRenderer)."""
    for i, j in (RODS if tubes is None else tubes):
        x, z = CX + j * CRDM_PITCH, CZ + i * CRDM_PITCH
        ys = head_height(math.hypot(x - CX, z - CZ))
        lathe(out, [(1.05, ys - 1.0, "forge"), (1.05, ys + 3.0), (0.7, ys + 3.0, "mecanisme"),
                    (0.7, CRDM_COILS[0]), (1.15, CRDM_COILS[0], "bobine"), (1.15, CRDM_COILS[1]),
                    (0.7, CRDM_COILS[1], "mecanisme"), (0.7, CRDM_TOP - 2.5), (0.95, CRDM_TOP - 2.5, "acier_sombre"),
                    (0.95, CRDM_TOP), (0.0, CRDM_TOP)], n, "mecanisme", (x, 0.0, z), phase=math.pi / n,
              split=False)


def nozzle_frame(face, along):
    """L'origine (le centre de la bride, sur la face de la machine) et l'axe (vers la cuve) d'une tubulure."""
    if face == "north":
        return (along, NOZZLE_Y, 0.0), (0.0, 0.0, 1.0)
    if face == "south":
        return (along, NOZZLE_Y, D), (0.0, 0.0, -1.0)
    if face == "west":
        return (0.0, NOZZLE_Y, along), (1.0, 0.0, 0.0)
    return (W, NOZZLE_Y, along), (-1.0, 0.0, 0.0)


def nozzles(out, n=20):
    """Les huit tubulures : l'alesage dans l'ombre, la bride peinte (bleue ou rouge) ou se branche le
    tuyau, le tube forge, et son conge contre la virole."""
    for face, along, color in NOZZLES:
        origin, axis = nozzle_frame(face, along)
        profile = [(0.0, 1.6, "noir"), (4.4, 1.6), (4.4, 0.0, color), (7.5, 0.0), (8.0, 0.5), (8.0, 3.0),
                   (6.4, 3.0, "forge"), (6.4, 6.5)]
        profile += arc(10.4, 6.5, 4.0, 180.0, 140.0, 4)[1:]
        profile += [(7.4, 24.0)]
        lathe(out, profile, n, "forge", origin, axis=axis, split=False)


def door(out):
    """La porte du sas : un cadre d'acier en saillie du socle, la porte peinte sur sa face."""
    x0, x1 = CONTROLLER[0] * 16.0, CONTROLLER[0] * 16.0 + 16.0
    z = 0.5
    slab_box(out, x0 - 1.0, 0.0, z, x1 + 1.0, 17.0, 4.5, "acier_sombre", skip=("down", "south"))
    panel(out, [(x1, 16.0, z - 0.05), (x0, 16.0, z - 0.05), (x0, 0.0, z - 0.05), (x1, 0.0, z - 0.05)], "porte",
          (0.0, 0.0, 16.0, 16.0), (0.0, 0.0, -1.0))


def porthole_uv(center, scale=8.0 / PORTHOLE_R):
    def uv(point, r, t, ang):
        return (8.0 - (point[0] - center[0]) * scale, 8.0 - (point[1] - center[1]) * scale)
    return uv


def portholes(out, n=20):
    """Les deux hublots ronds du recuperateur : une couronne en saillie du socle, la vitre peinte."""
    for cx, cy in PORTHOLES:
        origin = (cx, cy, 0.0)
        lathe(out, [(0.0, PORTHOLE_Z), (PORTHOLE_R, PORTHOLE_Z)], n, "hublot", origin, axis=(0.0, 0.0, 1.0),
              uv=porthole_uv((cx, cy)), split=False)
        lathe(out, [(PORTHOLE_R, PORTHOLE_Z), (PORTHOLE_R, CZ - BASE_HALF + 1.0)], n, "acier_sombre", origin,
              axis=(0.0, 0.0, 1.0), split=False)


def reactor(detail=2, broken=False):
    """Le reacteur entier. detail 2 : le modele du jeu ; 1 : l'objet (moins de facettes, sans goujons,
    une grappe sur quatre). broken : le fond de cuve perce par le corium (le modele seulement)."""
    out = []
    n = 48 if detail == 2 else 20
    pit(out, n)
    supports(out, n)
    vessel(out, n, 12 if detail == 2 else 7, broken)
    nozzles(out, 20 if detail == 2 else 10)
    door(out)
    portholes(out, 20 if detail == 2 else 10)
    if detail == 2:
        studs(out)
        lugs(out)
        crdms(out)
    else:
        crdms(out, [c for c in RODS if c[0] % 4 == 0 and c[1] % 4 == 0], n=4)
    return out


def controller_extras(etat, corium):
    """Ce que le bloc de commande ajoute a sa case : l'ecran de la porte, lumineux, selon l'etat ; le
    corium dans le recuperateur, la vitre des deux hublots et le fond du puits luisent."""
    out = []
    x1 = CONTROLLER[0] * 16.0 + 16.0
    z = 0.5 - 0.2
    panel(out, [(x1 - 9.0, 12.0, z), (x1 - 13.0, 12.0, z), (x1 - 13.0, 7.0, z), (x1 - 9.0, 7.0, z)],
          "ecran_" + etat, (9.0, 4.0, 13.0, 9.0), (0.0, 0.0, -1.0), light=12)
    if corium:
        glass = PORTHOLE_R * 6.2 / 8.0
        for cx, cy in PORTHOLES:
            lathe(out, [(0.0, PORTHOLE_Z - 0.15), (glass, PORTHOLE_Z - 0.15)], 20, "hublot_corium", (cx, cy, 0.0),
                  axis=(0.0, 0.0, 1.0), uv=porthole_uv((cx, cy)), light=15, split=False)

        def bath(point, r, t, ang):
            return (8.0 + (point[0] - CX) * 8.0 / PIT_R, 8.0 + (point[2] - CZ) * 8.0 / PIT_R)

        lathe(out, [(PIT_R - 0.3, PIT_FLOOR + 0.3), (0.0, PIT_FLOOR + 0.3)], 32, "corium", AXIS, uv=bath, light=15,
              split=False)
    return out


FACES = reactor()
BROKEN_FACES = reactor(broken=True)
MINI_FACES = reactor(detail=1)
ETATS = ("arret", "marche", "alarme")


def solids():
    """Les volumes pleins, en gros, pour les boites de collision : (x0, y0, z0, x1, y1, z1)."""
    out = []

    def disc(y0, y1, r, cx=CX, cz=CZ):
        b, c = r * 0.38, r * 0.71
        out.append((cx - r, y0, cz - b, cx + r, y1, cz + b))
        out.append((cx - b, y0, cz - r, cx + b, y1, cz + r))
        out.append((cx - c, y0, cz - c, cx + c, y1, cz + c))

    out.append((CX - BASE_LIP, 0, CZ - BASE_LIP, CX + BASE_LIP, BASE_TOP, CZ + BASE_LIP))
    for k in range(4):
        ang = math.radians(45.0 + 90.0 * k)
        x, z = CX + LEG_RHO * math.cos(ang), CZ + LEG_RHO * math.sin(ang)
        out.append((x - LEG_R, BASE_TOP, z - LEG_R, x + LEG_R, GIRDLE[0], z + LEG_R))
    for y0, y1 in ((34, 40), (40, 48), (48, 56), (56, 64)):
        mid = (y0 + y1) / 2.0
        disc(y0, y1, math.sqrt(SHELL_R * SHELL_R - (DOME_C - mid) ** 2))
    disc(GIRDLE[0], GIRDLE[1], LEG_RHO + LEG_R)
    disc(GIRDLE[1], SHELL_TOP, SHELL_R)
    disc(SHELL_TOP, BELT_Y[1], BELT_R)
    disc(BELT_Y[1], FLANGE_TOP, FLANGE_R)
    for y0, y1 in ((186, 192), (192, 198), (198, 205)):
        mid = (y0 + y1) / 2.0
        disc(y0, y1, math.sqrt(max(1.0, HEAD_SPHERE * HEAD_SPHERE - (mid - HEAD_CENTER) ** 2)))
    disc(192, CRDM_TOP + ROD_TRAVEL + 1.0, 8 * CRDM_PITCH + 1.5)
    for face, along, _ in NOZZLES:
        if face == "north":
            out.append((along - 7, NOZZLE_Y - 7, 0, along + 7, NOZZLE_Y + 7, 14))
        elif face == "south":
            out.append((along - 7, NOZZLE_Y - 7, D - 14, along + 7, NOZZLE_Y + 7, D))
        elif face == "west":
            out.append((0, NOZZLE_Y - 7, along - 7, 14, NOZZLE_Y + 7, along + 7))
        else:
            out.append((W - 14, NOZZLE_Y - 7, along - 7, W, NOZZLE_Y + 7, along + 7))
    return out


# --------------------------------------------------------------------------------------------
# La coupe en cases, les fichiers OBJ
# --------------------------------------------------------------------------------------------

def r6(v):
    """Un nombre propre pour le JSON (pas de 3.0000000004)."""
    v = round(v, 4)
    return int(v) if v == int(v) else v


def cell_of(point, size=SIZE):
    """La case d'un point (une facette peut deborder d'un rien hors de la machine)."""
    c = []
    for i in range(3):
        k = int(math.floor(point[i] / 16.0))
        c.append(min(max(k, 0), size[i] - 1))
    return tuple(c)


def cut(faces, size=SIZE):
    """Les facettes de chaque case : celle de leur centre. {(cx, cy, cz): [Face, ...]}"""
    cells = {}
    for f in faces:
        cells.setdefault(cell_of(f.centroid(), size), []).append(f)
    return cells


def material_name(face):
    return face.mat if not face.light else f"{face.mat}_l{face.light}"


def num(v, digits=5):
    s = f"{v:.{digits}f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def obj_text(faces, origin=(0.0, 0.0, 0.0), scale=1.0 / 16.0, offset=(0.0, 0.0, 0.0)):
    """Un maillage au format OBJ, en blocs : chaque sommet est (point - origin) * scale + offset. Les
    sommets, uv et normales egaux sont mis en commun ; les facettes sont rangees par matiere."""
    vs, vts, vns = {}, {}, {}
    groups = {}

    def index(table, key):
        if key not in table:
            table[key] = len(table) + 1
        return table[key]

    for f in faces:
        uvs = face_uv(f)
        corners = []
        for p, n, t in zip(f.v, f.n, uvs):
            pos = tuple(num((p[i] - origin[i]) * scale + offset[i]) for i in range(3))
            nrm = tuple(num(c, 4) for c in n)
            tex = (num(t[0]), num(1.0 - t[1]))
            corners.append(f"{index(vs, pos)}/{index(vts, tex)}/{index(vns, nrm)}")
        groups.setdefault(material_name(f), []).append("f " + " ".join(corners))
    lines = ["mtllib epr.mtl", "o epr"]
    lines += ["v " + " ".join(k) for k in vs]
    lines += ["vt " + " ".join(k) for k in vts]
    lines += ["vn " + " ".join(k) for k in vns]
    for name in sorted(groups):
        lines.append("usemtl " + name)
        lines += groups[name]
    return "\n".join(lines) + "\n"


def all_materials():
    """Toutes les matieres des maillages : {nom dans le .mtl: (texture, lumiere)}."""
    found = {}
    extras = [f for etat in ETATS for f in controller_extras(etat, True)]
    extras += [f for etat in P_ETATS for f in console_screens(etat)]
    for f in FACES + BROKEN_FACES + MINI_FACES + P_FACES + P_MINI_FACES + extras:
        found[material_name(f)] = (f.mat, f.light)
    return found


def mtl_text():
    """Les matieres : chacune lit sa texture dans le modele (map_Kd nomme une entree de "textures") ;
    Ka, la lumiere propre (NeoForge en tire light_emission : la moyenne des trois, fois 15)."""
    lines = []
    for name, (tex, light) in sorted(all_materials().items()):
        ka = num((light + 0.5) / 15.0, 4) if light else "0"
        lines += [f"newmtl {name}", f"Ka {ka} {ka} {ka}", "Kd 1 1 1", f"map_Kd {tex}", ""]
    return "\n".join(lines)


def tex_ref(key):
    return f"dohy:{DIR}/{key}"


def obj_model(name, faces, **extra):
    """Le modele d'un maillage : le chargeur OBJ de NeoForge, sans ombrage du jeu ni occlusion ambiante."""
    textures = {f.mat: tex_ref(f.mat) for f in faces}
    textures["particle"] = tex_ref("acier_sombre")
    model = {"loader": "neoforge:obj", "model": f"dohy:models/{DIR}/{name}.obj", "flip_v": True,
             "shade_quads": False, "automatic_culling": False, "emissive_ambient": True,
             "ambientocclusion": False, "textures": dict(sorted(textures.items()))}
    model.update(extra)
    return model


def clip_boxes(boxes, cell, limit=10):
    """Les boites de collision d'une case : les volumes pleins bornes a la case, les plus gros d'abord.
    Jamais le cube entier : une case pleine arreterait la lumiere du ciel, et les cases du dessous
    seraient plus sombres que leurs voisines."""
    c0 = [cell[i] * 16.0 for i in range(3)]
    found = []
    for b in boxes:
        lo = [max(b[i], c0[i]) - c0[i] for i in range(3)]
        hi = [min(b[i + 3], c0[i] + 16.0) - c0[i] for i in range(3)]
        lo = [round(v * 2) / 2.0 for v in lo]
        hi = [round(v * 2) / 2.0 for v in hi]
        if any(hi[i] - lo[i] < 0.5 for i in range(3)):
            continue
        if lo == [0.0, 0.0, 0.0] and hi == [16.0, 16.0, 16.0]:
            hi[1] = 15.5
        found.append(lo + hi)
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


def part_blockstate(cells, broken_cells, changed):
    """Les parties : le modele de leur case, tourne selon facing ; percee=true, celui de leur case une
    fois le fond de cuve perce (le meme, pour les cases que la breche ne touche pas)."""
    variants = {}
    for facing, yrot in FACING_Y.items():
        for percee in (False, True):
            for x in range(SIZE[0]):
                for y in range(SIZE[1]):
                    for z in range(SIZE[2]):
                        key = f"facing={facing},percee={'true' if percee else 'false'},x={x},y={y},z={z}"
                        cell = (x, y, z)
                        broken = percee and cell in changed
                        if cell == CONTROLLER or not (broken_cells if broken else cells).get(cell):
                            v = {"model": f"dohy:{DIR}/empty"}
                        else:
                            v = {"model": f"dohy:{DIR}/{x}_{y}_{z}" + ("_percee" if broken else "")}
                            if yrot:
                                v["y"] = yrot
                        variants[key] = v
    return {"variants": variants}


def door_name(etat, corium):
    return f"porte_{etat}_corium" if corium else f"porte_{etat}"


def controller_blockstate():
    """La commande : sa case, l'ecran de la porte selon l'etat (arret, marche, alarme), et le corium
    derriere les hublots et au fond du puits quand il est dans le recuperateur."""
    variants = {}
    for corium in (False, True):
        for etat in ETATS:
            for facing, yrot in FACING_Y.items():
                v = {"model": f"dohy:{DIR}/{door_name(etat, corium)}"}
                if yrot:
                    v["y"] = yrot
                variants[f"corium={'true' if corium else 'false'},etat={etat},facing={facing}"] = v
    return {"variants": variants}


MINI_SCALE = 0.1

MINI_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.85, 0.62, 0.85]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.45, 0.45, 0.45]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.22, 0.22, 0.22]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.22, 0.22, 0.22]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [1, 2, 0], "scale": [0.24, 0.24, 0.24]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [1, 2, 0], "scale": [0.24, 0.24, 0.24]},
}


def shapes_java(solid_boxes, changed=()):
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
    out.append("    /**")
    out.append("     * Les 89 grappes de commande, deux nombres par grappe : sa rangee et sa colonne dans le coeur,")
    out.append("     * comptees du centre (-8 a 8). Un mecanisme du couvercle par grappe, dans le meme ordre.")
    out.append("     */")
    out.append("    public static final int[] RODS = {")
    flat = [str(v) for cell in RODS for v in cell]
    for k in range(0, len(flat), 24):
        out.append("        " + ", ".join(flat[k:k + 24]) + ("," if k + 24 < len(flat) else ""))
    out.append("    };")
    out.append("")
    out.append("    /**")
    out.append("     * Les cases que change le fond de cuve perce (x, y, z de chacune) : leurs parties passent a")
    out.append("     * percee=true quand la cuve cede.")
    out.append("     */")
    out.append("    public static final int[] BROKEN = {")
    flat = [str(v) for cell in changed for v in cell]
    for k in range(0, len(flat), 24):
        out.append("        " + ", ".join(flat[k:k + 24]) + ("," if k + 24 < len(flat) else ""))
    out.append("    };")
    out.append("")
    holes = hole_steps(48, 12)
    psi = sum(holes) / len(holes) * 90.0 / 12  # les levres : en moyenne, tant de degres du pole
    hole_r = SHELL_R * math.sin(math.radians(psi))
    hole_y = DOME_C - SHELL_R * math.cos(math.radians(psi))
    out.append("    /**")
    out.append("     * La coulee du corium par le fond perce (pixels) : d'ou elle part, dans la cuve ; le bain du puits ou")
    out.append("     * elle tombe ; le rayon et la hauteur moyens des levres de la breche, d'ou tombent les gouttes.")
    out.append("     */")
    out.append(f"    public static final float POUR_TOP = {DOME_C - 20:.1f}f;")
    out.append(f"    public static final float BATH_Y = {PIT_FLOOR + 0.3:.1f}f;")
    out.append(f"    public static final float HOLE_R = {hole_r:.1f}f;")
    out.append(f"    public static final float HOLE_Y = {hole_y:.1f}f;")
    out.append("")
    out.append("    /** Les dechirures du fond (angles en radians : x = sin, z = cos), ou tombent des filets. */")
    out.append("    public static final float[] CRACKS = {" + ", ".join(f"{c}f" for c in CRACK_ANGLES) + "};")
    out.append("")
    out.append("    /** L'axe de la cuve, le pas des mecanismes de grappes (pixels du repere de la machine). */")
    out.append(f"    public static final float AXIS_X = {CX:.1f}f;")
    out.append(f"    public static final float AXIS_Z = {CZ:.1f}f;")
    out.append(f"    public static final float CRDM_PITCH = {CRDM_PITCH}f;")
    out.append("")
    out.append("    /** Le bouchon des mecanismes, d'ou sortent les tiges, et leur course, grappe sortie (pixels). */")
    out.append(f"    public static final float CRDM_TOP = {CRDM_TOP:.1f}f;")
    out.append(f"    public static final float ROD_TRAVEL = {ROD_TRAVEL:.1f}f;")
    out.append("")
    out.append("    public static final String[] CELLS = {")
    for x in range(SIZE[0]):
        for y in range(SIZE[1]):
            for z in range(SIZE[2]):
                boxes = clip_boxes(solid_boxes, (x, y, z))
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
# Le pupitre de conduite
# --------------------------------------------------------------------------------------------
#
# 5 x 3 x 2 cases : devant, un pupitre incline de cinq modules (au milieu, l'arret d'urgence) ;
# derriere, un mur d'ecrans (le grand, la carte du coeur, entre deux colonnes de trois petits).
# Le meme repere que le reacteur : x vers la droite de la machine, z vers l'arriere, la face avant
# en z = 0 ; vu de face, la gauche est donc du cote des grands x.

P_SIZE = (5, 3, 2)
P_CONTROLLER = (2, 0, 0)
P_W = P_SIZE[0] * 16.0
P_BACK = 19.0             # ou le pupitre rejoint le mur
P_DESK = (10.8, 15.6)     # la hauteur du plan incline : devant (z = 1), au mur
P_TOP = 48.0
P_SCREEN = (23.0, 20.0, 57.0, 45.0)       # le grand ecran : x0, y0, x1, y1
P_SIDE_X = ((60.5, 77.5), (2.5, 19.5))    # les petits : la colonne de gauche (vu de face), celle de droite
P_SIDE_Y = ((37.0, 45.0), (28.5, 36.5), (20.0, 28.0))
P_LIGHT = 11              # la lumiere des ecrans allumes
P_MODULE = (3.4, 18.4)    # les modules du plan incline, de z a z


def desk_y(z):
    return P_DESK[0] + (z - 1.0) * (P_DESK[1] - P_DESK[0]) / (P_BACK - 1.0)


def fillet(a, corner, b, radius, steps=5):
    """Un coin arrondi d'un profil : les points de l'arc tangent aux cotes corner-a et corner-b."""
    ua = (a[0] - corner[0], a[1] - corner[1])
    ub = (b[0] - corner[0], b[1] - corner[1])
    la, lb = math.hypot(*ua), math.hypot(*ub)
    ua, ub = (ua[0] / la, ua[1] / la), (ub[0] / lb, ub[1] / lb)
    half = math.acos(max(-1.0, min(1.0, ua[0] * ub[0] + ua[1] * ub[1]))) / 2.0
    reach = radius / math.tan(half)
    bis = (ua[0] + ub[0], ua[1] + ub[1])
    lbis = math.hypot(*bis)
    center = (corner[0] + bis[0] / lbis * radius / math.sin(half), corner[1] + bis[1] / lbis * radius / math.sin(half))
    p0 = (corner[0] + ua[0] * reach, corner[1] + ua[1] * reach)
    p1 = (corner[0] + ub[0] * reach, corner[1] + ub[1] * reach)
    a0 = math.atan2(p0[1] - center[1], p0[0] - center[0])
    a1 = math.atan2(p1[1] - center[1], p1[0] - center[0])
    while a1 - a0 > math.pi:
        a1 -= 2.0 * math.pi
    while a1 - a0 < -math.pi:
        a1 += 2.0 * math.pi
    return [(center[0] + radius * math.cos(a0 + (a1 - a0) * k / steps),
             center[1] + radius * math.sin(a0 + (a1 - a0) * k / steps)) for k in range(steps + 1)]


def subdivide(poly):
    """Un polygone (deux coordonnees) dont les cotes sont coupes aux limites des cases."""
    out = []
    for i, p in enumerate(poly):
        q = poly[(i + 1) % len(poly)]
        out.append(p)
        ts = set()
        for axis in (0, 1):
            if abs(q[axis] - p[axis]) > 1e-9:
                for edge in grid_cuts(min(p[axis], q[axis]), max(p[axis], q[axis])):
                    ts.add(round((edge - p[axis]) / (q[axis] - p[axis]), 9))
        for t in sorted(ts):
            out.append((p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t))
    return out


def extrude_x(out, profile, x0, x1, mat, smooth=40.0):
    """Un profil ferme (z, y) tire le long de x, de x0 a x1, ses deux bouts fermes. Deux cotes qui
    font moins de `smooth` degres sont lisses l'un dans l'autre ; les autres aretes restent vives. Tout
    est coupe aux limites des cases ; rien n'est pose a plat sur le sol."""
    pts = subdivide(profile)
    n = len(pts)
    area = sum(pts[i][0] * pts[(i + 1) % n][1] - pts[(i + 1) % n][0] * pts[i][1] for i in range(n))
    sign = 1.0 if area > 0 else -1.0
    normals = []
    for i in range(n):
        p, q = pts[i], pts[(i + 1) % n]
        dz, dy = q[0] - p[0], q[1] - p[1]
        length = math.hypot(dz, dy)
        normals.append((sign * dy / length, -sign * dz / length))
    limit = math.cos(math.radians(smooth))

    def at(vertex, edge):
        prev, cur = normals[(vertex - 1) % n], normals[vertex % n]
        if prev[0] * cur[0] + prev[1] * cur[1] >= limit:
            sz, sy = prev[0] + cur[0], prev[1] + cur[1]
            length = math.hypot(sz, sy)
            return (0.0, sy / length, sz / length)
        return (0.0, normals[edge][1], normals[edge][0])

    xs = [x0] + grid_cuts(x0, x1) + [x1]
    for xa, xb in zip(xs, xs[1:]):
        for i in range(n):
            p, q = pts[i], pts[(i + 1) % n]
            if p[1] < 1e-9 and q[1] < 1e-9:
                continue
            na, nb = at(i, i), at(i + 1, i)
            add_face(out, [(xa, p[1], p[0]), (xb, p[1], p[0]), (xb, q[1], q[0]), (xa, q[1], q[0])],
                     [na, na, nb, nb], mat)
    zs = [min(p[0] for p in pts)] + grid_cuts(min(p[0] for p in pts), max(p[0] for p in pts)) \
        + [max(p[0] for p in pts)]
    ys = [min(p[1] for p in pts)] + grid_cuts(min(p[1] for p in pts), max(p[1] for p in pts)) \
        + [max(p[1] for p in pts)]
    for x, nx in ((x0, -1.0), (x1, 1.0)):
        for za, zb in zip(zs, zs[1:]):
            for ya, yb in zip(ys, ys[1:]):
                piece = clip_half(clip_half(clip_half(clip_half(pts, 0, za, False), 0, zb, True), 1, ya, False),
                                  1, yb, True)
                if len(piece) < 3:
                    continue
                cz = sum(q[0] for q in piece) / len(piece)
                cy = sum(q[1] for q in piece) / len(piece)
                for i, a in enumerate(piece):
                    b = piece[(i + 1) % len(piece)]
                    if abs((a[0] - cz) * (b[1] - cy) - (b[0] - cz) * (a[1] - cy)) < 1e-9:
                        continue
                    add_face(out, [(x, cy, cz), (x, a[1], a[0]), (x, b[1], b[0])], [(nx, 0.0, 0.0)] * 3, mat)


def slope_point(x, z, lift=0.0):
    """Un point du plan incline, souleve de `lift` le long de sa normale."""
    n = slope_normal()
    return (x, desk_y(z) + n[1] * lift, z + n[2] * lift)


def slope_normal():
    dz, dy = P_BACK - 1.0, P_DESK[1] - P_DESK[0]
    length = math.hypot(dz, dy)
    return (0.0, dz / length, -dy / length)


def module_point(k, u, v, lift=0.0):
    """Un point du module k du pupitre, donne dans sa texture (u, v de 0 a 16)."""
    x1 = k * 16.0 + 15.0
    return slope_point(x1 - u / 16.0 * 14.0, P_MODULE[1] - v / 16.0 * (P_MODULE[1] - P_MODULE[0]), lift)


def console(detail=2):
    """Le pupitre, sans ses ecrans. detail 2 : le modele du jeu ; 1 : l'objet."""
    out = []
    steps = 5 if detail == 2 else 2
    nose = fillet((1.0, 2.2), (1.0, P_DESK[0]), (P_BACK, P_DESK[1]), 1.6, steps)
    desk = [(3.0, 0.0), (3.0, 2.2), (1.0, 2.2)] + nose + [(P_BACK, P_DESK[1]), (P_BACK, 0.0)]
    extrude_x(out, desk, 0.0, P_W, "pupitre")
    wall = [(P_BACK, 0.0)] + fillet((P_BACK, 0.0), (P_BACK, P_TOP), (32.0, P_TOP), 3.0, steps) \
        + fillet((P_BACK, P_TOP), (32.0, P_TOP), (32.0, 0.0), 2.0, steps) + [(32.0, 0.0)]
    extrude_x(out, wall, 0.0, P_W, "pupitre")
    normal = slope_normal()
    for k in range(P_SIZE[0]):
        tex = "tableau_au" if k == P_CONTROLLER[0] else "tableau"
        corners = [module_point(k, 0.0, 0.0, 0.06), module_point(k, 16.0, 0.0, 0.06),
                   module_point(k, 16.0, 16.0, 0.06), module_point(k, 0.0, 16.0, 0.06)]
        add_split(out, corners, normal, tex, [(0.0, 0.0), (16.0, 0.0), (16.0, 16.0), (0.0, 16.0)])
        n = 12 if detail == 2 else 6
        if k == P_CONTROLLER[0]:
            # l'arret d'urgence : un socle jaune, un champignon rouge
            dome = arc(0.0, 0.6, 1.84, 22.4, 90.0, 4 if detail == 2 else 2)
            lathe(out, [(2.1, 0.0, "jaune"), (2.1, 0.45), (1.0, 0.45, "acier_sombre"), (1.0, 0.9),
                        (1.7, 0.9, "chaud"), (1.7, 1.3)] + dome, n, "chaud", module_point(k, 8.0, 7.9),
                  axis=normal, split=False)
        elif detail == 2:
            # le cadran : un bouton rond
            lathe(out, [(1.5, 0.0), (1.5, 0.5), (1.15, 0.95), (0.0, 0.95)], n, "acier",
                  module_point(k, 12.2, 3.8), axis=normal, split=False)
    # les cadres des ecrans, en saillie du mur
    box_split(out, P_SCREEN[0] - 1.0, P_SCREEN[1] - 1.0, P_BACK - 0.7, P_SCREEN[2] + 1.0, P_SCREEN[3] + 0.8,
              P_BACK + 0.2, "acier_sombre", skip=("south",))
    for x0, x1 in P_SIDE_X:
        for y0, y1 in P_SIDE_Y:
            box_split(out, x0 - 0.6, y0 - 0.6, P_BACK - 0.5, x1 + 0.6, y1 + 0.6, P_BACK + 0.2, "acier_sombre",
                      skip=("south",))
    return out


def console_screens(etat):
    """Les sept ecrans du mur, selon l'etat : eteints tant que le pupitre n'a pas de reacteur."""
    out = []
    light = 0 if etat == "eteint" else P_LIGHT
    front = (0.0, 0.0, -1.0)
    x0, y0, x1, y1 = P_SCREEN
    z = P_BACK - 0.7 - 0.05
    add_split(out, [(x1, y1, z), (x0, y1, z), (x0, y0, z), (x1, y0, z)], front, "carte_" + etat,
              [(0.0, 0.0), (16.0, 0.0), (16.0, 16.0), (0.0, 16.0)], light)
    z = P_BACK - 0.5 - 0.05
    for col, (x0, x1) in enumerate(P_SIDE_X):
        for row, (y0, y1) in enumerate(P_SIDE_Y):
            u0, v0 = col * 8.0, row * 16.0 / 3.0
            u1, v1 = u0 + 8.0, v0 + 16.0 / 3.0
            add_split(out, [(x1, y1, z), (x0, y1, z), (x0, y0, z), (x1, y0, z)], front, "ecrans_" + etat,
                      [(u0, v0), (u1, v0), (u1, v1), (u0, v1)], light)
    return out


def console_exists(cell):
    """Les cases du pupitre : la rangee de devant n'a qu'un etage."""
    return cell[2] == 1 or cell[1] == 0


P_FACES = console()
P_MINI_FACES = console(detail=1) + console_screens("marche")
P_MINI_SCALE = 0.19
P_SOLIDS = ((0.0, 0.0, 1.0, P_W, 11.0, 8.0), (0.0, 0.0, 8.0, P_W, 15.5, P_BACK),
            (0.0, 0.0, P_BACK, P_W, P_TOP, 32.0))
P_DISPLAY = {
    "gui": {"rotation": [25, 215, 0], "translation": [0, 0, 0], "scale": [0.95, 0.95, 0.95]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.4, 0.4, 0.4]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.3, 0.3, 0.3]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.3, 0.3, 0.3]},
    "firstperson_righthand": {"rotation": [0, 215, 0], "translation": [1, 2, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 215, 0], "translation": [1, 2, 0], "scale": [0.4, 0.4, 0.4]},
}


def console_cells():
    """Les facettes du pupitre par case, et celles de ses ecrans par etat et par case."""
    cells = cut(P_FACES, P_SIZE)
    screens = {etat: cut(console_screens(etat), P_SIZE) for etat in P_ETATS}
    for cell in list(cells) + [c for by_cell in screens.values() for c in by_cell]:
        if not console_exists(cell):
            raise SystemExit(f"pupitre : des facettes hors de ses cases, en {cell}")
    return cells, screens


def console_name(cell, etat=None):
    return "pupitre_%d_%d_%d" % cell + (f"_{etat}" if etat else "")


def console_blockstates(cells, screens):
    """La commande (sa case, tournee) et les parties : une case d'ecran change de modele avec l'etat."""
    lit = {cell for by_cell in screens.values() for cell in by_cell}
    controller = {}
    part = {}
    for facing, yrot in FACING_Y.items():
        v = {"model": f"dohy:{DIR}/{console_name(P_CONTROLLER)}"}
        if yrot:
            v["y"] = yrot
        controller[f"facing={facing}"] = v
        for etat in P_ETATS:
            for x in range(P_SIZE[0]):
                for y in range(P_SIZE[1]):
                    for z in range(P_SIZE[2]):
                        cell = (x, y, z)
                        if cell == P_CONTROLLER or not (cells.get(cell) or cell in lit):
                            v = {"model": f"dohy:{DIR}/empty"}
                        else:
                            v = {"model": f"dohy:{DIR}/{console_name(cell, etat if cell in lit else None)}"}
                            if yrot:
                                v["y"] = yrot
                        part[f"etat={etat},facing={facing},x={x},y={y},z={z}"] = v
    return {"variants": controller}, {"variants": part}


def console_java():
    out = []
    out.append("package fr.atraxterra.dohy.nuclear.epr;")
    out.append("")
    out.append("/**")
    out.append(" * GENERE par tools/epr_assets.py. Ne pas modifier a la main : relancer le script.")
    out.append(" *")
    out.append(" * <p>Les cases du pupitre de conduite de l'EPR, dans le repere de la machine (x vers sa droite,")
    out.append(" * y vers le haut, z vers l'arriere, la face avant au nord) : pour chacune, x, y, z de la case")
    out.append(" * puis ses boites de collision en pixels, six nombres par boite. Une case absente de la liste")
    out.append(" * n'est pas au pupitre : la rangee de devant n'a qu'un etage.")
    out.append(" */")
    out.append("public final class EprConsoleShapes {")
    out.append("")
    out.append("    /** La taille en cases (largeur, hauteur, profondeur) puis la case de commande. */")
    out.append(f"    public static final int[] SIZE = {{{P_SIZE[0]}, {P_SIZE[1]}, {P_SIZE[2]}, "
               f"{P_CONTROLLER[0]}, {P_CONTROLLER[1]}, {P_CONTROLLER[2]}}};")
    out.append("")
    side = [v for x0, x1 in P_SIDE_X for y0, y1 in P_SIDE_Y for v in (x0, y0, x1, y1)]

    def floats(values):
        return ", ".join(f"{r6(v)}f" for v in values)

    out.append("    /** Le grand ecran du mur, en pixels du repere de la machine : x0, y0, x1, y1, puis z. */")
    out.append(f"    public static final float[] SCREEN = {{{floats(list(P_SCREEN) + [P_BACK - 0.75])}}};")
    out.append("")
    out.append("    /**")
    out.append("     * Les six petits ecrans, quatre nombres chacun (x0, y0, x1, y1) : la colonne de gauche vue de face,")
    out.append("     * de haut en bas, puis celle de droite ; {@link #SIDE_Z} : leur z.")
    out.append("     */")
    out.append("    public static final float[] SIDE_SCREENS = {")
    for k in range(0, len(side), 8):
        out.append("        " + floats(side[k:k + 8]) + ("," if k + 8 < len(side) else ""))
    out.append("    };")
    out.append(f"    public static final float SIDE_Z = {r6(P_BACK - 0.55)}f;")
    out.append("")
    out.append("    /**")
    out.append("     * Le plan incline du pupitre : z et y de son bord avant, z et y au mur, puis ou commencent et")
    out.append("     * finissent ses modules (z). Un module fait 14 pixels de large, a un pixel du bord de sa case.")
    out.append("     */")
    out.append(f"    public static final float[] DESK = {{{floats([1.0, P_DESK[0], P_BACK, P_DESK[1], P_MODULE[0], P_MODULE[1]])}}};")
    out.append("")
    out.append("    public static final String[] CELLS = {")
    for x in range(P_SIZE[0]):
        for y in range(P_SIZE[1]):
            for z in range(P_SIZE[2]):
                if not console_exists((x, y, z)):
                    continue
                boxes = clip_boxes(P_SOLIDS, (x, y, z))
                vals = [x, y, z] + [r6(v) for b in boxes for v in b]
                out.append('            "' + " ".join(str(v) for v in vals) + '",')
    out.append("    };")
    out.append("")
    out.append("    private EprConsoleShapes() {")
    out.append("    }")
    out.append("}")
    return "\n".join(out) + "\n"


def console_outputs(files):
    """Les fichiers du pupitre : ses cases, ses ecrans par etat, ses etats de bloc, son objet."""
    models = os.path.join(ASSETS, "models", DIR)
    cells, screens = console_cells()
    lit = {cell for by_cell in screens.values() for cell in by_cell}
    for cell in sorted(set(cells) | lit):
        origin = tuple(c * 16.0 for c in cell)
        variants = [(etat, cells.get(cell, []) + screens[etat].get(cell, [])) for etat in P_ETATS] \
            if cell in lit else [(None, cells[cell])]
        for etat, faces in variants:
            name = console_name(cell, etat)
            files[os.path.join(models, name + ".obj")] = obj_text(faces, origin).encode("utf-8")
            files[os.path.join(models, name + ".json")] = json_bytes(obj_model(name, faces))
    controller, part = console_blockstates(cells, screens)
    files[os.path.join(ASSETS, "blockstates", "epr_console.json")] = json_bytes(controller)
    files[os.path.join(ASSETS, "blockstates", "epr_console_part.json")] = json_bytes(part)
    files[os.path.join(models, "pupitre_objet.obj")] = obj_text(
        P_MINI_FACES, (P_W / 2.0, P_TOP / 2.0, 16.0), P_MINI_SCALE / 16.0, (0.5, 0.5, 0.5)).encode("utf-8")
    files[os.path.join(ASSETS, "models", "item", "epr_console.json")] = json_bytes(
        obj_model("pupitre_objet", P_MINI_FACES, gui_light="front", display=P_DISPLAY))
    files[os.path.join(ASSETS, "items", "epr_console.json")] = json_bytes(
        {"model": {"type": "minecraft:model", "model": "dohy:item/epr_console"}})
    files[os.path.join(JAVA, "EprConsoleShapes.java")] = console_java().encode("utf-8")
    return cells, screens


# --------------------------------------------------------------------------------------------
# L'apercu : un tampon de profondeur (numpy), vue en projection parallele
# --------------------------------------------------------------------------------------------

def preview(faces, tex_images, direction=(-1.0, -0.75, 1.0), scale=4, ss=2, background=(34, 36, 42),
            bounds=None):
    """Une image du maillage vu dans la direction donnee (du regard vers la scene) : chaque facette
    prend sa texture par ses uv, comme dans le jeu sans ombrage ; les faces vues de dos sont ecartees."""
    d = np.array(vnorm(direction))
    right = np.cross(d, np.array([0.0, 1.0, 0.0]))
    right /= np.linalg.norm(right)
    up = np.cross(right, d)
    textures = {name: np.asarray(img.convert("RGB")).astype(np.float32) for name, img in tex_images.items()}
    tris = []
    for f in faces:
        uvs = face_uv(f)
        order = ((0, 1, 2),) if len(f.v) == 3 else ((0, 1, 2), (0, 2, 3))
        for a, b, c in order:
            tris.append((f.v[a], f.v[b], f.v[c], uvs[a], uvs[b], uvs[c], f.mat))
    pts = np.array([p for t in tris for p in t[:3]], dtype=np.float64)
    k = scale * ss
    sx = pts @ right * k
    sy = -(pts @ up) * k
    sz = pts @ d
    if bounds is None:
        bounds = (sx.min() - 4 * ss, sy.min() - 4 * ss, sx.max() + 4 * ss, sy.max() + 4 * ss)
    x_min, y_min, x_max, y_max = bounds
    width, height = int(math.ceil(x_max - x_min)), int(math.ceil(y_max - y_min))
    color = np.empty((height, width, 3), dtype=np.float32)
    color[...] = np.array(background, dtype=np.float32)
    depth = np.full((height, width), np.inf, dtype=np.float64)
    sx -= x_min
    sy -= y_min
    for i, tri in enumerate(tris):
        x0, x1, x2 = sx[3 * i], sx[3 * i + 1], sx[3 * i + 2]
        y0, y1, y2 = sy[3 * i], sy[3 * i + 1], sy[3 * i + 2]
        area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if area >= -1e-9:
            continue  # vue de dos (l'ecran a y vers le bas), ou sans aire
        bx0, bx1 = max(0, int(math.floor(min(x0, x1, x2)))), min(width - 1, int(math.ceil(max(x0, x1, x2))))
        by0, by1 = max(0, int(math.floor(min(y0, y1, y2)))), min(height - 1, int(math.ceil(max(y0, y1, y2))))
        if bx1 < bx0 or by1 < by0:
            continue
        gx, gy = np.meshgrid(np.arange(bx0, bx1 + 1) + 0.5, np.arange(by0, by1 + 1) + 0.5)
        w0 = ((x1 - gx) * (y2 - gy) - (x2 - gx) * (y1 - gy)) / area
        w1 = ((x2 - gx) * (y0 - gy) - (x0 - gx) * (y2 - gy)) / area
        w2 = 1.0 - w0 - w1
        inside = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
        if not inside.any():
            continue
        z = w0 * sz[3 * i] + w1 * sz[3 * i + 1] + w2 * sz[3 * i + 2]
        view = depth[by0:by1 + 1, bx0:bx1 + 1]
        hit = inside & (z < view)
        if not hit.any():
            continue
        tex = textures[tri[6]]
        th, tw = tex.shape[0], tex.shape[1]
        (ua, va), (ub, vb), (uc, vc) = tri[3], tri[4], tri[5]
        u = np.clip(((w0 * ua + w1 * ub + w2 * uc) * tw).astype(np.int64), 0, tw - 1)
        v = np.clip(((w0 * va + w1 * vb + w2 * vc) * th).astype(np.int64), 0, th - 1)
        view[hit] = z[hit]
        color[by0:by1 + 1, bx0:bx1 + 1][hit] = tex[v[hit], u[hit]]
    height -= height % ss
    width -= width % ss
    small = color[:height, :width].reshape(height // ss, ss, width // ss, ss, 3).mean(axis=(1, 3))
    return Image.fromarray(np.clip(small + 0.5, 0, 255).astype(np.uint8), "RGB")


# --------------------------------------------------------------------------------------------
# Les fichiers
# --------------------------------------------------------------------------------------------

def png_bytes(img):
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def json_bytes(data):
    return (json.dumps(data, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def used_textures():
    """Les textures que les maillages emploient (les cases, l'objet, la commande, la particule), et
    celles que le jeu dessine lui-meme : les tiges des grappes, la coulee du corium."""
    return {tex for tex, _ in all_materials().values()} | {"acier_sombre", "tige", "coulee"}


def outputs(images=True):
    """Tous les fichiers ecrits par ce script : {chemin: octets ou image}."""
    files = {}
    tex_images = texture_images(used_textures()) if images else {}
    for name, img in tex_images.items():
        files[os.path.join(ASSETS, "textures", DIR, name + ".png")] = img
    models = os.path.join(ASSETS, "models", DIR)
    files[os.path.join(models, "empty.json")] = json_bytes(
        {"textures": {"particle": tex_ref("acier_sombre")}, "elements": []})
    files[os.path.join(models, "epr.mtl")] = mtl_text().encode("utf-8")
    cells = cut(FACES)
    if CONTROLLER not in cells:
        raise SystemExit(f"la case de commande {CONTROLLER} est vide")
    for cell, faces in sorted(cells.items()):
        if cell == CONTROLLER:
            continue
        name = "%d_%d_%d" % cell
        origin = tuple(c * 16.0 for c in cell)
        files[os.path.join(models, name + ".obj")] = obj_text(faces, origin).encode("utf-8")
        files[os.path.join(models, name + ".json")] = json_bytes(obj_model(name, faces))
    # le fond de cuve perce : les cases qu'il change ont un second modele
    broken_cells, changed = broken_cut(cells)
    for cell in changed:
        faces = broken_cells.get(cell)
        if not faces:
            continue
        name = "%d_%d_%d_percee" % cell
        origin = tuple(c * 16.0 for c in cell)
        files[os.path.join(models, name + ".obj")] = obj_text(faces, origin).encode("utf-8")
        files[os.path.join(models, name + ".json")] = json_bytes(obj_model(name, faces))
    origin = tuple(c * 16.0 for c in CONTROLLER)
    for etat in ETATS:
        for corium in (False, True):
            name = door_name(etat, corium)
            faces = cells[CONTROLLER] + controller_extras(etat, corium)
            files[os.path.join(models, name + ".obj")] = obj_text(faces, origin).encode("utf-8")
            files[os.path.join(models, name + ".json")] = json_bytes(obj_model(name, faces))
    files[os.path.join(ASSETS, "blockstates", "epr_part.json")] = json_bytes(
        part_blockstate(cells, broken_cells, changed))
    files[os.path.join(ASSETS, "blockstates", "epr.json")] = json_bytes(controller_blockstate())
    # l'objet : la machine au dixieme, centree dans son bloc
    files[os.path.join(models, "objet.obj")] = obj_text(
        MINI_FACES, (W / 2.0, H / 2.0, D / 2.0), MINI_SCALE / 16.0, (0.5, 0.5, 0.5)).encode("utf-8")
    files[os.path.join(ASSETS, "models", "item", "epr.json")] = json_bytes(
        obj_model("objet", MINI_FACES, gui_light="front", display=MINI_DISPLAY))
    files[os.path.join(ASSETS, "items", "epr.json")] = json_bytes(
        {"model": {"type": "minecraft:model", "model": "dohy:item/epr"}})
    files[os.path.join(JAVA, "EprShapes.java")] = shapes_java(solids(), changed).encode("utf-8")
    console_outputs(files)
    return files, tex_images, cells


def broken_cut(cells):
    """Les facettes du reacteur au fond perce, case par case, et les cases qu'il change."""
    broken_cells = cut(BROKEN_FACES)
    changed = []
    for cell in sorted(set(cells) | set(broken_cells)):
        origin = tuple(c * 16.0 for c in cell)
        if obj_text(cells.get(cell, []), origin) != obj_text(broken_cells.get(cell, []), origin):
            changed.append(cell)
    if CONTROLLER in changed:
        raise SystemExit("la breche du fond de cuve touche la case de commande")
    return broken_cells, changed


def same(path, data):
    """Le fichier sur le disque est-il celui qu'on ecrirait ? Une image se compare pixel a pixel."""
    if not os.path.exists(path):
        return False
    if isinstance(data, bytes):
        return open(path, "rb").read() == data
    on_disk = Image.open(path).convert("RGBA")
    return on_disk.size == data.size and on_disk.tobytes() == data.convert("RGBA").tobytes()


def orphans(files):
    """Les fichiers des dossiers du reacteur que le script n'ecrit plus (textures, modeles, maillages)."""
    found = []
    for folder in (os.path.join(ASSETS, "textures", DIR), os.path.join(ASSETS, "models", DIR)):
        if not os.path.isdir(folder):
            continue
        for name in sorted(os.listdir(folder)):
            path = os.path.join(folder, name)
            if path not in files:
                found.append(path)
    return found


def main():
    args = sys.argv[1:]
    images = Image is not None and np is not None
    if not images and "--check" not in args:
        raise SystemExit("Pillow et numpy manquent : 'pip install pillow numpy' pour peindre les textures.")
    files, tex_images, cells = outputs(images)
    if not images:
        # sans Pillow, les textures ne sont pas verifiees : elles ne sont pas orphelines pour autant
        for name in used_textures():
            files.setdefault(os.path.join(ASSETS, "textures", DIR, name + ".png"), None)
    if "--check" in args:
        stale = [os.path.relpath(path, ROOT) for path, data in files.items()
                 if data is not None and not same(path, data)]
        stale += [os.path.relpath(path, ROOT) + " (en trop)" for path in orphans(files)]
        if stale:
            for path in stale:
                print(f"::error file={path}::pas a jour : relancer 'python3 -I tools/epr_assets.py'")
            sys.exit(1)
        note = "" if images else " (sans Pillow ni numpy : JSON, OBJ et Java seulement, pas les textures)"
        print(f"reacteur EPR : {len(files)} fichiers a jour{note}")
        return
    for path, data in files.items():
        os.makedirs(os.path.dirname(path), exist_ok=True)
        if not same(path, data):
            with open(path, "wb") as fh:
                fh.write(data if isinstance(data, bytes) else png_bytes(data))
    for path in orphans(files):
        os.remove(path)
        print("retire :", os.path.relpath(path, ROOT))
    used = sum(1 for c in cells if cells[c])
    print(f"reacteur EPR : {len(files)} fichiers ecrits, {used} cases dessinees sur "
          f"{SIZE[0] * SIZE[1] * SIZE[2]}, {len(FACES)} facettes ({len(MINI_FACES)} pour l'objet)")
    if "--preview" in args:
        folder = args[args.index("--preview") + 1]
        os.makedirs(folder, exist_ok=True)
        full = FACES + controller_extras("marche", False)
        preview(full, tex_images).save(os.path.join(folder, "epr_avant_gauche.png"))
        preview(full, tex_images, direction=(1.0, -0.75, -1.0)).save(os.path.join(folder, "epr_arriere.png"))
        preview(full, tex_images, direction=(0.0, -0.3, 1.0)).save(os.path.join(folder, "epr_face.png"))
        preview(FACES + controller_extras("alarme", True), tex_images, direction=(-0.6, -1.4, 1.0)).save(
            os.path.join(folder, "epr_corium.png"))
        preview(MINI_FACES, tex_images, scale=3).save(os.path.join(folder, "epr_objet.png"))
        for etat in P_ETATS:
            desk = P_FACES + console_screens(etat)
            preview(desk, tex_images, direction=(-0.55, -0.55, 1.0), scale=8).save(
                os.path.join(folder, f"pupitre_{etat}.png"))
        desk = P_FACES + console_screens("marche")
        preview(desk, tex_images, direction=(0.0, -0.25, 1.0), scale=8).save(os.path.join(folder, "pupitre_face.png"))
        preview(desk, tex_images, direction=(0.8, -0.6, -1.0), scale=8).save(os.path.join(folder, "pupitre_dos.png"))
        preview(desk, tex_images, direction=(0.0, -1.0, 0.35), scale=8).save(
            os.path.join(folder, "pupitre_dessus.png"))
        preview(P_MINI_FACES, tex_images, direction=(-0.55, -0.55, 1.0), scale=8).save(
            os.path.join(folder, "pupitre_objet.png"))
        print("apercus :", folder)


if __name__ == "__main__":
    main()
