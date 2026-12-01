#!/usr/bin/env python3
"""Les Grottes de Fallendor, les Landes et l'ancienne Mine : dimensions, biomes, features, recettes,
butins, modeles et textures provisoires.

Usage :
    python3 -I tools/fallendor_assets.py

Ce que ce script ecrit (et lui seul) :

- `dohy:fallendor` : un monde vide (les grottes sont creusees par le code, `fallendor/`), son type
  de dimension (sans ciel, une lueur d'ambiance) et un biome par strate (brouillard et eau a la
  couleur de la strate) ;
- `dohy:landes` : le generateur de l'overworld (biomes multi-noise du preset overworld, ou
  TerraBlender ajoute ceux de Biomes O' Plenty), et ses features filtrees sur la dimension
  (`dohy:in_dimension`) : les minerais du jeu, le zinc de Create et ceux de NTM NEXT (le datapack
  de la Terre les retire de tous les biomes de l'overworld), et les salles a spawner du Chasseur ;
- `dohy:mine` : l'ancienne Mine, gardee vide pour qu'un joueur deconnecte la-bas en revienne ;
- les recettes de l'equipement de la V13, le concasseur, l'endium tellurique ;
- les modeles, et les textures des objets de la V13 : aucun des jars fournis ne les a, elles sont
  donc tirees de celles du PalaMod deja dans le depot (Paladium Games), recolorees : la pile
  galactique pour la cellule de refroidissement, le fragment d'endium pour l'endium tellurique, la
  pierre d'invocateur pour la geode, la fiole pleine pour la bouteille d'oxygene, la pierre de
  capture pour le filtre, l'armure de titane pour le scaphandre, celle de paladium vert pour la
  combinaison thermique, le broyeur pour le concasseur. Seul le bloc de geode est dessine ici.

Les placements des minerais du jeu sont ceux de `OrePlacements` (1.18 a 26.2) ; ceux de Create,
de `AllPlacedFeatures` ; ceux de NTM NEXT sont les copies de `tools/mine_ntm_ores.py`, deplacees
sous `landes/hbm/`.
"""
import json
import os
import shutil
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
RES = os.path.join(ROOT, "src", "main", "resources")
NS = "dohy"
LANDES = {"type": "dohy:in_dimension", "dimension": "dohy:landes"}


def write(path, data):
    full = os.path.join(RES, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w", encoding="utf-8") as out:
        json.dump(data, out, indent=2, ensure_ascii=False)
        out.write("\n")


def remove(path):
    full = os.path.join(RES, path)
    if os.path.isdir(full):
        shutil.rmtree(full)
    elif os.path.exists(full):
        os.remove(full)


# -- Les Grottes de Fallendor --------------------------------------------------------------------

STRATA = [
    # nom, brouillard, eau
    ("plaine", "#2b3a26", "#3f76e4"),
    ("pierre", "#24262b", "#3f76e4"),
    ("toxique", "#26381c", "#4f8f2f"),
    ("aquatique", "#0f2a44", "#1c63c9"),
    ("volcanique", "#3a160c", "#3f76e4"),
]

EMPTY_SPAWNERS = {kind: [] for kind in ("ambient", "axolotls", "creature", "misc", "monster",
                                       "underground_water_creature", "water_ambient", "water_creature")}


def fallendor():
    write("data/%s/dimension_type/fallendor.json" % NS, {
        "ambient_light": 0.2,
        "attributes": {
            "minecraft:audio/ambient_sounds": {
                "mood": {"block_search_extent": 8, "offset": 2.0, "sound": "minecraft:ambient.cave",
                         "tick_delay": 6000},
            },
            "minecraft:gameplay/bed_rule": {"can_set_spawn": "never", "can_sleep": "never"},
            "minecraft:gameplay/can_start_raid": False,
            "minecraft:gameplay/respawn_anchor_works": False,
            "minecraft:visual/ambient_light_color": "#0a0a0a",
            "minecraft:visual/fog_color": "#16181c",
        },
        "coordinate_scale": 1.0,
        "default_clock": "minecraft:overworld",
        "has_ceiling": True,
        "has_ender_dragon_fight": False,
        "has_skylight": False,
        "height": 256,
        "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 256,
        "min_y": 0,
        "monster_spawn_block_light_limit": 0,
        "monster_spawn_light_level": 0,
        "skybox": "none",
        "timelines": "#minecraft:in_overworld",
    })
    write("data/%s/dimension/fallendor.json" % NS, {
        "type": "%s:fallendor" % NS,
        "generator": {
            "type": "minecraft:flat",
            "settings": {
                "biome": "%s:fallendor_plaine" % NS,
                "features": False,
                "lakes": False,
                "layers": [],
                "structure_overrides": [],
            },
        },
    })
    for name, fog, water in STRATA:
        write("data/%s/worldgen/biome/fallendor_%s.json" % (NS, name), {
            "attributes": {
                "minecraft:visual/fog_color": fog,
            },
            "carvers": [],
            "downfall": 0.4,
            "effects": {"water_color": water},
            "features": [],
            "has_precipitation": False,
            "spawn_costs": {},
            "spawners": EMPTY_SPAWNERS,
            "temperature": 0.8,
        })
    for name, message in (("gas", "fallendor_gas"), ("heat", "fallendor_heat")):
        write("data/%s/damage_type/%s.json" % (NS, message), {
            "exhaustion": 0.0,
            "message_id": "%s.%s" % (NS, message),
            "scaling": "never",
        })


# -- Les Landes ----------------------------------------------------------------------------------

def height(kind, low, high):
    return {"type": "minecraft:height_range", "height": {"type": "minecraft:" + kind, "min_inclusive": low,
                                                          "max_inclusive": high}}


def absolute(value):
    return {"absolute": value}


TOP = {"below_top": 0}
BOTTOM = {"above_bottom": 0}

# OrePlacements : (nom, configured feature, frequence, hauteur)
VANILLA_ORES = [
    ("coal_upper", "ore_coal", 30, height("uniform", absolute(136), TOP)),
    ("coal_lower", "ore_coal_buried", 20, height("trapezoid", absolute(0), absolute(192))),
    ("iron_upper", "ore_iron", 90, height("trapezoid", absolute(80), absolute(384))),
    ("iron_middle", "ore_iron", 10, height("trapezoid", absolute(-24), absolute(56))),
    ("iron_small", "ore_iron_small", 10, height("uniform", BOTTOM, absolute(72))),
    ("gold", "ore_gold_buried", 4, height("trapezoid", absolute(-64), absolute(32))),
    ("gold_lower", "ore_gold_buried", {"type": "minecraft:uniform", "min_inclusive": 0, "max_inclusive": 1},
     height("uniform", absolute(-64), absolute(-48))),
    ("redstone", "ore_redstone", 4, height("uniform", BOTTOM, absolute(15))),
    ("redstone_lower", "ore_redstone", 8, height("trapezoid", {"above_bottom": -32}, {"above_bottom": 32})),
    ("diamond", "ore_diamond_small", 7, height("trapezoid", {"above_bottom": -80}, {"above_bottom": 80})),
    ("diamond_medium", "ore_diamond_medium", 2, height("uniform", absolute(-64), absolute(-4))),
    ("diamond_large", "ore_diamond_large", "rare9", height("trapezoid", {"above_bottom": -80}, {"above_bottom": 80})),
    ("diamond_buried", "ore_diamond_buried", 4, height("trapezoid", {"above_bottom": -80}, {"above_bottom": 80})),
    ("lapis", "ore_lapis", 2, height("trapezoid", absolute(-32), absolute(32))),
    ("lapis_buried", "ore_lapis_buried", 4, height("uniform", BOTTOM, absolute(64))),
    ("copper", "ore_copper_small", 16, height("trapezoid", absolute(-16), absolute(112))),
]
# A part, dans leurs biomes comme a l'overworld : l'emeraude des montagnes, l'or des badlands.
EMERALD = ("emerald", "ore_emerald", 100, height("trapezoid", absolute(-16), absolute(480)))
GOLD_EXTRA = ("gold_extra", "ore_gold", 50, height("uniform", absolute(32), absolute(256)))

# AllPlacedFeatures de Create : (nom, configured feature, frequence, bas, haut)
CREATE_ORES = [
    ("zinc_ore", "create:zinc_ore", 8, -63, 70),
    ("striated_ores_overworld", "create:striated_ores_overworld", "rare18", -30, 70),
]


def frequency(value):
    if isinstance(value, str) and value.startswith("rare"):
        return {"type": "minecraft:rarity_filter", "chance": int(value[4:])}
    return {"type": "minecraft:count", "count": value}


def vanilla_ore(entry):
    name, feature, count, band = entry
    write("data/%s/worldgen/placed_feature/landes/ore/%s.json" % (NS, name), {
        "feature": "minecraft:" + feature,
        "placement": [LANDES, frequency(count), {"type": "minecraft:in_square"}, band, {"type": "minecraft:biome"}],
    })
    return "%s:landes/ore/%s" % (NS, name)


def landes():
    write("data/%s/dimension/landes.json" % NS, {
        "type": "minecraft:overworld",
        "generator": {
            "type": "minecraft:noise",
            "biome_source": {"type": "minecraft:multi_noise", "preset": "minecraft:overworld"},
            "settings": "minecraft:overworld",
        },
    })
    features = [vanilla_ore(entry) for entry in VANILLA_ORES]
    emerald = vanilla_ore(EMERALD)
    gold_extra = vanilla_ore(GOLD_EXTRA)
    optional = []
    for name, feature, count, low, high in CREATE_ORES:
        write("data/%s/worldgen/placed_feature/landes/create/%s.json" % (NS, name), {
            "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "create"}],
            "feature": feature,
            "placement": [LANDES, frequency(count), {"type": "minecraft:in_square"},
                          height("uniform", absolute(low), absolute(high)), {"type": "minecraft:biome"}],
        })
        optional.append("%s:landes/create/%s" % (NS, name))
    # Les copies de NTM NEXT, deplacees de mine/hbm a landes/hbm, filtrees sur les Landes.
    old = os.path.join(RES, "data", NS, "worldgen", "placed_feature", "mine", "hbm")
    new = os.path.join(RES, "data", NS, "worldgen", "placed_feature", "landes", "hbm")
    names = []
    tag_path = os.path.join(RES, "data", NS, "tags", "worldgen", "placed_feature", "mine_mod_ores.json")
    if os.path.exists(tag_path):
        with open(tag_path, encoding="utf-8") as source:
            for value in json.load(source)["values"]:
                ident = value["id"] if isinstance(value, dict) else value
                if ident.startswith("%s:mine/hbm/" % NS):
                    names.append(ident.split("/")[-1])
    else:
        names = [line.strip() for line in open(os.path.join(ROOT, "tools", "data", "landes_ntm_ores.txt"))]
    os.makedirs(new, exist_ok=True)
    for name in names:
        source = os.path.join(old, name + ".json")
        target = os.path.join(new, name + ".json")
        path = source if os.path.exists(source) else target
        with open(path, encoding="utf-8") as handle:
            placed = json.load(handle)
        placed["placement"] = [LANDES] + [step for step in placed["placement"] if step != LANDES]
        with open(target, "w", encoding="utf-8") as out:
            json.dump(placed, out, indent=2, ensure_ascii=False)
            out.write("\n")
        optional.append("%s:landes/hbm/%s" % (NS, name))
    os.makedirs(os.path.join(ROOT, "tools", "data"), exist_ok=True)
    with open(os.path.join(ROOT, "tools", "data", "landes_ntm_ores.txt"), "w", encoding="utf-8") as out:
        out.write("\n".join(names) + "\n")
    write("data/%s/tags/worldgen/placed_feature/landes_ores.json" % NS, {
        "values": features + [{"id": feature, "required": False} for feature in optional],
    })
    write("data/%s/tags/worldgen/biome/landes.json" % NS, {
        "values": ["#minecraft:is_overworld", {"id": "#c:is_overworld", "required": False}],
    })
    write("data/%s/neoforge/biome_modifier/landes_ores.json" % NS, {
        "type": "neoforge:add_features",
        "biomes": "#%s:landes" % NS,
        "features": "#%s:landes_ores" % NS,
        "step": "underground_ores",
    })
    write("data/%s/neoforge/biome_modifier/landes_emerald.json" % NS, {
        "type": "neoforge:add_features",
        "biomes": "#minecraft:is_mountain",
        "features": emerald,
        "step": "underground_ores",
    })
    write("data/%s/neoforge/biome_modifier/landes_gold_extra.json" % NS, {
        "type": "neoforge:add_features",
        "biomes": "#minecraft:is_badlands",
        "features": gold_extra,
        "step": "underground_ores",
    })
    # Les salles a spawner du Chasseur (MineSpawnerRoomFeature) : une chance sur trois par chunk. A la
    # Mine, toute en roche, une chance sur six donnait une salle tous les six chunks ; aux Landes, les
    # grottes et les nappes du monde refusent un essai sur deux (67 salles sur 12 x 12 chunks a un
    # essai par chunk, mesure le 2026-12-01) : une chance sur trois redonne le taux de la Mine.
    write("data/%s/worldgen/placed_feature/landes/spawner_room.json" % NS, {
        "feature": "%s:mine_spawner_room" % NS,
        "placement": [
            LANDES,
            {"type": "minecraft:rarity_filter", "chance": 3},
            {"type": "minecraft:in_square"},
            height("uniform", absolute(-48), absolute(112)),
            {"type": "minecraft:biome"},
        ],
    })
    write("data/%s/neoforge/biome_modifier/landes_spawner_rooms.json" % NS, {
        "type": "neoforge:add_features",
        "biomes": "#%s:landes" % NS,
        "features": "%s:landes/spawner_room" % NS,
        "step": "underground_structures",
    })


def legacy_mine():
    """L'ancienne Mine : vide, son type de dimension garde (deja dans les sauvegardes)."""
    write("data/%s/dimension/mine.json" % NS, {
        "type": "%s:mine" % NS,
        "generator": {
            "type": "minecraft:flat",
            "settings": {
                "biome": "minecraft:the_void",
                "features": False,
                "lakes": False,
                "layers": [],
                "structure_overrides": [],
            },
        },
    })
    for path in ("data/%s/worldgen/noise_settings/mine.json" % NS,
                 "data/%s/worldgen/biome/mine.json" % NS,
                 "data/%s/neoforge/biome_modifier/mine_mod_ores.json" % NS,
                 "data/%s/tags/worldgen/placed_feature/mine_mod_ores.json" % NS,
                 "data/%s/worldgen/placed_feature/mine" % NS):
        remove(path)


# -- Les recettes ----------------------------------------------------------------------------------

def shaped(name, pattern, key, result, count=1, category="equipment"):
    write("data/%s/recipe/%s.json" % (NS, name), {
        "type": "minecraft:crafting_shaped",
        "category": category,
        "pattern": pattern,
        "key": key,
        "result": {"id": result, "count": count},
    })


def shapeless(name, ingredients, result, count=1, category="misc"):
    write("data/%s/recipe/%s.json" % (NS, name), {
        "type": "minecraft:crafting_shapeless",
        "category": category,
        "ingredients": ingredients,
        "result": {"id": result, "count": count},
    })


def recipes():
    pal = "palamod:paladium_ingot"
    ctit = "palamod:compressed_titane"
    # Masque a gaz : 2 lingots de fer, 1 titane compresse, 2 verres, 1 charbon de bois (la recette
    # d'origine de DoHy reste).
    shaped("gas_mask_fallendor", ["ITI", "G G", " C "],
           {"I": "minecraft:iron_ingot", "T": ctit, "G": "minecraft:glass", "C": "minecraft:charcoal"}, "dohy:gas_mask")
    shapeless("gas_filter", ["minecraft:paper", "minecraft:charcoal", "minecraft:string"], "dohy:gas_filter",
              category="equipment")
    shaped("diving_helmet", ["PTP", "PGP", "PTP"], {"P": pal, "T": ctit, "G": "minecraft:glass"}, "dohy:diving_helmet")
    shaped("diving_chestplate", ["C C", "PKP", "CPC"],
           {"C": "palamod:compressed_paladium", "P": pal, "K": "palamod:paladium_tank"}, "dohy:diving_chestplate")
    shaped("diving_leggings", ["PPP", "T T", "O O"], {"P": pal, "T": ctit, "O": "dohy:oxygen_bottle"},
           "dohy:diving_leggings")
    shaped("diving_boots", ["P P", "A A"], {"P": pal, "A": "palamod:compressed_amethyst"}, "dohy:diving_boots")
    shaped("oxygen_bottle", ["GTG", "GFG", "GPG"],
           {"G": "minecraft:glass", "T": "palamod:titane_ingot", "F": "palamod:flask", "P": "palamod:pipe"},
           "dohy:oxygen_bottle")
    shaped("thermal_helmet", ["LLL", "B B"], {"L": "palamod:lava_obsidian", "B": "palamod:green_paladium_block"},
           "dohy:thermal_helmet")
    shaped("thermal_chestplate", ["B B", "LML", "BLB"],
           {"B": "palamod:green_paladium_block", "L": "palamod:lava_obsidian", "M": "palamod:magma_amulet"},
           "dohy:thermal_chestplate")
    shaped("thermal_leggings", ["BPB", "C C"],
           {"B": "palamod:green_paladium_block", "P": pal, "C": "dohy:cooling_cell"}, "dohy:thermal_leggings")
    shaped("thermal_boots", ["K K", "L L"], {"K": "palamod:paladium_block", "L": "palamod:lava_obsidian"},
           "dohy:thermal_boots")
    shapeless("cooling_cell", ["minecraft:ice", "minecraft:water_bucket", pal], "dohy:cooling_cell", count=4,
              category="equipment")
    shapeless("endium_fragment_from_telluric_endium", ["dohy:telluric_endium"], "palamod:endium_fragment")
    shaped("geode_crusher", ["ITI", "IGI", "SSS"],
           {"I": "minecraft:iron_ingot", "T": ctit, "G": "minecraft:grindstone", "S": "minecraft:smooth_stone"},
           "dohy:geode_crusher", category="misc")


def loot():
    write("data/%s/loot_table/blocks/fallendor_geode.json" % NS, {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "entries": [{"type": "minecraft:item", "name": "dohy:geode", "functions": [
                {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune",
                 "formula": "minecraft:ore_drops"},
                {"function": "minecraft:explosion_decay"},
            ]}],
        }],
    })
    write("data/%s/loot_table/blocks/geode_crusher.json" % NS, {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "entries": [{"type": "minecraft:item", "name": "dohy:geode_crusher"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}],
        }],
    })


# -- Les modeles -----------------------------------------------------------------------------------

PLAIN_ITEMS = ["geode", "telluric_endium", "gas_filter", "oxygen_bottle", "cooling_cell"]
ARMOR = ["helmet", "chestplate", "leggings", "boots"]


def models():
    for name in PLAIN_ITEMS + ["%s_%s" % (suit, piece) for suit in ("diving", "thermal") for piece in ARMOR]:
        write("assets/%s/models/item/%s.json" % (NS, name),
              {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/%s" % (NS, name)}})
        write("assets/%s/items/%s.json" % (NS, name),
              {"model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, name)}})
    for suit in ("diving", "thermal"):
        write("assets/%s/equipment/%s.json" % (NS, suit), {"layers": {
            "humanoid": [{"texture": "%s:%s" % (NS, suit)}],
            "humanoid_leggings": [{"texture": "%s:%s" % (NS, suit)}],
        }})
    # Les blocs
    write("assets/%s/blockstates/fallendor_wall.json" % NS, {"variants": {"": {"model": "%s:block/fallendor_wall" % NS}}})
    write("assets/%s/models/block/fallendor_wall.json" % NS, {
        "parent": "minecraft:block/cube_column",
        "textures": {"end": "minecraft:block/reinforced_deepslate_top",
                     "side": "minecraft:block/reinforced_deepslate_side"},
    })
    write("assets/%s/blockstates/fallendor_geode.json" % NS,
          {"variants": {"": {"model": "%s:block/fallendor_geode" % NS}}})
    write("assets/%s/models/block/fallendor_geode.json" % NS,
          {"parent": "minecraft:block/cube_all", "textures": {"all": "%s:block/fallendor_geode" % NS}})
    write("assets/%s/blockstates/geode_crusher.json" % NS, {"variants": {
        "facing=north": {"model": "%s:block/geode_crusher" % NS},
        "facing=east": {"model": "%s:block/geode_crusher" % NS, "y": 90},
        "facing=south": {"model": "%s:block/geode_crusher" % NS, "y": 180},
        "facing=west": {"model": "%s:block/geode_crusher" % NS, "y": 270},
    }})
    write("assets/%s/models/block/geode_crusher.json" % NS, {
        "parent": "minecraft:block/orientable",
        "textures": {"front": "%s:block/geode_crusher_front" % NS, "side": "%s:block/geode_crusher_side" % NS,
                     "top": "%s:block/geode_crusher_top" % NS},
    })
    for name in ("fallendor_wall", "fallendor_geode", "geode_crusher"):
        write("assets/%s/items/%s.json" % (NS, name),
              {"model": {"type": "minecraft:model", "model": "%s:block/%s" % (NS, name)}})
    for stale in ("block/geode_crusher_bottom.png",):
        remove("assets/%s/textures/%s" % (NS, stale))


# -- Les textures : celles du PalaMod, recolorees ---------------------------------------------------

PALAMOD = os.path.join(RES, "assets", "palamod", "textures")


def textures():
    try:
        from PIL import Image
    except ImportError:
        print("Pillow absent : textures non redessinees", file=sys.stderr)
        return
    import colorsys

    def load(path):
        return Image.open(os.path.join(PALAMOD, path)).convert("RGBA")

    def save(image, path):
        full = os.path.join(RES, "assets", NS, "textures", path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        image.save(full)

    def recolor(image, hue=None, sat=1.0, val=1.0, only=None):
        """Change la teinte (en degres) des pixels, ou de ceux dont la teinte est dans `only`."""
        out = image.copy()
        pixels = out.load()
        for y in range(out.size[1]):
            for x in range(out.size[0]):
                r, g, b, a = pixels[x, y]
                if a == 0:
                    continue
                h, s_, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
                if only is not None:
                    low, high, minimum = only
                    degrees = h * 360.0
                    inside = low <= degrees <= high if low <= high else degrees >= low or degrees <= high
                    if not inside or s_ < minimum:
                        continue
                if hue is not None:
                    h = (hue % 360) / 360.0
                r2, g2, b2 = colorsys.hsv_to_rgb(h, min(1.0, s_ * sat), min(1.0, v * val))
                pixels[x, y] = (int(r2 * 255 + 0.5), int(g2 * 255 + 0.5), int(b2 * 255 + 0.5), a)
        return out

    def colorize(image, rgb, gain=1.25):
        """Teint une texture grise : la luminance de chaque pixel, a la couleur donnee."""
        out = image.copy()
        pixels = out.load()
        for y in range(out.size[1]):
            for x in range(out.size[0]):
                r, g, b, a = pixels[x, y]
                if a == 0:
                    continue
                lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0 * gain
                pixels[x, y] = tuple(max(0, min(255, int(c * lum))) for c in rgb) + (a,)
        return out

    # Les objets
    save(recolor(load("item/galactic_pile.png"), hue=188, sat=0.75, val=1.1), "item/cooling_cell.png")
    save(recolor(load("item/endium_fragment.png"), hue=168, sat=0.9, val=1.35), "item/telluric_endium.png")
    save(recolor(load("item/invoker_stone.png"), hue=282, sat=1.1), "item/geode.png")
    save(recolor(load("item/flask_6.png"), hue=196, sat=0.8, val=1.25, only=(240, 320, 0.25)),
         "item/oxygen_bottle.png")
    save(colorize(load("item/capture_stone.png"), (120, 150, 92)), "item/gas_filter.png")
    for piece in ARMOR:
        save(colorize(load("item/titane_%s.png" % piece), (86, 150, 196)), "item/diving_%s.png" % piece)
        save(recolor(load("item/green_paladium_%s.png" % piece), hue=24, sat=1.45, val=0.95),
             "item/thermal_%s.png" % piece)
    for layer in ("humanoid", "humanoid_leggings"):
        save(colorize(load("entity/equipment/%s/titane.png" % layer), (86, 150, 196)),
             "entity/equipment/%s/diving.png" % layer)
        save(recolor(load("entity/equipment/%s/green_paladium.png" % layer), hue=24, sat=1.45, val=0.95),
             "entity/equipment/%s/thermal.png" % layer)
    # Le concasseur : le broyeur du PalaMod, son feu devenu amethyste
    for face in ("front", "side", "top"):
        save(recolor(load("block/crusher_%s.png" % face), hue=280, only=(350, 70, 0.35)),
             "block/geode_crusher_%s.png" % face)

    # Le bloc de geode, dessine ici : une coque claire, l'amethyste au coeur, dans la roche.
    def shade(color, factor):
        r, g, b = color[:3]
        return (max(0, min(255, int(r * factor))), max(0, min(255, int(g * factor))),
                max(0, min(255, int(b * factor))), 255)

    block = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    for y in range(16):
        for x in range(16):
            n = ((x * 7 + y * 13) % 5) / 10.0
            block.putpixel((x, y), shade((96, 92, 90, 255), 0.85 + n))
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d = dx * dx + dy * dy
            if d <= 26:
                block.putpixel((x, y), shade((222, 214, 200, 255), 0.95 + ((x + y) % 2) * 0.05))
            if d <= 14:
                light = 1.3 if (x * 5 + y) % 4 == 0 else 1.0
                block.putpixel((x, y), shade((138, 84, 206, 255), light))
    save(block, "block/fallendor_geode.png")


def main():
    fallendor()
    landes()
    legacy_mine()
    recipes()
    loot()
    models()
    textures()


if __name__ == "__main__":
    main()
