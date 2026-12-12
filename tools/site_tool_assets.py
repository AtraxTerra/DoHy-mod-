#!/usr/bin/env python3
"""L'icone de l'outil de chantier du coequipier (dohy:outil_chantier), dessinee ici.

Une equerre de macon en acier (ses graduations) et un cordeau rouge et blanc tendu
entre ses deux bouts : 16 x 16, dessin original.

    python3 -I tools/site_tool_assets.py
"""
import pathlib

from PIL import Image

OUT = pathlib.Path("src/main/resources/assets/dohy/textures/item/outil_chantier.png")

OUTLINE = (44, 46, 52, 255)
STEEL = (196, 202, 210, 255)
LIGHT = (232, 236, 242, 255)
TICK = (92, 98, 110, 255)
RED = (214, 52, 44, 255)
WHITE = (246, 240, 228, 255)
PEG = (150, 104, 58, 255)
PEG_DARK = (104, 70, 38, 255)


def main():
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = image.load()

    # L'equerre : le bras debout (x 2..4, y 1..13) et le bras couche (x 2..14, y 11..13).
    for y in range(1, 14):
        for x in range(2, 5):
            px[x, y] = OUTLINE
    for y in range(11, 14):
        for x in range(2, 15):
            px[x, y] = OUTLINE
    for y in range(2, 13):
        px[3, y] = STEEL
    for x in range(3, 14):
        px[x, 12] = STEEL
    # le reflet du metal
    for y in range(2, 11):
        if y % 3 == 2:
            px[3, y] = LIGHT
    # les graduations : un trait tous les deux pixels, sur le bord interieur
    for y in range(3, 11, 2):
        px[4, y] = TICK
    for x in range(6, 14, 2):
        px[x, 11] = TICK

    # Le cordeau : du haut du bras debout au bout du bras couche, rouge et blanc en alternance.
    points = []
    x0, y0, x1, y1 = 5, 2, 13, 10
    steps = max(abs(x1 - x0), abs(y1 - y0))
    for i in range(steps + 1):
        points.append((round(x0 + (x1 - x0) * i / steps), round(y0 + (y1 - y0) * i / steps)))
    for i, (x, y) in enumerate(points):
        px[x, y] = RED if (i // 2) % 2 == 0 else WHITE

    # Le piquet ou le cordeau est noue, en haut a droite du bout couche.
    for y in range(8, 11):
        px[14, y] = PEG_DARK
    px[14, 7] = PEG
    px[13, 8] = PEG

    OUT.parent.mkdir(parents=True, exist_ok=True)
    image.save(OUT)
    print(f"{OUT} : 16 x 16")


if __name__ == "__main__":
    main()
