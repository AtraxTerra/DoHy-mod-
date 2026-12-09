#!/usr/bin/env python3
"""Le reacteur EPR : un multibloc de 5 x 5 x 15, la cuve du reacteur elle-meme.

    python3 -I tools/epr_assets.py                  ecrit les assets et le code genere
    python3 -I tools/epr_assets.py --check          verifie qu'ils sont a jour (CI)
    python3 -I tools/epr_assets.py --preview DOSSIER
                                                    ecrit aussi des apercus (textures, reacteur)

L'EPR (Framatome, EDF, Siemens) est un reacteur a eau sous pression de troisieme generation :
4590 MW thermiques, quatre boucles, 155 bar. DoHy en montre la cuve, nue, comme a la sortie de
l'usine, posee sur un socle de beton :

  - le socle (deux blocs) : la porte du sas (le bloc de commande, son ecran d'etat) entre deux
    hublots sur le recuperateur de corium (ils luisent quand le corium y est) ; un berceau jaune
    sous le fond de cuve ;
  - la cuve : le fond hemispherique (sans traversee, comme sur l'EPR), la virole et ses soudures,
    la virole porte-tubulures ;
  - huit tubulures, deux par face, en alternance tout autour (quatre boucles) : les froides en
    bleu (l'eau alimentaire entre par leur bride ronde), les chaudes en rouge (la vapeur dense sort) ;
  - les brides de la cuve et du couvercle, et leur joint ;
  - le couvercle hemispherique, la foret des mecanismes de grappes et sa plaque antisismique ;
  - le palonnier jaune du couvercle (trois jambes, un anneau, le crochet) et ses feux.

Tout est decrit ici en boites (pixels, 16 par bloc), dans le repere de la machine : x vers la
droite vue de face, y vers le haut, z vers l'arriere ; la face avant regarde le nord. Le script
en tire un modele de bloc par case (5 x 15 x 5), les etats des blocs (commande et parties,
tournes selon facing), le modele d'objet (la machine en miniature, plus simple) et les boites de
collision (EprShapes.java).

La cuve est lisse : ses cylindres et ses fonds sont des tranches en marches fines, coupees en quatre
quartiers, et chaque face porte l'eclairage d'une vraie surface ronde a cet endroit (une lumiere
d'en haut, devant, a gauche), cuit dans une variante plus ou moins claire de sa texture ; le jeu ne
les ombre plus lui-meme ("shade": false). Plus de facettes rayees : un acier qui tourne.

Les textures (128 x 128, lisses) sont peintes ici, dans l'esprit de NTM NEXT : acier satine,
peinture un peu usee, boulons en relief, rayures de danger. Rien n'est copie de NTM.
"""

import hashlib
import io
import json
import math
import os
import sys

try:
    from PIL import Image, ImageDraw, ImageFont
except ImportError:  # la CI n'a pas Pillow : --check verifie alors le JSON et le Java, pas les images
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
# Les textures : 128 x 128, peintes ici, lisses
# --------------------------------------------------------------------------------------------
#
# Chaque texture se peint en unites de texture (0 a 16, comme les uv du jeu) sur une toile
# surechantillonnee, puis reduite : les bords sont lisses. Le bruit est lisse et se raccorde sur
# les bords (filtre passe-bas par transformee de Fourier) : les textures se repetent sans couture.

TEX_RES = 128  # chaque texture : 128 x 128 pour 16 pixels de modele
SS = 2  # peinte deux fois plus grand, puis reduite : des bords lisses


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


# ---------------------------------------------------------------------------------------------
# Les metaux
# ---------------------------------------------------------------------------------------------


def cuve(t):
    """L'acier forge de la cuve : gris bleute, satine, de fines stries d'usinage."""
    t.fill("#828b95")
    t.noise(0.03, 3.0)
    t.noise(0.015, 0.6)
    t.streaks(0.022, 0.35)


def soudure(t):
    """Le cordon d'une soudure circonferentielle : ecailles claires, teinte de revenu."""
    t.fill("#8d959e")
    s = (t.U * 1.4 + np.abs(((t.V % 4.0) - 2.0)) * 0.9) % 1.0
    k = 0.85 + 0.3 * np.abs(s - 0.5)
    t.rgb *= k[..., None]
    t.paint(np.ones_like(t.U), "#9a7f5a", 0.12)
    t.noise(0.04, 0.8)


def cuve_clair(t):
    """L'acier usine des brides : clair, poli, stries de tournage."""
    t.fill("#a5adb6")
    t.noise(0.03, 3.0)
    t.streaks(0.03, 0.3)


def acier(t):
    """La tole d'acier sombre : relief, quatre boulons."""
    t.fill("#4c535b")
    t.noise(0.04, 2.5)
    t.noise(0.02, 0.5)
    t.bevel(0, 0, 16, 16, 0.6, 1.3, 0.62)
    for u, v in ((2.2, 2.2), (13.8, 2.2), (2.2, 13.8), (13.8, 13.8)):
        t.bolt(u, v, 0.7, "#7f878f")


def acier_clair(t):
    """L'acier clair des ecrous et des pieces usinees."""
    t.fill("#9aa2ab")
    t.noise(0.03, 2.0)
    t.bevel(0, 0, 16, 16, 0.8, 1.18, 0.7)


def mecanisme(t):
    """Le carter d'un mecanisme de grappe : un tube, ses bobines en anneaux."""
    t.fill("#7c848d")
    for v0 in (0.0, 8.0):
        t.rect(0, v0 + 1.0, 16, v0 + 6.0, "#5c636b")
        t.seam_h(v0 + 1.0, 0.35, 0.6, 1.25)
        t.seam_h(v0 + 6.0, 0.35, 0.6, 1.25)
    t.noise(0.03, 1.0)


def jaune(t):
    """L'acier peint en jaune de NTM : un peu use, relief, deux boulons."""
    t.fill("#d6a32a")
    t.noise(0.04, 2.5)
    wear = t.smooth_noise(1.2)
    t.shade(np.clip((wear - 1.4) * 2.0, 0, 1), 0.82)
    t.bevel(0, 0, 16, 16, 0.6, 1.15, 0.68)
    for u, v in ((3.0, 8.0), (13.0, 8.0)):
        t.bolt(u, v, 0.6, "#9a7a24")


def peinture(color):
    def draw(t):
        t.fill(color)
        t.noise(0.05, 2.5)
        t.noise(0.025, 0.5)
        wear = t.smooth_noise(1.2)
        t.shade(np.clip((wear - 1.5) * 2.0, 0, 1), 1.1)
        t.seam_v(0.6, 0.3, 0.65, 1.15)
        t.seam_v(15.6, 0.3, 0.65, 1.15)
    return draw


def feu(t):
    """Un feu d'obstacle rouge, allume."""
    t.fill("#7a0f0a")
    t.glow(8, 8, 9.0, "#ff6b4a", 1.2)
    t.glow(6.5, 6.0, 3.0, "#ffd6c8", 0.6)


# ---------------------------------------------------------------------------------------------
# Le radier
# ---------------------------------------------------------------------------------------------


def beton(t):
    """Le beton du radier : lisse, des nuances douces, les trous des tiges de coffrage."""
    t.fill("#b3b0a8")
    t.noise(0.05, 4.0)
    t.noise(0.03, 1.0)
    t.noise(0.015, 0.25)
    for u, v in ((4, 4), (12, 4), (4, 12), (12, 12)):
        t.shade(t.circle_mask(u + 0.1, v + 0.1, 0.55), 0.8)
        t.shade(t.circle_mask(u, v, 0.4), 0.55)
    t.seam_h(15.9, 0.25, 0.8, 1.0)


def dalle(t):
    """Le dessus du radier : une dalle de beton par bloc, ses joints."""
    t.fill("#a8a69f")
    t.noise(0.05, 3.0)
    t.noise(0.02, 0.4)
    t.shade(t.rect_mask(0, 0, 16, 0.35), 0.62)
    t.shade(t.rect_mask(0, 0, 0.35, 16), 0.62)
    t.shade(t.rect_mask(0, 0.35, 16, 0.7), 1.12)
    t.shade(t.rect_mask(0.35, 0, 0.7, 16), 1.12)


def rayures(t):
    """Les rayures de danger, jaune et noir, un peu salies."""
    t.stripes(5.66, "#e3b326", "#1f2024", 45.0)
    t.noise(0.06, 1.5)


def porte(t):
    """La porte du sas : cadre a rayures, vantail d'acier renforce, volant jaune, la place de l'ecran."""
    t.fill("#3c434b")
    t.stripes(2.8, "#e3b326", "#1f2024", 45.0, t.rect_mask(0, 0, 16, 16))
    t.rect(1.2, 1.2, 14.8, 16, "#59636e")
    t.noise(0.04, 2.0, t.rect_mask(1.2, 1.2, 14.8, 16))
    t.bevel(1.2, 1.2, 14.8, 16, 0.5, 1.25, 0.6)
    for v in (11.5, 14.0):
        t.rect(1.7, v, 14.3, v + 0.9, "#4b545e")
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
    t.bolt(4.4, 6.8, 0.6, "#8c949c")
    for v in (3.0, 9.6):
        t.rect(13.9, v, 14.8, v + 1.6, "#2b3036")


def hublot_base(t):
    t.fill("#3a4047")
    t.noise(0.04, 2.0)
    t.paint(t.round_rect_mask(1, 2, 15, 14, 2.2), "#4d555e")
    t.bevel(1, 2, 15, 14, 0.5, 1.3, 0.6)
    for u, v in ((2.3, 3.3), (8.0, 3.0), (13.7, 3.3), (2.3, 12.7), (8.0, 13.0), (13.7, 12.7)):
        t.bolt(u, v, 0.45, "#8c949c")
    return t.round_rect_mask(3.2, 4.2, 12.8, 11.8, 1.6)


def hublot(t):
    """Un hublot sur le recuperateur : verre epais, la chambre d'etalement dans l'ombre."""
    glass = hublot_base(t)
    t.paint(glass, "#152229")
    t.vgrad("#1c3039", "#0c1418", 4.2, 11.8, glass)
    floor = glass * t.rect_mask(0, 9.0, 16, 16)
    t.paint(floor, "#2d2924", 0.8)
    t.stripes(1.2, "#3a342d", "#26221d", 0.0, floor)
    for k, w in ((0.0, 0.35), (1.2, 0.2)):
        band = t.polygon_mask([(4.0 + k, 11.0), (4.6 + k, 11.0), (9.6 + k, 5.0), (9.0 + k, 5.0)])
        t.paint(band * glass, "#9fc3cf", w)
    # l'ombre du cadre sur le bord du verre
    t.shade((glass - t.round_rect_mask(3.5, 4.5, 12.5, 11.5, 1.4)).clip(0, 1), 0.6)


def hublot_corium(t):
    """Le meme hublot, le corium dans le recuperateur : un bain d'oxydes qui luit, croute de noir."""
    glass = hublot_base(t)
    t.vgrad("#5a1608", "#ff8a24", 4.2, 8.4, glass)
    pool = glass * t.rect_mask(0, 8.4, 16, 16)
    t.vgrad("#ffe9a8", "#e2541a", 8.4, 11.8, pool)
    crust = (t.smooth_noise(0.35) > 1.0).astype(float) * pool
    t.paint(crust, "#4a170c", 0.85)
    t.paint(glass * t.rect_mask(0, 8.2, 16, 8.7), "#fff2c4", 0.9)
    band = t.polygon_mask([(4.0, 11.0), (4.6, 11.0), (9.6, 5.0), (9.0, 5.0)])
    t.paint(band * glass, "#ffd9a8", 0.35)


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


TEXTURES = {
    "cuve": cuve, "soudure": soudure, "cuve_clair": cuve_clair, "acier": acier, "acier_clair": acier_clair,
    "mecanisme": mecanisme, "jaune": jaune, "chaud": peinture("#a8382c"), "froid": peinture("#2f619f"),
    "feu": feu, "beton": beton, "dalle": dalle, "rayures": rayures, "porte": porte,
    "hublot": hublot, "hublot_corium": hublot_corium,
    "ecran_arret": ecran("arret"), "ecran_marche": ecran("marche"), "ecran_alarme": ecran("alarme"),
}


CUTOUT = set()  # des textures a trous : aucune (les decors sont pleins)


def is_variant(name):
    """Une variante eclairee d'une surface lisse : « cuve_75 »."""
    base, _, level = name.rpartition("_")
    return base in TEXTURES and level.isdigit()


def texture_images(names):
    """Les textures demandees : peintes, ou tirees de leur matiere (en 64 x 64, assombries)."""
    painted = {}
    for name, draw in TEXTURES.items():
        t = HD(name)
        draw(t)
        painted[name] = t.image()
    images = {}
    for name in sorted(names):
        if name in painted:
            images[name] = painted[name]
        elif is_variant(name):
            base, _, level = name.rpartition("_")
            img = painted[base].resize((TEX_RES // 2, TEX_RES // 2), Image.LANCZOS)
            arr = np.asarray(img).astype(float)
            arr[..., :3] *= int(level) / 100.0
            images[name] = Image.fromarray(np.clip(arr + 0.5, 0, 255).astype(np.uint8), "RGBA")
        else:
            raise SystemExit(f"texture inconnue : {name}")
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
    de ses faces (0 a 15), rendues claires meme la nuit (feux d'obstacle) ; shade : False, le jeu ne
    l'ombre pas (son eclairage est cuit dans ses textures).
    """

    def __init__(self, x0, y0, z0, x1, y1, z1, tex, faces=None, rot=None, uv=None, mini=True, solid=True,
                 light=0, shade=True):
        self.a = (min(x0, x1), min(y0, y1), min(z0, z1))
        self.b = (max(x0, x1), max(y0, y1), max(z0, z1))
        self.tex = tex
        self.faces = faces or {}
        self.rot = rot
        self.uv = uv or {}
        self.mini = mini
        self.solid = solid
        self.light = light
        self.shade = shade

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
        n = 2 if r <= 4 else 3 if r <= 8 else 5 if r <= 14 else max(6, r // 3)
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


def round_x(x0, x1, cy, cz, r, tex):
    """Un cylindre couche le long de x : une bande et deux epaulements, sans recouvrement (pas de
    faces confondues qui scintillent)."""
    a = max(1, int(round(r * 0.75)))
    return [Box(x0, cy - a, cz - r, x1, cy + a, cz + r, tex),
            Box(x0, cy + a, cz - a, x1, cy + r, cz + a, tex, faces={"down": None}),
            Box(x0, cy - r, cz - a, x1, cy - a, cz + a, tex, faces={"up": None})]


def round_z(z0, z1, cx, cy, r, tex):
    """Un cylindre couche le long de z, de meme."""
    a = max(1, int(round(r * 0.75)))
    return [Box(cx - r, cy - a, z0, cx + r, cy + a, z1, tex),
            Box(cx - a, cy + a, z0, cx + a, cy + r, z1, tex, faces={"down": None}),
            Box(cx - a, cy - r, z0, cx + a, cy - a, z1, tex, faces={"up": None})]


def slab(y0, y1, r, tex, faces=None, fine=True):
    """Une tranche de cylindre sur l'axe de la cuve (en marches plus grossieres pour la miniature)."""
    return cyl(CX, CZ, y0, y1, r, tex, n=None if fine else (3 if r <= 12 else 4), faces=faces)


def dome(y_base, radius, tex, up=True, step=3, fine=True):
    """Un fond hemispherique en tranches : vers le haut (couvercle) ou vers le bas (fond de cuve)."""
    out = []
    h = 0
    step = step if fine else step * 2
    while h < radius - 1:
        h1 = min(radius, h + step)
        mid = (h + h1) / 2.0
        r = max(3, int(round(math.sqrt(max(0.0, radius * radius - mid * mid)))))
        out += slab(y_base + h, y_base + h1, r, tex, fine=fine) if up else \
            slab(y_base - h1, y_base - h, r, tex, fine=fine)
        h = h1
    return out


def dome_height(radius, rho):
    """La hauteur d'un fond hemispherique a la distance rho de l'axe."""
    return math.sqrt(max(0.0, radius * radius - rho * rho))


def subtract(boxes, region, cut_tex=None):
    """Retire une region (x0, y0, z0, x1, y1, z1) des boites ; les faces nouvelles prennent cut_tex
    (une texture, ou une fonction (boite, face) -> texture ; la texture de la boite sans rien de dit)."""
    rx0, ry0, rz0, rx1, ry1, rz1 = region
    out = []
    for b in boxes:
        a, c = list(b.a), list(b.b)
        if b.rot is not None or a[0] >= rx1 or c[0] <= rx0 or a[1] >= ry1 or c[1] <= ry0 or a[2] >= rz1 \
                or c[2] <= rz0:
            out.append(b)
            continue
        lo, hi = list(a), list(c)
        pieces = []
        for axis, r0, r1, face_lo, face_hi in ((0, rx0, rx1, "east", "west"), (1, ry0, ry1, "up", "down"),
                                               (2, rz0, rz1, "south", "north")):
            if lo[axis] < r0:
                p_lo, p_hi = list(lo), list(hi)
                p_hi[axis] = r0
                pieces.append((p_lo, p_hi, face_lo))
                lo[axis] = r0
            if hi[axis] > r1:
                p_lo, p_hi = list(lo), list(hi)
                p_lo[axis] = r1
                pieces.append((p_lo, p_hi, face_hi))
                hi[axis] = r1
        for p_lo, p_hi, new_face in pieces:
            faces = dict(b.faces)
            faces[new_face] = cut_tex(b, new_face) if callable(cut_tex) else cut_tex if cut_tex is not None \
                else b.tex
            out.append(Box(p_lo[0], p_lo[1], p_lo[2], p_hi[0], p_hi[1], p_hi[2], b.tex, faces=faces,
                           uv=dict(b.uv), mini=b.mini, solid=b.solid, light=b.light, shade=b.shade))
    return out


def ring(y0, y1, r_out, r_in, tex, fine=True):
    """Un anneau sur l'axe de la cuve : une tranche, creusee."""
    out = slab(y0, y1, r_out, tex, fine=fine)
    for hole in slab(y0, y1, r_in, tex, fine=fine):
        out = subtract(out, (hole.a[0], hole.a[1], hole.a[2], hole.b[0], hole.b[1], hole.b[2]))
    return out


# --------------------------------------------------------------------------------------------
# Les surfaces lisses : l'eclairage cuit
# --------------------------------------------------------------------------------------------

# La lumiere cuite dans les surfaces rondes : d'en haut, de devant (le nord, z bas) et de la gauche
# vue de face (x haut). Les variantes vont de 50 % (a l'ombre) a 100 % de la texture, par 5 %.
LIGHT = (0.45, 0.75, -0.5)
SHADED = ("cuve", "soudure", "cuve_clair", "jaune", "acier")
FACE_NORMAL = {"east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0),
               "south": (0, 0, 1), "north": (0, 0, -1)}


def lit(tex, normal):
    """La variante eclairee d'une texture pour une surface de cette normale : « cuve_75 »."""
    nx, ny, nz = normal
    lx, ly, lz = LIGHT
    dot = (nx * lx + ny * ly + nz * lz) / (math.sqrt(lx * lx + ly * ly + lz * lz)
                                           * (math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0))
    level = int(round(min(1.0, 0.5 + 0.55 * max(0.0, dot)) * 20)) * 5
    return f"{tex}_{level}"


def radial(phi, slope):
    """La normale d'une surface de revolution : l'azimut phi, la pente (sinus de l'elevation)."""
    c = math.sqrt(max(0.0, 1.0 - slope * slope))
    return (c * math.cos(phi), slope, c * math.sin(phi))


def lathe(y0, y1, r, tex, slope=0.0, top=None, bottom=None):
    """Une tranche de revolution lisse sur l'axe de la cuve : quatre quartiers en marches fines,
    chaque face eclairee comme la surface ronde a cet endroit. slope : la pente des parois (0
    droite, le sinus de l'elevation pour un fond) ; top, bottom : la pente des faces du dessus et du
    dessous quand on les voit (None : cachees)."""
    n = 2 if r <= 4 else 3 if r <= 8 else 5 if r <= 14 else max(6, r // 3)
    st = steps(r, n)
    out = []
    for sx in (1, -1):
        for sz in (1, -1):
            for i, (a, b) in enumerate(st):
                x_in = st[i + 1][0] if i + 1 < len(st) else 0
                if a <= x_in:
                    continue
                b_prev = st[i - 1][1] if i > 0 else 0
                faces = {f: None for f in FACES}
                faces["east" if sx > 0 else "west"] = lit(tex, radial(math.atan2(sz * (b_prev + b) / 2.0, sx * a),
                                                                      slope))
                faces["south" if sz > 0 else "north"] = lit(tex, radial(math.atan2(sz * b, sx * (x_in + a) / 2.0),
                                                                        slope))
                mid = math.atan2(sz * (b_prev + b) / 2.0, sx * (x_in + a) / 2.0)
                if top is not None:
                    faces["up"] = lit(tex, radial(mid, top))
                if bottom is not None:
                    faces["down"] = lit(tex, radial(mid, bottom))
                xs = sorted((CX + sx * x_in, CX + sx * a))
                zs = sorted((CZ, CZ + sz * b))
                out.append(Box(xs[0], y0, zs[0], xs[1], y1, zs[1], tex, faces=faces, shade=False))
    return out


def lathe_dome(y_base, radius, tex, up=True, step=3):
    """Un fond hemispherique lisse : vers le haut (couvercle) ou vers le bas (fond de cuve)."""
    out = []
    h = 0
    sign = 1.0 if up else -1.0
    while h < radius - 1:
        h1 = min(radius, h + step)
        mid = (h + h1) / 2.0
        r = max(3, int(round(math.sqrt(max(0.0, radius * radius - mid * mid)))))
        slope = sign * mid / radius
        tread = sign * min(1.0, h1 / radius)
        if up:
            out += lathe(y_base + h, y_base + h1, r, tex, slope, top=tread)
        else:
            out += lathe(y_base - h1, y_base - h, r, tex, slope, bottom=tread)
        h = h1
    return out


def lathe_ring(y0, y1, r_out, r_in, tex, top=1.0, bottom=-1.0):
    """Un anneau lisse : une tranche creusee, les faces du trou eclairees selon leur direction."""
    out = lathe(y0, y1, r_out, tex, top=top, bottom=bottom)
    for hole in slab(y0, y1, r_in, tex):
        out = subtract(out, (hole.a[0], hole.a[1], hole.a[2], hole.b[0], hole.b[1], hole.b[2]),
                       lambda b, face: lit(tex, FACE_NORMAL[face]))
    return out


def decal(face, x0, y0, z0, x1, y1, z1, tex, uv=(0, 0, 16, 16), mini=False, light=0):
    """Un decor plaque sur une face : une boite fine, une seule face, uv explicites."""
    faces = {f: None for f in FACES}
    faces[face] = tex
    return [Box(x0, y0, z0, x1, y1, z1, tex, faces=faces, uv={face: list(uv)}, mini=mini, light=light)]


# --------------------------------------------------------------------------------------------
# Le reacteur : le socle et la cuve
# --------------------------------------------------------------------------------------------

E = 0.15  # l'epaisseur d'un decor (assez pour ne pas scintiller)

# Le profil de la cuve, en pixels (16 par bloc), de bas en haut
SHELL_R = 30          # la virole
NOZZLE_SHELL_R = 32   # la virole porte-tubulures, plus epaisse
FLANGE_R = 36         # les brides de la cuve et du couvercle
HEAD_R = 31           # le couvercle hemispherique
BOTTOM_C = 70         # l'equateur du fond de cuve (le fond descend jusqu'a 40)
SEAMS = (92, 116)     # les soudures circonferentielles de la virole
SHELL_TOP = 138
NOZZLE_TOP = 170
FLANGE_SPLIT = 178    # le joint entre la bride de cuve et celle du couvercle
HEAD_BASE = 186
CRDM_TOP = 230
RIG_TOP = 233
NOZZLE_Y = 152        # l'axe des tubulures : leur bride tient dans la dixieme rangee de cases
NOZZLE_R = 6
NOZZLE_OFF = 16       # deux tubulures par face, a 16 pixels de part et d'autre du milieu

# Les huit tubulures, deux par face, froide puis chaude en tournant (vu de dessus) : les froides
# prennent l'eau alimentaire, les chaudes rendent la vapeur dense (voir EprPorts).
NOZZLES = (("north", CX + NOZZLE_OFF, "froid"), ("north", CX - NOZZLE_OFF, "chaud"),
           ("west", CZ - NOZZLE_OFF, "froid"), ("west", CZ + NOZZLE_OFF, "chaud"),
           ("south", CX - NOZZLE_OFF, "froid"), ("south", CX + NOZZLE_OFF, "chaud"),
           ("east", CZ + NOZZLE_OFF, "froid"), ("east", CZ - NOZZLE_OFF, "chaud"))


def pedestal():
    """Le socle : deux blocs de beton, la porte du sas entre deux hublots sur le recuperateur de
    corium ; une bande de rayures tout autour."""
    out = []
    out += box(0, 0, 0, W, 32, D, "beton", faces={"up": "dalle"})
    out += [Box(0, 28, -E, W, 32, 0, "rayures", faces={f: None for f in FACES if f != "north"}, mini=False),
            Box(0, 28, D, W, 32, D + E, "rayures", faces={f: None for f in FACES if f != "south"}, mini=False),
            Box(-E, 28, 0, 0, 32, D, "rayures", faces={f: None for f in FACES if f != "west"}, mini=False),
            Box(W, 28, 0, W + E, 32, D, "rayures", faces={f: None for f in FACES if f != "east"}, mini=False)]
    out += decal("north", 32, 0, -E, 48, 16, 0, "porte")
    out += decal("north", 17, 16, -E, 31, 28, 0, "hublot", uv=(1, 2, 15, 14))
    out += decal("north", 49, 16, -E, 63, 28, 0, "hublot", uv=(1, 2, 15, 14))
    return out


def cradle(fine=True):
    """Le berceau : un anneau d'acier peint sous le fond de cuve, quatre goussets."""
    out = lathe(32, 42, 22, "jaune", top=1.0) if fine else slab(32, 42, 22, "jaune", faces={"down": None},
                                                                 fine=False)
    for dx, dz in ((-20, 0), (20, 0), (0, -20), (0, 20)):
        x, z = CX + dx, CZ + dz
        out.append(Box(x - 2, 32, z - 2, x + 2, 48, z + 2, "acier", faces={"down": None}))
    return out


def vessel_body(fine=True):
    """Le fond hemispherique (sans traversee, comme sur l'EPR), la virole et ses soudures, la virole
    porte-tubulures : lisses, l'eclairage cuit."""
    if not fine:
        out = dome(BOTTOM_C, SHELL_R, "cuve", up=False, fine=False)
        out += slab(BOTTOM_C, SHELL_TOP, SHELL_R, "cuve", fine=False)
        out += slab(SHELL_TOP, NOZZLE_TOP, NOZZLE_SHELL_R, "cuve", fine=False)
        return out
    out = lathe_dome(BOTTOM_C, SHELL_R, "cuve", up=False)
    y = BOTTOM_C
    for seam in SEAMS:
        out += lathe(y, seam, SHELL_R, "cuve")
        out += lathe(seam, seam + 2, SHELL_R, "soudure")
        y = seam + 2
    out += lathe(y, SHELL_TOP, SHELL_R, "cuve")
    out += lathe(SHELL_TOP, SHELL_TOP + 3, NOZZLE_SHELL_R - 1, "cuve", bottom=-1.0)
    out += lathe(SHELL_TOP + 3, NOZZLE_TOP, NOZZLE_SHELL_R, "cuve", bottom=-1.0)
    return out


def nozzles():
    """Les huit tubulures : un renfort contre la cuve, le tube peint (bleu froid, rouge chaud), et
    au bout une bride ronde d'acier usine, ou se branche le tuyau ; elle tient dans sa case."""
    out = []
    reach = int(math.sqrt(NOZZLE_SHELL_R * NOZZLE_SHELL_R - NOZZLE_OFF * NOZZLE_OFF))
    cy, r = NOZZLE_Y, NOZZLE_R
    for face, along, tex in NOZZLES:
        if face in ("north", "south"):
            inner = CZ - reach if face == "north" else CZ + reach
            z0, z1 = (3, inner - 4) if face == "north" else (inner + 4, D - 3)
            boss = (inner - 4, inner) if face == "north" else (inner, inner + 4)
            out += round_z(boss[0], boss[1], along, cy, r + 2, "cuve")
            out += round_z(z0, z1, along, cy, r, tex)
            fz = (0, 3) if face == "north" else (D - 3, D)
            out += round_z(fz[0], fz[1], along, cy, 8, "cuve_clair")
        else:
            inner = CX + reach if face == "east" else CX - reach
            x0, x1 = (inner + 4, W - 3) if face == "east" else (3, inner - 4)
            boss = (inner, inner + 4) if face == "east" else (inner - 4, inner)
            out += round_x(boss[0], boss[1], cy, along, r + 2, "cuve")
            out += round_x(x0, x1, cy, along, r, tex)
            fx = (W - 3, W) if face == "east" else (0, 3)
            out += round_x(fx[0], fx[1], cy, along, 8, "cuve_clair")
    return out


def flanges(fine=True):
    """Les brides de la cuve et du couvercle, lisses, et le joint sombre entre les deux."""
    if not fine:
        return slab(NOZZLE_TOP, HEAD_BASE, FLANGE_R, "cuve_clair", fine=False)
    out = lathe(NOZZLE_TOP, FLANGE_SPLIT - 1, FLANGE_R, "cuve_clair", bottom=-1.0)
    out += lathe(FLANGE_SPLIT - 1, FLANGE_SPLIT, FLANGE_R - 1, "acier")
    out += lathe(FLANGE_SPLIT, HEAD_BASE, FLANGE_R, "cuve_clair", top=1.0)
    return out


def crdm_positions(limit=20, pitch=5):
    """Les mecanismes de grappes, en quadrillage sur le couvercle (89 sur l'EPR, 49 ici)."""
    pts = []
    for dx in range(-25, 26, pitch):
        for dz in range(-25, 26, pitch):
            if dx * dx + dz * dz <= limit * limit:
                pts.append((dx, dz))
    return pts


def crdms():
    """La foret des mecanismes : l'adaptateur, le carter et ses bobines, l'indicateur de position ;
    a mi-hauteur, la plaque antisismique jaune qui les tient."""
    out = []
    for dx, dz in crdm_positions():
        ys = int(HEAD_BASE + dome_height(HEAD_R, math.hypot(dx, dz))) - 2
        x, z = CX + dx, CZ + dz
        out.append(Box(x - 1, ys, z - 1, x + 2, ys + 5, z + 2, "cuve_clair", faces={"down": None}, mini=False))
        out.append(Box(x - 1, ys + 5, z - 1, x + 1, CRDM_TOP, z + 1, "mecanisme", faces={"down": None},
                       mini=False))
        out.append(Box(x - 1, CRDM_TOP, z - 1, x + 2, CRDM_TOP + 3, z + 2, "acier", faces={"down": None},
                       mini=False))
    out += lathe_ring(212, 214, 23, 21, "jaune")
    return out


def lifting_rig(fine=True):
    """Le palonnier du couvercle : trois jambes sur les oreilles de levage, un anneau, une croix, le
    crochet, et un feu d'obstacle rouge en haut de chaque jambe."""
    out = []
    for deg in (90, 210, 330):
        th = math.radians(deg)
        x = int(round(CX + 31 * math.cos(th)))
        z = int(round(CZ + 31 * math.sin(th)))
        out.append(Box(x - 2, HEAD_BASE, z - 2, x + 2, RIG_TOP, z + 2, "jaune", faces={"down": None}))
        out.append(Box(x - 3, HEAD_BASE, z - 3, x + 3, HEAD_BASE + 4, z + 3, "acier", faces={"down": None}))
        if fine:
            out.append(Box(x - 1, RIG_TOP + 3, z - 1, x + 1, RIG_TOP + 5, z + 1, "feu", light=15, mini=False))
    out += lathe_ring(RIG_TOP, RIG_TOP + 3, 33, 29, "jaune") if fine else ring(RIG_TOP, RIG_TOP + 3, 33, 29,
                                                                               "jaune", fine=False)
    out.append(Box(CX - 29, RIG_TOP, CZ - 2, CX + 29, RIG_TOP + 3, CZ + 2, "jaune"))
    out.append(Box(CX - 2, RIG_TOP, CZ - 29, CX + 2, RIG_TOP + 3, CZ - 2, "jaune"))
    out.append(Box(CX - 2, RIG_TOP, CZ + 2, CX + 2, RIG_TOP + 3, CZ + 29, "jaune"))
    out.append(Box(CX - 3, RIG_TOP + 3, CZ - 3, CX + 3, RIG_TOP + 7, CZ + 3, "acier"))
    return out


def reactor(fine=True):
    """Le reacteur entier ; fine=False : la miniature de l'objet, en marches grossieres."""
    out = pedestal() if fine else box(0, 0, 0, W, 32, D, "beton", faces={"up": "dalle"})
    out += cradle(fine)
    out += vessel_body(fine)
    out += nozzles()
    out += flanges(fine)
    out += lathe_dome(HEAD_BASE, HEAD_R, "cuve") if fine else dome(HEAD_BASE, HEAD_R, "cuve", fine=False)
    if fine:
        out += crdms()
    else:
        out += slab(HEAD_BASE + 20, CRDM_TOP, 18, "mecanisme", fine=False)
    out += lifting_rig(fine)
    return out


BOXES = reactor()
MINI_BOXES = reactor(fine=False)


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
        if not bx.shade:
            el["shade"] = False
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
    """L'objet : le reacteur entier, au dixieme (8 x 24 x 8 pixels), en marches grossieres."""
    s = MINI_SCALE
    ox, oz = 8 - W * s / 2.0, 8 - D * s / 2.0
    oy = 8 - H * s / 2.0
    textures = {}
    elements = []
    for bx in MINI_BOXES:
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

def preview(boxes, tex_images, scale=3, direction=(-1.0, -0.75, 1.0)):
    """Une image du modele : chaque boite ne lance des rayons que sur son ombre a l'ecran ; les faces
    prennent l'ombrage du jeu (dessus 1, nord et sud 0,8, est et ouest 0,6, dessous 0,5), sauf les
    faces lumineuses."""
    f = np.array(direction, dtype=float)
    f /= np.linalg.norm(f)
    right = np.cross(f, [0.0, 1.0, 0.0])
    right /= np.linalg.norm(right)
    up = np.cross(right, f)
    center = np.array([W / 2.0, H / 2.0, D / 2.0])
    radius = math.sqrt(W * W + H * H + D * D) / 2.0 + 4
    n = int(2 * radius * scale)
    best_t = np.full((n, n), np.inf)
    out = np.zeros((n, n, 4), dtype=np.uint8)
    out[...] = (52, 54, 60, 255)
    light = {"north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6, "up": 1.0, "down": 0.5}
    tiles = {k: np.array(v.convert("RGBA")).astype(float) for k, v in tex_images.items()}
    for bx in boxes:
        a_ = np.array(bx.a, dtype=float)
        b_ = np.array(bx.b, dtype=float)
        corners = np.array([[x, y, z] for x in (a_[0], b_[0]) for y in (a_[1], b_[1]) for z in (a_[2], b_[2])])
        if bx.rot is not None:
            c = np.array(bx.center())
            th = math.radians(bx.rot)
            rel = corners - c
            turned = np.stack([rel[:, 0] * math.cos(th) + rel[:, 2] * math.sin(th), rel[:, 1],
                               -rel[:, 0] * math.sin(th) + rel[:, 2] * math.cos(th)], axis=-1) + c
            corners = np.concatenate([corners, turned])
        sx_c = (corners - center) @ right
        sy_c = (corners - center) @ up
        i0 = max(0, int(math.floor(sx_c.min() * scale + n / 2.0)) - 2)
        i1 = min(n, int(math.ceil(sx_c.max() * scale + n / 2.0)) + 2)
        j0 = max(0, int(math.floor(n / 2.0 - sy_c.max() * scale)) - 2)
        j1 = min(n, int(math.ceil(n / 2.0 - sy_c.min() * scale)) + 2)
        if i0 >= i1 or j0 >= j1:
            continue
        jj, ii = np.mgrid[j0:j1, i0:i1]
        sx = (ii - n / 2.0) / scale
        sy = (n / 2.0 - jj) / scale
        origin = center[None, None, :] + sx[..., None] * right + sy[..., None] * up - f * (radius * 3)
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
        sub_best = best_t[j0:j1, i0:i1]
        hit = (tn <= tf) & (tf > 0) & (tn < sub_best)
        if not hit.any():
            continue
        p = o + tn[..., None] * d
        sub_out = out[j0:j1, i0:i1]
        for ax in range(3):
            sel = hit & (axis == ax)
            if not sel.any():
                continue
            dsel = d[sel][:, ax]
            for sign, face in ((1, {0: "west", 1: "down", 2: "north"}[ax]),
                               (-1, {0: "east", 1: "up", 2: "south"}[ax])):
                fs = sel.copy()
                fs[sel] = (dsel > 0) if sign > 0 else (dsel <= 0)
                if not fs.any():
                    continue
                key = bx.face_tex(face)
                if key is None:
                    continue
                tile = tiles[key]
                size = tile.shape[0]
                u, v = auto_uv(p, face, bx)
                ui = np.clip((u * size / 16.0).astype(int), 0, size - 1)
                vi = np.clip((v * size / 16.0).astype(int), 0, size - 1)
                ok = fs & (tile[vi, ui, 3] >= 128)
                col = tile[vi, ui, :3] * (1.0 if bx.light or not bx.shade else light[face])
                sub_out[ok, :3] = np.clip(col[ok], 0, 255).astype(np.uint8)
                sub_best[ok] = tn[ok]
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


# --------------------------------------------------------------------------------------------
# L'ecriture
# --------------------------------------------------------------------------------------------

def png_bytes(img):
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def json_bytes(data):
    return (json.dumps(data, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def used_textures():
    """Les textures que les modeles emploient (les cases, l'objet, la porte, la particule)."""
    names = {"acier", "hublot_corium"} | {"ecran_" + etat for etat in ETATS}
    for bx in BOXES + MINI_BOXES:
        for f in FACES:
            key = bx.face_tex(f)
            if key:
                names.add(key)
    return names


def outputs(images=True):
    """Tous les fichiers ecrits par ce script : {chemin: octets ou image}."""
    files = {}
    tex_images = texture_images(used_textures()) if images else {}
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


def orphans():
    """Les textures du dossier que le script ne peint plus."""
    folder = os.path.join(ASSETS, "textures", DIR)
    if not os.path.isdir(folder):
        return []
    used = used_textures()
    return sorted(os.path.join(folder, name) for name in os.listdir(folder)
                  if name.endswith(".png") and name[:-4] not in used)


def main():
    args = sys.argv[1:]
    images = Image is not None and np is not None
    if not images and "--check" not in args:
        raise SystemExit("Pillow et numpy manquent : 'pip install pillow numpy' pour peindre les textures.")
    files, tex_images, cells = outputs(images)
    if "--check" in args:
        stale = [os.path.relpath(path, ROOT) for path, data in files.items() if not same(path, data)]
        stale += [os.path.relpath(path, ROOT) + " (orpheline)" for path in orphans()]
        if stale:
            for path in stale:
                print(f"::error file={path}::pas a jour : relancer 'python3 -I tools/epr_assets.py'")
            sys.exit(1)
        note = "" if images else " (sans Pillow ni numpy : JSON et Java seulement, pas les textures)"
        print(f"reacteur EPR : {len(files)} fichiers a jour{note}")
        return
    for path, data in files.items():
        os.makedirs(os.path.dirname(path), exist_ok=True)
        if not same(path, data):
            with open(path, "wb") as fh:
                fh.write(data if isinstance(data, bytes) else png_bytes(data))
    for path in orphans():
        os.remove(path)
        print("texture retiree :", os.path.relpath(path, ROOT))
    used = sum(1 for c in cells if cells[c])
    print(f"reacteur EPR : {len(files)} fichiers ecrits, {used} cases dessinees sur "
          f"{SIZE[0] * SIZE[1] * SIZE[2]}, {len(BOXES)} boites")
    if "--preview" in args:
        folder = args[args.index("--preview") + 1]
        os.makedirs(folder, exist_ok=True)
        sheet = Image.new("RGBA", (16 * 8 * 6, 16 * 8 * ((len(tex_images) + 5) // 6)), (40, 40, 40, 255))
        for k, (name, img) in enumerate(tex_images.items()):
            sheet.paste(img.resize((112, 112), Image.LANCZOS), ((k % 6) * 128 + 8, (k // 6) * 128 + 8))
        sheet.save(os.path.join(folder, "epr_textures.png"))
        preview(BOXES, tex_images).save(os.path.join(folder, "epr_avant_gauche.png"))
        preview(BOXES, tex_images, direction=(1.0, -0.75, -1.0)).save(os.path.join(folder, "epr_arriere.png"))
        preview(BOXES, tex_images, direction=(0.0, -0.3, 1.0)).save(os.path.join(folder, "epr_face.png"))
        print("apercus :", folder)


if __name__ == "__main__":
    main()
