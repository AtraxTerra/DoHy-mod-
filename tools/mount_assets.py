#!/usr/bin/env python3
"""Les ecrans officiels de la monture (Mount 6.1.0, Paladium Games) : l'accueil, l'inventaire et l'enclos.

    python3 -I tools/mount_assets.py --import <Mount-6.1.0 : le jar ou son dossier extrait>
    python3 -I tools/mount_assets.py --check

Le jar n'est pas dans le depot : --import ne sert qu'a le reprendre, la CI ne fait que --check.
Credit dans le README (« Credits des textures »). Les fonds (1920 x 1080, le plan de Zephyr-UI)
passent en 256 couleurs, comme ceux du golem ; les petites pieces restent telles quelles. Les icones en
pixel art (vie, competences, croix) ne sont pas lissees ; les fonds, les cases et les hexagones le
sont (un .mcmeta). Les ecrans sont client/ui/screen/MountHomeScreen.java, MountInventoryScreen.java et
MountBarnScreen.java.

L'inventaire est un ecran de conteneur, au pixel de l'interface : son fond est decoupe au panneau
(171, 95 du plan, deux colonnes vides a droite pour tomber sur 1580 = 395 x 4), et le fondu du bas
au rectangle qu'il occupe. A l'echelle 4, un pixel du jar par pixel de l'ecran.
"""

import io
import json
import os
import struct
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "dohy", "textures", "gui", "kit", "mount")
JAR = "assets/mount/textures/gui/"

PLANE = (1920, 1080)

# L'image du mod -> (l'image du jar, la taille, en 256 couleurs ?, lissee ?, la decoupe dans le plan ou
# None pour l'image entiere).
PIECES = {
    "home": ("home/background.png", PLANE, True, True, None),
    "field": ("buttons/field.png", (307, 83), False, True, None),
    "field_focused": ("buttons/field_focused.png", (312, 88), False, True, None),
    "close": ("buttons/close.png", (45, 45), False, False, None),
    "close_hover": ("buttons/close_hover.png", (45, 45), False, False, None),
    "item": ("icons/item.png", (161, 161), False, True, None),
    # L'inventaire (UIMountInventory) : le panneau, le fondu sur le bas des listes, les cases.
    "inventory": ("inventory/background.png", (1580, 888), True, True, (171, 95, 1751, 983)),
    "inventory_fade": ("inventory/foreground.png", (838, 84), False, True, (805, 813, 1643, 897)),
    "slot": ("barn/container/slot.png", (112, 112), False, True, None),
    "slot_locked": ("inventory/slot_locked.png", (88, 88), False, True, None),
    # L'enclos (UIBarn, « ETABLE ») : le fond, la ligne choisie, les icones et le bandage.
    "barn": ("barn/background.png", PLANE, True, True, None),
    "barn_row": ("barn/slot.png", (600, 94), False, True, None),
    "bandage": ("barn/bandage.png", (71, 71), False, False, None),
    "stats": ("icons/stats.png", (40, 40), False, False, None),
    "health": ("icons/health.png", (40, 40), False, False, None),
    "gem": ("buttons/gem.png", (15, 14), False, False, None),
    "heal": ("buttons/heal.png", (15, 16), False, False, None),
    "mount": ("buttons/mount.png", (15, 13), False, False, None),
}
for _species in ("dancarok", "ravirok", "tedarok"):
    PIECES["species_" + _species] = ("icons/%s.png" % _species, (42, 42), False, False, None)
for _bar in ("lvl", "xp", "hp"):
    PIECES["hexa_%s_empty" % _bar] = ("icons/progress/%s/empty.png" % _bar, (157, 193), False, True, None)
    PIECES["hexa_%s_fill" % _bar] = ("icons/progress/%s/fill.png" % _bar, (157, 193), False, True, None)
for _health in ("25", "50", "75", "100"):
    PIECES["health_" + _health] = ("icons/health/%s.png" % _health, (10, 10), False, False, None)

MCMETA = json.dumps({"texture": {"blur": True, "clamp": True}}, indent=2) + "\n"


def png_size(path):
    """La taille d'un PNG, lue dans son en-tete (sans Pillow : la CI n'en a pas besoin)."""
    with open(path, "rb") as handle:
        head = handle.read(24)
    if len(head) < 24 or head[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", head[16:24])


def read(source, name):
    from PIL import Image
    if os.path.isdir(source):
        return Image.open(os.path.join(source, JAR, name))
    with zipfile.ZipFile(source) as archive:
        return Image.open(io.BytesIO(archive.read(JAR + name)))


def paint(image, path):
    """Un grand fond en 256 couleurs : 255 pour le dessin, la derniere pour le transparent."""
    from PIL import Image
    alpha = image.getchannel("A")
    picture = image.convert("RGB").quantize(255, method=Image.Quantize.MEDIANCUT,
                                            dither=Image.Dither.FLOYDSTEINBERG)
    palette = picture.getpalette()[:255 * 3]
    picture.putpalette(palette + [0, 0, 0] * (256 - len(palette) // 3))
    picture.paste(255, (0, 0) + picture.size, alpha.point(lambda value: 255 if value < 128 else 0))
    picture.save(path, optimize=True, transparency=255)


def import_from(source):
    os.makedirs(OUT, exist_ok=True)
    for name, (jar_name, size, quantized, smooth, box) in PIECES.items():
        image = read(source, jar_name).convert("RGBA")
        expected = PLANE if box else size
        if image.size != expected:
            raise SystemExit("%s : %s au lieu de %s" % (jar_name, image.size, expected))
        if box:
            image = image.crop(box)
        path = os.path.join(OUT, name + ".png")
        if quantized:
            paint(image, path)
        else:
            image.save(path, optimize=True)
        meta = path + ".mcmeta"
        if smooth:
            with open(meta, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(MCMETA)
        elif os.path.exists(meta):
            os.remove(meta)


def problems():
    found = []
    for name, (_jar_name, size, _quantized, smooth, _box) in PIECES.items():
        path = os.path.join(OUT, name + ".png")
        if not os.path.exists(path):
            found.append("%s.png absent (--import Mount-6.1.0)" % name)
        elif png_size(path) != size:
            found.append("%s.png fait %s au lieu de %s" % (name, png_size(path), size))
        meta = path + ".mcmeta"
        if smooth and (not os.path.exists(meta) or open(meta, encoding="utf-8").read() != MCMETA):
            found.append("%s.png.mcmeta manque ou differe" % name)
        if not smooth and os.path.exists(meta):
            found.append("%s.png.mcmeta en trop (pixel art)" % name)
    return found


def main():
    if "--import" in sys.argv and "--check" not in sys.argv:
        import_from(sys.argv[sys.argv.index("--import") + 1])
    stale = problems()
    if stale:
        for line in stale:
            print("::error::Ecrans de la monture : %s. Lance 'python3 -I tools/mount_assets.py'." % line)
        sys.exit(1)
    print("Ecrans de la monture : %d images a jour" % len(PIECES))


if __name__ == "__main__":
    main()
