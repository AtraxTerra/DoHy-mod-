#!/usr/bin/env python3
"""Releve les quetes et les jetons de metier de PalaJobs 8.0.0 et de PalaMod 10.3.0, au bytecode.

    python3 -I tools/extract_job_quests.py <classes PalaMod> <classes PalaJobs> > job_quests_raw.json

Les deux arguments sont des dossiers de classes extraites des jars (ce sont des zips). Le releve
lit la sortie de `javap -c -constants` comme une suite d'instructions : il suit le dernier texte,
entier, reel, champ statique et classe empiles, et les range quand arrive l'appel qui les consomme
(le setter d'un builder de quete, le constructeur d'une recompense de jeton).

Ce qui en sort :
- `quests` : les 54 quetes de `QuestRegisterer` (PalaMod), avec leur metier, leur type, leur nom,
  leur description, leur quantite, l'XP de PalaJobs qu'elles rapportent et ce qu'elles visent ;
- `token_levels` : les niveaux de PalaJobs ou un jeton tombe (`JobsPlayer.processTokenLvlCheck`) ;
- `rarities` : les chances des trois raretes (`EnumLvlTokenRewardRarity`) ;
- `token_rewards` : les recompenses de jeton, celles de PalaJobs (argent, XP de metier, les memes
  pour tous les metiers) et celles des quatre `*Registerer` de PalaMod (des objets, par metier) ;
- `constants` : les constantes des quetes du jour (`JobsConstants`).
"""
import json
import os
import re
import subprocess
import sys

STRING = re.compile(r'//\s+String\s(.*)$')
INT = re.compile(r'^\s*\d+:\s+(?:iconst_(m1|\d)|bipush\s+(-?\d+)|sipush\s+(-?\d+)|ldc(?:_w)?\s+#\d+\s+//\s+int\s+(-?\d+))\s*$')
DOUBLE = re.compile(r'ldc2_w\s+#\d+\s+//\s+double\s+(-?[\d.E]+)d')
FIELD = re.compile(r'getstatic\s+#\d+\s+//\s+Field\s+((?:[\w$]+/)*)([\w$]+)\.([\w$]+):')
CLASS = re.compile(r'ldc(?:_w)?\s+#\d+\s+//\s+class\s+([\w/$]+)')
BUILDER = re.compile(r'types/(\w+)Quest\.builder')
SETTER = re.compile(r'(\w+)Quest\$\w+Builder\.(\w+):')
NEW_STACK = re.compile(r'new\s+#\d+\s+//\s+class\s+net/minecraft/item/ItemStack\b')
STACK_INIT = re.compile(r'net/minecraft/item/ItemStack\."<init>"')
NEW_REWARD = re.compile(r'new\s+#\d+\s+//\s+class\s+fr/paladium/palajobs/core/tokens/rewards/LvlTokenReward\b')
REWARD_INIT = re.compile(r'LvlTokenReward\."<init>":\(ILjava')


def javap(classpath, name):
    out = subprocess.run(["javap", "-J-Dstdout.encoding=UTF-8", "-p", "-c", "-constants", "-cp", classpath, name],
                         capture_output=True, text=True, encoding="utf-8",
                         env={"JAVA_TOOL_OPTIONS": "", "PATH": os.environ.get("PATH", "/usr/bin:/bin")})
    if out.returncode != 0:
        sys.exit(f"javap a echoue sur {name} : {out.stderr[:300]}")
    return out.stdout


def unescape(raw):
    return raw.replace("\\'", "'").replace('\\"', '"').strip()


def int_of(line):
    match = INT.match(line)
    if not match:
        return None
    m1, small, byte, short_ = match.group(1), match.group(2), match.group(3), match.group(4)
    if m1 is not None:
        return -1 if m1 == "m1" else int(m1)
    for group in (small, byte, short_):
        if group is not None:
            return int(group)
    return None


class Stack:
    """L'ItemStack en cours de construction : le champ lu, puis les entiers (quantite, meta)."""

    def __init__(self):
        self.open = False
        self.field = None
        self.ints = []
        self.last = None

    def feed(self, line):
        if NEW_STACK.search(line):
            self.open, self.field, self.ints = True, None, []
            return True
        if not self.open:
            return False
        field = FIELD.search(line)
        if field and self.field is None:
            self.field = field.group(2) + "." + field.group(3)
            return True
        value = int_of(line)
        if value is not None:
            self.ints.append(value)
            return True
        if STACK_INIT.search(line):
            count = self.ints[0] if len(self.ints) >= 1 else 1
            meta = self.ints[1] if len(self.ints) >= 2 else 0
            self.last = {"field": self.field, "count": count, "meta": meta}
            self.open = False
            return True
        return False


def quests(classpath):
    text = javap(classpath, "fr.paladium.palamod.modules.ajobs.common.registerer.quest.QuestRegisterer")
    found, current = [], None
    string = number = real = field = klass = None
    stack = Stack()
    for line in text.splitlines():
        builder = BUILDER.search(line)
        if builder:
            current = {"kind": builder.group(1)}
            string = number = real = field = klass = None
            stack.last = None
            continue
        if current is None:
            continue
        if stack.feed(line):
            continue
        setter = SETTER.search(line)
        if setter:
            name = setter.group(2)
            if name in ("id", "name", "description", "action"):
                current[name] = unescape(string)
            elif name in ("job", "type"):
                current[name] = field.split(".")[-1]
            elif name == "quantity":
                current["quantity"] = number
            elif name == "earnedExperience":
                current["xp"] = real
            elif name == "icon":
                current["icon"] = stack.last
            elif name in ("stack", "fish", "furnaceResult"):
                current[name] = stack.last
            elif name == "entityType":
                current["entity"] = klass.split("/")[-1]
            elif name == "build":
                found.append(current)
                current = None
            continue
        match = STRING.search(line)
        if match and "ldc" in line:
            string = match.group(1)
            continue
        value = int_of(line)
        if value is not None:
            number = value
            continue
        match = DOUBLE.search(line)
        if match:
            real = float(match.group(1))
            continue
        match = FIELD.search(line)
        if match:
            field = match.group(2) + "." + match.group(3)
            continue
        match = CLASS.search(line)
        if match:
            klass = match.group(1)
    return found


def rewards(classpath, name, source):
    """Les `new LvlTokenReward(lvl, id, nom, categorie, rarete, stack, quantite, metier)` d'une classe."""
    text = javap(classpath, name)
    found, current = [], None
    stack = Stack()
    for line in text.splitlines():
        if NEW_REWARD.search(line):
            current = {"source": source, "args": [], "item": None}
            stack.last = None
            continue
        if current is None:
            continue
        if stack.feed(line):
            if stack.last is not None and not stack.open and current["item"] is None:
                current["item"] = stack.last
            continue
        if REWARD_INIT.search(line):
            args = current["args"]
            # lvl, id, nom, categorie, rarete, (stack ou null), quantite
            ints = [a for a in args if isinstance(a, int)]
            strings = [a for a in args if isinstance(a, str) and not a.startswith("@")]
            enums = [a[1:] for a in args if isinstance(a, str) and a.startswith("@")]
            found.append({
                "source": source,
                "level": ints[0],
                "id": strings[0],
                "name": strings[1],
                "category": enums[0],
                "rarity": enums[1],
                "item": current["item"],
                "quantity": ints[-1],
            })
            current = None
            continue
        match = STRING.search(line)
        if match and "ldc" in line:
            current["args"].append(unescape(match.group(1)))
            continue
        value = int_of(line)
        if value is not None:
            current["args"].append(value)
            continue
        match = FIELD.search(line)
        if match and match.group(2) in ("EnumLvlTokenRewardCategory", "EnumLvlTokenRewardRarity"):
            current["args"].append("@" + match.group(3))
    return found


def token_levels(classpath):
    text = javap(classpath, "fr.paladium.palajobs.core.network.data.JobsPlayer")
    body = text.split("processTokenLvlCheck(int", 1)[1].split("Arrays.stream", 1)[0]
    values = []
    expect_value = False
    for line in body.splitlines():
        if "iastore" in line:
            continue
        value = int_of(line)
        if value is None:
            continue
        # le tableau alterne indice et valeur apres la taille : on garde une valeur sur deux
        values.append(value)
    size, rest = values[0], values[1:]
    return [rest[i + 1] for i in range(0, 2 * size, 2)]


def rarities(classpath):
    text = javap(classpath, "fr.paladium.palajobs.core.tokens.rewards.EnumLvlTokenRewardRarity")
    found = {}
    current, label, ints = None, None, []
    for line in text.split("static {}", 1)[1].splitlines():
        match = STRING.search(line)
        if match:
            if current is None:
                current = match.group(1)
            elif label is None:
                label = match.group(1)
            continue
        value = int_of(line)
        if value is not None and current is not None:
            ints.append(value)
            continue
        if '"<init>"' in line and current is not None:
            found[current] = {"label": label, "percent": ints[-1]}
            current, label, ints = None, None, []
    return found


def constants(classpath):
    text = javap(classpath, "fr.paladium.palajobs.api.constant.JobsConstants")
    found = {}
    for key in ("DAILY_QUESTS_AMOUNT", "MAX_DAILY_MULTIPLIER", "PER_DAY_QUEST_MULTIPLIER"):
        match = re.search(key + r' = ([\d.]+)', text)
        found[key] = float(match.group(1)) if match else None
    return found


def main():
    palamod, palajobs = sys.argv[1], sys.argv[2]
    base = "fr.paladium.palamod.modules.ajobs.common.registerer.jobs.type.{}Registerer"
    data = {
        "quests": quests(palamod),
        "token_levels": token_levels(palajobs),
        "rarities": rarities(palajobs),
        "constants": constants(palajobs),
        "token_rewards": rewards(palajobs, "fr.paladium.palajobs.core.tokens.LvlTokenRegistry", "PalaJobs"),
    }
    for job in ("Miner", "Farmer", "Hunter", "Alchemist"):
        data["token_rewards"] += rewards(palamod, base.format(job), job.upper())
    json.dump(data, sys.stdout, ensure_ascii=False, indent=1)
    print()


if __name__ == "__main__":
    main()
