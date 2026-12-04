# Berskar

*Anciennement DoHy : l'identifiant technique reste `dohy`, pour que les mondes existants gardent leurs blocs et leurs objets.*

Mod d'économie et de progression pour **Minecraft 26.2 / NeoForge**, conçu pour une partie **solo** en monde normal.

Inspiré de DonutSMP (monnaie, shop à prix dynamiques, boosters), d'Hypixel SkyBlock (collections, jalons) et de Paladium (métiers, PalaMod), mais réécrit pour un seul joueur : tout ce qui n'a de sens qu'entre joueurs (hôtel des ventes, primes, duels, équipes) est écarté.

## Documents

| Fichier | Contenu | Fréquence de changement |
|---|---|---|
| [`docs/DESIGN.md`](docs/DESIGN.md) | Spec des systèmes, anti-exploits, ordre d'implémentation | rare |
| [`docs/BALANCE.md`](docs/BALANCE.md) | Tous les chiffres : modèle de prix, courbes, progression | souvent |
| [`PROGRESS.md`](PROGRESS.md) | État d'avancement, blocages, journal | chaque session |

## Données

```
data/
  rates.csv              <- SOURCE : taux d'obtention horaire par item (édité à la main)
  prices.csv             <- généré, lisible en tableur
  generated/prices.json  <- généré, consommé par le mod
  job_progression.json   <- courbe, primes et sources d'XP des métiers
  collections.json       <- paliers et récompenses
  contracts.json         <- contrats quotidiens et hebdo, demande du jour
tools/
  gen_prices.py          <- rates.csv -> prices.csv + prices.json
```

**Les prix ne s'écrivent jamais à la main.** Ils dérivent d'un modèle :

```
base_price = ( TARGET_RATE[tier] / rate_per_hour ) × MONEY_MULTIPLIER
```

Pour rééquilibrer toute l'économie d'un cran :

```bash
python3 tools/gen_prices.py --multiplier 0.6
```

Le script vérifie au passage que le revenu horaire reste constant à l'intérieur de chaque tier, et refuse un `rates.csv` contenant un tier inconnu.

## Principes

1. Le grind doit se **diversifier**, pas se répéter — c'est le rôle des prix dynamiques.
2. Les revenus passifs restent **petits** : les 4 métiers maxés rapportent 80 M, l'autosell en coûte 500 M.
3. **Un seul levier global** d'équilibrage.
4. Rien d'irréversible pour le joueur : aucune perte non plafonnée.
5. Tout ce qui est chiffré vit dans un **datapack**, pas dans le code.

## Rythme de jeu visé

~2 h en semaine le soir, beaucoup le week-end. Deux règles qui en découlent et qui traversent tout le projet :

- aucun système ne dépend d'une connexion quotidienne (pas de streak qui se casse) ;
- tous les compteurs sont en **temps de jeu**, jamais en temps réel — sinon le week-end écrase les prix et les soirées de semaine n'ont plus de revenu.

## Crédits des textures

- **PalaMod** et son pack officiel : Paladium Games. Le contenu du namespace `palamod` en reprend
  les textures.
- **Botaniste** (graines minérales et leurs plants, endium organique ; puis pot, les quinze plantes
  du laboratoire, arrosoir, guitare, filet, mutation inconnue, icônes des besoins ; le scanner de
  Genis et le nibbler ; la centrifugeuse, la réserve de graines et le centre de contrôle) :
  textures, modèles 3D, animations et sons du jar JobsReborn 1.92.0, de Paladium Games.
- **Familiers** (les vingt et un familiers, leurs modèles 3D et animations, la cage, l'appât ; les
  portraits des menus sont rendus depuis ces modèles) : le jar PalaPet 7.12.0, de Paladium Games.
- **Withers du pillage** (les cinq withers de PalaWither, leurs modèles 3D, animations et sons, les
  gemmes, têtes, améliorations, le laser de ciblage, le réceptacle et les barres de vie ; les icônes
  des têtes, du laser et du réceptacle sont rendues depuis leurs modèles) : le jar PalaWither 3.6.0,
  de Paladium Games.
- **Fidélité** (le Gashapon, son modèle 3D, ses animations, sa texture animée et ses sons ; la pièce
  dorée ; les rubans, le cadenas et le motif de l'écran du calendrier ; l'icône du Gashapon est
  rendue depuis son modèle) : le jar PalaLoyalty 1.7.0, de Paladium Games.
- **Événements communautaires** (les fonds, les emblèmes et les cases des sept thèmes : la galette
  des rois, le trésor des pirates, la course au trixium, le Summer Rush, août, Halloween et Noël ;
  la case des petits paliers) : le jar PalaCommunityEvent 2.4.0, de Paladium Games. Les peaux des
  sept PNJ des événements sont dessinées pour le mod (`tools/spawn_npc_assets.py`).
- **Didacticiel** (Arty, la mascotte, et ses quatorze visages ; la boîte de dialogue et sa flèche) :
  le jar Ariane 3.7.0, de Paladium Games.
- **Confort Helios** (les icônes de l'éditeur du HUD et du menu des modules) : le jar Helios 9.31.0,
  de Paladium Games.
- **Profil et vitrine** (les icônes « ajouter » et « modifier » du profil) : le jar ProfileMod 7.5.0,
  de Paladium Games (aureliancnx).
- **Maîtrises** (le Grand cristal d'arcanium et l'Atelier des maîtrises, leurs modèles 3D,
  animations, textures et sons ; les veines de lumière et le faisceau du cristal, ses shaders
  réécrits pour la 26.2 ; la gemme, le cadenas, la coche et les formes des nœuds de l'écran ;
  les icônes du cristal et de l'atelier sont rendues depuis leurs modèles) : le jar Yggdrasil
  1.11.0, de Paladium Games.
- **Fonderie ancestrale** (la forge, son modèle 3D et sa texture ; le fond, les boutons et le
  titre de son écran ; sa cinématique d'ouverture et ses sons ; l'icône de la forge est rendue
  depuis son modèle) : le jar PalaFoundry 1.5.0, de Paladium Games (Leclowndu93150).
- **Quêtes et jetons de métier** (les icônes des jetons : l'hexagone de chaque métier, l'argent et
  l'XP de l'écran des jetons) : le jar PalaJobs 8.0.0, de Paladium Games ; les quêtes et les
  récompenses sont relevées dans PalaJobs et PalaMod 10.3.0.
- **Écrans du jeu** (les runes et le losange XP de la table d'enchantement ; le tracé, les bulles et
  la flèche de l'alambic) : le jar PalaVanillaGui 6.6.1, de Paladium Games.
- **Écrans du golem** (la machine à croquettes, sa jauge de lave, son feu et son livre de recettes
  aux sept pages ; la boîte à golem, ses cases, ses croix et ses quatre métaux ; l'écran du golem,
  sa barre de niveau et son cadre, son stockage et les trois boutons de navigation ; l'arbre de
  compétences, son fond de lave, son cadre, ses cases et les icônes des compétences ; le menu des
  choix, ses trois fonds, ses cartes et ses plaques) : le jar
  GuardianGolem 6.1.0, de Paladium Games (welsymc).
- **Écrans de la monture** (le fond de l'accueil, ses champs, ses hexagones de niveau, d'XP et de
  vie, ses têtes d'état, son losange et sa croix ; le fond de l'inventaire, son fondu, ses cases et
  son cadenas ; le fond de l'étable, sa ligne choisie, les icônes des espèces, des capacités et de
  la santé, celles des boutons et le bandage) : le jar Mount 6.1.0, de Paladium Games.
- **Fonds des écrans du jeu** (le parchemin rouge des coffres, de la boîte de shulker, de l'établi,
  des fours, de l'entonnoir, du distributeur et de la balise, la flamme et la flèche du four ;
  l'inventaire du joueur, son bois, ses lianes et son P) : le jar PalaMod 10.3.0, de Paladium Games,
  remis à la disposition de la 26.2 par `tools/paladium_containers.py`.
- **Interfaces** (polices, hexagones des métiers, boutons, bannière) : les jars Paladium-UI et
  PalaJobs, de Paladium Games. Montserrat est sous licence SIL OFL (`assets/dohy/font/montserrat_ofl.txt`) ;
  les polices Minecraft Dungeons, Minecraft et Pixel NES sont reprises telles que Paladium les livre.
- **Équipement, essences et armure antique des donjons** (textures et modèles 3D de l'antique) :
  *Palamod Recreated*, de SILWOX et Solea Pixel (mod de fans pour 1.21, « All Rights Reserved »). Ces textures ne doivent pas être redistribuées
  publiquement sans leur accord.
- **Grottes de Fallendor** (V13 de Paladium) : les règles, le barème d'XP, l'équipement et ses
  recettes viennent du wiki de Paladium (Paladium Games) ; les minerais des grottes reprennent les
  textures du PalaMod ci-dessus. Les objets, les blocs et les sons propres à la V13 (les icônes de
  la géode, de l'endium tellurique, du filtre, de la bouteille d'oxygène, de la cellule de
  refroidissement, du masque à gaz, du scaphandre et de la combinaison thermique ; la géode de
  grotte, ses deux formes et leurs textures ; les géodes pré-ouvertes ; le concasseur et le broyeur,
  leurs modèles 3D, leurs animations et leurs bruits ; l'étau de l'écran du broyeur, la presse de
  celui du concasseur et les icônes de ses modules ; les vingt apparences de la pioche des dieux
  (icônes et modèles 3D) ; le panneau des strates, son modèle 3D, son animation et son écran (les
  bandes des strates et le ciel de sa carte, le liseré entre deux bandes, la pointe de l'étiquette
  rouge, la flèche, la coche, le cadenas et les chaînes) ; le coffre secret, son modèle 3D et son animation, et les formes de la
  boussole de salle ; la lueur de « strate débloquée » et le vignettage de la descente ; l'éclair du
  Filon riche ; les objets et les armures portées en 3D ; les bruits d'ambiance des strates ; la
  flèche de la jauge de profondeur, les ornements de la découverte d'une strate, la tête de mort et
  les braises de l'écran de mort ; le balayage, le délavage de la mort, l'onde du mur qui cède et
  l'ambiance des strates (rayons de lumière, brume de chaleur, reflets de l'eau, halo), son shader
  réécrit pour la 26.2) : le jar JobsReborn 1.111.1, de Paladium Games. Les icônes du concasseur, du broyeur, du panneau et
  du coffre secret sont rendues depuis leurs modèles ; les portraits des créatures de l'écran des
  strates, depuis les modèles des monstres de donjon du PalaRPG ; seules les couches plates des armures (le
  rendu de secours) restent celles du PalaMod, recolorées.
- **Les Landes** : les biomes de *Biomes O' Plenty* et *TerraBlender* (Glitchfiend), installés à
  part sur le serveur et le client ; rien n'en est copié.
- **Le village du spawn** : la carte *Gendry's Tavern – Medieval Village*, de TryzzMC (CurseForge,
  projet 1378520, « All Rights Reserved »). Elle n'est ni dans ce dépôt ni dans le jar : chaque
  serveur la télécharge sur CurseForge et la pose dans son monde (`dohy_spawn_map/`), le mod la
  recopie en île au spawn.

## État

Doc et data terminés. Aucun code écrit — voir [`PROGRESS.md`](PROGRESS.md).
