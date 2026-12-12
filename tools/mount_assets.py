#!/usr/bin/env python3
"""Les ecrans officiels de la monture (Mount 6.1.0, Paladium Games) : l'accueil.

    python3 -I tools/mount_assets.py --import <Mount-6.1.0 : le jar ou son dossier extrait>
    python3 -I tools/mount_assets.py --check

Le jar n'est pas dans le depot : --import ne sert qu'a le reprendre, la CI ne fait que --check.
Credit dans le README (« Credits des textures »). Le fond (1920 x 1080, le plan de Zephyr-UI) passe
en 256 couleurs, comme ceux du golem ; les petites pieces restent telles quelles. Les icones en pixel
art (vie, competences, croix) ne sont pas lissees ; le fond et les hexagones le sont (un .mcmeta).
L'ecran est client/ui/screen/MountHomeScreen.java.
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

# L'image du mod -> (l'image du jar, la taille, en 256 couleurs ?, lissee ?).
PIECES = {
    "home": ("home/background.png", (1920, 1080), True, True),
    "field": ("buttons/field.png", (307, 83), False, True),
    "field_focused": ("buttons/field_focused.png", (312, 88), False, True),
    "close": ("buttons/close.png", (45, 45), False, False),
    "close_hover": ("buttons/close_hover.png", (45, 45), False, False),
    "item": ("icons/item.png", (161, 161), False, True),
}
for _bar in ("lvl", "xp", "hp"):
    PIECES["hexa_%s_empty" % _bar] = ("icons/progress/%s/empty.png" % _bar, (157, 193), False, True)
    PIECES["hexa_%s_fill" % _bar] = ("icons/progress/%s/fill.png" % _bar, (157, 193), False, True)
for _health in ("25", "50", "75", "100"):
    PIECES["health_" + _health] = ("icons/health/%s.png" % _health, (10, 10), False, False)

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
    for name, (jar_name, size, quantized, smooth) in PIECES.items():
        image = read(source, jar_name).convert("RGBA")
        if image.size != size:
            raise SystemExit("%s : %s au lieu de %s" % (jar_name, image.size, size))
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
    for name, (_jar_name, size, _quantized, smooth) in PIECES.items():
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
