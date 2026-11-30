#!/usr/bin/env python3
"""Lecture d'une carte Minecraft (format Anvil) pour preparer un spawn.

Usage : spawn_map_probe.py <dossier du monde> <dossier de sortie> [rayon]

Ne recopie rien de la carte : rend des vues (dessus, hauteurs, coupes) et liste
ce qui sert a placer les services du spawn (point d'apparition, coffres,
panneaux, lits, cloches, entites). Aucune bibliotheque externe : NBT, regions
et PNG sont lus et ecrits ici.
"""
import gzip
import io
import json
import math
import os
import struct
import sys
import zlib

# -- NBT ------------------------------------------------------------------------------


class Reader:
    def __init__(self, data):
        self.data = data
        self.pos = 0

    def take(self, count):
        chunk = self.data[self.pos:self.pos + count]
        self.pos += count
        return chunk

    def byte(self):
        value = self.data[self.pos]
        self.pos += 1
        return value - 256 if value > 127 else value

    def ubyte(self):
        value = self.data[self.pos]
        self.pos += 1
        return value

    def short(self):
        value = struct.unpack_from(">h", self.data, self.pos)[0]
        self.pos += 2
        return value

    def ushort(self):
        value = struct.unpack_from(">H", self.data, self.pos)[0]
        self.pos += 2
        return value

    def int(self):
        value = struct.unpack_from(">i", self.data, self.pos)[0]
        self.pos += 4
        return value

    def long(self):
        value = struct.unpack_from(">q", self.data, self.pos)[0]
        self.pos += 8
        return value

    def float(self):
        value = struct.unpack_from(">f", self.data, self.pos)[0]
        self.pos += 4
        return value

    def double(self):
        value = struct.unpack_from(">d", self.data, self.pos)[0]
        self.pos += 8
        return value

    def string(self):
        length = self.ushort()
        raw = self.take(length)
        try:
            return raw.decode("utf-8")
        except UnicodeDecodeError:
            return raw.decode("latin-1")

    def payload(self, kind):
        if kind == 1:
            return self.byte()
        if kind == 2:
            return self.short()
        if kind == 3:
            return self.int()
        if kind == 4:
            return self.long()
        if kind == 5:
            return self.float()
        if kind == 6:
            return self.double()
        if kind == 7:
            length = self.int()
            return bytes(self.take(length))
        if kind == 8:
            return self.string()
        if kind == 9:
            inner = self.ubyte()
            length = self.int()
            return [self.payload(inner) for _ in range(max(0, length))]
        if kind == 10:
            out = {}
            while True:
                tag = self.ubyte()
                if tag == 0:
                    return out
                name = self.string()
                out[name] = self.payload(tag)
        if kind == 11:
            length = self.int()
            values = struct.unpack_from(">%di" % length, self.data, self.pos)
            self.pos += 4 * length
            return list(values)
        if kind == 12:
            length = self.int()
            values = struct.unpack_from(">%dq" % length, self.data, self.pos)
            self.pos += 8 * length
            return list(values)
        raise ValueError("tag NBT inconnu %d a %d" % (kind, self.pos))


def read_nbt(data):
    reader = Reader(data)
    kind = reader.ubyte()
    if kind != 10:
        raise ValueError("racine NBT non composee")
    reader.string()
    return reader.payload(10)


# -- Regions --------------------------------------------------------------------------


def region_present(path):
    """Les tronçons presents dans un fichier de region, sans les lire : (cx, cz) locaux."""
    with open(path, "rb") as handle:
        header = handle.read(4096)
    out = []
    for index in range(len(header) // 4):
        entry = struct.unpack_from(">I", header, index * 4)[0]
        if entry >> 8 and entry & 0xFF:
            out.append((index & 31, index >> 5))
    return out


def region_chunks(path, wanted=None):
    """Les tronçons d'un fichier de region : ((cx, cz) locaux, racine NBT) ; {@code wanted(lx, lz)} filtre."""
    with open(path, "rb") as handle:
        data = handle.read()
    if len(data) < 8192:
        return
    for index in range(1024):
        entry = struct.unpack_from(">I", data, index * 4)[0]
        offset, sectors = entry >> 8, entry & 0xFF
        if offset == 0 or sectors == 0:
            continue
        if wanted is not None and not wanted(index & 31, index >> 5):
            continue
        start = offset * 4096
        if start + 5 > len(data):
            continue
        length = struct.unpack_from(">I", data, start)[0]
        kind = data[start + 4]
        raw = data[start + 5:start + 4 + length]
        if kind & 128:
            continue  # tronçon externe (.mcc) : ignore ici
        try:
            if kind == 1:
                body = gzip.decompress(raw)
            elif kind == 2:
                body = zlib.decompress(raw)
            elif kind == 3:
                body = raw
            else:
                continue
            yield (index & 31, index >> 5), read_nbt(body)
        except Exception as error:  # un tronçon abime ne doit pas tout arreter
            print("tronçon illisible", path, index, error, file=sys.stderr)


def region_name_coords(name):
    parts = name.split(".")
    return int(parts[1]), int(parts[2])


# -- Tronçons -------------------------------------------------------------------------


MASK64 = (1 << 64) - 1


class Chunk:
    def __init__(self, tag):
        self.tag = tag
        self.cx = tag.get("xPos")
        self.cz = tag.get("zPos")
        self.min_section = tag.get("yPos", -4)
        self.sections = {}
        for section in tag.get("sections", []):
            states = section.get("block_states")
            if not states:
                continue
            palette = [entry.get("Name", "minecraft:air") for entry in states.get("palette", [])]
            props = [entry.get("Properties", {}) for entry in states.get("palette", [])]
            self.sections[section.get("Y")] = (palette, props, states.get("data"))
        self.heights = {}
        for name, longs in tag.get("Heightmaps", {}).items():
            self.heights[name] = longs

    def block(self, x, y, z, with_props=False):
        section = self.sections.get(y >> 4)
        if section is None:
            return ("minecraft:air", {}) if with_props else "minecraft:air"
        palette, props, data = section
        if not data or len(palette) == 1:
            value = 0
        else:
            bits = max(4, (len(palette) - 1).bit_length())
            per = 64 // bits
            index = ((y & 15) * 16 + (z & 15)) * 16 + (x & 15)
            word = data[index // per] & MASK64
            value = (word >> ((index % per) * bits)) & ((1 << bits) - 1)
        if value >= len(palette):
            value = 0
        return (palette[value], props[value]) if with_props else palette[value]

    def surface(self, x, z, name="WORLD_SURFACE"):
        longs = self.heights.get(name)
        if not longs:
            return None
        bits = 9
        per = 64 // bits
        index = (z & 15) * 16 + (x & 15)
        word = longs[index // per] & MASK64
        value = (word >> ((index % per) * bits)) & 511
        return self.min_section * 16 + value - 1


# -- Couleurs -------------------------------------------------------------------------


COLORS = [
    ("water", (52, 94, 200)), ("lava", (230, 100, 20)), ("ice", (150, 190, 240)),
    ("grass_block", (98, 152, 60)), ("short_grass", (110, 160, 70)), ("tall_grass", (110, 160, 70)),
    ("fern", (90, 140, 60)), ("moss", (90, 130, 50)), ("leaves", (50, 105, 40)),
    ("dirt_path", (170, 140, 85)), ("farmland", (120, 80, 45)), ("wheat", (200, 180, 70)),
    ("carrots", (220, 130, 40)), ("potatoes", (190, 170, 80)), ("beetroots", (160, 60, 60)),
    ("pumpkin", (220, 130, 30)), ("melon", (120, 170, 50)), ("hay", (210, 180, 60)),
    ("coarse_dirt", (120, 90, 60)), ("rooted_dirt", (120, 90, 60)), ("podzol", (100, 70, 40)),
    ("mud", (70, 60, 55)), ("dirt", (130, 95, 65)), ("gravel", (135, 130, 125)),
    ("sandstone", (215, 200, 150)), ("red_sand", (190, 100, 40)), ("sand", (220, 205, 155)),
    ("deepslate", (75, 75, 80)), ("cobblestone", (120, 120, 120)), ("mossy", (100, 115, 90)),
    ("stone_bricks", (130, 130, 130)), ("andesite", (135, 135, 135)), ("diorite", (190, 190, 190)),
    ("granite", (150, 105, 85)), ("tuff", (105, 105, 95)), ("calcite", (220, 220, 215)),
    ("smooth_stone", (160, 160, 160)), ("stone", (125, 125, 125)), ("bricks", (150, 75, 60)),
    ("mud_bricks", (140, 105, 80)),
    ("dark_oak", (65, 45, 25)), ("spruce", (110, 80, 50)), ("birch", (200, 185, 130)),
    ("jungle", (160, 115, 80)), ("acacia", (170, 90, 50)), ("mangrove", (115, 50, 45)),
    ("cherry", (220, 170, 170)), ("bamboo", (190, 170, 80)), ("crimson", (120, 45, 70)),
    ("warped", (45, 120, 110)), ("oak", (160, 125, 75)), ("stripped", (170, 140, 90)),
    ("glass", (190, 220, 235)), ("torch", (255, 220, 120)), ("lantern", (255, 200, 110)),
    ("campfire", (255, 140, 50)), ("bell", (240, 200, 60)), ("bed", (180, 40, 40)),
    ("chest", (160, 110, 40)), ("barrel", (140, 100, 55)), ("bookshelf", (140, 100, 60)),
    ("white", (230, 230, 230)), ("light_gray", (160, 160, 160)), ("gray", (90, 90, 90)),
    ("black", (30, 30, 30)), ("brown", (110, 75, 45)), ("red", (170, 45, 40)),
    ("orange", (220, 120, 40)), ("yellow", (230, 200, 50)), ("lime", (120, 200, 50)),
    ("green", (80, 110, 40)), ("cyan", (40, 140, 150)), ("light_blue", (100, 160, 220)),
    ("blue", (50, 60, 160)), ("purple", (120, 50, 160)), ("magenta", (180, 60, 170)),
    ("pink", (220, 130, 160)), ("snow", (240, 245, 250)), ("terracotta", (160, 95, 70)),
    ("flower", (220, 120, 160)), ("poppy", (200, 40, 40)), ("dandelion", (230, 210, 40)),
    ("vine", (60, 110, 40)), ("lily", (50, 120, 50)), ("sugar_cane", (130, 180, 90)),
    ("iron", (200, 200, 200)), ("gold", (230, 190, 60)), ("copper", (190, 110, 80)),
]
UNKNOWN = (200, 0, 200)
_cache = {}


def color(name):
    if name in _cache:
        return _cache[name]
    short = name.split(":", 1)[-1]
    found = UNKNOWN
    for key, rgb in COLORS:
        if key in short:
            found = rgb
            break
    _cache[name] = found
    return found


def shade(rgb, factor):
    return tuple(max(0, min(255, int(c * factor))) for c in rgb)


# -- PNG ------------------------------------------------------------------------------


def write_png(path, width, height, pixels, scale=1):
    """pixels : liste de lignes de tuples RGB."""
    raw = bytearray()
    for row in pixels:
        line = bytearray()
        for rgb in row:
            line.extend(bytes(rgb) * scale)
        for _ in range(scale):
            raw.append(0)
            raw.extend(line)
    width *= scale
    height *= scale

    def block(kind, body):
        out = struct.pack(">I", len(body)) + kind + body
        return out + struct.pack(">I", zlib.crc32(kind + body) & 0xFFFFFFFF)

    data = b"\x89PNG\r\n\x1a\n" + block(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
    data += block(b"IDAT", zlib.compress(bytes(raw), 9)) + block(b"IEND", b"")
    with open(path, "wb") as handle:
        handle.write(data)



DIGITS = {
    "0": ["111", "101", "101", "101", "111"], "1": ["010", "110", "010", "010", "111"],
    "2": ["111", "001", "111", "100", "111"], "3": ["111", "001", "111", "001", "111"],
    "4": ["101", "101", "111", "001", "001"], "5": ["111", "100", "111", "001", "111"],
    "6": ["111", "100", "111", "101", "111"], "7": ["111", "001", "010", "010", "010"],
    "8": ["111", "101", "111", "101", "111"], "9": ["111", "101", "111", "001", "111"],
    "-": ["000", "000", "111", "000", "000"],
}


def draw_text(pixels, x, y, text, rgb=(255, 255, 0)):
    for index, char in enumerate(text):
        glyph = DIGITS.get(char)
        if glyph is None:
            continue
        for row, line in enumerate(glyph):
            for col, bit in enumerate(line):
                if bit == "1":
                    px, py = x + index * 4 + col, y + row
                    if 0 <= py < len(pixels) and 0 <= px < len(pixels[0]):
                        pixels[py][px] = rgb


ARTIFICIAL = ("planks", "stairs", "slab", "bricks", "glass", "wool", "fence", "door", "trapdoor", "lantern",
              "torch", "wall", "stripped", "carpet", "bed", "chest", "barrel", "bookshelf", "terracotta",
              "concrete", "chain", "bars", "sign", "banner", "bell", "ladder", "scaffolding", "_wood",
              "cobblestone", "smooth_stone", "polished", "hay_block", "crafting", "furnace", "campfire",
              "lectern", "loom", "anvil", "pot", "candle", "button", "pressure_plate", "lever", "rail",
              "iron_block", "dark_oak_log", "spruce_log")


def artificial(name):
    short = name.split(":", 1)[-1]
    if short in ("cobblestone", "mossy_cobblestone") :
        return True
    return any(key in short for key in ARTIFICIAL)

# -- Lecture --------------------------------------------------------------------------


NOTABLE = ("bell", "bed", "chest", "barrel", "lectern", "campfire", "anvil", "grindstone",
           "brewing_stand", "furnace", "smoker", "blast_furnace", "composter", "cartography",
           "fletching", "smithing", "loom", "stonecutter", "cauldron", "jukebox", "enchanting",
           "spawner", "trial_spawner", "vault", "end_portal_frame", "_door", "sign", "banner",
           "decorated_pot", "flower_pot", "crafting_table", "hopper", "dispenser", "dropper")


def text_of(component):
    if isinstance(component, str):
        try:
            parsed = json.loads(component)
            return text_of(parsed)
        except ValueError:
            return component
    if isinstance(component, dict):
        out = component.get("text", "") or component.get("translate", "")
        for extra in component.get("extra", []):
            out += text_of(extra)
        return out
    if isinstance(component, list):
        return "".join(text_of(part) for part in component)
    return str(component)


def main():
    world, out = sys.argv[1], sys.argv[2]
    radius = int(sys.argv[3]) if len(sys.argv) > 3 else 192
    os.makedirs(out, exist_ok=True)
    info = {}
    level_path = os.path.join(world, "level.dat")
    level = read_nbt(gzip.decompress(open(level_path, "rb").read()))
    data = level.get("Data", level)
    info["level"] = {key: data.get(key) for key in ("LevelName", "DataVersion", "SpawnX", "SpawnY", "SpawnZ",
                                                    "SpawnAngle", "GameType", "hardcore", "Difficulty")}
    info["level"]["version"] = data.get("Version", {}).get("Name") if isinstance(data.get("Version"), dict) else None
    info["level"]["spawn"] = data.get("spawn")
    info["level"]["datapacks"] = data.get("DataPacks")
    spawn = data.get("spawn")
    if isinstance(spawn, dict) and "pos" in spawn:
        sx, sy, sz = spawn["pos"][0], spawn["pos"][1], spawn["pos"][2]
    else:
        sx, sy, sz = data.get("SpawnX", 0), data.get("SpawnY", 64), data.get("SpawnZ", 0)
    if len(sys.argv) > 5:
        sx, sz = int(sys.argv[4]), int(sys.argv[5])
    info["centre"] = [sx, sy, sz]
    region_dir = os.path.join(world, "region")
    regions = sorted(name for name in os.listdir(region_dir) if name.endswith(".mca"))
    info["regions"] = {name: os.path.getsize(os.path.join(region_dir, name)) for name in regions}
    for folder in ("entities", "poi", "data", "datapacks", "DIM-1", "DIM1", "dimensions"):
        path = os.path.join(world, folder)
        if os.path.isdir(path):
            info.setdefault("folders", {})[folder] = sorted(os.listdir(path))[:40]

    chunks = {}
    generated = []
    min_cx, max_cx = (sx - radius) >> 4, (sx + radius) >> 4
    min_cz, max_cz = (sz - radius) >> 4, (sz + radius) >> 4
    for name in regions:
        rx, rz = region_name_coords(name)
        path = os.path.join(region_dir, name)
        for lx, lz in region_present(path):
            generated.append((rx * 32 + lx, rz * 32 + lz))

        def wanted(lx, lz, rx=rx, rz=rz):
            return min_cx <= rx * 32 + lx <= max_cx and min_cz <= rz * 32 + lz <= max_cz

        if not (rx * 32 + 31 < min_cx or rx * 32 > max_cx or rz * 32 + 31 < min_cz or rz * 32 > max_cz):
            for (lx, lz), tag in region_chunks(path, wanted):
                chunks[(rx * 32 + lx, rz * 32 + lz)] = Chunk(tag)
    info["chunks_total"] = len(generated)
    if generated:
        info["generated_bounds_chunks"] = [min(c[0] for c in generated), min(c[1] for c in generated),
                                           max(c[0] for c in generated), max(c[1] for c in generated)]
    statuses = {}
    for chunk in chunks.values():
        status = chunk.tag.get("Status")
        statuses[status] = statuses.get(status, 0) + 1
    info["statuses_window"] = statuses
    if chunks:
        any_chunk = next(iter(chunks.values()))
        info["chunk_data_version"] = any_chunk.tag.get("DataVersion")
        info["min_section"] = any_chunk.min_section

    size = radius * 2 + 1
    top, heights, ground = [], [], []
    block_counts = {}
    for z in range(sz - radius, sz + radius + 1):
        row, hrow, grow = [], [], []
        for x in range(sx - radius, sx + radius + 1):
            chunk = chunks.get((x >> 4, z >> 4))
            if chunk is None:
                row.append((0, 0, 0))
                hrow.append(None)
                grow.append(None)
                continue
            y = chunk.surface(x, z)
            g = chunk.surface(x, z, "OCEAN_FLOOR")
            if y is None:
                row.append((40, 0, 40))
                hrow.append(None)
                grow.append(None)
                continue
            name = chunk.block(x, y, z)
            # sous l'herbe haute et les fleurs, la vraie surface
            probe = y
            while probe > y - 3 and any(k in name for k in ("short_grass", "tall_grass", "fern", "flower",
                                                             "poppy", "dandelion", "torch", "snow")):
                probe -= 1
                name = chunk.block(x, probe, z)
            block_counts[name] = block_counts.get(name, 0) + 1
            row.append(color(name))
            hrow.append(y)
            grow.append(g)
        top.append(row)
        heights.append(hrow)
        ground.append(grow)
    known = [h for row in heights for h in row if h is not None]
    low, high = (min(known), max(known)) if known else (0, 1)
    info["height_range"] = [low, high]
    # ombrage : plus clair en hauteur, et un relief nord-ouest
    shaded = []
    for j in range(size):
        out_row = []
        for i in range(size):
            h = heights[j][i]
            rgb = top[j][i]
            if h is None:
                out_row.append(rgb)
                continue
            factor = 0.75 + 0.5 * (h - low) / max(1, high - low)
            if i > 0 and j > 0 and heights[j - 1][i - 1] is not None:
                factor += 0.06 * max(-3, min(3, h - heights[j - 1][i - 1]))
            out_row.append(shade(rgb, factor))
        shaded.append(out_row)
    # reperes : le centre en rouge, une ligne tous les 64 blocs, un point tous les 16
    for j in range(size):
        for i in range(size):
            x, z = sx - radius + i, sz - radius + j
            if x % 64 == 0 or z % 64 == 0:
                shaded[j][i] = shade(shaded[j][i], 0.55)
            elif x % 16 == 0 and z % 16 == 0:
                shaded[j][i] = (255, 255, 255)
    for d in range(-3, 4):
        if 0 <= radius + d < size:
            shaded[radius][radius + d] = (255, 0, 0)
            shaded[radius + d][radius] = (255, 0, 0)
    big = [[rgb for rgb in row for _ in range(2)] for row in shaded for _ in range(2)]
    for i in range(size):
        x = sx - radius + i
        if x % 64 == 0:
            draw_text(big, i * 2 + 2, 2, str(x))
    for j in range(size):
        z = sz - radius + j
        if z % 64 == 0:
            draw_text(big, 2, j * 2 + 2, str(z))
    write_png(os.path.join(out, "top.png"), size * 2, size * 2, big, 1)
    gray = [[(0, 0, 0) if h is None else (int(255 * (h - low) / max(1, high - low)),) * 3 for h in row]
            for row in heights]
    write_png(os.path.join(out, "height.png"), size, size, gray, 1)

    # le sol : la hauteur la plus frequente pres du centre
    near = {}
    for j in range(max(0, radius - 40), min(size, radius + 41)):
        for i in range(max(0, radius - 40), min(size, radius + 41)):
            g = ground[j][i]
            if g is not None:
                near[g] = near.get(g, 0) + 1
    base = max(near, key=near.get) if near else sy
    info["ground_mode_near_centre"] = base
    info["top_blocks"] = sorted(block_counts.items(), key=lambda kv: -kv[1])[:60]

    # les batiments : une colonne qui porte des blocs faits de main d'homme au-dessus du sol
    mask = [[False] * size for _ in range(size)]
    for j in range(size):
        for i in range(size):
            x, z = sx - radius + i, sz - radius + j
            chunk = chunks.get((x >> 4, z >> 4))
            g = ground[j][i]
            if chunk is None or g is None:
                continue
            top_y = heights[j][i]
            for y in range(g - 2, min(top_y, g + 30) + 1):
                if artificial(chunk.block(x, y, z)):
                    mask[j][i] = True
                    break
    seen = [[False] * size for _ in range(size)]
    clusters = []
    for j in range(size):
        for i in range(size):
            if not mask[j][i] or seen[j][i]:
                continue
            stack, cells = [(i, j)], []
            seen[j][i] = True
            while stack:
                ci, cj = stack.pop()
                cells.append((ci, cj))
                for di in (-2, -1, 0, 1, 2):
                    for dj in (-2, -1, 0, 1, 2):
                        ni, nj = ci + di, cj + dj
                        if 0 <= ni < size and 0 <= nj < size and mask[nj][ni] and not seen[nj][ni]:
                            seen[nj][ni] = True
                            stack.append((ni, nj))
            if len(cells) >= 12:
                xs = [sx - radius + c[0] for c in cells]
                zs = [sz - radius + c[1] for c in cells]
                clusters.append({"cells": len(cells), "x": [min(xs), max(xs)], "z": [min(zs), max(zs)],
                                 "centre": [sum(xs) // len(xs), sum(zs) // len(zs)]})
    clusters.sort(key=lambda c: -c["cells"])
    info["clusters"] = clusters[:80]
    mpix = [[(230, 120, 40) if mask[j][i] else shade(top[j][i], 0.45) for i in range(size)] for j in range(size)]
    big = [[rgb for rgb in row for _ in range(2)] for row in mpix for _ in range(2)]
    for i in range(size):
        x = sx - radius + i
        if x % 64 == 0:
            for j in range(size * 2):
                big[j][i * 2] = (90, 90, 90)
            draw_text(big, i * 2 + 2, 2, str(x))
    for j in range(size):
        z = sz - radius + j
        if z % 64 == 0:
            for i in range(size * 2):
                big[j * 2][i] = (90, 90, 90)
            draw_text(big, 2, j * 2 + 2, str(z))
    write_png(os.path.join(out, "buildings.png"), size * 2, size * 2, big, 1)

    # coupes horizontales autour du centre, du sol au-dessus des toits
    core = min(radius, 96)
    slice_dir = os.path.join(out, "slices")
    os.makedirs(slice_dir, exist_ok=True)
    for y in range(base - 6, base + 22):
        pixels = []
        for z in range(sz - core, sz + core + 1):
            row = []
            for x in range(sx - core, sx + core + 1):
                chunk = chunks.get((x >> 4, z >> 4))
                name = "minecraft:air" if chunk is None else chunk.block(x, y, z)
                if name.endswith(":air") or name.endswith("cave_air"):
                    row.append((12, 12, 16) if (x % 16 and z % 16) else (30, 30, 40))
                else:
                    row.append(color(name))
            pixels.append(row)
        write_png(os.path.join(slice_dir, "y%03d.png" % y), core * 2 + 1, core * 2 + 1, pixels, 3)

    # ce qui aide a placer les services
    features = {"block_entities": [], "notable": {}, "entities": []}
    for (cx, cz), chunk in chunks.items():
        for entity in chunk.tag.get("block_entities", []):
            ident = entity.get("id", "?")
            pos = [entity.get("x"), entity.get("y"), entity.get("z")]
            if pos[1] is None or pos[1] < base - 30:
                continue
            record = {"id": ident, "pos": pos}
            if "Items" in entity:
                record["items"] = len(entity["Items"])
            if "LootTable" in entity:
                record["loot"] = entity["LootTable"]
            for side in ("front_text", "back_text"):
                if side in entity:
                    lines = [text_of(line) for line in entity[side].get("messages", [])]
                    if any(line.strip() for line in lines):
                        record[side] = lines
            if "CustomName" in entity:
                record["name"] = text_of(entity["CustomName"])
            features["block_entities"].append(record)
        for sy_ in range(base - 8, base + 30):
            for lz in range(16):
                for lx in range(16):
                    x, z = cx * 16 + lx, cz * 16 + lz
                    if abs(x - sx) > core or abs(z - sz) > core:
                        continue
                    name = chunk.block(x, sy_, z)
                    short = name.split(":", 1)[-1]
                    for key in NOTABLE:
                        if key in short:
                            features["notable"].setdefault(short, []).append([x, sy_, z])
                            break
    for key in list(features["notable"]):
        if len(features["notable"][key]) > 60:
            features["notable"][key] = {"count": len(features["notable"][key]),
                                        "sample": features["notable"][key][:20]}
    entity_dir = os.path.join(world, "entities")
    if os.path.isdir(entity_dir):
        kinds = {}
        for name in sorted(os.listdir(entity_dir)):
            if not name.endswith(".mca"):
                continue
            rx, rz = region_name_coords(name)

            def near(lx, lz, rx=rx, rz=rz):
                return min_cx <= rx * 32 + lx <= max_cx and min_cz <= rz * 32 + lz <= max_cz

            for _, tag in region_chunks(os.path.join(entity_dir, name), near):
                for entity in tag.get("Entities", []):
                    ident = entity.get("id", "?")
                    pos = entity.get("Pos", [0, 0, 0])
                    kinds[ident] = kinds.get(ident, 0) + 1
                    if abs(pos[0] - sx) <= radius and abs(pos[2] - sz) <= radius:
                        record = {"id": ident, "pos": [round(p, 1) for p in pos]}
                        if "CustomName" in entity:
                            record["name"] = text_of(entity["CustomName"])
                        if "VillagerData" in entity:
                            record["villager"] = entity["VillagerData"]
                        features["entities"].append(record)
        info["entity_kinds_all"] = kinds
    # les hauteurs du sol (sans feuillage) et le bloc du dessus, colonne par colonne
    surface = {"origin": [sx - radius, sz - radius], "size": size, "ground": [], "top": [], "names": []}
    names = {}
    for z in range(sz - radius, sz + radius + 1):
        grow, trow = [], []
        for x in range(sx - radius, sx + radius + 1):
            chunk = chunks.get((x >> 4, z >> 4))
            y = None if chunk is None else chunk.surface(x, z, "MOTION_BLOCKING_NO_LEAVES")
            grow.append(y)
            if y is None:
                trow.append(-1)
                continue
            name = chunk.block(x, y, z)
            if name not in names:
                names[name] = len(names)
                surface["names"].append(name)
            trow.append(names[name])
        surface["ground"].append(grow)
        surface["top"].append(trow)
    json.dump(surface, open(os.path.join(out, "surface.json"), "w"), separators=(",", ":"))
    json.dump(info, open(os.path.join(out, "info.json"), "w"), indent=1, default=str)
    json.dump(features, open(os.path.join(out, "features.json"), "w"), indent=1, default=str)
    print(json.dumps(info, indent=1, default=str)[:4000])


if __name__ == "__main__":
    main()
