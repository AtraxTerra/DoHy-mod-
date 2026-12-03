#!/usr/bin/env python3
"""PalaCommunityEvent : les images des evenements communautaires.

    python3 -I tools/community_assets.py --import PalaCommunityEvent-2.4.0.pala
    python3 -I tools/community_assets.py --check

Les images viennent du jar PalaCommunityEvent 2.4.0 (Paladium Games), fourni par le joueur ; credit
dans le README (« Credits des textures »). Le jar n'est pas dans le depot : --import ne sert qu'a
les reprendre, la CI ne fait que --check.

Ce que --import reprend, pour chacun des sept themes de data/community_events.json :

  - le fond de l'ecran (background.png), ramene a 1 040 pixels de large (celui de la
    galette pese 2 Mo a 1 560) ; les fonds vides du jar (entierement transparents : la course au
    trixium, le Summer Rush, aout) ne sont pas repris, l'ecran dessine alors le sien ;
  - l'embleme du theme (icon.png), 64 pixels au plus, au centre d'un carre de 64 ;
  - la case du depot et son survol (depositslot.png, depositslot_hover.png), 133
    pixels au plus (celles du pirate et d'aout en font 706) ;

et, pour tous, la case des petits paliers (common/slot.png et son survol), 128 pixels.

Le theme d'exemple du jar (example) n'est pas repris.
"""
import io
import json
import os
import struct
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "dohy", "textures", "gui", "community")
EVENTS = os.path.join(ROOT, "data", "community_events.json")
JAR = "assets/palacommunityevent/textures/gui/"

BACKGROUND_WIDTH = 1040
ICON_MAX = 64
SLOT_MAX = 133
STEP_SIZE = 128


def themes():
    """Les themes des evenements du fichier, dans son ordre."""
    events = json.load(open(EVENTS, encoding="utf-8"))["events"]
    seen = []
    for event in events:
        if event["theme"] not in seen:
            seen.append(event["theme"])
    return seen


def png_size(data):
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", data[16:24])


def png_bytes(image):
    buffer = io.BytesIO()
    image.save(buffer, format="PNG", optimize=True)
    return buffer.getvalue()


def write(relative, data):
    path = os.path.join(OUT, relative)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as handle:
        handle.write(data)


def fit(image, limit):
    """Ramene une image a limit pixels au plus de cote."""
    from PIL import Image

    if max(image.size) <= limit:
        return image
    ratio = limit / max(image.size)
    return image.resize((max(1, round(image.width * ratio)), max(1, round(image.height * ratio))), Image.LANCZOS)


def square(image, size):
    """L'image au centre d'un carre transparent de size pixels : l'ecran dessine tous les emblemes pareil."""
    from PIL import Image

    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(image, ((size - image.width) // 2, (size - image.height) // 2))
    return canvas


def import_from(jar):
    from PIL import Image

    written = 0
    with zipfile.ZipFile(jar) as archive:
        names = set(archive.namelist())

        def image(source):
            if source not in names:
                raise SystemExit("%s absent du jar %s" % (source, jar))
            data = archive.read(source)
            if png_size(data) is None:
                raise SystemExit("%s : pas un PNG" % source)
            return Image.open(io.BytesIO(data)).convert("RGBA")

        for theme in themes():
            background = image(JAR + theme + "/background.png")
            if background.getextrema()[3][1] > 0:
                height = round(background.height * BACKGROUND_WIDTH / background.width)
                write(theme + "/background.png",
                      png_bytes(background.resize((BACKGROUND_WIDTH, height), Image.LANCZOS)))
                written += 1
            elif os.path.exists(os.path.join(OUT, theme, "background.png")):
                os.remove(os.path.join(OUT, theme, "background.png"))
            write(theme + "/icon.png", png_bytes(square(fit(image(JAR + theme + "/icon.png"), ICON_MAX), ICON_MAX)))
            write(theme + "/deposit.png", png_bytes(fit(image(JAR + theme + "/depositslot.png"), SLOT_MAX)))
            write(theme + "/deposit_hover.png",
                  png_bytes(fit(image(JAR + theme + "/depositslot_hover.png"), SLOT_MAX)))
            written += 3
        for name, target in (("slot", "step"), ("slot_hover", "step_hover")):
            write("common/%s.png" % target, png_bytes(fit(image(JAR + "common/%s.png" % name), STEP_SIZE)))
            written += 1
    print("PalaCommunityEvent : %d images reprises de %s" % (written, os.path.basename(jar)))


def expected():
    """Les images que l'ecran attend (le fond est facultatif : un theme sans fond dessine le sien)."""
    paths = []
    for theme in themes():
        paths += [theme + "/icon.png", theme + "/deposit.png", theme + "/deposit_hover.png"]
    return paths + ["common/step.png", "common/step_hover.png"]


def main():
    check = "--check" in sys.argv
    jar = sys.argv[sys.argv.index("--import") + 1] if "--import" in sys.argv else None
    if jar and not check:
        import_from(jar)
    missing = [path for path in expected() if not os.path.exists(os.path.join(OUT, path))]
    if missing:
        for path in missing:
            print("::error::PalaCommunityEvent : %s absent. Lance 'python3 -I tools/community_assets.py --import "
                  "PalaCommunityEvent-2.4.0.pala'." % path)
        sys.exit(1)
    backgrounds = sum(1 for theme in themes() if os.path.exists(os.path.join(OUT, theme, "background.png")))
    print("PalaCommunityEvent : %d themes, %d fonds, les cases et les emblemes a jour" % (len(themes()), backgrounds))


if __name__ == "__main__":
    main()
