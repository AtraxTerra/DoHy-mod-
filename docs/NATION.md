# La nation et ses technologies (chapitre 23)

Grosse mise à jour demandée le 2026-11-20 : **des arbres de technologie dans la partie faction**,
divisés en domaines (énergie, industrie, agriculture…) et **bâtis sur NTM NEXT, NTM NEXT: Space et
NTM: Cursed** (Leafia Cursed Addons) ; **la partie pays et la partie faction fusionnent** en une
seule. Ce document prépare le terrain : les choix, l'architecture, l'inventaire des trois mods et
le découpage en lots.

Choix du joueur (2026-11-20) :

| Question | Choix |
|---|---|
| Ce qu'apporte une technologie | **Machines + bonus** : une machine des trois mods ne se pose qu'une fois sa technologie recherchée (le créatif passe, les machines déjà posées restent) ; chaque palier donne aussi un bonus |
| Ce que coûte une recherche | **Laboratoire + énergie** : un laboratoire posé dans tes claims produit des points de recherche en consommant de l'électricité ; s'y ajoutent des pièces NTM et de l'argent |
| L'arbre actuel (Globale, Pillage, Défense, Économie) | **Fondu dans les nouveaux domaines**, progression reprise |
| La fusion pays + faction | **Une seule nation** : un nom, un rang, un seul menu à onglets ; les pays tenus nourrissent la recherche |

## Lots

| Lot | Contenu | État |
|-----|---------|------|
| 23-0 | Préparation : inventaire des trois mods, brouillon des neuf arbres, ce document | fait |
| 23a | Une seule nation : le menu à onglets (territoire, technologies, économie, guerre…), le rang, la façade `Nation` | fait |
| 23b | Le moteur des technologies : domaines en données, état de recherche, écran des arbres ; l'arbre actuel fondu dedans | fait |
| 23c | Le laboratoire de recherche : bloc, énergie (FE, réseaux de NTM NEXT), points de recherche, les pays qui nourrissent la recherche | fait |
| 23d | Les verrous : pose des machines, exemptions, infobulles, encyclopédie | fait |
| 23e | Contenu : Énergie et Industrie (paliers, coûts, bonus) | fait |
| 23f | Contenu : Chimie et Agriculture | fait |
| 23g | Contenu : Nucléaire et Défense | fait |
| 23h | Contenu : Espace | fait |
| 23i | Équilibrage, captures, vérification en jeu | fait |

L'ordre compte : la nation (23a) donne le menu où vivent les technologies ; le moteur (23b) et le
laboratoire (23c) doivent exister avant que le moindre verrou (23d) ne s'active. Les verrous
arrivent avec les premiers domaines complets, pour qu'aucune machine ne soit bloquée sans moyen
de la débloquer.

## Les trois mods (inventaire du 2026-11-20)

| Mod | Version (serveur et client) | Objets | Blocs | Machines retenues |
|---|---|---:|---:|---:|
| NTM NEXT (`hbm`) | 1.0.5 | 3 979 | 1 247 | 445 |
| NTM NEXT: Space (`hbmspace`) | 1.0.2 | 1 087 | 723 | 47 |
| NTM: Cursed (`leafia`, Leafia Cursed Addons) | 1.0.1 | 621 | 469 | 101 |

« Machines retenues » : les blocs fonctionnels, hors minerais, décor, fluides et pièces de
multibloc. La liste est dans `tools/data/ntm_machines.json` (identifiant, mod, nom anglais et nom
français quand le mod en donne un), écrite par `tools/ntm_inventory.py` à partir des jars du
dossier mods (lus comme des archives, rien n'est exécuté) ; à relancer quand un des mods change de
version.

**Les arbres** (`data/tech/<domaine>.json` depuis le lot 23b, le brouillon y est passé) rangent **570 de ces 593 machines**
dans 52 paliers ; les 23 autres restent libres (plantes et graines, ruines et variantes
endommagées, fluides, décor : `data/tech_free.json`). `tools/check_tech_catalogue.py` vérifie que chaque motif nomme une
machine qui existe, qu'aucune n'est rangée deux fois, que les prérequis tiennent, et liste avec
`--orphans` ce qui n'est rangé nulle part.

Ce que chaque mod apporte :

- **NTM NEXT** : presque tout. Énergie de la chaudière à bois au FEnSU, métallurgie (presses,
  fonderie, enclumes à paliers), assembleuses, chimie et pétrole, réacteurs (pile de Chicago,
  ZIRNOX, RBMK, PWR, Watz, fusion, ICF, DFC), tourelles, missiles et bombes, convoyeurs et drones.
- **NTM NEXT: Space** : fusées (bâtiment d'assemblage, pas de tir), stations orbitales et leurs
  propulseurs, sphère de Dyson, atmosphère et terraformation, serre industrielle, panneau solaire,
  foreuse à magma, collecteur de géante gazeuse, cultures (café, menthe, thé, fraise, cire).
- **NTM: Cursed** : réacteurs (PWR de Leafia, LFTR à sels fondus, APR, antimatière AMC),
  turbines modulaires (2×2 à 9×9), éolienne, chaudière haute pression, tuyaux spéciaux, cuve de
  mélange, ascenseurs, balise anti-météores, compléments du DFC.

## Une seule nation (23a)

Aujourd'hui, la faction et la nation vivent côte à côte : `FactionData` (claims, banque, arbre,
homes, ligue), la nation de la carte de la Terre (`EarthNations` : capitale, pays tenus, cible),
la guerre (`WarData`), le marché international, les mines. Le lot 22j a déjà réuni la page ; le
lot 23a fait de la faction **ta nation**, partout :

- **Un nom, un rang.** Le nom de la faction est celui de la nation. Le rang (`NationRank` :
  Faction, Cité, État, Royaume, Empire, Superpuissance) s'affiche partout où l'on voit la faction.
  Sans carte de la Terre, pas de pays : le rang suit le Gouvernement.
- **Un seul menu**, « Ma nation », à onglets :

  | Onglet | Ce qu'on y trouve (écrans actuels) |
  |---|---|
  | Vue d'ensemble | la page de faction |
  | Territoire | claims, capitale, pays à prendre, mines de la Terre |
  | Technologies | les neuf arbres, le laboratoire, la recherche en cours |
  | Économie | banque, coffre de la banque, réserve d'or, marché international |
  | Guerre | la guerre des nations (diplomatie, assauts, riposte) |
  | Events | events de faction |
  | Classement | classement, notation de la semaine |
  | Paramètres | paramètres |

- **Les données** restent où elles sont (pièces jointes du joueur et du monde) : une façade
  `Nation` les réunit derrière une seule API (nom, rang, territoire, trésor, recherche). Pas de
  migration risquée de pièce jointe dans ce lot ; si un champ doit changer de place plus tard, ce
  sera avec une migration (`optionalFieldOf`, valeur par défaut lue de l'ancien endroit).
- **Les pays nourrissent la recherche** (23c) : chaque pays tenu ajoute aux points des
  laboratoires, la capitale aussi.

### Fait (2026-11-21)

- **La façade** `faction/Nation` : nom, rang et titre (« Royaume de Nordheim »), territoire
  (claims, capitale, pays, cible, mines), trésor (banque, coffre, réserve d'or), recherche
  (paliers acquis, en cours, prêts ; le palier du Gouvernement), guerre (conflit, siège, nations
  hostiles). Elle lit les données où elles sont et n'écrit rien : aucune pièce jointe ne change.
- **Le rang sans carte de la Terre** suit le Gouvernement : en attendant ses domaines (23b), deux
  paliers de la branche Globale en font un (la conversion prévue plus bas) — Cité au palier 4,
  État au 6, Royaume au 8, Empire au 10, Superpuissance au 12. Sur la carte, rien ne change : les
  pays font le rang.
- **Le menu « Ma nation »**, huit onglets sur les écrans existants (le lot 24b en ajoute un neuvième, Entreprises, voir `docs/ORGANISATIONS.md`), dont les identifiants ne
  changent pas (les fiches de l'encyclopédie se découvrent comme avant) :

  | Onglet | Écran | Ses pages de détail (l'onglet reste allumé) |
  |---|---|---|
  | Vue d'ensemble | `faction` : identité et rang, territoire, banque, ligue, puis ce qui attend (technologies, guerre, events, home, bases ennemies, réserve, marché, notation) | — |
  | Territoire | `faction_claims` : tes terres (capitale, pays, cible, pays à prendre, mines), ici, tes claims | `faction_nations`, `faction_mines` |
  | Technologies | `faction_tree` (l'arbre actuel, jusqu'au lot 23b) | `faction_branch` |
  | Économie | `faction_bank` : déposer, retirer, trésor (réserve d'or, marché international, mines), coffre, historique | `faction_reserve`, `faction_world_market` |
  | Guerre | `guerre` : la guerre des nations, et le pillage (bases ennemies) | `faction_enemy_bases` |
  | Events | `faction_events` | — |
  | Classement | `faction_ranking` : ligues, semaine, notation | `faction_notation` |
  | Paramètres | `faction_settings` | — |

  L'hexagone d'une page de détail revient à son onglet ; celui d'un onglet, à la vue d'ensemble.
  Depuis le lot 24a (`docs/ORGANISATIONS.md`), les onglets Paramètres et Guerre laissent leur
  place à **Organisation** (régime, cadres, paramètres) et **Diplomatie** (traités, guerre,
  pillage) ; les paramètres, la guerre et les bases ennemies y deviennent des pages de détail.
- **Le nom et le rang partout** : la pastille du HUD montre le rang (la ligue passe sur la ligne
  du dessous), la liste des joueurs écrit « Royaume · Nordheim », le menu principal, la barre
  latérale (« Ma nation »), l'inventaire, `/f info` (titre, rang et ce qui donne le suivant) ;
  `/nation` ouvre le même menu que `/f` ; le préfixe des messages devient `[Nation]`.
- **Le vocabulaire** : « banque de faction » devient « banque nationale », « ta faction »
  « ta nation » (messages, écrans, encyclopédie, infobulles de la balise de concession, touche G
  « Ma nation (menu) »). Restent « events de faction » (le nom des events de Paladium), le
  concours Trixium et les succès de Paladium, et l'arbre de faction jusqu'au lot 23b.

## Les arbres de technologie (23b)

**Neuf domaines**, de cinq ou six paliers. Un palier **déverrouille la pose de ses machines** et
donne **ses bonus** ; il demande le palier d'avant et parfois un palier d'un autre domaine (on ne
raffine pas sans électricité, on ne lance pas de fusée sans chimie). **Le palier I de chaque
domaine est acquis d'office** — sauf l'Espace — pour que rien de ce qu'on fait au début ne se
bloque.

| Domaine | Vient de | Paliers (brouillon) |
|---|---|---|
| Gouvernement | Globale | Fondation · Administration · Symboles · État · Centralisation · Superpuissance |
| Économie | Économie | Trésor · Stockage · Commerce · Concessions · Bourse · Hégémonie |
| Énergie | — | Combustion · Vapeur · Carburants · Réseau et renouvelables · Grandes turbines · Stockage massif |
| Industrie | — | Atelier · Fonderie · Électromécanique · Production de masse · Laser et calcul · Forge à plasma |
| Chimie | — | Fluides · Pétrole · Raffinage · Pétrochimie · Chimie lourde |
| Agriculture | — | Cultures · Mécanisation · Agro-industrie · Génétique · Serres industrielles |
| Nucléaire | — | Radioprotection · Premiers réacteurs · RBMK · Eau pressurisée · Réacteurs avancés · Fusion et antimatière |
| Défense | Défense, Pillage | Fortifications · Tourelles légères · Artillerie · Missiles · Armes nucléaires · Armes exotiques |
| Espace | — | Communications · Lanceurs · Fusées · Stations orbitales · Colonisation · Ingénierie stellaire |

Quelques jalons, pour lire l'arbre (le détail est dans le brouillon) :

- **Énergie** : chaudière à bois, moteur Stirling, chaudière et machine à vapeur, câbles (I) ;
  Stirling lourd, condenseur, transformateur, pylônes de bois (II) ; diesel, turbine à gaz à
  cycle combiné, chaudière et turbine industrielles, tour auxiliaire (III) ; tour solaire,
  géothermie, éolienne de Cursed, pylônes d'acier (IV) ; turbine Léviathan, turbines modulaires de
  Cursed, tour de refroidissement (V) ; FEnSU (VI).
- **Industrie** : presse, fours, haut fourneau et acier (I) ; fonderie complète, assembleuse,
  broyeur (II) ; soudeuse, soudeuse à l'arc, four à arc, centrifugeuse, convoyeurs (III) ; usine
  d'assemblage, assembleuse de précision, grande foreuse, drones, réseau pneumatique (IV) ; laser
  minier, supercalculateur (V) ; forge à plasma, annihilateur (VI). Les enclumes de NTM suivent :
  fer, plomb et acier (I), saturnite et bronze au bismuth (V), schrabidate et dineutronium (VI) ;
  celle en desh est à la Chimie III (le desh vient du raffinage), celles de ferro-uranium et de
  bronze à l'arsenic au Nucléaire III.
  Depuis le lot 23e, cet ordre est celui de la fabrication de NTM (voir plus bas).
- **Chimie** : tuyaux, vannes et pompes à vapeur (I) ; derrick, usine chimique, mélangeur,
  réservoir (II) ; raffinerie, tour de fractionnement, craquage, chevalet de pompage,
  électrolyseur (III) ; distillation sous vide, cokéfaction, four à pyrolyse (IV) ; fracturation,
  usine chimique lourde, alkylation et distillation cryogénique de Space (V).
- **Agriculture** : les machines agricoles de DoHy entrent dans l'arbre avec celles de NTM et de
  Space : abreuvoir (I) ; batteuse, scierie, tracteur, silo (II) ; moulin, machine à pain,
  biogénérateur, laiterie de Space (III) ; machine à OGM, bots de farming (IV) ; baie
  hydroponique de Space (V). Le film d'algues de Space est à l'Espace V depuis le lot 23f.
- **Nucléaire** : compteur Geiger, décontamination, pile de Chicago (I) ; réacteur de recherche,
  RTG, réservoirs (II) ; RBMK, ZIRNOX, centrifugeuse à gaz (III) ; PWR de NTM et de Cursed,
  PUREX, SILEX (IV) ; Watz, LFTR, APR, cyclotron, accélérateur de particules (V) ; fusion, ICF,
  DFC, antimatière (VI).
- **Défense** : explosifs simples, mines, portes blindées (I) ; tourelles légères, sirène (II) ;
  autocanon, lance-roquettes, mitrailleuse, radar, presse à munitions (III) ; pas de tir de
  missiles, radar lourd, artillerie (IV) ; bombes nucléaires, mine Fat Man, champ de force,
  tourelle MASER (V) ; F.L.E.I.J.A., bombe au balefire, bombe à antimatière de Space (VI).
- **Espace** : récepteur satellite (I) ; pas de tir Soyouz et liaisons satellites (II) ;
  bâtiment d'assemblage des fusées, pas de tir de Space (III) ; stations orbitales, propulseurs et
  orrery (IV) ; atmosphère, foreuse à magma, collecteur de géante gazeuse, film d'algues (V) ;
  sphère de Dyson, éditeur d'atmosphère, téléporteur (VI).

**Les bonus** agissent sur les systèmes de DoHy — les machines de NTM elles-mêmes ne sont pas
modifiées (aucune injection dans leur code) :

| Domaine | Bonus (brouillon) |
|---|---|
| Gouvernement | claims, F homes et leur délai, blason, MOTD (repris de la Globale) ; nombre de laboratoires ; recherches menées à la fois |
| Économie | réserve d'or (reprise de l'Économie) ; taxe du marché international ; revenus des mines de la Terre |
| Énergie | énergie consommée par les laboratoires et les machines de DoHy |
| Industrie | argent du Mineur ; minerais des mines de la Terre ; cases du coffre de la banque ; vitesse de recherche |
| Chimie | champs de pétrole et de gaz de la Terre |
| Agriculture | vitesse des machines agricoles de DoHy ; XP et argent du Fermier |
| Nucléaire | butin des largages nucléaires ; vitesse de recherche |
| Défense | claims, réduction des dégâts en event, objets de pillage (repris de la Défense et du Pillage) ; vie des soldats des assauts des nations |
| Espace | vitesse de recherche |

**L'écran** (onglet Technologies) : les neuf domaines en cartes (palier atteint, recherche en
cours) ; un domaine ouvre ses paliers, chacun avec ses machines (icônes), ses bonus, son coût et
ses prérequis, et « Rechercher » quand tout est réuni. Les données vivent dans
`data/dohy/tech/<domaine>.json` (le brouillon y passera), rechargées par `/dohy reload` comme les
métiers.

### Fait (2026-11-23)

- **Les données** : un fichier par domaine, `data/tech/<domaine>.json` (dans le jar :
  `data/dohy/tech/`), et les machines laissées libres dans `data/tech_free.json`. Chaque palier
  porte son nom, ses prérequis, ses motifs de machines (`unlocks`, `*` accepté) et la liste de ces
  machines une par une avec un nom (affiché quand le mod manque), ses bonus typés (`type`, `value`,
  `label`), puis soit son coût de recherche (`cost` : argent, heures, pièces de NTM), soit les
  étapes de l'ancien arbre qui le font (`legacy` : « global:3 »). `TechConfig` les charge au
  démarrage et à `/dohy reload`. `tools/check_tech_catalogue.py` (CI) lit désormais ces fichiers :
  machines connues et rangées une seule fois, liste des machines conforme aux motifs, prérequis
  existants et sans boucle, chaque ancienne étape reprise une fois et dans l'ordre (rien ne se
  perd), un coût pour chaque palier à rechercher, des bonus connus, aucun accent.
- **Les coûts, en attendant le laboratoire** (23c, qui remplace les durées par des points) : II 25 000 $ + 32 plaques d'acier + 16 bobines
  de cuivre, 6 h ; III 100 000 $ + 16 circuits intégrés + 16 condensateurs, 12 h ; IV 500 000 $ +
  16 circuits militaires + 32 micropuces, 24 h ; V 2 000 000 $ + 8 circuits polyvalents + 8 unités
  de contrôle, 48 h ; VI 10 000 000 $ + 4 processeurs quantiques + 4 horloges atomiques, 72 h.
  L'Espace, qui part de zéro, paie chaque palier au niveau du suivant (son VI : 20 000 000 $, 8 + 8
  pièces, 96 h). Les pièces viennent de l'inventaire ; un objet d'un mod absent ne se demande pas ;
  le créatif ne fournit rien. Les points du laboratoire remplaceront la durée.
- **Le moteur** (`faction/tech/Tech`) : l'état de recherche est dans la nation (`FactionData`, un
  champ `tech` facultatif : paliers des domaines nouveaux, fin des recherches en cours) ; aucune
  pièce jointe ne change de forme, une nation d'avant le lot se lit telle quelle.
  - Domaines nouveaux : le palier I d'office (sauf l'Espace), puis la recherche palier par palier —
    le palier d'avant, les prérequis des autres domaines, l'argent, les pièces, la durée. **Une
    recherche à la fois**, deux au Gouvernement IV, trois au VI. Le temps court hors ligne ; la
    recherche s'achève à la reconnexion.
  - Domaines repris : un palier est acquis quand toutes ses étapes de l'ancien arbre le sont **et**
    que ses prérequis tiennent (la Défense III demande l'Industrie III). Les étapes, elles, gardent
    exactement leur coût, leurs conditions, leur durée, leurs récompenses et leur amélioration
    propre à chaque ancienne branche : l'ancien arbre (`FactionTree`) tourne tel quel, aucune étape
    nouvelle n'est bloquée. Les machines du palier I d'un domaine repris sont libres d'office.
  - Le Gouvernement donne le rang sans carte de la Terre, les entreprises (4 + 2 par palier) et
    les cadres (3 + 1 par palier) : ses paliers sont ceux de la Globale divisée par deux, comme
    au lot 23a, aucun chiffre ne bouge.
  - Un palier gagné, recherché ou par ses étapes, s'annonce dans le chat avec ses bonus et ses
    machines.
- **Les bonus** (`TechPerks`) : dans un domaine, un palier plus haut remplace le bonus du même type ;
  d'un domaine à l'autre, ils s'additionnent. **En service dès ce lot** : les recherches en
  parallèle (Gouvernement), la vitesse de recherche (Industrie V, Nucléaire IV et VI, Espace III et
  VI : la durée est divisée d'autant), la taxe du marché international (Économie III -1 point,
  V -2 points, même plancher de 2 % que les traités), l'argent des mines de la Terre (Économie IV
  +10 %, VI +20 %), les champs de pétrole et de gaz (Chimie II +10 %, IV +20 %), les minerais des
  mines (Industrie III +10 %, la fraction tirée au sort). Les autres attendent leur lot et la bulle
  le dit : laboratoires, apport des pays et énergie des laboratoires (23c), énergie des machines,
  argent du Mineur et coffre de la banque (23e), Fermier et machines agricoles (23f), largages
  nucléaires et soldats des assauts (23g).
- **Les écrans**, mêmes identifiants (`faction_tree`, `faction_branch`) : les neuf domaines en
  cartes (palier atteint, recherche en cours, « ! » quand une recherche ou une étape peut partir),
  les recherches et étapes en cours, puis ce qui est acquis — les récompenses de l'ancien arbre
  (claims, homes, raids, réserve d'or, objets), la recherche (à la fois, vitesse), la liste des
  bonus. Un domaine ouvre ses paliers : machines, bonus, prérequis ✔/✘, coût avec ce que tu as sur
  toi, durée, « Rechercher » (avec confirmation) quand tout est réuni ; un clic droit montre les
  machines d'un palier en tuiles (leur objet si le mod est là). Un domaine repris montre en plus
  ses étapes de l'ancien arbre, comme l'ancienne branche les montrait, avec « Améliorer ». Si les
  données manquent, l'écran retombe sur l'ancien arbre à quatre branches.
- **Les commandes** : `/f techno` (et toujours `/f arbre`), `/f techno voir <domaine>` ; pour les
  opérateurs `/f techno finir` et `/f techno palier <domaine> <n>` (un domaine repris fixe ses
  anciennes branches), `/f arbre finir` et `/f arbre palier` restent.
- **Les textes** : « Technologies » partout où l'on disait « arbre de technologie » (fiche de
  l'encyclopédie, messages de verrou des objets de PalaMod, blason, homes, claims) ; une étape de
  l'ancien arbre s'appelle « étape » (« étape Globale 5 »), un palier de domaine « palier ».
- **Pas encore** : le laboratoire et ses points (23c), les verrous de pose (23d) — aucune machine
  n'est bloquée par ce lot.

## Ce que coûte une recherche (23c)

**Le laboratoire de recherche** est un bloc de DoHy, posé dans un claim. Il consomme de
l'électricité et produit des **points de recherche** pour toute la nation ; le Gouvernement en
permet un, deux puis trois.

- **L'énergie** : le laboratoire prend de l'énergie NeoForge (FE), comme les machines agricoles de
  DoHy. NTM NEXT relie ses réseaux à ces blocs par son pont d'énergie (`EnergyConversion`,
  `feFromHe` / `heFromFe`, les points « étrangers » de ses réseaux) : un câble de NTM branché au
  laboratoire doit l'alimenter. **À vérifier en jeu au lot 23c** ; à défaut, un convertisseur.
- **Les pays** : chaque pays tenu ajoute aux points des laboratoires, la capitale aussi (taux et
  plafond au lot d'équilibrage).
- **Le coût d'un palier** : des points, des pièces de NTM (livrées au laboratoire) et de l'argent
  de la banque de faction. Ordres de grandeur (tranchés au lot 23i : ils restent) :

  | Palier | Points | Pièces de NTM (exemple) | Argent |
  |---|---:|---|---:|
  | I | acquis d'office | — | — |
  | II | 1 500 | plaques d'acier, bobines de cuivre | 25 000 $ |
  | III | 6 000 | circuits intégrés, condensateurs | 100 000 $ |
  | IV | 20 000 | circuits militaires, micropuces | 500 000 $ |
  | V | 60 000 | circuits polyvalents, unités de contrôle | 2 000 000 $ |
  | VI | 180 000 | processeurs quantiques, horloges atomiques | 10 000 000 $ |

- **Une recherche à la fois**, puis deux et trois avec le Gouvernement.

### Fait (2026-11-23)

- **Le bloc** `dohy:research_lab` (« Laboratoire de recherche ») : une paillasse blanche à bandeau
  cyan, un plan de travail d'époxy, une cuve de verre où bouillonne un liquide, un écran sur pied et
  deux fioles (modèle 3D, dessin original, `tools/research_lab_assets.py`). En marche, le liquide
  s'éclaircit, l'écran trace une courbe, le voyant passe au vert et le bloc éclaire (9). Il se
  fabrique à l'établi sans pièce de NTM (4 lingots de fer, verre, 2 redstone, bibliothèque,
  comparateur) : il doit pouvoir se poser dès le premier jour.
- **La pose** : dans un claim de sa nation, dans la limite du Gouvernement (1, 2 au III, 3 au V) ;
  le créatif passe outre le claim et la limite. La nation tient la liste de ses laboratoires
  (`FactionData`, champ `tech.labs`) ; un laboratoire disparu d'un chunk chargé en sort, un
  laboratoire sans place s'inscrit tout seul quand il y en a, un laboratoire en surnombre attend.
- **L'énergie** : la capacité d'énergie de NeoForge, en réception, sur toutes ses faces (le même
  branchement que le serveur de trading) : un câble de NTM NEXT l'alimente (5 HE = 1 FE), le
  biogénérateur de DoHy aussi. 20 FE par tick en marche (100 HE, un générateur à bois de NTM), moins
  10, 15 puis 25 % avec l'Énergie II, IV et VI ; réserve de 100 000 FE. **À défaut**, un clic droit
  avec du combustible (charbon, bois, seau de lave) : il prend la pile, jusqu'à 64 charbons, et
  tourne à mi-régime (10 FE par tick de combustion).
- **Les points** : 3 600 par heure de marche et par laboratoire, multipliés par la vitesse de
  recherche (Industrie, Nucléaire, Espace) et par l'apport des pays : 5 % par pays tenu, 10 % la
  capitale, 100 % au plus, +10 % au Gouvernement V. Le laboratoire garde ses points et les verse aux
  recherches chaque seconde, à parts égales, quand son propriétaire est connecté (la nation vit sur
  le joueur) ; sans recherche, il en garde une heure, puis s'arrête. Il ne tourne que dans un chunk
  chargé, comme toute machine.
- **Les coûts** : les durées du lot 23b deviennent des points — II 1 500, III 6 000, IV 20 000,
  V 60 000, VI 180 000 (l'Espace, un cran plus haut : son VI 360 000). L'argent et les pièces
  restent payés au lancement. Il faut au moins un laboratoire pour lancer une recherche. Une
  recherche lancée au lot 23b garde, en points, la part de son temps déjà écoulée.
- **Les écrans** : l'écran du laboratoire (état, énergie, combustible, production et son détail,
  réserve, recherches en cours avec leur temps estimé, laboratoires de la nation) ; dans
  Technologies, les points par heure de la nation, la carte « Laboratoires », les recherches en
  points (« 840 / 1 500 points · ~ 11 min à ce rythme »), le coût de chaque palier en points.
- **Les bonus** du Gouvernement (laboratoires, apport des pays) et de l'Énergie (laboratoires plus
  sobres) sont en service.
- **Les commandes** : `/f techno points <n>` (opérateurs) verse des points aux recherches en cours.
- ~~**Pas fait** : les pièces de NTM se prennent toujours sur le joueur au lancement, pas dans le
  laboratoire~~ : fait au lot 23i, elles se livrent aussi au laboratoire.

## Les verrous (23d)

- **La pose** d'une machine d'un palier non acquis est refusée, avec le palier qui la débloque
  (« Technologie requise : Énergie II, Vapeur »). Le **créatif** passe, comme pour les verrous de
  métier (le contrôle de la CI s'y appliquera aussi).
- **Les machines déjà posées** continuent de tourner : seul un nouveau placement est verrouillé.
  Une machine déjà posée qu'on casse et qu'on repose demande sa technologie.
- **Sans faction**, seuls les paliers d'office.
- **L'infobulle** de chaque machine verrouillée dit son domaine et son palier (l'état de recherche
  est envoyé au client).
- Le moteur reprend celui des verrous de métier (`JobGate`) : un index par identifiant et des
  motifs, reconstruit à chaque rechargement.
- Pas de verrou sur les recettes : la fabrication passe par les machines de NTM (assembleuses,
  modèles), hors de portée ; le verrou de pose suffit.

### Fait (2026-11-23)

- **Le moteur** (`faction/tech/TechGate`) : un index par identifiant, bâti depuis les motifs des
  paliers résolus contre les registres de blocs et d'objets (espace de noms par espace de noms),
  sans les machines laissées libres ; reconstruit quand les données changent (`/dohy reload`).
  Les 570 machines rangées de NTM NEXT, Space et Cursed, et les machines agricoles de DoHy.
- **La pose** (`TechGateEvents`) : la pose d'une machine d'un palier non acquis est annulée (l'objet
  reste dans la main) avec « Technologie requise : Énergie II · Vapeur. Recherche-la dans /f
  techno. » — ou « Il te faut d'abord une nation » ; une fois toutes les deux secondes au plus. Les
  machines de NTM en plusieurs blocs sont couvertes : NeoForge note tout ce que pose l'objet et
  l'annulation remet tout en place. Un objet qui pose une machine sans être un bloc (le tracteur,
  le bot de farming) est verrouillé à l'usage. La télécommande des bots n'est pas une machine :
  elle sort de l'arbre, pour ne pas bloquer les bots déjà posés.
- **Les exemptions** : le créatif passe ; `tools/check_job_gates.py` vérifie désormais aussi que
  chaque gestionnaire des verrous de technologie appelle `exempt()`, et que `TechGate.allows` dit
  toujours la vérité. Sans nation, seuls les paliers d'office. Les machines déjà posées
  continuent de tourner et leur écran s'ouvre ; pas de verrou sur les recettes.
- **L'infobulle** : le serveur envoie au client les paliers, leurs motifs et ceux que la nation a
  (`TechSync`, seulement quand quelque chose change) ; chaque machine de l'arbre porte
  « Technologie : Énergie II · Vapeur », en vert si la nation l'a, en rouge avec « Pose
  verrouillée : à rechercher (/f techno) » sinon.
- **L'encyclopédie** : la fiche « Technologies » dit les verrous de pose.
- **Tranché** : les machines agricoles de DoHy entrent dans l'arbre Agriculture comme le prévoyait
  le brouillon (silo, pompe, tracteur au II ; moulin, machine à pain, biogénérateur au III ; machine
  à OGM, bot de farming au IV) ; l'abreuvoir et la mangeoire restent d'office.

## Énergie et Industrie (23e)

Le brouillon rangeait les machines par thème ; il fallait qu'elles se **fabriquent dans l'ordre** :
qu'un palier demande des pièces qu'on sait faire avant de le rechercher, et que ses machines se
fabriquent une fois qu'on l'a. Le brouillon ne le permettait pas : les chaudières, les moteurs et
les câbles blindés de l'Énergie I, d'office, demandaient l'enclume d'acier de l'Industrie II ;
l'acier lui-même sortait du haut fourneau de l'Industrie II ; le broyeur de l'Industrie I sortait
de l'assembleuse du III ; le coût de l'Industrie III (des circuits intégrés) et celui du IV (des
circuits militaires) demandaient les machines que ces paliers donnent.

### Fait (2026-11-23)

- **L'outil** `tools/tech_crafting.py` lit les recettes et les tags de NTM NEXT, Space et Cursed
  (13 458 recettes, lues comme des archives, rien n'est exécuté) et se place, pour chaque palier,
  dans l'état où on le recherche (le palier d'avant, les prérequis et les leurs, les paliers
  d'office) : le coût doit s'y fabriquer, puis les machines une fois le palier acquis. Une recette
  se fait si sa machine est posable et fabricable (assembleuse, soudeuse, enclume du bon niveau…),
  si chaque case a un ingrédient fabricable, et si ses **fluides** coulent (puits et chevalets
  pour le pétrole et le gaz, chaudières pour la vapeur et le pétrole chaud, prise d'air). Ce que le
  code de NTM fabrique sans recette attend sa machine (plaques, fils épais et pièces coulés par la
  fonderie, pastilles des réacteurs) ; ce qui ne pousse que sur une autre planète (le caoutchouc de
  Tekto) attend l'Espace III ; les recettes de démontage ne comptent pas. Le jar n'est pas dans le
  dépôt : il se lance à la main, comme `tools/ntm_inventory.py`.
- **Énergie et Industrie : 0 problème** (74 avec le brouillon). Tous domaines : 117 au lieu de 280 ;
  les autres se règlent avec leur lot (23f à 23h).

| Palier | Énergie | Industrie |
|---|---|---|
| I (d'office) | chaudière à bois, foyer, four, Stirling, chaudière, machine à vapeur, câbles (sans la jauge ni la diode) | presse, fours, **haut fourneau**, enclumes de fer, de plomb **et d'acier** |
| II | Stirling lourd, condenseur, transformateur, pylônes de bois — **demande l'Industrie II** (plaques coulées) | fonderie, four combiné, **assembleuse**, **broyeur** |
| III | diesel, moteur à combustion, brûleur, turbofan, turbine à gaz, cheminées, condenseur électrique, **chaudière et turbine industrielles, tour auxiliaire, échangeur, jauge, diode** — **demande la Chimie III et l'Industrie III** | soudeuse, soudeuse à l'arc, four à arc, enclume en desh… — **demande l'Énergie II et la Chimie II** (béton, desh) ; coût : **16 tubes à vide** et 16 condensateurs |
| IV | renouvelables, pylônes d'acier | assemblage de masse, drones, pneumatique — **demande la Chimie III** (caoutchouc) |
| V | Léviathan, turbines modulaires, **tour de refroidissement** ; coût : **16 bobines d'alliage avancé** et 8 unités de contrôle | laser, supercalculateur — **demande l'Énergie IV et la Chimie IV** (plastique dur, solvant) |
| VI | FEnSU — **demande l'Industrie VI** (forge à plasma) | forge à plasma, **enclume de schrabidate**… |

- **La Chimie II demande l'Industrie II** : l'usine chimique sort de l'assembleuse. C'est le seul
  palier d'un autre domaine qui bouge dans ce lot.
- **Les bonus en service** (`TechPerks`, la bulle ne dit plus « lot 23e ») :
  - **Énergie III et V** : le moulin, la machine à pain et le serveur de trading consomment 10 puis
    15 % d'énergie en moins. La machine lit chaque seconde la nation de celui qui l'a posée, et garde
    le chiffre quand il n'est pas là ; ses écrans montrent le coût réel (« 90 FE »). Le laboratoire
    garde son propre bonus (Énergie II, IV, VI).
  - **Industrie II et VI** : +5 puis +10 % d'argent de Mineur, à chaque niveau et à chaque prime,
    en plus des renaissances ; la fiche du métier montre les montants bonus compris.
  - **Industrie IV** : le coffre de la banque passe de 54 à 81 cases (`FactionVault.capacity`). Une
    nation qui perd le palier garde ce qui dépasse ; seules les nouvelles piles attendent.
- **L'encyclopédie** : la fiche « Technologies » dit les bonus et l'ordre de NTM ; les fiches du
  Mineur, du trading et des mines disent ce qui change pour elles.

## Chimie et Agriculture (23f)

Même méthode qu'au lot 23e, avec le même outil (`tools/tech_crafting.py`) : 24 problèmes dans ces
deux domaines avec les données du 23e (la vanne à compteur de la Chimie I demandait des micropuces,
le réservoir l'assembleuse, le drain des plaques coulées ; le chevalet de pompage et
l'électrolyseur de la Chimie II du desh et du caoutchouc ; la tour de fractionnement et le
cristalliseur de la Chimie III des plaques soudées ; les coûts de l'Agriculture III à V des
circuits qu'on ne savait pas encore faire).

### Fait (2026-11-23)

- **Chimie et Agriculture : 0 problème** ; tous domaines : 94 (118 avec les données du 23e).
  L'outil reconnaît désormais aussi ce que seuls des blocs d'autres planètes donnent (leur table
  de butin) : la feuille de sel des plantes de Laythe.

| Palier | Chimie | Agriculture |
|---|---|---|
| I (d'office) | tuyaux, vannes, interrupteur, pompe, barils, pompe à vapeur, prise d'air, conduits (sans la jauge) | abreuvoir, distributeur d'eau |
| II | derrick, conduite, torchère, mélangeur, usine chimique, **réservoir, drain** — demande l'Industrie II | batteuse, scierie, tracteur, silo, pompe à carburant |
| III | raffinerie, fractionnement, craquage, solidificateur, liquéfacteur, compresseurs, cristalliseur, **chevalet de pompage, électrolyseur, vanne à compteur, pompe électrique, jauge** — **demande l'Énergie II et l'Industrie III** (plaques soudées) | moulin, machine à pain, biogénérateur, laiterie, micro-ondes ; coût : **16 moteurs** et 16 condensateurs |
| IV | distillation sous vide, cokéfaction, hydrotraitement, reformage, grand réservoir, Orbus, baril en alliage Tc, Cursed, **four à pyrolyse** | machine à OGM, bots de farming |
| V | fracturation, usine chimique lourde, alkylation, distillation cryogénique, deutérium | baie hydroponique ; coût : **16 moteurs en desh** et 8 unités de contrôle |

- **Le film d'algues** demande la feuille de sel, qui ne pousse que sur Laythe : il passe de
  l'Agriculture V à l'Espace V (Colonisation), qui demande déjà l'Agriculture V.
- **Les bonus en service** :
  - **Agriculture II** : +5 % d'XP de Fermier, avec les autres bonus d'XP (améliorations,
    amulettes, grade, renaissances).
  - **Agriculture IV** : +10 % d'argent de Fermier, niveaux et primes, comme le Mineur au 23e.
  - **Agriculture III et V** : machines agricoles 10 puis 20 % plus rapides — le moulin (une
    farine en 9 puis 8 ticks au lieu de 10) et la machine à pain (36 puis 33 au lieu de 40) en
    automate, selon la nation du propriétaire ; le tracteur, selon celle du conducteur ; les bots de
    farming (vitesse, et pause entre deux récoltes), selon celle du propriétaire, gardée dans le
    bot quand il n'est pas là.
  - La Chimie garde ses bonus (champs de pétrole et de gaz, déjà en service depuis le 23b).
- **L'encyclopédie** : la fiche « Technologies » (bonus, ordre de la Chimie, film d'algues), le
  Fermier, le moulin et la machine à pain, le tracteur, les bots.

## Nucléaire et Défense (23g)

Même outil, même méthode : 58 problèmes dans ces deux domaines et à l'Industrie IV avec les
données du 23f. Le nucléaire de NTM vient tard : la ZIRNOX et la centrifugeuse à gaz demandent du
caoutchouc et du béton, les commandes automatiques du RBMK des circuits militaires. Et la fusion
demandait la forge à plasma de l'Industrie VI, qui demandait elle-même la fusion : une boucle.

### Fait (2026-11-23)

- **L'outil** suit désormais les alliages du creuset par leurs matières (ferro-uranium : acier et
  uranium 238), le métal des pièces coulées (une plaque coulée d'acier demande de l'acier), et ce
  qu'un minerai donne quand on le casse (l'alexandrite). Et **un palier d'office ne verrouille
  rien** : il peut garder une machine que seul un autre domaine fait fabriquer — elle se pose dès
  qu'on sait la faire ; `--details` les liste. Seule une machine qui attend un palier plus haut du
  même domaine y est une faute.
- **Nucléaire, Défense et Industrie IV : 0 problème** ; tous domaines : 12 (75 avec les données du
  23f) — l'Espace (lot 23h) et deux stockages de l'Économie.

| Palier | Nucléaire | Défense |
|---|---|---|
| I (d'office) | Geiger, décontamination, absorbeur, pile de Chicago, fût de stockage | pointes, portes blindées, mines, explosifs (sans la mine Fat Man) |
| II | petit réacteur, RTG, réservoirs, absorbeur rouge, contrôleur | tourelles légères, sirène, projecteurs — **demande l'Industrie III** |
| III | RBMK, **ZIRNOX, centrifugeuse à gaz, générateur à radiations, enclumes de ferro-uranium et de bronze à l'arsenic** — **demande aussi la Chimie III** | tourelles lourdes, **mitrailleuse Tchekhov**, radar, presse à munitions — **demande l'Industrie III et la Chimie III** |
| IV | PWR, LWR, PUREX, SILEX, **baril vitrifié** | missiles, **projecteur halogène** — **demande la Chimie IV** |
| V | Watz, MSR, APR, cyclotron, accélérateur, **chauffage RT** — **demande la Chimie IV et l'Industrie V** | bombes nucléaires, **mine Fat Man, bombe à fission** — **demande le Nucléaire IV et la Chimie IV** |
| VI | fusion, ICF (**avec sa presse**), DFC, antimatière — **demande l'Énergie V et l'Industrie VI** | armes exotiques |

- **La forge à plasma avant la fusion** : l'Industrie VI demande le Nucléaire V (plus le VI) ; le
  Nucléaire VI demande l'Industrie VI. L'Énergie VI (FEnSU, qui demande l'uranium 238m2 du cœur
  DFC) demande le Nucléaire VI.
- **Les paliers de la Défense** restent ceux de l'ancien arbre : les nouveaux prérequis ne touchent
  que les machines et les bonus du domaine, jamais les récompenses des anciennes étapes.
- **Les bonus en service** — tous ceux de l'arbre le sont désormais :
  - **Nucléaire II** : une pile de plus dans un largage nucléaire, pour le premier qui l'ouvre si sa
    nation a le palier (tirée comme les autres, dans les cases vides ; un message le dit).
  - **Défense III et V** : les soldats des assauts des nations contre ta nation ont 5 puis 10 % de
    vie en moins (lu au début du siège, annoncé au camp).
- **L'encyclopédie** : la fiche « Technologies » (bonus, ordre de NTM, paliers d'office), la
  guerre (l'assaut), les zones irradiées (les largages).
- **Pour le lot 23i** : les deux stockages de masse de l'Économie IV et V demandent du desh et des
  circuits ; l'Économie, domaine repris, ne peut pas recevoir de prérequis sans retarder ses bonus
  d'anciennes étapes — ils changeront plutôt de domaine (fait au lot 23h : Industrie IV).

## Espace (23h)

Le dernier domaine. Ses problèmes étaient peu nombreux (les liaisons satellites demandaient des
circuits d'après les lanceurs, l'orrery du tritium, le propulseur au xénon de l'argon), mais l'outil,
affiné une dernière fois, en a révélé d'autres dans les domaines déjà faits.

### Fait (2026-11-23)

- **L'outil** suit désormais le **métal fondu** : le four à arc, le four rotatif, l'électrolyse et le
  creuset versent des matières dans la fonderie, qui en coule lingots, plaques et fils (la
  saturnite ne sort que du four rotatif). Il ne compte que les recettes que NTM **charge avec ses
  réglages par défaut** : ni mode cher, ni 528, ni LBSM — le bismuth ne sort donc plus des minerais
  d'or et de plomb à la centrifugeuse (une recette LBSM) : il vient des RTG. Et une électrode usée
  demande l'électrode neuve : le desh ne venait que de là, il vient du raffinage.
- **Les 52 paliers : 0 problème** (27 avant, avec l'outil affiné). Les machines d'un palier d'office
  qui attendent un autre domaine (portes blindées, absorbeur…) restent listées par `--details`.
- **Espace** : les liaisons satellites (lieur et liaison) passent du I aux lanceurs (II) ; l'orrery
  du III aux stations orbitales (IV), qui demandent désormais la **Chimie V** (l'argon du
  propulseur au xénon) et le **Nucléaire IV** (le tritium de l'orrery, le fil de schrabidate du
  HTR-F4).
- **Corrections ailleurs**, ce que l'outil affiné a montré :
  - l'enclume en desh passe à la **Chimie III** (là où le desh devient fabricable, que demandent
    toutes les machines qui en ont besoin) ; celles de saturnite (four rotatif, gaz de reformage) et
    de bronze au bismuth à l'**Industrie V** ;
  - la **Chimie IV demande le Nucléaire II** : ses puces polyvalentes (distillation sous vide,
    reformage, hydrotraitement) demandent du bismuth, que donnent les RTG ;
  - la **Chimie V** et l'**Énergie V** demandent le **Nucléaire III** (une enclume de niveau 4 pour
    la tour de deutérium et la grande tour de refroidissement) ; la chaudière haute pression de
    Cursed (bismuth) passe à l'Énergie V ; le baril en alliage Tc au Nucléaire IV ;
  - les **stockages de masse** en desh et en alliage Tc quittent l'Économie (domaine repris : un
    prérequis y retarderait les bonus des anciennes étapes) pour l'**Industrie IV**.
- **L'encyclopédie** : la fiche « Technologies » (le desh, le bismuth, l'Espace).

## Équilibrage, captures et vérification (23i)

Le dernier lot du chapitre : les chiffres, tranchés ; les pièces, livrées au laboratoire ; et tout
l'arbre parcouru en jeu.

### Fait (2026-11-23)

- **Les chiffres restent** (`docs/BALANCE.md`, « Technologies de la nation », et
  `tools/tech_balance.py`, qui refait le calcul) : points, argent et pièces tombent au même moment
  de la partie. Tout l'arbre des six domaines nouveaux, 1 605 000 points et 75,75 M $, demande à un
  joueur seul ~127 h de jeu (un laboratoire, deux à 48 h, trois à 72 h) ; l'argent suit au revenu
  attendu (les VI au mois 3) ; les pièces montent en composants de NTM (64 puces au III, 288 au
  IV, 384 et 448 condensateurs au V, les puces quantiques au VI), en quelques minutes de machine :
  ce qui tient la fin de l'arbre, c'est la progression de NTM elle-même. L'apport des pays plafonne
  vite (vingt pays) : il récompense la conquête sans l'imposer.
- **Les pièces se livrent au laboratoire.** Il garde 18 piles : un clic droit avec la pile, le
  bouton « Déposer tes pièces » de son écran, ou un entonnoir, un convoyeur ou un tuyau d'objets
  (la capacité d'objets de NeoForge, par toutes ses faces). Il ne prend que les pièces des paliers
  et ne se vide pas (rien ne sort, ni par le dessous ni sans face) : ce n'est pas un coffre. Une
  recherche prend ses pièces **sur le joueur d'abord, puis dans les laboratoires chargés** de sa
  nation. Sa nation les reprend de l'écran (clic : une pile, clic droit : tout) ; cassé, il les
  rend ; ses pièces suivent sa sauvegarde.
- **Les écrans** : la section « Pièces livrées » du laboratoire (une carte par pièce, le nom
  traduit chez le joueur), et dans sa bulle ce que demandent les prochains paliers (« ✔ Énergie II :
  32/32… ») ; la bulle d'un palier compte « 0 sur toi, 52 au labo » ; le refus dit « Il faut 8
  lingots d'or, sur toi ou au labo ».
- **Vérifié en jeu** (CI, client complet, sans NTM — des lingots de fer, de cuivre et d'or prennent
  la place des pièces de NTM le temps de l'essai) : l'entonnoir livre 32 lingots et garde la terre ;
  la capacité prend le fer, refuse la terre, ne rend rien ; le dépôt, le clic droit, la recherche
  lancée (5 lingots sur le joueur, puis 27 au labo), la reprise d'une pile puis de tout, la
  sauvegarde relue (25 fer, 32 cuivre), le bloc cassé (32 cuivre au sol, la liste vidée). Puis le
  tour du chapitre : une nation de milieu de partie (deux recherches en parallèle, ×1,10, -15 %
  d'énergie au labo, tous les bonus lus), tout l'arbre acquis (trois laboratoires, trois
  recherches, ×1,45 sans carte de la Terre, -25 %, -15 %, +20 %, +10 %, +27 cases, -10 %) ; 80 vues
  sans exception, 806 clics sans échec, le serveur dédié démarre avec ses 52 paliers.
- **Les captures** : les neuf domaines, la vue d'ensemble, le laboratoire et ses pièces, les fiches
  de l'encyclopédie.
- **Correction** : les bonus d'un même type ne s'ajoutent pas dans un domaine (un palier remplace
  le précédent) ; la vitesse de recherche monte donc à +45 %, pas +65 % — l'outil d'équilibrage
  calculait mal, le jeu bien.

### À voir sur le serveur, avec NTM

La CI ne charge pas NTM NEXT (ses jars ne sont pas publics) : ce qui suit se vérifie en jeu.

- Une machine de NTM d'un palier non acquis refuse la pose, avec son palier ; son infobulle le dit.
- Un câble de NTM branché au laboratoire l'alimente (100 HE par tick).
- Un convoyeur ou un tuyau d'objets de NTM y livre des pièces (plaques d'acier, bobines de cuivre).
- Une recherche prend les pièces de NTM sur toi, puis au laboratoire.
- Au Nucléaire II, une pile de plus dans un largage nucléaire.

## L'arbre actuel, fondu dedans

| Ancienne branche | Domaine | Correspondance |
|---|---|---|
| Globale (12 paliers) | Gouvernement | anciens paliers 1-2 → palier I, 3-4 → II… 11-12 → VI |
| Défense (12) | Défense | idem |
| Pillage (12) | Défense | idem, les déverrouillages d'objets (`use:ninja_dynamite`, `craft:hood_helmet`…) suivent |
| Économie (6) | Économie | palier pour palier |

- **Rien ne se perd** : chaque ancien palier acquis garde sa récompense (claims, homes, blason,
  MOTD, réserve d'or, réduction des dégâts, objets). Un nouveau palier est acquis quand tous ses
  anciens paliers l'étaient ; sinon il reste à rechercher.
- Les anciennes conditions (« N claims », « N h de jeu », « visiter N structures »…) restent des
  conditions des paliers repris : elles gardent le goût de l'ancien arbre.
- Une amélioration en cours au moment de la mise à jour continue : chaque ancienne branche garde la sienne.

## Encore à trancher, lot par lot

- ~~Les chiffres : coûts, points par laboratoire, apport des pays~~ : tranchés au lot 23i, ils
  restent (`docs/BALANCE.md`, « Technologies de la nation »).
- ~~Les machines agricoles de DoHy dans l'arbre Agriculture~~ : tranché au lot 23d, elles y sont.
- Ce qu'il advient d'une machine verrouillée trouvée dans un coffre de pillage : elle se garde,
  elle ne se pose pas.
- Les nouveautés d'une prochaine version des trois mods : `tools/ntm_inventory.py` les sort,
  `tools/check_tech_catalogue.py --orphans` dit où il faut les ranger.
