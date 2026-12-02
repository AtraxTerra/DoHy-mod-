#!/bin/sh
# Verifie la forme des Grottes de Fallendor hors du jeu : CaveShape (sans classe de Minecraft) est
# compile avec deux bouchons (BlockPos, Stratum), puis chaque grotte est creusee case par case et
# parcourue comme un joueur le ferait (fuites d'eau et de lave, pieges, arrivees, murs).
# Usage : sh tools/check_caves.sh [nombre de grottes, 8 par defaut] [img DOSSIER]
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd)
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
javac -d "$OUT" \
    "$ROOT"/tools/cavecheck/stubs/net/minecraft/core/BlockPos.java \
    "$ROOT"/tools/cavecheck/stubs/fr/atraxterra/dohy/fallendor/Stratum.java \
    "$ROOT"/src/main/java/fr/atraxterra/dohy/fallendor/CaveShape.java \
    "$ROOT"/tools/cavecheck/src/fr/atraxterra/dohy/fallendor/CaveCheck.java
java -Xmx4g -cp "$OUT" fr.atraxterra.dohy.fallendor.CaveCheck "$@"
