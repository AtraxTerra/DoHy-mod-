#!/usr/bin/env python3
"""Les icones des menus de Berskar, en pixel art : 16 x 16, agrandies a 64 x 64.

Le menu principal (/menu) montre une icone par menu, comme celui de Paladium, et la
colonne de droite de l'inventaire en prend cinq, au choix du joueur. Les cinq icones
de la colonne d'origine (inv_shop, inv_contracts, inv_bank, inv_faction, inv_jobs)
viennent de la maquette fournie et restent telles quelles ; ce script dessine les
autres, dans le meme esprit : une figure franche, un contour sombre d'un pixel.

Chaque icone est une grille de 16 lignes de 16 caracteres ; un caractere est une
couleur de la palette, le point est transparent. Le contour se pose tout seul autour
de la figure.

Usage :
    python3 -I tools/menu_icons.py            # ecrit les icones
    python3 -I tools/menu_icons.py --check    # verifie qu'elles sont a jour
    python3 -I tools/menu_icons.py --preview DIR   # une planche agrandie, pour les relire
"""
import argparse
import io
import pathlib
import sys

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "src" / "main" / "resources" / "assets" / "dohy" / "textures" / "gui" / "kit"
SCALE = 4
OUTLINE = (27, 24, 21, 255)

PALETTE = {
    "k": (32, 28, 26),
    # or
    "Y": (255, 224, 102), "y": (242, 182, 50), "o": (184, 118, 28),
    # bois
    "C": (176, 122, 72), "B": (138, 90, 51), "b": (94, 58, 31),
    # rouge
    "P": (255, 120, 120), "R": (224, 49, 49), "r": (166, 30, 30),
    # vert
    "H": (143, 240, 122), "G": (70, 201, 58), "g": (35, 134, 42),
    # bleu
    "L": (169, 216, 255), "U": (77, 163, 245), "u": (40, 105, 196), "v": (29, 68, 133),
    # violet
    "N": (227, 166, 255), "M": (180, 92, 242), "m": (116, 51, 181),
    # cyan
    "T": (127, 247, 234), "t": (44, 201, 187), "z": (24, 135, 126),
    # gris
    "W": (255, 255, 255), "w": (224, 224, 224), "s": (176, 176, 176), "S": (122, 122, 122), "d": (77, 77, 77),
    # papier, peau, orange
    "Q": (246, 231, 193), "q": (217, 192, 138),
    "F": (240, 192, 144), "f": (201, 141, 90),
    "O": (255, 159, 28), "n": (199, 106, 0),
}

ICONS = {
    # Les serveurs : la boussole du hub, aiguille rouge au nord-est.
    "menu_servers": [
        "................",
        ".....oooooo.....",
        "...ooyyyyyyoo...",
        "..oyyWWWWWWyyo..",
        "..oyWWWWWWPRyo..",
        ".oyWWWWWWPRrWyo.",
        ".oyWWWWWPRrWWyo.",
        ".oyWWWWkRrWWWyo.",
        ".oyWWWSkWWWWWyo.",
        ".oyWWSsSWWWWWyo.",
        ".oyWSsSWWWWWWyo.",
        "..oySsWWWWWWyo..",
        "..oyyWWWWWWyyo..",
        "...ooyyyyyyoo...",
        ".....oooooo.....",
        "................",
    ],
    # Vendre : une piece d'or marquee d'un dollar.
    "menu_sell": [
        "................",
        ".....oooooo.....",
        "....oyyyyyyo....",
        "...oyYYYYYYyo...",
        "..oyYYYYoYYYyo..",
        "..oyYYoooooYyo..",
        "..oyYYoYoYYYyo..",
        "..oyYYoooooYyo..",
        "..oyYYYYoYoYyo..",
        "..oyYYoooooYyo..",
        "..oyYYYYoYYYyo..",
        "...oyYYYYYYyo...",
        "....oyyyyyyo....",
        ".....oooooo.....",
        "................",
        "................",
    ],
    # La boutique : un cadeau, ruban d'or.
    "menu_boutique": [
        "................",
        ".....YY..YY.....",
        "....YyyYYyyY....",
        ".....YYyyYY.....",
        "..rrrrrYYrrrrr..",
        "..RRRRRYYRRRRR..",
        "..rrrrrYYrrrrr..",
        "...RRRRYYRRRR...",
        "...RPRRYYRRRR...",
        "...YYYYyyYYYY...",
        "...RRRRYYRRRR...",
        "...RRRRYYRRRR...",
        "...rrrrYYrrrr...",
        "...rrrrYYrrrr...",
        "................",
        "................",
    ],
    # L'hotel des ventes : le marteau du commissaire-priseur et son socle.
    "menu_market": [
        "................",
        "....bb..........",
        "...bCCb.........",
        "..bCCCCb........",
        ".bCCYCCCb.......",
        ".bBCCYCCCb......",
        "..bBCCYCCb......",
        "...bBCCCBbb.....",
        "....bBBBbCCb....",
        ".....bbb.bCCb...",
        "..........bCCb..",
        "...........bCCb.",
        "............bbb.",
        "..bbbbbbbbb.....",
        ".bCCCCCCCCCb....",
        ".bBBBBBBBBBb....",
    ],
    # Le clicker : la fleche de la souris, et l'eclat du clic.
    "menu_clicker": [
        "................",
        "..y.....y.......",
        "...y...y........",
        "................",
        ".yy..k..........",
        ".....kk.........",
        ".....kWk........",
        ".....kWWk.......",
        ".....kWWWk......",
        ".....kWWWWk.....",
        ".....kWWWWWk....",
        ".....kWWWkkkk...",
        ".....kWkWWk.....",
        ".....kk.kWWk....",
        ".....k...kWWk...",
        "..........kk....",
    ],
    # Le pass du mois : un ticket d'or et son etoile.
    "menu_pass": [
        "................",
        "................",
        "................",
        "..oooooooooooo..",
        "..oYYYYYYYYYYo..",
        "..oYYYYrYYYYYo..",
        "...YYYYrYYYYY...",
        "...YYrrrrrYYY...",
        "...YYYrrrYYYY...",
        "..oYYrrYrrYYYo..",
        "..oYYYYYYYYYYo..",
        "..oyyyyyyyyyyo..",
        "..oooooooooooo..",
        "................",
        "................",
        "................",
    ],
    # Le Lucky Pass : un lucky block et son point d'interrogation.
    "menu_lucky": [
        "................",
        "..oooooooooooo..",
        "..oYYYYYYYYYYo..",
        "..oYyyyyyyyyyo..",
        "..oYyyyWWWyyyo..",
        "..oYyyWyyyWyyo..",
        "..oYyyyyyyWyyo..",
        "..oYyyyyyWyyyo..",
        "..oYyyyyWyyyyo..",
        "..oYyyyyWyyyyo..",
        "..oYyyyyyyyyyo..",
        "..oYyyyyWyyyyo..",
        "..oYyyyyyyyyyo..",
        "..oooooooooooo..",
        "................",
        "................",
    ],
    # La fidelite : le calendrier, un jour coche.
    "menu_loyalty": [
        "................",
        "....d......d....",
        "..rrdrrrrrrdrr..",
        "..rRRRRRRRRRRr..",
        "..rRRRRRRRRRRr..",
        "..wwwwwwwwwwww..",
        "..wWWWWWWWWWWw..",
        "..wWsWsWsWWWGw..",
        "..wWWWWWWWWGGw..",
        "..wWsWGWWWGGWw..",
        "..wWWWGGWGGWWw..",
        "..wWsWWGGGWWWw..",
        "..wWWWWWGWWWWw..",
        "..wwwwwwwwwwww..",
        "................",
        "................",
    ],
    # Les succes : une coupe d'or.
    "menu_achievements": [
        "................",
        "...oooooooooo...",
        "..oYYYYYYYYYYo..",
        "oooYYYYYYYYYYooo",
        "o.oyYYYYYYYYyo.o",
        "o.oyYYYYYYYYyo.o",
        ".ooyyYYYYYYyyoo.",
        "...oyyyYYyyyo...",
        "....ooyyyyoo....",
        "......oyyo......",
        "......oyyo......",
        ".....oyyyyo.....",
        "....oooooooo....",
        "....obbbbbbo....",
        "....oooooooo....",
        "................",
    ],
    # Les collections : un album ouvert, quatre vignettes.
    "menu_collections": [
        "................",
        "................",
        ".bbbbbbb.bbbbbb.",
        ".bQQQQQbbQQQQQb.",
        ".bQRRQQbbQUUQQb.",
        ".bQRRQQbbQUUQQb.",
        ".bQQQQQbbQQQQQb.",
        ".bQGGQQbbQYYQQb.",
        ".bQGGQQbbQYYQQb.",
        ".bQQQQQbbQQQQQb.",
        ".bqqqqqbbqqqqqb.",
        "..bbbbbbbbbbbb..",
        "................",
        "................",
        "................",
        "................",
    ],
    # Le musee : un temple.
    "menu_museum": [
        "................",
        ".......ss.......",
        ".....sswwss.....",
        "...sswwwwwwss...",
        ".sswwwwwwwwwwss.",
        ".ssssssssssssss.",
        "..ws.ws..ws.ws..",
        "..ws.ws..ws.ws..",
        "..ws.ws..ws.ws..",
        "..ws.ws..ws.ws..",
        "..ws.ws..ws.ws..",
        ".ssssssssssssss.",
        "SSSSSSSSSSSSSSSS",
        "................",
        "................",
        "................",
    ],
    # Le boss de metier : un autel, sa flamme violette.
    "menu_altar": [
        "................",
        ".......M........",
        ".......MM.......",
        "......MNM.......",
        "......MNNM......",
        ".....MNNNM......",
        ".....mMNMm......",
        "......mmm.......",
        "..SSSSSSSSSSSS..",
        "..SsssssssssSS..",
        "....SssssssS....",
        "....SsMMMssS....",
        "....SssssssS....",
        "...SSSSSSSSSS...",
        "..SSSSSSSSSSSS..",
        "................",
    ],
    # Le profil RPG : un ecu bleu a la croix d'or.
    "menu_rpg": [
        "................",
        "..uuuuuuuuuuuu..",
        "..uUUUUUUUUUUu..",
        "..uUUUUyUUUUUu..",
        "..uUUUyyyUUUUu..",
        "..uUUUUyUUUUUu..",
        "..uUUUUyUUUUUu..",
        "..uUUUUUUUUUUu..",
        "...uUUUUUUUUu...",
        "...uUUUUUUUUu...",
        "....uUUUUUUu....",
        ".....uUUUUu.....",
        "......uUUu......",
        ".......uu.......",
        "................",
        "................",
    ],
    # Le grade : une couronne.
    "menu_grades": [
        "................",
        "................",
        "..y....yy....y..",
        "..yy..yyyy..yy..",
        "..yyy.yRRy.yyy..",
        "..yyyyyRRyyyyy..",
        "..yYYYYYYYYYYy..",
        "..yYUYYRRYYUYy..",
        "..yYYYYYYYYYYy..",
        "..oooooooooooo..",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    # Les kits : un coffre.
    "menu_kits": [
        "................",
        "................",
        "..bbbbbbbbbbbb..",
        "..bCCCCCCCCCCb..",
        "..bCBBBBBBBBCb..",
        "..bCBBBBBBBBCb..",
        "..bbbbbyybbbbb..",
        "..bCCCCyyCCCCb..",
        "..bCBBBBBBBBCb..",
        "..bCBBBBBBBBCb..",
        "..bCBBBBBBBBCb..",
        "..bbbbbbbbbbbb..",
        "................",
        "................",
        "................",
        "................",
    ],
    # Les ameliorations : deux chevrons verts.
    "menu_upgrades": [
        "................",
        "................",
        ".......GG.......",
        "......GHHG......",
        ".....GHHHHG.....",
        "....GHHGGHHG....",
        "...GHHG..GHHG...",
        "..GHHG....GHHG..",
        ".......GG.......",
        "......GHHG......",
        ".....GHHHHG.....",
        "....GHHGGHHG....",
        "...GHHG..GHHG...",
        "..GHHG....GHHG..",
        "................",
        "................",
    ],
    # Le familier : une empreinte.
    "menu_pet": [
        "................",
        "................",
        "....nn....nn....",
        "...nOOn..nOOn...",
        "...nOOn..nOOn...",
        ".nn.nn....nn.nn.",
        "nOOn........nOOn",
        "nOOn........nOOn",
        ".nn...nnnn...nn.",
        ".....nOOOOn.....",
        "....nOOOOOOn....",
        "....nOOOOOOn....",
        "....nOOOOOOn....",
        ".....nnnnnn.....",
        "................",
        "................",
    ],
    # Le coequipier : deux silhouettes.
    "menu_teammate": [
        "................",
        "................",
        "....uu.....gg...",
        "...uUUu...gGGg..",
        "...uUUu...gGGg..",
        "....uu.....gg...",
        "..uuUUuu.ggGGgg.",
        ".uUUUUUUugGGGGGg",
        ".uUUUUUUugGGGGGg",
        ".uUUUUUUugGGGGGg",
        ".uuuuuuuuggggggg",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    # Le concours Trixium : une gemme taillee.
    "menu_trixium": [
        "................",
        "................",
        ".....tttttt.....",
        "....tTTTTTTt....",
        "...tTTWTTTTTt...",
        "..tTTWTTTTTTTt..",
        "..tttttttttttt..",
        "...tTTTTTTTTt...",
        "....tTTTTTTt....",
        ".....tTTTTt.....",
        "......tTTt......",
        ".......tt.......",
        "................",
        "................",
        "................",
        "................",
    ],
    # L'encyclopedie : un livre rouge, un point d'interrogation.
    "menu_encyclopedia": [
        "................",
        "...bbbbbbbbbb...",
        "..bRRRRRRRRRRb..",
        "..bRRRRWWRRRRb..",
        "..bRRRWRRWRRRb..",
        "..bRRRRRRWRRRb..",
        "..bRRRRRWRRRRb..",
        "..bRRRRWRRRRRb..",
        "..bRRRRRRRRRRb..",
        "..bRRRRWRRRRRb..",
        "..bRRRRRRRRRRb..",
        "..bwwwwwwwwwwb..",
        "...bbbbbbbbbb...",
        "................",
        "................",
        "................",
    ],
    # Les plans : un calque bleu, une maison au trait blanc.
    "menu_plans": [
        "................",
        "................",
        "..uuuuuuuuuuuu..",
        "..uUUUUUUUUUUu..",
        "..uUUUUWWUUUUu..",
        "..uUUUWUUWUUUu..",
        "..uUUWUUUUWUUu..",
        "..uUWWWWWWWWUu..",
        "..uUUWUUUUWUUu..",
        "..uUUWUWWUWUUu..",
        "..uUUWUWWUWUUu..",
        "..uUUWWWWWWUUu..",
        "..uUUUUUUUUUUu..",
        "..uuuuuuuuuuuu..",
        "................",
        "................",
    ],
    # Le bouton de la colonne qui la modifie : un crayon.
    "icon_edit": [
        "................",
        "............rr..",
        "...........rPPr.",
        "..........ssrPr.",
        ".........ysWsr..",
        "........yYysr...",
        ".......yYyo.....",
        "......yYyo......",
        ".....yYyo.......",
        "....yYyo........",
        "...QqYo.........",
        "...QQq..........",
        "..dQq...........",
        "..dd............",
        "................",
        "................",
    ],
}


def render(name):
    rows = ICONS[name]
    if len(rows) != 16 or any(len(row) != 16 for row in rows):
        raise SystemExit("%s : 16 lignes de 16 caracteres attendues" % name)
    small = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = small.load()
    for y, row in enumerate(rows):
        for x, char in enumerate(row):
            if char == ".":
                continue
            if char not in PALETTE:
                raise SystemExit("%s : couleur inconnue %r" % (name, char))
            px[x, y] = PALETTE[char] + (255,)
    # Le contour : chaque pixel vide qui touche la figure.
    outlined = small.copy()
    out = outlined.load()
    for y in range(16):
        for x in range(16):
            if px[x, y][3]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 16 and 0 <= ny < 16 and px[nx, ny][3]:
                    out[x, y] = OUTLINE
                    break
    return outlined.resize((16 * SCALE, 16 * SCALE), Image.NEAREST)


def encode(image):
    buffer = io.BytesIO()
    image.save(buffer, format="PNG")
    return buffer.getvalue()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--preview")
    args = parser.parse_args()
    stale = []
    for name in ICONS:
        data = encode(render(name))
        path = OUT / (name + ".png")
        if args.check:
            if not path.exists() or path.read_bytes() != data:
                stale.append(name)
        elif not args.preview:
            path.write_bytes(data)
    if args.preview:
        names = list(ICONS)
        extra = ["inv_shop", "inv_contracts", "inv_bank", "inv_faction", "inv_jobs"]
        tiles = [Image.open(OUT / (n + ".png")).convert("RGBA") for n in extra] + [render(n) for n in names]
        columns = 8
        rows = (len(tiles) + columns - 1) // columns
        sheet = Image.new("RGBA", (columns * 80 + 16, rows * 80 + 16), (34, 36, 41, 255))
        for index, tile in enumerate(tiles):
            sheet.alpha_composite(tile.resize((64, 64), Image.NEAREST),
                                  (16 + (index % columns) * 80, 16 + (index // columns) * 80))
        target = pathlib.Path(args.preview)
        target.mkdir(parents=True, exist_ok=True)
        sheet.save(target / "menu_icons.png")
        print("planche :", target / "menu_icons.png")
        return
    if args.check:
        if stale:
            print("icones a regenerer :", ", ".join(stale))
            sys.exit(1)
        print("icones des menus : %d a jour" % len(ICONS))
    else:
        print("icones des menus : %d ecrites" % len(ICONS))


if __name__ == "__main__":
    main()
