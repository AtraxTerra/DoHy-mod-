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
- les modeles, et des textures provisoires dessinees ici (les objets de la V13 de Paladium ne sont
  dans aucun des jars fournis). Le scaphandre et la combinaison thermique reprennent les textures
  du cuir du jeu, teintes (rien n'est copie : les modeles pointent sur celles du jeu).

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
# Le scaphandre et la combinaison : le cuir du jeu, teint.
DIVING_COLOR = 0x2F6F94
THERMAL_COLOR = 0xD0682B
ARMOR = [("helmet", "leather_helmet"), ("chestplate", "leather_chestplate"), ("leggings", "leather_leggings"),
         ("boots", "leather_boots")]


def signed(color):
    color |= 0xFF000000
    return color - (1 << 32) if color >= 1 << 31 else color


def models():
    for name in PLAIN_ITEMS:
        write("assets/%s/models/item/%s.json" % (NS, name),
              {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/%s" % (NS, name)}})
        write("assets/%s/items/%s.json" % (NS, name),
              {"model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, name)}})
    for suit, color in (("diving", DIVING_COLOR), ("thermal", THERMAL_COLOR)):
        for piece, leather in ARMOR:
            name = "%s_%s" % (suit, piece)
            write("assets/%s/models/item/%s.json" % (NS, name), {
                "parent": "minecraft:item/generated",
                "textures": {"layer0": "minecraft:item/%s" % leather, "layer1": "minecraft:item/%s_overlay" % leather},
            })
            write("assets/%s/items/%s.json" % (NS, name), {
                "model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, name),
                          "tints": [{"type": "minecraft:dye", "default": signed(color)}]},
            })
        layer = [{"texture": "minecraft:leather", "dyeable": {"color_when_undyed": signed(color)}},
                 {"texture": "minecraft:leather_overlay"}]
        write("assets/%s/equipment/%s.json" % (NS, suit), {"layers": {"humanoid": layer, "humanoid_leggings": layer}})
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
    write("assets/%s/blockstates/geode_crusher.json" % NS, {"variants": {"": {"model": "%s:block/geode_crusher" % NS}}})
    write("assets/%s/models/block/geode_crusher.json" % NS, {
        "parent": "minecraft:block/cube_bottom_top",
        "textures": {"top": "%s:block/geode_crusher_top" % NS, "side": "%s:block/geode_crusher_side" % NS,
                     "bottom": "%s:block/geode_crusher_bottom" % NS},
    })
    for name in ("fallendor_wall", "fallendor_geode", "geode_crusher"):
        write("assets/%s/items/%s.json" % (NS, name),
              {"model": {"type": "minecraft:model", "model": "%s:block/%s" % (NS, name)}})


# -- Les textures provisoires ---------------------------------------------------------------------

def textures():
    try:
        from PIL import Image
    except ImportError:
        print("Pillow absent : textures non redessinees", file=sys.stderr)
        return

    def canvas():
        return Image.new("RGBA", (16, 16), (0, 0, 0, 0))

    def save(image, path):
        full = os.path.join(RES, "assets", NS, "textures", path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        image.save(full)

    def put(image, x, y, color):
        if 0 <= x < 16 and 0 <= y < 16:
            image.putpixel((x, y), color)

    def shade(color, factor):
        r, g, b = color[:3]
        return (max(0, min(255, int(r * factor))), max(0, min(255, int(g * factor))),
                max(0, min(255, int(b * factor))), 255)

    def outline(image, color=(28, 24, 30, 255)):
        pixels = image.load()
        edge = []
        for y in range(16):
            for x in range(16):
                if pixels[x, y][3] == 0:
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        nx, ny = x + dx, y + dy
                        if 0 <= nx < 16 and 0 <= ny < 16 and pixels[nx, ny][3] > 0 and pixels[nx, ny] != color:
                            edge.append((x, y))
                            break
        for x, y in edge:
            pixels[x, y] = color

    # La geode : une roche ronde, fendue, l'amethyste dedans.
    geode = canvas()
    rock = (122, 112, 104, 255)
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 8.0
            if dx * dx / 36.0 + dy * dy / 30.0 <= 1.0:
                put(geode, x, y, shade(rock, 1.15 - 0.05 * (y - 3)))
    for y in range(5, 12):
        for x in range(5, 11):
            dx, dy = x - 7.5, y - 8.2
            if dx * dx / 7.0 + dy * dy / 9.0 <= 1.0:
                light = 1.25 if (x + y) % 3 == 0 else (0.95 if (x * 3 + y) % 4 == 0 else 1.08)
                put(geode, x, y, shade((150, 92, 214, 255), light))
    for x, y in ((6, 6), (8, 7), (7, 10), (9, 9)):
        put(geode, x, y, (236, 210, 255, 255))
    outline(geode)
    save(geode, "item/geode.png")

    # L'endium tellurique : un eclat bleu nuit, veine de cyan.
    endium = canvas()
    shard = [(7, 2), (8, 2), (6, 3), (9, 3), (6, 4), (10, 4), (5, 5), (10, 5)]
    for y in range(2, 15):
        half = min(y - 1, 15 - y, 4)
        for x in range(8 - half, 8 + half):
            put(endium, x, y, shade((26, 48, 86, 255), 1.0 + 0.04 * (8 - abs(x - 7.5)) - 0.02 * y))
    for x, y in ((7, 4), (7, 5), (8, 6), (8, 7), (7, 8), (7, 9), (8, 10), (8, 11), (9, 8), (6, 10)):
        put(endium, x, y, (68, 214, 214, 255))
    for x, y in ((6, 6), (9, 5)):
        put(endium, x, y, (160, 250, 250, 255))
    del shard
    outline(endium)
    save(endium, "item/telluric_endium.png")

    # Le filtre a gaz : une cartouche grise, bague verte, grille.
    filt = canvas()
    for y in range(3, 14):
        for x in range(4, 12):
            base = (150, 156, 162, 255) if y not in (6, 7) else (72, 170, 64, 255)
            put(filt, x, y, shade(base, 1.18 - 0.06 * abs(x - 6)))
    for x in range(5, 11, 2):
        for y in range(9, 13):
            put(filt, x, y, (80, 84, 90, 255))
    for x in range(5, 11):
        put(filt, x, 2, (190, 194, 198, 255))
    outline(filt)
    save(filt, "item/gas_filter.png")

    # La bouteille d'oxygene : une bonbonne bleue, robinet laiton.
    bottle = canvas()
    for y in range(4, 15):
        for x in range(5, 11):
            if (y == 4 or y == 14) and x in (5, 10):
                continue
            put(bottle, x, y, shade((48, 118, 196, 255), 1.2 - 0.07 * abs(x - 6)))
    for x in range(5, 11):
        put(bottle, x, 8, (236, 240, 244, 255))
    for x, y in ((7, 2), (8, 2), (7, 3), (8, 3), (9, 2), (10, 2)):
        put(bottle, x, y, (204, 160, 64, 255))
    outline(bottle)
    save(bottle, "item/oxygen_bottle.png")

    # La cellule de refroidissement : une pile cyan givree.
    cell = canvas()
    for y in range(3, 14):
        for x in range(4, 12):
            put(cell, x, y, shade((96, 214, 232, 255), 1.15 - 0.05 * abs(x - 6)))
    for x in range(6, 10):
        put(cell, x, 2, (176, 182, 190, 255))
    for x, y in ((8, 5), (8, 6), (8, 7), (8, 8), (8, 9), (8, 10), (6, 7), (7, 7), (9, 7), (10, 7), (6, 5), (10, 9),
                 (10, 5), (6, 9)):
        put(cell, x, y, (246, 252, 255, 255))
    outline(cell)
    save(cell, "item/cooling_cell.png")

    # Les blocs : la geode en paroi, le concasseur.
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

    side = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    for y in range(16):
        for x in range(16):
            metal = shade((132, 138, 146, 255), 0.9 + ((x + 2 * y) % 3) * 0.07)
            if y in (0, 15) or x in (0, 15):
                metal = (70, 74, 80, 255)
            if 5 <= y <= 10 and 3 <= x <= 12:
                metal = shade((52, 54, 60, 255), 1.0 + (x % 2) * 0.2)
            if y == 7 and 4 <= x <= 11:
                metal = (150, 92, 214, 255)
            side.putpixel((x, y), metal)
    save(side, "block/geode_crusher_side.png")
    top = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    for y in range(16):
        for x in range(16):
            color = shade((120, 126, 134, 255), 0.95 + ((x * 3 + y) % 4) * 0.04)
            if y in (0, 15) or x in (0, 15):
                color = (70, 74, 80, 255)
            dx, dy = x - 7.5, y - 7.5
            if dx * dx + dy * dy <= 20:
                color = shade((44, 46, 52, 255), 1.0 + ((x + y) % 2) * 0.3)
            if abs(dx - dy) < 0.8 and dx * dx + dy * dy <= 20:
                color = (188, 192, 198, 255)
            top.putpixel((x, y), color)
    save(top, "block/geode_crusher_top.png")
    bottom = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    for y in range(16):
        for x in range(16):
            bottom.putpixel((x, y), shade((96, 100, 108, 255), 0.9 + ((x + y) % 3) * 0.06))
    save(bottom, "block/geode_crusher_bottom.png")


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
