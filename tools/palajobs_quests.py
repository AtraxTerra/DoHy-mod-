#!/usr/bin/env python3
"""Les quetes du jour et les jetons de metier de PalaJobs 8.0.0, pour DoHy.

    python3 -I tools/palajobs_quests.py --build              # data/job_quests.json
    python3 -I tools/palajobs_quests.py --import <PalaJobs>  # les icones des jetons (jar ou dossier)
    python3 -I tools/palajobs_quests.py --check              # ce que la CI verifie

Le releve vient de `tools/extract_job_quests.py` (au bytecode de PalaMod 10.3.0 et de PalaJobs
8.0.0), range dans `tools/data/palajobs_quests_raw.json` : `--build` n'a besoin que de lui. Ce
script traduit le releve pour DoHy :

- les champs de PalaMod (`ItemsRegister.PALADIUM_SWORD`, `Blocks.field_150435_aG`) deviennent des
  identifiants de 26.2 ; une quete dont la cible n'existe pas dans DoHy est laissee de cote (le
  lance-potion), comme une recompense (les boules de colle) ;
- les niveaux de PalaJobs (sur 20) sont multiplies par 5, comme partout (`PALAMOD.md` § 1) ;
- l'XP de PalaJobs vaut 0,357 XP de DoHy, a progression egale (meme paragraphe) ;
- l'argent d'un jeton garde sa part de la paie du niveau : PalaMod paie 500 $ par niveau (10 500 $
  au 20), DoHy `750 x niveau^1,4` ; un jeton qui valait le tiers d'un niveau le vaut encore.

Les textes sont ceux du jar, sans accents (regle des chaines du mod).
"""
import json
import os
import struct
import sys
import unicodedata
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "tools", "data", "palajobs_quests_raw.json")
OUT = os.path.join(ROOT, "data", "job_quests.json")
PROGRESSION = os.path.join(ROOT, "data", "job_progression.json")
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "palamod")

SCALE = 5
XP_RATIO = 0.357
JOBS = {"MINER": "miner", "FARMER": "farmer", "HUNTER": "hunter", "ALCHEMIST": "alchemist"}

# -- Les champs de PalaMod 10.3.0 et de Minecraft 1.7.10 -> les identifiants de 26.2 -----------------
# (champ, meta) ; la meta 0 est la valeur par defaut.
IDS = {
    # Minecraft 1.7.10 (noms SRG)
    ("Blocks.field_150348_b", 0): "minecraft:stone",
    ("Blocks.field_150351_n", 0): "minecraft:gravel",
    ("Blocks.field_150365_q", 0): "minecraft:coal_ore",
    ("Blocks.field_150482_ag", 0): "minecraft:diamond_ore",
    ("Blocks.field_150449_bY", 0): "minecraft:nether_quartz_ore",
    ("Blocks.field_150435_aG", 0): "minecraft:clay",
    ("Blocks.field_150434_aF", 0): "minecraft:cactus",
    ("Blocks.field_150440_ba", 0): "minecraft:melon",
    ("Blocks.field_150474_ac", 0): "minecraft:spawner",
    ("Blocks.field_150328_O", 0): "minecraft:poppy",
    ("Blocks.field_150327_N", 0): "minecraft:dandelion",
    ("Blocks.field_150329_H", 2): "minecraft:fern",
    ("Blocks.field_150407_cf", 0): "minecraft:hay_block",
    ("Blocks.field_150458_ak", 0): "minecraft:farmland",
    ("Blocks.field_150465_bP", 0): "minecraft:skeleton_skull",
    ("Items.field_151068_bn", 16): "minecraft:potion",
    ("Items.field_151067_bt", 0): "minecraft:brewing_stand",
    ("Items.field_151009_A", 0): "minecraft:mushroom_stew",
    ("Items.field_151162_bE", 0): "minecraft:flower_pot",
    ("Items.field_151117_aB", 0): "minecraft:milk_bucket",
    ("Items.field_151121_aF", 0): "minecraft:paper",
    ("Items.field_151158_bO", 0): "minecraft:pumpkin_pie",
    ("Items.field_151014_N", 0): "minecraft:wheat_seeds",
    ("Items.field_151170_bI", 0): "minecraft:poisonous_potato",
    ("Items.field_151174_bG", 0): "minecraft:potato",
    ("Items.field_151083_be", 0): "minecraft:cooked_beef",
    ("Items.field_151071_bq", 0): "minecraft:fermented_spider_eye",
    ("Items.field_151078_bh", 0): "minecraft:rotten_flesh",
    ("Items.field_151115_aP", 0): "minecraft:cod",
    ("Items.field_151115_aP", 1): "minecraft:salmon",
    ("Items.field_151044_h", 1): "minecraft:charcoal",
    ("Items.field_151130_bT", 0): "minecraft:nether_brick",
    ("Items.field_151042_j", 0): "minecraft:iron_ingot",
    ("Items.field_151043_k", 0): "minecraft:gold_ingot",
    ("Items.field_151062_by", 0): "minecraft:experience_bottle",
    ("Items.field_151073_bk", 0): "minecraft:ghast_tear",
    ("Items.field_151079_bi", 0): "minecraft:ender_pearl",
    ("Items.field_151100_aR", 15): "minecraft:bone_meal",
    ("Items.field_151112_aM", 0): "minecraft:fishing_rod",
    ("Items.field_151144_bL", 4): "minecraft:creeper_head",
    ("Items.field_151156_bN", 0): "minecraft:nether_star",
    # (les icones des quetes)
    ("Blocks.field_150419_aX", 0): "minecraft:red_mushroom_block",
    ("Items.field_151010_B", 0): "minecraft:golden_sword",
    ("Items.field_151012_L", 0): "minecraft:diamond_hoe",
    ("Items.field_151015_O", 0): "minecraft:wheat",
    ("Items.field_151031_f", 0): "minecraft:bow",
    ("Items.field_151106_aX", 0): "minecraft:cookie",
    ("ItemsRegister.DYNAMITE", 0): "palamod:dynamite",
    ("ItemsRegister.PALADIUM_GREEN_SWORD", 0): "palamod:green_paladium_sword",
    ("ItemsRegister.XP_BERRY", 0): "palamod:xp_berry",
    ("SpawnerBlockRegistry.EMPTY_MOB_SPAWNER", 0): "minecraft:spawner",
    # PalaMod
    ("PWorld.LOG_JACARANDA", 0): "palamod:jacaranda_log",
    ("PWorld.LOG_JUDEECERCIS", 0): "palamod:judeecercis_log",
    ("PWorld.LOG_ERABLE", 0): "palamod:erable_log",
    ("PWorld.LOG_OSTRYA", 0): "palamod:ostrya_log",
    ("PWorld.PALADIUM_GREEN_ORE", 0): "palamod:paladium_green_ore",
    ("BlocksRegister.PLANKS_DEAD_WOOD", 0): "palamod:dead_wood_planks",
    ("BlocksRegister.LAVA_SPONGE", 0): "palamod:lava_sponge",
    ("BlocksRegister.BARN_CONTROLLER", 0): "palamod:barn_controller",
    ("BlocksRegister.BARN_FENCE", 0): "palamod:barn_fence",
    ("BlocksRegister.BARN_FOUNDATION", 0): "palamod:barn_foundation",
    ("BlocksRegister.BLOCK_AMETHYST", 0): "palamod:amethyst_block",
    ("BlocksRegister.BLOCK_FINDIUM", 0): "palamod:findium_block",
    ("BlocksRegister.BLOCK_GPALADIUM", 0): "palamod:green_paladium_block",
    ("BlocksRegister.BLOCK_PALADIUM", 0): "palamod:paladium_block",
    ("BlocksRegister.BLOCK_TITANE", 0): "palamod:titane_block",
    ("BlocksRegister.CAULDRON_CORE", 0): "palamod:cauldron_core",
    ("BlocksRegister.EXTRACTOR", 0): "palamod:extractor",
    ("BlocksRegister.FLOWER_SAUGE", 0): "palamod:sauge_flower",
    ("BlocksRegister.OBSI_POISON", 0): "palamod:poison_obsidian",
    ("BlocksRegister.OBSI_SPIKE", 2): "palamod:gold_spike_obsidian",
    ("BlocksRegister.PALADIUM_CHEST", 0): "palamod:paladium_chest",
    ("BlocksRegister.PALADIUM_FURNACE", 0): "palamod:paladium_furnace",
    ("BlocksRegister.PALADIUM_PORTAL_BLOCK", 0): "palamod:paladium_portal_block",
    ("BlocksRegister.SHINY_JACARANDA_WOOD", 0): "palamod:shiny_jacaranda_wood",
    ("BlocksRegister.SHINY_OSTRYA_WOOD", 0): "palamod:shiny_ostrya_wood",
    ("BlocksRegister.TANK_TITANE", 0): "palamod:titane_tank",
    ("BlocksRegister.TITANE_CHEST", 0): "palamod:titane_chest",
    ("BlocksRegister.Totem", 0): "palamod:totem_of_fertility",
    ("BlocksRegister.WITHERED_REINFORCED_PISTON", 0): "palamod:withered_reinforced_piston",
    ("ItemsRegister.AMETHYST_INGOT", 0): "palamod:amethyst_ingot",
    ("ItemsRegister.BOWUPGRADE_EMPTY", 0): "palamod:empty_bow_modifier",
    ("ItemsRegister.CAPTURE_STONE", 0): "palamod:capture_stone",
    ("ItemsRegister.COBBLEBREAKER_TITANE_UPGRADE", 0): "palamod:cobblebreaker_titane_upgrade",
    ("ItemsRegister.COMPRESSED_PALADIUM", 0): "palamod:compressed_paladium",
    ("ItemsRegister.COMPRESSED_TITANE", 0): "palamod:compressed_titane",
    ("ItemsRegister.DIAMOND_STRING", 0): "palamod:diamond_string",
    ("ItemsRegister.ENDIUM_FRAGMENT", 0): "palamod:endium_fragment",
    ("ItemsRegister.FINDIUM", 0): "palamod:findium",
    ("ItemsRegister.HARDNESS_POTION", 0): "palamod:hardness_potion",
    ("ItemsRegister.JOB_CANDY", 0): "palamod:candy_wrapped",
    ("ItemsRegister.ORB_SPEED", 0): "palamod:speed_orb",
    ("ItemsRegister.PALADIUM_BOW", 0): "palamod:paladium_bow",
    ("ItemsRegister.PALADIUM_CORE", 0): "palamod:paladium_core",
    ("ItemsRegister.PALADIUM_GREEN_INGOT", 0): "palamod:green_paladium_ingot",
    ("ItemsRegister.PALADIUM_INGOT", 0): "palamod:paladium_ingot",
    ("ItemsRegister.PALADIUM_KEY", 0): "palamod:paladium_key",
    ("ItemsRegister.PALADIUM_SWORD", 0): "palamod:paladium_sword",
    ("ItemsRegister.PALAMIXEDCOAL", 0): "palamod:pala_mixed_coal",
    ("ItemsRegister.PISTOL_TANK", 0): "palamod:pistol_tank",
    ("ItemsRegister.SEEDPLANTER_LVL3", 0): "palamod:paladium_seedplanter",
    ("ItemsRegister.SEEDPLANTER_LVL4", 0): "palamod:endium_seedplanter",
    ("ItemsRegister.SEED_CHERVIL", 0): "palamod:chervil_seeds",
    ("ItemsRegister.SEED_EGGPLANT", 0): "palamod:eggplant_seeds",
    ("ItemsRegister.SEED_KIWANO", 0): "palamod:kiwano_seeds",
    ("ItemsRegister.STICK_AMETHYST", 0): "palamod:amethyst_stick",
    ("ItemsRegister.STICK_PALADIUM", 0): "palamod:paladium_stick",
    ("ItemsRegister.STICK_TITANE", 0): "palamod:titane_stick",
    ("ItemsRegister.TITANE_EXCAVATOR", 0): "palamod:titane_excavator",
    ("ItemsRegister.TITANE_HORN", 0): "palamod:titane_horn",
    ("ItemsRegister.TITANE_INGOT", 0): "palamod:titane_ingot",
    ("ItemsRegister.TUSK", 0): "palamod:tusk",
    ("ItemsRegister.WITHER_SKULLFRAGMENT", 0): "palamod:wither_skull_fragment",
    ("ItemsRegistry.PALADIUM_RADIUS_HOE", 0): "palamod:paladium_radius_hoe",
    ("PPRegisterer$PPItems.WITHER_SADDLE", 0): "palamod:wither_saddle",
    # Les potions de Double XP : la meta est la duree (30 min, 1 h, 2 h, 4 h).
    ("ItemsRegister.DOUBLE_XP_POTION", 0): "palamod:double_xp_potion",
    ("ItemsRegister.DOUBLE_XP_POTION", 1): "palamod:double_xp_potion",
}
# Ce que la meta ajoute en 26.2 : la duree d'une potion de Double XP, la potion d'une fiole.
COMPONENTS = {
    ("ItemsRegister.DOUBLE_XP_POTION", 0): {"palamod:boost_minutes": 30},
    ("ItemsRegister.DOUBLE_XP_POTION", 1): {"palamod:boost_minutes": 60},
}
POTIONS = {("Items.field_151068_bn", 16): "minecraft:awkward"}

# Absents de DoHy : ces quetes et ces recompenses sont laissees de cote.
ABSENT = {
    "ItemsRegister.POTION_LAUNCHER": "le lance-potion n'est pas dans DoHy",
    "ItemsRegister.RED_GLUEBALL": "les boules de colle de l'alchimiste ne sont pas dans DoHy",
    "ItemsRegister.YELLOW_GLUEBALL": "les boules de colle de l'alchimiste ne sont pas dans DoHy",
    "ItemsRegister.CYAN_GLUEBALL": "les boules de colle de l'alchimiste ne sont pas dans DoHy",
    "ItemsRegister.GLUEBALL_PATTERN": "les boules de colle de l'alchimiste ne sont pas dans DoHy",
}

# Les recompenses construites hors de la chaine (une pile enchantee rangee dans une variable) : leur
# nom dit ce qu'elles sont, le bytecode le confirme (func_77966_a, Items.enchanted_book).
SPECIAL = {
    "10-legendary-experience-bottler-1": ("minecraft:enchanted_book",
                                          {"minecraft:stored_enchantments": {"palamod:xp_bottler": 1}}),
    "14-legendary-paladium-pickaxe-efficiency-5-unbreaking-3-silk-touch-1": (
        "palamod:paladium_pickaxe", {"minecraft:enchantments": {
            "minecraft:efficiency": 5, "minecraft:unbreaking": 3, "minecraft:silk_touch": 1}}),
    "15-rare-paladium-pickaxe-efficiency-5-unbreaking-3-silk-touch-1": (
        "palamod:paladium_pickaxe", {"minecraft:enchantments": {
            "minecraft:efficiency": 5, "minecraft:unbreaking": 3, "minecraft:silk_touch": 1}}),
    "19-rare-speed-3-fortune-3-paladium-hammer-1": (
        "palamod:paladium_hammer", {"minecraft:enchantments": {
            "minecraft:efficiency": 3, "minecraft:fortune": 3}}),
    "19-legendary-efficiency-5-unbreaking-3-fortune-3-mending-paladium-pickaxe-1": (
        "palamod:paladium_pickaxe", {"minecraft:enchantments": {
            "minecraft:efficiency": 5, "minecraft:unbreaking": 3, "minecraft:fortune": 3,
            "minecraft:mending": 1}}),
    "10-rare-paladium-shovel-1": (
        "palamod:paladium_shovel", {"minecraft:enchantments": {
            "minecraft:efficiency": 5, "minecraft:unbreaking": 3}}),
    "19-EPIC-green-paladium-boots-1": (
        "palamod:green_paladium_boots", {"minecraft:enchantments": {
            "minecraft:protection": 4, "minecraft:mending": 1}}),
    "10-EPIC-power-4-2": ("minecraft:enchanted_book", {"minecraft:stored_enchantments": {"minecraft:power": 4}}),
    "19-rare-overwhelmed-ii-1": ("minecraft:enchanted_book",
                                 {"minecraft:stored_enchantments": {"palamod:overwhelmed": 2}}),
    "19-EPIC-mending-paladium-sword-1": (
        "palamod:paladium_sword", {"minecraft:enchantments": {
            "minecraft:sharpness": 5, "minecraft:mending": 1}}),
    "12-rare-unclaim-helmet-1-1": ("minecraft:enchanted_book",
                                        {"minecraft:stored_enchantments": {"palamod:unclaim_helmet": 1}}),
    "19-EPIC-mending-paladium-chestplate-1": (
        "palamod:paladium_chestplate", {"minecraft:enchantments": {
            "minecraft:protection": 4, "minecraft:mending": 1}}),
}

# Les quetes : le type de PalaJobs -> l'objectif de DoHy, et la cible quand elle n'est pas un objet.
TYPES = {
    "BLOCK_BREAK": "MINE_BLOCK",
    "ENTITY_KILL": "KILL_ENTITY",
    "ENTITY_FEED": "FEED",
    "FISHING": "FISH",
    "FURNACE_CRAFT": "SMELT",
    "ITEM_CRAFT": "CRAFT",
    "ITEM_GIVE": "GIVE",
    "ACTION": "ACTION",
}
ENTITIES = {
    "EntityCreeper": "minecraft:creeper",
    "EntityHorse": "minecraft:horse",
    "EntityMooshroom": "minecraft:mooshroom",
    "EntityPigZombie": "minecraft:zombified_piglin",
    "EntityTurtle": "minecraft:turtle",
    "EntityChicken": "minecraft:chicken",
    "EntityCow": "minecraft:cow",
}
ACTIONS = {
    "USE_HOE": "till",
    "USE_BONEMEAL": "bonemeal",
    "EAT_COOKIE": "eat:minecraft:cookie",
    "EAT_ROTTEN_FLESH": "eat:minecraft:rotten_flesh",
    "USE_XPBERRY": "use:palamod:xp_berry",
    "ARROW_SHOT": "shoot:bow",
    "DYNAMITE_USAGE": "throw:dynamite",
}
# Une cible plus large que le bloc de 1.7.10 : les minerais de 26.2 ont leur variante en ardoise,
# et la pierre a ses cousines (granite, diorite, andesite, tuf, ardoise).
WIDER = {
    "minecraft:coal_ore": "#minecraft:coal_ores",
    "minecraft:diamond_ore": "#minecraft:diamond_ores",
    "minecraft:stone": "#minecraft:base_stone_overworld",
}
# L'icone d'une quete d'action, quand le jar montre un objet que DoHy n'a pas.
ACTION_ICONS = {"throw:dynamite": "palamod:dynamite"}

RARITIES = [
    {"id": "common", "label": "Commun", "color": "#55D66B"},
    {"id": "rare", "label": "Rare", "color": "#4AA8FF"},
    {"id": "epic", "label": "Epique", "color": "#B05CFF"},
]
RARITY_IDS = {"COMMON": "common", "RARE": "rare", "EPIC": "epic"}


def plain(text):
    """Le texte du jar sans ses accents : « Pêcher » -> « Pecher »."""
    text = text.replace("œ", "oe").replace("Œ", "OE").replace("’", "'")
    return "".join(ch for ch in unicodedata.normalize("NFKD", text) if not unicodedata.combining(ch))


def item_of(ref):
    if ref is None:
        return None, None
    key = (ref["field"], ref["meta"])
    if ref["field"] in ABSENT:
        return None, ABSENT[ref["field"]]
    if key not in IDS:
        sys.exit(f"champ sans correspondance : {ref['field']} meta {ref['meta']}")
    return IDS[key], None


def quest_entries(raw):
    kept, dropped = [], []
    for quest in raw["quests"]:
        job = JOBS[quest["job"]]
        kind = TYPES[quest["type"]]
        target_ref = quest.get("stack") or quest.get("fish") or quest.get("furnaceResult")
        icon, why = item_of(quest.get("icon"))
        if why:
            dropped.append({"id": quest["id"], "pourquoi": why})
            continue
        entry = {"id": quest["id"], "job": job, "type": kind}
        if kind in ("KILL_ENTITY", "FEED"):
            entry["target"] = ENTITIES[quest["entity"]]
        elif kind == "ACTION":
            entry["target"] = ACTIONS[quest["action"]]
            icon = ACTION_ICONS.get(entry["target"], icon)
        else:
            target, why = item_of(target_ref)
            if why:
                dropped.append({"id": quest["id"], "pourquoi": why})
                continue
            entry["target"] = WIDER.get(target, target) if kind == "MINE_BLOCK" else target
            potion = POTIONS.get((target_ref["field"], target_ref["meta"]))
            if potion:
                entry["potion"] = potion
        entry["amount"] = quest["quantity"]
        entry["xp"] = int(round(quest["xp"] * XP_RATIO))
        entry["name"] = plain(quest["name"])
        entry["description"] = plain(quest["description"])
        entry["icon"] = icon
        kept.append(entry)
    return kept, dropped


def level_money(level):
    """La paie d'un niveau dans PalaMod : 500 $ par niveau, 10 500 $ au 20 (`Reward.moneyAmount`)."""
    return 10500.0 if level >= 20 else 500.0 * level


def nice(value, step):
    return int(max(step, round(value / step) * step))


def token_entries(raw):
    with open(PROGRESSION, encoding="utf-8") as handle:
        curve = json.load(handle)["curve"]
    base, exponent = curve["money_base"], curve["money_exponent"]
    rewards, dropped = [], []
    counters = {}

    def next_id(prefix):
        counters[prefix] = counters.get(prefix, 0) + 1
        return f"{prefix}.{counters[prefix]}"

    for reward in raw["token_rewards"]:
        level = reward["level"] * SCALE
        rarity = RARITY_IDS[reward["rarity"]]
        if reward["source"] == "PalaJobs":
            if reward["category"] == "MONEY":
                money = reward["quantity"] * base * level ** exponent / level_money(reward["level"])
                amount = nice(money, 100 if money < 100000 else 1000)
                rewards.append({"id": next_id(f"all.{level}.{rarity}.money"), "level": level, "rarity": rarity,
                                "money": amount})
            elif reward["category"] == "XP_JOBS":
                rewards.append({"id": next_id(f"all.{level}.{rarity}.xp"), "level": level, "rarity": rarity,
                                "xp": nice(reward["quantity"] * XP_RATIO, 10)})
            continue
        job = JOBS[reward["source"]]
        if reward["item"] is None:
            if reward["id"] not in SPECIAL:
                sys.exit(f"recompense sans objet ni correspondance : {reward['id']}")
            item, components = SPECIAL[reward["id"]]
        else:
            item, why = item_of(reward["item"])
            if why:
                dropped.append({"id": reward["id"], "metier": job, "pourquoi": why})
                continue
            components = COMPONENTS.get((reward["item"]["field"], reward["item"]["meta"]))
        entry = {"id": next_id(f"{job}.{level}.{rarity}.item"), "level": level, "rarity": rarity, "jobs": [job],
                 "item": item, "count": reward["quantity"]}
        if components:
            entry["components"] = components
        rewards.append(entry)
    return rewards, dropped


def build():
    with open(RAW, encoding="utf-8") as handle:
        raw = json.load(handle)
    quests, quests_dropped = quest_entries(raw)
    rewards, rewards_dropped = token_entries(raw)
    constants = raw["constants"]
    data = {
        "_comment": "Quetes du jour et jetons de metier de PalaJobs 8.0.0 (QuestRegisterer de PalaMod 10.3.0, "
                    "JobsPlayer, LvlTokenRegistry), generes par tools/palajobs_quests.py --build depuis "
                    "tools/data/palajobs_quests_raw.json. Niveaux x5, XP x0,357, argent a la part de la paie du "
                    "niveau. Relu au demarrage du monde.",
        "daily": int(constants["DAILY_QUESTS_AMOUNT"]),
        "streak": {"per_day": constants["PER_DAY_QUEST_MULTIPLIER"], "max": constants["MAX_DAILY_MULTIPLIER"],
                   "reset_below": 0.75},
        "quests": quests,
        "tokens": {
            "levels": [level * SCALE for level in raw["token_levels"]],
            "offers": 3,
            "rarities": [dict(rarity, weight=raw["rarities"][key.upper()]["percent"])
                         for rarity, key in zip(RARITIES, ("common", "rare", "epic"))],
            "rewards": rewards,
        },
        "_absent": {"quetes": quests_dropped, "recompenses": rewards_dropped},
    }
    with open(OUT, "w", encoding="utf-8") as handle:
        handle.write(json.dumps(data, indent=2, ensure_ascii=False) + "\n")
    print(f"{len(quests)} quetes ({len(quests_dropped)} laissee(s) de cote), {len(rewards)} recompenses de jeton "
          f"({len(rewards_dropped)} laissee(s) de cote)")


# -- Les icones des jetons : les jetons des quatre metiers, l'argent et l'XP (gui/tokens du jar) ------
ICONS = {
    "miner_token": "miner.png",
    "farmer_token": "farmer.png",
    "hunter_token": "hunter.png",
    "alchemist_token": "alchemist.png",
    "token_money": "money.png",
    "token_xp": "xpjobs.png",
}
ICON_SIZE = 32


def read_source(source, name):
    path = "assets/palajobs/textures/gui/tokens/" + name
    if os.path.isdir(source):
        with open(os.path.join(source, path), "rb") as handle:
            return handle.read()
    with zipfile.ZipFile(source) as archive:
        return archive.read(path)


def import_icons(source):
    import io
    from PIL import Image
    for item, name in ICONS.items():
        image = Image.open(io.BytesIO(read_source(source, name))).convert("RGBA")
        box = image.getbbox()
        if box:
            image = image.crop(box)
        side = max(image.size)
        square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
        square.alpha_composite(image, ((side - image.size[0]) // 2, (side - image.size[1]) // 2))
        icon = square.resize((ICON_SIZE, ICON_SIZE), Image.LANCZOS)
        out = os.path.join(ASSETS, "textures", "item", item + ".png")
        icon.save(out, optimize=True)
        write_json(os.path.join(ASSETS, "models", "item", item + ".json"),
                   {"parent": "minecraft:item/generated", "textures": {"layer0": "palamod:item/" + item}})
        write_json(os.path.join(ASSETS, "items", item + ".json"),
                   {"model": {"type": "minecraft:model", "model": "palamod:item/" + item}})
    print(f"{len(ICONS)} icones de jeton importees")


def write_json(path, value):
    with open(path, "w", encoding="utf-8") as handle:
        handle.write(json.dumps(value, indent=2) + "\n")


def png_size(path):
    """La taille d'un PNG, lue dans son en-tete (la CI n'a pas Pillow)."""
    with open(path, "rb") as handle:
        head = handle.read(24)
    return struct.unpack(">II", head[16:24])


def check():
    problems = []
    with open(OUT, encoding="utf-8") as handle:
        data = json.load(handle)
    if len(data["quests"]) < data["daily"]:
        problems.append("moins de quetes que de quetes par jour")
    ids = [quest["id"] for quest in data["quests"]] + [reward["id"] for reward in data["tokens"]["rewards"]]
    if len(ids) != len(set(ids)):
        problems.append("identifiants en double")
    for level in data["tokens"]["levels"]:
        for rarity in data["tokens"]["rarities"]:
            for job in JOBS.values():
                pool = [reward for reward in data["tokens"]["rewards"] if reward["level"] == level
                        and reward["rarity"] == rarity["id"] and job in reward.get("jobs", list(JOBS.values()))]
                if len(pool) < data["tokens"]["offers"]:
                    problems.append(f"jeton {job} {level} {rarity['id']} : {len(pool)} recompenses")
    for text in [q["name"] for q in data["quests"]] + [q["description"] for q in data["quests"]]:
        if plain(text) != text:
            problems.append("accent dans " + text)
    for item in ICONS:
        path = os.path.join(ASSETS, "textures", "item", item + ".png")
        if not os.path.exists(path) or png_size(path) != (ICON_SIZE, ICON_SIZE):
            problems.append("icone manquante ou de mauvaise taille : " + item)
        for other in (os.path.join(ASSETS, "models", "item", item + ".json"),
                      os.path.join(ASSETS, "items", item + ".json")):
            if not os.path.exists(other):
                problems.append("fichier manquant : " + os.path.relpath(other, ROOT))
    if problems:
        print("\n".join(problems))
        sys.exit(1)
    print(f"Quetes de metier : {len(data['quests'])} quetes, {len(data['tokens']['rewards'])} recompenses de "
          f"jeton, {len(ICONS)} icones a jour")


if __name__ == "__main__":
    if len(sys.argv) >= 2 and sys.argv[1] == "--build":
        build()
    elif len(sys.argv) >= 3 and sys.argv[1] == "--import":
        import_icons(sys.argv[2])
    elif len(sys.argv) >= 2 and sys.argv[1] == "--check":
        check()
    else:
        sys.exit(__doc__)
