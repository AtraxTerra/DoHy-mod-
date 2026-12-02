#!/usr/bin/env python3
"""Les Grottes de Fallendor, les Landes et l'ancienne Mine : dimensions, biomes, features, recettes,
butins, modeles, textures et sons de la V13.

Usage :
    python3 -I tools/fallendor_assets.py
    python3 -I tools/fallendor_assets.py --import JobsReborn-1.111.1.pala

Ce que ce script ecrit (et lui seul) :

- `dohy:fallendor` : un monde vide (les grottes sont creusees par le code, `fallendor/`), son type
  de dimension (sans ciel, une lueur d'ambiance) et un biome par strate (brouillard et eau a la
  couleur de la strate, les bruits d'ambiance de la V13 pour les strates pierre, toxique et
  volcanique) ;
- `dohy:landes` : le generateur de l'overworld (biomes multi-noise du preset overworld, ou
  TerraBlender ajoute ceux de Biomes O' Plenty), et ses features filtrees sur la dimension
  (`dohy:in_dimension`) : les minerais du jeu, le zinc de Create et ceux de NTM NEXT (le datapack
  de la Terre les retire de tous les biomes de l'overworld), et les salles a spawner du Chasseur ;
- `dohy:mine` : l'ancienne Mine, gardee vide pour qu'un joueur deconnecte la-bas en revienne ;
- les recettes de l'equipement de la V13, le concasseur et ses modules, le broyeur, l'endium
  tellurique (une pepite d'endium, comme dans la V13) ;
- les modeles des objets et des blocs de la V13.

Les textures, les modeles 3D et les sons de la V13 sont ceux du jar JobsReborn 1.111.1 (Paladium
Games), fourni par le joueur ; credit dans le README (« Credits des textures »). Le jar n'est pas
dans le depot : `--import` les reprend une fois, le reste du script n'en a pas besoin. Ce qu'il
reprend :

- les icones des objets (16 x 16), telles quelles, et le masque a gaz de DoHy prend celle du masque
  de la V13 ;
- la geode de grotte : ses deux formes fermees (modeles Bedrock et textures), que ce script
  traduit en modeles de bloc, posees contre la roche ; l'icone de la geode sert aux particules ;
- le concasseur : son modele Bedrock, ses animations (normalisees par `tools/rpg_entities.py`) et
  sa texture, lus par le mod (`GeodeCrusherRenderer`) ; son icone d'objet est rendue ici, en
  logiciel, depuis sa geometrie (`tools/palapet_assets.py`) ; la texture de bloc du jar sert aux
  particules ;
- le broyeur de geodes, de meme (`GeodeCrackerRenderer`), son icone rendue sans la geode, le faisceau
  ni la fumee de son animation ; l'etau de son ecran (`vise.png`, reduit, et une copie en miroir pour
  la machoire de gauche) ; les icones des geodes pre-ouvertes ;
- la presse de l'ecran du concasseur (`press_top.png` et `press_bottom.png`, la partie qui touche la
  geode, reduite) et les icones de ses trois modules ;
- le panneau des strates (`BlockMinerPanel`) : son modele Bedrock, son animation et sa texture, lus
  par le mod (`StrataPanelRenderer`) ; son icone est rendue sans ses eclats ; et l'ecran des strates :
  le ciel et les cinq bandes peintes de la coupe de la grotte, reduits ;
- le coffre secret des zones secretes (`BlockMinerChest`) : son modele Bedrock, son animation
  d'ouverture et sa texture, lus par le mod (`SecretChestRenderer`) ; son icone est rendue sans ses
  bulles ; et la boussole de salle (`UIJobsMinerRoomCompass`) : la fleche, le losange et son cercle,
  des SVG du jar que ce script remplit en PNG blancs (le mod les teinte) ; la lueur de « STRATE
  DEBLOQUEE » (`glow.png`), quand le mur de fin s'effondre ; le vignettage de la descente vers les
  strates (`vignette.png`), dont les couches sont celles de l'ecran des strates ;
- le boost de grotte (le Filon riche, `MinerBoostManager`) : l'eclair de son bouton, un SVG en pixels
  du jar, en PNG blanc pour l'ecran des strates (le mod le teinte) et en icone violette des effets en
  cours ;
- l'ecran des strates de la V13 (`UIJobsMinerStrata`) : la carte des strates (le ciel et les cinq
  bandes, a la moitie de leur taille, et le lisere de roche entre deux bandes), la pointe de
  l'etiquette rouge de la strate choisie, la fleche du bouton « Se teleporter », la coche des
  prerequis remplis, le cadenas et les chaines des strates fermees ;
- la pioche des dieux de la V13 (`ItemMinerGodPickaxe`) : ses vingt apparences, une tous les cinq
  niveaux, en icone dans les inventaires et en 3D dans la main (modeles, reglages d'affichage,
  textures ; la derniere s'anime). Ce script ecrit la definition d'objet `palamod:god_pickaxe` ;
  `tools/palamod_assets.py` n'en ecrit plus que les noms ;
- la cellule de refroidissement, le filtre, le masque a gaz et la bouteille d'oxygene en 3D, dans la
  main, au sol et dans un cadre (modeles, reglages d'affichage de Blockbench, textures) ; l'icone
  plate reste dans les inventaires ;
- les armures portees en 3D : le scaphandre, la combinaison thermique et le masque a gaz (modeles,
  textures) ;
- les bruits du concasseur et du broyeur, et les bruits d'ambiance des strates pierre, toxique et
  volcanique ;
- les ecrans des grottes de la V13 : la fleche de la jauge de profondeur (`UIJobsMinerDepth`, un SVG
  du jar en PNG blanc), les ornements de la decouverte d'une strate (`UIJobsMinerDiscovery`, ceux du
  kit), la tete de mort et les braises de l'ecran de mort (`UIJobsMinerDeath`).

Les portraits des cartes « MOBS » de l'ecran des strates sont rendus ici, en logiciel, depuis les
modeles des monstres de donjon deja dans le depot (`assets/palarpg`, repris du jar PalaRPG).

Seules les couches plates des armures (le rendu de secours, si leur modele 3D ne se lit pas)
restent tirees du PalaMod deja dans le depot, recolorees aux teintes de la V13 : le titane en rouge
pour le scaphandre, le paladium vert en turquoise pour la combinaison thermique.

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

CAVE_MOOD = {"block_search_extent": 8, "offset": 2.0, "sound": "minecraft:ambient.cave", "tick_delay": 6000}

# Les bruits d'ambiance de la V13, par strate (JobsReborn 1.111.1, sounds/miner/ambience) : un bruit
# tire au hasard, une chance sur 125 par tick (toutes les six secondes en moyenne).
AMBIENCE = {
    "pierre": ["pebble_07", "pebble_08", "pebble_09", "pebble_10", "pebble_11", "pebble_12", "rock_06", "rock_07",
               "rock_08"],
    "toxique": ["acid_05", "ethereal_06", "ethereal_07", "ethereal_08", "ethereal_09", "ethereal_10", "ethereal_11",
                "organic_01", "organic_02", "organic_03", "organic_04", "vegetation_04", "vegetation_05",
                "vegetation_06"],
    "volcanique": ["bubble_01", "bubble_02", "bubble_03", "bubble_04", "bubble_05", "bubble_06", "bubble_07",
                   "fire_distant_01", "fire_distant_02", "fire_distant_03", "fire_distant_04", "fire_distant_05",
                   "fire_distant_06", "magma_distant_02", "magma_distant_03", "magma_distant_04", "magma_distant_05",
                   "sizzle_distant_01", "sizzle_distant_02", "sizzle_distant_03", "whoosh_fire_01", "whoosh_fire_02",
                   "whoosh_fire_03", "whoosh_fire_04"],
}
AMBIENCE_CHANCE = 0.008

# Ce qui flotte dans l'air de chaque strate (les chutes d'ambiance de la V13, AmbienceFallKind) : des
# particules du jeu, une chance par case d'air que le client anime autour du joueur. Les lucioles de
# la plaine, la poussiere de la pierre, les spores de la toxique, les particules de l'eau de
# l'aquatique, les cendres de la volcanique.
PARTICLES = {
    "plaine": [("minecraft:firefly", 0.0015)],
    "pierre": [("minecraft:white_ash", 0.006)],
    "toxique": [("minecraft:spore_blossom_air", 0.012)],
    "aquatique": [("minecraft:underwater", 0.01)],
    "volcanique": [("minecraft:ash", 0.04), ("minecraft:white_ash", 0.008)],
}

EMPTY_SPAWNERS = {kind: [] for kind in ("ambient", "axolotls", "creature", "misc", "monster",
                                       "underground_water_creature", "water_ambient", "water_creature")}


def fallendor():
    write("data/%s/dimension_type/fallendor.json" % NS, {
        "ambient_light": 0.2,
        "attributes": {
            "minecraft:audio/ambient_sounds": {"mood": CAVE_MOOD},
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
        attributes = {"minecraft:visual/fog_color": fog}
        if name in PARTICLES:
            attributes["minecraft:visual/ambient_particles"] = [
                {"particle": {"type": particle}, "probability": chance} for particle, chance in PARTICLES[name]]
        if name in AMBIENCE:
            # Les bruits de la strate s'ajoutent a l'ambiance des grottes (qu'un biome remplace).
            attributes["minecraft:audio/ambient_sounds"] = {
                "additions": [{"sound": "%s:fallendor.ambience.%s" % (NS, name), "tick_chance": AMBIENCE_CHANCE}],
                "mood": CAVE_MOOD,
            }
        write("data/%s/worldgen/biome/fallendor_%s.json" % (NS, name), {
            "attributes": attributes,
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
    # L'endium tellurique de la V13 : une pepite d'endium (la recette d'avant, un fragment, est retiree).
    shapeless("endium_nugget_from_telluric_endium", ["dohy:telluric_endium"], "palamod:endium_nugget")
    remove("data/%s/recipe/endium_fragment_from_telluric_endium.json" % NS)
    # Le concasseur de la V13 : amethyste et titane compresses, le broyeur, deux pistons, le four en paladium.
    shaped("geode_crusher", ["AGA", "PFP", "TTT"],
           {"A": "palamod:compressed_amethyst", "G": "dohy:geode_cracker", "P": "minecraft:piston",
            "F": "palamod:paladium_furnace", "T": ctit}, "dohy:geode_crusher", category="misc")
    # Ses modules (MinerUpgradeType) : stockage, butin, production.
    shaped("crusher_module_storage", ["TCT", "CHC", "TCT"],
           {"T": "palamod:titane_ingot", "C": "minecraft:chest", "H": "minecraft:hopper"},
           "dohy:crusher_module_storage", category="misc")
    shaped("crusher_module_loot", ["FDF", "DPD", "FDF"],
           {"F": "palamod:fortune_modifier", "D": "minecraft:diamond_block", "P": "palamod:compressed_paladium"},
           "dohy:crusher_module_loot", category="misc")
    shaped("crusher_module_production", ["SGS", "GPG", "SGS"],
           {"S": "palamod:speed_modifier", "G": "minecraft:gold_block", "P": "palamod:compressed_paladium"},
           "dohy:crusher_module_production", category="misc")
    # Le broyeur de la V13 : fer, piston, pierre.
    shaped("geode_cracker", ["IPI", "S S", "III"],
           {"I": "minecraft:iron_ingot", "P": "minecraft:piston", "S": "minecraft:stone"}, "dohy:geode_cracker",
           category="misc")


def loot():
    # La geode de grotte donne la geode de sa rarete (la strate y est notee par FallendorEvents).
    write("data/%s/loot_table/blocks/fallendor_geode.json" % NS, {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "entries": [{"type": "minecraft:alternatives", "children": [
                {"type": "minecraft:item", "name": "dohy:%s" % geode_item(rarity),
                 "conditions": [{"condition": "minecraft:block_state_property", "block": "dohy:fallendor_geode",
                                 "properties": {"rarity": rarity}}],
                 "functions": [
                     {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune",
                      "formula": "minecraft:ore_drops"},
                     {"function": "minecraft:explosion_decay"},
                 ]} for rarity in RARITIES]}],
        }],
    })
    # Le broyeur tient sur deux blocs : l'objet tombe de la moitie basse seulement.
    write("data/%s/loot_table/blocks/geode_cracker.json" % NS, {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "entries": [{"type": "minecraft:item", "name": "dohy:geode_cracker"}],
            "conditions": [{"condition": "minecraft:survives_explosion"},
                           {"condition": "minecraft:block_state_property", "block": "dohy:geode_cracker",
                            "properties": {"half": "lower"}}],
        }],
    })
    # Le concasseur tient sur six cases : l'objet tombe de la partie principale seulement.
    write("data/%s/loot_table/blocks/geode_crusher.json" % NS, {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "entries": [{"type": "minecraft:item", "name": "dohy:geode_crusher"}],
            "conditions": [{"condition": "minecraft:survives_explosion"},
                           {"condition": "minecraft:block_state_property", "block": "dohy:geode_crusher",
                            "properties": {"part": "main"}}],
        }],
    })


# -- La V13 : JobsReborn 1.111.1 ---------------------------------------------------------------------

# Les raretes des geodes de la V13 (MinerGeodeRarity) ; la geode commune garde son nom d'objet.
RARITIES = ["common", "rare", "epic", "legendary"]


def geode_item(rarity):
    return "geode" if rarity == "common" else "geode_%s" % rarity


# Les modules du concasseur : nom dans le mod, icone dans le jar (MinerUpgradeType).
MODULES = {"production": "production", "storage": "container", "loot": "loot"}
PLAIN_ITEMS = [geode_item(rarity) for rarity in RARITIES] + [geode_item(rarity) + "_opened" for rarity in RARITIES] \
    + ["telluric_endium", "gas_filter", "oxygen_bottle", "cooling_cell"] \
    + ["crusher_module_%s" % name for name in MODULES]
ARMOR = ["helmet", "chestplate", "leggings", "boots"]
SUITS = ("diving", "thermal")

JAR = "assets/jobs/"
JAR_ITEMS = JAR + "textures/items/miner/"
JAR_BLOCKS = JAR + "textures/blocks/miner/"
JAR_MODELS = JAR + "models/miner/"
JAR_SOUNDS = JAR + "sounds/miner/"

# Les icones d'objet (16 x 16) : nom dans le jar, nom dans le mod.
ICONS = {
    "equipment/coolant_cell": "cooling_cell",
    "material/telluric_endium_nugget": "telluric_endium",
    "equipment/oxygen_bottle": "oxygen_bottle",
    "equipment/filter": "gas_filter",
    "equipment/gas_mask": "gas_mask",
}
ICONS.update({"equipment/%s_%s" % (suit, piece): "%s_%s" % (suit, piece) for suit in SUITS for piece in ARMOR})
# Les objets en 3D dans la main : nom dans le mod, (dossier du modele dans le jar, cote de sa texture).
ITEMS_3D = {"cooling_cell": ("coolant_cell", 48), "gas_filter": ("filter", 32), "gas_mask": ("gas_mask", 48),
            "oxygen_bottle": ("oxygen_bottle", 32)}
# Les armures portees en 3D : dossier, cote de la texture.
SUITS_3D = {"diving": 64, "thermal": 80, "gas_mask": 48}
# Les deux formes fermees de la geode de grotte : a la grande, b la petite.
GEODES = ("a", "b")
# Le concasseur : six cases (la principale, celle de devant, celle de derriere, et les trois du dessus).
CRUSHER_PARTS = ["main", "front", "back", "main_top", "front_top", "back_top"]
CRUSHER_ICON = 32
# Le broyeur : son icone, sans les os que son animation `off` cache (la geode, le faisceau, la fumee).
CRACKER_ICON = 32
CRACKER_HIDDEN = {"geode", "beam", "vfx_smoke"}
# L'etau de l'ecran du broyeur : vise.png (1450 x 583) reduit a deux fois sa taille a l'ecran (80 x 32).
VISE = JAR + "textures/ui/miner/geodecracker/vise.png"
VISE_SIZE = (160, 64)
# La presse de l'ecran du concasseur (235 x 212 chacune) : les 118 pixels qui touchent la geode, reduits
# a deux fois leur taille a l'ecran (36 x 18).
PRESS = JAR + "textures/ui/miner/geodecrusher/press_%s.png"
PRESS_KEEP = 118
PRESS_SIZE = (72, 36)
# La pioche des dieux : vingt apparences (getTier : niveau affiche - 1, divise par 5) ; le cote de la
# texture de chaque modele 3D (le dossier du jar est l'apparence + 1) ; la derniere s'anime (idle).
POG_TIERS = 20
# Le panneau des strates : son icone sans les eclats de son animation ; la coupe de l'ecran des strates
# (1920 pixels de large), reduite a deux fois sa taille a l'ecran (200 de large).
PANEL_ICON = 32
PANEL_HIDDEN = {"vfx_particle"}
STRATA_UI = JAR + "textures/ui/miner/strata/"
STRATA_BANDS = {"space": (416, 26), "plaine": (416, 52), "pierre": (416, 52), "toxique": (416, 52),
                "aquatique": (416, 52), "volcanique": (416, 43)}
# Le coffre secret : son icone sans les bulles de son animation.
CHEST_ICON = 32
CHEST_HIDDEN = {"bubbles"}
# La boussole de salle : les formes SVG de la V13 (des chemins M, L, Z), en PNG blancs de ce cote.
COMPASS_SHAPES = {"compass": ("boost/compass.svg", 40), "diamond": ("kit/diamond.svg", 64),
                  "diamond_ring": ("strata/diamond_ring.svg", 64)}
MINER_UI = JAR + "textures/ui/miner/"
# L'ecran des strates de la V13 : la carte (le ciel et les cinq bandes, la moitie de leur taille), la
# pointe de l'etiquette rouge de la strate choisie et la fleche du bouton « Se teleporter ».
MAP_BANDS = ("space", "plaine", "pierre", "toxique", "aquatique", "volcanique")
STRATA_TAG = ("strata/tag_point.svg", 32, 64)
STRATA_ARROW = "strata/arrow.svg"
# La coche des prerequis remplis, le cadenas des strates fermees et les chaines tendues sur leur bande
# (des points blancs a 75 %, comme dans le SVG), en PNG blancs que le mod teinte ; le lisere de roche
# entre deux bandes de la carte, a la moitie de sa taille.
STRATA_SHAPES = {"check": ("strata/check.svg", 56, 48, False), "lock": ("strata/lock.svg", 48, 50, False),
                 "chains": ("strata/chains.svg", 1008, 181, True)}
STRATA_SEPARATOR = ("strata/separator.png", (1920, 48), (960, 24))
# Les portraits des creatures de Fallendor (les monstres des donjons, data/palarpg/rpg_skins.json) pour
# les cartes « MOBS » de l'ecran des strates : leur modele Bedrock de trois quarts, rendu ici.
PORTRAIT = 64
# Le Filon riche : l'eclair du bouton de boost (un SVG de carres, 12 x 18 unites), blanc pour l'ecran,
# violet (#C084FC, sa couleur dans la V13) dans les effets en cours.
BOOST_BOLT = JAR + "textures/ui/botanist/control/button/boost.svg"
BOOST_PURPLE = (0xC0, 0x84, 0xFC)
# Les ecrans des grottes : la fleche de la jauge de profondeur (12 x 18, rendue au double), les
# ornements de la decouverte, la tete de mort et les huit images des braises de l'ecran de mort.
DEPTH_ARROW = ("depth/arrow.svg", 24, 36)
CAVE_SCREENS = {JAR + "textures/ui/kit/ornament_left.png": ("ornament_left", (39, 30)),
                JAR + "textures/ui/kit/ornament_right.png": ("ornament_right", (39, 30)),
                JAR + "textures/ui/miner/death/skull.png": ("death_skull", (16, 16)),
                JAR + "textures/vfx/miner/ember.png": ("death_ember", (64, 8))}
POG_SIDES = [32, 32, 32, 32, 32, 32, 32, 48, 48, 32, 32, 48, 48, 48, 48, 64, 48, 64, 48, 64]
POG_ANIMATED = {19: "idle"}


def v13_files():
    """Ce que --import reprend : (chemin dans le jar, chemin sous assets/dohy, controle)."""
    files = []
    for source, name in ICONS.items():
        files.append((JAR_ITEMS + source + ".png", "textures/item/%s.png" % name, (16, 16)))
    for rarity in RARITIES:
        files.append((JAR_ITEMS + "geode/%s.png" % rarity, "textures/item/%s.png" % geode_item(rarity), (16, 16)))
        files.append((JAR_ITEMS + "geode/%s_opened.png" % rarity, "textures/item/%s_opened.png" % geode_item(rarity),
                      (16, 16)))
        files.append((JAR_BLOCKS + "geode/%s.png" % rarity, "textures/block/fallendor_geode_%s.png" % rarity, (16, 16)))
    files.append((JAR_BLOCKS + "machine/geode_crusher.png", "textures/block/geode_crusher.png", (16, 16)))
    for size in GEODES:
        files.append((JAR_MODELS + "geode/%s_close/model.json" % size, "fallendor/geode/%s.json" % size, "json"))
        for rarity in RARITIES:
            files.append((JAR_MODELS + "geode/%s_close/%s.png" % (size, rarity),
                          "textures/block/fallendor_geode_%s_%s.png" % (size, rarity), (64, 64)))
    files.append((JAR_MODELS + "geode_crusher/model.json", "fallendor/geode_crusher/model.json", "json"))
    files.append((JAR_MODELS + "geode_crusher/animation.json", "fallendor/geode_crusher/animation.json",
                  "animation"))
    files.append((JAR_MODELS + "geode_crusher/texture.png", "textures/fallendor/geode_crusher.png", (80, 80)))
    files.append((JAR_BLOCKS + "machine/geode_cracker.png", "textures/block/geode_cracker.png", (16, 16)))
    files.append((JAR_BLOCKS + "panel.png", "textures/block/strata_panel.png", (16, 16)))
    files.append((JAR_MODELS + "panel/model.json", "fallendor/strata_panel/model.json", "json"))
    files.append((JAR_MODELS + "panel/animation.json", "fallendor/strata_panel/animation.json", "animation"))
    files.append((JAR_MODELS + "panel/texture.png", "textures/fallendor/strata_panel.png", (64, 64)))
    files.append((JAR_BLOCKS + "chest.png", "textures/block/secret_chest.png", (16, 16)))
    files.append((STRATA_UI + "glow.png", "textures/gui/fallendor/glow.png", (128, 128)))
    files.append((STRATA_UI + "vignette.png", "textures/gui/fallendor/vignette.png", (480, 270)))
    for source, (name, size) in CAVE_SCREENS.items():
        files.append((source, "textures/gui/fallendor/%s.png" % name, size))
    files.append((JAR_MODELS + "chest/model.json", "fallendor/secret_chest/model.json", "json"))
    files.append((JAR_MODELS + "chest/animation.json", "fallendor/secret_chest/animation.json", "animation"))
    files.append((JAR_MODELS + "chest/texture.png", "textures/fallendor/secret_chest.png", (128, 128)))
    for tier in range(POG_TIERS):
        folder = JAR_MODELS + "items/pog/%d/" % (tier + 1)
        files.append((JAR_ITEMS + "pog/god_pickaxe_%d.png" % tier, "textures/item/god_pickaxe_%d.png" % tier,
                      (16, 16)))
        files.append((folder + "model.json", "fallendor/god_pickaxe/%d/model.json" % tier, "json"))
        files.append((folder + "display.json", "fallendor/god_pickaxe/%d/display.json" % tier, "json"))
        files.append((folder + "texture.png", "textures/fallendor/god_pickaxe/%d.png" % tier,
                      (POG_SIDES[tier], POG_SIDES[tier])))
        if tier in POG_ANIMATED:
            files.append((folder + "animation.json", "fallendor/god_pickaxe/%d/animation.json" % tier, "animation"))
    for name, source in MODULES.items():
        files.append((JAR_ITEMS + "upgrade/%s.png" % source, "textures/item/crusher_module_%s.png" % name,
                      (16, 16)))
    files.append((JAR_MODELS + "geode_cracker/model.json", "fallendor/geode_cracker/model.json", "json"))
    files.append((JAR_MODELS + "geode_cracker/animation.json", "fallendor/geode_cracker/animation.json",
                  "animation"))
    files.append((JAR_MODELS + "geode_cracker/texture.png", "textures/fallendor/geode_cracker.png", (64, 64)))
    for name, (folder, side) in ITEMS_3D.items():
        files.append((JAR_MODELS + "items/%s/model.json" % folder, "fallendor/item/%s/model.json" % name, "json"))
        files.append((JAR_MODELS + "items/%s/display.json" % folder, "fallendor/item/%s/display.json" % name, "json"))
        files.append((JAR_MODELS + "items/%s/texture.png" % folder, "textures/fallendor/item/%s.png" % name,
                      (side, side)))
    for suit, side in SUITS_3D.items():
        files.append((JAR_MODELS + "armor/%s/model.json" % suit, "fallendor/armor/%s.json" % suit, "json"))
        files.append((JAR_MODELS + "armor/%s/texture.png" % suit, "textures/fallendor/armor/%s.png" % suit,
                      (side, side)))
    files.append((JAR_SOUNDS + "geode_crusher/working.ogg", "sounds/fallendor/crusher.ogg", "ogg"))
    files.append((JAR_SOUNDS + "geode_cracker/working.ogg", "sounds/fallendor/cracker.ogg", "ogg"))
    for stratum, names in AMBIENCE.items():
        for name in names:
            files.append((JAR_SOUNDS + "ambience/%s/%s.ogg" % (stratum, name),
                          "sounds/fallendor/%s/%s.ogg" % (stratum, name), "ogg"))
    return files


def import_from(jar):
    """Reprend du jar ce que liste v13_files(), et rend l'icone du concasseur depuis son modele."""
    import io
    import struct
    import tempfile
    import zipfile
    from PIL import Image
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import palapet_assets  # nos outils : le rendu en logiciel d'un modele Bedrock
    import rpg_entities  # nos outils : la normalisation des animations Bedrock

    def save(relative, data):
        full = os.path.join(RES, "assets", NS, relative)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "wb") as handle:
            handle.write(data)

    with zipfile.ZipFile(jar) as archive, tempfile.TemporaryDirectory() as scratch:
        names = set(archive.namelist())

        def read_jar(source):
            if source not in names:
                raise SystemExit("%s absent du jar %s" % (source, jar))
            return archive.read(source)

        for source, target, check in v13_files():
            data = read_jar(source)
            if check == "json":
                json.loads(data.decode("utf-8"))
            elif check == "ogg":
                if data[:4] != b"OggS":
                    raise SystemExit("%s : ce n'est pas un Ogg" % source)
            elif check == "animation":
                raw = os.path.join(scratch, "animation.json")
                with open(raw, "wb") as handle:
                    handle.write(data)
                data = (json.dumps(rpg_entities.convert_animations(raw), separators=(",", ":")) + "\n").encode("utf-8")
            elif data[:8] != b"\x89PNG\r\n\x1a\n" or struct.unpack(">II", data[16:24]) != check:
                raise SystemExit("%s : pas un PNG de %s" % (source, check))
            save(target, data)
        # L'icone du concasseur, de trois quarts et d'en haut : sa face, sa vitre et sa roue.
        geometry = json.loads(read_jar(JAR_MODELS + "geode_crusher/model.json").decode("utf-8"))[
            "minecraft:geometry"][0]
        texture = Image.open(io.BytesIO(read_jar(JAR_MODELS + "geode_crusher/texture.png"))).convert("RGBA")
        icon = palapet_assets.render(geometry, texture, CRUSHER_ICON, yaw=-125.0, pitch=-28.0, margin=1)
        save("textures/item/geode_crusher.png", palapet_assets.png_bytes(icon))
        # L'icone du broyeur, sa trappe a gauche et son levier a droite, au repos.
        geometry = json.loads(read_jar(JAR_MODELS + "geode_cracker/model.json").decode("utf-8"))[
            "minecraft:geometry"][0]
        texture = Image.open(io.BytesIO(read_jar(JAR_MODELS + "geode_cracker/texture.png"))).convert("RGBA")
        icon = palapet_assets.render(without(geometry, CRACKER_HIDDEN), texture, CRACKER_ICON, yaw=55.0,
                                     pitch=-20.0, margin=1)
        save("textures/item/geode_cracker.png", palapet_assets.png_bytes(icon))
        # L'etau : la machoire de droite telle quelle (son plateau contre la geode), celle de gauche en miroir.
        vise = Image.open(io.BytesIO(read_jar(VISE))).convert("RGBA")
        if vise.size != (1450, 583):
            raise SystemExit("%s : %s au lieu de 1450 x 583" % (VISE, vise.size))
        vise = vise.resize(VISE_SIZE, Image.LANCZOS)
        save("textures/gui/fallendor/vise.png", palapet_assets.png_bytes(vise))
        save("textures/gui/fallendor/vise_left.png",
             palapet_assets.png_bytes(vise.transpose(Image.FLIP_LEFT_RIGHT)))
        # Le panneau des strates, de face, sans ses eclats.
        geometry = json.loads(read_jar(JAR_MODELS + "panel/model.json").decode("utf-8"))["minecraft:geometry"][0]
        texture = Image.open(io.BytesIO(read_jar(JAR_MODELS + "panel/texture.png"))).convert("RGBA")
        icon = palapet_assets.render(without(geometry, PANEL_HIDDEN), texture, PANEL_ICON, yaw=-25.0, pitch=-10.0,
                                     margin=1)
        save("textures/item/strata_panel.png", palapet_assets.png_bytes(icon))
        # Le coffre secret, de trois quarts, sa serrure devant, sans ses bulles.
        geometry = json.loads(read_jar(JAR_MODELS + "chest/model.json").decode("utf-8"))["minecraft:geometry"][0]
        texture = Image.open(io.BytesIO(read_jar(JAR_MODELS + "chest/texture.png"))).convert("RGBA")
        icon = palapet_assets.render(without(geometry, CHEST_HIDDEN), texture, CHEST_ICON, yaw=-30.0, pitch=-25.0,
                                     margin=1)
        save("textures/item/secret_chest.png", palapet_assets.png_bytes(icon))
        # La boussole de salle : ses trois formes, blanches.
        for name, (source, side) in COMPASS_SHAPES.items():
            save("textures/gui/fallendor/%s.png" % name,
                 palapet_assets.png_bytes(svg_shape(read_jar(MINER_UI + source), side)))
        # Le Filon riche : l'eclair, blanc et double pour l'ecran ; violet, ombre, dans les effets.
        bolt = svg_cells(read_jar(BOOST_BOLT))
        save("textures/gui/fallendor/boost.png",
             palapet_assets.png_bytes(bolt.resize((bolt.width * 2, bolt.height * 2), Image.NEAREST)))
        save("textures/mob_effect/filon_riche.png", palapet_assets.png_bytes(effect_icon(bolt)))
        # La carte de l'ecran des strates : le ciel et les bandes, a la moitie de leur taille.
        for name in MAP_BANDS:
            source = STRATA_UI + ("%s.png" % name if name == "space" else "band/%s.png" % name)
            band = Image.open(io.BytesIO(read_jar(source))).convert("RGBA")
            size = (band.size[0] // 2, band.size[1] // 2)
            save("textures/gui/fallendor/strata/map_%s.png" % name,
                 palapet_assets.png_bytes(band.resize(size, Image.LANCZOS)))
        tag = svg_shape(read_jar(MINER_UI + STRATA_TAG[0]), STRATA_TAG[1], STRATA_TAG[2])
        save("textures/gui/fallendor/strata/tag_point.png", palapet_assets.png_bytes(tag))
        arrow = svg_cells(read_jar(MINER_UI + STRATA_ARROW))
        save("textures/gui/fallendor/strata/arrow.png",
             palapet_assets.png_bytes(arrow.resize((arrow.width * 2, arrow.height * 2), Image.NEAREST)))
        arrow = svg_shape(read_jar(MINER_UI + DEPTH_ARROW[0]), DEPTH_ARROW[1], DEPTH_ARROW[2])
        save("textures/gui/fallendor/depth_arrow.png", palapet_assets.png_bytes(arrow))
        for name, (source, side, tall, union) in STRATA_SHAPES.items():
            save("textures/gui/fallendor/strata/%s.png" % name,
                 palapet_assets.png_bytes(svg_shape(read_jar(MINER_UI + source), side, tall, union)))
        separator = Image.open(io.BytesIO(read_jar(MINER_UI + STRATA_SEPARATOR[0]))).convert("RGBA")
        if separator.size != STRATA_SEPARATOR[1]:
            raise SystemExit("%s : %s au lieu de %s" % (STRATA_SEPARATOR[0], separator.size, STRATA_SEPARATOR[1]))
        save("textures/gui/fallendor/strata/separator.png",
             palapet_assets.png_bytes(separator.resize(STRATA_SEPARATOR[2], Image.LANCZOS)))
        # La coupe de la grotte : le ciel et les cinq bandes, reduits.
        for name, size in STRATA_BANDS.items():
            source = STRATA_UI + ("%s.png" % name if name == "space" else "band/%s.png" % name)
            band = Image.open(io.BytesIO(read_jar(source))).convert("RGBA")
            if band.size[0] != 1920:
                raise SystemExit("%s : %s pixels de large au lieu de 1920" % (source, band.size[0]))
            save("textures/gui/fallendor/strata/%s.png" % name,
                 palapet_assets.png_bytes(band.resize(size, Image.LANCZOS)))
        # La presse : le bas de la moitie du haut, le haut de la moitie du bas.
        for half in ("top", "bottom"):
            press = Image.open(io.BytesIO(read_jar(PRESS % half))).convert("RGBA")
            if press.size != (235, 212):
                raise SystemExit("%s : %s au lieu de 235 x 212" % (PRESS % half, press.size))
            box = (0, 212 - PRESS_KEEP, 235, 212) if half == "top" else (0, 0, 235, PRESS_KEEP)
            save("textures/gui/fallendor/press_%s.png" % half,
                 palapet_assets.png_bytes(press.crop(box).resize(PRESS_SIZE, Image.LANCZOS)))
    print("JobsReborn : %d fichiers repris de %s" % (len(v13_files()) + 14 + len(STRATA_BANDS) + len(MAP_BANDS)
                                                     + len(COMPASS_SHAPES) + len(STRATA_SHAPES),
                                                     os.path.basename(jar)))


def svg_paths(text):
    """Les contours des chemins d'un SVG de la V13 (commandes absolues M, L, H, V, Z), dans le repere de
    son viewBox : une liste de points par sous-chemin."""
    import re
    shapes = []
    for path in re.findall(r'<path[^>]*\sd="([^"]+)"', text):
        if re.search(r"[^MLHVZ0-9.\s,-]", path):
            raise SystemExit("chemin SVG inattendu : %s" % path)
        points, command, x, y = None, None, 0.0, 0.0
        tokens = re.findall(r"[MLHVZ]|-?\d+(?:\.\d+)?", path)
        index = 0
        while index < len(tokens):
            token = tokens[index]
            if token in ("M", "L", "H", "V", "Z"):
                command = token
                index += 1
                if command == "Z" and points:
                    shapes.append(points)
                    points = None
                continue
            if command == "M":
                if points:
                    shapes.append(points)
                x, y = float(tokens[index]), float(tokens[index + 1])
                points = [(x, y)]
                command = "L"
                index += 2
            elif command == "L":
                x, y = float(tokens[index]), float(tokens[index + 1])
                points.append((x, y))
                index += 2
            elif command in ("H", "V"):
                if command == "H":
                    x = float(tokens[index])
                else:
                    y = float(tokens[index])
                points.append((x, y))
                index += 1
            else:
                raise SystemExit("chemin SVG inattendu : %s" % path)
        if points:
            shapes.append(points)
    return shapes


def svg_shape(data, side, height=None, union=False):
    """Une forme d'un SVG de la V13 (des chemins M, L, H, V, Z), blanche, de `side` pixels de large (et
    `height` de haut, `side` par defaut) : remplie plus grande, puis reduite (les bords lisses). Les
    sous-chemins se remplissent pair-impair (les trous du cadenas), ou en union (`union`, les centaines
    de points des chaines) ; l'opacite de remplissage du SVG est gardee."""
    import re
    from PIL import Image, ImageChops, ImageDraw
    text = data.decode("utf-8")
    view = [float(value) for value in re.search(r'viewBox="([^"]+)"', text).group(1).split()]
    opacity = re.search(r'fill-opacity="([0-9.]+)"', text)
    opacity = float(opacity.group(1)) if opacity else 1.0
    height = height or side
    factor = 4 if union else 8
    big = side * factor
    tall = height * factor
    mask = Image.new("L", (big, tall), 0)
    for contour in svg_paths(text):
        points = [((px - view[0]) / view[2] * big, (py - view[1]) / view[3] * tall) for px, py in contour]
        if union:
            ImageDraw.Draw(mask).polygon(points, fill=255)
            continue
        layer = Image.new("L", (big, tall), 0)
        ImageDraw.Draw(layer).polygon(points, fill=255)
        mask = ImageChops.difference(mask, layer)
    alpha = mask.resize((side, height), Image.LANCZOS)
    if opacity < 1.0:
        alpha = alpha.point(lambda value: int(value * opacity + 0.5))
    image = Image.new("RGBA", (side, height), (255, 255, 255, 0))
    image.putalpha(alpha)
    return image


def svg_cells(data):
    """Un SVG en pixels de la V13 (des chemins M, L, Z, chacun un rectangle, remplis sans regle
    pair-impair) : un pixel blanc par unite de son viewBox."""
    import re
    from PIL import Image, ImageDraw
    text = data.decode("utf-8")
    view = [float(value) for value in re.search(r'viewBox="([^"]+)"', text).group(1).split()]
    image = Image.new("RGBA", (int(view[2]), int(view[3])), (255, 255, 255, 0))
    draw = ImageDraw.Draw(image)
    for path in re.findall(r'<path[^>]*\sd="([^"]+)"', text):
        if re.search(r"[^MLZ0-9.\s,-]", path):
            raise SystemExit("chemin SVG inattendu : %s" % path)
        for sub in re.findall(r"M[^M]*", path):
            numbers = [float(value) for value in re.findall(r"-?\d+(?:\.\d+)?", sub)]
            xs, ys = numbers[0::2], numbers[1::2]
            if len(set(xs)) != 2 or len(set(ys)) != 2:
                raise SystemExit("forme SVG qui n'est pas un rectangle : %s" % sub)
            draw.rectangle((min(xs) - view[0], min(ys) - view[1], max(xs) - view[0] - 1, max(ys) - view[1] - 1),
                           fill=(255, 255, 255, 255))
    return image


def effect_icon(bolt):
    """L'icone d'un effet (18 x 18) : l'eclair violet, au milieu, son bord droit et son bas ombres."""
    from PIL import Image
    icon = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    left = (18 - bolt.width) // 2
    top = (18 - bolt.height) // 2
    shade = tuple(int(value * 0.62) for value in BOOST_PURPLE)
    for y in range(bolt.height):
        for x in range(bolt.width):
            if bolt.getpixel((x, y))[3] == 0:
                continue
            edge = (x + 1 >= bolt.width or bolt.getpixel((x + 1, y))[3] == 0
                    or y + 1 >= bolt.height or bolt.getpixel((x, y + 1))[3] == 0)
            icon.putpixel((left + x, top + y), (shade if edge else BOOST_PURPLE) + (255,))
    return icon


def without(geometry, hidden):
    """La geometrie sans les os de `hidden` ni leurs enfants."""
    bones = {bone["name"]: bone for bone in geometry["bones"]}

    def gone(bone):
        while bone is not None:
            if bone["name"] in hidden:
                return True
            bone = bones.get(bone.get("parent"))
        return False

    return dict(geometry, bones=[bone for bone in geometry["bones"] if not gone(bone)])


def read(path):
    with open(os.path.join(RES, path), encoding="utf-8") as handle:
        return json.load(handle)


def sounds():
    """Les sons de la V13 dans assets/dohy/sounds.json : ceux de ce script remplaces, les autres gardes."""
    path = "assets/%s/sounds.json" % NS
    events = read(path) if os.path.exists(os.path.join(RES, path)) else {}
    events["fallendor.crusher"] = {"sounds": ["%s:fallendor/crusher" % NS],
                                   "subtitle": "subtitles.%s.fallendor.crusher" % NS}
    events["fallendor.cracker"] = {"sounds": ["%s:fallendor/cracker" % NS],
                                   "subtitle": "subtitles.%s.fallendor.cracker" % NS}
    for stratum, names in AMBIENCE.items():
        events["fallendor.ambience.%s" % stratum] = {
            "sounds": [{"name": "%s:fallendor/%s/%s" % (NS, stratum, name), "volume": 0.6} for name in names]}
    write(path, dict(sorted(events.items())))


def geode_model(size, rarity):
    """Une geode fermee de la V13 (modele Bedrock, posee au sol) en modele de bloc : X en miroir, les
    UV ramenees de sa texture (64 pixels) a l'espace des modeles de bloc, les faces du dessus et du
    dessous retournees (conventions de tools/geo_block_model.py), le gonflement porte sur les bornes.
    La face du dessous, contre la roche, ne se dessine pas."""
    geometry = read("assets/%s/fallendor/geode/%s.json" % (NS, size))["minecraft:geometry"][0]
    width = float(geometry["description"]["texture_width"])
    height = float(geometry["description"]["texture_height"])
    elements = []
    for bone in geometry["bones"]:
        if any(bone.get("rotation") or [0, 0, 0]):
            raise SystemExit("geode %s : un os tourne" % size)
        for cube in bone.get("cubes", []):
            if any(cube.get("rotation") or [0, 0, 0]):
                raise SystemExit("geode %s : une boite tourne" % size)
            x, y, z = cube["origin"]
            w, h, d = cube["size"]
            grow = cube.get("inflate", 0)
            faces = {}
            for name, spec in sorted(cube["uv"].items()):
                u, v = spec["uv"]
                du, dv = spec["uv_size"]
                box = [u + du, v + dv, u, v] if name in ("up", "down") else [u, v, u + du, v + dv]
                face = {"uv": [round(box[0] * 16 / width, 4), round(box[1] * 16 / height, 4),
                               round(box[2] * 16 / width, 4), round(box[3] * 16 / height, 4)],
                        "texture": "#geode"}
                if name == "down":
                    face["cullface"] = "down"
                faces[{"east": "west", "west": "east"}.get(name, name)] = face
            elements.append({"from": [round(8 - x - w - grow, 4), round(y - grow, 4), round(z + 8 - grow, 4)],
                             "to": [round(8 - x + grow, 4), round(y + h + grow, 4), round(z + 8 + d + grow, 4)],
                             "faces": faces})
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"geode": "%s:block/fallendor_geode_%s_%s" % (NS, size, rarity),
                         "particle": "%s:block/fallendor_geode_%s" % (NS, rarity)},
            "elements": elements}


# La geode pointe vers `facing`, depuis la roche qui la porte (comme une grappe d'amethyste).
GEODE_TURNS = {"up": {}, "down": {"x": 180}, "north": {"x": 90}, "south": {"x": 90, "y": 180},
               "east": {"x": 90, "y": 90}, "west": {"x": 90, "y": 270}}


def models():
    flat = PLAIN_ITEMS + ["gas_mask"] + ["%s_%s" % (suit, piece) for suit in SUITS for piece in ARMOR]
    for name in flat:
        write("assets/%s/models/item/%s.json" % (NS, name),
              {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/%s" % (NS, name)}})
        write("assets/%s/items/%s.json" % (NS, name),
              {"model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, name)}})
    # Les objets en 3D (BedrockItemRenderer) : dans la main, au sol et dans un cadre ; l'icone plate
    # reste dans les inventaires. Le modele de base ne porte que les reglages d'affichage de Blockbench.
    for name in ITEMS_3D:
        display = read("assets/%s/fallendor/item/%s/display.json" % (NS, name))["display"]
        write("assets/%s/models/item/%s_3d.json" % (NS, name), {
            "textures": {"particle": "%s:item/%s" % (NS, name)},
            "gui_light": "front",
            "display": {context: display[context] for context in sorted(display) if context != "gui"}})
        write("assets/%s/items/%s.json" % (NS, name), {"model": {
            "type": "minecraft:select",
            "property": "minecraft:display_context",
            "cases": [{"when": "gui", "model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, name)}}],
            "fallback": {"type": "minecraft:special", "base": "%s:item/%s_3d" % (NS, name),
                         "model": {"type": "%s:bedrock_item" % NS,
                                   "geometry": "%s:fallendor/item/%s/model.json" % (NS, name),
                                   "texture": "%s:textures/fallendor/item/%s.png" % (NS, name)}}}})
    for suit in SUITS:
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
    for size in GEODES:
        for rarity in RARITIES:
            write("assets/%s/models/block/fallendor_geode_%s_%s.json" % (NS, size, rarity), geode_model(size, rarity))
        remove("assets/%s/models/block/fallendor_geode_%s.json" % (NS, size))
        remove("assets/%s/textures/block/fallendor_geode_%s.png" % (NS, size))
    remove("assets/%s/textures/block/fallendor_geode.png" % NS)
    write("assets/%s/blockstates/fallendor_geode.json" % NS, {"variants": {
        "facing=%s,large=%s,rarity=%s" % (facing, large, rarity):
            dict({"model": "%s:block/fallendor_geode_%s_%s" % (NS, size, rarity)}, **turn)
        for facing, turn in GEODE_TURNS.items() for large, size in (("true", "a"), ("false", "b"))
        for rarity in RARITIES}})
    # Le concasseur n'a que ses particules : son modele de la V13 est dessine par GeodeCrusherRenderer.
    write("assets/%s/models/block/geode_crusher.json" % NS, {"textures": {"particle": "%s:block/geode_crusher" % NS}})
    write("assets/%s/blockstates/geode_crusher.json" % NS, {"variants": {
        "facing=%s,part=%s" % (facing, part): {"model": "%s:block/geode_crusher" % NS}
        for facing in ("north", "south", "west", "east") for part in CRUSHER_PARTS}})
    write("assets/%s/models/item/geode_crusher.json" % NS,
          {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/geode_crusher" % NS}})
    write("assets/%s/items/geode_crusher.json" % NS,
          {"model": {"type": "minecraft:model", "model": "%s:item/geode_crusher" % NS}})
    # Le broyeur, de meme : ses particules, son modele de la V13 par GeodeCrackerRenderer.
    write("assets/%s/models/block/geode_cracker.json" % NS, {"textures": {"particle": "%s:block/geode_cracker" % NS}})
    write("assets/%s/blockstates/geode_cracker.json" % NS, {"variants": {
        "facing=%s,half=%s" % (facing, half): {"model": "%s:block/geode_cracker" % NS}
        for facing in ("north", "south", "west", "east") for half in ("lower", "upper")}})
    write("assets/%s/models/item/geode_cracker.json" % NS,
          {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/geode_cracker" % NS}})
    write("assets/%s/items/geode_cracker.json" % NS,
          {"model": {"type": "minecraft:model", "model": "%s:item/geode_cracker" % NS}})
    god_pickaxe()
    # Le panneau des strates : ses particules ; son modele de la V13 par StrataPanelRenderer.
    write("assets/%s/models/block/strata_panel.json" % NS, {"textures": {"particle": "%s:block/strata_panel" % NS}})
    write("assets/%s/blockstates/strata_panel.json" % NS, {"variants": {
        "facing=%s,part=%s" % (facing, part): {"model": "%s:block/strata_panel" % NS}
        for facing in ("north", "south", "west", "east") for part in ("bottom", "middle", "top")}})
    write("assets/%s/models/item/strata_panel.json" % NS,
          {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/strata_panel" % NS}})
    write("assets/%s/items/strata_panel.json" % NS,
          {"model": {"type": "minecraft:model", "model": "%s:item/strata_panel" % NS}})
    # Le coffre secret, de meme : ses particules ; son modele de la V13 par SecretChestRenderer.
    write("assets/%s/models/block/secret_chest.json" % NS, {"textures": {"particle": "%s:block/secret_chest" % NS}})
    write("assets/%s/blockstates/secret_chest.json" % NS, {"variants": {
        "facing=%s" % facing: {"model": "%s:block/secret_chest" % NS}
        for facing in ("north", "south", "west", "east")}})
    write("assets/%s/models/item/secret_chest.json" % NS,
          {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/secret_chest" % NS}})
    write("assets/%s/items/secret_chest.json" % NS,
          {"model": {"type": "minecraft:model", "model": "%s:item/secret_chest" % NS}})
    write("assets/%s/items/fallendor_wall.json" % NS,
          {"model": {"type": "minecraft:model", "model": "%s:block/fallendor_wall" % NS}})
    write("assets/%s/items/fallendor_geode.json" % NS,
          {"model": {"type": "minecraft:model", "model": "%s:block/fallendor_geode_a_common" % NS}})
    remove("assets/%s/models/block/fallendor_geode.json" % NS)
    for stale in ("geode_crusher_bottom", "geode_crusher_front", "geode_crusher_side", "geode_crusher_top"):
        remove("assets/%s/textures/block/%s.png" % (NS, stale))


def god_pickaxe():
    """La pioche des dieux de la V13, une apparence tous les cinq niveaux (la custom_model_data que
    pose GodPickaxeItem.applyLevel) : l'icone dans les inventaires, le modele 3D ailleurs."""
    cases = []
    for tier in range(POG_TIERS):
        name = "god_pickaxe_%d" % tier
        write("assets/%s/models/item/%s.json" % (NS, name),
              {"parent": "minecraft:item/handheld", "textures": {"layer0": "%s:item/%s" % (NS, name)}})
        display = read("assets/%s/fallendor/god_pickaxe/%d/display.json" % (NS, tier))["display"]
        write("assets/%s/models/item/%s_3d.json" % (NS, name), {
            "textures": {"particle": "%s:item/%s" % (NS, name)},
            "gui_light": "front",
            "display": {context: display[context] for context in sorted(display) if context != "gui"}})
        special = {"type": "%s:bedrock_item" % NS,
                   "geometry": "%s:fallendor/god_pickaxe/%d/model.json" % (NS, tier),
                   "texture": "%s:textures/fallendor/god_pickaxe/%d.png" % (NS, tier)}
        if tier in POG_ANIMATED:
            special["animation"] = "%s:fallendor/god_pickaxe/%d/animation.json" % (NS, tier)
            special["clip"] = POG_ANIMATED[tier]
        cases.append({"type": "minecraft:select", "property": "minecraft:display_context",
                      "cases": [{"when": "gui", "model": {"type": "minecraft:model",
                                                          "model": "%s:item/%s" % (NS, name)}}],
                      "fallback": {"type": "minecraft:special", "base": "%s:item/%s_3d" % (NS, name),
                                   "model": special}})
        # Les textures et modeles du PalaMod d'avant (tools/palamod_assets.py ne les ecrit plus).
        remove("assets/palamod/textures/item/%s.png" % name)
        remove("assets/palamod/models/item/%s.json" % name)
    write("assets/palamod/items/god_pickaxe.json", {"model": {
        "type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
        "entries": [{"threshold": tier, "model": cases[tier]} for tier in range(1, POG_TIERS)],
        "fallback": cases[0]}})


# -- Les couches plates des armures : le rendu de secours, recolore du PalaMod ----------------------

PALAMOD = os.path.join(RES, "assets", "palamod", "textures")


def portraits():
    """Les portraits des creatures des strates (les cartes « MOBS » de l'ecran des strates) : chaque
    monstre de donjon de `data/palarpg/rpg_skins.json`, son modele Bedrock (assets/palarpg/entity) dans
    ses couleurs d'origine, de trois quarts ; un fichier par donjon et par type
    (`textures/gui/fallendor/mobs/talikus_melee.png`), le nom que l'ecran tire de la creature."""
    try:
        from PIL import Image
    except ImportError:
        print("Pillow absent : portraits non rendus", file=sys.stderr)
        return
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import palapet_assets  # nos outils : le rendu en logiciel d'un modele Bedrock
    rpg = os.path.join(RES, "assets", "palarpg")
    with open(os.path.join(RES, "data", "palarpg", "rpg_skins.json"), encoding="utf-8") as handle:
        mobs = json.load(handle)["mobs"]
    folder = os.path.join(RES, "assets", NS, "textures", "gui", "fallendor", "mobs")
    if os.path.isdir(folder):
        shutil.rmtree(folder)
    os.makedirs(folder)
    count = 0
    for dungeon, kinds in sorted(mobs.items()):
        for kind, model in sorted(kinds.items()):
            if kind == "split":
                continue
            with open(os.path.join(rpg, "entity", model, "model.json"), encoding="utf-8") as handle:
                geometry = json.load(handle)["minecraft:geometry"][0]
            textures = os.path.join(rpg, "textures", "entity", model)
            name = "default.png" if os.path.exists(os.path.join(textures, "default.png")) else "default_0.png"
            texture = Image.open(os.path.join(textures, name)).convert("RGBA")
            image = palapet_assets.render(geometry, texture, PORTRAIT, yaw=-35.0, pitch=12.0, margin=3)
            image.save(os.path.join(folder, "%s_%s.png" % (dungeon, kind)))
            count += 1
    print("Portraits des creatures : %d" % count)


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

    def recolor(image, hue, sat=1.0, val=1.0):
        """Donne a chaque pixel la teinte `hue` (en degres)."""
        out = image.copy()
        pixels = out.load()
        for y in range(out.size[1]):
            for x in range(out.size[0]):
                r, g, b, a = pixels[x, y]
                if a == 0:
                    continue
                _h, s_, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
                r2, g2, b2 = colorsys.hsv_to_rgb((hue % 360) / 360.0, min(1.0, s_ * sat), min(1.0, v * val))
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

    # Le scaphandre de la V13 est rouge orange, la combinaison thermique turquoise.
    for layer in ("humanoid", "humanoid_leggings"):
        save(colorize(load("entity/equipment/%s/titane.png" % layer), (214, 92, 48)),
             "entity/equipment/%s/diving.png" % layer)
        save(recolor(load("entity/equipment/%s/green_paladium.png" % layer), hue=162, sat=0.9, val=1.05),
             "entity/equipment/%s/thermal.png" % layer)


def main(argv):
    if len(argv) == 3 and argv[1] == "--import":
        import_from(argv[2])
    elif len(argv) != 1:
        print(__doc__)
        return 1
    fallendor()
    landes()
    legacy_mine()
    recipes()
    loot()
    models()
    sounds()
    textures()
    portraits()
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
