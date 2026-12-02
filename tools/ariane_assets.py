#!/usr/bin/env python3
"""Ariane : la mascotte et la boite de dialogue du didacticiel d'Arty.

    python3 -I tools/ariane_assets.py --import Ariane-3.7.0.pala
    python3 -I tools/ariane_assets.py --check

Les images viennent du jar Ariane 3.7.0 (Paladium Games), fourni par le joueur ; credit dans le
README (« Credits des textures »). Le jar n'est pas dans le depot : --import ne sert qu'a les
reprendre, la CI ne fait que --check.

Ce que --import reprend :

  - les quatorze visages d'Arty (textures/mascot) : 1 913 a 2 130 pixels de large, poses en bas a
    droite d'un meme cadre de 2 130 x 1 920 (le bras tendu de « show » et de « what » depasse a
    gauche, le corps reste a sa place d'un visage a l'autre), puis ramenes a 568 x 512 ;
  - la boite de dialogue (textures/gui/dialog/background.png, 1 252 x 342, l'etiquette « ARTY »)
    et la fleche « passer » (skip.png, 35 x 35), telles quelles.
"""
import io
import os
import struct
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "dohy", "textures", "gui", "ariane")
JAR = "assets/ariane/textures/"

EXPRESSIONS = ["base", "angry", "cling", "cry", "happy", "love", "shocked", "shy", "sleepy", "super_happy",
               "upset", "whoops", "show", "what"]
FRAME = (2130, 1920)
MASCOT = (568, 512)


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


def import_from(jar):
    from PIL import Image

    with zipfile.ZipFile(jar) as archive:
        names = set(archive.namelist())

        def read(source):
            if source not in names:
                raise SystemExit("%s absent du jar %s" % (source, jar))
            data = archive.read(source)
            if png_size(data) is None:
                raise SystemExit("%s : pas un PNG" % source)
            return data

        for name in EXPRESSIONS:
            image = Image.open(io.BytesIO(read(JAR + "mascot/%s.png" % name))).convert("RGBA")
            if image.width > FRAME[0] or image.height != FRAME[1]:
                raise SystemExit("visage %s : %s, plus grand que le cadre %s" % (name, image.size, FRAME))
            frame = Image.new("RGBA", FRAME, (0, 0, 0, 0))
            frame.alpha_composite(image, (FRAME[0] - image.width, 0))
            write("mascot/%s.png" % name, png_bytes(frame.resize(MASCOT, Image.LANCZOS)))
        write("dialog.png", read(JAR + "gui/dialog/background.png"))
        write("skip.png", read(JAR + "gui/dialog/skip.png"))
    print("Ariane : %d visages, la boite de dialogue et la fleche repris de %s" % (len(EXPRESSIONS),
                                                                                os.path.basename(jar)))


def expected():
    return ["mascot/%s.png" % name for name in EXPRESSIONS] + ["dialog.png", "skip.png"]


def main():
    check = "--check" in sys.argv
    jar = sys.argv[sys.argv.index("--import") + 1] if "--import" in sys.argv else None
    if jar and not check:
        import_from(jar)
    missing = [path for path in expected() if not os.path.exists(os.path.join(OUT, path))]
    if missing:
        for path in missing:
            print("::error::Ariane : %s absent. Lance 'python3 -I tools/ariane_assets.py --import Ariane-3.7.0.pala'."
                  % path)
        sys.exit(1)
    print("Ariane : les %d visages d'Arty et la boite de dialogue a jour" % len(EXPRESSIONS))


if __name__ == "__main__":
    main()
