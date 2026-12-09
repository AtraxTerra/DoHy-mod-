#!/usr/bin/env python3
"""Les ecrans du jeu aux couleurs de Paladium : les fonds du jar PalaMod 10.3.0 (Paladium Games).

    python3 -I tools/paladium_containers.py --import <PalaMod-10.3.0 : le jar ou son dossier extrait>
    python3 -I tools/paladium_containers.py --check

PalaMod remplace les fonds des ecrans du jeu (assets/minecraft/textures/gui/container) par les siens,
dessines sur la disposition de la 1.7.10. DoHy fait de meme, dans son propre namespace minecraft :

  - le coffre (generic_54), l'etabli, le four, l'entonnoir, le distributeur et la balise ont garde
    leur disposition : leurs fonds en parchemin rouge (huit fois plus fins que ceux du jeu, 2048 x 2048
    pour une grille de 256) passent tels quels ; le haut-fourneau et le fumoir prennent celui du four,
    la boite de shulker celui d'un coffre de trois rangees (le haut, puis l'inventaire) ;
  - la flamme et la fleche du four (a droite du fond, comme en 1.7.10) deviennent les images
    separees du jeu (sprites container/<four>/lit_progress et burn_progress) ;
  - l'inventaire du joueur est celui de PalaMod (inventory.png : le bois, les lianes et le P de
    Paladium, 677 x 677), passe a quatre pixels par pixel d'interface. Sa disposition a bouge depuis
    la 1.7.10 : la grille de craft, sa fleche et le resultat montent de 8 pixels et glissent de 10
    vers la droite, le cadre du personnage perd 3 pixels de large et la seconde main a sa case. Le
    bloc d'origine est efface (le fond y est reconstruit le long de sa bande claire, en diagonale),
    puis repose a sa place de la 26.2 avec ses ombres ; la case de la seconde main est celle du
    resultat. Ce qui sort du panneau (les effets de la 1.7.10) est retire : la 26.2 a ses images.
  - les grands fonds sont lisses ({"texture": {"blur": true}}) : l'ecran les reduit.

Le jar n'est pas dans le depot : --import ne sert qu'a le reprendre, la CI ne fait que --check.
Credit dans le README (« Credits des textures »). L'inventaire est dessine par
client/ui/screen/KitInventoryScreen.java ; les autres ecrans sont ceux du jeu.
"""

import io
import os
import struct
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "minecraft", "textures", "gui")
JAR = "assets/minecraft/textures/gui/container/"
SCALE = 8
CANVAS = (2048, 2048)

# Les fonds repris tels quels : l'image ecrite -> l'image du jar.
COPIES = {
    "container/generic_54.png": "generic_54.png",
    "container/crafting_table.png": "crafting_table.png",
    "container/furnace.png": "furnace.png",
    "container/blast_furnace.png": "furnace.png",
    "container/smoker.png": "furnace.png",
    "container/hopper.png": "hopper.png",
    "container/dispenser.png": "dispenser.png",
    "container/beacon.png": "beacon.png",
}
# Les images du four, decoupees dans son fond (pixels d'interface de la 1.7.10) -> leur taille ecrite.
SPRITES = {
    "lit_progress": ((176, 0, 14, 14), (112, 112)),
    "burn_progress": ((176, 14, 24, 16), (192, 128)),
}
FURNACES = ("furnace", "blast_furnace", "smoker")
INVENTORY = (1024, 1024)
COMPOSED = {
    "container/shulker_box.png": CANVAS,
    "container/inventory.png": INVENTORY,
}
SMOOTH = '{\n  "texture": {\n    "blur": true,\n    "clamp": true\n  }\n}\n'


def expected():
    """Chaque fichier ecrit et sa taille (None : un .mcmeta)."""
    sizes = {name: CANVAS for name in COPIES}
    sizes.update(COMPOSED)
    for name in list(sizes):
        sizes[name + ".mcmeta"] = None
    for furnace in FURNACES:
        for sprite, (_box, size) in SPRITES.items():
            sizes["sprites/container/%s/%s.png" % (furnace, sprite)] = size
    return sizes


def png_size(path):
    """La taille d'un PNG, lue dans son en-tete (sans Pillow : la CI n'en a pas besoin)."""
    with open(path, "rb") as handle:
        head = handle.read(24)
    if len(head) < 24 or head[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", head[16:24])


def read(source, name):
    """Une image du jar, ou du dossier ou il a ete extrait."""
    from PIL import Image
    if os.path.isdir(source):
        return Image.open(os.path.join(source, JAR, name))
    with zipfile.ZipFile(source) as archive:
        return Image.open(io.BytesIO(archive.read(JAR + name)))


def box(x, y, width, height):
    """Un rectangle en pixels d'interface, dans l'image huit fois plus fine."""
    return (x * SCALE, y * SCALE, (x + width) * SCALE, (y + height) * SCALE)


def px(value):
    """Un pixel d'interface en pixels de l'image huit fois plus fine."""
    return int(round(value * SCALE))


def inpaint_along(pixels, rect, direction):
    """Efface un rectangle (pixels d'interface) : chaque point prend, le long de la direction donnee,
    la moyenne ponderee des bords ou elle entre et sort du rectangle.

    Le long de la bande claire du fond, la bande est ainsi prolongee telle quelle. Les bords sont lus
    sur trois pixels, lisses le long du bord : le grain, prolonge tel quel, laisserait des stries.
    """
    import numpy
    x0, y0, x1, y1 = (px(value) for value in rect)
    dx, dy = direction
    norm = (dx * dx + dy * dy) ** 0.5
    dx, dy = dx / norm, dy / norm
    if not dx > 0 > dy:
        raise ValueError("direction : vers le haut a droite")

    def smooth(values, sigma=4.0):
        radius = int(sigma * 3)
        kernel = numpy.exp(-0.5 * (numpy.arange(-radius, radius + 1) / sigma) ** 2)
        kernel /= kernel.sum()
        padded = numpy.pad(values, ((radius, radius), (0, 0)), mode="edge")
        return numpy.stack([numpy.convolve(padded[:, c], kernel, mode="valid") for c in range(values.shape[1])],
                           axis=1)

    top = smooth(pixels[y0 - 3:y0, x0 - 1:x1 + 1].mean(axis=0))
    bottom = smooth(pixels[y1:y1 + 3, x0 - 1:x1 + 1].mean(axis=0))
    left = smooth(pixels[y0 - 1:y1 + 1, x0 - 3:x0].mean(axis=1))
    right = smooth(pixels[y0 - 1:y1 + 1, x1:x1 + 3].mean(axis=1))

    def sample(profile, position, start):
        position = numpy.clip(position - start, 0, len(profile) - 1)
        low = numpy.floor(position).astype(int)
        high = numpy.minimum(low + 1, len(profile) - 1)
        fraction = (position - low)[..., None]
        return profile[low] * (1 - fraction) + profile[high] * fraction

    ys, xs = numpy.mgrid[y0:y1, x0:x1].astype(float) + 0.5
    # Vers le haut a droite : sortie par la droite ou par le haut.
    to_right, to_top = (x1 - xs) / dx, (ys - y0) / -dy
    ahead = numpy.minimum(to_right, to_top)
    first = numpy.where((to_right <= to_top)[..., None], sample(right, ys + ahead * dy, y0 - 1),
                        sample(top, xs + ahead * dx, x0 - 1))
    # Vers le bas a gauche : sortie par la gauche ou par le bas.
    to_left, to_bottom = (xs - x0) / dx, (y1 - ys) / -dy
    behind = numpy.minimum(to_left, to_bottom)
    second = numpy.where((to_left <= to_bottom)[..., None], sample(left, ys - behind * dy, y0 - 1),
                         sample(bottom, xs - behind * dx, x0 - 1))
    weight = (behind / (ahead + behind))[..., None]
    pixels[y0:y1, x0:x1] = first * weight + second * (1 - weight)


def paste(target, source, rect, offset, alpha):
    """Pose source[rect] en rect + offset (pixels d'interface), melange selon alpha (la forme du rect)."""
    x0, y0, x1, y1 = (px(value) for value in rect)
    ox, oy = px(offset[0]), px(offset[1])
    alpha = alpha[..., None]
    region = target[y0 + oy:y1 + oy, x0 + ox:x1 + ox]
    target[y0 + oy:y1 + oy, x0 + ox:x1 + ox] = source[y0:y1, x0:x1] * alpha + region * (1 - alpha)


def inventory(source):
    """L'inventaire de la 26.2 sur celui de PalaMod (voir l'en-tete)."""
    import numpy
    from PIL import Image
    original = numpy.asarray(read(source, "inventory.png").convert("RGBA").resize(CANVAS, Image.LANCZOS))
    original = original.astype(numpy.float64)
    pixels = original.copy()

    def ramp(values, start, end):
        """0 avant start, 1 apres end (ou l'inverse si end < start)."""
        return numpy.clip((values - start) / (end - start), 0, 1)

    # Le cadre du personnage passe de 52 a 49 pixels de large : sa droite glisse de 3 pixels, avec le
    # fond qui la suit, fondu sur les bords (le bas des lianes et du bois en haut, le fond a droite).
    strip = (73, 5, 84.75, 82.5)
    xs = (numpy.arange(px(strip[0]), px(strip[2])) + 0.5) / SCALE - 3
    ys = (numpy.arange(px(strip[1]), px(strip[3])) + 0.5) / SCALE
    alpha = ramp(xs, 81.75, 79.75)[None, :] * ramp(ys, 5.0, 6.25)[:, None] * ramp(ys, 82.5, 81.0)[:, None]
    paste(pixels, original.copy(), strip, (-3, 0), alpha)

    # Le bloc du craft (grille, fleche, resultat et leurs ombres) : efface le long de la bande claire,
    # en diagonale, puis repose 10 pixels a droite et 8 plus haut. Ce qui s'ecarte du fond reconstruit
    # est le bloc ; le reste du rectangle garde le fond deja la.
    before = pixels.copy()
    block = (84, 24, 163, 64)
    inpaint_along(pixels, block, (1, -1))
    difference = numpy.abs(before[..., :3] - pixels[..., :3]).max(axis=2)
    shape = ramp(difference, 6.0, 18.0)
    pieces = numpy.zeros_like(shape)
    for left, top, right, bottom in ((84, 24, 124.5, 64), (122.5, 33, 142.5, 56), (141, 33, 163, 57)):
        pieces[px(top):px(bottom), px(left):px(right)] = 1
    shape *= pieces
    paste(pixels, before, block, (10, -8), shape[px(block[1]):px(block[3]), px(block[0]):px(block[2])])

    # La seconde main : la case du resultat, en (76, 61), sans son ombre de gauche (sur le cadre).
    result = (141, 33, 163, 57)
    alpha = shape[px(result[1]):px(result[3]), px(result[0]):px(result[2])].copy()
    alpha[:, :px(143 - result[0])] = 0
    paste(pixels, before, result, (-67, 26), alpha)

    # Rien hors du panneau.
    pixels[px(166):, :, 3] = 0
    pixels[:, px(176):, 3] = 0
    image = Image.fromarray(numpy.clip(numpy.round(pixels), 0, 255).astype(numpy.uint8), "RGBA")
    return image.resize(INVENTORY, Image.LANCZOS)


def shulker(source):
    """Un coffre de trois rangees : les 71 pixels du haut, puis les 96 de l'inventaire."""
    from PIL import Image
    chest = read(source, "generic_54.png").convert("RGBA")
    image = Image.new("RGBA", CANVAS, (0, 0, 0, 0))
    image.paste(chest.crop(box(0, 0, 176, 71)), (0, 0))
    image.paste(chest.crop(box(0, 126, 176, 96)), (0, 71 * SCALE))
    return image


def write(image, name):
    path = os.path.join(OUT, name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    image.save(path, optimize=True)
    if not name.startswith("sprites/"):
        with open(path + ".mcmeta", "w", encoding="utf-8", newline="\n") as handle:
            handle.write(SMOOTH)


def import_from(source):
    for name, jar_name in COPIES.items():
        write(read(source, jar_name), name)
    write(shulker(source), "container/shulker_box.png")
    write(inventory(source), "container/inventory.png")
    furnace = read(source, "furnace.png").convert("RGBA")
    for sprite, ((x, y, width, height), size) in SPRITES.items():
        piece = furnace.crop(box(x, y, width, height))
        for name in FURNACES:
            write(piece, "sprites/container/%s/%s.png" % (name, sprite))
        if piece.size != size:
            raise SystemExit("%s : %s au lieu de %s" % (sprite, piece.size, size))


def problems():
    found = []
    for name, size in expected().items():
        path = os.path.join(OUT, name)
        if not os.path.exists(path):
            found.append("%s absent (--import PalaMod-10.3.0)" % name)
        elif size is not None and png_size(path) != size:
            found.append("%s fait %s au lieu de %s" % (name, png_size(path), size))
    return found


def main():
    if "--import" in sys.argv and "--check" not in sys.argv:
        import_from(sys.argv[sys.argv.index("--import") + 1])
    stale = problems()
    if stale:
        for line in stale:
            print("::error::Ecrans du jeu de PalaMod : %s. Lance 'python3 -I tools/paladium_containers.py'." % line)
        sys.exit(1)
    print("Ecrans du jeu de PalaMod : %d fichiers a jour" % len(expected()))


if __name__ == "__main__":
    main()
