# Le coequipier et les coffres, sur serveur dedie : ravitaillement et boite a golem.
import math, re, socket, struct, sys, time

s = socket.create_connection(("127.0.0.1", 25575), timeout=120)
rid = [1]

def send(kind, body):
    rid[0] += 1
    data = struct.pack("<ii", rid[0], kind) + body.encode() + b"\x00\x00"
    s.sendall(struct.pack("<i", len(data)) + data)
    size = struct.unpack("<i", s.recv(4))[0]
    got = b""
    while len(got) < size:
        got += s.recv(size - len(got))
    return got[8:-2].decode(errors="replace")

def cmd(command):
    out = send(2, command)
    print("rcon>", command, "->", out[:3000], flush=True)
    return out

send(3, "bot")
cmd("time set noon")
cmd("weather clear")
cmd("bot creer Gaston Testeur_Dohy")
time.sleep(1)
pos = cmd("data get entity Gaston Pos")
x, y, z = [float(v) for v in re.findall(r"(-?\d+(?:\.\d+)?)d", pos)][:3]
bx, by, bz = math.floor(x), math.floor(y), math.floor(z)
A = f"{bx + 2} {by} {bz}"
B = f"{bx + 2} {by} {bz + 3}"
BOX = f"{bx + 5} {by + 1} {bz}"
# hors ligne, le serveur derive l'UUID du pseudo en minuscules (« testeur_dohy »)
OWNER = "[I;-676912768,1311716314,-1971860632,-1677931905]"
cmd(f'setblock {A} minecraft:chest{{Items:[{{Slot:0b,id:"minecraft:bread",count:20}},'
    f'{{Slot:1b,id:"minecraft:iron_sword",count:1}},{{Slot:2b,id:"minecraft:diamond_sword",count:1,'
    f'components:{{"minecraft:enchantments":{{"minecraft:sharpness":3}}}}}},'
    f'{{Slot:3b,id:"minecraft:golden_apple",count:5}}]}}')
cmd(f'setblock {B} minecraft:chest{{Items:[{{Slot:0b,id:"palamod:croquette",count:64}}]}}')
cmd(f"fill {bx + 5} {by} {bz - 1} {bx + 7} {by + 2} {bz + 1} palamod:guardian_box_frame")
cmd(f"setblock {bx + 6} {by + 1} {bz} palamod:angelic_water")
cmd(f"setblock {BOX} palamod:guardian_box_block")
cmd(f'data merge block {BOX} {{Delay:40,Items:[{{Slot:0b,id:"palamod:mini_golem",count:1,components:{{"palamod:golem":'
    f'{{owner:{OWNER},upgrades:["utils_inbox","farmer_iron_maker"]}}}}}},'
    f'{{Slot:3b,id:"palamod:croquette",count:1}},{{Slot:6b,id:"minecraft:iron_ingot",count:64}}]}}')
cmd(f"data get block {BOX} Items")
cmd("effect give Gaston minecraft:hunger 20 120")
elapsed = 0
for second in (12, 30, 60, 90):
    time.sleep(second - elapsed)
    elapsed = second
    print(f"==== {second} s ====", flush=True)
    if second == 12:
        # le ravitaillement vu, plus de slimes (monde plat) : la boite a golem sans combat
        cmd("difficulty peaceful")
    cmd("data get entity Gaston Inventory")
    cmd("data get entity Gaston foodLevel")
    cmd("data get entity Gaston Pos")
    cmd(f"data get block {A} Items")
    cmd(f"data get block {B} Items")
    cmd(f"data get block {BOX} Items")
cmd("bot liste")
data = struct.pack("<ii", 99, 2) + b"stop\x00\x00"
s.sendall(struct.pack("<i", len(data)) + data)
print("rcon> stop", flush=True)
