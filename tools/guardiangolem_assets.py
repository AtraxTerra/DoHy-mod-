#!/usr/bin/env python3
"""Les ecrans officiels du golem (GuardianGolem 6.1.0) : la machine a croquettes, son livre, la boite,
l'ecran du golem, son stockage, son arbre de competences et son menu des choix.

    python3 -I tools/guardiangolem_assets.py --import GuardianGolem-6.1.0.pala
    python3 -I tools/guardiangolem_assets.py --check

Tout vient du jar GuardianGolem 6.1.0 (Paladium Games), fourni par le joueur ; credit dans le
README (« Credits des textures »). Le jar n'est pas dans le depot : --import ne sert qu'a le
reprendre, la CI ne fait que --check.

Les ecrans du jar se dessinent dans un plan de 1920 x 1080 (Zephyr-UI) ; leurs images y sont a la
taille de leur noeud, assez fines pour l'echelle d'interface 4. Elles gardent leur taille :

  - les grands fonds (la machine, les sept pages du livre, recadrees sur leur dessin) passent en
    256 couleurs (median cut, tramage de Floyd-Steinberg, transparence franche) : quatre a sept
    fois plus legers, sans les aplats qu'une reduction plus brutale laisserait dans le parchemin ;
  - les petites pieces (jauge de lave, feu, bouton du livre, fleches) restent telles quelles.

Chaque image est lissee a l'affichage (un .mcmeta). Les ecrans eux-memes sont
client/ui/screen/GolemFoodScreen.java, GolemRecipeBookScreen.java, GolemBoxScreen.java,
GolemMainScreen.java, GolemStorageScreen.java, GolemTreeScreen.java et GolemChoiceScreen.java.
"""

import io
import json
import os
import struct
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "dohy", "textures", "gui", "kit", "golem")
JAR = "assets/guardiangolem/textures/gui/"

# Le cadre des pages du livre dans leur image de 1920 x 1080 (le reste est transparent).
BOOK_BOX = (332, 78, 1589, 1003)

# L'image du mod -> (l'image du jar, la taille ecrite, le recadrage ou None, en 256 couleurs ?).
PIECES = {
    "food": ("golem_food_GUI.png", (1257, 926), None, True),
    "food_lava": ("food/lava_full.png", (97, 439), None, False),
    "food_lava_back": ("food/lava_background.png", (1, 1), None, False),
    "food_lava_frame": ("food/lava_foreground.png", (153, 485), None, False),
    "food_fire": ("food/fire_full.png", (77, 95), None, False),
    "food_fire_empty": ("food/fire_empty.png", (77, 95), None, False),
    "food_book": ("food/book.png", (184, 150), None, False),
    "food_book_hover": ("food/book_hover.png", (184, 150), None, False),
    "book_left": ("book/left.png", (79, 82), None, False),
    "book_left_hover": ("book/left_hover.png", (79, 82), None, False),
    "book_right": ("book/right.png", (54, 71), None, False),
    "book_right_hover": ("book/right_hover.png", (54, 71), None, False),
}
for _page in range(7):
    PIECES["book_%d" % _page] = ("book/background%d.png" % _page, (1257, 925), BOOK_BOX, True)
# La boite a golem : le fond, les cases des croquettes et des sorties, la croix qui rend un mini
# golem, les quatre metaux (et leur survol, qui sert aussi pour le metal choisi).
PIECES["box"] = ("box/background.png", (1590, 874), None, True)
for _name, _size in (("slot", (121, 122)), ("slot_food", (121, 122)), ("close", (130, 133)),
                     ("close_hover", (130, 133)), ("iron", (124, 70)), ("iron_hover", (124, 70)),
                     ("amethyst", (124, 70)), ("amethyst_hover", (124, 70)), ("titane", (122, 70)),
                     ("titane_hover", (122, 70)), ("paladium", (124, 69)), ("paladium_hover", (124, 69))):
    PIECES["box_" + _name] = ("box/" + _name + ".png", _size, None, False)

# L'ecran du golem et son stockage (GuiContainerGolem, GuiStorageContainer) : les fonds, la barre de
# niveau (pleine au niveau 40) et son cadre, les trois boutons du bas (arbre, choix, stockage).
PIECES["main"] = ("golem_GUI.png", (1590, 874), None, True)
PIECES["storage"] = ("golem_INV.png", (1257, 926), None, True)
PIECES["progress"] = ("progress.png", (697, 51), None, False)
PIECES["progress_full"] = ("progress_full.png", (697, 51), None, False)
PIECES["progress_frame"] = ("progress_foreground.png", (735, 143), None, False)
for _name, _size in (("tree", (124, 93)), ("menu", (124, 95)), ("inventory", (124, 103))):
    PIECES["nav_" + _name] = ("nav/" + _name + ".png", _size, None, False)
    PIECES["nav_" + _name + "_hover"] = ("nav/" + _name + "_hover.png", _size, None, False)

# L'arbre de competences (GuiGuardianGolemTree) : le fond de lave, a moitie de sa taille (il s'affiche
# a 1280 x 2016 unites au plus), son cadre « Arbre de Competences », les cases (acquise ou non, et leur
# survol) et les icones des competences que Berskar a.
PIECES["tree_background"] = ("tree/background.png", (1500, 2250), None, True)
PIECES["tree_frame"] = ("tree/foreground.png", (1920, 1080), None, True)
for _name in ("slot", "slot_hover", "slot_off", "slot_off_hover"):
    PIECES["tree_" + _name] = ("tree/" + _name + ".png", (156, 156), None, False)
TREE_ICONS = ("golemancie", "utils", "war", "farmer", "innovative", "greedy", "mecagolem", "discreet", "inbox",
              "stockage", "housework", "witherhunter", "fighter", "berserker", "fighter2", "advanced_resistance",
              "specialized_resistance", "carnage", "acceleration", "last_breath", "mad_golem", "magician",
              "desynchronization", "pacification", "industrial_regime", "iron_maker", "amethyst_maker",
              "titane_maker", "paladium_maker", "shield")
for _name in TREE_ICONS:
    PIECES["icon_" + _name] = ("icons/" + _name + ".png", (20, 20) if _name == "war" else (16, 16), None, False)

# Le menu des choix (GuiChoice) : les trois fonds « Menu Choix » (deux, trois ou quatre options), les
# cartes de chaque disposition et leur survol (aussi pour l'option choisie), les plaques des categories.
for _count in (2, 3, 4):
    PIECES["choice_%d" % _count] = ("choice/%d.png" % _count, (1920, 1080), None, True)
for _count, _sizes in ((2, ((370, 423), (369, 423))), (3, ((370, 423), (294, 424), (370, 423))),
                       (4, ((370, 223), (371, 229), (370, 225), (370, 229)))):
    for _index, _size in enumerate(_sizes, start=1):
        PIECES["choice_%d_%d" % (_count, _index)] = ("choice/%d/%d.png" % (_count, _index), _size, None, True)
        PIECES["choice_%d_%d_hover" % (_count, _index)] = ("choice/%d/%d_hover.png" % (_count, _index), _size,
                                                          None, True)
PIECES["choice_slot"] = ("choice/slot.png", (239, 77), None, False)
PIECES["choice_slot_hover"] = ("choice/slot_hover.png", (239, 77), None, False)

MCMETA = json.dumps({"texture": {"blur": True, "clamp": True}}, indent=2) + "\n"


def smooth(name):
    """Les icones des competences sont du pixel art : pas de lissage, comme dans le jar."""
    return not name.startswith("icon_")


def png_size(path):
    """La taille d'un PNG, lue dans son en-tete (sans Pillow : la CI n'en a pas besoin)."""
    with open(path, "rb") as handle:
        head = handle.read(24)
    if len(head) < 24 or head[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", head[16:24])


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


def import_from(jar):
    from PIL import Image
    os.makedirs(OUT, exist_ok=True)
    with zipfile.ZipFile(jar) as archive:
        for name, (source, size, box, quantized) in PIECES.items():
            image = Image.open(io.BytesIO(archive.read(JAR + source))).convert("RGBA")
            if box is not None:
                image = image.crop(box)
            if image.size != size:
                image = image.resize(size, Image.LANCZOS)
            path = os.path.join(OUT, name + ".png")
            if quantized:
                paint(image, path)
            else:
                image.save(path, optimize=True)


def problems():
    found = []
    for name, (_source, size, _box, _quantized) in PIECES.items():
        path = os.path.join(OUT, name + ".png")
        if not os.path.exists(path):
            found.append("%s.png absent (--import GuardianGolem-6.1.0.pala)" % name)
        elif png_size(path) != size:
            found.append("%s.png fait %s au lieu de %s" % (name, png_size(path), size))
        meta = path + ".mcmeta"
        if not smooth(name):
            if os.path.exists(meta):
                found.append("%s.png.mcmeta en trop (pixel art)" % name)
        elif not os.path.exists(meta) or open(meta, encoding="utf-8").read() != MCMETA:
            found.append("%s.png.mcmeta manque ou differe" % name)
    return found


def main():
    check = "--check" in sys.argv
    jar = sys.argv[sys.argv.index("--import") + 1] if "--import" in sys.argv else None
    if not check:
        if jar:
            import_from(jar)
        for name in PIECES:
            if os.path.exists(os.path.join(OUT, name + ".png")) and smooth(name):
                with open(os.path.join(OUT, name + ".png.mcmeta"), "w", encoding="utf-8") as handle:
                    handle.write(MCMETA)
    stale = problems()
    if stale:
        for line in stale:
            print("::error::Ecrans de GuardianGolem : %s. Lance 'python3 -I tools/guardiangolem_assets.py'." % line)
        sys.exit(1)
    print("Ecrans de GuardianGolem : %d images a jour" % len(PIECES))


if __name__ == "__main__":
    main()
