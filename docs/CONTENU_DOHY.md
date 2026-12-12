# Contenu propre à DoHy

Ce qui ne vient pas de Paladium. Le contenu repris de PalaMod vit sous l'espace de noms `palamod`
pour que son pack de textures s'applique (`docs/PALAMOD.md`) ; ce qui est décrit ici vit sous
`dohy`, a son propre onglet créatif, et **ses textures sont dessinées par
`tools/dohy_assets.py`** — rien n'est copié d'un autre mod.

## Serveur de trading (`dohy:trading_server`)

Inspiré des serveurs de trading de **NationsGlory**, où la compétence d'ingénieur consiste entre
autres à en installer un. Ici : une machine posée qui transforme de l'énergie en argent.

### Ce qu'elle fait

- **Sous tension, elle produit 9 000 $ par heure**, par tick, sans arrondi perdu. L'argent
  s'accumule dans sa caisse ; un clic sur la carte « Caisse » de son écran l'encaisse.
- **Caisse pleine (8 h de production, 72 000 $), elle s'arrête** : un revenu passif qui demande
  quand même de passer.
- **Quatre serveurs tournent à la fois par joueur.** Les suivants attendent (« En attente ») et
  prennent la place d'un serveur cassé ou déchargé. Le compte se fait sur les machines en mémoire :
  un serveur dans un chunk déchargé ne produit pas et ne prend pas de place.
- **Elle appartient à qui la pose.** Seul le propriétaire encaisse. Cassée, elle lui rend sa caisse.
- Ses voyants s'allument quand elle produit (état de bloc `lit`, lumière 7).

### Compatibilité NTM NEXT

DoHy ne dépend pas de NTM NEXT et n'appelle rien de son code. La compatibilité passe par deux
standards que NTM NEXT lit lui-même.

| | Comment | Vérifié |
|---|---|---|
| **Énergie** | Le bloc expose la capacité d'énergie de NeoForge (`Capabilities.Energy.BLOCK`, en FE), en réception seule, sur toutes ses faces. Les câbles de NTM NEXT cherchent cette capacité sur leurs voisins et y poussent leur courant en convertissant **5 HE en 1 FE** (`EnergyConversion`, `he_ratio` 5 / `fe_ratio` 1). Le serveur tire donc **250 HE par tick**. | La capacité, en jeu, par les mêmes appels qu'un câble (insertion en transaction, simulation annulée, extraction refusée). **Pas avec un câble NTM réel** : la machine de test n'a pas NTM. |
| **Recette** | `data/dohy/recipe/assembly_machine/ass.dohy_trading_server.json`, de type `hbm:assembly_machine` : 8 plaques d'acier (`#c:plates/steel`), 4 circuits avancés, 2 écrans cathodiques, 1 moteur, 4 lingots de paladium ; 600 ticks, 500 HE par tick. Elle porte la condition `neoforge:mod_loaded` `hbm`. | Le format, sur les 707 recettes d'assemblage de NTM NEXT et son codec (`GenericRecipe`). Sans NTM, la recette est bien ignorée sans erreur. **Pas dans la machine d'assemblage elle-même.** |

Sans NTM NEXT, une recette d'établi prend le relais (blocs de fer, bloc de redstone, diamants,
lingot de paladium, bloc d'or) ; il faut alors un autre mod qui fournit du FE pour l'alimenter.

### Code et réglages

- `tech/DoHyTech` (enregistrement, capacité), `TradingServerBlock`, `TradingServerBlockEntity`,
  `TradingServerMenu`, `TradingServerConfig`.
- `data/trading_server.json` : `income_per_hour`, `energy_per_tick`, `energy_capacity`,
  `energy_max_input`, `buffer_hours`, `max_per_player`.
- Le tag `minecraft:mineable/pickaxe` est écrit par `tools/palamod_assets.py`, qui y inscrit
  aussi les blocs d'ici.

## Agriculture (onglet « DoHy — agriculture »)

Reprise de la filière agricole de **NationsGlory** (wiki, catégorie « Agriculture ») : des
céréales, des OGM à chercher, un moulin, une machine à pain, des pains à effets, un élevage à
nourrir. Le tracteur et le silo n'en font pas partie (le shop tient lieu de silo). Réglages :
`data/agriculture.json` ; chiffres : `docs/BALANCE.md` § 6 sexdecies.

### Les dix céréales

Neuf sous `dohy`, plus le blé de Minecraft. Chacune a sa culture (huit stades), sa semence, son
grain, sa farine.

| Climat | Céréales | Où on trouve les semences |
|---|---|---|
| Tempéré (température de biome de 0,4 à 0,9 : plaines, forêts, marais) | maïs, orge | l'herbe de ces biomes |
| Froid (sous 0,4 : taïga, toundra, sommets) | avoine, seigle | l'herbe de ces biomes |
| Chaud (0,9 et plus : jungle, savane, désert) | tournesol, soja | l'herbe de ces biomes |
| Partout | blé | comme d'habitude |
| Partout | **fonio, sorgho, kamut** (OGM) | la machine à OGM, nulle part ailleurs |

- NationsGlory réserve six céréales à des continents ; ici le **climat du biome** en tient lieu.
  Il se lit sur la température de base du biome : un biome de mod se range tout seul.
- **Hors de son climat, une semence refuse d'être plantée** et le dit dans la barre d'action
  (« Maïs : ne pousse qu'en climat tempéré (ici : froid) »). Une culture posée autrement ne
  pousse pas et la poudre d'os n'y fait rien.
- Une herbe cassée a 4 % de chance de lâcher une semence d'une céréale **du climat où elle
  pousse**.
- Une céréale naturelle mûre rend 1 à 2 grains et ses semences, comme le blé.
- **Un OGM mûr rend 2 à 4 grains et aucune semence.** Arraché avant maturité, il rend sa semence.
  Il pousse plus lentement (60 % des ticks de croissance).

### La machine à OGM : une recherche

Un OGM ne se trouve pas, il se cherche (Fermier niveau 20).

- La recette d'une souche est **secrète** : 9 objets différents parmi 26 (bambou, canne à sucre,
  cactus, œuf, sucre…), chacun en quantité précise de 1 à 16. Elle se tire de la graine du monde,
  du joueur et de la souche : rien n'est stocké, et elle n'est écrite nulle part.
- L'écran de la machine compose : on ajoute un ingrédient d'un clic, **clic gauche un de plus,
  clic droit un de moins**. « Lancer l'essai » puise dans l'inventaire.
- **Un essai consomme toute la composition, juste ou fausse.**
- Raté, il dit **quelle part de la composition est dans la recette** et donne **un indice** sur la
  première erreur : la devinette d'un ingrédient qui manque (« Un roseau qui ne pousse qu'au bord
  de l'eau »), ou la fourchette d'une quantité fausse (« il en faut entre 5 et 8 », puis « un peu
  plus » ou « un peu moins » une fois dans la fourchette). Les six derniers verdicts restent dans
  le carnet de l'écran.
- Le métier aide : au niveau 30 un échec dit aussi combien de quantités sont justes, au niveau 60
  il donne deux indices.
- Réussi, il rend **8 graines** et la recette est connue : une carte la recharge d'un clic.
- **Après 2 000 graines fabriquées, la souche mute** : la recette change et la recherche reprend.

Simulée sur 4 000 recettes avec une méthode simple (un intrus en tête pour faire sortir les
devinettes, puis les quantités une à une) : **28 essais en moyenne avec un indice (1 450 objets),
18 avec deux (800 objets)**.

### Les machines électriques

| Bloc | Rôle |
|---|---|
| **Moulin** (`dohy:flour_mill`) | 3 céréales + 120 FE → 1 farine. Clic gauche une farine, clic droit jusqu'à une pile. |
| **Machine à pain** (`dohy:bread_machine`) | la liste des pains ; un clic par fournée, clic droit huit fournées. |
| **Biogénérateur** (`dohy:biogenerator`) | brûle du fourrage (clic avec la céréale ou les graines de chanvre en main, 64 en attente) : 400 FE par grain, 20 FE par tick, poussés vers les machines qui le touchent. |

- **À la main** : un clic sur une recette de l'écran puise dans l'inventaire du joueur et y rend
  le produit, tout de suite. C'est ce travail-là qui donne de l'XP de Fermier (2 par farine, 8 à
  40 par fournée) et le pain en plus du métier.
- **En automate** : le moulin et la machine à pain ont six cases d'entrée et trois de sortie. Un
  **entonnoir dessus ou sur un côté** les remplit, un **entonnoir dessous** les vide ; les tuyaux
  des mods passent par la capacité d'objets de NeoForge, avec les mêmes faces. Tant qu'elle a de
  quoi faire et de l'énergie, la machine travaille seule : une farine en 10 ticks, une fournée en
  40. Elle moud la première farine possible et cuit la première fournée dont tous les ingrédients
  sont là.
- **Une sorte d'objet n'occupe qu'une case d'entrée** (64 au plus) : un entonnoir de farine ne
  peut pas boucher la place de la crème.
- L'écran montre ce que la machine contient (section « Dans la machine ») : « Charger » y dépose
  ce qu'elle accepte depuis le sac, « Tout reprendre » le rend, un clic sur une pile la reprend.
- Le biogénérateur prend aussi ses céréales par entonnoir.
- Cassée, une machine rend ce qu'elle contenait. La réserve d'énergie est de 20 000 FE.
- Ce que l'automate ne fait pas : donner de l'XP, sortir le pain en plus, cuire le pain d'épices.
  Ce qu'il produit compte quand même pour les **contrats** de celui qui l'a posée.
- **Énergie** : la capacité FE de NeoForge, sur toutes les faces, comme le serveur de trading. Le
  moulin et la machine à pain reçoivent, le biogénérateur donne. Un câble de NTM NEXT les alimente
  (5 HE = 1 FE) ; sans autre mod, le biogénérateur posé contre elles suffit.
- **Recettes** : machine d'assemblage de NTM NEXT (6 plaques d'acier, 1 circuit de base, 1 moteur,
  et une meule, un four ou un composteur) sous condition `neoforge:mod_loaded` `hbm` ; recette
  d'établi sous la condition inverse.
- Vérifié sans NTM, comme pour le serveur : la capacité répond comme à un câble, mais ni un câble
  réel ni la machine d'assemblage n'ont été essayés.

### Les pains

Dix pains, un par céréale, plus le pain d'épices. Ils ne sortent que de la machine à pain. La gamme est celle du wiki (nourriture, soin en
demi-cœurs, effets) ; les noms et les recettes sont de DoHy.

| Pain | Fournée | Faim | Effet |
|---|---|---|---|
| Pain de maïs | 4 farines → 4 | 4 | — |
| Pain d'avoine | 4 farines → 4 | 5 | — |
| Pain de seigle | 4 farines → 4 | 6 | — |
| Pain d'orge | 2 farines, 1 sucre | 4 | +1 cœur, Rapidité I et Célérité I 20 s |
| Pain de soja | 2 farines, 1 œuf | 6 | +1,5 cœur, Régénération II 5 s |
| Pain de tournesol | 2 farines, 1 crème | 4 | Vol de vigueur I 1 min |
| Pain du mineur | 2 farines de blé, 1 saindoux, 2 baies lumineuses | 4 | Flair du mineur 5 min |
| Pain d'épices | 2 farines de seigle, 1 rayon de miel, 1 sucre → 2 | 8 | +2 cœurs, Régénération I 10 s, Résistance I 1 min. **Fermier niveau 50, à la main seulement.** |
| Pain de fonio | 2 farines, 1 crème, 1 saindoux | 6 | +2 cœurs, Absorption I et Dernier rempart 30 s |
| Pain de sorgho | 3 farines, 1 crème, 1 saindoux, 1 œuf | 2 | +2 cœurs, Force II, Rapidité II et Absorption I 2 min, Régénération II 30 s, Vol de vigueur II 1 min |
| Pain de kamut | 2 farines, 1 crème, 1 melon scintillant | 4 | lève les effets néfastes, Immunité 2 min |

Quatre effets n'existent pas dans Minecraft (`agri/AgriEffects`) :

- **Vol de vigueur** (le « Power Steal » du wiki) : un coup de mêlée rend en vie 10 % des dégâts
  infligés, par niveau.
- **Dernier rempart** (« Last Stand ») : le coup qui aurait tué laisse un cœur, et l'effet s'en va.
- **Immunité** : aucun effet néfaste ne tient. Sur NationsGlory ce pain guérit la « Contagion »
  d'un missile ; DoHy n'a pas cette maladie, le pain lève donc tous les effets néfastes.
- **Flair du mineur** : une pierre cassée a 15 % de chance de lâcher un minerai (fer, cuivre, or,
  améthyste, titane, paladium, findium, diamant, trixium, du plus courant au plus rare), **au plus
  un toutes les 20 secondes**.

Un Fermier de niveau 40 a 10 % de chance de sortir un pain de plus par fournée.

### L'élevage

Inchangé dans son principe : une **mangeoire** (64 céréales, ou graines de chanvre) et un
**abreuvoir** (4 seaux) à 6 blocs. Toutes les 2 minutes, la mangeoire nourrit jusqu'à 6 bêtes adultes ; chacune mange
**4 céréales** et laisse un produit : la vache de la **crème**, le cochon du **saindoux**, la poule
un œuf. Une tournée coûte une dose d'eau.

### Le tracteur, ses outils, le silo et la pompe

Le fonctionnement suit celui des engins agricoles de NationsGlory (tracteur, charrue, semoir,
épandeur, moissonneuse, silo) tel que le décrit son wiki public ; **le modèle, la texture, les
icônes et le code sont dessinés et écrits pour DoHy** (`tools/tractor_model.py`,
`tools/dohy_assets.py`), rien n'est repris de leurs fichiers.

**Le tracteur** (`dohy:tractor`, Fermier niveau 10 pour le poser et le conduire) est une entité.

- Un clic sur le sol le pose ; un clic dessus fait monter. Il se conduit comme on marche : il
  tourne vers où l'on regarde, avance, recule au ralenti, grimpe un bloc. Environ 8,5 blocs par
  seconde à vide, 5 quand l'outil travaille.
- **Carburant** : un réservoir de 4 000 unités, une unité par bloc parcouru, deux quand l'outil
  travaille. À sec, il ne bouge plus. On fait le plein d'un clic, le carburant en main : un
  **bidon de NTM NEXT** (diesel, essence, pétroil, kérosène, biocarburant, fioul, éthanol — 0,6 à
  1,1 unité par mB), un seau de lave (250), du charbon (250 la pièce), un bloc de charbon, une
  tige de blaze. Ou en le garant à côté d'une pompe.
- **Un outil à la fois**, large de trois blocs, qui agit derrière lui. Clic sur le tracteur,
  l'outil en main, pour l'atteler (l'ancien revient dans le sac). Un outil attelé travaille ; au
  volant, la touche de saut tenue un instant l'arrête et le remet en marche.

| Outil | Ce qu'il fait |
|---|---|
| **Charrue** (`dohy:tractor_plow`) | l'herbe, la terre et les chemins deviennent de la terre labourée ; les herbes hautes sont arrachées. |
| **Semoir** (`dohy:tractor_seeder`) | sème sur la terre labourée libre les semences chargées (1 152 au plus) : blé et les neuf céréales. Par défaut, la première semence chargée qui pousse dans le climat du champ ; l'écran permet d'en imposer une. |
| **Épandeur** (`dohy:tractor_spreader`) | une poudre d'os par pousse, une fois par passage (576 au plus). |
| **Moissonneuse** (`dohy:tractor_harvester`) | coupe le blé et les céréales **mûrs**. Le grain va dans la trémie (2 304), les semences rendues retournent au semoir. |

- **La moisson compte comme une récolte à la main** : elle passe par la casse normale du bloc, au
  nom du conducteur. XP de Fermier, contrats de récolte et collections s'appliquent sans code à
  part.
- **L'écran** (accroupi + clic, ou la touche d'inventaire au volant) : le réservoir, l'outil
  (l'atteler, le dételer, l'arrêter), charger les semences et l'engrais du sac, choisir la
  semence, reprendre une pile de la trémie.
- **Accroupi + coup** le démonte : il rend le tracteur (qui garde son carburant), l'outil, les
  semences, l'engrais et la récolte. Rien d'autre ne l'abîme. Ses roues ne piétinent pas la terre
  labourée.

**Le silo** (`dohy:silo`) stocke 16 384 céréales, toutes sortes confondues (blé et les neuf
d'ici).

- Un tracteur qui passe à moins de 4 blocs **y vide sa trémie tout seul**.
- Un clic avec une céréale en main la dépose ; un clic ouvre l'écran : le stock, « Tout déposer »,
  un clic pour prendre une pile, un clic droit pour **acheter un lot de 16** au prix de la boutique
  (cours de l'heure et remises compris), versé directement dans le silo.
- **Automatisation** : entonnoir, convoyeur ou tuyau d'objets dessus ou sur un côté pour entrer,
  dessous pour sortir — la même règle que le moulin, par la capacité d'objets de NeoForge. Un
  entonnoir sous le silo alimente donc un moulin ou un biogénérateur.
- Cassé, il rend tout son grain.

**La pompe à carburant** (`dohy:fuel_pump`) a une cuve de 16 000 mB qui n'accepte que les
carburants de la table.

- Elle fait le plein de tout tracteur garé à moins de 3 blocs, à 40 mB par tick.
- On la remplit à la main (bidon, seau) ou **par un tuyau de fluide** : sa cuve est offerte à la
  capacité de fluide de NeoForge sur toutes ses faces, celle que cherchent les tuyaux de NTM NEXT.
- Un clic à main nue dit ce qu'elle contient.

**Compatibilité NTM NEXT**, en résumé : les carburants sont ses fluides (`hbm:diesel`,
`hbm:gasoline`…), lus par la capacité de fluide des objets (ses bidons) et des blocs (ses
tuyaux) ; le silo parle à ses convoyeurs par la capacité d'objets ; les sept recettes passent par
sa machine d'assemblage (plaques d'acier, moteurs, circuit) sous condition `neoforge:mod_loaded`
`hbm`, avec une recette d'établi sous la condition inverse. Sans NTM NEXT, tout marche au charbon
et à la lave.

Réglages : bloc `farming` et `tractor_level` de `data/agriculture.json` (réservoir, consommation,
vitesses, capacités, portées, table des carburants).

### Les grandes machines, à la manière de Create (2026-11-24)

Demandé le 2026-11-24 (« pour l'agriculture (silo, moulin...) remplace les modèles par des plus
gros blocs genre 3x3x5 avec des modèles 3D dans le thème de Create »). Six machines de la ferme
quittent leur bloc pour une vraie construction :

| Machine | Taille (l × p × h) | Ce qu'on voit | Ce qui tourne |
|---|---|---|---|
| Silo | 3 × 3 × 5 | tour de tôle ondulée cerclée de laiton, toit de cuivre à gradins, échelle, goulotte de remplissage, trappe de visite | la girouette d'aération, toujours |
| Moulin | 3 × 3 × 4 | socle d'andésite, meule dormante, bâti de poutres, trémie à grain, moteur de laiton, sacs de farine | la meule, l'arbre et le grand engrenage, quand il travaille |
| Machine à pain | 3 × 3 × 4 | four de briques à voûte, gueule cerclée de laiton, cheminée de cuivre, thermomètre, miches | la roue du pétrin ; la gueule rougeoie quand il cuit |
| Biogénérateur | 3 × 3 × 3 | cuve de digestion en cuivre, trémie à fourrage, conduite de gaz, groupe électrogène et manomètre | le volant, quand il produit |
| Machine à OGM | 3 × 3 × 3 | cuve vitrée de bouillon vert sous un portique, malaxeur, pupitre, éprouvettes | le fouet, toujours |
| Pompe à carburant | 2 × 2 × 3 | cuve de cuivre à hublot, colonne de pompe et son compteur, tuyau et pistolet | — |

- **Une commande et des parties** : le bloc posé reste la machine (son entité, son inventaire, ses
  réglages, son propriétaire). Il se déploie (`formed=true`) et chaque autre case reçoit un bloc de
  partie (`dohy:<machine>_part`) qui renvoie à la commande les clics, les capacités (objets,
  énergie, fluide : entonnoirs, tuyaux et câbles de NTM ou de Create se branchent n'importe où sur
  la machine) et l'objet de la pioche du créatif. Casser une partie casse la machine : elle tombe
  en objet depuis sa commande, son contenu avec ; une partie retirée autrement (explosion) aussi.
- **La place** : une machine ne se pose que si toutes ses cases sont libres (air, herbe, neige…),
  sinon la pose est refusée et le joueur lit la taille qu'il lui faut. Le bloc posé est le centre
  du socle (un coin pour la pompe) ; la machine regarde le joueur qui la pose.
- **Les machines déjà posées** (un seul bloc) gardent leur petit modèle et marchent comme avant ;
  un clic les déploie dès que la place autour est libre.
- **Le biogénérateur** pousse son énergie depuis toute sa construction : ses voisins sont ceux de
  toutes ses cases (pas ses propres parties, qui le renverraient à lui-même), et une machine qui le
  touche par plusieurs cases n'est servie qu'une fois.
- **Le dessin** est propre au mod, dans l'esprit de Create : pierre d'andésite cerclée de bois,
  laiton, cuivre, tôle galvanisée, planches, engrenages ; rien n'est copié de Create.
  `tools/agri_machine_assets.py` dessine les textures, découpe les modèles case par case (faces
  intérieures retirées, textures calées sur la grille des blocs), écrit les états, les miniatures
  d'objet (la machine entière en petit), les pièces mobiles (modèle d'entité rendu par
  `BigMachineRenderer`) et le Java des formes (`BigMachineShapes`, `BigMachineGeometry`) ;
  `--check` en CI, `--preview DOSSIER` pour des aperçus.
- Code : `agri/machine/BigMachine` (tailles, repère, pose et retrait des parties),
  `BigMachinePartBlock`, `BigMachines` (ce que font les commandes),
  `client/agri/machine/BigMachineRenderer`.

### Le chanvre de NTM NEXT (2026-11-23)

Demandé le 2026-11-23 (« trouve une utilité au chanvre du mod ntm next »). Dans NTM NEXT, le
chanvre (`hbm:plant_flower_weed`, « Hemp ») est une fleur qui grandit seule en **chanvre haut**
(`hbm:plant_tall_weed`) ; casser sa couronne rend une fleur et la plante redevient fleur, qui
repousse. Il n'en sortait que de la ficelle (une fleur, trois ficelles), de la corde, de la
biomasse et de l'éthanol au liquéfacteur — et, sur la carte de la Terre générée d'avance, il
n'en pousse nulle part. DoHy en fait une **culture de chanvre à fibre**, sans rapport avec le
cannabis des affaires illégales : il ne donne aucune herbe.

- **Le trouver** : une herbe cassée hors climat froid lâche une fleur de chanvre une fois sur
  cent quand elle n'a pas lâché de semence de céréale ; le shop vend la fleur (5 $, achat 20 $).
- **Le cultiver** : la fleur se plante sur l'herbe, la terre, le podzol ou la terre labourée,
  avec de l'air au-dessus ; elle grandit en une dizaine de minutes (plus vite à l'engrais). Une
  **couronne cassée à la main** rend, en plus de la fleur de NTM, **2 à 4 fibres**, **1 ou 2
  graines** et **6 XP de Fermier**. Casser le pied avec la couronne rend une fleur de plus mais
  ne compte qu'une récolte : le bonus suit la couronne, jamais le pied. L'eau et les pistons ne
  rendent que la fleur.
- **Ce qu'on en fait** :

| Objet | D'où | Usages |
|---|---|---|
| Fibre de chanvre (`dohy:hemp_fiber`) | la couronne | 1 → 1 ficelle ; 3 en colonne → 4 cordes de NTM (si NTM NEXT est là) ; 4 en carré → 1 toile ; compost |
| Graines de chanvre (`dohy:hemp_seeds`) | la couronne | **fourrage** (tag `dohy:fodder`) : la mangeoire et le biogénérateur les prennent comme une céréale ; nourriture des poules et des perroquets ; compost ; tag `c:seeds` |
| Toile de chanvre (`dohy:hemp_canvas`) | 4 fibres | 1 → 3 papiers ; 8 bâtons autour → un tableau |

- **Au shop**, rayon Agriculture, au cours de l'heure : fibre 5 $, graines 6 $ (vente seule :
  achetées, elles nourriraient une vache qui rend plus que leur prix), toile 20 $, fleur 5 $.
  Calcul dans `BALANCE.md` § 6 untrigesies.
- **Les noms français** du chanvre et de la corde de NTM NEXT, que son `fr_fr` n'a pas, sont
  dans `assets/hbm/lang/fr_fr.json` du mod (« Chanvre », « Corde »).
- **Le silo et la trémie du tracteur** ne gardent que les céréales : le tag `dohy:cereals` reste
  celui des grains, le nouveau `dohy:fodder` (céréales et graines de chanvre) sert à la mangeoire
  et au biogénérateur.
- Réglages : bloc `hemp` de `data/agriculture.json` (chance dans l'herbe, fibres, graines, XP).
- Code : `agri/Hemp.java` ; icônes par `tools/hemp_assets.py`.

### Contrats et commandes

- Un nouveau type de contrat, **`PRODUCE`** : produire à une machine. Sa cible est l'objet produit
  ou son tag (`#dohy:flours`, `#dohy:breads`). Il avance à la main comme en automate.
- Contrats du jour : « Récolter des céréales mûres » (300), « Moudre de la farine » (120),
  « Cuire des pains » (60). Contrat de la semaine : « Grande fournée » (600 pains).
- **Commande de trixium** : dix commandes de plus (maïs, avoine, tournesol, farine de blé, pains
  de maïs, de seigle, d'orge, de soja, crème, saindoux), soit 52. Toutes s'achètent au shop.

### En vente, au cours de l'heure

Les grains, les farines, les pains, la crème et le saindoux sont au shop, onglet
**« Agriculture »**. Leur prix **change chaque heure réelle**, objet par objet : un facteur entre
0,7 et 1,4, le même à la vente et à l'achat (`economy/market/HourlyCourse`, bloc `course` de
`data/economy.json`). La fiche du shop l'affiche (« COURS DE L'HEURE +18 % · CHANGE DANS 23 MIN »),
`/worth` aussi. Les grains et farines d'OGM ne s'achètent pas ; les semences ne sont pas au shop.

### Code

- `agri/` : `Cereal`, `Climate`, `AgriCropBlock`, `SeedItem` ; `GmoResearch`, `GmoMachineMenu`,
  `AgriData` (le carnet, attaché au joueur) ; `AgriMachineBlock`, `AgriMachineBlockEntity`,
  `MillMenu`, `BreadMachineMenu`, `AgriProduction` (contrats) ; `Bread`, `BreadItem`,
  `AgriEffects` ; `FeederBlock`,
  `FeederBlockEntity` ; `AgriEvents` (herbe, flair du mineur) ; `AgriConfig` ; `Hemp` (le
  chanvre de NTM NEXT).
- Le tracteur : `Tractor` (l'entité), `TractorTool`, `TractorToolItem`, `TractorItem`,
  `TractorFuel`, `TractorMenu`, `TractorEvents` ; `SiloBlock`, `SiloBlockEntity`, `SiloMenu` ;
  `FuelPumpBlock`, `FuelPumpBlockEntity` ; côté client `client/agri/` (`TractorGeometry` est
  écrit par `tools/tractor_model.py`).
- `tools/dohy_assets.py` dessine tout ; `tools/check_agri_prices.py` (CI) vérifie qu'aucune
  recette ne devient rentable en achetant ses ingrédients au cours le plus bas.

## La Terre (une carte du monde réel)

DoHy sait jouer sur une carte de la Terre faite d'avance (une carte WorldPainter, par exemple) :
il dit dans quel pays on se trouve, lâche le joueur au hasard sur une terre, et pose les minerais
là où le monde réel les exploite. **Rien de cela n'existe dans un monde ordinaire** : c'est un
datapack, posé dans la sauvegarde de la carte, qui l'allume.

### Le datapack d'une carte

Il remplace `data/dohy/earth/earth.json` (livré éteint par le mod) par le **calage** de sa carte
et fournit la grille des pays :

- `projection` (`miller` ou `equirectangular`), `blocks_per_degree`, `origin_x` (le x du méridien de
  Greenwich), `equator_z` (le z de l'équateur) ;
- `grid` : un fichier binaire compressé, une case pour quelques blocs, deux octets par case (le
  numéro du pays ; le bit de poids fort marque des eaux côtières) ;
- `countries` : numéro, code à trois lettres, nom, teinte de carte.

Le datapack de la carte **Earth24k** est sur la branche `datapack-terre` du dépôt. Calage mesuré
sur la carte elle-même : projection de Miller, 68,6755 blocs par degré, Greenwich en x = 1,33,
équateur en z = 700,35 — 99 % de concordance avec les côtes de Natural Earth (hors Antarctique).
La grille des 256 pays et territoires vient de Natural Earth (domaine public), une case pour
8 blocs.

### Ce que ça change en jeu

- **Le pays.** Une fois par seconde, le mod regarde où est le joueur. Au passage d'une frontière,
  un titre s'affiche (« Allemagne — Aux mains d'Arcanum », la nation qui le tient) avec une
  ligne dans le chat (« … Tu quittes : France. ») ; en haute mer, « Eaux internationales ». Un pays ne s'annonce qu'après deux relevés de suite : longer une
  frontière ne fait pas clignoter l'écran. Les eaux à moins de 32 blocs d'une côte sont celles du
  pays ; au sud du 60ᵉ parallèle, tout est l'Antarctique.
- **Le saut.** Au spawn, derrière la plateforme d'arrivée, une dalle porte **la carte du monde**
  en blocs (un pixel pour 232 blocs de la carte, chaque pays d'une des sept teintes d'une carte
  politique). On y marche : la barre d'action dit le pays qu'on a sous les pieds. Un **puits** y
  est ouvert dans l'Atlantique : qui y saute est lâché 96 blocs au-dessus d'une terre tirée au
  hasard — la même chance pour chaque parcelle de terre du globe — et descend en chute lente ; la
  réception ne blesse pas. Le point est vérifié avant le saut : jamais sur l'eau.
- **Les ressources** (`data/dohy/earth/deposits.json`, écrit par `tools/earth_deposits.py`) ;
  refonte du 2026-11-13 : **plus rien n'est semé partout**.
  - **Le nettoyage.** La carte Earth24k portait déjà, posés par WorldPainter, du fer, de l'or, du
    diamant, du charbon et surtout du quartz du Nether (50 à 70 par chunk) à peu près partout.
    À sa première visite, chaque chunk en est vidé, avec tout ce que le jeu ou les mods y auraient
    encore posé (la liste `clear` : les minerais du jeu, de NTM NEXT, de Create, le pétrole) ;
    chaque minerai prend la roche d'un voisin du même chunk. Puis viennent les gisements géants,
    puis les filons.
  - **Filons par pays** (34 ressources). Le charbon, le fer et le cuivre ne sont plus que dans les
    pays qui les exploitent ou les ont exploités — les vieux bassins d'Europe compris (France,
    Belgique, Allemagne, Royaume-Uni, Espagne…) ; le quartz du Nether au Brésil, aux États-Unis, à
    Madagascar, en Inde, en Chine, en Russie, en Norvège et en Allemagne. Les autres ressources
    gardent leurs pays et **60 % de leurs filons** : les gisements géants prennent le relais.
  - **245 gisements géants** (`bodies`), de vraies mines et de vrais champs, posés à leur place
    (latitude et longitude du site réel, à quelques kilomètres près), chacun sur plusieurs chunks :
    - **Mines** : un ellipsoïde bosselé de 22, 16 ou 11 blocs de rayon selon le rang mondial
      (12, 9 ou 7 de haut), allongé et tourné quand le gisement l'est (Kiruna, le Witwatersrand,
      le bassin de Bowen). Densité selon la ressource : 40 % de charbon, 35 % de fer, 30 % de
      cuivre, 10 % d'or, 12 % d'uranium… ; au cœur, un tiers de plus, et des blocs de minerai brut
      (fer, cuivre, or). Certaines mêlent des minerais : Olympic Dam (cuivre, uranium, or),
      Kolwezi (cuivre, cobalt), Mount Isa (cuivre, plomb, zinc), Grasberg (cuivre, or)… Sous la
      surface : le centre à 24 blocs de haut pour le fer et le cuivre, plus bas pour l'or et
      l'uranium, et jamais à moins de quatre blocs du sol ; la bauxite, le salpêtre et le lignite
      à fleur de sol, comme dans leurs mines à ciel ouvert.
    - **Diamant** : des **cheminées de kimberlite** (tuf semé de 2,5 % de diamant), de 8, 6 ou
      5 blocs de rayon, plus larges en haut, du fond du monde jusqu'à six blocs sous la surface :
      Jwaneng, Orapa, Mir, Oudatchny, Argyle, Kimberley, Catoca, Ekati, Mbuji-Mayi, Venetia.
    - **Pétrole et gaz** : des **nappes** de pétrole de NTM NEXT (85 %), minces (six blocs) et
      larges, à 10 blocs de haut ou sous le fond de la mer : Ghawar (12 × 75 blocs, du nord au
      sud), Burgan, Safaniya, Rumaila, Kirkouk, South Pars, Samotlor, Ourengoï, Tengiz, Kashagan,
      le bassin permien, Prudhoe Bay, le golfe du Mexique, Cantarell, la ceinture de l'Orénoque,
      Maracaibo, Brent, Forties, Troll, Groningue, Hassi Messaoud, le delta du Niger, Daqing, le
      pré-sal de Santos… (47 champs). Le derrick de NTM en tire pétrole et gaz. Les **sables
      bitumineux de l'Athabasca** sont une couche de sable bitumineux de NTM de 2 à 14 blocs
      sous la surface.
    - **Create Diesel Generators** : les chunks d'un champ ont du pétrole pour sa pompe, 4 à
      9 millions de mB par point de richesse du bord au centre ; Ghawar et South Pars ont un cœur
      inépuisable (plus de 10 millions). Ailleurs, le datapack lui retire le pétrole au hasard.
      Même classe et même fichier (`createdieselgenerators/oil_chunks.dat` de l'Overworld) avec la
      version Adapted et avec le port de Create Fly (voir « Create Fly à la place de Create:
      Adapted » plus bas).
    - **Quartz** : quatre mines de quartz du Nether (Spruce Pine, Diamantina, Hot Springs,
      Madagascar), avec des **géodes de quartz d'AE2** (une coque de quartz certus semée de 12 %
      de quartz bourgeonnant, creuse) : 6, 4 ou 2 selon le rang.
    - Leur forme ne dépend que de leur nom : chaque chunk en pose sa part quand il arrive, et rien
      n'est lu hors de ce chunk. Aucun ne déborde sur un autre ; chacun tombe dans son pays sur la
      grille de la carte (vérifié par le script, `earth_deposits.py countries.json grille.npy`).
  - **Les trouver** : `/gisements [ressource]` donne les six plus proches, leur pays, leur
    direction et leur distance (« Kiruna, fer (Suède) : 412 blocs au nord ») ; au passage d'une
    frontière, le chat dit les ressources du pays (« Ressources : charbon, fer ; gisements géants :
    Bassin lorrain (fer), Bassin du Nord (charbon). »).
  - Tout est posé **à l'arrivée du chunk**, pas à sa génération : une carte faite d'avance a déjà
    ses chunks sur le disque. Chaque chunk servi en garde deux marques (`earth_ground` pour le
    nettoyage et les gisements géants, `earth_deposits` pour les filons) ; un chunk visité avant
    la refonte est repris une fois en entier. Les blocs sont écrits dans les sections du chunk
    (un minerai qui remplace de la roche ne change ni la lumière ni les hauteurs) : un millième de
    seconde par chunk, et 15 ms au plus de service par tick. Un minerai d'un mod absent est ignoré.
- **Ce que le datapack retire.** Sur la carte, tous les minerais du jeu (charbon, fer, cuivre, or,
  redstone, diamant, lapis, émeraude) ne sont plus générés (`neoforge:remove_features`), ni le
  zinc de Create: Adapted ; les minerais d'overworld de NTM NEXT sont coupés par son propre
  interrupteur (`hbm/world_config/worldgen.json`) ; le pétrole au hasard du Create Diesel
  Generators aussi (`deny_oil_biomes`). Tout vient des filons, des gisements géants et de la
  dimension du Mineur. **Create Fly** ajoute son zinc et ses pierres striées en code à tous les
  biomes de l'Overworld, hors de portée du datapack : son zinc est effacé au premier passage par
  le nettoyage (liste `clear`), comme les autres minerais ; ses pierres striées restent, comme
  avec Create: Adapted.

### Les zones irradiées : Tchernobyl et Fukushima

Deux zones d'exclusion, données par leur latitude et leur longitude (`data/dohy/earth/sites.json`,
écrit par `tools/earth_deposits.py`) : elles valent pour toute carte calée sur le globe.

| Zone | Rayon | Cœur | Radiation (NTM NEXT) |
|---|---|---|---|
| Tchernobyl | 40 blocs | 12 blocs | 0,5 RAD/s dans la zone, 4 RAD/s au cœur ; ×4 et ×2 sous la pluie |
| Fukushima | 28 blocs | 8 blocs | idem |

- **La radiation est celle de NTM NEXT**, pas du code de DoHy : à leur arrivée, les chunks de la
  zone prennent deux biomes à DoHy (`dohy:exclusion_zone`, `dohy:exclusion_core` : herbe jaunie,
  « forêt rousse » au cœur), et NTM NEXT irradie ces biomes par ses propres données
  (`data/dohy/hbm/biome_radiation/`). Ses combinaisons, son RadAway et son compteur Geiger
  marchent donc comme partout. 4 RAD/s au cœur, c'est la mort en un peu plus de quatre minutes
  sans protection ; la zone, une demi-heure. Les biomes ne changent que sur les terres : la mer
  garde le sien.
- **Au cœur**, la terre, les arbres, les feuilles et les plantes deviennent ceux, morts, de NTM
  NEXT. **Au site du réacteur**, une enceinte de béton éventrée autour d'un tas de corium et de
  gravats de corium (les blocs de NTM NEXT : les tenir en main irradie), et une étiquette.
- **Les minerais rares** : ceux d'un cratère de Sellafield, qu'on ne trouve nulle part ailleurs sur
  la Terre — schrabidium, radgem, uranium brûlé, diamant et émeraude de Sellafield (gisements à
  champ `sites`).
- **Un message** à l'entrée : « Tchernobyl — Zone d'exclusion : radiation, combinaison
  conseillée ».
- Sans NTM NEXT, la zone n'est qu'un décor (les biomes et le message) : ni radiation, ni corium,
  ni minerais de Sellafield.

### Les bases de lancement

Baïkonour, Cap Canaveral, Kourou (Centre spatial guyanais) et Jiuquan, 48 blocs de rayon chacune.

- **Les pas de tir des fusées ne se posent que là** : pas de tir de fusée, fusée de transport,
  lanceur de station orbitale et lanceur Dyson de NTM NEXT: Space (`launch_blocks`). Ailleurs sur
  la carte, la pose est refusée — l'objet reste au joueur — avec la base la plus proche, sa
  distance et sa direction. Sur la Lune ou Mars, rien ne change.
- Au centre de chaque base, une **aire de lancement** : un chunk à plat, en béton, cerclé de jaune,
  dégagé au-dessus, et le nom de la base. On s'y installe : il faut y construire l'usine à fusées.
- Un message à l'entrée : « Baïkonour — Base de lancement : les fusées décollent d'ici ».

**Les centres.** Une carte de la Terre met 1,6 km dans un bloc : un chunk fait 25 km, et la
centrale de Tchernobyl tombe dans le chunk de la Pripiat, Cap Canaveral et Fukushima dans la mer.
Chaque lieu est donc centré sur le chunk sec le plus proche, dans le bon pays, sur la carte
Earth24k (37 km au plus du lieu réel). Les zones sont à l'échelle du jeu : celle de Tchernobyl
réelle ferait 19 blocs de rayon.

### Les pays à prendre

L'esprit de NationsGlory sur une partie solo : ta faction prend des pays entiers de la grille, un
par un, aux **nations rivales** que le jeu fait vivre.

- **Les nations rivales** sont les douze factions fictives des events (Les Corbeaux, Nordheim,
  Arcanum…). Elles se partagent le monde **par régions** : chaque pays est rattaché à la nation
  la plus proche de son cœur, après un regroupement des pays sur le globe (k-moyennes, chaque pays
  pesant la racine de sa taille), tiré de la graine du monde. Sur la carte Earth24k et la graine de
  l'essai : Arcanum tient l'Europe et la Scandinavie (49 pays), Kraken le Canada et les
  États-Unis, Nordheim la Russie et l'Asie centrale, Basilic la Chine, l'Inde et le Japon… Rien de
  ce partage n'est sauvegardé : seuls les pays pris par des joueurs le sont.
- **La capitale.** Dans un de tes claims, sur la carte, `/f pays capitale` (ou la carte de
  l'écran). Son pays devient ta **première cible**. Tant que tu ne tiens aucun pays, elle se
  déplace où tu veux ; ensuite, seulement dans un pays que tu tiens. Elle est marquée en rouge sur
  la carte du monde du spawn.
- **Viser un pays** (`/f pays viser`, ici ou par son nom, ou l'écran) : d'abord celui de ta
  capitale ; ensuite un **voisin** de tes terres — un pays dont la terre est à 300 blocs environ
  d'un pays que tu tiens. La France tient l'outre-mer : la tenir ouvre aussi les Antilles, la
  Guyane, l'océan Indien. Une île sans voisin (les Bermudes, Sainte-Hélène…) se vise de partout.
  Un pays à la fois ; changer de cible ne perd rien.
- **Le prendre, aux events de faction.** Au prochain event (Boss, Egg Hunt, Totem, KOTH), la
  nation qui tient ta cible est **de la partie**, parmi les trois factions rivales. Si tu finis
  **devant elle**, l'ELO que tu gagnes à cet event compte en **points de conquête** sur ce pays.
  Derrière elle, rien ne bouge. Le pays tombe quand ses points sont réunis : titre, annonce dans
  le chat, et il passe à ta faction.
- **Le prix d'un pays** dépend de sa terre sur la grille : de 200 points pour le Vatican à 3 200
  pour la France et 22 000 pour la Russie (chiffrage : `docs/BALANCE.md` § 6 novodecies).
- **L'acheter** (2026-12-12) : plutôt que d'attendre les events, la **banque de faction** paie
  **1 000 $ par point** de conquête qui manque encore — sur la grille Earth24k, le Vatican
  200 000 $, la France 3 200 000 $, la Russie 22 000 000 $ ; sur celle du datapack de la Terre
  du dépôt (l'essai en CI), la France vaut 5 100 points, donc 5 100 000 $, Andorre 400 000 $,
  Jersey 300 000 $. Les points déjà gagnés sur ce pays sont déduits (227 points sur une France à
  3 200 : 2 973 000 $). Les mêmes pays que pour la conquête : celui de la
  capitale d'abord, puis les voisins de tes terres et les îles sans voisin ; jamais le pays d'un
  joueur. Le pays passe à ta faction comme s'il était tombé (un claim de plus, la cible levée,
  titre et annonce dans le chat : « France : … l'achète à Arcanum pour 3 200 000 $ »), sans grief
  de la nation, qui l'a vendu ; ses voisins s'achètent aussitôt, donc plusieurs d'affilée.
  Pendant un assaut, la banque est sous scellés. Écran : section « ACHETER » de l'onglet Pays
  (les mêmes douze voisins, leur prix en dollars, une confirmation, grisés s'il manque de
  l'argent) et le solde de la banque en tête ; `/f pays acheter [pays]` (ici, ou par son nom).
- **Ce que donne un pays** : **un claim de plus** par pays tenu, et dans la notation de la semaine,
  chaque pays compte pour quatre claims du territoire. Les pays tenus sont **en or** sur la carte
  du monde du spawn.
- **Les frontières** disent qui tient le pays : « France — Aux mains d'Arcanum · ta cible (227 /
  3 200) », « France — Aux mains de ta faction ». Sur la carte du spawn, la barre d'action aussi.
- **Rendre un pays** : `/f pays abandonner <pays>`, ou deux clics dans l'écran ; il retourne à la
  nation de sa région, et la capitale part avec s'il la portait. Dissoudre la faction rend tous
  ses pays.
- **Entre joueurs** (sur un serveur) : un pays tenu par la faction d'un joueur ne se vise pas — pas
  de guerre entre joueurs, comme pour les raids.
- **Écran** : carte « Pays » sur la page de faction (avec une carte du monde de la Terre) : ta
  nation (capitale, pays tenus, cible et ses points), le pays sous tes pieds, les douze voisins les
  plus proches avec leur prix, et ce que tient chaque nation rivale. Commandes : `/f pays`,
  `capitale`, `viser [pays]`, `acheter [pays]`, `renoncer`, `abandonner <pays>`, `liste` ; pour
  les opérateurs,
  `donner <pays>`.

### Les capitales

Ta faction pose **sa** capitale dans un de ses claims (voir plus haut) ; elle est en rouge sur la
carte du monde du spawn. Les **villes des capitales réelles** (215 villes agrandies, onze sur le
plan de la vraie ville, ajoutées le 2026-11-13) ont été **retirées le jour même**, à la demande du
joueur : plus aucune ne se construit. Celles déjà posées dans un monde y restent telles quelles,
avec leurs hologrammes ; leurs deux marques de sauvegarde (`earth_city`, `earth_cities`) sont lues
sans erreur puis effacées à la sauvegarde suivante.

### L'atlas (2026-11-13)

Une carte faite maison, à la place de Xaero ou de JourneyMap (`client/atlas/`), dans le style des
écrans du kit de PalaMod (panneaux, boutons, polices et croix du kit de DoHy).

- **Minimap** en haut à gauche : le nord en haut, ta flèche au milieu, tes coordonnées et le pays
  dessous (en or s'il est à ta faction). **N** l'affiche ou la cache, **=** et **-** zooment
  (de 4 pixels par bloc à 16 blocs par pixel). Quatre tailles (56, 72, 96 ou 112 pixels
  d'interface de côté, **72** par défaut), au bouton TAILLE de la grande carte.
- **Grande carte** (**M**) : glisser pour se déplacer, la molette pour le zoom (de 8 pixels par
  bloc à 128 blocs par pixel), **C** pour revenir sur soi ; la barre du bas dit les coordonnées,
  le pays et qui le tient, le gisement ou le point sous la souris. En haut, les calques : pays
  tenus, gisements, points, points en jeu, minimap.
- **Le terrain exploré** : chaque chunk reçu est relevé (la couleur de carte du bloc du dessus,
  éclaircie ou assombrie selon la pente, l'eau plus sombre quand elle est profonde ; sous un
  plafond comme le Nether, le premier sol sous la place libre), quelques chunks par tick du plus
  proche au plus loin, ceux d'autour du joueur relus toutes les 5 s. Gardé sur le disque dans
  `dohy_atlas/<monde>/<dimension>/`, en dalles de 256 blocs (un pixel par bloc) et en dalles
  d'ensemble de 4 096 blocs (un pixel pour 16) pour voir loin.
- **Sur la carte de la Terre**, le serveur envoie ce que le client ne peut pas voir : le **globe**
  (la grille des pays, visible d'avance sous le terrain exploré : mers, pays, frontières), les
  **pays tenus** (ta faction en or, chaque nation rivale à sa couleur, ta cible en jaune), les
  **245 gisements géants** et les lieux (une case à la couleur de la ressource), et ta
  **capitale** (case rouge).
- **Points de passage** : clic droit sur la grande carte pour en poser un (nom, couleur parmi
  huit), clic sur un point pour le modifier ou le supprimer ; le **point de mort** est posé tout
  seul à chaque mort (un seul, remplacé). Dans le monde, chaque point de la dimension s'affiche à
  sa place à l'écran avec sa distance (jusqu'à 6 000 blocs). Gardés dans
  `dohy_atlas/<monde>/points.json`.
- Si Xaero's World Map reste installé, sa carte prend aussi **M** : changer une des deux touches.

**Le monde entier et les claims (2026-11-23)** — à la demande : « Ajoute un système de claim
directement sur la worldmap » et « je veux que la map soit entièrement révélée, pas au fur et à
mesure que j'explore ».

- **Le monde entier, révélé d'avance** (`atlas/WorldTiles`) : le serveur lit ses propres fichiers
  de région (`RegionReader` ; `ChunkNbt` n'en lit que les sections, leur palette et leurs indices,
  et saute la lumière, les biomes et les entités ; `ChunkColors`, les mêmes couleurs et le même
  relief que le relevé du client, `MapShade`) et en tire les dalles de la carte, aux trois échelles
  (un pixel par bloc, un pour 4, un pour 16). Un fil à part, qui se repose un tiers du temps qu'il
  travaille.
  - **Le passage de fond** : dès le démarrage du serveur, toutes les régions de l'overworld qui
    n'ont pas de rendu à jour, une à une, de la plus proche du joueur connecté à la plus loin ;
    puis, toutes les dix minutes, celles dont le fichier a changé. Quand un joueur est là, le fil
    se repose autant qu'il travaille. Sur la Terre (3 936 régions), le premier passage demande de
    l'ordre d'une demi-heure à une heure (banc en CI : environ 0,5 ms par chunk plein, soit une
    demi-seconde par région) ; la console le dit au début et à la fin, avec le temps réel. Les
    autres dimensions se rendent à la demande.
  - Les dalles moyennes et d'ensemble sont gardées dans `<monde>/dohy/atlas/<dimension>/` (de
    l'ordre de 50 à 100 Mo pour la Terre) et refaites quand une région a changé, au plus toutes
    les dix minutes ; les dalles fines ne vivent qu'en mémoire.
  - La grande carte demande les dalles qu'elle voit, six à la fois, du centre vers les bords
    (`client/atlas/AtlasRemote`) ; une dalle pas encore rendue l'est tout de suite, avant le
    passage de fond. Le client les garde dans `dohy_atlas/<monde>/<dimension>/` (toute la Terre
    tient en 60 dalles d'ensemble) et les dessine **sous** son propre relevé : ce que tu explores
    passe devant, à jour de ce que tu construis. La minimap montre ce que la grande carte a reçu.
    Sans le mod sur le serveur, la carte reste celle de l'exploration.
- **Le calque Claims** (`faction/ClaimMap`, envoyé à la connexion puis chaque seconde s'il a
  changé) : tes chunks en or (le bord seulement sur le pourtour du territoire), les **bases
  ennemies** actives et les **places fortes** en rouge, les nations des autres joueurs connectés
  en rose. Sur la grande carte et sur la minimap.
- **Le mode claim** : la puce **CLAIMS** en haut à droite de la grande carte (« 12 / 30 » : tes
  claims et ta limite) l'ouvre. La grille des chunks apparaît dès 5 pixels par chunk, un carré
  pointillé marque la portée (**64 chunks**, 1 024 blocs autour de toi), le chunk sous la souris
  se teinte (vert : libre, rouge : à toi, gris : hors de portée ou tenu). Un **clic** revendique un chunk libre ou
  rend un des tiens ; **Maj + glisser** choisit une zone (clic gauche pour revendiquer, clic droit
  pour rendre), **64 chunks** au plus à la fois ; glisser sans Maj déplace toujours la carte ;
  **Échap** sort du mode. Le serveur refait toutes les vérifications de `/f claim` (dimension,
  limite de la nation, chunk d'un autre, base ennemie…) par `FactionApi.claimChunk`, s'arrête à
  la limite et répond d'une ligne (« 9 chunks revendiqués (14 / 30) »).

### La faune (2026-11-13)

Le jeu pose les animaux paisibles surtout à la génération des chunks ; ensuite, il n'en ajoute que
toutes les 20 secondes, jamais plus d'une dizaine autour du joueur, et ceux qu'on chasse ne
reviennent guère. Sur la carte de la Terre, faite d'avance, des régions entières restaient vides.
`world/Wildlife` (tout l'overworld, carte de la Terre ou non) :

- Toutes les 20 secondes (décalé de 10 s du tirage du jeu), pour chaque joueur : s'il y a moins
  de **24 animaux à 96 blocs**, **deux groupes** au plus arrivent à 32-80 blocs, jamais à moins
  de 24 blocs d'un joueur, dans un chunk déjà chargé.
- L'espèce est tirée dans la liste du biome, comme le fait le jeu : les animaux des mods compris
  (les pigeons de NTM NEXT dans les plaines et les savanes), sauf le **Dancarok**, qui garde son
  propre tirage (un sauvage par 128 blocs). Chaque bête passe la règle d'apparition de son espèce
  (le bon sol, la lumière, la place) : pas de mouton dans le désert. Groupes de quatre au plus.
- La règle `spawn_mobs` l'arrête. Les animaux ne disparaissent pas : chaque coin où l'on passe
  garde sa vingtaine de bêtes.

### Les saisons (2026-11-13)

Des saisons selon la latitude, dans l'esprit de Serene Seasons (qui, lui, donne la même saison
au monde entier). Choix du joueur : **une saison par semaine réelle**, neige **réaliste**,
cultures, couleurs et atlas.

- **Le calendrier** : l'année dure quatre semaines ; chaque saison s'ouvre le **lundi à 5 h**
  (heure de Paris, comme les contrats). Le 16 novembre 2026 ouvre l'hiver du nord. Le **sud** vit
  la même année à contre-temps : son hiver est l'été du nord. Sous les **tropiques** (moins de
  23,44°) pas d'hiver, mais une saison sèche et une saison des pluies (un nom et des couleurs :
  la pluie du jeu est la même partout). Le temps est celui de l'horloge réelle : les saisons
  avancent serveur éteint.
- **Le froid** : la saison s'ajoute à la température des biomes. Sa force monte des tropiques
  (rien) à 65° (toute) ; le plein hiver retire 0,75, le plein été ajoute trois fois moins. Le jeu
  fait le reste avec ses propres règles : la pluie devient neige (à l'écran aussi), l'eau gèle,
  la neige tient. **Réglage réaliste**, vérifié par `tools/SeasonMathTest.java` : en plaine et en
  forêt, pas de neige à Paris ; un peu à Berlin au cœur de l'hiver ; franchement à Moscou,
  Stockholm, Ushuaia ; la taïga et la montagne blanchissent plus bas (le jeu refroidit déjà
  l'air avec l'altitude) ; la toundra dégèle l'été, les glaciers tiennent.
- **La fonte, même sans joueur** : le jeu ne fait jamais fondre la neige au redoux, et ne touche
  qu'aux chunks proches du joueur. `SeasonGround` le fait :
  - **le balayage** : à chaque tick, 48 chunks chargés, deux colonnes au hasard dans chacun ;
    neige et glace fondent où il fait doux (température ≥ 0,18, un peu au-dessus de la limite de
    la neige pour qu'un bloc ne gèle et ne fonde pas tour à tour). Tous les chunks chargés y
    passent, ceux du spawn et les chunks forcés compris : la fonte continue serveur sans joueur
    (pause du serveur vide désactivée) ;
  - **le rattrapage** : un chunk qui revient en mémoire est remis à la saison avant d'être vu —
    toute sa neige fond s'il fait doux ; s'il fait froid, il reçoit la couche de neige et la
    glace de rive que l'hiver lui aurait données. Une fois par palier (64 par année, ~10 h).
  - Un chunk que personne ne charge ne peut pas être modifié : c'est le rattrapage qui le remet
    d'aplomb à son retour. Ne fondent que les couches de neige et la glace simple de surface ;
    jamais un bloc posé par un joueur, ni un bloc de neige, ni la glace compacte ou bleue.
- **Les cultures** : à l'abri (sous un toit, une verrière : pas de vue sur le ciel), tout pousse.
  Dehors, rien ne pousse s'il gèle ; sinon la part des pousses baisse avec l'hiver, jusqu'à une
  sur cinq au cœur de l'hiver au-delà de 65°. Tropiques et été : tout pousse. La poudre d'os
  n'est pas freinée. Toutes les cultures qui passent par l'événement de pousse de NeoForge sont
  concernées (céréales DoHy, PalaMod, blé, canne, baies...).
- **Les couleurs** (client ; accentuées à la demande du joueur, puis une seconde fois le
  2026-11-24, « comme Serene Seasons ») : douze temps dans l'année — le début, le cœur et la fin
  de chaque saison (`season/SeasonPalette`) — qui se fondent l'un dans l'autre sans saut :
  - **hiver** : les dernières feuilles mortes, brunes, puis des arbres nus gris brun ; l'herbe
    pâle, olive et sèche ;
  - **printemps** : des bourgeons vert pâle, puis un vert tendre et vif, puis un vert plein ;
  - **été** : un vert profond au début, les couleurs du jeu au cœur, puis l'herbe jaunit et le
    feuillage tourne à l'olive ;
  - **automne** : le feuillage s'embrase, une couleur par bosquet — rouge, orange, ambre, jaune,
    roux ou cuivre (des taches irrégulières d'environ six blocs, à peu près un arbre, sans
    frontière droite qui couperait une couronne en deux) — puis brunit et se fane ; l'herbe
    tourne à la paille, puis à l'olive terne ;
  - les bosquets ne tournent pas ensemble : chacun a jusqu'à un jour d'avance ou de retard
    (8 niveaux) ; au début de l'automne, des arbres rouges côtoient des arbres encore verts ;
  - les **bouleaux** ont leur propre année (vert pâle au printemps, or à l'automne, gris brun
    l'hiver) ; les **sapins** gardent leur couleur fixe ;
  - force entière dès **40°** (France, Espagne, Italie, Japon), nulle sous les tropiques ;
  - **sous les tropiques**, la saison sèche dore l'herbe et éteint le feuillage, la saison des
    pluies reverdit plus vif que le jeu : rien près de l'équateur (la forêt humide reste verte),
    toute la force de 12 à 20° (savanes, mousson), plus rien au-delà de 30° ;
  - les couleurs avancent par paliers (96 par année, ~7 h) : à chaque palier, les chunks affichés
    se reconstruisent, l'ancien rendu restant affiché jusqu'au nouveau. `tools/SeasonPaletteTest.java`
    vérifie en CI qu'aucune teinte ne saute, que l'été reste fidèle au jeu et que l'automne est
    embrasé et varié.
- **L'atlas** : sous le pays, la saison, le jour de la semaine de saison et la température du
  lieu — « Hiver  j3/7  -4 °C ». **`/saison`** donne le détail et le temps avant la suivante.
  `/saison admin avancer <jours>` / `remettre` décale l'horloge pour essayer (op, jamais
  sauvegardé).
- **Code** : `season/SeasonMath` (les chiffres, sans Minecraft, testés seuls en CI),
  `SeasonClimate` (table de décalage par bande de 16 blocs, serveur et client), `Seasons`
  (calendrier, envoi `SeasonSync`, commande), `SeasonGround`, `SeasonCrops` ;
  `mixin/BiomeTemperatureMixin` (la saison dans `Biome.getTemperature`), `BiomeAccessor` ;
  `season/SeasonPalette` (les teintes des douze temps, sans Minecraft, testées seules en CI) ;
  `client/season/ClientSeasons` (dont la teinte des feuilles de bouleau), `SeasonColors`,
  `mixin/BiomeColorsMixin` (client).

### Les catastrophes (2026-11-14)

Séismes, éruptions, ouragans et pluies de mousson, là où et quand le monde réel les connaît
(choix du joueur : les quatre d'un coup, des dégâts qui reviennent, des ressources à aller
chercher). La table vient de `tools/earth_disasters.py` → `data/dohy/earth/disasters.json`, en
latitude et longitude.

- **Où.** 23 **zones sismiques** — des lignes de failles ou de fosses avec leur demi-largeur :
  Japon, Kamtchatka, Taïwan, Philippines, Indonésie, Papouasie, Nouvelle-Zélande, Chili, Pérou,
  Amérique centrale, Mexique, Californie, Alaska, Caraïbes, Portugal, Atlas, Italie, Grèce,
  Turquie, Iran, Hindou Kouch, Himalaya, Sichuan. 27 **volcans actifs**, posés par l'outil sur la
  terre de la grille (à 30 km au plus du sommet réel ; le Krakatoa, trop petit pour la grille, est
  retiré) : Etna, Vésuve, Stromboli, Santorin, Teide, Hekla, Fuji, Sakurajima, Merapi, Tambora,
  Pinatubo, Mayon, Popocatépetl, Colima, Saint Helens, Kīlauea, Arenal, Masaya, Cotopaxi,
  Villarrica, Nyiragongo, Erta Ale, Ol Doinyo Lengai, Klioutchevskoï, Ruapehu, le Piton de la
  Fournaise et la Montagne Pelée. 6 **bassins cycloniques** : Atlantique Nord et Pacifique
  Nord-Est (ouragans), Pacifique Nord-Ouest (typhons), océan Indien Nord et Sud-Ouest, Australie et
  Pacifique Sud (cyclones). 6 **régions de mousson** : Inde, Bangladesh et Birmanie, Asie du
  Sud-Est, Chine du Sud, Afrique de l'Ouest, nord de l'Australie.
- **Quand.** Toutes les vingt secondes, le jeu tire au sort. Un joueur dans une zone sismique y
  attend un séisme toutes les **45 minutes** en moyenne ; à moins de 400 blocs d'un volcan, une
  éruption toutes les **75 minutes** ; dans une région de mousson pendant sa saison des pluies (le
  cœur de la moitié chaude de l'année), une averse toutes les **25 minutes**. Chaque bassin,
  pendant sa saison (la fin de l'été et l'automne de son hémisphère, d'après les saisons de la
  Terre), lance une tempête toutes les **80 minutes** ; si un joueur est dans sa région, deux fois
  sur trois elle passe sur lui. Loin des joueurs, des séismes (toutes les 2 h 30) et des éruptions
  (toutes les 5 h) lointains font les nouvelles. Six catastrophes au plus à la fois. Tout se règle
  dans `settings`.
- **Annonce et atlas.** Un titre pour qui est touché, une ligne dans le chat pour tous (distance
  et direction), un calque **CATASTROPHES** sur l'atlas (la zone, l'œil et la route à venir d'un
  ouragan, le triangle d'un volcan en éruption, un triangle orange pour chaque volcan de la carte)
  et une **ligne d'alerte** sous la minimap (« OURAGAN ALICE CAT. 4 », « ERUPTION DANS 4:12 »).
  **`/catastrophes`** : celles en cours, le dernier séisme, les terrains qui attendent leur
  retour ; `/catastrophes volcans` : les six volcans les plus proches.

**Le séisme.** Une première secousse, le choc principal (10 s pour une magnitude 5, 30 s pour 8),
puis trois répliques en quatre minutes. Magnitude de 5 à la plus forte de la zone, surtout des 5
et des 6. Il se ressent jusqu'à 40 blocs pour une magnitude 5, deux fois plus loin à chaque degré
(320 blocs à 8) : **la caméra tremble**. Il abîme le terrain dans un rayon de 8 blocs plus 8 par
degré : une **faille** s'ouvre depuis l'épicentre, de plus en plus longue, large (1 à 3 blocs) et
profonde (5 à 15) avec la magnitude, du magma au fond des plus forts ; ses parois **mettent à nu
les filons du pays** (ceux de ses gisements ; ailleurs du charbon, du fer, du cuivre, et dès 6,5
de l'or et de la redstone). Les pentes s'éboulent, les arbres perdent des feuilles, ce qui est
debout est bousculé. La faille ne s'ouvre jamais sous les pieds d'un joueur ni sous un arbre.

**L'éruption.** Chaque volcan a reçu, à l'arrivée de ses chunks, un **cône** (18 blocs au plus, 28
de rayon, posé sur le terrain tel qu'il est), un **cratère** et son lac de lave, du soufre sur le
rebord et son nom au-dessus — une fois pour toutes, comme le réacteur de Tchernobyl. L'éruption :
le volcan se réveille (fumée visible de loin, secousses, **cinq minutes** d'alerte), puis douze
minutes de **bombes de lave** (une sur sept retombe en minerai volcanique de NTM NEXT), de
**coulées** qui descendent les pentes (deux ou trois, figées en obsidienne au contact de l'eau),
de **cendres** (le brouillard se referme à 20 blocs près du cratère) et d'éclairs dans le panache.
Puis la lave refroidit (en deux ou trois passages : aucune langue de lave ne reste sans
source) : du **basalte** où affleurent le **soufre, la fluorine, l'amiante, la
molybdénite et les gemmes volcaniques** de NTM NEXT (sans lui : soufre, blackstone dorée,
obsidienne pleureuse), et trois minutes de fumerolles. Autour des volcans, la lave ne met le feu à
rien. Les dégâts ne se font que si un joueur est à moins de 192 blocs.

**L'ouragan.** Il naît en mer (ou sur la route d'un joueur), file à **un bloc par seconde**,
remonte vers le pôle passée la latitude de son bassin et perd une catégorie tous les 220 blocs de
terre. Catégorie 1 (30 %) à 5 (10 %). Un **œil** calme et clair (9 à 13 blocs), un **mur** où le
vent et l'orage sont au plus fort, des bandes de pluie jusqu'à 105 blocs (catégorie 1) ou 165
(catégorie 5). Il tourne à l'envers des aiguilles d'une montre au nord, dans l'autre sens au sud.
Son **vent pousse** le joueur, les bêtes et les objets qui sont dehors, et rien de ce qui est à
l'abri (sous un toit) ; accroupi, on tient mieux, et un saut ne t'emporte pas. Autour des joueurs : feuilles arrachées, **arbres
déracinés** dès la catégorie 3 (couchés dans le sens du vent), la **mer qui monte** d'un à trois
blocs sur la côte, des éclairs. La marée est une seule nappe qui part du rivage : la mer monte
près de la terre qui dépasse de l'eau (pas autour d'un banc de sable à fleur d'eau), en marches
puis en pente douce vers le large, et déborde sur la terre de proche en proche (jamais un cube
d'eau posé seul sur la plage, 12 000 blocs au plus) ; elle redescend derrière la tempête. Quand il est passé, **une
épave s'échoue** sur la plage la plus proche : un coffre de trésor et un tonneau de vivres (les
tables des épaves du jeu), du bois flotté.

**La mousson.** Autour d'un joueur (160 blocs), le ciel s'assombrit en une minute, la pluie tombe
huit à douze minutes, et les **rivières, les lacs et la mer montent** d'un bloc sur leurs berges,
de deux dans la seconde moitié (1 500 blocs d'eau pendant la première moitié, 2 500 en tout) :
l'eau ne monte que près des berges (jamais une nappe au milieu d'un lac), de proche en proche
depuis le bord, avec un bord en pente, et gagne la terre. Puis l'eau se retire en deux minutes
et laisse du **limon** (boue et argile) sur les berges. Pendant la saison des pluies, les cultures
des régions de mousson, dehors, **poussent plus vite** (une pousse en plus une fois sur trois).

**La météo locale.** Dans le jeu, la pluie est la même dans tout le monde. Un joueur dans un
ouragan ou une averse de mousson reçoit sa propre pluie et son propre orage, et lui seul ; il
retrouve la météo du monde en sortant. L'œil d'un ouragan est clair même s'il pleut ailleurs.

**Le terrain revient.** Avant qu'une catastrophe ne touche un chunk, le chunk est relevé (de 28
blocs sous son point le plus bas à 40 au-dessus du plus haut) ; un séisme et une éruption relèvent
d'avance toute leur zone. Elle n'y touche **jamais** : un chunk revendiqué (ta faction, une base
ennemie), un bloc posé par un joueur, un conteneur, un chunk déjà relevé par une autre
catastrophe. Quand elle est finie, ses relevés sont écrits dans `<monde>/dohy/catastrophes/` et le
terrain revient **trois heures plus tard** (temps réel, serveur éteint compris) : les blocs changés
sont reposés tranche par tranche, un chunk revendiqué entre-temps et un bloc posé par un joueur
entre-temps restent tels quels, un joueur pris dans la roche remonte. Ce qu'on a ramassé reste à
soi ; le contenu restant d'une épave disparaît avec elle. Une minute avant, les joueurs de la zone
sont prévenus.

**Administration** (op) : `/catastrophes admin seisme [magnitude] [distance]` (devant soi, la
faille en travers du regard), `eruption [volcan] [alerte en secondes]`, `ouragan [catégorie]
[secondes avant le passage]` (droit sur soi), `mousson`, `fin` (tout arrêter : la mer et les
rivières redescendent, la lave fige), `retour` (tous les terrains maintenant). Un arrêt du serveur
arrête de même les catastrophes en cours ; leur terrain revient à l'heure prévue.

**Vérifié en jeu** (client de CI avec NTM NEXT 1.0.3, catastrophes lancées par les commandes
d'administration) : un séisme de magnitude 7,4 ouvre une faille de 28 colonnes, 84 blocs de minerai
dans ses parois et 124 éboulis ; le cône de l'Etna, son cratère, son lac de lave et son nom ;
l'éruption (bombes, coulées, cendre et brouillard, lueur la nuit), puis le refroidissement : les 193
blocs de lave versée deviennent basalte, minerais et air, il n'en reste aucun hors du cratère ;
l'ouragan Alice de catégorie 4 (pluie et orage pour le seul joueur, œil clair, vent, arbres
arrachés), sa marée de 3 753 blocs d'eau d'un seul tenant au passage de l'œil — aucun bloc sans
voisin, 627 en pente — et son épave avec coffre et tonneau ; la mousson au Bangladesh : la rivière
déborde sur deux marches (1 528 blocs, aucun sans voisin), se retire entièrement et laisse du limon ;
le calque de l'atlas, l'alerte sous la minimap, `/catastrophes` ; `retour` repose quatre terrains
(1 601, 991, 3 598 et 5 414 blocs) en moins de 100 ms chacun.

### Les contrats d'exploration (2026-11-29)

Sur une carte de la Terre, chaque jour à l'heure des contrats (5 h), trois **destinations** tirées
autour du joueur : une **proche** (150 à 1 000 blocs), une **lointaine** (1 000 à 3 000) et une
**expédition** (3 000 à 8 000). Ce sont de vrais lieux : les capitales et les villes de rang 0 à 4
de Natural Earth (*Populated Places* au 1:10 000 000, domaine public) et 54 sites choisis à la main
(l'Everest, le Kilimandjaro, le Grand Canyon, Machu Picchu, les pyramides de Gizeh, le
Mont-Saint-Michel, la dune du Pilat…) : 1 192 lieux (`data/exploration.json`, écrit par
`tools/exploration_places.py --build`). Les noms sont ceux de Natural Earth en français, sans
accents ; deux villes du même nom dans un pays prennent leur région (« Suzhou (Jiangsu) »).

- **Où ils tombent.** Un lieu est donné en latitude et en longitude : au démarrage du monde,
  chacun est posé sur la carte par son calage (`EarthData`). Un lieu que la grille des pays met en
  mer (une ville de la côte) glisse sur la case de terre la plus proche, à trois cases au plus ;
  au-delà (une île que la carte ne dessine pas), il est écarté. Le pays affiché est celui de la
  grille, pas celui du fichier.
- **Le tirage** part de la position du joueur sur la carte (ou de la dernière où il y a été vu, ou
  du point d'apparition si la carte est l'Overworld ; rien pour qui n'y a jamais mis les pieds).
  Chaque destination est un lieu jamais visité si l'éloignement en a ; s'il est vide autour du
  joueur (une île, le Grand Nord), c'est le lieu le plus proche au-delà, qui prend l'éloignement de
  sa vraie distance. Une fois par jour, un clic droit change une destination pas encore atteinte
  pour une autre de la même distance, tirée depuis là où il est.
- **Atteindre** une destination, c'est passer à 48 blocs du lieu (à plat, par n'importe quel
  moyen). Elle paie 2,5 $ par bloc d'éloignement au tirage (1 500 $ au moins), multipliés comme un
  contrat par le niveau global (+35 % par niveau) et les maîtrises d'Yggdrasil, et 50 % de plus
  pour un lieu jamais visité ; elle rapporte 5, 10 ou 15 XP de niveau global selon l'éloignement.
  Notification « DESTINATION ATTEINTE », ligne de chat, son.
- **Le carnet de voyage** : tout lieu passé à 48 blocs, destination ou non, y entre (notification
  « CARNET DE VOYAGE » et ligne dans la barre d'action). Primes, une fois chacune : 10 lieux
  20 000 $, 25 lieux 60 000 $, 50 lieux 150 000 $, 100 lieux 400 000 $, 200 lieux 1 M, 400 lieux
  2,5 M. Le puits de la carte du monde, au spawn, parachute sur une terre au hasard : de quoi le
  remplir.
- **Dans l'atlas**, les destinations pas encore atteintes sont des points de passage envoyés par
  le serveur (`ExploreNet`, à la connexion et à chaque changement) : un losange à la couleur de
  l'éloignement (vert, bleu, violet) sur la minicarte, la grande carte et à l'écran, avec le nom et
  la distance. Ils ne se sauvent pas chez le client, ne se modifient pas (la bulle dit
  « destination du jour ») et se voient à l'écran de toute distance, quand les points du joueur
  s'arrêtent à 6 000 blocs. Posés au niveau de la mer, ils descendent sur le sol quand le coin du
  lieu est chargé (à 160 blocs).
- **La page Contrats** a deux sections de plus, sur une carte de la Terre seulement :
  EXPLORATION et CARNET DE VOYAGE (`INTERFACES.md`) ; la pastille « Contrats » de la barre
  latérale compte aussi les destinations à atteindre. Fiche de l'encyclopédie : « Exploration »
  (La Terre).

Réglages : `data/exploration.json` (`daily`, `radius`, `per_block`, `minimum`, `first_visit`, les
éloignements `bands` avec leur XP globale et leur couleur, les paliers `milestones`, les lieux),
relu au démarrage du monde. Les chiffres : `BALANCE.md` § 6 quaterquadragesies.

### Les cartes WorldPainter en 26.2

Une carte dont les chunks attendent leur décoration est enregistrée à l'étape `liquid_carvers`.
Cette étape n'existe plus : en 26.2 elle se lit `empty`, et le jeu repasse sa propre génération
par-dessus le chunk dessiné (essayé sur un chunk copié à cette étape : son biome change et la
moitié de ses blocs aussi). `mixin/SerializableChunkDataMixin` renomme l'étape en `carvers` dans
les données du chunk avant leur lecture : le jeu reprend à la décoration.

### Create Fly à la place de Create: Adapted (essai du 2026-11-18)

Le port NeoForge 26.2 de **Create Fly** et de son **Diesel Generators** (AtraxTerra/Mod-ported,
pré-version `server-latest`) remplace Create: Adapted et Create: Diesel Generators Adapted. Rien
ne change dans Berskar : mêmes identifiants (`create:zinc_ore`, `create:deepslate_zinc_ore`,
`create:raw_zinc`, `create:zinc_ingot`, les placed features `create:zinc_ore` et
`create:striated_ores_overworld` de la Mine), même classe et même méthode pour le pétrole des
chunks (`OilChunksSavedData.setChunkOilAmount`), même tag `create:simple_mounted_storage`, même
capacité d'objets de NeoForge pour les palettes (`AllTransfer` interroge `Capabilities.Item.BLOCK`).

Essayé en CI avec Berskar, NTM NEXT et NTM Space, Utility Drawers et le datapack de la Terre, sur
un monde d'abord ouvert avec les deux mods Adapted (trois champs de pétrole servis : Ghawar, le
bassin permien, Samotlor), puis rouvert avec Create Fly :

- **Zinc** : le gisement géant de Red Dog est en zinc de Create Fly (2 628 + 4 127 blocs autour
  du centre) ; la Mine pose zinc et pierres striées (1 076 + 1 015 blocs de zinc et 222 d'asurine
  sur 25 chunks) ; au Tchad, pays sans zinc, 25 chunks servis n'ont aucun bloc de Create.
- **Pétrole** : les 47 chunks servis sous Create: Adapted sont relus à l'identique (Ghawar
  9 263 399 mB au centre) ; un champ servi après le changement (Hassi Messaoud, 5 319 868 mB au
  centre) reçoit son pétrole du port ; le fichier réécrit garde les 47 chunks et ajoute les nouveaux.
- **Rendu** : arbres, roues dentées et moteur de Create dessinés à côté d'un coffre, d'une cloche,
  d'une boîte de Shulker et d'un wagonnet dessinés par CrankShaft.

Ces trois résultats demandent **deux corrections du port**, essayées en CI sur des jars recompilés
(branche d'essai `tmp/shots-fly`) et proposées à Mod-ported (PR #1 sur `port/neoforge-26.2`,
PR #2 sur `port/cdg-neoforge-26.2`, à fusionner dans cet ordre : c'est la seconde qui republie
`server-latest`) :

1. **Flywheel.** Create Fly embarque sa propre copie de Flywheel (1.0.6), dont les shaders sont
   rangés sous `assets/flywheel/` : le même espace de noms que CrankShaft 1.6.0 (le Flywheel
   autonome), que NTM NEXT et NTM Space exigent côté client. 27 des 55 fichiers communs
   diffèrent, et le client s'arrête au chargement (« Warming CrankShaft shaders »,
   `culling/uber18.glsl`). Avec l'espace de noms `create_flywheel` (la constante
   `Flywheel.MOD_ID`, le dossier des ressources et les `#include` des shaders), les deux moteurs
   tournent ensemble.
2. **Pétrole des chunks.** Create: Diesel Generators Adapted écrit une table plate `"x,z" → mB`
   (`data: {"211,-67": 9263399, …}`) ; le port lit une liste `OilChunks` (`x`, `z`, `Amountmb`)
   qui n'existe pas dans ce fichier. Sans correction, chaque champ déjà servi tombe à 0 mB (Berskar
   ne le ressert pas) et le fichier est réécrit au premier changement. Le port corrigé lit les deux
   formes et écrit la table de la version Adapted.

À la migration, NeoForge ignore aussi l'attache `create:minecart_controller` que Create: Adapted
mettait sur les wagonnets (« unknown or non-serializable data attachment ») : ce qu'elle gardait,
l'attelage des wagonnets notamment, n'est pas repris par Create Fly.

### Code

- `earth/` : `EarthData` (calage, grille, pays), `EarthEvents` (chargement avant les mondes,
  frontières, lieux, pose des pas de tir, file des gisements), `EarthJump` (le saut),
  `EarthDeposits` (la table, la file des chunks, les filons), `EarthBodies` (le nettoyage, les gisements géants, le pétrole de Create Diesel Generators), `EarthBodyCommand` (`/gisements`), `EarthSites` (zones irradiées et bases de lancement),
  `EarthNations` (les pays à prendre : partage du monde, voisins, capitale, conquête),
  `NationMenu` et `NationCommand` (l'onglet et `/f pays`), `DoHyEarth` (la marque des chunks, les
  pays pris sur le monde de la carte, la nation du joueur).
- `earth/disaster/` : `DisasterConfig` (la table, ses positions sur la carte), `Disasters` (le
  tirage, les départs, la météo locale voulue, la lave sans feu, les cultures de la mousson,
  `/catastrophes`), `Disaster` et ses quatre familles `Quake`, `Eruption`, `Hurricane`, `Monsoon`,
  `Volcanoes` (les cônes, marque `earth_volcano`), `Floods` (l'eau qui monte d'un seul tenant :
  marée et crue), `DisasterTerrain` (les relevés et le retour du terrain), `LocalWeather` (la pluie par joueur), `DisasterNet` (la liste pour l'atlas, la secousse,
  la cendre et le vent) ; `EarthDeposits.oresAt` (les filons d'un point).
- `client/disaster/DisasterClient` : la caméra qui tremble, le brouillard de cendres, le vent
  appliqué au joueur, l'alerte sous la minimap ; le calque dans `client/atlas/AtlasView`.
- `faction/event/EventRun` : la nation qui tient un pays visé est mise parmi les rivaux de
  l'event, et la fin de l'event compte les points de conquête.
- `spawn/SpawnBuilder.worldMap` : la dalle et le puits ; le spawn est redessiné quand une carte de
  la Terre apparaît ou disparaît (sa version vaut alors celle du dessin plus mille).
  `SpawnApi.paintNations` repeint les pixels des pays pris et des capitales.
- `earth/explore/` : `ExploreConfig` (le fichier, les lieux posés sur la carte), `ExploreData` (les
  destinations et le carnet, sur le joueur), `Exploration` (le tirage, le changement, l'arrivée, le
  carnet et ses primes), `ExploreNet` (les repères, reçus par `client/atlas/Waypoints`),
  `ExploreMenu` (les sections de la page Contrats).

## Le spawn (dimension `dohy:spawn`)

Un lieu à part, comme le spawn des serveurs dont le mod s'inspire : on y vient ouvrir ses box et
passer aux guichets. Thème **brutaliste et industriel** : béton brut, acier, cheminées, tuyaux.

**Depuis le 2026-11-30, deux lieux possibles** : si la carte *Gendry's Tavern* est posée dans le
monde, le spawn est son **village médiéval**, en île flottante, avec une place ronde autour du
Grand cristal qui rassemble les mêmes services (voir « Le village de Gendry's Tavern ») ; sinon, c'est le dessin
brutaliste décrit ci-dessous.

### Y aller, en revenir

- **`/spawn`**, ou la carte « Spawn » du menu : on arrive sur la plateforme ronde. La même commande,
  ou le **passeur** (le PNJ « RETOUR »), ramène d'où l'on venait, au bloc près.
- On ne le rejoint que depuis l'Overworld, le Nether ou l'End (pas depuis un donjon ou une arène).
- La première visite **construit** le lieu : quelques secondes, pendant lesquelles on attend où
  l'on est ; on y est envoyé dès que c'est fini. Les visites suivantes sont immédiates.
- **`/serveurs`**, le sélecteur de serveurs (ci-dessous) : le spawn et tous les lieux qu'on en
  rejoint, d'un clic.

### Le sélecteur de serveurs (2026-12-12)

Demandé : « Serait-il possible d'avoir la carte Terre sur un serveur et le spawn et les autres
dimensions sur un autre avec minestrator ? », puis « une structure comme paladium ». Deux vrais
serveurs reliés par Velocity voudraient dire synchroniser tout DoHy (inventaire, argent, métiers,
nation…) d'un serveur à l'autre ; au choix proposé, le joueur a pris le **sélecteur** : la
boussole du hub de Paladium, sur un seul serveur, où le minage, la farmland ou la warzone sont des
dimensions au lieu de serveurs à part (`spawn.ServerSelector`).

- **On l'ouvre** par `/serveurs`, l'icône Serveurs (une boussole) en tête des icônes du `/menu`,
  l'entrée Serveurs de la barre latérale, sous Accueil, ou la colonne de l'inventaire si le joueur
  l'y glisse.
- **Huit cartes** : le spawn, la Terre, le minage (les Grottes de Fallendor), les Landes (l'heure de
  la remise à neuf), la farmland, Arrakis, les donjons, la warzone (le prochain event de faction,
  son heure en pastille). Chacune dit qui s'y trouve (« Tu y es », « Personne », « 2 joueurs ») ;
  celle du lieu où l'on est porte ICI. En tête : où l'on est, les joueurs en ligne, l'accès (DIRECT
  avec le grade Héros, PAR LE SPAWN sinon). En dessous, **par portail** : le Nether, l'End, le
  Twilight Forest, la dimension du Mineur et l'espace, qui gardent leurs portails et leurs fusées ;
  leurs cartes disent seulement qui y est et comment on y va.
- **Aucun passage nouveau**, chaque carte prend un chemin qui existait :
  - **au spawn**, la carte fait ce que fait le PNJ du lieu : le contremaître (MINE) et ses strates
    pour le minage, sa carte « Les Landes » pour les Landes, le gardien des donjons (DONJONS) pour
    les donjons, l'écran de la farmland pour la farmland, la navette du pilote pour Arrakis ;
  - **ailleurs, avec le grade Héros**, le minage, les Landes et la farmland partent par `/minage`,
    `/landes` et `/farmland` (même refus, même attente de trois secondes sans bouger, sauf
    Légende) : pastille DIRECT ;
  - **ailleurs, sans le grade**, et toujours pour Arrakis et les donjons, la carte mène d'abord au
    spawn (pastille SPAWN, comme `/spawn`) et le chat dit quel guichet y attend ;
  - **la Terre**, c'est le passeur : depuis le spawn, ou depuis un lieu où l'on est descendu du
    spawn (grottes, Landes, farmland, Arrakis), là où l'on était avant le spawn, comme la plateforme
    puis le passeur, d'un seul saut. Grisée si le passeur ramène au Nether ou à l'End ;
  - **la warzone** ouvre l'écran des events de faction, que la rubrique Nation ouvrait déjà de
    partout ; sans nation, comme la carte du gardien des donjons, il mène à sa fondation (la
    bulle le dit : « Les events se jouent en nation »).
- **D'un donjon, d'une arène, du Twilight Forest, de la dimension du Mineur ou de l'espace**, rien
  ne part : les cartes sont grisées, la bulle dit le chemin (« Termine ton donjon d'abord »,
  « Reprends ton portail »…). Du Nether ou de l'End, le spawn se rejoint, la Terre non.
- **Côté code** : `SpawnApi.reachable` (d'où le spawn se rejoint) est lu par le sélecteur, et le
  passeur (`SpawnApi.leave`) passe par `SpawnApi.sendBack`, que la carte Terre appelle aussi ;
  `/spawn` et les bornes ne changent pas. Le catalogue des menus (`ui.Shortcuts`) passe à 26.

### Le lieu

- Un **massif rocheux flottant** au-dessus des nuages, entouré de treize pitons ; des mâts
  d'éclairage sur certains.
- La **plateforme d'arrivée**, ronde, sur son propre piton, reliée au parvis par un **pont** à
  portiques d'acier.
- Le **parvis**, un plateau ovale de terre et d'herbe tenu par un mur de pierre : une allée dallée
  du pont au porche, des épicéas, des lampadaires.
- Un seul **bâtiment**, brutaliste, en pierre, posé sur un **socle planté** en deux marches courbes :
  trois **gradins** aux bouts arrondis, en retrait l'un sur l'autre, cernés de bandeaux vitrés et de
  **terrasses** plantées ; au-dessus, une **masse haute** épaulée de contreforts en pente ; à l'est,
  un **anneau** en porte-à-faux sur pilotis, un épicéa en son centre ; à l'ouest, un **pylône** à
  pilastres relié aux gradins par trois passerelles superposées, qui butent sur une dalle debout
  portant le signe « D ». Une échelle monte dans le pylône jusqu'à son belvédère.
- Dedans, de la pierre et du bois : murs carrelés, plafonds à caissons, mains courantes de bois,
  lanternes. Une **nef** basse, ses colonnes et leurs plantes en pot, puis l'**atrium** — un puits
  de 46 blocs sous une verrière, une lame de lumière sur toute sa hauteur entre deux **murs verts**.
  Son sol est de brique ; au centre, un **jardin** (un massif, quatre jardinières, deux bancs). Les
  **six box** sont dans des niches à leur couleur (améthyste, saharia, paladium à l'ouest ;
  halloween, trixium, endium à l'est) : un clic avec sa clé ouvre une box, comme chez soi.
- De part et d'autre de l'atrium, deux **travées de guichets** : COMMERCE à l'est (shop, boutique,
  marché), CARRIÈRE à l'ouest (banque, contrats, musée). Devant chaque stèle se tient son
  **guichetier**, un PNJ (voir plus bas) ; les trois du commerce ouvrent chacun son onglet (Acheter,
  Boutique, Hôtel des ventes). Le passeur (RETOUR) est à côté de l'entrée, et sur la plateforme
  d'arrivée.
- Deux **étages de galeries** regardent l'atrium, de la verdure retombe de leurs garde-corps ; des
  escaliers de pierre taillée, entre deux limons massifs, y montent depuis chaque travée. Chaque galerie ouvre sur sa terrasse, sur l'anneau et sur les passerelles.
- Derrière le bâtiment, deux **cheminées** qui fument, des cuves et leurs tuyaux.
- Le ciel et l'heure sont ceux de l'Overworld ; les nuages passent sous le parvis.

### Les guichetiers (2026-11-23)

Demandé le 2026-11-23 (« remplace les blocs "utilisable" par des pnj custom au spawn ») : les
**bornes du spawn sont devenues des PNJ**, comme sur les spawns de serveurs. Un clic droit sur un
guichetier ouvre exactement l'écran de l'ancienne borne (`SpawnTerminalBlock.open`, partagé par les
deux) ; son enseigne (le mot de la borne, dans sa couleur) flotte au-dessus de lui, son nom au-dessus
de sa tête.

| Où | PNJ | Service |
|---|---|---|
| Plateforme d'arrivée, devant l'arrivant | l'Intendant | les kits (`/kit`) |
| Plateforme, derrière l'arrivant | le Passeur, le Pilote | RETOUR, NAVETTE (Arrakis) |
| Nef, travée COMMERCE | le Marchand, la Boutiquière, le Commissaire-priseur | SHOP, BOUTIQUE, MARCHÉ |
| Nef, travée CARRIÈRE | le Banquier, l'Agent des contrats, la Conservatrice | BANQUE, CONTRATS, MUSÉE |
| Devant les piles du portail de l'atrium | l'Hôtesse, le Gardien des donjons | RÉCOMPENSE, DONJONS |
| À la sortie | le Passeur, le Contremaître | RETOUR, MINE |
| Nef, à côté du contremaître | l'**ascenseur** des grottes (une cage, voir « Les Grottes de Fallendor ») | — |
| Planque sous le pont | le Receleur, derrière son comptoir | MARCHÉ NOIR |
| Autel du parvis, sur l'estrade | la Prêtresse | AUTEL |

- **Quatorze tenues originales** (`tools/spawn_npc_assets.py`, 64 × 64, disposition du modèle
  humain) : le tablier vert du marchand, la veste d'or de la boutiquière, le trois-pièces et le
  nœud papillon du commissaire-priseur, le costume bleu nuit du banquier, la veste pervenche et la
  sacoche de l'agent, la conservatrice à chignon et lunettes, l'uniforme rouge de chef de gare du
  passeur, l'hôtesse en jaune et son foulard, la robe violette à capuche du gardien, le casque et le
  gilet du contremaître, la capuche et le masque du receleur, la robe orange et l'étole de la
  prêtresse, la combinaison et le casque du pilote, l'uniforme blanc et rouge de l'intendant. Et
  cinq de plus pour les PNJ des strates de Fallendor (ci-dessous, « Les PNJ des strates ») : la
  prospectrice en toile verte et casque de spéléo, le tailleur de pierre en tablier de cuir, la
  chimiste sous son masque à gaz, le scaphandrier et la fondeuse dans les combinaisons de la V13.
- **Ils ne bougent pas** : invulnérables, ni poussés ni tenus en laisse ; ils suivent des yeux qui
  approche à moins de huit blocs et, seuls, regardent devant leur guichet. Déplacés (un piston, une
  commande), ils reviennent à leur poste.
- **Jamais sur disque** : chaque guichetier a son **poste**, un bloc invisible sous ses pieds
  (`dohy:npc_post`), qui le fait venir quand son coin du spawn se charge, vérifie chaque seconde
  qu'il est là (un `/kill` le fait revenir) et le reprend quand le coin se décharge — comme les
  étiquettes flottantes. Un spawn reconstruit ou un monde rechargé ne laisse donc aucun PNJ en
  double ; un PNJ revenu d'une sauvegarde est refusé.
- **Chargé suffit** : le serveur ne fait tourner que deux chunks autour du joueur
  (`simulation-distance=2`) ; postes et étiquettes flottantes sont donc tenus en liste dès que
  leur coin est chargé, et vérifiés chaque seconde par `SpawnApi`, qu'ils tournent ou non. Avant,
  les enseignes du fond de la nef ou de l'autel n'apparaissaient qu'à une trentaine de blocs ;
  c'est vrai aussi des étiquettes d'Arrakis, de la farmland et de la Terre (même bloc).
- **Les bornes restent ailleurs** : les arrivées des grottes de Fallendor, la plateforme des Landes, le camp de la farmland et
  l'astroport d'Arrakis gardent leurs bornes (RETOUR, NAVETTE, ÉPICE, EAU), et le bloc
  `dohy:terminal` reste dans l'onglet créatif pour qui veut en poser. Les **box** du hall restent
  des blocs : on y pose sa clé.
- **Spawn version 11** : un spawn plus ancien est vidé puis reconstruit à la visite suivante. Le
  plan dit au journal (« Spawn : le PNJ … est dans un bloc », « … n'a pas de sol », « l'enseigne …
  remplace un bloc du dessin ») ce qui serait mal posé.

### Le village de Gendry's Tavern (2026-11-30)

Demandé le 2026-11-30 (« Refais le spawn, voici le lien du nouveau spawn ») : le spawn devient le
village de la carte **Gendry's Tavern – Medieval Village** (TryzzMC, CurseForge, projet 1378520,
version 1.2, fichier 7768650), recopié en **île flottante** au-dessus des nuages, comme l'ancien
massif.

- **La carte n'est ni dans le dépôt ni dans le jar** : sa licence est « tous droits réservés ». Le
  serveur la garde dans le dossier du monde, sous **`dohy_spawn_map/`** (les dossiers `region/` et
  `entities/` de la carte, tels quels). Dès qu'elle y est, le spawn est le village ; sans elle,
  l'ancien dessin brutaliste reste (rien n'est perdu : retirer le dossier le fait revenir).
- **L'île** : un disque d'environ 140 blocs autour du village (centre de la carte en −425, −262,
  au bord un peu bosselé), dont le dessous s'arrondit en dôme (4 blocs d'épaisseur au bord, 45 au
  centre). Le sol du village tombe vers y 200–205. Les données de la carte (1.21.11) sont mises à
  jour par le jeu lui-même avant d'être posées, un tronçon par tick, du centre vers le bord : la
  première visite construit le lieu en une vingtaine de secondes. La roche pleine que rien ne
  montre n'est pas posée (1,2 million de blocs de moins), sauf sous la place et le ponton, où l'on
  taille.
- **Ce qui ne vient pas avec la carte** : les coffres, tonneaux, fourneaux, entonnoirs sont vides ;
  générateurs de créatures, blocs de commande, blocs de structure et cadres de portail deviennent
  de la pierre ; le feu et les barrières s'en vont ; la lave devient du magma ; l'eau qui fuirait
  par le bord est bouchée ; le sable sans appui devient du grès ; aucun texte (panneau, livre) ne
  garde d'action au clic. Des entités, seuls les tableaux (et cadres, socles d'armure s'il y en
  avait) passent, figés et invulnérables.
- **Le biome du spawn** prend l'herbe et les feuilles des plaines (humidité 0,4) : le village garde
  ses couleurs.

**La place ronde** (refaite le 2026-12-09, « je voudrais cet agencement », « fais du terraforming »),
posée sur le pré au sud-est de la taverne, au niveau y 205 : un cercle de 61 blocs de diamètre, comme
la place du jeu dont le mod s'inspire. On y arrive au sud, sur le débarcadère, tourné vers le cristal.

- **Au milieu**, le **Grand cristal d'arcanium** sur un socle de pierre ciselée, au-dessus d'un
  **bassin** à deux paliers (trois blocs d'eau au centre, deux au bord) bordé de bleu clair puis de
  bleu ; ses **quatre ancres** sur des socles de pierre à neuf blocs du pied, aux points cardinaux.
- Un **disque de pierre** grise en anneaux (andésite polie autour du bassin, puis tuf, tuf poli,
  briques de tuf, andésite et pierre, deux cercles plus sombres), un **liseré** de pierre lisse.
- Les **huit Ateliers des maîtrises** en cercle (à 24 blocs, entre les points cardinaux), chacun sur
  une estrade de chêne noir de cinq sur cinq à tapis bleu, tourné vers le cristal.
- Un **anneau de pavé** de briques et de boue tassée, bordé de pierre taillée, des réverbères de
  pierre noire.

| Où | Quoi |
|---|---|
| Au milieu | le **Grand cristal**, son bassin, ses ancres ; les huit **Ateliers des maîtrises** autour |
| À l'ouest de l'anneau | trois étals rayés (COMMERCE) : le Marchand, la Boutiquière, le Commissaire-priseur, tournés vers le cristal |
| À l'est de l'anneau | trois étals rayés (CARRIÈRE) : le Banquier, l'Agent des contrats, la Conservatrice, adossés au mur de la pente |
| Au nord-est | **La halle des box**, taillée dans la pente, ouverte au sud sur sa cour : les six box le long des murets (trois de chaque côté), chacune devant un pan de laine à sa couleur ; au fond, les deux tableaux (concours de trixium, profil) |
| Devant la halle | l'Hôtesse (RÉCOMPENSE) et le Gardien des donjons (DONJONS) |
| Au nord, devant la taverne | l'**autel des offrandes**, la prêtresse tournée vers le cristal |
| Au sud-ouest | un **bastion** au-dessus des champs : la **Fonderie ancestrale** |
| Au sud-est | un **jardin** taillé dans la pente : l'**ascenseur** des grottes (une cage ouverte, vers les Grottes de Fallendor) |
| Au sud, le débarcadère | à l'arrivée, devant : l'Intendant (KITS) à gauche, le Contremaître (MINE) à droite ; derrière : le Passeur (RETOUR) et le Pilote (NAVETTE, Arrakis) |
| Sous l'anneau | la planque du **Receleur** (MARCHÉ NOIR), par une trappe dans le pavé, au sud-ouest |
| Au sud | le **ponton** de bois à travers le bois, jusqu'au bord de l'île puis au-dessus du vide : la **carte du monde** et son puits de saut |

- **Le terraforming** : le terrain est lu dans le monde, colonne par colonne, à 58 blocs autour du
  cristal. Les replats (la place, le débarcadère, la cour de la halle et celle de l'autel, le jardin,
  le bastion, le chemin de la taverne) sont mis au niveau de la place ; là où le pré était plus bas,
  ils se tiennent par un **mur de pierre de taille** (moussue, fendue, quelques moellons) coiffé d'un
  muret ; là où la colline est plus haute (à l'est, au nord-est, au sud-est), elle est rabattue : un
  mur de trois blocs au pied, puis un **talus** d'herbe qui remonte à un pour un sur dix blocs, avec
  des épicéas. Les maisons, les routes pavées, l'eau et deux blocs autour ne bougent pas, ni rien à
  moins de trois blocs du bord de l'île ; les arbres dont le feuillage pendrait au-dessus des
  travaux sont abattus.
- **Les sorties** : à l'ouest, un escalier descend du palier de l'ouest vers la route et les champs ;
  au nord-est, un escalier monte de la cour de la halle au chemin de l'est ; au nord-ouest, le
  chemin de la taverne est de plain-pied ; au sud, le ponton. Le reste du village se visite : la
  taverne, les maisons, le moulin, les champs.
- **En décembre**, le sapin, ses cadeaux et le Père Noël avec son calendrier de l'Avent se posent
  dans le jardin du sud-est, à côté du débarcadère ; les guirlandes sur les réverbères de l'allée du
  sud ; la neige couvre le pré autour, jusqu'à la taverne.
- **Les règles du village** : en plus de l'habituel (rien ne se casse ni ne se pose), le décor ne
  se prend ni ne se change. Les blocs du jeu de base ne s'ouvrent pas (coffres, tonneaux, pupitres,
  pots, panneaux, lits…), sauf les portes, trappes, portillons, boutons, leviers, cloches et les
  établis (table de craft, tailleur de pierre, métier à tisser, table de cartographie, meule, table
  d'enchantement) ; aucun objet du jeu de base n'agit sur un bloc (seau, briquet, poudre d'os,
  houe, pelle, hache…) ; ni seau, ni bateau, ni œuf d'apparition ; les tableaux, cadres et socles
  d'armure ne se frappent ni ne se vident ; les champs ne se piétinent pas. Le créatif échappe à
  tout cela.
- **Reconstruire sous les pieds de personne** : quand le spawn doit être refait (nouvelle version,
  carte posée ou retirée), ceux qui y sont en sont sortis le temps des travaux et y reviennent à la
  fin ; quelqu'un qui se reconnecte dans un spawn d'une autre version le fait refaire.
- **Installer** : sur le serveur, la carte (CurseForge, projet 1378520, fichier 7768650) est
  installée à part, puis ses dossiers `region/` et `entities/` sont déplacés dans
  `<monde>/dohy_spawn_map/` ; le spawn se reconstruit à la visite suivante (ou dès que quelqu'un
  s'y trouve). Rien d'autre à faire, ni datapack ni réglage.

### Les règles

- On n'y casse rien et on n'y pose rien (sauf en créatif), les explosions n'abîment rien.
- On n'y prend aucun dégât. Qui tombe dans le vide est reposé au point d'arrivée (la plateforme,
  ou l'arrivée de la place du village).
- Au village, le décor ne se prend ni ne se change (voir « Le village de Gendry's Tavern »).
- Aucune créature n'y apparaît (les guichetiers ne sont pas des créatures du jeu : seuls leurs
  postes les font venir).

### Code

- `spawn/DoHySpawn` (dimension, borne, étiquette, poste et PNJ, pièces jointes), `SpawnApi` (aller,
  revenir, construire par tranches de 5 000 blocs par tick, puis étiqueter et poster les PNJ),
  `SpawnBuilder` (le dessin : tout est calculé, aucun fichier de structure ; `VERSION` à augmenter
  pour faire reconstruire — un spawn d'une autre version est d'abord vidé, pitons compris, puis
  rebâti à la visite suivante ; `npc(...)` poste un guichetier et son enseigne), `SpawnEvents`
  (règles, `/spawn`), `SpawnTerminalBlock` (`dohy:terminal`, une propriété `kind` par service, et
  `open(joueur, service)` pour les PNJ), `SpawnNpc` (`dohy:spawn_npc` et ses rôles), `NpcPostBlock`
  / `NpcPostBlockEntity` (`dohy:npc_post`), `HologramBlock` (`dohy:hologram`, les textes flottants) ;
  côté client, `client/spawn/SpawnNpcRenderer`.
- `SpawnVillage` : le village (carte dans `<monde>/dohy_spawn_map/`) — la forme de l'île, la
  lecture des fichiers de région de la carte, leur mise à jour par le jeu, la recopie tronçon par
  tronçon et ce qui ne passe pas ; `SpawnBuilder.village(...)` tire la place du marché du terrain
  posé (`VILLAGE_VERSION` à augmenter pour la refaire, `SpawnVillage.VERSION` pour l'île) ;
  `SpawnBuilder.Layout` dit où sont l'arrivée, les tableaux et la carte du monde selon le lieu ;
  `SpawnChristmas.Spot` où se pose le décor de Noël.
- `data/dohy/dimension/spawn.json`, `dimension_type/spawn.json`, `worldgen/biome/spawn.json`,
  écrits par `tools/dohy_assets.py`.

## Les Grottes de Fallendor (dimension `dohy:fallendor`, 2026-12-01)

Demande du joueur : « fais une refonte de la Mine, comme sur la nouvelle version de Paladium » —
les **Grottes de Fallendor** de la V13, qui **remplacent la Mine** (choix du joueur : « Remplacer,
comme Paladium »), avec des créatures (« Oui, comme Paladium »). Les règles viennent du wiki de
Paladium (articles Mineur et Grottes de Fallendor).

### Y aller, en revenir

- Le **contremaître** du spawn (le PNJ « MINE ») ouvre son menu : les cinq strates, ouvertes ou non,
  ce qu'il faut pour y descendre, l'équipement, et les **Landes**. `/minage` (Héros) mène à la
  dernière strate visitée.
- L'**ascenseur** de la V13 (`Elevator`, `MinerElevatorManager` dans la V13) : une cage ouverte de
  3 × 3 à côté du contremaître (dans la nef de l'ancien spawn, à l'est de lui sur la place du
  village) : quatre montants de barreaux, un toit de dalles, une lanterne, l'enseigne « ASCENSEUR ·
  Grottes de Fallendor ». Y entrer affiche « Descente vers les Grottes de Fallendor... » ; une
  seconde plus tard, on descend à sa dernière strate. Ressortir avant annule ; il faut ressortir pour
  repartir. Une grotte pas encore creusée l'est d'abord, comme par le contremaître.
- **La descente** (`Descent`, `DescentOverlay` ; la transition et son shader de la V13) : l'écran se
  ferme en une demi-seconde sur les couches de roche des strates (celles de l'écran des strates) qui
  remontent de plus en plus vite, teintées de la couleur de la strate d'arrivée, avec la poussière
  qui file et le vignettage du jar ; le saut se fait derrière l'écran fermé, qui se rouvre sur
  l'arrivée.
- La première visite **creuse la grotte** du joueur : quelques secondes (le creusement prend au plus
  30 ms par tick, chunk par chunk), puis il y est envoyé. Quand la forme des grottes change
  (`Fallendor.VERSION`), la grotte de chacun est recreusée à sa visite suivante et l'ancienne est
  vidée : rien ne traîne.
- Chaque strate a son arrivée, avec une **borne RETOUR**, son nom au-dessus et, en face de la borne,
  le **panneau des strates** de la V13 (ci-dessous) ; on en sort par la borne ou `/spawn`. Pas de
  `/tpa` vers une grotte : elle est à son joueur seul.

### La grotte

- **Une grotte par joueur**, dans un emplacement de 256 blocs de large qui lui est attribué une fois
  pour toutes (`FallendorData`, l'emplacement suivant gardé sur la dimension). Elle est calculée et
  jamais stockée (`CaveShape`, graine = l'emplacement) : la même forme sert à la creuser, à y faire
  repousser les ressources et à y faire venir les créatures.
- **Cinq grandes cavernes** l'une après l'autre vers le sud, chacune 20 blocs plus bas que la
  précédente (version 2, demande du joueur : « de belles et grandes cavernes », générateur amélioré) :
  - une ellipse de **108 × 124 blocs** au contour bosselé (trois fois la surface de la version 1),
    coiffée d'un **dôme** qui monte jusqu'à une trentaine de blocs au centre et retombe vers chaque
    paroi, baies comprises ;
  - un **sol ondulé** (collines et creux d'une dizaine de blocs) qui se marche toujours : jamais plus
    d'un bloc de marche d'une colonne à la voisine — la roche est incassable, on doit pouvoir tout
    parcourir sans creuser ;
  - de **grands piliers** évasés en pied et en tête, des **stalagmites** et des **stalactites** (des
    **colonnes** quand elles se rejoignent), parfois une **arche naturelle** qui traverse la caverne
    à mi-hauteur, des **niches basses** au pied des parois ;
  - des **lacs** dans les creux les plus bas (environ 8 % du sol ; de **lave** dans la strate
    volcanique, 5 %) : leurs bords sont toujours au moins un bloc au-dessus de leur surface, ils ne
    débordent jamais.
- Une **allée de 9 blocs** reste toujours libre et sèche au milieu, de l'arrivée au tunnel du fond :
  elle passe en chaussée sur les lacs. Aucune formation ne l'encombre, ni l'arrivée.
- **Toujours praticable** : la grotte est parcourue depuis l'allée (à pied en montant d'un bloc au
  plus, la tête libre, ou à la nage, jamais dans la lave) ; toute colonne de sol qu'on n'atteint pas
  est rebouchée, et aussi tout creux où l'on tomberait sans pouvoir en ressortir. Les ressources et
  les créatures n'apparaissent que là où l'on va. Vérifié hors du jeu sur 40 grottes
  (`sh tools/check_caves.sh`) : aucune fuite d'eau ou de lave, aucun piège, toutes les arrivées et
  tous les murs atteints.
- **Un tunnel** (5 de large, 5 de haut, éclairé tous les 6 blocs, avec un peu du décor de sa strate,
  rien qui pende de plus d'un bloc) mène à la caverne suivante : il
  monte au besoin au-dessus de l'eau de la strate aquatique, passe une crête où le **mur de fin** le
  bouche, puis descend (au plus un bloc par bloc).

| Strate | Décor | Il faut | Mur de fin |
|---|---|---|---|
| 1 · Plaine | herbe, mousse, terre, racines ; herbes hautes, fougères, fleurs, azalées, lucioles, mousse ; lianes à baies lumineuses, racines pendantes, fleurs de spores, lichen ; nénuphars et algues des lacs ; grenouillères ocre | rien | pioche des dieux niv. 5 |
| 2 · Pierre | pierre, andésite, pavés, tuf, calcite, plaques de gravier ; formations en blocs de spéléothème, spéléothèmes pointus (stalactites et stalagmites effilées), cristaux d'améthyste, lichen luisant ; pierre lumineuse | rien | niv. 15 |
| 3 · Toxique | ardoise des abîmes, sculk, mousse, boue ; tapis de mousse, herbes, fleurs de spores, racines, lichen, pointes effilées ; nénuphars ; grenouillères vertes | **masque à gaz** et **filtres** | niv. 30 |
| 4 · Aquatique | prismarine, sable, gravier, argile, plaques de corail ; algues, grandes algues, kelp, coraux, éventails, cornichons de mer, lichen ; lanternes aquatiques | **scaphandre** complet et **bouteilles d'oxygène** | niv. 50 |
| 5 · Volcanique | pierre noire, basalte, magma, netherrack, plaques de nylium carmin et de sol des âmes ; colonnes de basalte, racines et champignons carmin, vignes pleureuses ; champilumes, lacs de lave | **combinaison thermique** et **cellules de refroidissement** | — |

- La roche est **en couches** (trois blocs sur quatre suivent la couche de leur hauteur), les sols
  **par zones et par plaques**, les formations dans leur propre roche. Des **lumières** dans le sol
  (sous un tapis de mousse dans la Plaine et la Toxique : on voit la mousse, pas la lampe), aux
  plafonds bas et au haut des dômes, et celles du décor (baies, lichen, cornichons, lave).

- La **strate aquatique est noyée** jusqu'à 15 blocs au-dessus de son sol de référence : de l'air ne
  reste que sous le haut du dôme. On y plonge depuis le tunnel, qui reste au sec sur la crête puis
  plonge sur la fin (une vingtaine de blocs sous l'eau) ; on en sort par un tunnel qui remonte
  au-dessus de l'eau (le mur est sur la crête, au sec) avant de redescendre : l'eau ne passe jamais
  la crête. L'arrivée de la strate aquatique est dans son tunnel, au sec.
- Les **lacs de lave** de la strate volcanique sont toujours dans les creux du sol, loin de l'allée
  et de l'arrivée : la lave ne s'en échappe pas, et l'on n'a jamais à la traverser.
- Chaque strate a son **biome** (brouillard et eau à sa couleur).

### Les règles

- **Seules les ressources se cassent** : la roche, les lumières et le décor ne s'entament même pas.
  Rien ne se pose, rien n'explose, ni seau ni briquet.
- **Les ressources repoussent** : une ressource cassée réapparaît ailleurs dans la strate, 20 à 60
  secondes plus tard, et pas forcément la même — parfois une **géode**, parfois un **buisson d'XP**
  (posé sur la mousse). Sa case se rebouche dès que personne ne s'y tient, **avec le bloc qui était là**
  (la roche de sa couche, le sol de sa zone, la pierre de sa formation) : la grotte ne se couvre pas de
  rustines ; le buisson parti, son sol d'origine reprend la place de la mousse. **Plus on descend, plus
  elles sont rares** : de 120 en place à la fois (Plaine) à 80 (Volcanique). En revenant, les
  ressources qui manquent repoussent en quelques secondes.
- **Les quatorze ressources dans chaque strate** (demandé par le joueur le 2026-12-02, d'après la
  Plaine de l'écran des strates de la V13, qui montre ses quatorze minerais) : les treize minerais et
  le buisson d'XP, sauf dans la strate aquatique, où le buisson ne pousse pas sous l'eau ; et des
  géodes partout, la Plaine comprise (comme la V13, depuis le 2026-12-02, presque toutes communes). Chaque
  strate garde les siennes en nombre ; celles du fond y sont **très rares en haut**, celles du haut
  rares en bas. L'écran des strates les range des plus fréquentes aux plus rares, comme la V13, et
  donne leur chance (une décimale sous 10 %) ; le contremaître ne cite que les principales (4 % et
  plus). Part de chaque ressource dans ce qui repousse :

  | Ressource | Plaine | Pierre | Toxique | Aquatique | Volcanique |
  |---|---|---|---|---|---|
  | Charbon | 27 % | 13 % | 3 % | 1,5 % | 0,8 % |
  | Fer | 24 % | 19 % | 7,5 % | 2,5 % | 1,2 % |
  | Redstone | 13 % | 12 % | 5,6 % | 2 % | 1 % |
  | Buisson d'XP | 15 % | 8,5 % | 7,4 % | — | 0,8 % |
  | Or | 8,4 % | 15 % | 10 % | 7,3 % | 1,5 % |
  | Améthyste | 4,7 % | 13 % | 16 % | 9,2 % | 1,2 % |
  | Titane | 1 % | 2 % | 19 % | 13 % | 7,4 % |
  | Émeraude | 0,8 % | 4,7 % | 7,5 % | 9,1 % | 1,2 % |
  | Diamant | 0,6 % | 1,2 % | 8,4 % | 13 % | 11 % |
  | Paladium | 0,5 % | 0,8 % | 1,5 % | 18 % | 13 % |
  | Findium | 0,3 % | 0,5 % | 0,8 % | 7,3 % | 13 % |
  | Invoker | 0,2 % | 0,4 % | 0,5 % | 1 % | 9,2 % |
  | Trixium | 0,2 % | 0,3 % | 0,4 % | 0,8 % | 11 % |
  | Paladium vert | 0,2 % | 0,3 % | 0,4 % | 0,7 % | 13 % |
  | Géode | 5 % | 8,6 % | 12 % | 15 % | 15 % |

- **L'XP de Mineur suit le barème fixe de la V13**, quel que soit le niveau :

  | Ressource | XP | Ressource | XP |
  |---|---|---|---|
  | Charbon | 9 | Améthyste | 36 |
  | Fer | 16 | Titane | 43 |
  | Buisson d'XP | 17 | Émeraude | 43 |
  | Redstone | 18 | Diamant | 50 |
  | Or | 26 | Paladium | 64 |
  | Géode | 28 | Findium | 90 |
  | Créature | 10 | Invoker | 105 |
  | | | Trixium | 120 |
  | | | Paladium vert | 135 |

- **La pioche des dieux gagne autant d'XP que la ressource** (au lieu d'un point par bloc).
- **Le mur de fin** ne cède qu'à la pioche des dieux du bon niveau (5, 15, 30, 50, niveau affiché),
  et la strate suivante reste ouverte pour de bon. Il **s'effondre** comme dans la V13
  (`PassageCollapse`, `MinerPassageManager` dans la V13) : frappé, il gronde 24 ticks (un raclement
  de pierre toutes les 4 ticks, de plus en plus fort et de moins en moins grave, des fissures de la couleur de la
  strate suivante, la caméra qui tremble de plus en plus et se resserre), puis cède dans un fracas
  (explosion, golem de fer, enclume, ses éclats, la caméra secouée) ; un niveau puis une orbe
  d'expérience sonnent ensuite. « STRATE DÉBLOQUÉE » et le nom de la strate s'affichent alors sur une
  lueur de sa couleur, entre deux losanges (`PassageEffects`, `UIJobsMinerPassage`). Devant le mur,
  la bonne pioche en main : « CLIC GAUCHE » sous le viseur.
- **L'équipement** : sans lui, la strate toxique ronge la vie (l'air est irrespirable), la strate
  volcanique brûle ; dans la strate aquatique, on se noie comme partout. Un filtre et une cellule
  durent 5 minutes, une bouteille d'oxygène 10 minutes (seulement sous l'eau) ; la suivante est
  prise dans le sac quand la précédente est vide. La barre d'action montre le temps qui reste et la
  réserve. Le scaphandre donne la respiration aquatique et la puissance de conduit ; la
  combinaison, la résistance au feu.
- **Des créatures de Paladium** arrivent près du mineur (jusqu'à cinq autour de lui), propres à
  chaque strate (demande du joueur : « ce sont des mobs issus de Paladium ») : les monstres des
  donjons, avec leurs modèles, leurs animations et leurs sons (`Creature`, `RpgSkins.dressNatural`),
  dans leurs couleurs d'origine, leur nom à la couleur de la strate. La liste exacte de Paladium
  n'est ni dans les jars ni sur le wiki ; on prend les créatures de l'élément de chaque strate :

  | Strate | Créatures (part) | Monstre vanilla dessous |
  |---|---|---|
  | Plaine (forêt) | Guerrier de Talikus 50 %, Tireur de Talikus 30 %, Assassin de Talikus 20 % | `zombie_villager`, `skeleton`, `spider` |
  | Pierre (caverne) | Guerrier de Nimbria 40 %, Tireur de Nimbria 25 %, Assassin de Nimbria 20 %, Colosse de Nimbria 15 % | `zombie`, `stray`, `cave_spider`, `zombie` |
  | Toxique | Assassin de Nimbria 30 %, Assassin de Talikus 25 %, Colosse de Nimbria 25 %, Mage de Talikus 20 % | `cave_spider`, `spider`, `zombie`, `witch` |
  | Aquatique (mer) | Guerrier de Manelios 45 %, Tireur de Manelios 30 %, Colosse de Manelios 25 % | `drowned` (le tireur avec un trident) |
  | Volcanique (feu) | Guerrier de Vitalys 30 %, Tireur de Vitalys 25 %, Volant de Vitalys 25 %, Colosse de Vitalys 20 % | `husk`, `bogged`, `blaze`, `husk` |

  Le monstre vanilla garde son IA, ses attaques et son butin (la sorcière, immobile dans les donjons,
  garde ici la sienne). Points de vie : ceux du type dans les donjons (22 le guerrier, 20 le tireur
  et le volant, 18 l'assassin, 30 le mage, 60 le colosse), 15 % de plus à chaque strate ; le colosse
  est grossi (× 1,35), cuirassé, presque impossible à repousser. Le tireur de Manelios lance un
  trident qu'il ne lâche pas ; dans la strate volcanique, toutes résistent au feu. Ni petit zombie
  ni monture. Chacune vaut **10 XP de Mineur**, rien pour les autres métiers. **Mourir ne fait
  rien perdre** : dix secondes d'écran de mort, puis l'arrivée de la strate (ci-dessous, « La mort
  dans les grottes »).
- **Les zones secrètes** : à chaque ressource cassée, une chance sur 220 d'ouvrir une pièce
  derrière une paroi de la strate, avec un **coffre** (lingots, gemmes, géodes, recharges, plus
  riche en profondeur). Le mur s'effondre dans un fracas (des éclats de sa roche, comme le
  `crumble` de la V13) ; le chat dit dans quelle direction et à combien de blocs, des particules en
  marquent l'entrée ; elle se **referme au bout de 20 minutes**, avec ce qui reste dans le coffre.
- **Le coffre secret de la V13** (`SecretChestBlock`, `BlockMinerChest` dans la V13) : la caisse
  rouge et or du jar, sa serrure vers l'entrée ; incassable, vingt-sept cases comme un coffre, le
  titre « Coffre secret ». Son couvercle se lève le temps qu'on regarde dedans et des bulles s'en
  échappent (l'animation `oppening` du jar, deux fois et demie plus vite, comme dans la V13), puis il
  retombe en 0,35 seconde (`SecretChestRenderer`).
- **La boussole de salle** (`RoomCompassHud`, `UIJobsMinerRoomCompass` dans la V13) : tant que le
  coffre de la zone ouverte n'est pas vide, à droite de l'écran (sous la carte d'état et les effets),
  un losange sombre cerclé de vert où tourne la flèche vers l'entrée, la distance (« 12 BLOCS ») et
  « SALLE OUVERTE ». Elle n'apparaît que dans la strate de la zone (ou tout près de son entrée), en
  fondu ; elle s'efface quand le coffre est vide (et revient s'il se remplit), quand la zone se
  referme ou hors de Fallendor. Le serveur ne lui envoie la cible que quand elle change
  (`RoomGuide`).

### Les géodes et l'équipement

- **Géode** → **broyeur** ou **concasseur de géodes** : elle ressort **pré-ouverte** → clic droit :
  son butin, parfois un **endium tellurique** → à l'établi, une **pépite d'endium** (comme dans la
  V13).
- **Les raretés** de la V13 (`GeodeRarity`, couleurs de `MinerGeodeRarity`) : chaque géode de grotte
  tire la sienne à sa pose, selon sa strate (nos poids, la configuration des serveurs de Paladium
  n'étant pas dans le jar) :

  | Strate | Commune | Rare | Épique | Légendaire |
  |---|---|---|---|---|
  | 1 Plaine | 92 % | 8 % | — | — |
  | 2 Pierre | 80 % | 17 % | 3 % | — |
  | 3 Toxique | 60 % | 30 % | 9 % | 1 % |
  | 4 Aquatique | 45 % | 35 % | 16 % | 4 % |
  | 5 Volcanique | 30 % | 38 % | 24 % | 8 % |

  Cassée, elle donne la géode de sa rareté (un objet par rareté, nommé à sa couleur), qui garde la
  strate d'où elle vient (composant `dohy:geode_stratum`, montré dans sa description). Les coffres
  des zones secrètes donnent des géodes de leur strate, chacune à sa rareté.
- **Le broyeur de géodes** de la V13 (`GeodeCrackerBlock`, deux blocs de haut, tourné vers qui le
  pose, son foyer au dos, comme dans la V13) : une géode fermée dans son étau (une seule, de
  n'importe quelle rareté), le bouton **RESSERRER**, deux secondes ; l'étau se referme, la géode se fissure, et elle ressort
  **pré-ouverte**, avec sa rareté et sa grotte. La case reste verrouillée le temps du broyage (comme
  dans la V13) ; un entonnoir peut y poser une géode et reprendre la pré-ouverte. Son écran reprend
  celui de la V13 (ses quatre lignes d'état, l'étau du jar) ; son modèle joue l'animation de la V13
  (le levier, la géode qui se fend, la fumée) le temps du broyage.
- **Une géode pré-ouverte** (un objet par rareté) en main, clic droit : son butin saute devant le
  joueur (lui seul peut le ramasser) dans un bruit de verre, et elle est consommée. Il dépend de sa
  grotte (cinq paliers) et de sa rareté (nombre de tirages, poids des paliers, chance d'un endium
  tellurique en plus) ; sa description donne le butin possible, comme dans la V13. Le bonus de
  butin du concasseur (ci-dessous) multiplie chaque quantité, l'arrondi tiré au sort. Les tables des
  serveurs de Paladium sont dans leur configuration, pas dans le jar ; voici les nôtres
  (`GeodeLoot`) :

  | Grotte | Palier 1 | Palier 2 | Palier 3 | Palier 4 | Palier 5 |
  |---|---|---|---|---|---|
  | 1 Plaine | 2–4 fer | 1–3 améthyste | 1–2 titane | 1–2 or | 1 diamant |
  | 2 Pierre | 3–6 fer | 2–4 améthyste | 1–3 titane | 2–4 or | 1 diamant |
  | 3 Toxique | 3–6 améthyste | 2–4 titane | 1–3 paladium | 1 paladium vert | 1 diamant |
  | 4 Aquatique | 3–5 titane | 2–4 paladium | 1 findium | 1–2 paladium vert | 1–2 diamants |
  | 5 Volcanique | 2–4 paladium | 1–2 findium | 1–2 paladium vert | 1 trixium | 1–2 diamants |

  | Rareté | Tirages | Paliers 1 à 5 (par tirage) | Endium tellurique en plus |
  |---|---|---|---|
  | Commune | 2 | 45 / 30 / 15 / 10 / 0 % | — |
  | Rare | 3 | 25 / 30 / 25 / 15 / 5 % | 1 % |
  | Épique | 3 | 10 / 20 / 30 / 28 / 12 % | 4 % |
  | Légendaire | 4 | 5 / 10 / 25 / 35 / 25 % | 12 % |
- **Le concasseur de géodes** de la V13 (`GeodeCrusherBlockEntity`, la logique de
  `TileEntityMinerGeodeCrusher`) : un clic droit sur n'importe laquelle de ses six cases ouvre son
  écran — trois cases de géodes fermées, une de **fuel** (le charbon mixte de paladium : une charge
  pour **seize géodes**), **douze sorties** et **trois modules**. Tant qu'il a une géode, du fuel et
  la place de la rendre, il en pré-ouvre une toutes les **trois secondes**, sa roue tournant le temps
  du travail. Sans le module de stockage, seules les trois premières sorties servent (les neuf autres
  sont verrouillées tant qu'elles sont vides). Une géode fermée, du fuel ou un module en main, clic
  droit sur la machine : ils vont dans leurs cases. Comme dans la V13, un entonnoir y pose les
  géodes par le haut et le fuel par les côtés, et rien n'en sort. Son écran reprend celui de la V13 :
  la presse qui se referme sur la géode en cours, la vitesse, le bonus de butin, les géodes en
  attente et le fuel restant. Cassé, il rend son contenu.

  | Module (une case chacun) | Effet (`MinerUpgradeType`) |
  |---|---|
  | Production | une géode en 2,75 s au lieu de 3 (durée divisée par 1,1) |
  | Stockage | 9 emplacements de sortie de plus (12) |
  | Butin | +10 % de butin sur chaque géode pré-ouverte (`dohy:geode_bonus`) |

  Il ne broie plus en endium tellurique : comme dans la V13, l'endium tellurique ne vient plus que du
  butin des géodes, et il donne une pépite d'endium au lieu d'un fragment (voir `BALANCE.md`).
- Les recettes de la V13 :

  | Objet | Recette |
  |---|---|
  | Masque à gaz (celui de DoHy, seconde recette) | 2 lingots de fer, 1 titane compressé, 2 verres, 1 charbon de bois |
  | Filtre à gaz | papier, charbon de bois, ficelle |
  | Casque de scaphandre | 6 lingots de paladium, 2 titanes compressés, 1 verre |
  | Plastron de scaphandre | 4 paladiums compressés, 3 lingots de paladium, 1 réservoir en paladium |
  | Jambières de scaphandre | 3 lingots de paladium, 2 bouteilles d'oxygène, 2 titanes compressés |
  | Bottes de scaphandre | 2 lingots de paladium, 2 améthystes compressées |
  | Bouteille d'oxygène | 6 verres, 1 lingot de titane, 1 fiole vide, 1 tuyau en paladium |
  | Casque thermique | 3 obsidiennes de lave, 2 blocs de paladium vert |
  | Plastron thermique | 4 blocs de paladium vert, 3 obsidiennes de lave, 1 amulette de magma |
  | Jambières thermiques | 2 blocs de paladium vert, 1 lingot de paladium, 2 cellules de refroidissement |
  | Bottes thermiques | 2 blocs de paladium, 2 obsidiennes de lave |
  | Cellule de refroidissement (× 4) | glace, seau d'eau, lingot de paladium |
  | Concasseur de géodes (V13) | 2 améthystes compressées, 1 broyeur de géodes, 2 pistons, 1 four en paladium, 3 titanes compressés |
  | Broyeur de géodes (V13) | 5 lingots de fer, 1 piston, 2 pierres |
  | Module de production | 4 modificateurs de vitesse, 4 blocs d'or, 1 paladium compressé |
  | Module de stockage | 4 lingots de titane, 4 coffres, 1 entonnoir |
  | Module de butin | 4 modificateurs de fortune, 4 blocs de diamant, 1 paladium compressé |
  | Pépite d'endium (V13) | 1 endium tellurique |

- **L'apparence de la V13** : textures, modèles 3D et sons du jar **JobsReborn 1.111.1** (Paladium
  Games), repris par `tools/fallendor_assets.py --import` :
  - les **icônes** de tous les objets (le masque à gaz de DoHy prend celle du masque de la V13) ;
  - la **géode de grotte** : une boule de pierre moussue **posée contre la roche** (au sol, sur une
    paroi, au plafond, et dans l'eau de la strate aquatique), grande (12 pixels) ou petite (8), comme
    dans la V13 ; ses deux modèles Bedrock sont traduits en modèles de bloc. Sa roche partie, elle
    tombe ; cassée, sa case reste libre ;
  - le **concasseur** à sa taille : **trois blocs de long et deux de haut**, posé dans le sens du
    regard, sa face (le panneau aux trois voyants) vers qui le pose ; il faut la place de ses six
    cases. Chaque case a la forme de la boîte de la V13 ; un clic sur n'importe laquelle ouvre son
    écran, casser l'une casse la machine (l'objet tombe une fois). Sa roue tourne le temps du travail
    (`GeodeCrusherRenderer`, l'animation `on` du jar). Son icône est rendue depuis son modèle ; la
    presse de son écran (`press_top.png`, `press_bottom.png`) et les icônes de ses modules ;
  - le **broyeur** à sa taille (deux blocs de haut), son animation le temps du broyage
    (`GeodeCrackerRenderer`), son bruit, son icône rendue depuis son modèle ; l'étau de son écran
    (`vise.png`, réduit, en miroir pour la mâchoire de gauche) ; les icônes des géodes pré-ouvertes ;
  - le **coffre secret** : son modèle 3D, son animation d'ouverture et sa texture, son icône rendue
    depuis son modèle (sans les bulles) ; les formes de la **boussole de salle** (la flèche, le
    losange et son cercle), des SVG du jar remplis en PNG blancs ;
  - la lueur de « STRATE DÉBLOQUÉE » (`glow.png`) et le vignettage de la descente (`vignette.png`) ;
  - l'**éclair du Filon riche** (le bouton de boost de la V13, un SVG en pixels) : blanc sur la carte
    de l'écran des strates (`boost.png`, teint), violet dans les effets en cours (`filon_riche.png`) ;
  - la **pioche des dieux** de la V13 : ses vingt apparences (une tous les cinq niveaux), en icône
    dans les inventaires et en 3D dans la main, la dernière animée ; son nom à la couleur de
    l'apparence (voir `PALAMOD.md`, « La pioche des dieux ») ;
  - en **3D dans la main**, au sol et dans un cadre : la cellule de refroidissement, le filtre, le
    masque à gaz, la bouteille d'oxygène (l'icône plate reste dans les inventaires) ;
  - les **armures portées en 3D** : le scaphandre (rouge orange, hublot et bouteilles), la
    combinaison thermique (turquoise, respirateur et cellule dans le dos ; les six bouffées de son
    respirateur montent en boucle, son animation `idle` de la V13 sur 4 s) et le masque à gaz,
    montés sur le modèle du joueur (`BedrockHumanoid`). Si leur modèle ne se lit pas, la couche plate reste
    (celle du PalaMod, recolorée aux teintes de la V13) ;
  - les **bruits d'ambiance** des strates pierre (cailloux, roche), toxique (acide, souffles,
    végétation) et volcanique (bulles, feu, magma, grésillements), une chance sur 125 par tick, par
    leur biome.
- Les grottes passent en **version 3** : chacune est recreusée à la prochaine descente de son
  mineur (une vingtaine de secondes), pour y poser les géodes de la V13.

### Le panneau et l'écran des strates (V13)

- Le **panneau des strates** (`StrataPanelBlock`, `BlockMinerPanel` dans la V13) : le chevalet de la
  V13, trois blocs de haut, posé par la grotte à chaque arrivée, à deux blocs de l'arrivée et en face
  de la borne RETOUR (dans la strate aquatique, contre la paroi ouest de son tunnel), son tableau
  tourné vers l'arrivée. Son modèle 3D et son animation (`idle` : le cristal qui flotte) sont ceux du
  jar (`StrataPanelRenderer`). Il est incassable ; en créatif, il se pose s'il a la place de ses
  trois cases, le tableau vers qui le pose, et casser l'une de ses cases l'enlève entier.
- Un clic droit ouvre l'**écran des strates** (`StrataScreen`, `UIJobsMinerStrata` dans la V13),
  refait d'après la capture du joueur et aux mesures du jar (le fond de l'écran fait 1704 × 944
  pixels en 1920 × 1080, ramenés à 600 unités de large) :
  - à droite, **la carte** : le ciel, puis les cinq bandes peintes de la V13, l'une sous l'autre ; la
    strate choisie en couleur, les autres presque éteintes (elles s'allument et s'éteignent en
    fondu), un liseré de roche entre les strates profondes. Les losanges des strates sont reliés en
    pointillés ; la strate choisie a son halo rouge, ses anneaux et son **étiquette rouge**
    (« STRATE PLAINE »), une strate survolée une étiquette sombre, et un **anneau qui bat** marque
    celle où l'on est. Une strate pas encore ouverte est barrée de **chaînes**, sous un **cadenas** ;
    sa bulle dit le mur à percer et la pioche qu'il faut. Un clic sur une bande la choisit ;
  - à gauche, **la fiche** de la strate choisie : « STRATE 1 », sa bande (assombrie et sous cadenas
    si elle est fermée), son nom en grand (« LES PRAIRIES ENFOUIES », celui de la capture ; ceux des
    autres strates sont de DoHy) et sa description, puis une liste qui défile (molette ou barre) :
    - **PRÉREQUIS** : « ACCESSIBLE À TOUS » pour la plaine ; sinon le mur du fond de la strate
      d'avant à percer et la pioche des dieux qu'il faut, en vert et cochés s'ils sont remplis,
      gris et sous cadenas sinon (la bulle : « Rempli » ou « Manquant ») ;
    - **RECOMMANDÉ** (strates toxique, aquatique et volcanique) : l'équipement contre ses dangers,
      une ligne par pièce, et ce que l'on en a (« Équipement prêt » en vert, sinon « Conseillé ») ;
    - **BOOST DE GROTTE** : le Filon riche (ci-dessous), à sa place dans la liste du jar ;
    - **MINERAIS** et **GÉODES** : des losanges, six par rangée, le nom dessous ; au survol, la chance
      de la case remplace son icône, et la bulle dit sa chance et son XP de Mineur (pour une géode,
      sa part dans la strate et parmi les géodes) ;
    - **MOBS** : une carte par créature, son portrait (son modèle de Paladium de trois quarts, rendu
      par `tools/fallendor_assets.py`) et son nom ; la bulle dit sa chance d'apparition ;
  - en bas, **SE TÉLÉPORTER au point d'accès central** (le bouton rouge de Paladium) envoie à
    l'arrivée d'une strate ouverte (le serveur revérifie, comme pour le contremaître) ; **STRATE
    ACTUELLE / TU ES ICI** en vert là où l'on est ; **VERROUILLÉE / REMPLIS LES PRÉREQUIS
    OBLIGATOIRES** en gris sinon. La croix rouge, en haut à droite, ferme l'écran.
- Le **contremaître** a une carte « Panneau des strates » qui ouvre le même écran depuis le spawn (sans
  anneau de la strate actuelle).
- Les grottes passent en **version 4** : chacune est recreusée à la prochaine descente de son
  mineur, pour y poser les panneaux.

### Les PNJ des strates et leurs commandes (V13)

`StratumOrders` (les « Commandes du Mineur » de la V13, `jobs:miner_quests` : la strate du PNJ qui
la propose, l'objet à livrer, sa quantité et l'XP de Mineur donnée ; l'identifiant est tiré de
l'objet et de la quantité). La V13 lit ces commandes dans la configuration du serveur de Paladium
(absente du jar) et passe par PalaNPC ; ici, les PNJ, leurs mots et les commandes sont de DoHy.

- **Un PNJ par strate**, à l'arrivée, un peu en avant (dans la strate aquatique, au sec, au nord de
  l'arrivée dans le tunnel), tourné vers elle, l'enseigne « COMMANDES » au-dessus : la
  **Prospectrice** (plaine), le **Tailleur de pierre**, la **Chimiste** (toxique), le **Scaphandrier**
  (aquatique) et la **Fondeuse** (volcanique). Ce sont des PNJ du spawn (`SpawnNpc`, rôles
  `CAVE_*`), venus par un poste invisible (`NpcPostBlock`) : jamais sauvegardés, un seul par poste.
- **Un clic droit** : il salue dans le chat (le message de la V13), puis ouvre ses **commandes du
  jour** : trois, tirées des siennes, les mêmes pour tous, qui changent à 5 h. Chacune se livre
  **une fois par jour**, depuis le sac (LIVRER quand on a tout, sinon la barre de ce qu'on a) ; elle
  rapporte **l'XP de Mineur** qu'ont valu, au barème de la V13, les minerais qu'elle demande.

  | Strate | Ses commandes (trois par jour) |
  |---|---|
  | Plaine | 64 charbon (576 XP), 32 fer brut (512), 48 redstone (198), 16 or brut (416), 8 minerais d'améthyste (288) |
  | Pierre | 48 fer brut (768), 32 or brut (832), 16 minerais d'améthyste (576), 8 émeraudes (344), 4 géodes (112), 64 redstone (252) |
  | Toxique | 16 minerais de titane (688), 24 minerais d'améthyste (864), 8 diamants (400), 12 émeraudes (516), 6 géodes (168), 32 or brut (832) |
  | Aquatique | 12 minerais de paladium (768), 12 diamants (600), 24 minerais de titane (1 032), 6 minerais de findium (540), 8 géodes (224) |
  | Volcanique | 12 minerais de findium (1 080), 8 minerais de trixium (960), 6 minerais de paladium vert (810), 8 minerais d'invoker (840), 16 minerais de paladium (1 024), 16 diamants (800) |

- Les grottes passent en **version 5** : chacune est recreusée à la prochaine descente de son
  mineur, pour y poser les PNJ.

### Le boost de grotte : le Filon riche (V13)

`CaveBoost` (`MinerBoostManager` dans la V13). Dans la liste de l'écran des strates, sous les
prérequis, la carte **BOOST DE GROTTE** (l'éclair de la V13, « FILON RICHE ») :

- **Ce qu'il fait** : la grotte garde **deux fois plus de ressources** en place (« Ta grotte
  contient x2 minerais : moins de trajet entre deux coups de pioche ») ; à l'achat, celles qui
  manquent repoussent en quelques secondes, puis chaque ressource cassée repousse jusqu'au double.
  **Les géodes ne changent pas** : une géode tirée pendant le boost n'est gardée qu'une fois sur
  deux, elles restent à peu près aussi nombreuses. À la fin, rien n'est retiré : la grotte revient
  à sa quantité habituelle à mesure qu'on la mine.
- **Le temps ne s'écoule que dans sa grotte** : **30 minutes** passées dans la grotte ; à la surface
  ou ailleurs, le boost est **en pause**. Une icône « Filon riche » dans les effets en cours (l'éclair
  violet, la durée qui reste) le suit dans la grotte et disparaît en pause.
- **Le prix** : **10 000 $** (la V13 le paie en PB, au prix fixé par la configuration du serveur de
  Paladium, absente du jar ; DoHy compte 1 PB pour 1 000 $). **Une heure de boost par jour** au plus
  (le quota de la V13 se compte en temps : deux achats), qui revient à 5 h, heure du serveur.
- **La carte**, d'après la V13 : « Minerais x2 pendant 30 min » et, à droite, le bouton à son prix
  (l'éclair et « 10 000 $ ») quand il est disponible ; « Boost actif » et le temps qui reste
  (violet) ; « En pause : hors de ta grotte » (ambre) ; sinon ce qui l'empêche, en rouge et dans
  l'ordre de la V13 (le bouton grisé) : « Ton Filon riche est déjà actif », « Déjà utilisé
  aujourd'hui, revient dans … », « Disponible dans ta grotte », « Il te manque … $ ». Au survol, la
  bulle « FILON RICHE » : ce qu'il fait, sa durée, ses minerais, ce qui reste aujourd'hui, le temps
  restant, son coût.
- **Les messages** : à l'achat, « Filon riche activé… » (balise, carillon d'améthyste) ; à la fin, celui
  de la V13, « Ton Filon riche est terminé : ta grotte retrouve sa quantité de minerais habituelle. »

### La profondeur, la découverte et la mort (V13)

Demande du joueur : les points « écrans profondeur, découverte et mort, et leurs effets » de la
liste de ce qui manquait face à la V13. Les écrans reprennent les mesures du jar (`UIJobsMinerDepth`,
`UIJobsMinerDiscovery`, `UIJobsMinerDeath`, lus au bytecode, sur un écran de 1920 × 1080 mis à
l'échelle de celui du joueur).

- **La jauge de profondeur** (`DepthHud`) : dans une caverne, à droite de l'écran, de « SURFACE » à
  « BEDROCK », cinquante points (dix par strate), ceux de la strate où l'on est à sa couleur, un
  trait de couleur entre deux strates. Un losange marque où l'on est (sa hauteur dans la caverne),
  avec la profondeur à côté (« Y -134 » : les cavernes mises bout à bout, 76 blocs chacune) et
  « Strate Pierre ». Quand on change de strate, le losange glisse en grossissant et les textes
  s'effacent le temps du trajet ; il respire et lance un anneau toutes les 1,8 s. Elle n'est là ni
  dans les tunnels, ni pendant la descente, ni à la mort, ni l'interface cachée (F1).
- **La découverte d'une strate** (`DiscoveryOverlay`) : à chaque arrivée (l'ascenseur, l'écran des
  strates, `/minage`, la réapparition) et quand on passe d'une strate à l'autre par un tunnel : en
  haut de l'écran, « STRATE 2 » entre deux ornements de sa couleur, puis son nom en grand, lettre par
  lettre, chacune tombant en place en passant du blanc à la couleur de la strate ; dix secondes plus
  tard, tout remonte et s'efface. Après la descente de l'ascenseur, elle attend que l'écran se
  rouvre.
- **Le balayage** (`CaveWorldEffects`, le shader `world.fsh` du jar réécrit pour la 26.2,
  `shaders/post/fallendor_world.fsh`) : en même temps que la découverte, la grotte est noire, ses
  arêtes dessinées à la couleur de la strate, et un anneau part du joueur jusqu'au bout de la vue en
  révélant tout sur son passage (2,4 s), puis l'effet s'efface (0,8 s).
- **La mort dans les grottes** (`CaveDeath`, `MinerDeathManager` dans la V13) : on n'y meurt plus pour
  de bon. Le coup fatal laisse le mineur où il est tombé, la vie pleine, les effets et le feu
  éteints ; pendant **dix secondes**, il ne frappe ni n'est frappé, ne casse, ne ramasse ni ne jette
  rien (l'objet tenu au curseur revient dans le sac) et les créatures le perdent de vue ; puis il
  **réapparaît à l'arrivée de sa strate**, sans rien perdre (mort dans un tunnel : la strate dont il
  approchait). Seul le propriétaire de la grotte, en survie, meurt ainsi ; ailleurs, la règle de
  `KeepOnDeath` tient toujours (on ne perd rien, on réapparaît au spawn).
- **L'écran de mort** (`DeathOverlay`) : un voile sombre, des braises qui montent, un grand losange
  d'acier frappé d'une tête de mort, sa lueur rouge et deux contours qui s'en écartent,
  « TU ES MORT » lettre par lettre, la cause, un conseil, et « RÉAPPARITION DANS 7 SECONDES » (la
  seconde qui change bondit un peu). Les causes et les conseils sont ceux de la V13, d'après le type
  de dégâts : « Chute mortelle » (« Regarde où tu poses les pieds au bord des gouffres. »),
  « Empoisonné par les gaz » (le gaz de la strate toxique : « Porte un masque à gaz avec des filtres
  dans ton inventaire. »), « Terrassé par l'air de la grotte » (la chaleur de la strate volcanique :
  « Porte la tenue de protection de cette strate et garde ses recharges sur toi. »), « Noyé dans les
  profondeurs », « Brûlé vif », « Enseveli sous un éboulement », « Écrasé dans la roche », « Englouti
  par le vide », « Mort de faim », « Tu as succombé » ; tué par une créature : « Terrassé au combat
  par » et son nom, dans la langue du joueur (« Les créatures des grottes frappent fort : équipe-toi
  avant de descendre. »).
- **La caméra de la mort** (`DeathOverlay.camera`, `CameraMixin`) : elle quitte les yeux du mineur et
  recule en trois secondes, en tournant doucement, vers le point d'où l'on voit le mieux l'endroit
  de la chute (le plus dégagé des seize directions, sans traverser la roche ni finir dans l'eau) ;
  le mineur, sa main et l'interface disparaissent, il ne bouge plus. Le monde se délave en
  bleu-gris, un vignettage rouge bat sur les bords, et une **colonne de lumière rouge** monte d'où
  il est tombé, deux losanges tournant au sol (le même shader).
- **Le mur qui s'effondre**, de plus : la lueur de la strate qui monte pendant la charge, l'éclair
  quand il cède et l'onde de choc qui déforme l'image (le même shader).

### L'ambiance des strates (V13)

Demandée par le joueur le 2026-12-02 (« ambiance des grottes »). La V13 règle par zone un profil
d'ambiance — un écran (`AmbienceScreenView`, que dessine le shader `world.fsh`), une brume
(`AmbienceFogView`) et des chutes de particules (`AmbienceFallView`) — depuis la configuration de
ses serveurs, absente du jar (valeurs par défaut : tout à zéro, couleurs blanches). Le shader et sa
logique sont repris ; les valeurs de chaque strate sont celles de DoHy (`CaveAmbience`).

- **Rayons de lumière** (`CaveLightShafts`, d'après `MinerLightShafts`) : jusqu'à six colonnes de
  lumière, du sol au plafond, naissent devant le mineur (à 6–28 blocs, visibles d'où il est, une
  toutes les 1,5 à 4 s), s'allument en 3,5 s, durent 8 à 18 s et s'éteignent en 4,5 s : la lumière
  dans l'air et sa flaque au sol, à la couleur de la strate.
- **Brume de chaleur** : l'image ondule au loin, fort dans la strate volcanique, un peu dans la
  toxique.
- **Reflets de l'eau** (les caustiques de la V13) sur la roche proche, dans la strate aquatique :
  forts sous l'eau, faibles au sec.
- **Halo** autour des lumières (lave, lanternes, champilumes), **teinte** de la strate et
  **vignettage**.
- **Brume** : un brouillard exponentiel, comme celui de la V13 (`GL_EXP`), à la couleur de la
  strate, plus dense dans la toxique.
- **Le bord qui bat** : quand la strate blesse (gaz sans filtre, feu sans refroidissement, plus
  d'air sous l'eau), un liseré à la couleur du danger bat sur les bords, l'image se dédouble et se
  décolore.
- **Ce qui tombe et flotte** (`CaveFalls`, les chutes de la V13 : `AmbienceFallRenderer`) : la V13
  recopiait pour la 1.7.10 les particules des versions récentes du jeu (poussière teintée comme son
  bloc, gouttes, lucioles, pollen, feuilles) ; la 26.2 les a d'origine, on prend les siennes. Ce qui
  est repris de la V13, c'est d'où elles naissent : la poussière et les gouttes **sous la roche du
  plafond** (sous une face libre, teintées comme elle), le reste **autour du joueur**, à une cadence
  par strate (les nôtres) ; le réglage des particules du joueur compte (rien au minimum, un tiers en
  réduit).

  | Strate | Ce qui tombe et flotte |
  |---|---|
  | Plaine | lucioles près du sol, pollen, feuilles qui tombent de la voûte |
  | Pierre | poussière de la roche, gouttes d'eau |
  | Toxique | spores qui flottent et qui tombent, poussière |
  | Aquatique | particules de l'eau, bulles |
  | Volcanique | cendres, cendre blanche, gouttes de lave, poussière |
- Tout glisse vers le profil de la strate où l'on est (1,2 de l'écart par seconde, comme dans le
  jar) ; hors d'une caverne (l'arrivée de l'aquatique, un tunnel), celui de la strate la plus proche.

  | Strate | Rayons | Brume de chaleur | Reflets | Halo | Teinte | Vignettage | Brume (densité) |
  |---|---|---|---|---|---|---|---|
  | Plaine | 0,7, chauds | — | — | 0,35 | 0,35, prairie | 0,25 | 0,55 (0,012) |
  | Pierre | 0,5, froids | — | — | 0,3 | 0,3, gris-bleu | 0,35 | 0,55 (0,015) |
  | Toxique | 0,45, verts | 0,25 | — | 0,4 | 0,5, vert | 0,4 | 0,7 (0,028) |
  | Aquatique | 0,55, bleus | — | 1,6 sous l'eau, 0,5 au sec | 0,4 | 0,55, bleu | 0,45 | 0,6 (0,02) |
  | Volcanique | 0,4, orange | 1 | — | 0,6 | 0,55, rouge | 0,45 | 0,6 (0,02) |

- Les bruits d'ambiance restent ceux des biomes des strates (repris de la V13 plus tôt).

### Administration

- `/fallendor admin info <joueur>` : son emplacement, sa strate ouverte, ses ressources, sa zone secrète.
- `/fallendor admin debloquer <joueur> <1-5>` : ouvre les strates jusqu'à celle-là.
- `/fallendor admin refaire <joueur>` : sa grotte sera recreusée à sa prochaine visite.
- `/fallendor admin landes info|remise` : les Landes (ci-dessous).

### Code

- `fallendor/Fallendor` (entrer, sortir, la seconde de chaque joueur : air, eau, chaleur, repousse,
  zone secrète, créatures ; les ressources cassées, les murs, les crochets d'XP), `FallendorEvents`
  (règles, commande), `CaveShape` (la forme), `CaveBuilder` (le creusement, 320 colonnes par tick),
  `Stratum`, `Creature` (une créature de Paladium ; son modèle est posé par
  `palamod/dungeon/RpgSkins.dressNatural`), `CaveBoost` (le Filon riche), `StratumOrders` (les PNJ des
  strates et leurs commandes ; leurs postes sont posés par `CaveBuilder.npc`), `Resource`, `FallendorData`,
  `ForemanMenu` (le contremaître), `GeodeCrusherBlock`,
  `StrataPanelBlock` (le panneau), `StrataScreens` et `StrataView` (l'écran des strates, côté
  serveur ; `client/fallendor/StrataScreen` pour l'écran), `SecretChestBlock` (le coffre secret),
  `RoomGuide` (la cible de la boussole ; `client/hud/RoomCompassHud` la dessine), `PassageCollapse`
  (le mur qui s'effondre ; `client/fallendor/PassageEffects` pour ses effets), `Elevator`
  (l'ascenseur ; sa cage est posée par `spawn/SpawnBuilder.elevator`), `Descent` (la descente ;
  `client/fallendor/DescentOverlay` pour l'écran ; son `Arrival` dit l'arrivée dans une strate),
  `CaveDeath` (la mort des grottes ; `client/fallendor/DeathOverlay` pour l'écran et la caméra,
  `mixin/CameraMixin`), `DoHyFallendor` (blocs, objets, données) ; `client/fallendor/DepthHud` (la
  jauge de profondeur), `DiscoveryOverlay` (la découverte) et `CaveWorldEffects` (le balayage, la
  mort, le mur qui cède et l'ambiance, sur l'image du monde ; `CaveAmbience` pour les profils des
  strates, `CaveLightShafts` pour les rayons, `CaveFalls` pour ce qui tombe et flotte) ; `mine/KeepOnDeath` (la mort sans perte ailleurs,
  Landes comprises) ; les crochets dans `JobXpEvents` (barème fixe, créatures) et `GodPickaxeItem`.
- Les données, les modèles et les textures provisoires : `tools/fallendor_assets.py`.

## Les Landes (dimension `dohy:landes`, 2026-12-01)

Demande du joueur : « ajoute aussi les Landes », « un monde overworld basique avec Biomes O' Plenty
(monde de farm en surface) avec des structures de spawner pour le métier de chasseur ». Elles
reprennent le calendrier de l'ancienne Mine.

### Le monde

- Le **générateur de l'overworld** (type de dimension `minecraft:overworld`, biomes multi-noise du
  preset overworld) : **TerraBlender** y ajoute les biomes de **Biomes O' Plenty**, comme à
  l'overworld. Les deux mods sont à installer sur le serveur et le client (ils y sont).
- **Les minerais** : ceux du PalaMod viennent d'eux-mêmes (son modificateur de biome vise tous les
  biomes de l'overworld). Ceux du jeu, le zinc de Create et ceux de NTM NEXT, le **datapack de la
  Terre les retire** de tous les biomes de l'overworld : les Landes les reçoivent par des **copies**
  (`placed_feature/landes/…`) qui commencent par le placement `dohy:in_dimension` (`InDimensionFilter`) :
  ajoutées à tous les biomes de l'overworld, elles ne se posent qu'aux Landes, jamais sur la Terre.
  L'émeraude reste aux montagnes, l'or supplémentaire aux badlands, comme dans le jeu.
- **Les salles à spawner du Chasseur** (ci-dessous) sont posées de la même façon.

### Y aller, en revenir

- Le **contremaître** du spawn (menu, carte « Les Landes »), ou `/landes` (Héros).
- On arrive sur une **plateforme** de 7 × 7 en planches de sapin, au sec, près du centre de la
  zone : quatre lanternes, la borne RETOUR, un panneau avec l'heure de la remise à neuf. Elle est
  posée une fois par tranche et gardée sur la dimension.
- **La zone neuve se prépare d'avance** (2026-12-07, après l'audit du serveur) : dès la remise à
  neuf, et au démarrage si la plateforme manque, ses chunks sont demandés par un ticket et générés
  à côté du fil du serveur, un essai de sol à la fois. Avant, le premier joueur de la tranche les
  faisait générer d'un coup : **10 à 15 secondes de gel du serveur** (« Can't keep up », les 2, 3,
  4 et 6 décembre). Qui demande les Landes pendant la préparation lit « Les Landes se préparent :
  tu y seras dans quelques secondes » et part dès que la plateforme est posée. Si les chunks ne
  viennent pas en deux minutes, ils sont chargés d'un coup, comme avant.
  `/fallendor admin landes info` dit « en préparation (essai n/15) » pendant ce temps.
- **L'arrivée sans gel** : le premier tick d'un joueur dans une autre dimension lisait encore le
  bloc qui le portait dans l'ancienne (`Entity.mainSupportingBlockPos`, gardé par le jeu jusqu'au
  prochain pas), aux mêmes coordonnées : aux Landes, un chunk lointain jamais généré, que le
  serveur générait d'un coup derrière toute la file de la zone (11 s de gel en CI, le reste des
  gels du serveur). `world/SupportingBlockReset` l'oublie à chaque changement de dimension, pour
  toutes les dimensions. Et la plateforme est tenue chargée avant chaque départ et dix secondes
  après : si elle ne l'est pas (après un redémarrage), le joueur lit « Les Landes se chargent » et
  part la seconde suivante.

### Les règles

- **Remise à neuf toutes les cinq heures**, à 5 h, 10 h, 15 h, 20 h et 1 h (heure de Paris) : une
  nouvelle zone de **2 000 × 2 000 blocs**, 20 000 blocs plus loin ; annonce à 10, 5 et 1 minute,
  puis retour au spawn. Qui se reconnecte dans une zone passée est ramené au spawn ; les fichiers des
  zones passées sont effacés au démarrage suivant. Un redémarrage ne remet rien à neuf.
- **Mourir ne fait rien perdre** ; **pas de point de réapparition** aux Landes (lit, ancre).
- Les **créatures du monde** apparaissent comme à l'overworld ; celles des spawners des salles,
  non (la règle de l'ancienne Mine).
- **La pierre donne sa cobblestone** : la règle de l'ancienne Mine (« la pierre ne donne rien »)
  venait d'un monde tout en roche qu'on creusait sans fin ; les Landes sont un monde de surface.

### Les salles à spawner du Chasseur (2026-11-28, aux Landes depuis le 2026-12-01)

Demande du joueur : « dans la mine ajoute la génération des spawners à mobs (uniquement des
spawners pour les mobs des métiers de chasseur et alchimiste), un taux assez commun mais pas trop ».

> **L'après-midi, plus aucune créature n'en sort** : « désactive l'apparition des mobs ». Les salles
> et leurs spawners restent, pour le marteau des cavernes (une âme par spawner, voir plus bas) et
> l'XP de Chasseur d'un spawner cassé ; ce qui suit sur les créatures décrit le tirage des spawners,
> qui ne font rien naître. La règle a suivi les salles aux Landes (`Landes.onJoin`) : les créatures
> du monde y apparaissent comme à l'overworld, celles des spawners non.

- **Une salle close** de 7 × 7 sur 4 de haut, taillée dans la roche comme les cryptes de la
  dimension du Mineur, le spawner du jeu au milieu. On la trouve en creusant, ou au **détecteur de
  spawners** : une ou deux dans ses 9 chunks, en moyenne.
- **Le taux** : entre y = −48 et 112, là où la roche enferme la salle (jamais à l'air libre). À la
  Mine, toute en roche, une chance sur six par chunk donnait **142 salles sur 29 × 29 chunks** (une
  tous les six chunks). Aux Landes, les grottes et les nappes du monde refusent un essai sur
  deux (67 salles sur 12 × 12 chunks à un essai par chunk, mesuré le 2026-12-01) : **une chance sur
  trois par chunk** y redonne le taux de la Mine, une salle tous les six chunks environ. Aucune à
  moins de 24 blocs du centre de la zone.
- **Les créatures**, tirées sur 100, toutes dans les tables d'XP du Chasseur ou de l'Alchimiste :

  | Créature | Part | Métiers | La salle |
  |---|---|---|---|
  | Zombie | 15 | Chasseur | crypte de pierre taillée, toiles, une tête sur un socle |
  | Squelette | 13 | Chasseur | ossuaire d'ardoise, piliers d'os, un crâne |
  | Araignée | 12 | Chasseur, Alchimiste | nid de toiles |
  | Araignée venimeuse | 9 | Chasseur, Alchimiste | galerie de mine boisée : cadres, rails, toiles |
  | Creeper | 8 | Chasseur | sanctuaire de grès aux piliers ciselés |
  | Sorcière | 5 | Chasseur, Alchimiste | laboratoire : bibliothèque, chaudron, alambic, établi |
  | Cube de magma | 5 | Alchimiste | forge de pierre noire, braises au sol, colonnes de basalte |
  | Blaze | 3 | Chasseur, Alchimiste | autel de briques du Nether, verrues sur sable des âmes |
  | Vache | 7 | Chasseur | étable d'épicéa, foin, abreuvoir |
  | Cochon | 7 | Chasseur | porcherie de palétuvier dans la boue, carottes |
  | Mouton | 6 | Chasseur | bergerie de bouleau, laine, foin, abreuvoir |
  | Poule | 6 | Chasseur | poulailler d'acacia, nids de foin, perchoir |
  | Lapin | 4 | Chasseur | terrier de boue séchée sous les racines, carottes |

- **Les monstres dans le noir, les bêtes à la lumière** : un spawner ne fait naître un monstre qu'à
  une lumière nulle (le cube de magma et le blaze s'en passent) ; une bête veut de l'herbe sous les
  pattes et plus de 8 de lumière : ses salles ont un sol d'herbe et quatre lanternes au plafond.
- **Écartés** : les boss (dragon, wither, warden, gardien ancien) ; le gardien, le ghast, le
  shulker, la brute piglin, l'enderman et le squelette wither, créatures de l'eau, du Nether ou de
  l'End ; la chauve-souris et le cube de soufre ; le serpent, l'escargot et l'éléphant du PalaMod
  (appâts et monture des familiers).
- **Des spawners de donjon** : le marteau des cavernes y prend une âme (zombie, squelette,
  araignée, araignée venimeuse, sorcière, creeper, vache, cochon), le casser donne 1 250 XP de
  Chasseur à partir du niveau 40, et une créature qui en sort ne rapporte qu'un quarantième de son
  XP de métier : les règles de toujours.
- **L'araignée venimeuse de spawner** (corrigé le même jour, `world/SpawnerBirth`) : NeoForge note
  le type d'apparition d'une créature dans `Mob.finalizeSpawn`, que l'araignée venimeuse n'appelle
  pas. Sortie d'un spawner, elle n'avait donc pas de type : la Mine la refusait (salle vide en jeu,
  toutes les autres peuplées), et le Chasseur la payait plein tarif au lieu du quarantième, partout,
  spawners customisés compris. Toute créature de spawner porte désormais l'étiquette
  `dohy.spawner`, posée à la fin de son apparition ; la Mine, la dimension du Mineur et l'XP de
  métier la lisent.
- **Les matériaux** évitent la pierre, l'ardoise des abîmes, l'andésite, la diorite, le granite, le
  tuf et la calcite : les minerais, posés après les salles, les remplaceraient, et le lichen
  luisant y pousserait, dont la lumière suffit à éteindre une salle à monstres.

### L'ancienne Mine (2026-11-13 au 2026-12-01)

Un monde de minage public tout en roche (« uniquement sous terre »), remis à neuf toutes les cinq
heures, sans créature, où la pierre ne donnait rien. Les Grottes de Fallendor en reprennent le
minage, les Landes le calendrier, la mort sans perte et les salles à spawner. La dimension
`dohy:mine` reste enregistrée, vide (`mine/LegacyMine`) : un joueur déconnecté là-bas est ramené
au spawn, et ses fichiers sont effacés au démarrage.

### Code (Landes)

- `mine/Landes` (calendrier, zone en cours, plateforme, règles, ménage des fichiers, commande
  d'administration), `DoHyLandes` (le placement `dohy:in_dimension`, la plateforme gardée),
  `InDimensionFilter`, `LegacyMine`, `MineSpawnerRoomFeature` et `MineFeatures` (les salles).
- `tools/fallendor_assets.py` écrit la dimension, les copies de minerais, les tags et les
  modificateurs de biome ; `tools/mine_ntm_ores.py` récrit les copies de NTM NEXT depuis son jar.

## Applied Energistics 2 sur le serveur (2026-12-03)

Demande du joueur : « Peux-tu aborder la partie Applied Energistic ? », puis « AE2 dans le reste
du serveur » (et rien de plus pour le coéquipier). AE2 26.2.1-alpha tourne sur le serveur avec
GuideME et AE2 Wireless Terminals. DoHy ne l'exige pas : il compile contre AE2 26.2.1-alpha
(`compileOnly`, Maven de Modrinth) et le déclare facultatif ; sans AE2, il n'enregistre rien de ce
qui en dépend (`compat/ae2/Ae2Compat.loaded()`). Avec AE2, il ajoute les disques de stockage Paladium
(ci-dessous). Fiche « AE2 » de l'encyclopédie (Technique).

### Ses matières

- **Le quartz certus** : sur la Terre, les quatre mines de quartz (Spruce Pine, Diamantina, Hot
  Springs, Madagascar ; `/gisements quartz`) ont des **géodes de quartz certus** semées de quartz
  bourgeonnant (voir « Ce que ça change en jeu »). Aux Landes, chaque météorite en a aussi. Un bloc
  de quartz certus et un cristal chargé jetés dans l'eau donnent un quartz bourgeonnant abîmé
  (recette de transformation d'AE2) : une ferme se recrée ailleurs.
- **Les météorites** : pierre céleste, quartz bourgeonnant (jusqu'au parfait) et, au cœur, le
  **cube mystérieux** qui donne les quatre presses de l'inscripteur, les seules qu'on ne fabrique
  pas (elles se copient ensuite à l'inscripteur, avec un bloc de fer). C'est une structure d'AE2
  (`ae2:meteorite`, biomes `#minecraft:is_overworld`), posée à la génération des chunks : une chance
  sur deux par carré de 32 chunks (`random_spread`, espacement 32, séparation 8). **La carte de la
  Terre**, faite d'avance, n'en a pas : ses chunks ne se génèrent plus. **Les Landes** (générateur de
  l'overworld, une zone neuve de 2 000 × 2 000 blocs toutes les cinq heures) en ont six à huit par
  zone ; la boussole à météorites d'AE2 montre la plus proche. Les fichiers `compass_*.dat` d'AE2
  dans les données des Landes, sur le serveur, montrent qu'il s'en est déjà formé.
- **L'énergie** : la chambre à vibrations d'AE2 brûle du combustible ; l'**accepteur d'énergie**
  prend le FE, du **biogénérateur** de DoHy posé contre lui (il pousse son énergie à tous ses
  voisins qui en prennent) ou d'un câble de NTM NEXT (5 HE = 1 FE).

### Au shop et au métier de Mineur

- **Au shop** (`data/rates.csv`, prix régénérés par `tools/gen_prices.py`) : le **cristal de quartz
  certus** dans « Fermes auto » (tier FARM, 1 200 par heure : deux fois le débit de l'éclat
  d'améthyste, qui pousse de la même façon, parce que les accélérateurs de croissance d'AE2 le
  pressent ; prix de base 15 $, 60 $ à l'achat) et la **pierre céleste** dans « Trouvables » (tier
  FOUND, 2 400 par heure : une météorite en donne des centaines ; 17 $, 68 $ à l'achat). Le
  cristal de fluix n'y est pas : il se fait de quartz certus, de redstone et de quartz du Nether,
  et son prix ne ferait que rejouer le leur. Ni les presses : les météorites des Landes en donnent.
- **Mineur** (`tools/bedrock_jobs.py`, liste `EXTRA`, puis `data/job_progression.json`) : la
  **grappe de quartz certus** rapporte 5 XP, comme la grappe d'améthyste ; le **bloc de pierre
  céleste** 6, comme l'obsidienne, de même dureté. Dès le niveau 0 ; un bloc posé par un joueur ne
  rapporte rien, comme partout. Au passage, les huit plants minéraux du Botaniste, ajoutés à la main
  dans `job_progression.json`, entrent dans `EXTRA` : une régénération les effaçait.
- **Le silicium au palafurnace** : le palafurnace cuit avec les recettes du four, celles d'AE2
  comprises : la poudre de quartz certus y devient du silicium, plus vite avec ses améliorations,
  et un bus d'import d'AE2 en prend la sortie par le dessous.
- Vérifié en jeu (captures v53 et v55, AE2 chargé) : les objets d'AE2 nommés ici existent ; prix
  chargés (quartz certus 15 $ / 60 $, pierre céleste 17 $ / 68 $ ; 64 cristaux se vendraient
  1 427 $, 64 pierres 1 304 $) ; Mineur : une grappe de quartz certus +5 XP, une pierre céleste +6,
  une pierre céleste posée par le joueur puis cassée +0 ; quatre poudres de quartz certus et du
  charbon au palafurnace (par la capacité) : deux silicium en 450 ticks.

### Les machines du PalaMod et l'entonnoir en paladium

- Les machines et les coffres du PalaMod n'étaient que des inventaires du jeu : un entonnoir les
  remplissait, mais un bus d'AE2, un entonnoir de Create ou un convoyeur de NTM NEXT, qui passent
  par la **capacité d'objets de NeoForge**, ne les voyaient pas. `PalaCapabilities` l'ouvre sur le
  palafurnace, le cobblebreaker, le crusher, le totem des fleurs, le contrôleur de spawners, la
  presse et la machine à caractères, le scanner de gènes et la centrifugeuse, la machine à
  croquettes, la boîte à golem et les coffres. **Les mêmes faces que les entonnoirs** : un bus
  d'import ne prend que ce qu'un entonnoir prendrait (les particules du cobblebreaker, pas sa
  cobblestone ; le combustible du palafurnace, jamais par le dessous). Restent fermés,
  volontairement : le broyeur, la palaforge, la palamachine et le créateur d'alchimie (travaillés à
  la main) et le coffre-fort des gadgets.
- **L'entonnoir en paladium** passe d'abord par un inventaire du jeu, comme avant ; à défaut, par la
  capacité du bloc : il remplit et vide les blocs d'AE2 (coffre en pierre céleste, interface,
  inscripteur, chargeur), les tiroirs, les machines de Create.
- Détails : `docs/PALAMOD.md`, section 61.

| Vérifié en jeu (captures v52, avec AE2 26.2.1-alpha et GuideME chargés) | Résultat |
|---|---|
| Palafurnace : minerai par le haut, charbon par le côté | 8 et 8 entrés |
| Palafurnace : minerai par le dessous, dans les deux sens | refusé (0 et 0) ; le dessous ne montre que la sortie et le combustible |
| Entonnoir vanilla sous le palafurnace (il passe désormais par la capacité) | 3 lingots de fer sortis, le charbon reste |
| Cobblebreaker (les faces du socle) : cobblestone, terre, reprendre la cobblestone, une sortie | 64 entrés ; 0 ; 0 ; 5 sortis |
| Coffre en améthyste : 100 terre entrés, 40 repris | 100 et 40 |
| Palaforge | pas de capacité |
| Entonnoir en paladium : coffre → coffre en pierre céleste d'AE2 (qui n'est pas un inventaire du jeu) | 32 lingots de fer et 20 redstone passés |
| Entonnoir en paladium : coffre en pierre céleste → coffre | 16 lingots d'or passés |

Pas essayé : un vrai bus ou une interface d'AE2 branchés sur un réseau (ils demandent la même
capacité, par les mêmes appels que l'essai), Create et NTM NEXT.

### Les disques de stockage Paladium (2026-12-06)

Demande du joueur : « Pour la partie applied energistic que propose tu ? », puis « 2 et 3 » (la
proposition 2 : des disques plus grands que le 256k d'AE2, aux métaux de Paladium).

| Disque | Capacité | Un seul type, au plus | À vide |
|---|---|---|---|
| 256k d'AE2 (pour comparer) | 262 144 octets | 2 080 768 objets | 2,5 AE/t |
| Améthyste (1M) | 1 048 576 octets | 8 323 072 objets | 3 AE/t |
| Titane (4M) | 4 194 304 octets | 33 292 288 objets | 3,5 AE/t |
| Paladium (16M) | 16 777 216 octets | 133 169 152 objets | 4 AE/t |
| Endium (64M) | 67 108 864 octets | 532 676 608 objets | 4,5 AE/t |

- **Comme les disques d'AE2** (`BasicStorageCell`) : 63 types, 8 octets par type et par k, 8 objets
  par octet ; ×4 par palier. Dans le lecteur ME, chacun montre sa couleur (modèles
  `drive_<métal>_item_cell`) ; dans l'inventaire, leur voyant prend la teinte d'état d'AE2 (vert à
  vide, puis bleu, orange, rouge).
- **Le composant** : trois composants du palier d'en dessous (le composant 256k d'AE2 pour
  l'améthyste), un processeur d'ingénierie, du verre de quartz et quatre lingots du métal — la
  forme des recettes de composants d'AE2, les lingots à la place de la redstone.
- **Le disque** : le composant dans un boîtier de stockage ME (sans forme), ou avec ses matériaux
  (verre de quartz, redstone, fer et un lingot du métal, la forme du disque d'AE2). Vide, accroupi +
  clic droit, il se rend en boîtier et composant (recette `ae2:storage_cell_disassembly`).
- Les 16 recettes (`data/dohy/recipe/ae2/`) portent la condition `neoforge:mod_loaded` d'AE2.
  Textures dessinées pour DoHy à la palette des lingots : AE2 est sous licence CC BY-NC-SA, rien
  n'en est copié (ses identifiants seuls : la teinte `ae2:storage_cell_state`, ses objets).
- AE2 est en alpha : une mise à jour qui changerait le constructeur des disques empêcherait DoHy de
  démarrer. Avant de mettre AE2 à jour sur le serveur, vérifier en CI (`ui-shots`).

| Vérifié en jeu (captures CI, AE2 26.2.1-alpha, GuideME et JEI chargés) | Résultat |
|---|---|
| Un disque rempli d'un seul type de pierre | les capacités du tableau, à l'objet près |
| 80 objets différents proposés à un disque | 63 gardés |
| Lecteur ME alimenté : améthyste vide, titane à moitié, paladium plein, endium vide, 256k d'AE2 | réseau en ligne ; 149 553 152 pierres vues (paladium + titane) ; 50 000 000 terres rangées en plus |
| Accroupi + clic droit sur un disque en paladium vide | un boîtier de stockage ME et un composant en paladium |
| Recettes chargées | 16 sur 16 ; JEI montre le composant et le disque (forme et boîtier) |

### AE2 dans la progression : succès, contrats à livrer, plan du réseau (2026-12-06)

Demande du joueur : « 2 et 3 » (la proposition 3 : AE2 dans la progression — des succès, des
contrats, un plan « Réseau ME de départ » dans Aide › Plans). Rien de cela n'existe sans AE2.

- **Cinq succès**, onglet Autres (`AchievementCatalogue.ae2`) :

  | Succès | Étapes | Prime |
  |---|---|---|
  | Venu du ciel | de la pierre céleste ; une presse d'inscripteur ou le cube mystérieux | 50 000 $ |
  | Silicium et circuits | un processeur logique, un de calcul, un d'ingénierie | 50 000 $ |
  | Premier réseau ME | un lecteur ME ; une borne ME ; ouvrir une borne sur un réseau en ligne | 50 000 $ |
  | Plus grand que 256k | un disque en améthyste (1M) | 50 000 $ |
  | Archiviste d'endium | les quatre disques Paladium | 1 000 000 $ |

  Un objet compte s'il a été fabriqué, posé ou porté une fois (`got` : statistiques du jeu et
  inventaire relevé toutes les cinq secondes) : un processeur sort de l'inscripteur, pas de
  l'établi. « Ouvrir une borne en ligne » : `compat/ae2/Ae2Progress` regarde chaque seconde l'écran
  ouvert ; une borne posée sur un câble ou une borne sans fil, sur un réseau alimenté dont le canal
  est attribué (le coffre ME et la cellule portable, qui ne voient que leur disque, ne comptent
  pas). Si une mise à jour d'AE2 déplaçait ses classes, la vérification s'arrête, notée une fois au
  journal, sans rien faire tomber.
- **Les contrats à livrer** : un nouveau type de contrat, `DELIVER`. Il ne se remplit pas en jouant :
  sur l'écran des contrats, sa carte dit « sur toi : n » et, si le joueur porte ce qu'il demande, un
  clic le livre (le sac et la barre, ni l'armure ni la main gauche), en une ou plusieurs fois.
  Seulement ce contrat-là : un autre qui demanderait la même chose ne compte pas les mêmes objets.
  Deux contrats du jour : **livrer 64 silicium** et **livrer 16 processeurs** (tag
  `#dohy:ae2_processors`, les trois, aux entrées facultatives). Un champ `requires` du fichier des
  contrats (`data/contracts.json`) : la liste des mods sans lesquels le contrat ne se tire pas.
- **Le plan « Réseau ME de départ »** (`/plan reseau_me`, Aide › Plans, fiche AE2) : une source
  d'énergie, une cellule d'énergie et un lecteur ME, côte à côte (les blocs d'AE2 se branchent par
  leurs faces). Deux variantes : la **chambre à vibrations** (3 blocs, 3 x 1 x 1) ou le
  **biogénérateur DoHy** contre un accepteur d'énergie (4 blocs, 6 x 3 x 3 : les 26 cases que le
  biogénérateur prend en se déployant doivent rester libres ; un autre bloc s'y montre à retirer).
  La borne se pose ensuite sur un câble contre le lecteur : AE2 range câbles et bornes dans un bloc
  que l'hologramme ne sait pas montrer. Sans AE2, le plan n'existe pas, et la fiche des plans ne le
  signale pas comme une erreur (`Blueprints.unavailable`).

| Vérifié en jeu (captures CI, AE2 26.2.1-alpha, GuideME et JEI chargés) | Résultat |
|---|---|
| Le plan, dans ses deux variantes, bâti à l'identique, 64 blés dans le biogénérateur, 32 charbons dans la chambre | 4 / 4 et 3 / 3 blocs en place, rien à retirer ; les deux lecteurs alimentés et en ligne |
| Les objets des succès dans le sac, une borne posée sur un câble au-dessus du lecteur et ouverte | les cinq succès validés ; primes versées au dollar près (avec celles des succès de solde qu'elles déclenchent) |
| 40 silicium livrés, puis 30 | 40 / 64, puis 64 / 64 : 9 000 $ versés, 6 silicium rendus au sac |
| 5 processeurs logiques, 5 de calcul, 6 d'ingénierie et 7 redstone dans le sac | 16 / 16 livrés, la redstone reste |
| Livrer sans rien porter ; un contrat déjà rempli ; un contrat qui ne se livre pas | trois refus, rien de pris |
| Les deux contrats d'AE2 dans le fichier | chargés (26 contrats du jour), tirables avec AE2 |

### Compatibilité avec NTM NEXT (vérifiée le 2026-12-07)

Demande du joueur : « Vérifie que ae2 soit bien compatible avec ntm next ». Sur le serveur :
AE2 26.2.1-alpha (avec GuideME 26.2.1-alpha et AE2WTLib 26.2.0-beta), NTM NEXT 1.0.5+mc26.2 (avec
CrankShaft 1.7.1, NTM NEXT: Space 1.0.2 et Leafia 1.0.1).

**NTM NEXT est écrit pour AE2.** Son code source (1.0.5, `Warfactory-Official/ntm-next`) le
montre :

- **La version d'AE2 est figée.** NTM déclare AE2 en dépendance facultative, à la version exacte
  `[26.2.1-alpha]`, en 1.0.5 comme en 1.0.6. Mettre AE2 à jour sans que NTM suive empêcherait le
  serveur de démarrer. Berskar compile aussi contre cette version.
- **Énergie** (`AE2Energy`) : les réseaux de NTM alimentent les accepteurs d'énergie (bloc et
  partie) et les contrôleurs d'AE2, comptés comme un seul consommateur par réseau AE2. NTM sert
  d'abord ses propres machines : AE2 ne reçoit que le surplus. Le réglage `foreign_export_reserve`
  (`config/hbm-runtime.toml`, 0 sur le serveur) peut lui réserver une part.
- **Stockage** : NTM offre la capacité `ME_STORAGE` d'AE2 sur son stockage de masse et son grand
  four à arc. Des mixins dans le stockage d'AE2 évitent de compter deux fois un stockage vu par
  plusieurs bus.
- **Contenus** : NTM lit les disques et les outils d'AE2 (radiations, objets qui changent avec le
  temps). Son réglage `safe_me_drives` (mode LBSM, `config/hbm-content.toml`) rend les lecteurs ME
  et les cellules portables non radioactifs ; il est activé sur le serveur.
- **Autocraft** : des mixins sur les processeurs de calcul et les fournisseurs de motifs d'AE2.
- **Recettes** : NTM ne retouche que celles de Mekanism et de TechReborn (`[foreign_mods]`), pas
  celles d'AE2.

Le serveur a démarré le 2026-12-07 à 00:00 avec les deux mods sans échec de mixin ni erreur qui
les concerne.

| Vérifié en jeu (captures CI : AE2 26.2.1-alpha, NTM NEXT 1.0.5, CrankShaft 1.7.1, Berskar) | Résultat |
|---|---|
| Une batterie de NTM (1 000 000 HE) et deux câbles de NTM jusqu'à un accepteur d'énergie, une cellule d'énergie et un lecteur d'AE2 | réseau en ligne ; en une dizaine de secondes, environ 400 000 HE donnés pour environ 40 000 AE stockés (10 HE font 1 AE) |
| Bus de stockage d'AE2 sur une caisse de NTM | 100 pierres rangées, vues, 40 reprises |
| Bus de stockage sur un stockage de masse de NTM | 5 000 lingots rangés, vus une seule fois, 1 000 repris |
| Bus de stockage sur un baril de NTM, gazole | en réception (le réglage de départ du baril) : rempli de 4 000 mB, mais invisible du réseau. En tampon : 4 000 mB vus, 1 000 tirés, 500 remis |
| Chaque fluide de NTM (160) dans une cellule de fluide d'AE2 | tous rangés et relus |
| Les disques Paladium, sous les mixins de NTM | capacités exactes, à l'objet près |
| Recettes : 376 d'établi d'AE2 contre 2 311 de NTM, et les fours | aucun conflit. 96 recettes d'AE2 prennent aussi un objet de NTM par un tag commun (par exemple la teinture des câbles colorés) ; 8 de NTM prennent le verre de quartz d'AE2 |
| Autocraft : 32 bâtons (planches dans un disque) et 6 dalles (pierre dans un coffre derrière un bus) | les deux faits, comme dans le même essai sans NTM |
| Touches | Ctrl et Maj servent aussi à NTM, comme à AE2 et au jeu ; selon le contexte, pas de conflit |

## NTM NEXT dans la progression : succès, contrats à livrer, centrale de départ (2026-12-07)

Demande du joueur : « 1 2 3 4 5 directement » (la proposition 2 : NTM NEXT dans la progression,
sur le modèle d'AE2). Le parcours NTM (`/parcours`, 64 étapes en 12 chapitres, de l'enclume à la
fusion) existait déjà ; ceci s'y ajoute sans rien en retirer. Rien de cela n'existe sans NTM NEXT.

- **Cinq succès**, onglet Autres (`AchievementCatalogue.ntm`), et un sixième avec NTM Space :

  | Succès | Étapes | Prime |
  |---|---|---|
  | Première centrale | un générateur à bois ; des câbles en cuivre rouge ; un socle de batterie | 50 000 $ |
  | L'or noir | un derrick ou une pompe ; une raffinerie ; du polymère | 50 000 $ |
  | Pile de Chicago | des briques de graphite ; un barreau d'uranium naturel ; un barreau de plutonium 239 | 50 000 $ |
  | Le RBMK | une colonne de combustible ; une console RBMK ; une turbine industrielle | 50 000 $ |
  | Soleil artificiel | un supercalculateur ; le tore de fusion ; un klystron ; la forge à plasma | 1 000 000 $ |
  | Vers la Mun (NTM Space) | une fusée orbitale ; être sur la Mun ou sur Minmus | 250 000 $ |

  Comme pour AE2, un objet compte s'il a été fabriqué, posé ou porté une fois (`got`) : qui avance
  sans valider le parcours les obtient aussi. Rien qui touche aux armes de NTM.
- **Deux contrats du jour à livrer** (type `DELIVER`, `requires: ["hbm"]`) : **64 lingots d'acier**
  (le haut fourneau, étape 5 du parcours) et **16 barres de polymère** (le pétrole raffiné, puis
  l'usine chimique). Ni l'un ni l'autre ne s'achète au shop.
- **Le plan « Centrale NTM de départ »** (`/plan centrale_ntm`, Aide › Plans, fiche « Courant
  NTM ») : le générateur à bois, quatre câbles en cuivre rouge, le socle de batterie, en ligne —
  les étapes « Le générateur », « Les câbles » et « La batterie » du parcours. Les deux machines de
  NTM prennent 2 × 2 × 2 cases et se posent d'un coup : la case du plan est leur cœur ; posées en
  regardant dans le sens du plan, elles s'étendent vers l'avant et vers la gauche. Leurs autres
  cases sont lues dans NTM (`MultiblockCoreBlock.footprint`, sans dépendre de NTM à la compilation)
  et doivent rester libres : un bloc qui les gêne s'y montre à retirer. Le courant sort au dos du
  générateur ; les câbles partent de là et touchent le cœur du socle, dont les quatre cases du bas
  prennent le courant. Le générateur se pose éteint : on l'allume dans son écran, on lui donne du
  bois ou du charbon, et une batterie dans le socle.

## The Twilight Forest dans la progression : succès des boss, trophées au musée (2026-12-11)

Demande du joueur : « J'aimerais bien avoir the twilight forest » (installé sur le serveur le même
jour : The Twilight Forest 4.10.4067, la version officielle 26.2 NeoForge), puis « Intègres la au
système de beskar », avec, parmi les propositions, les succès des boss et l'économie (le second lot
a sa propre section). Rien de cela n'existe sans le mod.

- **Neuf succès**, onglet Autres (`AchievementCatalogue.twilight`), un par boss, dans l'ordre du mod,
  et les huit pour finir :

  | Succès | Ce qui le valide | Prime |
  |---|---|---|
  | La Naga | vaincre la Naga, dans sa cour | 50 000 $ |
  | La Liche | vaincre la Liche, au sommet de sa tour | 50 000 $ |
  | Le Minoshroom | vaincre le Minoshroom, au cœur du labyrinthe | 50 000 $ |
  | L'Hydre | vaincre l'Hydre, dans son antre de feu | 250 000 $ |
  | Les chevaliers fantômes | vaincre les six chevaliers fantômes de la forteresse | 250 000 $ |
  | L'Ur-Ghast | vaincre l'Ur-Ghast, au sommet de la tour sombre | 250 000 $ |
  | Le Yéti alpha | vaincre le Yéti alpha, dans sa caverne | 50 000 $ |
  | La Reine des neiges | vaincre la Reine des neiges, dans son palais | 250 000 $ |
  | Le Crépuscule vaincu | les huit boss | 1 000 000 $ |

  Un boss compte vaincu quand le joueur l'a tué (la statistique du jeu : six chevaliers pour les
  fantômes) ou quand il a eu son trophée une fois. Le trophée tombe à la mort du boss : un boss
  achevé par un autre joueur, ou les chevaliers fantômes, dont le trophée ne tombe qu'au dernier des
  six, comptent aussi.
- **L'aile « Trophées du Crépuscule » au musée** (`data/museum.json`, clé `crepuscule`) : les huit
  trophées, un par boss, avec leur ligne « où le trouver ». L'aile complète donne **+2 de
  robustesse d'armure**, que nulle autre aile ne donne. Sans le mod, les trophées n'existent pas et
  l'aile ne s'ouvre pas : le musée garde ses cinq ailes.

## The Twilight Forest dans l'économie et les métiers : l'onglet Crépuscule, l'XP du Chasseur (2026-12-11)

Le second lot choisi après « Intègres la au système de beskar ». Rien de cela n'existe sans le mod.

- **L'onglet « Crepuscule » du shop** (`ShopCategory.CREPUSCULE`, `data/rates.csv`) : quinze objets
  de la Forêt, au modèle de prix de tout le shop (un tier, un rendement horaire) :

  | Objet | Tier | Par heure | Vente | Achat |
  |---|---|---|---|---|
  | Bûche de chêne du Crépuscule | FARM | 1 200 | 15 $ | 60 $ |
  | Bûche de canopée, de palétuvier | FARM | 900 | 20 $ | 80 $ |
  | Bûche de bois sombre | FARM | 600 | 30 $ | 120 $ |
  | Venaison crue (le cerf) | FOOD | 300 | 40 $ | — |
  | Meef cru (le minotaure) | FOOD | 120 | 100 $ | — |
  | Plume de corbeau | MOB | 200 | 120 $ | — |
  | Éclat d'armure (les gobelins chevaliers) | MOB | 150 | 170 $ | — |
  | Fourrure arctique (les yétis) | MOB | 120 | 210 $ | — |
  | Essence de foreur (la tour sombre) | MOB | 100 | 250 $ | — |
  | Écaille de Naga | FOUND | 20 | 2 000 $ | — |
  | Fourrure du Yéti alpha | FOUND | 10 | 4 000 $ | — |
  | Sang ardent (l'Hydre) | RARE | 8 | 7 500 $ | — |
  | Larmes ardentes (l'Ur-Ghast) | RARE | 3 | 20 000 $ | — |
  | Carminite | RARE | 3 | 20 000 $ | — |

  Seul le bois s'achète : le reste vient des créatures et des boss du mod, et l'acheter sauterait
  sa progression. Les lingots du mod (bois de fer, métal chevalier, lingot ardent) ne se vendent
  pas : fabriqués à partir des butins, vendus, ils en multiplieraient la valeur. Les trophées non
  plus : ils vont au musée. Les objets ont leur collection, comme ceux des autres onglets.
- **L'XP du Chasseur** (`data/job_progression.json`, par `tools/bedrock_jobs.py`) : 55 créatures du
  mod, chacune à l'XP et au niveau de la créature vanilla qui lui ressemble le plus — le cerf comme
  la vache (80 XP dès le niveau 0), le kobold comme le zombie (160 XP au niveau 20), le minotaure et
  le yéti comme l'enderman (440 XP au niveau 70), les géants comme la brute piglin (1 300 XP au
  niveau 80). Les boss vont de la Naga (4 400 XP, comme le gardien ancien) à l'Hydre, l'Ur-Ghast et
  la Reine des neiges (29 000 XP au niveau 80, comme le warden) ; les six chevaliers fantômes en
  donnent 4 800 chacun. Ni les sbires de la Liche, ni les zombies fidèles du joueur, ni le bélier
  de la quête. Comme partout, une créature née d'un spawner — les donjons du mod en sont pleins — ne
  rapporte qu'un quarantième.
- **Un mod absent ne laisse pas de trou** : ses objets ont un prix au catalogue mais n'existent
  pas ; ils n'entrent ni dans les collections (qui perdent alors l'onglet), ni dans la demande du
  jour.

## Les abris anti-radiation (2026-12-08)

Demandes du joueur : « Pour ntm next peux-tu vérifier si il y a une config avec de la radiation en
3D ? », « Penses-tu qu'ajouter PRISM serais pertinent ? », « Aide toi de la réalité, compare les
matériaux présent sur le serveur et ceux dans la vraie vie, techniquement rien n'arrête un
rayonnement », puis « Au travail alors ». Rien de cela n'existe sans NTM NEXT.

- **Ce que fait NTM NEXT** (lu dans son code, version 1.0.5) : la radiation y est toujours en 3D,
  sans réglage pour choisir. Le monde est découpé en cubes de 16 blocs, eux-mêmes partagés en poches
  d'air par les blocs étanches ; la radiation est la même dans toute une poche et diffuse de poche en
  poche (diffusivité 10, demi-vie 120 s, réglables par datapack dans `hbm:radiation_config`). Seuls
  quelques blocs de NTM sont étanches (briques de béton, ducrete, plomb, bore, verres renforcés,
  portes de NTM fermées) ; la roche et la terre naturelles ralentissent la diffusion (0,35), l'eau
  (0,55), le verre et la glace (0,8) ; tout le reste se comporte comme de l'air, même le béton lisse
  de NTM. Une maison en fer, en obsidienne ou en paladium ne protégeait de rien.
- **PRISM** (le système 3D de la 1.7.10, à activer dans `hbm.cfg`) n'est pas ajouté : NTM NEXT en a
  déjà l'équivalent, en plus fin, et deux radiations en même temps se compteraient deux fois. Ce qui
  manquait, c'est que chaque bloc protège selon sa matière : c'est ce que fait DoHy.
- **La physique** : le rayonnement des retombées perd un facteur 10 tous les 70 g/cm² de matière
  traversée, quelle qu'elle soit (9 cm d'acier, 30 cm de béton, 46 cm de terre, 66 cm d'eau,
  1,27 m de bois, d'après les épaisseurs de l'OTA). Il n'est jamais arrêté tout à fait. Un bloc fait
  1 m : il en laisse passer `10^(-densité × 100 / 70)`, de 1 sur 2 pour la laine à 10⁻¹⁶ pour le
  plomb (tableau complet dans `docs/BALANCE.md`, § 6 duoquinquagesies).
- **Les murs** : les blocs de construction ferment les poches de NTM (règles
  `data/dohy/hbm/rad_resistance`, sur les tags `dohy:abri_murs` et `dohy:abri_portes`) :
  - vanilla : planches, bûches, laine, verre et vitres, pierre taillée, briques, **béton** (les seize
    couleurs), **terre cuite** (nature et colorée, émaillée), quartz, purpur, prismarine, cuivre
    taillé et ampoules de cuivre, soufre et cinabre polis ou en briques, obsidienne, lumières (pierre
    lumineuse, lanterne aquatique, champilampe, lampe de redstone, grenouillampes), dalles, marches,
    murets, portes et trappes fermées ;
  - NTM : tous ses **bétons** (carrelage, lisse, à l'amiante, renforcé, Über, les seize couleurs, les
    huit Builder's Choice, leurs dalles et marches), briques de béton et de ducrete (dalles et
    marches comprises), pierre et briques renforcées, briques diverses (dont celles des temples de la
    jungle), pierres de profondeur, blocs déco de métal, asphalte, toits et murs d'acier, planches de
    NTM, **sacs de sable** (un mur de sacs fait un demi-bloc d'épaisseur : il en passe environ 1 sur
    14 de face), **caisse hazmat**, verres au plomb, au bore, de quartz et de cendre, portes
    métalliques et trappe d'acier ;
  - les blocs de stockage des matériaux **non radioactifs** (fer, or, cuivre, plomb, tungstène,
    acier, titane, bore, béryllium... et ceux du PalaMod : paladium, titane, améthyste, endium,
    findium, trixium) ; du PalaMod aussi : obsidiennes, planches et bois brillants, quartz compressé
    et renforcé, lampes colorées, bibliothèque mystique, vitre de coffre-fort ;
  - les blocs de construction de Create (pierres taillées, briques, piliers, coffrages, verres
    encadrés), d'AE2 (pierre céleste, quartz, fluix), de Tinkers (briques de four) et de Biomes
    O' Plenty (briques de soufre, grès taillés), s'ils sont installés.

  Chaque entrée est facultative (un bloc absent ne bloque pas le chargement). La roche, la terre, le
  sable, la glace, l'eau et les feuilles restent comme NTM les a faits : le terrain naturel ne
  devient pas un mur (la terre cuite des badlands, si). **Les blocs radioactifs** : NTM n'émet rien
  depuis un bloc étanche. Les retombées, les poussières, le sol vitrifié, les barils qui fuient et le
  corium fondu ne sont donc jamais étanches (ils se tairaient) ; les sources compactes (métaux,
  combustibles, corium solide...) le sont exprès depuis le 2026-12-09, parce que DoHy les fait
  rayonner en ligne droite à la place de NTM (section suivante). Au démarrage, un garde-fou vérifie
  toutes les sources de NTM (règles `rad_source`) et signale dans le journal celles qui seraient
  étanches sans rayonner en direct. Les absorbeurs de radiation de NTM restent tels quels : ils
  absorbent la radiation autour d'eux.
- **Ce qui passe** (`nuclear/shelter/Shelter`) : chaque seconde, pour chaque joueur, 96 rayons
  partent de ses yeux, répartis sur toute la sphère (chacun couvre 1/96 du ciel : une fenêtre de deux
  vitres ne passe pas entre deux rayons). Chacun suit les blocs traversés selon leur forme
  exacte (une vitre fait 12,5 cm, une dalle 50 cm, une porte 18,75 cm ; un fluide sa hauteur) et, s'il
  traverse un mur étanche, lit la radiation de la poche d'à côté et la multiplie par ce qui sort de
  toute la matière traversée. La moyenne des 96 rayons (ceux qui ne trouvent rien comptent pour zéro)
  est ce qui entre dans la pièce : si la pièce a moins, elle passe à cette valeur. Une source d'air
  dans la pièce (un réacteur, une fuite) n'est donc jamais atténuée, et un mur laisse toujours passer
  sa part. Le compteur Geiger lit cette radiation comme les autres.
- **L'air enfermé** : une pièce qui se ferme garde la radiation de l'air qu'elle contenait ; elle
  baisse de moitié toutes les deux minutes (la demi-vie de NTM), jusqu'à ce qui traverse les murs.
- **Les pieds dans une dalle** : NTM lit la radiation dans la case des pieds, et 0 dans un bloc
  étanche. Debout sur une dalle, une marche ou une trappe fermée, ou dans la case d'une porte fermée,
  le joueur reçoit donc la radiation de la pièce là où il se tient (à hauteur des yeux, sinon dans la
  case voisine de son côté), que DoHy lui donne comme NTM l'aurait fait (la tenue protège pareil).
- **`/abri`** (tout le monde) : la radiation de la pièce, celle de derrière les murs et la part qui
  passe (« il en passe 1 sur 6 »).
- **Les densités** (`nuclear/shelter/Densities`) : par le nom du bloc, mot par mot (verre, béton,
  métaux, roches, terres, bois, laine...), puis par son son pour les blocs des autres mods. Les
  matériaux inventés prennent un équivalent réel : paladium = palladium (12,0 g/cm³), titane = titane
  (4,5), améthyste = quartz (2,65) ; l'endium, le findium et le trixium, qui n'en ont pas, sont mis au
  niveau du titane.
- **Sans NTM NEXT**, rien ne tourne : les règles ne sont pas lues et `/abri` le dit.

## Le rayonnement direct : la distance (2026-12-09)

Demandes du joueur : « Selon toi serait il possible d'avoir le même système de radiation dans la vraie
vie dans le jeu ? », puis « La distance ». Rien de cela n'existe sans NTM NEXT.

- **Avant** : NTM range la radiation par poches d'air ; avec NTM seul, un bloc d'uranium remplit
  toute sa poche (une section de 16 blocs à l'air libre, toute la pièce dans une maison) de la même
  valeur, qu'on soit collé à lui ou à huit blocs. S'éloigner dans la poche ne servait à rien.
- **La physique** : une source compacte rayonne en ligne droite. La dose baisse avec le carré de la
  distance (deux fois plus loin, quatre fois moins : le rayonnement se répartit sur une sphère de plus
  en plus grande), et chaque bloc traversé en arrête sa part, d'après sa densité (la règle des abris :
  un facteur 10 tous les 70 g/cm²). Elle ne rend pas l'air radioactif ; les poussières, les gaz et les
  fuites, si.
- **Les sources directes** (tag `dohy:sources_directes`, entrées facultatives) : les blocs d'uranium
  (naturel, 233, 235, 238), de thorium, de plutonium (et 238, 239, 240, de qualité réacteur), de
  neptunium, de polonium, de radium, d'actinium, de schrabidium, de solinium, de schrabidate et de
  schraranium ; les cinq blocs de combustible ; la trinitite ; les blocs de déchets (bruts, peints,
  vitrifiés) et le baril de déchets vitrifiés ; le minerai de schrabidium ; et le **corium solide**
  (bloc et pavés de corium), que NTM laissait inerte une fois posé : c'est le pied d'éléphant de
  Tchernobyl. Restent à NTM, dans l'air : le yellowcake (une poudre), les retombées, le sol vitrifié
  des cratères, les barils jaunes qui fuient, le corium fondu (il dégage ses produits volatils), les
  machines et les absorbeurs.
- **Avec NTM: Cursed** (installé sur le serveur), la radioactivité est classée par type : alpha, bêta,
  gamma, neutrons, rayons X, radon. Les blocs qui n'émettent que de l'alpha et du radon (uranium,
  thorium, plutonium, neptunium, polonium, radium, actinium, schrabidium, solinium, schrabidate,
  schraranium) et les pavés de corium n'ont plus de radiation au sens de NTM : posés, ils ne
  rayonnent pas à distance, comme en vrai (l'alpha s'arrête dans quelques centimètres d'air), et NTM
  ne les faisait déjà plus émettre dans l'air avant DoHy. Ils restent dangereux à manipuler (Cursed
  gère la peau et le radon). Sur le serveur, les sources directes sont donc : le bloc de corium solide
  (425 RAD/s au contact, la règle de Cursed), les combustibles, les déchets, les déchets vitrifiés et
  leur baril, la trinitite et le minerai de schrabidium. Le journal du démarrage nomme les blocs du tag
  sans rayonnement pénétrant.
- **La force** d'une source (`nuclear/shelter/DirectSources`) est la dose qu'elle donne au contact, à
  un bloc de son centre : la plus grande entre celle que NTM donne quand on tient le bloc dans son
  inventaire (3,5 RAD/s pour l'uranium, 750 pour le polonium) et la radiation que sa règle de source
  (de NTM ou d'un addon) entretiendrait dans une section d'air. Tableau dans `docs/BALANCE.md`, § 6
  tresquinquagesies. Le baril de déchets vitrifiés, sans danger d'objet, prend celle de sa règle
  (46 RAD/s) ; le corium solide, celle que lui donne NTM: Cursed quand il est installé (425 RAD/s au
  lieu de 150). Au-delà d'un bloc : force / distance², fois ce qui passe.
- **Sans compter deux fois** : ces blocs sont déclarés étanches
  (`data/dohy/hbm/rad_resistance/sources_directes.json`). NTM n'émet rien depuis un bloc étanche : il ne
  remplit plus l'air autour d'eux, c'est DoHy qui rayonne à leur place. Étanches, ils font aussi mur
  pour l'air irradié du dehors, comme le métal dense qu'ils sont.
- **Le calcul** (`nuclear/shelter/DirectRadiation`) : chaque seconde, chaque joueur regarde les
  sections de 16 blocs à moins de 48 blocs de lui ; celles où il y a peut-être une source (leur palette
  le dit sans rien lire) sont surveillées. Chaque section surveillée, une fois par seconde (chacune à
  son tick), relit ses sources et irradie **toutes les créatures vivantes** à moins de 48 blocs : un
  rayon par source et par point du corps (le torse et la tête), la dose moyenne des deux. Les rayons
  suivent la forme exacte des blocs traversés (vitres, dalles, portes, fluides), comme ceux des abris.
  Une source dont les 26 voisines sont des blocs pleins assez denses pour ne plus rien laisser sortir
  est laissée de côté : un tas se protège lui-même, seuls les blocs du bord rayonnent. Au plus 256
  sources par point et 8 000 rayons par section et par seconde.
- **Comme NTM** : la dose passe par NTM, qui la compte comme la sienne : la tenue hazmat protège, le
  mode créatif aussi, le compteur Geiger et le dosimètre l'affichent, et les créatures en subissent les
  effets (une vache irradiée devient une champimeuh, comme avec NTM). Les sources de plus de 5 RAD/s
  font mourir la végétation de surface là où leur dose dépasse 5 RAD/s (le seuil de NTM dans l'air) :
  l'herbe devient de la terre morte, les hautes herbes et les fleurs disparaissent, les feuilles fanent
  (quelques colonnes au hasard par seconde, jusqu'à 9 blocs autour d'un bloc de corium avec Cursed,
  12 autour d'un bloc de polonium sans Cursed), si les
  réglages de NTM abîment le monde.
- **`/abri`** dit en plus le rayonnement direct reçu, le nombre de sources à portée et le détail des
  trois plus fortes : leur distance et ce qu'il y a entre (« derrière 231 g/cm² (il en passe 1 sur
  1 982) »).
- **Les densités** des matières radioactives : uranium 19,1, plutonium 19,8, neptunium 20,45,
  polonium 9,2, actinium 10,1, radium 5,5, américium 13,7, combustible (pastilles d'oxyde) 11,
  corium 8 (fondu aussi), déchets 3, déchets vitrifiés et sol vitrifié 2,75, trinitite 2,5, yellowcake
  2, retombées 1,6 ; le mercure fondu 13,5.
- **Ce qui ne change pas** : les objets radioactifs dans l'inventaire (NTM les compte au contact), les
  machines et réacteurs (ils émettent dans l'air), les zones d'exclusion de DoHy (leur radiation vient
  du biome), et le radon : les blocs de déchets nucléaires de NTM relâchent du radon (un gaz) et des
  retombées dans l'air autour d'eux, qui restent à NTM comme toute contamination de l'air (jusqu'à
  18 RAD/s dans la section d'un bloc de déchets, mesuré en jeu). Le bloc lui-même rayonne en direct.
- **Pour couper** : un datapack qui vide le tag `dohy:sources_directes` rend ces blocs à NTM.

## Les doses en millisieverts (2026-12-09)

Demande du joueur : « Pourrais-tu modifier les valeur RAD/s par mSv/s ».

- **La conversion** : le RAD de NTM est le rad, 0,01 gray. Pour les rayons gamma (facteur de
  pondération 1), un rad fait 10 millisieverts : **1 RAD = 10 mSv**, 1 RAD/s = 10 mSv/s. C'est aussi
  celle de NTM: Cursed, dont le compteur Geiger divise les RAD par 100 pour donner des sieverts. Les
  seuils de NTM tombent juste : le mal des rayons commence à 200 RAD, soit 2 000 mSv, et 1 000 RAD,
  soit 10 000 mSv (10 Sv), tuent.
- **Seul l'affichage change** : NTM compte toujours en RAD (ses réglages, ses règles, `/hbmrad`),
  DoHy aussi en interne (`nuclear/units/RadUnits`).
- **Les textes de DoHy** sont écrits en mSv : `/abri` (« 259 mSv/s »), l'annonce des largages
  (« 150 mSv/s au point de chute »), l'encyclopédie (une ligne dans « Mesurer » sur l'unité et les
  seuils).
- **Les textes des autres mods** sont convertis à l'affichage, côté client : un nombre suivi de RAD/s,
  RAD, Sv/s ou Sv devient des mSv/s ou des mSv, la couleur de chaque morceau gardée.
  - le chat : le compteur Geiger et le dosimètre de NTM, le compteur Geiger de Cursed (il écrit
    lui-même dans le chat, d'où un crochet sur le chat, `ChatUnitsMixin`, en plus de l'événement), les
    commandes ;
  - les infobulles des objets radioactifs (NTM, Cursed, Space), en dernier après eux ;
  - la barre de radiation de NTM (en bas à gauche avec un compteur Geiger) et l'affichage de la
    combinaison HEV : deux crochets `@Pseudo` dans NTM (`mixin/ntm`, configuration
    `dohy-ntm.mixins.json`, facultative : sans NTM, ou si NTM change ces classes, rien ne casse).
- **Les nombres** : un entier reste un entier (« 35 RAD/s » donne « 350 mSv/s »), sinon trois
  chiffres utiles (« 3.500 RAD/s » donne « 35.0 mSv/s »), la virgule ou le point du texte d'origine.
  Un texte déjà en mSv n'est pas reconverti.

## La piscine de combustible (2026-12-09)

Demande du joueur : « Refais le modèle du bloc, un modèle 3D, 1 2 (utilise le mod ntm pour ce système)
3 4, n'hésite pas à modifier le mod ntm, en mettant des crédits ».

Le fût de piscine de NTM NEXT (`hbm:machine_waste_drum`) refroidit les déchets nucléaires chauds quand
il est sous l'eau. Le bloc, son menu et son refroidissement sont l'œuvre de l'équipe de NTM NEXT (HBM
pour le mod d'origine, movblock et les contributeurs de Warfactory pour le portage) ; NTM: Cursed (Leafia)
y refroidit aussi son combustible. DoHy le modifie de l'extérieur, sans copier de code de NTM ni rien
retirer : des crochets facultatifs (`mixin/ntm`, `dohy-ntm.mixins.json` : sans NTM, rien ne casse) et ses
propres assets, chargés après ceux de NTM (dépendance `hbm` en `AFTER`).

### Le ratelier en 3D

- **Le modèle** (`tools/piscine_assets.py`, dessiné pixel par pixel) : un ratelier de stockage comme ceux
  des piscines de combustible usé, fait de seize tubes carrés en acier boré, soudés côte à côte, posé
  sur quatre pieds. Les quatre tubes d'angle sont fermés par un capot jaune et noir (l'œil de levage),
  les **douze autres sont les alvéoles**, une par case de l'inventaire du fût. Sur les flancs : les
  soudures, une plaque d'identification, une lumière en bas de chaque tube pour que l'eau circule.
- **Les assemblages** : chaque alvéole pleine montre un assemblage de combustible (crayons de zircaloy,
  grilles d'espacement, tête claire et anse de manutention). Les alvéoles se remplissent du centre vers
  le bord. La propriété `fill` (0 à 12), ajoutée au bloc de NTM, compte les cases pleines.
- **Noyable** comme un escalier (`waterlogged`) : posé dans l'eau, au seau, à l'éponge, et tout seul
  quand une eau de source le recouvre. Le modèle ouvert se voit sous l'eau sans bulle d'air.
- **Il ne cache plus ses voisins** et laisse passer la lumière (comme une vitre), pour que ses alvéoles
  soient éclairées ; il reste plein pour marcher dessus.
- **Le refroidissement de NTM ne change pas**, à un détail près : un ratelier voisin noyé compte comme
  une face d'eau (au milieu d'une rangée de rateliers noyés, on refroidit comme entouré d'eau), et un
  ratelier noyé a au moins une face d'eau.
- **L'objet** montre le ratelier plein. En français, le bloc s'appelle « Ratelier de piscine ».

### Le ratelier rayonne, l'eau protège

- **Le ratelier rayonne ce qu'il contient**, en ligne droite, comme les blocs du rayonnement direct :
  la force de chaque objet tenu en main, additionnée (un déchet d'uranium chaud de NTM : 750 mSv/s au
  contact ; douze : 9 000 mSv/s). Avec NTM: Cursed, ses gamma, rayons X et neutrons ; les alpha et les
  bêta restent dans le ratelier. Un déchet qui refroidit rayonne aussitôt moins (56 mSv/s refroidi).
- **L'eau protège** comme un mur, à sa densité réelle : chaque bloc d'eau n'en laisse passer qu'environ
  1 sur 27. Sous deux blocs d'eau, on se penche sur la piscine sans danger (1 mSv/s) ; sous trois, on
  s'y baigne. À sec, un ratelier plein tue en une dizaine de secondes à 3 blocs.
- `/abri` le compte parmi les sources proches. Le tag `dohy:sources_conteneurs` désigne les conteneurs
  qui rayonnent leur contenu.

### La chaleur résiduelle (avec les machines de NTM)

- **Le combustible chaud chauffe l'eau de sa piscine** : les déchets encore chauds de NTM (composant
  `hbm:decay_heat`, ceux que le fût garde tant qu'ils ne sont pas refroidis) donnent 8 TU/t chacun, une
  plaque de réacteur de recherche 3, un assemblage chaud du REP 12 (TU : l'unité de chaleur de NTM). Les
  crayons RBMK et le combustible de NTM: Cursed rendent leur propre chaleur, 0,5 TU/t par degré de leur
  gaine au-dessus de l'eau.
- **La piscine** est l'eau d'un seul tenant autour du ratelier (jusqu'à 4 096 blocs ; au-delà, ou à
  travers un chunk non chargé, c'est un lac qui reste frais). Un bloc d'eau prend 500 TU par degré ; la
  surface perd un peu de chaleur (0,02 TU/t par degré et par bloc de surface). Un ratelier plein de
  déchets chauds (96 TU/t) fait bouillir une piscine de 3 × 3 × 3 en une dizaine de minutes ; une grande
  piscine (7 × 7 × 5) reste tiède, NTM ayant refroidi les déchets avant.
- **À 100 degrés, l'eau bout** (vapeur, bulles, bruit) **et s'évapore** : quand il y a assez de chaleur
  pour vaporiser toute la couche du haut (270 000 TU par bloc), elle disparaît d'un coup, puis la
  suivante. Un ratelier découvert ne refroidit plus rien.
- **Les crayons RBMK tendent vers la température de l'eau** (NTM les menait à 20 degrés) : tant que la
  piscine dépasse 50 degrés, ils restent trop chauds pour sortir par l'automatisation.
- **Refroidir avec NTM — l'échangeur de piscine** (`dohy:pool_exchanger`, onglet machines de Berskar) :
  posé contre l'eau de la piscine, il prend le **caloporteur froid** de NTM (`hbm:coolant`) par un tuyau
  de NTM et rend le **caloporteur chaud** (`hbm:coolant_hot`) par un autre. Chaque mB emporte 300 TU,
  comme chez NTM ; il retire 25 TU/t par degré d'eau au-dessus de 20, jusqu'à 1 500 TU/t (de quoi tenir
  quinze rateliers pleins). Ses deux cuves (8 000 mB) sont offertes aux tuyaux sur toutes ses faces par
  la capacité de fluide de NeoForge : la froide ne prend que du caloporteur froid, la chaude ne rend que
  le chaud. Pour boucler, le **réchauffeur à échange de chaleur de NTM** rend le caloporteur froid, et sa
  chaleur peut faire bouillir une chaudière (turbine, courant) ou se perdre.
- **Recette** (avec NTM) : 4 plaques d'acier, 2 tuyaux d'acier, 2 bobines de cuivre et un seau
  (`PLP` / `CBC` / `PLP`).
- **Lire la piscine** : clic droit sur l'échangeur (l'eau, ce qu'il retire, ses cuves) ; clic droit
  accroupi la main vide sur un ratelier (ses alvéoles pleines, sa chaleur, la piscine).

### L'accident de dénoyage

- **Un ratelier qui garde du combustible chaud sans eau** (la piscine vidée ou bouillie, ou un ratelier
  posé à sec) chauffe comme la gaine de zirconium d'un combustible usé dénoyé : il compte les secondes à
  sec, dès que sa chaleur résiduelle dépasse 1 TU/t et qu'aucune face ne touche l'eau.
- **À sec depuis 30 s** : il fume et grésille, les joueurs à moins de 32 blocs sont prévenus.
- **À sec depuis 2 minutes** : le feu prend autour de lui (un essai toutes les 5 s), il relâche le
  **radon dense de NTM** (le gaz des déchets nucléaires, presque chaque seconde quand il est plein) et des
  **retombées de NTM** sur le sol à moins de 6 blocs (toutes les 10 s, si NTM abîme le monde). Son
  rayonnement, sans eau pour l'arrêter, tue l'herbe alentour et quiconque s'approche.
- **L'eau revenue** (une face d'eau, ou le ratelier noyé) ou le combustible refroidi l'arrête : le
  compteur redescend de 5 par seconde. Le clic droit accroupi sur le ratelier dit depuis quand il est à
  sec.

### La lueur bleue de Tcherenkov

- **Sous l'eau, le combustible chaud luit en bleu** : les électrons que son rayonnement arrache à l'eau
  y vont plus vite que la lumière, et l'eau luit. La propriété `glow` (0 à 3) du ratelier allume un
  voile bleu translucide et lumineux dans chaque alvéole pleine, du fond jusqu'au-dessus de la tête de
  l'assemblage, et des étincelles et des voiles bleus montent dans l'eau.
- **Son intensité** suit le plus vif de deux critères : la chaleur résiduelle (1, 30, 90 TU/t : un
  ratelier plein de déchets chauds est au plus vif) ou le rayonnement (10, 100, 500 RAD/s, soit 100,
  1 000 et 5 000 mSv/s au contact).
- **Elle éclaire la piscine** (lumière 5, 8 ou 11) ; un ratelier à sec ou refroidi ne luit pas.

## Le réacteur EPR (2026-12-09)

Demande du joueur : « Parfait, j'aimerais maintenant un nouveau réacteur ntm », puis « EPR, aide toi de
wikipedia et je voudrais un énorme multi bloc (genre 5x5x15), avec texture 3D dans la même DA que ntm
next, cursed, space ».

L'EPR (Framatome, EDF et Siemens ; Wikipédia, « EPR (nuclear reactor) ») est un réacteur à eau sous
pression de troisième génération : **4 590 MW thermiques** (environ 1 650 MW électriques nets, 36 % de
rendement), **quatre boucles**, **155 bar**, l'eau à 295 °C à l'entrée du cœur et à 320 °C à la sortie,
la vapeur à 77 bar à l'entrée de la turbine ; **241 assemblages** de 265 crayons, 4,2 m de cœur actif,
uranium enrichi à 5 % ou MOX gainé de M5 ; une double enceinte de 2,6 m de béton, quatre trains de
sauvegarde indépendants et un **récupérateur de corium** sous la cuve. En service : Taishan 1 et 2,
Olkiluoto 3, Flamanville 3 (pleine puissance en décembre 2025) ; Hinkley Point C en chantier.

### Le multibloc

- **`dohy:epr`** se pose d'un coup, la porte du sas vers le joueur, et se déploie derrière elle en
  **5 × 5 au sol et 15 de haut** : 375 cases, la commande et 374 parties (`dohy:epr_part`, propriétés
  `facing`, `x`, `y`, `z`). La pose est refusée, avec un message, si une seule case est occupée.
- Chaque partie porte son morceau du modèle et ses boîtes de collision (les cases vides du haut se
  traversent) et renvoie les clics à la commande. **Casser n'importe quelle partie rend le réacteur
  entier en objet**, comme les grandes machines de l'agriculture ; une partie soufflée fait de même.
- Dur (25) et presque insensible au souffle (1 200) : du béton et de l'acier d'enceinte.

### Le modèle

Le réacteur est **la cuve elle-même**, nue, ronde et lisse, comme sur les deux images données par le
joueur : une planche en coupe d'une cuve de réacteur à eau sous pression et une image de synthèse d'une
cuve d'EPR (refait le 2026-12-10 à la demande : « refais le modèle et les textures, je veux qu'elles
soient lisses et rondes comme sur les images »), puis repris le même jour (« le socle doit être
carré, et prend la palette de couleur des blocs de NTM NEXT pour la cuve ») : le socle redevient un
bloc carré, et les aciers prennent les couleurs des blocs du réacteur à eau pressurisée de NTM NEXT.
C'est un **vrai maillage**, plus des boîtes : `tools/epr_assets.py` décrit la machine en surfaces de
révolution, le socle en bloc carré (pixels, 16 par bloc), en tire 11 985 facettes, les range case par
case (le socle est coupé aux limites des cases) et écrit un fichier OBJ par case, que charge NeoForge
(`"loader": "neoforge:obj"`) ; les états de bloc le tournent selon `facing`. De bas en haut :

- **le socle** : un **bloc carré de béton** de 77 pixels de côté sur sa plinthe, sa **bande de danger**
  jaune et noire en haut, tout autour, et son rebord d'acier ; sur la face avant, **la porte du sas**
  (la commande, son écran d'état) entre **deux hublots ronds** sur le récupérateur de corium ; au milieu
  de la dalle, l'ouverture ronde du puits de cuve, sous le fond de cuve ;
- **quatre colonnes** sur les diagonales et **une ceinture d'appui** au pied de la virole : elles
  portent la cuve et laissent voir tout le fond ;
- **la cuve** : le **fond hémisphérique**, un ton plus sombre (sans traversée, comme sur l'EPR), la
  virole et ses deux cordons de soudure, la virole porte-tubulures, plus épaisse ;
- **huit tubulures forgées**, deux par face (les quatre boucles), leur congé contre la virole, leur
  alésage dans l'ombre : **bride bleue, froide : l'eau alimentaire entre** ; **bride rouge, chaude : la
  vapeur dense sort** ;
- **les brides** de la cuve et du couvercle, leur joint, la **couronne de 44 goujons** ;
- **le couvercle bombé**, ses quatre oreilles de levage et la **forêt des 89 mécanismes de grappes** :
  un par grappe de commande du cœur, rangés comme elles (adaptateur, tube, bobines toutes à la même
  hauteur, tube de course et son bouchon), d'où sortent **leurs tiges, qui bougent avec les grappes**
  (voir « Les grappes bougent », plus bas).

**La cuve est ronde** : 48 facettes par tour (20 pour les tubulures, 6 pour les mécanismes), des fonds
en vraies calottes, de pôle à pôle. **Elle est lisse** : chaque matière (acier de cuve, fond, pièces
forgées, soudure, acier poli, acier brut, tubes, bobines, bleu, rouge, béton, ombre) est une image de
sa couleur sous la lumière, rangée par direction — la longitude et la latitude de la normale — et
chaque sommet y prend le point de sa normale lissée. D'une facette à l'autre l'éclairage glisse sans
marche, reflet compris, et le jeu n'ombre plus rien lui-même (`"shade_quads": false`, sans occlusion
ambiante). La lumière vient d'en haut, de devant et de la gauche ; elle tourne avec la machine.

**Les couleurs sont celles des blocs de NTM NEXT.** Les aciers prennent la palette de son réacteur à
eau pressurisée : un gris d'ardoise à peine bleu-violet. Le relevé (la couleur moyenne et les cinq
tons principaux de chaque texture, lus dans le jar en CI ; aucune image gardée, rien de copié) :

| Matière de l'EPR | Couleur | Prise sur (NTM NEXT 1.0.5) |
|---|---|---|
| Acier de cuve | `#62626c` | `pwr_casing` (`#5c5c65`, `#686871`) |
| Fond de cuve | `#5a5a66` | `pwr_block` (`#52525e`, `#64646e`) |
| Pièces forgées (brides, tubulures, oreilles) | `#787884` | le ton clair de `pwr_block` |
| Soudures | `#3f3f4b` | le ton sombre de `pwr_block` |
| Acier brut (colonnes, écrous, cadres) | `#444450` | le ton sombre de `pwr_casing` |
| Tubes des mécanismes | `#939399` | `pwr_control_top` (`#939393`, `#a7a7a7`) |
| Bobines | `#3b464f` | `pwr_control_side` (`#3b464f`) |
| Acier poli (goujons) | `#a7a7ae` | le ton clair de `pwr_control_top` |
| Béton du socle | `#7d7d7d` | `concrete` (`#797979`, `#7d7d7d`) |
| Bande de danger, cadre de la porte | `#f3cc00` et `#262626` | `concrete_ext_hazard` |

Les brides des tubulures restent peintes, bleue (froide) et rouge (chaude) : elles disent où brancher
l'eau et la vapeur.

Les décors sont peints (128 × 128, lisses), dans l'esprit de NTM NEXT : la porte et ses trois écrans
(arrêt, marche, alarme), les hublots, le fond du puits, le bain de corium, et la bande de danger (une
rangée par face du socle, chacune éclairée selon sa face ; les rayures se suivent d'une face à la
suivante). L'écran de la porte luit. Quand
le corium est dans le récupérateur, **les deux hublots rougeoient et le fond du puits s'emplit d'un
bain d'oxydes fondus**, croûté de noir, éclairés même la nuit (la commande prend l'état `corium=true`,
et son maillage porte ces trois lumières). Rien n'est copié de NTM ni des images données.

Les boîtes de collision viennent des mêmes cotes, en gros (jamais un cube entier : une case pleine
arrêterait la lumière du ciel au-dessus de ses voisines). L'objet est le réacteur au dixième, le même
maillage à 20 facettes par tour. Retirés du premier modèle : le berceau et le palonnier jaunes, la
plaque antisismique, les feux d'obstacle (son socle carré, retiré avec eux, est revenu à la demande,
redessiné).

**Les grappes bougent** (demandé le même jour : « ajoute une animation des barres de contrôle »). Les
89 mécanismes s'arrêtent plus bas (leur bouchon à 226 pixels) ; de chacun sort sa **tige**, que le jeu
dessine (`EprRenderer`) : elle monte quand sa grappe sort, jusqu'à 12 pixels au-dessus du bouchon pour
une grappe toute sortie, et redescend quand elle rentre. Son bout porte **la couleur de son groupe**
(rouge, jaune, vert, bleu, violet : les groupes du pupitre, dans les tons des grappes du RBMK de NTM
NEXT). Sur le couvercle, on voit donc d'un coup d'œil :

- à l'arrêt, toutes les tiges en bas, leurs bouts de couleur posés sur les bouchons ;
- au démarrage, les 53 grappes d'arrêt qui sortent ensemble (50 secondes pour toute la course), puis
  les 36 grappes de pilotage qui se règlent (15 à 45 % insérées en marche) ;
- à l'arrêt d'urgence, toutes qui tombent, en deux secondes.

Le serveur envoie les grappes (leur insertion et leur groupe, `EprConsoleNet.Rods`) aux joueurs à moins
de 64 blocs : tous les deux ticks quand elles bougent, toutes les deux secondes sinon. Le client glisse
d'un envoi à l'autre, sans à-coup ; tant qu'il ne sait rien (en arrivant), il les montre en bas. Les
tiges prennent la lumière du couvercle et la matière « tige » du modèle (blanche, l'éclairage cuit
dedans comme pour les autres), teintée face par face : l'acier poli, puis le bout de couleur.

### Le cœur et la vapeur

Le cœur tourne dans `EprCore` (la physique, sans rien de Minecraft) ; `EprBlockEntity` le relie au
monde : l'eau, la vapeur, le combustible, le bore. Échelle : **1 TU/t = 10 kW**, l'EPR fait donc
**459 000 TU/t** à pleine puissance (4 590 MW thermiques), 1 905 TU/t par assemblage.

**Le combustible.** Les assemblages de REP de NTM NEXT (`hbm:pwr_fuel_*`), un objet par assemblage,
**241 places**. Chacun porte l'énergie que NTM lui donne dans son propre REP (rendement × chaleur par
flux) : 5 milliards de TU pour l'uranium moyennement enrichi (`meu`), soit 36 h à pleine puissance,
jusqu'à 12,5 milliards pour le schrabidium. L'EPR n'en tire pas plus de chaleur que NTM : il la tire
plus vite — et, depuis le rendement × 9, il en fait neuf fois plus de vapeur (voir « La centrale »).
Il brûle assemblage par assemblage (un neuf prend plus de puissance qu'un usé) ; un assemblage épuisé
sort tout seul, cuve ouverte, en **`hbm:pwr_fuel_hot_*`, chaud : à refroidir dans la piscine** (ou
neuf, s'il n'avait pas servi).

| Combustible | Énergie (milliards de TU) | Réactivité d'un cœur neuf | Neutrons retardés |
|---|---|---|---|
| `meu` (uranium à 5 %) | 5 | 15 000 pcm | 650 pcm |
| `heu235`, `heu233` | 7,5 | 25 000, 26 000 | 650, 270 |
| `mox`, `mep` (plutonium) | 7,5 | 14 000, 16 000 | 420, 360 |
| `hep239`, `hep241` | 10 | 26 000, 27 000 | 210, 540 |
| `men`, `hen237`, `mea`, `hea242` | 7,5 à 10 | 14 000 à 24 000 | 260 à 450 |
| `hes326`, `hes327` (schrabidium) | 12,5 | 32 000, 34 000 | 180, 160 |
| `bfb_am_mix`, `bfb_pu241` (surgénérateurs) | 0,625 | 6 000, 7 000 | 300, 400 |

Moins de neutrons retardés, c'est un cœur plus nerveux. Un cœur incomplet perd des neutrons : il faut
environ 70 assemblages d'uranium pour diverger, et la régulation ne monte pas au-delà de 2 500 TU/t par
assemblage chargé (un tiers de cœur : 44 %).

**La neutronique.** Cinétique ponctuelle à un groupe de neutrons retardés, en approximation du saut
prompt : une chute des grappes fait tomber la puissance d'un coup à quelques pour cent. La réactivité :
le combustible, les **grappes de pilotage** (2 500 pcm) et **d'arrêt** (7 500 pcm, courbe en S), le
**bore** (9 pcm par ppm, un tiers de moins avec du plutonium), le **xénon** (2 700 pcm à l'équilibre à
pleine puissance, près de 5 000 cinquante minutes après un arrêt : il peut empêcher de redémarrer, son
temps est divisé par dix), et les contre-réactions, négatives : Doppler (−2,5 pcm par degré de
combustible) et modérateur (−30 pcm par degré d'eau, moins avec beaucoup de bore).

**La thermique.** La chaleur (93,5 % prompte, 6,5 % de chaleur résiduelle en quatre groupes, de 10 s à
2 h) chauffe le primaire (3,3 millions de TU par degré), avec les pompes (3 600 TU/t). Les générateurs
de vapeur la reprennent tant qu'ils ont de l'eau, d'autant plus que le primaire dépasse 292 degrés
(la vapeur à 77 bar) : la température moyenne suit d'elle-même le programme, 292 degrés à puissance
nulle, **295,2 → 319,8 degrés à pleine puissance** (Wikipédia : 295,2 et 320). La pression suit les
variations rapides de température, le pressuriseur la ramène à 155 bar.

**La vapeur.** L'eau alimentaire (l'eau de NTM, `minecraft:water`) entre par les brides des **quatre
tubulures bleues** dans les générateurs de vapeur (36 millions de mB ; on ne les dessine pas, on voit
la cuve). La chaleur la vaporise en **vapeur dense de NTM (`hbm:hotsteam`, 300 degrés)**, 10 mB par mB
d'eau — comme chez NTM, l'eau en vapeur puis la vapeur en vapeur dense — mais **neuf fois plus que lui
pour la même chaleur** : 220 TU y vaporisent 9 mB d'eau, là où NTM en vaporise un (le rendement de
l'EPR, `EprBlockEntity.YIELD`, depuis le 2026-12-10). À pleine puissance : **187 770 mB/t de vapeur
dense** pour 18 777 mB/t d'eau. Elle sort par les brides des **quatre tubulures rouges** (9 millions
de mB de réserve) vers les turbines de NTM, qui la détendent en vapeur puis en vapeur basse pression
(une tour de refroidissement rend l'eau) : 22 HE par mB de vapeur dense pour une turbine parfaite,
18,7 pour un Léviathan (85 %), la seule turbine qui avale ce débit — **3,5 MHE/t** (voir « La
centrale »). Si personne ne la prend, les **soupapes de décharge** la rejettent à l'atmosphère (nuages
devant les tubulures rouges, sifflement) et l'eau est perdue.

**Les piquages** sont les brides des huit tubulures, à la dixième rangée de blocs (9 au-dessus du
socle), deux par face : vu de face, la bleue à gauche, la rouge à droite ; puis, en tournant, la même
alternance sur chaque face. Un tuyau se branche sur la face extérieure de la bride.

**Les piquages préviennent NeoForge** (2026-12-10). Une partie du réacteur n'a pas d'entité de bloc :
NeoForge n'invalide donc rien quand elle apparaît ou disparaît. Les conduits de NTM NEXT regardent à
nouveau leur voisin et s'en moquent, mais un tuyau qui garde en mémoire la capacité de la case voisine
(`BlockCapabilityCache`, comme les bus d'AE2) ne voyait pas une bride posée après lui, et continuait de
verser dans la cuve d'un réacteur cassé. `EprPartBlock` appelle maintenant
`level.invalidateCapabilities` à la pose et au retrait, comme NeoForge le demande aux blocs sans entité.

**Le bore.** Le primaire est rempli à 2 500 ppm (eau de rechargement). La dilution est gratuite ; monter
le bore puise dans une réserve, qu'on remplit de **poudre ou de lingots de bore de NTM** (50 ppm) ou de
**borax** (20 ppm), par la case de bore.

**La conduite.** Tout est automatique :

1. **Démarrer** : les grappes d'arrêt sortent (50 s) si la marge d'arrêt, grappes de pilotage en bas,
   dépasse 1 000 pcm — sinon le primaire est d'abord boré.
2. **Approche de la criticité** : les grappes de pilotage sortent, puis le bore est dilué jusqu'à une
   période d'une quinzaine de secondes ; la puissance monte d'elle-même.
3. **Montée en puissance** : la consigne court à 1 % par seconde ; les grappes de pilotage suivent ; le
   bore les garde entre 15 et 45 % d'insertion. Pleine puissance environ 7 min 30 après le démarrage
   d'un cœur neuf.
4. **Arrêter** : les grappes descendent (50 s).

**Le rechargement.** Cuve ouverte (à l'arrêt, grappes en bas, puissance sous 0,1 %) : les assemblages
épuisés sortent dans la case des sortis, les neufs de la case des neufs entrent, un toutes les
demi-secondes, si la marge d'arrêt, toutes grappes insérées, reste au-dessus de 2 000 pcm (sinon le
primaire est boré d'abord). Entonnoirs, convoyeurs de NTM et bus d'AE2 atteignent les cases par la
porte et par tout le radier.

**Les protections** : arrêt d'urgence (les grappes tombent en 2 s) sur puissance neutronique (109 %),
puissance d'un assemblage (2 860 TU/t), période (3 s), pression primaire (166 et 131 bar), température
moyenne (325 degrés), marge à l'ébullition (15 degrés), niveau des générateurs de vapeur (25 %), cœur
découvert (le primaire à moins de la moitié de son eau). Les voyants de la porte, lumineux, disent arrêt
(ambre), marche (vert) ou alarme (rouge, aussi tant que le cœur est abîmé).

**À la main** : un clic sur n'importe quelle partie ouvre la **salle de commande** (ci-dessous) ;
accroupi, l'état du réacteur s'écrit dans le chat (puissance, températures, pression, grappes, bore,
xénon, cœur, vapeur, sûreté, cases) ; un assemblage neuf ou du bore en main, il le prend. Casser le
réacteur rend ses cases et les assemblages de la cuve (neufs, ou chauds) — sauf le cœur fondu (voir
« La sûreté »).

| Vérifié en jeu (NTM NEXT 1.0.5) | Résultat |
|---|---|
| 241 assemblages `meu` par la case des neufs | chargés, marge d'arrêt 17 506 pcm à 2 500 ppm |
| 10 poudres de bore | réserve de 500 ppm |
| Démarrage, 10 min, eau pleine, turbine qui prend tout | 99,9 %, 307,3 degrés (295,2 → 319,5), 155,0 bar, bore 1 538 ppm, pilotage à 14 % |
| Un tick à pleine puissance | 186 960 mB de vapeur dense (`hbm:hotsteam`) à 99,8 % (2026-12-10 ; 20 640 avant le rendement) |
| Piquages de vapeur (brides des quatre tubulures rouges, face dehors) | 1 500 mB pris à chacune ; rien par le dessus ni par les anciennes vannes des coins |
| Piquages d'eau (brides des quatre tubulures bleues) | 1 000 mB entrés par chacune ; les anciens piquages du radier sont fermés ; la lave refusée |
| Objets par le radier | 2 assemblages `mox` dans la case des neufs |
| Vapeur que personne ne prend | réserve pleine (9 000 000 mB), 187 155 mB/t rejetés, nuages devant les tubulures rouges (2026-12-10 ; 20 710 avant le rendement) |
| Eau coupée à pleine puissance | arrêt d'urgence « niveau bas des GV » après 1 450 ticks, à 25 % |
| 3 s après | puissance 5,2 %, chaleur résiduelle 20 564 TU/t, voyants rouges |
| Cuve ouverte, assemblage à moitié usé | sort en `hbm:pwr_fuel_hot_meu` ; l'épuisé sort seul |
| Casser un réacteur chargé de 30 | 1 EPR et 64 assemblages au sol |
| Réacteur cassé puis reposé, conduits de NTM restés en place (2026-12-10) | ils se détachent puis se raccordent seuls ; l'eau restée dans la tour de refroidissement (10 000 mB) repart vers le réacteur |
| Un cache de capacité de NeoForge sur une bride bleue, réacteur cassé puis reposé (2026-12-10) | avant le correctif : il garde la cuve du réacteur cassé, puis une cuve périmée ; après : plus rien, puis la nouvelle cuve |

### La centrale : deux Léviathan (2026-12-10)

Demandé : « Augmente le rendement de EPR pour qu'il ne fonctionne qu'avec des turbines leviathan ».
Deux choix faits à la question : **neuf fois**, et la chaleur des pompes à l'arrêt gardée.

**Le rendement.** Chez NTM, 220 TU font d'un mB d'eau 10 mB de vapeur dense, dont la détente rend
220 HE : une TU, une HE. L'EPR faisait de même — 459 000 TU/t, 459 000 HE/t, que quatre turbines
industrielles avalaient (essayé le matin : 457 956 HE/t). Il vaporise maintenant **neuf fois plus d'eau
pour la même chaleur** (`EprBlockEntity.YIELD`).

- **Le cœur n'en sait rien** : sa chaleur, ses températures, ses délais et ses protections sont ceux
  d'avant (`EprCore` n'a pas changé d'une ligne de calcul ; `tools/EprCoreTest.java` tient ses nombres
  de référence).
- **Seul le secondaire a changé d'échelle** : tout ce qui s'y compte en mB est neuf fois plus grand —
  les générateurs de vapeur (36 millions de mB), la réserve de vapeur (9 millions), les bâches ASG
  (3,6 millions chacune, 1 350 mB/t, remplies à 900 mB/t) — pour que les niveaux, les seuils et les
  durées restent les mêmes. La bâche de l'enceinte est de l'eau du primaire : elle garde son échelle
  (4 500 mB d'eau alimentaire en font 500).
- **L'écran** reçoit les mêmes entiers courts qu'avant et multiplie par le rendement.
- **Une sauvegarde d'avant est convertie au chargement** (elle n'a pas la clé `yield`) : un réacteur
  déjà posé retrouve ses niveaux, au lieu de se réveiller presque à sec.
- **Le combustible** ne dure ni plus ni moins : chaque assemblage rend neuf fois plus de vapeur.

**Pourquoi le Léviathan.** Une turbine à vapeur industrielle de NTM prend au plus un cinquième de sa
cuve par tick : 15 000 mB/t de vapeur dense (le matin, à 10 410 mB/t, NTM l'affichait à 69 %). Pour
187 000 mB/t il en faudrait treize, et treize autres pour la vapeur qu'elles rendent. Le Léviathan
(`hbm:machine_chungus`, 5 × 5 × 15, deux cuves d'un milliard de mB) vide sa cuve à chaque tick, à 85 %
de rendement.

| Machine de NTM | Nombre | Rôle |
|---|---|---|
| Léviathan, levier tiré une fois : **vapeur dense** (HP) | 1 | 187 000 mB/t de vapeur dense → dix fois plus de vapeur ; 318 000 HE/t |
| Léviathan, levier laissé : **vapeur** (BP) | 1 | 1 870 000 mB/t de vapeur → 18 700 mB/t de vapeur basse pression ; 3 178 000 HE/t |
| Grande tour de refroidissement (`hbm:machine_tower_large`) | 2 | 10 000 mB/t chacune ; il y en a 18 700 à condenser (93,5 %) |
| FEnSU (`hbm:machine_battery_redd`) | 1 | il reçoit tout : 70 MHE par seconde |

**Le montage essayé** (en CI, avec les mods du serveur : NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1,
CrankShaft 1.7.1 ; tout posé comme le joueur le pose, les multiblocs par leur pose, les conduits et les
câbles un par un, le levier tiré à la main). Le réacteur regarde le nord, son pupitre devant lui ; la
salle des machines est derrière.

- **Les deux Léviathan** sont côte à côte, couchés nord-sud, cinq cases entre eux. Un Léviathan a un
  petit bout (l'alternateur) et un gros (la turbine, sa partie large de quatre cases). **Trois piquages
  de fluide**, qui prennent ou rendent selon le fluide du conduit : un de chaque côté de la partie
  large, au sol, contre le corps étroit ; un au milieu du gros bout, à deux blocs du sol. **La sortie de
  courant** est au sol, au milieu du petit bout. **Le levier** est sur le flanc droit de la partie
  large (le gros bout vers soi), à côté du piquage, à un bloc du sol. Posé vers le sud, cœur en
  (0, 0, 0) : piquages en (−2, 0, 0) à l'ouest, (2, 0, 0) à l'est, (0, 2, 4) au sud ; courant en
  (0, 0, −10) au nord ; levier en (2, 1, 1), face est.
- **Vapeur dense** (`hbm:hotsteam`) : un conduit descend de la bride rouge de la face arrière, file
  entre les deux machines et entre dans le flanc du premier Léviathan. Il ne s'y raccorde **qu'une fois
  le levier tiré** : avant, la machine n'en veut pas.
- **Vapeur** (`hbm:steam`) : un collecteur derrière les deux machines, du gros bout de l'une au gros
  bout de l'autre.
- **Vapeur basse pression** (`hbm:spentsteam`) : du flanc du second Léviathan au couloir d'une case
  entre les deux tours (9 × 9 au sol, 13 de haut) ; le conduit y touche trois piquages de chacune.
- **Eau** (`minecraft:water`) : le long de l'autre flanc des deux tours, puis vers la bride bleue de la
  face est du réacteur.
- **Courant** : un câble (`hbm:cable`) devant les deux sorties, jusqu'à un pied du FEnSU.

96 conduits universels (`hbm:fluid_pipe`), chacun réglé sur son fluide, et 19 câbles.

**Pas de volant.** Le Léviathan n'emmagasine rien : réacteur à pleine puissance, la centrale rend
3,42 MHE/t en moyenne sur ses cinq premières secondes, 3,49 ensuite.

**À l'arrêt aussi.** Les pompes primaires chauffent le primaire (3 600 TU/t) et les générateurs de
vapeur évacuent cette chaleur : un réacteur à l'arrêt, même sans combustible, donne encore un filet de
vapeur tant qu'il a de l'eau — 27 570 HE/t aux deux Léviathan (3 604 avant le rendement). Gardé, à la
demande.

**L'eau tourne en boucle** : les tours rendent aux générateurs de vapeur ce que les turbines ont pris,
le niveau de l'EPR ne bouge plus. Il faut seulement la première eau, par une bride bleue (27 millions
de mB à l'essai ; les machines en gardent environ 56 000 en route).

**Sans Léviathan.** La vapeur que les turbines ne prennent pas part aux soupapes, et l'eau avec. Conduit
de vapeur dense cassé à pleine puissance : la réserve pleine, 187 155 mB/t rejetés, 18 715 mB/t d'eau
perdus ; les bâches ASG démarrent à 30 %, l'arrêt d'urgence « niveau bas des GV » tombe à 25 % : parti
de 75 % d'eau, cela fait 50 secondes (d'après les débits mesurés). Des turbines industrielles suffisent
encore **à puissance réduite** : deux sur la vapeur dense et deux derrière avalent 30 000 mB/t, soit la
consigne à 16 % (calculé d'après leurs cuves, pas essayé).

| Vérifié en jeu (NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1, CrankShaft 1.7.1) | Résultat |
|---|---|
| Une sauvegarde d'avant le rendement (3 000 000 mB d'eau, 500 000 de vapeur, ASG 400 000 / 200 000 / 0 / 400 000) | relue : 27 000 000, 4 500 000, ASG 3 600 000 / 1 800 000 / 0 / 3 600 000 ; réécrite et relue : inchangée |
| Les machines posées | Léviathan : 201 cases, 4 piquages ; tour : 1 053 cases, 12 piquages ; FEnSU : 450 cases, 6 pieds — aux places lues dans les données de NTM |
| Avec Space 1.0.2 | le Léviathan est sa variante (`ChungusSpaceBlockEntity`) ; rendement lu sur la machine : 0,85 |
| Le levier du Léviathan HP, tiré à la main | de vapeur → vapeur basse pression à vapeur dense → vapeur ; cuves d'un milliard de mB |
| Les raccords | 21 attendus, tous faits ; celui du conduit de vapeur dense seulement après le levier ; aucun le long d'une paroi sans piquage |
| Eau par la bride bleue de l'est, vapeur par la rouge du sud | 27 000 000 mB entrés par la bleue (75 % de 36 000 000), 0 par la rouge |
| Vapeur à pleine puissance (99,8 %, 457 013 TU/t) | 186 960 mB/t, tout pris par le Léviathan HP, 0 rejeté, réserve vide |
| Léviathan HP | 186 960 mB/t de vapeur dense → 1 869 600 mB/t de vapeur, **317 832 HE/t** |
| Léviathan BP | 1 869 600 mB/t de vapeur → 18 696 mB/t de vapeur basse pression, **3 178 319 HE/t** |
| En tout | **3 496 151 HE/t** : 7,65 HE par TU (9 × 0,85), 7,63 fois la centrale du matin ; les mêmes nombres à deux essais |
| Ce que NTM affiche | Léviathan HP 318 kHE, Léviathan BP 3,18 MHE ; tours 9 350 mB sur 10 000 chacune ; FEnSU +69,99 MHE/s |
| Tours de refroidissement | 18 696 mB/t condensés à deux, jamais pleines (au plus 9 351 mB sur 10 000), panaches |
| Eau de l'EPR, boucle fermée | 26 944 362 → 26 944 357 mB en 660 ticks |
| FEnSU | 3 496 151 HE/t stockés, tout ce que sortent les turbines |
| L'écran du réacteur | 187 110 mB/t, 75 % d'eau ; les entiers envoyés tiennent en 16 bits (2 994, 20 772) |
| Réacteur à l'arrêt, sans combustible | 1 474 mB/t de vapeur dense, 27 570 HE/t |
| Pupitre | lié à 9 blocs, écrans en marche, 997 ‰ côté client |
| Conduit de vapeur dense cassé, à pleine puissance | réserve 9 000 000 mB, 187 155 mB/t rejetés, « SOUPAPES DES GV OUVERTES » à l'écran, 18 715 mB/t d'eau perdus |
| Eau perdue, depuis 40,5 % | ASG au tick 204 à 29,94 % (203 calculés), arrêt d'urgence « niveau bas des GV » au tick 339 à 24,95 % (135 ticks après, 135 calculés) : les durées de l'ancienne échelle (2 080 mB/t vaporisés, 600 d'ASG) |

**Avec la turbine modulaire de NTM: Cursed** (essayé le 2026-12-10, Cursed 1.0.1). Demandé : « Avec ntm
cursed addon le réacteur est compatible avec les turbines custom ? ». Oui : elle se branche comme le
Léviathan. Ses piquages de vapeur sont sur le réseau de tuyaux de NTM et prennent la vapeur dense ; on
les règle d'un clic droit avec l'identifiant de fluide de NTM, puis on assemble la turbine d'un clic
droit, main vide, sur son cœur. Un piquage reçoit la vapeur de son étage et rend la suivante, par ses deux
côtés : de la vapeur dense entre à l'est du premier, sa vapeur sort à l'ouest vers le second, dont la
vapeur basse pression ressort à l'est vers les tours. Chaque étage prend toute la vapeur qui lui arrive :
rien ne part aux soupapes.

**Son courant ne suit pas la vapeur, mais ses générateurs.** Régulée à 60 tours/s, elle laisse passer le
surplus de vapeur sans travailler (son admission tombe à 8 %) ; chaque générateur y donne 28 424 HE/t,
comme le dit son code. Son arbre fait au plus 300 blocs : 98 générateurs derrière deux étages, soit
2,8 MHE/t, **moins que les deux Léviathan** (3,5 MHE/t). Avec l'**Overdrive III** de NTM posé sur son cœur (un
clic droit), elle tourne à 107 tours/s en moyenne et donne près de 9 MHE/t, **2,6 fois les deux
Léviathan** : c'est l'équilibrage de Cursed.

| Vérifié en jeu (NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1, CrankShaft 1.7.1) | Résultat |
|---|---|
| La turbine essayée | cœur, arbre, étage de vapeur dense (piquage latéral et aubes 9 × 9), séparateur 9 × 9, étage de vapeur (piquage latéral et aubes 9 × 9), 98 générateurs 3 × 3 : 300 blocs de long, 105 pièces, masse 90,1 |
| Les piquages, réglés à l'identifiant de fluide de NTM (`hbm:fluid_identifier_multi`) | vapeur dense, vapeur ; assemblée d'un clic : 2 étages, charge 490 |
| Les raccords | 14 attendus, tous faits ; la prise de courant de Cursed, posée sous le premier générateur, liée au cœur |
| Vapeur à pleine puissance (99,8 %) | 186 960 mB/t, tout pris, 0 rejeté ; 18 696 mB/t de vapeur basse pression aux deux tours |
| Courant, régulée à 60 tours/s | 60,00 tours/s (59,99 à 60,01), admission 7,9 % : **2 785 598 HE/t**, 28 424 par générateur ; 0,80 fois les deux Léviathan |
| Avec l'Overdrive III | la régulation oscille de 93 à 121 tours/s, 107 en moyenne : **8 978 891 HE/t**, 91 621 par générateur ; 2,57 fois les deux Léviathan ; rien ne casse (d'après son code, l'arbre siffle au-dessus de 65 tours/s) |
| Branchée sur un réacteur déjà à pleine puissance | elle s'emballe quelques secondes, jusqu'à 500 tours/s (11,6 MHE/t en moyenne sur la première demi-minute), puis se cale à 60 |
| Ce que Cursed et NTM affichent | cœur : 60,00 tours/s, masse 90,10 ; piquage : vapeur dense, 1 871 300 mB de vapeur rendus, 2,79 MHE ; FEnSU : +55,7 MHE/s |
| Eau de l'EPR, boucle fermée | 26 944 361 → 26 944 356 mB en 660 ticks |

### La salle de commande

L'écran du réacteur (`EprMenu`, `EprScreen`), au style du kit de DoHy, ouvert d'un clic sur n'importe
quelle partie (il reste ouvert à 16 blocs de la porte). Deux onglets après le titre : **CONDUITE**
(ci-dessous) et **SÛRETÉ** (voir « La sûreté ») ; l'écran rouvre le dernier. Onglet CONDUITE :

- **la carte du cœur** : les 241 positions comme dans le vrai cœur (17 rangées, de 7 à 17 assemblages),
  chaque assemblage coloré selon son usure, du bleu (neuf) au brun (épuisé) en passant par le vert, le
  jaune et l'orange ; un point violet marque le plutonium ; la carte luit en bleu quand le réacteur
  tourne ; une bulle donne le combustible et l'usure de chaque assemblage ;
- **la puissance** (en % et en TU/t), sa jauge et la **consigne**, réglable de 1 en 1 ou de 10 en 10
  (le plafond s'affiche s'il la limite) ;
- les boutons **DÉMARRER / ARRÊTER / RÉARMER**, **ARRÊT D'URGENCE** (les grappes tombent), et, cuve
  ouverte, **VIDER LA CUVE** (tous les assemblages sortent, un par demi-seconde : ceux qui ont servi
  sortent chauds) ;
- **le primaire** : température moyenne, branches chaude et froide, pression, combustible ;
- **la conduite** : les grappes d'arrêt et de pilotage (jauges d'insertion), le bore et sa réserve, le
  xénon, la réactivité, la période, la chaleur résiduelle ;
- **la vapeur** : le niveau des générateurs, la vapeur produite (mB/t), la réserve, les soupapes ;
- les trois cases (assemblages neufs, bore, assemblages sortis) et l'inventaire, avec le clic
  majuscule ;
- en tête, l'état (EN MARCHE, DÉMARRAGE, À L'ARRÊT, ARRÊT D'URGENCE, FUSION DU CŒUR) et l'alarme du
  moment (le stade de l'accident grave, le cœur découvert ou endommagé, la cause de l'arrêt d'urgence, le
  bore qui manque, les soupapes du pressuriseur ou des GV, le niveau bas des GV, moins de deux trains) ;
- un démarrage refusé dit pourquoi, quelques secondes sous les boutons (cœur fondu, endommagé, primaire à
  remplir, deux trains requis, cuve vide), et en clair dans le chat.

Les mesures passent par les données synchronisées du menu (des entiers de 16 bits, mis à l'échelle),
la carte du cœur avec (un octet par assemblage) ; les boutons, par le clic de menu du jeu.

| Vérifié en jeu | Résultat |
|---|---|
| Cœur en trois tiers d'usure et assemblages de MOX, démarrage, écran ouvert | 99,7 % ; carte en bleu, vert et jaune, points violets |
| Consigne −10, −10, +1 | 81 %, la puissance la suit (80,7 %) |
| Bouton d'arrêt d'urgence | arrêt d'urgence « manuel », grappes d'arrêt en bas |
| Réarmer, attendre, vider la cuve | cuve ouverte, 241 assemblages sortis, 0 restant |

### Le pupitre de conduite (2026-12-10)

Demandé : « je voudrais aussi le même système de contrôle que le RBMK avec un multibloc station
console (NTM NEXT) ».

**Le multibloc** (`dohy:epr_console`, `EprConsole`, `EprConsoleBlock`, `EprConsolePartBlock`) : 5 de
large, 3 de haut, 2 de profondeur. Devant, **un pupitre incliné** de cinq modules — au milieu, l'arrêt
d'urgence, un champignon rouge sur son socle jaune ; derrière, **un mur d'écrans** : le grand (la carte
du cœur) entre deux colonnes de trois petits. La rangée de devant n'a qu'un étage : on voit le mur
par-dessus le pupitre. Même fabrication que la cuve : un maillage par case (`tools/epr_assets.py`), les
mêmes matières lisses, des décors peints. Il se pose d'un bloc (le module du milieu), tourné vers soi ;
casser une partie rend le pupitre entier.

**Le pupitre est vivant**, comme celui du RBMK (demandé : « le pupitre de conduite doit être animé et
fonctionnel comme celui du RBMK ») : à moins de 32 blocs, ses sept écrans montrent le réacteur en direct
(`EprConsoleRenderer`, `EprConsolePainter`).

- **Le grand écran** : l'état et la puissance en tête ; **la carte du cœur**, chaque assemblage à la
  couleur de sa puissance, une barre par grappe à la couleur de son groupe, longue comme son insertion —
  on y voit les grappes monter et descendre ; à gauche le bore, le xénon, la température du combustible,
  l'assemblage le plus chargé et la marge d'arrêt ; à droite les deux familles de grappes et le pilotage
  (AUTO et sa consigne, MANU et sa cible de bore) ; en bas, l'alarme du moment.
- **Les six petits** sont les six écrans de mesure du pupitre, leur valeur en grand ; celui de la
  puissance trace sa courbe, seconde après seconde.
- **Les touches du plan incliné** s'allument : vertes en marche, ambre à l'arrêt (fixes en pilotage
  manuel), rouges et rapides en alarme, quand un cadre rouge bat autour du grand écran ; un témoin bat
  chaque seconde au coin de l'écran.

L'image des écrans est une texture par pupitre (272 × 396, huit points par pixel de modèle, une police
de 5 × 7 points dessinée dans le code), repeinte quand l'état change, au tick du client ; elle se dessine
à pleine lumière : le pupitre luit la nuit. Plus loin que 32 blocs, ou sans réacteur, il reste les écrans
peints du modèle, que le serveur tient à l'état du réacteur chaque seconde (la propriété `etat` des
parties) : **éteints** sans réacteur, puis **arrêt** (bleu et ambre), **marche** (cyan et vert),
**alarme** (rouge).

**La liaison.** Posé, le pupitre se lie au réacteur EPR chargé le plus proche, à **48 blocs** au plus ;
le bouton LIER de son écran passe au suivant. **L'outil de liaison du RBMK de NTM** (`hbm:rbmk_tool`)
fait le même geste que pour un RBMK (`EprLink`) : clic droit sur le réacteur, il retient sa position ;
clic droit sur le pupitre, il le lie. Accroupi, main vide, le pupitre dit à quel réacteur il est lié.
Plusieurs pupitres peuvent commander le même réacteur. Le pupitre ne porte aucune physique : tout est
au réacteur.

**Les grappes, une par une** (`EprRods`, `EprCore`). Les 89 grappes de commande ont chacune leur
position, aux places des 89 mécanismes du couvercle : **36 de pilotage** (2 500 pcm en tout) et **53
d'arrêt** (7 500 pcm) — ce partage est celui de DoHy, pas un relevé du vrai. **Cinq groupes de
couleur**, comme sur le pupitre du RBMK : rouge, jaune et vert pour l'arrêt (entrelacés dans tout le
cœur : 17, 16 et 20 grappes), bleu et violet pour le pilotage (le centre, 16 ; le tour, 20).
L'opérateur les redistribue.

- **Pilotage automatique** (par défaut) : rien ne change. Les deux familles vont d'un bloc, la
  régulation tient la consigne. Le cœur d'avant et celui-ci donnent **les mêmes nombres au bit près**
  sur quatre scénarios (démarrage, consignes, arrêt, xénon, arrêt d'urgence, réarmement, sauvegarde,
  cœur partiel et mixte, accident grave jusqu'au récupérateur, six heures d'usure : 187 relevés).
- **Pilotage manuel** : chaque grappe suit le **niveau d'extraction** que l'opérateur lui donne (0 % :
  en bas ; 100 % : sortie), à 2 % par seconde ; le bore suit **la cible** qu'il donne (10 ppm par
  seconde ; la dilution est gratuite, la boration puise dans la réserve). Plus de consigne ni de
  régulation : la puissance est celle que la réactivité lui donne. **Les protections restent** (109 %,
  période courte, assemblage trop chargé, pressions, température, GV, cœur découvert).
- **Une grappe désalignée** de sa famille déforme la carte de puissance : plus enfoncée, elle fait de
  l'ombre à son assemblage (jusqu'à −50 %) et à ses quatre voisins (−12,5 %) ; moins enfoncée, elle
  tire la puissance à elle (jusqu'à +50 %). Une seule grappe sortie quand sa famille est en bas : un
  point chaud, et l'arrêt d'urgence « puissance d'un assemblage trop haute ». Grappes alignées, la
  carte reste celle de l'usure.
- **Démarrer à la main** : DÉMARRER (rien ne bouge), sortir les grappes d'arrêt (50 s), placer le
  pilotage, diluer le bore jusqu'à une période stable, puis monter par paliers de quelques ppm ; le
  xénon se suit au bore. Tout sortir d'un coup, bore bas : la protection « période » arrête tout.
- L'arrêt, normal ou d'urgence, fait descendre toutes les grappes et efface les demandes. Le retour en
  automatique reprend chaque famille à sa position moyenne, la réaligne, et la rampe de consigne
  repart de la puissance du moment.

**L'écran** (`EprConsoleMenu`, `EprConsoleScreen`, 420 × 250), à la manière du pupitre du RBMK :

- **la carte du cœur** : 241 assemblages colorés selon leur puissance (du bleu sombre au bleu clair à
  la nominale, puis à l'orange à 125 % et au rouge à 150 %) ou leur usure, au choix ; sur ceux qui
  portent une grappe, une barre à la couleur de son groupe, longue comme son insertion (un trait blanc :
  la demande ; un point blanc : le pilotage). **Un clic choisit un assemblage, un glisser en choisit plusieurs** ; une bulle
  dit le combustible, l'usure, la puissance, la grappe ;
- **TOUTES, AUCUNE, PILOTAGE, ARRÊT**, et **les cinq groupes** : clic, choisir ses grappes ; clic
  droit, y ranger le choix ;
- **le niveau d'extraction** (la barre, ±1, ±10, ou les chiffres du clavier) et **APPLIQUER** (ou
  Entrée) : en marche et en manuel seulement ;
- **AUTO / MANUEL**, la consigne de l'un, la cible de bore de l'autre ; le bore, sa réserve, **la
  marge d'arrêt** (l'antiréactivité si toutes les grappes tombaient) ;
- **la puissance** et sa courbe (deux minutes et demie), **DÉMARRER / ARRÊTER / RÉARMER**, et
  **l'arrêt d'urgence sous son capot** : un clic l'ouvre, un second fait tomber les grappes ; le
  primaire, la période, la réactivité, l'assemblage le plus chargé ;
- **six écrans de mesure** : clic, changer de mesure (puissance, usure, xénon, combustible,
  extraction) ; clic droit, mesurer les assemblages choisis (rien de choisi : tout le cœur).

Le choix d'assemblages reste à l'écran du joueur et part avec chaque commande (paquet
`epr_console_command`) ; l'état du pupitre (`EprConsoleState` : les grappes, la puissance et l'usure
par assemblage, la courbe, les six écrans, les mesures d'ensemble) arrive deux fois par seconde à
l'écran ouvert (`epr_console_state`), une fois par seconde aux écrans du mur pour les joueurs proches
(`epr_console_live`) ; les autres mesures du réacteur sont celles de sa salle de commande. Le pupitre reste ouvert à huit blocs. **La salle de commande du réacteur
reste** : elle dit « MARCHE MANUELLE » et « GRAPPES DÉSALIGNÉES ».

Sauvegarde : les positions, demandes et groupes des grappes, le pilotage et la cible de bore avec le
réacteur (version 3 ; une sauvegarde d'avant reprend avec ses deux familles d'un bloc, au bit près) ;
le lien et les six écrans avec le pupitre.

Deux essais sans Minecraft tournent en CI (`tools/EprCoreTest.java`, `tools/EprConsolePainterTest.java`) :
la conduite automatique tient ses nombres de référence, le pilotage manuel reste jouable, les écrans ne
dessinent rien hors de leur image.

| Vérifié en jeu (NTM NEXT 1.0.5, CrankShaft 1.7.1) | Résultat |
|---|---|
| Pupitre posé loin de tout réacteur | « aucun réacteur EPR à moins de 48 blocs », écrans éteints |
| Pupitre posé à 12 blocs d'un EPR | ses 19 parties, lié de lui-même, écrans à l'arrêt |
| Outil de liaison du RBMK de NTM (`hbm:rbmk_tool`) | le réacteur retenu, le pupitre lié ; refus à 70 blocs ; « d'abord le réacteur » sans position |
| Écran ouvert, cœur chargé | lié, 241 assemblages, à 12 blocs |
| Automatique, démarrage complet | 99,8 %, pilotage à 14 %, arrêt sorti, grappes alignées, écrans en marche |
| Écrans du mur, côté client | état reçu (998 ‰), l'image tenue à jour, écran 1 : 1 896 TU/t ; captures de jour et de nuit |
| MANUEL, par le réseau depuis l'écran | pilotage manuel, en marche |
| La grappe du centre à 0 % (choisie à l'écran, APPLIQUER) | en bas ; son assemblage à 817 TU/t contre 1 608 au bord (0,508) ; 84,2 %, « GRAPPES DÉSALIGNÉES » |
| Groupe violet, écran 1 sur le choix, écran 6, cible de bore −5 ppm | tous pris par le serveur |
| Sauvegarde relue | le réacteur : manuel, grappe, groupe, cible de bore ; le pupitre : lien, écrans |
| Arrêt d'urgence depuis le pupitre | arrêt d'urgence « manuel », grappes en bas en 2 s, écrans en alarme |
| Casser une partie | plus un bloc du pupitre, un pupitre en objet |
| Recette | chargée sans erreur avec NTM NEXT |

### La sûreté

L'EPR est un réacteur « évolutionnaire » : quatre trains de sauvegarde indépendants, une double
enceinte (deux parois de béton, 2,6 m en tout), un récupérateur de corium (une chambre d'étalement
d'environ 170 m², noyée sans pompe). DoHy reprend les trois (`EprCore`, `EprBlockEntity`,
`EprAccident`), d'après Wikipédia et l'IRSN.

**Quatre trains de sauvegarde**, chacun suffisant seul (4 × 100 %) :

- sa **bâche ASG** (alimentation de secours des générateurs de vapeur, 3 600 000 mB) : sous 30 %
  d'eau dans les GV, chaque train en service y verse 1 350 mB/t ;
- sa part de l'**injection de sécurité** (250 mB/t) : l'eau borée (2 500 ppm, 50 degrés) de la **bâche
  de l'enceinte** (l'IRWST, 2 000 000 mB) entre dans le primaire quand il manque d'eau (sous 90 %) ou de
  pression (sous 131 bar) ;
- l'eau alimentaire au-dessus de 50 % des GV remplit les bâches ASG (900 mB/t chacune), puis l'IRWST
  (500 mB/t, pour 4 500 mB d'eau alimentaire : l'eau du primaire n'a pas changé d'échelle avec le
  rendement). Un réacteur neuf les a pleines ;
- un train s'**isole** à la salle de commande (l'entretien : l'EPR est fait pour en avoir un en
  maintenance en marche). **Il en faut deux en service pour démarrer.**

**Le gavé-ouvert.** Le primaire garde 300 000 mB d'eau. Les GV à sec (eau alimentaire et ASG perdues),
il chauffe ; à 176 bar (355 degrés) les **soupapes du pressuriseur** s'ouvrent et son eau part en vapeur
dans l'enceinte (220 TU par mB) ; l'injection de sécurité la remplace par l'eau de l'IRWST. Il tient tant
que l'IRWST a de l'eau : des heures.

**L'accident grave**, quand plus rien ne remplace l'eau du primaire (l'IRWST vide, ou aucun train en
service) :

1. sous 35 % d'eau, **le cœur se découvre** : la chaleur résiduelle chauffe les gaines à nu ; au-delà de
   **1 200 degrés**, leur zirconium s'oxyde et chauffe trois fois plus vite (l'hydrogène, que les
   recombineurs de l'enceinte brûlent : pas d'explosion) ; le cœur se dégrade (arrêt d'urgence « cœur
   découvert », sous la moitié de l'eau) ;
2. à **2 800 degrés, le cœur fond** dans la cuve ;
3. **cinq minutes plus tard, la cuve cède** : **son fond se déchire** (un fracas sourd, fumée et vapeur
   jaillissent du puits) et **le corium coule par le fond percé** dans le **récupérateur** (la chambre
   d'étalement du radier, briques de zircone et béton sacrificiel), que l'IRWST noie d'elle-même, sans
   pompe ; **les hublots du radier rougeoient**. Comme sous un RBMK de NTM fondu, **le corium se répand
   sous le réacteur** pendant la coulée : les blocs de corium de NTM (`hbm:block_corium` au cœur de la
   masse, ailleurs un tiers de corium et deux tiers de corium concassé, `hbm:block_corium_cobble`, qui
   dégaze du radon chez NTM) remplacent le sol sous le socle, du puits vers les bords, débordent d'un bloc
   tout autour et descendent d'un bloc sous le puits (46 blocs en deux minutes et demie, ni la roche du
   fond ni les blocs à inventaire). Noyé, le corium du récupérateur refroidit en faisant bouillir l'eau de
   la bâche : tant que l'eau alimentaire la remplit, il y reste pour toujours ;
4. le récupérateur **à sec** (l'IRWST vide), le corium ronge le radier ; l'enceinte fume à son pied. De
   l'eau revenue dans la bâche le noie de nouveau ;
5. **dix minutes à sec, le radier cède** : le corium descend plus bas sous le réacteur (de trois à cinq
   blocs sous le socle : 3 × 3, puis une croix, puis un bloc), et **son cœur encore liquide, le corium
   coulant de NTM** (`hbm:corium_block`), fond le sol sous lui et s'enfonce, comme celui des réacteurs de
   NTM, jusqu'à ce qu'il fige ; du **radon dense de NTM** s'échappe au pied de l'enceinte et des
   **retombées** tombent à 16 blocs alentour pendant vingt minutes (si NTM abîme le monde) ; tout le
   serveur l'apprend.

**Ce qu'on voit quand la cuve cède** (demandé le 2026-12-10 : « en cas d'accident le fond de la cuve doit
s'ouvrir (genre cassé) et le corium doit couler par le dessous, aide-toi des autres meltdowns des
réacteurs de NTM », puis « il doit répandre en dessous des blocs de corium comme les RBMK ») :

- **le fond de cuve percé** : un trou déchiqueté autour du pôle, trois déchirures qui remontent le fond,
  des lèvres chauffées à blanc, l'acier rouge puis roussi tout autour, des lambeaux arrachés qui pendent
  vers le puits ; par la brèche, l'intérieur de la cuve et le bain de corium luisent. Les parties que la
  brèche touche (33 cases) prennent un second modèle, `percee=true` ;
- **la coulée** : un jet de corium qui luit et défile vers le bas, de la brèche au bain du puits, deux
  filets aux déchirures, un remous où il tombe ; plein les 20 premières secondes, il s'amincit (un quart à
  5 min) et s'arrête à 6 min. Les lèvres gouttent encore ensuite, le bain crache ; noyé, le puits fume de
  vapeur ; à sec, de fumée et de flammes ;
- **le corium répandu dessous**, qu'on voit affleurer et grésiller tout autour du socle.

**Comme les réacteurs de NTM** (lu dans NTM NEXT 1.0.5, les noms et les appels seulement, rien de
copié) : sa REP fondue met son corium coulant à la place du combustible et explose ; son RBMK change ses
colonnes en débris et son combustible en corium coulant ; ce corium fond ce qui résiste peu sous lui,
s'enfonce, puis fige en corium (un tiers) ou en corium concassé (deux tiers). Sous l'EPR, le corium
recueilli est déjà figé, dans ces mêmes proportions ; seul son cœur, à la percée du radier, s'enfonce.
Le réacteur garde son socle et son enceinte : pas d'explosion, la double enceinte tient.

Les joueurs à moins de 64 blocs sont prévenus dans le chat à chaque stade (cœur découvert, fusion, cuve
cédée, récupérateur à sec ou de nouveau noyé), ceux à moins de 32 quand les soupapes s'ouvrent. Le cœur
fondu ne diverge plus, ne se recharge plus, ne redémarre plus ; après la cuve cédée, le primaire est
ouvert sur l'enceinte (1 bar).

**La chronologie** (simulée, cœur à l'équilibre après des jours à pleine puissance) :

| Perte de l'eau alimentaire à pleine puissance | Ce qui se passe |
|---|---|
| Les quatre trains en service | arrêt d'urgence à 72 s ; l'ASG tient les GV une heure ; puis gavé-ouvert : soupapes à 1 h 36, injection, l'IRWST baisse d'environ 80 000 mB par heure ; plus de 24 h de marge |
| Les quatre trains isolés | GV à sec à 18 min ; soupapes à 41 min ; le primaire bout en une dizaine de minutes ; gaines oxydées à 53 min ; fusion à 56 min ; cuve cédée à 61 min ; le corium reste noyé (l'IRWST pleine en a pour des heures) |
| Les trains isolés et l'IRWST vide d'un accident précédent | la même chose, puis le récupérateur à sec et le radier percé dix minutes plus tard (le corium descend de trois à cinq blocs sous le socle) |

**Un cœur dégradé mais renoyé à temps** (comme à Three Mile Island) ne fond pas, mais ne redémarre plus :
il faut **vider la cuve** ; ses assemblages sortent chauds, même neufs. La cuve vide, le cœur est réparé.

**La double enceinte et le rayonnement.** Le cœur intact, l'enceinte (béton précontraint et liner d'acier,
coque de béton armé) arrête tout. Le réacteur est une source du **rayonnement direct** de DoHy (tag
`dohy:sources_conteneurs`, comme le ratelier de piscine) : il rayonne par sa porte, en ligne droite, ce
qu'il donne lui-même (`DirectSource`) :

- les **assemblages sortis**, chauds, de la case des sortis : le danger de NTM de chacun, à mener à la
  piscine ;
- son **cœur abîmé**, au contact : 200 mSv/s pour un cœur entièrement dégradé, **300 mSv/s** fondu dans
  l'enceinte, **3 000** le récupérateur à sec, **30 000** le radier percé. La dose baisse avec le carré de
  la distance, et le béton et l'acier du réacteur l'arrêtent derrière lui.

**Casser un réacteur fondu** : il ne rend rien, ni le réacteur ni ses assemblages ; son corium reste sur
place, au fond du récupérateur (3 × 3 blocs de corium de NTM), et du radon s'échappe. Cassé, un cœur
dégradé rend ses assemblages, chauds, et relâche un peu de radon.

**L'onglet SÛRETÉ de la salle de commande** :

- **les quatre trains** : la bâche ASG de chacun (jauge et %), ce qui coule (voyants ASG et RIS), le
  bouton ACTIF / ISOLÉ, le nombre en service ;
- **l'enceinte** : l'IRWST, l'eau du primaire, l'injection (mB/t), les soupapes, le **rayonnement à la
  porte** (mSv/s à un bloc), la double enceinte (étanche, ou contournée une fois le radier percé) ;
- **l'accident grave** : la température des gaines, le cœur dégradé (%), les quatre stades en voyants
  (FUSION EN CUVE, RÉCUPÉRATEUR NOYÉ, RÉCUPÉRATEUR À SEC, RADIER PERCÉ), le temps avant que la cuve cède,
  l'érosion du radier ;
- l'onglet passe à l'orange quand les secours travaillent (ASG, injection, soupapes) ou qu'il reste moins
  de deux trains, et clignote en rouge quand le cœur est abîmé.

| Vérifié en jeu (NTM NEXT 1.0.5, accéléré) | Résultat |
|---|---|
| Un seul train en service, DÉMARRER | refusé (« deux trains requis » sous les boutons et dans le chat) ; le réacteur reste à l'arrêt |
| Les quatre trains en service | démarrage, 99,8 % ; IRWST 2 000 000 mB, ASG 1 600 000 mB |
| Eau alimentaire coupée à pleine puissance, cœur à l'équilibre | arrêt d'urgence « niveau bas des GV » à 1 338 ticks ; l'ASG verse 811 800 mB en 5 min, les GV ne descendent pas sous 22 % ; soupapes fermées, primaire plein |
| Bâches ASG vides, GV à sec | soupapes du pressuriseur à 33 208 ticks, injection à 34 398 (1 000 mB/t) ; le primaire ne descend pas sous 90 %, gaines à 354 degrés |
| IRWST vide, primaire à 30 % | gaines oxydées à 6 356 ticks, fusion à 9 431 ; voyants rouges ; démarrage refusé (« le cœur a fondu ») ; 300 mSv/s à la porte |
| IRWST remplie | la cuve cède 5 878 ticks plus tard ; corium dans le récupérateur, `corium=true` (hublots lumineux, vus de nuit) ; primaire à 1 bar |
| IRWST vidée | radier percé 12 002 ticks plus tard (10 min) : 15 blocs de corium de NTM dessous, 30 000 mSv/s à la porte, radon, retombées, message à tout le serveur |
| Casser le réacteur percé | aucun EPR au sol ; 9 blocs de corium au fond du récupérateur, 24 bouffées de radon |

*Relevé avant le rendement × 9 du 2026-12-10 : les mB des bâches ASG y sont à l'ancienne échelle (neuf
fois plus aujourd'hui : 14 400 000 mB pour les quatre) ; les durées et les niveaux n'ont pas changé
(voir « La centrale »).*
| Rayonnement à la porte | intact et vide : 0 ; 4 assemblages `hbm:pwr_fuel_hot_meu` sortis : 200 mSv/s (50 chacun) ; cœur dégradé à 50 % : 100 de plus |
| Cœur dégradé à 10 %, puis renoyé (Three Mile Island) | pas de fusion, gaines à 87 degrés ; démarrage refusé (« endommagé ») ; cuve vidée : 241 assemblages, tous chauds ; le cœur est réparé |

### La recette (NTM NEXT)

| | | |
|---|---|---|
| chaudière industrielle | contrôleur PWR | chaudière industrielle |
| ducrete renforcé | cuve PWR | ducrete renforcé |
| chaudière industrielle | bloc de zirconium | chaudière industrielle |

- **4 chaudières industrielles** (`hbm:machine_industrial_boiler`) : les quatre générateurs de vapeur ;
- **le contrôleur PWR** (`hbm:pwr_controller`) : le contrôle-commande ;
- **la cuve PWR** (`hbm:pwr_casing`) ;
- **2 ducretes renforcés** (`hbm:reinforced_ducrete`) : la double enceinte ;
- **1 bloc de zirconium** (`hbm:block_zirconium`) : les gaines de M5 et les briques de zircone du
  récupérateur.

Sans NTM NEXT, pas de recette : le réacteur reste dans l'onglet créatif des machines de Berskar.

**Le pupitre de conduite** (`dohy:epr_console`), à l'établi :

| | | |
|---|---|---|
| vitre | vitre | vitre |
| circuit analogique | contrôleur PWR | circuit analogique |
| plaque d'acier | lingot de bore | plaque d'acier |

(`minecraft:glass_pane`, `hbm:circuit_analog`, `hbm:pwr_controller`, `hbm:plate_steel`,
`hbm:ingot_boron` : les écrans, le contrôle-commande, la tôle, et le bore des grappes.)

### Crédits

La direction artistique dont s'inspire le dessin est celle de NTM NEXT (HBM pour le mod d'origine,
movblock et les contributeurs de Warfactory pour le portage), de NTM: Cursed (Leafia) et de NTM: Space
(JamesH_2, Mellow). Les blocs de la recette, le combustible, la vapeur dense, le corium, le radon et les
retombées sont ceux de NTM NEXT. Le pupitre de conduite reprend les gestes du pupitre du RBMK de NTM
(la grille, le choix des colonnes, les cinq groupes de couleur, le niveau à appliquer, l'arrêt d'urgence
sous son capot, les six écrans de mesure, l'outil de liaison) ; son code, son maillage et ses textures
sont de DoHy, rien n'est copié. Les chiffres du réacteur viennent de Wikipédia (EPR) ; ceux du
récupérateur de corium, de l'IRSN.

## Les palettes d'armement (2026-11-13)

Une palette de bois (`dohy:palette`) où l'on range obus, munitions et missiles, montrés en **caisses
d'armement en 3D**. Compatible **Create** et **NTM NEXT**.

### Le bloc

- **Recette** : trois dalles de bois sur deux planches (`SSS` / `P P`) → deux palettes. Hache.
- Une palette porte **16 piles**. Posées côte à côte au même niveau, les palettes **s'assemblent**
  jusqu'à **3 × 3** : un seul stock (16 piles par palette, 144 pour un groupe de neuf) et une seule
  pile de caisses. Au-delà, l'ensemble est coupé en plusieurs groupes (du nord-ouest vers le
  sud-est, le plus grand rectangle d'abord : quatre palettes en ligne font un groupe de trois et
  une palette seule).
- Chaque palette garde ses propres piles : assembler ou séparer des palettes ne déplace rien, et une
  palette cassée ne rend que ce qu'elle portait.
- **Accepte trois familles** (tags `dohy:palette/obus`, `dohy:palette/munitions`,
  `dohy:palette/missiles`, qu'un pack de données peut compléter) :
  - **obus** : obus d'artillerie de 16 pouces, obus de 240 mm, mini-nukes, roquettes de NTM NEXT ;
    les fusées du jeu ;
  - **munitions** : toutes les cartouches et munitions standard de NTM NEXT, la bande du Goalkeeper,
    les caisses de munitions ; les flèches du jeu ;
  - **missiles** : tous les missiles de NTM NEXT (missile sur mesure compris) et les nacelles de
    roquettes du HIMARS.

### Les caisses

- **Obus** : caisse longue de bois peint kaki, deux par étage, poignées de corde, bande jaune.
- **Munitions** : boîte métallique olive, six par étage, poignée et levier.
- **Missiles** : caisse géante de bois sable cerclée de fer, une par palette et par étage ; sur des
  palettes alignées, la caisse **court sur toute la rangée** (trois palettes : une caisse de près de
  trois blocs), plaque de danger et flèche au pochoir sur le tronçon du milieu.
- **Jusqu'à trois étages** ; un étage d'une palette vaut un tiers de ses 16 piles. On monte une pile
  jusqu'à trois caisses avant d'entamer la palette suivante, les missiles en bas, puis les obus,
  puis les munitions ; rien ne flotte. Les caisses suivent l'axe long du groupe (pour un groupe
  carré, celui de la palette posée).
- On marche sur les caisses : la forme suit la pile de chaque case (3 px pour une palette nue,
  un bloc et demi pour trois étages de caisses géantes).

### Les mains

- Clic avec un obus, une munition ou un missile : rangé dans le groupe ; **accroupi**, tout ce que le
  sac en contient. Le compte s'affiche (« Palettes : 23 / 144 piles »).
- Clic sans, ou avec autre chose : le **stock du groupe**, une rangée de 16 cases par palette, le
  compte par famille en haut ; au-delà de six palettes, la molette ou les flèches font défiler.
- Un comparateur lit le remplissage du groupe.

### Create et NTM NEXT

- Par n'importe quelle face, la **capacité d'objets** de NeoForge donne le stock du groupe entier :
  entonnoirs, glissières, bras mécaniques de Create, grues et convoyeurs de NTM NEXT chargent et
  déchargent une palette comme un coffre (relu dans leurs jars : tous deux interrogent cette
  capacité ; Create Fly aussi, `AllTransfer` et `Capabilities.Item.BLOCK`). Les entonnoirs du jeu
  aussi.
- Le tag `create:simple_mounted_storage` laisse Create **embarquer les palettes chargées** sur ses
  machines mobiles (trains, chariots), contenu compris : sans face, la capacité ne donne que les
  piles de la palette elle-même, pour que rien ne compte deux fois.

### Code

- `palette/DoHyPalette` (enregistrement, capacité), `PaletteBlock`, `PaletteBlockEntity` (stock
  propre, vue du groupe, pile de caisses du contrôleur — le coin nord-ouest), `PaletteGroups`
  (regroupement autour d'une palette posée ou cassée), `PalettePlan` et `CrateLayout` (découpage
  et pile de caisses, sans Minecraft : testés seuls en CI par `tools/PaletteLayoutTest.java`),
  `PaletteFamily`, `PaletteMenu` ; `client/palette/PaletteRenderer` (les caisses),
  `PaletteScreen`.
- Modèle, textures (palette et image des caisses), recette, tags : `tools/dohy_assets.py`.

## L'encyclopédie et les plans de construction (2026-11-14)

Demandés le 2026-11-14, avec le pass mensuel, le marché noir, les boss de métier et les donjons
façon V12 : ces deux-là forment le premier des trois lots. L'encyclopédie explique tout le mod en
jeu ; les plans posent l'hologramme d'une structure à plusieurs blocs, comme le Blueprint de
Paladium.

### L'encyclopédie

- **L'ouvrir** : touche **J** (à changer dans les commandes du jeu), bouton vert **?** de
  l'inventaire (à gauche du bouton rouge du menu principal), carte « Encyclopédie » de la section
  AIDE du menu principal, `/encyclopedie` ou `/wiki` ; `/encyclopedie <fiche>` ouvre une fiche
  (les noms se complètent).
- **Le sommaire** : le cartouche (fiches, lues, nouvelles), « À LIRE » (les fiches découvertes et
  pas encore lues, marquées NOUVEAU), puis une section par catégorie — Débuter, Économie, Métiers,
  PalaMod, Donjons, Faction, La Terre, Lieux, Agriculture, Technique : **68 fiches** (65, puis le
  pass, le marché noir et les boss de métier).
- **Une fiche** : son résumé et ses sections (paragraphes, puces, commandes, astuces) dans la mise
  en page `TEXT` du kit ; **TA PROGRESSION** quand la fiche en nomme une (argent, les quatre métiers,
  un métier et ses quatre prochains déblocages, contrats, musée, succès, RPG, faction, guerre,
  pays de la Terre, améliorations, pass, boss de métier) ; **PLANS DE CONSTRUCTION** (un clic donne le plan, une seule
  fois par structure dans le sac) ; **COMMANDES ET TOUCHES** (un clic lance une commande sans
  argument : le serveur ne lance que celles écrites dans la fiche ouverte) ; **VOIR AUSSI**.
- **La découverte** : une fiche se découvre quand on croise son système — un objet dans le sac
  (identifiant ou tag), une dimension, un menu du kit ouvert ; douze fiches de départ sont là
  d'emblée. Toutes les cinq secondes, le sac et la dimension sont comparés aux déclencheurs ; un
  menu découvre les siennes à son ouverture. Une fiche découverte s'annonce dans le chat, avec un
  lien **[Lire]** (plusieurs à la fois : **[Ouvrir]**) ; à la première connexion, un message
  d'accueil invite à ouvrir l'encyclopédie. Fiches découvertes et lues : attachement
  `encyclopedia` du joueur, gardé à la mort.

#### Écrire une fiche

Les fiches vivent dans `data/encyclopedia.json`, copié dans le jar sous `data/dohy/` (un datapack
peut donc le remplacer). Sur le serveur, `/encyclopedie admin recharger` (opérateur) relit le
fichier sans redémarrer.

```json
{
  "categories": [{"id": "palamod", "name": "PalaMod", "color": "EF3826", "icon": "palamod:paladium_ingot"}],
  "entries": [{
    "id": "grinder", "category": "palamod", "order": 3, "icon": "palamod:grinder",
    "title": "Le grinder",
    "card": ["Multibloc 3 x 3 x 3", "Forge les outils"],
    "summary": ["Le grinder forge les outils en paladium..."],
    "sections": [{"title": "La structure", "text": ["- une puce", "! une astuce", "un paragraphe"]}],
    "commands": ["/plan grinder : recevoir le plan", "J : ouvrir l'encyclopedie"],
    "see": ["equipement", "machines"],
    "progress": "",
    "plans": ["grinder"],
    "discover": {"always": false, "items": ["palamod:grinder", "#palamod:un_tag"],
                 "dimensions": ["palamod:miner"], "views": ["dohy:dimminer_entry"]}
  }]
}
```

- **Textes sans accents** : les polices du kit n'en ont pas. Un titre tient en 16 caractères (il
  partage la carte du sommaire avec la pastille NOUVEAU), une ligne de carte en 30.
- Dans une section, une ligne qui commence par `- ` est une puce, par `/` une commande, par `! `
  une astuce (en or) ; le reste est un paragraphe.
- `commands` : « ce qu'on tape : ce que ça fait ». Une commande sans `<` ni `[` est lançable d'un
  clic.
- `progress` : `argent`, `metiers`, `metier:miner|hunter|farmer|alchemist`, `contrats`, `musee`,
  `succes`, `rpg`, `faction`, `guerre`, `terre`, `ameliorations`.
- `views` : les identifiants des menus du kit (`dohy:` + l'identifiant du `MenuController`).
- **`tools/check_encyclopedia.py`** (et la CI) vérifie tout ce qu'une fiche nomme : voisins,
  catégories, objets et tags, plans, menus, dimensions, progressions, racines des commandes,
  textes sans accents, longueur des titres et des lignes. Au chargement, le journal du serveur
  dit `Encyclopedie : 68 fiches en 10 categories`, suivi des problèmes s'il y en a.

### Les plans de construction

Un objet, le **Plan de construction** : dans l'onglet des machines, fabriqué avec trois papiers et
un lapis-lazuli, reçu depuis une fiche, ou par `/plan <structure>` (`/plan` seul ouvre la fiche des
plans).

- **Poser** : clic droit sur un bloc — le plan se pose contre ce bloc, la structure s'étendant
  devant toi, dans le sens de ton regard. Un nouveau clic le déplace ; **accroupi + clic droit** :
  un quart de tour ; **clic droit en l'air** : le menu du plan.
- **L'hologramme** : tant que le plan est dans le sac (même dimension, à moins de 160 blocs ; les
  cases sont dessinées jusqu'à 72 blocs) — **à poser** : le bloc attendu, translucide, dans une
  coque **bleue** ; **à retirer** (un autre bloc) : une coque **rouge** ; **à finir** (le bon bloc,
  pas encore prêt : obsidienne wither à charger, liquide qui coule au lieu d'une source) : une
  coque **jaune** ; **en place** : un voile **vert**. Les coques sont d'une couleur unie : teinter
  la texture du bloc l'assombrissait, et le rouge se perdait sur les blocs déjà rouges du grinder.
  Tenu en main et pas encore posé, le plan montre en blanc où il irait, sur le bloc visé.
- **La barre d'action**, plan en main, chaque seconde : « Grinder · 12 / 27 blocs · 2 a retirer
  · 1 a finir », puis « structure complete ! ».
- **Le menu du plan** : le cartouche (blocs en place, taille, sens de la pose), la structure et sa
  taille à choisir, Tourner, Retirer le plan (l'hologramme disparaît, le plan reste), Lire la fiche,
  et le matériel : chaque bloc, combien il en faut, combien sont en place.

| Plan (`/plan …`) | Tailles | Blocs | Ce que reconnaît le jeu |
|---|---|---|---|
| `grinder` | 3 x 3 x 3 | 27 (lave comprise) | `GrinderStructure` |
| `chaudron` | 7 x 7, deux étages | 74 (bassin d'eau angélique compris) | `CauldronStructure` — le cœur se pose en dernier, la foudre forme le chaudron |
| `boite_golem` | 3 x 3 x 3 | 27 | `GolemBoxStructure` |
| `enclos` | foin de 3 x 3 à 7 x 7 | 42 à 114 | `BarnStructure` |
| `spawners` | paliers I à IV (7 x 7 à 17 x 17) | 47, 71, 119, 195 | `SpawnerBlueprint` |
| `portail_mineur` | cadre de 4 x 5 | 10 (coins libres) | `MinerPortalShape`, obsidienne chargée à fond |
| `reserve` | cubes de 5, 6, 7 | 98, 152, 218 | la réserve d'or ; le cœur : or liquide ou vide, rien d'autre |
| `reseau_me` (avec AE2) | chambre à vibrations (3 x 1 x 1) ; biogénérateur DoHy (6 x 3 x 3) | 3 ; 4 (et 26 cases libres) | un réseau ME alimenté, en ligne (le lecteur) |

Chaque plan reprend la forme vérifiée par le code de sa structure. **Vérifié en CI** : chaque taille
bâtie à l'identique dans les quatre sens (64 constructions), toutes reconnues par la structure du
jeu.

### Code

- `guide/Encyclopedia` (le fichier, ses catégories et ses fiches, rechargement), `EncyclopediaData`
  (découvertes, lectures, accueil), `EncyclopediaEvents` (découverte, annonces, barre d'action des
  plans), `EncyclopediaProgress` (les progressions), `EncyclopediaMenu` (sommaire et fiche, plans
  donnés, commandes lancées), `EncyclopediaCommand` (`/encyclopedie`, `/wiki`, `/plan`),
  `DoHyGuide` (l'objet et son composant).
- `guide/plan/Blueprint` (cases, attentes, statut d'une case, pose et rotation), `Blueprints` (les
  sept plans), `PlanData` (composant `dohy:plan` : structure, taille, pose), `PlanItem`, `PlanMenu`.
- `client/guide/GuideClient` (touche J), `PlanRenderer` (l'hologramme, `SubmitCustomGeometryEvent`,
  tout chez le client : le plan porte sa pose, le monde du client dit ce qui est bâti).
- Le kit : mise en page `MenuView.TEXT` (`MenuScreen`), bouton « ? » de `KitInventoryScreen`,
  section AIDE de `HubController`. Icône du plan (originale) : `tools/guide_assets.py`.

## Le pass mensuel (2026-11-14)

Demandé avec le marché noir (deuxième des trois lots du 2026-11-14) ; choix du joueur : **le thème
du mois réel et un objet exclusif au dernier niveau**.

- **Un mois réel** : du 1er à 5 h au 1er du mois suivant à 5 h (heure de Paris, comme le concours
  Trixium). **35 niveaux** de 1 000 XP, une récompense par niveau.
- **Les quêtes** : **trois quêtes du jour** (nouvelles à 5 h, tirées d'un pool de 22) et **six
  quêtes du mois** au thème du mois. Elles comptent les mêmes gestes que les contrats
  (`ContractApi.progress` les leur transmet) : miner, abattre, récolter, pêcher, cuire, vendre,
  produire, poser, franchir des paliers, gagner des niveaux de métier, marcher, jouer. Un mois
  offre environ 51 000 XP pour 35 000 nécessaires : finir le pass demande les deux tiers des quêtes.
- **Les thèmes** : janvier Grand froid, février Saint-Valentin, mars Printemps, avril Chasse aux
  œufs, mai Fête du travail, juin Fête de la musique, juillet Vacances, août Canicule, septembre
  Rentrée, octobre Halloween, novembre Brumes d'automne, décembre Noël.
- **Les récompenses** : argent (de 5 000 à 250 000 $), lingots de paladium, de titane et de
  paladium vert, findium, trixium, clés de box améthyste et saharia, bouteilles de 10 000 XP de
  métier, fragments et runes, pierres d'invocation, pépite d'endium. Elles se récupèrent dans
  l'écran du pass, une par une ou toutes d'un coup.
- **La relique du mois**, au niveau 35 : douze reliques, une par mois, datées du mois où elles sont
  gagnées. Tenue en **main secondaire**, une relique donne son effet (niveau I) :

| Mois | Relique | Effet |
|---|---|---|
| janvier | Cristal de givre | Résistance |
| février | Cœur de cristal | Bonus de vie |
| mars | Trèfle porte-bonheur | Chance |
| avril | Œuf d'or | Saut amélioré |
| mai | Brin de muguet | Célérité |
| juin | Lyre de l'été | Vitesse |
| juillet | Coquillage des vacances | Apnée |
| août | Soleil de plomb | Résistance au feu |
| septembre | Lanterne de la rentrée | Vision nocturne |
| octobre | Citrouille maudite | Force |
| novembre | Feuille d'automne | Chute lente |
| décembre | Étoile de Noël | Régénération |

- **La bascule** : le mois suivant, tout repart de zéro ; ce qui était atteint et pas encore
  récupéré est **donné à la bascule** (relique comprise, datée de l'ancien mois). Trois jours
  d'absence ne donnent qu'une série de quêtes, pas trois.
- **Accès** : le bouton **PASS** de l'inventaire (à la place du Lucky Pass de Paladium ; le
  concours Trixium reste au menu principal et à `/trixium`), la carte « Pass » du menu principal,
  `/pass`. Administration : `/pass admin xp <n>`, `/pass admin quetes` (finit les quêtes),
  `/pass admin recharger`, et pour essayer une bascule `/pass admin avancer <jours>` puis
  `/pass admin horloge` (retour à l'heure réelle ; un redémarrage aussi). **La bascule d'essai est
  vraie** : le mois en cours se clôt et sa progression ne revient pas au retour de l'horloge ;
  sur l'horloge réelle, avec de la progression en jeu, la commande demande `confirmer` à la fin.
- **Le fichier** : `data/pass.json` (niveaux, pool du jour, récompenses, douze thèmes), vérifié par
  `tools/check_pass.py` (et la CI) : douze thèmes, types et cibles qui existent, une récompense
  par niveau, la relique au dernier, assez d'XP dans chaque mois.

### Code

- `pass/PassConfig` (le fichier), `PassSeason` (le mois, le jour, l'horloge d'essai), `PassData`
  (attachement `pass` : saison, XP, récompenses récupérées, quêtes ; gardé à la mort), `PassQuest`,
  `PassApi` (bascules, progression, XP, récompenses), `PassEvents` (connexion, minute, effet de la
  relique), `PassMenu`, `PassCommand`.
- `pass/Relic` (les douze reliques et leurs effets), `RelicItem`, `DoHyPass` (objets et composant
  `dohy:relic_season`). Icônes originales : `tools/pass_assets.py` ; noms : `tools/dohy_assets.py`.
- Les contrats y gagnent l'objectif `PLAYTIME` (une unité par minute de jeu) et l'objectif
  `TRAVEL` compte enfin les blocs parcourus à pied (marche, course, accroupi, d'après les
  statistiques du jeu) : le contrat « Parcourir des blocs à pied » ne comptait rien jusque-là.

## Le marché noir (2026-11-14)

Le receleur tient boutique **sous le pont du spawn**, **toujours ouvert** (choix du joueur), avec
un nouvel arrivage chaque matin à 5 h (la bascule des contrats). On y paie en liquide.

- **Y aller** : au milieu du pont, une **trappe de bois** dans le béton (une étiquette « trappe du
  receleur » flotte au-dessus) ; une échelle descend dans une pièce basse sous le tablier, éclairée
  aux lanternes d'âmes, où le **receleur** (le PNJ « MARCHÉ NOIR ») attend derrière son comptoir,
  contre le mur du fond.
- **La marchandise volée** (quatre offres par jour) : des lingots, des blocs, du trixium, des
  pépites d'endium, des fragments de rune, des essences, des gemmes, des clés de box, volés aux
  nations rivales, entre **50 et 70 %** de leur valeur boutique. La nation volée finit par
  l'apprendre : **un grief contre ta faction** (si tu en as une), qui nourrit son hostilité.
- **La contrebande** (deux offres par jour) : ce qui ne se vend nulle part ailleurs — bouteilles de
  **10 000 XP de métier**, totems d'immortalité, pommes d'or enchantées — entre 130 et 170 % de leur
  valeur.
- **Le lot sans étiquette** (trois par jour, 135 000 $) : de la ferraille, un petit, un bon, un beau,
  un très beau ou le gros lot ; il rend en moyenne 87 % de son prix : un pari.
- **Le receleur rachète** (trois objets par jour, quelques pièces chacun) ce que le shop refuse :
  équipement de donjon, runes, essences, gemmes de wither, entre **25 et 40 %** de leur valeur,
  l'usure déduite. Il ne prend que dans le sac (pas l'armure portée ni la main secondaire).
- **Pas de boucle d'argent** : il vend toujours au moins à 50 % de la valeur et ne rachète jamais
  au-dessus de 40 %. Comme le marché, l'arrivage n'est pas sauvegardé : il se recalcule de la
  graine du monde, du jour et du joueur ; seuls les achats et les ventes du jour le sont
  (attachement `black_market`).
- **Le fichier** : `data/black_market.json`, **généré** par `tools/black_market.py` à partir des
  valeurs boutique (`tools/crate_values.py`) et des cotes du marché (`data/auction.json`) ;
  `--check` (et la CI) vérifie qu'il est à jour, que chaque objet existe et a une valeur, qu'il n'y
  a pas de boucle d'argent et que le lot sans étiquette reste entre 80 et 92 % de son prix.

### Code

- `blackmarket/BlackMarketConfig` (le fichier), `BlackMarket` (l'arrivage du jour, acheter, le
  lot, revendre), `BlackMarketData`, `BlackMarketMenu`.
- La planque : `SpawnBuilder.blackMarket()` (version 8 du spawn : un spawn plus ancien est
  reconstruit tout seul), le service `SpawnTerminalBlock.Kind.BLACK_MARKET`, tenu depuis la version
  11 par le receleur (`SpawnNpc.Role.BLACK_MARKET`).

## Les donjons façon V12 : modes, boss Dark, nouvelles salles (2026-11-14)

Le troisième lot du 2026-11-14. Choix du joueur : **les modes Facile/Normal/Difficile, des boss
« Dark », de nouvelles salles et de nouveaux mini-boss**. Le wiki de la V12 ne donne aucun chiffre :
tout ce qui suit est de DoHy. Le reste des donjons ne change pas (PALAMOD.md, § 22).

### Les modes

On choisit le mode dans l'écran des paliers (trois cartes au-dessus des vignettes ; le dernier choisi
revient à la prochaine ouverture).

| | Facile | Normal | Difficile |
|---|---|---|---|
| Vie des monstres | × 0,6 | × 1 | × 1,5 |
| Dégâts des monstres et des boss | × 0,6 | × 1 | × 1,35 |
| Monstres par vague | − 1 | = | + 1 |
| Vie des mini-boss et des boss | × 0,6 | × 1 | × 1,6 (boss Dark × 2,24) |
| XP de métier et XP RPG | × 0,5 | × 1 | × 1,5 |
| Tirages de chaque coffre | − 1 | = | + 1 |
| Récompenses uniques | 1 fois sur 4 | 1 fois sur 2 | toujours |

- **La progression** : le **Normal est le donjon d'avant les modes** ; la progression déjà faite y
  compte telle quelle. **Normal et Difficile partagent la progression** (un palier réussi dans l'un
  ouvre le suivant dans les deux) ; le **Facile a la sienne**, que les deux autres font aussi
  avancer. Le meilleur palier réussi en Difficile est gardé à part : c'est le « record » de l'écran.
  Les clés de progression : `talikus` (Normal, inchangée), `talikus:facile`, `talikus:difficile`.

### Les boss Dark

En **Difficile, les boss des paliers en 0 sont Dark** (« Seigneur de Talikus Dark ») : le même boss,
son modèle dans sa **variante noire** quelle que soit la tranche, un nom violet, une aura de fumée et
d'âmes, **× 1,4 de vie** en plus du mode, et **une capacité sombre de plus** :

- **Pulsation sombre** : obscurité, flétrissement et dégâts à 10 blocs ;
- **Ombres** : deux copies plus petites, à 15 % de sa vie, qui s'effacent au bout de vingt secondes ;
- **Drain de vie** : il blesse les joueurs à 8 blocs et s'en soigne.

Sous **la moitié de sa vie, la forme Dark s'éveille** (titre à l'écran) : résistance, vitesse, et ses
capacités reviennent 40 % plus souvent. Son coffre tire **une fois de plus dans la table des boss**
et donne **une rune** (rare, épique une fois sur trois) et **une essence** du donjon au tier du palier.

### Les nouvelles salles

Les portes proposent toujours une à trois salles, maintenant tirées au poids parmi sept :

| Salle | Porte | Dès le palier | Ce qu'il faut faire | Coffre |
|---|---|---|---|---|
| Combat | rouge | 1 | deux ou trois vagues | réserve |
| Énigme | bleue | 1 | trouver 3 à 5 boutons | réserve |
| Boost | verte | 1 | un bonus à l'autel | — |
| Marchande | jaune | 1 | acheter | — |
| **Élite** | orange | 3 | battre un des trois élites du donjon | réserve + 1 tirage de boss |
| **Piège** | noire | 2 | traverser un sol qui s'embrase par rangées jusqu'au bouton du fond | réserve + 1 tirage |
| **Survie** | rose | 8 | tenir 40 à 60 s sous des renforts sans fin (12 monstres au plus) | réserve + 1 tirage |

- **Le piège** : chaque rangée de dalles passe au magma (alerte), puis des pointes en sortent et
  blessent qui s'y tient (4 × (1 + palier / 50) × le mode), puis le sol revient ; les rangées sont
  décalées de 0,6 s, une vague qui avance vers l'entrée. Trois rangées sûres à l'entrée, deux devant
  le bouton.
- **La survie** : une barre rose compte les secondes ; des renforts toutes les trois secondes. Au
  bout du compte, les monstres s'effacent.

### Les élites (nouveaux mini-boss)

Trois par donjon, DoHy, avec les six capacités nouvelles des boss (séisme, nuage toxique, toiles —
et les trois sombres des Dark). **Chacun porte le modèle d'un monstre de son donjon** (§ 29 de
`PALAMOD.md`), grossi comme lui et aux couleurs du palier : c'est le champion de la salle. Son
monstre vanilla, qui ne se voit plus, en a la silhouette et le comportement (l'archer tire, le
volant vole). Les noms suivent les modèles (2026-11-14, avant toute livraison : ils remplacent
Épouvantail, Faucheuse, Corbeau géant, Ver des galeries, Mineur maudit, Mante, Sirène et Tempête).

| Donjon | Élite | Modèle | Monstre vanilla |
|---|---|---|---|
| Talikus | Sentinelle | `talikus_distance_bow` (l'archer) | squelette × 1,6 |
| Talikus | Lame masquée | `talikus_assassin` | vindicateur × 1,4 |
| Talikus | Frelon noir | `talikus_flying` | phantom × 1,8 |
| Nimbria | Golem de braise | `nimbria_melee` (cristaux de feu) | vindicateur × 1,5 |
| Nimbria | Contremaître | `nimbria_tank` (cristaux verts) | zombie × 1,6, pioche et casque d'or |
| Nimbria | Golem d'améthyste | `nimbria_distance` (lance des pierres) | vagabond × 1,5 |
| Vitalys | Braconnier | `vitalys_distance` | pillard × 1,5 |
| Vitalys | Lame ardente | `vitalys_assassin` | zombie momifié × 1,5 |
| Vitalys | Brasier | `vitalys_flying` (le diablotin à la boule de feu) | blaze × 2 |
| Manelios | Triton | `manelios_melee` (au trident) | noyé × 1,6, trident |
| Manelios | Trombe | `manelios_flying` (la goutte) | breeze × 1,8 |
| Manelios | Alchimiste fou | `manelios_distance` (lance des poissons-globes) | sorcière × 1,4 |

### Les capacités nouvelles

- **Séisme** : dégâts, lenteur et secousse aux joueurs au sol à 9 blocs.
- **Nuage toxique** : un nuage sous la cible, poison tant qu'on y reste, cinq secondes.
- **Toiles** : des toiles autour de la cible, cinq secondes.

### Essais

`/donjon admin lancer <donjon> <palier> <mode>` (sans clé ni progression), `/donjon admin salle
<type>` (la salle suivante, au choix), `/donjon admin finir` (la salle en cours réussie).

### Code

- `palamod/dungeon/DungeonMode` (les modes), `BossSpec.darkForm()`, `Dungeon.elites()`,
  `RoomType` (ELITE, TRAP, SURVIVAL), `BossAbility` (six capacités), `DungeonRun` (modes, Dark,
  pièges, survie, ombres, nuages, toiles), `DungeonRewards.chest(…, bossRolls, extraRolls)` et
  `dark(…)`, `DungeonManager.best/highest/recordCleared(…, mode)`, l'écran des paliers
  (`DungeonMenus.Paliers`).

## Les boss de métier (2026-11-14)

Choix du joueur : **des offrandes au spawn ; le boss arrive une heure après, dans une arène**.

- **Les gardiens**, un par métier, chacun dans le **décor du donjon de son métier** :

| Métier | Gardien | Modèle | Monstre | Arène | Capacités |
|---|---|---|---|---|---|
| Fermier | Gardien des moissons | `talikus_miniboss` (le gardien à la hache et à la hotte) | ravageur × 1,25 | grange de Talikus | ruée, onde de choc, enracinement, renforts |
| Mineur | Colosse de fer | `nimbria_grolem` (le golem de pierre) | golem de fer × 1,7 | galerie de Nimbria | onde de choc, séisme, ruée |
| Chasseur | Bête sauvage | `vitalys_cerberus` (le chien à trois têtes) | zoglin × 2,4 | forge de Vitalys | ruée, renforts, attraction |
| Alchimiste | Sorcière des fioles | `talikus_grandma` (la sorcière au chaudron) | sorcière × 2 | temple de Manelios | nuage toxique, téléportation, enracinement, renforts |

  Les modèles sont ceux des boss de donjon (`rpgentities` du joueur, § 29 de `PALAMOD.md`), aux
  textures de leur couleur de palier (noire au-delà du palier 75, soit le gardien niveau 8 et plus) ;
  le gardien garde la taille de Paladium, sa boîte de collision celle de son monstre vanilla.

- **L'autel des offrandes** : sur le **parvis du spawn, à gauche de l'allée en arrivant** (spawn
  version 9, reconstruit tout seul) : un dallage rond, une estrade, la **prêtresse** (le PNJ
  « AUTEL », une borne jusqu'au 2026-11-23) au milieu et un pilier par métier (foin, fer brut, os,
  améthyste). La prêtresse ouvre l'écran de l'autel, où l'on
  **dépose** ; ouvert d'ailleurs (carte « Boss de métier » du menu principal, `/autel`), l'écran ne
  fait que montrer et lancer un combat.
- **L'offrande** (niveau 1 ; × 1,5 au niveau 2, × 2 au niveau 3… × 5,5 au niveau 10) :

| Métier | Offrande |
|---|---|
| Fermier | 192 blé, 128 carottes, 128 pommes de terre, 32 citrouilles |
| Mineur | 64 lingots de fer, 32 d'or, 24 d'améthyste, 16 de titane, 8 de paladium |
| Chasseur | 128 chair putréfiée, 64 os, 64 ficelles, 32 poudre à canon, 16 perles de l'Ender |
| Alchimiste | 96 verrues du Nether, 64 poudre de glowstone, 16 bâtons de blaze, 16 crèmes de magma, 16 yeux d'araignée, 4 larmes de ghast |

  On la dépose en autant de fois qu'il faut (« Offrir » prend dans le sac ce qu'il manque).
- **D'après le wiki** (« Boss métier », mis à jour le 23/04/2026), deux règles de Paladium sont
  reprises : le gardien **se soigne de 2,5 % de sa vie par seconde s'il n'est pas frappé pendant
  une minute** (250 points sur 10 000 chez Paladium), et **après une victoire, l'autel n'accepte
  pas d'offrande pour lui pendant huit heures** (écran : « Au repos »). Non repris : les dix mille
  points de vie fixes, la récompense en XP selon l'offrande et les dégâts (DoHy : XP, argent et
  coffre par niveau, le choix du joueur), la limite de trois heures (l'arène est privée).
- **Une heure** après l'offrande complète (heure réelle, redémarrages compris), le gardien
  **arrive** : l'autel prévient dans le chat dix minutes avant, puis à l'arrivée avec un lien
  **[Combattre]** (et à chaque connexion tant qu'il attend). **Il attend sans limite.**
- **Le combat** : une partie de donjon d'une seule salle (la salle de boss), sans clé, d'où l'on
  revient là où l'on était. Le gardien prend la force des monstres du **palier 10 × son niveau**
  (dégâts compris) ; **300 points de vie au niveau 1, + 35 % par niveau** (× 1 + 0,6 par joueur en
  plus) ; il **s'enrage sous le tiers** de sa vie (force, capacités plus fréquentes). **Une mort ne
  coûte rien** : on est soigné et ramené, et il attend encore.
- **La victoire** : **20 000 XP du métier et 15 000 $ par niveau**, tout de suite ; **son coffre**
  au centre de l'arène (réserve du donjon de l'arène et deux tirages de la table des boss, au palier
  10 × niveau), livré par la porte de sortie ; et le gardien **monte d'un niveau** (dix au plus).
- **Essais** : `/autel admin offrande <métier>` (l'offrande à une ressource près), `/autel admin
  pret <métier>` (l'heure passée), `/autel admin niveau <métier> <n>`.

### Code

- `palamod/dungeon/JobBosses` (les gardiens, leur arène, leur niveau), `DungeonManager.startJobBoss`,
  `DungeonRun` (une partie d'une salle de boss, `jobBoss`).
- `jobboss/JobBossData` (attachement `job_boss` : niveau, dépôt, arrivée, annonces, victoires ;
  gardé à la mort), `JobBossApi` (offrandes, arrivée, combat, victoire, annonces), `JobBossMenu`
  (l'écran `dohy:autel`), `JobBossEvents` (annonces, `/autel`).
- Le service `SpawnTerminalBlock.Kind.JOB_ALTAR` et `SpawnBuilder.altar()` (la prêtresse,
  `SpawnNpc.Role.JOB_ALTAR`, depuis la version 11 du spawn).

## Create relié au reste du mod (2026-11-18)

Create Fly et son Diesel Generators tournaient à côté du mod sans rien toucher : ni les minerais
de PalaMod, ni ceux de NTM NEXT, ni les céréales n'avaient de recette chez Create. Toutes les
recettes ci-dessous sont des données (`data/dohy/recipe/create/`), générées par
`tools/create_recipes.py` et conditionnées à `create` (et à `hbm` pour celles de NTM) : sans ces
mods, elles n'existent pas.

### Minerais de PalaMod (roues de broyage)

| Minerai | Broyé | Comme chez Create |
|---|---|---|
| Améthyste, titane, paladium, paladium vert | 9 particules, plus 75 % de chance de 9 autres | le minerai de fer (1 broyé + 75 %) |
| Findium, trixium | la pierre, plus 75 % de chance d'une seconde | le diamant |

Avec 75 % de chance d'XP et 12,5 % de pierre. Les particules sont les pépites de PalaMod : neuf
font un lingot à l'établi, et la presse de Create sur un bassin le fait seule (compactage). Le
minerai de pépites d'endium (une pépite vaut 40 000 $) et celui d'invocateur ne se broient pas.

### Minerais de NTM NEXT

- **Plomb, uranium, aluminium** : les minerais broyés de Create (Create Fly les fournit, mais ses
  recettes de compatibilité ne sont pas chargées : ils n'avaient aucune recette). Lavés, 9 pépites
  de NTM (le plomb et l'uranium ; NTM n'a pas de pépite d'aluminium) ; au four ou au haut-fourneau,
  et donc au ventilateur sur la lave, le lingot de NTM.
- **Titane, tungstène, béryllium, cobalt, thorium, lithium** : Create n'a pas de broyé pour eux,
  la roue rend la poudre de NTM, que NTM fond déjà en lingot.
- **Fer, or, cuivre du gneiss** de NTM : les broyés de Create, avec les rendements de Create.
- Comme chez Create, seul le minerai entier (pioche soie) gagne 75 % : la matière brute donne un
  broyé et de l'XP. Les minerais sont pris par les sous-tags `c:ores/<métal>` et
  `c:raw_materials/<métal>` de NTM ; le plutonium et le schrabidium ne sont pas repris.

### Céréales (meule)

Les neuf céréales de DoHy (maïs, orge, avoine, seigle, tournesol, soja, fonio, sorgho, kamut)
passent à la meule et aux roues : **un tiers de chance de farine par grain**, une farine pour trois
grains en moyenne, le rapport du moulin électrique. La meule de Create ne donne pas d'XP de
Fermier, comme l'automate du moulin. Le blé garde sa recette de Create (la farine de Create, qui
fait la pâte), la farine de blé de DoHy reste au moulin.

### Carburants entre Diesel Generators et NTM NEXT

Les deux mods se reconnaissent déjà par les tags de fluides `c:` : les types de carburant de
Diesel Generators visent `#c:diesel`, `#c:gasoline`, `#c:ethanol` et `#c:biodiesel`, où NTM range
ses fluides, et NTM déclare que les siens « partagent » les mêmes tags. Le mod ajoute le
biocarburant de NTM (`hbm:biofuel`) au tag `c:biodiesel` : les moteurs de Diesel Generators le
brûlent comme le biodiesel. Le pétrole brut est dans `c:crude_oil` des deux côtés : celui des
gisements de la Terre (Diesel Generators) se distille, et celui de NTM entre dans la tour de
distillation de Diesel Generators.

### Le zinc au shop

Le zinc brut et les deux minerais de zinc de Create se vendent, au rythme du fer (400 par heure :
100 $ la pièce, 400 $ à l'achat). Le lingot ne se vend pas : le broyage le multiplie, le vendre
ferait de ce rendement un revenu (la règle des métaux de NTM).

### La pépite de fer, plafonnée

Neuf pépites de fer se vendaient 405 $ (45 $ pièce) contre 15 $ pour le lingot qui les donne à
l'établi, une boucle d'argent que le lavage de Create rendait automatique : un minerai de fer
acheté 400 $ au shop, broyé puis lavé, donnait en moyenne 15,75 pépites, soit 708 $.
`tools/gen_prices.py` plafonne désormais le prix d'un objet au prix de sa source divisé par le
nombre d'unités qu'elle donne (`CRAFT_CAPS`) : la pépite de fer vaut 1 $, 4 $ à l'achat.

Le détail chiffré est dans `docs/BALANCE.md` § 6 unvicies. La fiche « Create » de l'encyclopédie
(catégorie Technique) résume tout ça en jeu.

## Trônes de métier et potions d'XP (2026-11-19)

Demandés le 2026-11-19. Le détail du relevé est dans `PALAMOD.md` § 36, les prix dans
`BALANCE.md` § 6 duovicies.

### Les trônes

- **Quatre trônes**, un par métier, la récompense du **niveau 95** : Mineur (rouge, pioche),
  Fermier (orange), Chasseur (violet, arc), Alchimiste (rose, fiole). Un siège d'or de près de
  trois blocs de haut, le modèle et les textures de PalaMod.
- **La recette** : quatre fragments d'endium aux coins, un bloc de findium au centre, l'objet du
  métier sur les bords (obsidienne anti-aggro, seedplanter en paladium vert, corne en paladium,
  bloc de portail en paladium). Il se fabrique à tout niveau ; il se pose et s'utilise au 95.
- **S'asseoir** : clic droit ; accroupi pour se relever, devant le trône. Une personne à la fois.
- **Le nom** : le premier qui pose le trône y grave son nom, en rouge au-dessus ; cassé, le trône
  le garde (infobulle « Trône de … »).
- **La fiche** « Les trônes » (Métiers), découverte en ramassant un trône.

### Les potions d'XP de métier

- **Potion de Double XP** (celle de PalaMod) et **Potion de Triple XP** (propre à DoHy) : l'XP de
  **tous** les métiers multipliée par 2 ou par 3, bonus compris, pendant 30 min, 1 h, 2 h ou 4 h
  **de jeu**. Bue pendant l'effet, une potion du même genre ajoute sa durée ; le x3 passe avant le
  x2. Ni le lait ni la mort ne les enlèvent. Elles se boivent comme une potion, à l'unité.
- **Où** : la boutique, section POTIONS D'XP (Double 1 h à 120 000 $, 4 h à 400 000 $ ; Triple
  1 h à 300 000 $, 4 h à 1 M$) ; les coffres de boss des donjons (Double 30 min, Triple 30 min dès
  le palier 50).
- **La fiche** « Potions d'XP » (Métiers) ; les fiches de la boutique, des bonbons et des donjons
  les mentionnent.

### Code

- `palamod/throne/` : `PalaThrones` (blocs, objets, block entity, composant `throne_owner`, siège),
  `ThroneBlock`, `ThroneBlockEntity`, `ThroneItem`, `ThroneSeat` ; côté client
  `client/throne/ThroneRenderer` et `ThroneGeometry` (généré).
- `palamod/boost/` : `PalaXpPotions` (effets, objets, composant `boost_minutes`, offres de la
  boutique), `XpPotionItem`, `JobXpEffect`, `XpPotionEvents` (lait, mort). Le multiplicateur est
  appliqué dans `JobApi.grant`.
- Générateurs : `tools/throne_assets.py` (géométrie, objet en 3D, blockstates, butin, recettes,
  noms ; `--jar` pour les textures) et `tools/xp_potion_assets.py` (textures, icônes d'effet,
  modèles, noms). La CI vérifie que leurs fichiers sont à jour (`--check`).

## La renaissance des métiers (2026-11-20)

Demandée le 2026-11-20. Choix du joueur : les **déblocages gardés**, **+10 % d'XP et d'argent**
par renaissance, les **récompenses des niveaux repayées en entier**, **sans limite** de nombre.

- **Quand** : un métier au niveau 100. La carte **RENAISSANCE** de la page Métiers s'allume (avant,
  elle dit combien de niveaux il reste) ; un clic, une confirmation. Ou `/metiers renaissance
  <mineur|chasseur|fermier|alchimiste>` (les clés anglaises marchent aussi).
- **Ce qui repart de zéro** : le niveau du métier (l'XP du tour), et ses paliers de primes. L'XP
  gagnée au-delà du niveau 100 n'est pas perdue : elle compte dès le premier niveau du nouveau tour.
- **Ce qui reste** : tout ce que le métier a débloqué — outils, machines, recettes, zones (la
  dimension du Mineur, le villageois du dieu…), les effets qui dépendent du niveau (pêche, spawners,
  pain…) et **toutes les sources d'XP**. Les points de profil RPG tirés des métiers et les succès
  restent acquis.
- **Ce que ça rapporte** : **+10 % d'XP** sur ce métier (ajoutés aux autres bonus : Apprentissage,
  amulettes, grades ; les potions multiplient le tout) et **+10 % d'argent** sur ses niveaux et ses
  primes, par renaissance, cumulés et sans limite. En remontant, chaque niveau repaie son argent, sa
  prime tous les cinq niveaux et ses objets de Paladium.
- **Le rang** : « R1 », « R2 »… à côté du métier, sur la page Métiers (onglets, fiche, carte du
  bonus), la barre d'XP, les notifications, l'accueil, `/metiers`. Les niveaux cumulés comptent cent
  niveaux par renaissance. Une annonce dans le chat et un titre saluent chaque renaissance.
- **Équilibre** : `BALANCE.md` § 2, « Renaissance ».

### Code

`job/JobRebirth` (la renaissance, le rang, le bonus), `JobData` (les renaissances par métier),
`JobApi` (`level` : le niveau qui ouvre les verrous, au maximum après une renaissance ;
`progressLevel` : le niveau du tour ; le bonus dans `grant` et `levelMoney`), `JobPrimes` (les
primes repayées), `JobsMenu` (la section RENAISSANCE), `command/JobsCommand`.

## Lucky blocks et Lucky Pass (2026-11-19)

Demandés le 2026-11-19 avec les trônes. Le relevé et les écarts sont dans `PALAMOD.md` § 37, la
valeur d'un lancer dans `BALANCE.md` § 6 tervicies.

### Les lucky blocks

- **Quatorze blocs** : paladium (rouge), endium (bleu), findium (jaune), le noir et les dix du mois
  (mars à Noël, plus bas). Clic droit : une machine à
  sous s'ouvre ; « OUVRIR » lance les trois rouleaux, et l'événement tombe quand l'écran se
  ferme (seul, cinq secondes après l'arrêt, ou par FERMER). Espace ou Entrée valent le bouton ; un
  clic sur la machine passe l'animation.
- **429 événements** sur les 439 de PalaMod (cinq lots ; les dix qui manquent mettaient en scène
  le serveur Paladium et ses joueurs) : un bon sur deux environ au
  paladium (pyramides de minerais, gardes du corps, pluie de minerais, armure arc-en-ciel,
  dix lucky blocks en endium d'un coup…), que des bons à l'endium, et au findium des tours plus
  étranges (la tête qui disparaît, une armée de chiens, des enclumes qui rapportent 1 000 $). Les
  malus piègent, font exploser ou abîment, jamais dans un claim ennemi.
- **Des effets** que laissent certains événements, souvent sans fin (le lait les retire) : un chat
  ou un voile sur l'écran, des touches inversées, un corps de fantôme ou de Rayman, la tête en bas,
  le skin de Steve, une explosion à chaque accroupissement, l'XP de métier divisée par deux, des
  pousses de chêne semées en marchant… Et des farces : pluie de dynamites, boules de feu, cage de
  verre en haut du monde, base d'obsidienne à l'autre bout de la carte, terrain miné, bataille de
  regard avec un enderman.
- **Du contenu du mod** dans le troisième lot : une carte au trésor vers un coffre en paladium plein,
  à 20 000 blocs au plus ; une pluie de 128 lingots ; un golem chargé de 64 blocs de paladium ; une
  boîte à golem toute montée avec trois mini golems ; un totem de fertilité plein ; une pierre de
  capture et son creeper ; une base d'obsidienne durcie. Et des pièges : un labyrinthe d'obsidienne
  sans sortie à la hauteur 100, un coffre en endium maudit qui tue qui l'ouvre, une pluie
  d'enclumes, l'armure changée en cuir, un faux gros lot qui coûte 5 000 $, l'énigme du Père Fouras
  (trois essais dans le chat).
- **Les objets des lucky blocks** dans le quatrième lot, presque tous au findium : l'armure de
  cochon, l'armure invisible (on ne la voit pas sur le joueur), une fausse armure en endium (l'allure
  de l'endium, le fer dessous), une cagoule noire, les AirMin (Saut III), le casque de spéléologue
  (le sol sous les pieds devient transparent et montre les grottes, cinq minutes de port), la brique
  de lait (dix gorgées, une vache la remplit), la pomme de vitesse (Vitesse VIII), de faux billets,
  l'épée Couac qui caquette, et un faux bloc de paladium vert qui saute quand on le casse. Au
  paladium, deux pièges au slimepad : une nappe qui fait glisser, une tour qui lance dans un pic.
- L'événement est tiré une fois pour toutes : cassé et reposé, le bloc garde le sien. Le compteur
  DECOUVERTS suit ceux qu'on a déjà vus.
- **Les lucky blocks du mois** (cinquième lot, `PALAMOD.md` § 41), toute l'année : le noir et
  ceux de mars (l'espace), Pâques, mai, juin (la musique), juillet (les pirates), août (l'été),
  septembre (le travail), Halloween, novembre et Noël, 198 événements qui ne sortent que d'eux. Ils
  parlent : un personnage pose une question, on clique sa réponse dans le chat (ou on l'écrit : test
  d'anglais, énigme, codes des coffres du mois) ; des défis chronométrés (barre en haut de l'écran),
  des PNJ à qui parler d'un clic droit, des salles de bedrock dont le code est écrit sur les murs.
  Des objets aussi : couteau de boucher, ciseaux à citrouille, balai de sorcière (deux minutes de
  vol), tarte infinie, hache du roi des forêts, pierre de Noël, cadeaux, pistolet à eau, bottes
  supersoniques, missile météo, bras extensible (trois blocs de portée greffés sur un outil)…

### Le Lucky Pass

- **Un lancer gratuit par jour**, remis à zéro avec les contrats : un, deux ou trois lucky blocks
  (60 %, 30 %, 10 %) : paladium 40 %, findium 35 %, endium 5 %, le noir 3 %, chaque mois 1,7 %.
- **Des lancers offerts** par la Roulette et la Boule de Crystal (lucky block en findium), en plus
  de celui du jour.
- **Où** : le bouton LUCKY de l'inventaire, à côté de PASS ; la carte « Lucky Pass » du menu
  principal, marquée PRET tant que le lancer du jour reste à jouer ; `/luckypass` ou `/lucky`.
- **La fiche** « Lucky blocks » (PalaMod), découverte en ramassant un lucky block ou en ouvrant
  l'un des deux écrans.

### Code

- `palamod/lucky/` : les blocs, le catalogue et le tirage (`LuckyEvents`, `GoodEvents`,
  `BadEvents`, `FindiumEvents`, `ClassicContent`…), l'ouverture (`LuckySession`) et le pass
  (`LuckyPass`) ; les objets (`LuckyItems`, `LuckyGadgets`, `SeasonItems`, `CaveHelmetVision`) ; un
  fichier par lucky block saisonnier (`MarchEvents` … `ChristmasEvents`, `BlackEvents`) et leur boîte
  à outils (`SeasonKit`, `SeasonEffects`) ; côté client `client/lucky/` (les deux écrans, les effets
  cosmétiques).
- `tools/lucky_assets.py` génère les fichiers et vérifie les événements en CI (`--check`).

## Le commerce et l'hôtel des ventes (2026-11-19)

Demandé le 2026-11-19 : des shops, une boutique et un marché « plus simples de compréhension », et
un hôtel des ventes qui marche en solo. Choix du joueur : **un seul écran à onglets** ; ce qui
gênait, c'était de ne pas savoir **où acheter quoi**, et des **écrans trop chargés** ; des
**acheteurs fictifs** plutôt que des enchères ; on ne met en vente que **ce que le shop refuse**.

- **L'écran Commerce** remplace quatre entrées de la barre latérale (Shop, Coffre de vente,
  Boutique, Marché) : **Acheter** (le shop, prix d'achat seulement), **Vendre** (ce que le shop
  rachète dans le sac, ligne par ligne, et Tout vendre ; le coffre de vente), **Boutique**
  (boosters, clés, potions d'XP, services), **Hôtel des ventes**. Sous le titre, une phrase dit ce
  qu'on trouve dans l'onglet ; la recherche d'Acheter trouve aussi ce qui s'achète à la boutique
  ou à l'hôtel des ventes, et y mène. Détail des écrans : `INTERFACES.md`, lot 11.
- **L'hôtel des ventes vend et achète** : les douze annonces du jour des vendeurs fictifs, et ce
  que le joueur met en vente. Les acheteurs prennent les raretés de la réserve dont la valeur vient
  du butin (78 objets : pierres légendaires, runes, essences, équipement de donjon, clés...), au prix
  choisi parmi trois (vente rapide, prix conseillé, prix fort) ; moins c'est cher, plus vite ça
  part, en temps réel, partie fermée comprise. Six annonces à la fois ; un invendu revient au bout
  de 48 heures. Règles et chiffres : `PALAMOD.md` § 34, équilibre : `BALANCE.md` § 6 decies.
- **Commandes** : `/commerce` ou `/shop` (Acheter), `/sell` (Vendre), `/sell coffre`, `/boutique`,
  `/hdv`, `/ah` ou `/market` (hôtel des ventes) ; `/dohy hdv vendre` (opérateur) fait partir tout
  de suite les annonces en cours.
- **L'encyclopédie** : la fiche « Le shop » devient « Le commerce », la fiche « Le marché » devient
  « Hôtel des ventes ».

### Code

`shop/Commerce` (les onglets, le routage, ce qui s'achète ailleurs), `shop/SellController`
(l'onglet Vendre), `shop/ShopController` et `client/ui/screen/ShopScreen` (l'onglet Acheter),
`ui/menu/BoutiqueController`, `auction/AuctionSales` (mise en vente, acheteurs, règlement),
`auction/AuctionController` (l'onglet et sa mise en vente en deux pages), `auction/AuctionData`
(les ventes gardées), `auction/AuctionConfig` (les acheteurs, lus dans `data/auction.json`, écrit
par `tools/market_offers.py`).

## Les grades et Premium (2026-11-20)

Demandé le 2026-11-20 : « les grades et toutes les fonctionnalités associées ». Choix du joueur :
achetés **à la Boutique avec l'argent du jeu**, **permanents**, et **Premium** en plus, 30 jours.

- **Les grades de Paladium** : Héros (10 M), Légende (100 M), Divinité (1 G) ; monter coûte la
  différence. **Premium** : 15 M les 30 jours, en temps réel, cumulable avec un grade.
- **Où** : la section GRADES en tête de l'onglet Boutique, la page des grades (`/grade`, entrée
  Grade de la barre latérale), et la recherche de l'onglet Acheter, qui y mène.
- **Ce qu'ils donnent** (le détail : `PALAMOD.md` § 42) : des homes (`/sethome`, `/home`), des
  `/rtp` par mois, un Ender Chest plus grand (63 cases au plus), de l'XP de métier, du pass et
  classique en plus, l'XP gardée à la mort, 16 annonces à l'hôtel des ventes, une taxe du marché
  international plus basse, des commandes (`/craft`, `/minage`, `/landes`, `/farmland`, `/feed`, `/furnace`,
  `/rangement`, `/tptoggle`, `/condense`, `/hat`, `/deathlocate` ; Premium : `/ec`, `/fly` au
  spawn, `/nv`), la téléportation sans attente (Légende), le pseudo en couleur dans le chat et la
  liste des joueurs, les couleurs et les emojis dans le chat.
- **Pour tous** : 2 homes, 1 `/rtp` par mois, `/tpa` et `/tpahere` entre joueurs ; une
  téléportation attend trois secondes sans bouger.
- **Équilibre** : `BALANCE.md` § 6 quatervicies. **Administration** : `/dohy grade` et
  `/dohy premium`.

### Code

`grade/PlayerGrade` (les grades et leurs valeurs), `grade/Premium`, `grade/Grades` (chaque
avantage, grade et Premium additionnés ; l'achat), `grade/GradeData` (ce que garde le joueur),
`grade/GradesController` (la page, et les cartes de la Boutique), `grade/GradeCommands`,
`grade/GradeTools` (ce que font les commandes), `grade/GradeTeleports` (l'attente, les `/tpa`),
`grade/GradeEnder` (l'Ender Chest agrandi), `grade/GradeEvents` (pseudo, chat, XP, vision
nocturne, vol, fin de Premium), `grade/ChatStyle` (couleurs et emojis), `tools/grade_assets.py`
(les insignes). Les bonus sont lus dans `JobApi`, `PassApi`, `AuctionSales` et `NationRank`.

## Les bots de farming (2026-11-20)

Demandé le 2026-11-20 : « des bots de farming qui récoltent et replantent les cultures, et qui
mettent les items récoltés dans des coffres que je désigne ». Choix du joueur : **achetés à la
Boutique**, **une zone qu'on délimite** (deux coins), **l'XP de Fermier comme à la main**.

- **Le bot** : 100 k à la Boutique (section BOTS DE FARMING), avec sa télécommande la première fois
  (10 k seule). Quatre bots au plus par joueur, posés ou sur soi. Un clic droit sur le sol le pose,
  à son nom ; il ne prend aucun dégât, ne se pousse pas et ne disparaît pas. Tué quand même (le
  vide, `/kill`), il rend son sac et redevient un objet.
- **La télécommande** : clic droit sur son bot, elle le pilote (celle qu'on a sur soi pilote
  d'office le bot qu'on pose) ; clic droit sur deux coins du champ, c'est sa zone (48 × 48 au plus,
  à moins de 64 blocs du bot, d'un bloc sous les coins à trois au-dessus) ; accroupi + clic
  droit sur un coffre, un baril, un tiroir, un silo… (tout ce qui garde des objets, à moins de
  24 blocs de la zone), c'est le lier, ou le délier ; six au plus. Tant qu'on la tient, le contour
  de la zone scintille, les coffres liés aussi.
- **Ce qu'il fait** : il refait le tour de sa zone toutes les trois secondes, va à la culture mûre
  la plus proche, la récolte et la replante avec une graine de la récolte. Il vide son sac
  (27 cases) dans le coffre lié le plus proche aux deux tiers plein, quand il n'a plus rien à
  récolter, ou toutes les cinq minutes. Un coffre plein, il passe au suivant ; tous pleins, il
  s'arrête et prévient son propriétaire (une fois toutes les cinq minutes) : il ne jette rien par
  terre. Une culture qu'il n'arrive pas à atteindre est laissée de côté une minute.
- **Ce qu'il récolte** : les cultures à leur dernier stade (blé, carottes, pommes de terre,
  betteraves, celles de PalaMod et de l'agriculture), les verrues du Nether, le cacao, les
  pastèques et les citrouilles nées d'une tige (pas celles posées en déco), la canne à sucre (il
  laisse le pied) et les baies sucrées (le buisson reste). Il ne piétine pas la terre labourée.
- **Comme à la main** : la récolte passe par la casse normale du bloc, au nom du propriétaire
  quand il est connecté : l'XP de Fermier, les contrats, les collections et les succès la comptent.
  Propriétaire déconnecté, le bot récolte quand même, sans XP.
- **Ses limites** : il ne travaille que là où le jeu tourne (près d'un joueur), et jamais dans le
  claim d'un autre ni dans une base ennemie.
- **Son menu** (clic droit dessus, main vide) : son état, ses récoltes, son sac ; sa zone (l'effacer),
  ses coffres (les délier), la télécommande (la relier, en acheter une) ; mettre en pause, vider
  maintenant, prendre son sac, le ranger. Rangé, il redevient un objet qui garde sa zone et ses
  coffres : reposé près d'eux, il s'y remet.
- **`/bots`** : où sont ses bots. **L'encyclopédie** : la fiche « Bots de farming »
  (agriculture). **Équilibre** : `BALANCE.md` § 6 quinvicies.

### Code

`farmbot/FarmBot` (l'entité : le tour de la zone, la récolte, la replantation, les coffres),
`farmbot/BotZone`, `farmbot/BotSetup` (le réglage que garde l'objet), `farmbot/BotRegistry` et
`farmbot/FarmBots` (où sont les bots de chacun, l'achat, `/bots`), `farmbot/FarmBotItem`,
`farmbot/BotRemoteItem`, `farmbot/FarmBotMenu`, `farmbot/FarmBotEvents` (ce qui tombe va dans le
sac, la terre n'est pas piétinée, le contour qui scintille), `farmbot/DoHyFarmBots`
(l'enregistrement), `client/farmbot/` (le modèle et son rendu), `tools/farm_bot_assets.py` (la
texture et les icônes). La récolte suit le même chemin que celle du tracteur (`agri/Tractor`).

## Les mines de la Terre à capturer (2026-11-20)

Demandé le 2026-11-20 : une « récompense de capture de mines sur la Terre », dont les revenus
**atterrissent dans la banque de faction (argent et minerais)**, en **laissant la possibilité
d'aller miner soi-même** dans ces mines. Choix du joueur : une capture **sur place, sans combat**,
une mine **reprise par la guerre** si une nation gagne un assaut, des revenus **chaque heure, hors
ligne compris**. Seulement sur une carte de la Terre (le datapack de la carte).

- **Les mines** : les 245 gisements géants de la carte (`EarthBodies`) — 188 mines, 10 cheminées
  de kimberlite, 46 champs de pétrole et de gaz, les sables bitumineux de l'Athabasca. Chacune a un
  rang mondial (1 pour les 47 plus grandes, 2 pour 100, 3 pour 98). Tant qu'aucune faction ne l'a
  capturée, la nation de sa région l'exploite.
- **La trouver** : `/gisements` dit qui tient chacune des six plus proches ; entrer dans une mine
  l'annonce dans la barre d'action (« Mine de Kiruna (fer, rang 1) · aux mains d'Arcanum »).
- **La capturer** : une **balise de concession** (25 000 $ à la Boutique, section MINES DE LA
  TERRE) posée dans l'ellipse de la mine, puis rester à moins de 16 blocs d'elle : **2 minutes**
  pour une mine de rang 3, **3** au rang 2, **5** au rang 1. Une barre en haut de l'écran compte le
  temps ; s'éloigner, partir ou se déconnecter met la capture en pause ; casser la balise
  l'abandonne (elle se ramasse). Une capture à la fois ; il faut une faction. La capture finie, la
  balise s'éteint et disparaît, un titre l'annonce, et la nation dépossédée s'en souvient (un grief
  de 5 à 12, un pays en vaut 25).
- **La mine reste ouverte** : la capturer ne pose ni claim ni protection. On y mine toujours
  soi-même, ses minerais restent dans la roche.
- **Ce qu'elle rapporte**, chaque heure de temps réel, **hors ligne compris** (au retour, jusqu'à
  une semaine d'absence est versée) : **400, 800 ou 1 500 $** selon le rang (le double pour un
  champ de pétrole ou de gaz) à la **banque de faction**, et **2 à 6 blocs de son minerai** (une
  cheminée de kimberlite : 1 ou 2) au **coffre de la banque** — ce que rendrait ce minerai cassé à
  la pioche en diamant (fer brut, cuivre brut, charbon, diamants, minerais de NTM…), et parfois un
  bloc brut des gisements riches. Un versement par heure, toutes mines ensemble, et une ligne dans
  le chat.
- **Le coffre de la banque** : 54 cases dans l'onglet Banque de la faction, une vignette par pile ;
  un clic prend la pile, « Tout prendre » vide ce qui tient dans l'inventaire. Plein, les minerais
  en trop sont perdus (le chat le dit). Il part avec la banque si la faction est dissoute.
- **La reprise** : une nation dont l'assaut contre ta base réussit reprend, avec le pays en jeu,
  **la dernière mine capturée dans sa région** (l'écran de la guerre la montre en jeu). Les nations
  rivales n'en reprennent pas autrement : la mine reste à toi tant que tes défenses tiennent.
- **Rendre une mine** : un clic sur sa carte dans l'onglet Mines, ou `/mines abandonner <mine>` ;
  dissoudre la faction les rend toutes. **Entre joueurs** : une mine (ou le pays d'une mine) tenue
  par la faction d'un autre joueur ne se capture pas.
- **Écrans** : l'onglet **Mines** de la faction (la capture en cours, tes mines et ce qu'elles
  versent, les plus proches, comment faire), la carte Mines de la vue d'ensemble, le coffre dans
  l'onglet Banque. **Commandes** : `/mines` (ou `/f mines`), `abandonner <mine>` ; pour les
  opérateurs, `donner <mine>` et `avancer <heures>` (comme si des heures avaient passé).
- **Équilibre** : `BALANCE.md` § 6 sexvicies.

### Code

`earth/mine/EarthMines` (les mines, la capture, les revenus, la reprise), `MineLedger` (les
concessions, sur le monde de la carte), `ConcessionBeaconBlock` et `ConcessionBeaconItem`,
`MineMenu`, `MineEvents` (les captures, le versement de l'heure et du retour, l'annonce),
`MineCommand`, `DoHyMines` ; `faction/FactionVault` (le coffre de la banque) ;
`tools/concession_beacon_assets.py` (la balise). La reprise passe par `WarStrategy.reconquer`.

## Sur un serveur dédié (2026-11-13)

Le joueur joue désormais sur un serveur qui tourne 24 h/24. Le mod y fonctionne tel quel : les
vérifications en jeu de la CI tournent déjà sur un serveur dédié (le client de capture s'y
connecte), et aucun code client n'est appelé côté serveur.

### Installer

- **Le jar** dans `mods/` du serveur **et** de chaque client : le mod a des blocs, des écrans et
  des paquets des deux côtés. Les mods purement client (shaders, etc.) restent côté client.
- **Le datapack de la carte** (`dohy_terre.zip`) dans `world/datapacks/` du serveur (le dossier
  du monde est `level-name` dans `server.properties`).
- **Les sauvegardes de secours de l'économie** s'écrivent dans `world/dohy/` : trois copies
  glissantes, toutes les cinq minutes tant qu'un joueur est connecté, et à l'arrêt.

### L'heure

Toutes les heures du mod — la bascule de 5 h des contrats, midi pour la commande trixium, le
lundi minuit du classement, les events de faction, les saisons du trixium, les dates des menus —
sont à **l'heure de Paris**, quelle que soit la machine : un hébergeur tourne souvent en UTC, et
l'event de 21 h y tomberait à 22 h ou 23 h. Un serveur ailleurs la change au lancement, par une
option Java (dans `user_jvm_args.txt`) : `-Ddohy.fuseau=America/Montreal` (un nom de fuseau
IANA), ou `-Ddohy.fuseau=systeme` pour l'heure de la machine. Au démarrage, le journal dit
l'heure retenue : `Horloge DoHy : Europe/Paris (13/11 17:42), machine en UTC`.

### La pause d'un serveur vide

Par défaut, un serveur se met en pause une minute après le départ du dernier joueur
(`pause-when-empty-seconds=60` dans `server.properties`). **Depuis le 2026-11-14, la base tourne
sans toi** (`docs/FACTION.md`, lot 22k) : tant qu'une base de faction est tenue chargée, DoHy
empêche cette pause, quel que soit le réglage — sans quoi plus rien ne tournerait la nuit. Sans
faction ni claim, le réglage s'applique comme avant.

- **Les claims de ta faction restent chargés** (64 chunks au plus, les plus actifs) et tournent
  comme si tu étais là : machines, fours, entonnoirs, champs, golem. DoHy force aussi le
  chargement des donjons, de l'arène d'event et des bases ennemies en reconstruction, le temps
  de l'action.
- Ce qui suit l'horloge réelle avance comme avant : contrats, intérêts d'épargne (rattrapés à la
  connexion), saison du trixium, classement du lundi. Le marché international vit maintenant
  serveur vide : les nations y achètent et vendent, et le rapport d'absence le raconte.
- Le temps de jeu continue : jour et nuit, météo, et les minuteries comptées en ticks (la
  protection du Home Remover, l'amélioration du Wither) s'écoulent pendant l'absence.
- Un hébergeur qui **éteint** le serveur quand il est vide (une option de certains panneaux)
  l'arrête pour de bon : la base ne tourne alors pas, et le rapport dit combien de temps elle a
  vraiment tourné.

### Ce qui reste pensé pour un joueur

La faction n'a qu'un membre, les rivaux et les bases ennemies sont fictifs, les tableaux de
l'atrium montrent le premier joueur présent au spawn, et le boss d'event a ses points de vie du
solo. Chaque joueur a sa propre économie, sa faction et ses contrats : un ami qui rejoint le
serveur joue sans gêner personne, mais sans vraie interaction (faction commune, pillage entre
joueurs) — ce serait un lot à part.

### Code

- `util/RealClock` : `zone()`, le fuseau de tout le mod (option `dohy.fuseau`, Paris par
  défaut). Il ne dépend que de `java.time` : la CI le compile seul et le teste
  (`tools/RealClockTest.java`, fuseau compris). `FactionWeekly.zone()`, `FactionEvents`,
  `TrixiumSeason`, `NationMenu` et `GuardianStoneItem` passent par lui.
- `util/ClockReport` : la ligne du journal au démarrage, et l'avertissement si l'option
  `dohy.fuseau` n'est pas comprise.

## La riposte contre les nations (2026-11-20)

Le deuxième lot de la guerre des nations (règles complètes : `docs/FACTION.md`, « La riposte
contre les nations (22l-2) »). Choix du joueur : **ta contre-offensive**, **une IA qui apprend**
et **les alliances** ; la chute d'une place forte rend **ce qu'elle t'a pris**.

- **Ta contre-offensive** : `/guerre declarer <nation>` ou l'écran de la guerre. La nation bâtit
  sa place forte et ripostera sur ta base ; si sa place forte tombe, elle te rend l'argent qu'elle
  t'a pillé (tant que son trésor le permet), le pays et la mine qu'elle t'a repris, et 30 % de son
  trésor. Une guerre à la fois ; une trêve ne se rompt que pour reprendre ce qu'elle t'a pris ;
  vaincue, elle se relève une semaine.
- **Une IA qui apprend** : chaque nation retient où ses soldats sont tombés et de quoi. Son
  prochain plan évite ces cases, ses espions voient davantage de tes pièges, et sa troupe change
  contre ce qui l'a tuée (plus d'archers loin de ta lame, plus d'ingénieurs sur tes pièges…).
- **Les coalitions** : au-delà de 50 de puissance (banque, pays et mines de la Terre, claims,
  victoires, guerres déclarées), deux nations s'allient contre toi. L'alliée joint 4 à 10 soldats
  à ses couleurs à chaque assaut ; la chute de la place forte de l'une fait rendre aux deux ce
  qu'elles t'ont pris, et défait la coalition.
- **Écran** : la puissance, la coalition, ta contre-offensive, ce que chaque nation te doit et ce
  qu'elle a appris (`docs/INTERFACES.md`, lot 16). **Équilibre** : `BALANCE.md` § 6 septvicies.

## Noël au spawn (2026-11-24)

Demandé le 2026-11-24 (le point 2 de la liste : « calendrier de l'Avent, un cadeau par jour au
spawn ; le parvis décoré »). Paladium n'a rien de tel dans son mod : c'est un contenu de DoHy,
construit sur les objets de Noël déjà portés (lucky block de Noël, cadeaux, carte de vœux, sapin,
maquette, hache du roi des forêts, pierre de Noël).

### Le calendrier de l'Avent

- **Une case par jour, du 1er au 24 décembre**, à ouvrir au spawn auprès du **Père Noël** du
  parvis. Le jour change à **5 h** (heure de Paris), comme les contrats et la récompense du jour :
  à 4 h 59 le 1er décembre, on est encore le 30 novembre.
- **La surprise** : une case fermée ne montre rien de son contenu ; elle le montre une fois son
  jour venu.
- **Une case manquée se rattrape**, au spawn, pour **25 000 $**, jusqu'au **6 janvier** : plus
  cher que la plupart des cases, une perte sauf pour les clés, les potions et la pépite.
- **Le grand cadeau** (la 25ᵉ case) : les vingt-quatre cases ouvertes, rattrapées comprises, il
  s'ouvre du **25 décembre au 6 janvier** — une clé de box Saharia, trois cadeaux multicolores, une
  carte de vœux.
- **Le cadeau entier, ou rien** : il faut assez de cases libres dans le sac (une par pile) ; sinon
  la case reste fermée, rien ne tombe par terre. Pas de cadeau en plein combat.
- **Où** : le Père Noël (clic droit) ; `/calendrier` montre le calendrier de partout, mais une case
  ne s'ouvre qu'au spawn. À la connexion, un mot quand la case du jour attend.
- **Les cases** : lait chaud, cadeaux et sacs de cadeaux, lucky blocks de Noël (2, 3, 4 puis 5),
  lingots, carte de vœux, deux clés Améthyste (dont la Saint-Nicolas, le 6), deux potions d'XP de
  métier, biscuits, sapin et maquette, pommes dorées, cadeaux multicolores, une pépite d'endium, la
  pierre de Noël, 100 000 $ en quatre fois, et le 24 la hache du roi des forêts.
- **Administration** : `/calendrier reset <joueurs>` (opérateurs) referme les cases.
- **Le fichier** : `data/advent.json` (copié dans le jar en `data/dohy/advent.json`), lu au
  démarrage du monde : `days` (24 cases : `day`, `name`, `icon`, `money`, `items`), `bonus` (le grand
  cadeau), `catch_up_price`. Un objet d'un mod absent est écarté avec une ligne au journal.

### Le parvis en habit de Noël (du 1er décembre au 6 janvier)

- **Le grand sapin**, en face de l'autel des offrandes (à droite de l'allée en arrivant) : vingt
  blocs de haut, dix-sept étages d'aiguilles en cône à gradins, une guirlande de lumières en
  spirale, des boules rouges, dorées, bleues et blanches, l'étoile d'or, et douze cadeaux sous les
  branches. Au-dessus, « JOYEUX NOEL ».
- **Le Père Noël**, entre l'allée et le sapin, sur un tapis rouge bordé de blanc, deux petits
  sapins à ses côtés, son enseigne « CALENDRIER DE L'AVENT ». Sa peau suit la charte des PNJ du
  spawn (`tools/spawn_npc_assets.py`) : manteau rouge bordé de fourrure, bonnet à pompon, barbe
  blanche.
- **L'allée** : un arc de guirlande (aiguilles et lumières) au-dessus de chaque paire de
  lampadaires, de petits sapins le long ; « Joyeux Noel ! » sur la plateforme d'arrivée.
- **La neige** sur l'herbe, la mousse et les épicéas du parvis — seulement là où la lumière des
  lampes la laisserait tenir (au-delà de 11, la neige fond) ; le dallage reste dégagé.
- **Rien n'est changé pour de bon** : le décor se pose de lui-même le 1er décembre et garde tout
  ce qu'il remplace ; après le 6 janvier, il remet chaque bloc tel qu'il était. Un spawn reconstruit
  (nouveau dessin) repart sans décor, qui se repose quelques secondes après.

### Code

- `noel/AdventCalendar` (le fichier, la date, les règles, ouvrir), `AdventMenu` (l'écran
  `dohy:advent`), `DoHyNoel` (l'attachement `advent`, `/calendrier`, la connexion).
- `spawn/SpawnChristmas` : le dessin du décor, sa pose en deux temps (puis la neige), son retrait ;
  l'attachement `spawn_christmas` de la dimension du spawn garde ce qu'il a remplacé. Appelé toutes
  les cinq secondes par `SpawnApi.tick`.
- `spawn/SpawnNpc.Role.ADVENT` : le Père Noël. **Équilibre** : `BALANCE.md` § 6 duotrigesies.

## Le Nouvel An au spawn (2026-12-07)

Demande du joueur : « 1 2 3 4 5 directement » (la proposition 5 : « le Nouvel An au spawn, le
31 décembre : compte à rebours, feu d'artifice et un cadeau ; comme Noël, tout se retire seul
ensuite »). Rien n'est posé dans le monde : une barre d'écran et des fusées, qui passent ; il ne
reste rien à retirer.

- **Le compte à rebours** (heure de Paris, comme tout le mod) : le 31 décembre dès **18 h**, une
  barre en haut de l'écran des joueurs au spawn, « 2027 dans 5 h 59 », qui se remplit jusqu'à
  minuit ; dans la dernière heure, chez tous les joueurs. Un mot à tous à **23 h, 23 h 30, 23 h 50,
  23 h 55 et 23 h 59** (rendez-vous au spawn, autour du grand sapin). Les **dix dernières
  secondes** s'affichent en grand à l'écran de chacun, avec un tic, puis **« BONNE ANNÉE 2027 »**.
- **Le feu d'artifice** : autour du grand sapin du parvis (ou de la place du village, selon le
  dessin du spawn), huit pas de tir sur un cercle de 14 blocs, des fusées de toutes les formes et
  couleurs. De **minuit à minuit et demie**, une fusée toutes les 0,3 s ; le **1er janvier**, une
  minute à chaque heure pleine. Il ne tire que si un joueur est à moins de 160 blocs du sapin.
- **Le cadeau**, une fois par joueur et par an, du **1er au 6 janvier** : à minuit pour qui est
  là, sinon à la connexion. **Dix dollars par an du millésime** (20 270 $ en 2027), deux **fusées
  du nouvel an** (le gadget du PalaMod, douze fusées d'un coup), seize fusées pour l'élytre et un
  gâteau. Le cadeau entier ou rien : sans trois cases libres, il attend (un mot le dit) et revient
  chaque minute. Les bots coéquipiers n'en reçoivent pas.
- **Le redémarrage de minuit** : le serveur redémarre chaque nuit à 0 h (planning « Redémarrage
  Quotidien » de l'hébergeur), soit pile au moment des vœux. **Décalé le 2026-12-07** (demandé) :
  le planning quotidien ne court plus que de février à décembre, un autre prend janvier du 2 au 31
  à 0 h, et un troisième, « Redémarrage du Nouvel An », redémarre le 1er janvier à 1 h, une
  demi-heure après la fin du grand feu. Chaque année, sans y retoucher. Seul le petit feu d'une
  minute de 1 h saute (comme celui de midi, avec le redémarrage de 12 h). Si le serveur
  redémarrait quand même à minuit, le feu reprendrait à son retour jusqu'à minuit et demie, et les
  vœux s'afficheraient à nouveau.

### Code

- `noel/NewYear` : l'heure (avec un décalage réglé par réflexion pour la CI seulement), la barre, les
  mots, les vœux, le feu, le cadeau. L'attachement `new_year` (`DoHyNoel.NEW_YEAR`, l'année du
  dernier cadeau reçu, gardé à la mort). `SpawnChristmas.treeFoot` : le pied du grand sapin.
  **Équilibre** : `BALANCE.md` § 6 unquinquagesies.

## Les événements communautaires (PalaCommunityEvent, 2026-12-02)

Demandé le 2026-12-02 (« 2 3 4 5 » ; 3 : les événements communautaires de PalaCommunityEvent,
remixés pour un joueur). Le jar PalaCommunityEvent 2.4.0 donne la mécanique, l'écran et les
images ; les événements eux-mêmes (objets, objectifs, paliers) étaient tenus par les serveurs de
Paladium : ici, ce sont les nôtres. Détail du portage : `PALAMOD.md` § 57.

### Le principe

- **Un PNJ du spawn demande des objets.** Ce qu'on lui dépose fait avancer deux barres : **ta
  progression** (ton objectif à toi) et **celle de la communauté** (l'objectif de tout le village).
- **Tes paliers** (six, de 10 % à 100 % de ton objectif) te sont **donnés dès que tu les
  atteins**, annoncés dans le chat comme dans le jar (« Palier de … atteint (25 %), récompenses : »).
- **Les paliers communs** (quatre : 25, 50, 75 et 100 % de l'objectif commun) **se réclament d'un
  clic**, à condition d'avoir fait soi-même une part de son objectif : 10, 25, 50 puis 75 %. Les
  refus sont ceux du jar (« Il te faut 25 % de ta progression personnelle pour cette récompense »,
  « L'étape commune des 50 % n'est pas encore débloquée », « Tu as déjà récupéré cette
  récompense »).
- **La communauté, c'est le village** : les dépôts de **tous les joueurs du serveur**, plus la part
  des **habitants**, qui apportent la même chose chaque jour et atteignent **85 %** de l'objectif
  commun le dernier jour — jamais plus. Seul, on fait donc la différence : sans dépôts, le dernier
  palier commun n'arrive pas ; avec tout son objectif, il arrive vers le 22 du mois.
- **Rien ne se perd** : un palier commun atteint et pas réclamé est donné à la fin de l'événement
  (à la connexion suivante, ou dans la minute pour qui est en jeu).
- **Où** : on dépose et on réclame **au spawn**, auprès du PNJ de l'événement (clic droit) ;
  `/evenement` montre l'événement de partout. À la connexion, un mot rappelle l'événement en cours.
  Sans événement, `/evenement` dit lequel vient et quand.

### Les sept événements

Chaque année aux mêmes dates (le jour change à 5 h, heure de Paris), un par thème du jar :

| Événement | Dates | PNJ | Objets (points) | Ton objectif | Objectif commun |
|---|---|---|---|---|---|
| La galette des rois | 2–31 janvier | la boulangère | farine de blé, œuf, sucre (1) | 2 000 | 5 000 |
| Le trésor des pirates | mars | le capitaine | lingot d'or (1), diamant (12) | 800 | 2 000 |
| La course au trixium | mai | l'arbitre | trixium (1) | 120 | 300 |
| Summer Rush | juillet | la maître-nageuse | morue, saumon, poisson tropical, poisson-globe (1) | 1 200 | 3 000 |
| Les forges d'août | août | la forgeronne | fer (1), cuivre (2), titane (3), paladium (5) | 4 000 | 10 000 |
| La nuit d'Halloween | octobre | la sorcière | citrouille (1), os (1), œil d'araignée (2) | 2 500 | 6 250 |
| Les biscuits du Père Noël | décembre | la lutine | biscuit (1), pain d'épices (20) | 8 000 | 20 000 |

**Les récompenses**, les mêmes pour chaque événement avec le lucky block de son thème (de mars,
mai, juillet, août, Halloween, Noël ; de paladium pour la galette) :

| Palier | Récompense |
|---|---|
| Toi 10 % | 2 lucky blocks |
| Toi 25 % | 16 lingots de paladium, 5 000 $ |
| Toi 40 % | 1 clé de box Améthyste |
| Toi 60 % | 3 lucky blocks, 10 000 $ |
| Toi 80 % | 1 clé de box Améthyste, 32 lingots de titane |
| Toi 100 % | 5 lucky blocks, 25 000 $ |
| Commun 25 % (toi 10 %) | 2 lucky blocks |
| Commun 50 % (toi 25 %) | 1 clé de box Améthyste, 10 000 $ |
| Commun 75 % (toi 50 %) | 32 lingots de paladium, 3 lucky blocks |
| Commun 100 % (toi 75 %) | 1 clé de box Saharia |

Chiffres et calibrage : `BALANCE.md` § 6 octoquadragesies.

### Ce qu'on voit

- **L'écran de l'événement** (`dohy:community_event`) : son nom aux couleurs du thème, son emblème,
  sa consigne, ses dates et les jours qui restent ; la barre de la communauté et ses quatre grands
  paliers (la part du village et celle des joueurs dessous) ; ta barre et tes six paliers, petits
  et grands en alternance comme dans le jar. Chaque palier montre ses récompenses l'une après
  l'autre (trois secondes chacune) et son seuil au-dessus ; un palier commun à réclamer luit, un
  clic le réclame. En bas, ce que demande le PNJ (ce que compte chaque objet, combien tu en
  portes) et le bouton **DÉPOSER**, fermé hors du spawn.
- **Le dépôt** : la grande case du thème, où **toute la pile posée est déposée d'un coup** (Maj +
  clic depuis l'inventaire marche aussi), ce que compte chaque objet, **TOUT DÉPOSER** (tout ce que
  tu portes des objets demandés) et **RETOUR**. Chaque dépôt s'affiche au-dessus de la barre
  d'objets (« +64 points · 1 234 / 2 000 »).
- **Le PNJ au spawn**, le temps de son événement : sur le parvis, de l'autre côté de l'allée que le
  Père Noël, près de l'autel des offrandes (au village, de l'autre côté de l'arrivée), sous
  « EVENEMENT COMMUNAUTAIRE » et le nom
  de l'événement. Sept peaux dessinées pour le mod : la boulangère à la couronne de papier doré, le
  capitaine en tricorne et bandeau, l'arbitre au maillot rayé, la maître-nageuse, la forgeronne en
  tablier de cuir, la sorcière au chapeau pointu, la lutine au bonnet à pompon. Comme le décor de
  Noël, il ne se pose que dans l'air libre et remet tout tel quel à la fin de l'événement.
- Les fonds, emblèmes et cases des thèmes sont ceux du jar (`tools/community_assets.py`) ; trois
  thèmes n'ont pas de fond dans le jar (la course au trixium, le Summer Rush, août) : un dégradé à
  leur couleur le remplace.

### Administration

- `/evenement reset <joueurs>` (opérateurs) : leur progression de l'événement en cours repart de
  zéro (`/pce reset` du jar).
- **Le fichier** : `data/community_events.json` (copié dans le jar en
  `data/dohy/community_events.json`), lu au démarrage du monde : `village_share` (la part du
  village à la fin, 0,85), puis par événement `id`, `name`, `npc` (le nom sur sa tête), `npc_phrase`
  (le PNJ dans une phrase, avec son article : « la boulangère »), `instructions`, `theme`, les
  couleurs (`color`, `title_color`, `title_shadow`), `start` et `end` (MM-JJ), `per_player`,
  `total`, `items` (`id`, `points`), `player_steps` (`percent`, `money`, `items`) et `common_steps`
  (`id`, `percent`, `required`, `money`, `items`). Un événement qui ne passe pas les vérifications
  du jar (deux paliers de chaque sorte au moins, un objectif commun plus grand que celui d'un
  joueur, un objet demandé) est écarté avec une ligne au journal.

### Code

- `communaute/CommunityEvents` (le fichier, les dates, le village, déposer, les paliers,
  réclamer, solder), `CommunityEvent` (un événement et ses paliers), `CommunityProgress` (la
  progression d'un joueur, attachement `community_event` ; le total du serveur, attachement
  `community_totals` de l'Overworld), `CommunityView` et `CommunityScreens` (l'écran et ses
  actions), `CommunityDepositMenu` (le dépôt), `DoHyCommunaute` (attachements, menu,
  `/evenement`, la connexion, le solde chaque minute).
- `client/communaute/CommunityScreen` et `CommunityDepositScreen`.
- `spawn/SpawnCommunity` (le PNJ et ses enseignes, attachement `spawn_community`) et les rôles
  `SpawnNpc.Role.EVENT_*` ; les peaux dans `tools/spawn_npc_assets.py` (`--only` pour ne refaire
  qu'elles).

## Le didacticiel d'Arty (Ariane, 2026-12-02)

Demandé le 2026-12-02 (« 2 3 4 5 » ; 5 : Ariane, le didacticiel guidé de Paladium). Le jar Ariane
3.7.0 donne le moteur (des étapes qui s'enchaînent, chacune terminée par ce que fait le joueur),
l'écran des dialogues, la mascotte et ses quatorze visages ; ses étapes à lui vivaient sur les
serveurs de Paladium : ici, ce sont celles de DoHy. Détail du portage : `PALAMOD.md` § 58.

### Ce qu'on voit

- **Arty**, la mascotte orange à capuche du jar, parle dans la boîte de dialogue du jar (son
  étiquette « ARTY ») : son visage change avec ce qu'elle dit (contente, qui montre, qui se
  demande...), son texte s'écrit lettre à lettre, « APPUIE SUR UNE TOUCHE » et la flèche en bas à
  droite. Une touche ou un clic achève le texte, puis passe à la page suivante. En haut à droite,
  « PASSER LE DIDACTICIEL >> ». Échap ferme le dialogue sans répondre (`/didacticiel` le rouvre).
- **L'étape en cours en haut de l'écran**, comme dans le jar : « 3 / 9 », son nom en grand, sa
  consigne en jaune orangé.
- **Une étape terminée** : une notification « ÉTAPE TERMINÉE » et le son du jar, puis Arty présente
  la suivante. Un dialogue qui arrive pendant qu'un écran est ouvert (un coffre, le menu) attend
  qu'il se ferme.

### Les étapes

| # | Étape | Ce qui la termine |
|---|---|---|
| 1 | Bienvenue | répondre « Oui » à « On fait le tour ensemble ? » (« Non » passe le didacticiel) |
| 2 | Le spawn | être au spawn (déjà fait pour un nouveau joueur : l'étape passe sans dialogue) |
| 3 | Ton kit de départ | prendre un kit auprès de l'intendant (kit de départ déjà pris : l'étape passe) |
| 4 | Le menu | ouvrir le menu (`/menu`, ou depuis l'inventaire) |
| 5 | Un métier | gagner de l'XP de métier |
| 6 | Le marchand | vendre quelque chose au marchand |
| 7 | Un contrat | terminer un contrat (son XP globale) |
| 8 | L'encyclopédie | l'ouvrir (touche J) |
| 9 | C'est parti ! | lire le dernier dialogue : **10 000 $ et une clé de box Améthyste** |

### Quand

- **Un nouveau joueur** (moins d'une minute de jeu à sa première connexion) : le didacticiel
  s'ouvre sept secondes après son arrivée, une fois au spawn.
- **Un joueur qui était déjà là** : un mot, une seule fois, à la connexion (« Arty peut te faire
  visiter le mod, pas à pas : /didacticiel »).
- `/didacticiel` : l'étape en cours et son dialogue ; fini ou passé, il recommence (le cadeau ne
  se donne qu'une fois). `/didacticiel passer` le passe.

### Code

- `guide/ariane/Ariane` (commencer, reprendre, passer ; les étapes lues deux fois par seconde ; la
  connexion ; `/didacticiel`), `ArianeStep` (les neuf étapes, leurs dialogues et ce qui les
  termine), `ArianeData` (attachement `ariane`), `ArianeNet` (le dialogue, l'étape du haut de
  l'écran, la réponse), `ArianeExpression` (les quatorze visages). `UiNet.show` prévient le
  didacticiel des écrans ouverts.
- `client/guide/ArianeDialogScreen` (le dialogue) et `ArianeClient` (les messages, l'attente des
  dialogues, la couche du haut de l'écran).
- Les images : `tools/ariane_assets.py --import Ariane-3.7.0.pala` (crédit au README).

## Le confort Helios (Helios, 2026-12-02)

Demandé le 2026-12-02 (« 4 et 5 » ; 4 : le confort de Helios). Le jar Helios 9.31.0 donne les
modules de confort de Paladium, leur HUD de widgets, l'éditeur du HUD et le menu des modules ;
DoHy y ajoute le zoom. Tout se passe chez le joueur : rien ne change pour le serveur. Détail du
portage : `PALAMOD.md` § 59.

### Ce qu'on voit

- **Maj droite** (modifiable dans les commandes du jeu) ou `/helios` : l'**éditeur du HUD**. Les
  widgets des modules actifs à leur place ; ceux masqués pour l'instant (pas d'armure, aucune
  recharge...) en aperçu pointillé. On les glisse (Maj : sans magnétisme), la molette change leur
  taille, le clic droit ouvre leur menu ; en bas, la barre d'outils (ajouter un widget, calques,
  tous les modules, annuler, rétablir, grille, magnétisme, chevauchement, réinitialiser,
  TERMINER) et les gestes de la souris ; F1 : tous les raccourcis. Échap ferme ce qui est ouvert,
  puis l'éditeur.
- `/helios menu`, ou le bouton des modules : le **menu**. Les catégories à gauche (« 3 / 6 »
  actifs), la recherche, une carte par module avec son interrupteur ; la page d'un module : sa
  description, sa touche, ses réglages par section (interrupteurs, choix, curseurs, couleurs,
  touches et leur mode), l'aperçu en direct de son widget, « MODIFIER LE HUD » et « RÉINITIALISER
  LE MODULE ». « APPARENCE GLOBALE » règle tous les widgets d'un coup.
- Un mot dans le chat à la première connexion, une seule fois.

### Les modules

| Catégorie | Modules |
|---|---|
| Informations | Coordonnées (chunk, biome), FPS, Latence, Boussole (et les repères de l'atlas) |
| Combat | CPS, Touches, Recharges |
| Objets | Armure (usure, flèches, objet en main), Compteur de potions |
| Visuel | Champ de vision, Balancement, Viseur, Boîtes de collision, Feu (plus bas, masqué sous Résistance au feu), Luminosité, Heure et Météo (vues du joueur seul), Flou cinétique, Perspective rapide |
| Mouvement | Caméra libre, Sprint automatique, **Zoom** (ajout de DoHy : touche C, molette) |
| — | Caméras de voyage (`/camera`), toujours prêtes |

Tous sont éteints au départ, sauf les caméras de voyage ; un clic les allume dans le menu.

### Les caméras de voyage

`/camera fixe <nom>` (là où l'on se tient, qui regarde où l'on regarde), `/camera travelling <nom>
<secondes>` (10 blocs vers l'avant pendant ce temps), `/camera voir <nom>`, `/camera sequence
<nom:secondes> ...`, `/camera liste`, `/camera supprimer <nom>`, `/camera stop`. L'interface se cache
pendant la prise de vue (réglable).

### Code

- `client/helios/Helios` (la liste des modules, le fichier `config/dohy-helios.json`),
  `HeliosModule`, `HeliosClient` (la touche, la couche du HUD, le viseur, `/helios`),
  `HeliosInput` (les touches des modules).
- `client/helios/setting/*` (les réglages du jar), `client/helios/hud/*` (le HUD : ancres, places,
  apparence, pinceau, widgets texte et liste), `client/helios/module/*` (un fichier par module),
  `client/helios/screen/*` (l'éditeur et le menu).
- Mixins : `CameraMixin` (caméras de voyage), `EntityTurnMixin` (zoom, caméra libre),
  `GameRendererMixin` (balancement), `LightmapRenderStateExtractorMixin` (luminosité),
  `ClientClockManagerMixin` (heure) ; le flou cinétique : `shaders/post/helios_motion_blur.fsh`.
- Les icônes de l'éditeur : `textures/gui/helios` (crédit au README).

## Le profil et la vitrine (ProfileMod, 2026-12-02)

Demandé le 2026-12-02 (« 4 et 5 » ; 5 : le profil et la vitrine). Le jar ProfileMod 7.5.0 donne la
carte de joueur de Paladium : la bannière, la tête, la description, les badges mis en avant et la
vitrine d'objets ; les badges de DoHy sont ses succès. Détail du portage : `PALAMOD.md` § 60.

### Ce qu'on voit

- **`/vitrine`** : ta carte, deux onglets.
  - **Profil** : ta bannière, ta tête et sa pastille, ton grade, ton nom, ta nation, « En ligne »
    et où tu es, ton temps de jeu (`03J 12H 05M`), tes quatre métiers, ta description. Le crayon
    de la bannière ouvre les bannières ; celui de la description l'écrit (Entrée : nouvelle ligne ;
    Ctrl+Entrée ou VALIDER : enregistrer ; Échap : annuler).
  - **Vitrine** : le taux de complétion (succès validés, étapes remplies), six badges mis en avant,
    « VOIR TOUS LES BADGES », six objets en vitrine. Une case ouvre la fenêtre pour la remplir ;
    RETIRER la vide.
- **`/vitrine <joueur>`** : la carte d'un joueur en ligne, à regarder seulement.

### Les bannières

| Bannière | S'ouvre à |
|---|---|
| Crépuscule, Océan, Forêt | d'emblée |
| Paladium | 5 succès validés |
| Ruée vers l'or | 10 |
| Givre | 15 |
| Nether | 25 |
| Endium | 35 |
| Arcanium | 50 |

### Code

- `profile/Profiles` (l'attachement `profile`, `/vitrine`, la vue, les actions), `ProfileData`
  (description, bannière, badges, objets, première connexion), `ProfileBanner` (les bannières),
  `ProfileView`.
- `client/profile/ProfileScreen` (les deux onglets et les fenêtres) et `BannerArt` (le dessin des
  bannières). `Achievements.catalogue()` donne les succès au profil.

## Le coéquipier, un bot joueur (2026-12-03)

Demandé le 2026-12-03 (« J'aimerais un bot joueur »). Choix du joueur : **un coéquipier** et **un
remplaçant AFK**, **autonome avec des ordres**, qui **continue quand on est déconnecté**, et qui
apparaît **comme un vrai joueur**. Un coéquipier par joueur.

### Ce que c'est

Un vrai joueur côté serveur, sans client au bout : il est dans la **liste TAB**, ses arrivées et
départs passent dans le chat, il **parle dans le chat** (« <Gaston> ... »), il a sa vitrine
(`/vitrine Gaston`), ses succès et ses métiers à lui. Comme tout joueur, il **charge les chunks
autour de lui** (à la distance de vue du serveur), les y fait tourner (distance de simulation) et y
fait **apparaître les monstres** : c'est ce qui en fait un remplaçant AFK. Il **reste connecté
quand son propriétaire part**, et **revient seul au démarrage du serveur**, là où il était.

Son corps suit les règles d'un joueur : il marche, saute, nage, court, grimpe aux échelles, ouvre
les portes en bois et les portillons (et les referme derrière lui), ramasse ce qu'il touche, frappe avec la recharge de son arme, mange comme un joueur (la nourriture
en main, clic droit maintenu). Le chemin est calculé par la navigation d'un zombie « pilote » jamais
posé dans le monde, de la taille d'un joueur ; le coéquipier le suit en tenant ses touches.

### Les ordres

Par `/bot` (son menu), par la commande, ou **dans le chat en commençant par son nom**
(« Gaston, suis-moi », accents et majuscules indifférents). Les ordres qui tiennent une place la
prennent **là où se tient le propriétaire, tourné comme lui**.

| Ordre | Chat | Ce qu'il fait |
|---|---|---|
| Suivre | suis, viens, ici | Il suit à 3 blocs, court s'il est loin ; au-delà de 32 blocs, sans chemin, ou dans une autre dimension, il rejoint son propriétaire d'un coup (derrière lui). Propriétaire déconnecté : il garde l'endroit où il l'a laissé, ne poursuit les monstres qu'à 6 blocs, et y revient après un combat. |
| Poste AFK | reste, attends, stop, afk | Il tient sa place, tourné comme demandé. |
| Aller à un lieu | va à la mine, retourne à la base, rentre chez moi | Un lieu qu'il connaît (« ici c'est la mine », voir « Sa mémoire ») : il y va (de loin ou d'une autre dimension, d'un coup) et y tient son poste. |
| Taper devant | tape, frappe, attaque | À sa place, il frappe les monstres qui passent devant lui (portée d'un joueur), à pleine recharge : une ferme à monstres. |
| Pêcher | pêche | À sa place, il pêche devant lui (une canne dans son sac) : il lance, ferre quand ça mord, relance. |
| Garder | garde, protège, surveille | Il défend le coin (12 blocs autour de sa place) et y revient. |
| Récolter | récolte, champ, culture | Les cultures mûres à 8 blocs (celles du bot de farming : blé, carottes, pommes de terre, betteraves, PalaMod, céréales, verrues, cacao, pastèques, citrouilles, canne à sucre, baies), replantées avec la récolte ; il range au coffre (ou baril) le plus proche quand son sac se remplit. |
| Bûcheron | coupe, bûcheron, abats, arbre | Les arbres à 10 blocs de sa place, le plus proche d'abord : le tronc entier, du bas vers le haut, au meilleur outil du sac (la hache) et au temps qu'il faut (les fissures se voient), à portée de main (sous un petit chêne, le bas du feuillage l'empêche d'aller jusqu'au tronc). Un arbre n'est un arbre que s'il porte au moins six feuilles naturelles (non persistantes : un joueur ne peut pas en poser) — une cabane en bûches n'est jamais touchée, et une souche refusée n'est pas revue avant cinq minutes. Il ramasse ce qui tombe (bois, pousses, pommes, bâtons), replante une pousse de la même essence sur chaque souche (dès qu'il en a une), et range le bois au coffre le plus proche quand il n'y a plus rien à abattre ou que son sac se remplit. Sans hache, il en prend une au coffre (le ravitaillement), sinon il coupe à la main (c'est long). |
| Chantier | creuse la zone, fais un sol, fais des murs, remplis la zone, fais une pièce | La zone montrée avec l'outil de chantier, creusée ou bâtie : voir « Le chantier » plus bas. |
| Mineur | mine, creuse, minerai, galerie | Placé à l'entrée, face à la roche, à la hauteur voulue (−59 pour les diamants depuis 1.18) : une **galerie de 1 × 2** de 32 blocs droit devant, puis des **branches de 12 blocs de chaque côté, tous les trois blocs** (deux blocs pleins entre deux branches : aucun filon ne passe entre elles). Chaque bloc au meilleur outil et au temps du jeu (`BotDig`). Il prend les **minerais** qu'il voit dans les murs, le sol et le plafond (le filon à portée de main ; le tag des minerais, ceux des mods compris), pose une **torche** à ses pieds quand il fait sombre (sous 8 : une tous les sept blocs ; il garde ses torches), **comble un trou** sous ses pieds avec de la pierre de son sac. **Jamais un bloc qui touche un liquide** (la règle de Baritone) : la galerie s'arrête (« Il y a de la lave devant : j'arrête cette galerie »), comme devant un bloc incassable, un claim ou du gravier qui tombe sans fin. Le butin au coffre près de l'entrée quand son sac se remplit, et à la fin (« J'ai fini la mine »). La mine se relit dans le monde : après un redémarrage, il reprend où elle en est. Sans pioche, il en prend une au coffre ; des torches aussi. |

Et : **range** (au coffre le plus proche), **mange**, **sac** (son inventaire, ouvert de loin par son
propriétaire), **ravitaille-toi** (il prend au coffre ce qui lui manque). Les questions et la petite
conversation : voir « La discussion » plus bas ; les lieux, les notes et les rappels : « Sa mémoire ».

### Ce qu'il fait seul

- **Se défendre et défendre son propriétaire** : ce qui le frappe, ce qui frappe son propriétaire
  ou que son propriétaire combat, et les monstres qui les visent ; en suivant, les monstres à
  10 blocs, en gardant à 12, en récoltant à 8. Les neutres (piglins zombifiés, endermen) seulement
  s'ils sont en colère. Jamais un joueur, un villageois, un golem, les animaux ou les soldats de son
  propriétaire.
- **S'équiper** : la meilleure arme du sac en main, la meilleure armure sur lui (toutes les cinq
  secondes), et un bouclier en seconde main si elle est libre.
- **Combattre comme un joueur** (2026-12-03) : à pleine recharge, à la portée d'un joueur (trois
  blocs de ses yeux au monstre), et **en coup critique** quand il le peut — il saute et frappe en
  retombant (la règle du jeu : en chute, recharge pleine, sans sprint, hors de l'eau, ni échelle ni
  monture ; pas de saut sous un plafond bas, ni devant un tireur qui recule) : une fois et demie
  les dégâts. Sa chute compte comme celle d'un joueur (les dégâts de chute aussi). **Le creeper** :
  il le frappe en courant dès qu'il commence à gonfler (le coup le repousse), s'éloigne en courant
  au-delà de sept blocs (un creeper gonfle à trois blocs de sa cible et ne se calme qu'au-delà de
  sept) et attend que la mèche retombe avant d'y retourner ; il ne le laisse plus exploser contre
  lui (ni contre ta base). **Le bouclier** : levé juste avant le tir d'un squelette (ou d'un
  pillard), face à lui, puis il court vers lui entre deux flèches ; devant un creeper, seulement
  s'il est trop tard pour fuir (le bouclier arrête le souffle).
- **Manger** sous 14 de nourriture (ou blessé sous 18), et à 3 cœurs en combat ; rien sur lui : il
  va en chercher au coffre (ci-dessous), et s'il n'y a rien non plus, il le dit (toutes les dix
  minutes au plus).
- **Garder** sur lui ce qui s'use (armes, outils, armures), sa nourriture et une pile de chaque
  graine ; le reste part au coffre.

### Au coffre (2026-12-03)

Demandé le 2026-12-03 (« Peut-il récupérer les items dans des coffres ou dans la boîte à golem ? »,
puis « Tout »). Les coffres où il se sert sont ceux que son propriétaire pourrait ouvrir : **pas
dans le claim d'un autre** (ni dans une base ennemie), **pas un coffre verrouillé** ; les coffres
de l'Ender (rangés parmi les coffres) n'en sont pas. Il **ouvre le coffre comme un joueur** : le
couvercle se lève (le son du coffre) le temps qu'il s'y serve, et retombe quand il s'en va.

- **Le ravitaillement** : toutes les dix secondes, il regarde ce qui lui manque, et va le prendre au
  coffre (ou baril) le plus proche **de sa place** (à 12 blocs), ou **de lui** s'il n'a pas de
  place (il suit) :
  - **à manger** quand il n'a plus rien sur lui (16 de la nourriture la plus nourrissante) ;
  - **une arme** quand il n'en a plus (la meilleure épée, mods compris) ;
  - **une canne à pêche** quand il pêche à son poste sans canne ;
  - **des graines** quand la récolte n'a pas pu replanter faute de graine (16 de celle-là).

  Jamais un objet **enchanté, renommé ou rare** (pomme dorée, trident…) : ceux-là, c'est au
  propriétaire de les lui donner (son sac). Rien dans les coffres : il le dit (« J'ai faim et il
  n'y a rien à manger dans les coffres près d'ici », une fois toutes les dix minutes au plus ;
  l'arme, une fois jusqu'à ce qu'il en ait une) et regarde de nouveau une minute plus tard. Il dit
  ce qu'il a pris (« Je me suis servi au coffre : Pain x16 », le nom dans la langue de chacun).
  **ravitaille-toi** dans le chat (ou `/bot ravitaille`, ou la carte « Se ravitailler » de son menu)
  le fait tout de suite, et il répond toujours.
- **Une hache** quand il est bûcheron sans hache (la plus rapide sur le bois, jamais enchantée).
- **Une pioche** (la plus rapide sur la pierre) et **32 torches** quand il est mineur sans elles.
- **Ranger au bon coffre** (2026-12-03) : à chaque tour au coffre, chaque objet va d'abord dans un
  coffre **à portée de main qui en contient déjà** (le rangement d'un joueur : un coffre pour le
  fer, un pour le bois), puis dans le coffre où il est allé, puis dans les autres coffres à portée
  si celui-ci est plein (avant, ce qui ne rentrait pas restait dans son sac). Les coffres où il
  range s'ouvrent le temps d'un geste.
- **Ranger à son poste** : au poste AFK (ou dans le coin qu'il garde), le sac presque plein (30
  cases), il va ranger au coffre le plus proche et revient. L'ordre **range** marche aussi au poste
  (il ne faisait rien au poste AFK avant le 2026-12-03).
- **La boîte à golem** : toutes les trente secondes, il regarde la boîte à golem de son propriétaire
  la plus proche de sa place (à 12 blocs), ou de lui. Seulement une boîte **complète** (le cube de
  cadres et l'eau angélique) où travaille **au moins un mini golem de son propriétaire**, et hors
  du claim d'un autre. Il y va quand :
  - le métal s'y accumule (une pile, ou une seule case de sortie encore libre) : il le sort et le
    **range au coffre le plus proche** de la boîte ; les mini golems ne s'arrêtent plus faute de
    place ;
  - il reste moins de 48 croquettes (16 tours de trois golems) : il en **remet jusqu'au plein**
    (trois piles), les siennes d'abord (il garde ses croquettes, elles ne partent pas au coffre),
    puis prises au coffre le plus proche. Il n'y en a nulle part : il le dit (toutes les trente
    minutes au plus).

  Il dit ce qu'il a fait (« Boîte à golem : Lingot de fer x64 rangé au coffre, et 96 croquettes
  remises »). Le métal rangé compte dans les **objets rangés** du rapport d'absence. **golem** (ou
  **boîte**, **croquettes**) dans le chat, `/bot golem` ou la carte « Boîte à golem » du menu l'y
  envoient tout de suite, et il répond toujours (rien à faire, pas de boîte à lui).
- **« Apporte-moi … »** : dans le chat (« Gaston, apporte-moi 10 fer », « ramène-moi du pain »,
  « il me faut une pile de pierre », « donne-moi une épée en diamant », « apporte-moi tout le
  charbon »), par `/bot apporte <objet>` (les identifiants de ce qu'il y a dans les coffres proposés
  à la touche Tab, après un nombre éventuel), ou d'un clic dans son menu : la section **DANS LES
  COFFRES** montre les douze objets les plus abondants autour de lui (un clic : une pile).
  - **Le nombre** : en chiffres ou en lettres (« dix »), « une pile » (« deux piles »), « tout » ;
    sans nombre, une pile (un seul objet pour ce qui ne s'empile pas). Au plus neuf piles et ce
    que son sac peut porter.
  - **L'objet**, parmi ce qu'il a sous la main : son nom français (les traductions du mod pour ses
    objets ; un dictionnaire d'environ 200 mots pour ceux de Minecraft, composables : « lingot de
    cuivre », « planches de bouleau », « laine rouge », « canne à pêche »), son nom dans la langue
    du serveur, ou son identifiant (`iron_ingot`). Un seul mot vise la forme courante (« fer » : le
    lingot, sinon le fer brut… ; « steak » : cuit d'abord) ; à égalité, le plus abondant.
  - **Où** : les coffres près de sa place, de lui et de son propriétaire (16 blocs), du plus proche
    au plus loin ; s'il en manque, son sac. Ici rien n'est interdit (enchanté, renommé) : c'est le
    propriétaire qui demande.
  - **La livraison** : à pied s'il est près ; à plus de 48 blocs, ou dans une autre dimension, il le
    rejoint d'un coup (derrière lui), comme en le suivant. De la main à la main ; inventaire plein,
    le reste à ses pieds ; propriétaire mort (l'écran de mort), il attend qu'il revienne à la vie
    (donné à un mort, tout serait perdu). Il dit ce qu'il apporte (« Je vais chercher ça : Lingot de fer x10 »,
    puis « Tiens : Lingot de fer x10 », ou « (sur 20 demandés) »). Une demande passe avant la
    course en cours ; un nouvel ordre ou un KO l'annulent ; propriétaire déconnecté, il garde ce
    qu'il a pris (cela repartira au coffre), puis reprend son ordre (sa place, sa récolte).

### Son expérience (2026-12-03)

Comme tout joueur, il ramasse les orbes d'expérience (sa ferme AFK, les minerais de sa mine, ses
combats). **« donne-moi ton expérience »** (ou *ton xp*) dans le chat, `/bot xp` ou la
carte « Son expérience » de son menu (son niveau et ses points) : il te la donne, en orbes à tes
pieds — elles réparent au passage ce qui a Raccommodage, comme toutes les orbes. Il la garde
sinon (elle répare son propre équipement à Raccommodage).

### La discussion (2026-12-03)

Demandé le 2026-12-03 (« peut-être une partie chat pour discuter »). Sans clé d'API ni réseau : il
comprend le français du chat (accents, majuscules et ponctuation indifférents) et répond d'après
son état réel. Une vraie IA peut s'y ajouter, en option : voir « Une vraie IA » plus bas.

- **Les questions, avant les ordres** : *ça va ?* (sa vie, sa faim, et parfois « Et toi ? ») ;
  *tu fais quoi ?* (son ordre et ses compteurs, la course en cours, le monstre qu'il combat, KO,
  endormi) ; *t'es où ?* (la distance et la direction depuis toi, ses coordonnées, sa dimension ;
  loin, « Tu veux que je te rejoigne ? ») ; *ton sac ?* (ce qu'il porte, le plus abondant
  d'abord) ; *combien de fer ?*, *t'as des diamants ?* (son sac et les coffres près d'ici, avec le
  même dictionnaire que « apporte-moi », puis *et des diamants ?*) ; *t'as besoin de quoi ?* (ce que
  le ravitaillement chercherait) ; *quoi de neuf ?* (ce qu'il a fait depuis la dernière fois qu'on
  le lui a demandé) ; *combien de monstres / d'arbres / de minerais ?* ; *ta vie ?*, *t'as faim ?*
  (et s'il n'a rien : « Tu veux que j'aille en chercher ? ») ; *ton niveau ?* ; *ton arme ?* ;
  *quelle heure ?* ; *il pleut ?* ; *on est où ?* (le biome, dans ta langue) ; *t'as quel âge ?* ;
  *ton bloc préféré ?* ; *une blague*. Une question qu'il ne comprend pas reste une question (« je ne
  sais pas ») : *t'as vu des arbres ?* ne lance pas le bûcheron. Une demande polie (*tu peux me
  suivre ?*, *tu viens ?*) reste un ordre.
- **La petite conversation**, après les ordres : salut (bonsoir la nuit), merci, bravo, je t'aime,
  pardon, lol, à plus, bonne nuit, une insulte (il le prend bien). Ce que tu dis de toi : *j'ai
  faim* (« Je peux t'apporter à manger. Tu veux ? »), *je suis fatigué*, *je m'ennuie*, *j'ai peur*,
  *je suis triste*, *je reviens*, *je vais miner*. Jamais deux fois de suite la même phrase.
- **Ses questions à lui** (« Et toi ? », « Tu veux que je te rejoigne ? ») attendent une réponse
  trente secondes : *oui*, *non*, *bien*, *bof*.
- **Sans son nom** : seul en ligne avec lui (les coéquipiers ne comptent pas), on lui parle
  directement dans le chat, sans son nom : il répond à ce qu'il comprend (une question, la petite
  conversation, sa question en attente) et se tait sinon ; **jamais un ordre sans son nom** (« le
  coffre est plein » ne le fait pas ranger). Avec d'autres joueurs en ligne, son nom d'abord.
- **En privé** : `/msg Gaston ...` (ou `/tell`, `/w`) : il comprend de même et répond en privé,
  même s'il se tait dans le chat.

### Ses remarques (2026-12-03)

Il parle aussi **de lui-même**, comme un joueur qui pense tout haut : *un diamant !* (une émeraude,
des débris antiques) quand il en casse un, *la nuit tombe : attention aux monstres*, la pluie,
l'orage, *attention, il ne te reste que 3 cœurs !*, ta mort (*tes affaires sont restées là où tu es
tombé*) et ton retour, tes progrès que le chat annonce (*Bravo pour [L'âge de pierre] !*), un gros
monstre vaincu (*Et un Enderman de moins !*). **Bavard**, il dit aussi ce qui lui passe par la tête
quand rien ne se passe (toutes les quatre à huit minutes, selon ce qu'il voit : son sac qui se
remplit, la faim, le noir, la profondeur, un bouclier qui lui manque).

Jamais deux remarques à moins d'une demi-minute, chaque sujet a son délai (la nuit, une fois par
nuit), jamais la même phrase deux fois de suite. Seulement près de son propriétaire (48 blocs),
réveillé, debout.

**Le réglage** (gardé avec lui) : *jamais* (il ne parle que si on lui parle), *parfois* (ce qui se
passe ; par défaut), *souvent* (et ce qui lui passe par la tête) — la carte « Bavard » de son
menu, `/bot remarques`, ou dans le chat *parle moins*, *parle plus*. *Tais-toi* (*chut*, *silence*) :
il se tait dans le chat (il obéit toujours, et répond en privé) ; *tu peux parler* pour l'entendre
de nouveau.

### Sa mémoire (2026-12-03)

Il **retient** ce que tu lui apprends dans le chat, et s'en souvient d'une connexion à l'autre
(même après un redémarrage du serveur) :

- **Des lieux** (20 au plus) : *ici c'est la mine* (là où tu te tiens ; *retiens, ici c'est la
  base*, *cet endroit s'appelle Paris*). Ensuite : *va à la mine* (il y va — de loin, d'un coup — et
  t'y attend, à son poste), *où est la mine ?* (à 120 blocs au nord de toi, en x y z), *c'est quoi
  ici ?*, *tes lieux*, *oublie la mine*. Un nom déjà connu : le lieu a bougé. Il faut un article
  (*ici c'est beau* n'est pas un lieu). Ses lieux sont aussi une section de son menu : un clic, il y
  va. Et il sait où sont *le nord* (devant toi, à ta gauche...) et *le spawn*.
- **Des notes** (20 au plus) : *retiens que le portail est derrière la ferme*, *note : le code du
  coffre est 12-34* ; *tes notes ?*, *tu te souviens du code ?*, *oublie tes notes*.
- **Des rappels** (10 au plus, 24 heures au plus), à l'heure réelle : *rappelle-moi dans 10 minutes
  de sortir le pain du four* (aussi *rappelle-moi de sortir le pain dans 10 min*, *dans 1h30*, *dans
  une heure et demie*, *dans un quart d'heure*, *dans vingt-cinq minutes*, *dans 30 secondes*). À
  l'heure, il te le dit dans le chat avec un son de cloche (en privé s'il se tait) ; un redémarrage
  n'en perd aucun (en retard, il le dit). *Mes rappels*, *annule les rappels*, *annule le rappel du
  pain*.

Il reprend tes mots tels que tu les as écrits (accents et majuscules) ; *ma maison* devient *ta
maison* dans sa bouche. *Oublie ça* : il oublie ce qu'il vient de retenir. Seul en ligne avec lui,
il retient aussi sans son nom (*retiens que...*, *rappelle-moi...*), mais ne va nulle part sans son
nom.

### Une vraie IA, en option (2026-12-03)

Demandé le 2026-12-03 (« Oui », à la proposition d'une vraie IA avec sa propre clé). Par défaut,
rien ne change. Avec une **clé d'API** dans `config/berskar-ia.toml` **sur le serveur** (le fichier
se crée au premier démarrage et se relit tout seul quand on l'enregistre), ce que sa discussion
intégrée ne comprend pas part chez un modèle de langage :

- **Claude** d'Anthropic (`fournisseur = "anthropic"`, modèle par défaut `claude-haiku-5-5`, le
  plus rapide), **Mistral** (`"mistral"`, `mistral-small-latest` par défaut), ou tout service
  compatible avec l'API d'OpenAI (`"openai"`, avec son `adresse` et son `modele` : OpenAI,
  OpenRouter, Groq...).
- **Ce qu'il sait** : son état réel (vie, faim, niveau, ce qu'il fait, où il est, l'heure, la
  météo, son sac, à quelle distance tu es), ses lieux, ses notes, et le fil des derniers
  échanges. Il répond en une ou deux phrases, à sa manière (sans accents, comme ses autres
  phrases).
- **Il agit** : demandé avec d'autres mots que les siens (*occupe-toi de la forêt*), l'IA lance
  l'ordre qui va (suivre, rester, garder, récolter, bûcheron, mine, pêche, taper, ranger, manger,
  se ravitailler, la boîte à golem, l'expérience, apporte-moi, aller à un lieu connu) ; `actions =
  false` pour l'en empêcher.
- **Sans son nom**, seul en ligne avec lui : elle répond aussi, et se tait quand ce n'est
  visiblement pas pour lui (`sans_nom = false` pour l'éviter).
- **Les ordres et les questions qu'il connaît restent à la discussion intégrée** (instantanée,
  gratuite) ; l'IA ne prend que le reste. Une question à la fois ; **au plus 300 par jour** pour
  tout le serveur (`par_jour`). En panne (pas de réseau, clé refusée), il répond comme sans IA.
- **La clé reste sur le serveur** : la config commune n'est jamais envoyée aux joueurs, et la clé
  n'est jamais écrite dans le journal (seulement le genre d'erreur). `/bot ia` : branchée ou non,
  le fournisseur, le modèle, le compte du jour, la dernière erreur.

### Tes affaires (2026-12-03)

Quand tu meurs, il dit « Je vais chercher tes affaires ! » et **va ramasser ce que tu as perdu**,
là où tu es tombé (de loin ou d'une autre dimension, d'un coup), avant les cinq minutes où les
objets disparaissent. Il les **garde à part**, pas dans son sac : il ne les confond pas avec les
siens, n'en laisse aucun faute de place, et n'en perd aucun (même KO, même après un redémarrage
du serveur). Puis il **te les rend** dès que tu es là : ton armure remise si tu n'en portes pas, le
reste dans ton inventaire, et ce qui n'y tient pas à tes pieds. Ce qui est tombé dans la lave ou
au fond d'un trou inaccessible, il le laisse ; l'expérience, il la ramasse en passant (*donne-moi
ton xp* te la rend).

Dans le chat : *rends-moi mes affaires*, *va chercher mes affaires* (ta dernière mort, cinq minutes
au plus) ; `/bot affaires` ; la carte « Tes affaires » de son menu, quand il en garde. Rien avec la
règle `keepInventory` (rien ne tombe), ni avec un mod de tombe qui les range déjà.

### L'artisan (2026-12-03)

*Fabrique 16 torches*, *fais-moi une pioche en fer*, *fabrique des planches* (ou `/bot fabrique
<objet>`) : il cherche la recette (celles de la table de craft, de Minecraft et des mods), prend ce
qu'il faut **dans son sac et les coffres près d'ici**, fabrique d'abord ce qui manque et se fabrique
(des planches, des bâtons), va à une **table de craft** pour ce qui ne tient pas en deux cases sur
deux — **il en pose une** s'il n'y en a pas et qu'il a de quoi la faire —, fabrique, et **te
l'apporte**. Sans matériau précisé (*une pioche*), il ne touche ni à tes diamants, ni à l'or, ni au
paladium : la plus solide des autres. S'il ne peut pas, il dit ce qui manque.

**Seul**, quand les coffres n'ont pas ce qui lui manque : des **torches** (charbon et bâtons), une
**pioche**, une **hache** ou une **épée** en pierre (sinon en bois), une **canne à pêche** — rien de
précieux.

### Le four (2026-12-03)

*Cuis la viande*, *fonds le fer*, *fais cuire 10 poulets* (ou `/bot four <objet>`) : il prend ce qu'il
faut cuire et **de quoi chauffer** (du charbon, sinon du bois) dans son sac et les coffres près d'ici,
le met au **four le plus proche** (un fumoir pour la nourriture, un haut fourneau pour les minerais :
deux fois plus vite), puis **retourne à ce qu'il faisait** — « C'est au four. Je reviens le chercher
dans 3 minutes. » — et revient quand c'est cuit, avec l'expérience de la cuisson (*donne-moi ton xp*),
pour **te l'apporter**. *La viande*, *à manger* : la nourriture crue la plus abondante. Pas de four :
*fabrique un four* (huit pierres).

**Seul**, quand il n'a rien d'autre à manger, il fait cuire un peu de viande crue (huit morceaux).

### La lumière et les gestes (2026-12-03)

*Éclaire le coin* (ou `/bot eclaire`) : il pose des **torches là où il fait sombre** autour de toi
(douze blocs), juste assez pour que tout soit éclairé (une torche tous les six pas environ), du plus
proche au plus loin, avec les torches de son sac (24 au plus) — les monstres n'y apparaissent plus.
Jamais dans le claim d'un autre. Pas de torches : *fabrique des torches*.

**Les gestes** : quand tu le salues, il lève la main et **s'accroupit deux fois**, comme les joueurs
entre eux ; accroupis-toi tout près de lui, il te répond de même.

### Ce qui l'entoure (2026-12-04)

Demandé le 2026-12-04 (« Peux-tu améliorer le bot » ; à la question de ce qu'il fallait faire :
« Plus intelligent et peux interagir avec son environnement »). On lui **montre les choses du
regard**, comme on pointe du doigt : on regarde la porte, le levier, le bloc ou l'endroit, et on lui
parle (le regard porte à 48 blocs, un mur l'arrête). Sans rien montrer, il prend la chose la plus
proche de son propriétaire. Comme un joueur : il y va, la regarde, fait un clic droit (la main vide
pour le jeu : si la chose ne répond pas, rien de ce qu'il tient n'est posé).

- **Les portes, les portillons, les trappes** : *ouvre la porte*, *ferme le portillon*, *ferme la
  trappe*, *ouvre ça* ; *ferme toutes les portes* (ou *ferme tout*) : toutes celles qui sont
  ouvertes à 12 blocs de toi. Une **porte double** : les deux battants. Une **porte en fer** : il
  appuie sur son bouton ou actionne son levier (à deux blocs d'elle) ; sans bouton ni levier, il le
  dit. *Ferme-la* reste une façon de le faire taire, pas une porte.
- **Les boutons, les leviers, les cloches** : *appuie sur le bouton*, *actionne le levier* (*tire*,
  *abaisse*, *bascule* ; *allume* ou *éteins le levier*), *sonne la cloche*. *Appuie* ou *allume ça*
  sans nom : seulement la chose montrée (un levier pris au hasard pourrait tout déclencher).
- **Casser** : *casse ça*, *casse ce bloc*, *détruis ça*, *enlève ce bloc* : le bloc montré, au
  meilleur outil du sac et au temps qu'il faut (`BotDig` : les fissures se voient), ce qui tombe va
  dans son sac. Jamais un bloc incassable, un bloc dans le claim d'un autre, un coffre qui contient
  quelque chose (« vide-le d'abord »), ni un bloc qui touche la lave. *Casse-toi* ne casse rien.
- **Aller là** : *va là*, *va là-bas*, *mets-toi là*, *va là où je regarde* : il va à l'endroit
  regardé (sur le sol visé, ou devant le mur visé) et y tient son poste, tourné comme toi.
  (*Viens ici* et *va ici* restent « suis-moi ».)
- **Les bateaux et les wagonnets** : *monte dans le bateau*, *monte avec moi*, *embarque* : ton
  bateau si tu y es (il prend la place de derrière : la barre reste à toi), sinon celui que tu
  regardes, sinon le plus proche où il reste une place ; il y va (à la nage s'il le faut) et s'assied.
  *Descends*, *sors du bateau*. **De lui-même**, en te suivant : tu montes dans un bateau à moins de
  10 blocs de lui et il reste une place, il monte avec toi (« J'embarque avec toi ! ») et descend
  quand tu descends. S'il était assis le premier, il change de place quand tu montes : la barre te
  revient (le premier assis tient la barre). Seul à bord, il y reste tant que tu es près (12 blocs),
  ou tant qu'il est à son poste ; assis, il ne s'accroupit plus (cela le ferait descendre).
- **En marchant** : il ouvre les portes en bois **et les portillons** sur son chemin — le chemin du
  pilote passe par un portillon fermé comme par une porte (le zombie, lui, ne sait pas ouvrir les
  portillons : un enclos fermé était un mur, et il s'y téléportait) — et **les referme derrière
  lui** dès qu'il en est sorti (pas sur quelqu'un qui est dans le passage, ni au nez d'un joueur
  qui arrive — pour un portillon, seulement celui qui est juste devant ; s'il est déjà loin, il la
  laisse). Ouverte sans y passer (on l'a arrêté devant) : il la referme aussi.

Les commandes : `/bot ouvre`, `/bot ferme`, `/bot actionne` (le bouton ou le levier regardé),
`/bot sonne`, `/bot casse`, `/bot va` (l'endroit regardé ; `/bot va <lieu>` : un lieu qu'il connaît),
`/bot monte`, `/bot descends`. L'IA : `[ouvre: porte]`, `[ferme: toutes les portes]`, `[appuie]`,
`[actionne]`, `[sonne]`, `[casse]`, `[va: là]`, `[monte]`, `[descends]`.

### Il voit et réfléchit (2026-12-04)

La suite de « plus intelligent » : il **regarde autour de lui** et en parle sans rien inventer, il
**enchaîne les ordres**, et l'IA (en option) voit ce qu'il voit.

- **« Qu'est-ce que tu vois ? »** (*tu vois quoi*, *il y a quoi autour*, *décris le coin*) : d'abord
  les monstres à 24 blocs, groupés, avec d'où ils viennent **vus de toi** (« Zombie x2 (à 8 blocs
  devant toi) », « juste derrière toi », « à ta gauche, plus haut ») ; puis les joueurs, les animaux
  et les villageois ; puis, à 8 blocs : un générateur de monstres, les **minerais à l'air libre**
  (jamais ceux cachés dans la roche : il ne voit pas à travers), les cultures à récolter, les
  coffres, les fours, les lits, l'établi, les portes, les objets par terre ; enfin la lave toute
  proche, ou le noir où les monstres apparaissent (« je peux éclairer le coin »).
- **« Y a du danger ? »** (*il y a des monstres*, *on est en sécurité*, *tu entends quelque chose*) :
  les trois monstres les plus proches et d'où ils viennent, un mot pour un creeper, la lave, le noir ;
  sinon « Rien à signaler ».
- **« C'est quoi ça ? »** (*c'est quoi ce bloc*, *qu'est-ce que c'est*, *c'est qui lui*) : la chose
  que tu regardes, et ce qui est utile d'en savoir — mûr ou pas, ouvert ou fermé, levier abaissé ou
  levé, ce qu'il y a dans un coffre (le nombre d'objets, jamais dans le claim d'un autre), un minerai
  qu'il peut casser avec ce qu'il a ou non, un générateur de monstres, la vie d'une bête, une place
  libre dans un bateau, un objet par terre — et où elle est.
- **Le creeper dans ton dos** : à moins de six blocs derrière toi, il te prévient tout de suite
  (« Attention, un creeper derrière toi ! »), même juste après une autre remarque ; pas s'il doit se
  taire.
- **Plusieurs ordres à la suite** : *va là, puis ouvre la porte*, *fabrique des torches puis
  éclaire le coin*, *ouvre la porte puis ferme la trappe et après ça suis-moi* (*puis*, *ensuite*,
  *après ça*, *une fois fini* ; cinq au plus). Le premier tout de suite, les suivants quand il a
  fini le précédent (sa course finie, arrivé où il allait, revenu près de toi s'il te suit ; au plus
  une demi-minute d'attente). Ce que tu regardais **en le disant** reste ce que tu montrais (« va
  là, puis casse ça »). Il dit la suite (« Ensuite : ouvre la porte. »), et *tu fais quoi ?* la
  rappelle. Un autre ordre donné à part remplace la suite. Un simple « et » ne coupe pas
  (« apporte-moi du pain et du fer » reste une seule demande).
- **L'IA** reçoit ce qu'il voit (autour de lui, et ce que tu regardes) et peut lancer **jusqu'à trois
  actions dans l'ordre** (« [va: là] [casse] ») : la première tout de suite, les autres à la suite.

### Il retient ce qu'il voit (2026-12-04)

- **En passant**, toutes les cinq secondes, il regarde à dix blocs ce qu'il y a de **précieux** :
  les minerais de diamant, d'émeraude, d'or (pas celui du Nether), les débris antiques, **tous les
  minerais du PalaMod** (paladium, paladium vert, titane, améthyste, trixium, findium, endium…) et les
  générateurs de monstres. Seulement ce qu'il voit vraiment : à l'air libre, et rien entre ses yeux
  et le bloc (il ne voit pas à travers la roche). Un nouveau filon, il le dit (« Regarde : Minerai
  de diamant x2, à 5 blocs devant toi ! » ; « Attention : un générateur de monstres… ») — pas quand
  il creuse sa mine (il le dit déjà en cassant) — et **il s'en souvient** : vingt-quatre filons au
  plus, avec l'endroit, combien de blocs et quand, **même après un redémarrage** (`BotMind.sights`).
  Un filon miné depuis (par toi ou par lui), il l'oublie en repassant.
- **Les questions** : *t'as vu des diamants ?*, *qu'est-ce que tu as trouvé ?*, *tes trouvailles*,
  *où sont les diamants ?* — d'où ils sont vus de toi, les coordonnées, il y a combien de temps.
- **Les ordres** : *mine les diamants* (*récupère le paladium*, *extrais l'or*, *va chercher les
  diamants que tu as vus*) : il va au filon le plus proche de sa dimension et le mine bloc par bloc,
  au bon outil (« Il me faut une meilleure pioche » sinon), jamais un bloc qui touche la lave ni dans
  le claim d'un autre ; tout va dans son sac (*apporte-moi les diamants* pour les avoir). *Montre-moi
  les diamants*, *va au paladium* : il y va et t'y attend (« Suis-moi ! »). *Oublie les diamants*.
  *Va chercher des diamants* sans « que tu as vus » reste une demande aux coffres, et *mine* seul
  reste la galerie.
- **L'IA** sait ce qu'il a vu, et peut lancer `[extrais: diamants]` ou `[montre: diamants]`.

### Il grimpe (2026-12-04)

Les **échelles**, les **lianes** et les **échafaudages** se montent et se descendent : le chemin
passe par eux case par case (le zombie pilote, lui, ne sait pas grimper : un puits à échelle était
un mur, et le coéquipier se téléportait près de toi). En bas, il se place au milieu de l'échelle et
monte en sautant, sans avancer (il en tomberait) ; en haut, il sort d'un pas de côté. Pour descendre,
il entre dans le puits par le haut et se laisse glisser jusqu'au sol avant d'en sortir ; un
**échafaudage** se descend **accroupi** (debout dessus, on y tient comme sur un plancher). Traverser
une pièce ne le fait pas tomber dans un puits : y entrer coûte plus cher que d'en faire le tour, sauf
pour descendre.

Il ne s'arrête jamais pendu : tant qu'il n'a pas reposé le pied, il n'est pas « arrivé » (près de
toi, il lâchait l'échelle et retombait). Tu es plus haut ou plus bas que lui et un chemin y mène : il
te rejoint, même tout près. S'il doit s'arrêter sur une échelle (pour manger, par exemple), il s'y
**tient accroupi**, comme un joueur, au lieu de glisser.

### Coffres, tiroirs et machines de tous les mods (2026-12-05)

Demandé : « qu'il puisse interagir avec toutes les machines et coffres, drawer des mods présent sur
le serveur ». Ses mains vont dans **tout ce qui contient des objets** : coffres, barils, fours,
alambics, entonnoirs, les machines du PalaMod (crusher, palafurnace, broyeur, palamachine…), les
tiroirs de Storage Drawers, les machines et coffres d'AE2, de Create, de NTM… Deux façons d'y
accéder, celle d'un joueur d'abord :

- **le bloc a un écran** (un four, un coffre, le crusher) : il l'ouvre d'un clic droit, la main
  vide, comme un joueur. Les protections du bloc jouent (coffre verrouillé, claim, coffre-fort), et
  il se sert par les cases de l'écran, avec leurs règles : le charbon va dans la case du
  combustible, le minerai dans celle d'entrée, la case de sortie ne se remplit pas ;
- **pas d'écran** (un tiroir, un dépôt de Create, l'inscripteur d'AE2) : par la capacité d'objets
  de NeoForge, celle des tuyaux et des entonnoirs, face par face.

Dans le chat, après son nom :

| Tu dis | Il fait |
|---|---|
| *mets 10 charbon dans le four*, *mets le fer brut dans le four* | de son sac vers le contenant ; ce qu'il n'a pas sur lui, il va d'abord le chercher dans les coffres |
| *mets-les dans le tonneau*, *mets ça là-dedans* | « le / les / ça » : ce qu'il vient de prendre ; « là-dedans », « ce coffre » : celui que tu regardes |
| *vide ton sac dans ce coffre*, *range le fer dans le tiroir* | tout ce qu'il ne garde pas sur lui, ou un objet précis |
| *prends 3 diamants dans le coffre*, *prends du fer dans le tiroir* | du contenant vers son sac (« du fer » : une pile ; « le fer » : tout) |
| *récupère ce qui est prêt dans le four* | seulement ce que la machine a produit |
| *vide le four*, *vide ce tiroir* | tout, vers son sac |
| *remplis le four de charbon*, *recharge le four* | du combustible (du charbon d'abord) |
| *vide le four de gauche dans le coffre*, *transfère le fer du coffre vers le tiroir* | il prend, puis il met |
| *apporte-moi le fer du four*, *apporte-les-moi* | il le prend et te le donne |
| *qu'est-ce qu'il y a dans ce coffre ?*, *combien de charbon dans le four ?* | il regarde et répond (avec l'énergie et les liquides d'une machine, si elle en a) |

Le contenant est **celui que tu regardes** s'il porte ce nom, sinon **le plus proche de ce nom**
autour de vous (12 blocs), de préférence devant toi : *le four*, *le tiroir*, *la machine*, *le
coffre de gauche*, *le four du haut*. Il connaît le nom français des blocs de **chaque mod
installé** (il lit leurs traductions au démarrage : un serveur dédié ne charge que l'anglais), leur
identifiant, et un petit dictionnaire (tiroir, caisse, broyeur, presse, alambic, entonnoir…).

**Ranger et apporter** passent aussi par les rangements des mods : tiroirs, caisses, casiers,
coffres d'un mod (leur nom le dit : `chest`, `barrel`, `crate`, `drawer`, `vault`, `locker`,
`cabinet`… ou l'étiquette de blocs `dohy:teammate_storage`, à compléter par datapack). Un
**tiroir** ne reçoit que ce qu'il contient déjà (vide, il avalerait n'importe quoi). Jamais dans le
claim d'un autre ; l'étiquette `dohy:teammate_hands_off` liste ce qu'il ne touche jamais.

« Qu'est-ce que tu vois ? » et « c'est quoi ça ? » nomment aussi les machines et disent ce qu'elles
contiennent. Avec l'IA branchée : elle reçoit la liste des contenants autour de toi (où ils sont,
ce qu'ils contiennent) et dispose de `[mets: 10 charbon dans le four]`, `[prends: …]`, `[vide: …]`,
`[remplis: …]`, `[recharge: …]`, `[transfere: …]`.

### Les demandes précises (2026-12-05)

Demandé : « Améliore son ia, qu'il comprennes des demandes spécifiques ». Ce qu'il comprend de plus,
sans IA branchée comme avec :

- **Un nombre à atteindre** : *coupe 32 bûches*, *coupe 5 arbres*, *mine 20 fer*, *mine jusqu'à
  avoir 10 diamants*, *récolte une pile de blé*, *pêche 5 poissons*. Il compte ce qui entre dans
  son sac depuis l'ordre, garde tout sur lui jusqu'au compte (il ne passe au coffre que le sac
  plein), puis le dit (« Voilà : Bûche de chêne x6 »), **revient te suivre** et passe à la suite.
  Plus rien à couper ou à miner depuis une minute et demie : il s'arrête là et dit ce qu'il a.
- **Une durée** : *pêche pendant 10 minutes*, *reste ici 2 minutes*, *attends 30 secondes*, *garde
  le coin une demi-heure*, *coupe 20 bûches en 5 min* (le premier des deux atteint).
- « **Tu fais quoi ?** » dit où il en est : « J'en suis à 12 sur 32 bûches (encore 3 min). »
- **« Et » entre deux ordres** : *prends 5 charbon dans le coffre et mets-les dans le four*, *coupe 6
  bûches et range-les dans le coffre* (comme « puis » : l'un après l'autre, cinq au plus). « Le /
  les / ça » désigne ce qu'il vient de prendre ou de gagner : *mets-les dans le coffre*,
  *apporte-les-moi*.
- **Plusieurs objets à la fois** : *apporte-moi 10 fer et 5 charbon*, *mets 4 fer brut et 2 quartz
  dans le tonneau* (quatre au plus, l'un après l'autre).
- **Des coordonnées** : *va en 505 -60 492*, *va à 120 -300* (x et z). Seulement à moins de 64 blocs
  de toi : plus loin, il s'y rendrait d'un coup et verrait pour toi ce que tu ne vois pas.

**Avec l'IA branchée** (`config/berskar-ia.toml`) :

- une phrase **longue ou à conditions** (sept mots, ou quatre avec « si », « quand », « sauf »,
  « mais »…) part d'abord chez elle, au lieu de se fier au premier mot-clé reconnu ; elle rend des
  ordres précis. Les ordres courts restent à la discussion intégrée (tout de suite, sans rien
  coûter). Si l'IA ne répond pas, il fait ce qu'il en comprend tout seul ;
- elle peut enchaîner **six actions** (trois avant), chacune attend la fin de la précédente ;
- ses actions prennent un but : `[bucheron: 32 buches]`, `[mine: 20 fer]`, `[peche: 10 minutes]`,
  `[reste: 2 minutes]` ; et `[va: x y z]`, `[apporte: 10 fer, 5 charbon]`, en plus de celles des
  contenants (`[mets: …]`, `[prends: …]`, `[vide: …]`) ;
- elle a pour consigne de reprendre les quantités, les objets et les lieux exacts de la demande, et
  de dire franchement ce qu'elle ne peut pas tenir (attendre un événement, surveiller quelque
  chose) plutôt que de faire semblant.

### Il surveille les machines (2026-12-05)

Une machine qui travaille, il ne l'attend pas devant : il continue ce qu'il fait (te suivre, couper
du bois…), y jette un œil toutes les trois secondes **sans l'ouvrir** (ce qu'un entonnoir pourrait
en tirer par le dessous et que la machine ne reprendrait pas), et quand elle a produit et que plus
rien ne sort depuis quelques secondes (la fournée est finie) :

| Tu dis | Il fait |
|---|---|
| *préviens-moi quand le four a fini*, *dis-moi quand c'est prêt* | il te le dit : « C'est prêt dans Fourneau : Lingot de fer x2. » |
| *récupère les lingots quand c'est prêt*, *récupère ce qui sort du four quand c'est fini* | il va le prendre, dans son sac |
| *rapporte-moi les lingots quand c'est prêt*, *rapporte-moi ce qui sort du crusher* | il va le prendre et te l'apporte |
| *surveille le four*, *… à chaque fois* | à chaque fournée (deux heures au plus) |
| *arrête de surveiller* | il oublie tout |

La machine est celle que tu nommes ou que tu regardes, sinon **la dernière où il a mis les mains** :
*mets le fer brut dans le four et rapporte-moi les lingots quand c'est prêt* fait tout d'une phrase.
Trois machines à la fois, une demi-heure chacune. Un coffre ou un tiroir ne se surveille pas (il n'y
a rien à attendre) ; « surveille la maison » reste l'ordre de garde. « Tu fais quoi ? » dit ce qu'il
surveille. Avec l'IA branchée : `[previens: le four]`, `[releve: le four]`, `[rapporte: le four]`.

### L'élevage (2026-12-05)

Il s'occupe des bêtes comme un joueur : l'objet en main, un clic droit sur chacune, quand il l'a **à
portée de main et qu'il la voit** (par-dessus une barrière, oui ; à travers un mur, non).

| Tu dis | Il fait |
|---|---|
| *nourris les vaches*, *fais se reproduire les moutons*, *nourris 2 couples de cochons*, *occupe-toi des animaux* | **deux par deux** (une bête nourrie seule ne fait pas de petit), avec ce que l'espèce mange : « Je les nourris, deux par deux : Vache x4. », puis « C'est fait : 4 bêtes nourries, les petits arrivent. » |
| *tonds les moutons*, *tonds 2 moutons* | il tond ceux qui ont leur laine, puis ramasse ce qui vient de tomber (pas ce qui traînait déjà) : « C'est fait : 4 tondus. J'ai : Laine blanche x7, Laine gris clair x3. » |
| *trais les vaches*, *trais 2 vaches*, *remplis 2 seaux de lait* | un seau par traite (vaches, champimeuhs, chèvres) : « C'est fait. J'ai : Seau de lait x2. » |
| *ramasse les œufs*, *ramasse ce qui traîne*, *ramasse la laine par terre* | il marche dessus, le plus proche d'abord : « C'est ramassé. J'ai : Œuf x3. » (« Mon sac est plein : il en reste par terre. », « Il en reste par terre, là où je n'arrive pas. ») |

- **Ce qu'il lui faut** (le blé, les carottes, les graines ; des cisailles ; des seaux vides), il le
  prend dans son sac, sinon d'abord dans les coffres autour (« Il me faut des cisailles : je n'en ai
  pas, et il n'y en a pas dans les coffres. »).
- **Les bêtes** sont celles à seize blocs de toi, jamais celles du claim d'un autre. Les règles sont
  celles d'un joueur : une bête qui vient d'avoir un petit ne remange pas avant cinq minutes
  (« Aucune bête n'est prête à faire des petits… »), un mouton tondu attend que sa laine repousse.
  Sans dire lesquelles, « tonds » ne touche que les moutons (tondre un champimeuh en ferait une
  vache).
- **L'enclos** : il entre par le portillon, et **le referme derrière lui même si tu es à quelques
  pas** (une porte, il ne te la ferme pas au nez ; un enclos, lui, ne reste pas ouvert). Une bête
  près de la barrière, il la sert par-dessus, sans entrer. Un enclos **sans portillon** : il leur
  montre à manger par-dessus la barrière et elles viennent à lui, comme on appelle une vache avec du
  blé (des cisailles ou un seau n'attirent personne). Ni chemin ni portée : « Je n'arrive pas
  jusqu'aux bêtes : pas de chemin (un enclos sans portillon ?). »
- **La suite** se dit comme le reste : *mets-les dans le coffre*, *apporte-les-moi*, *mets la laine
  dans le coffre*. Sans nombre, dans un rangement, un mot prend **toutes les sortes** de la chose :
  « la laine » de toutes les couleurs, « les bûches » de tous les bois (mettre comme prendre) ; « le
  fer » reste les lingots, pas le fer brut.
- **Ce qui reste aux autres** : « occupe-toi du champ » est la récolte, « ramasse le fer dans le
  coffre » le coffre ; « ramasse la laine » ou « va chercher du lait » ne sont pour les bêtes que
  s'il y a de la laine par terre ou une vache par ici.
- Avec l'IA branchée : `[nourris: vaches]`, `[tonds: moutons]`, `[trais: 2]`, `[ramasse: oeufs]`.

### Le chantier (2026-12-12)

Demandé le 2026-12-12 (« améliore le coéquipier pour qu'il creuse des zones définies, construit »).
Choix du joueur : **un outil de chantier** pour montrer la zone, **des formes** à bâtir dedans (sol,
murs, remplir, pièce creuse), et **les blocs creusés au coffre, comme le mineur**.

- **L'outil de chantier** (`dohy:outil_chantier` : un bâton, une ficelle et un lingot de fer, sans
  forme ; onglet des machines) : clic droit sur un bloc, puis sur le coin opposé — la zone (64 × 64
  au plus, 32 de haut) **s'affiche en contour** tant que l'outil est dans le sac (un seul coin posé :
  son cube, en jaune) ; clic droit en l'air : **le menu du chantier** ; accroupi + clic droit en
  l'air : la zone s'efface. *Fabrique un outil de chantier* : il le fabrique et te l'apporte.
- **Les coins sont des blocs cliqués** : *creuser* descend à partir d'eux (eux compris), un *sol* les
  remplace, les *murs*, la *pièce* et le *remplissage* se dressent dessus. Deux coins à des hauteurs
  différentes donnent la hauteur (ou la profondeur) ; sinon on la dit (« sur 5 de profondeur »,
  « de 4 de haut », « un mur de 4 ») ou on la règle dans le menu.

| Forme | Dans le chat (après son nom) | Ce qu'il fait |
|---|---|---|
| Creuser | creuse la zone (sur 5 de profondeur), vide le chantier, creuse le trou | Chaque bloc de la zone, du haut vers le bas, au meilleur outil et au temps du jeu (`BotDig`). Le butin dans son sac, puis au coffre le plus proche du chantier quand il se remplit, et à la fin. Sans rien dire, la hauteur des coins (une couche s'ils sont au même niveau). |
| Sol | fais un sol en planches, refais le sol, pose du parquet | Les blocs cliqués, remplacés par le bloc choisi. |
| Murs | fais des murs de 4 de haut en pierre, monte une enceinte | Le tour de la zone, debout sur le sol : 3 de haut sans rien dire, 6 au plus (ce qu'il atteint depuis le sol). Il les monte de l'extérieur : il ne s'enferme pas dedans. |
| Remplir | remplis la zone de terre, comble le trou, bouche le trou | Les vides de la zone (air, herbes, neige, liquides) ; un bloc plein reste tel quel. Les coins cliqués sur le bord d'un trou : chaque colonne, du bord vers le bas, jusqu'au premier bloc plein — le trou se comble, pas la grotte qui passe dessous (32 de profondeur au plus). « De 2 de haut » : un massif sur le sol ; « sur 3 de profondeur » : vers le bas. |
| Pièce creuse | fais une pièce de 4 de haut en briques, construis une cabane | Le sol (les blocs cliqués), les murs et le plafond (4 de haut sans rien dire : 3 pour passer, et le plafond ; 3 à 6), l'intérieur vidé d'abord (une pièce dans une colline se creuse), et une **porte de deux de haut au milieu du mur tourné vers toi**. 3 × 3 au moins. |

- **Le bloc** : celui que tu dis (« en pierre », « de terre », « avec des planches de chêne » : le
  dictionnaire de « apporte-moi », parmi ce qu'il a sous la main, sinon n'importe quel bloc du jeu),
  *avec ça* (celui que tu tiens), celui choisi dans le menu, sinon celui que tu as en main. Un bloc
  simple : ni porte, ni lit, ni grande fleur, ni coffre ou machine. Il le prend **dans son sac, puis
  dans les coffres près du chantier, de lui et de toi** (une course au coffre dès qu'il n'en a plus,
  le plus proche d'abord ; jamais un objet enchanté, renommé ou rare) et **le garde sur lui** (il ne
  part pas au coffre avec le butin). Il en manque : « Il me manque Verre pour finir (encore 40) :
  mets-en dans un coffre près du chantier, je reprends tout seul » (une fois toutes les cinq minutes
  au plus), et il regarde de nouveau toutes les trente secondes. En donnant l'ordre, il dit déjà
  s'il en a assez sous la main.
- **Comme un joueur** : il casse et pose **à portée de main** (4,5 blocs des yeux, comme un joueur),
  **seulement ce qu'il voit** (rien de plein entre ses yeux et le bloc : il ne creuse pas à travers
  un mur, une pièce dans une colline se creuse par sa porte), debout sur un sol sûr. Il pose chaque
  bloc **contre un autre** (un clic droit sur une face, dessous d'abord : une bûche se pose debout,
  une dalle en bas), un bloc tous les quatre ticks au plus, **couche par couche, du bas vers le
  haut** (toute la couche du bas d'abord : un trou se comble à plat, sans poche d'air ni puits
  étroit qu'il ne verrait plus) ; un autre bloc à la place du bon est d'abord cassé. Il ne se tient pas là où un bloc doit aller, ne
  remplace pas le bloc sous ses pieds, et ne casse celui-ci (en creusant) que s'il ne tombe pas de
  plus de trois blocs. Il creuse le haut d'abord, au plus près.
- **Ce qu'il ne touche jamais** : un bloc **qui touche de l'eau ou de la lave** (la règle de
  Baritone, comme le mineur : la zone garde une paroi autour d'une source), un bloc incassable,
  **un coffre ou une machine** (tout bloc qui a un contenu : coffres, fours, machines des mods,
  générateurs de monstres…), un bloc du claim d'un autre, l'étiquette `dohy:teammate_hands_off`, du
  gravier qui retomberait sans fin (douze fois). Une case qu'il n'atteint pas se retente trois fois,
  puis il la laisse. À la fin, il dit ce qu'il a laissé et pourquoi (« J'en ai laissé 4 : contre de
  l'eau ou de la lave (3), un coffre ou une machine (1). »).
- **Une pioche** : la pierre sans pioche ne donne rien — il le dit, va en chercher une au coffre
  (le ravitaillement), ou s'en fabrique une en pierre, et reprend ; il attend sans rien abandonner.
- **Sortir d'un trou** : sans chemin jusqu'au coffre (le fond d'un trou de 4 sans échelle), il en
  sort d'un coup, près du coffre, comme pour rejoindre son poste ; loin de la zone (il t'a rejoint),
  il y revient de même. Rien à sa portée depuis un quart de minute : il se rapproche une fois d'un
  coup de ce qui reste ; deux minutes sans rien pouvoir faire, il laisse le reste et le dit.
- **L'hologramme** : son chantier est recopié sur ton outil (toutes les secondes) — le contour de la
  zone de travail (rouge pour creuser, bleu pour bâtir) et, pour bâtir, chaque bloc encore à poser,
  translucide, dans une coque bleue (rouge : un autre bloc à casser d'abord), à 48 blocs, les 1 500
  plus proches.
- **Le menu du chantier** (vue `dohy:teammate_site` : clic droit en l'air avec l'outil, la carte
  « Chantier » de son menu, `/bot chantier`) : la tête (ZONE, HAUTEUR, BLOC) ; EN COURS (la forme,
  où il en est, **Arrêter** avec confirmation) ; LA ZONE (ses coins, Plus haut, Moins haut — 0 : celle
  des coins —, Effacer) ; LES ORDRES (les cinq formes, chacune avec sa taille et ce qu'elle demande
  dans cette zone, « 72 blocs à poser » ; grisée avec la raison en bulle si elle ne se peut pas,
  « Rien à faire » si tout y est ; un clic : il s'y met) ; LE BLOC À POSER (les plus abondants de son
  sac, des coffres et de ton inventaire ; un clic : le choisir). Sans outil : la recette, et « Gaston
  le fabrique ».
- **La fin** : il range le butin au coffre, dit ce qu'il a fait (« J'ai fini de creuser la zone :
  139 blocs creusés. », « La pièce est prête, la porte de ton côté : 130 blocs posés. ») et revient
  te suivre (la suite de ce que tu lui as demandé reste à faire). *Arrête le chantier* : il laisse
  tout là où il en est. *Tu fais quoi ?* : « Je monte les murs en Pierre : 40 sur 72 blocs. »,
  « J'attends Verre pour finir le chantier (il en faut encore 40). » Le chantier se relit dans le
  monde : après un redémarrage, il reprend où il en est (il le garde en tête, `BotMind.site`).
- **Rien d'autre ne change** : *creuse* seul reste le mineur, *vide le coffre* et *remplis le four de
  charbon* restent les contenants, *fabrique un mur* reste l'artisan (*fais-moi un mur* aussi, tant
  qu'aucune zone n'est montrée), *monte sur le mur* n'est pas un ordre de bâtir.
- **Commande** : `/bot chantier` (le menu), `/bot chantier creuse 5`, `/bot chantier sol planches`,
  `/bot chantier murs 4 pierre`, `/bot chantier remplis terre`, `/bot chantier piece 4 briques`,
  `/bot chantier arrete`, ou une phrase (`/bot chantier creuse la zone sur 3 de profondeur`). Avec
  l'IA branchée : `[chantier: murs 4 pierre]`, `[chantier: arrete]`.

### La nuit (2026-12-03)

- **Il ne t'empêche pas de dormir** : un coéquipier ne compte pas parmi les joueurs qui doivent
  dormir pour passer la nuit (`SleepStatusMixin` le retire du compte, comme les mods qui ignorent
  les faux joueurs de Carpet). Avant, un joueur seul avec son coéquipier n'était qu'un sur deux à
  dormir, et la nuit ne passait plus.
- **Il se couche avec toi** : tu te couches à moins de 48 blocs de lui, il va aussitôt au lit libre le plus
  proche de lui (16 blocs, pas dans le claim d'un autre) et s'y couche comme un joueur (« Bonne
  nuit ! ») ; il se lève avec toi. Pas de lit libre : il reste debout, la nuit passe quand même.
- **Jamais d'insomnie** : son « temps depuis le dernier repos » est remis à zéro chaque minute (la
  statistique que lit l'apparition des phantoms) ; un remplaçant AFK n'attire pas les phantoms à
  son poste.

### Le KO

À zéro point de vie, pas de mort : la ligne de mort habituelle suivie de « (KO) », **dix secondes de
repos** (Régénération, Résistance), et il se relève près de son propriétaire (ou à sa place),
**avec tout son sac**. Trois KO en cinq minutes : il se met à l'abri au point de départ du monde et
y tient sa place. Il ne prend pas les portails ; son propriétaire ne peut pas le blesser, et lui ne
blesse ni son propriétaire, ni ses animaux, ni ses soldats.

### Avec le reste du mod

- **Les claims** : il agit dans ceux de son propriétaire comme lui (casser, poser, ouvrir).
- **Le rapport d'absence** : une section **TON COÉQUIPIER** (monstres vaincus, récoltes, prises,
  objets rangés, KO), reprise dans la phrase du chat ; à la connexion, il dit bonjour et résume.
- **L'accueil** : une carte « Coéquipier » dans « À faire », et une entrée « Coequipier » dans la
  barre latérale (Personnage).
- Le didacticiel, le spawn d'arrivée, le kit de bienvenue, le calendrier de fidélité et le rapport
  d'absence l'ignorent.

### Commandes

`/bot` (ou `/coequipier`) : le menu. `/bot invoquer [nom]`, `/bot suis|reste|tape|peche|garde|recolte`,
`/bot range|mange|sac|ravitaille|golem|xp`, `/bot bucheron|mine`, `/bot chantier [ordre]` (voir « Le chantier »), `/bot apporte <objet>`,
`/bot ouvre|ferme|actionne|sonne|casse|monte|descends`, `/bot va [lieu]` (voir « Ce qui l'entoure »), `/bot parle` (il se tait ou reparle), `/bot nom <nom>`, `/bot skin <pseudo>`
(le skin signé d'un compte Minecraft, cherché hors du fil du serveur ; il se reconnecte avec),
`/bot renvoyer` (il se déconnecte et ne revient pas au démarrage), `/bot rappeler`. Opérateurs :
`/bot liste`, `/bot retirer <nom>`, `/bot creer <nom> <propriétaire>` (depuis la console aussi).
Un `/kick` le renvoie comme `/bot renvoyer` ; l'arrêt du serveur, non.

### Code

- `teammate/BotPlayer` (le joueur : son tick complet, le KO au lieu de la mort, pas de portails),
  `BotConnection` et `BotListener` (une connexion qui se dit ouverte et jette tout, avant la
  vérification des canaux de NeoForge), `BotBrain` (défense, faim, ordres, AFK, KO, parole),
  `BotNavigator` (le zombie pilote et les touches ; sa navigation à lui, `PilotNavigation`, dont
  le `GateEvaluator` fait d'un portillon fermé une porte en bois pour le chemin ; ce qu'il ouvre en
  passant, il le referme), `BotPoint` (ce que son propriétaire regarde : le bloc, le véhicule,
  l'endroit où se tenir), `BotUse` (ouvrir, fermer, appuyer, actionner, sonner, casser : la demande
  comprise, la chose choisie, la course), `BotRide` (monter dans un bateau ou un wagonnet),
  `BotSenses` (ce qu'il voit : autour de lui, le danger, la chose regardée ; pour le chat et pour
  l'IA), `BotSights` (ce qu'il retient de précieux en passant, les questions et les ordres, la course
  qui mine un filon), `BotHands` (ses mains dans un contenant : l'écran du bloc comme un joueur, sinon
  la capacité d'objets ; ce qui est un rangement), `BotStock` (« mets », « prends », « vide » : la
  demande comprise, le contenant désigné, la course, les questions), `BotGoal` (le but d'un ordre :
  un nombre, une durée ; ce qu'il a gagné depuis), `BotWatch` (une machine surveillée : la demande, ce
  qu'il fait quand c'est prêt), `BotHerd` (l'élevage : la demande, les bêtes, la course qui les
  nourrit, les tond, les trait, ramasse ce qui traîne), `BotGear` (le sac), `BotWork` (récolter,
  ranger, où poser les pieds), `BotChests` (les coffres permis autour d'un point, leur contenu, y
  prendre, le couvercle), `BotErrand` (une course hors de l'ordre : des haltes une à une),
  `BotSupply` (le ravitaillement), `BotBed` (se coucher), `BotDig` (casser un bloc au bon outil et
  au bon temps), `BotLumber` (le bûcheron), `BotMiner` (le mineur), `BotGolemBox` (la boîte à golem), `BotFetch` (« apporte-moi »)
  et `BotWords` (la demande en français : le nombre, l'objet), `PlayerBots` (le carnet, la connexion d'après le fichier du joueur,
  les événements), `BotOrders` (`/bot` et le chat), `BotMenu` et `BotBag` (le menu et le sac),
  `BotRecord`, `BotBook`, `BotStats`, `BotOrder`, `AfkAction`, `DoHyTeammates` (le carnet,
  attachement `teammates` de l'Overworld ; l'outil de chantier et son composant `dohy:chantier`).
- Le chantier (2026-12-12) : `SiteTool` (l'objet : les coins, le menu, la copie du chantier en cours),
  `SiteMark` (ce que porte l'outil), `SiteJob` (la forme, la boîte, le bloc, la porte ; ce que doit
  devenir chaque case, le plan d'après les coins), `BotSite` (le chantier qui avance : creuser, poser,
  où se tenir, la course aux coffres, la demande dans le chat, l'ordre), `SiteMenu` (vue
  `dohy:teammate_site`), `client/teammate/SiteRenderer` (le contour et l'hologramme,
  `SubmitCustomGeometryEvent`). `BotOrder.SITE`, `BotMind.site`, `BotGear.keep(bot, …)` (le bloc
  du chantier reste sur lui), `BotBrain.store(…, site)` (sorti d'un coup d'un trou sans chemin),
  `BotSupply` (une pioche pour le chantier). Icône (originale) : `tools/site_tool_assets.py`.
- Mixins : `PlayerListBotMixin` (la connexion du coéquipier substituée dans `placeNewPlayer`),
  `SleepStatusMixin` (il ne compte pas pour passer la nuit),
  `ConnectionAccessor` (son canal en mémoire), `FishingHookAccessor` (le poisson qui mord).
- `ClaimProtection` (le propriétaire ; `allows`, la règle d'un clic droit pour un coffre ouvert sans
  clic), `AbsenceReport`, `AbsenceData` (champ `team`) et
  `AbsenceMenu`, `HubController` et `client/ui/shell/Nav` (la carte et l'entrée de la barre
  latérale), `FarmBot.kindOf` rendu public.
