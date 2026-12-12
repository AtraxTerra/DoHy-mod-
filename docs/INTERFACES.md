# DoHy UI — le kit d'interface (chapitre 21)

Les écrans de DoHy quittent les coffres pour le style des interfaces de Paladium (Paladium-UI,
Zephyr-UI, PalaJobs) : fond anthracite, cadre gris à coins crantés, titres rouges, cases claires.
Les maquettes de référence sont les captures fournies par le joueur (métiers, Admin Shop,
autocrafter, crusher, cobblebreaker, grinder).

## Lots

| Lot | Écrans | État |
|-----|--------|------|
| 1 | Kit, métiers et fiche d'un métier, shop | fait |
| 2 | Économie : menu principal, banque, contrats, boutique de boosters, collections, musée, améliorations | fait |
| 3 | Palamod : donjons, profil RPG, monture, golem, dimension du Mineur, enchantement mystique | fait |
| 4 | Conteneurs : machines, coffres en paladium, coffre de vente, guichet du musée, sac de la monture, coffres du golem | fait |
| 5 | Inventaire du joueur, avec l'accès aux menus | fait |
| 6 | Ouverture des caisses : la roulette | fait |
| 7 | Encyclopédie : mise en page `TEXT`, menu du plan de construction, bouton « ? » de l'inventaire | fait |
| 8 | Pass du mois (tuiles des 35 récompenses, quêtes), marché noir ; le bouton du Lucky Pass ouvre le pass | fait |
| 9 | Modes des donjons (cartes de mode au-dessus des paliers), autel des offrandes des boss de métier | fait |
| 10 | Lucky blocks et Lucky Pass | fait |
| 11 | Le commerce : un écran à quatre onglets (acheter, vendre, boutique, hôtel des ventes) | fait |
| 12 | Les grades : la page des grades, la section de la boutique, la liste des joueurs, l'Ender Chest agrandi | fait |

Chaque lot est validé sur des captures prises en jeu avant son jar.

## Architecture

Le serveur reste maître de toutes les règles ; le client ne fait que montrer et demander.

- **Vue** (`fr.atraxterra.dohy.ui.view`, commun) : un `record` qui implémente `UiView`, avec son
  `StreamCodec`. Elle contient tout ce que l'écran affiche, déjà calculé : prix remisés, niveaux,
  progression. Exemples : `ShopView`, `JobsView`, `JobDetailView`.
- **Transport** (`UiNet`) : `Show` envoie une vue au joueur ; `Action` revient avec un verbe, un
  argument texte et un nombre (`buy`, `minecraft:cobblestone`, `16`). Le serveur n'accepte une
  action que pour la vue qu'il a lui-même ouverte à ce joueur. Un `close` en retard n'oublie
  jamais une vue plus récente.
- **Contrôleur** (côté serveur, dans le paquet du domaine) : construit la vue et traite les
  actions, puis renvoie la vue à jour. `ShopController`, `JobsController`.
- **Écran** (`fr.atraxterra.dohy.client.ui.screen`, client) : un `UiScreen` qui implémente
  `ViewScreen`. Une vue du même type, reçue pendant que l'écran est ouvert, le met à jour sans le
  rouvrir : la sélection, la recherche et le défilement restent.

Pour ajouter un écran : la vue et son codec, l'enregistrement dans `UiNet.onRegister` avec le
contrôleur, l'écran, et sa fabrique dans `UiClient`.

## Le kit (`fr.atraxterra.dohy.client.ui`)

- `UiScreen` : une maquette de taille fixe, en unités de maquette, mise à l'échelle de la
  fenêtre. Comme chez Paladium, l'interface occupe la même part de l'écran quelle que soit
  l'échelle d'interface du jeu. L'échelle est arrondie pour qu'une unité tombe sur un nombre
  entier de pixels, donc les filets d'un pixel restent nets. Le monde reste visible derrière,
  assombri, sans flou. La touche d'inventaire ferme l'écran, sauf dans un champ de saisie.
- `UiGraphics` : panneau, cases, boutons, flèche, images, texte en polices du kit à n'importe
  quelle taille, objets à n'importe quelle taille, bulles, calques (listes ouvertes).
- Éléments : `UiButton` (rouge, vert, gris), `CloseButton`, `TextField` (recherche), `Dropdown`,
  `ItemGrid` (grille d'objets qui défile), `RowList` (liste qui défile), `QuantityField`
  (Maj = ±16).
- `Ui` : la palette et les polices. `Ui.Paladium` reprend à la lettre celle de Paladium-UI
  (`ColorConstant` du jar 7.15 : fond `1E1D23`, fond clair `40404D`, rouge `EF3926`, vert
  `25E251`, noir `0F0F12`, gris `323232` et `989898`, désactivé `A7A7A7`) ; le rouge, le vert, le
  cadre et le noir du kit s'y alignent.
- `Anim` : le temps des animations, les courbes de Robert Penner (`Anim.Ease` : linéaire,
  quadratique, cubique, quartique, quintique, sinus, exponentielle, circulaire, recul, élastique,
  rebond, en entrée, en sortie et aux deux bouts, celles du moteur d'animation de Zephyr-UI) et
  `Anim.Tween` (une valeur d'un point à un autre, sur une courbe, après un délai).

### Le moteur Zephyr (2026-11-27)

Les formes du kit (`Paint` : rectangles arrondis, pastilles, anneaux, cadres, dégradés, ombres,
halos, pointillés) sont dessinées au GPU, comme le moteur de Zephyr-UI et ses shaders `rounded`,
`shadow` et `circle`, dans le rendu retenu de la 26.2 :

- deux pipelines d'interface du kit (`Zephyr.ROUNDED`, `Zephyr.SHADOW`), sur le modèle du
  pipeline d'interface du jeu (`GUI_SNIPPET`) avec l'UV dans le format des sommets, et leurs
  shaders (`assets/dohy/shaders/core/zephyr*.vsh|fsh`) ;
- une forme est un élément d'interface comme un autre (`ZephyrShape`, `submitGuiElementRenderState`) :
  elle se range et se coupe aux ciseaux comme le reste ;
- les coins sont des quads dont l'UV porte la distance au coin intérieur, en rayons : le shader en
  tire le bord, lissé sur un pixel physique quelle que soit l'échelle (`fwidth`) ; un anneau porte
  son rayon intérieur dans la partie entière de l'UV ;
- un dégradé est porté par les couleurs des sommets : un dégradé arrondi est une seule forme, là
  où l'ancien chemin posait une bande par ligne de pixels ;
- plus de texture par rayon, d'anneau ou de halo : les formes voisines partagent le même pipeline,
  donc le même appel de dessin.

Zephyr-UI passait le rayon et le rectangle de chaque forme en uniformes, un appel de dessin par
forme ; ce n'est pas possible dans le rendu retenu, d'où l'UV. Si la carte graphique refusait les
shaders (pipeline non valide à la compilation), `Zephyr.active()` le voit et `Paint` reprend ses
textures générées : l'API de `Paint` n'a pas changé, les écrans n'ont rien à faire. La coche et la
flèche restent des textures.

Vérifié en captures (CI, rendu logiciel Mesa) : l'accueil, les métiers, le commerce, la boutique,
les grades et le HUD, moteur actif puis coupé, sont identiques à l'œil ; seuls les pixels de
lissage des bords diffèrent de quelques unités.

### L'épuration des écrans (2026-11-27)

Un tour des écrans en captures (trente écrans, ouverts par le vrai serveur intégré) : les menus
dans la coque sont cohérents ; les écrans qui s'en écartent passent un par un dans le style des
menus, sans rien perdre (mêmes bulles, mêmes clics, mêmes messages).

- **Familier** (`PetScreen`, `/pet`) : il quitte son cadre à filets pour la coque des menus, avec
  une entrée **Familier** dans la barre latérale (groupe Personnage). À gauche, la fiche comme
  celle d'un métier : portrait, nom, pastilles du niveau et de la rareté, barre d'XP, cases
  BONHEUR (avec sa barre) et COMPETENCES (le multiplicateur), le bouton visible ou caché, les
  quêtes du jour. À droite, la section EMPLACEMENTS (le prochain s'ouvre au niveau indiqué),
  la section COMPETENCES : onglets passives et actives dans leur creux, une consigne à côté
  (« Emplacement 3 : clique une compétence pour l'y poser », ou la touche de la roue pour les
  actives), les lignes au liseré de leur couleur (posée en jaune, active en bleu, verrouillée en
  gris avec son niveau et un cadenas), RETIRER au bouton rouge du kit. En en-tête : compétences
  posées et quêtes du jour. Sans familier : la carte qui le dit, les étapes numérotées, les
  vingt et un familiers et la légende des raretés.
- Le **profil RPG**, le **clicker** et le **Lucky Pass** reprennent des écrans de Paladium
  (capture du joueur, PalaClicker, machine à sous de PalaMod) : ils restent tels quels.
- **Table d'enchantement, enclume, alambic** (`KitStations`) : les trois écrans du jeu que
  PalaVanillaGui redessinait passent au kit, comme l'établi, les fours et les coffres avant eux
  (remplacés à l'ouverture par `InventoryClient` ; l'établi, les fours et les coffres ont repris
  l'écran du jeu sur les fonds de PalaMod le 2026-12-04, voir « Les écrans officiels », lot 3). Table : le livre animé du jeu sur les runes de
  PalaVanillaGui, les deux cases, le niveau du joueur au losange XP ; les trois offres en cartes
  (le lapis demandé dans sa tuile, le nom en runes tiré de la même graine que le jeu, le coût en
  niveaux ; grisées si le lapis ou les niveaux manquent, curseur main au survol). Enclume : le
  champ du nom du jeu sur un champ du kit, les deux objets, le plus, la flèche, le résultat
  cerclé (vert, ou rouge si les niveaux manquent), une croix rouge quand rien ne sort, le coût en
  pastille sous le résultat (« TROP CHER ! » à 40 niveaux). Alambic : la poudre de blaze et sa
  jauge (vingt distillations), l'ingrédient entre les bulles et la flèche de PalaVanillaGui, le
  tracé qui descend vers les trois fioles, le temps qui reste. Clics, bulles, champ et livre
  restent ceux du jeu ; ces trois écrans calculant leurs zones depuis le centre de l'écran, la
  fenêtre garde la place du jeu et l'en-tête passe au-dessus. Images reprises du jar
  PalaVanillaGui 6.6.1 (`tools/palavanillagui_assets.py`, crédit au README).
- **En-tête des conteneurs** : un titre long (« Coffre de l'End en paladium ») laisse de l'air
  avant la croix au lieu de la toucher.
- **Meule, table de forgeron, tailleur de pierre** (`KitStations`, absents de Paladium, dessinés
  dans le même esprit) : la meule montre les deux objets qui se rejoignent vers la flèche, et la
  croix rouge quand rien ne sort ; la table de forgeron, le modèle, l'objet et le matériau, la
  flèche, le résultat, et l'armure sur son support dans un encart à droite (les silhouettes qui
  défilent dans les cases vides, l'aperçu et les bulles d'aide restent ceux du jeu) ; le tailleur
  de pierre, la grille des coupes (quatre par rangée, la choisie en rouge, curseur main au
  survol) et sa barre de défilement. Clics, molette, barre tirée et bulles restent ceux du jeu.
  Ces écrans lisent quelques champs privés du jeu par leur nom (les noms de Mojang, gardés à
  l'exécution par NeoForge) ; s'il en manquait un, l'écran reprendrait son dessin du jeu.
- **Métier à tisser, table de cartographie** (`KitStations`, 2026-11-28, les deux derniers écrans
  du jeu) : le métier à tisser montre la bannière, la teinture et le motif à gauche (les
  silhouettes du jeu dans les cases vides), la grille des motifs au milieu (quatre par rangée,
  le choisi en rouge, curseur main et bulle du jeu au survol, barre de défilement du kit), et à
  droite la bannière telle qu'elle sortira (l'aperçu du jeu) au-dessus du résultat cerclé ; une
  croix rouge sur le résultat quand la bannière porte déjà ses six motifs, et une consigne dans
  la grille quand le jeu la cache (pas de bannière ou de teinture, ou bannière pleine). La table
  de cartographie montre la carte, le plus et ce qu'on lui ajoute, la flèche (barrée d'une croix
  rouge quand l'ajout ne se peut pas : carte verrouillée, ou déjà à sa plus grande échelle),
  l'aperçu du jeu dans son creux (agrandie, en deux exemplaires ou cadenassée) et le résultat ;
  sans carte, l'aperçu dit ce que fait chaque ajout. Clics, molette, barre tirée et bulles
  restent ceux du jeu.
- **Notifications du jeu** (`KitToasts`, 2026-11-28) : progrès, objectifs et défis, recettes
  débloquées, tutoriel, messages du système (sauvegarde, échec de chargement...), amis et musique
  en cours prennent la carte des notifications du kit (`ToastLayer`) : fond en dégradé, filet,
  coins arrondis, voyant de couleur à gauche, l'icône dans sa tuile teintée, et les trois lignes
  du kit (la nature en police pixel, le titre, le détail). Couleurs : jaune pour les progrès et
  objectifs, rose pour les défis (celles du jeu), vert pour les recettes, cyan pour le tutoriel
  (avec sa barre de progression), bleu pour le système (rouge pour un échec), orange pour un ami
  (son visage dans la tuile), la couleur changeante des notes pour la musique. Le jeu garde la
  place, l'entrée en glissant, la pile, la durée et le son ; les crochets sont dans
  `mixin/*ToastMixin`, et si l'un échouait, la notification reprendrait son dessin du jeu.
- **Cartouches du HUD** : celui des finders (`FinderHudLayer`) et la barre du réceptacle à wither
  (`ReceptacleHudLayer`) quittent l'ancien panneau pour les cartes du HUD (`HudKit.card`, ombre,
  fond, filet, coins arrondis), une tuile à la couleur du finder ou du réceptacle et les barres du
  HUD (`HudKit.bar`). Mêmes informations, mêmes places.
- **Palette d'armement** (`PaletteScreen`) : elle quitte l'ancien panneau (cases grises à bord
  clair, titre kaki) pour le style des coffres du kit : la fenêtre et son en-tête (la palette, son
  nom, la croix), « GROUPE 3 X 3 » et le compte par famille (obus, munitions, missiles) dans la
  bande du haut, les cases du kit, les flèches et la glissière en boutons du kit. Mêmes rangées
  numérotées, mêmes flèches, même molette.

### Polices

Définies dans `assets/dohy/font/*.json` (TrueType, taille 8, sur-échantillonnées), avec la
police du jeu en secours :

| Police | Fichier | Usage |
|--------|---------|-------|
| `dohy:title` | Minecraft Dungeons | grands titres rouges, nom de l'objet du shop |
| `dohy:wide` | Minecraft (large) | libellés : MINEUR, VOTRE ARGENT, boutons |
| `dohy:pixel` | Pixel NES | intertitres des machines |
| `dohy:body`, `dohy:bold` | Montserrat SemiBold et Bold | texte courant |
| `dohy:caption` | Montserrat Bold, en capitales | légendes des menus (`Ui.CAPTION`) : cases du haut, compteurs, pastilles, échelles |

### Ressources

`tools/ui_assets.py <dossier des jars extraits>` écrit `assets/dohy/font` et
`assets/dohy/textures/gui/kit` depuis Paladium-UI 7.0.0 et PalaJobs 8.0.0 : polices, hexagones
des métiers (l'anneau transparent est coloré à la couleur du métier, comme le jeu le peignait),
hexagones de quête, hexagone du bord gauche, billet, loupe, croix. Les petites icônes des machines
(losanges, chaleur), la maison et la flèche de retour sont dessinées pixel par pixel dans le
script.

## Écrans du lot 1

- **Métiers** (`/metiers`, menu principal) : les quatre hexagones avec leur niveau ; la bulle
  donne l'XP. En bas, les contrats du jour en « quêtes quotidiennes », avec le bonus de
  récompense du niveau global et le bonus d'XP de métier des améliorations. Clic sur un métier :
  sa fiche. L'hexagone de gauche ramène au menu principal.
- **Fiche d'un métier** : hexagone, niveau, XP du niveau, argent du prochain niveau, XP totale ;
  quatre onglets (déblocages, primes, récompenses, XP) en listes qui défilent. Vert : acquis ; gris :
  verrouillé ; orange : déclaré mais absent du mod (objet pas encore porté, effet pas appliqué).
  L'onglet **XP** (ajouté le 2026-11-15, `JobXpGuide`) liste ce qui rapporte de l'XP au métier,
  coupé en sections par des lignes titres (état `HEADER`, qui ne compte pas dans le total de
  l'onglet) : gain, unité, niveau où il devient possible ; vert s'il est à portée. La bulle du
  premier titre rappelle que les valeurs sont de base et donne le bonus d'XP du joueur.
- **Shop** (`/shop`, menu principal) : catégorie et recherche (sans accents) à gauche, solde et
  fiche de l'objet à droite. Les règles sont celles de l'ancien shop : remise d'achat plafonnée à
  25 %, prix de vente dynamique, vente verrouillée tant que la collection n'est pas assez
  avancée. Les anciens `ShopMenu` et `JobsMenu` en coffre sont supprimés.

## Les menus génériques (lot 2)

Le menu principal, la banque, les contrats, la boutique, les collections, le musée et les
améliorations n'ont pas de maquette Paladium. Ils partagent une vue, `MenuView`, dessinée par
`MenuScreen` dans le style des autres écrans :

- un titre rouge, qui rétrécit plutôt que d'être coupé ; un sous-titre ;
- un cartouche de chiffres à cadre vert, en haut à droite (liquide, épargne, niveau global…) ;
- des **sections** avec un intertitre à losange, chacune dans une disposition :
  `GRID` (cartes larges, quatre par rangée), `ROWS` (lignes pleine largeur : les contrats),
  `TILES` (petites vignettes d'objet : collections, vitrines du musée), `TEXT` (du texte qui
  se lit : les fiches de l'encyclopédie, voir plus bas), `ICONS` (grandes icônes de menu : le
  haut de l'accueil, depuis le 2026-12-11) ;
- des **cartes** : objet, titre, deux ou trois lignes, pastille, liseré de couleur, barre
  d'avancement, bulle détaillée, et deux actions (clic gauche, clic droit). Un titre un peu trop
  long rétrécit (de 4,4 à 3,8) avant d'être coupé (depuis le lot 7). Grisée : pas assez
  d'argent, déjà actif ; verte : terminé, acquis, exposé ;
- la zone défile à la molette.

Côté serveur, chaque menu est un `MenuController` (`ui/menu`) : il construit sa vue et traite
les clics sur ses cartes ; après une action, la vue est renvoyée si le joueur est toujours dessus.
Les sous-pages (une catégorie de collections, une aile du musée) sont un état par joueur dans le
contrôleur ; l'hexagone de gauche y revient avant de retourner au menu principal. `Hub.open`
reste le point d'entrée des autres écrans. Les sept anciens menus en coffre sont supprimés ; le
coffre de vente et le guichet du musée, de vrais conteneurs, viendront au lot 4.

## Les écrans Palamod (lot 3)

Les menus en coffre de la partie Palamod passent sur la même `MenuView` :

- **donjons** : le choix du palier (cent vignettes, vert réussi, jaune le suivant, gris
  verrouillé, un crâne aux paliers de boss), l'autel de boost, la marchande et le sac ;
- **profil RPG** : niveau et points libres, une section par statistique (arbre et runes), les
  points réservés puis validés, la remise à zéro en deux clics ;
- **monture** : la fiche de la monture équipée (invoquer, nourrir, XP partagée), l'enclos
  (clic : équiper, clic droit : récupérer, Maj + clic : soigner) et le soin aux bandages ;
- **golem** : l'accueil, l'arbre des compétences par branche (racine, utilitaire, guerre,
  fermier) et les choix des compétences à option (l'accueil a pris l'écran de Paladium le
  2026-12-04 : « Les écrans officiels », lot 4) ;
- **dimension du Mineur** : l'entrée (règles, session, rejoindre) et le bilan de fin de session ;
- **table de l'alchimiste** : l'objet tenu et les deux enchantements mystiques, avec la raison
  d'un refus dans la bulle.

Maj + clic gauche arrive au serveur comme bouton 2. Le serveur peut fermer l'écran
(`UiNet.close`) avant une téléportation : entrée d'un donjon, de la dimension du Mineur. Les vrais
inventaires (sac de la monture, coffre du golem) restent des conteneurs, pour le lot 4.

Les textes que le serveur ne doit pas traduire lui-même (noms d'objets, d'enchantements, clés de
traduction) partent en composant JSON (`MenuView.text`) : le client les traduit dans sa langue à
l'arrivée de la vue. Un serveur dédié ne connaît que l'anglais ; sans cela, un joueur français
lirait « Diamond Boots ». La fiche d'un métier suit le même chemin.

## Les machines et les coffres (lot 4)

Les écrans de conteneur passent par `UiContainerScreen` : un `AbstractContainerScreen` dessiné
avec le kit, sans mise à l'échelle libre (les cases sont celles du menu, que le jeu place et teste au
pixel d'interface). Le fond passe avant les objets, les bulles après.

- **Machines** (`MachineKitScreen`, 262 x 236) : le titre en haut à gauche, la machine en sections
  (intertitres à losange), l'inventaire en bas. Le cadre de chaque case est dessiné à la position de
  la case du `MachineLayout` : il n'y a plus de texture de fond, donc plus de `gen_gui.py` ni de
  `gui_layout.json` à accorder. `check_assets.py` vérifie toujours la taille des inventaires, les
  bornes de la zone de la machine et les chevauchements. Chaque machine a son dessin
  (`MachineDesigns`) : flèches qui suivent le cycle, jauges du combustible ou du réservoir, et une
  bulle sur chaque case vide qui dit ce qu'on y pose.
- **Crusher** : les quatre recettes et leurs bacs, synchronisés par quatre valeurs libres du menu
  (`DATA_EXTRA`) et la recette mise en avant (`DATA_SELECTED`).
- **Scanner de Genis** (`GeneScannerScreen`, 262 x 236, sur `MachineMenu`) : la graine et le
  carburant à gauche, la chambre du scan au milieu (losange, laser, pourcentage, état), le
  résultat à droite ; en tête, les découvertes du codex et le prochain déblocage. L'état et la
  découverte passent par les valeurs libres du menu, « LANCER LE SCAN » par un bouton du menu.
  Le bouton **LE CODEX** ouvre `CodexScreen` (à la taille de la coque) : les quinze plantes en
  losanges par rareté, et la fiche de la plante choisie. Botaniste, `PALAMOD.md` § 49. Depuis les
  finitions (§ 53), la fiche d'une plante découverte la montre **en 3D dans son pot**, à la
  variante choisie, tournant doucement au-dessus du losange : un rendu dans une image à part
  (`PlantPreviewRenderer`, comme les aperçus d'entités du jeu), posé dans l'écran.
- **Centrifugeuse** (`CentrifugeScreen`, 262 x 236, sur `MachineMenu`) : la graine au centre d'un
  hexagone de six cases d'objets, reliées par des rayons ; à côté, le cœur donne la chance de
  mutation (le pourcentage, un anneau de seize points qui suit la centrifugation, violet à 100 %) ;
  « CENTRIFUGER » par un bouton du menu, puis le résultat à droite. L'état et la chance passent par les valeurs libres
  du menu. Les onglets « CLASSIQUE » et « BOOST » (« Bientôt disponible ») sont ceux du jar ; la
  bulle du cœur liste les objets acceptés et leur chance.
- **Réserve de graines** (`SeedReserveScreen`, sur `MachineMenu`) : trois rangées de cinq losanges
  (normal, glacial, désertique), teintés de la rareté de la plante ; une case vide montre sa graine
  givrée, une case remplie son compte sur dix. La bulle dit si la première graine a déjà rapporté
  son XP (un masque de bits dans une valeur libre du menu).
- **Centre de contrôle** (`LabControlMenu`, un menu du kit) : un onglet par module (climat) avec
  son état, la fiche du module (pousse moyenne, pots, besoins, fleurs, mutations, niveau), les
  lignes « Booster le module » et « Améliorer le module » (sur toute la largeur, pour que les coûts
  tiennent ; coche verte pendant un boost, barre pendant une construction), et la liste « TES
  POTS », les besoins en premier. Botaniste, `PALAMOD.md` § 50.
- **Coffres en paladium** : la grille de 12 x 9, les anneaux teintés du métal, le titre au-dessus.
- **Inventaires en coffre** : coffre de vente, guichet du musée, sac de la monture, coffre et
  gardien du golem (le coffre du golem et le sac de la monture ont pris les écrans de Paladium le
  2026-12-04, lots 4 et 8 des écrans officiels), coffre de l'End en paladium ont chacun leur type
  de menu (`KitMenus`) pour ouvrir l'écran du kit au lieu du coffre vanilla. Le menu reste un
  `ChestMenu` ; l'écran affiche la consigne de l'usage (« vendu à la fermeture »...).

## L'inventaire du joueur (lot 5)

Demandé le 2026-11-11, sur la maquette de l'inventaire de Paladium : les menus s'ouvrent depuis
l'inventaire au lieu des commandes. `KitInventoryScreen` remplace l'écran du jeu à l'ouverture
(`InventoryClient`, `ScreenEvent.Opening`), en survie et en aventure ; le mode créatif garde son
inventaire.

- **Disposition** (jusqu'au 2026-12-04 ; depuis, le fond officiel de PalaMod, voir « Les écrans
  officiels », lot 3) : le titre « INVENTAIRE », les intertitres « ARMURE » et « CRAFT » à losange, les
  quatre cases d'armure et le personnage qui suit la souris, la grille 2 x 2 et son résultat, la
  main secondaire, l'inventaire et la barre d'action. Les cases sont celles du menu d'inventaire du
  jeu (`Slot.x` et `Slot.y` sont finals en 26.2) : le panneau se dessine autour, déborde au-dessus et
  à droite, et l'écran est recentré sur lui.
- **Accès aux menus** : le bouton rouge en haut à droite ouvre le menu principal ; les cinq cases
  ouvrent le **shop** (étal), les **contrats** (parchemin), la **banque** (émeraude), la **faction**
  (château) et les **métiers** (objet doré). Sous le craft, là où Paladium mettait le Lucky Pass,
  le bouton rouge PASS ouvre le **pass du mois** (relique du mois, depuis le lot 8 ; il ouvrait le
  concours Trixium, qui reste au menu principal) et, depuis le lot 10, le bouton vert LUCKY à côté
  ouvre le **Lucky Pass**. Une bulle nomme chaque bouton. Depuis le 2026-12-11, le joueur
  compose lui-même la colonne parmi les 26 menus, au crayon et par glisser-déposer (voir « Le
  menu en icônes et la colonne de l'inventaire au choix »).
- **Côté serveur** : un clic ferme l'inventaire (le serveur rend la grille de craft et l'objet tenu
  à la souris), puis envoie `InventoryNav.Open` ; `HubController.openTarget` n'ouvre que les menus de
  sa liste, par les mêmes cartes que le menu principal.
- **Ce qui part** : le livre de recettes, la liste des effets à droite de l'inventaire (ils restent en
  haut à droite de l'écran de jeu) et le bouton « Profil RPG » au-dessus de l'inventaire ; le profil
  s'ouvre par le menu principal ou `/profil`.
- **Icônes** : les cinq raccourcis et le losange de l'armure sont découpés dans la maquette fournie
  (`inv_*.png`, `section_armor.png`), le fond rendu transparent.

## L'ouverture des caisses (lot 6)

Demandée le 2026-11-11 avec la refonte du butin. Les caisses sont depuis devenues les six boxes de
PalaMod (`docs/PALAMOD.md` § 33) : la roulette est la même, elle porte le nom de la box. Ouvrir
une box (carte de la boutique, clé en main, bouton « Rouvrir », ou `/crate open`) affiche
`CrateScreen` à la place du message dans le chat.

- **Le tirage reste au serveur** : `Crates.open` tire le lot, le donne tout de suite (argent au
  liquide, objets à l'inventaire, le surplus au sol), puis envoie `CrateView` : 46 cases tirées
  dans la table et le lot gagné à la case 39. Fermer l'écran en route ne change rien au lot.
- **La roulette** : la bande file, puis ralentit sur un peu plus de cinq secondes et s'arrête sous
  le repère, au hasard dans la case et pas toujours au milieu. Un tic à chaque case qui passe, plus
  aigu en fin de course. Un clic sur la roulette, ou Espace, saute l'animation.
- **Les classes** : chaque case porte la couleur de sa classe, commun (gris), rare (bleu), épique
  (violet), légendaire (or). À l'arrêt, la case gagnante s'illumine, les autres s'éteignent, et un
  son marque la classe : l'orbe d'XP, la montée de niveau, l'améthyste, la fanfare du défi.
- **Sous la roulette** : la classe, le nom du lot, sa quantité, et pour un lot groupé ses objets en
  ligne (avec leur bulle). En bas, la chance de chaque classe pour cette box.
- **Les boutons** : « Rouvrir » consomme une clé, ou, sans clé et avec assez de liquide, en achète
  une au prix affiché sur le bouton ; « Boutique » revient aux cartes des boxes.
- **Le chat** : le message du gain attend la fin de l'animation (`REVEAL_TICKS`), pour ne pas la
  gâcher. Un lot épique ou légendaire est annoncé aux autres joueurs.

## L'encyclopédie (lot 7)

Demandée le 2026-11-14 (contenu : `docs/CONTENU_DOHY.md`, « L'encyclopédie et les plans de
construction »). Elle passe par `MenuView`, avec une mise en page de plus :

- **`TEXT`** : une carte par bloc de texte, pleine largeur. Le titre de la carte est l'intertitre
  (en gras) ; chaque ligne est un paragraphe, coupé à la largeur (`UiGraphics.wrap`, utilisable
  hors du dessin, comme `measure`). Une ligne qui commence par `- ` est une puce (carré de la
  couleur du liseré), par `/` une commande (en gras, cyan), par `! ` une astuce (« ! » et texte en
  or). L'objet de la carte, s'il y en a un, se met à gauche et décale le texte. La hauteur de la
  carte suit son texte ; une carte de texte sans action n'a pas de bulle.
- **Le menu du plan** (`PlanMenu`) : `GRID` pour les structures, les tailles et les actions,
  `ROWS` pour le matériel (barre d'avancement : les blocs en place).
- **Le bouton « ? »** de l'inventaire, vert, à gauche du bouton du menu principal, ouvre le
  sommaire ; `encyclopedia` rejoint la liste des cibles de `HubController.openTarget`. La
  touche J envoie la même demande (`InventoryNav.Open`).

## Le pass et le marché noir (lot 8)

- **Le pass** (`PassMenu`) : le cartouche (niveau, XP du niveau, fin du mois), la relique du mois
  et « Tout récupérer » en `GRID`, les **35 récompenses en `TILES`** (le numéro du niveau en
  pastille ; vert : récupérée, liseré or et clic : à récupérer, grisée : pas encore atteinte ; la
  bulle dit ce que donne le niveau), puis les quêtes du jour et du mois en `ROWS` (barre
  d'avancement, pastille de l'XP).
- **Le marché noir** (`BlackMarketMenu`) : la marchandise volée (liseré rouge, la nation volée), la
  contrebande (violet) et le lot sans étiquette (or) en `GRID` (le prix, le stock qui reste,
  « VENDU » en pastille quand il n'y en a plus), ce que le receleur rachète en `ROWS` (vert, le
  prix d'une pièce en pastille). Une carte trop chère reste cliquable : le refus dit ce qu'il
  manque.

## Les modes des donjons et l'autel (lot 9)

- **Le choix du palier** (`DungeonMenus.Paliers`) : une section MODE en tête (trois cartes,
  « CHOISI » en pastille sur le mode retenu, un clic change de mode et les vignettes suivent), puis
  « Avant d'entrer », puis les cent paliers du mode. En Difficile, les paliers en 0 montrent une rose
  du wither et « Boss Dark : … » ; le cartouche dit le métier, le mode et le dernier palier réussi
  (le record en Difficile). Depuis l'Aventurier (`PALAMOD.md` § 51), il compte aussi les paliers
  conquis (« CONQUIS 12 / 100 »), et la bulle de chaque palier donne son XP de métier, « le double à
  la conquête » tant qu'il n'a été réussi dans aucun mode.
- **L'autel des offrandes** (`JobBossMenu`, vue `dohy:autel`) : les quatre gardiens en `GRID`
  (niveau, état — offrande en %, « Arrive dans 42 min », « T'attend dans l'arène » —, pastille PRET
  ou EN ROUTE, barre de l'offrande sur celui qu'on regarde), son offrande en `TILES` (déposé / requis,
  ce qu'il y a dans le sac, vert quand c'est complet), la carte d'action (Offrir à l'autel seulement,
  En route, ou Combattre), puis ce qu'il rapporte en `ROWS`.

## Les lucky blocks et le Lucky Pass (lot 10)

- **L'ouverture d'un lucky block** (`LuckyBlockScreen`, vue `dohy:lucky_block`) : un panneau à la
  couleur du bloc, l'en-tête LUCKY BLOCK et sa sorte, la pastille DECOUVERTS x / 147, puis la
  machine à sous de PalaMod (son avant-plan, ses trois rouleaux d'icônes, leurs temps : 5 s par
  rouleau, départs décalés de 600 ms, arrivée avec un rebond). Sous la machine : l'invite, puis
  OUVERTURE EN COURS..., puis la pastille BONUS ou MALUS (et NOUVEAU), le nom de l'événement et le
  compte à rebours de la fermeture. Un bouton, OUVRIR, PASSER puis FERMER ; Espace et Entrée le
  valent. Un tic à chaque case qui passe, un coup sourd à chaque rouleau qui s'arrête, une enclume
  pour un malus, un carillon pour un bon.
- **Le Lucky Pass** (`LuckyPassScreen`, vue `dohy:lucky_pass`) : le même cadre, trois rouleaux de
  cases (un lucky block, ou la croix de PalaMod pour une case vide), le nombre de lancers, LANCER
  puis le gain (« Gagne : 1 PALADIUM + 1 FINDIUM ») et l'heure du prochain lancer. Un lancer offert
  (Roulette, Boule de Crystal) laisse LANCER actif après celui du jour ; les rouleaux s'arrêtent
  quand même sur les gains du lancer qui vient d'être fait.
- **Les filtres d'écran** des effets (deuxième lot d'événements, `LuckyOverlays`) : sous toute l'interface, le voile
  gris de « Sans lunette », le vert de « Vision nocturne », la vue de la citrouille du bol, et le
  chat dessiné de « I love cats » au milieu de l'écran, large de la moitié de l'écran.
- **« 1 000 000 joueurs »** (troisième lot, `OneMillionScreen`, vue `dohy:one_million`) : la
  bannière criarde d'un faux gagnant, dessinée pour DoHy — cadre bleu glace, fond vert vif,
  confettis qui tombent, deux coupes dorées, « VOUS ETES LE 1 000 000 JOUEUR ! VOUS AVEZ GAGNE
  UN FULL ENDIUM !!!! » et un bouton blanc RECUPERER que montre une main. Le bouton, Espace,
  Entrée ou Échap ferment l'écran ; l'aveu de LuckyMan arrive alors dans le chat.
- **Le menu principal** passe à cinq cartes sur une ligne quand les noms tiennent (la carte
  « Lucky Pass » rejoint la liste des choses à faire).

## Le commerce (lot 11, 2026-11-19)

Demandé par le joueur : des shops, une boutique et un marché « plus simples de compréhension »
(ce qui gênait : on ne savait pas lequel vendait quoi, et les écrans étaient trop chargés), et un
hôtel des ventes qui marche en solo.

- **Un seul écran, quatre onglets** (`fr.atraxterra.dohy.shop.Commerce`) : la barre latérale
  n'a plus qu'une entrée **Commerce** à la place de Shop, Coffre de vente, Boutique et Marché.
  Le titre est COMMERCE partout ; la rangée d'onglets **Acheter · Vendre · Boutique · Hôtel des
  ventes** est celle de la coque (`MenuView.Tab`) ; le sous-titre dit en une phrase ce qu'on
  trouve dans l'onglet ouvert, et où aller pour le reste. Les quatre onglets gardent leur vue et
  leur contrôleur (`dohy:shop`, `dohy:sell`, `dohy:boutique`, `dohy:auction`) : un clic sur un
  onglet passe par `Commerce.openTab`, que `MenuController` et `ShopController` appellent.
  Compteurs : le nombre de sortes d'objets à vendre sur Vendre, « N A RECUPERER » sur l'hôtel
  des ventes ; la pastille de l'entrée Commerce compte les invendus.
- **Acheter** (`ShopScreen`) : seulement ce qui s'achète. Une carte montre l'objet, son nom et un
  seul prix (vert si on peut le payer). La fiche : PRIX A L'UNITE (remise comprise), le prix du
  moment s'il suit le cours de l'heure, la quantité, le total, un seul bouton ACHETER (PAS ASSEZ
  D'ARGENT sinon). **Les courbes** (demandé le 2026-11-19 : « uniquement pour les ressources qui
  changent régulièrement ») : seuls les objets dont le prix change chaque heure — le cours de
  l'heure, les 32 objets de l'agriculture — en ont une, en miniature sur leur carte (l'objet à
  gauche, la courbe et la variation du moment à droite) et en grand sous la fiche (prix des
  24 dernières heures, plus haut, plus bas, l'heure de chaque point sous la souris). Un prix fixe
  n'en a pas : sa courbe n'était qu'une ligne plate. Les catégories vides disparaissent. **La recherche** trouve aussi ce qui s'achète ailleurs — les annonces du jour
  de l'hôtel des ventes, les boosters, clés, coffres à poser, potions et l'assurance de la
  boutique (`ShopView.Elsewhere`) : une carte à bandeau jaune dit où, un clic y mène ; rien
  trouvé du tout, l'écran le dit (« ni au shop, ni à la boutique, ni dans les annonces du
  jour »).
- **Vendre** (`SellController`, vue `dohy:sell`) : VENDRE D'UN COUP (Tout vendre, avec le
  total et une confirmation ; le coffre de vente), PRIX QUI CHANGENT CHAQUE HEURE (les objets du
  cours de l'heure, en cartes avec leur courbe : c'est là que l'heure de vendre compte), CE QUE LE
  SHOP RACHETE en `ROWS` (quantité,
  prix pièce, total, pastille PRIX BAS quand la pression de vente l'a fait baisser, barre de
  collection grisée quand la vente n'est pas encore ouverte ; un clic vend toute la ligne), A
  L'HOTEL DES VENTES (les raretés du sac, un clic ouvre leur mise en vente). Sac vide de tout
  ça : trois lignes disent où se vend quoi. `/sell` ouvre cet onglet, `/sell coffre` le coffre.
- **Boutique** (`BoutiqueController`) : un seul chiffre (TON ARGENT, et le booster s'il tourne),
  des lignes qui disent ce que fait l'achat (« Ventes x2 pendant 20 min », « 2 clés sur toi :
  clic droit pour ouvrir »), les coffres à poser en dernier. Les cartes Banque et Améliorations
  (de simples liens) sont retirées.
- **Hôtel des ventes** (`AuctionController`) : TES VENTES (annonces en cours avec leur prix et
  le temps qu'il faut en général, VENDU, A RECUPERER, et la carte Mettre en vente), ANNONCES DU
  JOUR en une seule section (le vendeur passe dans la bulle), PLUS D'ANNONCES. La mise en vente
  se fait en deux pages : QUEL OBJET ? (les raretés du sac, prix conseillé), puis A QUEL PRIX ?
  (l'objet en tête, Vente rapide, Prix conseillé, Prix fort, chacun avec ce qu'il rapporte et
  le temps qu'il faut). Une carte Retour, ou le fil d'Ariane, ramène à la page principale.
- **Ailleurs** : le raccourci de l'inventaire devient « Commerce — Acheter, vendre, hotel des
  ventes » ; la carte Marché du menu principal devient Hôtel des ventes (ce qui est en vente,
  les invendus) ; les bornes du spawn ouvrent le bon onglet. `/hdv` et `/ah` ouvrent l'hôtel des
  ventes, `/commerce` l'onglet Acheter.

## Les grades (lot 12, 2026-11-20)

- **La page des grades** (`GradesController`, vue `dohy:grades`, entrée **Grade** du groupe
  Personnage) : en tête TON GRADE (dans sa couleur), PREMIUM (les jours qui restent) et TON
  ARGENT. Puis quatre sections : LES GRADES (Héros, Légende, Divinité et Premium ; la ligne de prix
  dit « Passer : 90 M » quand on monte, « Ton grade » ou « Contenu dans Légende » quand c'est
  acquis ; la bulle liste tout ce que donne le grade ; l'achat demande confirmation), TES COMMANDES
  (une carte par commande avec son icône et ce qu'elle fait ; débloquée, un clic la lance et la
  seconde ligne dit son état — vol, vision nocturne, demandes de téléportation ; verrouillée, elle
  est grisée et dit le grade qu'il faut), CE QUE DONNE CHAQUE GRADE (`ROWS` : un avantage par ligne,
  les valeurs Joueur · Héros · Légende · Divinité, celle de Premium, et la sienne en pastille
  « TOI : 10 »), et POUR TOUS (`TEXT` : les commandes de tous, avec ce qui reste au joueur).
- **La Boutique** : la section GRADES : DU CONFORT, POUR TOUJOURS ouvre l'onglet, avec les quatre
  mêmes cartes ; clic droit, la page des grades.
- **La recherche de l'onglet Acheter** trouve « Grade Héros »... et « Premium 30 jours », avec le
  bandeau jaune qui mène à la Boutique.
- **La liste des joueurs** (touche Tab) : le pseudo prend la couleur du grade, suivi d'une
  pastille « HEROS », « LEGENDE+ » (avec Premium) ou « PREMIUM », avant celle de la faction.
- **L'Ender Chest agrandi** : l'écran de coffre du kit (`KitChestScreen`), jusqu'à sept rangées,
  avec l'icône de l'Ender Chest et la consigne « Agrandi par ton grade » (types de menu
  `dohy:grade_ender_4` à `_7`).

## La renaissance des métiers (lot 15, 2026-11-20)

- **La page Métiers** : une section RENAISSANCE en tête de la fiche. Avant le niveau 100, la carte
  « Renaissance n » est grisée avec sa barre vers le 100 (« Encore 12 niveaux ») ; au 100, elle
  s'allume (« Retour au niveau 0 », « Bonus total : +20 % ») et demande confirmation. Après une
  première renaissance, une carte dorée dit le bonus acquis (pastille R2). La fiche du métier dit
  « NIVEAU 12 · R2 » et, dans TES BONUS, la ligne de la renaissance ; les onglets « R2 NIV. 12 » ;
  les déblocages restent verts, les primes et les récompenses du tour repartent de zéro.
- **Partout ailleurs** : le rang à côté du métier dans la barre d'XP (« Fermier R2 12 »), les
  notifications d'XP et de niveau, les cartes de l'accueil (« R2 · NIV. 12 ») et `/metiers`.

## Les bots de farming (lot 13, 2026-11-20)

- **Le menu du bot** (`FarmBotMenu`, vue `dohy:farm_bot`, clic droit sur son bot la main vide ;
  il ne répond plus à plus de 12 blocs) : en tête ÉTAT (dans sa couleur : Récolte, Range sa
  récolte, Attend que ça pousse, Rejoint sa zone, Coffres pleins, Sac plein sans coffre, Pas de
  zone, En pause), RÉCOLTES et SAC (en rouge quand il est plein). Puis SA ZONE (sa taille et ses
  coins, clic droit pour l'effacer ; les cultures mûres qu'il voit ; la télécommande : la relier à
  ce bot, ou en acheter une), SES COFFRES (« n / 6 » : une carte par coffre lié, avec sa position
  et sa distance, la pastille PLEIN s'il l'était au dernier passage, clic droit pour le délier ;
  puis la consigne pour en lier un), SON SAC (`TILES` : une vignette par objet, le total en
  pastille) et ACTIONS (pause ou reprise, vider maintenant, prendre son sac, ranger le bot, avec
  confirmation).
- **Le sous-titre** dit ce qui manque : la zone, puis un coffre ; ensuite, ce que fait le bot.
- **La Boutique** : la section BOTS DE FARMING, après les potions : le bot et la télécommande.
- **Les objets** : leur icône et leur bulle ; un bot rangé dit aussi sa zone et ses coffres.
- **Dans le monde** : le bot, un petit robot de ferme sur chenilles, chapeau sur la tête et houe
  en main (il la lève à chaque récolte). Télécommande en main : le contour de la zone en
  étincelles, les coffres liés en points verts, un premier coin en attente en lueur blanche.

## Les mines de la Terre (lot 14, 2026-11-20)

- **L'onglet Mines** de la faction (`MineMenu`, vue `dohy:faction_mines`, sur une carte de la
  Terre ; la pastille de l'onglet compte les mines) : en tête MINES, PAR HEURE et COFFRE. Puis
  CAPTURE EN COURS (la balise, le temps qui reste, une barre de progression ; grisée et « En pause »
  loin de la balise), TES MINES|n (une carte par mine : son minerai en icône, la ressource et le
  pays, ce qu'elle verse par heure, la pastille RANG ; en orange celle qu'une nation reprendrait ;
  la bulle dit la date de capture ; un clic la rend, avec confirmation), LES PLUS PROCHES (six
  mines, leur direction et leur distance, qui les tient, ce qu'elles verseraient) et COMMENT FAIRE
  (`TEXT`).
- **La banque de faction** : une section COFFRE DE LA BANQUE|n / 54 (`TILES`, une vignette par
  pile, le nombre en pastille ; un clic prend la pile ; « Tout prendre ») et la statistique COFFRE.
- **La vue d'ensemble** : une carte Mines dans TERRITOIRE (le nombre de mines, l'argent par heure).
- **La Boutique** : la section MINES DE LA TERRE, après les bots, avec la balise de concession
  (seulement sur une carte de la Terre).
- **La guerre** : la bulle d'une nation dit la mine qu'elle reprendrait ; une carte « Mine en jeu »
  rejoint celle du pays en jeu.
- **Dans le monde** : la balise (un socle de métal, un mât d'acier, une lampe ambre, un fanion
  orange frappé d'une pioche), la barre de capture en haut de l'écran, l'annonce de la mine dans
  la barre d'action, et le titre de la capture.

## La riposte contre les nations (lot 16, 2026-11-20)

- **L'écran de la guerre** (`WarMenu`, vue `dohy:guerre`) : la statistique PUISSANCE (rouge
  au-delà de 50, orange au-delà de 35) entre GUERRE et COFFRE ; la section LA COALITION CONTRE TOI
  (une carte par nation — sa bannière, « Alliée aux Corbeaux », son humeur en barre, la pastille
  PACTE — et une carte du pacte ou de l'assaut commun ; la bulle explique la coalition) ; la
  section TA CONTRE-OFFENSIVE, sans guerre en cours (jusqu'à quatre nations, d'abord celles qui te
  doivent quelque chose : ce qu'elles te doivent, le butin estimé de leur place forte, la pastille
  GUERRE ; un clic demande confirmation ; grisées avec leur raison : « Vaincue, elle se relève »,
  « En trêve ») ; l'heure de l'assaut d'une guerre que tu as déclarée s'intitule SA RIPOSTE.
- **Les nations** : les pastilles ALLIÉE et TE DOIT ; la bulle ajoute ce qu'elle te doit, son
  pacte, ce qu'elle a appris, sa défaite, et la commande pour lui déclarer la guerre.
- **Leur place forte** : la carte « Si elle tombe » (« Ce qu'elle t'a pris + 30 % de son
  trésor » ; la bulle détaille ce qu'elle rendra, et son alliée).
- **Ta base vue par elles** : les cartes « Ta puissance » (une étoile du Nether, la barre, le détail
  en bulle) et « Ce qu'elles ont appris » (la nation qui te connaît le mieux et sa leçon ; la bulle
  les donne toutes).
- **L'encyclopédie** : la fiche « La guerre » gagne Ta contre-offensive, Elles apprennent et Les
  coalitions.
- **Dans le monde** : les soldats du contingent allié portent les couleurs de leur nation, et la
  barre de l'assaut les deux noms (« Assaut des Corbeaux et de Kraken »).

## La fidélité (PalaLoyalty, 2026-11-28)

- **Le calendrier** (`DailyRewardScreen`, vue `dohy:loyalty`) : l'écran `UIDailyReward` de
  PalaLoyalty au style du kit. L'en-tête FIDELITE et sa phrase ; TA PROGRESSION en sept segments
  (vert : récupéré, jaune qui pulse : à récupérer, gris : à venir), la fin du cycle à droite et le
  compteur x/7 ; six cartes sur trois colonnes, puis la grande carte du septième jour sur son motif
  rouge. Chaque carte porte le ruban du jar à cheval sur son bord (vert, gris ou rouge, JOUR I à
  VII), l'icône du gain, l'argent et les objets (leurs noms écrits par le client), et en bas
  RECUPERER, DEJA RECUPERE avec une coche, ou le cadenas et DISPONIBLE DANS 3h:12min (2j 03h plus
  loin). La bulle détaille le gain ; un clic sur une carte verte, ou Entrée, récupère ; la carte
  s'illumine quand le serveur confirme.
- **Le menu principal** passe à six cartes (la carte « Fidélité » rejoint la liste des choses à
  faire) : une rangée si les noms tiennent, sinon deux rangées de trois.
- **Dans le monde** : le Gashapon (`GashaponRenderer`), son modèle de PalaLoyalty, sa texture animée
  et ses animations, et sa musique d'attente (`GashaponSound`). Description : `PALAMOD.md` § 52.

## Les maîtrises (Yggdrasil, 2026-11-28)

- **L'Atelier des maîtrises** (`MasteryScreen`, vue `dohy:masteries`) : l'écran `YggdrasilScreen`
  au style du kit, 540 × 340. À gauche, la toile de l'arbre : on l'attrape pour la déplacer, la
  molette zoome autour de la souris (30 à 160 %), VUE D'ENSEMBLE remet tout l'arbre en vue ; le
  zoom et la place sont gardés d'une ouverture à l'autre. Le cœur (la gemme) au milieu, les quatre
  voies autour, reliées à angle droit ; un nœud a la forme de son palier (losange, carré, étoile,
  les images du jar), la couleur de sa voie une fois acquis (et une coche), sombre et lumineux sur
  son bord quand il s'ouvre, gris avec un cadenas sinon. LA VOIE DU … au bout de chaque voie. À
  droite, la fiche : la voie, l'icône, le nom, le palier, la description, les prérequis (coche ou
  croix), le coût et ce qu'on a, et le bouton DEBLOQUER — survolé ou maintenu, MAINTENIR POUR
  DEBLOQUER... et sa jauge (0,8 s) — ou MAITRISE ACQUISE, ou la raison du refus. La fiche du
  cœur : les gemmes, x / 28 maîtrises, les bonus actifs, d'où viennent les gemmes, et
  REINITIALISER avec son prix et une confirmation. TES GEMMES en haut à droite. Hors d'un atelier,
  LECTURE SEULE en tête de la toile.
- **Le HUD du Grand cristal** (`CrystalHud`) : une carte du HUD en haut, sous les barres de boss —
  l'icône du cristal, EVEIL DU CRISTAL et PALIER x/4 avec sa jauge près d'un cristal, SURCHARGE et
  EVENT DANS 1:42, EVENT EN COURS, l'évènement à sa couleur et FIN DANS 18:20 (partout), EVENT
  TERMINE et le repos près du cristal.
- **L'accueil** : la carte « Grand cristal » de l'agenda (sa charge, sa surcharge, l'évènement
  éveillé ou son repos) ouvre l'arbre en lecture seule. Description : `PALAMOD.md` § 54.

## La Fonderie ancestrale (PalaFoundry, 2026-11-28)

- **L'écran de la forge** (`FoundryScreen`, vue `dohy:foundry`) : `UIFoundryForge` du jar, sa
  maquette de 1920 × 1080 divisée par trois (640 × 360), qui remplit la fenêtre sans la marge des
  autres écrans (trois pixels par unité en 1920 × 1080). Le fond quadrillé du jar au milieu ;
  « FONDERIE » et « ANCESTRALE » (étirée à la même largeur) en haut à gauche ; en haut à droite le
  cadre PREREQUIS (la maîtrise, un cadenas rouge ou une coche verte, sa voie et son niveau dessous
  quand elle manque) et les six ingrédients en losanges (l'objet, « x12 » en rouge s'il en manque,
  le nom sur trois lignes au plus, l'infobulle au survol). Au-dessus du carrousel, le nom de la
  recette, contouré de la couleur de sa voie : l'ancien s'en va, puis le nouveau arrive. Le carrousel : les recettes en losanges
  sur un arc, la choisie au milieu et grande, un cadenas sur celles qui sont fermées ; flèches,
  molette, gauche et droite (Q et D), tirer, cliquer une voisine. En bas, les deux flèches et
  FORGER (l'image du jar ; cadenassé, grisé ou prêt ; Entrée et Espace).
- **Le rituel** : l'interface s'efface, la lave monte sous les losanges, les ingrédients
  s'allument et volent dans le losange, l'anneau de runes tourne de plus en plus vite et la foudre
  tombe pendant qu'il chauffe du gris au blanc, il se contracte, tout se fige, puis l'éclair,
  l'onde, les étincelles et les éclats, les fissures, les rayons d'or ; « OBJET FORGÉ » (l'image
  du jar, son reflet), l'objet dans l'or (infobulle au survol), le nom dessous, et RÉCUPÉRER qui
  ramène au carrousel.
- **La cinématique** : la vidéo du jar en plein écran (149 images), entière à la première
  ouverture de la partie, sa fin seulement ensuite ; « Clic pour passer ». Les sons du jar ; la
  musique en boucle tant que l'écran est ouvert, plus basse pendant le rituel. Les refus sont des
  notifications par-dessus l'écran, un titre court et son détail. Description : `PALAMOD.md` § 55.

## Les quêtes du jour et les jetons de métier (PalaJobs, 2026-11-29)

- **Dans la page Métiers**, en tête, avant la renaissance (pas d'écran à part ; PalaJobs les
  montrait dans son interface des métiers) :
  - **QUÊTES DU JOUR** : les trois quêtes, les mêmes sur chaque onglet — l'icône du jar, le nom, la
    description, le compte et l'XP (« 1 200 / 5 000 · +178 XP »), la barre à la couleur du métier
    (le métier est dans la bulle), verte une fois faite (« FAITE »). Pas de pastille avant : le nom
    garde la largeur. Une quête à donner porte « Donner » : un clic donne ce que le joueur porte, la
    bulle dit combien il en a. La quatrième carte est l'**assiduité** (+N %, sa barre sur 3 %,
    l'heure des nouvelles quêtes).
  - **JETONS** : ceux du métier affiché (le titre compte ceux des autres métiers). Fermé, un jeton
    montre l'hexagone de son métier (l'icône du jar), le métier, son niveau et « Ouvrir ». Ouvert, il
    laisse place à ses trois récompenses, au liseré de la rareté tirée (vert, bleu, violet) : la
    liasse de billets pour l'argent, les orbes pour l'XP, ou l'objet lui-même (« x10 · Épique ») ;
    « Choisir » en prend une. La barre latérale compte les jetons pas encore pris sur « Métiers ».
  - Le cartouche du haut ajoute « QUÊTES DU JOUR n / 3 », et le bonus de la fiche compte
    l'assiduité.
- **Les notifications** (le kit, par-dessus le jeu) : une quête finie (« QUÊTE DU JOUR », son nom,
  l'XP gagnée), l'assiduité gagnée (« ASSIDUITÉ »), un jeton reçu (« JETON DE MÉTIER », l'hexagone
  du métier). Une ligne dans la barre d'action tous les dix pour cent d'une quête.

## Les contrats d'exploration (2026-11-29)

- **Dans la page Contrats**, après le contrat de la semaine (et le parcours NTM), sur une carte de
  la Terre seulement :
  - **EXPLORATION** (`ROWS`) : une ligne par destination — l'icône de l'éloignement (boussole,
    carte, longue-vue), le nom du lieu, « Proche · France · 521 m au sud-est », la récompense
    (« premiere visite » quand le lieu est nouveau), la pastille de l'argent, le liseré à la couleur
    de l'éloignement (vert, bleu, violet) et une barre qui se remplit à l'approche. Atteinte, la
    ligne passe au vert (« ATTEINTE »). Clic droit : changer de destination, une fois par jour ; la
    bulle dit les coordonnées, le repère de l'atlas et le rayon de 48 blocs. Sans destination (le
    joueur n'est jamais venu sur la carte), une carte grise le dit.
  - **CARNET DE VOYAGE** (`GRID`) : les lieux au carnet sur ceux de la carte (sa barre), le
    prochain palier (le compte, la prime ; la bulle donne l'échelle des six, ✔ pour ceux payés), les
    deux derniers lieux et leur pays.
  - La pastille « Contrats » de la barre latérale ajoute les destinations à atteindre.
- **Dans l'atlas** (`client/atlas`) : les destinations sont des points de passage comme les
  autres sur la minicarte, la grande carte et à l'écran, à la couleur de l'éloignement ; à l'écran
  elles se voient de toute distance. Leur bulle sur la grande carte dit « destination du jour » et
  un clic ne les ouvre pas à la modification.
- **Les notifications** : « DESTINATION ATTEINTE » (le lieu, l'argent, l'XP, « 1re visite »),
  « CARNET DE VOYAGE » (un lieu de plus, son pays et le compte ; une seule à la fois, la suivante
  la remplace), et la prime d'un palier. Une ligne dans la barre d'action pour chaque lieu au
  carnet.

## La lisibilité des menus (2026-11-29)

Demande : « épure et facilite la lecture des menus, que ce soit compréhensible ».

- **Les légendes** (`Ui.CAPTION`, police `dohy:caption` : Montserrat Bold, en capitales, 4 unités)
  remplacent la police pixel dans les petites étiquettes des menus : chiffres des cases du haut,
  intertitres de la barre latérale, pied (niveau global, ÉCHAP), compteurs des sections et des
  onglets, rangée « Aller à », légendes sous les barres, pastilles, fiche d'un métier, échelles et
  étiquettes des courbes, commerce (catégories, prix à l'unité, quantité, total, cours), familier,
  fondation d'une nation. La police pixel tombait à un pixel par texel jusqu'à 5,3 unités (sept
  pixels de haut en 1080p) ; Montserrat reste nette à toute échelle, à la même largeur en 1080p.
  La légende s'écrit en capitales comme la police pixel (« 7 j » s'affiche « 7 J ») ; la mesure
  passe par le même chemin que le dessin (`Ui.text`). Les machines gardent la police pixel de leurs
  intertitres.
- **Le texte secondaire** (`Theme.MUTED`) passe de #8B8E95 à #9B9EA5 : 5,7 pour 1 de contraste
  sur une carte au lieu de 4,7. Les intertitres de la barre latérale et les rappels discrets
  prennent `Theme.HINT`.
- **Les pastilles** (`MenuScreen.badgeColor`) : neutres, grises et sans halo, pour une simple
  étiquette — multiplicateur (x2), part (0/3), durée (7 J, 24 H), pourcentage, niveau, rang (R2,
  P1), palier, gain (+7 ELO, un montant), NOUVEAU, EXCLUSIF, UNESCO… Le rouge reste aux nombres à
  traiter et aux alertes, le jaune
  à PRET (et aux lois tolérées), le vert à l'acquis. En liste, un montant (avec « $ ») se lit
  comme une valeur à droite, plus en pastille de couleur.
- **Les montants courts** (`MoneyFormat.shortForm`, HUD et chat compris) perdent leurs zéros
  inutiles : 9k, 1.5M, 110k ; 27.28k et 1.24M gardent leurs décimales.
- **Les pluriels** s'accordent (`util.Plural`) : « 2 charges », « 1 pièce », plutôt que
  « charge(s) » dans les menus : banque, boutique, musée, collections, pass, améliorations, nation
  (vue d'ensemble, territoire, organisation, diplomatie, technologies, entreprises, guerre,
  notation, rapport d'absence), marché noir, coffre de vente, golem, monture, donjons, mine
  dimensionnelle, laboratoire, plans, guide de l'XP.
- **Page par page** :
  - Contrats : la récompense n'est écrite qu'une fois (à droite ; le montant exact en bulle) ;
    la commande de trixium tient en « 0 / 256 · sur toi : 0 · serie 0 / 7 » (le prochain
    changement en bulle) ; les cases du haut disent « Nouveaux contrats » et « Nouvel hebdo » ;
    les délais perdent leur « 0 min ».
  - Accueil : chaque métier annonce son prochain déblocage, « Au niv. 15 : Excavatrice en
    améthyste » ; le concours Trixium compte « 1.2k trixium ce mois ».
  - Vendre : en liste, ce que la vente rapporte se lit à droite ; « bonus compris » quand le total
    dépasse le prix à l'unité fois la quantité (première vente, demande du jour, booster), « prix
    bas » dans la ligne ; le coffre de vente : « Ferme-le : tout est vendu » ; l'hôtel des ventes :
    « Prix conseillé : 35 000 $ » et ce qu'on en porte.
  - Banque : « $ » sur chaque montant ; plus de pastille rouge « 0 » sur l'assurance (le nombre
    de charges est dans la ligne). Même chose sur la carte de l'assurance de la boutique, où les
    clés disent « Aucune clé » plutôt que la consigne de clic.
  - Kits : un kit prêt porte la pastille PRET (jaune) et dit quand il revient (« Revient tous les
    24 h », « Une seule fois ») ; la durée des autres est une étiquette neutre.
  - Pass : « 4 récompenses en attente », « Fais les quêtes pour monter » ; Succès : plus de « Voir
    le détail » (l'infobulle dit déjà le clic) ; Autel : « +20 000 XP », « CHOISI » sur le gardien
    affiché ; Nation : « Globale 5 (Gouvernement) » ne se coupe plus.

## La navigation en rubriques (2026-12-06)

Demande : « fais une refonte des menus, il y a trop d'onglet et je m'y perd ». La barre latérale
alignait 21 entrées sous six intertitres (Économie, Progression, Personnage, Nation, Aide), et
neuf onglets s'ajoutaient en haut des pages de la nation, quatre en haut du commerce.

- **Sept rubriques** (`client.ui.shell.Nav.SECTIONS`), huit depuis le sélecteur de serveurs du
  2026-12-12 (Serveurs, sous Accueil) : Accueil · Commerce (Acheter, Vendre,
  Boutique, Hôtel des ventes, Banque, Clicker) · Objectifs (Contrats, Pass du mois, Succès,
  Collections, Musée) · Métiers (Mes métiers, Boss de métier) · Personnage (Profil RPG, Grade,
  Kits, Améliorations, Familier, Coéquipier) · Nation (Vue d'ensemble, Territoire, Organisation,
  Diplomatie, Technologies, Entreprises, Économie, Events, Classement, Concours Trixium) · Aide
  (Encyclopédie, Plans).
- **Une seule rubrique dépliée** (`Shell.sidebar`) : celle de la page ouverte, dans un cadre, ses
  pages le long d'un filet, la page ouverte en rouge. Une rubrique fermée montre son icône, son
  nom et un chevron, ou la pastille de la première de ses pages qui attend le joueur (contrats
  restants, récompenses du pass, boss PRET, invendus…). Un clic sur une rubrique ouvre sa première
  page. Le fil d'Ariane dit « Accueil › rubrique › page ».
- **Les onglets de navigation montent dans la barre** (`Shell.lift`) : quand chaque onglet d'une
  rangée mène à une page de la rubrique (`tab:shop`, `tab:faction_claims`…), la rangée disparaît
  du haut de la page et ses compteurs passent à droite des pages (« 3/8 », « DETTE », « 45 % »),
  sauf quand une pastille du serveur s'y trouve déjà. La page allumée est celle de l'onglet
  allumé : une page de détail (une branche de l'arbre, une entreprise) allume sa page mère. Une
  rangée de filtres (catégories, ailes du musée, métiers) reste en haut de la page, et une vue
  sans barre (machine, enclos, garnison) garde sa rangée.
- **Les pages de la nation** ne se montrent qu'à ses membres : le serveur envoie un drapeau
  `@nation` avec les pastilles (`NavBadges`). Sans nation, la rubrique n'a que « Ma nation » (la
  fondation) et le concours Trixium. Le serveur n'ouvre une page de la nation demandée par la
  barre (`HubController.openNationPage`) que si la nation la propose dans sa rangée d'onglets ;
  sinon la page de la nation, qui mène à la fondation.
- **Rien n'est retiré** : chaque page garde sa vue et son contrôleur, le verbe `nav` et la liste
  fermée du serveur restent ; la pastille des invendus passe de l'entrée Commerce à la page Hôtel
  des ventes (`hdv`), et la rubrique Commerce fermée la montre.

## Le menu en icônes et la colonne de l'inventaire au choix (2026-12-11)

Demande : « J'aimerais que le /menu affiche des icônes, comme sur paladium et que je puisse
choisir les onglets qui m'intéresse dans mon inventaire sur la droite, genre en drag and put ».

- **Un seul catalogue** (`ui.Shortcuts`) : les 25 menus (26 depuis le sélecteur de serveurs) qu'un
  clic ouvre, chacun avec son nom, son icône, une ligne de bulle et une couleur, dans l'ordre de
  la barre latérale. Il sert aux icônes du `/menu`, à la palette de l'inventaire et à la liste
  fermée des menus que le client peut demander (`HubController.openTarget`, verbe `nav`,
  `InventoryNav`) : les 24 d'avant, plus la
  **fidélité** et, depuis le 2026-12-12, les **serveurs**, en tête.
- **Le `/menu` s'ouvre sur ses icônes** : une section « MENUS » en tête de l'accueil, mise en page
  `MenuView.ICONS` — une grande icône par menu, son nom dessous, un halo de sa couleur au survol,
  et en haut à droite la pastille rouge de ce qui attend le joueur (contrats restants, pass à
  récupérer, Lucky Pass et boss PRET, jours de fidélité, points RPG, jetons de métier, fiches
  nouvelles, kits prêts, invendus). Les colonnes s'étirent à la largeur (neuf à la taille
  d'origine) ; l'image est posée à un multiple de 16 pixels de l'écran pour rester nette. Le
  tableau de bord (À faire, Tes métiers, Agenda, Économie) suit, en dessous : rien n'est retiré.
- **Les icônes** : les cinq de la colonne d'origine (`inv_*`) restent celles de la maquette ; les
  vingt et une autres (la boussole des serveurs comprise) et le crayon sont du pixel art en
  16 × 16, agrandi à 64 × 64, dessiné par `tools/menu_icons.py` (`--check` dit si les PNG sont à
  jour, `--preview` en fait une planche).
- **La colonne de l'inventaire se compose** (`KitInventoryScreen`) : le crayon, à gauche du « ? »,
  ouvre à côté de la colonne la palette des 26 menus (« RACCOURCIS », cinq par rangée). On y
  prend une icône et on la **glisse** sur une case : elle s'y pose (déjà dans la colonne, elle
  change de case). Une case glissée sur une autre les **échange** ; glissée hors de la colonne,
  elle **s'enlève**, comme avec sa petite croix. Un simple **clic** dans la palette pose le menu
  dans la première case libre, ou l'enlève s'il y est déjà (colonne pleine : il faut glisser sur
  la case à remplacer). « PAR DÉFAUT » remet la colonne d'origine (shop, contrats, banque, nation,
  métiers). Les menus déjà dans la colonne sont grisés et cochés ; une case vide montre un « + »
  pendant l'édition, rien sinon. Le crayon, vert pendant l'édition, la referme.
- **Gardée sur la machine du joueur** (`client.ui.ShortcutPrefs`) : `dohy_ui/raccourcis.json` dans
  le dossier du jeu, écrit à chaque changement, comme les réglages de l'atlas ; un menu retiré
  depuis laisse sa case vide. Elle le suit donc d'un serveur à l'autre, pas d'un PC à l'autre.
- **Sur un petit écran**, la palette passe à gauche du fond si la droite manque de place, et sinon
  le tout glisse vers la gauche le temps de l'édition. Un clic dans la palette n'est jamais pris
  pour un lancer d'objet.

## La galerie du clicker (2026-12-11)

Le bouton GALERIE, en haut de la colonne de gauche de `ClickerScreen`, met à la place du centre
et de la droite le panneau `ClickerGallery` : la boîte de la pochette (dos de carte, prix ou
« OFFERTE », bouton OUVRIR qui respire quand une pochette offerte attend, collection et chance de
chaque rareté), les filtres TOUT, IMAGES, VIDÉOS, puis les cartes, sept par rangée en 3 × 4, qui
défilent à la molette. Deux fenêtres passent par-dessus tout l'écran (la croix du clicker se
cache) : la carte qui sort d'une pochette, qui grandit, se retourne et prend la couleur de sa
rareté, avec VOIR, ENCORE et FERMER ; et la visionneuse, opaque, qui montre l'image sans la
déformer ou lit la vidéo (lecture et arrêt, temps, barre, son), avec précédente et suivante
(flèches du clavier aussi). Échap ferme la fenêtre ouverte, pas le clicker. Les fichiers viennent
d'un pack chargé tout seul depuis le dossier `dohy_galerie` du jeu (`client.gallery`). Règles et
format : `docs/PALAMOD.md` § 31, « La galerie ».

## Le sélecteur de serveurs (2026-12-12)

La boussole du hub de Paladium, sur un seul serveur (`spawn.ServerSelector`, vue `dohy:serveurs`).
On l'ouvre par `/serveurs`, l'icône Serveurs en tête du `/menu`, l'entrée Serveurs de la barre
latérale (sous Accueil) ou la colonne de l'inventaire.

- **La tête** : TU ES (le lieu du joueur), EN LIGNE, ACCÈS (DIRECT avec le grade Héros, PAR LE
  SPAWN sinon).
- **SERVEURS**, en grille : Spawn, Terre, Minage, Landes, Farmland, Arrakis, Donjons, Warzone. Une
  carte : l'objet du lieu, son nom, ce qu'on y trouve (l'heure de la remise des Landes, le prochain
  event pour la warzone), qui s'y trouve. La pastille dit le chemin : ICI (le lieu du joueur, carte
  terminée, sans clic), DIRECT (commande de grade), SPAWN (d'abord le spawn), l'heure du prochain
  event pour la warzone, rien quand on part du spawn. Une carte qui ne se rejoint pas d'ici est
  grisée, la raison en bulle (« Reprends ton portail », « Tu viens du Nether : le passeur t'y
  ramène »).
- **PAR PORTAIL**, en grille, sans clic : Nether, End, Twilight Forest, dimension du Mineur, espace
  (ceux que le serveur a), avec qui s'y trouve et comment on y va.
- **Un clic** prend toujours un chemin qui existait : au spawn, l'écran du PNJ du lieu
  (contremaître, gardien des donjons, écran de la farmland, navette) ou la carte « Les Landes » du
  contremaître ; ailleurs, `/minage`, `/landes`, `/farmland` avec le grade, sinon le spawn ; la
  Terre par le passeur (`SpawnApi.sendBack`) ; la warzone, l'écran des events (sans nation, sa
  fondation). Règles :
  `docs/CONTENU_DOHY.md`, « Le sélecteur de serveurs ».

## Le chantier du coéquipier (2026-12-12)

L'outil de chantier montre une zone au coéquipier ; il la creuse ou la bâtit
(`teammate.SiteMenu`, vue `dohy:teammate_site`). On ouvre le menu d'un clic droit en l'air avec
l'outil, par la carte « Chantier » des ordres du coéquipier, ou `/bot chantier`.

- **La tête** : ZONE (« 7 X 7 », « 1 COIN », « - »), HAUTEUR (AUTO ou le nombre choisi), BLOC (celui
  choisi, sinon celui qu'on tient).
- **EN COURS** (s'il y travaille) : la forme, sa taille et où il en est ; **Arrêter**, avec
  confirmation.
- **LA ZONE** : les coins (A et B, en coordonnées), **Plus haut** et **Moins haut** (hauteur ou
  profondeur ; 0 : celle des coins), **Effacer la zone**.
- **LES ORDRES À GASTON** : Creuser (accent rouge), Sol, Murs, Remplir, Pièce creuse (accent bleu),
  chacune avec ce qu'elle fera dans cette zone (« 7 x 7, 3 de haut », « 72 blocs à poser »).
  Grisée sans zone, sans bloc pour bâtir, sans coéquipier, ou quand le plan est refusé (la raison
  en bulle : « Plus haut que 6 blocs… ») ; « Rien à faire » (terminée) quand tout y est. Un clic :
  il s'y met.
- **LE BLOC À POSER** : les onze blocs les plus abondants de son sac, des coffres et de
  l'inventaire du joueur (« x128 sous la main ») ; un clic le choisit (CHOISI).
- **LUI PARLER** : les phrases du chat et les règles.
- Sans outil : la carte de l'outil (sa recette) et « Gaston le fabrique ».
- **Dans le monde**, tant que l'outil est dans le sac : le contour des coins (blanc ; un seul coin :
  son cube jaune), et le chantier en cours (copié sur l'outil) — son contour rouge pour creuser,
  bleu pour bâtir, et chaque bloc encore à poser, translucide dans une coque bleue (rouge : un bloc à
  casser d'abord). Règles : `docs/CONTENU_DOHY.md`, « Le chantier ».

## Les écrans officiels (2026-12-04)

Demandé le 2026-12-04 : « Pour les interfaces met les toutes a jour selon paladium officiel » ; à
la question, le joueur a choisi « Fonds officiels où ils existent » : là où un jar de Paladium
fourni par le joueur a l'écran, DoHy le reprend à l'identique ; le reste garde le style
Paladium-UI du kit, revu écran par écran. Par lots, chacun vérifié en captures.

### Lot 1 : la machine à croquettes et son livre (GuardianGolem 6.1.0)

- **La machine** (`GolemFoodScreen`, `UIFoodMachine` du jar) : le fond illustré de 1257 × 926
  (le titre « Machine à Croquette » est dans l'image), la jauge de lave qui monte du bas sous son
  cadre doré, le feu qui se voile pendant la fournée (`fireTick / 7`), le bouton du livre (et son
  survol). Zephyr-UI dessine dans un plan de 1920 × 1080 où les cases sont à 61 unités, quand le
  conteneur du jar les range à 17 pixels d'interface : une unité vaut 17/61 pixel, le fond fait
  350 × 258 et chaque case du menu tombe sur son cadre dessiné. `MachineLayout` gagne la place de
  l'inventaire du joueur (`PlayerGrid`, pas de 17 ici, 18 pour le kit) ; `FOOD_MACHINE` prend les
  places de `ContainerFoodMachine`. Comme chez Zephyr, l'objet d'une case prend la taille de son
  cadre (50 unités, 14 pixels).
- **Ce que l'original n'a pas** : la bulle du feu dit ce que donneront les ingrédients (« Gouter :
  8 croquettes »), ce qui manque (« Il faut de la lave », « Sortie pleine ») et les recettes ; la
  jauge compte les fournées ; une case vide dit ce qu'on y pose. Le panneau du kit de la machine
  (`MachineDesigns.FOOD_MACHINE`) disparaît, remplacé.
- **Le livre** (`GolemRecipeBookScreen`, `GuiRecipeBook` du jar) : les sept pages illustrées
  (texte compris), recadrées sur leur dessin et mises à l'échelle comme les écrans du kit ; les
  flèches à 37 % et 60 % de la largeur, 78 % de la hauteur, comme l'original ; la molette tourne
  aussi les pages. Échap ou la touche d'inventaire ramène à la machine, dont le menu est resté
  ouvert.
- **Images** : `tools/guardiangolem_assets.py --import GuardianGolem-6.1.0.pala` (la CI fait
  `--check`). Les grands fonds passent en 256 couleurs (median cut, tramage de Floyd-Steinberg,
  transparence franche) : 2 Mo pour les dix-neuf images, au lieu de 9.
- Vérifié en captures (v57) : l'écran officiel s'ouvre avec ses cases aux places du jar (0 :
  126,88 ; 1 à 3 : 177, 211, 244 ; sorties 126/143 × 119/136 ; inventaire 126,163 au pas de 17,
  barre 218), les objets dans leurs cadres, le feu et le livre ; le livre s'ouvre, tourne ses
  pages à la molette (page 3 : « 1er ingrédient est le fibre »), ses flèches aux coins du
  parchemin ; refermé, il rend la machine, menu ouvert, qui a continué sa fournée (88 puis 96
  croquettes).

### Lot 2 : la boîte à golem (GuardianGolem 6.1.0)

- **L'écran** (`GolemBoxScreen`, `GuiBoxContainer` du jar) : 452 × 254 pixels d'interface, le
  fond illustré étiré dessus (titre « Boite à Golem » compris), les cases de `ContainerBox`
  (`MachineLayout.GOLEM_BOX`) : les trois mini golems dans leurs cadres, trois croquettes et une
  sortie, puis quatre sorties, chacune dessinée à 2 pixels de son objet (la case à croquette tant
  qu'elle est vide), l'inventaire à droite au pas de 19.
- **Les boutons du jar** : la croix au-dessus de chaque mini golem le rend dans l'inventaire de
  celui qui clique (`GolemBoxBlockEntity.BUTTON_TAKE`, comme une prise à la main ; l'original
  le changeait en pierre, sans vérifier qui) ; les quatre métaux (`BUTTON_METAL`) choisissent la
  production parmi ceux que les golems savent faire : sombre s'ils ne savent pas, en survol pour
  le métal choisi, comme `GuiTexturedButton`. Le clic accroupi sur la boîte reste.
- **Ce que l'original n'a pas** : les bulles (ce que rend chaque métal, le temps avant la
  prochaine production, ce qu'on pose dans une case vide). Le panneau du kit de la boîte
  (`MachineDesigns.GOLEM_BOX`) disparaît, remplacé.
- Vérifié en captures (v58) : cases aux places du jar (golems 107/173/235,95 ; croquettes
  82/107/132,144 ; sorties 157,144 et 82 à 157,182 ; inventaire 198,144 au pas de 19, barre 206) ;
  deux golems qui savent faire jusqu'au titane : le bouton titane le choisit, le paladium est
  refusé (sombre à l'écran) ; la croix du deuxième golem le rend dans le sac, celle d'une case
  vide ne fait rien.

### Lot 3 : les écrans du jeu (PalaMod 10.3.0)

À la question, le joueur a choisi « Oui, parchemin rouge » pour les écrans du jeu : PalaMod
remplace les images de leurs fonds par les siennes (huit fois plus fines, sur la disposition de la
1.7.10), et laisse les écrans eux-mêmes au jeu. DoHy fait pareil, dans son namespace `minecraft`.

- **Les fonds** (`tools/paladium_containers.py --import PalaMod-10.3.0.jar`, la CI fait `--check`) :
  coffres (coffre, grand coffre, tonneau, coffre de l'Ender, chariot), établi, four, entonnoir,
  distributeur (et dropper), balise : leur disposition n'a pas bougé depuis la 1.7.10, les fonds
  passent tels quels. Le haut-fourneau et le fumoir prennent celui du four ; la boîte de shulker,
  le haut d'un coffre de trois rangées puis son inventaire. La flamme et la flèche du four,
  dessinées à droite du fond comme en 1.7.10, deviennent les images séparées du jeu
  (`container/<four>/lit_progress` et `burn_progress`). Les grands fonds sont lissés (`.mcmeta`) :
  l'écran les réduit.
- **Les écrans** : ceux du jeu, avec leur livre de recettes, leurs cases, leur flamme et leur
  progression. `KitChests` et `KitWorkstations`, qui les redessinaient au kit (en-tête et icône du
  bloc visé, croix, cases arrondies, intertitres), sont retirés : chez Paladium, seuls les fonds
  changent. La croix fermait l'écran comme Échap ou la touche d'inventaire, qui restent.
- **L'inventaire** : le fond de PalaMod n'est pas le parchemin rouge (`inventory2.png` ne sert qu'à
  sa super table de craft) mais `inventory.png` : le bois, les lianes et le P de Paladium (677 ×
  677, passé à 1024). Sa disposition date de la 1.7.10 : la grille de craft, sa flèche et le
  résultat sont reposés aux places de la 26.2 avec leurs ombres (+10, −8 ; le fond est reconstruit
  le long de sa bande claire, en diagonale), le cadre du personnage perd 3 pixels de large et la
  seconde main a sa case (celle du résultat). `KitInventoryScreen` dessine ce fond au lieu de son
  panneau, « Fabrication » à la place du jeu ; les boutons de DoHy restent : MENU et « ? » au-dessus
  à droite, PASS et LUCKY sous le craft, les cinq raccourcis à droite.
- **Restent au kit** : la table d'enchantement, l'enclume et l'alambic (`KitStations`, sur les
  dessins de PalaVanillaGui, comme convenu) ; la meule, la table de forgeron, le tailleur de pierre,
  le métier à tisser et la table de cartographie (PalaMod n'a pas leurs fonds). Pas repris : le
  cheval (ses cases sont des images à part en 26.2, celles de la 1.7.10 sont dans le fond) et le
  villageois (l'écran a changé de forme).
- Vérifié en captures (v59) : coffre, grand coffre, four et haut-fourneau allumés (flamme et flèche
  de PalaMod, livre de recettes du jeu), établi, entonnoir, distributeur, boîte de shulker et balise
  (pyramide de quatre niveaux : boutons, paiement avec le lingot de netherite de la 26.2 à gauche
  des quatre de PalaMod) s'ouvrent sur l'écran du jeu et le fond de PalaMod ; l'inventaire sur le
  bois et les lianes, l'armure, le bouclier dans la case de la seconde main, le personnage dans
  son cadre et les boutons de DoHy autour.

### Lot 4 : l'écran du golem et son stockage (GuardianGolem 6.1.0)

- **L'écran du golem** (`GolemMainMenu`, `GolemMainScreen` ; `ContainerGolem` et
  `GuiContainerGolem` du jar) : 422 × 227 pixels d'interface, le fond illustré étiré dessus (titre
  « Golem » compris). Le golem dans son cadre, pieds en 113, 173 à l'échelle 27, le regard tourné
  comme dans le jar ; la barre de niveau (`progress`, coupée à 157 + 1,9 pixel par pour cent ;
  `progress_full`, rouge et orange, au niveau 40) sous son cadre à chaînes, « Niveau n (xp/suivant) »
  ou « (Niveau max) » au-dessus ; les dégâts (entiers) et la vie à côté de l'épée et du cœur ;
  l'inventaire du joueur aux places du jar (171, 127 au pas de 18, barre en 185).
- **Les cases du golem** : dans le jar, la liste blanche, le renommeur et trois cosmétiques
  restaient posés dans le golem. Ici, la liste blanche et le nom se posent comme on les présente
  au golem : un clic sur la case avec une liste blanche tenue à la souris en copie les noms (la
  liste reste à la souris, comme d'un clic sur le golem) ; un clic avec une étiquette renommée
  donne son nom au golem et l'use, comme sur un animal (le renommeur du jar n'est pas porté).
  L'écran se rouvre à jour ; la case montre la liste ou l'étiquette tant que le golem en a une, et
  la bulle les noms ou le nom. Le nom passe par la pierre (`GolemData.name`). Les trois cases des
  cosmétiques (chapeau, apparence, particules) sont assombries : Berskar n'a pas ces cosmétiques.
- **Les boutons du bas** (`GolemNav`, `GuiTexturedButton` du jar) : l'arbre, les choix (l'icône
  « menu ») et le stockage, 32 × 27, à 40 pixels l'un de l'autre, à cheval sur le bas du fond ; le
  stockage seulement avec la compétence Stockeur, comme dans le jar. Les choix sont grisés tant
  qu'aucune compétence à choix n'est acquise ; les points à dépenser sont en pastille sur l'arbre.
  L'arbre et les choix restent des pages du kit ; leur onglet « Golem » rouvre cet écran.
- **Le stockage** (`GolemStorageMenu`, `GolemStorageScreen` ; `StorageContainer` et
  `GuiStorageContainer`) : 356 × 257, les 16 cases en carré de 4 × 4 (142, 68 au pas de 19), au lieu
  du coffre de deux rangées aux deux cases fermées ; l'inventaire au pas de 19 (98, 158 ; barre en
  218) ; les mêmes boutons, centrés sur 150. Un écran trop court pour eux (1080 pixels à l'échelle
  4) les remonte sur le bas du fond.
- **Ce que l'original n'a pas** : les bulles du portrait (nom, propriétaire, points, chargement,
  nourriture), des dégâts exacts, de la vie en cours, des cases et des boutons. L'ancienne page
  d'accueil du kit (`GolemMenus.Main`) n'est plus qu'un renvoi vers cet écran.
- Vérifié en captures (v60) : un golem de niveau 12 (700/1789 XP, 3 points, Stockeur) ; l'écran
  s'ouvre avec le golem dans son cadre, la barre, les dégâts et la vie, l'inventaire dans les cases
  du fond, la pastille 3 sur l'arbre ; une étiquette « Titan » le renomme (l'étiquette s'use, la
  barre de boss suit, le nom passe dans `GolemData`) ; une liste blanche « Alice, Bob » est copiée
  et retourne au sac ; les boutons ouvrent le stockage (fer et diamants dans le carré de 4 × 4),
  l'arbre et les choix ; l'onglet « Golem » de l'arbre rouvre l'écran ; au niveau 40, la barre
  pleine rouge et orange, « Niveau 40 (Niveau max) ».

### Lot 5 : l'arbre de compétences du golem (GuardianGolem 6.1.0)

- **L'écran** (`GolemTreeScreen` ; `GuiGuardianGolemTree` et `GuiTreeItem` du jar) : le plan de
  1920 × 1080 du kit vaut l'écran du jar à l'échelle 2 (deux unités par pixel d'interface). Le fond
  de lave (640 × 1008 pixels du jar, l'image à moitié de sa taille) glisse à la souris derrière la
  fenêtre du jar (de 20,57 à 82,57 % de la largeur, de 23,61 à 83,61 % de la hauteur), dans les
  bornes du jar, ouvert au même endroit (`currentY` 150) ; le cadre « Arbre de Compétences » par-dessus.
- **Les compétences** : chacune à sa place de `ModGuardianUpgrades` (Golémancie en 300, 300 ;
  utilitaire vers le haut, guerre et fermier vers le bas), une case de 22 pixels agrandie de 1,2,
  allumée si le golem l'a (`slot`, sinon `slot_off`, et leur survol), l'icône du jar dedans ; un
  trait d'un pixel vers la compétence parente, blanc si elle est acquise, noir sinon. Les points de
  capacité en bas à droite, comme dans le jar ; les trois boutons du bas (choix et stockage par les
  onglets de la page). Les six compétences du jar que Berskar n'a pas (alerte, démembrement,
  multiplication 1 à 3, autocrafteur) n'y sont pas.
- **Ce qui ne change pas** : les données et l'achat restent ceux de la page du kit
  (`GolemMenus.Tree`), dont cet écran remplace le dessin (`UiClient` : une page du kit peut avoir
  son écran). Un clic sur une compétence disponible l'achète (un clic par quart de seconde, comme
  le jar) ; Golem fou ferme l'écran. Effacement arrière : l'écran du golem.
- **Les onglets des pages du golem** : « Comportement » n'est offert qu'une fois une compétence à
  choix acquise (jusqu'au lot 6, qui l'offre toujours), et un nouvel onglet « Stockage » avec
  Stockeur (`GolemMenus.StorageTab`), comme les boutons de l'écran du golem.
- **Ce que l'original n'a pas** : la molette fait défiler ; la bulle d'une compétence dit ce
  qu'elle fait, son coût, et si elle est acquise, à acheter ou ce qu'il faut d'abord.
- Vérifié en captures (v61) : l'arbre s'ouvre depuis l'écran du golem, Golémancie en haut de la
  fenêtre et les voies guerre et fermier dessous ; l'achat d'Innovant l'allume (3 points, puis 2) ;
  la molette fait monter jusqu'à la voie utilitaire (bulle « Utilitaire, 0 point, Acquise ») et
  descendre jusqu'au bas des voies ; l'onglet du stockage l'ouvre, son bouton d'arbre y ramène,
  l'effacement arrière rend l'écran du golem.

### Lot 6 : le menu des choix du golem (GuardianGolem 6.1.0)

- **L'écran** (`GolemChoiceScreen` ; `GuiChoice` et `GuiChoiceButton` du jar), sur le plan de
  1920 × 1080 comme l'arbre : le fond « Menu Choix » à deux, trois ou quatre cartes selon la
  catégorie (`choice/2`, `3`, `4`), les cartes aux pourcentages du jar (deux : 24,5 et 51,66 % ;
  trois : 20,3, 40,41 et 56,25 % ; quatre en carré : 26 et 51,66 % sur 31 et 53 %), le texte de
  l'option en blanc dans sa carte (à 15 pixels du jar du coin, coupé à 80 % de la largeur), la
  carte choisie (ou survolée) claire ; les cinq catégories en plaques à droite (81,5 %, une tous les
  8,4 % de la hauteur), la choisie claire ; les trois boutons du bas (`width / 2 ± 40`, 95 % de la
  hauteur).
- **Les catégories fermées** : comme dans le jar, toutes les catégories sont là ; celles dont la
  compétence manque ont leurs cartes assombries et sans action. La page du kit
  (`GolemMenus.Choices`) donne donc toutes les catégories, fermées en cartes grisées, et le menu des
  choix s'ouvre toujours : les boutons de l'écran du golem, du stockage et de l'arbre, et l'onglet
  « Comportement », ne sont plus grisés sans compétence à choix.
- **Ce qui ne change pas** : les données et le choix passent par la page du kit, dont cet écran
  remplace le dessin ; l'écran s'ouvre sur la première catégorie ouverte (la première sinon, comme
  le jar). Effacement arrière : l'écran du golem.
- **Ce que l'original n'a pas** : les bulles (l'option, choisie ou non, la compétence qui manque ;
  le nombre d'options d'une catégorie).
- Le texte des cartes et des plaques est à la police du jeu, à la taille du jar (un pixel du jar,
  deux unités), blanc et ombré comme dans le jar.
- Vérifié en captures (v62) : depuis l'écran du golem, « Withers » (deux cartes, l'option 2 choisie
  s'allume) ; « Résistance avancée » (trois cartes, celle du milieu plus étroite, « Aucune
  préférence » par défaut) ; « Magicien » (quatre cartes en carré) ; sans compétence à choix, les
  cartes assombries ; l'onglet de l'arbre et le retour à l'écran du golem.
- **Le gardien du golem** (`GuiGuardianKeeper`) garde l'écran du kit : son fond dans le jar est un
  simple fond gris du jeu, sans dessin de Paladium.

### Lot 7 : l'accueil de la monture (Mount 6.1.0)

- **L'écran** (`MountHomeScreen` ; `UIMountHome` du jar), sur le plan de 1920 × 1080 de Zephyr-UI,
  aux places du jar en pour cent de l'écran : le fond « MONTURE » et ses colonnes (NOM, ÉTAT, XP
  PARTAGÉ, LA MONTURE, NOURRITURE, STATS) ; le nom et la part d'XP dans leurs champs (`field`,
  `field_focused` à l'édition), qu'on change au clavier, Entrée pour valider (4 à 16 caractères
  pour le nom, comme `/mount nom` ; 0 à 100 % pour l'XP) ; l'état, la tête selon la vie ; les trois
  hexagones niveau, XP et vie, remplis par le bas, la valeur au centre ; la barre d'énergie ; les
  compétences de l'espèce, une par ligne avec leur losange ; les boutons rouges de Paladium-UI
  INVOQUER (ou DÉSINVOQUER), NOURRIR et INVENTAIRE, gris quand ils ne servent pas ; la croix ; la
  monture elle-même à droite, de l'espèce équipée.
- **Les données** : une vue à elle (`MountHomeView`, calculée par `MountMenus.homeView`), et ses
  actions (`MountMenus.handleHome` : invoquer, nourrir, inventaire, nom, part d'XP). La page du kit
  (`MountMenus.Home`) reste pour les onglets et les retours de l'enclos et des soins, qui ouvrent
  cet écran ; sans monture équipée, elle le dit comme avant.
- **Ce qui diffère du jar** : NOURRIR donne une croquette (un clic droit remplit), comme la page du
  kit, au lieu d'ouvrir l'écran de nourriture du jar : sur Berskar, les croquettes viennent du sac.
  Ce que l'original n'a pas : les bulles (fiche de la monture, valeurs exactes, ce que fait chaque
  bouton).
- **Images** : `tools/mount_assets.py --import Mount-6.1.0` (la CI fait `--check`), le fond en 256
  couleurs ; les icônes en pixel art ne sont pas lissées.
- Le portrait est un exemplaire de l'espèce créé pour l'écran, jamais ajouté au monde : il reçoit un
  numéro négatif, que le rendu du jeu demande.
- Vérifié en captures (v63) : un Tedarok de niveau 25 (« Eclair », 30 %) ; le nom passe à
  « Tonnerre », la part d'XP à 75 % ; avec 64 croquettes, NOURRIR (clic droit) remplit l'énergie de
  120 à 3 320 et le bouton se grise faute de croquettes ; un Ravirok de niveau 60 (« Plume ») change
  le portrait et la compétence.

### Lot 8 : l'inventaire de la monture (Mount 6.1.0)

- **L'écran** (`MountInventoryScreen` ; `UIMountInventory` du jar), un écran de conteneur : le
  panneau du jar découpé dans son plan de 1920 × 1080 et posé au quart, un pixel d'interface pour
  quatre du fond (395 × 222), soit le dessin du jar au pixel près à l'échelle 4. Les places sont
  celles du jar en pour cent de l'écran, ramenées au panneau : la case de corne sous « CORNES »
  (15,5 %, 31 %) ; « INVENTAIRE MONTURE » et « VOTRE INVENTAIRE » en deux listes de quatre colonnes
  (42,25 et 66,75 %, une case tous les 4,8 % de la largeur, depuis 27 % de la hauteur), les cadres
  du jar (`barn/container/slot`, 4 % de large) ; leurs barres (62,4 et 86,8 %) et le curseur
  (30 % de haut) ; le fondu du bas, sous lequel passe à demi la septième rangée, comme dans le jar ;
  la croix ; la monture équipée à gauche (27 %, 74 %), avec la corne posée dans la case
  (`setHornType`).
- **Le défilement** : la molette fait défiler la liste sous la souris d'une rangée, la barre se
  tire. Dans le jar, l'écran déplace les cases ; en 26.2 leur place est fixée à leur création.
  Chaque case existe donc une fois par place où le défilement peut la montrer (neuf rangées, six
  visibles : quatre fenêtres), tous les exemplaires visant la même case du conteneur ; l'écran
  n'active que ceux de la fenêtre courante, et le serveur n'a pas à la connaître. Le shift-clic
  passe par les premiers exemplaires : de la monture vers le joueur dans l'ordre du coffre du jeu
  (la barre d'abord), du joueur vers la corne puis la monture.
- **Ce qui ne change pas** : le contenu est celui du joueur (`MountData`), lu et écrit en direct ;
  seules les `max(1, cases × niveau / 100)` premières cases s'ouvrent ; une case fermée garde ce
  qu'elle contenait sans qu'on puisse y toucher ; la corne n'est qu'au Dancarok ; à plus de dix
  blocs de la monture, l'écran se ferme.
- **Ce qui diffère du jar** : le jar ne montre que les cases ouvertes. Ici les cases de l'espèce
  qui restent fermées portent le cadenas du jar (`inventory/slot_locked`, celui de la corne hors
  Dancarok), et la bulle dit à quel niveau elles s'ouvrent ; au-delà des cases de l'espèce, une
  case n'apparaît que si elle garde un objet (assombri, un petit cadenas dans le coin). La croix
  ramène à l'accueil de la monture, comme dans le jar ; Échap ferme. Ce que l'original n'a pas :
  les bulles de la corne, des cases fermées et de la monture (nom, espèce, niveau, cases).
- Le sac quitte les coffres du kit (`KitMenus`) pour son propre type de menu
  (`palamod:mount_inventory`), qui envoie l'espèce, le niveau et le nom au client. Le portrait de
  l'accueil et celui de l'inventaire passent par `MountPortrait`, qui pose les pieds de la monture
  à 74 % de la hauteur comme le jar (l'accueil du lot 7 les posait un peu plus haut).
- **Images** : `tools/mount_assets.py` (le fond découpé en 256 couleurs, le fondu et les cases
  lissés).
- Vérifié en captures (v64) : un Dancarok de niveau 50 (18 cases ouvertes, la corne en paladium
  sur le portrait) ; les deux listes à la molette (la monture de deux puis trois rangées, le joueur
  de trois), les curseurs qui suivent ; la bulle d'une case fermée (« S'ouvre au niveau 62 ») ;
  une émeraude dans une case fermée, assombrie sous son cadenas ; au shift-clic, les pierres du
  joueur vont à la première case libre de la monture, les diamants à la barre du joueur (la case
  8 prise, la 7), l'émeraude ne bouge pas ; un Ravirok de niveau 30 (deux cases, la corne gardée
  sous cadenas, les objets d'au-delà sous cadenas, la liste jusqu'à l'émeraude) ; un Tedarok de
  niveau 100 (18 cases) ; la croix ramène à l'accueil.

### Lot 9 : l'enclos de la monture (Mount 6.1.0)

- **L'écran** (`MountBarnScreen` ; `UIBarn` du jar, l'« ÉTABLE »), sur le plan de 1920 × 1080 de
  Zephyr-UI, aux places du jar en pour cent de l'écran : le fond et ses intitulés (TYPE, NOM, ÉTAT,
  LVL ; MONTURE SÉLECTIONNÉE ; VOTRE MONTURE) ; la liste des montures (3,28 à 34,53 % de large,
  24,72 à 87,04 % de haut, une ligne tous les 7,592 %), chaque ligne avec l'icône de son espèce, son
  nom, sa tête selon la vie, son niveau et trois boutons (récupérer la gemme, soigner, équiper), la
  ligne choisie sur l'image du jar, les autres en voile sombre ; la barre qui fait défiler la liste
  (molette, ou on la tire) ; la fiche de la monture choisie (40,42 %, encadrée de blanc) et celle de
  la monture équipée (68,8 %), ou « AUCUNE » ; « DÉPOSER UNE MONTURE » et le compte de l'enclos
  (8,28 %, 89 %) ; la croix.
- **Une fiche** (`UIBarnMountInfoNode`), en pour cent de sa taille : le nom (police de Minecraft
  Dungeons, comme le jar), l'icône et la description de l'espèce, la tête selon la vie, la monture
  elle-même, les hexagones niveau, XP et vie ; puis CAPACITÉS et trois boutons (pour la monture
  équipée : seul « Déséquiper »). Le bouton de soin passe la fiche en mode soin, comme dans le jar :
  BANDAGES (moins, plus, le nombre sur l'icône du bandage), SANTÉ et sa barre (la part que rendront
  les bandages en clair), la durée (« 3h POUR SOIGNER »), et SOIGNER ; en soin, « SOIN EN COURS » et
  le temps qui reste sur le bouton.
- **Les boutons du jar** (`MountCallToActionNode`) : fond rouge et quatre bords hors du rectangle,
  coins vides, plus clairs sous la souris, gris s'ils ne servent pas (`MountButton`). L'accueil du
  lot 7 les prend aussi (bords de 1 % de la hauteur, comme le jar).
- **Les données** : une vue à elle (`MountBarnView`, par `MountMenus.barnView`) et ses actions
  (`MountMenus.handleBarn` : équiper, récupérer, soigner avec n bandages, déséquiper, déposer),
  vérifiées par l'enclos comme avant (propriétaire, couveuse, deux en soin au plus, bandages
  portés). La page du kit (`MountMenus.Barn`) reste pour les retours, qui ouvrent cet écran.
- **Ce qui diffère du jar** : DÉPOSER prend la gemme tenue en main, sinon la première de
  l'inventaire, comme la page du kit, au lieu du petit coffre du jar (`UIBarnAddContainer`). Les
  boutons qui ne peuvent rien sont gris (gemme d'un autre, monture en soin, une monture déjà
  équipée), et « plus » s'arrête aux bandages portés et à ce qui remet la monture à 100 %, au lieu
  des messages du jar. Ce que l'original n'a pas : les bulles (fiche de la monture, raison d'un
  bouton gris, couveuse et montures en soin).
- **Images** : `tools/mount_assets.py` (le fond en 256 couleurs, la ligne choisie lissée ; les icônes
  en pixel art).
- Vérifié en captures (v65) : un enclos de 5 × 5 avec couveuse (14 places) ; dix montures déposées,
  la liste qui défile à la molette ; « AUCUNE MONTURE SÉLECTIONNÉE », puis une monture choisie ; le
  mode soin avec trois bandages (« 4h30 POUR SOIGNER », la barre de 30 à 60 %), SOIGNER : la
  monture passe en soin, les bandages sont pris, « SOIN EN COURS » et le temps qui reste ;
  déséquiper (la monture revient dans la liste), équiper une autre, récupérer une gemme ; les
  boutons gris (monture en soin, une déjà équipée) ; l'accueil avec les nouveaux boutons.

## Vérification

Une branche de travail (`ci/shots`) lance un vrai client sous Xvfb sur GitHub, dans un monde
créé par le serveur dédié, ouvre les écrans par le vrai serveur intégré et pousse des captures
1920×1080 sur `shots-out`. Le monde porte des dimensions de datapack : le client demande une
sauvegarde à l'ouverture, ce que la branche passe d'elle-même. Rien de cela n'est dans le mod.
