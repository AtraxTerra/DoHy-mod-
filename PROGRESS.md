# État d'avancement

> Ce fichier est la **mémoire du projet**. Une session Claude ne garde rien d'une fois sur l'autre :
> lire `PROGRESS.md`, `docs/DESIGN.md` et `docs/BALANCE.md` suffit à reprendre le travail.
> **À mettre à jour à chaque fin de session.**

Dernière mise à jour : 2026-12-12

---

## Cible technique

| | |
|---|---|
| Minecraft | 26.2 (*Chaos Cubed*, sorti le 16 juin 2026) |
| Loader | **NeoForge 26.2.0.93** (stable) |
| Java | **25** (la table d'installation NeoForge qui dit 21 est obsolète) |
| Gradle | **9.1** minimum (premier Gradle avec le toolchain Java 25) |
| Build | ModDevGradle **2.0.148**, plugin `net.neoforged.moddev` |
| Mappings | mojmap, **pas de remap** |
| Pack formats | assets **88**, data **107** (ils divergent depuis 26.x) |
| Mod optionnel | NTM NEXT 1.0.x (26.2, NeoForge) — phase 10 |
| Mode de jeu | **Serveur dédié qui tourne 24 h/24** (dit par le joueur le 2026-11-13), **joué seul** (« ma partie solo », 2026-11-14) |

**Le joueur joue désormais sur un serveur dédié qui tourne 24 h/24** (dit le 2026-11-13 ; jusque-là,
solo uniquement, dit le 2026-11-11). **Il y joue seul** (« ma partie solo », dit le 2026-11-14). Le mod reste pensé
pour un joueur — pas de fonction qui n'a de sens qu'à plusieurs (échange entre joueurs, hôtel des
ventes de joueurs, classements) ; quand un mod de Paladium est multijoueur par nature, on en porte
ce qui se joue seul, ou on le remixe pour un joueur, comme la faction (chapitres 22a et 22b).
**Ce qui change, c'est la façon d'écrire** : tout doit tourner sur un serveur dédié (rien de
`client/` hors du client), ce qui avance hors ligne suit l'horloge réelle (`RealClock`, à l'heure
de Paris), et ce qui touche physiquement au monde n'agit que près d'un joueur connecté — jamais
sur une base laissée seule (la base, elle, tourne sans son joueur depuis le lot 22k : ce sont ses
propres machines, dans ses claims protégés ; et les nations n'attaquent que joueur connecté, lot 22l). Installation et réglages : `docs/CONTENU_DOHY.md`, « Sur un serveur
dédié ».

**Choix d'architecture : un seul module NeoForge**, pas de découpage multiloader Architectury. La cible est NeoForge uniquement ; le surcoût de scaffolding common/fabric/forge ne se rentabilise que si le mod doit sortir sur plusieurs loaders.

---

## Fait

- [x] `docs/DESIGN.md` — spec des 8 systèmes, anti-exploits, ordre d'implémentation, décisions tranchées
- [x] `docs/BALANCE.md` — modèle de prix, courbes des métiers, progression attendue, sinks
- [x] `data/rates.csv` — 152 items avec leur taux d'obtention horaire et leur tier
- [x] `tools/gen_prices.py` — générateur de prix + vérification de cohérence $/h par tier
- [x] `data/prices.csv` / `data/generated/prices.json` — générés, 152 items
- [x] `data/job_progression.json` — courbe, primes de palier et sources d'XP des 4 métiers (ex-`skills.json`, 8 skills puis 9 jusqu'au 2026-11-08 ; perks remplacés par les primes le 2026-11-11)
- [x] `data/collections.json` — 2 courbes de paliers, récompenses, exceptions
- [x] `data/contracts.json` — pool de 18 quotidiens + 10 hebdos, demande du jour, bonus de première vente

- [x] `.gitignore` Gradle / IDEA
- [x] Projet Gradle NeoForge 26.2 : `settings.gradle`, `build.gradle`, `gradle.properties`, `neoforge.mods.toml`, `pack.mcmeta`, classe `@Mod` vide
- [x] GitHub Actions : job de compilation + job de cohérence des données

## À faire — phase 0 (reste)

- [ ] **Faire passer la CI au vert.** C'est la seule validation possible des signatures 26.2 : ni JDK 25 ni accès aux dépôts Maven NeoForge depuis l'environnement de dev.
- [x] **Générer le wrapper Gradle** → **fait le 2026-11-23** : généré en CI (`gradle wrapper --gradle-version 9.1.0`, somme SHA-256 de la distribution comprise) et commité ; la CI lance `./gradlew build`, et `setup-gradle` vérifie que `gradle-wrapper.jar` est celui d'une version publiée.
- [x] ~~Vérifier `pack.mcmeta`~~ → **tranché le 2026-11-07, sur preuve.** `gradle packMeta` (tâche ajoutée au chapitre 2) lit le jar de Minecraft et celui de NeoForge : MC 26.2 annonce `resource 88.0` / `data 107.1`, et le jar universel de NeoForge déclare `min_format` = `max_format` = `[107, 1]`. Les deux clés sont des paires `[majeur, mineur]` et l'ancienne forme `pack_format` + `supported_formats` est abandonnée. On copie ce que le loader ship.

## À faire — phases 1 à 10

Ordre détaillé et justifié dans `docs/DESIGN.md` §11. Résumé :

1. [x] Monnaie, persistance, HUD, **backups**
2. [x] **Tracking des blocs posés** (chunk attachment) — bloquant pour 5 et 6
3. [x] Shop complet : catalogue de prix, `/worth`, `/sell`, **`/shop` en coffre et `/sellall`**
4. [x] Prix dynamiques et oubli
5. [x] Collections
6. [x] Skills et perks
7. [x] Banque et pénalité de mort
8. [x] Contrats et demande du jour
9. [x] Boosters, caisses, autosell
10. [x] NTM NEXT

---

## Conversion du PalaMod — chapitres

Travail demandé en plus des dix phases : porter le PalaMod de Paladium (Forge 1.7.10) sur ce
mod, en NeoForge 26.2. Un chapitre = une PR.

Sources : dépôt `AtraxTerra/PalaV26` (7 mods + le pack de textures officiel) et
`PalaMod-10.3.0.pala`. Spec extraite au bytecode dans [`docs/PALAMOD.md`](docs/PALAMOD.md) —
**c'est ce fichier qui fait foi, pas le wiki**, qui est incomplet et faux par endroits.

| Chapitre | Contenu | État |
|---|---|---|
| 1 | **Métiers** fusionnés dans les skills, table des 70 verrous, interface, `/metiers` | fait |
| 1b | **Les métiers remplacent les skills** : 4 progressions, 5 skills retirés, XP migrée, 204 récompenses en objets de Paladium | fait |
| 2 | **Minerais et matériaux** `palamod` : 6 minerais + génération, 7 blocs, 7 particules, lingots, compressés, 4 charbons mixés, onglet créatif | fait |
| 3 | **Cultures** : 4 plantes, graines, fruits, lot rare, XP d'agriculture | fait |
| 4 | **Machines** : cobblebreaker 4 paliers, crusher | fait |
| 4b | **Interfaces de machines** : menu et écran propres, barre de progression | fait |
| 5a | **Machines du fermier** : totem de fertilité, 5 seedplanters | fait |
| 5b | **Machines de craft** : palamachine (chapitre 16 ; le grinder est au chapitre 12, la palaforge au chapitre 8) | fait |
| 6 | **Intégration économique** : 24 matières de PalaMod au catalogue (onglet PalaMod), aile de musée, contrats, audit des machines (recette d'or du chaudron retirée, plancher de 5 % des blocs de masse), cultures de PalaMod enfin comptées | fait |
| 7 | **Équipement** : 19 outils, 5 houes à rayon, 6 armures, leurs effets, 49 recettes | fait |
| 9 | **Fermier** : abattage et incassabilité de la hache en endium, eau angélique (fluide qui soigne, seau) — sans herbes colorées, racinier ni trône | fait |
| 10 | **Chasseur** : canne à pêche en paladium, épée en endium qui ne frappe plus à bout, épée et pierre de capture, marteau de caverne, spawner cassé, spawner customisé (âmes, paliers, créatures empilées) — sans contrôleur, familiers, améliorations ni trône | fait |
| 11 | **Alchimiste** : 4 arbres de PalaMod (générés), sève (fiole, extracteur, tanks), chaudron multibloc, potion de foudre, fleurs et pollens, portails à sève et leurs clés, bibliothèque mystique et table de l'Alchimiste (anti chute, grass breaker) — sans table d'alchimiste, boules de glu ni trône ; le totem fleuri est venu ensuite | fait |
| 12 | **Grinder** : multibloc, forge des têtes et des outils en paladium, modificateurs ; marteaux, broadswords, fastswords ; buisson à XP (généré) et baies ; pioche des dieux (100 niveaux, Toucher de soie, fusion automatique) | fait |
| 13 | **Golem gardien** : golem (40 niveaux, arbre à trois voies, choix, gardien de golem), machine à croquettes, boîte à golem et mini golems, pomme en paladium — sans renommeur, cosmétiques, alerte Discord ni trône | fait |
| 14 | **Monture** : le Dancarok (capture, gemme, niveaux, vie et énergie sur le joueur, invocation, conduite, cornes qui creusent), l'enclos (gestionnaire, fondation, barrière, couveuse, soins aux bandages), l'orbe de régénération ; les coffres manquants (paladium, paladium vert, endium, coffre de l'End en paladium, coffre en or) — sans palamachine ; l'éléphant est venu ensuite, le Ravirok et le Tedarok le 2026-11-24 | fait |
| 15 | **Dimension du Mineur** : obsidienne wither (chargée au paladium, obtenue au piston renforcé), portail du Mineur (propriétaire, Mineur 90), dimension `palamod:miner` (sections de 5 000, 1 000 points, 3 jours, minerais ×3, nuit fixe, sans monstres ni chute), écrans d'entrée et de fin, minerai et Pierre d'Invocation ; la pépite d'endium ne naît plus que dans la dimension ; le gardien des cristaux, son boss, le 2026-11-24 — sans ambiance client | fait |
| 16 | **Pour le PvP** : palamachine (création et réparation des sticks, anneaux et cornes, enchantements gardés), 7 sticks (effets du code, recharge par type sur le joueur), orbes de force et de saut, 6 anneaux (armure portée, colonne d'anneaux des coffres, capacités de réparation), aile et deltaplane, slimepad, spike en paladium — sans spikes des autres métaux ni modèle 3D du deltaplane | fait |
| 17 | **Pierres légendaires** : 7 pierres (téléportation, invisibilité, fortune, pouvoir — résistance au feu 30 min —, métier, chaos, et l'aléatoire qui s'ouvre), recharge de 24 h sur la pierre et verrou de 10 min par joueur ; **gant en endium** (établi, grinder, défilement, 12 h complet, Infinity Gauntlet) ; dans les caisses rare et légendaire | fait |
| 18 | **Donjons, cœur jouable** : 4 clés et l'écran des 100 paliers, groupe de 4, dimension `palamod:dungeon`, salles construites (combat, énigme, boost, marchande, mini-boss en 5, boss en 0), 6 types de monstres renforcés au palier, 40 boss nommés et leurs capacités, coffres individuels, sacs de donjon (9/18/27/36 piles), butin du wiki, XP de métier, mort = palier échoué ; bouteilles d'XP de métier — sans équipement, essences, notes, sorts, runes ni arbre (chapitres 19 à 21) | fait |
| 19 | **Donjons, équipement** : 3 armures et 3 épées par donjon (basique, renforcée, légendaire ; fortes surtout en donjon, à plein dans le leur), set antique du palier 100, récompenses uniques du wiki, essences par élément et tier (réparation à l'enclume), note D à S et son coffre — textures de Palamod Recreated | fait |
| 20 | **Donjons, runes et arbre** : niveau RPG (XP des salles, 100 niveaux), points (niveau, paliers, métiers 1/5), arbre de 4 branches × 10 nœuds à l'écran de Paladium (refait le 2026-11-24, `/profil`, `/menu`), statistiques RPG en donjon seulement ; runes commune, rare, épique (coffres, palamachine, enclume, grinder) — sorts et mana sautés au choix du joueur | fait |
| 20b | **Stuff antique** : icônes et armure portée en 3D de Palamod Recreated (modèles traduits de leur bytecode), vol et invisibilité au set complet hors donjon (patchnotes V11), bonus de donjon dedans | fait |
| 20c | **Retours en jeu** : pierre aléatoire qui disparaissait, entonnoirs sous le cobblebreaker et le crusher (sorties seulement), entonnoir en paladium qui aspire au sol, minerais qui se rendent eux-mêmes (fonte au four et au haut fourneau) | fait |
| 21a | **Interfaces, lot 1** : kit d'interface DoHy UI (style Paladium, polices TrueType, vues et actions réseau), écran des métiers avec les contrats du jour, fiche d'un métier à onglets, shop à la maquette de l'Admin Shop — voir [docs/INTERFACES.md](docs/INTERFACES.md) | fait |
| 21b | **Interfaces, lot 2** : menus génériques (`MenuView`) pour le menu principal, la banque, les contrats, la boutique, les améliorations, les collections et le musée | fait |
| 21c | **Interfaces, lot 3** : donjons (paliers, autel de boost, marchande, sac), profil RPG, monture (fiche, enclos, soins), golem (accueil, arbre, choix), dimension du Mineur (entrée, bilan), table de l'alchimiste | fait |
| 21d | **Interfaces, lot 4** : écran de conteneur du kit, les neuf machines (crusher avec ses quatre bacs), coffres en paladium, inventaires en coffre avec leurs propres types de menu (vente, musée, monture, golem, coffre de l'End en paladium) | fait |
| 22a | **Faction solo, cœur** : création (100 lingots de paladium), claims qui protègent la base contre le monde, banque de faction, F homes, ELO et ligues du lundi, onglets sur le kit, `/f` — voir [docs/FACTION.md](docs/FACTION.md) | fait |
| 22b | **Faction solo, arbre de technologie** : 4 branches du wiki (coûts, durées réelles, récompenses), conditions remixées solo, déblocages d'objets pour les lots suivants, écrans de l'arbre | fait (en validation) |
| 23a | **Aide au joueur** : encyclopédie en jeu (65 fiches en 10 catégories, découverte en jouant, progression du joueur, commandes lancées d'un clic, touche J, bouton « ? »), plans de construction en hologramme (7 structures, couleurs par état, barre d'action, menu du plan) — voir [docs/CONTENU_DOHY.md](docs/CONTENU_DOHY.md) | fait (en validation) |
| 23b | **Pass et marché noir** : pass du mois réel (35 niveaux, 3 quêtes du jour et 6 du mois au thème du mois, une relique exclusive au dernier niveau, bascule le 1er à 5 h), marché noir du receleur sous le pont du spawn (marchandise volée avec grief, contrebande, lot sans étiquette, rachat de ce que le shop refuse), objectifs de contrat PLAYTIME et TRAVEL — voir [docs/CONTENU_DOHY.md](docs/CONTENU_DOHY.md) | fait (en validation) |
| 23c | **Boss de métier et donjons V12** : modes Facile/Normal/Difficile (progression Normal inchangée), boss Dark aux paliers en 0 du Difficile, salles d'élite, de piège et de survie, douze élites, six capacités de boss ; autel des offrandes sur le parvis du spawn, quatre gardiens qui arrivent une heure après l'offrande et attendent dans une salle de boss au décor de leur donjon, dix niveaux ; gardiens et élites aux modèles des donjons de Paladium. Livrés avec : clicker joueur déconnecté, Clic Shop sans attente, pousses des arbres PalaMod — voir [docs/CONTENU_DOHY.md](docs/CONTENU_DOHY.md) | fait (en validation) |
| 25 | **Objets de déblocage qui manquaient** : rituel d'endium (totem, 4 autels, 40 poudres, 25 zombies, pépite d'endium), étiquette en endium, knocker infernal, bateau en bambou, 5 boussoles de chasseur, table d'alchimiste (3 potions d'imprégnation, potion de maladie, 4 flèches, effet Givre), herbes colorées (10 couleurs) et racinier refaits aux textures de PalaJobs ; **JEI** pour la palamachine et la table — sans la cage à familier (familiers) — voir § 44 | fait (en validation) |
| 26 | **Botaniste de JobsReborn, lot 1** : huit graines minérales (améthyste, titane, paladium, paladium vert, findium, trixium, invoker, endium) et leurs plants à quatre stades, vitesse et pousse hors ligne tirées à la récolte, endium organique ; au Fermier (verrous, récompenses, XP), rattrapage des graines à la connexion — voir § 47 | fait (en validation) |
| 27 | **Botaniste de JobsReborn, lot 2a** : pot du botaniste, trois plantes de base (blé de fer, givrelune, corail des sables, une par climat), cycle bourgeon, fleur, fanée, trois récoltes et graines rendues, besoins (arroser, jouer un air, secouer, percer la boule, donner un objet), arrosoir et guitare ; la plante ne pousse que près de son maître ; au Fermier (niveau 10) — voir § 48 | fait (en validation) |
| 28 | **Botaniste de JobsReborn, lot 2b** : douze plantes de plus (quinze, cinq par climat, sur quatre raretés), mutation à la floraison vers une plante plus rare, mutation inconnue, scanner de Genis (charbon, scan de 15 ou 45 s, découverte et XP), codex des mutations, nibblers (panique, fuite) et filet pour les attraper et les relâcher ; au Fermier (niveaux 10, 25, 45, 70) — voir § 49 | fait (en validation) |
| 29 | **Botaniste de JobsReborn, lot 2c** : centrifugeuse (une graine de mutation et six objets de centrifugation, chacun sa chance ; réussite : une mutation inconnue, à 100 % la graine boostée), réserve de graines (dix par plante, la même depuis n'importe quel bloc, XP à la première graine rangée), centre de contrôle (un module par climat : les pots suivis, leurs besoins, un boost par jour, trois améliorations de pousse) ; au Fermier (niveaux 10 et 25) — voir § 50 | fait (en validation) |
| 30 | **Aventurier de JobsReborn** : ses deux XP de fin de palier vont au métier du donjon ; terminer un palier rapporte 10 % de plus en note A et 25 % en S, et la première victoire d'un palier (tous modes confondus) rapporte son XP une seconde fois ; paliers conquis sur l'écran des paliers, dans l'onglet XP des métiers et l'encyclopédie — voir § 51 | fait (en validation) |
| 31 | **PalaLoyalty** : calendrier de fidélité de sept jours (un jour de plus à chaque premier passage d'un nouveau jour, quatorze jours pour tout réclamer, l'écran du jar au style du kit, ouvert à la connexion, `/fidelite`, carte de l'accueil) et Gashapon (modèle, animations, texture animée et sons du jar ; une pièce dorée, un tirage parmi douze gains de quatre raretés, jackpot annoncé à tous) — voir § 52 | fait (en validation) |
| 32 | **Botaniste, finitions** : l'arrosoir, la guitare et le filet en 3D en main, au sol et dans un cadre (modèles, animations et sons de JobsReborn ; l'arrosoir verse et se remplit, la guitare joue, le filet attrape et porte ses nibblers), la plante en 3D dans son pot dans la fiche du codex, et les quatre machines du laboratoire qui ne tombaient pas à la pioche — voir § 53 | fait (en validation) |
| 33 | **Yggdrasil** : l'Atelier des maîtrises (arbre de quatre voies, une par métier, sept maîtrises chacune, achetées en gemmes d'arcanium venues des niveaux de métier, des paliers de donjon conquis et des gardiens vaincus ; bonus d'XP de métier, d'argent des contrats, de récompense du jour, de pousse et de mutation au pot ; réinitialisation qui rend les gemmes) et le Grand cristal d'arcanium au spawn (chargé par les gemmes dépensées, il s'éveille en évènement de serveur : Floraison, Souffle des métiers, Pluie d'arcanium ; HUD et carte de l'accueil) ; modèles, animations, icônes et sons du jar — voir § 54 | fait (en validation) |
| 34 | **Fonderie ancestrale** (PalaFoundry) : la forge du jar au spawn (cinq blocs de large, parvis ouest), son écran (carrousel des recettes en losanges, maîtrise demandée, six ingrédients, FORGER), son rituel de 5,4 s (lave, ingrédients qui volent, anneau, foudre, éclat, objet dans l'or), sa cinématique d'ouverture, sa musique et ses sons ; douze recettes dessinées pour DoHy (outils enchantés au-delà des limites, bottes, pommes d'or, élixirs), chacune ouverte par une maîtrise d'Yggdrasil ; l'objet forgé annoncé à tout le serveur — voir § 55 | fait (en validation) |
| 35 | **Quêtes du jour et jetons de métier** (PalaJobs) : trois quêtes par jour tirées parmi les 53 de PalaMod (miner, cuire, fabriquer, nourrir, pêcher, donner, actions), l'assiduité (+1 % d'XP de métier par jour complet, 3 % au plus, divisée par deux un jour manqué), un jeton aux niveaux 10, 20, 30, 40, 50 puis tous les cinq (rareté tirée, trois récompenses au choix : argent, XP, objet), dans la page Métiers — voir § 56 | fait (en validation) |
| 36 | **Événements communautaires** (PalaCommunityEvent) : sept événements par an, un par thème du jar (galette, pirates, course au trixium, Summer Rush, forges d'août, Halloween, biscuits du Père Noël), leur PNJ au spawn le temps de leur mois, le dépôt (la case du thème, tout déposer), six paliers personnels donnés d'eux-mêmes et quatre paliers communs à réclamer ; la communauté, c'est le village (les dépôts du serveur et la part des habitants, 85 % au plus) ; écran, fonds, emblèmes et cases du jar — voir § 57 | fait (en validation) |
| 37 | **Didacticiel d'Arty** (Ariane) : le moteur d'étapes du jar (une à la fois, son nom et sa consigne en haut de l'écran, terminée par ce que fait le joueur), le dialogue du jar (Arty et ses quatorze visages, le texte qui s'écrit, appuie sur une touche, oui / non, passer le didacticiel), neuf étapes de DoHy (spawn, kit, menu, métier, marchand, contrat, encyclopédie) et un cadeau à la fin ; pour les nouveaux joueurs, et `/didacticiel` — voir § 58 | fait (en validation) |
| 38 | **Confort Helios** (Helios) : vingt-trois modules de confort du jar (coordonnées, FPS, CPS, latence, boussole, armure, potions, touches, recharges, champ de vision, balancement, caméra libre, perspective rapide, flou cinétique, viseur, boîtes de collision, feu, luminosité, heure, météo, sprint automatique, caméras de voyage, apparence globale) et le zoom de DoHy ; leur HUD de widgets, l'éditeur du HUD (Maj droite : glisser, magnétisme, grille, calques, menu du clic droit, annuler) et le menu des modules (`/helios menu`) ; `/camera` — voir § 59 | fait (en validation) |
| 39 | **Profil et vitrine** (ProfileMod) : `/vitrine` ouvre la carte de joueur du jar, deux onglets ; profil (bannière, tête, grade, nation, où il est, temps de jeu, métiers, description) et vitrine (taux de complétion, six badges mis en avant — les succès validés —, six objets en vitrine) ; neuf bannières dessinées ouvertes par les succès ; `/vitrine <joueur>` pour un joueur en ligne — voir § 60 | fait (en validation) |
| 8 | **Mineur** : excavatrices, outils de construction, aimant, Dollars Stone, Voidstone minage, compresseur à cobblestone, entonnoir, coffres, Palafurnace, Palaforge, cave blocks, God Villager, pioche et minerai d'endium — sans `/nether` ni trône | fait |

**Décisions prises avec le joueur** (2026-11-07) :

1. **Fusion métier/skill** plutôt que deux progressions parallèles. `mining` → Mineur,
   `combat` → Chasseur, `farming` → Fermier, et un skill `alchemy` créé pour l'Alchimiste.
   Une seule barre d'XP par activité, rien à migrer, aucun risque de dérive entre deux
   compteurs. Coût assumé : la table d'XP de PalaJobs (20 niveaux) n'est pas utilisée.
   → **Dépassé le 2026-11-08** : les métiers ont **remplacé** les skills (chapitre 1b). Les
   cinq skills sans métier sont retirés, sources et perks compris ; chaque niveau verse
   l'argent et les perks de DoHy **et** les objets de Paladium ; l'XP des quatre skills
   conservés est migrée.
2. **Namespace `palamod`** et non `dohy`, avec les identifiants de Paladium. Le pack de
   textures officiel s'applique alors tel quel, sans copie ni renommage dans le jar.
3. **Chiffres manquants calibrés**, puis remplacés par les vrais dès que le jar de PalaMod a
   été fourni. Résultat : presque plus rien n'est calibré — voir `docs/PALAMOD.md`.

**Le chapitre 2 est un prérequis non demandé mais nécessaire** : le cobblebreaker sort des
particules de minerai, le crusher consomme des charbons mixés et rend des lingots. Sans ces
items, les machines des chapitres 3 et 4 n'ont ni entrée ni sortie.

---

## Où regarder quand « rien ne se passe »

**Le chat ne dit pas tout, et le jeu avale les erreurs serveur.** Une exception levée dans un
gestionnaire d'interaction est journalisée puis *supprimée* (`Failed to handle packet ...,
suppressing error`) : le joueur voit un clic sans effet. Le log est donc la première chose à
lire, pas la dernière.

| Quoi | Où |
|---|---|
| Instance de test | `C:\Users\lucas\AppData\Roaming\PrismLauncher\instances\26.2\minecraft` |
| Log du jeu | `…\minecraft\logs\latest.log` |
| Jar installé | `…\minecraft\mods\dohy-0.1.0+mc26.2.jar` |
| Rapports de plantage | `…\minecraft\crash-reports\` (le plus récent d'abord ; la pile dit quel mod) |

Et **vérifier le jar avant de soupçonner le code** : `javap -p -c` sur les classes concernées
dit en dix secondes quelle version tourne réellement. Le 8 novembre, le jar testé avait la
PR #37 sans la #36 ; une heure de recherche dans du code déjà correct.

---

## Bloqué

| Sujet | Blocage | Débloqué par |
|---|---|---|
| Build en local (environnement Claude) | JDK 21 seulement, et `maven.neoforged.net` / `plugins.gradle.org` / `services.gradle.org` injoignables | Rien à faire : la CI GitHub est la boucle de validation. Ne pas chercher à compiler dans la session. |

---

## Points ouverts à trancher

- ~~**IDs d'attributs 26.2** : les perks de `job_progression.json` utilisent des ids plausibles qui doivent être validés contre l'API réelle.~~ → **sans objet depuis le 2026-11-11** : les perks sont devenus des primes en argent, plus aucun attribut n'est touché par les métiers.
- ~~**Trocs de villageois en registres de datapack**~~ (nouveauté 26.1 : `data/<ns>/villager_trade/*.json` et `trade_set/*.json`). → **écarté le 2026-11-23 par le joueur** : à la question « retirer les trocs fautifs ou plafonner les prix ? », il a choisi de plafonner (les trocs restent, les prix s'effondrent). Voir `BALANCE.md`, « Plafonds villageois ».
- **HUD et GUI en mode retenu** : 26.2 a supprimé `GuiGraphics`. Le HUD de la monnaie et le GUI du shop doivent être écrits directement en `extract*` + `GuiGraphicsExtractor`. L'API exacte d'enregistrement d'une couche de HUD côté NeoForge 26.2 est à confirmer en CI (l'ancien `RegisterGuiLayersEvent` n'est pas garanti sous cette forme). → **tranché le 2026-11-08** : relevé par sonde et écrit — `extractBackground` et `extractContents` (il n'y a plus de `renderLabels`), `blit` avec `RenderPipelines.GUI_TEXTURED`, `centeredText` pour le texte, `getLeftPos` / `getTopPos` (`getGuiLeft` / `getGuiTop` sont marqués pour suppression), `RegisterMenuScreensEvent` avec témoins de type explicites. Voir `MachineScreen` et `docs/PALAMOD.md`.
- **Plafonds villageois** : ~~à confirmer~~ → **tranché le 2026-11-03 : on garde les plafonds.** Ne pas relancer `gen_prices.py` avec `--no-villager-caps`. ~~Audit encore à compléter~~ → **audit fait le 2026-11-23** sur les 388 trocs de 26.2 et les recettes de Create (`BALANCE.md`) : pomme, dripstone, laine blanche, charbon de bois, morue, ficelle, cuir et argile plafonnés ; redstone et glowstone corrigées ; le quartz sort des plafonds.
- ~~**Catégorie COMPONENT** : liste et prix d'achat à établir (phase 3).~~ → **tranché le 2026-11-05 : la catégorie est supprimée.** Elle n'a jamais contenu d'item (aucune ligne de `rates.csv`, aucune règle de `tag_prices.json`), donc l'onglet du shop était vide et l'aile de musée correspondante ne pouvait pas se compléter. L'onglet est remplacé par la boutique ; la remise d'achat de −10 % est passée sur l'aile NTM.
- ~~**Table de loot des caisses** : non écrite.~~ → **écrite le 2026-11-11** (BALANCE § 6 quater).
- ~~**Barème d'XP du niveau global** par type de jalon~~ → **fixé le 2026-11-23** (`BALANCE.md` § 6 novovicies, `tools/global_level.py`) : la queue des paliers de collection monte de 150 à 290 au lieu de 9 390, les blocs de masse ne donnent plus d'XP globale.
- ~~**Tag `minecraft:dirt` réduit en 26.2**~~ (relevé le 2026-11-13 : `dirt`, `coarse_dirt`, `rooted_dirt`
  seulement). → **corrigé le 2026-11-23** : `util/Soils` (les tags `substrate_overworld` et
  `grass_blocks` de 26.2, et les blocs nommés un par un) pour `EarthBodies.natural()` et
  `EarthSites` ; une herbe voisine donne de la terre au remplissage d'une poche.
- ~~**Jar de Paladium (V13), en attente du joueur**~~ → **reçu le 2026-12-01** (le dossier des mods
  de son launcher) : le contenu V13 de Fallendor est dans **JobsReborn** (1.111.1, et déjà dans la
  1.92.0 du dossier « Modif »). Textures, modèles et sons repris (journal ci-dessous) ; la liste de
  ce qui manque encore lui a été proposée. Rappels : ne jamais ouvrir le dossier `fichers source`,
  ne pas utiliser `palamod-26.11.8-neoforge-1.21.1.jar`.
- **`minecraft:potent_sulfur`** classé farmable sur la base des tags de geyser de 26.2 — **à vérifier en jeu** : si l'éruption ne produit pas de gain net, le reclasser en `FOUND`.
- ~~**Les minerais de PalaMod ne rapportent pas d'XP de Mineur** (relevé le 2026-11-15 en écrivant
  l'onglet XP).~~ → **corrigé le 2026-11-15** : des lignes propres dans `job_progression.json`,
  les tags `#dohy:mining_xp/*` restant au mod tiers ; voir le journal.

---

## Journal des sessions

### 2026-12-12 (suite) — Le chantier du coéquipier : creuser une zone, bâtir

Demandé : « améliore le coéquipier pour qu'il creuse des zones définies, construit ». Choix du
joueur : **un outil de chantier** (deux coins, la zone en contour), **des formes** dans la zone
(sol, murs, remplir, pièce creuse), et **les blocs creusés au coffre, comme le mineur**.

- **L'outil de chantier** (`teammate/SiteTool`, `dohy:outil_chantier` : bâton, ficelle, lingot de
  fer) : deux coins cliqués, la zone en contour tant qu'il est dans le sac (`client/teammate/
  SiteRenderer`), le menu d'un clic droit en l'air (`SiteMenu`, vue `dohy:teammate_site`), accroupi
  pour l'effacer. Le chantier en cours y est recopié : son contour et les blocs encore à poser.
- **L'ordre Chantier** (`BotOrder.SITE`, `BotSite`, gardé dans `BotMind.site` : il reprend après un
  redémarrage) : creuser (du haut vers le bas, au coffre le plus proche hors de la zone ; sorti d'un
  coup du fond d'un trou sans chemin), sol, murs (de l'extérieur), remplir (un trou se comble jusqu'au
  fond, pas la grotte dessous), pièce creuse (porte de deux de haut de ton côté). Le bloc dit, tenu
  ou choisi, pris dans son sac puis les coffres près du chantier ; il attend et le dit s'il en manque.
  Comme un joueur : à portée de main, ce qu'il voit, contre un bloc, couche par couche ; jamais
  contre un liquide, ni un coffre ou une machine, ni dans le claim d'un autre.
- Le chat (`BotSite.understand`, avant les contenants et l'artisan : *creuse* seul reste le mineur),
  `/bot chantier [ordre]`, la carte « Chantier » de son menu, l'IA `[chantier: …]` ; les noms des
  blocs en composants (un serveur dédié ne connaît que l'anglais).

| Vérifié en jeu (CI, monde plat, 24 contrôles) | Résultat |
|---|---|
| Creuser 6 × 6 sur 4 dans un bloc de roche (« creuse la zone sur 4 de profondeur ») | 139 blocs en 56 s ; le coffre plein et la source d'eau laissés, avec les 3 blocs qui la touchent (« J'en ai laissé 4 : contre de l'eau ou de la lave (3), un coffre ou une machine (1) ») ; 139 pierres au coffre hors de la zone ; il revient suivre |
| Murs : coins cliqués avec l'outil, « fais des murs de 3 de haut en pierre » | 72 blocs pris au coffre et posés en 36 s ; l'intérieur vide ; lui dehors |
| Sol : le bloc choisi dans le menu, l'ordre d'un clic | 25 planches, l'herbe remplacée, en 21 s |
| Remplir : `/bot chantier remplis terre`, coins sur le bord d'un trou de 4 × 4 × 3 | 48 blocs de terre en 21 s, plus un vide |
| Pièce 6 × 6, « fais une pièce de 4 de haut en briques » | 130 briques (sol, murs, plafond) en 66 s, la porte de 2 du côté du joueur ; « tu fais quoi ? » : « Je bâtis la pièce en Briques : 36 blocs sur 166. » |
| Murs en verre sans verre nulle part, puis « arrête le chantier » | il attend et le dit, rien n'est posé ; arrêté, il revient suivre |
| « creuse » seul, « vide le coffre » | le mineur ; les contenants : rien ne change |

Corrigé en chemin (essais) : le butin allait dans le coffre laissé au milieu de la zone (il prend
maintenant le coffre hors de la zone) ; un bout de lui dépassait sur la case à poser (il se met au
milieu) ; un bloc du sol se voit par sa face, pas par son centre ; un trou comblé colonne par
colonne laissait des puits qu'il ne voyait plus (il bâtit couche par couche). Détails :
`docs/CONTENU_DOHY.md` (« Le chantier »), `docs/INTERFACES.md`.

### 2026-12-12 (suite) — L'achat de pays

Demandé : « et aussi l'achat d'un ou plusieurs pays ». Choix du joueur : **1 000 $ par point**,
payés par la banque de faction, pour **les voisins** (comme la conquête).

- `EarthNations.buy` : le pays de la capitale d'abord, puis les voisins de ses terres et les îles
  sans voisin ; jamais le pays d'un joueur ; les points déjà gagnés aux events sont déduits. Le
  pays passe à la faction comme s'il était tombé (`take`, partagé avec `conquer`), sans grief de
  la nation qui vend ; titre et annonce dans le chat. Ses voisins s'achètent aussitôt.
- Onglet Pays : section « ACHETER - 1 000 $ LE POINT, PAR LA BANQUE » (les douze voisins les plus
  proches, leur prix, une confirmation, grisés s'il manque de l'argent) et le solde de la banque en
  tête ; `/f pays acheter [pays]` (ici, ou par son nom).

| Vérifié en jeu (CI, carte de la Terre du dépôt) | Résultat |
|---|---|
| Capitale en France, prix | 5 100 points : 5 100 000 $ |
| Le Japon avant tout pays | refusé : « Ton premier pays est celui de ta capitale : France » |
| La France à l'écran | achetée, 5 100 000 $ sortis de la banque, +1 claim (27) ; 57 voisins achetables |
| Un voisin d'affilée, puis un troisième par la commande | Andorre 400 000 $, Jersey 300 000 $ ; trois pays |
| Le Japon ensuite, la France une seconde fois | « Trop loin de tes terres », « France est déjà à toi » |
| Banque vide | cartes ACHETER grisées, achat refusé, rien ne change |

Détails : `docs/CONTENU_DOHY.md` (« Les pays à prendre »), `docs/BALANCE.md` § 6 sexagesies.

### 2026-12-12 (suite) — Claims doublés et claims achetés

Demandé : « augmente le nombre de claims que je peux avoir ». Choix du joueur : **tout doublé** et
**l'achat de claims**.

- **Doublés** : 10 claims de base au lieu de 5, et les récompenses de claims de l'arbre comptent
  double (`FactionPerks.CLAIM_FACTOR`, libellés de l'arbre compris) : l'arbre complet et la base
  passent de 685 à 1 370 claims.
- **Achetés** (`faction/ClaimShop`) : par la banque de faction, sans plafond, 10 000 $ le premier
  puis 2 000 $ de plus à chaque claim ; section « CLAIMS EN PLUS » de l'onglet Territoire (+1, +5,
  +10, confirmation, grisés s'il manque de l'argent) et `/f claim acheter [nombre]`.

| Vérifié en jeu (CI) | Résultat |
|---|---|
| Nation fondée sans arbre | 10 claims permis |
| Arbre | Globale palier 1 : « +8 claims » ; première récompense de la Défense : « +20 claims » |
| +1 claim, puis +5, à l'écran | 10 000 $, puis 80 000 $ (12 000 à 20 000) ; 11 puis 16 claims |
| `/f claim acheter 10` | 310 000 $ ; 26 claims, 16 achetés ; l'écran affiche « +1 claim 42 000 $, puis 44 000 $ » |

Détails : `docs/FACTION.md` (« Claims doublés et claims achetés »), `docs/BALANCE.md` § 6
novoquinquagesies.

### 2026-12-12 — Le sélecteur de serveurs, comme la boussole du hub de Paladium

Demandé : « Serait-il possible d'avoir la carte Terre sur un serveur et le spawn et les autres
dimensions sur un autre avec minestrator ? », puis « Une structure comme paladium ». Proposé : un
sélecteur sur un seul serveur (recommandé), ou deux ou trois vrais serveurs reliés par Velocity
(tout DoHy à synchroniser d'un serveur à l'autre, plusieurs semaines ; la MyBox 14 ne tient que
de justesse deux serveurs moddés). Choix du joueur : le sélecteur.

- **`/serveurs`**, l'icône Serveurs (une boussole, en tête du `/menu`), l'entrée Serveurs de la
  barre latérale et la palette de l'inventaire ouvrent `spawn.ServerSelector` : huit cartes
  (spawn, Terre, minage, Landes, farmland, Arrakis, donjons, warzone) avec qui s'y trouve, et les
  lieux des portails (Nether, End, Twilight Forest, dimension du Mineur, espace), pour information.
- **Aucun passage nouveau** : au spawn, l'écran du PNJ du lieu ; ailleurs, `/minage`, `/landes`,
  `/farmland` avec le grade Héros, sinon le spawn d'abord ; la Terre par le passeur
  (`SpawnApi.sendBack`, tiré de `leave`) ; la warzone, l'écran des events (sans nation, sa
  fondation, comme chez le gardien des donjons).
- Le catalogue `ui.Shortcuts` passe à 26 menus, la barre latérale gagne une rubrique, la fiche du
  spawn de l'encyclopédie décrit le sélecteur et `/serveurs`.

| Vérifié en jeu (captures CI) | Résultat |
|---|---|
| `/menu`, barre latérale, palette de l'inventaire | la boussole en tête, l'entrée Serveurs sous Accueil, 26 icônes sur six rangées |
| `/serveurs` sur Terre, sans grade | TERRE, PAR LE SPAWN ; Terre ICI ; minage, Landes, farmland et donjons SPAWN ; Arrakis grisé (pas de NTM en CI) ; warzone, prochain event en pastille |
| Minage sans grade | envoyé au spawn, le chat dit « le contremaitre (MINE) et ses strates, ou /serveurs » |
| Au spawn : minage, donjons, farmland | contremaître, gardien des donjons, écran de la farmland |
| Warzone sans nation | bulle « Les events se jouent en nation », le clic mène à la fondation |
| Terre depuis le spawn, la grotte, les Landes | sur Terre, au bloc près de là où l'on était |
| Grade Héros | DIRECT ; minage en direct (trois secondes, grotte creusée), Landes en direct |
| Dans le Nether | Terre grisée (« Reprends ton portail »), spawn ouvert, minage DIRECT |
| Les 26 menus du catalogue | ouverts l'un après l'autre, 0 échec |

Détails : `docs/CONTENU_DOHY.md` (« Le sélecteur de serveurs ») et `docs/INTERFACES.md`.

### 2026-12-11 (suite) — La galerie du clicker : des images et des vidéos à collectionner

Demandé : « Dans le clicker existant, ajoute une partie galerie, où dedans il y aura des images a
collectionné de waifu ou des vidéos, je t'enverrais les documents plus tard ».

- **Le bouton GALERIE du clicker** remplace le centre et la droite par les cartes ; la colonne de
  gauche reste cliquable. Une **pochette** donne une carte au hasard par rareté (Commune 60,
  Rare 27, Épique 10, Légendaire 3 %) ; elle coûte dix minutes de production (5 K au moins), et
  la première visite puis chaque palier de ClicCoins récoltés (10 K, ×10) en offrent une. La carte
  sortie se retourne. Les **doublons** rendent des éclats, qui **fabriquent** la carte choisie.
- **La visionneuse** montre l'image en grand ou lit la vidéo (images JPEG décodées par stb_image,
  son Ogg par `sounds.json`), précédente et suivante.
- **Les fichiers restent sur le PC du joueur** : chaque `.zip` du dossier `dohy_galerie` du jeu est
  chargé tout seul comme pack toujours actif. Ils ne passent ni par le serveur ni par le dépôt
  (public). Le serveur ne lit que `config/dohy/galerie.json`, écrit sans carte au premier besoin et
  relu dès qu'il change. `tools/galerie.py` fabrique le pack et les lignes des cartes (Pillow,
  ffmpeg).
- **Les images du joueur** (suite : « dans ce dossier réparti les images aléatoirement et utilise
  les fichiers gif comme vidéos en tant que légendaire, et ne lis pas les fichiers car ils sont
  perso et sur mon pc ») : traitées **sur son PC** (le shell de l'app de bureau) par
  `galerie.py auto`, sans qu'aucun fichier soit ouvert, affiché ni copié ailleurs, ni aucun nom
  écrit. 11 images (5 communes, 4 rares, 2 épiques, tirées au hasard) et 3 GIF animés en vidéos
  légendaires en boucle (3,8 à 7,3 s) : `galerie-rigolote.zip` (27 Mo) posé dans `dohy_galerie`
  de son instance Prism `26.2`, les 14 cartes (« Rigolote 1 » à 11, « GIF rigolo 1 » à 3) dans
  `/config/dohy/galerie.json` du serveur. Pour renommer une carte : son `title` dans ce fichier.
- **Ses vidéos** (suite : « j'ai mis à jour le dossier ajoute les vidéos ») : traitées de même, sur
  son PC, seuls les fichiers arrivés depuis le premier pack : une image de plus (« Rigolote 12 »,
  rare) et 9 vidéos MP4 de 10 à 12,5 s, 1080p avec son, en vidéos légendaires lues une fois avec
  leur son (« Video rigolo 1 » à 9) : `galerie-rigolote-2.zip` (50 Mo) à côté du premier, 24
  cartes en tout dans `/config/dohy/galerie.json` (12 légendaires pour 3 % des pochettes : à
  rééquilibrer si le joueur le demande).
- **Cartes retirées** le même jour : la liste du serveur est revenue à zéro carte. Vérifiés ensuite
  avec l'accord du joueur (aperçus effacés aussitôt), ces fichiers ne sont pas tout public : ils
  n'entrent pas dans la galerie, et les deux packs ont été supprimés de `dohy_galerie`. **Règle :**
  la galerie n'accueille que du contenu tout public, sans contenu sexuel ni personnage mineur
  sexualisé ; un nouvel envoi se vérifie avant d'être intégré.
- **Les GIF animés** deviennent des vidéos sans son, sur le fond sombre (la transparence), et une
  vidéo sans son tourne en boucle dans la visionneuse.

| Vérifié en jeu (captures CI, pack d'essai : 6 images, une vidéo de 4 s avec son, un GIF animé, une carte sans fichier) | Résultat |
|---|---|
| Pack `dohy_galerie/galerie-essai.zip` | chargé tout seul, actif |
| Galerie sans carte | fichier par défaut écrit (4 raretés, 0 carte), « La galerie attend ses images », OUVRIR grisé, pas de pochette offerte |
| Cartes ajoutées au fichier, clicker rouvert | relu (8 cartes), pochette de bienvenue et message ; la carte sortie se retourne |
| 30 pochettes, deux essais | 18, 8, 3 et 1 puis 20, 3, 5 et 2 (communes, rares, épiques, légendaires) ; doublons en éclats |
| Une rare fabriquée, puis une seconde fois | fabriquée (100 → 85 éclats) ; la seconde refusée, éclats inchangés |
| Données du clicker écrites puis relues | identiques |
| Visionneuse : image, vidéo, carte sans fichier | l'image entière ; la vidéo se lit jusqu'au bout (image 66 puis 79 sur 80), son son est déclaré (la CI n'a pas de carte son) ; « Le fichier de cette carte n'est pas sur ce PC » |
| GIF animé d'essai (fond transparent, 12 images de 80 ms) | une vidéo de 19 images sur le fond sombre ; toujours en lecture après plus de trois tours (en boucle), « en boucle, sans son » |

Détails : `docs/PALAMOD.md` § 31 (« La galerie »), `docs/BALANCE.md` § 6 octoquinquagesies.

### 2026-12-11 (suite) — Le /menu en icônes, la colonne de l'inventaire au choix

Demandé : « J'aimerais que le /menu affiche des icônes, comme sur paladium et que je puisse choisir
les onglets qui m'intéresse dans mon inventaire sur la droite, genre en drag and put ».

- **Le `/menu` s'ouvre sur 25 grandes icônes** (section « MENUS », mise en page `MenuView.ICONS`),
  avec la pastille de ce qui attend le joueur ; le tableau de bord reste dessous.
- **La colonne de droite de l'inventaire se compose** : le crayon ouvre la palette des 25 menus ;
  glisser une icône sur une case la pose, une case sur une autre les échange, hors de la colonne
  l'enlève ; un clic dans la palette pose ou enlève ; « PAR DÉFAUT » remet shop, contrats, banque,
  nation, métiers. Gardée dans `dohy_ui/raccourcis.json` du dossier du jeu.
- **Un seul catalogue** (`ui.Shortcuts`) pour les icônes, la palette et la liste fermée du serveur,
  qui gagne la fidélité. Vingt icônes en pixel art et le crayon : `tools/menu_icons.py`.

| Vérifié en jeu (captures CI) | Résultat |
|---|---|
| `/menu` | 25 icônes sur 3 rangées de 9, pastilles (contrats 3, Lucky Pass PRET, fidélité 1, RPG +1, kits 1, encyclopédie +27), bulle au survol |
| Les 25 textures, les 24 menus d'avant dans le catalogue | toutes présentes, OK |
| Pass glissé sur la banque, échange 0 et 4, nation lâchée hors de la colonne, clic sur la fidélité, clic sur le pass déjà là, croix, métiers déplacés, par défaut, colonne pleine | les dix états attendus, fichier compris |
| Inventaire rouvert | même colonne (musée et fidélité) ; un clic sur la fidélité l'ouvre |
| Icône Musée du `/menu` ; les 25 menus ouverts l'un après l'autre | le musée s'ouvre ; 0 échec |

Détails : `docs/INTERFACES.md` (« Le menu en icônes et la colonne de l'inventaire au choix »).

### 2026-12-11 (suite) — The Twilight Forest dans l'économie et les métiers : l'onglet Crépuscule, l'XP du Chasseur

Le second lot choisi après « Intègres la au système de beskar » : l'économie et les métiers.

- **L'onglet « Crepuscule » du shop** : quinze objets au modèle de prix de tout le shop (bois,
  viandes, butins des créatures et des boss). Seul le bois s'achète ; ni lingots ni trophées à la
  vente. Leurs collections suivent.
- **L'XP du Chasseur** : 55 créatures du mod, à l'XP et au niveau de la créature vanilla la plus
  proche, entrées dans `tools/bedrock_jobs.py` (`EXTRA`) pour survivre à une régénération : du cerf
  (80 XP) aux boss (la Naga 4 400 XP ; l'Hydre, l'Ur-Ghast et la Reine des neiges 29 000 XP au
  niveau 80).
- **Un mod absent ne laisse pas de trou** : les collections et la demande du jour ignorent les
  objets qui n'existent pas dans le jeu (ceux de NTM sans NTM, ceux du Crépuscule sans le mod), et
  une catégorie vide perd sa carte et son onglet.

| Vérifié en jeu (captures CI, Twilight Forest 4.10.4067) | Résultat |
|---|---|
| Prix au catalogue | bûche de chêne 15 $ (achat 60 $), plume de corbeau 120 $, écaille de Naga 2 000 $, larmes ardentes 20 000 $ ; lingot de bois de fer : aucun |
| `/sellall crepuscule` : 10 plumes, 1 écaille, 2 lingots de bois de fer | 11 objets vendus, +3 770 $ ; les lingots restent dans le sac |
| Un cerf, un kobold, une Naga, tués par le joueur | +80 XP ; rien (niveau 20 requis) ; +4 400 XP, Chasseur niveau 5 |
| Shop et collections | « Crepuscule » dans les catégories (4 à l'achat : le bois) et dans les collections (15) |

Détails : `docs/CONTENU_DOHY.md` (« The Twilight Forest dans l'économie et les métiers »),
`docs/BALANCE.md` (§ 6 septquinquagesies).

### 2026-12-11 (suite) — The Twilight Forest dans la progression : succès des boss, trophées au musée

Demandé : « J'aimerais bien avoir the twilight forest », puis « Intègres la au système de beskar » ;
choisis parmi les propositions : les succès des boss, puis l'économie et les métiers (lot suivant).

- **Le mod lui-même** : The Twilight Forest 4.10.4067, la version officielle 26.2 NeoForge (NeoForge
  26.2.0.61 au moins, rien d'autre). Essayé avant l'installation (CI, avec Berskar, NTM NEXT, JEI et
  AE2) : serveur dédié jusqu'à « Done », aucun mixin en échec, portail allumé au diamant, forêt
  rendue, 33 onglets créatifs vérifiés sans anomalie. Installé sur le serveur après un snapshot
  (« avant-twilight-forest ») ; redémarré sans erreur, Steam 'n' Rails et Tinkers activent seuls
  leur compatibilité.
- **Lu dans ses sources 26.2** (LGPL, lecture seule, rien de copié) : les huit boss, leurs trophées
  et leurs progrès (`progress_naga`…).
- **Neuf succès**, onglet Autres (`AchievementCatalogue.twilight`) : un par boss, 50 000 $ ou
  250 000 $, et les huit pour 1 000 000 $ ; 2 200 000 $ en tout. Un boss compte vaincu tué par le
  joueur (la statistique du jeu) ou son trophée eu une fois.
- **L'aile « Trophées du Crépuscule »** au musée : les huit trophées, +2 de robustesse d'armure.

| Vérifié en jeu (captures CI, Twilight Forest 4.10.4067) | Résultat |
|---|---|
| Une Naga tuée par le joueur | statistique à 1, « La Naga » validé, +50 000 $ |
| Les sept autres trophées dans le sac | les huit autres succès d'un coup, +2 150 000 $ |
| Les huit trophées donnés au musée | aile complète, robustesse d'armure 0 → 2 |
| Écran des succès | onglet Autres : 9 sur 34 |

Détails : `docs/CONTENU_DOHY.md` (« The Twilight Forest dans la progression »), `docs/BALANCE.md`
(§ 6 sexquinquagesies, et l'aile au § 6 duodecies).

### 2026-12-11 — Les onglets de l'inventaire créatif, remplis de nouveau quand il le faut

Demandé : « Peux-tu fixer le bug des onglet en créatif ? » ; précisé ensuite : des onglets vides ou
incomplets, ceux de Berskar, de PalaMod et d'un autre mod, en solo.

- **Pas reproduit en CI**, en trois essais en jeu (NTM NEXT et CrankShaft, puis JEI 30.48 et AE2
  26.2.1 en plus) : les 29 à 32 onglets se remplissent, et aucun ne lève d'exception quand on le
  remplit seul. 23 des 1 014 objets de Berskar n'ont pas d'onglet, à dessein : les jetons de métier
  et les insignes de grade ne sont que des icônes, les douze reliques sont l'exclusivité du pass, et
  la caisse scellée inachevée est une étape d'assemblage de Create.
- **Ce que fait le jeu** (lu en CI avec javap) : il remplit tous les onglets d'un coup, puis garde
  ces contenus tant que ses paramètres (feature flags, droits d'opérateur, registres) ne changent
  pas ; sans try/catch, une exception ferait planter. JEI 26.2 remplit lui aussi chaque onglet, à
  son heure et avec ses propres paramètres. Un contenu rempli trop tôt, ou remplacé ensuite par un
  autre mod, reste donc tel quel jusqu'à la fin de la partie, sans plantage.
- **Le correctif** (`client/CreativeTabsCheck`, quatre mixins côté client) : à la première ouverture
  de l'inventaire créatif de la session, puis chaque fois qu'un onglet a été rempli ailleurs depuis
  la dernière vérification, on refait le remplissage du jeu lui-même, sur le fil du client, avec les
  mêmes paramètres, recherche comprise. Coût : un remplissage de plus à la première ouverture.
- **Le diagnostic**, pour la cause exacte chez le joueur : le journal note les onglets remplis hors
  du fil du client (et par quelle classe), ceux qui changent une fois remplis de nouveau, et ceux
  qui montrent moins d'objets qu'ils n'en proposent (désactivés par les feature flags du monde, ou
  retirés par un autre mod). Une ligne au chat le dit, une fois par session, et seulement s'il y a
  quelque chose.
- **Essai en jeu** (CI, NTM + JEI + AE2) : à la première ouverture, 29 onglets vérifiés, rien
  d'anormal, donc pas de faux positif. Deux onglets vidés exprès depuis un autre fil
  (`dohy:machines` 16 → 0, `palamod:materials` 830 → 0) reviennent pleins à la réouverture, et le
  chat l'annonce.

### 2026-12-10 (suite) — Le réacteur EPR : la cuve qui cède, le corium qui coule et se répand

Demandé : « Mettons a jour la partie accident, en cas d'accident le fond de la cuve doit s'ouvrir (genre
cassé) et le corium doit couler par le dessous, aide toi des autres meltown des réacteurs de ntm », puis
« Et il doit répendre en dessous des bloc de corium comme les rbmk ».

- **Lu dans NTM NEXT 1.0.5** (en CI, `tmp/ntm-inspect` : noms, membres et appels seulement, rien de
  copié) : sa REP fondue détruit ses blocs, met son corium coulant (`hbm:corium_block`, un fluide fini à
  5 quanta, lent et lourd) à la place du combustible et explose ; le ZIRNOX devient un modèle détruit qui
  brûle et lâche un gaz de fusion, avec des débris volants ; le RBMK change ses colonnes en débris
  (brûlants, rayonnants) et son combustible en corium coulant. Ce corium fond ce qui résiste peu sous
  lui et s'enfonce, puis fige en `hbm:block_corium` (un tiers) ou `hbm:block_corium_cobble` (deux tiers,
  qui dégaze du radon).
- **Le fond de cuve percé** (`tools/epr_assets.py`, `broken_dome`) : un trou déchiqueté autour du pôle,
  trois déchirures, des lèvres incandescentes, l'acier rouge puis roussi autour, cinq lambeaux arrachés
  qui pendent, l'intérieur et le bain de corium qui luisent. `EprPartBlock.PERCEE` : 33 cases
  (`EprShapes.BROKEN`) ont un modèle `*_percee`, posé par `EprBlockEntity` quand la cuve cède (et à la
  première seconde d'une sauvegarde où elle avait déjà cédé).
- **La coulée** (`EprRenderer`) : un jet qui luit et défile vers le bas (texture `coulee`), deux filets
  aux déchirures, un remous dans le bain ; plein 20 s, un quart à 5 min, fini à 6 min
  (`EprBlockEntity.pour`, le temps depuis la rupture sauvé en `cuve_cedee`). Le débit et le stade
  partent avec les grappes (`EprConsoleNet.Rods`, deux octets de plus). Au tick du client : gouttes des
  lèvres, crachats du bain, vapeur (noyé) ou fumée et flammes (à sec). La rupture : fracas, fumée, vapeur,
  gouttes ; pendant la coulée, le bruit de la lave.
- **Le corium répandu dessous** (`EprAccident.spread`), comme sous un RBMK fondu : pendant les 150
  premières secondes, 46 cases sous le socle (un disque jusqu'à 3,6 blocs de l'axe, un bloc au-delà des
  bords, plus bas sous le puits) prennent les blocs de corium de NTM, plein au cœur, ailleurs un tiers
  plein et deux tiers concassé (`corium_etale` sauvé). Le corium coulant de NTM s'enfonçait et laissait
  des trous : il n'est plus que le cœur de la percée du radier, qui s'enfonce (`meltThrough`, de trois à
  cinq blocs sous le socle, puis le corium coulant plein en dessous).

| Vérifié en jeu (CI, NTM NEXT 1.0.5, `tmp/epr-fonte`) | Résultat |
|---|---|
| La cuve cède (forcée 4 s avant) | 33 parties percées sur 33 ; le client voit la coulée (débit 1,00 à 13 s) |
| Le corium répandu | 45 blocs sous le réacteur (28 pleins, 17 concassés), 11 au-delà du socle ; 46 une minute plus tard, en place |
| La coulée à 297 s | un filet (débit 0,26) |
| Récupérateur à sec, radier percé | 15 blocs de trois à cinq blocs sous le socle ; le cœur coulant s'enfonce sous eux |

### 2026-12-10 (suite) — Le réacteur EPR : le socle carré, les couleurs de NTM NEXT

Demandé : « Le modèle du réacteur ne me conviens pas trop, le socle doit être carré, et prend la
palette de couleur des blocs de NTM NEXT pour la cuve, et ajoute une animation des barres de
contrôle ».

- **Le socle est carré** (`tools/epr_assets.py`) : un bloc de béton de 77 pixels de côté sur sa
  plinthe, la bande de danger jaune et noire tout autour, un rebord d'acier, la dalle percée de
  l'ouverture ronde du puits ; la porte et les deux hublots sur sa face avant. Nouveaux outils du
  script : `square_lathe` (un profil tiré sur les quatre faces d'un bloc, arêtes vives),
  `square_ring` (une dalle carrée percée d'un rond) et `add_poly_split` (un polygone plat coupé aux
  limites des cases) ; l'image de la bande a une rangée par face, éclairée selon sa face.
- **Les couleurs de NTM NEXT** : relevées dans le jar de NTM NEXT 1.0.5 en CI (couleur moyenne et
  cinq tons principaux par texture, `tmp/ntm-inspect`, aucune image gardée). Les aciers prennent le
  gris d'ardoise des blocs de son réacteur à eau pressurisée (`pwr_casing`, `pwr_block`,
  `pwr_control`), le béton celui de `concrete`, la bande et le cadre de la porte les couleurs de
  `concrete_ext_hazard`. Le tableau est dans « Le modèle » (`docs/CONTENU_DOHY.md`). Les brides
  bleues et rouges des tubulures restent : elles disent où brancher l'eau et la vapeur. Le pupitre
  suit pour ses cadres d'acier.
- Collisions : le socle est une boîte carrée (au lieu de trois). 11 985 facettes (12 097 avant).
- **Les grappes bougent** : les 89 mécanismes s'arrêtent plus bas (bouchon à 226 pixels, bobines de
  207,5 à 217,5) ; leurs tiges sont dessinées par le jeu (`EprRenderer`, rendu hors de sa tranche de
  monde, jusqu'à 64 blocs) : 12 pixels de course au-dessus du bouchon, un bout de la couleur du groupe
  (dans les tons des grappes du RBMK de NTM NEXT). Nouveau paquet `EprConsoleNet.Rods` (l'insertion de
  0 à 200 et le groupe : 178 octets), envoyé par `EprBlockEntity.broadcastRods` aux joueurs à moins de
  64 blocs, tous les deux ticks si elles bougent, toutes les deux secondes sinon ; le client glisse d'un
  envoi à l'autre (`acceptRods`, `rodShown`). La matière `tige` du modèle (blanche, l'éclairage cuit)
  est teintée face par face ; `EprShapes` exporte l'axe, le pas, le bouchon et la course.
- **Essayé en jeu** (CI, NTM NEXT 1.0.5, `tmp/epr-grappes`) : 6 vérifications sur 6.

| Vérifié en jeu | Résultat |
|---|---|
| Le client reçoit les grappes | oui ; écart au serveur nul à l'arrêt |
| Démarrage, grappes d'arrêt insérées à 44 % | écart au serveur 0,002 |
| En marche, pilotage inséré à 54 % | écart au serveur 0,003 |
| Arrêt d'urgence | la chute vue tick par tick : 34 positions, 26 ticks à mi-course, 0,07 de retard au plus ; tout en bas ensuite |

### 2026-12-10 (suite) — L'EPR et la turbine modulaire de NTM: Cursed

Demandé : « Avec ntm cursed addon le réacteur est compatible avec les turbines custom ? », puis « Oui »
pour l'essayer.

- **Lu d'abord** (le code de Cursed 1.0.1, la version du serveur, rien de copié) : les piquages de la
  turbine modulaire sont sur le réseau de tuyaux de NTM et prennent ses vapeurs ; chaque étage vide sa
  cuve à chaque tick ; le courant vient des générateurs (régulés à 60 tours/s).
- **Essayé en jeu** (CI) : l'EPR, deux étages 9 × 9 (vapeur dense, puis vapeur), 98 générateurs, la
  turbine la plus longue (300 blocs), deux tours, un FEnSU ; les piquages réglés à l'identifiant de
  fluide de NTM, la turbine assemblée d'un clic. **Compatible, rien à changer dans l'EPR.**
- Documenté dans « La centrale » (`docs/CONTENU_DOHY.md`), « Le rendement » (`docs/BALANCE.md`) et
  la fiche « Centrale EPR » (section « Turbine Cursed »).

| Vérifié en jeu (NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1, CrankShaft 1.7.1) | Résultat |
|---|---|
| Vapeur à pleine puissance | 186 960 mB/t, tout pris, 0 rejeté |
| Régulée à 60 tours/s | **2 785 598 HE/t**, 28 424 par générateur, 0,80 fois les deux Léviathan |
| Overdrive III | 93 à 121 tours/s, **8 978 891 HE/t**, 2,57 fois les deux Léviathan |
| Branchée à pleine puissance | emballement jusqu'à 500 tours/s quelques secondes, puis 60 |
| Eau, FEnSU | boucle fermée ; tout le courant stocké |

### 2026-12-10 (suite) — Le réacteur EPR : rendement × 9, la centrale à deux Léviathan

Demandé : « Augmente le rendement de EPR pour qu'il ne fonctionne qu'avec des turbines leviathan ».
Deux questions posées d'abord : de combien (réponse : « ×9 ») ; faut-il supprimer la vapeur que donnent
les pompes à l'arrêt (réponse : « Non, laisser »).

- **Le rendement** (`EprBlockEntity.YIELD = 9`) : pour la même chaleur du cœur, le secondaire vaporise
  neuf fois plus d'eau — 187 770 mB/t de vapeur dense à pleine puissance, pour 18 777 mB/t d'eau. Une
  turbine industrielle de NTM en prend 15 000 : il en faudrait treize et treize ; le Léviathan prend
  tout.
- **Le cœur ne change pas** (`EprCore` : un commentaire). Tout ce qui se compte en mB au secondaire
  change d'échelle avec le rendement — générateurs de vapeur (36 millions de mB), réserve de vapeur
  (9 millions), bâches ASG (3,6 millions, 1 350 mB/t, remplies à 900 mB/t) — pour garder les niveaux,
  les seuils et les durées. La bâche de l'enceinte, eau du primaire, garde la sienne (4 500 mB d'eau
  alimentaire en font 500).
- **Les sauvegardes d'avant sont converties au chargement** (clé `yield`, absente : rendement 1) : un
  réacteur déjà posé garde ses niveaux, au lieu de se réveiller à 11 % d'eau au mieux, sous le seuil de
  l'arrêt d'urgence.
- **L'écran** (`EprMenu`, `EprScreen`) reçoit les mêmes entiers de 16 bits qu'avant et multiplie par le
  rendement ; le débit de l'ASG s'écrit avec son espace des milliers.
- **La centrale, montée et mesurée en jeu** avec les mods du serveur : l'EPR et son pupitre, deux
  Léviathan en cascade (le premier sur la vapeur dense, levier tiré à la main), deux grandes tours de
  refroidissement, un FEnSU ; 96 conduits, 19 câbles. **3 496 151 HE/t**, les mêmes nombres à deux
  essais ; des captures envoyées, dont un plan annoté.
- **Ce que le rendement n'interdit pas** : à consigne réduite (16 %), deux turbines industrielles et
  deux derrière avalent encore toute la vapeur (calculé, pas essayé). Un vrai verrou serait un autre
  lot.
- **Documentation** : « La vapeur », « La sûreté » et une section « La centrale » dans
  `docs/CONTENU_DOHY.md` ; la fiche d'encyclopédie « Centrale EPR », la fiche « Réacteur EPR » à jour.

| Vérifié en jeu (NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1, CrankShaft 1.7.1) | Résultat |
|---|---|
| Une sauvegarde d'avant le rendement | 3 000 000 mB d'eau, 500 000 de vapeur, ASG 400 000 / 200 000 / 0 / 400 000 → 27 000 000, 4 500 000, 3 600 000 / 1 800 000 / 0 / 3 600 000 |
| Le levier du Léviathan HP, tiré à la main | vapeur dense → vapeur ; son conduit ne se raccorde qu'après |
| Les raccords | 21 attendus, tous faits |
| Vapeur à pleine puissance (99,8 %) | 186 960 mB/t, tout pris par le Léviathan HP, 0 rejeté |
| Léviathan HP, Léviathan BP | 317 832 HE/t, 3 178 319 HE/t : **3 496 151 HE/t**, 7,65 HE par TU, 7,63 fois les quatre turbines industrielles |
| Tours de refroidissement | 18 696 mB/t à deux, au plus 9 351 mB sur 10 000 chacune |
| Eau de l'EPR, boucle fermée | 26 944 362 → 26 944 357 mB en 660 ticks |
| FEnSU | 3 496 151 HE/t stockés |
| L'écran du réacteur | 187 110 mB/t ; entiers envoyés : 2 994, 20 772 |
| Réacteur à l'arrêt, sans combustible | 27 570 HE/t (3 604 avant le rendement) |
| Conduit de vapeur dense cassé | réserve 9 000 000 mB, 187 155 mB/t rejetés, « SOUPAPES DES GV OUVERTES » |
| Eau perdue, depuis 40,5 % | ASG au tick 204 (203 calculés), arrêt d'urgence « niveau bas des GV » 135 ticks plus tard (135 calculés) |
| `tools/EprCoreTest.java` | la conduite automatique tient ses nombres de référence |

### 2026-12-10 (suite) — Le réacteur EPR : une chaîne de production essayée avec NTM, les piquages

Demandé : « Peux-tu tester une chaîne de production avec EPR, la console, une ou plusieurs turbine pour
la vapeur, une ou deux tours refrigerante, et un bloc de stockage d'énergie pour la production d'énergie
et m'envoyer des captures ».

- **La chaîne, montée en jeu** (CI, NTM NEXT 1.0.5) et posée comme le joueur la pose : l'EPR et son
  pupitre, quatre turbines à vapeur industrielles de NTM (deux sur la vapeur dense, levier tiré à la
  main ; deux sur la vapeur qu'elles rendent), une grande tour de refroidissement, un FEnSU ; 92 conduits
  universels réglés chacun sur son fluide, 18 câbles. **Elle tourne telle quelle** (tableau) ; quatre
  captures envoyées, dont un plan annoté.
- **Ce que NTM en dit** (lu en CI, ses noms et ses données, rien de copié) : ses conduits prennent et
  versent dans toute capacité de fluide de NeoForge, donc dans les brides de l'EPR ; un conduit est
  réglé sur un fluide ; une turbine industrielle ne fait qu'une détente et prend au plus un cinquième de
  sa cuve par tick (15 000 mB/t de vapeur dense, 150 000 de vapeur) : il en faut deux et deux pour un
  EPR ; son conduit de vapeur dense ne se raccorde qu'une fois le levier tiré ; les piquages des
  multiblocs sont à des cases précises (turbine : sept ; tour : douze au pied ; FEnSU : six pieds).
- **Un défaut trouvé, corrigé** (`EprPartBlock`) : les parties du réacteur n'ont pas d'entité de bloc,
  et NeoForge n'invalidait donc rien à leur pose ni à leur retrait. Un tuyau qui garde en mémoire la
  capacité de la case voisine (`BlockCapabilityCache`, comme les bus d'AE2) gardait la cuve d'un
  réacteur cassé et ne voyait pas le suivant. Elles appellent maintenant
  `level.invalidateCapabilities`. Les conduits de NTM, eux, se raccordaient déjà seuls.
- **Noté, pas touché.** À l'arrêt, même sans combustible, les pompes primaires (3 600 TU/t) donnent
  encore un filet de vapeur : 3 604 HE/t aux turbines (gardé, à la demande). La minimap de l'atlas reste
  à l'écran quand F1 cache le HUD.

| Vérifié en jeu (NTM NEXT 1.0.5) | Résultat |
|---|---|
| Les machines posées | turbine : 63 cases, 7 piquages ; tour : 1 053 cases, 12 piquages ; FEnSU : 450 cases, 6 pieds — aux places lues dans les données de NTM |
| Les détentes, lues chez NTM | 1 mB de vapeur dense → 10 mB de vapeur et 2 HE ; 100 mB de vapeur → 1 mB de vapeur basse pression et 200 HE |
| Les leviers, tirés à la main | turbines HP sur la vapeur dense : cuves de 75 000 et 300 000 mB (750 000 et 3 000 000 pour les BP) |
| Les raccords | 19 attendus, tous faits ; les deux du conduit de vapeur dense seulement après les leviers ; aucun le long d'une paroi sans piquage |
| Eau par la bride bleue, vapeur par la rouge | 2 999 400 mB entrés par la bleue, 0 par la rouge |
| Vapeur à pleine puissance (99,9 %) | 20 821 mB/t pris par les deux turbines HP, 0 rejeté, réserve de l'EPR vide |
| Turbines | HP 20 779 HE/t chacune, BP 208 199 HE/t chacune : **457 956 HE/t** pour 458 319 TU/t (99,9 %) |
| Tour de refroidissement | 2 082 mB/t de vapeur basse pression condensés, panache |
| Eau de l'EPR, boucle fermée | 2 977 287 → 2 977 274 mB en 658 ticks |
| FEnSU | 457 956 HE/t stockés, tout ce que sortent les turbines |
| Démarrage, réacteur déjà à pleine puissance | 369 204 HE/t en moyenne sur la première minute (les volants se lancent) ; 457 890 sept minutes et demie plus tard |
| Réacteur à l'arrêt, sans combustible | 3 604 HE/t (la chaleur des pompes) |
| Pupitre | lié à 9 blocs, écrans en marche, 999 ‰ côté client |
| Réacteur cassé puis reposé, conduits en place | les conduits de NTM se raccordent seuls ; l'eau de la tour (10 000 mB) repart vers le réacteur |
| Un cache de capacité de NeoForge sur la bride bleue | sans le correctif : la cuve du réacteur cassé, puis une cuve périmée ; avec : plus rien, puis la nouvelle cuve |

### 2026-12-10 (suite) — Le réacteur EPR : le pupitre de conduite, les grappes une par une

Demandé : « je voudrais aussi le même système de contrôle que le RBMK avec un multibloc station
console (NTM NEXT) », puis, en cours de route : « le pupitre de conduite doit être animé et fonctionnel
comme celui du RBMK ».

- **Relevé d'abord** : le pupitre du RBMK de NTM NEXT 1.0.5, lu en CI (les noms et les textes, rien de
  copié) : la grille, le choix des colonnes, « toutes les barres » et « aucune », cinq groupes de
  couleur (clic : choisir ; clic droit : ranger), le niveau à appliquer, l'AZ-5 sous son capot, six
  écrans de mesure à affecter, la courbe de flux, l'outil de liaison (`hbm:rbmk_tool`).
- **Les grappes, une par une** (`EprRods`, `EprCore`) : 89 grappes aux places des 89 mécanismes du
  couvercle, 36 de pilotage (2 500 pcm) et 53 d'arrêt (7 500 pcm), cinq groupes de couleur. **En
  automatique, rien ne change** : l'ancien cœur et le nouveau donnent les mêmes nombres au bit près
  (quatre scénarios, 187 relevés). **En manuel**, chaque grappe suit le niveau qu'on lui donne (2 % par
  seconde), le bore suit sa cible (10 ppm/s) ; les protections restent. Une grappe désalignée de sa
  famille fait de l'ombre à son assemblage (−50 % au plus) et à ses voisins, ou tire la puissance à elle
  (+50 %). Sauvegarde en version 3 ; une sauvegarde d'avant reprend ses deux familles d'un bloc.
- **Le multibloc** (`dohy:epr_console`, 5 × 3 × 2) : un pupitre incliné de cinq modules (l'arrêt
  d'urgence au milieu) devant un mur d'écrans ; maillage et textures par `tools/epr_assets.py`, comme la
  cuve. Il se lie au réacteur le plus proche (48 blocs), se relie par son bouton LIER ou par l'outil de
  liaison du RBMK de NTM (`EprLink`).
- **Vivant** (`EprConsoleRenderer`, `EprConsolePainter`) : à moins de 32 blocs, le grand écran montre la
  carte du cœur en direct (puissance par assemblage, une barre par grappe), l'état, la puissance, le
  bore, le xénon, l'alarme ; les six petits, les six mesures (celui de la puissance trace sa courbe) ;
  les touches s'allument selon l'état, un cadre rouge bat en alarme. Une texture par pupitre, repeinte
  au tick du client ; plus loin, les écrans peints du modèle (éteint, arrêt, marche, alarme).
- **L'écran** (`EprConsoleMenu`, `EprConsoleScreen`) : la carte où l'on choisit (clic, glisser), TOUTES,
  AUCUNE, PILOTAGE, ARRÊT, les cinq groupes, le niveau d'extraction (barre, boutons, clavier) et
  APPLIQUER, AUTO / MANUEL, la consigne ou la cible de bore, la puissance et sa courbe, DÉMARRER, l'arrêt
  d'urgence sous son capot, six écrans de mesure. L'état du pupitre (`EprConsoleState`) part par paquet à
  l'écran ouvert et aux écrans du mur ; les commandes portent le choix d'assemblages.
- **La salle de commande du réacteur reste** : elle dit « MARCHE MANUELLE » et « GRAPPES DÉSALIGNÉES ».
- **Recette** (NTM NEXT) : trois vitres ; circuit analogique, contrôleur PWR, circuit analogique ; plaque
  d'acier, lingot de bore, plaque d'acier. Fiche d'encyclopédie « Pupitre EPR ».
- **Deux essais de plus en CI, sans Minecraft** (`tools/EprCoreTest.java`,
  `tools/EprConsolePainterTest.java`) : la conduite automatique tient ses nombres de référence, le
  pilotage manuel reste jouable, et les écrans ne dessinent rien hors de leur image (un rectangle
  dehors arrêterait le rendu).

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

### 2026-12-10 — Le réacteur EPR : la cuve en maillage, ronde et lisse

Demandé : « pour le réacteur EPR refais le modèle et les textures, je veux qu'elles soient lisses et
rondes comme sur les images à ta disposition » (deux images : une planche en coupe d'une cuve de
réacteur à eau sous pression, une image de synthèse d'une cuve d'EPR), « je voudrais aussi le même
système de contrôle que le RBMK avec un multibloc station console (NTM NEXT) » — le pupitre est le lot
suivant.

- **Un vrai maillage, plus des boîtes.** La sonde (`api-probe.yml`) a montré que NeoForge 26.2 garde
  son chargeur OBJ (`"loader": "neoforge:obj"`, clés `model`, `flip_v`, `shade_quads`,
  `automatic_culling`, `emissive_ambient`, `mtl_override`) ; `map_Kd` y nomme une entrée des
  `textures` du modèle. `tools/epr_assets.py` est réécrit : des surfaces de révolution (48 facettes
  par tour pour la cuve, 20 pour les tubulures, 6 pour les mécanismes), 12 097 facettes rangées case
  par case, un OBJ par case (260 cases dessinées sur 375), tourné par l'état de bloc.
- **Lisse** : une image par matière (512 × 256), rangée par la direction de la normale (longitude,
  latitude), l'éclairage et le reflet cuits dedans ; chaque sommet y prend le point de sa normale
  lissée. `"shade_quads": false`, sans occlusion ambiante : plus aucune marche d'une facette à l'autre.
- **La machine** : le puits rond de béton et son collier rayé (la porte et ses trois écrans, deux
  hublots ronds), quatre colonnes et une ceinture d'appui, le fond hémisphérique bleuté, la virole et
  ses soudures, huit tubulures forgées (bride bleue l'eau, rouge la vapeur), les brides et leurs 44
  goujons, le couvercle bombé, ses oreilles et **89 mécanismes de grappes**, un par grappe du cœur
  (`EprShapes.RODS` : leurs places dans les 17 rangées, pour le pupitre à venir).
- **Retirés** de l'ancien modèle, qui ne sont pas sur les images : le socle carré, le berceau et le
  palonnier jaunes, la plaque antisismique, les feux d'obstacle. Rien d'autre ne change : structure
  5 × 5 × 15, piquages, états `etat` et `corium`, collisions (aux mêmes cotes, jamais un cube entier).
- **Le corium** : les deux hublots et le fond du puits luisent (`emissive_ambient`), l'écran de la
  porte aussi.

| Vérifié en jeu (NTM NEXT 1.0.5, CrankShaft 1.7.1, rendu du jeu) | Résultat |
|---|---|
| Chargement | 559 fichiers, aucun modèle ni texture manquant, aucune erreur OBJ dans le journal du client |
| Pose | 375 cases, la cuve ronde et lisse (captures de jour : face, dos, tubulures, couvercle, fond, de loin) |
| Piquages | 1 000 mB d'eau par chacune des 4 brides bleues, 1 500 mB de vapeur par chacune des 4 rouges ; anciens piquages fermés |
| Vapeur que personne ne prend | 20 710 mB/t rejetés devant les tubulures rouges, à pleine puissance (n = 0,999) |
| Corium dans le récupérateur | `corium=true`, les hublots et l'écran d'alarme luisent la nuit |
| Objet | la miniature de la cuve, en main et dans la barre |

**Sodium : pas vérifiable.** Deux essais avec Sodium 0.9.4 (le seul publié pour 26.2) : avec
CrankShaft 1.7.1, le client s'arrête au premier rendu (`NoSuchMethodError` dans le mixin de CrankShaft
sur `SodiumWorldRenderer`) ; avec CrankShaft 1.7.2, c'est le mixin de NTM NEXT 1.0.5 sur le rendu des
blocs de Sodium qui casse chaque tronçon (`BakedQuad.hasAO()` introuvable). Aucun des deux ne passe par
DoHy : les mods du serveur ne tournent pas avec Sodium sur 26.2, la question ne se pose pas.

### 2026-12-09 (suite) — Le spawn : la place ronde du Grand cristal

Demandé : « met à jour le spawn, je voudrais cet agencement » (une capture : le Grand cristal au
milieu d'une place ronde, au-dessus d'un bassin, huit stands bleus autour), puis « toute la place »
et « fais du terraforming ».

- **Relevé d'abord** : la carte de Gendry's Tavern téléchargée en CI, le terrain autour de la place
  lu colonne par colonne (hauteurs, blocs, arbres) : la colline monte à l'est (jusqu'à 216), le pré
  descend à l'ouest et au sud-ouest (jusqu'à 196), la taverne et son chemin au nord, la route pavée
  de l'est, celle de l'ouest et le bord de l'île (x 134 au droit de la place).
- **La place ronde** (`SpawnBuilder.roundPlaza`) : 61 blocs de diamètre au niveau 205 ; le cristal
  sur un socle au milieu d'un bassin à deux paliers, ses ancres sur des socles (les chaînes du
  modèle à 0,5 descendent à neuf blocs, aux points cardinaux : relevé dans le modèle du jar), un
  disque de pierre en anneaux, un liseré, les huit Ateliers des maîtrises sur estrades à tapis bleu
  (deux avant), un anneau de pavé de boue ; les étals du commerce à l'ouest, de la carrière à l'est.
- **Le terraforming** (`SpawnBuilder.terrain`) : des replats au niveau de la place (la place, le
  débarcadère, la cour de la halle et celle de l'autel, le jardin, le bastion, le chemin de la
  taverne), tenus par des murs de pierre de taille coiffés d'un muret là où le pré est plus bas ; la
  colline rabattue ailleurs (un mur de trois, puis un talus à un pour un sur dix blocs, des
  épicéas). Maisons, routes pavées, eau et deux blocs autour intouchés, rien près du bord de l'île.
- **Les services autour** : la halle des box au nord-est (21 blocs de large au lieu de 25), l'autel
  au nord devant la taverne, la Fonderie sur un bastion au sud-ouest, le jardin du sud-est
  (l'ascenseur ; en décembre le sapin et le Père Noël), l'arrivée sur un débarcadère au sud, la
  planque du receleur sous l'anneau au sud-ouest. Le PNJ des événements est à l'ouest de l'arrivée.
- **Village version 3** : le spawn du serveur se reconstruit à la prochaine visite (l'île est
  recopiée, puis la place se tire sur le terrain neuf).

| Vérifié en jeu (carte de Gendry's Tavern, captures CI, décembre) | Résultat |
|---|---|
| Construction | version 1010031 ; la place : 38 481 blocs, 58 enseignes, 14 guichetiers ; aucun PNJ dans un bloc ni sans sol |
| Le cristal | sur son socle (y 207) au milieu de l'eau, les quatre ancres sur leurs socles |
| Les huit Ateliers, les étals | les ateliers sur leurs estrades (y 207) ; le commerce à l'ouest, la carrière à l'est contre le mur de la pente |
| Halle, autel, fonderie, jardin | la halle au nord-est (faîte y 217), la prêtresse sur l'autel, la forge sur le bastion, l'ascenseur dans le jardin |
| Terraforming | la pente de l'est rabattue (y 209 à x 116, 212 à x 120), l'escalier de l'ouest jusqu'au pré (y 200 à x 50), celui du nord-est jusqu'au chemin (y 209 à x 118), le chemin de la taverne en terre battue |
| Décembre | décor de Noël posé (888 blocs) : le sapin dans le jardin, la neige ; la Lutine à l'ouest de l'arrivée |

### 2026-12-09 (suite) — Le plantage des bannières sous Flywheel

Demandé : « pourquoi mon jeu crash ? », puis « corrige ».

- **Le plantage** : cinq rapports dans l'instance du joueur, deux le 29 novembre et trois le 9 décembre,
  toujours au même endroit (vers x −20, z −4570), toujours le même : « Flywheel worker task failed »,
  `ConcurrentModificationException` dans `Sheets.getBannerSprite`. Vanillate, livré dans CrankShaft
  1.7.1, dessine les créatures sur les fils de Flywheel ; une créature qui tient une bannière en main
  demande les sprites de ses motifs, que le jeu range dans une `HashMap` remplie à la première demande.
  Deux fils sur des motifs pas encore rangés : l'exception, et le client s'arrête. Rien de DoHy dans la
  pile.
- **Le correctif** (`mixin/SheetsMixin`, client seulement) : les deux caches de `Sheets`,
  `BANNER_SPRITES` et `SHIELD_SPRITES` (relevés par la sonde : les seuls champs modifiables de la
  classe), deviennent des `ConcurrentHashMap` à l'initialisation de la classe.
- **En attendant ce jar**, Vanillate a été coupé sur le PC du joueur (`enabled = false` dans
  `config/vanillate-client.toml`, l'ancien fichier gardé en `vanillate-client.toml.bak`) ; avec ce jar,
  il peut revenir à `true`.

| Vérifié en jeu (CrankShaft 1.7.1, Vanillate actif, Flywheel allumé) | Résultat |
|---|---|
| Les deux caches | `ConcurrentHashMap` tous les deux |
| Témoin : 8 fils × 400 tours sur une `HashMap` comme celle du jeu, 43 motifs | 585 `ConcurrentModificationException`, 21 tours au mauvais compte |
| La même course sur les vrais caches, bannières puis boucliers | 0 exception, 0 tour faux, aucun fil bloqué |
| 16 husks tenant une bannière et un bouclier à motifs, caches vidés | dessinés, les 43 motifs rangés par le rendu, le client tient |

### 2026-12-09 (suite) — Le réacteur EPR : la cuve, lisse

Demandé : « je ne suis pas satisfait du modèle de bloc, j'aimerais qu'il ressemble à une vraie cuve de
réacteur, propose-moi des modèles ». Trois propositions rendues (A, la cuve nue ; B, la cuve en coupe ;
C, la cuve en service) ; choisie : « A, refais les textures, dans le thème de NTM NEXT, pas de
pixels », puis « je veux moins d'icônes, et que la cuve soit lisse ».

- **Le modèle** (`tools/epr_assets.py`) : la cuve sur son socle — porte du sas entre les deux hublots du
  récupérateur, berceau, fond hémisphérique, virole et soudures, huit tubulures (bleues l'eau, rouges la
  vapeur), brides, couvercle, forêt des mécanismes, palonnier et feux. Plus de voyants, de plaque, de
  trèfle ni de brides à pictogramme.
- **Lisse** : tranches en marches fines en quatre quartiers, l'éclairage d'une vraie surface ronde cuit
  dans des variantes de texture, `"shade": false`.
- **Textures** peintes en 128 × 128, lisses, dans l'esprit de NTM NEXT.
- **Les piquages** passent aux brides des tubulures (y = 9) ; les soupapes crachent devant les rouges.

| Vérifié en jeu (NTM NEXT 1.0.5) | Résultat |
|---|---|
| Pose | 375 cases, la cuve entière, lisse (captures de jour, de face, de dos, de haut) |
| Piquages | 1 000 mB d'eau par chacune des 4 brides bleues, 1 500 mB de vapeur par chacune des 4 rouges ; anciens piquages fermés |
| Vapeur que personne ne prend | 20 710 mB/t rejetés, nuages devant les tubulures rouges |
| Corium dans le récupérateur | `corium=true`, les deux hublots rougeoient la nuit |
| Objet | la miniature de la cuve, en main et dans la barre |

### 2026-12-09 (suite) — Le réacteur EPR : la sûreté

- **Quatre trains de sauvegarde**, chacun suffisant seul : sa bâche ASG (400 000 mB) nourrit les GV sous
  30 %, sa part de l'injection de sécurité (250 mB/t) puise dans l'IRWST (2 000 000 mB) ; l'eau
  alimentaire au-dessus de 50 % les remplit ; un train s'isole à la salle, deux pour démarrer.
- **Le gavé-ouvert** : soupapes du pressuriseur à 176 bar, l'injection remplace l'eau qui bout.
- **L'accident grave** (`EprCore`, `EprAccident`) : cœur découvert sous 35 % d'eau, gaines oxydées à
  1 200 degrés, fusion à 2 800 ; la cuve cède 5 min plus tard, le corium coule dans le récupérateur noyé
  par l'IRWST (les hublots du radier rougeoient) ; à sec, le radier cède en 10 min (corium de NTM dessous,
  radon, retombées, tout le serveur prévenu). Un cœur dégradé renoyé à temps se vide pour repartir.
- **Le rayonnement par la porte** (interface `DirectSource` des sources directes) : assemblages sortis,
  cœur abîmé (200 à 30 000 mSv/s au contact selon le stade). Le réacteur fondu cassé ne rend rien.
- **L'onglet SÛRETÉ** de la salle de commande ; la raison d'un démarrage refusé.

| Vérifié en jeu (NTM NEXT 1.0.5) | Résultat |
|---|---|
| Un train, DÉMARRER ; puis quatre | refusé ; puis 99,8 % |
| Eau coupée | AU à 1 338 ticks, l'ASG tient les GV (au plus bas 22 %) |
| ASG vides | soupapes puis injection : primaire au plus bas 90 % |
| IRWST vide | fusion ; la cuve cède 5 min plus tard ; corium noyé, hublots lumineux |
| Récupérateur à sec | radier percé en 10 min, 15 blocs de corium dessous |
| Casser le réacteur fondu | rien au sol, 9 blocs de corium, radon |
| Porte | 4 assemblages chauds : 200 mSv/s ; cœur dégradé à 50 % : +100 |
| TMI | dégradé à 10 %, renoyé, cuve vidée (241 chauds), réparé |

### 2026-12-09 (suite) — Le réacteur EPR : la salle de commande

- **L'écran** (`EprMenu`, `EprScreen`, kit de DoHy), d'un clic sur n'importe quelle partie : carte du cœur
  (241 positions, couleur d'usure, plutonium marqué, lueur bleue en marche), puissance et consigne,
  marche-arrêt-réarmer, arrêt d'urgence, vider la cuve, primaire, grappes, bore, xénon, réactivité,
  période, chaleur résiduelle, vapeur, alarmes ; les trois cases et l'inventaire.
- Accroupi, l'état dans le chat (le bouton marche-arrêt passe à l'écran).

| Vérifié en jeu | Résultat |
|---|---|
| Écran ouvert, cœur en trois tiers et MOX, en marche | 99,7 % ; carte en couleurs |
| Consigne −10 −10 +1 | 81 %, puissance 80,7 % |
| Arrêt d'urgence, vider la cuve | arrêt « manuel » ; 241 assemblages sortis |

### 2026-12-09 (suite) — Le réacteur EPR : le cœur et la vapeur

- **Le cœur** (`EprCore`, sans rien de Minecraft, éprouvé hors du jeu puis en jeu) : 241 assemblages de
  REP de NTM (`hbm:pwr_fuel_*`, l'énergie que NTM leur donne), cinétique ponctuelle, grappes de pilotage
  et d'arrêt, bore, xénon, Doppler et modérateur, chaleur résiduelle ; 459 000 TU/t, 295,2 → 319,8 degrés.
- **La vapeur** : l'eau des piquages bleus devient vapeur dense de NTM (`hbm:hotsteam`) aux vannes des
  coins, 220 TU par mB d'eau ; les soupapes rejettent ce que personne ne prend.
- **La conduite automatique** : démarrage (marge d'arrêt, approche par dilution), consigne à 1 % par
  seconde, bore dans sa bande, rechargement cuve ouverte (les épuisés sortent chauds, pour la piscine).
- **Les protections** : arrêt d'urgence sur puissance, assemblage, période, pression, température,
  ébullition, niveau des GV ; voyants de la porte lumineux (arrêt, marche, alarme).

| Vérifié en jeu (NTM NEXT 1.0.5) | Résultat |
|---|---|
| Cœur neuf de 241 `meu`, démarrage, 10 min | 99,9 %, 295,2 → 319,5 degrés, 155,0 bar, 20 640 mB/t de vapeur dense |
| Piquages (vapeur, eau, objets par le radier) | vapeur prise, eau entrée, lave refusée, assemblages entrés |
| Eau coupée | arrêt d'urgence sur niveau bas après 1 450 ticks |
| Rechargement | assemblage usé sorti en `hbm:pwr_fuel_hot_meu` |
| Casser un réacteur chargé | l'EPR et ses assemblages au sol |

### 2026-12-09 (suite) — Le réacteur EPR : la structure

Demandé : « Parfait, j'aimerais maintenant un nouveau réacteur ntm », puis « EPR, aide toi de
wikipedia et je voudrais un énorme multi bloc (genre 5x5x15), avec texture 3D dans la même DA que ntm
next, cursed, space ».

Livré en plusieurs PR empilées ; celle-ci pose la structure et le modèle.

- **Le multibloc** (`dohy:epr`, parties `dohy:epr_part`) : posé d'un bloc, porte du sas vers le joueur,
  il se déploie en 5 × 5 × 15 si les 375 cases sont libres (sinon la pose est refusée, avec un message).
  Les parties renvoient les clics à la commande ; casser une partie rend le réacteur en objet.
- **Le modèle 3D** (`tools/epr_assets.py`, 33 textures, un modèle par case) : radier et récupérateur de
  corium, puits et cuve, forêt des mécanismes de grappes, quatre générateurs de vapeur numérotés en
  ailes de moulin avec leurs pompes, pressuriseur, lignes de vapeur et vannes d'isolement aux coins
  (piquages vapeur), piquages d'eau sur les flancs, passerelles et pont polaire, feux d'obstacle. Dans
  l'esprit de NTM NEXT, Cursed et Space, rien n'est copié.
- **La recette** (NTM NEXT) : 4 chaudières industrielles, le contrôleur PWR, la cuve PWR, 2 ducretes
  renforcés, 1 bloc de zirconium.

| Vérifié en jeu (NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1) | Résultat |
|---|---|
| Pose par `setblock`, porte au sud | 374 parties à leur case, la commande en place |
| Les quatre orientations côte à côte | 4 × 374 parties, le coin (0, 14, 4) au bon endroit pour chacune |
| Un bloc de pierre dans le volume | `fits` faux, la pose refusée (état nul) |
| Formes | la porte pleine, la case vide du haut traversable, la cuve solide |
| Clic sur la partie (4, 9, 4) | renvoyé à la commande (réussi) |
| Casser la partie (4, 7, 4) | les 375 cases vides, un objet `dohy:epr` au sol |
| Recette | `dohy:epr` chargée (NTM NEXT présent) |
| États des parties | 1 500 (4 orientations × 5 × 15 × 5) |
| Rendu (captures de face, de trois quarts, de dos, de dessus, du pied, du cœur, de nuit) | tous les modèles résolus, aucune texture manquante |

### 2026-12-09 (suite) — La piscine de combustible

Demandé : « Refais le modèle du bloc, un modèle 3D, 1 2 (utilise le mod ntm pour ce système) 3 4,
n'hésite pas à modifier le mod ntm, en mettant des crédits ».

Le fût de piscine de NTM NEXT est modifié de l'extérieur (crochets facultatifs `mixin/ntm`, assets de
DoHy chargés après NTM), avec les crédits à l'équipe de NTM NEXT.

- **Le ratelier en 3D** : seize tubes d'acier, quatre capots de levage, douze alvéoles qui montrent un
  assemblage par case pleine (propriété `fill`), noyable (`waterlogged`), transparent à la lumière.
  Un voisin noyé compte comme une face d'eau pour NTM.
- **Le ratelier rayonne son contenu** (rayonnement direct, tag `dohy:sources_conteneurs`) : la somme
  des objets tenus en main (NTM, et les gamma, X et neutrons de Cursed) ; l'eau l'arrête à 1 g/cm³.
- **La chaleur résiduelle** chauffe la piscine (500 TU par degré et par bloc), qui bout à 100 degrés
  et s'évapore couche par couche ; les crayons RBMK tendent vers l'eau. **L'échangeur de piscine**
  (`dohy:pool_exchanger`) la refroidit avec le caloporteur de NTM, par ses tuyaux (300 TU par mB, jusqu'à
  1 500 TU/t) ; le réchauffeur à échange de chaleur de NTM le rend froid.
- **L'accident de dénoyage** : un ratelier chaud sans eau fume à 30 s, prend feu à 2 minutes et
  relâche le radon dense et les retombées de NTM.
- **La lueur bleue de Tcherenkov** (`glow`, 0 à 3) : un voile bleu lumineux dans les alvéoles pleines
  d'un ratelier noyé et chaud, de la lumière (5, 8, 11) et des étincelles dans l'eau.

| Vérifié en jeu (NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1) | Résultat |
|---|---|
| Ratelier posé à sec, 12 puis 5 déchets | `fill=12`, `fill=5`, assemblages à leur place |
| Bassin de 3 x 3 rateliers sous 2 blocs d'eau | les 9 rateliers noyés tout seuls, leurs `fill` justes (12, 6, 3, 12, 12, 9, 1, 0, 12) |
| Faces d'eau comptées par NTM | 5 au milieu du bassin et dans un coin (1 et 3 avant), 0 à sec |
| Rendu | ratelier sous l'eau sans bulle d'air, objet en 3D dans l'inventaire |
| Force : 12 / 5 / 1 déchets d'uranium chauds, 1 refroidi | 9 000 / 3 750 / 750 / 56 mSv/s au contact |
| Ratelier plein à 4,07 blocs, à sec | 543 mSv/s (force / distance² : 543) |
| Sous 2 blocs d'eau, 3 blocs au-dessus | 1,40 mSv/s contre 741 à l'air : 1 sur 530 |
| Bassin 3 × 3 × 3, 12 déchets chauds | 0,138 degré/s (0,142 attendu) |
| Puits sur 12 crayons RBMK à 1 500 degrés | bout, l'eau vaporisée couche par couche, ratelier à sec |
| Échangeur, bassin à 80 degrés | 66,9 degrés après 6,5 s, 35,4 après 40 s, 2 237 mB de caloporteur chaud |
| Crayon RBMK dans une piscine à 79 degrés | reste à 79,4 degrés, bloqué |
| Ratelier de déchets chauds à sec depuis 169 s | 3 feux, 10 couches de retombées, fumée, herbe morte |
| Lueur : ratelier noyé de 12 déchets chauds / d'un seul / à sec | `glow=3`, lumière 11 / `glow=1`, lumière 5 / `glow=0` ; la nuit, ses alvéoles luisent en bleu |

### 2026-12-09 (suite) — Les doses en millisieverts

Demandé : « Pourrais-tu modifier les valeur RAD/s par mSv/s ».

- **1 RAD = 10 mSv** : le RAD de NTM est le rad (0,01 gray), 10 millisieverts pour les gamma, la
  conversion de NTM: Cursed. Le mal des rayons commence à 2 000 mSv, 10 000 mSv (10 Sv) tuent. Seul
  l'affichage change, NTM compte toujours en RAD.
- **DoHy écrit en mSv** : `/abri`, l'annonce des largages, l'encyclopédie (l'unité et les seuils dans
  « Mesurer »).
- **Le reste est converti à l'affichage**, côté client (`nuclear/units/RadUnits`) : le chat (compteurs
  Geiger de NTM et de Cursed, dosimètre, commandes), les infobulles des objets radioactifs (NTM,
  Cursed, Space) et la barre de radiation de NTM (crochets `@Pseudo` facultatifs,
  `dohy-ntm.mixins.json`), en gardant les couleurs.

| Vérifié en jeu (NTM NEXT, Space et Cursed) | Résultat |
|---|---|
| Compteur Geiger de Cursed, à 2 blocs d'un bloc de combustible | 11,0 mSv/s reçus, contamination 125 mSv, plus aucun RAD |
| Dosimètre | 11,4 mSv/s |
| `/abri` | « Rayonnement direct : 11,37 mSv/s » (1,137 RAD/s) |
| Infobulles de 7 objets (uranium, déchets, RadAway, plutonium, corium, polonium...) | 22 lignes en mSv, aucune en RAD (« Retire 1400 mSv » pour le RadAway) |
| Barre de radiation de NTM | « 10 mSv/s » (308 textes convertis) |

### 2026-12-09 — Le rayonnement direct : la distance

Demandé : « Selon toi serait il possible d'avoir le même système de radiation dans la
vraie vie dans le jeu ? », puis « La distance ».

- **Avant** : NTM range la radiation par poches d'air ; un bloc d'uranium remplissait toute sa poche
  de la même valeur, collé à lui ou à huit blocs.
- **Les sources compactes rayonnent en ligne droite** (tag `dohy:sources_directes` : blocs
  d'uranium, de thorium, de plutonium, de polonium, d'actinium, de schrabidium..., combustibles,
  déchets, trinitite, minerai de schrabidium, et le corium solide que NTM laissait inerte) : la dose
  baisse avec le carré de la distance et chaque bloc traversé en arrête sa part (la règle des abris).
  Au contact, la dose est celle du bloc tenu dans l'inventaire.
- **Sans compter deux fois** : ces blocs sont étanches pour NTM, qui n'émet rien depuis un bloc
  étanche ; DoHy rayonne à leur place, sur toutes les créatures à moins de 48 blocs (la tenue protège,
  le Geiger l'affiche). Le yellowcake, les retombées, le sol vitrifié, les fuites, le corium fondu et
  les machines restent dans l'air de NTM. Le garde-fou du démarrage le vérifie.
- **La végétation** meurt autour des sources de plus de 5 RAD/s, comme NTM le fait dans l'air irradié.
- **`/abri`** donne le rayonnement direct et les trois sources les plus fortes (distance, ce qu'il y a
  entre).

| Vérifié en jeu (captures CI, NTM NEXT 1.0.5) | Résultat |
|---|---|
| Sources de NTM au démarrage | 46 vérifiées : 29 rayonnent en direct, aucune autre étanche ; 31 blocs sources (avec le corium solide), de 1 à 750 RAD/s |
| Polonium à 1 / 2 / 4 / 8 / 16 blocs | 573 / 170 / 45,6 / 11,6 / 2,92 RAD/s, le Geiger identique ; 8 → 16 blocs : 3,98 fois moins |
| Derrière un bloc de béton / de planches, à 8 blocs | 5,9 × 10⁻³ / 1,90 RAD/s (1 sur 1 982 / 1 sur 6) |
| Deux sources à la même distance | 2,000 fois une seule |
| Une vache près du polonium | 57 RAD en 4 s ; elle devient une champimeuh (effet de NTM) |
| Air à côté du polonium / du yellowcake | 0 / 9,9 RAD/s (NTM n'émet plus que pour le second) |
| Herbe autour du polonium après 70 s | 195 blocs de terre morte à moins de 13 blocs, aucun au-delà |
| Cube de 27 blocs d'uranium contre un seul, à 8 blocs | 8,8 fois (pas 27 : le tas se protège) |
| Coût | 2,0 ms par seconde (deux sections, un joueur), 0,54 ms par `/abri` |

Détails : `docs/CONTENU_DOHY.md` (« Le rayonnement direct : la distance »), `docs/BALANCE.md`
(§ 6 tresquinquagesies).

**Suite : Space et Cursed** (« Pourrais-tu fixer ces petits problèmes »)

- **Les tests en jeu** chargent maintenant NTM NEXT 1.0.5, Space 1.0.2 et Cursed 1.0.1, les jars du
  serveur (CurseForge, mêmes tailles), en plus de CrankShaft.
- **La force d'une source** est la plus grande entre son danger d'objet et sa règle de source (de NTM
  ou d'un addon) : le bloc de corium solide prend celle de Cursed, 425 RAD/s au contact au lieu de 150.
- **Découvert** : Cursed classe la radioactivité par type. L'uranium, le thorium, le plutonium, le
  polonium, le schrabidium... n'émettent plus que de l'alpha et du radon : posés, ils ne rayonnent pas
  à distance, comme en vrai (NTM ne les faisait déjà plus émettre dans l'air avec Cursed). Le journal
  du démarrage nomme ces 19 blocs ; l'encyclopédie le dit.
- **Le radon des déchets** : un bloc de déchets nucléaires relâche du radon et des retombées (NTM), qui
  chargent l'air de sa section (jusqu'à 18,5 RAD/s) en plus de son rayonnement direct.

| Vérifié en jeu (NTM NEXT, Space et Cursed) | Résultat |
|---|---|
| Forces | corium 425,4 ; uranium, polonium, pavés de corium 0 ; déchets 150 ; minerai de schrabidium 17,3 |
| Bloc de déchets à 4 / 8 blocs, derrière du béton | 9,13 / 2,33 / 1,2 × 10⁻³ RAD/s |
| Bloc de corium solide à 4 blocs | 25,9 RAD/s, le Geiger identique, l'air à côté à 0 |

### 2026-12-08 (suite) — Abris : les bétons et les blocs de protection

Demandé le 2026-12-08 : « Ajoute aussi les autres blocs, béton de ntm et vanilla, et autres blocs
"radiation protection" ».

- **Ajoutés aux murs** : les bétons de NTM (carrelage, lisse, à l'amiante, renforcé, Über, seize
  couleurs, huit Builder's Choice, dalles et marches), les bétons et terres cuites vanilla, les
  briques et dalles de ducrete et de béton, la pierre renforcée, les blocs déco de métal, l'asphalte,
  les sacs de sable, la caisse hazmat, les portes métalliques de NTM, les lumières, le soufre et le
  cinabre taillés, les ampoules de cuivre, les planches et briques de NTM, le quartz et les bois du
  PalaMod, et les blocs de construction de Create, AE2, Tinkers et Biomes O' Plenty s'ils sont là.
- **Corrigé** : les blocs de stockage étaient pris en bloc (`#c:storage_blocks`), uranium, thorium et
  plutonium compris ; NTM n'émet rien depuis un bloc étanche, ces blocs ne rayonnaient donc plus. Ils
  passent par une liste de matériaux non radioactifs, et un garde-fou vérifie au démarrage qu'aucune
  source radioactive de NTM n'est étanche.
- **Inventaire en CI** : tous les blocs pleins restés ouverts ont été listés ; ce qui reste ouvert est
  le terrain naturel, les machines et pièces de multiblocs, les blocs radioactifs, les explosifs, les
  caisses, les grilles de cuivre (des trous) et les absorbeurs de radiation de NTM (ils absorbent la
  radiation autour d'eux et doivent le rester).

| Vérifié en jeu (captures CI, NTM NEXT 1.0.5) | Résultat |
|---|---|
| Blocs étanches | 797 sur 2 812 (NTM 248, vanilla 486, PalaMod 63) ; 2 règles, 21 275 états |
| Sources radioactives de NTM | 46 vérifiées, aucune étanche |
| Un bloc d'uranium posé à l'air libre | 1,74 RAD/s à deux blocs : il rayonne |
| 44 blocs attendus (bétons, dalles, déco, portes, uranium, terrain...) | tous comme prévu |
| Maison en béton vanilla / béton de NTM, sous 3,8 RAD/s | 6,2 × 10⁻⁴ RAD/s dans les deux |
| Maison en terre cuite | 1,9 × 10⁻³ RAD/s |
| Maison en sacs de sable (murs d'un demi-bloc, jours aux angles) | 0,11 RAD/s |

### 2026-12-08 — Les abris anti-radiation : la densité réelle des blocs

Demandé le 2026-12-08 : « Pour ntm next peux-tu vérifier si il y a une config avec de la radiation
en 3D ? », « Penses-tu qu'ajouter PRISM serais pertinent ? », « Aide toi de la réalité, compare les
matériaux présent sur le serveur et ceux dans la vraie vie, techniquement rien n'arrête un
rayonnement », puis « Au travail alors ».

- **NTM NEXT est déjà en 3D**, sans réglage (poches d'air dans des cubes de 16 blocs, vérifié dans
  son code 1.0.5) ; PRISM n'est pas ajouté, ce serait un doublon. Ce qui manquait : que chaque bloc
  protège selon sa matière. Jusqu'ici, une maison en fer, en pierre taillée ou en paladium avait la
  radiation du dehors.
- **La physique** : un facteur 10 tous les 70 g/cm² de matière (épaisseurs de l'OTA pour les
  retombées), un bloc fait 1 m ; jamais zéro. Matériaux inventés : paladium = palladium, endium,
  findium et trixium au niveau du titane.
- **Les blocs de construction ferment les pièces** (règles `rad_resistance` de DoHy) ; le terrain
  naturel reste comme NTM l'a fait.
- **Ce qui traverse les murs** entre dans la pièce : 96 rayons par joueur et par seconde (0,17 ms).
  `/abri` donne la mesure. Debout sur une dalle ou dans la case d'une porte fermée, le joueur reçoit
  la radiation de la pièce (NTM y lisait 0).

| Vérifié en jeu (captures CI, NTM NEXT 1.0.5, 3,9 RAD/s entretenus dehors) | Radiation dans la pièce |
|---|---|
| Règles chargées par NTM | 2 règles, 19 016 états de blocs étanches |
| Plein air | 3,97 RAD/s (inchangé) |
| Maison en laine / en bois | 1,43 / 0,44 RAD/s |
| Bois avec une porte en chêne fermée / ouverte | 0,51 / 3,85 RAD/s (l'air du dehors entre) |
| Verre / pierre taillée | 3 × 10⁻⁴ / 1,7 × 10⁻⁴ RAD/s |
| Pierre taillée avec deux vitres | 5,7 × 10⁻³ RAD/s (33 fois plus) |
| Fer / plomb de NTM | 0 (2 × 10⁻¹² et 2 × 10⁻¹⁷ calculés, sous le seuil de NTM) |
| Pièce creusée dans la roche naturelle | 3,78 RAD/s (la roche n'est pas un mur) |
| Source dans une pièce en pierre taillée (2 RAD/s) | 2,00 RAD/s : pas atténuée |
| Pièce qui vient de se fermer dans l'air irradié | garde l'air enfermé (0,11 RAD/s), qui baisse ensuite |
| Debout sur le sol / sur une dalle | 3,60 / 3,96 RAD/s reçus (sans DoHy : 0 sur la dalle) |

Détails : `docs/CONTENU_DOHY.md` (« Les abris anti-radiation »), `docs/BALANCE.md`
(§ 6 duoquinquagesies).

### 2026-12-07 (suite) — Le Nouvel An au spawn

Demandé le 2026-12-07 (« 1 2 3 4 5 directement » ; la proposition 5 : compte à rebours, feu
d'artifice et un cadeau le 31 décembre, retirés seuls ensuite). Rien n'est posé dans le monde.

- **Le 31 décembre** dès 18 h, une barre au spawn compte jusqu'à minuit (chez tous dans la dernière
  heure) ; des mots à tous à 23 h, 23 h 30, 23 h 50, 23 h 55 et 23 h 59 ; les dix dernières
  secondes en grand, puis « BONNE ANNÉE 2027 ».
- **Le feu d'artifice** autour du grand sapin du spawn, de minuit à minuit et demie, puis une
  minute à chaque heure pleine du 1er janvier, s'il y a du monde.
- **Le cadeau**, une fois par an du 1er au 6 janvier : 20 270 $ en 2027, deux fusées du nouvel
  an, seize fusées et un gâteau ; le cadeau entier ou rien.
- **Le redémarrage de minuit** (planning « Redémarrage Quotidien » de l'hébergeur) tombait pile sur
  les vœux. **Décalé** (demandé le 2026-12-07, « Oui ») : le 1er janvier, le serveur redémarre à
  1 h ; les autres jours, rien ne change (plannings 32813 de février à décembre, 36505 de janvier
  du 2 au 31, 36504 le 1er janvier à 1 h). Le petit feu d'une minute de 1 h saute ; la remise à
  neuf de 1 h de la Mine et des Landes, elle, ne craint pas un redémarrage (elle se refait au
  démarrage).

| Vérifié en jeu (captures CI, horloge décalée au 31 décembre à 23 h 59 min 38 s) | Résultat |
|---|---|
| 23 h 59 min 46 s, au spawn | la barre « 2027 dans 14 s », le mot de 23 h 59 dans le chat |
| 23 h 59 min 55 s | « 5 » en grand, « Bonne annee 2027 dans... » |
| Minuit | « BONNE ANNEE 2027 », le cadeau dans le sac (deux fusées du nouvel an, seize fusées, un gâteau), 20 270 $ |
| Quelques secondes après | des fusées en l'air autour du sapin |
| Le cadeau redemandé ; sac plein ; trois cases libérées | refusé ; attend ; donné (20 270 $) |
| Le 7 janvier, le 31 décembre à 18 h 30 | pas de cadeau ; la barre du soir au spawn |

Détails : `docs/CONTENU_DOHY.md` (« Le Nouvel An au spawn »), `docs/BALANCE.md`
(§ 6 unquinquagesies).

### 2026-12-07 (suite) — NTM NEXT dans la progression : succès, contrats à livrer, centrale de départ

Demandé le 2026-12-07 (« 1 2 3 4 5 directement » ; la proposition 2 : NTM NEXT dans la
progression, sur le modèle d'AE2). Le parcours NTM (64 étapes, de l'enclume à la fusion) existait ;
s'y ajoutent, sans rien en retirer et seulement avec NTM NEXT :

- **Cinq succès** (onglet Autres) : Première centrale, L'or noir, Pile de Chicago, Le RBMK
  (50 000 $ chacun) et Soleil artificiel (la fusion, 1 000 000 $) ; avec NTM Space, Vers la Mun
  (250 000 $). Mesurés comme ceux d'AE2 (fabriqué, posé ou porté), rien sur les armes.
- **Deux contrats du jour à livrer** : 64 lingots d'acier, 16 barres de polymère. Ni l'un ni
  l'autre ne s'achète au shop.
- **Le plan « Centrale NTM de départ »** (`/plan centrale_ntm`, fiche « Courant NTM ») : générateur
  à bois, quatre câbles en cuivre rouge, socle de batterie. Les cases des deux machines de NTM
  (2 × 2 × 2, posées d'un coup) sont lues dans NTM et doivent rester libres.

| Vérifié en jeu (captures CI, NTM NEXT 1.0.5) | Résultat |
|---|---|
| Le plan bâti comme le joueur le ferait (machines face à lui, puis les câbles) | 6 blocs sur 6 en place, 14 cases libres, rien à retirer |
| Du charbon dans le générateur, allumé ; une batterie dans le socle | le socle passe de 16 500 à 50 600 HE en 15 s : le courant arrive |
| Les objets des cinq succès dans le sac | les cinq validés, 1 200 000 $ versés au dollar près |
| 40 lingots d'acier livrés, puis 30 ; 16 polymères et 7 redstone | 64 / 64 (6 rendus), 16 / 16 (la redstone reste), deux primes ; trois refus |
| Prix de l'acier et du polymère au shop | aucun : pas d'écart d'achat |
| Les 20 objets de NTM cités | tous existent dans NTM NEXT 1.0.5 |

Détails : `docs/CONTENU_DOHY.md` (« NTM NEXT dans la progression »), `docs/BALANCE.md`
(§ 6 quinquagesies).

### 2026-12-07 (suite) — Audit du serveur : le plantage des explosions de NTM, les gels des Landes

Demandé le 2026-12-07 (« 1 2 3 4 5 directement » ; la proposition 3 : relever en lecture seule les
erreurs de tous les mods et les performances, puis corriger). Lu sans rien toucher : `latest.log`,
`debug.log`, les journaux du 29 novembre au 7 décembre, le rapport de plantage du 5 décembre,
l'historique CPU et mémoire de l'hébergeur.

- **Plantage du 5 décembre à 7 h 34** (« Ticking block entity ») : une mine de NTM a explosé aux
  Landes. NTM poste `ExplosionEvent.Detonate` avec une copie figée des blocs (`List.copyOf`) ; la
  protection des claims y retirait des blocs : `UnsupportedOperationException`, serveur arrêté.
  Toute explosion « standard » de NTM le faisait. **Corrigé** : `util/ExplosionBlocks` filtre la
  liste de l'événement et, quand elle est figée, l'ensemble que NTM détruit ensuite ; les onze
  protections (claims, spawn, farmland, donjons, Fallendor, dimension du Mineur, monuments,
  sietches, port d'Arrakis, events, sièges) passent par lui et valent désormais aussi contre NTM.
- **Gels de 10 à 15 s à l'entrée d'une zone neuve des Landes** (« Can't keep up » les 2, 3, 4 et
  6 décembre, juste après « Landes : zone de la tranche … »). Deux causes, trouvées en échantillonnant
  le fil du serveur en CI : la plateforme, dont les chunks se généraient d'un coup sur le fil du
  serveur (maintenant demandés par un ticket et générés à côté, dès la remise à neuf) ; et le
  premier tick du joueur arrivé, qui lisait le bloc qui le portait dans l'ancienne dimension aux
  mêmes coordonnées (`Entity.mainSupportingBlockPos`), un chunk jamais généré des Landes, attendu
  derrière toute la file de la zone. `world/SupportingBlockReset` l'oublie à chaque changement de
  dimension, pour toutes les dimensions ; la plateforme est aussi tenue chargée pendant l'arrivée.
- **`/fallendor admin landes info|remise`** n'était branchée nulle part (« Argument incorrect ») :
  branchée.
- **Tinkers × Jade** : le mixin `LootTableMineableCollectorMixin` échouait à chaque démarrage
  (Jade 26.2.10 a retiré un paramètre) : PR #11 de Mod-ported, un injecteur par signature.
- **Plantages du 6 décembre à 15 h 31 et 15 h 35** : l'ancien jar de Tinkers (`ca75b740`, une
  potion construite trop tôt) ; déjà corrigé par `db9bc163` (PR #10 de Mod-ported), en place depuis.
- **Sans conséquence** (mods tiers) : refmaps absentes, mixins facultatifs sans leur cible (Curios,
  Apothic, C2ME), `pack.mcmeta` de BuildingWands, configs de Waystones et d'Inventory Essentials
  « corrigées » à chaque démarrage (Balm), catégories de créatures de BOP et de NTM Space, data map
  d'Apotheosis sans Apotheosis, un mixin de Cupboard ignoré (version de classe). PuzzlesLib 26.2.5
  existe (26.2.4 installé).
- **Relevé, pas corrigé** : la guerre ne trouve plus les missiles de NTM 1.0.5
  (`EntityMissileBaseNT`, le 4 décembre) ; ses frappes se passent de NTM.
- **Performances** : 0,1 à 0,2 cœur sur 4 avec le seul bot, 0,2 à 0,5 avec un joueur, des pointes
  de 2 à 3 cœurs pendant la génération d'une zone des Landes ; 4 à 6 Go de mémoire sur 11. Les gels
  venaient du fil du serveur, pas de la machine. Redémarrages planifiés chaque jour à 0 h et 12 h.

| Vérifié en jeu (captures CI, NTM NEXT 1.0.5) | Résultat |
|---|---|
| Une remise à neuf des Landes | zone neuve prête en 12,7 s, à côté : tick le plus long 22 ms |
| Entrer aux Landes, plateforme déchargée | « Les Landes se chargent », arrivée en moins de 4 s ; tick le plus long 58 ms (avant : 11,3 s) |
| Demander les Landes pendant la préparation | « Les Landes se préparent », arrivée en 5 s ; tick le plus long 31 ms (avant : 4,8 à 6 s) |
| Un chunk neuf des Landes chargé d'un coup (l'ancienne méthode, pour comparer) | 1,8 à 7,2 s de fil bloqué |
| Une explosion standard de NTM à la surface, puis au spawn | 7 pierres cassées sur 343, puis aucune ; pas d'erreur |

### 2026-12-07 (suite) — Le muguet dans le chaudron

Demandé le 2026-12-07 (« 1 2 3 4 5 directement » ; la proposition 4). Le muguet suit la règle du
bleuet : 2 XP d'Alchimiste par fleur dès le niveau 15, les mêmes chances de fleur rare. Avant, le
chaudron répondait « ne transforme pas : Muguet ». Le guide de l'XP le liste tout seul. Pas de
nouvelle source d'argent : aucune fleur ne se vend au shop.

### 2026-12-07 — AE2 et NTM NEXT : compatibilité vérifiée

Demandé le 2026-12-07 (« Vérifie que ae2 soit bien compatible avec ntm next »). Compatibles :
NTM NEXT 1.0.5 intègre AE2 lui-même (énergie, capacité `ME_STORAGE`, lecture des disques, mixins
de stockage et d'autocraft) et fige AE2 à 26.2.1-alpha, la version du serveur ; ne pas mettre AE2
à jour sans NTM. Essayé en CI aux versions du serveur : courant de NTM vers AE2, bus de stockage
sur caisse, stockage de masse et baril (en tampon : en réception, le baril n'est pas lisible),
160 fluides de NTM en cellules, disques Paladium, recettes sans conflit, autocraft identique à un
essai témoin sans NTM. Le démarrage du serveur du jour était propre. Fiche AE2 de l'encyclopédie :
section « Avec NTM NEXT ». Détails : `docs/CONTENU_DOHY.md`, AE2, « Compatibilité avec NTM NEXT ».

### 2026-12-06 (suite) — AE2 dans la progression : succès, contrats à livrer, plan du réseau

Demandé le 2026-12-06 (« 2 et 3 » ; la proposition 3 : AE2 dans la progression). Rien n'existe
sans AE2. **Cinq succès** (onglet Autres) : Venu du ciel, Silicium et circuits, Premier réseau ME
(dont « ouvrir une borne sur un réseau en ligne », relevé par `compat/ae2/Ae2Progress`), Plus grand
que 256k, Archiviste d'endium ; 4 × 50 000 $ et 1 000 000 $. **Un type de contrat neuf,
`DELIVER`**, qui se livre d'un clic sur sa carte (ce que le joueur porte, en une ou plusieurs fois),
et deux contrats du jour : 64 silicium, 16 processeurs ; un champ `requires` dans
`data/contracts.json` pour ne les tirer qu'avec AE2. **Le plan « Réseau ME de départ »** (Aide ›
Plans, `/plan reseau_me`) : chambre à vibrations, ou biogénérateur DoHy et accepteur d'énergie, avec
une cellule d'énergie et un lecteur ME ; la borne se pose ensuite sur un câble. Vérifié en jeu
(captures CI) : les deux variantes bâties donnent un réseau en ligne, les cinq succès se valident
avec leurs primes exactes, les livraisons (partielle, complète, mélange de processeurs, trois refus)
paient 9 000 $ chacune. Détails : `docs/CONTENU_DOHY.md` (AE2) et `docs/BALANCE.md` (§ 6
novoquadragesies).

### 2026-12-06 (suite) — AE2 : les disques de stockage Paladium

Demandé le 2026-12-06 (« Pour la partie applied energistic que propose tu ? », puis « 2 et 3 » ;
la proposition 2 : des disques plus grands que le 256k d'AE2, aux métaux de Paladium). Quatre
disques et leurs composants : améthyste 1M, titane 4M, paladium 16M, endium 64M, ×4 par palier
comme chez AE2, 63 types, de 3 à 4,5 AE/t à vide. Recettes à la forme de celles d'AE2 (trois
composants du palier d'en dessous, un processeur d'ingénierie, du verre de quartz, quatre lingots
du métal), disque monté dans un boîtier ou avec ses matériaux, démontable vide. Dans le lecteur ME,
chaque disque montre sa couleur. DoHy compile contre AE2 26.2.1-alpha (`compileOnly`, Maven de
Modrinth) et le déclare facultatif : sans AE2, rien n'est enregistré, les recettes ne se chargent
pas. Textures dessinées pour DoHy (rien d'AE2, licence CC BY-NC-SA). Vérifié en jeu (captures CI :
capacités exactes, 63 types, lecteur en ligne avec 149 553 152 pierres et 50 000 000 terres,
démontage, 16 recettes, JEI). Détails : `docs/CONTENU_DOHY.md`, AE2, « Les disques de stockage
Paladium ».

### 2026-12-06 (suite) — Les mini golems ne s'usent plus

Demandé le 2026-12-06 (« ajoute aussi que les mini golem n'ont plus de durabilité »). Dans la boîte
à golem, un mini golem s'arrêtait après 144 productions et se réparait à la clé (clé, mini golem,
bloc de paladium, puis trois blocs de paladium pour refaire le mini golem). La boîte ne compte plus
l'usure : un golem arrêté à zéro se remet au travail, sans rien faire. L'objet perd sa barre et sa
ligne « Productions : x / 144 ». L'usure reste dans les données du golem (lue, jamais décomptée),
pour ne rien casser aux mondes joués ; la recette de la clé reste, elle rend un mini golem en
pierre de gardien. L'encyclopédie le dit (« sans jamais s'user »).

### 2026-12-06 (suite) — Le bleuet dans le chaudron

Demandé le 2026-12-06 (« ajoute le bleuet au chaudron »). Le chaudron de l'alchimiste ne prenait
que les fleurs de l'original (Minecraft 1.7.10) et répondait « Le chaudron ne transforme pas :
Bleuet ». Le bleuet compte désormais comme les tulipes et la marguerite : 2 XP d'Alchimiste par
fleur dès le niveau 15, les mêmes chances de fleur rare (minérale, paladium, harpagophytum, endium,
clathrus). Le guide de l'XP le liste tout seul (il lit `CauldronCoreBlockEntity.FLOWER_XP`).
Aucune fleur ne se vend ni ne s'achète au shop : pas de nouvelle source d'argent.

### 2026-12-06 (suite) — La refonte des menus : sept rubriques

Demandé le 2026-12-06 (« fais une refonte des menus, il y a trop d'onglet et je m'y perd »). La
barre latérale alignait 21 entrées sous six intertitres, et la nation ajoutait neuf onglets en haut
de ses pages. Elle passe à **sept rubriques** (Accueil, Commerce, Objectifs, Métiers, Personnage,
Nation, Aide) : la rubrique ouverte déplie ses pages, les autres ne montrent que leur nom, un
chevron et la pastille de ce qui attend le joueur. Les onglets qui mènent d'un menu à l'autre (les
quatre du commerce, les neuf de la nation) deviennent des pages de la barre, avec leurs compteurs ;
la rangée d'onglets en haut d'une page ne garde que les filtres (catégories des collections et des
succès, ailes du musée, métiers). Aucune page retirée, aucun contrôleur touché : la barre envoie le
même verbe `nav`, le serveur vérifie toujours le nom (les pages de la nation, comme un clic sur
leur onglet : seulement si la nation les propose). Détail dans `docs/INTERFACES.md` (« La
navigation en rubriques »).

### 2026-12-06 — Tinkers' Construct : les tags communs des métaux de Paladium

Demandé le 2026-12-06 (« Serait-il possible d'inclure et de porter le mod tinkers construct et de
le rendre compatible avec paladium et ntm next ? », dépôt donné : SlimeKnights/TinkersConstruct).
Tinkers' Construct et sa bibliothèque Mantle sont portés à part, dans le dépôt Mod-ported (comme
Create) : deux jars, `tconstruct` et Mantle, partis de Tinker's Continuum 26.1.2 (MIT, dérivé du
dépôt officiel, qui s'arrête à la 1.20.1). Ce port ajoute onze métaux de compatibilité, chacun
allumé par son tag commun comme les métaux d'intégration de Tinkers : améthyste, titane, paladium,
paladium vert et endium pour Paladium ; titane, desh, acier rapide, métal stellaire, acier combiné
et schrabidium pour NTM NEXT (ses tags `c:` existent déjà).

**Les tags communs de PalaMod** (`feat/tags-communs-metaux`) : DoHy n'en avait aucun pour ses
métaux. `c:ingots/{amethyst,titane,paladium,green_paladium,endium}`, `c:nuggets/endium`,
`c:storage_blocks/<les cinq>` (item et bloc), `c:ores/{amethyst,titane,paladium,green_paladium}`
(item et bloc), et les tags parents. L'endium n'a pas de minerai dans ces tags : son minerai donne
des pépites. Sans effet sur l'économie de DoHy : `TagPricing` ne prend que les matières de son
catalogue (`data/tag_prices.json`, dix matières de NTM), et aucune de celles-ci n'y est ; les
minerais étaient déjà dans `c:ores` côté bloc (le mineur du coéquipier, le familier).

### 2026-12-04 (suite) — Le coéquipier : il agit sur ce qui l'entoure

Demandé le 2026-12-04 (« Peux-tu améliorer le bot » ; à la question de ce qu'il fallait faire :
« Plus intelligent et peux interagir avec son environnement »). Deux PR empilées sur
`feat/ui-mount-barn` : celle-ci, puis « il voit et réfléchit ».

**Il agit sur ce qui l'entoure** (`feat/bot-interagit`) : on lui montre les choses du regard
(`BotPoint` : `ServerPlayer.pick` à 48 blocs pour le bloc, un rayon contre les boîtes des entités
pour un véhicule). `BotUse`, une course : *ouvre/ferme la porte, le portillon, la trappe* (une porte
double : les deux battants ; *ferme toutes les portes* : celles qui sont ouvertes à 12 blocs ; une
porte en fer : son bouton ou son levier à deux blocs), *appuie sur le bouton*, *actionne le levier*,
*sonne la cloche* (essayée par chaque face : elle ne sonne que frappée du bon côté), *casse ça* (le
bloc montré, `BotDig` ; ni incassable, ni claim d'un autre, ni coffre plein, ni lave à côté). Le clic
passe par `ServerPlayerGameMode.useItemOn` avec `ItemStack.EMPTY` : si le bloc ne répond pas, rien
de ce qu'il tient n'est posé. *Va là* : son poste à l'endroit regardé. `BotRide` : *monte dans le
bateau*, *monte avec moi* (il prend la place de derrière ; le premier assis tient la barre — s'il
était assis le premier, il change de place), *descends* ; de lui-même, il monte dans le bateau de
son propriétaire (une place libre, 10 blocs) et descend avec lui. `BotNavigator` : une navigation à
lui pour le pilote (`PilotNavigation`, `GateEvaluator` : `PathType.FENCE` d'un portillon fermé
devient `DOOR_WOOD_CLOSED`, que la navigation qui sait ouvrir les portes passe comme
`WALKABLE_DOOR`), le clic sur les portillons, et ce qu'il a ouvert en passant se referme derrière
lui. Chat (avant « coupe », « mine », « reste »...), `/bot ouvre|ferme|actionne|sonne|casse|va|monte|
descends`, l'IA (`[ouvre: porte]`, `[casse]`, `[va: là]`...). Signatures 26.2 relevées par la sonde
d'API (`WalkNodeEvaluator.getPathType(PathfindingContext, int, int, int)`, `PathfindingContext
.getBlockState`, `GroundPathNavigation.createPathFinder`, `Entity.startRiding/stopRiding`, véhicules
sous `vehicle.boat` et `vehicle.minecart`). Le chat testé hors du jeu (70 phrases : *ferme-la*,
*casse-toi*, *ouvre ton sac*, *monte la garde* ne déclenchent rien).

**Il voit et réfléchit** (`feat/bot-perception`) : `BotSenses` — *qu'est-ce que tu vois ?*,
*y a du danger ?*, *c'est quoi ça ?* (trois nouvelles questions de `BotTalk.Ask`, avant le biome :
« c'est quoi ce biome » reste au biome) ; les monstres groupés et placés **vus de son propriétaire**
(devant, derrière, à gauche, à droite, d'après son lacet), les minerais seulement à l'air libre, le
contenu d'un coffre seulement hors du claim d'un autre. `BotRemarks.urgent` : le creeper dans son
dos (six blocs) passe outre la demi-minute entre deux remarques. Les ordres enchaînés : `BotOrders
.steps` coupe sur *puis*, *ensuite*, *après ça*, *une fois fini* (pas sur « et ») ; `BotBrain.later`
garde la suite (une demi-seconde entre deux, au plus une demi-minute d'attente qu'il ait fini) ;
`BotPoint.Gaze` garde ce que son propriétaire regardait en le disant (`BotPoint.with` le rend le
temps de l'ordre suivant) ; un ordre à part vide la suite (`reset`). L'IA : ce qu'il voit dans son
message système, et jusqu'à trois actions (`Reply.then`).

**Il retient ce qu'il voit** (`feat/bot-souvenirs`, demandé : « Continue ») : `BotSights`. Toutes les
cinq secondes (`afterTick`), les blocs précieux à dix blocs (`c:ores` du PalaMod, diamant, émeraude,
or hors Nether, débris antiques ; les générateurs), à l'air libre et vus (`Level.clip` avec un
`ClipContext` COLLIDER des yeux au bloc) ; regroupés en filons (cinq blocs), retenus dans
`BotMind.sights` (`Sight` : genre sans « deepslate_ », bloc, endroit, nombre, heure réelle ; champ
facultatif du codec, vingt-quatre au plus), annoncés par `BotRemarks.sighted`. Questions (avant
`Ask`), *où sont…* et *oublie…* accrochés à `BotMemory.where`/`forgetPlace` après les lieux ; ordres
dans `BotOrders.act` ; `BotSights.Mine`, la course qui mine les blocs du filon à l'air libre un à un
(`BotDig`, `BotGear.toolFor`). L'IA : la ligne de ce qu'il a vu, `[extrais]`, `[montre]`.

**Il grimpe** (`feat/bot-grimpe`) : `BotNavigator.GateEvaluator.getNeighbors` ajoute aux voisins du
zombie pilote, les pieds dans un bloc `BlockTags.CLIMBABLE`, la case du dessus si l'échelle continue
(ou en haut d'un échafaudage, où l'on tient debout), sinon la sortie d'un pas de côté un cran plus
haut (jamais la case vide au-dessus de l'échelle : un chemin qui s'y arrêtait le faisait retomber) ;
celle du dessous quand c'en est un ; et, à côté, le haut d'un puits (un malus de 8 : traverser une
pièce n'y fait pas tomber). `getNode` (protégé), `Node.type`/`costMalus` publics, `isNeighborValid`,
relevés par la sonde. `steer` : droit dessus ou dessous sur une échelle, il se place d'abord au
milieu d'un pas de côté (`slide`, sans se tourner : à moitié sous le plafond du couloir d'entrée, sa
tête s'y cognait), puis ne fait que sauter (monter) ou lâcher (glisser), freiné de côté ; au bord du
puits, encore sur ses pieds, il avance jusqu'à y entrer ; un échafaudage se descend accroupi
(`crouching()`, lu par `BotBrain.crouch`). `level` : pendu, il ne passe à une sortie de côté qu'à sa
hauteur (poussant vers le couloir d'en bas encore en l'air, sa tête heurtait le haut de l'ouverture,
et contre un mur, sur une échelle, on grimpe : il remontait tout le puits). `climbing()` (pendu, ou
tout juste sorti en haut, encore en l'air) : `moveTo` (sauf un point sur l'échelle même), `follow` et
`reach` ne le croient pas arrivé — les captures v69 le montraient lâcher l'échelle à 3,4 blocs de son
propriétaire et retomber, en boucle. `follow` : plus haut ou plus bas que lui avec un chemin complet
(`failures() == 0`), il continue. Un chemin se calcule aussi pendu à l'échelle ; à l'arrêt sur une
échelle, il s'y tient accroupi (`grip`).

### 2026-12-05 — Le coéquipier : coffres, tiroirs et machines de tous les mods

Demandé le 2026-12-05 : « Améliore son ia, qu'il comprennes des demandes spécifiques et qu'il puisse
interagir avec toutes les machines et coffres, drawer des mods présent sur le serveur ». Deux PR
empilées sur `feat/bot-grimpe` : celle-ci (`feat/bot-machines`), puis les demandes précises.

**L'accès** (`BotHands`) : deux chemins. (1) Le bloc a un écran (`BlockEntity` `MenuProvider`, ou
`BlockState.getMenuProvider`) : un vrai clic droit, la main vide (`ServerPlayerGameMode.useItemOn`
avec ce qu'il tient mis de côté le temps du clic, sinon un tiroir avalerait son épée), donc avec les
protections du bloc ; puis les cases de l'écran qui ne sont pas celles d'un joueur : `quickMoveStack`
(le clic avec Maj : la machine range elle-même, le charbon dans la case du combustible) après avoir
mis de côté le surplus de la pile pour un nombre exact ; `Slot.safeTake` pour en prendre une partie ;
une case de sortie se reconnaît à ce qu'elle refuse ce qu'elle contient (`!mayPlace`). (2) Pas
d'écran : `Capabilities.Item.BLOCK`, sans face puis face par face (le dessus d'abord pour mettre,
le dessous d'abord pour prendre), `ResourceHandler.insert/extract` sous `Transaction`. Les
signatures de 26.2 relevées par la sonde (`Slot`, `AbstractContainerMenu` : `clicked` prend un
`ContainerInput`, `JarContents`, `Capabilities.Item/Fluid/Energy`, `EnergyHandler`).

**La demande** (`BotStock`) : le texte nettoyé, « l' » et « d' » dépliés ; des motifs pour mettre,
prendre, vider, remplir, transvaser (deux demandes à la suite), ce qui est prêt ; le contenant
(`aim` : ses mots, s'il le montre, le côté) cherché parmi les `BlockEntity` des chunks chargés à 12
blocs (`BotWords.score` sur le bloc : identifiant, nom français, dictionnaire ; « machine » : ce qui
n'est pas un rangement) ; « le / les / ça » : `BotBrain.recent`. Une demande sans contenant trouvé
n'en est pas une, sauf avec « dans » (il le dit). Accrochée dans `BotOrders.act` avant `BotUse`
(« retire le fer du four » ne casse plus rien), les questions dans `BotTalk.answer` avant `Ask`.

**Les mots** (`BotWords`) : les traductions françaises de chaque mod installé, lues une fois par
`ModList` → `IModFile.getContents().openFile("assets/<mod>/lang/fr_fr.json")` ; le nom d'un bloc ;
le matériau d'un mod quand le mot seul ne désigne rien de Minecraft (« quartz » : le quartz certus).

**Les rangements** : `BotWork.storage` s'ouvre aux blocs dont le nom le dit et à l'étiquette
`dohy:teammate_storage` ; `BotChests.handler` prend la face la plus large d'un bloc sans accès
« sans face » ; un tiroir (`BotHands.sorted`) ne reçoit, au rangement, que ce qu'il contient déjà.

Vérifié en jeu (captures v71 et v72, avec Storage Drawers et AE2 chargés) : le contenu d'un coffre ;
8 charbons dans la case du combustible du four et 4 fers bruts dans celle d'entrée ; « récupère ce
qui est prêt » (4 lingots, le charbon reste) ; « mets-les dans le tonneau » ; « prends 3 diamants »
puis « apporte-les-moi » ; 32 pierres dans un tiroir, son compte, « vide le tiroir » ; « range tes
affaires » ne met rien dans le tiroir vide ; les aubergines dans le crusher du PalaMod (son écran,
allées chercher au tonneau) ; le quartz certus dans l'inscripteur d'AE2 (la capacité) et retour ;
« mets 10 charbon là-dedans » sur le coffre en pierre du ciel regardé ; « le four de gauche » ;
« vide le four de gauche dans le coffre » ; l'action `[mets: 5 charbon dans le tonneau]` de l'IA.

**Les demandes précises** (`feat/bot-comprend`, empilée sur la précédente) :

- `BotGoal` : le but d'un ordre, lu dans la phrase (`BotOrders.work` remplace `order` dans la chaîne
  des mots-clés et dans les actions de l'IA) : un nombre (`BotWords.parse`, sans les mots de l'ordre ;
  « arbres » : cinq bûches chacun), une durée (un nombre avec son unité, « une demi-heure »). Toutes
  les dix ticks, il compte ce qui est entré dans le sac depuis la dernière fois (ce qui part au
  coffre ne se décompte pas) ; `BotWords.counts` : le matériau lui-même (les formes connues du mot,
  ou celles d'un mod), jamais un outil. Atteint, l'heure passée, ou plus rien à faire depuis 1800
  ticks (`stalledGoal` dans les branches « rien à faire » de la récolte, du bûcheron et du mineur) :
  `finishGoal` le dit, repasse à FOLLOW sans vider la suite (`doingLater`), et la relance (`soon`).
  Tant qu'un but court, la suite attend (`nextLater`) et il ne range pas en chemin.
- `BotOrders.THEN` : « et » devant un verbe d'ordre coupe aussi la phrase ; `fetch` : plusieurs
  objets (« , », « et ») ; `BotStock.several` de même pour mettre et prendre ; `COORDS` (sur le
  texte avec sa ponctuation : le signe moins) et `goTo` (64 blocs au plus du propriétaire).
- `BotBrain.fetch` : « apporte-le-moi » donne ce qu'il vient de prendre (`recent`) ; ce qu'il a donné
  n'est plus « le » (`BotFetch.give` vide `recent`).
- `BotAi` : `plans` (phrase longue ou à conditions) et `ask(..., fallback)` : `obey` passe par l'IA
  avant les mots-clés (`loose`), qui servent de repli si elle est en panne ; six actions ; les
  actions à but, `[va: x y z]` ; 400 jetons ; la consigne des quantités exactes.

Vérifié en jeu (captures v72) : « prends 5 charbon dans le coffre et mets-les dans le four » ;
« apporte-moi 3 charbon et 2 diamants » ; « mets 4 fer brut et 2 quartz dans le tonneau » ; « va en
505 -60 492 » (il y est, à son poste) et « va en 800 -60 800 » (refusé : 428 blocs) ; « reste ici 10
secondes » (POST, puis FOLLOW) ; « coupe 6 buches et range-les dans le coffre » (six bûches, retour,
rangement) ; une réponse d'IA simulée `[prends: 2 diamants dans le coffre] [mets: les dans le
tonneau] [suis]` (les trois à la suite) et `[bucheron: 3 buches]` (l'ordre et son but, « J'en suis à
0 sur 3 buches »). L'appel réel à un modèle n'est pas testé en CI (pas de clé).

**Il surveille les machines** (`feat/bot-surveille`, demandé : « Continue ») :

- `BotWatch` : la demande (prévenir, prendre, apporter ; « à chaque fois ») et la machine surveillée.
  `BotBrain.watch` : la machine nommée ou montrée, sinon la dernière touchée (`lastHolder`, posé par
  `BotStock` en ouvrant un contenant) ; pas un rangement ; trois au plus, une demi-heure (deux heures
  pour « surveille »). `watchReady`, toutes les 60 ticks quand il n'a pas de course : `BotHands.ready`
  (ce qu'on tirerait par le dessous, par un essai `extract` sous une `Transaction` jamais validée, et
  que la machine ne reprendrait pas : un essai `insert` de même) ; la fournée est finie quand ses
  entrées sont vides (`BotHands.inputs` : les cases de la face du dessus d'un `WorldlyContainer`, ou
  l'accès du dessus), sinon, quand on ne sait pas les voir, quand plus rien ne sort depuis vingt
  secondes ; une machine en panne, au bout de deux minutes. Puis il le dit, ou `BotStock.outputs` (la
  course « ce qui est prêt », qui l'apporte ou non).
- « Recupere ce qui sort du four » (sans « quand ») prend tout de suite ce qui est prêt ; par la
  capacité, « ce qui est prêt » laisse ce que la machine reprendrait (ses entrées).
- L'IA : `[previens: …]`, `[releve: …]`, `[rapporte: …]`.

Vérifié en jeu (captures v74 et v75, avec Create chargé depuis le dépôt `Mod-ported`) : « mets le fer
brut dans le four et rapporte-moi les lingots quand c'est pret » (les trois lingots d'un coup, au bout
de la fournée, puis donnés) ; « dis-moi quand c'est pret » et « surveille le four » (« C'est prêt dans
Fourneau : Lingot de fer x2 ») ; « tu fais quoi ? » (« Je surveille aussi : Fourneau ») ; « arrete de
surveiller » ; « surveille la maison » reste la garde. Et ce qui restait à essayer des deux PR
précédentes : « remplis le four de charbon », « recharge le four de gauche » (corrigé : « de gauche »
était pris pour l'objet) ; la meule, le dépôt et le bassin de Create (« mets 8 ble dans la meule »,
« mets 3 charbon dans le depot », « vide le depot », « c'est quoi ça ? ») ; « peche 1 poisson »
(« Voilà : Morue crue », retour) et « mine 6 pierres » ; une phrase longue passée par l'IA (une
fausse, sans clé ni réseau, sur la branche d'essai) dont les trois actions se font, et son repli sur
les mots-clés quand elle est en panne.

**L'élevage** (`feat/bot-elevage`, demandé : « Continue ») :

- `BotHerd` (une course) : `understand` (nourrir, tondre, traire, ramasser ; « occupe-toi des … »,
  « ramasse la laine » et « va chercher du lait » ne sont pour lui que s'il y a de quoi : `sure`),
  `plan` (les bêtes à seize blocs du propriétaire, hors du claim d'un autre) : `breed` par espèce,
  deux par deux, avec ce que la bête mange (`Animal.isFood` sur le sac, puis les coffres) ; `shear`
  (`Shearable.readyForShearing`, les moutons seulement si on ne dit pas quoi) ; `milk`
  (`AbstractCow` et `Goat` adultes, un seau par traite) ; `gather` (les `ItemEntity` du nom, ou
  tous). Les haltes aux coffres, puis une bête après l'autre : `sight` (un point de la bête à trois
  blocs de ses yeux, sans contour de bloc entre les deux — `BlockGetter.traverseBlocks` sur le
  contour des blocs qui ont une collision : une barrière fait un bloc de haut pour la main, l'herbe
  ne compte pas), puis `Player.interactOn`, l'objet en main, et le résultat lu sur la bête
  (`isInLove`, plus de laine, un seau de lait de plus). À six blocs d'elle, il tient ce qu'elle mange
  (elle vient) ; pas de chemin : il le lui montre huit secondes par-dessus la barrière (`lure`),
  sinon elle est comptée (`unreached`, « Je n'arrive pas jusqu'aux bêtes… »). La tonte finie,
  `drops` : ce qui est tombé depuis (pas ce qui traînait déjà). La laine tombée contre une barrière
  est, pour le chemin, « dans » le bloc de la barrière (la navigation vise alors le dessus, hors
  d'atteinte) : il s'arrête à côté, d'où on la ramasse ; un échec de chemin ne compte donc que de
  loin, et chaque objet repart de zéro (avant, la troisième laine contre la barrière était laissée).
  `finish` : le compte rendu, et `brain.recent` pour « mets-les dans le coffre ».
- `BotNavigator.closeBehind` : ce qu'il a ouvert se referme dès que le battant ne le touche plus
  (`panel` : la collision du bloc une fois fermé) et que son chemin n'y passe plus (`ahead`) — donc
  aussi quand il l'a ouvert sans passer, ce qui laissait un portillon ouvert ; un portillon se
  referme même avec des bêtes contre lui et un joueur à quelques pas (1,5 bloc au lieu de 4) ;
  arrêté en travers, il fait un pas de côté (`stepAside`, quelques ticks par ouverture).
- `BotWords.FIRST` : « laine » de toutes les couleurs, « oeuf » des trois sortes ; `alike` (la même
  chose sous une autre sorte, pas une autre forme du matériau) ; `BotStock.sorts` : sans nombre, dans
  un rangement, mettre et prendre toutes les sortes (« la laine », « les bûches »).
- `BotOrders.act` (avant `BotStock`), `BotAi` (`[nourris: …]`, `[tonds: …]`, `[trais: …]`,
  `[ramasse: …]`), l'aide.

Vérifié en jeu (captures v77 à v83 : un enclos à portillon avec quatre vaches et quatre moutons, un
enclos sans portillon avec deux cochons, deux poules entre quatre murs, un coffre avec le blé, les
carottes, les graines, les cisailles et les seaux) : « nourris les vaches » (le blé au coffre, les
quatre nourries, deux veaux ; redemandé : « Aucune bête n'est prête… ») ; « tonds les moutons » (les
cisailles au coffre, il entre par le portillon, les quatre tondus, la laine ramassée : « J'ai : Laine
blanche x5, Laine noire x3 » ; cinq tontes de suite sans rien laisser par terre, v82 et v83) ; « trais 2 vaches » (deux seaux de lait) ; « ramasse les oeufs » ;
« mets la laine dans le coffre » puis « prends la laine dans le coffre » (les deux couleurs) ; une
réponse d'IA simulée `[trais: 1]` ; « nourris les cochons » (par-dessus la barrière, un porcelet) ;
« nourris les poules » (« Je n'arrive pas jusqu'aux bêtes : pas de chemin… ») ; « occupe-toi du
champ » reste la récolte. À chaque étape le portillon est refermé et aucune bête n'est sortie (avant
la correction, il restait ouvert après une traite par-dessus la barrière, et le troupeau sortait).
Une porte en bois, aller et retour (« va en 481 -60 491 », « suis-moi ») : ouverte, passée,
refermée. Pas essayé en jeu : les chèvres, les champimeuhs et les bêtes des mods, un grand troupeau,
les bêtes du claim d'un autre.

### 2026-12-04 (suite) — Les écrans officiels de Paladium

Demandé le 2026-12-04 : « Pour les interfaces met les toutes a jour selon paladium officiel » ;
choix du joueur : « Fonds officiels où ils existent » (les jars de Paladium qu'il a fournis), le
reste au style Paladium-UI du kit. Par lots, chacun en captures, une PR par lot.

**Lot 1, la machine à croquettes et son livre** (`feat/ui-golem`, GuardianGolem 6.1.0) : l'écran
officiel (`GolemFoodScreen`, fond illustré, jauge de lave, feu, bouton du livre) aux places exactes
du jar (une unité du plan de Zephyr-UI = 17/61 pixel d'interface ; `MachineLayout.PlayerGrid` pour
l'inventaire au pas de 17) ; le livre de recettes (`GolemRecipeBookScreen`, sept pages, flèches,
molette) qui rend la machine ouverte. Les bulles disent ce que donneront les ingrédients et ce qui
manque. Images : `tools/guardiangolem_assets.py` (2 Mo, 256 couleurs pour les grands fonds), crédit
au README. Vérifié en captures v57. Détails : `docs/INTERFACES.md`, « Les écrans officiels ».

**Lot 2, la boîte à golem** (`feat/ui-golem-box`) : l'écran officiel (`GolemBoxScreen`, 452 × 254,
cases de `ContainerBox`, inventaire au pas de 19) et ses boutons, rendus fonctionnels : la croix
rend le mini golem dans le sac de celui qui clique, les quatre métaux choisissent la production
(`GolemBoxBlockEntity` devient `MachineMenu.Buttons`, et donne le métal choisi et le meilleur
connu à l'écran). Vérifié en captures v58.

**Lot 3, les écrans du jeu** (`feat/ui-vanilla`, PalaMod 10.3.0) : coffres, boîte de shulker,
établi, fours, entonnoir, distributeur et balise reprennent l'écran du jeu sur le parchemin rouge
de PalaMod (`tools/paladium_containers.py`, namespace `minecraft`, flamme et flèche du four en
images séparées) ; `KitChests` et `KitWorkstations` sont retirés. L'inventaire prend le fond
officiel de PalaMod (bois, lianes, P ; ce n'est pas le parchemin rouge), remis à la disposition de
la 26.2, avec les boutons de DoHy. Enchantement, enclume et alambic gardent PalaVanillaGui.
Vérifié en captures v59.

**Lot 4, l'écran du golem et son stockage** (`feat/ui-golem-main`, GuardianGolem 6.1.0) : l'accueil
du golem devient l'écran du jar (`GolemMainMenu`/`GolemMainScreen` : portrait, barre de niveau,
dégâts, vie, cases de la liste blanche et du nom, inventaire aux places du jar, boutons arbre, choix
et stockage) ; le stockage passe en 4 × 4 (`GolemStorageMenu`/`GolemStorageScreen`). La liste
blanche se copie et le nom se donne d'un clic avec l'objet tenu (étiquette renommée, usée) ; le nom
passe par la pierre (`GolemData.name`). Cosmétiques absents de Berskar : cases assombries.
Vérifié en captures v60. **Relevé** : la vie max du golem plafonne à 1 024 (plafond de l'attribut
dans le jeu moderne), alors que la formule du jar monte à 200 + 125 par niveau.

**Lot 5, l'arbre de compétences du golem** (`feat/ui-golem-tree`, GuardianGolem 6.1.0) : la page de
l'arbre se dessine comme l'arbre du jar (`GolemTreeScreen` : fond de lave qu'on fait glisser,
cadre, cases aux places du jar, traits, icônes, points de capacité, boutons). Les données et l'achat
restent ceux de `GolemMenus.Tree` ; les onglets du golem n'offrent le comportement et le stockage
(nouvel onglet) que s'ils sont ouverts. Vérifié en captures v61.

**Lot 6, le menu des choix du golem** (`feat/ui-golem-choices`, GuardianGolem 6.1.0) : la page des
choix se dessine comme le « Menu Choix » du jar (`GolemChoiceScreen` : trois fonds selon le nombre
d'options, cartes aux places du jar, plaques des catégories à droite, boutons). Toutes les
catégories y sont, les fermées assombries ; le menu s'ouvre donc toujours (boutons et onglet plus
grisés). Le gardien du golem garde l'écran du kit (fond gris du jeu dans le jar). Vérifié en
captures v62.

**Lot 7, l'accueil de la monture** (`feat/ui-mount-home`, Mount 6.1.0) : l'accueil devient l'écran
du jar (`MountHomeScreen`, vue `MountHomeView`) : nom et part d'XP éditables, état, hexagones
niveau/XP/vie, énergie, compétences, boutons INVOQUER/NOURRIR/INVENTAIRE, portrait de la monture.
La page du kit reste pour les onglets et retours. Images : `tools/mount_assets.py`. Vérifié en
captures v63.

**Lot 8, l'inventaire de la monture** (`feat/ui-mount-inventory`, Mount 6.1.0) : le sac de la
monture quitte les coffres du kit pour l'écran du jar (`MountInventoryMenu`/`MountInventoryScreen`,
type de menu `palamod:mount_inventory`) : panneau du jar au pixel près à l'échelle 4, corne et
portrait (corne posée comprise), deux listes de quatre colonnes qui défilent (molette, barre) sous
le fondu du jar. Les cases ne bougeant pas en 26.2, chaque case a un exemplaire par fenêtre de
défilement ; l'écran active la fenêtre courante. Cases fermées : cadenas du jar et niveau
d'ouverture en bulle. La croix ramène à l'accueil. Portrait partagé avec l'accueil
(`MountPortrait`), les pieds à 74 % comme le jar. Vérifié en captures v64.

**Lot 9, l'enclos de la monture** (`feat/ui-mount-barn`, Mount 6.1.0) : la page de l'enclos devient
l'« ÉTABLE » du jar (`MountBarnScreen`, vue `MountBarnView`) : la liste des montures qui défile
(espèce, nom, état, niveau, boutons récupérer/soigner/équiper), la fiche de la monture choisie et
celle de l'équipée (nom, espèce, portrait, hexagones, capacités), le mode soin du jar (bandages,
barre de vie, durée, SOIGNER puis le temps restant), DÉPOSER UNE MONTURE et le compte. Les
boutons du jar (`MountButton`) servent aussi à l'accueil. Vérifié en captures v65.

### 2026-12-04 — La machine à croquettes

Retour du joueur : « La machine a croquettes ne fonctionne pas » (et le coéquipier répète depuis la
veille que la boîte à golem manque de croquettes). Les bulles des cases montrent trois lignes
(en-cas, goûter, repas), mais l'original veut des mélanges : une ligne entière de goûter ou de
gros repas ne donnait rien, et le livre de recettes de PalaMod n'est pas porté. **Écart** : un
ingrédient vaut aussi pour les paliers du dessous (`FoodMachineBlockEntity.batch`) ; les lignes
entières donnent leur palier, les mélanges de l'original ce qu'ils donnaient, trois ingrédients
acceptés au moins un en-cas. L'écran dit ce que donneront les ingrédients et ce qui manque (lave,
place), la bulle de la sortie rappelle les recettes, celle du réservoir compte en fournées. Fiche
« Le golem gardien » : section « Les croquettes ». Branche `fix/croquettes`, empilée sur
`feat/ae2-shop`. Vérifié en jeu (captures v56) : ligne entière de goûter 8 croquettes (0 avant),
de gros repas 16 (0 avant), en-cas 5, goûter et gros repas de l'original 8 et 16, deux d'en-cas et
un de repas 5 ; sans lave rien, l'écran affiche « Gouter : 8 » et « Il faut de la lave » ; trois
gros repas de suite 48 ; un seau de lave = 200, une fournée −5.

### 2026-12-03 (suite) — AE2 dans le reste du serveur : les machines du PalaMod

Demandé le 2026-12-03 (« Peux-tu aborder la partie Applied Energistic ? ») ; à la question, le
joueur a choisi « AE2 dans le reste du serveur » (recettes, quartz, boutique, machines du PalaMod)
et « Rien » pour le coéquipier et les réseaux ME. Une PR par partie, empilées sur
`feat/bot-lumiere`.

**Les machines du PalaMod** (`feat/ae2-machines`) : `PalaCapabilities` donne la capacité d'objets
de NeoForge (`Capabilities.Item.BLOCK`) aux machines et aux coffres du PalaMod, par leurs faces
(`WorldlyContainerWrapper`) : AE2 (bus, interface, fournisseur de motifs), Create et NTM NEXT les
voient enfin. `MachineBlockEntity` devient un `WorldlyContainer` aux règles des entonnoirs
(`canPlaceItem`, `hopperMayTake`) ; les machines à faces propres gardent les leurs, celles qu'on
travaille à la main (broyeur, palaforge, palamachine, créateur d'alchimie) restent fermées, comme le
coffre-fort. L'entonnoir en paladium, à défaut d'un inventaire du jeu, passe par la capacité du
bloc visé et de celui du dessus : il remplit et vide les blocs d'AE2. Vérifié en jeu avec AE2
26.2.1-alpha et GuideME chargés (ajoutés aux mods des captures) : faces du palafurnace et du
cobblebreaker, coffre en améthyste, palaforge fermée, entonnoir vanilla sous le palafurnace, et
l'entonnoir en paladium dans les deux sens avec un coffre en pierre céleste d'AE2. Fiche « AE2 »
de l'encyclopédie (quartz certus, météorites des Landes, énergie, machines) et section « Applied
Energistics 2 sur le serveur » de `docs/CONTENU_DOHY.md` ; `docs/PALAMOD.md`, section 61.

**Le shop et le Mineur** (`feat/ae2-shop`) : le cristal de quartz certus au shop (« Fermes auto »,
FARM, 1 200/h : 15 $, 60 $ à l'achat) et la pierre céleste (« Trouvables », FOUND, 2 400/h : 17 $,
68 $) ; ni fluix (il rejouerait les prix de ses ingrédients) ni presses (les Landes en donnent).
Mineur : grappe de quartz certus 5 XP (comme l'améthyste), pierre céleste 6 (comme l'obsidienne).
`tools/bedrock_jobs.py` garde désormais aussi les huit plants minéraux du Botaniste, ajoutés à la
main dans `job_progression.json` : sa régénération les effaçait (elle redonne maintenant le fichier
à l'identique, plus les deux lignes d'AE2). Le palafurnace cuit le silicium d'AE2 (recette du four).
Vérifié en jeu (captures v53, v55) : prix chargés et devis de vente, XP de Mineur (+5, +6, +0 pour
un bloc posé), deux silicium au palafurnace.

### 2026-12-03 (suite) — Le coéquipier : tes affaires, l'artisan, le four, la lumière

Demandé le 2026-12-03 (« Continue »). Une PR par partie, empilées sur `feat/bot-ia`.

**Tes affaires** (`feat/bot-affaires`) : `BotRecover`. À la mort de son propriétaire,
`LivingDropsEvent` donne les objets tombés (rien avec `keepInventory`, rien si un mod de tombe
annule l'événement) : il dit « Je vais chercher tes affaires ! » et y va (de loin ou d'une autre
dimension, d'un coup), avant les cinq minutes où ils disparaissent. Il les **prend à part** (le
geste de ramasser, `take`) : ils ne vont pas dans son sac (`ItemEntityPickupEvent.Pre` l'empêche de
les ramasser comme le reste), mais dans `BotMind.keep`, gardé avec lui (un KO, un redémarrage :
rien de perdu ; sa propre affaire, il ne la confond pas). Inaccessible (lave, fond d'un trou), il
le laisse après quelques essais. Puis il les **rend** : l'armure remise si son propriétaire n'en
porte pas, le reste dans son inventaire, le trop-plein à ses pieds ; s'il est mort, il attend qu'il
revienne ; déconnecté, il les rendra à son retour (coup d'œil toutes les cinq secondes). Le chat :
« rends-moi mes affaires », « va chercher mes affaires » (la dernière mort, cinq minutes) ;
`/bot affaires` ; la carte « Tes affaires » du menu quand il en garde ; l'IA : `[affaires]`.
L'expérience tombée, il la ramasse en passant, comme un joueur (« donne-moi ton xp » la rend).

**L'artisan** (`feat/bot-artisan`) : `BotCraft`. « Fabrique 16 torches », « fais-moi une pioche en
fer », `/bot fabrique <objet>` : les recettes de la table de craft (`RecipeManager.recipeMap()`, à
forme et sans forme, celles des mods comprises), indexées par ce qu'elles donnent. Le plan prend dans
son sac et les coffres près d'ici, et fabrique d'abord ce qui manque et se fabrique (deux niveaux :
des planches pour des bâtons pour une pioche), en prenant le plus abondant de ce qui convient (des
planches de chêne plutôt que la seule de bouleau). Puis la course : les coffres, une table de craft
(16 blocs) pour ce qui ne tient pas en deux cases sur deux — **il en pose une** s'il n'y en a pas
et qu'il peut la faire —, une étape toutes les demi-secondes (le geste, le bruit du bois), et il
l'apporte. Sans matériau précisé (« une pioche »), jamais les diamants, l'or ou le paladium de son
propriétaire : la plus solide des autres. Impossible : il dit ce qui manque (« il me manque Charbon »).
**Seul**, quand les coffres n'ont pas ce qui lui manque : des torches, une pioche, une hache ou une
épée en pierre (sinon en bois), une canne à pêche — rien de précieux (ni fer, ni diamants, ni blé).
L'IA : `[fabrique: 16 torches]`.

**Le four** (`feat/bot-four`) : `BotSmelt`. « Cuis la viande », « fonds le fer », « fais cuire 10
poulets », `/bot four <objet>` : ce qui se cuit (une recette du four qui change l'objet) dans son sac
et les coffres près d'ici — « la viande », « à manger », « tout » : la nourriture crue la plus
abondante. Le four libre le plus proche qui le cuit (16 blocs, pas dans le claim d'un autre ; un
fumoir pour la nourriture, un haut fourneau pour les minerais, deux fois plus vite, comptent pour
plus proches), de quoi chauffer (ce qui est déjà dans le four, puis le charbon, sinon le bois ;
jamais ce qu'il faut cuire), le tout au four (`AbstractFurnaceBlockEntity`, cases 0 et 1) ; puis il
**retourne à son ordre** (« C'est au four. Je reviens le chercher dans 3 minutes. ») et revient
quand c'est cuit (`BotSmelt.Job`, un coup d'œil toutes les cinq secondes), prend la sortie (et
l'expérience de la cuisson : `awardUsedRecipesAndPopExperience`) et te l'apporte. Pas de four :
« dis-moi : fabrique un four ». **Seul**, quand il n'a rien d'autre à manger : huit morceaux de
viande crue. L'IA : `[cuis: viande]`.

**La lumière et les gestes** (`feat/bot-lumiere`) : `BotLight`. « Éclaire le coin », `/bot eclaire` :
autour de son propriétaire (douze blocs), les sols où une torche tient et où la lumière des blocs
est sous 8 ; une torche éclaire assez à six pas (distance de Manhattan), il n'en pose qu'où aucune
autre ne couvre déjà, du plus proche au suivant le plus proche (un tour, pas des allers-retours), 24
au plus, avec les torches de son sac, jamais dans le claim d'un autre. Les gestes : « salut », « me
revoilà » — la main, puis **accroupi deux fois**, comme les joueurs entre eux ; et quand son
propriétaire s'accroupit tout près de lui, il lui répond de même (jamais en combat). L'IA :
`[eclaire]`.

### 2026-12-03 (suite) — Le coéquipier : une vraie IA, en option

Demandé le 2026-12-03 (« Oui », à la proposition d'une vraie IA avec sa propre clé d'API). PR
`feat/bot-ia`, empilée sur `feat/bot-memoire`.

**`BotAi`** : la première config du mod, `config/berskar-ia.toml` (une config **commune** : celles
du serveur sont envoyées aux joueurs, pas celle-ci ; NeoForge la relit quand elle change). Clé vide :
rien ne change. Sinon, ce que la discussion intégrée ne comprend pas (la question nommée inconnue,
le message nommé qui n'est ni un ordre ni de la conversation, et — `sans_nom` — le message sans
son nom, seul en ligne avec lui) part en `HttpClient.sendAsync` hors du fil du serveur ; la réponse
revient par `server.execute` (en privé si la question l'était). Formats : Messages d'Anthropic
(`x-api-key`, `anthropic-version: 2023-06-01`, `thinking: disabled` pour la vitesse — renvoyé sans
si un modèle le refuse) et Chat Completions d'OpenAI (`Authorization: Bearer`), qui couvre Mistral,
OpenRouter, Groq. Défauts vérifiés dans leurs docs : `claude-haiku-5-5`, `mistral-small-latest`.
Le prompt système : qui il est, comment parler (une ou deux phrases, sans accents), son état réel,
ses lieux, ses notes, les actions ; le fil (`BotTalk.recent`) en messages alternés. Les actions
entre crochets en fin de réponse (`[bucheron]`, `[apporte: 10 fer]`, `[va: la mine]`, comme les
commandes de Mindcraft) appellent les ordres existants ; `[silence]` : rien. La réponse est
nettoyée (accents, mise en forme, emoji, 280 caractères). Une question à la fois par coéquipier,
`par_jour` (300) pour le serveur ; en panne, la réponse intégrée. La clé n'est jamais journalisée
(seulement le statut et le genre d'erreur, masqué). `/bot ia` : l'état (pour tous : rien de secret). Testé en jeu
avec un faux serveur d'IA local (les deux formats), sans vraie clé.

### 2026-12-03 (suite) — Le coéquipier discute

Demandé le 2026-12-03 (« Continue, peut-être une partie chat pour discuter »). Recherches : les
compagnons IA de Minecraft de 2026 (Mindcraft, AI Companion, Shabao, Blockpal, Gemini Companion)
passent presque tous par un modèle de langage et la clé d'API du joueur ; ici, une discussion
intégrée, sans clé ni réseau (une vraie IA viendra en option, plus haut), qui répond d'après l'état réel du coéquipier (comme les commandes
`!stats` et `!inventory` que Mindcraft donne à ses bots), avec un mode « discussion directe » (sans
son nom, comme Shabao) et une réponse en privé (comme Blockpal) ; côté écriture de jeu, les
« barks » qui se répètent lassent (les gardes de Skyrim) : jamais deux fois de suite la même phrase.
Une PR par partie, empilées sur `feat/bot-xp`.

**La discussion** (`feat/bot-discussion`) :
- `BotTalk` : les questions sur lui, comprises avant les ordres — ça va, tu fais quoi (son ordre,
  sa course, son combat), t'es où (la distance et la direction depuis toi, les coordonnées), ton
  sac, combien de fer / t'as des diamants (son sac et les coffres près d'ici ; « et des diamants ? »
  juste après), t'as besoin de quoi, quoi de neuf (ses compteurs depuis la dernière fois), ta vie,
  t'as faim, ton niveau, ton arme, quelle heure, il pleut, on est où (le biome), ton âge, ce qu'il
  aime, une blague. Une question qu'il ne comprend pas n'est plus prise pour un ordre (« t'as vu
  des arbres ? » lançait le bûcheron), sauf demande polie (« tu peux me suivre ? »).
- La petite conversation, après les ordres : salut, merci, bravo, je t'aime, pardon, lol, à plus ;
  et ce que le joueur dit de lui-même (j'ai faim : il propose d'apporter à manger ; je suis
  fatigué ; je m'ennuie...). Ses propres questions (« Et toi ? », « Tu veux que je te rejoigne ? »,
  « Tu veux que j'aille en chercher ? ») attendent un oui ou un non pendant trente secondes.
- **Directement dans le chat du serveur** (précisé par le joueur) : seul en ligne avec lui, on lui
  parle **sans son nom** ; il répond à ce qu'il comprend (une question, la petite conversation, sa
  propre question en attente), jamais à un ordre (« le coffre est plein » ne le fait pas ranger), et
  se tait s'il ne comprend pas. Les ordres gardent son nom. `/msg Gaston ...` : il répond **en
  privé** (sa réponse ne passe pas dans le chat de tous).

**Ses remarques** (`feat/bot-remarques`) : `BotRemarks`, ce qu'il dit de lui-même, comme un joueur
qui pense tout haut — un diamant (une émeraude, des débris antiques) dans ce qu'il casse, la nuit
qui tombe, la pluie, l'orage, tes blessures (trois cœurs), ta mort (« Tes affaires sont restées là
où tu es tombé ») et ton retour, tes progrès annoncés (« Bravo pour [L'âge de pierre] ! »), un gros
monstre vaincu (quarante points de vie et plus) ; bavard, ce qui lui passe par la tête quand rien
ne se passe (selon ce qu'il voit : son sac plein, la faim, le noir, la profondeur). Au moins une
demi-minute entre deux remarques, un délai par sujet, jamais la même phrase deux fois de suite.
Réglage `BotMind.Chatter` (jamais, parfois, souvent) gardé avec le coéquipier : la carte
« Bavard » du menu, `/bot remarques`, ou « parle moins », « parle plus » ; « tais-toi » le fait
taire dans le chat (« tu peux parler »).

**Sa mémoire** (`feat/bot-memoire`) : `BotMemory`, ce que le joueur lui apprend dans le chat,
gardé dans `BotMind` avec le coéquipier (le monde le sauvegarde, il survit aux redémarrages) :
- **des lieux** (20 au plus) : « ici c'est la mine » (là où se tient le joueur ; un nom déjà connu :
  le lieu a bougé), puis « va à la mine » (il y prend son poste et t'y attend ; seulement avec son
  nom), « où est la mine ? » (distance, direction, coordonnées, dimension), « c'est quoi ici ? »,
  « tes lieux », « oublie la mine » ; « ici c'est beau » n'est pas un lieu (il faut un article), et
  « va chercher du bois » n'envoie pas au lieu « le bois ». Bonus : « où est le nord ? » (devant
  toi, à ta gauche...), « où est le spawn ? ». Ses lieux sont aussi une section du menu (un clic : il
  y va) ;
- **des notes** (20 au plus) : « retiens que le portail est derrière la ferme », « tes notes ? »,
  « tu te souviens du portail ? », « oublie tes notes » ;
- **des rappels** (10 au plus, 24 heures au plus) : « rappelle-moi dans 10 minutes de sortir le
  pain », dans le désordre (« dans 5 min, rappelle-moi d'aller voir la ferme »), les délais en
  chiffres ou en lettres (« dans 1h30 », « dans une heure et demie », « dans un quart d'heure »,
  « dans vingt-cinq minutes ») ; à l'heure réelle (un redémarrage n'en perd aucun : en retard, il le
  dit), dans le chat avec une cloche, en privé s'il se tait ; « mes rappels », « annule les
  rappels ».
Ce qu'il retient est repris tel que le joueur l'a écrit (accents et majuscules : `BotSaid` garde la
place de chaque lettre du message nettoyé) ; « ma maison » devient « ta maison » dans sa bouche.
« Oublie ça » défait ce qu'il vient de retenir. Seul en ligne avec lui, il retient aussi sans son
nom (« retiens que... », « rappelle-moi... »), mais ne va nulle part sans son nom.

### 2026-12-03 (suite) — Le coéquipier : la nuit, le combat, le bois, la mine

Demandé le 2026-12-03 (« Continue à l'améliorer », puis « Comme tu veux, aide-toi d'internet pour
son IA »). Recherches : les fonctions de Baritone (ne jamais casser un bloc qui touche un liquide,
les blocs qui tombent), les plugins Mineflayer (meilleur outil par vitesse de minage, coups
critiques, bouclier), les mods de bûcheron (un arbre n'est un arbre que s'il porte des feuilles
naturelles, non persistantes : les cabanes en bûches sont épargnées), le minage en galerie
(1 × 2, branches tous les trois blocs, torches derrière soi), les règles du coup critique en Java
(en chute, recharge pleine, sans sprint, hors de l'eau) et du creeper (il gonfle à trois blocs, se
calme au-delà de sept), et les mods de sommeil pour faux joueurs (Carpet). Une PR par ajout,
empilées sur `feat/bot-apporte`.

**La nuit** (`feat/bot-sommeil`) :
- **Corrigé** : un joueur seul avec son coéquipier ne pouvait plus passer la nuit (le coéquipier
  comptait comme un joueur éveillé, et la règle de sommeil demande tous les joueurs). Un mixin de
  `SleepStatus` retire les coéquipiers du compte.
- Il se couche dans un lit libre près de lui dès que son propriétaire se couche (seul joueur, la
  nuit passe en cinq secondes), et se lève avec lui.
- Jamais d'insomnie : la statistique du temps sans repos est remise à zéro chaque minute (sinon,
  au bout de trois jours de remplacement AFK, les phantoms le mettaient KO à son poste).
- Vérifié en jeu : un seul lit (le sien), Gaston debout à côté, la nuit passe au bout des cent
  ticks de sommeil ; un lit libre à trois blocs, Gaston s'y couche six ticks après le joueur
  (« Bonne nuit ! », le lit marqué occupé) et se lève avec lui au matin.

**Le combat** (`feat/bot-combat`) :
- Coups critiques comme un joueur : il saute et frappe en retombant, à pleine recharge, sans
  sprint (le saut seulement hors de l'eau, sans échelle, sous un plafond libre, et pas devant un
  tireur qui recule).
- **Corrigé** : sa chute n'était jamais comptée. Le serveur ne simule pas celle d'un joueur, il la
  lit dans les mouvements que lui envoie son client ; le coéquipier n'en a pas : aucun critique
  possible, aucun dégât de chute. Elle est comptée de ses mouvements, comme pour un joueur.
- La portée d'un joueur : trois blocs de ses yeux à la boîte du monstre (pas à son centre) ;
  avant, il restait à un pas d'un squelette qui reculait, sans jamais le toucher.
- Le creeper : le frapper en courant dès qu'il commence à gonfler (le coup le repousse), puis
  s'éloigner en courant au-delà de sept blocs (dos tourné, bouclier baissé : levé, on marche au
  pas) et attendre que la mèche retombe (elle ne redescend que d'un tick par tick) ; trop tard
  pour fuir, face à lui, bouclier levé : il arrête le souffle. Avant, il restait au corps à corps
  et le creeper explosait contre lui.
- Le bouclier (composant `blocks_attacks` de 26.2) en seconde main, levé juste avant le tir d'un
  squelette (l'arc bandé depuis douze ticks, il tire à vingt), face à lui, et un peu après ; entre
  deux flèches, il court vers lui. La tête tournée vers le monstre : c'est elle que le jeu regarde
  pour parer.
- Vérifié en jeu (facile, deux fois chaque monstre, Gaston à l'épée de fer et au bouclier) :
  creepers tués en quatre coups sans jamais exploser, Gaston intact ; squelettes tués en moins de
  dix secondes (deux flèches reçues sur les deux combats, les autres parées) ; zombies tués en
  deux secondes, des critiques à 8,9 (contre 5,9).

**Le bûcheron** (`feat/bot-bucheron`) :
- Nouvel ordre « bûcheron » (`/bot bucheron`, « Gaston, coupe du bois ») : il abat les arbres à
  10 blocs de sa place, le tronc entier du bas vers le haut, ramasse ce qui tombe, replante une
  pousse de la même essence et range le bois. Un arbre doit porter au moins six feuilles naturelles
  (les cabanes en bûches sont épargnées, comme dans les mods de bûcheron).
- `BotDig` : casser un bloc comme un joueur, le meilleur outil du sac en main (la plus grande
  vitesse, un outil qui récolte le bloc s'il en faut un, jamais un outil enchanté presque cassé ;
  la main nue plutôt qu'une épée), au temps du jeu avec les fissures. Il servira au mineur.
- Une hache au ravitaillement ; « arbres abattus » au menu et au rapport d'absence ; il garde une
  pile de chaque pousse.
- Il coupe et replante à portée de main (quatre blocs, de ses yeux) : sous un petit chêne, le bas
  du feuillage l'empêche d'aller jusqu'au tronc.
- Vérifié en jeu : deux chênes et un bouleau autour de sa place, un pilier de bûches sans feuilles
  et un faux arbre aux feuilles posées. La hache prise au coffre, les trois arbres abattus en
  vingt secondes, treize bûches rangées au coffre, une pousse de chêne replantée sur chaque souche
  de chêne ; le pilier et le faux arbre épargnés.

**Le mineur** (`feat/bot-mineur`) :
- Nouvel ordre « mineur » (`/bot mine`, « Gaston, mine ») : depuis sa place, dans le sens où
  regardait son propriétaire, une galerie 1 × 2 de 32 blocs puis des branches de 12 blocs tous les
  trois blocs (le minage en branches des joueurs). Les minerais vus (le filon à portée), une torche
  quand il fait sombre, un trou comblé avec de la pierre du sac ; jamais un bloc qui touche un
  liquide (Baritone) ; le butin au coffre de l'entrée. La mine se relit dans le monde (pas d'état
  à sauver) ; les galeries arrêtées sont oubliées au redémarrage et retrouvées par la même règle.
- Une pioche et des torches au ravitaillement ; « minerais » au menu et au rapport d'absence. Il
  garde ses torches (elles ne partent plus au coffre) ; une pioche enchantée presque cassée ne
  compte pas (il en cherche une autre) ; les branches au-delà d'une galerie arrêtée attendent.
- Le dernier pas, droit sur la case (`BotNavigator`) : le chemin du pilote s'arrête à un bloc près,
  assez pour un coffre, pas pour la case exacte d'une galerie (il n'y entrait jamais).
- Vérifié en jeu : un massif de pierre avec deux minerais de fer, du charbon au plafond, de l'or
  dans un mur, un diamant dans le sol et une poche de lave. La pioche et les torches prises au
  coffre, la galerie de 32 blocs creusée avec une torche tous les sept blocs, les cinq minerais
  pris (le trou du diamant comblé de pierre), « Il y a de la lave devant : j'arrête cette
  galerie » à un bloc de la lave, puis les branches suivantes.

**Ranger au bon coffre** (`feat/bot-range-trie`) : chaque objet d'abord dans un coffre à portée qui
en contient déjà, puis le coffre visé, puis les coffres voisins s'il déborde (avant, le surplus
restait dans son sac). Vérifié en jeu : trois coffres autour de lui (un vide, un avec de la pierre,
un avec du bois) : la pierre au coffre de pierre, le bois au coffre de bois, le reste (minerais,
chair putréfiée) au plus proche ; outils, torches, pousses et pain gardés.

**Son expérience** (`feat/bot-xp`) : `/bot xp`, « donne-moi ton expérience », carte du menu (niveau
et points) : l'expérience qu'il a ramassée (ferme AFK, mine) arrive en orbes aux pieds de son
propriétaire. Ses points se comptent d'après son niveau et sa barre (le total du jeu ignore les
niveaux donnés par `/xp`) ; « donne-moi ton expérience » passe avant « donne-moi 10 fer », et une
fiole d'expérience reste un objet à apporter. Vérifié en jeu : niveau 7 (cinq niveaux par `/xp`,
trente points, ses combats) : 108 points donnés, le joueur passe niveau 7 ; ensuite « Je n'ai pas
d'expérience à te donner. » ; « apporte-moi une fiole d'expérience » la cherche dans les coffres.

### 2026-12-03 (suite) — Le coéquipier se sert dans les coffres

Demandé le 2026-12-03 (« Peut-il récupérer les items dans des coffres ou dans la boîte à golem ? ») ;
trois ajouts proposés, le joueur a choisi « Tout » : une PR chacun, empilées sur `feat/coequipier`.

**Le ravitaillement** (`feat/bot-ravitaillement`) :
- Ce qui lui manque, il va le prendre au coffre (ou baril) le plus proche de sa place (12 blocs), ou
  de lui s'il suit : à manger (il n'a plus rien sur lui), une épée (il n'a plus d'arme), une canne
  (il pêche sans canne), des graines (la récolte n'a pas pu replanter). Jamais d'objet enchanté,
  renommé ou rare. Rien au coffre : il le dit, et regarde de nouveau une minute plus tard.
- Les coffres permis sont ceux que son propriétaire ouvrirait (`ClaimProtection.allows`, coffre
  non verrouillé) ; un coffre double compte une fois ; le coffre de l'Ender n'en est pas un (avant,
  « range » pouvait le choisir et ne rien ranger). Le couvercle se lève comme pour un joueur : le
  coéquipier se déclare « coffre ouvert » (`hasContainerOpen`) tant qu'il s'y sert, et la
  revérification du jeu le referme quand il s'en va.
- **Corrigé** : au poste AFK, l'ordre « range » ne faisait rien (le tour au coffre n'était fait que
  par les autres ordres). Au poste et en garde, le sac presque plein, il range de lui-même.
- **Corrigé** (trouvé en vérifiant sur serveur dédié) : **en paisible, le coéquipier ne marchait
  plus du tout**. Son chemin est calculé par un zombie « pilote » jamais posé, et en 26.2
  `EntityType.create` refuse un monstre en paisible (`canSpawn`, relevé au bytecode) : plus de
  pilote, plus de chemin (il ne suivait plus qu'en se téléportant). Le pilote est maintenant créé
  sans ces vérifications (`EntitySpawnRequest(…, true)`).
- **Vérifié** sur **serveur dédié**, propriétaire déconnecté : devant un coffre avec du pain, une épée
  en fer, une épée en diamant enchantée et des pommes dorées, il prend « Bread x16, Iron Sword » et
  laisse l'épée enchantée et les pommes ; en paisible, il marche de nouveau. **En jeu** (captures
  v37 et v38) : « Je me suis servi au coffre : Pain x16, Épée en fer » (le nom traduit chez le
  joueur) ; au poste AFK, « range » met ses 12 chairs putréfiées au coffre.
- `ravitaille-toi` (chat), `/bot ravitaille`, carte « Se ravitailler » du menu. Encyclopédie et
  `CONTENU_DOHY.md` (« Au coffre »).

**La boîte à golem** (`feat/bot-boite-golem`, empilée sur le ravitaillement) :
- Toutes les trente secondes, la boîte complète la plus proche (12 blocs) où travaille un mini golem
  de son propriétaire : une pile de métal (ou une seule case de sortie libre), il la sort et la
  range au coffre le plus proche ; moins de 48 croquettes, il remet jusqu'au plein (192), les
  siennes puis celles du coffre. Les mini golems ne s'arrêtent plus, propriétaire déconnecté
  compris (la boîte produit dans les chunks qu'il charge).
- Il garde ses croquettes (elles ne partent plus au coffre avec le butin). `golem` (chat),
  `/bot golem`, carte « Boîte à golem » ; l'encyclopédie du golem gardien renvoie au coéquipier.
- **Vérifié** sur **serveur dédié**, propriétaire déconnecté : une boîte complète avec un mini golem
  de fer et une seule croquette produit seule (10 lingots), puis il range 74 lingots au coffre et
  remet 64 croquettes prises au coffre voisin (« Boite a golem : Iron Ingot x74 range au coffre, et
  64 croquettes remises »). **En jeu** : `/bot golem`, « J'y vais. », et trois secondes plus tard
  64 lingots rangés, 64 croquettes remises.

**« Apporte-moi … »** (`feat/bot-apporte`, empilée sur la boîte à golem) :
- « Gaston, apporte-moi 10 fer » (aussi ramène-moi, donne-moi, il me faut, j'ai besoin de),
  `/bot apporte <objet>` (Tab : ce qu'il y a dans les coffres), ou un clic dans la nouvelle section
  **DANS LES COFFRES** de son menu. Il prend l'objet dans les coffres près de sa place, de lui et de
  son propriétaire (puis dans son sac), et le lui apporte : à pied, ou d'un coup au-delà de 48 blocs
  et dans une autre dimension ; de la main à la main.
- `BotWords` : le nombre (chiffres, lettres, piles, tout) et l'objet, choisi parmi ce qu'il a sous la
  main par ses noms (traductions françaises du mod lues dans le jar, dictionnaire des objets de
  Minecraft, langue du serveur, identifiant) ; la forme courante d'un matériau d'abord.
- **Vérifié en jeu** (captures v37 et v38) : il garde la base, le joueur part à 60 blocs et écrit
  « Gaston, apporte-moi 10 fer » : « Je vais chercher ça : Lingot de fer x10 », il le rejoint d'un
  coup, « Tiens : Lingot de fer x10 » (10 lingots dans l'inventaire du joueur) ; « ramène-moi une
  pile de pierre » : 64 pierres ; « apporte-moi un diamant » (aucun diamant, seulement une épée en
  diamant) : il dit qu'il n'en trouve pas ; Tab après `/bot apporte 10 ` propose ce qu'il y a dans
  les coffres ; la section DANS LES COFFRES du menu montre les objets traduits (Lingot de fer x94,
  Bûche de chêne x32…). **Corrigé en chemin** : un propriétaire mort (écran de mort) recevait les
  objets, perdus à sa réapparition ; il attend maintenant qu'il revienne à la vie.

### 2026-12-03 — Le coéquipier, un bot joueur

Demandé le 2026-12-03 (« J'aimerais un bot joueur »). Choix du joueur : coéquipier et remplaçant
AFK, autonome avec des ordres, qui continue quand il est déconnecté, et qui apparaît comme un vrai
joueur.

**Fait** (`feat/coequipier`, empilée sur `feat/profil-vitrine`) :
- **Un faux joueur connecté** : un `ServerPlayer` placé par `placeNewPlayer` comme un vrai, avec une
  connexion qui se dit ouverte et jette tout (`BotConnection`, `BotListener`, substituée par
  `PlayerListBotMixin` avant la vérification des canaux de NeoForge, qui refuserait chaque paquet de
  mod). Son fichier de joueur est lu comme à la connexion de 26.2 (`PrepareSpawnTask` relevée au
  bytecode) ; son tick complet (`tick` puis `doTick`) fait bouger, manger, ramasser.
- **Il marche comme un joueur** : un zombie « pilote » jamais posé calcule le chemin, le coéquipier
  le suit en tenant ses touches (avancer, sauter, courir, nager), ouvre les portes en bois.
- **Les ordres** (`/bot`, son menu, le chat en commençant par son nom) : suivre, poste AFK, taper
  devant (ferme à monstres), pêcher (il ferre quand ça mord), garder, récolter (replante et range au
  coffre le plus proche), ranger, manger, sac.
- **Seul** : se défendre et défendre son propriétaire, s'équiper du meilleur, manger, garder ses
  outils et ses graines ; **KO au lieu de la mort** (repos, relevé près du propriétaire, sac
  gardé ; trois KO : à l'abri au point de départ).
- **Avec le reste** : il revient seul au démarrage, `/kick` le renvoie, la liste blanche ne le
  sort pas ; les claims de son propriétaire sont les siens ; section **TON COÉQUIPIER** du rapport
  d'absence ; carte de l'accueil ; ignoré par le didacticiel, le spawn d'arrivée, les kits, la
  fidélité. Encyclopédie (Débuter : « Coequipier »), `CONTENU_DOHY.md`.

**Relevé au bytecode** (sondes de l'API) : en 26.2, `placeNewPlayer` ne lit plus le fichier du
joueur (c'est `PrepareSpawnTask`), crée lui-même sa connexion de jeu, et `checkPacket` de NeoForge
lève une exception pour tout paquet de mod sans canal négocié ; côté serveur, un joueur simule
bien sa propre marche (`canSimulateMovement` vrai), ce qui fait marcher le coéquipier.

**Vérifié en CI** — sur **serveur dédié**, deux démarrages (`/bot creer` depuis la console) : il
rejoint la partie et la liste, s'équipe (épée en main, plastron porté : progrès « Suit Up »), se
bat la nuit (progrès « Monster Hunter », monstres vaincus comptés), parle dans le chat, est mis KO
(ligne de mort « (KO) », relevé, sac gardé) ; propriétaire absent, il reste à moins de 15 blocs de
l'endroit à garder malgré une douzaine de zombies ; au **second démarrage il revient seul**, à sa
place, avec son sac ; `/kick` le renvoie (« renvoyé » au carnet). En **jeu** (captures v35 et v36) :
il arrive à côté du joueur avec son skin par défaut et son nom, figure dans la liste TAB
(« 2 joueurs »), son menu (barre latérale « Coequipier », ordres, actions, compteurs) et son sac
s'ouvrent ; il suit à 3 blocs, rejoint son propriétaire passé dans une autre dimension, tue trois
husks sans perdre de vie, récolte et replante un champ de 24 blés puis range 25 blés au coffre,
pêche deux prises à son poste, répond dans le chat (« Gaston, ça va ? ») après le message, prend
son poste sur « Gaston reste ici » ; `/vitrine Gaston` montre son profil, l'accueil sa carte.

### 2026-12-02 (suite) — Le profil et la vitrine (ProfileMod)

Choisi par le joueur dans la même demande (« 4 et 5 » ; 5 : le profil et la vitrine).

**Fait** (`feat/profil-vitrine`, empilée sur `feat/helios`) :
- **ProfileMod 7.5.0 au bytecode** (`PALAMOD.md` § 60) : le cadre et ses deux onglets, le profil
  (bannière, tête et pastille, grade, nom, nation, en ligne, temps de jeu au format du jar,
  description), la vitrine (taux de complétion, six badges mis en avant, six objets), les fenêtres
  (bannières, badges, objets, liste des badges), les icônes du jar (crédit au README).
- **Les badges sont les succès de DoHy** ; la complétion compte les succès validés et les étapes
  remplies ; la liste montre tous les succès, validés en couleur.
- **Neuf bannières dessinées** (dégradé et motif animé), ouvertes par les succès (0, 5, 10, 15, 25,
  35, 50) ; la description sur cinq lignes et 200 lettres ; la vitrine montre une copie de l'objet.
- `/vitrine` et `/vitrine <joueur>` (un joueur en ligne, en lecture seule) ; encyclopédie (Débuter :
  « Profil, vitrine »), README, `CONTENU_DOHY.md`.

**Pas repris** : l'annuaire des joueurs de Paladium, les profils hors ligne, les boutons de serveur
(courrier, échange, HDV, téléportation, blocage), la visibilité par morceau, les versions de badges.

**Vérifié en CI** (captures v34) : `/vitrine` ouvre le profil (bannière Crépuscule, tête, en ligne
au spawn, métiers, description vide) ; le crayon ouvre les bannières (les ouvertes et celles à 15,
25, 35 et 50 succès), Océan choisie puis validée ; la description écrite sur deux lignes, gardée
(Ctrl+Entrée) ; l'onglet Vitrine (13 succès validés sur 127, 41 étapes sur 244) ; un badge choisi
dans la fenêtre, deux autres par action, quatre objets en vitrine ; la liste des 127 badges et sa
bulle ; Échap ferme. Le feu de Helios (sur la même pile) : les flammes du jeu, puis plus basses.

### 2026-12-02 (suite) — Le confort Helios

Choisi par le joueur (« 4 et 5 » ; 4 : le confort de Helios, les modules que DoHy n'avait pas et
un écran pour les régler).

**Fait** (`feat/helios`, empilée sur `feat/ariane`) :
- **Helios 9.31.0 au bytecode** (`PALAMOD.md` § 59) : les réglages et leurs modes de touche, les
  modules du jar avec leurs réglages, le HUD de widgets (ancres, places, apparence globale, rangement
  à l'ancre, largeur stable), l'éditeur du HUD et le menu des modules, leurs textes, leurs couleurs et
  leurs icônes (crédit au README).
- **Vingt-trois modules** : coordonnées, FPS, CPS, latence, boussole (avec les repères de l'atlas),
  armure, compteur de potions, touches, recharges, champ de vision, balancement, caméra libre,
  perspective rapide, flou cinétique, viseur, boîtes de collision, feu, luminosité, heure, météo,
  sprint automatique, caméras de voyage (`/camera`) et l'apparence globale ; **le zoom** en plus
  (un ajout de DoHy, marqué comme tel dans le menu).
- **L'éditeur** (Maj droite, `/helios`) : glisser à plusieurs, magnétisme et ses guides, grille,
  chevauchement refusé par défaut, molette pour l'échelle, sélection au rectangle, menu du clic
  droit (superposition, ancrage, centrer, aligner, répartir, apparence, verrou, masquer), tiroir
  « Ajouter un widget », calques (glisser pour réordonner), annuler et rétablir, aide (F1).
- **Le menu** (`/helios menu`) : catégories, recherche, cartes à interrupteur, page d'un module
  avec ses réglages, l'aperçu en direct et la réinitialisation.
- Les widgets qui se rangent évitent la minicarte, la carte de l'argent, la carte du Grand cristal
  et la hotbar ; tout est gardé dans `config/dohy-helios.json`.
- Encyclopédie (Débuter : « Helios, confort » ; « Menus et touches » cite Maj droite), README,
  `CONTENU_DOHY.md`.

**Pas repris** : la liste des joueurs, les effets et les repères (DoHy les a déjà), les
notifications, l'événement, la killcam et le tournoi de Paladium, les profils ; la luminosité est
éteinte par défaut ; les raccourcis de l'éditeur sont fixes.

**Vérifié en CI** (captures `tmp/shots-fallendor`, v32 et v33) : dix widgets allumés se rangent
sans se chevaucher ni couvrir la minicarte (une place par défaut du jar qui tombait sur la
minicarte cède ; une colonne pleine en ouvre une autre) ; l'éditeur : sélection et son étiquette,
un glisser sur les FPS refusé en rouge puis revenu à sa place, un glisser au centre avec le guide
du magnétisme, Ctrl+Z qui le ramène, Maj+flèche de 8 pixels, le menu du clic droit (sur un widget,
sur le vide), les calques, le tiroir, l'aide à sa hauteur, la grille, deux Échap qui ferment ; le
menu (liste, coordonnées et leur aperçu, zoom, apparence globale, caméras) et son retour à
l'éditeur ; en jeu : le zoom (touche C), le viseur et les boîtes de collision, minuit, la
luminosité, la pluie vue du joueur seul, la caméra libre qui tourne autour du joueur, `/camera
fixe`, `voir` et `stop`. L'étape d'Arty passe sous la boussole.

### 2026-12-02 (suite) — Le didacticiel d'Arty (Ariane)

Choisi par le joueur dans la même liste (« 2 3 4 5 » ; 5 : Ariane, le didacticiel guidé de
Paladium).

**Fait** (`feat/ariane`, empilée sur `feat/evenements-communautaires`) :
- **Ariane 3.7.0 au bytecode** (`PALAMOD.md` § 58) : le moteur (une étape à la fois, terminée par
  ce que fait le joueur), l'étape en cours en haut de l'écran (« 3 / 9 », son nom en grand, sa
  consigne en jaune orangé), le dialogue et ses places (la boîte, l'étiquette « ARTY », le texte
  lettre à lettre, « APPUIE SUR UNE TOUCHE », Oui / Non, « PASSER LE DIDACTICIEL >> »), les
  quatorze visages d'Arty (`tools/ariane_assets.py`, crédit au README).
- **Neuf étapes à DoHy** (le jar n'en a aucune : elles vivaient sur les serveurs de Paladium) :
  bienvenue, le spawn, le kit de départ, le menu, un métier, le marchand, un contrat,
  l'encyclopédie, et la fin avec son cadeau (10 000 $ et une clé de box Améthyste, une seule fois,
  même en recommençant).
- Une étape déjà faite en s'ouvrant passe d'elle-même (déjà au spawn ; kit de départ déjà pris, il
  ne se prend qu'une fois) ; un dialogue qui arrive pendant qu'un écran est ouvert attend qu'il se
  ferme ; l'étape en cours se place sous la carte du Grand cristal.
- Un nouveau joueur le commence en arrivant, un ancien en est prévenu une fois ; `/didacticiel`
  (reprendre, recommencer) et `/didacticiel passer`.
- Encyclopédie (Bienvenue : « La visite d'Arty »), README, `CONTENU_DOHY.md`.

**Vérifié en CI** (captures `tmp/shots-fallendor`) : le didacticiel ouvert de lui-même pour le
joueur neuf du monde d'essai ; l'accueil sur trois pages, « Oui », le spawn et le kit (déjà pris)
passés, le menu ; le dialogue du métier qui attend la fermeture du menu ; métier, vente, contrat
et encyclopédie terminés chacun par l'action du joueur, avec la notification « ÉTAPE TERMINÉE » ;
la fin lue : 20 000 → 30 000 $ et une clé Améthyste de plus ; recommencé, le cadeau reste donné ;
passé, toutes les étapes marquées passées. L'étape en cours s'affiche sous la carte « ÉVEIL DU
CRISTAL » (elle la chevauchait à la première capture).

### 2026-12-02 (suite) — Les événements communautaires (PalaCommunityEvent), remixés pour un joueur

Choisi par le joueur dans la même liste (« 2 3 4 5 » ; 3 : les événements communautaires de
PalaCommunityEvent, remixés solo).

**Fait** (`feat/evenements-communautaires`, empilée sur `feat/fallendor-finitions`) :
- **PalaCommunityEvent 2.4.0 au bytecode** (`PALAMOD.md` § 57) : un PNJ demande des objets ; les
  dépôts font avancer la progression du joueur (six paliers, donnés d'eux-mêmes, annoncés comme
  dans le jar) et celle de la communauté (quatre paliers, à réclamer d'un clic avec une part de
  sa propre progression, les refus du jar).
- **La communauté, c'est le village** : les dépôts de tous les joueurs du serveur (attachement de
  l'Overworld) et la part des habitants, la même chaque jour, 85 % de l'objectif le dernier jour au
  plus. Un palier commun atteint et oublié est donné à la fin de l'événement (solde à la connexion,
  et chaque minute pour qui est en jeu).
- **Sept événements par an**, un par thème du jar, leurs objets, objectifs et récompenses
  (`data/community_events.json`, `CONTENU_DOHY.md`, `BALANCE.md` § 6 octoquadragesies) ; un objet
  compte des points (un diamant vaut douze lingots d'or pour le capitaine).
- **L'écran** (`CommunityScreen`) et **le dépôt** (`CommunityDepositMenu` et son écran : la case du
  thème qui prend toute la pile, tout déposer, retour) ; fonds, emblèmes et cases du jar
  (`tools/community_assets.py`, crédit au README) ; `/evenement` et `/evenement reset`.
- **Le PNJ au spawn** le temps de son événement (`SpawnCommunity`, comme le décor de Noël) : sept
  rôles et sept peaux dessinées pour le mod (`tools/spawn_npc_assets.py --only`).
- Encyclopédie (« Les événements », Économie), README, `CONTENU_DOHY.md`.

**Vérifié en CI** (capture `tmp/shots-fallendor`, au vrai 2 décembre puis à des dates imposées) :
l'événement de décembre en cours, la lutine posée sur le parvis sous ses enseignes ; l'écran
(1 096 points du village au 2e jour, 5,5 %) ; le dépôt (une pile de 64 biscuits prise d'un coup, un
diamant refusé, « tout déposer » 2 120 points, les paliers de 10 et 25 % donnés : 2 lucky blocks de
Noël, 16 lingots de paladium) ; au 20 décembre, les paliers communs de 25 et 50 % réclamés, les
refus du jar pour les autres ; au 15 janvier, Noël soldé et la galette des rois à l'écran ; la
course au trixium (sans fond) et les pirates ; au 15 février, plus d'événement, le PNJ retiré et
« Prochain : Le tresor des pirates, le 1er mars » ; une édition d'Halloween finie à 100 % soldée de
ses trois paliers communs atteints.

### 2026-12-02 (suite) — Fallendor : les finitions de la V13 (bouffées, chutes)

Choisi par le joueur dans la même liste (« 2 3 4 5 » ; 4 : les finitions de la V13, les bouffées
de la combinaison thermique et les particules de la V13 au lieu de celles du jeu).

**Fait** (`feat/fallendor-finitions`, empilée sur `feat/fallendor-geodes-plaine`) :
- **Les bouffées du respirateur** : le casque thermique garde les six bouffées de la V13 (os
  `smoke_1` à `smoke_6`), animées en boucle par l'animation `idle` du jar (4 s : l'une après
  l'autre, elles grossissent, montent devant la visière et s'effacent). `tools/fallendor_assets.py`
  convertit l'animation, `BedrockHumanoid.buildAnimated` la cuit sur la pièce, `AnimatedArmor` la
  rejoue par-dessus la pose du jeu : `setupAnim` remet la pose de repos juste avant le dessin, et
  la première version (l'animation posée plus tôt, dans `getHumanoidArmorModel`) montrait des
  bouffées figées.
- **Ce qui tombe et flotte** (`CaveFalls`, les chutes de la V13 : `AmbienceFallRenderer`). Les
  « particules de la V13 » sont celles des versions récentes du jeu, recopiées dans son jar pour la
  1.7.10 : la 26.2 les a, on prend les siennes. Ce qui est repris, c'est d'où elles naissent (la
  poussière et les gouttes sous la roche du plafond, teintées comme elle ; le reste autour du
  joueur) et une cadence par strate. Réglage des particules : rien au minimum, un tiers en réduit
  (le jeu en retire déjà un sur trois). Les biomes des strates n'ont plus l'attribut
  `ambient_particles` du lot de l'ambiance.
- Doc : `CONTENU_DOHY.md` (les armures portées, « Ce qui tombe et flotte »), encyclopédie.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : dans la volcanique, vue de face, cinq images à
0,8 s d'écart montrent les bouffées qui sortent du respirateur et montent ; l'échelle des six os,
relue après chaque image, va de 0 à 0,85 selon le moment de la boucle. Les particules vivent : la
volcanique tient entre 56 et 73 cendres et gouttes (68 % d'air autour du joueur), la toxique plus
de 1 100, surtout les spores de ses fleurs.

### 2026-12-02 (suite) — Fallendor : des géodes dans la Plaine, comme la V13

Choisi par le joueur dans la liste de « Quoi faire d'autre ? » (« 2 3 4 5 » ; 2 : les géodes dans
la Plaine, comme la V13).

**Fait** (`feat/fallendor-geodes-plaine`, empilée sur `feat/fallendor-ambiance`) :
- **La Plaine a ses géodes**, comme la section géodes de la Plaine dans l'écran des strates de la
  V13 : 5 % de ce qui repousse (`Stratum`, 50 pour mille), 92 % de communes et 8 % de rares
  (`GeodeRarity`), et cinq paliers de butin sous ceux de la Pierre (`GeodeLoot` : 2–4 fer,
  1–3 améthyste, 1–2 titane, 1–2 or, 1 diamant). Les coffres secrets de la Plaine en donnent une ou
  deux. La Pierre se décrit maintenant « des émeraudes et des géodes ».
- Doc : `CONTENU_DOHY.md` (raretés, butin, parts des ressources), `BALANCE.md` (la géode de la
  Plaine vaut 171 $ en moyenne ; une ressource de la Plaine passe de 73 $ à 79 $, 54 $ avant les
  minerais ; l'échelle de la Plaine à la volcanique est de ×15), encyclopédie.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : 200 000 tirages dans la Plaine donnent 4,98 %
de géodes (5 % attendus) et les autres parts au dixième près ; sur 100 000 géodes de la Plaine,
91 869 communes et 8 131 rares ; une commune ouverte donne 5 fers, une rare 2 titanes et 3 fers, des
paliers de la Plaine ; l'écran des strates montre la section géodes de la Plaine.

### 2026-12-02 (suite) — Fallendor : l'ambiance des grottes de la V13

Réponse du joueur à « Quoi d'autre ? » : « Minerais et ambiance des grottes » (l'ambiance du shader
des grottes, laissée de côté au point 10 : rayons de lumière, brume, reflets de l'eau).

**Fait** (`feat/fallendor-ambiance`, empilée sur `feat/fallendor-minerais`) :
- **Le shader des grottes** (`shaders/post/fallendor_world.fsh`) reprend l'ambiance de `world.fsh` :
  colonnes de lumière marchées en douze tranches et leur flaque au sol, brume de chaleur, caustiques
  de l'eau, halo, teinte, vignettage, et le bord qui bat (liseré, image dédoublée et décolorée). En
  plus, la brume exponentielle de la V13 (`JobsAmbienceClientFogListener`, `GL_EXP`), faite sur la
  profondeur. Le tampon passe à 512 octets.
- **`CaveLightShafts`** : `MinerLightShafts` relu au bytecode (recherche d'une colonne devant le
  mineur, sol, plafond, visibilité, vie de 16 à 26 s, six au plus, rien au-delà de 48 blocs).
- **`CaveAmbience`** : un profil par strate (valeurs de DoHy, la configuration des serveurs de
  Paladium n'étant pas dans le jar) qui glisse comme `blendScreens` (1,2 par seconde) ; le bord quand
  la strate blesse, vu du client (nausée du gaz, feu sans résistance, air sous 35 % sous l'eau) ; les
  reflets pleins sous l'eau seulement. Hors d'une caverne, la strate la plus proche
  (`Fallendor.nearestStratum`, nouveau) : l'arrivée de l'aquatique est au sec, dans son tunnel.
- **Particules d'ambiance** dans les biomes des strates (`tools/fallendor_assets.py`, attribut
  `minecraft:visual/ambient_particles` relu dans les biomes du Nether de 26.2) : lucioles, poussière
  blanche, spores, particules de l'eau, cendres.
- `CaveWorldEffects` passe tout le temps dans les grottes (la passe ne sautait que sans balayage,
  mort ni mur).
- Doc : `CONTENU_DOHY.md` (« L'ambiance des strates (V13) », avec la table des profils), encyclopédie,
  crédits du README.

**Vérifié en CI** (capture `tmp/shots-fallendor`, luminosité au maximum) : dans chaque strate, les
forces de son profil, quatre à cinq colonnes de lumière vivantes au bout de dix secondes (dans la
Plaine, la lumière visible dans la caverne, la brume verte, les lucioles) ; la brume de chaleur qui
fait onduler la paroi de la volcanique, ses cendres, le halo de la lave ; sous l'eau de l'aquatique,
les reflets sur la roche et les rayons dans l'eau ; à l'arrivée de l'aquatique, hors de la caverne,
déjà le profil de l'aquatique ; en survie sans combinaison dans la volcanique, le bord qui bat
(0,8) et l'image dédoublée. Le serveur dédié lit les nouveaux biomes.

### 2026-12-02 (suite) — Fallendor : les quatorze minerais dans chaque strate

Réponse du joueur à la question en attente (« la plaine de la capture montre les quatorze
minerais ; faut-il les mettre dans chaque strate, les rares très rares en haut ? ») : « Minerais ».

**Fait** (`feat/fallendor-minerais`) :
- **Les quatorze de la Plaine de la V13 dans chaque strate** (`Stratum`) : les treize minerais et
  le buisson d'XP, la strate aquatique sans le buisson (il ne pousse pas sous l'eau, la règle
  d'avant le changeait déjà en géode). Poids en pour mille : chaque strate garde les siens en
  abondance, ceux du fond à 0,2–1 % en haut, ceux du haut à 1–3 % en bas ; la table est dans
  `CONTENU_DOHY.md`, l'effet sur la valeur d'une ressource dans `BALANCE.md` (§ 6
  septquadragesies : +34 % à la Plaine, −7 % à la strate volcanique, l'échelle reste ×16).
- **L'écran des strates** range les minerais des plus fréquents aux plus rares, comme la liste de la
  V13, et donne une décimale sous 10 % (`Stratum.resourceShares`, en flottants : 0,2 % ne s'arrondit
  plus à 0). **Le contremaître** ne cite que les principaux (4 % et plus), puis « Et les autres
  minerais, plus rares ». Description de la Pierre : « des émeraudes, les premières géodes ».
- Encyclopédie (Fallendor, les règles), `CONTENU_DOHY.md`, `BALANCE.md`.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : 200 000 tirages par strate, ceux qui posent les
ressources, retrouvent chaque part au dixième près (Plaine 14 ressources, aquatique 14, les trois
autres 15 avec la géode) ; l'écran des strates montre les quatorze minerais de chaque strate dans
l'ordre de leur chance ; le contremaître cite les mêmes listes qu'avant.

### 2026-12-02 (suite) — l'eau angélique durcit la lave, aussi dans le Nether

Demandé par le joueur : « Pour l'angélique water, j'aimerais qu'elle ait le même comportement que
l'eau (obsidienne lors du contact avec la lave) et qui fonctionne dans le nether ».

**Fait** (`feat/eau-angelique-lave`, empilée sur `feat/fallendor-ecrans`) :
- **La lave durcit au contact de l'eau angélique comme à celui de l'eau** (`AngelicWaterLava`) :
  obsidienne pour une source, pierre taillée pour une coulée, pierre quand la lave coule dessus.
  C'était le `Material.water` de PalaMod. Les trois chemins de la 26.2 sont repris : le registre
  de NeoForge (`FluidInteractionRegistry`, voisine qui change), `LiquidBlock.shouldSpreadLiquid`
  (lave posée : `onPlace` garde le test du jeu, `LiquidBlockMixin`) et `LavaFluid.spreadTo` (lave
  qui coule dessus, `LavaFluidMixin`).
- **Le Nether** : rien à changer, le seau l'y posait déjà (NeoForge n'évapore que l'eau du jeu et
  `#minecraft:water`). L'eau angélique reste hors de cette étiquette, exprès ; c'est écrit dans le
  code et dans `docs/PALAMOD.md`.

**Vérifié en CI** (capture `tmp/shots-fallendor`, dans le Nether, sur un banc de barrières) : lave
posée contre l'eau → obsidienne ; eau posée contre la lave → obsidienne ; coulée posée contre
l'eau et eau posée contre une coulée → pierre taillée ; lave posée sur l'eau et eau posée sous la
lave → pierre au tick suivant de la lave ; eau posée sur la lave → obsidienne ; le seau d'eau
angélique vidé dans le Nether → l'eau reste ; le seau d'eau du jeu, témoin → évaporé. Les deux
mixins s'appliquent sur le serveur dédié comme sur le client.

**Au passage — la pile de PR visait la mauvaise branche** : #253 à #266 étaient empilées chacune
sur la branche de la précédente, et #253 sur `feat/fallendor-landes`, déjà fusionnée (#252). Le
dépôt ne supprime pas les branches à la fusion (`delete_branch_on_merge` faux) et la session ne
peut pas en supprimer : GitHub ne les aurait jamais reportées sur `main`, chaque fusion serait
allée dans la branche du dessous. Les quatorze visent maintenant `main` (fusion sans conflit
vérifiée) ; fusionnées dans l'ordre, chacune n'apporte que ses commits. **#253 porte aussi les 8
commits poussés sur `feat/fallendor-landes` après la fusion de #252** (grandes cavernes v2,
apparence de la V13), qui n'étaient dans aucune PR vers `main`. À retenir : une PR empilée vise
`main` dès son ouverture, et on ne pousse plus sur la branche d'une PR fusionnée.

### 2026-12-02 — Fallendor : la profondeur, la découverte et la mort des grottes de la V13

Point 10 de la liste de ce qui manquait à Fallendor face à la V13 (« Tout », puis « Sauf 11 12
13 ») : les écrans de profondeur, de découverte et de mort, et leurs effets.

**Fait** (`feat/fallendor-ecrans`) :
- **La jauge de profondeur** (`DepthHud`, `UIJobsMinerDepth` au bytecode) : de « SURFACE » à
  « BEDROCK », cinquante points, le losange de la position, « Y -133 » et « Strate Pierre » ; il
  glisse en grossissant quand on change de strate.
- **La découverte** (`DiscoveryOverlay`, `UIJobsMinerDiscovery`) : « STRATE 2 » entre deux ornements,
  puis le titre de la strate lettre par lettre ; à chaque arrivée (`Descent.Arrival`, nouveau) et en
  passant d'une strate à l'autre par un tunnel.
- **La mort des grottes** (`CaveDeath`, `MinerDeathManager` et `JobsMinerServerDeathListener`) : plus
  de vraie mort pour le propriétaire de la grotte ; dix secondes sur place, intouchable et
  immobile, puis l'arrivée de la strate, sans rien perdre. Causes et conseils de la V13, le tueur
  nommé dans la langue du joueur. `KeepOnDeath` reste la règle ailleurs.
- **L'écran de mort** (`DeathOverlay`, `UIJobsMinerDeath`) et **sa caméra** (`CameraMixin`, d'après
  `JobsMinerClientDeathListener`) : l'emblème, les braises, « TU ES MORT », la cause, le conseil, le
  compte à rebours ; la caméra qui recule vers le point le plus dégagé ; l'interface, la main et le
  joueur cachés.
- **Les effets du monde** (`CaveWorldEffects`, le shader `world.fsh` du jar réécrit pour la 26.2 en
  passe sur l'image du monde, `shaders/post/fallendor_world.fsh`) : le balayage de la découverte, le
  délavage et la colonne rouge de la mort, l'éclair et l'onde du mur qui cède. Les effets d'ambiance
  du même shader (rayons, brume, caustiques) ne sont pas repris.
- `tools/fallendor_assets.py` : la flèche de la jauge, les ornements, la tête de mort, les braises.

**Vérifié en CI** (capture `tmp/shots-fallendor`, en survie) : l'arrivée à la pierre (le balayage,
la carte, puis la jauge seule), le passage à la plaine (le losange qui glisse), une chute mortelle
(l'écran, la caméra reculée, la colonne rouge, « CHUTE MORTELLE » et son conseil, le compte à
rebours, la vie pleine, la réapparition à l'arrivée au bout de dix secondes, une nouvelle
découverte), une mort par un zombie (« TERRASSE AU COMBAT PAR ZOMBIE »), et le mur qui cède. La
profondeur de la 26.2 se lit de 0 (loin) à 1.

### 2026-12-01 (suite) — le Grand cristal du spawn : ses effets de la V13

Demande du joueur, avec une capture de Paladium : « La première image, c'est ce à quoi doit
ressembler le cristal au spawn, aujourd'hui il n'a pas d'effet comme la photo ». Chez nous, ses
cristaux étaient d'un mauve uni, sans éclat ni liseré.

**Fait** (`feat/cristal-effets`) :
- **La cause** : les liserets du cristal sont des coques retournées (tailles négatives) qui ne se
  voient qu'au bord, en écartant les faces de dos. Les boîtes tournées d'un modèle Bedrock sont des
  parts filles (`os#rang`) que le choix des os par passe ne suivait pas : leurs coques se
  dessinaient avec le métal, sans écarter de faces, par-dessus les cristaux.
  `BedrockModel.setDrawn` les suit maintenant.
- Le rendu du jar (`TileEntityYggdrasilCrystalRenderer`, au bytecode) et ses deux shaders
  (`crystal/glow`, `crystal/beam`) réécrits pour les pipelines de la 26.2 (`CrystalPipelines` :
  deux `RenderPipeline` enregistrés, vérifiés au chargement ; refusés, le rendu d'avant).
- `CrystalRenderer` en trois passes : le métal ; les cristaux et leurs veines de lumière (plus
  vives à mesure de la charge, bleu clair, violettes en surcharge, pâles au repos) ; les liserets.
  Le faisceau qui monte du cœur (la charge au carré, plein à l'éveil, violet en surcharge) ;
  l'animation deux fois plus vive à l'éveil, trois en surcharge.

**Vérifié en CI** (capture `tmp/shots-fallendor`, dans la dimension du spawn) : le cristal de jour,
de nuit, de près et d'en haut comme la capture du joueur (bleu vif, liserets blancs et mauves) ; à
35/50 (veines, faisceau fin) ; en surcharge (violet, faisceau violet) ; éveillé (faisceau plein,
visible de loin) ; au repos (pâle, sans faisceau).

**Reste** : dans l'ancien parvis (pas le village du serveur), le sapin de Noël est posé sur le
cristal (`SpawnChristmas.PARVIS`, en 22, 22) ; la capture le retire.

### 2026-12-01 (suite) — Fallendor : l'écran des strates refait comme la V13

Demande du joueur, avec une capture de Paladium : « la deuxième c'est l'interface des strates de
Fallendor ». L'écran (la coupe à gauche, la fiche à droite) ne lui ressemblait pas.

**Fait** (`feat/fallendor-ecran-v13`) :
- `StrataScreen` refait aux **mesures du jar** : `UIJobsMinerStrata`, `MinerStratumNode`,
  `MinerOreNode` et `MinerScrollbarNode` lus au bytecode (positions en pixels de 1920 × 1080,
  couleurs, animations), le kit de Paladium-UI pour les boutons (face et liserets) et les couleurs
  de fond. La maquette garde le rapport du fond de la V13 (1704 × 944, 600 × 332 unités).
- **La carte** à droite : ciel, bandes (la choisie en couleur, les autres à 10 %, en fondu), liserés
  de roche, vignettage, pointillés, losanges (halo, anneaux, étiquette rouge de la strate choisie,
  étiquette sombre au survol, anneau qui bat sur la strate actuelle) ; les strates fermées sous
  chaînes et cadenas, avec leur bulle.
- **La fiche** à gauche : « STRATE n », la bande, le nom en grand et la description
  (`Stratum.heading()` et `description()`, ceux de la plaine sont ceux de la capture), la liste qui
  défile (molette ou barre) : prérequis, équipement recommandé, boost de grotte, minerais et géodes
  en losanges (la chance au survol), créatures (portraits rendus depuis leurs modèles de Paladium) ;
  le bouton rouge « SE TÉLÉPORTER », vert sur la strate actuelle, gris si elle est fermée.
- Le **Filon riche** passe dans la liste, à sa place dans le jar (sous les prérequis) : la capture du
  joueur vient d'une version de la V13 d'avant le boost. Le bouton d'achat porte son prix.
- `tools/fallendor_assets.py` : les chemins SVG H et V, la coche, le cadenas, les chaînes et le
  liseré du jar ; les 24 portraits des monstres de donjon (`textures/gui/fallendor/mobs/`).

**Vérifié en CI** (capture `tmp/shots-fallendor`) : la plaine au spawn (toutes les autres sous
chaînes), la volcanique fermée (prérequis manquants, bouton gris), toutes les strates ouvertes, la
strate actuelle dans la grotte (anneau, bouton vert), la toxique (équipement recommandé, géodes,
créatures en bas de liste), l'achat du Filon riche depuis la liste (« Boost actif », 29:58) et la
croix qui ferme l'écran.

**Question au joueur, en attente** : la plaine de la capture montre les quatorze minerais ;
faut-il les mettre dans chaque strate, les rares très rares en haut ?

### 2026-12-01 (suite) — Fallendor : les PNJ des strates et leurs commandes de la V13

**Fait — 9, les quêtes de strate et les PNJ** (`feat/fallendor-commandes`) :
- **Un PNJ par strate** à l'arrivée (`SpawnNpc`, rôles `CAVE_*`, posés par `CaveBuilder.npc` sur un
  poste invisible) : la Prospectrice, le Tailleur de pierre, la Chimiste, le Scaphandrier (au sec,
  dans le tunnel, au nord de l'arrivée) et la Fondeuse, l'enseigne « COMMANDES » au-dessus ; cinq
  peaux originales (`tools/spawn_npc_assets.py`, les combinaisons de la V13 et le masque de DoHy).
- **Les commandes** (`StratumOrders`, les « Commandes du Mineur » de la V13) : un clic droit, le PNJ
  salue dans le chat puis montre trois commandes du jour (les mêmes pour tous, nouvelles à 5 h),
  chacune livrable une fois par jour depuis le sac contre l'XP de Mineur des minerais demandés.
  `FallendorData` garde les commandes livrées du jour.
- Les grottes passent en **version 5** (recreusées à la prochaine descente) pour poser les PNJ.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : les cinq PNJ à leur arrivée, leur nom et leur
enseigne ; la plaine propose redstone 48, améthyste 8 et charbon 64 ; livrer la redstone retire
les 48, donne 198 XP de Mineur, la carte passe à LIVRÉE ; une deuxième livraison est refusée.

### 2026-12-01 (suite) — Fallendor : le boost de grotte, le Filon riche de la V13

**Fait — 8, les boosts de grotte** (`feat/fallendor-boost`) :
- **Le Filon riche** (`CaveBoost`, `MinerBoostManager` de la V13) : 10 000 $ (la V13 paie en PB, au
  prix de la configuration du serveur de Paladium, absente du jar), la grotte garde **deux fois plus
  de ressources** en place pendant **30 minutes passées dans la grotte** (en pause ailleurs), une
  heure de boost par jour (le quota de la V13 se compte en temps), de nouveau à 5 h. À l'achat, les
  ressources manquantes repoussent en quelques secondes ; les géodes n'en profitent pas (gardées une
  fois sur deux pendant le boost). À la fin, le message de la V13 ; rien n'est retiré.
- **L'écran des strates** : sous la coupe, la carte « BOOST DE GROTTE » de la V13 (l'éclair du jar,
  l'état en couleur : disponible, actif avec sa barre, en pause, ou ce qui l'empêche dans l'ordre de
  la V13), « ACTIVER », la bulle « FILON RICHE » ; le temps restant s'écoule à l'écran.
- **L'icône « Filon riche »** dans les effets en cours (un effet sans comportement, l'éclair violet),
  à la durée qui reste ; elle s'en va en pause et revient dans la grotte.
- `FallendorData` garde le boost (secondes restantes, jour du quota, temps pris).

**Vérifié en CI** (capture `tmp/shots-fallendor`) : au spawn « Disponible dans ta grotte » ; dans la
grotte « MINERAIS X2 PENDANT 30 MIN » et ACTIVER ; le clic achète (débit, puis un succès de dépense
de 10 000 $ du mod qui le rembourse par hasard), « BOOST ACTIF », la barre, l'icône 29:55. Quinze
secondes plus tard, la plaine a 240 ressources pour 120 et la pierre se remplit ; au spawn, en pause
(le temps ne bouge plus, plus d'icône) ; de retour, l'icône revient ; à zéro, le message de fin. Quota
épuisé : « Déjà utilisé aujourd'hui, revient dans 7 h 37 » ; 4 000 $ : « Il te manque 6 000 $ ».

### 2026-12-01 (suite) — Fallendor : les créatures de Paladium

Demande du joueur : « pour les mobs dans Fallendor ce sont des mobs issus de Paladium ». La table de
la V13 (`MobMinerTableEntry` : une entité, sa vitesse, ses dégâts, sa vie) est une configuration du
serveur de Paladium, absente des jars ; le wiki ne nomme pas les monstres des grottes.

**Fait** (`feat/fallendor-creatures`) :
- Les monstres vanilla des strates sont remplacés par les **monstres des donjons de Paladium**
  (`Creature` : un donjon, un type), avec leurs modèles, animations et sons déjà portés
  (`RpgSkins.dressNatural`, couleurs d'origine) : Talikus (forêt) dans la plaine, Nimbria (caverne)
  dans la pierre, Nimbria et Talikus dans la strate toxique, Manelios (mer) dans l'aquatique,
  Vitalys (feu) dans la volcanique. Nom à la couleur de la strate, vie du type dans les donjons
  (+15 % par strate), colosse grossi et cuirassé, trident du tireur de Manelios (jamais lâché),
  résistance au feu dans la volcanique ; ni petit zombie ni monture (apparition « invoquée » comme
  dans les donjons, sinon le husk part parfois à dos de chameau).
- Les cris de ces créatures sont ceux de leur modèle dans Fallendor aussi (`RpgSkins.onSound`).
- L'écran des strates nomme les créatures (« Guerrier de Nimbria 40 % · … »).

**Vérifié en CI** (capture `tmp/shots-fallendor`) : dans chaque strate, les créatures alignées
(modèle, couleurs d'origine, vie, échelle, résistance au feu dans la volcanique), puis le joueur en
survie : 4 à 5 créatures arrivent d'elles-mêmes en 15 secondes, toutes marquées, habillées, sans
monture ni passager. L'écran des strates : la liste sur deux lignes.

### 2026-12-01 (suite) — Fallendor : l'ascenseur et les passages qui s'effondrent de la V13

**Fait — 7, l'ascenseur et les éboulements** (`feat/fallendor-ascenseur`) :
- **Passages qui s'effondrent** (`PassageCollapse`, `client/fallendor/PassageEffects`) : frapper le
  mur de fin avec une pioche des dieux de niveau suffisant ne casse plus un bloc ; le mur gronde
  24 ticks (son de pierre de plus en plus grave, fissures de poussière colorée et étincelles),
  puis s'effondre (fracas, débris, la caméra tremble et le champ de vision se resserre) et le
  passage s'ouvre. La bannière « STRATE DÉBLOQUÉE » annonce la strate suivante (son nom, sa
  couleur, un halo), et « CLIC GAUCHE » s'affiche sous le viseur quand on vise un mur qu'on peut
  ouvrir. Le mode créatif garde le coup direct.
- **Ascenseur** (`Elevator`, `SpawnBuilder.elevator`) : une cage de fer et de pierre noire au
  spawn (dans la nef du plan brutaliste, à l'est du contremaître dans le village), « ASCENSEUR /
  Grottes de Fallendor » au-dessus. Y entrer annonce la descente, une seconde plus tard les grilles
  grincent et on part vers la dernière strate où l'on était.
- **Descente** (`Descent`, `client/fallendor/DescentOverlay`) : l'écran se ferme, les bandes des
  strates défilent en tombant vers la couleur de l'arrivée, puis s'ouvrent sur la grotte ; elle
  couvre aussi l'écran « Chargement du terrain ».
- Le spawn se reconstruit une fois (`VERSION` 14, `VILLAGE_VERSION` 2) pour poser la cage.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : mur de la plaine frappé en survie avec une
pioche de niveau 10 : rien ne casse au coup, « CLIC GAUCHE » visé, fissures pendant la charge,
colonne d'air après l'effondrement, bannière « 2 · PIERRE », strate ouverte jusqu'à 1. Au
spawn, la cage et son étiquette sans heurter la galerie (aucun avertissement) ; entrer dans la
cage, fermeture, chute par-dessus l'écran de chargement, arrivée dans la plaine de Fallendor.

### 2026-12-01 (suite) — Fallendor : le coffre secret 3D et la boussole de salle de la V13

**Fait — 6, les salles secrètes** (`feat/fallendor-salles`) :
- **Coffre secret** (`SecretChestBlock`, `SecretChestBlockEntity`, `BlockMinerChest` et
  `TileEntityMinerChest` de la V13) : la caisse rouge et or du jar remplace le coffre du jeu dans les
  zones secrètes, sa serrure vers l'entrée. Incassable, vingt-sept cases (« Coffre secret ») ; il
  compte ceux qui l'ont ouvert comme le coffre du jeu (sons, événement de bloc), et son couvercle
  joue l'animation `oppening` de la V13 (2,5 fois plus vite, bulles comprises) puis retombe en
  0,35 seconde (`SecretChestRenderer`). Une zone ouverte avant la mise à jour garde son coffre du
  jeu, vidé de même à la fermeture.
- **Boussole de salle** (`RoomGuide`, `client/hud/RoomCompassHud`, `UIJobsMinerRoomCompass` de la
  V13) : à droite, sous la carte d'état et les effets, le losange cerclé de vert, la flèche vers
  l'entrée de la zone, la distance et « SALLE OUVERTE » ; dans la strate de la zone (ou près de son
  entrée), tant que le coffre n'est pas vide. Le serveur n'envoie la cible que quand elle change.
- Le **mur s'effondre** à l'ouverture (fracas et éclats de sa roche, le `crumble` de la V13) ; le
  chat donne aussi la distance.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : une zone secrète ouverte dans la plaine, le
coffre de la V13 tourné vers l'entrée (`facing=south` pour un mur au nord), son butin (fer, or,
baies d'XP, améthyste). La boussole pointe derrière, à gauche, devant selon le regard (70, 10, puis
3 blocs). Le clic ouvre l'écran « Coffre secret » (un `ChestMenu` sur ce coffre, un ouvreur, zéro
après fermeture) ; le couvercle se lève avec ses bulles, reste ouvert, retombe. Coffre vidé : la
boussole s'efface ; rempli : elle revient ; zone refermée : coffre et entrée rebouchés, rien au sol,
plus de boussole. À la surface, les orientations nord et est.

### 2026-12-01 (suite) — Fallendor : le panneau et l'écran des strates de la V13

**Fait — 5, le panneau et l'écran des strates** (`feat/fallendor-strates`) :
- **Panneau des strates** (`StrataPanelBlock`, `BlockMinerPanel` de la V13) : le chevalet de trois
  blocs de haut, son modèle 3D et son animation (`StrataPanelRenderer`), posé par la grotte à chaque
  arrivée, en face de la borne RETOUR (contre la paroi ouest du tunnel dans la strate aquatique), le
  tableau vers l'arrivée. Incassable ; en créatif, il se pose tourné vers le joueur s'il a la place
  de ses trois cases, et part entier quand on casse l'une d'elles.
- **Écran des strates** (`StrataView`, `StrataScreens`, `client/fallendor/StrataScreen` ;
  `UIJobsMinerStrata` et `MinerStrataViewFactory` de la V13) : la coupe de la grotte aux bandes de
  la V13 (fermées sous cadenas, ouvertes cochées, « TU ES ICI »), la fiche de la strate cliquée
  (mur à casser, minerais et leur part, raretés des géodes, créatures, équipement recommandé et ce
  que l'on porte), et **DESCENDRE** vers une strate ouverte. Ouvert par le panneau et par une carte
  du contremaître.
- `Fallendor.VERSION` 4 : chaque grotte est recreusée une fois, pour y poser les panneaux.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : une grotte neuve a ses cinq panneaux (un par
arrivée, les trois cases, tournés vers l'est, leur bloc-entité), vus en 3D dans les cinq strates. Le
clic droit sur le panneau ouvre l'écran (strate du joueur : la plaine, « TU ES ICI ») ; avec trois
strates ouvertes, la toxique sans équipement (manque en rouge), la volcanique fermée (« Pioche des
dieux niv. 50 » obligatoire, PAS ENCORE OUVERTE), puis masque et quatre filtres : « Équipement prêt »
en vert. DESCENDRE ferme l'écran et pose le joueur à l'arrivée toxique (128, 81, 390). À la surface,
trois panneaux tournés vers le nord, l'est et l'ouest ; posé à la main face au sud, il se tourne vers
le nord ; sous un plafond trop bas, refusé ; casser son haut ou son bas en créatif l'enlève entier,
sans rien laisser tomber. La carte du contremaître ouvre l'écran (sans « TU ES ICI » hors de la
grotte).

### 2026-12-01 (suite) — la pioche des dieux aux vingt apparences de la V13

**Fait — 4, la pioche des dieux** (`feat/fallendor-pioche`) :
- Ses **vingt apparences** sont celles de la V13 (`ItemMinerGodPickaxe`, JobsReborn 1.111.1) : même
  palier (une tous les cinq niveaux, la `custom_model_data` déjà posée par `GodPickaxeItem`), l'icône
  dans les inventaires, le **modèle 3D** dans la main, au sol et dans un cadre (réglages d'affichage
  de Blockbench) ; la vingtième s'anime (`idle`, le cristal flottant et les étincelles) :
  `BedrockItemRenderer` prend désormais une animation et un clip, joués à l'heure de l'horloge.
- Son **nom** prend la couleur de l'apparence (`colors` de la V13) ; au niveau 100, sa description
  rappelle le geste du Toucher de soie (l'Efficacité et la Fortune sont déjà dans ses
  enchantements).

**Vérifié en CI** (capture) : les pioches des niveaux 1, 26, 46, 56, 71 et 100 en 3D sur des
mannequins et au sol, la 100 animée en main (deux images), la 56 en main, la 100 vue de face ; la
barre d'action montre neuf icônes de la V13. Les noms aux couleurs de la V13 (#89563E au niveau 1,
#75749B au 41, #4AEDD9 au 66, #446BFF au 100), la `custom_model_data` 0, 8, 13 et 19.
- La définition d'objet `palamod:god_pickaxe` est écrite par `tools/fallendor_assets.py` ;
  `tools/palamod_assets.py` n'en écrit plus que les noms (ses anciennes textures du PalaMod sont
  retirées).

### 2026-12-01 (suite) — Fallendor : le concasseur de la V13 et ses modules

**Fait — 3, le concasseur complet** (`feat/fallendor-concasseur`) :
- **Concasseur** (`GeodeCrusherBlockEntity`, la logique de `TileEntityMinerGeodeCrusher`) : une
  machine à écran, dix-neuf cases dans l'ordre de la V13 (trois géodes, le fuel, douze sorties, trois
  modules). Une géode toutes les 60 ticks tant qu'il y a une géode fermée, du fuel (un charbon mixte de
  paladium pour seize géodes) et la place dans les sorties ouvertes ; bruit de la V13 au début,
  l'enclume à la fin. Ses six cases ouvrent l'écran ; une géode, du fuel ou un module en main y vont
  directement (`HandFed`). Entonnoirs comme la V13 : géodes par le haut, fuel par les côtés, rien
  dehors. La roue tourne le temps du travail.
- **Modules** (`CrusherModule`, `CrusherModuleItem`) : production (durée divisée par 1,1), stockage
  (+9 sorties, les autres verrouillées vides sans lui), butin (+0,1 de bonus, `dohy:geode_bonus`,
  qui multiplie le butin à l'ouverture, l'arrondi tiré au sort comme dans la V13).
- **Écran** (`FallendorScreens.CRUSHER`) : la presse de la V13 sur la géode en cours (fissures),
  vitesse, bonus, géodes en attente, fuel restant, sorties verrouillées, modules en filigrane.
- **Recettes de la V13** : le concasseur (améthyste et titane compressés, le broyeur, deux pistons,
  le four en paladium), ses trois modules ; l'endium tellurique donne une **pépite** d'endium.
- Le concasseur ne broie plus en endium tellurique : retiré parce que la V13 ne le fait pas, et
  parce que c'était la meilleure source d'endium du jeu, sans limite (`BALANCE.md`, § 6
  sexquadragesies). Les géodes fermées le disent dans leur description (« Pré-ouvre-la dans un
  broyeur ou un concasseur »).

**Vérifié en CI** (capture `tmp/shots-fallendor`) : le concasseur posé par un joueur prend ses six
cases ; garni à la main, il prend les géodes fermées (pas la pré-ouverte), le charbon et un module de
chaque (pas un second de butin) ; avec les trois modules, 55 ticks par géode, douze sorties, bonus de
0,1. En 200 ticks : quatre légendaires pré-ouvertes avec leur bonus, le fuel de 16 à 12 ; sans module
de stockage, la case 7 est verrouillée et les pré-ouvertes s'empilent dans la première sortie. Une
légendaire à +10 % ouverte : deux trixiums, deux findiums, trois diamants. Casser la partie de devant
emporte les six cases et rend la machine, ses modules, son charbon et ses géodes. L'écran à vide
(sorties verrouillées, modules en filigrane), en marche (la presse fermée sur la géode fissurée) et
avec ses sorties.

### 2026-12-01 (suite) — Fallendor : les raretés des géodes et le broyeur de la V13

**Demande** : « Tout », puis « Sauf 11 12 13 » : les points 1 à 10 de la liste de ce qui manque à
Fallendor face à la V13, une PR par point, empilées après la #252.

**Fait — 1, les raretés** (`feat/fallendor-geodes`) : quatre géodes (commune, rare, épique,
légendaire, `GeodeRarity` aux couleurs de `MinerGeodeRarity`), tirées à la pose selon la strate ; la
géode cassée garde sa grotte (composant `dohy:geode_stratum`) ; le concasseur en tire 1, 1, 2 ou 3
endiums telluriques.

**Fait — 2, le broyeur** (`feat/fallendor-broyeur`) :
- **Broyeur de géodes** (`GeodeCrackerBlock`, `GeodeCrackerBlockEntity`, deux blocs de haut) : la
  logique de `TileEntityMinerGeodeCracker` — une case d'une géode fermée, le bouton « Resserrer »
  (`MachineMenu.Buttons`), 40 ticks, la géode ressort pré-ouverte (`GeodeItem.preopen`, composants
  gardés) ; la case est verrouillée pendant le broyage (`MachineMenu.SlotLocks`, nouveau) et le
  travail s'arrête si la géode n'y est plus. Sons de la V13 (le sien, puis l'enclume).
- **Écran** (`FallendorScreens.CRACKER`) : l'étau de la V13 (`vise.png`), ses quatre lignes d'état,
  les mâchoires qui se referment et tremblent, les fissures de la géode (les étapes de casse du jeu,
  dessinées après les objets : `Design.front`, nouveau, dans `MachineKitScreen`).
- **Modèle** (`GeodeCrackerRenderer`) : celui du jar, animation `on` depuis l'appui, `off` sinon.
- **Géodes pré-ouvertes** (quatre objets) : clic droit, le butin saute devant le joueur
  (`GeodeLoot` : cinq paliers par grotte, tirages et poids par rareté, un endium tellurique parfois) ;
  la description donne le butin possible. Le concasseur ne prend plus que les géodes fermées.
- Recette de la V13 (fer, piston, pierre) ; `check_assets.py` cherche l'entité d'une disposition
  d'interface dans toute la source du mod.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : les géodes des grottes à leurs raretés (toxique
10 communes, 5 rares, 2 épiques ; aquatique 7, 4, 3 ; volcanique 3, 5, 6), chacune à sa texture ; une
géode rare cassée à la strate volcanique tombe en géode rare de la grotte 5. Le broyeur posé par un
joueur se tourne vers lui, ses deux moitiés en place ; « Resserrer » le lance (son animation de la
V13 en marche), la case refuse le clic pendant le broyage, et la géode ressort pré-ouverte avec sa
rareté et sa grotte. L'écran montre ses quatre états (l'étau fermé et la géode fissurée pendant le
broyage). Une géode légendaire pré-ouverte ouverte en survie donne son butin (trois trixiums et un
diamant) et il en reste deux ; le concasseur refuse une géode pré-ouverte ; casser la tête d'un
broyeur emporte ses deux moitiés et rend un seul broyeur. Butin moyen sur 4 000 géodes : à la Pierre,
une commune donne 4 fers, 1,8 améthyste, 0,6 or et 0,6 titane, une légendaire 4,3 ors, 2 titanes,
1 diamant et 0,12 endium tellurique ; à la strate volcanique, une commune 2,7 paladiums, 0,9 findium,
0,4 paladium vert et 0,2 trixium, une légendaire 1,5 diamant, 1,5 paladium vert, 1,4 trixium et 0,12
endium tellurique.

### 2026-12-01 (suite) — Fallendor prend l'apparence de la V13

**Demande** : « voici le lien des mods jar pour continuer » (le dossier `.paladium\mods` de son
PC) : remplacer les textures provisoires de Fallendor par les vraies, et relever ce qui manque.

**Fait** (`feat/fallendor-landes`, grottes à la version 3) — tout vient de **JobsReborn 1.111.1**,
repris par `python3 -I tools/fallendor_assets.py --import <jar>` (le jar reste hors du dépôt) :
- **Icônes** de la V13 pour les quatorze objets ; le masque à gaz de DoHy prend celle du masque de
  la V13 (`tools/underground_assets.py` ne le dessine plus).
- **Géode de grotte** (`FallendorGeodeBlock`) : la boule de pierre moussue de la V13, **posée contre
  la roche** dans la case libre qui la touche (`Resource.attached`, `Fallendor.Spot`), au sol, sur
  une paroi ou au plafond, grande ou petite (3 sur 5 grandes), dans l'eau de la strate aquatique ;
  elle tombe si sa roche part. Ses deux modèles Bedrock fermés sont traduits en modèles de bloc
  (UV ramenées de 64 à 16, X en miroir, gonflement porté sur les bornes). Cassée, sa case reste
  libre ; une géode d'avant, dans la roche, rend sa roche.
- **Concasseur** (`GeodeCrusherBlock`, `GeodeCrusherBlockEntity`) : six cases comme dans la V13
  (principale au milieu, devant, derrière, et les trois du dessus, aux formes de ses six boîtes),
  face vers qui le pose ; une partie sans sa principale tombe, casser une partie casse la machine
  (l'objet une fois). Son modèle Bedrock est dessiné par `GeodeCrusherRenderer`, la roue tourne
  (`on`) le temps de son bruit ; son icône est rendue en logiciel depuis son modèle.
- **Objets en 3D** dans la main, au sol et dans un cadre (`BedrockItemRenderer`, type de modèle
  spécial `dohy:bedrock_item`) : cellule de refroidissement, filtre, masque à gaz, bouteille
  d'oxygène ; l'icône plate reste dans les inventaires.
- **Armures portées en 3D** (`BedrockHumanoid`, `FallendorClient`) : scaphandre, combinaison
  thermique (sans ses bouffées, animées dans la V13), masque à gaz. Les os humanoïdes du fichier
  passent aux pivots vanilla, les pieds suivent les jambes ; une pièce ne garde que ses os. Couche
  plate de secours recolorée aux teintes de la V13.
- **Ambiance** des strates pierre, toxique et volcanique (47 bruits, par leurs biomes) et bruit du
  concasseur (`assets/dohy/sounds.json`, nouveau).
- `Fallendor.VERSION` 3 : chaque grotte est recreusée une fois, pour poser les géodes de la V13.

**Vérifié en CI** (capture `tmp/shots-fallendor`) : géodes posées (pierre 6, toxique 13, aquatique
10 dans l'eau, volcanique 10 ; au sol et sur les parois), toutes tenues par leur roche ; une géode
cassée en survie donne sa géode et 28 XP, sa case reste de l'air, la strate repasse de 110 à 109
ressources. Concasseur : six parties posées dans les deux sens essayés ; une géode au clic sur une
partie du dessus donne un endium tellurique et fait tourner la roue ; casser la partie de devant
vide les six cases et rend un seul concasseur. Le concasseur se voit à sa taille, sa face aux trois
voyants vers qui le pose, la roue tournée quand il broie ; le scaphandre se voit en 3D sur le joueur,
les trois armures sur des mannequins (de face et de dos), la cellule, la bouteille, le filtre, le
masque et la géode en 3D en main et au sol.

**Au passage** : ces fichiers étaient déjà dans JobsReborn 1.92.0 (dossier « Modif », 27 novembre) ;
je ne les avais pas vus, d'où les textures recolorées de la première version.

### 2026-12-01 (suite) — de grandes cavernes à Fallendor

**Demande** : « Pour les grottes de Fallendor, peux-tu utiliser ou me dire comment pour avoir de
belles et grandes cavernes ? » → choix « Générateur amélioré » (cavernes 2 à 3 fois plus grandes,
creusées en 3D, automatiques pour chaque joueur, toujours praticables).

**Fait** (`feat/fallendor-landes`, grottes à la version 2) :
- `CaveShape` réécrit (géométrie seule, testable hors du jeu) : ellipses de 108 × 124 blocs sous un
  dôme d'une trentaine de blocs, sol ondulé à pente bornée (jamais plus d'un bloc d'une colonne à la
  voisine), grands piliers évasés, stalagmites, stalactites et colonnes, arche naturelle, niches au
  pied des parois, lacs dans les creux (niveau choisi par caverne : ~8 % du sol, 5 % de lave),
  allée de 9 blocs toujours libre et sèche (chaussée sur les lacs), tunnels de 5 × 5, plongée
  courte vers la strate aquatique (noyée à 15 blocs). Un parcours depuis l'allée (`Layer.survey`)
  rebouche ce qu'on n'atteint pas et les creux où l'on resterait coincé ; ressources et créatures
  n'apparaissent que là où l'on va. Formes mises en cache par emplacement (`CaveShape.of`).
- `CaveBlocks` (nouveau) : roche en couches, sols par zones et par plaques, lumières (celles du sol
  sous un tapis de mousse dans la Plaine et la Toxique), décor par strate (lianes à baies, racines,
  spores, lichen, améthystes, spéléothèmes pointus, coraux, kelp, cornichons, nylium, vignes
  pleureuses, nénuphars).
- `CaveBuilder` : 30 ms par tick au plus, chunk par chunk ; vide d'abord ce qui reste de la grotte
  de la version 1. Ressources en place : 120/110/100/90/80 ; jusqu'à 5 créatures.
- Une ressource cassée, ou l'entrée d'une zone secrète refermée, reprend **le bloc d'origine**
  (`CaveBlocks.original`, recalculé) ; le buisson d'XP parti, son sol remplace la mousse. Décor
  léger dans les tunnels.
- Les plantes suivent `#minecraft:supports_vegetation` (et `supports_azalea`) : en 26.2,
  `#minecraft:dirt` ne compte plus l'herbe ni la mousse, et la Plaine n'avait presque pas de plantes.

**Vérifié** : hors du jeu (`sh tools/check_caves.sh [n] [img DOSSIER]`, nouveau : `CaveShape` compilé
avec deux classes bouchons, chaque grotte creusée case par case et parcourue) sur 40 grottes,
aucune fuite d'eau ou de lave, aucune position piège (une seule composante en marche réversible),
toutes les arrivées et tous les murs atteints, pentes des tunnels d'au plus un bloc. En CI
(capture `tmp/shots-fallendor`) : grotte creusée en 223 à 304 ticks sur 424 chunks,
120/110/100/90/80 ressources posées ; un fer cassé donne 16 XP et sa case se rebouche, la roche
résiste, le mur de 5 × 5 résiste à la netherite et cède entièrement à la pioche des dieux niv. 14,
le gaz fait perdre ~11 PV sans masque et rien avec, cinq créatures arrivent.

### 2026-12-01 — les Grottes de Fallendor et les Landes remplacent la Mine

**Demandes** : « fais une refonte de la Mine, comme sur la nouvelle version de Paladium »
(« Remplacer, comme Paladium », créatures « comme Paladium ») ; « pour les textures reprends celles
de Paladium en les créditant sur le GitHub » ; « ajoute aussi les Landes » : « un monde overworld
basique avec Biomes O' Plenty (monde de farm en surface) avec des structures de spawner pour le
métier de chasseur ».

**Fait** (`feat/fallendor-landes`, sur `feat/spawn-village`) :
- `fallendor/` : une grotte par joueur (`dohy:fallendor`), cinq strates creusées par le code
  (`CaveShape`, `CaveBuilder`) ; seules les ressources se cassent et repoussent ailleurs (géodes,
  buissons d'XP) ; barème fixe d'XP de la V13 (aussi pour la pioche des dieux) ; murs de fin à la
  pioche des dieux niv. 5, 15, 30, 50 ; masque et filtres, scaphandre et oxygène, combinaison et
  cellules ; créatures à 10 XP de Mineur ; zones secrètes de 20 minutes ; géodes, concasseur,
  endium tellurique ; le menu du contremaître ; `/minage` mène à sa grotte.
- `mine/Landes` : l'overworld avec Biomes O' Plenty (TerraBlender), le calendrier de la Mine (zone
  neuve toutes les cinq heures), une plateforme au sec ; les minerais du jeu, de Create et de NTM
  NEXT et les salles à spawner y sont posés par des copies filtrées sur la dimension
  (`dohy:in_dimension`), le datapack de la Terre les retirant de tous les biomes de l'overworld.
  `/landes` (Héros).
- `mine/KeepOnDeath` (la mort sans perte, aux deux), `mine/LegacyMine` (l'ancienne Mine, vide,
  ramène au spawn), encyclopédie, objectifs « À vos marques », agenda et écrans (Landes).
- Textures : les minerais des grottes ont celles du PalaMod ; les objets de la V13 n'existent dans
  aucun des jars fournis : leurs textures sont celles du PalaMod recolorées (pile galactique,
  fragment d'endium, pierre d'invocateur, fiole, pierre de capture, armures de titane et de
  paladium vert, broyeur ; `tools/fallendor_assets.py`), crédits au README. Le jar de la V13, s'il
  arrive, donnera les vraies.

**Vérifié** (CI, capture `tmp/shots-fallendor` avec Biomes O' Plenty, TerraBlender et GlitchCore) :
grotte creusée en 98 à 123 ticks, 56/52/48/44/40 ressources, eau, lave et murs en place, arrivée
aquatique au sec ; en survie, un charbon cassé donne 9 XP de Mineur et sa case se rebouche, la
roche ne casse pas, le mur résiste à la netherite et cède à la pioche des dieux niv. 14 ; sans
masque, 12 PV perdus en 4 s, avec masque un filtre pris (294 s) et aucun ; quatre créatures autour
du joueur. Landes : « Initialized TerraBlender biomes for level stem dohy:landes », biomes de BoP
(field, maple woods, crag…), plateforme au premier essai, minerais du jeu et du PalaMod malgré le
datapack de la Terre ; salles à spawner : 67 sur 12 × 12 chunks à un essai par chunk, d'où une
chance sur trois.

### 2026-11-30 — le spawn devient le village de Gendry's Tavern

**Demande** : « Refais le spawn, voici le lien du nouveau spawn » (la carte *Gendry's Tavern –
Medieval Village*, TryzzMC, CurseForge 1378520). Plan et captures montrés avant de toucher au
serveur.

- **La carte reste hors du dépôt et du jar** (« All Rights Reserved ») : le serveur la pose dans
  son monde, sous `dohy_spawn_map/` (ses `region/` et `entities/`). Avec elle, le spawn est le
  village ; sans elle, l'ancien dessin reste. La CI la télécharge à chaque passage pour les
  captures, sans jamais la pousser.
- **L'île** (`SpawnVillage`) : un disque d'environ 140 blocs autour du village, le dessous en dôme,
  le sol vers y 200–205 ; les tronçons de la carte (1.21.11) sont mis à jour par le jeu
  (`DataFixTypes`) et posés un par tick, du centre vers le bord ; la roche pleine que rien ne
  montre n'est pas posée, sauf sous la place et le ponton (où l'on taille). Coffres vidés,
  générateurs, blocs de commande et portails en pierre, feu et barrières retirés, lave en magma,
  fuites bouchées, sable sans appui en grès, actions au clic des textes retirées ; seuls les
  tableaux passent, figés. 875 000 blocs posés en une trentaine de secondes.
- **La place du marché** (`SpawnBuilder.village`), de niveau sur le pré au sud-est de la taverne :
  la halle des box (six box devant leurs pans de laine, les deux tableaux au fond), l'hôtesse et
  le gardien des donjons à l'entrée, l'autel et la fonderie à l'ouest de l'allée, le Grand cristal
  à l'est, six étals rayés (commerce, carrière), l'arrivée et ses quatre guichetiers, la planque du
  receleur sous le pavé, trois escaliers vers le village, un ponton vers la carte du monde posée
  dans le vide au sud. Noël s'y pose en décembre (sapin, Père Noël, guirlandes, neige sur le pré).
- **Règles** : le décor du village ne s'ouvre ni ne se change (conteneurs, pupitres, pots,
  panneaux, lits ; seaux, briquet, poudre d'os, outils ; tableaux et cadres ; champs) ; portes,
  trappes, portillons, boutons, leviers, cloches et établis s'utilisent.
- **Reconstruire sous les pieds de personne** : ceux qui sont au spawn en sont sortis le temps des
  travaux et y reviennent ; un joueur reconnecté dans un spawn d'une autre version le fait refaire.
- Biome du spawn : humidité 0,4 (l'herbe des plaines). Tableaux du profil : « 3 jours ».

**Vérifié** (client de CI, carte téléchargée, carte de la Terre posée) : construction sans erreur
(272 tronçons, 14 guichetiers, 52 enseignes, aucun PNJ mal posé) ; vues de l'arrivée, de haut, de
la halle, des box, des tableaux, des étals, de l'autel, de la fonderie, du cristal, de la planque,
du ponton, de la carte du monde, de la taverne, des escaliers, de l'île de loin ; Noël forcé au
5 décembre : sapin, Père Noël, guirlandes, 4 900 couches de neige.

### 2026-11-29 — les menus épurés et plus lisibles

**Demande** : « épure et facilite la lecture des menus, que ce soit compréhensible ». Montré sur
deux pages (Contrats et Accueil, avant/après) avant d'être appliqué partout (« Ok continue »).

- **Le kit** : les petites étiquettes (cases du haut, intertitres de la barre latérale, compteurs,
  pastilles, légendes des barres, échelles des courbes) passent de la police pixel — un pixel par
  texel, sept pixels de haut en 1080p — à une légende Montserrat Bold en capitales (`Ui.CAPTION`,
  `font/caption.json`) ; le texte secondaire est éclairci (#9B9EA5) ; les pastilles qui ne
  réclament rien (x2, 0/3, 7 J, NOUVEAU, +7 ELO…) deviennent neutres, le rouge reste à ce qui
  attend le joueur, le jaune à PRET ; un montant se lit comme une valeur à droite ; plus de
  « PREMIER RELEVE » sur les courbes à un seul point.
- **Les montants courts** perdent leurs zéros inutiles (9k, 1.5M, 110k), HUD et chat compris.
- **Les pluriels** s'accordent dans les menus (`util.Plural`) : « 2 charges », plus « charge(s) ».
- **Page par page** : Contrats, Accueil, Vendre, Banque, Boutique, Kits, Pass, Succès, Autel,
  Musée, Collections, Améliorations, Nation et ses onglets, Entreprises, Diplomatie… ; Commerce
  (acheter), Familier et la fondation d'une nation prennent aussi les légendes nettes. Détail :
  `docs/INTERFACES.md`, « La lisibilité des menus ». Les machines gardent la police pixel de
  leurs intertitres ; le clicker, la roulette des caisses et le calendrier de fidélité gardent
  leur style.

**Vérifié** : compilation CI ; en jeu (client de CI, 1080p) : tour des 26 pages avant/après, puis
les pages retouchées et les huit onglets de la nation. Légendes lisibles et à leur place, rien ne
déborde ; pastilles neutres (NOUVEAU de l'encyclopédie, 0/3 des améliorations, X2 de la boutique,
-26 % de l'hôtel des ventes, CHOISI de l'autel, ELO des events) ; PRET jaune sur le kit prêt
(« Revient tous les 24 h ») ; ventes en liste avec le total à droite et « bonus compris » ; banque
en $, plus de pastille « 0 » rouge sur l'assurance ; « 0 claim », « 3 morts sans penalite »,
« 0 / 6 pieces ».

### 2026-11-29 — les caisses d'armes au marché international

**Demande** : « ajoute la vente des caisses d'armes de l'entreprise au marché international qui
fluctue ».

- Les caisses d'armes sont cotées au marché international, hors boutique, au bout de la liste :
  base 500 $ (le gros), référence 400 caisses, et les nations rivales en achètent et en vendent
  par lots comme le reste (dépêches, courbe, indice, rapport d'absence) : le cours fluctue.
- Un clic sur leur carte vend tout : les caisses scellées portées, puis les stocks des
  entreprises (la carte des caisses dans les stocks mène au marché). Argent sale, au journal et
  aux comptes du jour ; propre si les armes sont légales dans les lois de la nation. Le marché ne
  vend pas de caisses ; elles ne sont pas dans les lots de récompense.
- Description : `ORGANISATIONS.md` (« Les caisses au marché international ») et `FACTION.md` ;
  chiffres : `BALANCE.md` § 6 quinquadragesies ; fiche « Marché mondial ».

**Vérifié** : compilation CI ; en jeu (client de CI) : 26 ressources cotées, la caisse au bout ;
10 caisses portées et 50 en stock, cours +0 %, 425 $ la caisse, devis 24 436 $ ; la vente prend
tout (inventaire puis stocks), paie exactement le devis en argent sale (au journal), le cours
tombe à -8 % ; revendre sans caisse et acheter sont refusés ; armes rendues légales, 5 caisses
paient 1 948 $ propres sur le compte ; le lot d'une nation (« Valkyr achète 135 caisses ») fait
monter le cours à +12 % et paraît dans les dépêches ; aucune caisse dans 50 lots de récompense.
Capture de la carte « Caisses d'armes » du marché, sale puis propre.

### 2026-11-29 — la dynamite de PalaMod sans palier

**Demande** : « enlève la restriction de palier uniquement sur la dynamite du palamod ».

- La dynamite simple (`palamod:dynamite`) se lance sans palier, sans nation ni technologie : elle
  sort des verrous de l'arbre (`DefenseGate`), et le palier 1 de la branche Pillage ne débloque
  plus que la cagoule. La ninja dynamite (palier 3) et la big dynamite (palier 7) gardent leurs
  verrous, comme tout le reste. Le compteur des lancers (`use:dynamite`, pour les succès et la
  quête du palier 2) ne change pas. Fiche « Le pillage » et `FACTION.md` à jour.

**Vérifié** : compilation CI ; en jeu (client de CI), un joueur sans nation : la dynamite part
(une de moins en main, une dynamite lancée), la ninja et la big sont refusées (« Il te faut une
nation et ses technologies »), rien n'est consommé.

### 2026-11-29 — la Fortune du marteau sur les minerais de PalaMod

**Demande** : « Corrige le modificateur fortune sur le hammer qui ne fonctionne pas ».

- **La cause** : les minerais de PalaMod (paladium, titane, améthyste, findium, trixium) se
  lâchent eux-mêmes, et la Fortune vanilla — celle que le grinder pose sur le marteau — ne
  multiplie pas un bloc qui se lâche lui-même. Elle n'y faisait rien, avec ou sans fusion, alors
  que le succès « minerai dupliqué » se comptait.
- **La correction** (`SmelteryEvents`) : sur ces minerais, le marteau applique la formule des
  minerais du vanilla (×1,33 en moyenne en Fortune I, ×1,75 en II, ×2,2 en III), au niveau le plus
  haut de l'enchantement et du modificateur ; avec la fusion, autant de lingots. Sans fusion,
  seulement sur un minerai naturel (un minerai posé qui en rendrait plusieurs serait une boucle) ;
  rien avec le Toucher de soie. Le charbon, le diamant, le fer brut gardent la Fortune de leur table.
  Description : `PALAMOD.md` (les marteaux).

**Vérifié** : compilation CI ; en jeu (client de CI), 400 casses par cas : marteau à fusion et
Fortune III sur du minerai de paladium, 2,16 lingots par bloc (2,24 sur un minerai posé, permis
avec la fusion) ; Fortune III par le seul modificateur, sans fusion, 2,25 minerais, et 1,00 sur un
minerai posé ; Fortune I 1,35, Fortune II 1,76 ; minerai de fer à fusion et Fortune III, 2,16
lingots (la Fortune de sa table, pas de double bonus) ; marteau en améthyste en Fortune III de la
table sur du titane, 2,22 ; Toucher de soie, marteau sans Fortune et pioche en diamant en
Fortune III, 1,00.

### 2026-11-29 — les contrats d'exploration sur la carte de la Terre

**Demande** : « 2, 4 » (suite) : les contrats d'exploration, après les quêtes de métier.

- **Trois destinations par jour** sur la carte de la Terre, à l'heure des contrats : une proche
  (150 à 1 000 blocs), une lointaine (1 000 à 3 000) et une expédition (3 000 à 8 000), tirées
  autour du joueur parmi 1 192 lieux réels — les capitales et les villes de rang 0 à 4 de Natural
  Earth (domaine public) et 54 sites choisis (`tools/exploration_places.py`,
  `data/exploration.json`). Un lieu que la grille met en mer glisse sur la terre la plus proche.
- **Y aller paie** selon la distance (2,5 $ par bloc, 1 500 au moins), avec le bonus du niveau
  global et des maîtrises comme un contrat, 50 % de plus pour une première visite, et 5 à 15 XP
  globale. Une destination se change une fois par jour (clic droit).
- **Le carnet de voyage** : tout lieu passé à 48 blocs y entre ; primes à 10, 25, 50, 100, 200 et
  400 lieux.
- **Dans l'atlas**, les destinations sont des points de passage envoyés par le serveur (minicarte,
  grande carte, écran, visibles de toute distance) ; **dans la page Contrats**, les sections
  EXPLORATION et CARNET DE VOYAGE ; la pastille des contrats compte les destinations. Description :
  `CONTENU_DOHY.md` (« Les contrats d'exploration »), chiffres : `BALANCE.md` § 6
  quaterquadragesies, écrans : `INTERFACES.md`.

**Vérifié** : compilation CI, contrôles locaux ; en jeu (client de CI, grille Earth24k sur un monde
plat) : 1 192 lieux posés, aucun hors des terres ; tirage à la connexion, puis depuis Paris (grotte
de Lascaux à 550 blocs, Riga à 2 714, Arusha à 7 387), pas de second tirage le même jour ; Paris au
carnet dès l'arrivée ; chaque destination atteinte paie ce que la page annonçait (2 250, 27 702 et
4 883 $, première visite comprise) et son XP globale (5, 15, 10) ; le changement (Riga devient
Constantine) puis ses refus (une deuxième fois, une destination atteinte, un indice faux) ; à 110
blocs, le repère descend sur le sol ; « destinations du jour atteintes » après la troisième ; le
palier de 10 lieux paie 20 000 $, une fois ; le lendemain, trois destinations jamais visitées.
Captures : page Contrats (au tirage, après le changement, tout atteint, le lendemain), atlas (de
près et le monde), repères à l'écran (7 km, puis 114 m), notifications.

**Non vérifié** : sur la vraie carte Earth40k du serveur (relief, côtes : un lieu que la carte
dessine en mer et la grille sur terre reste atteignable en bateau), le changement de jour à
l'horloge réelle.

### 2026-11-29 — les quêtes du jour et les jetons de métier

**Demande** : « Que faire d'autre ? » puis « 2, 4 » : les quêtes et les jetons de métier, puis les
contrats d'exploration (PR suivante).

- **Tout vient des jars**, le wiki n'en parlant plus : PalaJobs 8.0.0 pour les règles, PalaMod
  10.3.0 pour les 54 quêtes et les objets des jetons, relevés au bytecode
  (`tools/extract_job_quests.py`, `tools/data/palajobs_quests_raw.json`) et traduits par
  `tools/palajobs_quests.py --build` (`data/job_quests.json`).
- **Trois quêtes par jour en tout** (pas par métier, comme je l'avais d'abord annoncé : c'est la
  règle du jar), tirées parmi 53 (le lance-potion n'est pas dans DoHy). Elles se comptent comme
  les contrats (minage, créatures, pêche, fonte) ou par leurs propres gestes (fabriquer, nourrir,
  bêcher, poudre d'os, manger, arc, baies d'XP, dynamites) ; celles à donner se donnent d'un clic.
- **L'assiduité** : +1 % d'XP de métier par jour complet, 3 % au plus, divisée par deux un jour
  manqué. **Les jetons** : aux niveaux 10, 20, 30, 40, 50 puis tous les cinq, une rareté tirée
  (70/25/5) et trois récompenses au choix ; ceux des niveaux déjà passés arrivent une fois.
- **Dans la page Métiers** : les quêtes et l'assiduité en tête, les jetons du métier affiché ;
  la barre latérale compte les jetons pas encore pris. Description : `PALAMOD.md` § 56,
  chiffres : `BALANCE.md` § 6 tresquadragesies, écrans : `INTERFACES.md`.

**Vérifié** : compilation CI, contrôles locaux ; captures de la page Métiers (quêtes en cours, à
donner, faites ; assiduité ; jetons fermés, ouverts, aucun) et des messages. Côté serveur : 53
quêtes chargées, trois tirées à la connexion ; les jetons à la montée (mineur 55 : six jetons) et
ceux des niveaux déjà passés, une seule fois ; donner prend 256 graines sur 300 et finit la quête
(+178 XP de fermier), refus d'une quête faite et d'un indice périmé ; un jeton ouvert tire sa
rareté (sur 800 tirages : 69 % commun, 25 % rare, 5 % épique) et trois récompenses, le choix donne la
récompense (dix lingots d'améthyste) et use le jeton ; les trois quêtes faites donnent +1 %
(bonus 0,01) ; nourrir une vache, fabriquer du papier (trois par fournée) et cuire du fer comptent
(l'or non) ; le lendemain d'une journée incomplète, l'assiduité passe de 2 à 1, et de 0,5 à 0.

**Non vérifié en jeu** : bêcher et la poudre d'os (des gestes du client, non simulés), les vraies
prises de pêche, une semaine d'assiduité à l'horloge réelle.

### 2026-11-28 — la Fonderie ancestrale

**Demande** : la dernière des quatre (« PalaLoyalty, finition botaniste, Yggdrasil + Fonderie »).

- **Le jar PalaFoundry 1.5.0** donne la forge (modèle, texture), l'écran (fond, boutons, bannière),
  la cinématique d'ouverture, la musique et les sons, le minutage du rituel et les règles du
  service, mais aucune recette : les douze recettes sont dessinées pour DoHy (`data/foundry.json`),
  trois par voie, chacune ouverte par une maîtrise d'Yggdrasil (paliers 2, 4 et 5). Rien de ce qui
  existait n'est verrouillé : la Fonderie ajoute des versions enchantées au-delà des limites.
- **La forge** fait cinq blocs de large, trois de profondeur, deux de haut : vingt-deux blocs
  porteurs tiennent sa forme et partent avec elle ; elle refuse de se poser sans la place.
- **Au spawn** (version 13) : une cour de pierre noire sur le parvis ouest, la forge face à
  l'allée, hauts fourneaux allumés, chaudrons de lave, enclumes, deux panneaux.
- **L'écran** remplit la fenêtre comme dans le jar (trois pixels par unité en 1920 × 1080) ; les
  refus arrivent en notification, un titre court et son détail. L'objet est donné tout de suite,
  l'annonce part à la fin du rituel pour tout le serveur. L'arbre des maîtrises dit ce que chaque
  nœud ouvre à la Fonderie. Description : `PALAMOD.md` § 55, chiffres : `BALANCE.md` § 6
  duoquadragesies, écrans : `INTERFACES.md`.

**Vérifié** : compilation CI, contrôles locaux ; captures au spawn (la cour, la forge de face, de
côté, de dessus, de dos, de nuit), de l'écran (cinématique, carrousel, maîtrise acquise et
manquante, survol d'un ingrédient, quantités qui manquent, glissement d'une recette à l'autre :
un seul nom à la fois), du rituel (vol des ingrédients, charge, implosion, éclat, or, révélation
et son infobulle, retour au carrousel), des refus en notification, de l'arbre des maîtrises (le
nœud nomme sa recette). Côté serveur : 12 recettes chargées ; la forge du spawn tournée vers
l'est avec ses 22 blocs ; forger prend les ingrédients et donne l'objet avec ses enchantements,
son nom, ses lignes et sa marque ; une pioche déjà forgée n'est pas reprise comme ingrédient ;
une seconde forge est refusée pendant le rituel, comme les ressources et la maîtrise
manquantes ; l'annonce arrive dans le chat ; casser un bloc porteur retire la forge entière ; la
place manque contre la forge du spawn, pas sur le pont.

**Non vérifié en jeu** : les sons et la musique (pas de carte son sur la machine de capture) ; à
plusieurs joueurs (la forge occupée par un autre) ; le survol de l'annonce dans le chat.

### 2026-11-28 — Yggdrasil : l'Atelier des maîtrises et le Grand cristal

**Demande** : la troisième des quatre (« PalaLoyalty, finition botaniste, Yggdrasil + Fonderie »).

- **Le jar Yggdrasil 1.11.0** donne le moteur (arbre en gemmes, réinitialisation, cristal qui
  s'éveille) et ses images, modèles et sons, mais pas d'arbre : celui-ci est dessiné pour DoHy
  (`data/yggdrasil.json`), quatre voies de sept maîtrises, une par métier, 280 gemmes en tout.
- **Les gemmes** viennent de la progression déjà faite (niveaux de métier, paliers de donjon
  conquis, gardiens vaincus), comptées à la connexion puis toutes les cinq secondes, et de la
  pluie du cristal. Les bonus s'ajoutent à ceux qui existaient (`JobApi.grant`,
  `ContractApi.rewardFor`, `SpawnDaily.amount`, `BotanistLab`) ; rien n'est verrouillé.
- **Au spawn** (version 12) : le Grand cristal en face de l'autel, deux Ateliers des maîtrises ;
  on ne débloque qu'à l'atelier, `/maitrises` et l'agenda de l'accueil montrent l'arbre en lecture
  seule. Le cristal se charge des gemmes dépensées pour la première fois et des joueurs connectés,
  entre en surcharge, s'éveille vingt minutes (Floraison, Souffle des métiers, Pluie d'arcanium),
  se repose ; son HUD, ses annonces, sa carte d'accueil. Description : `PALAMOD.md` § 54, chiffres :
  `BALANCE.md` § 6 unquadragesies, écrans : `INTERFACES.md`.

**Vérifié** : compilation CI, contrôles locaux ; captures au spawn (le cristal, ses chaînes et ses
ancres sur le parvis, les deux ateliers, un atelier de près puis au travail), de l'arbre (vue
d'ensemble, nœud choisi, bouton maintenu et sa jauge, sept maîtrises acquises de près, bulle,
prérequis manquants, fiche du cœur, confirmation de la réinitialisation, lecture seule), du HUD
(charge, surcharge, éveil, repos) et de l'accueil. Côté serveur : 147 niveaux de métier donnent 29
gemmes ; sept déblocages, un refus faute de parent, un refus en lecture seule ; la réinitialisation
rend 65 gemmes et ne recharge le cristal que des 4 gemmes jamais dépensées ; plein (65 / 50), le
cristal passe en surcharge puis s'éveille ; Souffle des métiers : 1 000 XP de Mineur en donnent
1 845 (+23 % de maîtrises, ×1,5) ; Floraison : pousse 2,1 au lieu de 1,05 et +3 points de
mutation ; Pluie : +5 gemmes.

**Non vérifié en jeu** : les sons de l'atelier (pas de carte son sur la machine de capture) ; à
plusieurs joueurs (l'atelier occupé, la cible du cristal qui grandit).

### 2026-11-28 — la Mine sans créatures

**Demande** : « corrige l'apparition des mobs dans la Mine », précisée en « désactive l'apparition
des mobs ».

- `MineService.onJoin` refuse désormais toute créature à la Mine : les monstres (comme avant) et
  toute créature de spawner, bêtes des salles comprises ; celles déjà nées dans la zone en cours
  sont retirées à leur chargement. Les salles à spawner restent, pour le marteau des cavernes et
  l'XP de Chasseur d'un spawner cassé. Restent admis ce que le joueur amène ou fait naître (son
  familier, un œuf de bête).
- **Un défaut trouvé en chemin** : une pierre de capture relâchée là où sa créature est refusée
  (un monstre à la Mine) se vidait pour rien ; elle garde désormais sa créature, avec un message.
  Voir `docs/CONTENU_DOHY.md`, « Les règles » de la Mine.

**Vérifié** : compilation CI ; capture à la Mine — 116 salles comptées sur 29 × 29 chunks autour de
l'arrivée, une salle de chacune des treize créatures visitée deux cents ticks : aucune créature
dedans, et les spawners essaient bien (26 naissances refusées en tout, au moins une par créature,
bêtes comprises).

**Non vérifié en jeu** : la pierre de capture refusée (aucune créature capturée sur la machine de
capture).

### 2026-11-28 — le Botaniste, finitions : outils en 3D, aperçu du codex, machines à la pioche

**Demande** : la deuxième des quatre (« PalaLoyalty, finition botaniste, Yggdrasil + Fonderie »).

- **Les outils en 3D** : l'arrosoir, la guitare et le filet avec leurs modèles de JobsReborn, en
  main, au sol et dans un cadre (un modèle spécial de l'objet) ; l'icône plate reste dans les
  inventaires. Leur geste voyage avec l'objet et joue son animation : l'arrosoir verse (l'eau qui
  coule, animée) et se remplit, la guitare joue, le filet attrape ; le filet gigote et ne montre
  son nibbler que s'il en porte. Plus de « redescente » de l'objet en main à chaque usage.
- **Les sons du jar** : l'arrosoir qui verse, les treize notes de la guitare.
- **Le codex** : la plante découverte en 3D dans son pot, à la variante choisie, qui tourne.
- **Un défaut trouvé en chemin** : le scanner, la centrifugeuse, la réserve et le centre de
  contrôle n'étaient pas dans `mineable/pickaxe` et ne tombaient pas en survie ; ajoutés, et
  vérifiés par le générateur. Description : `PALAMOD.md` § 53.

**Vérifié** : compilation CI, contrôles locaux ; captures des trois outils en main à la première
personne (au repos, l'arrosoir qui verse avec son eau puis qui se remplit, la guitare qui joue, le
filet vide, plein avec son nibbler, qui attrape), vus de face à la troisième personne, posés au
sol et dans des cadres ; du codex (quatre plantes découvertes, une par variante, et une inconnue
en silhouette) ; un scanner et une centrifugeuse cassés à la pioche en survie rendent chacun leur
objet.

**Non vérifié en jeu** : les sons (pas de carte son sur la machine de capture).

### 2026-11-28 — PalaLoyalty : le calendrier de fidélité et le Gashapon

**Demande** : « PalaLoyalty, finition botaniste, Yggdrasil + Fonderie », dans cet ordre, une PR
chacun. Ici, PalaLoyalty.

- **Le jar PalaLoyalty 1.7.0** (au bytecode) : le calendrier de sept jours (`DailyRewardManager`)
  et son écran, le Gashapon et la pièce dorée ; les kits du jar ne sont pas repris (le mod a les
  siens).
- **Le calendrier** : un jour de plus à la première connexion de chaque nouveau jour (5 h), sans
  remise à zéro pour un jour manqué ; quatorze jours pour tout réclamer ; un nouveau cycle le
  lendemain d'un cycle fini. L'écran s'ouvre à la connexion quand un jour attend (pas par-dessus
  un coffre : un rappel dans le chat), `/fidelite`, la carte « Fidélité » de l'accueil.
- **L'écran** : les rubans, le cadenas et le motif du jar, la progression en sept segments, six
  cartes et la grande carte du septième jour, le compte à rebours (`%dh:%02dmin`).
- **Le Gashapon** : modèle, cinq animations, texture animée (31 images) et sons du jar (passés en
  mono), musique d'attente en boucle ; une pièce dorée, un tirage au poids parmi douze gains de
  quatre raretés, donné tout de suite et annoncé à la fin du tour, « JACKPOT ! » et une annonce à
  tous pour un légendaire. Il se fabrique et se casse à la pioche.
- **Chiffres** : ~0,19 M la semaine, dont quatre pièces (~35 k chacune en espérance) —
  `BALANCE.md` § 6 quadragesies ; description : `PALAMOD.md` § 52.

**Vérifié** : compilation CI, contrôles locaux ; captures du Gashapon posé (face, trois quarts,
dos), d'un vrai tour en survie (une pièce prise sur trois, « [Gashapon] Commune : 5 000 $ »), des
deux refus dans la barre d'action, des quatre ouvertures (boules verte, bleue, violette, et dorée
avec les lettres JACKPOT) et du titre « JACKPOT ! » avec « Cle Saharia » ; du calendrier dans ses
états (jour III ouvert, survol et bulle, jour III récupéré qui s'illumine puis passe au gris,
septième jour à récupérer, tout récupéré, hors délai) ; de la carte « Fidélité » de l'accueil (six
cartes en deux rangées de trois) ; de l'écran qui s'ouvre de lui-même trois secondes après la
connexion.

**Non vérifié en jeu** : les sons (la machine de capture n'a pas de carte son) ; une vraie
connexion (l'attente de la connexion est posée à la main).

### 2026-11-28 — l'Aventurier de JobsReborn : terminer et conquérir les paliers

**Demande** : « continue », puis, au choix proposé (Mineur, finitions du Botaniste, Aventurier),
l'Aventurier de JobsReborn.

- **Le module du jar** (dix classes, au bytecode) : deux XP de fin de palier de donjon,
  « Terminer » à chaque palier réussi, « Conquérir » à la première victoire d'un palier.
- **Pas de métier Aventurier** : les deux XP vont au métier du donjon (Talikus au Fermier,
  Nimbria au Mineur, Vitalys au Chasseur, Manelios à l'Alchimiste), qui en recevait déjà une.
- **Terminer** : l'XP des donjons, plus 10 % en note A et 25 % en S (une note médiocre ne retire
  rien).
- **Conquérir** : la première victoire d'un palier, tous modes confondus, rapporte son XP une
  seconde fois ; titre « Palier 12 conquis ! », message dans le chat, un seul versement.
- **Où le voir** : « CONQUIS 12 / 100 » et l'XP de chaque palier sur l'écran des paliers, les
  lignes « Donjon … réussi » et « Palier … conquis » de l'onglet XP des métiers, la fiche « Les
  donjons ». Chiffres : `PALAMOD.md` § 51, `BALANCE.md` § 6 novotrigesies.

**Vérifié** : compilation CI, contrôles locaux ; captures d'un palier 13 de Talikus réussi pour
la première fois (« Sac livré : 6 piles. +1400 XP de Fermier. », « Note S : +25 % d'XP de
métier. », « Palier 13 conquis, première victoire : +1120 XP de Fermier en plus. »), puis rejoué
(réussi, plus conquis), et de l'écran des paliers avant et après (« CONQUIS 12 / 100 », puis 13).

**Non vérifié en jeu** : le titre « Palier 13 conquis ! » (la capture tombe pendant le retour au
spawn).

### 2026-11-28 — le laboratoire du botaniste, lot 2c : centrifugeuse, réserve, centre de contrôle

**Demande** : « continue botaniste », la fin du laboratoire de JobsReborn.

- **Centrifugeuse** (deux blocs de haut, le modèle de JobsReborn, ses sept animations et ses
  sons) : une graine de mutation au centre, jusqu'à six objets de centrifugation autour, chacun
  ajoute sa chance (de 1 % la redstone à 20 % l'endium organique) ; « CENTRIFUGER », dix
  secondes. Réussite : une mutation inconnue, que le scanner change en une plante au niveau du
  joueur ; échec : la graine rendue ou un déchet de mutation. À 100 %, la graine est boostée.
- **Réserve de graines** (deux sur deux) : dix graines par plante, la même réserve depuis
  n'importe quel bloc ; la première graine rangée d'une plante rapporte de l'XP de Fermier.
- **Centre de contrôle** (deux sur deux, ses animations d'alerte et de construction) : un module
  par climat suit les pots du joueur où qu'ils soient (stade, besoin, avancement), avec un boost par
  jour (pousse × 1,5, +2 % de mutations, 30 minutes) et trois améliorations de pousse (+10 %
  chacune, construites en temps réel).
- Le scanner de Genis et la centrifugeuse partagent `TallMachineBlock`, la réserve et le centre
  `WideMachineBlock`.
- **Fermier** : réserve et centre au niveau 10, centrifugeuse au 25, en récompense avec rattrapage.
  Chiffres : `PALAMOD.md` § 50, `BALANCE.md` § 6 octotrigesies ; la fiche « Le botaniste » de
  l'encyclopédie a ses trois sections de plus.

**Vérifié** : captures des trois machines posées (face au sud, face à l'est, de dos), de la
centrifugeuse (écran vide, prête, bulle des objets acceptés, en cours, échec et déchet, graine
boostée à 100 %, réussite boostée, onglet BOOST ; dans le monde, la centrifugation, la fin, la
graine boostée et sa fin mutée), de la réserve (vide, remplie avec l'XP des premières graines,
bulles d'une case), du centre de contrôle (les trois modules, une liste de pots avec besoins,
fleurs, mutation, fanée ; le boost en cours, l'amélioration en construction ; dans le monde,
l'alerte et la construction).

**Non vérifié en jeu** : les sons (le client de la CI joue sans son).

### 2026-11-28 — le laboratoire du botaniste, lot 2b : mutations, scanner, codex, nibblers

**Demande** : suite du Botaniste de JobsReborn (« les deux » : l'épuration des écrans, puis ce
lot ; « continue botaniste » après la panne du serveur).

- **Douze plantes de plus**, aux identifiants de JobsReborn : quinze en tout, cinq par climat, sur
  quatre raretés (commune, rare, épique, légendaire), chacune avec ses durées, récoltes, besoins
  et sa fiche (famille, variété, rôle).
- **Mutation à la floraison** : une plante peut muter vers une plante plus rare de son climat
  (8 %, 5 %, 3 % par floraison), si son maître a le niveau de Fermier de la plante cible. Récoltée,
  la fleur mutée rend une **mutation inconnue** et la plante disparaît.
- **Scanner de Genis** (deux blocs, le modèle de JobsReborn et ses quatre animations) : une
  mutation inconnue ou une graine absente du codex, du charbon, « LANCER LE SCAN » ; 15 s pour une
  plante connue, 45 s pour une découverte, qui l'ajoute au **codex** et rapporte son XP de
  découverte. Écran au style des machines du kit, notification à la découverte.
- **Codex** (bouton du scanner) : les quinze plantes par rareté, celles à découvrir en
  silhouette, la fiche de la plante choisie, ses quatre variantes et ses parents. Le codex se
  garde sur le joueur, mort comprise.
- **Nibblers** (modèle, animations et sons de JobsReborn) : un besoin des plantes rares et
  au-delà ; ils apparaissent près du pot, se figent en criant quand on approche, puis fuient.
  **Filet** (huit places) : on les attrape, puis on les relâche sur la plante.
- **Fermier** : scanner au niveau 10, filet et graines rares au 25, épiques au 45, légendaires au
  70 ; scanner et filet en récompense, rattrapage à la connexion. Chiffres : `PALAMOD.md` § 49,
  `BALANCE.md` § 6 septtrigesies ; fiche « Le botaniste » dans l'encyclopédie.

**Vérifié** : captures des quinze plantes en fleur (dont des fleurs mutées), d'une plante à ses
quatre états, de l'étiquette d'un pot, d'un besoin de nibblers (les nibblers autour du pot, leur
panique, l'attrape au filet, la relâche qui remplit le besoin), du scanner dans le monde (sans
charbon, en attente, en scan, terminé), de son écran (prêt, en scan, résultat et notification,
graine déjà connue), du codex (une plante connue, une inconnue, une légendaire sur une autre
variante) et d'une récolte mutée.

**Non vérifié en jeu** : les sons (le client de la CI joue sans son).

### 2026-11-28 — les notifications du jeu au style du kit

**Demande** : finir l'épuration des écrans (avec le Botaniste, lot 2b, ensuite).

- **`KitToasts`** et six crochets (`mixin/*ToastMixin`, client seulement) : progrès et défis,
  recettes, tutoriel, messages du système, amis et musique prennent la carte des notifications du
  kit. Le jeu garde tout le reste (place, glissement, pile, durée, son). `INTERFACES.md`,
  « L'épuration des écrans ».

**Vérifié** : captures d'un progrès, d'un objectif, d'un défi, d'une recette, du tutoriel (barre à
45 %), d'une sauvegarde, d'un échec de chargement, d'un ami (avec et sans visage), d'une pile de
trois, et par-dessus l'inventaire ; aucun crochet en échec au journal. La musique n'a pas pu être
capturée (le client de la CI joue sans son) : son crochet s'applique au démarrage, son dessin
passe par le même chemin que les autres.

### 2026-11-28 — métier à tisser et table de cartographie au style du kit

**Demande** : finir l'épuration des écrans (avec le Botaniste, lot 2b, ensuite).

- **`KitStations`** gagne le métier à tisser (grille des motifs, aperçu de la bannière, croix sur
  une bannière pleine) et la table de cartographie (aperçu de la carte du jeu, croix sur la
  flèche quand l'ajout ne se peut pas). Plus aucun conteneur du jeu ne garde l'écran gris.
  `INTERFACES.md`, « L'épuration des écrans ».

**Vérifié** : captures du métier vide, avec ses motifs, un motif choisi, la grille déroulée, un
motif d'objet (fleur), une bannière pleine ; de la table vide, avec une carte, l'agrandissement,
la copie, le verrou et le refus (carte à l'échelle 4) ; et de l'écran du jeu sur le même menu.

### 2026-11-28 — les salles à spawner de la Mine

- `MineSpawnerRoomFeature` : des salles closes de 7 × 7 dans la roche de la Mine, une chance sur six
  par chunk (mesuré en jeu : 142 salles sur 29 × 29 chunks, une tous les six chunks), treize
  créatures des métiers de Chasseur et d'Alchimiste tirées au poids, chacune dans son décor. Les
  monstres de spawner, leur cavalier et les petits du cube de magma sont admis à la Mine ; les
  autres monstres restent refusés. Voir `docs/CONTENU_DOHY.md`, « Les salles à spawner ».
- Vérifié en captures : treize salles visitées, créatures nées dans chacune. Sauf l'araignée
  venimeuse : son `finalizeSpawn` n'appelle pas celui de `Mob`, où NeoForge note le type
  d'apparition. `world/SpawnerBirth` marque désormais toute créature de spawner à la fin de son
  apparition ; le Chasseur, qui la payait plein tarif, n'en donne plus que le quarantième.

### 2026-11-27 — les cartouches du HUD en cartes du kit

- Le cartouche des finders et la barre du réceptacle à wither passent aux cartes et barres du HUD
  (`HudKit` rendu public pour eux). Vérifié en captures (finder bleu, finder de spawners,
  réceptacle visé).

### 2026-11-27 — la palette d'armement au style des coffres du kit

- `PaletteScreen` : fenêtre et en-tête du kit (icône, nom, croix), groupe et compte par famille
  dans la bande du haut, cases, flèches et glissière du kit. Vérifié en captures (une palette, un
  groupe de 3 × 3 avec défilement).

### 2026-11-27 — meule, table de forgeron et tailleur de pierre au style du kit

- **`KitStations`** gagne la meule, la table de forgeron (armure sur son support, silhouettes et
  bulles d'aide du jeu) et le tailleur de pierre (grille des coupes, barre de défilement). Quelques
  champs privés lus par leur nom ; à défaut, l'écran du jeu. Restent au jeu : métier à tisser et
  table de cartographie. `INTERFACES.md`, « L'épuration des écrans ».

**Vérifié** : captures des trois écrans (désenchantement, erreur de la meule, amélioration en
netherite et son aperçu, coupes de la pierre avec une coupe choisie, liste longue avec barre) et de
l'écran du jeu sur le même menu.

### 2026-11-27 — table d'enchantement, enclume et alambic au style du kit

**Demande** : suite de l'épuration des écrans, sans rien retirer.

- **Tour des conteneurs** en captures : l'établi, les fours, les coffres, l'entonnoir et le
  distributeur sont au kit ; la table d'enchantement, l'enclume, l'alambic, la meule, la table de
  forgeron, le tailleur de pierre, le métier à tisser et la table de cartographie gardaient l'écran
  gris du jeu. Les machines de PalaMod et le coffre en paladium suivent les écrans de Paladium.
- **`KitStations`** : la table d'enchantement, l'enclume et l'alambic (les trois que PalaVanillaGui
  redessinait) au style du kit ; images du jar PalaVanillaGui 6.6.1 (`tools/palavanillagui_assets.py`,
  `--check` en CI, crédit au README). `Paint.cross` : une croix générée comme la coche.
- **En-tête** : un titre long ne touche plus la croix.

**Vérifié** : captures des trois écrans vides et remplis (offres d'enchantement, réparation et coût,
erreur de l'enclume, distillation en cours) et de l'écran du jeu sur le même menu.

### 2026-11-27 — l'écran du familier épuré

**Demande** : épurer les écrans un par un, sans rien retirer (suite du moteur Zephyr).

- **Tour des écrans** en captures : les menus dans la coque sont cohérents ; s'en écartent le
  familier (cadre à filets), le profil RPG, le clicker et le Lucky Pass, ces trois derniers
  repris de Paladium et laissés tels quels.
- **Familier** (`PetScreen`) : dans la coque des menus, entrée Familier dans la barre latérale
  (`Nav`, `HubController` : cible `pet`). Fiche à gauche, emplacements et compétences à droite,
  consigne à côté des onglets ; sans familier, étapes numérotées et légende des raretés.
  `INTERFACES.md`, « L'épuration des écrans ».

**Vérifié** : captures avant et après, sans familier, avec (renard patronus niveau 30), avec un
emplacement choisi sur l'onglet des actives, et l'accueil avec la nouvelle entrée.

### 2026-11-27 — le moteur Zephyr des interfaces

**Demande** : convertir Zephyr-UI (le moteur d'interface de Paladium) pour des interfaces propres
et optimisées ; le joueur a choisi de porter son moteur GPU sous le kit, puis d'épurer les écrans
un par un sans rien retirer.

- **Moteur** : les formes du kit (`Paint`) dessinées au GPU par deux pipelines et leurs shaders,
  bord lissé au pixel physique, dégradés par sommets, plus de texture par rayon ni de bande par
  ligne de pixels ; repli automatique sur les textures si la carte refuse les shaders.
  `INTERFACES.md`, « Le moteur Zephyr ».
- **Animations** : les courbes de Penner de Zephyr-UI (`Anim.Ease`) et `Anim.Tween`.
- **Palette** : celle de Paladium-UI à la lettre (`Ui.Paladium`), le kit s'y aligne.

**Vérifié** : captures en CI de six écrans, moteur actif puis coupé : identiques à l'œil. Un faux filet à
la jointure des coins (UV prolongé par les fragments voisins du bord) a été corrigé avant la PR.

### 2026-11-27 — les withers de PalaWither

**Demande** : suite du remplacement des textures dessinées par celles des jars de Paladium, avec le
crédit ; le jar PalaWither, qui manquait, donne les withers du pillage.

- **Cinq withers** du jar PalaWither 3.6.0 (baby, passif, assoiffé, prédateur, suprême) : modèles 3D,
  textures, animation d'attente, armure translucide sous la moitié des PV, anneau et éclats
  lumineux ; tailles du jar (le suprême passe à 1,8 × 6). Le suprême a son compte à rebours d'éveil,
  son réveil et sa mort animés.
- **Objets** : gemmes, têtes, améliorations, laser et réceptacle du jar ; barres de vie à la bande de
  chaque genre ; sons d'invocation, de naissance, boucle au réceptacle, signal de sortie de zone.
- Les peaux, pièces et icônes dessinées d'après le wiki sont retirées (`tools/wither_skins.py`,
  `PalaWitherGeometry`). Détail et écarts : `FACTION.md`, « Withers du pillage ».

**Non vérifié en jeu** : le rendu des withers et du réceptacle, l'armure, les animations du suprême,
les barres de vie, la boucle sonore.

### 2026-11-27 — les familiers de PalaPet

**Demande** : remplacer les textures dessinées par celles des jars de Paladium, avec le crédit ;
pour les familiers, le joueur a choisi les vingt et un de Paladium plutôt que les trois créatures
du mod.

- **Vingt et un familiers** du jar PalaPet 7.12.0 : modèles 3D, animations (attente et marche
  mêlées selon le pas du maître), textures ; portraits des menus rendus depuis ces modèles.
- **Tirage pondéré** à la cage : communs, peu communs, rares, le dragon de l'End légendaire
  (`PALAMOD.md` § 46) ; l'écran sans familier les montre tous, cadrés à la couleur de leur rareté.
- **La cage et l'appât** de PalaPet : la porte tombe quand un familier entre.
- Les trois anciens familiers deviennent, dans les sauvegardes, le renard patronus, le chien et la
  fée de l'hiver. Crédit dans le README.

**Non vérifié en jeu** : la taille et la place des familiers sur l'épaule et dans la cage, leurs
animations, la cage et sa porte.

### 2026-11-27 — le laboratoire du botaniste, lot 2a : le pot et les plantes de base

**Demande** : suite du point 4 (Botaniste de JobsReborn), le laboratoire découpé en trois lots ;
le joueur a aussi demandé de convertir Zephyr-UI (le moteur d'interface de Paladium), à faire
après ce lot.

- **Pot du botaniste** : on y plante une graine de mutation ; seul celui qui l'a posé s'en sert.
- **Trois plantes**, une par climat : blé de fer (normal), givrelune (glacial), corail des sables
  (désertique). Hors de son climat, une plante fane au bourgeon.
- **Cycle** : graine, bourgeon, fleur (récolte au clic droit), trois floraisons, puis fanée : un
  clic droit rend une ou deux graines. Une fleur oubliée fane, une plante fanée disparaît.
- **Besoins** : un par stade de pousse, 90 secondes pour répondre (arroser, jouer un air à la
  guitare, secouer ou percer la boule main vide, donner un objet) ; raté, la plante ralentit
  d'une minute. **Arrosoir** (dix charges) et **guitare**, recettes de JobsReborn.
- **Présence** : la plante ne pousse, ne réclame et ne fane que si son maître est à moins de
  48 blocs ; l'étiquette du pot visé dit où elle en est (repris du viseur de JobsReborn).
- **Fermier** : verrous au niveau 10, pots et graines en récompense, XP par fleur et par besoin ;
  rattrapage à la connexion. Chiffres : `PALAMOD.md` § 48, `BALANCE.md` § 6 sexatrigesies.
- **Modèles et textures de JobsReborn** (à la demande du joueur, crédit dans le README) : le pot et
  les plantes en 3D, quatre états animés et leurs évolutions, icônes d'objet et de besoin
  (`tools/botanist_lab_assets.py --import`) ; rendus par le moteur des monstres de donjon
  (`client/rpg/BedrockModel`).

**Non vérifié en jeu** : le rendu du pot et des plantes, l'étiquette et l'icône de besoin, les
sons et particules.

### 2026-11-27 — le Botaniste de JobsReborn : les graines minérales

**Demande** : le joueur a fourni les mods de Paladium (dossier « Modif ») et laissé le choix dans
la liste des manques ; commencé par le point 4, le Botaniste de **JobsReborn 1.92.0**.

- **Huit graines minérales** et leurs plants (terre labourée, quatre stades, scintillent mûrs) :
  améthyste, titane, paladium, paladium vert, findium, trixium, invoker, endium.
- **Caractères** de JobsReborn : vitesse (lente, moyenne, rapide) et pousse hors ligne, tirés à
  neuf au niveau de Fermier pour chaque graine récoltée ; un plant non mûr rend sa graine.
- **Récolte** : 2 à 4 tirages selon le Fermier (minerai, graine ou rien) ; l'endium sort en
  **endium organique**, changé en pépite d'endium à l'établi.
- **Fermier** : verrous (20 à 100), graines en récompense de niveau (74 en tout), XP de récolte ;
  rattrapage à la connexion pour les niveaux déjà franchis.
- Temps et quantités **calibrés** (la configuration du serveur de Paladium n'est pas dans le jar) :
  `PALAMOD.md` § 47, `BALANCE.md` § 6 quinquatrigesies ; textures de JobsReborn, reprises du jar
  avec crédit dans le README (`tools/botanist_assets.py --import`).

**Non vérifié en jeu** : la pousse chunk déchargé et serveur arrêté (graines hors ligne), le
rattrapage sur une sauvegarde existante.

### 2026-11-26 — le patrimoine mondial (UNESCO et merveilles)

**Demande** : point 22 de « 9, 2, 5, 7, 13, 22 » (`docs/FACTION.md`, lot 28).

- **Plaque UNESCO** : le jury (le mod) arpente le bâtiment et le note sur 100 (taille, détails,
  intérieur, style, fonctions) ; inscrit à 60 : emplacements (5 par nation), subvention de 2 500 $
  par emplacement, zone protégée des explosions et des autres joueurs, pas de F home, prestige à la
  notation, warp et guide.
- **Merveille du monde** : élue le 1er du mois à 21 h parmi les monuments inscrits et ceux des
  nations rivales ; 25 000 $, +3 à la notation, halo.

### 2026-11-26 — le casino et la loterie

**Demande** : point 13 de « 9, 2, 5, 7, 13, 22 » (`docs/ORGANISATIONS.md`, lot 27).

- **Blocs** : machine aléatoire (chance réglable de 1 à 99 %), dé de casino (lu au comparateur),
  monnayeur et caisse des gains ; panneaux `[Casino]` (ticket, lance le jeu) et `[Casino2]` (paie
  le gagnant), écrits comme sur NationsGlory.
- **Clients fictifs** selon la loi du pays sur le jeu (12 par heure et par jeu, ×1,5 légal, ×0,4
  interdit), joués par le vrai circuit quand le monnayeur est chargé ; taxes, pots-de-vin, descentes
  de police ; `/casino` (coffre, somme jouée, distribuée, taux de redistribution).
- **Loterie du spawn** chez l'hôtesse ou par `/loto` : tickets à 5 000 $, cagnotte de 50 000 $ +
  80 % des tickets, joueurs fictifs, tirage le dimanche à 20 h.

### 2026-11-26 — À vos marques

**Demande** : point 7 de « 9, 2, 5, 7, 13, 22 » (`docs/FACTION.md`, « À vos marques »).

- **Manches** de 30 minutes chaque heure, de 10 h 30 à 23 h 30 : miner 1 000 blocs (la Mine, la
  dimension du Mineur), couper 250 bûches (l'overworld, le Mineur), tuer 50 créatures ou pêcher
  25 prises (la Farmland, le Mineur) ; une manche sur trois aux points (1 000 points, toutes les
  actions).
- **Barre** en haut de l'écran (objectif, compteur, compte à rebours), titre au départ et à
  l'objectif atteint, section dans l'écran des events.
- **7 ELO** par objectif atteint, **70 par jour** au plus. Essai : `/f event marques lancer`.

### 2026-11-26 — le Base Claim Controller

**Demande** : point 5 de « 9, 2, 5, 7, 13, 22 » (`docs/FACTION.md`, « Le Base Claim
Controller »).

- **Le bloc** : 75 000 $ de la banque nationale (onglet Territoire), niveau de nation > 10, posé au
  centre d'un claim 3 × 3, indestructible, coffre de 55 cases, intrus à 200 blocs.
- **Revenus** : 120 ELO à la pose, puis 30 de gloire et de l'ELO croissant chaque jour (plafond au
  jour 50).
- **Pillage** : deux minutes de clic droit sans être frappé ; explosion sans dégâts, contenu à
  terre, ±300 ELO. Les bases rivales ont leur BCC ; sur le podium de la notation, des pillards
  viennent pour le tien.

### 2026-11-26 — les familiers

**Demande** : point 2 de « 9, 2, 5, 7, 13, 22 », avec le serpent et l'escargot comme sources
d'appât ; trois familiers originaux, pas ceux de Paladium (`docs/PALAMOD.md`, § 46).

- **Serpent et escargot** de PalaMod (modèles, textures, sons, animations) : appât à 75 % et 25 %,
  trophées rares, XP de Chasseur, biomes.
- **Cage à familier**, appât, tirages de 5 % toutes les 2 minutes, **apprivoisement** en trois
  paliers (mini-jeu de pêche adapté), 5 000 XP de Chasseur.
- **Pyrolynx, Mordillon, Feu-follet** : modèles, textures et portraits propres au mod
  (`tools/pet_assets.py`), sur l'épaule droite, visibles des autres.
- **/pet** : niveau, bonheur, quêtes du jour, vingt emplacements ; **40 compétences** du wiki (25
  passives branchées sur les systèmes de PalaMod, 15 actives) et la **roue** (R).

### 2026-11-26 — l'imprimerie : presse à imprimer et table d'écriture

**Demande** : « 9, 2, 5, 7, 13, 22 » — six points de la liste des manques, une PR chacun ; voici
le 9 (`docs/PALAMOD.md`, § 45).

- **Table d'écriture** : livre enchanté + plaque d'impression + niveaux → plaque d'impression
  enchantée. Prix de `TileEntityTypeMachine` (rareté × niveau, plafond 50) ; bouton GRAVER ou
  accroupi main vide.
- **Presse à imprimer** : plaque, livres, encre de paladium (deux par livre), dix secondes par
  livre, trois livres par plaque. Entonnoir : ne prend que les livres imprimés.
- **Rendu d'origine** : six modèles Techne relevés boîte par boîte (`tools/press_assets.py`), plaque
  d'encre à neuf états, livres et plaques empilés, plateau et rouleaux animés pendant
  l'impression, reflet sur les objets enchantés, étiquettes quand on regarde le bloc.
- Fournitures et recettes de `PRegister_Craft` : plaque d'impression, encre de paladium (×4),
  dalle en paladium (×6, nouvelle). Fiche d'encyclopédie « L'imprimerie ».

### 2026-11-25 — la farmland : plus de créatures du métier

**Demande** : « Pour la dimension farmland augmente le spawn des mobs métiers »
(`docs/ORGANISATIONS.md`, lot 24e, « Les créatures »).

- Plafonds doublés ou plus pour les créatures qui rapportent de l'XP de Chasseur ou
  d'Alchimiste (environ 53 → 145 sur la carte) ; les autres gardent leurs nombres.
- Les sept espèces du barème qui manquaient : cochons (prairie), chauves-souris et cubes de
  soufre (grotte), gardiens (lac), blazes et brutes piglins (Nether ; les brutes ne se changent
  pas en piglins zombifiés), shulkers (End).
- Six essais toutes les deux secondes par joueur au lieu de trois, tirés seulement parmi les
  réserves qui peuvent faire apparaître quelque chose près de lui ; 200 créatures au plus.
- Cartes du menu : des textes qui tiennent (« Blazes, wither, ghasts », « Elephants, pandas ») ;
  les infobulles listent les espèces sur deux lignes.
- Vérifié en CI : les 37 espèces existent en 26.2 ; chaque nouvelle réserve fait apparaître la
  sienne (la chauve-souris vit dix minutes, comme les animaux) ; les brutes restent des brutes
  après trente secondes ; un cube de soufre tué se divise en deux petits qui gardent la marque de
  la farmland (ils comptent dans le plafond). Même chasse d'une minute avant et après : forêt
  63 → 236 créatures, prairie 75 → 272, Nether 85 → 331 ; tick moyen 12 à 17 ms.

### 2026-11-24 (suite) — vendre un tiroir plein, et le garder

**Demande** : « avec le mod storage drawer j'aimerais vendre l'intégralité d'un drawer au /sell
ou coffre de vente, au lieu de tout retirer du drawer et vendre, et j'aimerais récupérer le drawer
après vente » (`docs/PALAMOD.md` § 35, « Vendre un tiroir plein »).

- Le serveur tourne avec **Storage Drawers 26.2.0.1** (le portage officiel) : un tiroir cassé plein
  garde son contenu dans ses données. `DrawerSale` les lit sans dépendre du mod : tiroirs simples,
  compacteurs (la forme qui paie le mieux d'abord), cases retirées du bloc.
- **Coffre de vente** : le contenu vendable rejoint la vente, le tiroir revient ; **`/sell hand`**
  et **`/sell stack`** : le tiroir reste en main ; **onglet Vendre** et **`/sellall`** : les tiroirs
  du sac comptent et sont vidés sans être pris. Ce qui ne se vend pas reste dedans.
- Vidé, le tiroir redevient un tiroir neuf, qui s'empile. Refusés : le tiroir fermé par la clé d'un
  autre, l'amélioration de distribution créative.
- **Corrigé** : le total courant du coffre de vente ne se recalculait pas au dépôt.
- Vérifié en CI, avec le fichier même du serveur (CurseForge, SHA-256 `411cb9e7…8e98`) : trois
  tiroirs remplis par l'API du mod puis cassés en survie ; l'onglet Vendre compte 400 diamants dont
  400 en tiroir ; le coffre de vente affiche « 305 531 · 2 tiroirs, rendus a la fermeture », vend
  976 objets, rend le 1x1 neuf (pile de 64) et le 2x2 avec ses 500 terres ; `/sell hand` vend 45
  lingots et 4 pépites du compacteur ; `/sellall` vide un 2x2 de gravier et de diamants ; une case
  retirée vendue redevient une case vide que le mod reprend ; le 2x2 reposé garde sa terre ; le
  tiroir d'un autre est refusé.

### 2026-11-24 (suite) — le gardien des cristaux, boss de la dimension du Mineur

**Demande** : le point 5 de « Fais 1 (…), 2, 4 et 5 », seconde moitié — le boss de la dimension
du Mineur (`docs/PALAMOD.md` § 18, « Le gardien des cristaux »).

- **Porté du bytecode** : `EntityMinerBoss`, ses cinq attaques (`Punch`, `Turn`,
  `LeftShockWave`, `StrikingGround`, `Repulse`) et son IA (`EntityAIMinerBossAttackOnCollide`) ;
  le modèle (55 pièces, converti du constructeur de `MinerBossModel`), ses animations
  (`setRotationAngles2`) et ses sept textures, une par cristal brisé.
- **Six cristaux** : il ne se blesse qu'étourdi, après sa frappe au sol ; deux coups par cristal,
  14 dégâts renvoyés à chaque coup ; les six brisés, 1 000 PV à abattre. Ses attaques s'annoncent
  bras levés et tuent ; s'il tue sa cible, il se reforme.
- **Éveil** (ajout) : la Pierre d'Invocation, accroupi + clic droit au sol, dans la dimension
  seulement ; un seul à 128 blocs. Le filtre anti-monstres de la dimension le laisse passer.
- **Barre de boss** : les cristaux (violette, en six), puis la vie (rouge). **Butin** : de 0 à 2
  pépites d'endium, plus Butin.
- Vérifié en CI : 2 × 2, insensible au feu et au recul ; une cible à 2,5 blocs tuée en moins de
  3 s et le gardien reformé (3 cristaux brisés et 500 PV → aucun et 1 000) ; une frappe au sol hors
  de portée l'étourdit ; le premier coup renvoie 14 dégâts (20 → 6 PV), projette le joueur et fend
  le cristal, un coup hors étourdissement ne porte pas, le second brise le cristal ; tous brisés,
  un coup de 20 retire 20 PV, le feu rien ; `/kill` le tue ; un joueur en survie, totem en main,
  le voit fondre sur lui, le totem saute et le gardien se reforme ; 3 pépites pour 3 gardiens ; la
  pierre échoue hors de la dimension, l'éveille dedans, refuse un second ; un zombie y reste
  refusé ; les poses (annonces, coup de poing, frappe, onde de choc, toupie, étourdi) capturées.

### 2026-11-24 (suite) — le Ravirok et le Tedarok rejoignent le Dancarok

**Demande** : le point 5 de « Fais 1 (…), 2, 4 et 5 », première moitié — les deux autres montures
du mod Mount 6.1.0 (`docs/PALAMOD.md` § 17, « Le Ravirok et le Tedarok »).

- **Espèces** (`palamod/mount/MountSpecies`) relevées dans le jar : PV et cases au niveau 100
  (Dancarok 400/36, Ravirok 100/9, Tedarok 200/18), vitesse, détente et compétences. La gemme et
  la monture équipée portent l'espèce ; celles d'avant restent des Dancaroks.
- **Ravirok** : il vole et ne marche pas — saut pour monter, course pour descendre, il plane
  entre les deux, plafond à la couche 256, battements d'ailes.
- **Tedarok** : marche de cinq blocs, saut d'environ cinq blocs, course × 1,9, marche sur l'eau
  (et y court au niveau 50).
- La corne reste au Dancarok ; sur les deux autres, on casse et pose des blocs en selle.
- **Sauvages** : dans leurs biomes (montagnes pour le Ravirok, forêts et taïgas pour le Tedarok,
  par `DancarokSpawner` et la règle vanilla) et un de chaque dans la farmland (prairie, collines,
  forêt), comme chez Paladium. Capture à l'épée et à la pierre comme le Dancarok.
- Modèles, animations, textures et sons du jar (`tools/bedrock_model.py`, qui accepte maintenant les
  valeurs fixes sans temps). `/mount give [niveau] [espèce]`.
- Vérifié en CI : les trois sauvages affichés, capture d'un Ravirok (« Gemme de Ravirok
  sauvage »), Ravirok niveau 50 (50 PV, 4 cases) qui monte, avance et redescend se poser,
  Tedarok niveau 60 (120 PV, 10 cases) qui court sur un bassin.

### 2026-11-24 (suite) — moins de texte : menus, chat, infobulles et encyclopédie resserrés

**Demande** : « fais une passe sur l'ensemble du mod pour enlever les textes trop "ia" ou en
réduisant les explications au minimum ».

- **Menus** : les sections d'explication retirées (lois, influence, règles du sietch, de l'eau, de
  l'épice et de la navette d'Arrakis, modes d'emploi des mines, règles de la farmland, des kits, de
  la récompense du jour et du calendrier) ; les sous-titres, infobulles et confirmations ramenés à
  une ou deux lignes ; les justifications (« pour… », « ce qui… ») coupées. Environ 132 000 → 104 000
  caractères de texte de menus. Ce qui explique un système reste dans sa fiche d'encyclopédie.
- **Chat** : messages raccourcis (Arrakis, guerre, faction, réserve d'or, bots de farming, Mine,
  grades…).
- **Encyclopédie** : 106 fiches réécrites au plus court (résumé d'une phrase, puces factuelles),
  chiffres, recettes, commandes et voisins gardés ; les recettes de NTM gardées telles quelles.
  117 000 → 90 000 caractères.
- **Gardé tel quel** : les textes repris de Paladium (événements des lucky blocks, succès), les
  répliques des PNJ et des nations, les notes calculées (ce qui compte pour une entreprise).
- L'infobulle des potions d'XP est réglée dans son générateur (`tools/xp_potion_assets.py`), que la
  CI compare au fichier de langue.

### 2026-11-24 (suite) — le profil RPG à la maquette de Paladium

**Demande** : « Met a jour l'arbre de compétences du rpg avec une nouvelle interfaces (en pièces
jointes) » — la maquette « PROFIL RPG » de Paladium (`docs/PALAMOD.md`, section RPG).

- **L'écran** (`client/rpg/RpgProfileScreen`) : à gauche le nom, le niveau, la barre d'XP, les
  onglets PERSO et GLOBAL, les statistiques avec leurs icônes (en GLOBAL, la vie, les dégâts
  critiques et les bonus d'équipement donjon par donjon) ; à droite l'arbre sur sa croix colorée
  (ESQUIVE en haut, ATTAQUE à gauche, CRITIQUE à droite, DÉFENSE en bas), VALIDER et RESET au
  centre, les points restants en haut à droite. Textures de PalaRPG fournies par le joueur.
- **L'arbre** (`palamod/dungeon/RpgTree`) : dix nœuds par branche en arborescence (un nœud s'ouvre
  quand son parent est pris), coûts de 2 à 10 (65 points par branche), valeurs par nœud (32 %
  d'attaque, 16 % d'esquive, 24 % de critique et de défense au total). Les choix attendent
  VALIDER ; RESET les annule, ou remet l'arbre à zéro (25 000 $). Rendre un nœud choisi rend ceux
  qui en descendent. L'arbre se déplace à la souris (glisser, molette) pour voir ses bouts.
- **Reprise** : l'ancien arbre linéaire est rendu à la connexion (points restitués, un message).
- Vérifié en CI : reprise d'un joueur niveau 30 (3 nœuds d'attaque, 2 d'esquive) → 30 points
  libres ; choix, nœud sans parent refusé, validation (+7 % d'attaque, +2 % de défense), sous-branche
  rendue, remise à zéro (25 000 $ débités), esquive validée. Après les captures : fond rendu opaque
  (le HUD transparaissait) et compteur de points sur deux lignes (il couvrait un nœud d'esquive).

### 2026-11-24 (suite) — la garnison : des soldats à soi, payés par la nation

**Demande** : le point 4 de « Fais 1 (…), 2, 4 et 5 » — des soldats alliés recrutables (caserne,
solde, équipement) qui gardent la base et suivent le joueur, sur le modèle des soldats des nations
rivales. Lot 22n (`docs/FACTION.md`, « La garnison (22n) » ; équilibre : `BALANCE.md`
§ 6 tritrigesies).

- **La caserne** (`faction/garrison/`) : un bloc par joueur, dans ses propres claims, nation
  exigée ; la pose refusée le dit en rouge (sans nation, hors claims, deuxième caserne). Niveau 1 :
  4 soldats ; niveau 2 (100 000 $) : 8 ; niveau 3 (300 000 $) : 12. Cassée, la garnison passe en
  congé jusqu'à la suivante.
- **Les soldats** : fantassin (20 000 $, 2 000 $ / jour), archer (25 000 $, 2 500 $ / jour, tir de
  côté comme les squelettes), médecin (35 000 $, 3 500 $ / jour, soigne la garnison et le joueur),
  capitaine, un seul (80 000 $, 8 000 $ / jour, aura de Force et de Résistance). Équipement fer,
  diamant (150 000 $) ou paladium (450 000 $) ; au fer, des pièces de cuir teintes aux couleurs
  de la bannière.
  Aucun tir ami ; ils ne visent pas les creepers.
- **Les ordres** (`/garnison`, menu de la garnison) : garde (en cercle autour de la caserne, et
  autour du coffre pendant un assaut), escorte (ils suivent, d'une dimension à l'autre), repos (à
  la caserne, ils se soignent), congé (personne en jeu). Ils ne sont en jeu que si le joueur est
  près de la caserne ou les emmène ; rappelés, ils gardent leur vie.
- **La solde** se paie chaque jour joué à 5 h, sur la banque de la nation, après la fin d'un
  assaut ; deux jours impayés, un soldat déserte chaque jour. Un soldat mort quitte la garnison.
- **La guerre** : les soldats comptent dans la zone du siège, leurs victimes rapportent la prime
  au joueur, et les nations en tirent la leçon (« gardiens » : plus de fantassins). Carte « Ta
  garnison » dans l'écran de la guerre.
- Vérifié en CI (27 captures) : refus de pose, recrues, capitaine unique, niveau 2, six soldats à
  leurs postes, combat contre zombies et squelette, escorte jusqu'au Nether, solde de 20 500 $
  débitée, désertion au deuxième jour impayé, équipement diamant. Un assaut de Nordheim
  (24 soldats) mis en déroute en une minute par cinq soldats (15 tués, trois pertes).
  **Bug trouvé et corrigé** : de retour du Nether, un ordre de garde donné dans la seconde
  laissait les soldats là-bas ; un soldat resté dans une autre dimension est maintenant rappelé et
  redéployé à son poste.

### 2026-11-24 (suite) — Noël au spawn : le calendrier de l'Avent et le parvis décoré

**Demande** : le point 2 de « Fais 1 (…), 2, 4 et 5 » — un calendrier de l'Avent, un cadeau par
jour au spawn, et le parvis décoré. Livré avant le 1er décembre (`docs/CONTENU_DOHY.md`, « Noël au
spawn » ; équilibre : `BALANCE.md` § 6 duotrigesies).

- **Le calendrier** (`noel/`) : 24 cases du 1er au 24 décembre, à ouvrir au spawn auprès du Père
  Noël (`/calendrier` le montre de partout). Le jour change à 5 h comme les contrats ; le contenu
  d'une case reste une surprise jusqu'à son jour ; une case manquée se rattrape pour 25 000 $
  jusqu'au 6 janvier ; les 24 ouvertes, le grand cadeau (clé Saharia) du 25 décembre au 6 janvier.
  Contenu dans `data/advent.json` ; un mot à la connexion quand la case du jour attend.
- **Le parvis** (`spawn/SpawnChristmas`), du 1er décembre au 6 janvier : un sapin de vingt blocs en
  face de l'autel des offrandes (boules, guirlande en spirale, étoile, douze cadeaux), le Père Noël
  sur son tapis (nouvelle peau dans `tools/spawn_npc_assets.py`), des arcs de guirlandes au-dessus de
  l'allée, de petits sapins, la neige sur l'herbe et les épicéas (pas près des lampes, où elle
  fondrait). Tout ce qu'il remplace est gardé et remis après le 6 janvier.
- **Les lucky blocks du mois** retrouvent leur modèle 3D : leur texture-patron avait été réduite à 16
  pixels (cubes presque transparents, dont celui de Noël que le calendrier donne quatre fois).
  `tools/blockbench_json.py` traduit les neuf modèles de PalaMod (`PALAMOD.md` § 41).
- Vérifié en CI, monde au 5 décembre : décor posé (940 blocs, 3 125 couches de neige), Père Noël à son
  poste ; case du jour ouverte, case manquée rattrapée (25 000 $ débités), case du lendemain refusée,
  case déjà ouverte refusée ; au 25 décembre, le grand cadeau refusé à 2 cases, ouvert à 24 ; au
  7 janvier, décor retiré bloc pour bloc (lampadaire et épicéas revenus, neige partie, Père Noël parti).

### 2026-11-24 (suite) — les objets de déblocage qui manquaient, et JEI

**Demande** : « Fais 1 (en utilisant les fichiers a ta disposition et les textures, aide toi du
wiki pour l'utilisation) ajoute aussi un support jei pour les crafts dans la palamachine, 2, 4 et
5 ». Le 1 (ce lot) : les douze objets dont le verrou de métier n'avait rien à débloquer ; le 2 :
Noël ; le 4 : la garnison ; le 5 : Ravirok, Tedarok et le boss du Mineur. Livrés en PR empilées,
Noël juste après celle-ci (il doit être là le 1er décembre), puis les familiers (la cage), la
garnison, les montures et le boss.

**Ce lot** (chapitre 25, `palamod/unlock/`, `docs/PALAMOD.md` § 44) :

- **Rituel d'endium** (Chasseur 100) : la croix de poudres, les quatre autels et le totem relevés
  au bytecode ; offrande d'un joueur ou d'une pierre de capture pleine (solo), zombies en armure de
  paladium appelés par le totem, barre de boss des 25, rupture expliquée, sacrifice, flammes et
  coffre à la pépite d'endium.
- **Étiquette en endium** (nom aqua, persistant, trois par joueur), **knocker infernal** (le recul
  du code), **bateau en bambou** (×3, modèle de PalaJobs), **boussoles de chasseur** (5 paliers, 32
  images chacune ; elles suivent une proie, la portée double à chaque palier).
- **Table d'alchimiste** (Alchimiste 15) : modèle traduit de son Techne, potions et flèches dans un
  même écran ; potions de wither, de feu, de poison (imprégnation 100 s) et de maladie (jetable) ;
  flèches de poison, wither, lenteur et givre (à l'arc en paladium ; le givre coupe le slimepad).
- **Herbes colorées et racinier** : retirés le 2026-11-08 (« nul et moche »), redemandés ici et
  refaits avec les vraies textures de PalaJobs (dix couleurs teintes, graines, hautes herbes ; arbre
  dont la racine descend jusqu'à la bedrock, feuillage éteint devant l'obsidienne).
- **JEI** (si installé) : catégories de la palamachine et de la table d'alchimiste.
- Verrous : les variantes passent par des tags ; le Fermier 55 verrouille les hautes herbes colorées.
- Retours des captures, corrigés : le rituel se rompait dès qu'on sortait de la zone (dix secondes
  de grâce maintenant) ; la graine d'herbe colorée retombait en objet en poussant ; le bateau,
  dont la texture n'a que le fond, flottait sous l'eau (c'est un radeau : planche et siège
  remontés) ; le racinier ne repartait pas quand on retirait l'obstacle (le code le fait).
- Vérifié en CI : `tools/unlock_assets.py --check`, et en jeu : le rituel joué jusqu'au bout (4
  zombies en armure de paladium, 25 tués, sacrifice, coffre avec la pépite d'endium en case 13) ;
  les dix terres teintes et les hautes herbes, sans graine perdue ; deux raciniers dans des
  colonnes de verre (l'un jusqu'au fond, l'autre arrêté net sur l'obsidienne, qui repart quand on
  la retire) ; la table qui produit (une potion et 64 flèches en 12 s) ; le radeau avec un
  passager ; la boussole qui suit une vache ; « Marguerite » en aqua ; le knocker ; JEI.

### 2026-11-24 (suite) — les PNJ à la charte de Paladium, les grandes machines de la ferme

**Demandes** : « Pour l'agriculture (silo, moulin...) remplace les modèles par des plus gros bloc
genre (3x3x5 ...) avec des modèles 3d dans le thème de Create », puis « Et remplace les textures
des pnj au spawn avec la même charte graphique que paladium ».

**Les PNJ** (PR #205, `tools/spawn_npc_assets.py`) :

- L'uniforme de la maison : le gris anthracite des interfaces de Paladium (`Ui.BG`), son rouge
  (`EF3826`) au col, aux poignets, à la ceinture et le long du pantalon, une boucle et un insigne
  d'or (un losange propre au mod, pas le logo).
- Une matière de PalaMod par guichet (paladium, titane, améthyste, endium, paladium vert, couleurs
  relevées sur leurs armures), et de vraies pièces d'armure de PalaMod : l'intendant des kits en
  armure de paladium, le contremaître en titane avec le haut du casque de spéléo (visage
  visible), le receleur sous la cagoule.
- Vérifié en CI : les 15 PNJ à leur poste, captures du spawn.

**Les grandes machines** (`agri/machine/`, `tools/agri_machine_assets.py`) :

- Six machines quittent leur bloc : silo 3 × 3 × 5, moulin et machine à pain 3 × 3 × 4,
  biogénérateur et machine à OGM 3 × 3 × 3, pompe 2 × 2 × 3. Le bloc posé reste la machine (la
  **commande** : entité, inventaire, propriétaire) ; il se déploie (`formed=true`) et chaque autre
  case reçoit un **bloc de partie** (`dohy:<machine>_part`) qui renvoie clics, capacités (objets,
  énergie, fluide) et casse à la commande. La pose est refusée si la place manque ; une machine
  déjà posée (un bloc) garde son petit modèle et se déploie au clic.
- Le dessin, propre au mod dans l'esprit de Create : andésite cerclée de bois, laiton, cuivre,
  tôle galvanisée, planches, briques, engrenages. Modèles de bloc coupés case par case (faces
  intérieures retirées, textures calées sur la grille), miniatures d'objet, et des pièces mobiles
  rendues par `BigMachineRenderer` : girouette du silo, meule et engrenage du moulin, roue du
  pétrin et gueule rougeoyante du four, volant du biogénérateur, fouet de la machine à OGM.
- Le biogénérateur pousse son énergie depuis toute sa construction (ses propres parties exclues,
  chaque voisin servi une fois). Les parties sont solides (l'eau qui coule ne les arrache pas) et
  ne se poussent pas au piston.
- La machine à OGM devient une entité de bloc (sans données) pour porter son fouet ; le silo et
  elle prennent une orientation (`facing`).
- Vérifié en CI : les six machines posées comme par un joueur, toutes déployées avec toutes leurs
  parties (30, 26, 26, 44, 20, 11) ; un silo sans la place refusé ; le biogénérateur nourri
  allume le moulin et la machine à pain qui le touchent ; 48 blés entrés dans le silo par une
  partie de son toit ; une partie de la pompe cassée : la pompe tombe en objet, ses 11 parties
  partent ; `tools/agri_machine_assets.py --check` en CI.

### 2026-11-24 — des couleurs de saison plus marquées, façon Serene Seasons

**Demande** : « Je voudrais que tu accentue les variations de couleurs des saisons comme Serenes
Seasons ».

- **Douze temps dans l'année** (`season/SeasonPalette`, sans Minecraft) : le début, le cœur et la
  fin de chaque saison, fondus l'un dans l'autre par une courbe douce. Hiver : les dernières
  feuilles mortes puis des arbres nus gris brun, l'herbe pâle ; printemps : des bourgeons vert pâle
  puis un vert tendre et vif ; été : un vert profond, les couleurs du jeu, puis l'herbe qui jaunit ;
  automne : le feuillage embrasé (rouge, orange, ambre, jaune, roux, cuivre) puis brun. Avant :
  quatre teintes de saison mêlées deux à deux, un été intact et un automne à 85 %.
- **Les bosquets** : des taches irrégulières d'environ six blocs (un cœur tiré au hasard par
  maille de six, le plus proche l'emporte) au lieu d'une grille de 4 dont les frontières droites
  coupaient les couronnes en deux ; chacun a jusqu'à un jour d'avance ou de retard (8 niveaux) :
  des arbres rouges à côté d'arbres encore verts au début de l'automne.
- **Les bouleaux** : leur couleur fixe passe maintenant par la saison (`ClientSeasons` remplace
  leur teinte de bloc, `RegisterColorHandlersEvent.BlockTintSources`) : or à l'automne, gris brun
  l'hiver, vert pâle au printemps. Les sapins gardent la leur.
- **Les tropiques** : saison sèche (herbe dorée, feuillage éteint) et saison des pluies (vert vif),
  de 4 à 30° de latitude, en plein de 12 à 20° (`SeasonMath.tropicsColorStrength`) ; la forêt de
  l'équateur reste verte.
- **La latitude et le rythme** : couleurs entières dès 40° au lieu de 45° ; 96 paliers par an
  (~7 h) au lieu de 64.
- **Tests** : `tools/SeasonPaletteTest.java` (nouveau, en CI : aucune teinte ne saute, l'année
  boucle, un été fidèle au jeu, un automne embrasé et varié, des arbres nus, des bouleaux dorés,
  la saison sèche) ; `SeasonMathTest` couvre la force des tropiques.
- **Vérifié en CI** (captures à 47° N aux moments clés de l'année, et à 14° N en saison sèche et
  des pluies, avant et après) : herbe d'hiver A0A97D au lieu de 939B66, feuillage d'hiver gris brun
  757655 ; au cœur de l'automne des bosquets CC902C, C0772E, A9722F, C0A835, 9E582C et des bouleaux
  D6A631 (verts avant) ; herbe de saison sèche ABB75F, des pluies 69C54F (inchangées avant).

### 2026-11-23 (suite) — le chanvre de NTM NEXT

**Demande** : « Trouve une utilité au chanvre du mod ntm next ». Un chanvre à fibre : rien à voir
avec le cannabis de la ligne clandestine, il ne donne aucune herbe.

- **La récolte** (`CONTENU_DOHY.md`, « Le chanvre de NTM NEXT » ; `BALANCE.md` § 6 untrigesies ;
  bloc `hemp` de `agriculture.json` ; `agri/Hemp.java`) : casser à la main la couronne d'un chanvre
  haut rend, en plus de la fleur de NTM, 2 à 4 fibres, 1 ou 2 graines et 6 XP de Fermier. Une seule
  récolte par plante (NTM lâche la couronne, puis le jeu la moitié basse : le bonus suit la
  couronne). La plante redevient fleur et repousse.
- **La trouver** : l'herbe des climats tempéré et chaud lâche une fleur une fois sur cent ; le shop
  la vend (rayon agriculture), la carte de la Terre étant prégénérée sans chanvre sauvage.
- **Les usages** : fibre → ficelle, corde de NTM (trois en colonne, quatre cordes), toile (quatre en
  carré) ; toile → trois papiers, ou un tableau ; graines → fourrage (nouveau tag `dohy:fodder` :
  mangeoire et biogénérateur ; le silo et le tracteur gardent `dohy:cereals`), nourriture des
  poules et des perroquets, compost, `c:seeds`. La mangeoire et le biogénérateur parlent désormais
  de « rations de fourrage ».
- **Prix** (`rates.csv`) : fibre 5 / 20 $, graines 6 $ (pas en vente : acheter des graines pour la
  mangeoire et revendre la crème serait un arbitrage), toile 20 / 80 $, fleur 5 / 20 $ ;
  `check_agri_prices.py` compte les graines dans l'élevage et la toile dans les recettes.
- **Noms et fiche** : la fleur et la plante haute de NTM s'appellent « Chanvre » en français, sa
  corde « Corde » ; fiche « Le chanvre » dans l'encyclopédie ; icônes par `tools/hemp_assets.py`.
- **Vérifié en CI** (captures, avec NTM NEXT) : quatre couronnes → 3, 4, 4 et 4 fibres, 1 ou 2
  graines, la plante redevenue fleur, +6 XP chacune ; deux pieds → une seule récolte chacun ;
  900 touffes d'herbe → 9 fleurs ; graines prises par la mangeoire et le biogénérateur, refusées
  par le silo ; nourriture des poules ; noms français ; 81 vues sans exception.

### 2026-11-23 (suite) — les kits, les guichetiers du spawn, et une nouvelle remise à zéro

**Demande** : « ok on oublie, refais un reset et ajoute un système de kit de départ comme sur
paladium », puis « et remplace les blocs "utilisable" par des pnj custom au spawn » (« on oublie » :
Create Offroad, qui n'existe pas en 26.2).

- **Les kits** (`PALAMOD.md` § 43, `BALANCE.md` § 6 trigesies, `data/kits.json`) : le kit de départ
  (outils et armure de fer, de quoi manger et s'éclairer, un lit, une clé Améthyste, 10 000 $),
  donné de lui-même à la première connexion ; le kit joueur (24 h) ; les kits Héros, Légende,
  Divinité et Premium (7 jours). `/kit`, `/kit <kit>`, `/kit reset` ; entrée Kits de la barre
  latérale, avec sa pastille. Paladium ne publie pas le contenu de ses kits : il est calibré sur
  l'économie de DoHy (de 2 à 6 % de la valeur d'un grade par mois pour les kits de grade).
- **Les guichetiers** (`CONTENU_DOHY.md`, « Les guichetiers ») : les quatorze bornes du spawn sont
  devenues quinze PNJ (le passeur est à deux endroits), chacun avec sa tenue
  (`tools/spawn_npc_assets.py`) ; un clic droit ouvre le même écran que la borne
  (`SpawnTerminalBlock.open`). Jamais sauvegardés : un poste invisible les fait venir et les garde.
  L'intendant des kits attend sur la plateforme d'arrivée. Spawn version 11. Les bornes de la
  Mine, de la farmland et d'Arrakis restent des blocs, les box aussi.
- **Ce qui est chargé est tenu** : le serveur ne fait tourner que deux chunks autour du joueur ;
  les étiquettes flottantes et les postes de PNJ ne se refaisaient que dans ce rayon (les enseignes
  du fond de la nef apparaissaient à trente blocs). Ils sont maintenant tenus dès que leur coin est
  chargé (`HologramBlockEntity.LOADED`, `NpcPostBlockEntity.LOADED`, vérifiés chaque seconde).
- **Vérifié en CI** (captures) : quinze PNJ, chacun sur un sol plein avec deux blocs d'air, son
  enseigne au-dessus, aucun avertissement du plan ; des PNJ présents dans des coins qui ne tournent
  pas ; les douze clics (hors passeur et contremaître) ouvrent le bon écran ; le passeur ramène du
  spawn à l'Overworld ; le kit de départ reçu à la connexion ; refus attendus (déjà pris, délai,
  grade, Premium, sac plein) ; `/kit reset` ; 81 vues et 879 clics sans exception.
- **Remise à zéro du serveur** (Minestrator 478665) : snapshot « avant-reset-kits », monde mis de
  côté (`Earth40kChaosCubed_avant_reset2`), carte d'origine extraite de `Earth40kChaosCubed.zip`,
  datapack de la Terre recopié de l'ancien monde, réglages inchangés (survie, normal). Le serveur
  reste **arrêté** jusqu'au nouveau jar : le joueur doit l'envoyer dans `/mods` (et retirer
  l'ancien), puis démarrer, pour que le kit de départ et le spawn version 11 l'accueillent.

### 2026-11-23 (suite) — les points ouverts

**Demande** : « Continue » : les points ouverts choisis plus tôt dans la journée (« Points ouverts
(Recommandé) »), mis de côté pour la carte.

- **La terre de 26.2** (`util/Soils`) : le tag `minecraft:dirt` ne compte plus l'herbe, le podzol, le
  mycélium, les mousses ni la boue ; la carte de la Terre (`EarthBodies`, `EarthSites`) les reprend.
- **Les plafonds villageois** : audit sur les données de 26.2 (388 trocs) et les recettes de Create
  6.0.9. Question posée au joueur (retirer les trocs ou plafonner) : **plafonner**. Pomme 120 → 1,
  cuir 60 → 4, ficelle 28 → 1, argile 30 → 1, dripstone 60 → 1, laine blanche 15 → 2, charbon de
  bois 15 → 2, morue 30 → 6, poudre de glowstone 1 → 2 ; le quartz sort des plafonds (2 → 20).
- **Le niveau global** : barème fixé (`BALANCE.md` § 6 novovicies, `tools/global_level.py`). La
  corne du Dancarok menait une collection de bloc de masse au bout en trois heures, soit 75 niveaux
  globaux ; les blocs de masse ne donnent plus d'XP globale (`global_xp_disabled`) et la queue des
  paliers monte de 150 à 290. Le rythme ordinaire ne bouge pas : niveau 5 en semaine 1, 41 en
  semaine 16.
- **Le wrapper Gradle** : commité ; la CI lance `./gradlew build`.
- **Non vérifié** : le broyeur de NTM NEXT sur des armures ou outils de villageois ; les prix des
  pièces de NTM n'ont pas été recalculés avec le nouveau prix du quartz, du cuir et de la ficelle
  (`gen_ntm_prices.py` demande les données de NTM NEXT).

### 2026-11-23 (suite) — la grande carte : les claims, et le monde entier révélé

**Demande** : « Ajoute un système de claim directement sur la worldmap », puis « je veux que la map
soit entièrement révélée, pas au fur et à mesure que j'explore ». Détail : `docs/CONTENU_DOHY.md`,
« L'atlas », « Le monde entier et les claims ».

- **Le monde entier** : le serveur rend ses propres fichiers de région en dalles de carte, aux trois
  échelles de l'atlas (`atlas/WorldTiles`, `RegionReader`, `ChunkNbt`, `ChunkColors`, `MapShade`,
  partagé avec le relevé du client), sur un fil à part : **passage de fond** de tout l'overworld dès
  le démarrage (de l'ordre d'une demi-heure à une heure pour les 3 936 régions de la Terre la première
  fois, puis seulement les régions changées, toutes les dix minutes), et rendu immédiat de ce que la
  grande carte demande (`client/atlas/AtlasRemote`). Dessinées sous le relevé du client, qui reste
  devant. Vérifié en CI : pixels d'un coin jamais vu par le client aux trois échelles, banc de rendu
  sur des chunks du Nether (environ 0,5 ms par chunk plein).
- **Les claims sur la carte** : calque Claims (tes chunks, bases ennemies, places fortes, autres
  nations ; `faction/ClaimMap`), mode claim par la puce CLAIMS (clic, ou Maj + glisser pour une zone
  de 64 chunks au plus, à 1 024 blocs de toi). Le serveur passe par `FactionApi.claimChunk`, qui
  refait toutes les vérifications de `/f claim` (le code de `/f claim` est le même, découpé).
- **`AtlasScreen(zoom, x, z)`** : la grande carte peut s'ouvrir sur un point donné (captures).
- **Mis de côté** : les points ouverts (tag `minecraft:dirt` sur la carte de la Terre, plafonds
  villageois, barème d'XP du niveau global), commencés sur la branche `feat/points-ouverts`, repris
  juste après (entrée « les points ouverts »).

### 2026-11-22 — organisations et économie souterraine, lot 24a

**Demande** : un long prompt (fusion factions/pays avec hiérarchie, diplomatie, influence ;
entreprises légales et illégales ; interactions ; interfaces ; textures ; farmland du Chasseur).
**Choix du joueur** : des PNJ pour les membres, grades et employés (« PNJ, pour jouer seul »).
Plan en cinq lots : `docs/ORGANISATIONS.md` (chapitre 24).

- **Lot 24a** : régime de la nation (État, organisation criminelle, faction militaire, groupe
  indépendant), cadres PNJ (cinq grades, cinq postes, salaires horaires hors ligne, loyauté,
  caractères, recrutement du jour), diplomatie avec les douze nations (pacte, accord, alliance,
  rivalité) branchée sur l'IA de guerre et la taxe du marché ; onglets Organisation et
  Diplomatie ; `/f organisation`, `/f diplomatie`. Une trahison ou une rivalité fait monter
  l'hostilité tout de suite (PR #187).
- **Lot 24b** : les entreprises (`faction/enterprise/`) — six secteurs légaux, onze illégaux
  (drogues en chaîne plantation → laboratoire → entrepôt → réseau, armes avec le fer du coffre,
  contrebande, société écran, casino, racket, recel), niveaux, employés PNJ, gérant (un cadre
  libre), améliorations ; versement horaire hors ligne (une semaine) ; argent sale et
  blanchiment ; risque et descentes plafonnées ; influence pays par pays ; six organisations
  criminelles PNJ (accord, alliance, guerre de territoire, tribut, riposte) ; neuvième onglet
  Entreprises (tableau de bord, catalogue, fiche, comptes, territoire, organisation) ; le
  receleur paie plus avec des recels ; ligne « Entreprises » du rapport d'absence (PR #188).
- **Lot 24c** : les objets et les blocs de l'économie souterraine (`underground/`) — trois
  plantes à la latitude de leur drogue, feuilles, bidons, produits, sachets, colis, balance,
  matériel de laboratoire, masque et combinaison (vapeurs du laboratoire), pièces et caisses
  scellées ; séchoir, laboratoire clandestin, table de conditionnement, établi d'armurier,
  planque sécurisée qui verse aux stocks ; sortir des stocks et fournisseurs dans les comptes ;
  textures originales par `tools/underground_assets.py`.
- **Demande** : « Fais des modèles 3d pour les blocs et n'hésite pas à relier ntm next et create
  avec la partie "drogues" ». Les cinq blocs deviennent des modèles à éléments (meuble et
  verrerie, table et balance, établi et étau, coffre-fort, séchoir à bottes pendues), avec des
  formes de collision qui suivent leurs pièces ; Create (bassin, presse, scie, chaîne
  d'assemblage) et NTM NEXT (usine chimique, presse, assembleuse) reprennent les rapports des
  postes ; les masques et tenues hazmat de NTM protègent au laboratoire ; la planque s'ouvre aux
  machines (remplir, jamais vider) et verse d'elle-même aux stocks chaque minute.
- **Lot 24d — lois, police et contrats** (2026-11-23, `docs/ORGANISATIONS.md`) : sept sujets de loi
  (cannabis, drogues dures, armes, jeu, contrebande, racket et recel, blanchiment), légaux, tolérés
  ou interdits — chez toi par vote (`/f lois`), ailleurs selon le caractère de la nation qui tient le
  pays, avec le zèle de sa police ; trois gravités de police (contrôle, descente, coup de filet qui
  arrête le gérant, caution) ; opérations des nations annoncées 12 h à l'avance (acheter ou se mettre
  au vert) ; opérations de police de l'État contre une organisation ; vols et racket des organisations
  hostiles, avantages des alliées ; contrats des organisations (livrer avant une date) ; un journal
  et une notification pour chaque événement.
  Vérifié en jeu : après avoir tout légalisé, l'argent sale tombait à zéro et l'atelier d'armes ne
  pouvait plus payer ses pièces ; la banque prend désormais le relais (+25 %) et le blanchiment
  garde de côté l'argent sale des fournisseurs.
- **Lot 24e — la farmland du Chasseur** (2026-11-23, `docs/ORGANISATIONS.md`) : une dimension à
  part, `dohy:farmland`, bâtie à la première visite et indestructible — camp d'arrivée, forêt,
  prairie et hameau, champignons géants, collines et leur grotte, jungle de bambous, lac et plage,
  marais, coin du Nether (ruine de forteresse, basalte, lave), coin de l'End (piliers d'obsidienne,
  chorus, ruine de purpur), falaises tout autour. N'y apparaissent que les créatures du Chasseur,
  chacune dans son coin et à son plafond ; les animaux vivent dix minutes si personne ne les
  attaque ; pas de PvP, la faim ne baisse pas, pas de commandes de faction ni de foudre. Entrée
  par la borne DONJONS du spawn ou `/farmland` (Héros), sortie par la borne RETOUR ou `/spawn`.
- **Lot 23b — le moteur des technologies** (2026-11-23, `docs/NATION.md`, « Fait ») : neuf domaines
  en données (`data/tech/`, 52 paliers, 570 machines de NTM NEXT, Space et Cursed et les machines
  agricoles de DoHy), l'état de recherche dans la nation, l'écran des neuf domaines et de leurs
  paliers (machines, bonus, prérequis, coût, durée). Les six domaines nouveaux se recherchent
  (argent, pièces de NTM, durée ; une recherche à la fois, trois au Gouvernement VI) ; Gouvernement,
  Économie et Défense reprennent l'ancien arbre étape pour étape, rien ne se perd. Bonus en service :
  recherche, taxe du marché, mines et champs de pétrole ; les autres avec leur lot.
- **Lot 23c — le laboratoire de recherche** (2026-11-23, `docs/NATION.md`, « Fait ») : un bloc 3D
  (paillasse, cuve de verre, écran, fioles) posé dans un claim, 1 à 3 selon le Gouvernement,
  alimenté en FE (câbles de NTM NEXT, biogénérateur) ou au combustible à mi-régime. Il produit
  3 600 points par heure, plus la vitesse de recherche et les pays tenus ; les recherches coûtent
  désormais des points (1 500 à 180 000) au lieu d'une durée. Écran du laboratoire, points par heure
  et laboratoires dans Technologies, `/f techno points` pour les opérateurs.
- **Lot 23d — les verrous de technologie** (2026-11-23, `docs/NATION.md`, « Fait ») : la pose d'une
  machine d'un palier non acquis est refusée avec le palier qui la débloque (NTM NEXT, Space,
  Cursed, machines agricoles de DoHy) ; les machines posées continuent de tourner, le créatif passe
  (vérifié par la CI), sans nation seuls les paliers d'office ; l'infobulle de chaque machine dit
  son palier, en vert ou en rouge.
- **Lot 23e — Énergie et Industrie** (2026-11-23, `docs/NATION.md`, « Énergie et Industrie ») :
  les deux domaines suivent l'ordre de fabrication de NTM, vérifié par `tools/tech_crafting.py`
  (recettes, fluides, fonderie, planètes ; 0 problème au lieu de 74) — l'acier et son enclume
  d'office, l'assembleuse à l'Industrie II, le béton et le caoutchouc par la Chimie. Bonus en
  service : machines de DoHy plus sobres (Énergie III et V), argent du Mineur (Industrie II et VI),
  coffre de la banque à 81 cases (Industrie IV).
- **Lot 23f — Chimie et Agriculture** (2026-11-23, `docs/NATION.md`, « Chimie et Agriculture ») :
  les deux domaines dans l'ordre de fabrication de NTM (0 problème au lieu de 24) — le raffinage
  demande l'Industrie III, le film d'algues (feuille de sel de Laythe) passe à l'Espace V. Bonus en
  service : XP (Agriculture II) et argent (IV) du Fermier, machines agricoles plus rapides (III et
  V : automates, tracteur, bots de farming).
- **Lot 23g — Nucléaire et Défense** (2026-11-23, `docs/NATION.md`, « Nucléaire et Défense ») : les
  deux domaines dans l'ordre de fabrication de NTM (0 problème au lieu de 58) — la ZIRNOX au RBMK,
  la forge à plasma avant la fusion (la boucle Industrie VI / Nucléaire VI est cassée), les
  tourelles avec l'Industrie III ; un palier d'office peut garder une machine que seul un autre
  domaine fait fabriquer. Bonus en service, tous désormais : une pile de plus aux largages
  nucléaires (Nucléaire II), soldats des assauts affaiblis (Défense III et V).
- **Lot 23h — Espace** (2026-11-23, `docs/NATION.md`, « Espace ») : les liaisons satellites aux
  lanceurs, l'orrery aux stations orbitales (qui demandent la Chimie V et le Nucléaire IV) ; l'outil
  suit le métal fondu et les réglages par défaut de NTM (le bismuth vient des RTG, le desh du
  raffinage) : **les 52 paliers sans problème** (enclume en desh à la Chimie III, Chimie IV après le
  Nucléaire II, stockages de masse à l'Industrie IV…).
- **Lot 23i — Équilibrage, captures, vérification** (2026-11-23, `docs/NATION.md`, « Équilibrage,
  captures et vérification », et `docs/BALANCE.md`, « Technologies de la nation ») : les chiffres
  restent (points, argent et pièces tombent ensemble ; tout l'arbre en ~127 h de jeu seul,
  `tools/tech_balance.py`) ; les **pièces se livrent au laboratoire** (18 piles, clic droit, bouton
  Déposer, entonnoir, convoyeur ou tuyau ; une recherche les prend sur le joueur puis aux
  laboratoires chargés) ; tout le chapitre parcouru en jeu et capturé. **Fin du chapitre 23.** À voir
  sur le serveur avec NTM : verrous des vraies machines, câble, convoyeur, largage.

### 2026-11-21 — remise à zéro du serveur, puis la nation, lot 23a

**Demande** : « avant de commencer la refonte, il devra y avoir un reset de la carte, et de TOUTES
les stats », puis « bon on commence la grosse mise à jour ».

- **Remise à zéro** du serveur Minestrator : la carte Earth40k d'origine (le zip du joueur,
  vérifié : 3 936 régions, la même carte que celle du serveur, calage 40k du datapack) remplace
  le monde, gardé de côté (`Earth24kChaosCubed_avant_reset`, et le snapshot
  « avant-reset-carte »). Aucune base de données sur la MyBox : toutes les stats vivent dans le
  monde. Le datapack de la Terre est recopié, réglages vérifiés (survie, normal, même spawn).
- **Lot 23a de la nation** (`docs/NATION.md`, « Fait ») : façade `Nation`, rang sans carte de la
  Terre par le Gouvernement (deux paliers de la Globale), menu « Ma nation » à huit onglets sur
  les écrans existants, rang au HUD et dans la liste des joueurs, `/nation`, préfixe
  `[Nation]`, banque nationale.

### 2026-11-17 — compléter les métiers : enchantements, totem fleuri, éléphant

**Demande** : « Complète les métiers ». Pour le Mineur et le Fermier : « l'éléphant de Paladium
(textures à ta disposition), les enchantements manquants de Paladium, et vérifie que ceux déjà en
jeu fonctionnent » ; pour le Chasseur, la cage et les familiers ; pour l'Alchimiste, le totem fleuri.

- **Enchantements** de la table de l'Alchimiste : six de plus (Experience Bottler, Voleur d'XP,
  Overwhelmed, Récupération, Récupération de minage, Expérience) ; Grass Breaker relance le butin
  avec Fortune I, l'Unclaim Helmet se fond à l'enclume avec un finder, la Fake Water Protection
  use le casque (66 par seconde). Omniscient (sans effet dans le code) et Confusion (wiki seul)
  ne sont pas portés. `docs/PALAMOD.md` § 14.
- **Totem fleuri** (Alchimiste 40) : poudre d'os → deux fleurs et deux graines de blé toutes les
  101 ticks, au cœur de son jardin (damier herbe/podzol, huit voisins). Modèle GeckoLib traduit
  en modèle de bloc (`tools/geo_block_model.py`), écran, plan `jardin_fleuri`, fiche.
- **Éléphant** : trois âges, bambou, apprivoisement, croissance, monture au bambou, défenses
  d'éléphant (rendues aux cornes de la palamachine et à la récompense de Chasseur 80), capture,
  deux succès revenus, XP de Chasseur (100 dès 40, bonus nourri dès 55). Savanes et jungles.
  Modèle traduit en trois couches (`tools/modelbase2java.py … split`). § 13.
- **Familiers et cage** : en attente du jar du mod Pet de Paladium (`fr.paladium.pet`), absent des
  jars fournis.

### 2026-11-15 (suite) — le mod s'appelle Berskar

**Demande** : « Renomme le mod en Berskar ».

**Fait** (`feat/berskar`) : le nom que le joueur voit change, l'identifiant technique reste `dohy`.
Changer l'identifiant aurait vidé les mondes existants (le serveur du joueur compris) de tous les
blocs, objets et données rangés sous `dohy:` ; il reste donc tel quel, avec les espaces `palamod`
et `palarpg`, les paquets Java et la configuration des mixins.
- **Nom affiché** : `mod_name=Berskar` (liste des mods), description du pack, onglets créatifs
  « Berskar — machines » et « Berskar — agriculture », titre du menu principal, message de
  bienvenue, sept fiches de l'encyclopédie (régénérées par `encyclopedia_content.py`).
- **Jar** : `berskar-0.1.0+mc26.2.jar` (`base.archivesName` suit le nom). L'ancien
  `dohy-…jar` est à retirer des dossiers `mods` du serveur et du client : deux jars du même
  identifiant empêchent le jeu de démarrer.
- **Enseignes du spawn** : « BERSKAR » ; celles déjà posées sont renommées au chargement
  (`HologramBlockEntity`, texte « DOHY » exactement), sans reconstruire le spawn.
- **Commande** : `/berskar` répond comme `/dohy` (redirection Brigadier), qui reste.
- Au passage, l'infobulle de l'encyclopédie dans l'inventaire perd son accent (« Encyclopedie »).

### 2026-11-15 (suite) — les métiers sur le barème de Paladium Bedrock

**Demande** : « pour le métier de mineur, rend compatible le fait d'utiliser les hammer avec smelt
donne de l'xp, et aide toi de https://palatracker.bromine.fr/xp-calculator/bedrock et met à jour le
système de métiers ». Choix du joueur : **la cuisson aux trois métiers** de Bedrock et **tout
recalculer sur Bedrock** (casse, cuisson, créatures).

**Fait** (`feat/metiers-bedrock`, sur les branches de la Mine) : détail dans PALAMOD.md, « Les
métiers sur le barème de Paladium Bedrock » ; données par `tools/bedrock_jobs.py`.
- **Barème** : les XP du calculateur de PalaTracker telles quelles (une XP de Bedrock pour une de
  DoHy : le niveau 50 d'ici demande la même XP que le 10 de Bedrock), aux niveaux de Bedrock × 5 ;
  sous son niveau, une source ne rapporte rien. Paliers (`JobProgression.Reward`) : le lingot de
  titane 5 puis 50 XP au niveau 30, celui de paladium 6 puis 150 au 40. Ce que Bedrock n'a pas suit
  le rapport médian de sa famille.
- **La pierre et l'ardoise ne rapportent plus rien** ; andésite, granite, diorite 1, tuf 3. Les
  animaux passent au Chasseur.
- **Cuisson** (`smelted`) : four, haut fourneau, fumoir, palafurnace, et sur place le marteau et la
  pioche du dieu en fusion — la compatibilité demandée. **Fabrication** (`crafted`) : pain, tarte.
- **Garde-fous** : un quarantième pour une créature de spawner ou du contrôleur ; rien pour un petit.
- Onglet XP : sections FONTE, CUISSON, CUISSON ET ETABLI, une ligne par palier ; fiches des
  métiers ; BALANCE.md.

**Vérifié en jeu** (client de CI) : Mineur 0 — pierre 0, granite 1, tuf 3, fer 3, fer des abîmes 0,
obsidienne 6, paladium 0 ; Mineur 25 — paladium 36, titane 27, trixium 200 ; Mineur 50 — fer des
abîmes 5 ; **marteau en paladium en fusion** face à 3 × 3 minerais de titane au niveau 30 : 9
lingots au sol, +693 (9 × 27 + 9 × 50) ; maj-clic au four sur 10 lingots de fer : +20 au niveau 10,
0 au niveau 9 (haut fourneau) ; 5 steaks au fumoir, Chasseur 5 : +200 ; 3 pommes de terre cuites,
Fermier 10 : +6 ; palafurnace, 2 lingots de paladium, Mineur 40 : +300 ; pain fabriqué : +5 au
niveau 20, 0 au 19 ; blé mûr +1, pomme de terre au niveau 0 : 0, betterave au 25 : +8, blé pas mûr :
0 ; vache +80, veau 0, zombie 0 au niveau 0 puis 160 au 20, zombie de spawner +4, cochon +110.

### 2026-11-15 (suite) — les minerais de NTM NEXT dans la Mine

**Demande** : « ajoute aussi la génération des minerais NTM NEXT dans la mine », puis
« également la limestone du mod NTM NEXT ».

**Constat** : la Mine reprenait déjà les placed features de NTM NEXT, mais presque toutes
commencent par l'interrupteur `overworld_ores` de son datapack, que celui de la Terre coupe : avec
lui, la Mine n'avait plus un seul minerai de NTM, calcaire compris.

**Fait** (`feat/mine-ntm`, sur la branche de la Mine) : `tools/mine_ntm_ores.py` lit les placed
features dans le jar de NTM NEXT 1.0.3 et en écrit 43 copies sans cet interrupteur (le coltan garde
le sien), chargées seulement avec NTM ; le tag `mine_mod_ores` les reprend, strates d'abord. Le gaz
du gneiss s'ajoute ; l'australium (anneau de 350 à 700 blocs du centre), les gisements de bedrock et
de pétrole et les poches de gaz restent dehors. CONTENU_DOHY.md, « La Mine ».

**Vérifié en jeu** (client de CI avec NTM NEXT 1.0.3 et un datapack qui coupe `overworld_ores`,
comme la Terre) : sur 49 chunks autour de l'arrivée, 823 blocs de calcaire, 965 d'uranium, 1 492 de
titane, 2 568 de tungstène, 1 845 de plomb, 4 089 de lignite… et les strates (hématite 7 239,
malachite 6 616) ; dans trois chunks neufs de l'overworld, aucun minerai de NTM (l'interrupteur
joue), seulement les strates qu'il ne commande pas.

### 2026-11-15 (suite) — la Mine toutes les cinq heures

**Demande** : « bug : la mine ne se régénère pas toutes les 5h et c'est seulement la box
d'apparition qui se reset pas la dimension ». Choix du joueur : **une mine neuve toutes les cinq
heures** (5 h, 10 h, 15 h, 20 h et 1 h), un redémarrage ne touchant plus à rien.

**Constat** : la Mine changeait de zone une fois par jour à 5 h, comme prévu ; mais au premier
passage après chaque redémarrage du serveur, la salle d'arrivée était refaite dans la même zone.
Le joueur voyait une salle neuve au milieu de ses galeries : une remise à neuf manquée.

**Fait** (`fix/mine-5h`) : `RealClock` gagne les tranches de journée (`slotKey`,
`minutesUntilNextSlot`, `nextSlot`, testées dans `RealClockTest`) ; `MineService` change de zone à
chaque tranche, prévient 10, 5 et 1 minute avant, annonce l'heure de la prochaine remise à neuf,
et ne repose pas la salle si sa borne RETOUR est déjà là. CONTENU_DOHY.md, « La Mine » ; fiche « La
Mine ».

**Vérifié en jeu** (client de CI) : arrivée annoncée « remise à neuf à 15 h » ; redémarrage simulé
(état de `MineService` remis à zéro) : même arrivée, un bloc d'or posé dans la salle est resté ;
`/mine admin remise` : joueur ramené au spawn, nouvelle zone 20 000 blocs plus loin, salle neuve.

### 2026-11-15 (suite) — le clicker suit PalaTracker

**Demande** : « pour le clicker aide toi de ça https://palatracker.bromine.fr/clicker-optimizer ».

**Fait** (`feat/clicker-palatracker`, sur la branche des graines) : les tables de l'optimiseur sont
identiques à celles des relevés déjà portés, et ses formules à celles de DoHy. Seuls les nombres
d'exemplaires différaient, là où le wiki avait été préféré : amélioration de bâtiment 3 et 7 (au
lieu de 5 et 10), production nombreuse 2 (au lieu de 7), et les quatre catégories relevées
reprennent leur condition. 109 conditions changent dans `clicker.json` ; prix, bâtiments et Clic
Shop ne bougent pas. PALAMOD.md § 31, « L'optimiseur PalaTracker ».

### 2026-11-15 (suite) — les graines de PalaMod dans l'herbe

**Demande** : « Alors ajoute leurs drops » puis « Aide toi du wiki de paladium » (après « est-ce
que si je casse des herbes et hautes herbes je peux récupérer des graines ? »).

**Fait** (`feat/graines-herbe`, sur la branche de l'XP des minerais) : `GrassSeeds`, d'après
`EventHandlerAlchemist.FarmerDropHandler` de PalaMod, que le wiki confirme sans les chiffres :
aubergine et cerfeuil 20 %, kiwano 0,26 %, orangeblue 0,06 % par herbe cassée, chacune dès le
niveau de Fermier de sa culture (35, 60, 80, 100). Herbes, hautes herbes et fougères. Fiches
« Les cultures » et « Fermier » complétées ; PALAMOD.md, « Les graines dans l'herbe ».

### 2026-11-15 (suite) — l'XP de Mineur des minerais

**Demande** : « j'ai merged, corrige le problème d'xp du coup » (le constat de l'onglet XP : les
minerais de PalaMod ne rapportaient rien au Mineur).

**Fait** (`feat/xp-minerais`) : description dans PALAMOD.md, « L'XP de Mineur des minerais et des
particules ».
- **Minerais de PalaMod** : améthyste 12, titane 16, paladium 30, findium 75, paladium vert 90,
  trixium 140, pierre d'invocation 170 par bloc, sur l'échelle des blocs de DoHy (déduite du rythme
  de minage de `rates.csv`, qui redonne fer 12, diamant 90, débris 400). Pas de ligne pour le
  minerai de pépites d'endium, cassable seulement au niveau 100.
- **Particules du cobblebreaker** prises à la main, dès Mineur 25 : la source du wiki pour les
  minerais de PalaMod, × 0,357. Le maj-clic compte enfin, pour l'XP comme pour les succès.
- **Minerais vanilla qui ne rapportaient rien** : charbon, variantes des abîmes du cuivre, de
  l'or, de la redstone, du lapis et de l'émeraude, quartz et or du Nether.
- L'onglet XP du Mineur les montre (nouvelle section « Cobblebreaker »).

### 2026-11-15 (suite) — l'onglet XP des métiers

**Demande** : « Ajoute dans les métiers un petit onglet par métiers qui te dit quoi rapporte de
l'expérience, à quel niveau... ».

**Fait** (`feat/metiers-xp`, sur la branche de la pêche) : quatrième onglet **XP** sur la fiche de
chaque métier (`JobXpGuide`, `JobDetailView.sources`). Une ligne par source, rangée en sections
(blocs, créatures, pêche, machines, donjons et récompenses) : le gain, l'unité (« par bloc »,
« par prise », « par fournée »...), le niveau où il devient possible, en vert s'il est déjà à
portée. Tout est lu là où le jeu le prend — `job_progression.json`, constantes des gestes PalaMod,
configuration de l'agriculture, `FishingTable` — pour que l'onglet ne puisse pas dire autre chose
que ce qui est donné. Le niveau d'une ligne est le plus haut entre le seuil du gain et le verrou de
`jobs.json` sur ce qu'il demande (culture, canne, chaudron, machine). Les gains de PalaJobs sont
affichés convertis, à leur moyenne (`MinerXpEvents.exact`). Le premier titre de section donne le
bonus d'XP du joueur ; les valeurs sont celles de base. Fiche « Les métiers » complétée.
- **Constat** : les minerais de PalaMod ne rapportent pas d'XP de Mineur (voir « Points ouverts »).

### 2026-11-15 (suite) — la pêche de PalaJobs

**Demande** : « ok la pêche » (lot proposé après la relecture du wiki des métiers). Choix : les
poissons servent à l'XP et à la vente ; le mini-jeu seulement avec les cannes de Paladium ; la
canne en endium en plus. Description : PALAMOD.md, « La pêche de PalaJobs ».

**Fait** (`feat/peche`) : mini-jeu à la barre espace (zones ×1, ×2, Boost, Level-Up), quatre
raretés et leur butin d'après `FishingRegistry` de PalaJobs, huit poissons, canne en endium, XP de
Chasseur du wiki, niveaux requis, prix de vente (`data/rates.csv`, prix générés), fiche « La pêche ».
La canne en paladium perd son bonus de chance (elle ouvre le mini-jeu).
- **Pont-levis** (« et ajoute le drawbridge », même PR) : seize blocs posés ou repris au signal de
  redstone, inventaire de neuf cases ; textures et recette du dossier fourni par le joueur.

### 2026-11-15 — les textures fournies pour les bonbons

**Demande** : « Reprends les textures que je t'ai fournies pour les bonbons » ; « mon mod est
strictement privé et le dépôt aussi » (dépôt vérifié privé).

**Fait** (`feat/bonbons-textures`) : les six textures de bonbons sont celles du joueur
(`tools/candy_assets.py <dossier>` les pose ; sans dossier, il redessine les anciennes).
`candy_pink` devient `candy_purple`, `candy` devient `candy_wrapped`.

**Armures** : toutes comparées aux fichiers du joueur ; un essai avec les originales du jar de
PalaMod pour les cinq métaux et l'armure de voyage (au lieu du pack retouché, au grain plus marqué)
a été montré au joueur, qui **préfère le pack retouché** : rien ne change. Les compilations GitHub
ne démarrant plus (facturation d'Actions depuis que le dépôt est privé), le jar livré est le
précédent avec les textures des bonbons remplacées.

Rappel : la PR #130 a été
fusionnée à 7 commits sur 10 (la page ne s'était pas rafraîchie) ; la #131 a apporté les trois
derniers.

### 2026-11-14 (suite) — boss de métier, donjons V12, modèles des boss, Clic Shop, pousses

**Demandes** : le lot 3 (« Boss de métier », « Donjons façon V12 » : offrandes au spawn ; modes,
boss « Dark », nouvelles salles et mini-boss), puis pendant les captures : « Prends des textures et
models customs pour les boss, dans les wiki et fichiers à ta disposition », « corrige le fait que les
arbres du palamod ne donnent pas de pousses quand ils decay », « met directement les offres dans le
shop du clicker, sans avoir à attendre la première semaine, le premier jour et métier », et
« compile tout dans une même PR et jar ».

**Fait** (`feat/boss-metier-donjons`, une PR) :
- **Lot 3** — voir CONTENU_DOHY.md (« Les donjons façon V12 », « Les boss de métier ») : modes,
  boss Dark, salles d'élite, de piège et de survie, douze élites, six capacités ; autel des
  offrandes (spawn version 9), quatre gardiens, dix niveaux, carte du menu, fiche « Boss de métier ».
  Correctifs vus en capture : la salle forcée (`/donjon admin salle`) retombait sur l'emplacement de
  la précédente et l'effaçait (pièges et survie sans sol) ; une vague en attente sortait dans la
  salle suivante (« Vague 1/2 » chez un boss) ; Difficile en rouge (le rouge sombre se lisait mal),
  tuile Dark en tête de dragon.
- **Modèles des nouveaux boss** : les gardiens portent un modèle de boss de leur donjon, les élites
  celui d'un monstre de leur donjon, grossi comme eux (`RpgSkins.dressBoss` : un modèle de monstre
  suit l'attribut d'échelle), aux couleurs du palier ; les Dark, la texture noire de leur boss. Les
  modèles viennent des `rpgentities` du joueur, déjà portés (§ 29 de PALAMOD.md) : la table
  `rpg_skins.json` les pointe, aucun fichier nouveau. Choix sur une galerie capturée des 32 modèles
  candidats ; les élites ont pris les noms de leurs modèles (Sentinelle, Lame masquée, Frelon noir,
  Golem de braise, Golem d'améthyste, Lame ardente, Triton, Trombe).
- **Clic Shop** : un rayon incomplet se complète dès que des offres s'ouvrent (un rayon tiré avant
  le premier bâtiment restait vide une semaine ou un jour) ; un rayon vide dit quel bâtiment l'ouvre.
- **Pousses** : les feuilles de PalaMod lâchent une pousse sur vingt (Fortune : 6,25 / 8,3 / 10 %),
  comme le chêne, au lieu d'une sur 99 : un arbre n'en donnait aucune une fois sur trois.

- **Bonbons** (demandés ensuite, même PR) : les cinq bonbons de métier du wiki (vert, jaune, bleu,
  mauve, multicolore : 17 850 XP, soit 50 000 XP de PalaJobs) et le bonbon à déballer — pass du
  mois (niveaux 5, 11, 17, 21), récompense de métier du niveau 95, coffres de boss dès le palier
  50 ; fiche « Les bonbons ». Le joueur demandait de reprendre des textures existantes : elles sont
  dessinées ici, originales.
- **Wiki des métiers** (relu le 2026-11-14 : pages Mineur et Chasseur du 19/06/2026, Alchimiste du
  15/11/2025, Boss métier du 23/04/2026) : repris pour les gardiens, le soin après une minute sans
  coup et les huit heures de repos après une victoire. **Pas encore dans DoHy** : les quêtes de
  métier (trois par jour, +1 % d'XP par jour d'assiduité, divisé par deux si l'on en manque une),
  les jetons de métier (trois récompenses au choix, commune, rare ou épique), les créatures et la
  pêche des Farmlands. Les tables d'XP du wiki sont celles de PalaJobs (DoHy a sa propre courbe,
  § 1 de PALAMOD.md).

**Non vérifié en jeu** : le combat complet contre chaque gardien et chaque élite (capacités, rage)
sur le serveur dédié ; la reconstruction du spawn en version 9 sur le monde du joueur.

### 2026-11-14 (suite) — le clicker tourne joueur déconnecté

**Demande** : « Modifie le clicker pour qu'il fonctionne même joueur déconnecté » (pendant le lot 3 ;
livré avec lui, le joueur ayant demandé une seule PR et un seul jar).

**Fait** : la production du clicker est versée à la seconde réelle
(`ClickerData.paid`, sauvegardé) ; chaque seconde de jeu verse le temps écoulé, la connexion rattrape
toute l'absence au rythme des bâtiments (serveur éteint compris, trente jours au plus) et l'annonce
dans le chat (« Pendant ton absence (3 h 12), tes namuus ont rapporte … ClicCoins ») ; la
déconnexion verse jusqu'à la dernière seconde. La fiche de l'encyclopédie et PALAMOD.md (§ 31) le
disent.

**Vérifié par capture** : 3 h 12 d'absence simulée → +142 526 ClicCoins, soit 12,372 par seconde
× 11 520 s, et le message à la connexion.

**Non vérifié en jeu** : une vraie absence sur le serveur dédié.

### 2026-11-14 (suite) — pass mensuel et marché noir

**Demande** : le deuxième des trois lots (« Super passe au lot 2 ») : le **pass mensuel** (thème du
mois réel et objet exclusif au dernier niveau) et le **marché noir au spawn** (toujours ouvert).

**Fait** (`feat/pass-marche-noir`, paquets `pass/` et `blackmarket/`, description dans
`docs/CONTENU_DOHY.md`) :
- **Le pass** : `data/pass.json` (35 niveaux de 1 000 XP, pool de 22 quêtes du jour, 35 récompenses,
  douze thèmes de six quêtes) ; les quêtes avancent par `ContractApi.progress` (mêmes gestes que
  les contrats) ; bascule du jour et du mois à 5 h (`PassSeason`), récompenses atteintes et pas
  récupérées données à la fin du mois ; attachement `pass` (gardé à la mort) ; écran `PassMenu`
  (tuiles des 35 niveaux, quêtes), `/pass` et son administration ; annonces cliquables ([Ouvrir],
  [Récupérer]).
- **Les reliques** : douze objets `dohy:relic_<mois>` (icônes originales, `tools/pass_assets.py`),
  composant `dohy:relic_season` (le mois gagné), effet de niveau I en main secondaire.
- **Le marché noir** : `data/black_market.json` généré par `tools/black_market.py` (valeurs boutique
  et cotes du marché, sans boucle d'argent, vérifié en CI) ; arrivage du jour recalculé de la graine
  (marchandise volée avec grief contre la faction, contrebande, lot sans étiquette, rachat) ;
  attachement `black_market` ; écran `BlackMarketMenu`.
- **La planque** sous le pont du spawn (version 8 : reconstruit tout seul) : trappe, échelle, pièce
  basse, borne MARCHÉ NOIR (texture par `tools/dohy_assets.py`).
- **Partout** : bouton PASS de l'inventaire (à la place du concours, qui reste au menu principal),
  carte du pass dans PROGRESSION du menu principal, fiches « Le pass du mois » et « Le marché noir »
  (67 fiches), `tools/check_pass.py` et deux étapes de CI.
- **Les contrats** : objectif `PLAYTIME` (minutes de jeu) ; **`TRAVEL` comptait zéro** (le contrat
  « Parcourir des blocs à pied » n'avançait jamais) : il lit maintenant les statistiques de marche,
  de course et d'accroupi.
- `tools/dohy_assets.py` réécrivait les fichiers de langue sans les noms des soldats, des plans et
  de la touche de l'encyclopédie : ils y sont, avec ceux des reliques.

**Vérifié en jeu** (client de CI, monde de test) :
- le pass de novembre à l'ouverture (« Brumes d'automne », fin dans 16 j 9 h), 12 400 XP → niveau
  12, six niveaux récupérés (liseré vert), six à récupérer (liseré or), « Tout récupérer +6 » ;
  quêtes du jour et du mois avec leurs barres ; une quête du jour finie (« +300 XP » dans le chat) ;
- la relique en main secondaire : l'effet Chute lente apparaît ;
- **la bascule** (horloge avancée de 20 jours) : « Le pass de novembre est termine, niveau 12 / 35 :
  6 recompense(s) oubliee(s), donnee(s) maintenant », l'argent et les objets arrivent, le pass de
  décembre (« Noel », Étoile de Noël, fin dans 27 j 9 h) repart de zéro avec ses quêtes ;
- `/pass admin avancer 20` refusé tant que le mois a de la progression (« Essai d'une vraie
  bascule... »), accepté avec `confirmer` ; `/pass admin horloge` ramène au pass de novembre ;
- « Tout récupérer » cliqué dans le menu : « 12 recompense(s) recuperee(s) », douze tuiles vertes ;
- la fiche du pass, le bouton PASS de l'inventaire (la relique du mois dessus), la carte « Pass de
  novembre » du menu principal (niveau 12 / 35 et sa barre) ;
- la trappe sur le pont et son étiquette, la planque (échelle, tonneaux, bougies, lanternes
  d'âmes, la borne) ;
- le marché noir : 4 offres volées (Kraken, Solaris, les Titans), 2 de contrebande, 3 rachats ;
  achat d'un lot volé avec une faction (« Kraken finira par savoir... »), de contrebande, un lot
  sans étiquette (« Un petit lot : 32 Lingot de paladium, 8 Findium »), une revente (« 1 Epee de
  Vitalys : +122 000 $ »), la seconde refusée (« Il en a assez pour aujourd'hui »), l'offre épuisée
  marquée VENDU ;
- les mêmes gestes par les clics du menu (l'écran se rafraîchit, VENDU) : deux lots volés avec une
  faction donnent « Kraken : grief : recel : Findium » et « … : Cle Amethyste » dans l'histoire
  des guerres ; trois lots sans étiquette par jour, le quatrième refusé (« Reviens demain ») ;
- la fiche du marché noir ; le journal du serveur : « Marche noir charge : 20 offres volees, 6 de
  contrebande, 53 rachats possibles ».

**Corrigé en route** (vu dans les captures) : le titre « PASS DE NOVEMB... » (l'arrondi des glyphes ;
le titre de page rétrécit encore un peu) ; « 9 x · 8 180 $ » et la pastille « x1 » ambiguë des
cartes du receleur (« 9 pour 8 180 $ · reste 1 ») ; le lot sans étiquette seul dans sa section (avec
la contrebande) ; l'argent des niveaux 10 et 13 dans le désordre ; « Bouteille d'XP de
alchimiste » ; `/pass admin avancer` qui closait sans prévenir le vrai mois en cours (il demande
`confirmer`).

**Non vérifié en jeu** : la vraie bascule du 1er décembre à 5 h sur le serveur dédié ; les
quêtes remplies en jouant (la capture les avance par le code) ; un mois entier de quêtes du jour ;
le serveur de Minestrator.

### 2026-11-14 (suite) — encyclopédie et plans en hologramme

**Demande** : après un bilan comparé avec Paladium et NationsGlory, « Une encyclopédie en jeu, Pass
mensuel (changeant chaque mois), Plans en hologramme, Marché noir (au spawn), Boss de métier,
Donjons façon V12 ». Coupé en trois lots, une PR chacun : **encyclopédie et plans** (celui-ci),
puis pass mensuel et marché noir, puis boss de métier et donjons V12. Choix du joueur pour la
suite : pass au **thème du mois réel avec un objet exclusif au dernier niveau** ; marché noir
**toujours ouvert** au spawn, stock du jour ; boss de métier par **offrandes sur un autel au spawn**
(il arrive une heure après, dans une arène) ; donjons avec **modes Facile/Normal/Difficile, boss
« Dark », nouvelles salles et mini-boss**.

**Fait** (`feat/encyclopedie-plans`, paquets `guide/` et `guide/plan/`, description dans
`docs/CONTENU_DOHY.md`) :
- **L'encyclopédie** : `data/encyclopedia.json` (65 fiches, 10 catégories, sans accents), chargée au
  démarrage du serveur et rechargeable (`/encyclopedie admin recharger`) ; sommaire (À LIRE, puis
  les catégories) et fiche (texte, TA PROGRESSION, PLANS DE CONSTRUCTION, COMMANDES ET TOUCHES,
  VOIR AUSSI) en `MenuView` ; découverte par objet ou tag dans le sac, dimension, menu ouvert, avec
  annonce cliquable dans le chat et accueil à la première connexion ; attachement `encyclopedia`.
  Entrées : touche J, bouton « ? » de l'inventaire, section AIDE du menu principal,
  `/encyclopedie`, `/wiki`.
- **Les plans** : objet `dohy:plan` et composant `dohy:plan` (structure, taille, pose) ; sept plans
  (`Blueprints`) qui reprennent les formes vérifiées par le code des structures ; hologramme chez le
  client (`PlanRenderer`, `SubmitCustomGeometryEvent`) ; barre d'action ; menu du plan (structure,
  taille, tourner, retirer, matériel) ; `/plan` ; recette (trois papiers, un lapis-lazuli).
- **Le kit** : mise en page `MenuView.TEXT` ; un titre de carte un peu trop long rétrécit avant
  d'être coupé.
- **`tools/check_encyclopedia.py`** et son étape de CI : tout ce que nomment les fiches existe
  (voisins, objets et tags, plans, menus, dimensions, progressions, racines des commandes), textes
  sans accents, titres et lignes de carte courts.

**Vérifié en jeu** (client de CI, monde de test) :
- **les 7 plans, toutes tailles, dans les 4 sens : 64 constructions bâties à l'identique, toutes
  reconnues par la structure du jeu** (`GrinderStructure`, `CauldronStructure`,
  `GolemBoxStructure`, `BarnStructure` avec la bonne taille, `SpawnerBlueprint` au bon palier,
  `MinerPortalShape`, la réserve d'or de `GoldReserves`) ;
- au démarrage : « Encyclopedie : 65 fiches en 10 categories », sans problème signalé ;
- sommaire, fiches (texte, progression, plans, commandes, voisins), menu principal, inventaire et
  son bouton « ? », menu du plan (« 13 / 27 », « 2 bloc(s) a retirer », matériel avec barres) ;
- l'hologramme d'un grinder à moitié fait, d'un portail non chargé, d'un enclos commencé ; la barre
  d'action « Grinder · 13 / 27 blocs · 2 a retirer » ; l'aperçu blanc d'un plan tenu sur le bloc
  visé ;
- l'annonce « [Encyclopedie] Nouvelle fiche : … [Lire] » après avoir ramassé une obsidienne
  wither ;
- un clic sur la commande `/money` d'une fiche : l'écran se ferme, « > /money », le solde ; une
  commande absente de la fiche ouverte (`/op`) est refusée ; un plan déjà dans le sac n'est pas
  donné une seconde fois ;
- les couleurs de l'hologramme : blocs à poser translucides dans leur coque bleue, coques rouges
  sur les deux blocs faux du grinder, jaunes sur l'obsidienne non chargée, voile vert sur ce qui
  est en place.

**Corrigé en route** (vu dans les captures) : les titres coupés par la pastille NOUVEAU (titres
courts, et le titre de carte qui rétrécit) ; l'hologramme teinté qui assombrissait les blocs et
dont le rouge se perdait sur le grinder (coques de couleur unie) ; « HOSTILES 0 / 0 » sur la fiche
de la guerre (compté sur les douze nations) ; le cœur de la réserve d'or qui acceptait n'importe
quel bloc dans le plan (or liquide ou vide seulement).

**Non vérifié en jeu** : la touche J sur un vrai clavier (la capture ouvre les menus côté
serveur) ; le rechargement à chaud ; un plan posé à la main en survie sur un serveur dédié ; le
serveur de Minestrator.

### 2026-11-14 (suite) — la guerre des nations

**Demande** : « 1 je veux une ia réaliste et très compliqué » — les nations rivales attaquent ta
base. Choix du joueur : **toi qui fixes le rendez-vous** de l'assaut, leur objectif est de **vider
ta banque de faction**, **le terrain revient** après la bataille, et l'IA couvre **la stratégie des
nations, la tactique sur le terrain, la diplomatie et ta riposte**. Description : `docs/FACTION.md`,
lot 22l. Coupé en deux lots : celui-ci (la guerre de bout en bout) et le 22l-2 (éclaireurs, IA qui
apprend d'un assaut à l'autre, alliances, contre-offensive).

**Fait** (`feat/guerre-des-nations`, paquet `faction/war/`) :
- `NationTraits` : le caractère fixe des douze nations (agressivité, avidité, prudence, rancune,
  honneur, ruse), leur doctrine (composition de l'armée), trésor et armée de départ, leur voix.
- `WarData` (attachement `war` du joueur, gardé à la mort) : une relation par nation — hostilité,
  crainte, trésor, armée, posture (paix, menace, guerre, trêve) et échéances, mémoire (griefs qui
  s'effacent, assauts gagnés et perdus, butin, tributs) —, le coffre désigné, l'histoire, l'argent
  en route.
- `WarStrategy` : l'IA stratégique (une réflexion par nation et par demi-heure en ligne, une humeur
  cible tirée de la banque, des claims, des griefs, de l'armée, des défenses vues et de la crainte,
  approchée par tiers), l'économie des nations (revenus de leurs pays de la Terre, recrutement,
  rattrapage à la connexion), la diplomatie (ultimatum et tribut, négociation, déclaration, choix
  de l'heure, paix, cadeaux, rappels), jamais en ton absence, la fin d'un assaut (trêve,
  réparations, ELO, griefs). `WarCommand` (`/guerre`), `WarMenu` (écran kit DoHy UI).
- `SiegePlanner` : le relevé (classes de blocs : air, eau, lave, porte en bois, tendre, moyen, dur,
  à la TNT, à la TNT compacte, à l'endium, infranchissable ; marques : trop haut, dangereux,
  piège, grimpable, ton claim, claim d'autrui ; tourelles NTM et morts du siège par colonne ;
  pièges cachés selon la ruse) et un A* multi-départ sur les positions debout (marcher, nager,
  sauter, tomber, planche, creuser, faire sauter, échelle, creuser vers le bas), en tâche de fond.
  Le plan : un camp, des étapes, des obstacles (brèche à la pioche, brèche à la charge, échelle,
  échelle de descente là où l'armée se laisse tomber, pont). Replanification depuis le front,
  raccordée au chemin déjà tenu, à l'assaut seulement.
- `Siege` : le cerveau tactique — chunks tenus (`TicketController` `dohy:siege`), camp
  (tentes, feu, étendard à motifs), armée composée selon la doctrine et le plan, vagues et
  renforts, ordres par rôle (la troupe attend loin des ponts et de la lave, et plus loin quand une
  charge va sauter), obstacles levés un à un (le sapeur attend que personne ne soit à six blocs,
  colle sa charge au bloc qui la demande et court s'abriter ; l'ingénieur creuse avec la fissure,
  pose les échelles, jette des ponts de deux de large), moral (morts, étendard, brèches, coffre, ta
  mort, enlisement), coffre à tenir sans défenseur, pillage de la banque sous scellé, fuite du
  trésorier (escorte à distance, arrière-garde au coffre, échelles de descente remontées),
  retraite, retour du terrain ; soldats égarés (ils tiennent leur place, retentent, et ceux qui
  doivent rentrer filent quand personne ne les voit) ; coupé à la déconnexion et à l'arrêt.
- `Soldier` (entité `dohy:soldier`, monstre, `RangedAttackMob`) : sept rôles (`SoldierRole`),
  l'équipement de chacun (le sapeur porte la dynamite de Palamod, pas de TNT), quatre textures
  originales (générées par `tools/soldier_textures.py`), le suivi du chemin du plan (navigation
  vanilla entre des étapes rapprochées, les échelles montées et descendues à la main, un soldat à
  la fois par échelle), le tir à l'arc, le soin à la potion, pas de tir ami. Rendu :
  `client/war/SoldierRenderer` (modèle humain, armure, objets).
- `SiegeTerrain` : le registre du terrain (attachement `siege_terrain` du niveau) — blocs changés
  sans voisinage ni objet lâché, jamais un conteneur ou une machine ; retour progressif, et au
  démarrage après un arrêt brutal.
- `Sieges` : les sièges en cours, les explosions des charges (hors protection des claims, notées),
  les morts, connexion et déconnexion, arrêt du serveur.
- Ailleurs : `FactionApi` (banque sous scellé pendant un assaut, `seize`), les golems gardiens
  attaquent les soldats, un pays pris sur la carte de la Terre est un grief.

**Relu dans les jars de 26.2** (sonde) : `HumanoidMobRenderer(Context, M, float)`,
`HumanoidArmorLayer(parent, ArmorModelSet, EquipmentLayerRenderer)`, `ArmorModelSet.bake`,
`ModelLayers.ZOMBIE`/`ZOMBIE_ARMOR`, `ArmedEntityRenderState.rightArmPose` ; `PrimedTnt(Level, x, y,
z, LivingEntity)`, `ExplosionDamageCalculator` ; `ProjectileUtil.getMobArrow`,
`Projectile.spawnProjectileUsingShoot` (flèches, potions) ; `RangedBowAttackGoal`, `OpenDoorGoal`,
`GroundPathNavigation.setCanOpenDoors` ; `Attributes.SAFE_FALL_DISTANCE`, `FALL_DAMAGE_MULTIPLIER` ;
`DyedItemColor(int)`, `BannerPatternLayers.Builder.addIfRegistered`. Pas de
`Mob.shouldDespawnInPeaceful` ni de `Direction.fromDelta` en 26.2.

**Vérifié en jeu** (client de CI, serveur intégré ; forteresse de test : quatre claims, douves de
lave, muraille de pierre de six de haut, socle, donjon de fer fermé autour du coffre, 60 000 $ en
banque ; assaut des Titans lancé par `/guerre admin assaut titans`, camp raccourci à 20 s sur la
branche de capture) :
- **le plan** : 33 étapes, six obstacles (une échelle de 5 blocs, un pont de deux planches sur la
  lave, trois passages à creuser, une brèche à la TNT dans le fer), camp à 33 blocs à l'ouest du
  coffre, 82 470 cases explorées ;
- **sans riposte** : 16 soldats, aucun mort ; deux charges (1 bloc, puis 24 blocs soufflés) ; le
  coffre pris, le trésorier vide 46 500 $ sur 60 000, remonte l'échelle de descente et rentre au
  camp — « pillage », trêve des Titans affichée dans l'écran, leur trésor grossi d'autant ;
- **avec riposte** (simulée par la capture : bannière retirée, trésorier frappé pendant sa fuite) :
  « Notre etendard est tombe ! », moral de 76 à 58 ; « 46 500 $ reviennent a ta banque. Tu as
  abattu le tresorier des Titans ! », « assaut brisé : 1 soldat tombé, 150 $ de primes », +44 ELO,
  le porte-monnaie à 20 150 $ ;
- dans les deux cas, « Le terrain du siege revient comme avant » et le fort est intact ;
- **serveur dédié de la sonde** : démarre jusqu'à « Done » avec le lot ; `summon dohy:soldier`
  répond « Summoned new Soldier ».

**Corrigé en route** (vu dans les captures) :
- des morts en masse près du pont sur la lave : avec NTM, une entité en feu qui tient de la TNT
  vanilla explose — les sapeurs portent la dynamite de Palamod, et la troupe ne s'arrête plus sur
  un pont ni au bord de la lave ;
- des ponts de planches jetés en hauteur par-dessus les murs (les soldats en tombaient) : un pont
  seulement au-dessus d'un vrai vide ou de la lave ;
- la TNT qui tombait dans son cratère et soufflait trop large : une brèche par méthode, la charge
  collée au bloc et sans gravité, des puissances revues ;
- une chute de plusieurs blocs à l'aller qui fermait la retraite : les échelles de descente ;
- le trésorier bousculé au pied d'une échelle : un grimpeur à la fois, l'escorte à distance,
  l'arrière-garde ;
- de faux « coincés » pendant l'attente au point de ralliement, des replanifications en rafale
  (dont une pendant la retraite) : un soldat arrivé n'est plus bloqué, une replanification par
  minute au plus, huit par siège, à l'assaut seulement ;
- un camp dressé sur des chapeaux de champignons géants : le sol est cherché près de la hauteur
  du camp ;
- le coffre « tenu » par des soldats hors du donjon : zone de 2,5 blocs au même étage, et un
  joueur en créatif ne défend pas ;
- un siège figé à 33 de moral : renforts dès 25, et l'enlisement ;
- « Les Titans dressent son camp » : « leur camp ».

**Non vérifié en jeu** : l'ultimatum, la négociation, le choix de l'heure et les rappels (la
capture lance l'assaut par la commande d'opérateur) ; l'économie des nations hors ligne et les
échéances prolongées à la connexion ; une vraie déconnexion en plein assaut et un arrêt brutal du
serveur (le terrain rendu au démarrage) ; les charges de TNT compacte et d'endium ; les tourelles
et pièges de NTM dans le plan ; les golems gardiens contre les soldats ; archers et médecins face
à un vrai joueur ; le serveur de Minestrator.

### 2026-11-14 (suite) — la base tourne sans toi

**Demande** : « qu'ajouterais-tu pour ma partie solo ? », puis « 3 » : **ta base tourne sans toi**
— les claims restent chargés, et un rapport à la connexion. Choix du joueur : **les claims les plus
actifs**, **64 chunks au plus**, **un écran à la connexion**, et dans le rapport **la production,
l'argent, les nations et le monde**. Description : `docs/FACTION.md`, lot 22k.

**Fait** (`feat/base-sans-toi`) :
- `faction/absence/KeptBases` : un `TicketController` de NeoForge (`dohy:base`, chunks « ticking »)
  tient les claims de la faction, tous jusqu'à 64, au-delà les plus riches en blocs à données ; la
  liste vit sur le monde principal (attachement `kept_bases`) — le joueur hors ligne n'est pas
  chargé —, les anciens tickets sont jetés au démarrage et la liste reposée, puis recalée chaque
  minute ; une base sans son joueur depuis 30 jours s'endort. `/f charge [on|off]`.
- `mixin/DedicatedServerPauseMixin` (mixin « server ») : `DedicatedServer.pauseWhenEmptySeconds()`
  répond 0 tant qu'une base est tenue.
- `AbsenceReport` : relevé à la déconnexion et toutes les cinq minutes (attachement `absence` sur
  le joueur : argent, contenu des coffres et machines des chunks tenus, cours du marché, ligue,
  notation) ; à la connexion après plus de 30 min, le rapport s'écrit trois secondes plus tard
  (après les rattrapages de la connexion), s'ouvre (`AbsenceMenu`, kit DoHy UI : vignettes
  produit / consommé, cartes argent, nations, monde) et se résume dans le chat ; `/rapport`.
  `OfflineCatchUp` lui passe intérêts et prix revenus au lieu de son ancien message.
- `BaseStock` : la somme des conteneurs (`Container`) et des capacités d'objets (sans doublon de
  multibloc, sans réseau de plus de 512 cases) des chunks tenus. `AbsenceJournal` (attachement
  `absence_journal`) : gros lots des nations, catastrophes, terrains revenus, bases ennemies
  effacées. Le marché international vit maintenant serveur vide.
- `ClaimProtection` : la foudre naturelle ne tombe plus dans un claim (la base tourne la nuit sans
  personne pour éteindre un feu).

**Relu dans les jars de 26.2** (sonde) : `TicketController(Identifier, LoadingValidationCallback)`,
`forceChunk(ServerLevel, UUID, x, z, ajout, ticking)`, `RegisterTicketControllersEvent` ;
`ServerLevel.tick` garde le monde éveillé si `hasActiveTickets()` ou
`ForcedChunkManager.hasForcedChunks` ; les ticks aléatoires passent par
`ChunkMap.forEachBlockTickingChunk` ; `MinecraftServer.tickServer` se met en pause au bout de
`pauseWhenEmptySeconds()` × 20 ticks sans joueur, sans regarder les chunks forcés, et
`DedicatedServer` redéfinit cette méthode pour lire `server.properties` ; l'API d'objets est
`Capabilities.Item.BLOCK` → `ResourceHandler<ItemResource>` (`size`, `getResource`,
`getAmountAsLong`).

**Vérifié en jeu** :
- **serveur dédié de la sonde, vide** (`pause-when-empty-seconds=60`, commande d'essai qui tient un
  chunk pour un joueur fictif) : le mixin « server » s'applique ; en 110 s sans joueur, un four
  passe de 64 minerais de fer à 53 et sort 11 lingots, un blé passe de l'âge 0 à 7 (ticks
  aléatoires dans le chunk tenu) ; aucune ligne « Server empty … pausing ».
- **client de CI** (serveur intégré) : faction fondée, 4 claims, base « 4 tenus sur 4, 6 blocs à
  données » ; joueur téléporté à 5 000 blocs deux minutes : les deux fours 63 → 51, les coffres
  sous les entonnoirs 1 → 13 lingots, le blé à l'âge 7. Rapport (absence de 2 h 19 simulée, et le
  rattrapage de la connexion passé au rapport) : 24 objets produits, 26 consommés, cartes Épargne
  (+1 840 $) et Prix de vente, Marché international (4 gros lots), Lingot d'or −15 %, Poudre à
  canon +13 % (noms traduits chez le client), Events (aucun manqué, prochain : Boss 18 h), au
  monde le séisme de magnitude 6,8 ; le sous-titre dit que le serveur n'a tourné que 3 min de
  l'absence (le client venait de démarrer). `/f charge` et `/rapport` justes.
- Deux pièges de la capture, pas du code : le relevé périodique (toutes les cinq minutes, joueur
  connecté) écrasait le départ simulé — la capture tient le joueur « absent » ; et
  `/catastrophes admin seisme` refuse une distance de plus de 200 blocs.

**Non vérifié en jeu** : une vraie déconnexion suivie d'une reconnexion sur le serveur de
Minestrator (le rapport a été écrit par les mêmes fonctions, appelées par la capture) ; une base de
plus de 64 claims (le tri par machines et coffres) ; une base avec des machines de NTM ou de Create
(lues par la capacité d'objets) ; la foudre refusée dans un claim.

### 2026-11-14 — les catastrophes de la Terre

**Demande** : « Et côté Terre ? », puis « 3 » : **les catastrophes de la Terre** — séismes,
éruptions, ouragans, mousson, selon le lieu et la saison, annoncés et visibles sur l'atlas. Choix
du joueur : des dégâts **qui reviennent** (« Oui, puis il revient »), **des ressources** à aller
chercher, **les quatre d'un coup**. Description : `docs/CONTENU_DOHY.md`, « Les catastrophes ».

**Fait** (`feat/catastrophes`) :
- `tools/earth_disasters.py` → `data/dohy/earth/disasters.json` : 27 volcans actifs (posés sur la
  terre de la grille, à 30 km au plus du sommet réel ; le Krakatoa retiré), 23 zones sismiques
  (lignes de failles et de fosses), 6 bassins cycloniques avec leur saison, leur latitude de
  recourbure et leurs zones de naissance, 6 régions de mousson, les réglages.
- `earth/disaster/` : `Disasters` (le tirage toutes les 20 s, les départs, la météo voulue, la lave
  sans feu, les cultures de la mousson, `/catastrophes`), les quatre familles `Quake`, `Eruption`,
  `Hurricane`, `Monsoon`, `Volcanoes` (les cônes à l'arrivée des chunks), `Floods` (l'eau qui monte
  d'un seul tenant), `DisasterTerrain` (relevés par chunk, retour à 3 h écrit sur disque, en deux
  passes sans voisinage, chunks revendiqués et blocs posés par un joueur épargnés), `LocalWeather`
  (la pluie et l'orage d'un seul joueur), `DisasterNet` (la liste pour l'atlas et l'alerte ; la
  secousse, la cendre et le vent).
- Client : `DisasterClient` (la caméra qui tremble, le brouillard et la couleur de la cendre, le
  vent appliqué au joueur), le calque **CATASTROPHES** de l'atlas (zone, anneau, route pointillée
  et œil d'un ouragan, triangles des volcans, croix des séismes), la ligne d'alerte clignotante sous
  la minimap.
- `EarthDeposits.oresAt` (les filons d'un point, pour la faille), marque de chunk `earth_volcano`,
  marques de volcans dans l'atlas.

**Relu dans le jar de Minecraft 26.2** (sonde) : la foudre se crée par
`EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED)` puis `snapTo` et
`setVisualOnly(true)` ; `ViewportEvent` (angles de caméra, brouillard, couleur du brouillard) et
`FogType.ATMOSPHERIC` existent ; `FluidPlaceBlockEvent` est annulable (la lave sans feu) ; le jeu a
`minecraft:sulfur`, `potent_sulfur` et `sulfur_spike` ; les blocs de couleur n'ont plus de champ
dans `Blocks` (`YELLOW_TERRACOTTA` n'existe pas) : ils se cherchent par leur nom.

**Vérifié en jeu** (client de CI avec NTM NEXT 1.0.3, cinq passes, catastrophes lancées par les
commandes d'administration) :
- **séisme** M7,4 (Russie) : 56 chunks relevés, faille de 28 colonnes, 84 blocs de minerai dans les
  parois, 124 éboulis, 954 blocs changés ; la caméra tremble, l'alerte et le chat sont justes.
- **Etna** : cône, cratère, lac de lave, soufre sur le rebord et nom, bâtis à l'arrivée des chunks.
  **Éruption** (alerte de 12 s) : cratère à y = 91, deux ou trois coulées, 232 à 241 bombes,
  brouillard de cendre, lueur la nuit. **Refroidissement** : la première passe laissait des langues
  de lave sans source (la lave des chunks pas encore figés coulait dans ceux déjà vus) ; en deux ou
  trois passages, 193 blocs de lave versée → 0 hors du cratère (3 blocs réapparus vingt secondes plus
  tard au bord du lac du cratère : il déborde, ce n'est pas un reste).
- **ouragan** Alice, catégorie 4, droit sur le joueur : pluie et orage pour lui seul, œil clair, mur,
  vent (un joueur de catégorie 4 dérivait de 13 blocs en 10 s : vent réduit d'un cinquième, et
  presque rien en l'air), feuilles et arbres arrachés, épave (coffre de trésor, tonneau de vivres,
  bois flotté). **Marée** : la première version posait des cubes d'eau seuls sur la plage et noyait
  le joueur ; puis une nappe d'un seul tenant mais en plateaux autour des bancs de sable (9 blocs
  sans voisin sur 3 261) ; enfin la rive prise un bloc au-dessus de l'eau, la nappe partie du
  rivage et la pente d'un tiers de bloc : 3 753 blocs au passage de l'œil, 627 en pente, **aucun
  sans voisin** (golfe du Bengale).
- **mousson** : la première version dépensait ses 1 500 blocs à monter l'eau au milieu de la
  rivière et la seconde marche n'arrivait jamais. Au Bangladesh : 499 blocs en une minute, 1 528 à
  la seconde marche, aucun sans voisin ; tout se retire (1 697 blocs), 17 de limon. Dans un biome
  froid (Russie), 105 blocs de crue avaient gelé et restaient en glace : le retrait enlève aussi la
  glace.
- calque **CATASTROPHES** de l'atlas (zone, route pointillée et œil, triangles des volcans), ligne
  d'alerte sous la minimap, `/catastrophes`.
- **retour** (`/catastrophes admin retour`) : quatre terrains reposés (1 601, 991, 3 598 et 5 414
  blocs), moins de 100 ms chacun ; faille refermée, coulées et plage revenues sur les captures.

**Non vérifié en jeu** : le tirage naturel sur de longues heures (fréquences, saisons des bassins) ;
le retour à trois heures réelles après un redémarrage du serveur (le mécanisme, lui, a tourné avec
`retour`, relevés relus du disque compris) ; la météo locale sur un serveur dédié et à plusieurs
joueurs (vérifiée sur le serveur intégré du client de CI) ; le rangement à l'arrêt (`fin` et arrêt
du serveur : marée et crue redescendues, lave figée d'un coup), écrit après la dernière passe avec
les mêmes fonctions que le retrait et le refroidissement vérifiés.

**Limites connues** : la marée monte jusqu'à 48 blocs autour d'un joueur ; le long de la côte, la
nappe finit là par une marche d'un ou deux blocs. L'eau montée dans un chunk que plus personne ne
charge ne redescend qu'au retour du terrain (elle ne coule pas : posée sans réveil).

### 2026-11-13 (suite 25) — bases ennemies militaires, défenses de NTM NEXT

**Demande** : « remplace les bases claim "moches" par des bases plus réalistes (silo de missiles,
bunkers, forteresse soviétique) avec des défenses de NTM NEXT ». Choix du joueur : **quatre genres**
(silo de missiles, bunker, forteresse soviétique, base radar), **tous les anciens remplacés**,
tourelles **actives et chargées** ; « en fait c'est **mettre à jour le système de raid existant** ».
Description : `docs/FACTION.md`, « Trois tailles, quatre genres militaires » et « Les défenses de NTM
NEXT ».

**Fait** (`feat/bases-militaires`) :
- `EnemyBaseStyle` : `silo`, `bunker`, `sovietique`, `radar` (une base d'avant s'affiche en forteresse
  soviétique). Le système de raid ne bouge pas : mêmes tailles, mêmes couches, même salle des
  coffres ; la pierre des couches devient du béton **du jeu** (aussi fragile), et les grandes
  tailles gagnent des parements de béton devant et derrière leurs couches, un chemin de ronde de
  béton, un parapet et du barbelé.
- `EnemyBaseBuilder` : porterie à porte blindée de NTM, miradors à projecteur (levier) et balcon de
  tir, bastion ; 18 modules de quartier (puits de lancement sous trappe, dépôt de carburant, poste de
  contrôle, casemate, tranchée, nid de mitrailleuse, mirador de bois, garage à char, place d'armes à
  l'étoile rouge, radôme, mât d'antennes, grand radar, héliport, caserne, armurerie à palettes,
  dépôt de munitions, groupe électrogène, entrepôt) ; quatre salles fortes (tablier et grande
  trappe du silo, blockhaus, donjon à l'étoile rouge, station radar).
- `NtmDefenses` : multiblocs (tourelles, radar, trappes, porte), tourelles armées / rechargées /
  éteintes, mines posées armées (et à la couleur du sol), barbelés, projecteurs ; tout par registre
  et réflexion. `EnemyBases` : recharge toutes les 40 ticks des tourelles de la base active, extinction
  au pillage et à l'abandon (et, jusqu'au retour du terrain, dans les chunks qui se chargent ensuite) ;
  le journal compte gardes, tourelles et mines.
- Onglet : carte « Ses défenses », résumés des genres sur deux lignes ; aide de la commande tirée des
  clés.

**Relu dans le jar de NTM NEXT 1.0.3** (javap) : une tourelle ne vise qu'à **30° sous l'horizon**
(35° pour le Maxwell) — d'où des tourelles basses ; portées : Friendly et Chekhov 32, Maxwell 64,
Tauon 128, Howard 250 (ces deux-là écartés : ils tireraient bien au-delà du glacis) ; batterie vidée en
100 ticks ; les cases de munitions du Maxwell sont des cases d'amélioration (on n'y touche pas) ; une
mine s'arme quand plus aucune créature n'est à portée, puis saute au passage de toute créature
vivante ; le projecteur s'allume sur un signal de redstone.

**Relu dans le jar de Minecraft 26.2** (sonde) : le tag `minecraft:dirt` ne compte plus que `dirt`,
`coarse_dirt` et `rooted_dirt` — l'herbe, le podzol et le mycélium en sont sortis. Le champ de mines
s'y fiait : les premières passes ne posaient que 0 à 7 mines par base. Le sol naturel est maintenant
nommé bloc par bloc (voir « Points ouverts » pour les deux autres usages du tag).

**Vérifié en jeu** (client de CI avec NTM NEXT 1.0.3, cinq passes, bases demandées comme un joueur,
sites choisis par le jeu) :
- avant-poste bunker : 27 gardes, 6 tourelles, 40 mines ; base silo : 51 gardes, 10 tourelles, 90
  mines ; base radar : 54 gardes, 9 tourelles, 90 mines ; forteresse soviétique : 80 gardes, 13
  tourelles dont 4 Maxwell, 160 mines (47 antipersonnel, 81 à éclats, 38 antichar). Les projecteurs
  sont allumés (13 au silo, 21 à la forteresse).
- le joueur en survie posé sur la route devant la porterie du silo : un balcon de la porterie
  (Friendly) le prend pour cible et le blesse (128 → 124 cartouches) ; à huit blocs d'un nid du silo,
  le Chekhov tire (→ 118) ; devant l'avant-poste bunker, le balcon d'angle nord-ouest (→ 125). La
  batterie reste entre 6 500 et 8 000 entre deux recharges.
- un pas sur une mine de chaque base : elle saute.
- à l'abandon, les tourelles s'éteignent ; à la forteresse, celles de chunks non chargés restent
  allumées, et le balayage les éteint quand leurs chunks se chargent.

**Non vérifié en jeu** : un raid complet contre les tourelles (dynamite, canon, wither) ; les faisceaux
des projecteurs (allumés, mais aucun bloc de faisceau relevé : leur lumière vient du projecteur
seul) ; le retour du terrain par-dessus les multiblocs de NTM (même mécanisme que pour le reste :
pose sans voisinage).

### 2026-11-13 (suite 24) — les palettes d'armement

**Demande** : « un multiblock "palettes" pour y poser des obus ou munitions, qui seront en 3D des
caisses d'armement », « compatible Create et NTM NEXT ». Choix du joueur : **palettes qui
s'assemblent** (jusqu'à 3 × 3, un stock, une pile de caisses), **obus, munitions et missiles de
NTM**, **une caisse par famille**, **16 piles par palette**. Description : `docs/CONTENU_DOHY.md`,
« Les palettes d'armement ».

**Fait** (`feat/palettes`, posée sur `feat/mine`) : stock propre à chaque palette, vue du groupe
pour les entonnoirs et les mods, pile de caisses calculée par le coin nord-ouest et envoyée au
client seulement quand elle change ; regroupement par groupes complets autour d'une palette posée
ou cassée ; rendu des caisses en géométrie propre (une image 128 × 64 dessinée par le générateur) ;
écran à défilement ; tags des familles relevés dans le jar de NTM NEXT 1.0.3 (hbm) ; tag Create
pour les machines mobiles. Relu dans les jars de Create (6.0.11 adapté) et de NTM NEXT : leurs
entonnoirs, bras, grues et convoyeurs passent tous par `Capabilities.Item.BLOCK`.

**Vérifié en jeu** (client de CI, deux passes ; la TNT ajoutée au tag des missiles pour la
capture, faute de NTM dans la CI) :
- Groupes : 3 × 3 → un groupe de 144 cases ; 1 × 3 ; seule ; 2 × 2 ; quatre en ligne → 3 + 1.
- Chargement : rien de refusé, la terre refusée ; piles justes (100 piles de missiles sur 3 × 3 :
  sept caisses géantes, dont six qui courent sur trois palettes ; 16 piles de flèches sur une
  palette : 18 boîtes, 16,5 px ; un mélange sur 2 × 2 : missiles, puis obus, puis munitions) ;
  hauteur de collision par case (24 px sous trois étages de caisses géantes, 3 px sur une palette
  nue).
- Capacité d'objets : 144 cases par une face, 16 sans face. Un entonnoir posé dessus y verse ses
  flèches (+30 en 10 s).
- Écran : neuf rangées, six visibles, compte par famille ; défilement de trois rangées.
- Casse : la palette du milieu d'un 3 × 3 rend ses 1 024 objets et rien d'autre (au premier essai,
  les 6 400 du groupe : `preRemoveSideEffects` du jeu vide le conteneur entier — corrigé) ; les huit
  restantes se regroupent (3 × 1, 1 × 2, 1 × 2, 1 × 1), leurs 6 336 objets en place.

**Non vérifié en jeu** : avec Create et NTM NEXT chargés (pas dans la CI) — la compatibilité tient
à la capacité d'objets, que leurs jars interrogent.

### 2026-11-13 (suite 23) — la Mine, uniquement sous terre

**Demande** : « comme NationsGlory, une dimension Mine, séparée de la dimension du Mineur ». Choix du
joueur : **remise à neuf toutes les 24 h**, minerais **du jeu, des mods et du PalaMod**, accès par
**la borne du spawn seulement**, **inventaire gardé à la mort**, **pas de cobblestone** (et pas de
monstres). Puis, en cours de route : « **uniquement sous terre, pas de surface** ». Description :
`docs/CONTENU_DOHY.md`, « La Mine ».

**Fait** (`feat/mine`) : `mine/MineService` — une zone de 2 000 × 2 000 par jour (une dimension ne se
régénère pas pendant que le serveur tourne : on change de terrain, pas de graine), avertissements,
évacuation à 5 h, bords, règles (drops, mort, monstres), ménage des régions passées au démarrage,
`/mine admin remise|info` ; borne MINE dans l'atrium (`SpawnBuilder` v7) ; datapack de la dimension
par `tools/dohy_assets.py` : bruit à densité constante (roche partout, galeries des carvers),
bedrock au fond et au plafond, pas de ciel ; biome sans végétation de surface (lichen,
stalactites) ; minerais des mods par tag facultatif et modificateur de biome.

**Vérifié en jeu** (client de CI) : arrivée par la borne dans la Mine ; minerais autour de
l'arrivée (charbon, fer, cuivre, or, redstone, lapis, diamant, émeraude, et les sept du PalaMod) ;
pierre cassée : rien au sol, minerai de charbon : du charbon ; mort avec 5 diamants et le niveau
10 : tout rendu, réapparition au spawn, rien au sol ; zombie refusé ; remise à neuf : le joueur
ramené au spawn, la zone suivante 20 400 blocs plus loin, sur un terrain neuf ; sortie par
`/spawn`.

**Sous terre, vérifié en jeu** : arrivée dans la salle (y = 30, lanternes, borne RETOUR en face) ;
la dimension a un plafond et pas de ciel, de y = −64 à 127 ; au-dessus de la salle, de la roche
jusqu'au bedrock (y = 124 à 127) ; sur 49 × 49 et toute la hauteur : 2,6 % d'air (les galeries),
159 blocs de lave, 7 d'eau, **aucun bloc de surface** (herbe, feuilles, bûches) ; minerais du jeu
et du PalaMod partout (3 120 charbon, 990 fer, 240 diamants, 55 émeraudes, 395 améthyste,
209 titane, 85 paladium…) ; une galerie à 14 blocs de la salle (vue de nuit : boyau de pierre,
cuivre et charbon aux parois). La diorite cassée donnait encore un bloc : le granite, la diorite,
l'andésite et le tuf ne donnent plus rien non plus.

### 2026-11-13 (suite 22) — les saisons selon la latitude

**Demande** : « un système de saisons selon la latitude, comme le mod Serene Seasons ; que la neige
disparaisse toute seule même si aucun joueur n'est connecté ». Choix du joueur : **une saison par
semaine réelle**, neige **réaliste** (durable au-delà de ~50° et en montagne, rare en France),
**cultures**, **couleurs des feuilles et de l'herbe**, **saison dans l'atlas**. Description :
`docs/CONTENU_DOHY.md`, « Les saisons ».

**Fait** (`feat/saisons`, posée sur `feat/serveur-24h`) : `season/SeasonMath` (calendrier, froid
par latitude, pousse, couleurs, noms — sans Minecraft, testé seul en CI par
`tools/SeasonMathTest.java`), `SeasonClimate` (table de décalage par bande de 16 blocs, contextes
serveur et client), `Seasons` (ancre : lundi 16/11/2026 5 h, hiver du nord ; `SeasonSync` ;
`/saison`, `/saison admin avancer|remettre`), `SeasonGround` (balayage des chunks chargés +
rattrapage au chargement, colonne entière du dessus des arbres au sol ; marque de chunk
`season_ground`), `SeasonCrops` (`CropGrowEvent.Pre`) ; mixins `BiomeTemperatureMixin` (la saison
dans `Biome.getTemperature`, privée en 26.2), `BiomeAccessor` (invocateur), `BiomeColorsMixin`
(client : herbe, feuillage, feuillage sec) ; `client/season/ClientSeasons` (synchro, paliers de
couleur : `ClientLevel.setSectionRangeDirty`, l'ancien rendu reste affiché), `SeasonColors` ;
ligne de l'atlas sous le pays.

**Vérifié en jeu** (client de CI, grille Earth24k sur un monde ordinaire, quatre passes) :
- « Saisons : Automne au nord, Printemps au sud » au démarrage le 13/11 ; décalages et noms justes
  (60° N : -0,72 en plein hiver, +0,22 en plein été ; 62° N à mi-printemps : 0).
- **Hiver rattrapé** : une forêt de bouleaux jamais chargée, ouverte en plein hiver — 6 162
  colonnes enneigées sur 6 561, aucune là où il fait doux ; la pluie y tombe en neige.
- **Printemps rattrapé, chunk déchargé** : le même coin quitté (déchargé), saison passée à l'été,
  retrouvé : **0** neige, **0** glace (au premier essai, des chunks entiers gardaient leur neige :
  un chunk pas encore servi par le jeu était oublié ; corrigé, il repasse en queue). Les 33 plaques
  posées sur des branches basses fondent aussi (deuxième correction : la colonne entière).
- **Fonte sur place** : plaines et mer gelée à 62° N, chargées ; 90 s de printemps : neige
  3 433 → 798, glace 2 242 → 524 (tout le reste là où il fait doux : ça continue).
- **Cultures** en plein hiver, pousse accélérée 30 s : blé dehors âge 0, sous verre âge 4 à 6.
- **Couleurs** relevées côté client (chêne, herbe, 60° N) : été `6BA940`/`88BB66`, automne
  `A6842C`/`99B15B`, hiver `7B9352`/`91A86B`, printemps `6CAF40`/`85BF5F`.
- Ligne de l'atlas (« Hiver j4/7 -9 °C », couleur par saison) et `/saison` (« Printemps
  (hemisphere nord), jour 4 sur 7 / Il fait 15 °C ici. Ete dans 3 j 11 h. »).

**Non vérifié** : sur la vraie carte Earth24k (biomes de WorldPainter) — les chiffres de neige
dépendent des biomes posés par la carte ; à regarder sur le serveur du joueur.

### 2026-11-13 (suite 21) — sur un serveur qui tourne 24 h/24

**Dit par le joueur** : « je joue désormais sur un serveur qui tourne 24h/24 », puis « je peux
désactiver le server pause ».

**Revu** : aucun code client hors de `client/` (ni import, ni `Minecraft.getInstance()`), aucune
hypothèse bloquante d'un seul joueur (les tableaux de l'atrium prennent le premier joueur du
spawn, c'est tout), cartes par joueur bornées au nombre de joueurs, sauvegardes de secours en
trois copies glissantes. Les vérifications en jeu de la CI tournent déjà sur un serveur dédié.

**Fait** (`feat/serveur-24h`) : un seul fuseau pour tout le mod, `RealClock.zone()`, à l'heure
de Paris par défaut (option `-Ddohy.fuseau=…`). Avant, six endroits prenaient le fuseau de la
machine : contrats et commande trixium, classement du lundi, events de faction, saisons du
trixium, dates des menus de nation et de la pierre de golem. Le journal donne l'heure retenue au
démarrage (`util/ClockReport` : `RealClock` doit rester compilable sans Minecraft, la CI le
teste seul) ; menus et docs disent « heure de Paris ». Doc : `docs/CONTENU_DOHY.md`, « Sur un
serveur dédié » (installation, heure, pause d'un serveur vide).

**Vérifié** : build vert ; `RealClockTest` étendu au fuseau (Paris sans option ou avec une option
inconnue, nom IANA, « systeme »), qui passe aussi sur une machine en UTC. Le joueur a désactivé
la pause du serveur vide (`pause-when-empty-seconds=-1`) : le monde tourne sans lui.

### 2026-11-13 (suite 20) — l'atlas

**Demande** : « je vire Xaero et tu crées ton atlas comme JourneyMap ». Choix du joueur : minimap,
grande carte plein écran, points de passage, calques DoHy ; fond : le globe d'avance et le
détail exploré. Puis : « pour les textures prends les mêmes textures que pour le palamod » —
les panneaux, boutons, polices et icônes du kit de DoHy, celui des écrans de PalaMod.
Description : `docs/CONTENU_DOHY.md`, « L'atlas ».

**Fait** (`feat/atlas`) : `earth/EarthAtlas` (le globe compressé, les lieux, les pays tenus et
la capitale, envoyés au client ; les pays tenus revus toutes les 5 s et renvoyés s'ils changent) ;
`client/atlas/` — `AtlasScanner` (relevé des chunks), `AtlasTiles`/`AtlasMap` (dalles fines et
d'ensemble, sur le disque), `AtlasGlobe` (carte politique et calque des pays tenus),
`AtlasView` (le dessin commun), `AtlasHud` (minimap, points dans le monde), `AtlasScreen` (M),
`WaypointScreen`, `Waypoints` (points et point de mort), `AtlasClient` (touches M, N, =, -).

**Vérifié en jeu** (client de CI, grille Earth24k sur un monde ordinaire) : globe reçu (256 pays
tenus par les nations, 121 lieux — ceux de NTM manquent à la CI), minimap avec coordonnées et
« France » ; grande carte au bloc près, puis à 96 blocs par pixel (le monde entier, les pays,
les gisements) ; deux points posés, visibles sur la carte et dans le monde (« Base (94 m) ») ;
dalles écrites sur le disque.

### 2026-11-13 (suite 19) — la faune revient

**Demande** : « fais également une passe sur le spawn des animaux ». Choix du joueur : il y en a
trop peu ; revoir les animaux des mods. Description : `docs/CONTENU_DOHY.md`, « La faune ».

**Constat** : les animaux paisibles viennent surtout de la génération des chunks (aucune sur une
carte faite d'avance) ; ensuite le jeu en ajoute toutes les 20 s, plafonné à une dizaine, et la
chasse vide un coin pour de bon. Animaux des mods de la partie : le Dancarok (DoHy, son propre
tirage depuis la suite 17), les pigeons de NTM NEXT (plaines et savanes, groupes de 5 à 10) et
ses sacs plastiques en mer ; aucun autre mod de la liste n'en ajoute.

**Fait** (`feat/faune`) : `world/Wildlife` — toutes les 20 s, moins de 24 animaux à 96 blocs d'un
joueur de l'overworld : deux groupes au plus, de quatre au plus, à 32-80 blocs hors de vue, tirés
dans la liste du biome (mods compris, Dancarok exclu), chaque bête selon la règle de son espèce.

**Vérifié en jeu** (client de CI) : chaque coin vidé de ses animaux puis 12 passages (4 min de
jeu) — plaine : 28 (poules, vaches, cochons, tortues de la plage voisine), plein en quatre
passages ; forêt : 27 (moutons, poules, cochons) ; désert : 21 lapins ; plaine enneigée : 26
(lapins, renards, vaches…). Plus rien au-delà de 24 : le restockage s'arrête.

### 2026-11-13 (suite 18) — la Terre : vraies mines géantes, tout selon la géographie, pétrole en nappes

**Demande** : « un gros changement sur la génération des ressources sur la Terre ». Choix du
joueur : vraies mines géantes, tout selon la géographie (charbon, fer, cuivre, zinc, quartz
compris), pétrole et gaz en nappes (NTM NEXT et Create Diesel Generators). Puis : « envoie le jar
et le datapack ».
Description : `docs/CONTENU_DOHY.md`, « Les ressources ».

**Constat** : la carte Earth24k porte déjà, posés par WorldPainter, du fer, de l'or, du diamant,
du charbon et du quartz du Nether à peu près partout (relevé sur sept régions de l'archive : 50 à
70 quartz par chunk partout, 80 fers au Brésil, 60 charbons en Chine, de l'or en Europe) : la
géographie des gisements s'y noyait.

**Fait** (`feat/terre-ressources`) :
- `EarthBodies` : nettoyage de chaque chunk à sa première visite (la liste `clear`), puis
  245 gisements géants posés à leur vraie place — mines (ellipsoïdes bosselés de trois rangs,
  allongés et tournés), cheminées de kimberlite, nappes de pétrole et de gaz, sables bitumineux,
  géodes de quartz d'AE2 —, et le pétrole des chunks de champ pour Create Diesel Generators (par
  réflexion : `OilChunksSavedData.setChunkOilAmount`).
- `EarthDeposits` : marque `earth_ground` en plus de `earth_deposits` ; un chunk servi avant est
  repris une fois (nettoyage, gisements, filons) ; blocs écrits dans les sections (172 ms par
  chunk avec `Level.setBlock`, 1 ms ainsi) ; 15 ms de service au plus par tick. Charbon, fer,
  cuivre et quartz par pays (vieux bassins d'Europe compris), les autres filons à 60 %.
- `/gisements [ressource]` ; au passage d'une frontière, les ressources du pays.
- `tools/earth_deposits.py` : la table des gisements géants, vérifiée sur la grille de la carte
  (chaque centre dans son pays, ou en mer pour les champs au large ; aucun chevauchement).
- Datapack (`datapack-terre`) : tous les minerais du jeu retirés, zinc de Create coupé, pétrole
  au hasard de Create Diesel Generators interdit dans l'overworld.

**Vérifié en jeu** (client de CI, grille Earth24k sur un monde ordinaire ; NTM NEXT n'est plus
téléchargeable par la CI, le pétrole y était remplacé par du béton noir pour l'essai) :
Kiruna — 40 % de fer dans la roche du gisement, blocs de fer brut au cœur ; bassin permien —
85 % de pétrole dans la nappe ; Jwaneng — cheminée de tuf, 430 diamants ; Tchad (aucune
ressource) — 25 chunks servis, plus un seul minerai du jeu ; Escondida — 5 604 minerais retirés
et 6 945 blocs posés en 9 chunks, 8 ms en tout. `/gisements` et les ressources par pays
répondent. Monde créé avec le datapack : il se charge (un premier essai l'avait refusé :
`neoforge:none` n'existe pas en 26.2, le zinc de Create est coupé par un `remove_features` vide), et
les minerais du jeu n'y sont plus générés (85 minerais à retirer sur 9 chunks, contre 5 600 sans
lui). Le pétrole des chunks pour Create Diesel Generators n'a pas pu être essayé (mod absent
de la CI) : appel vérifié sur le bytecode du mod (statique, `ServerLevel, ChunkPos, int`).

### 2026-11-13 (suite 17) — PalaMod : les feuilles tombent, les Dancaroks apparaissent

**Demande** : « Vérifie l'apparition des dancarok et la dégradation rapides des feuilles des arbres
du palamod ». Le joueur a **Leaves Be Gone** ; sa carte de la Terre est déjà générée.

**Constat** : les feuilles de PalaMod étaient des blocs simples (comme l'original) : elles ne
tombaient jamais, et Leaves Be Gone ne traite que les vraies feuilles. Le Dancarok n'apparaissait
que par la règle vanilla (poids 2 parmi 46) : à la génération des chunks — il n'y en a pas sur une
carte faite d'avance — et par le tirage des créatures plafonné à une dizaine de bêtes, que les
moutons et les vaches remplissent.

**Fait** (`feat/feuilles-dancarok`) :
- `PalaLeavesBlock` : vraies feuilles ; distance par les 26 voisines (les patrons sont clairsemés :
  un cinquième de leurs feuilles ne touche rien par une face), bûches et feuilles de la même
  essence seulement ; défaut « distance 1 » pour les feuilles sauvegardées avant, qui tiennent
  jusqu'à ce qu'un voisin bouge ; particules de feuilles à la couleur de l'essence. Les pixels
  transparents des quatre textures ont une teinte sombre (rendu sans découpe).
- `PalaTreeFeature` pose les feuilles avec leur distance aux bûches posées ; bûches entamées
  dans `#minecraft:logs`.
- Tag de biomes `palamod:dancarok_spawns` (plaines, tournesols, prairie, savanes,
  `#c:is_savanna`), règle vanilla au poids 3, et `DancarokSpawner` : une fois par minute, une
  chance sur huit par joueur, un sauvage à 32-64 blocs hors de vue s'il n'y en a aucun à 128.

**Vérifié en jeu** (client de CI avec Leaves Be Gone et Puzzles Lib de Modrinth) : un jacaranda
posé (97 feuilles, toutes à distance 1 ou 2) ne perd rien en 10 s de ticks aléatoires ×333 ;
abattus, le jacaranda, un chêne et une colonne aux feuilles « d'avant » sont nus **en moins de
52 ticks** ; un bouquet « d'avant » sans tronc reste, puis tombe en entier quand on en casse une
feuille ; un bouquet posé à la main reste. Bûche de PalaMod : distance vanilla 0 (le tag
`#minecraft:logs` sert bien en 26.2). Plaine : 55 animaux et 1 Dancarok à la génération ; ce
sauvage retiré, `DancarokSpawner` en pose un au premier essai, à 46 blocs, sur l'herbe ; un second
essai est refusé (un sauvage à 128 blocs).

### 2026-11-13 (suite 16) — les villes des capitales retirées

**Demande** : « supprime les structures villes ». Choix du joueur : **retirer du mod seulement** ;
les villes déjà bâties dans son monde Earth24kChaosCubed restent telles quelles (les effacer aurait
voulu dire remettre ces chunks d'origine depuis la carte, et perdre ce qu'il y a construit).

**Fait** (`feat/sans-villes`) : `EarthCities`, `CityBuilder`, `CityLayouts`, `CityMonuments`,
`CityBlocks`, `data/dohy/earth/capitals.json` et `tools/earth_capitals.py` supprimés ; plus de
pose au chargement des chunks, plus de titre d'entrée de ville ; le message de capitale et la
carte « Capitale » de l'écran des pays ne nomment plus de ville. La capitale de faction, la
conquête et la carte du spawn ne changent pas. Les marques `earth_city` (chunks) et
`earth_cities` (monde) restent enregistrées, sans rien écrire, pour que les sauvegardes qui les
portent se chargent sans erreur ; elles disparaissent à la sauvegarde suivante.

### 2026-11-13 (suite 15) — refonte : nation, marché international, notation

**Demande** : « Une petite refonte du système de factions, de pays, et des notations, avec un
marché international qui varie en gros stock ». Précisée par quatre choix : la faction est une
nation ; un stock mondial par ressource ; vente possible mais plafonnée ; notation simplifiée, qui
compte les pays et le commerce, classe face aux nations, avec des récompenses revues.
Description : `docs/FACTION.md` (lot 22j) ; chiffrage : `docs/BALANCE.md` § 6 vicies.

**Fait** (`feat/nation-marche`, sur `feat/terre-capitales`) :
- `NationRank` : six rangs selon les pays tenus, qui fixent la taxe du marché (15 à 6 %).
- Page de faction : rang, section « Territoire » (capitale, pays, cible, voisins) sur une carte
  de la Terre, carte « Marché international ».
- `faction/market/WorldMarket` et `WorldMarketMenu` : 25 ressources, cours = (R / stock)^0,6
  borné à [0,4 ; 2], paiement à l'intégrale, saturation et pénurie, achat à 2,8 × le cours
  (plancher 2,6 × la base), gros lots des nations toutes les dix minutes de jeu, retour à la
  référence, dépêches ; `/f marche`.
- `FactionNotation` / `NotationConfig` / `data/notations.json` : cinq critères (activité 20,
  économie 20, commerce 15, militaire 20, territoire 25), classement face aux douze nations (note
  tirée de la graine et de la semaine, plus leur part de pays gardés), récompenses : bourse,
  points de conquête, lots du podium, claim de la première place.

**Vérifié en jeu** (client de CI) : rangs Faction → Cité → État et taxe 15 → 14 → 12 % ; vente de
1 000 fer puis 1 000 = 24 648 $, le devis des 2 000 d'un coup ; saturation à -60 %, le marché
refuse et le fer reste en main ; achat de diamants jusqu'à la pénurie (+99 %), refus ensuite ;
boucle achat-revente : -453 304 $ ; fer bradé : achat 39 $ pièce contre une vente à 30 $ au plus ;
quatre lots de nations avec leurs dépêches ; notation : commerce 13,5 / 15 pour 1,09 M $,
territoire 6,8 / 25, 13e sur 13 ; lundi forcé : bourse 50 750 $, 102 points sur la Belgique,
volume remis à zéro ; les trois écrans.

**Non vérifié** : un vrai lundi (la bascule est forcée dans l'essai), le retour des stocks sur
plusieurs heures de jeu, et l'équilibre sur une vraie partie — le marché ajoute un débouché à la
boutique, à surveiller.

### 2026-11-13 (suite 14) — la Terre : les capitales

**Demande** : « Peux-tu pour les capitales ajouter une reproduction des villes ? », précisée en
trois temps : des villes jouables agrandies dans les capitales des pays ; « rends-les
réalistes » — le plan de la vraie ville pour les grandes ; « et bâtiment réaliste et grand ».
Description : `docs/CONTENU_DOHY.md`, « Les capitales ».

**Fait** (`feat/terre-capitales`, sur `feat/terre-pays`) :
- `tools/earth_capitals.py` → `capitals.json` : 215 capitales (Natural Earth), taille selon la
  population, style selon la région, décalage des villes qui se chevauchent.
- `CityBuilder` : le plan d'un chunk (terrain à plat, rues, îlots, parcs, immeubles, tours,
  maisons, fleuve et ponts, avenue) ; grands immeubles à cheval sur deux îlots ; six styles.
- `CityLayouts` : le plan des onze grandes capitales (fleuve, parcs, avenue, monuments placés).
- `CityMonuments` : 11 grands monuments, 11 petits (cathédrale, arc, palais, église à coupole,
  grande roue, donjon, temple, temple rond, tour de télévision, enceinte, colonne), un palais
  national pour les autres capitales.
- `EarthCities` : file des chunks, 4 000 blocs par tick, hauteur de ville gardée sur le monde,
  monument quand sa place est posée et chargée ; jamais de chargement forcé de chunk.
- Titre d'entrée, hologrammes des noms, nom de la ville pour la capitale de faction.

**Vérifié** : hors jeu, au prévisualiseur (`/home/claude/city_preview`), chaque monument, les six
styles, le fleuve et ses ponts ; en jeu (client de CI, grille Earth24k sur un monde ordinaire) :
Paris, Londres, Le Caire, Tokyo, Rome et Luxembourg posées entières en 4 à 8 secondes chacune,
monuments et noms compris, aucun bloc inconnu en 26.2, titre d'entrée. Un premier essai figeait
le serveur près de cinq minutes au Caire (relief) : la pose ne force plus aucun chargement de
chunk et dégage de haut en bas, et le même essai passe en 8 secondes.

**Non vérifié** : la carte Earth24k elle-même (relief réel, villes en montagne), et les sept
autres grandes capitales en jeu depuis les grands immeubles (elles l'étaient avant). Sur l'eau,
un grand immeuble peut n'avoir que sa moitié si l'autre îlot est noyé.

### 2026-11-12 (suite 13) — la Terre : les pays à prendre

**Demande** : « Et ensuite le 1. Pays à prendre » — ta faction revendique un pays entier de la
grille, avec une capitale ; le message de frontière dit qui le tient ; les autres pays sont tenus
par des nations rivales gérées par le jeu, prises par les events de faction ; réutiliser les
claims et la notation. (L'idée 2, des revenus de territoire, n'a pas été retenue.)
Description : `docs/CONTENU_DOHY.md`, « Les pays à prendre » ; `docs/FACTION.md`, lot 22i ;
chiffrage : `docs/BALANCE.md` § 6 novodecies.

**Fait** (`feat/terre-pays`) :
- `earth/EarthNations` : l'atlas de la partie (taille de chaque pays, son cœur, ses voisins à
  300 blocs environ, sur une grille de carreaux de 64 blocs), et le partage du monde entre les
  douze factions fictives des events par régions (k-moyennes sur le globe, tirées de la graine).
  Seuls les pays pris par des joueurs sont sauvegardés (`earth_nations`, sur le monde de la
  carte) ; la capitale, la cible et les points d'une faction vont sur le joueur (`earth_nation`).
- Capitale dans un claim ; première cible : son pays ; ensuite les voisins de ses terres, et les
  îles sans voisin. Au départ d'un event, la nation qui tient une cible est mise parmi les trois
  rivaux (`EventRun.want`) ; à la fin, l'ELO gagné devant elle compte en points ; le pays tombe
  quand son prix est atteint (200 + 37 × √cases, arrondi).
- Un claim de plus par pays ; un pays vaut quatre claims dans le patrimoine de la notation.
- Frontières : « France — Aux mains d'Arcanum · ta cible (227 / 3 200) » ; accords « d'Arcanum »,
  « des Corbeaux ». Carte du monde du spawn : pays pris en or, capitales en rouge
  (`SpawnApi.paintNations`), et le détenteur dans la barre d'action.
- Onglet « Pays » de la faction (`NationMenu`) et `/f pays` (`capitale`, `viser`, `renoncer`,
  `abandonner`, `liste`, `donner` pour les opérateurs). Dissoudre la faction rend ses pays.

**Vérifié en jeu** (client de CI, grille Earth24k sur un monde ordinaire) : partage en douze
nations (Arcanum : l'Europe, 49 pays ; Kraken : Canada et États-Unis ; Nordheim : Russie et Asie
centrale…), prix (France 3 200, Belgique 900, Russie 22 000) ; capitale refusée hors claim, posée
à Paris ; viser la Belgique refusé tant qu'on n'a pas de pays ; à chaque event, Arcanum présente
parmi les rivaux ; Boss gagné devant elle : +227 points ; Boss perdu derrière elle : rien ; KOTH
gagné : la France tombe (titre, annonce), un claim de plus ; ensuite Japon refusé (trop loin),
Bermudes (île isolée) et Belgique acceptés, 54 pays à viser, les plus proches d'abord ; carte du
spawn : la France en or, Paris en rouge ; dissolution : registre vide, carte repeinte. Les events
de l'essai sont lancés pour de bon, et leurs scores posés à la main avant la fin.

**Non vérifié** : un event joué jusqu'au bout avec la cible (la fin est la même que dans l'essai),
et la carte Earth24k elle-même (le CI n'a que la grille).

### 2026-11-12 (suite 12) — la Terre : zones irradiées et bases de lancement

**Demande** : « Avec NTM NEXT et hbmspace : 6. Zones irradiées réelles. Tchernobyl et Fukushima en
zone de radiation NTM, avec des minerais rares en récompense du risque. 7. Bases de lancement. Les
fusées de hbmspace ne décollent que depuis Baïkonour, Cap Canaveral, Kourou ou Jiuquan. » Puis :
« Et ensuite le 1. Pays à prendre » (lot suivant).
Description : `docs/CONTENU_DOHY.md`, sections « Les zones irradiées » et « Les bases de
lancement » ; chiffrage : `docs/BALANCE.md` § 6 octodecies.

**Lu dans les sources** (sans rien exécuter) : NTM NEXT 1.0.3 (`Warfactory-Official/ntm-next`)
irradie les biomes par des données (`hbm:biome_radiation` : `targets`, `rad_per_second`,
`wet_multiplier`) et les blocs par d'autres (`hbm:rad_source`) ; 1 000 RAD tuent. NTM NEXT: Space
(`Warfactory-Official/ntm-next-space`, mod `hbmspace`) fait décoller ses fusées d'un pas de tir
(`hbmspace:launch_pad_rocket`) ; ses autres lanceurs sont `transporter_rocket`,
`orbital_station_launcher` et `dyson_launcher`. Aucun des deux n'est une dépendance de compilation.

**Fait** (`feat/terre-lieux`, sur `feat/terre`) :
- `earth/EarthSites` : six lieux par latitude et longitude (`sites.json`, écrit par
  `tools/earth_deposits.py`), servis à l'arrivée des chunks (marque `earth_sites`).
- Zones : biomes `dohy:exclusion_zone` et `dohy:exclusion_core` posés sur les terres, irradiés par
  NTM NEXT via `data/dohy/hbm/biome_radiation/` (0,5 et 4 RAD/s) ; au cœur, la terre et les arbres
  morts de NTM NEXT ; au réacteur, une enceinte éventrée et un tas de corium ; cinq gisements de
  Sellafield réservés aux zones (champ `sites` des gisements).
- Bases : une aire de béton par base, et la pose des quatre lanceurs refusée ailleurs sur la carte,
  avec la base la plus proche, sa distance et sa direction.
- Un titre à l'entrée d'un lieu.
- Les centres sont ceux du chunk sec le plus proche, dans le bon pays, sur Earth24k : la centrale
  de Tchernobyl tombait dans le chunk de la Pripiat (et un premier choix en Biélorussie), Cap
  Canaveral et Fukushima en mer.

**Vérifié en jeu** (client de CI, sans NTM NEXT ni Space : ni l'un ni l'autre n'a de jar publié
que la CI puisse prendre) : les deux biomes enregistrés et posés (cœur à 10 blocs, zone à 25,
plaine hors zone, mer intacte), herbe rousse au cœur ; aire de Baïkonour (152 bétons, cercle
jaune, étiquette) ; titres d'entrée ; refus de pose loin d'une base avec « La plus proche :
Baikonour, a 4188 blocs a l'est », et pose acceptée sur l'aire — essayés avec une pierre d'aimant
inscrite comme lanceur, pour le test seulement.

**Non vérifié** : tout ce qui demande NTM NEXT — la dose réelle dans les biomes, la terre morte,
le corium, les minerais de Sellafield — et Space (les vrais blocs de lanceur, et le jar 1.0.0 du
joueur, quand les sources lues sont en 0.1.0).

### 2026-11-12 (suite 11) — la Terre : pays, saut, gisements, carte du monde au spawn

**Demande** : sur la carte `Earth24kChaosCubed` (WorldPainter) de l'instance du joueur, une
génération « entre l'esprit de NationsGlory et une Terre réaliste », le joueur qui apparaît au
spawn de DoHy, une carte du monde au spawn, un trou où sauter pour être téléporté au hasard sur
la carte, et un message quand on change de pays.
Description : `docs/CONTENU_DOHY.md`, section « La Terre » ; chiffrage : `docs/BALANCE.md`
§ 6 octodecies.

**La carte, mesurée sur place** (lecture seule des régions, sur le PC du joueur) : 1 560 régions,
7,3 Go, jamais ouverte en jeu ; chunks à l'étape `liquid_carvers`. Un relevé terre/mer par chunk
(1 664 × 960) a été ajusté sur les côtes de Natural Earth : **projection de Miller, 68,6755 blocs
par degré, Greenwich en x = 1,33, équateur en z = 700,35**, 99,0 % de concordance hors
Antarctique (un décalage d'un demi-chunk fait déjà perdre 0,2 point). La carte n'a pas été copiée
hors du PC : seul ce relevé l'a été, pour le calage.

**Règles tenues** : la configuration de NationsGlory n'est pas publique et n'a pas été prise dans
le dossier du client ; la répartition suit les producteurs réels. La carte elle-même n'est pas
sur GitHub (7,3 Go, œuvre d'un tiers, dépôt public) : seul le datapack y est.

**Fait** (`feat/terre`) :
- `earth/` : `EarthData` (calage et grille des pays, lus du datapack avant le chargement des
  mondes), `EarthEvents` (titre au passage d'une frontière), `EarthJump` (saut en parachute sur
  une terre tirée au hasard), `EarthDeposits` (28 gisements posés à l'arrivée des chunks).
- Spawn version 6 : la dalle de la carte du monde et le puits (`SpawnBuilder.worldMap`), la
  barre d'action qui dit le pays sous les pieds. Sans carte de la Terre, le spawn ne change pas.
- `mixin/SerializableChunkDataMixin` : voir ci-dessous.
- Datapack de la carte sur la branche `datapack-terre` : calage, grille des 256 pays, retrait de
  l'or, du diamant, de l'émeraude, du lapis et de la redstone du jeu, interrupteur
  `overworld_ores` de NTM NEXT coupé.

**Le piège de la carte, trouvé en chemin.** En 26.2 (version de données 4903), l'étape
`liquid_carvers` n'existe plus : `ChunkStatus.byName` la rend `empty`, les correcteurs de données
ne touchent pas un chunk daté 4786, et le jeu **régénère par-dessus** le chunk dessiné. Essayé en
jeu sur un chunk complet recopié ailleurs à cette étape : biome changé (plaine → rivière), 53 %
de blocs identiques seulement. Avec le mixin (l'étape renommée `carvers` dans les données du
chunk, à l'entrée de `SerializableChunkData.parse` et `getChunkStatusFromTag`) : biome conservé,
97 % des hauteurs et 85 % des blocs identiques — le reste est la décoration, qui est justement ce
que l'étape demande. Un premier mixin sur `ChunkStatus.byName` n'avait rien changé : l'étape n'est
pas lue par cette méthode.

**Vérifié en jeu** (client de CI, monde ordinaire avec le jeu de données de la carte) :
- dix points du globe retrouvés dans le bon pays (Paris, Berlin, Almaty, Riyad, New York, Rio,
  Tokyo, Reykjavik ; haute mer au milieu de l'Atlantique) et aller-retour latitude/longitude ;
- spawn reconstruit en version 1006 avec la dalle (46 s), carte lisible depuis la plateforme,
  « Kazakhstan » dans la barre d'action en marchant dessus ;
- saut par le puits : lâché à 96 blocs au-dessus de la Russie, chute lente, posé sans dégât ;
- frontières : « Allemagne — Tu quittes : France », puis les eaux internationales ;
- retrait des minerais rares : aucun diamant, lapis ni or à Paris ; gisements : 1 010 diamants
  sur 81 chunks au Botswana, 380 émeraudes en Colombie, 1 326 lapis en Afghanistan.

**Non vérifié** : la carte elle-même en jeu (le PC du joueur était éteint) — son `level.dat`
WorldPainter, le temps de décoration de ses chunks, le rendu de ses côtes face à la grille ;
les 20 gisements de NTM NEXT et de Create (mods absents du client de CI : seule leur mise à
l'écart « minerai absent » a été vue) ; l'interrupteur `overworld_ores` de NTM NEXT (lu dans ses
sources, version 1.0.3, pas essayé) ; un monde sans datapack après ce lot (le spawn y repasse en
version 6, sans dalle).

**26.2, relevé** : `ChunkPos.toLong()` n'existe plus ; `SerializableChunkData.copyOf(level,
chunk).write()` rend les données d'un chunk ; `SimpleRegionStorage.write(ChunkPos, Supplier)` ;
les statuts sont `empty … carvers, features, initialize_light, light, spawn, full`.

### 2026-11-12 (suite 10) — le tracteur, ses outils, le silo et la pompe

**Demande** : « pour le tracteur et silo j'ai des fichiers et des assets à te fournir » (le
dossier du client NationsGlory), puis, la reprise de ces fichiers ayant été refusée : « d'accord,
mais cela doit être compatible avec NTM NEXT ».
Description : `docs/CONTENU_DOHY.md`, section « Le tracteur, ses outils, le silo et la pompe » ;
chiffrage : `docs/BALANCE.md` § 6 sexdecies.

**Règle tenue** : rien n'est repris du client NationsGlory — ni code, ni modèle, ni texture ; le
dossier n'a été ni ouvert ni copié. Le comportement suit le wiki public ; le modèle et la texture
sont décrits boîte par boîte dans `tools/tractor_model.py`, les icônes et les blocs dans
`tools/dohy_assets.py`.

**Fait** (`feat/tracteur-silo`) :
- **`Tractor`**, une entité conduite (même patron que le Dancarok : `PlayerRideableJumping`,
  `tickRidden`, `getRiddenInput`). Réservoir en unités, brûlé à la distance ; un outil à la fois,
  large de trois blocs, qui agit 2,4 blocs derrière : charrue, semoir, épandeur, moissonneuse.
  La moisson passe par `destroyBlock` au nom du conducteur, et `TractorEvents` (priorité la plus
  basse sur `BlockDropsEvent`) range le butin dans la trémie après que l'XP, les contrats et les
  collections l'ont lu.
- **Silo** (`SiloBlockEntity`) : 16 384 céréales. Une « vitrine » d'une demi-pile par céréale pour
  les entonnoirs et les mods, une réserve comptée derrière ; capacité d'objets, faces comme les
  machines.
- **Pompe** (`FuelPumpBlockEntity`) : une `FluidStacksResourceHandler` qui ne prend que les
  carburants de la table, offerte à la capacité de fluide (tuyaux de NTM NEXT), et qui remplit
  les tracteurs à portée.
- **NTM NEXT** : carburants `hbm:*` par la capacité de fluide des objets (bidons) et des blocs ;
  recettes de machine d'assemblage, recettes d'établi sous la condition inverse.
- Réglages : bloc `farming` et `tractor_level` de `data/agriculture.json`.
- **Trouvé en passant** : les céréales de DoHy et les cultures de PalaMod n'étaient pas dans le tag
  `minecraft:maintains_farmland`. Loin de l'eau, la terre labourée redevenait de la terre sous la
  culture, qui sautait. Elles y sont (`tools/palamod_assets.py`).

**Vérifié en jeu** (client de CI, un champ de 3 × 32 conduit au clavier, joueur en survie) :
- pose refusée au niveau 0 de Fermier, acceptée au niveau 12 ; le composant de carburant de
  l'objet est repris par l'entité, et rendu au démontage ;
- plein à la main : charbon (+250), seau de lave (+250, le seau vide reste en main), seau d'eau
  refusé ;
- pompe : par la capacité de fluide, l'eau est refusée (0 mB) et la lave acceptée ; un seau à la
  main la remplit ; elle verse ses 4 000 mB de lave dans le tracteur (+1 000 unités) ;
- labour : 96 cases sur 96, 79 unités pour 40 blocs ; semis : la semence hors climat (avoine en
  tempéré) est sautée, le maïs puis le blé sont semés ; épandage : une poudre d'os par pousse ;
- moisson : le grain dans la trémie, les semences rendues au semoir, **l'XP de Fermier créditée**
  (+140 pour 45 cultures) ; une pile reprise par l'écran ; la trémie vidée dans le silo à l'arrivée ;
- silo : entonnoir du dessus (le blé et le maïs entrent, la pierre reste), entonnoir du dessous
  vers un coffre, capacité d'objets (entrée par le côté, refus par le dessous et pour la pierre),
  achat d'un lot (16 maïs, 1 216 $ au cours du moment), prise d'une pile, « Tout déposer » ;
- touches : saut tenu six ticks → l'outil s'arrête ; le regard tourné à l'arrêt ne fait pas
  tourner le tracteur, en roulant il prend le cap ; la touche d'inventaire ouvre son écran ;
- démontage : un coup debout ne fait rien ; accroupi, tout est rendu.

**Non vérifié** : tout ce qui demande NTM NEXT installé (ses bidons, ses tuyaux sur la pompe, ses
convoyeurs sur le silo, ses sept recettes d'assemblage) — seules les capacités de NeoForge par
lesquelles il passe ont été essayées ; la marche arrière ; un silo plein ; la sauvegarde et le
rechargement d'un tracteur chargé ; plusieurs tracteurs près d'une même pompe.

**26.2, relevé** : `Mob.interact(Player, InteractionHand, Vec3)` ; `Options.hideGui` n'existe plus ;
`FluidUtil.interactWithFluidHandler` à quatre arguments est dépréciée, la variante à cinq prend un
`TransactionContext` ; `EntityType.Builder.passengerAttachments(Vec3...)` existe ; un codec de
record s'arrête à seize champs (`tractor_level` est donc à côté du bloc `farming`).

### 2026-11-12 (suite 9) — le spawn : le faire vivre, y arriver, finir le décor

**Demande** : « fais 1, 2 et 3 ensemble » — une raison de revenir au spawn (récompense, classements,
départs vers les donjons), y arriver à la première connexion et y réapparaître, et les éléments
des images d'inspiration laissés de côté.
Description : `docs/CONTENU_DOHY.md`, section « Le spawn » ; chiffrage : `docs/BALANCE.md` § 6 septdecies.

**Fait** (`feat/spawn-vie`, `SpawnBuilder` version 5) :
- **Récompense quotidienne** (`SpawnDaily`, borne RÉCOMPENSE) : une somme par jour réel, à prendre
  au spawn, sur une série de sept jours (42 000 $ la semaine au niveau global 0, même multiplicateur
  que les contrats). Pièce jointe `spawn_daily`. Pas de clé offerte : voir BALANCE.
- **Départs** (`SpawnPortals`, borne DONJONS) : les quatre donjons — la borne met la clé en main et
  ouvre le choix du palier —, les événements de faction, le profil RPG.
- **Tableaux de l'atrium** (`SpawnBoards`) : classement du concours de trixium et profil du joueur,
  recalculés toutes les cinq secondes. Le mod se jouant seul, un classement « des plus riches »
  n'aurait eu qu'une ligne : le concours a déjà ses 59 rivaux.
- **Arrivée** : un joueur de moins d'une minute de jeu est envoyé au spawn à sa connexion (pièce
  jointe `spawn_welcomed`) ; sans lit ni ancre, on y réapparaît après une mort. Les deux se coupent
  dans `data/spawn.json` (`SpawnConfig`).
- **Décor** : tapis rouge, deux bassins de brique, murs de tonneaux (qui ne s'ouvrent pas), salon à
  écran et deux bibliothèques au premier étage, jardinières et bancs au second.
- Deux pictogrammes de borne de plus (`tools/dohy_assets.py`).

**Choix à signaler** : pas de cartes aux murs (il faudrait des objets-cartes dans des cadres, donc
des entités à entretenir) — les deux tableaux tiennent ce rôle. Un joueur déjà en jeu avant ce lot
n'est pas envoyé au spawn à sa prochaine connexion : on ne l'arrache pas à sa base.

**Vérifié hors jeu** : accessibilité à pied de tous les lieux, y compris les deux nouvelles bornes,
la coursive arrière, la bibliothèque, le salon et le second étage.

**Vérifié en jeu** (client de la CI) : dans un monde neuf, le joueur arrive au spawn sans rien
faire ; la borne RÉCOMPENSE ouvre son écran, la prise crédite 2 000 $ (série 1), la seconde est
refusée ; la borne DONJONS ouvre les départs, un clic sur Talikus avec la clé dans l'inventaire met
la clé en main, range le bâton tenu à sa place et ouvre l'écran des paliers ; les deux tableaux
portent leur texte ; un tonneau ne s'ouvre pas ; une mort dans l'Overworld sans lit fait réapparaître
au spawn, et `/spawn` ramène dans l'Overworld.

**Non vérifié** : la série sur plusieurs jours réels (le changement de jour et la remise à zéro
sont écrits sur l'horloge des contrats, pas essayés) ; la réapparition avec un lit (elle ne doit
rien changer) ; un départ de donjon complet depuis le spawn puis le retour (seule l'ouverture de
l'écran des paliers est essayée) ; les événements de faction ouverts depuis la borne.

### 2026-11-12 (suite 8) — le spawn : l'intérieur d'après les inspirations

**Demande** : dix images « en inspirations » — les intérieurs d'un bâtiment brutaliste (atrium au
sol de brique avec jardinières, plafonds à caissons, galeries à mains courantes de bois, grands
escaliers à limons pleins, murs verts, verrière, plantes en pot) et une vue extérieure avec un
tablier devant l'entrée. Elles servent d'inspiration : rien n'est recopié bloc à bloc.

**Fait** (même branche `feat/spawn-silhouette`, `SpawnBuilder` version 4) :
- Atrium : sol de brique quadrillé de pierre, jardin central (massif, quatre jardinières, deux
  bancs), deux murs verts de trente blocs de part et d'autre de la lame de lumière, verdure qui
  retombe des galeries.
- Finitions : murs intérieurs carrelés (andésite polie) à assises de pierre taillée, plafonds à
  caissons croisés tous les trois blocs, garde-corps de pierre à main courante d'épicéa, lanternes
  suspendues sous les linteaux des galeries, bancs de bois.
- Escaliers : sept marches de pierre taillée (vrais blocs d'escalier) entre deux limons pleins, à
  la place des demi-marches en dalles.
- Nef : colonnes de pierre taillée, une plante en pot au pied de chacune ; stèles carrelées.
- Dehors : l'allée s'évase en tablier devant le porche.

**Vérifié hors jeu** (outil de prévisualisation local, qui sait maintenant monter les blocs
d'escalier) : tous les lieux restent accessibles à pied sans sauter ; aucune étiquette dans un bloc.

**Vérifié en jeu** (client de la CI) : construction en 12 secondes, règles, ouverture d'une box,
borne SHOP, chute, retour ; reconstruction en 6 secondes, 22 textes flottants. Vues de la nef, de
l'atrium, de la verrière, d'un escalier et des galeries contrôlées.

**Non vérifié** : le rendu à grande distance d'affichage ; la reconstruction d'un vrai spawn d'une
version antérieure gardé dans une sauvegarde ; la tenue du feuillage dans la durée n'a été vue que
sur quelques minutes (il est posé « persistant », il ne devrait pas dépérir).

### 2026-11-12 (suite 7) — le spawn : une silhouette plus proche de la référence

**Demande** : « parfait, j'aimerais qu'il ressemble à celui de la photo ». Aucune nouvelle image
n'accompagnait le message : la référence est celle du lot précédent. Le bâtiment s'en rapproche par
ses traits d'ensemble ; il reste un dessin fait ici, pas une copie bloc à bloc (la photo, petite,
ne le permettrait d'ailleurs pas).

**Fait** (`feat/spawn-silhouette`, `SpawnBuilder` version 3) :
- Masse haute : deux épaules basses et des contreforts en pente sur les flancs et à l'arrière.
- Gradins : un corbeau sous chaque débord, une couvertine sur chaque garde-corps, davantage de
  bandeaux de pierre taillée.
- Socle : deux bandes plantées en marches, tenues par des murs courbes (une seule derrière, pour
  laisser passer devant les cheminées et les cuves).
- Pylône à pilastres ; le signe « D » passe sur une dalle debout au bout des passerelles.
- Parvis : terre, herbe, épicéas et lampadaires à la place de la dalle de béton ; allée dallée.

**Vérifié hors jeu** (outil de prévisualisation local) : sans sauter, on atteint toujours les six
box, les sept bornes, les galeries, les terrasses, l'anneau, les passerelles, le toit du troisième
gradin, le belvédère et l'arrière du parvis ; aucune étiquette dans un bloc.

**Vérifié en jeu** (client de la CI) : construction en 14 secondes, règles, ouverture d'une box,
borne SHOP, chute, retour au bloc de départ ; reconstruction depuis une version marquée ancienne en
6 secondes, restes effacés, 22 textes flottants. Vues extérieures contrôlées.

**Non vérifié** : le rendu à grande distance d'affichage ; la reconstruction d'un vrai spawn de
version 1 ou 2 gardé dans une sauvegarde.

### 2026-11-12 (suite 6) — le spawn : un bâtiment brutaliste

**Demande** : après avoir vu le spawn, le joueur a joint l'image d'un bâtiment brutaliste (des
terrasses courbes empilées, une masse haute à contreforts, un anneau sur pilotis, un pylône et ses
galeries) : « j'aimerais plutôt un bâtiment comme ça avec un intérieur brutaliste ». L'image donne
le caractère ; le bâtiment est dessiné ici, il n'en est pas la copie.
Description : `docs/CONTENU_DOHY.md`, section « Le spawn ».

**Fait** (`feat/spawn-batiment`) :
- `SpawnBuilder`, version 2 : le hall ouvert, la tour et les pavillons sont remplacés par un seul
  bâtiment — trois gradins à bouts arrondis, masse haute à ailettes, anneau sur pilotis, pylône et
  trois passerelles ; dedans, nef, atrium de 46 blocs sous verrière avec les six box dans des
  niches, deux travées de bornes, deux étages de galeries, escaliers, terrasses. Parvis ovale,
  jardinières, épicéas ; les cheminées passent derrière. 313 000 blocs.
- `SpawnApi` : un spawn d'une version passée est vidé avant d'être rebâti — tout le volume où une
  version a pu bâtir, pitons compris (six tranches de x par tick).

**Vérifié hors jeu** (un outil de prévisualisation local, non versionné, qui compile `SpawnBuilder`
contre des classes factices) : sans sauter, on atteint depuis la plateforme les six box, les sept
bornes, les deux galeries, les trois terrasses, l'anneau, les trois passerelles et le belvédère du
pylône ; aucune étiquette n'est dans un bloc.

**Vérifié en jeu** (client de la CI) : construction en 14 secondes ; casse et dégâts refusés ;
22 textes flottants, 6 coffres de box ; une box ouverte avec sa clé ; la borne SHOP ouvre le shop ;
une chute ramène sur la plateforme ; `/spawn` ramène au bloc de départ. **Reconstruction** : avec
la version remise à 1 et cinq blocs étrangers posés (dont un à l'emplacement d'un ancien piton et
un dans l'atrium), le spawn est vidé puis rebâti en 5 secondes, les cinq blocs ont disparu, les box
et les bornes sont en place, 22 textes flottants (pas de double). Vues de jour et de nuit contrôlées.

**Non vérifié** : le rendu à grande distance d'affichage ; la reconstruction d'un vrai spawn de
version 1 gardé dans une sauvegarde (l'essai part d'un spawn de version 2 marqué 1).

### 2026-11-12 (suite 5) — le spawn

**Demande** : « une dimension "spawn" comme sur paladium et nationglory, où on peut ouvrir des
box, sur un thème brutaliste, industriel ». Le joueur a joint une image de spawn de serveur comme
référence d'ambiance (un complexe sur des pitons au-dessus des nuages, une plateforme ronde, un
pont, des mâts) : elle n'est pas recopiée, le lieu est dessiné ici dans le thème demandé.
Description : `docs/CONTENU_DOHY.md`, section « Le spawn ».

**Fait** (`feat/spawn`) :
- Dimension `dohy:spawn` (vide, ciel et horloge de l'Overworld, nuages à 168) ; `/spawn` et carte
  « Spawn » du menu pour y aller et en revenir (`ReturnPoint`, pièce jointe `spawn_return`).
- `SpawnBuilder` : le lieu est calculé (289 000 blocs), posé par tranches de 5 000 par tick ; sa
  version est gardée sur la dimension (`spawn_built`).
- Hall des six box, bornes (`dohy:terminal`) du shop, de la boutique, du marché, de la banque, des
  contrats, du musée et du retour, étiquettes flottantes (`dohy:hologram`).
- Règles : ni casse ni pose hors créatif, aucun dégât, retour sur la plateforme après une chute.

**Vérifié en jeu** (client de la CI) : construction en 9 secondes à la première visite, arrivée sur
la plateforme ; casser et poser refusés en survie ; 8 points de dégâts sans effet ; 21 textes
flottants et 6 coffres de box présents ; une box d'améthyste ouverte avec sa clé (lot donné, clé
prise) ; la borne SHOP ouvre le shop ; une chute dans le vide ramène sur la plateforme ; `/spawn`
ramène au bloc de départ ; le second aller est immédiat. Vues de jour et de nuit contrôlées.

**Non vérifié** : le rendu à grande distance d'affichage (le client de test voit à une centaine
de blocs) ; une reconstruction après changement de version (le vidage de l'ancien volume est écrit,
pas essayé).

### 2026-11-12 (suite 4) — les machines de l'agriculture en automates, contrats et pain d'épices

**Demande** : « enchaîne 1 et 2 » — automatiser le moulin et la machine à pain, puis brancher
l'agriculture sur les contrats et le métier de Fermier. Le joueur a validé en jeu le lot précédent
(« c'est testé, parfait ») ; le tracteur et le silo attendent des fichiers qu'il fournira.

**Fait** (`feat/agri-automatisation`) :
- `AgriMachineBlockEntity` devient un `WorldlyContainer` : six cases d'entrée, trois de sortie,
  entonnoir dessus ou de côté pour entrer, dessous pour sortir. Une sorte d'objet n'occupe qu'une
  case d'entrée. La capacité d'objets de NeoForge (`Capabilities.Item.BLOCK`,
  `WorldlyContainerWrapper`) est enregistrée pour les tuyaux des mods.
- Cycle automatique : une farine en 10 ticks, une fournée en 40, sans XP ni pain en plus. Le
  biogénérateur prend ses céréales par entonnoir. Une machine cassée rend son contenu.
- Écrans : section « Dans la machine » (charger, tout reprendre, reprendre une pile).
- Travail à la main : XP de Fermier (2 par farine, 8 à 40 par fournée).
- `ContractType.PRODUCE` et `AgriProduction` : trois contrats du jour, un de la semaine ; la
  production automatique compte pour celui qui a posé la machine. Dix commandes de trixium de plus
  (52).
- **Pain d'épices** : Fermier niveau 50, à la main seulement (`min_level` d'une fournée).

**Vérifié en jeu** (client de la CI) :
- chaîne entonnoir → moulin → entonnoir : 30 maïs, 12 blés, 6 kamuts → 10, 4 et 2 farines dans
  l'entonnoir du dessous, 1 920 FE dépensés, la terre reste dans l'entonnoir du dessus ;
- chaîne de la machine à pain : 16 farines de maïs → 16 pains, un pain de sorgho dont l'œuf est
  arrivé par la capacité d'objets ; le rayon de miel (pain d'épices) n'entre pas ; 5 200 FE ;
- capacité d'objets : terre et rayon de miel refusés, rien n'entre par dessous, rien ne sort par
  dessus ;
- biogénérateur : 20 avoines par entonnoir → 8 000 FE ;
- contrats : la chaîne seule les fait avancer (16 farines sur 120, 17 pains sur 60), l'XP de
  Fermier reste à 0 ; à la main +2 XP par farine, +12 par fournée ; contrat fini → 15 300 $ ;
- « Charger » ne prend qu'une pile par sorte et laisse la terre ; reprendre une pile, tout
  reprendre ; machine cassée → contenu au sol ;
- pain d'épices : refusé au niveau 45, cuit au niveau 50 (+20 XP), 6 → 10 PV, faim +8, effets ;
- commandes de trixium : 52, aucune répétition d'un jour sur l'autre sur 520 jours.

**Non vérifié** : un tuyau ou un convoyeur de NTM NEXT réel (la capacité d'objets répond comme à
un tuyau, mais NTM n'est pas sur la machine de test).

**À savoir** : le pool des commandes de trixium passant de 42 à 52, la commande du jour de la mise
à jour peut ne pas être celle affichée la veille.

### 2026-11-12 (suite 3) — l'agriculture, et le cours de l'heure

**Demandes** : « la partie agriculture (dans un onglet à part du palamod) », « aide toi du wiki de
nationglory », « ajoute aussi les pains et items à la vente, leurs prix doit varier chaque heure ».
Le joueur a aussi demandé, trois fois, les images du wiki : **refusé**, les sprites de
NationsGlory ne sont pas recopiés ; tout est dessiné par `tools/dohy_assets.py`. Description :
`docs/CONTENU_DOHY.md` ; chiffres : `docs/BALANCE.md` § 6 sexdecies.

**Fait** (`feat/agriculture`, posée sur `feat/serveur-trading`) :
- **Dix céréales** (neuf sous `dohy`, plus le blé) : six liées à un **climat** lu sur la température
  du biome (`Climate`), trois **OGM** qui poussent partout et ne rendent aucune semence.
- **Machine à OGM en recherche** (`GmoResearch`) : recette secrète de 9 objets en quantités
  précises, tirée du monde, du joueur et de la souche ; un essai consomme tout ; raté, il donne la
  part juste et un indice ; la recette mute après 2 000 graines. Carnet attaché au joueur
  (`AgriData`, attachement `agriculture`).
- **Moulin, machine à pain, biogénérateur** (`AgriMachineBlock`) : énergie FE de NeoForge comme le
  serveur de trading, recettes NTM NEXT sous condition et recettes d'établi sinon.
- **Dix pains** (`Bread`) et quatre effets neufs (`AgriEffects`) : vol de vigueur, dernier rempart,
  immunité, flair du mineur.
- **Élevage** : la ration passe à 4 céréales par bête (anti-arbitrage).
- **Cours de l'heure** (`economy/market/HourlyCourse`, bloc `course` de `economy.json`) : facteur
  0,7 à 1,4 par objet et par heure réelle, à la vente et à l'achat, branché dans `DynamicPrice` (donc
  shop, `/worth`, coffre de vente, autosell). Nouvelle catégorie de shop `AGRI`.
- `tools/check_agri_prices.py` en CI : aucune des 50 recettes ne paie en achetant ses ingrédients.

**Vérifié en jeu** (client de la CI, sans NTM) :
- climats : `fillbiome` plaine / taïga / jungle → tempéré / froid / chaud ; chaque semence ne se
  plante que dans son climat, les OGM partout ; une avoine posée de force en plaine reste à l'âge 0
  après 5 000 ticks et refuse la poudre d'os ;
- butin sur 300 cultures : naturelle 1,5 grain et 3,1 semences ; OGM 3 grains, **0 semence** ;
  jeune, la semence revient ; 1 500 herbes rendent une soixantaine de semences du climat local ;
- les dix pains : faim, soin (6 → 8, 9 ou 10 PV) et effets conformes ; le pain de kamut lève
  poison et wither, garde la rapidité, et un poison redonné tombe en une seconde ;
- dernier rempart : un coup de 500 laisse 2 PV, le suivant tue ; vol de vigueur II : 20 % des
  dégâts infligés ; flair : 300 pierres dans le même tick, un seul minerai ;
- élevage : 22 céréales, 5 bêtes nourries (20 céréales, 1 dose d'eau), rien sans eau ;
- machines : le biogénérateur chargé à la main alimente ses deux voisines à parts égales
  (3 400 FE chacune après 17 céréales) ; capacité d'énergie comme un
  câble (20 000 FE acceptés par le moulin, extraction refusée ; biogénérateur : insertion refusée,
  extraction simulée puis annulée sans effet, extraction validée) ; moulin : 63 maïs et 3 blés → 22 farines
  pour 2 640 FE ; les dix fournées, énergie comprise ; 200 fournées au niveau 45 → 821 pains ; à sec,
  refus ;
- recherche : refus sous le niveau 20, composition vide, objets manquants (rien de consommé) ;
  intrus → devinette ; quantité loin → fourchette ; dans la fourchette → « un peu plus » ; ingrédient
  manquant → devinette ; bonne composition → 8 graines, recette connue, +660 XP ; mutation à
  2 000 graines → nouvelle recette, carnet vidé ;
- cours : sur 20 000 heures, de 0,70 à 1,40, moyenne 1,05 ; vente de 64 pains et achat de 10 maïs
  au cours ; un grain d'OGM ne s'achète pas ; le blé (hors cours) n'est pas touché.

**Non vérifié** : un câble NTM NEXT réel et la machine d'assemblage (pas de NTM sur la machine de
test) ; le passage réel d'une heure à l'autre (le tirage est testé sur des heures simulées).

**Pas dans ce lot** : le tracteur et le silo de NationsGlory (le shop tient lieu de silo).

### 2026-11-12 (suite 2) — le serveur de trading, compatible NTM NEXT

**Demande** : « ajouter la machine "serveur" qui génère de l'argent passif et qui est compatible
avec NTM NEXT en terme de craft et d'alimentation en énergie ». Le joueur a donné le dépôt
(`Warfactory-Official/ntm-next`). Description : `docs/CONTENU_DOHY.md` ; chiffres :
`docs/BALANCE.md` § 6 quindecies.

**Fait** (`feat/serveur-trading`, posée sur `feat/notations`) :
- Premier contenu sous l'espace de noms **`dohy`** : `tech/DoHyTech`, onglet créatif
  « DoHy — machines », bloc `dohy:trading_server`.
- **Énergie** : capacité FE de NeoForge (`net.neoforged.neoforge.transfer.energy.EnergyHandler`,
  `Capabilities.Energy.BLOCK`), réception seule, journal de transaction (`SnapshotJournal`).
  C'est ce que les câbles de NTM NEXT alimentent (`PowerNetwork`, `ForeignEnergyEndpoint` :
  5 HE = 1 FE). Aucune dépendance à NTM.
- **Recette** : type `hbm:assembly_machine` sous condition `neoforge:mod_loaded`, et recette
  d'établi sous la condition inverse.
- **Production** : 9 000 $ par heure, caisse de 8 h, 4 serveurs à la fois par joueur.
- `tools/dohy_assets.py` : textures dessinées en code, modèles, états de bloc, butin, recettes,
  noms. `data/trading_server.json` pour les réglages.

**Vérifié en jeu** (client de la CI, sans NTM) : la capacité d'énergie répond sur le bloc ; une
insertion simulée puis abandonnée ne laisse rien ; l'extraction est refusée ; 100 000 FE acceptés ;
quatre serveurs produisent (17 $ en 5 s, soit 0,125 $ par tick), le cinquième attend puis prend la
place du premier une fois celui-ci cassé ; l'encaissement crédite le joueur ; casser le bloc rend
la caisse ; la recette d'établi est chargée, celle d'assemblage ignorée sans erreur.

**Non vérifié** : **tout ce qui demande NTM NEXT en jeu** — un câble NTM branché sur le serveur,
et la recette dans la machine d'assemblage. NTM NEXT ne publie pas de jar sur GitHub (artefacts
sur `repo.warfactory.co`, compilation avec un compilateur C++26), il n'a pas été monté dans la CI.
La compatibilité repose sur la lecture de ses sources (commit `05496ec4`, 2026-11-11).

**À savoir** :
- NeoForge 26.2 : l'énergie est dans `neoforge.transfer.energy` (`EnergyHandler`,
  `SimpleEnergyHandler`), avec des transactions (`Transaction.openRoot()`), plus dans
  `IEnergyStorage`. `event.registerBlockEntity(Capabilities.Energy.BLOCK, type, (be, side) -> …)`.
- Une recette de machine NTM tire son nom du dernier segment de son fichier : il doit rester
  unique entre mods (`ass.dohy_trading_server`).
- La liste des serveurs « en service » est en mémoire, vidée à l'arrêt du serveur de jeu.

### 2026-11-12 (suite) — la notation de la semaine

**Demande** : après lecture du wiki de NationsGlory, « la partie notation me convient ». Détail :
`docs/FACTION.md` § Notation de la semaine (22h), chiffres dans `docs/BALANCE.md` § 6 quaterdecies.

**Fait** (`feat/notations`) :
- `faction/FactionNotation` : une note sur 100 en sept critères (activité, économie, métiers,
  contrats, militaire, patrimoine, trésor), close le lundi à minuit **avant** la ligue (le critère
  militaire lit les victoires de la semaine, que la ligue remet à zéro). Bourse de 2 500 $ le
  point à la banque de faction.
- `faction/NotationConfig` + `data/notations.json` : plafonds, échelles, valeur du point, rangs.
- Compteurs dans les stats de la faction, préfixe `note:`. Branchements : `FactionWeekly`
  (bascule, jour joué), `FactionApi.withdraw` (retrait déduit des gains), `ContractApi.complete`
  et `TrixiumOrder.complete` (contrats).
- Écran : carte « Notation » sur la page de faction, page `FactionMenus.Notation`.

**Vérifié en jeu** (client de la CI) : faction neuve notée 2,3 ; une semaine remplie notée 47,6 ;
un retrait de 300 000 $ de la banque de faction ne change pas le critère d'économie, seulement le
trésor ; au lundi, note 48, bourse de 120 000 $ et récompense de ligue de 25 000 $ versées
(400 000 → 545 000 $), compteurs de semaine remis à zéro, critères d'état conservés ; trois lundis
d'absence donnent une seule notation ; un second passage le même lundi ne fait rien.

**Non vérifié** : la bascule un vrai lundi à minuit (les lundis sont simulés en reculant le
dernier lundi traité, comme pour la ligue). Les valeurs — 2 500 $ le point, les plafonds — sont
un premier réglage, pas le fruit d'une semaine de jeu.

**À savoir** :
- Sans faction, pas de notation : tout vit dans `FactionData`.
- Les gains de la semaine se lisent sur `lifetime_earned` du joueur, relevé au début de la
  semaine (`note:earned_start`, stocké +1 pour distinguer « pas encore relevé » de zéro).
- Les succès et les primes de niveau créditent le joueur : ils comptent dans l'économie de la
  semaine, comme une vente.

### 2026-11-12 — la commande de trixium, et le God Villager au bout de sept jours

**Demande** : « dans les contrats, ajoutes-en un pour obtenir du trixium, où l'item demandé change
tous les jours à midi », puis « ajoute aussi le God Villager issu des métiers ». Le God Villager
existait déjà (Mineur 95, une chance sur 500 000 000 par tick) ; question posée, réponse du
joueur : **le lier au contrat**. Chiffres et raisons : `docs/BALANCE.md` § 6 terdecies.

**Fait** (`feat/contrat-trixium`, posée sur `feat/musee-rares`) :
- `contract/TrixiumOrder` : une commande par jour, un objet à livrer, payée 16 trixium et 15 XP
  globale. Sa bascule est à **midi** (`trixium_order.reset_hour`), pas à 5 h.
- **L'objet du jour se calcule** depuis le numéro du jour : 42 commandes battues une fois par tour
  (`java.util.Random` semé par le numéro du tour), chacune passe une fois en 42 jours, jamais
  deux jours de suite. Rien n'est sauvegardé pour lui.
- **Livraison** depuis l'écran des contrats (section « COMMANDE DE TRIXIUM », seule carte
  cliquable de l'écran) : elle prend dans les 36 cases du sac ce que le joueur porte ; une
  livraison partielle compte.
- **Série** : sept commandes de suite appellent `GodVillager.spawn`, sans condition de niveau,
  puis la série repart de zéro. Un jour manqué remet la série à zéro et ne retire rien d'autre.
- `ContractData` : quatre champs (`order_period`, `order_progress`, `order_done_period`,
  `order_streak`). Les anciens fichiers retombent sur « rien livré, aucune série ».
- `data/contracts.json` → `trixium_order` : le pool, calibré à un quart d'heure de production.

**Vérifié en jeu** (client de la CI) : les 42 objets existent ; sur 420 jours, aucune répétition
d'un jour sur l'autre et dix tours complets ; livraison en deux fois (5 puis 5 diamants, 45 rendus
sur 50) ; 16 trixium et 15 XP à la livraison ; second clic refusé ; le lendemain, la commande
repart de zéro et la série tient ; à la septième, le God Villager apparaît et la série repart ;
après trois jours sans livrer, la série affichée est 0 et la livraison suivante la remet à 1.

**Non vérifié** : la bascule à midi **en temps réel** (les jours sont simulés en reculant l'état
sauvegardé ; l'heure elle-même vient de `RealClock`, déjà utilisé par les contrats). L'échange
avec le God Villager n'a pas été rejoué : il n'a pas changé.

**À savoir** :
- Un nom d'objet dans une carte doit faire partie d'**un seul composant** passé à
  `MenuView.text` : collé à du texte brut, il arrive en JSON à l'écran (vu à la première capture).
- Changer la taille du pool décale l'objet du jour : l'ordre dépend du nombre de commandes.
- 480 trixium par mois sans manquer un jour : entre la 10e et la 30e place du concours. À revoir
  si le concours devient trop facile.

### 2026-11-11 (suite) — le musée n'expose plus que des pièces rares

**Demande** : « mets à jour la partie Musée en faisant un tri, en ne mettant uniquement des items
rares, et pour NTM NEXT : Gadget, Fat Man, Little Boy et Heavy Mike ». Détail et tableau des
ailes : `docs/BALANCE.md` § 6 duodecies.

**Fait** (`feat/musee-rares`) :
- Le musée ne lit plus le catalogue de prix. `data/museum.json` nomme les pièces une à une, par
  aile (`wings`), avec pour chacune une ligne « où la trouver » (`hints`) affichée sur la vitrine
  vide. Cinq ailes — trésors du monde (6), trophées (6), reliques de PalaMod (11), donjons et
  pillage (9), NTM NEXT (4) — et le panneau mécène (l'œuf du dragon). 36 pièces, 37 avec l'œuf,
  contre les 176 objets du catalogue avant, 241 avec NTM.
- **NTM NEXT** : `hbm:nuke_gadget`, `hbm:nuke_boy`, `hbm:nuke_man`, `hbm:nuke_mike`. « Heavy
  Mike » est l'**Ivy Mike** de NTM (`block.hbm.nuke_mike`).
- Les sept bonus de l'ancien musée sont tous gardés, à la même valeur, répartis sur les nouvelles
  ailes. 100 XP globale par don au lieu de 25 : 3 700 XP au total, contre 4 400 avant.
- `MuseumConfig` : une aile garde la liste des pièces **qui existent dans ce jeu** (calculée au
  démarrage du serveur). Une aile sans pièce ne s'ouvre pas — c'est le cas de NTM NEXT sans NTM.
- En-tête de l'écran : pièces exposées, ailes complètes (hors mécène), XP par don. La « valeur »
  des dons disparaît, les reliques n'ayant pas de prix au catalogue.
- `tools/check_museum.py`, branché dans la CI.

**Vérifié en jeu** (client de la CI, sans NTM) : les 32 pièces vanilla et PalaMod existent toutes ;
le guichet prélève un exemplaire de chaque pièce manquante et rend le reste (3 étoiles du Nether
déposées, 2 rendues ; le blé, les diamants et les lingots de paladium rendus intacts) ; une pièce
déjà exposée n'est pas reprise ; l'aile des trophées complète donne +1,5 dégât (1,0 → 2,5), l'œuf
+2 chance ; un don de l'ancien musée (blé, pierre) reste enregistré et ne compte plus ; 12 dons
font 1 200 XP, niveau global 2.

**Non vérifié** : l'aile NTM NEXT en jeu — la machine de test n'a pas NTM. Les identifiants des
quatre bombes sont lus dans les sources de NTM NEXT 1.0.3 (`ModBlocks`, `Reg.blockItem` : l'objet
porte le nom du bloc), et le journal confirme le chemin « mod absent » (« pièces absentes de ce
jeu, ignorées : [hbm:nuke_gadget, …] », 4 ailes ouvertes sur 5). La bulle d'indice d'une vitrine
vide n'a pas été capturée (elle demande un survol).

**À savoir** :
- Un monde d'avant garde ses dons, mais **perd les bonus des anciennes ailes** : elles n'existent
  plus. Les dons qui sont encore des pièces (étoile du Nether, élytres…) comptent d'office.
- Une pièce nommée dans deux ailes n'est gardée que par la première (`Wing.resolved`).
- Une faute de frappe dans un identifiant `minecraft:` ou d'un autre mod ne se voit que dans le
  journal du serveur ; pour `palamod:`, `check_museum.py` l'arrête.
- Le 2026-11-11 vers 20 h 30 UTC, quatre runs GitHub Actions sont restés « queued » sans job
  (incident côté GitHub) : un nouveau push relance, l'ancien run reste orphelin.

### 2026-11-11 (suite) — les caisses regroupées dans les six boxes de PalaMod

**Demande** : « mettre à jour les loot box en regroupant toutes les caisses dans celles du
PalaMod ». Deux questions posées, deux choix du joueur : **six boxes, six butins** (plutôt que
trois boxes et trois habillages) et **la roulette gardée**. Détail : `docs/PALAMOD.md` § 33,
`docs/BALANCE.md` § 6 quater, octies et nonies.

**Fait** (`feat/boxes-six`) :
- `data/crates.json` : six tables sous l'identifiant de la box. Améthyste, paladium et endium
  reprennent telles quelles les caisses commune, rare et légendaire ; Saharia (1 M, le pillage),
  Halloween (20 M, la chasse et les withers) et Trixium (50 M, le voyage et l'endium) sont neuves.
  `tools/crate_values.py` : les six rendent de 84,5 à 90,3 % de leur prix. Les trois neuves ont
  reçu ensuite leurs lots **NTM NEXT** (« et les loot de NTM NEXT dans ces box ? ») : plutonium,
  lithium et pièces de machine pour Saharia, contrôleurs et moteurs en desh pour Halloween et
  Trixium, 14,5 % du tirage, répartis entre les classes.
- Six clés (`crate_key_<box>`), l'illustration de chaque box de PalaShop. `BoxKind.crate()` : une
  box ouvre sa propre table.
- Boutique : la section CAISSES disparaît ; BOXES (clés et roulette) et COFFRES À POSER.
- Sources de clés : donjons (Trixium à partir du palier 60), boss d'événement (Halloween, 1 %),
  **bases ennemies pillées (Saharia)**. Marché : les six clés au rayon.
- Un monde d'avant : alias de registre pour les trois anciens objets, conversion des compteurs,
  anciens noms compris par `/crate`.

**À savoir** :
- `DeferredRegister.addAlias(ancien, nouveau)` (sondé) : une pile sauvegardée sous l'ancien
  identifiant se recharge sous le nouveau. À poser dans un bloc `static` après les enregistrements.
- `tools/check_assets.py` lit les noms d'objets **en toutes lettres** dans `registerItem("...")` :
  un nom composé (`"crate_key_" + ...`) est lu « crate_key_ » et le contrôle échoue.
- Les non-empilables d'un lot (`count` > 1) partent pile par pile (`Crates.give`) : garder leur
  nombre petit. La pierre de capture, l'enderchest de poche et les pierres légendaires en sont.

### 2026-11-11 (suite) — des ruines à spawner dans la dimension du Mineur

**Demande** : « dans la dimension mineur, ajoute des structures communes dans lesquelles on peut
trouver des spawners (sorcière, squelettes, zombie, vaches, cochon, creeper) ». Détail :
`docs/PALAMOD.md` § 18 « Les ruines à spawner », `docs/BALANCE.md` § 6 undecies.

**Fait** (`feat/dimminer-spawners`, par-dessus `feat/bases-refonte`) : `MinerRuinFeature`, deux
features enregistrées (`palamod:miner_ruin` en surface, `palamod:miner_crypt` sous terre), six
créatures et six dessins ; placements et biome dans `tools/palamod_assets.py`. Les monstres nés d'un
spawner sont admis dans la dimension (`DimMinerEvents.onJoin`, `Mob.getSpawnType()`). Le marteau des
cavernes prend aussi la vache, le cochon et le creeper.

**À savoir** :
- Un spawner se configure en génération par `spawner.getSpawner().load(null, pos, TagValueInput…)`
  avec un `SpawnData` encodé par son codec (`NbtOps`) : c'est le seul moyen d'y mettre des
  `custom_spawn_rules`. `setEntityId` ne pose que la créature. Niveau `null` : sinon le spawner
  demande un `sendBlockUpdated` en pleine génération.
- En génération, ne pas appeler `BlockEntity.setChanged()` (charge le chunk, risque d'interblocage).
- La dimension a `monster_spawn_light_level` et `monster_spawn_block_light_limit` à 0 et une
  lumière du ciel de 4 : sans règles propres, un spawner de monstres n'y marche que sous un toit, et
  un spawner de bêtes jamais (il leur faut plus de 8 de lumière et de l'herbe).
- **`custom_spawn_rules` ne marche pas sous terre dans une dimension de nuit** : mesuré, 0 case
  valide sur 98 dans une salle fermée (lumière de bloc 3, ciel 0) avec des plages 0 à 15, contre 57
  à 95 sur 98 en surface. La règle lit la lumière du ciel assombrie (négative sous terre la nuit),
  et le codec refuse une plage hors de 0 à 15. D'où : règles propres en surface, règles ordinaires
  sous terre. Le symptôme : un spawner qui flambe, `Delay` bloqué à 0, et rien qui apparaît.
- Tester le marteau des cavernes demande Chasseur 25 (`JobGateEvents`) et une session de
  dimension active (`DimMinerEvents.onBreak`) : sans eux, `destroyBlock` rend faux sans autre signe
  qu'un message dans le chat.

### 2026-11-11 (suite) — la refonte des bases ennemies

**Demande** : « une grosse refonte des bases ennemies, plus complexes à raid, plus grosses et avec
des designs variés, la présence de machines comme boîtes à golem, cobblebreaker, grinder… des bases
de type farm, stockage, démonstration de puissance… », puis « un système de régénération du terrain
après la fin d'un raid, environ 5 min ». Détail : `docs/FACTION.md` § Bases ennemies (22g).

**Fait** (`feat/bases-refonte`, par-dessus `feat/marche`) :
- `EnemyBaseStyle` : cinq genres (citadelle, domaine agricole, entrepôt, usine, démonstration de
  force), choisis dans l'onglet ou par `/f base generer [1-3] [genre]` ; `EnemyBase.style`.
- `EnemyBaseTier` agrandi (61, 93 et 129 blocs de côté ; 40 000, 200 000 et 800 000 $) ;
  `EnemyBaseBuilder` réécrit : douve, enceinte à couches, porterie, quartiers tirés au sort, seconde
  enceinte, fossé, spikes, salle forte propre au genre. Dix-neuf modules de quartier ; grinders et
  boîtes à golem **montés** (vérifié par `GrinderStructure` / `GolemBoxStructure.isComplete`).
- `EnemyBaseRegen` : relevé du terrain avant le chantier (`<monde>/dohy/bases/<x>_<z>.terrain`),
  retour du terrain 5 minutes après le pillage ou l'abandon, par tranches de 15 ms par tick.
- Cinq tables de butin de quartier (`chests/enemy_vrac`, `_grenier`, `_entrepot`, `_atelier`,
  `_arsenal`), générées par `tools/palamod_assets.py`.

**À savoir** :
- Les blocs de la boîte à golem s'appellent `guardian_box_block` et `guardian_box_frame`, pas
  `golem_box` : `EnemyBaseBuilder.state(chemin, repli)` pose le repli sans rien dire si le nom est
  faux. Le relevé des captures (`ShotBridge.survey`) compte les structures complètes : s'y fier.
- `FactionApi.claimAt` rend `ClaimOwner.NONE` pour un chunk **non chargé** : après la livraison
  d'une base (tickets relâchés, joueur à 9 000 blocs), c'est normal, pas un claim perdu.
- Poser un bloc sans effet de bord : `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE |
  UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS | UPDATE_SKIP_ON_PLACE` (sondé le 2026-11-11) — sans le
  troisième, remplacer un tonneau à table de butin tire son butin et le jette au sol.
- **Retour du terrain, vérifié** : comparaison bloc à bloc d'un carré de claims avant le chantier et
  après le retour (6,8 M de blocs) — 463 écarts, tous du monde qui vit (varech qui pousse, colonnes de
  bulles, lave qui coule) ; trois demandes réelles pillées puis effacées, balayage serveur sans aucun
  reste. **Une fois sur quatre** (capture 44, une seule passe à l'époque), l'image d'après montrait
  encore un chunk de la base ; non reproduit ensuite, et le serveur n'avait rien gardé les autres
  fois. Cause non trouvée. Depuis : seconde passe, et le journal donne les blocs reposés à chaque
  passe et les chunks revendiqués laissés (`Terrain de la base des … revenu : …`). Si un morceau
  reste affiché en jeu, regarder cette ligne, puis s'éloigner et revenir (le client recharge le chunk).
- Le harnais de captures abandonnait à 9 000 ticks : monté à 30 000 sur `tmp/ui-shots43`. Un chantier
  synchrone gèle le serveur plusieurs secondes : attendre sa fin (`ShotHarness.until`) avant la
  capture, sinon les images sont décalées d'une scène.

### 2026-11-11 (suite) — le marché

**Demande** : « un marché remixé pour le solo ». Le Market de Paladium est un hôtel des ventes
entre joueurs, dont le jar ne contient que l'écran : rien à porter, tout à concevoir. Choix du
joueur (quatre questions) : **hôtel des ventes simulé**, **raretés de PalaMod** et **clés et
boxes** à l'achat, **aucune vente**. Détail : `docs/PALAMOD.md` § 34, `docs/BALANCE.md` § 6 decies.

**Fait** (`feat/marche`, par-dessus `feat/cles-objets`) : `fr.atraxterra.dohy.auction` — douze
annonces par jour en quatre rayons, tirées de `data/auction.json` (`tools/market_offers.py`, 89
offres cotées), recalculées de la graine du monde et du jour ; achat, stock, renouvellement payé ;
`/market`, carte du menu, `/dohy reload`. Le paquet s'appelle `auction` parce que `economy.market`
est déjà la pression de vente du shop.

**À savoir** : un nom d'objet envoyé à un écran passe par `MenuView.text(Component)`, qui rend
une chaîne marquée que le client traduit. Lui coller du texte (« x3 ») la casse et le titre sort
vide : composer le `Component` d'abord. Et la branche de captures doit **patcher** `build.gradle`
(la ligne `programArguments`) au lieu de reprendre l'ancien fichier, sinon un fichier de données
ajouté par le lot n'est pas copié dans le jeu.

### 2026-11-11 (suite) — les clés de caisse en objets

**Demande** : après les boxes, le joueur a retenu deux suites sur quatre proposées : les clés en
objets, et un marché remixé pour le solo (lot suivant). Choix du joueur : **tout en objets**, le
compteur ne sert plus qu'à la conversion.

**Fait** (`feat/cles-objets`) : `CrateKeyItem`, `CrateKeys` (compter, prendre, donner,
convertir), trois icônes tirées de PalaShop ; boutique, roulette, boxes et `/crate` passent par
`CrateKeys`. Clés en butin : coffre de la note des donjons, boss d'événement (`BALANCE.md`
§ 6 nonies). Détail et vérifications : `docs/PALAMOD.md` § 33.

### 2026-11-11 (suite) — les boxes animées de la boutique

**Demande** : « que me conseilles-tu pour mon mod ? », puis « la boutique », puis, parmi quatre
pistes, « boxes animées », avec la consigne de retenir que le joueur joue **uniquement en solo**
(notée en tête de ce fichier). Le mod d'origine, PalaShop 7.8.0, était dans le client Paladium du
joueur. Détail : `docs/PALAMOD.md` § 33, `docs/BALANCE.md` § 6 octies.

**Fait** (`feat/boxes`) : `palamod/box` — six blocs à poser (améthyste, paladium, endium,
saharia, trixium, halloween) qui ouvrent les caisses de DoHy avec les mêmes clés. Le coffre animé
est une créature immobile tenue par la block entity et dessinée par le rendu des monstres de
donjon ; le lot se montre au-dessus (`Display.ItemDisplay`) au repère `open` de l'animation.
`Crates.pull` sépare le tirage de sa présentation (roulette ou box). Section BOXES de la boutique
(25 000 $). `tools/rpg_entities.py` prend le jar PalaShop en troisième argument ;
`tools/palamod_assets.py` réduit les vignettes en icônes.

**Rendu** : les rayons d'ouverture sont une boîte translucide dans une coque retournée. Dessinés
comme le reste (découpe, sans tri des faces), ils sortaient en blocs pleins. Les os lumineux d'un
modèle (`glow` dans `entity/index.json`) passent maintenant par une seconde passe, translucide, en
pleine lumière, sans les faces qui tournent le dos à la caméra (`RpgEntityModel.drawGlow`).
Seules les boxes en déclarent : les monstres de donjon ne changent pas.

**Vérifié en jeu** par captures, sans mod de rendu puis avec les Crankshaft et Sodium du joueur :
repos, quatre ouvertures, rayons de jour et de nuit, vrai clic du client, achat d'une clé, refus
sans clé, casse en pleine ouverture, section de la boutique. **Non vérifié** : les sons (pas de
carte son en CI), l'achat d'une box depuis la boutique, le rechargement d'un monde avec une box
posée — à regarder en premier si le joueur signale quelque chose.

**À savoir** : la machine de captures a ses paquets graphiques déjà installés ; l'étape `apt` du
workflow `ui-shots` a bloqué onze minutes un jour où les dépôts d'Ubuntu ne répondaient pas, et
n'est plus lancée que si `Xvfb` manque (branche de captures uniquement).

### 2026-11-11 (suite) — monstres de donjon invisibles chez le joueur : Crankshaft

**Signalement** : « pour les mobs des donjons rien n'a changé ». Le jar était le bon (65 modèles
chargés au journal du serveur). L'instance du joueur a **Crankshaft 1.6.0** (dérivé de Flywheel,
Vanillin embarqué), qui dessine les créatures vanilla par instances et n'émet jamais
`RenderLivingEvent.Pre`. Reproduit en CI en chargeant ce jar, puis corrigé par
`client/rpg/FlywheelCompat` (voir `docs/PALAMOD.md` § 29). Second signalement, « textures
buggées » : **Sodium** redessine chaque boîte de modèle avec sa propre découpe et ignore les
faces remplacées ; `RpgEntityModel` écrit maintenant ses sommets lui-même. Les deux défauts ont
été reproduits puis corrigés en CI avec les jars du joueur (`ci-mods/` sur la branche de
captures ; le harnais passe l'écran d'avertissements de NeoForge). **À retenir** : un rendu qui marche
en CI peut ne rien faire dans le modpack du joueur ; son instance Prism est lisible
(`mods`, `logs/latest.log`) et c'est là qu'il faut regarder d'abord.

### 2026-11-11 (suite) — le contrôleur de spawners

**Demande** : « ajoute la partie spawner controller et met à jour les recettes et mécaniques
associés en t'aidant des fichiers et du wiki ». Le mod d'origine, PalaSpawner 7.0.0, était dans
le client Paladium du joueur ; les plans des quatre structures et les recettes sont dans PalaMod
(`modules/aspawner`). Détail : `docs/PALAMOD.md` § 32 (et § 13 mis à jour), `docs/BALANCE.md`
§ 6 septies.

**Fait** (`feat/spawner-controller`) : les quatre obsidiennes infusées, le contrôleur (deux
modes, quatre cases d'amélioration), les quatre améliorations, leurs neuf recettes d'origine ;
`SpawnerBlueprint` (plans recopiés, quatre sens, diagnostic du bloc manquant) ; l'état `linked`
du spawner customisé. `MachineMenu.Buttons` et `MachineKitScreen.Button` : une machine peut
maintenant avoir un bouton.

**Vérifié en jeu** (captures) : structures I et IV reconnues, IV rétrogradée en III en cassant un
coin, refus et bloc manquant annoncé ; vagues toutes les 12 s (10,8 s avec une vitesse) ; mode
manuel (créature, compteur, coup : butin, 5 XP, XP de Chasseur, créature suivante) ; mode
automatique (butin réparti dans deux coffres) ; règles des cases (doublon et case verrouillée
refusés sans capacité) ; spawners liés puis déliés quand la structure tombe. Les gestes du client
aussi : coup et clic droit sur la créature, clic sur le contrôleur, bouton de mode, refus dit une
seule fois. Non vérifié : les verrous de métier des améliorations.

**À savoir pour la suite** : hors structure le spawner customisé garde son comportement vanilla
(demande antérieure du joueur) ; l'original n'y faisait rien. Le contrôleur ne travaille que
tronçon chargé. Les chiffres de production sont ceux de Paladium (`SpawnerTier`).

### 2026-11-11 (suite) — le clicker

**Demande** : « ajoute le clicker, aide-toi du wiki et des fichiers à ta disposition ». Le mod
d'origine, PalaClicker 6.1.2, était dans le client Paladium du joueur (`.paladium/mods`), avec ses
traductions (`config/translations/fr_FR.trad`) : règles relevées au bytecode, tables
reconstituées par `tools/clicker_data.py` (traductions, relevés de la communauté, wiki). Détail :
`docs/PALAMOD.md` § 31, `docs/BALANCE.md` § 6 sexies.

**Fait** (`feat/clicker`) : `palamod/clicker` (tables, données du joueur, règles, vue),
`ClickerScreen`, la carte « Clicker » du menu et `/clicker`. 35 bâtiments, 195 améliorations,
40 offres de Clic Shop.

**À savoir pour la suite** : la production ne tourne qu'en jeu, comme l'original — en solo, un
joueur occasionnel n'ira pas au bout des 35 bâtiments. Une production hors ligne serait un écart
de plus ; elle n'est pas faite.

### 2026-11-11 (suite) — donjons de Paladium, totem, optimisation

Cinq lots, une PR chacun, empilés dans cet ordre après les caisses (#79) et les corrections (#80) :

1. **Armure de voyage** (`feat/armure-voyage`, PALAMOD § 28) : bottes, jambières, plastron de saut,
   casques en slime et de plongée — la récompense du Fermier 55 est enfin distribuée.
2. **Modèles des donjons** (`feat/donjons-modeles`, § 29) : les 65 modèles Bedrock de
   `config/rpgentities` (monstres, mini-boss, boss), animations, couleurs par palier, sons. Le
   monstre reste vanilla ; le client dessine le modèle à sa place (`client/rpg`). Convertisseur :
   `tools/rpg_entities.py`, espace de noms `palarpg`.
3. **Totem de fertilité** (`feat/totem-fertilite`, § 5) : le mât sculpté de `ModelTotem` à la
   place du cube, en modèle de bloc ; le visage luit selon le carburant (`charge`), il regarde
   celui qui le pose (`facing`).
4. **Donjons embellis** (`feat/donjons-embellis`, § 30) : un thème de salle par donjon
   (`RoomTheme`), le coffre et les jarres de PalaRPG, les marchands Mammon et Mephisto.
5. **Optimisation** (`feat/optimisation`) — ce qui a été mesuré à la lecture du code, tous les
   gestionnaires de tick passés en revue (14 par joueur, 15 par serveur) :
   - `EndiumCaveVision` parcourait les block entities de 81 chunks toutes les 10 ticks **pour
     chaque joueur**, cave block ou non : elle ne cherche plus que s'il y en a un de chargé dans
     la zone (registre tenu par `EndiumCaveBlockEntity`). C'était le seul coût par joueur non
     borné du mod.
   - Le totem relit ses 225 blocs avant chaque poussée (10 s) et non chaque seconde.
   - Animations des monstres : images clés redondantes retirées à la conversion, 12 Mo → 8 Mo.
   - Sons des monstres : 54 Mo → 13 Mo (mono 44,1 kHz) ; le jar passe d'environ 62 Mo prévus à
     une vingtaine.
   - HUD : solde reformaté seulement quand il change ; finder actif cherché une fois par tick.
   Le reste est déjà cadencé (toutes les 20 à 1 200 ticks) ou sort tôt ; rien d'autre à reprendre.

**Vérifié en jeu** (captures CI) : les 65 modèles dans une galerie, un palier réel de Talikus et
de Nimbria, les quatre thèmes de salle, le coffre ouvert, les jarres, les deux marchands, le
totem à ses quatre niveaux de charge. **Non vérifié** : les sons (la CI n'a pas de carte son),
les animations d'attaque et de mort en mouvement (une capture est une image fixe), le gain réel
de l'optimisation sur un serveur chargé.

**Pièges relevés** : `Blocks.CHAIN` est devenu `IRON_CHAIN` ; un bloc de couleur se prend par
`Blocks.STAINED_GLASS.pick(DyeColor)` ; `RenderLivingEvent.Pre` annulé supprime aussi le nom
au-dessus de la tête (on le resoumet, la caméra se lit dans
`gameRenderer.gameRenderState().levelRenderState.cameraRenderState`) ; `ffmpeg` tire au hasard le
numéro de série Ogg sans `-fflags +bitexact` (même son, autre fichier à chaque génération).

### 2026-11-11 (suite) — corrections : recettes et bugs

**Demande** : « corrige des bugs, des recettes manquantes ». Méthode : journaux du client et du
serveur, outils de contrôle, puis rapprochement de chaque recette portée avec le relevé de
PalaMod (grille, rendement, et même objet moderne pour un même ingrédient d'origine).

**Recettes** (détail : `docs/PALAMOD.md` § 9) : compressés à 8 blocs autour d'un lingot, sans
retour ; endium compressé à 4 fragments et 5 blocs de paladium (il en coûtait 729 pépites) ;
vitre de coffre-fort en vitres (elle masquait le bloc de grotte) ; épée de capture avec ses quatre
sticks ; orbe de régénération au livre ; pépite ↔ 9 fragments d'endium ; lingot → 9 particules
(sauf fer et or) ; grès → sable, obsidienne renforcée → obsidienne. Auto-test sur serveur dédié :
346 recettes sur 346 fonctionnelles (plus les 3 spéciales), palamachine 39/39, grinder 19/19,
chaudron 4/4.

**Bugs** :
- la texture de la machine à croquettes (64 × 46) coupait les mipmaps de **tout** l'atlas des
  blocs (« dropping miplevel from 4 to 1 ») : allongée à 64 × 64, UV recalculés ;
- récompenses de métier jamais distribuées : le bonbon de métier devient 5 bouteilles d'XP du
  métier (niveau 95, les quatre métiers), la défense un bloc d'os (Chasseur, 80) ;
- en solo, changer de monde sans quitter le jeu gardait les messages de caisse en attente et
  les chantiers de base ennemie de l'ancien monde (une demande restait « en cours ») ;
- le fichier de licence de la police (`montserrat_OFL.txt`) avait une majuscule refusée par le
  jeu.

### 2026-11-11 (suite) — caisses : butin PalaMod et NTM, et une roulette

**Fait** : les trois caisses gardent leurs prix (100 k, 5 M, 150 M) et reçoivent un butin PalaMod
(paladium, paladium vert, trixium, findium, endium, panoplies et outils enchantés, pierres
légendaires, gant complet) et NTM NEXT (lingots par tag, pièces de machine), en quatre classes :
commun, rare, épique, légendaire. Une entrée accepte un tag (`c:ingots/lead`) et un lot de plusieurs
objets (`items`) ; une entrée dont un objet manque sort du tirage. Chaque palier rend 80 à 95 % de
son prix en valeur boutique, avec et sans NTM : `tools/crate_values.py`. L'ouverture affiche une
roulette (`CrateScreen`) qui s'arrête sur le lot tiré par le serveur, couleur et son selon la
classe ; le message du gain attend la fin, et un lot épique ou légendaire est annoncé à tous.
Vérifié : avec NTM, les 55 entrées sont tirables ; sans, 41. Détail dans `docs/BALANCE.md`
(§ 6 quater) et `docs/INTERFACES.md` (lot 6).

### 2026-11-11 (suite) — inventaire : les menus à portée de clic

**Fait** : sur la maquette fournie, l'inventaire du joueur passe au kit (`KitInventoryScreen`) et
ouvre les menus sans commande : menu principal (bouton rouge), shop, contrats, banque, faction,
métiers (colonne de droite), concours Trixium (à la place du Lucky Pass). Le créatif garde son
inventaire. Le bouton « Profil RPG » de l'ancien inventaire est retiré, le profil reste au menu
principal et à `/profil`. Détail dans `docs/INTERFACES.md` (lot 5).

### 2026-11-11 (suite) — métiers : les bonus deviennent des primes

**Fait** : sur demande, les 80 perks des métiers (attributs, double drop, XP, récolte, butin)
sont remplacés par une **prime de palier** tous les 5 niveaux : deux fois l'argent du niveau, en
plus de cet argent. 8,4 M par métier maxé. L'onglet « Bonus » de la fiche devient « Primes » et
liste les vingt paliers, versés ou à venir. `JobPerks` et `JobEffects` sont retirés ; la chance
de double drop du musée reste.

**Rattrapage** : le dernier palier payé est noté par métier (`JobData`). À la première
connexion, un joueur reçoit d'un coup les primes des paliers qu'il avait déjà franchis ; aucune
ne peut être payée deux fois.

### 2026-11-11 — NTM NEXT : minerais et pièces de machine

**Fait** : le shop NTM passe de 223 items à 65, sur demande. Deux familles : les minerais (dix
matières brutes à la vente, leurs lingots à l'achat) et 45 pièces de machine à l'achat
(plaques, fils, bobines, tuyaux, boulons, moteurs, circuits jusqu'à l'unité de contrôle). La
rareté suit la cote *Difficulty of Production* du wiki de NTM, sur huit crans qui gardent les
quatre anciens prix aux crans pairs. Les minerais se rattachent par sous-tag exact, plus par
mot-clé. Le prix d'une pièce est 115 % du coût de ses ingrédients par la recette la moins chère,
calculé par `tools/gen_ntm_prices.py` sur les recettes du mod.

**Corrigé au passage** : la matière brute de schrabidium se vendait 51 203 l'unité, alors que son
minerai ne naît que d'une explosion nucléaire sur de l'uranium. Elle n'est plus au shop.

**Cotes choisies faute de wiki** : titane (Easy), cuivre rouge, carbone (Easy), silicium
(Easy-Medium), caoutchouc (Medium). Les premières à revoir.

### 2026-11-10 (suite) — interfaces, lot 2

**Fait** : une vue de menu générique (`MenuView` / `MenuScreen` : titre, cartouche de chiffres,
sections de cartes en grille, lignes ou vignettes) et sept contrôleurs qui reprennent les règles
des menus en coffre, supprimés : menu principal, banque, contrats, boutique, améliorations,
collections (catégories puis vignettes, prestige au clic droit), musée (ailes puis vitrines).

**Vérifié** : les neuf écrans capturés en jeu, ouverts par le vrai serveur intégré (solde et
épargne crédités, catalogue et collections réels) ; captures envoyées au joueur.

### 2026-11-10 — interfaces, lot 1

**Demande du joueur** : refonte complète des interfaces au style de Paladium, sur ses captures
(métiers, Admin Shop, autocrafter, crusher, cobblebreaker, grinder). Choix : le kit dans DoHy
(pas de mod séparé), les quêtes quotidiennes = les contrats du jour, quatre lots validés sur
captures. Les liens envoyés n'étaient pas lisibles d'ici ; les captures les ont remplacés.

**Fait** : le kit (`client/ui`), les vues et le transport (`ui/view`), les contrôleurs du shop et
des métiers, trois écrans. Les polices et images viennent des jars Paladium-UI et PalaJobs
(`tools/ui_assets.py`).

**Vérifié** : un vrai client lancé sous Xvfb sur GitHub, dans un monde du serveur dédié, ouvre les
écrans par le serveur intégré et en prend des captures ; le joueur a validé les maquettes
(« C'est parfait »), puis les écrans branchés au serveur (catalogue réel, fiche du Mineur).

**Appris (26.2)** : l'écran courant est `minecraft.gui.screen()` / `gui.setScreen()`, la cible de
rendu `gameRenderer.mainRenderTarget()` ; les composants d'objet ne sont liés qu'une fois un monde
chargé (« Components not bound yet » à l'écran titre) ; les polices TrueType se déclarent en
`"type": "ttf"` et s'utilisent par `Style.withFont(new FontDescription.Resource(id))` ; le client
demande une sauvegarde avant d'ouvrir un monde à dimensions de datapack.

### 2026-11-09 (suite) — retours en jeu

**Retour du joueur** : affichage, chapitres 15 à 20 et donjons bons. Quatre problèmes, tous
reproduits puis vérifiés corrigés par un auto-test temporaire sur serveur dédié :
- **pierre aléatoire** : consommée sans rien donner, en survie comme en créatif. En 26.2, le clic
  remet dans la main ce que la pile est devenue ; la pierre tirée, ajoutée à l'inventaire, tombait
  dans cette case vide et était écrasée. Elle passe désormais par le résultat du clic
  (`ItemUtils.createFilledResult`) ;
- **entonnoir sous un cobblebreaker** : il vidait la cobblestone de l'entrée avant les
  particules. `MachineBlockEntity.canTakeItem` laisse chaque machine nommer ses sorties ;
  cobblebreaker et crusher n'en donnent pas d'autres. La palamachine et le grinder restaient
  fermés aux entonnoirs, comme dans l'original ;
- **entonnoir en paladium** : il marchait d'inventaire à inventaire, mais n'aspirait rien au sol,
  et prenait aussi l'entrée d'un cobblebreaker. Il aspire maintenant les objets au-dessus de lui
  quand il n'y a pas d'inventaire, et respecte les sorties des machines ;
- **minerais** : les sept (améthyste, titane, paladium, paladium vert, findium, trixium, pépites
  d'endium) se rendent eux-mêmes, avec 14 recettes de four et de haut fourneau. La Fortune ne
  joue plus qu'à la pioche des dieux.

### 2026-11-09 (suite) — stuff antique et vérification des recettes

**Demande** : « porte le stuff Antique, les bonnes textures et les bons effets tel que sur le
wiki », puis « vérifie que toutes les recettes nécessaires sont fonctionnelles ».

**Le wiki ne décrit pas l'antique.** Recherche : wiki (catégories donjons, items, armures,
événements), patchnotes V9 à V12, site de Paladium. Seules les patchnotes V11 parlent de ses effets
(invisibilité, vol) et de son rendu à part. Choix du joueur : vol et invisibilité au set complet
hors donjon, et le bonus de donjon gardé dedans ; l'armure 3D de Palamod Recreated portée en 26.2.
Détail : `docs/PALAMOD.md` § 25.

**Modèles 3D** : quatre `createBodyLayer` de Blockbench traduits de leur bytecode par un petit
interpréteur de pile (`tools/model2java.py`), 70 cubes. En 26.2, le chapeau est sous la tête, et
NeoForge recopie les poses du modèle d'armure d'origine sur le modèle rendu.

**Vérifié au démarrage, par un auto-test temporaire** (joueur factice) : vol et invisibilité au set
complet hors donjon ; chute lente quand une pièce part en plein vol ; une vraie potion
d'invisibilité gardée ; en donjon, ni vol ni invisibilité mais le bonus de donjon. **Pas vérifié** :
le rendu 3D, qui ne se voit qu'en client.

**Recettes** :
- les 218 recettes JSON (195 avec forme, 19 sans forme, 1 cuisson, 3 spéciales) se chargent : le
  serveur démarre sans aucune erreur de recette, et `check_assets.py` contrôlait déjà objets,
  grilles et clés ;
- aucun conflit entre nos recettes (même grille, miroir compris, ou mêmes ingrédients sans forme),
  et les 9 recettes faites seulement d'objets vanilla n'imitent aucune recette vanilla ;
- palamachine : 36 recettes, tous les noms enregistrés, aucune entrée en double ; grinder (19) et
  chaudron (4) : objets typés, contrôlés à la compilation ;
- une seule recette inutilisable en pratique : `green_paladium_ingot_from_particles`, la particule
  de paladium vert ne s'obtenant nulle part (chez Paladium, elle sortait du lucky block d'août, non
  porté). Laissée telle quelle ;
- auto-test temporaire sur serveur dédié, recette par recette : chacune reconnaît ses propres
  ingrédients, donne un résultat et n'est masquée par aucune autre. 218/218 (l'eau angélique et les
  trois spéciales — mini-golem, sa réparation, gant en endium — avec de vrais objets : potion de
  régénération, pierre de golem avec ses données, pierre légendaire), palamachine 36/36, grinder
  19/19, chaudron 4/4.

### 2026-11-09 (suite) — chapitre 20 : runes et arbre de compétences

**Demande** : « Saute sorts et mana ». Le chapitre prévu pour les sorts est abandonné ; les runes
et l'arbre deviennent le chapitre 20 et ferment les donjons. Deux choix du joueur : statistiques
RPG **en donjon seulement**, et **1 point tous les 5 niveaux de métier** (le wiki : 1 par niveau,
soit 400 points pour les seuls métiers). Détail : `docs/PALAMOD.md` § 24.

**Le wiki ne définit rien des statistiques** : ni ce que sont l'attaque, l'esquive, le critique et
la défense, ni les nœuds de l'arbre, ni les statistiques des runes, ni leurs valeurs. Tout est de
DoHy, calibré pour que l'arbre entier coûte exactement les 260 points qu'on peut gagner.

**Accès** : le bouton « Profil RPG » du wiki est ajouté à l'inventaire (un écran client qui
envoie un message au serveur), en plus de `/profil` et du menu.

**Vérifié au démarrage, par un auto-test temporaire** : tirages et améliorations de runes
jusqu'au tier 4, fusion des lignes partagées, courbe de niveau, points depuis les trois sources,
statistiques et plafonds avec runes portées, recettes de la palamachine, runes tirées dans les
coffres. Le bouton d'inventaire, l'écran de l'arbre, l'enclume et le grinder restent à éprouver
en jeu.

### 2026-11-09 (suite) — chapitre 19 : équipement de donjon, essences, notes

**Demande** : « Chapitre 19 ». Trois choix du joueur : un équipement fort **surtout en donjon**
(hors donjon, il vaut un métal ; dedans, il réduit les dégâts des monstres et l'épée frappe plus
fort), les textures de **Palamod Recreated** (mod de fans trouvé dans les fichiers fournis,
crédité), et un **coffre selon la note**. Détail : `docs/PALAMOD.md` § 23.

**Palamod Recreated** a les douze sets, leurs couches et quinze essences en cinq éléments (dont la
glace d'un cinquième donjon, Frigoria, absent du wiki). Ses statistiques sont des valeurs MCreator
identiques d'un donjon à l'autre : non reprises.

**Vérifié au démarrage, par un auto-test temporaire** : réductions et bonus par tier, à moitié hors
de son donjon, plafond, set antique ; réparations acceptées et refusées ; récompenses uniques des
quatre donjons ; coffres de note ; notes selon la vie perdue.

### 2026-11-09 (suite) — chapitre 18 : donjons, le cœur jouable

**Demande** : « les donjons », depuis le wiki (« Univers des donjons »). Découpage avec le
joueur en quatre chapitres : 18 cœur jouable, 19 équipement, essences et notes, 20 sorts et mana,
21 runes et arbre. Choix du joueur : salles générées par le code, monstres vanilla renforcés, mort
= palier échoué (inventaire gardé), clé consommée. Détail : `docs/PALAMOD.md` § 22.

**Pas de code d'origine.** Les donjons sont de la V12, après la 10.3.0 : le wiki donne les règles,
les noms et les tables de butin, et ne donne ni taux, ni quantités, ni statistiques, ni contenu des
salles boost et marchande, ni emplacement des boss. Tous ces chiffres sont de DoHy et documentés.

**26.2 a encore bougé** : les blocs et objets teints sont des `ColorCollection`
(`Blocks.STAINED_GLASS.pick(DyeColor.RED)`), les étiquettes d'entité sont `entityTags()`, et
`EntityInteractSpecific` n'existe plus.

**Une entité tout juste ajoutée n'est pas visible** de `ServerLevel.getEntity(UUID)` tant que son
chunk n'a pas été promu : la croire morte finissait la vague avant le combat. Les parties gardent
donc leurs monstres par référence, et chaque salle tient ses chunks forcés (libérés à
l'effacement, et au démarrage du serveur après un arrêt brutal).

**Vérifié au démarrage, par un auto-test temporaire** : salles, monstres, boss, butin, déroulé
d'un palier jusqu'à la sortie, région effacée. Le jeu avec un joueur reste à éprouver en jeu.

### 2026-11-09 (suite) — chapitre 17 : pierres légendaires et gant

**Demande** : « les pierres de puissance et le gant ». Ce sont les *legendary stones* de PalaMod et
l'*Endium Gauntlet* qui les porte. Détail : `docs/PALAMOD.md` § 21.

**Deux décisions du joueur.** Obtention : les caisses (la pierre aléatoire dans la rare et la
légendaire, le gant complet dans la légendaire), à la place des lucky blocks. Pierre de pouvoir :
l'eau sulfurique dont elle protégeait n'étant pas portée, elle donne 30 minutes de résistance au
feu.

**Le code contredit le wiki sur les verrous.** Le chaos se verrouille 10 minutes par joueur, pas
une heure (l'heure n'est que dans l'infobulle) ; et le verrou d'une heure des quatre autres
effets n'était jamais écrit — seules les recharges de 24 h par pierre comptent.

**Vérifié au démarrage** : le gant garni et la pierre datée se posent par commande avec leurs
composants, les caisses se chargent avec le gant complet. L'activation demande un joueur : non
testée en jeu.

### 2026-11-09 (suite) — chapitre 16 : pour le PvP

**Demande** : « ajoute les sticks, les rings, hang glider, leurs effets, craft », depuis la page
du wiki « Java – Pour le PvP ». Les sticks et les anneaux ne se fabriquent qu'à la palamachine,
qui n'était pas portée (chapitre 5b) : elle vient avec. Détail : `docs/PALAMOD.md` § 20.

**Le wiki et le code divergent, et c'est le code qui est porté** : vitesse VII et non III pour le
stick de vitesse (amplificateur 6), recharges de 10 à 40 s, et un anneau réparé à la palamachine
**garde** ses enchantements (`ench` recopié), quand le wiki dit qu'il les perd.

**Les anneaux comptent de deux façons.** Portée, une armure consomme sa capacité point par point
(8 000 à 12 000) ; au coffre, par remise à neuf complète — les « 3 » des outils en paladium sont
trois remises à neuf. Le coffre en endium ne répare que l'endium, avec des anneaux en endium. Les
coffres prennent leur colonne d'anneaux, laissée de côté au chapitre 14.

**Où tourne la physique.** Le deltaplane et le slimepad poussent un joueur : c'est son client
qui calcule son mouvement, la poussée y est donc appliquée (`isLocalInstanceAuthoritative`), le
serveur ne gardant que l'état et l'annulation de la chute. Les sticks de saut, eux, partent du
serveur avec le paquet de vitesse, comme l'original.

**Vérifié au démarrage, par RCON** : création d'un stick, réparation qui garde Solidité III et
passe de 4 à 5, refus de la sixième ; coffre en paladium qui répare les deux rangées du haut et
pas la troisième, capacité décomptée à la remise à neuf ; coffre en endium qui répare l'épée en
endium et pas celle en paladium ; spike qui tue un cochon ; slimepad qui projette un objet vers
l'est. Les sticks et le deltaplane demandent un joueur : non testés en jeu.

### 2026-11-09 — chapitre 6 : PalaMod entre dans l'économie

**Demande** : « la refonte de l'économie ». Portée choisie par le joueur : intégrer PalaMod au
modèle de DoHy, le reste de l'économie ne bouge pas. Détail : `docs/PALAMOD.md` § 19.

**Aucun objet de PalaMod n'avait de prix.** Les règles par tag ne voient que les tags `c:`, et
PalaMod n'en déclare aucun. Vingt-quatre matières premières entrent au catalogue, dans un sixième
onglet ; le reste (241 objets fabriqués) n'a pas de prix, comme les objets fabriqués vanilla.

**L'audit des machines** a été fait avant de chiffrer, et trois décisions sont du joueur :
- la recette du chaudron poudre lumineuse → 3 pépites d'or est **retirée** (argent infini : la
  poudre s'achète 4 $, les pépites se revendent 27 $) ;
- les blocs de masse ont un **plancher de 5 %** : la corne du Dancarok en casse 154 par coup ;
- le cobblebreaker garde ses diamants (1,6/h par machine), limité par la pierre fournie.

**Un trou d'intégration trouvé en route** : les cultures de PalaMod plantées à la main étaient des
blocs posés, donc sans XP de Fermier, sans collection, sans contrat — depuis le chapitre 3.


### 2026-11-08 (suite) — chapitre 13 : le golem gardien

**Demande** : le golem, sa boîte, les croquettes et leur machine. Relevés et écarts :
`docs/PALAMOD.md` § 16. Source : le mod GuardianGolem 6.1.0, ponté par PalaMod.

**Un mod dans le mod.** Le golem a son entité, son IA, un arbre de 30 compétences, cinq choix,
un gardien qui garde sa pierre à sa mort, une machine et une boîte multibloc. Une bonne part de
l'arbre ne faisait rien dans l'original (démembrement vide, limites par chunk inexistantes,
auto-crafter jamais ajouté) : ces branches ne sont pas portées, et les descriptions disent ce que
fait le code.

**Les fautes corrigées sont des fautes de logique**, pas d'équilibrage : le chargement à mi-vie à
chaque rechargement du chunk, le golem rendu passif par un choix, les golems d'un même maître qui
s'entretuaient, la machine à croquettes qui consommait sans lave.

**Le premier mob du mod.** Le modèle et la texture sont ceux du golem de fer de 1.7.10 :
le golem de fer de 26.2 les reprend tels quels, avec le moteur de rendu par états.

### 2026-11-08 (suite) — chapitre 12 : le grinder

**Demande** : le grinder, puis le buisson à XP et la pioche des dieux. Le golem, sa boîte, les
croquettes et leur machine viennent au chapitre suivant. Relevés et écarts : `docs/PALAMOD.md`
§ 15.

**Le grinder est un cube, pas une recette.** 26 blocs et une source de lave, dans n'importe
quelle direction autour du contrôleur. PalaMod ne revérifiait la structure qu'à l'ouverture ;
une machine au cube cassé continuait de forger. Elle s'arrête maintenant.

**La pioche des dieux avait un trou à chaque palier.** Deux inégalités strictes : pile sur un
seuil, aucun niveau ne répondait, la pioche retombait au niveau 1 et perdait ses enchantements le
temps d'un bloc. Le niveau est maintenant le plus haut seuil dépassé, et les enchantements ne
changent qu'au changement de palier — le Toucher de soie survit.

**Un relevé qui n'avait pas tout vu.** `tools/extract_crafts.py` sautait les lignes de grille
faites d'espaces : le cadre du grinder (`YZY / ␣␣␣ / YZY`) sortait sur deux lignes. Corrigé ;
aucune recette déjà portée n'a changé. Les recettes du marteau de caverne et de l'épée de
capture retrouvent leurs ingrédients d'origine.

### 2026-11-08 (suite) — chapitre 11 : l'Alchimiste

**Demande** : porter l'Alchimiste. Périmètre choisi par le joueur : arbres et sève, chaudron,
portails, enchantements mystiques. Écartés : table d'alchimiste, totem fleuri, boules de glu,
trône. Relevés et écarts : `docs/PALAMOD.md` § 14.

**Tout tient aux arbres.** La sève vient de quatre arbres de PalaMod que DoHy n'avait pas, et que
PalaMod ne générait que sur son serveur de minage. Ils sont portés et générés au rythme
d'origine ; sans eux, aucun objet du métier ne s'obtient.

**Les « portails » sont des autels.** Rien ne téléporte : la sève jetée s'accumule dans la clé et
ressort en lingots. Quatre bugs de l'original y sont corrigés (contenants détruits, trou vidé
de tout, un coin non vérifié, l'endium qui donnait des pépites sans pollen par tank).

**Premier mixin du mod** (`dohy.mixins.json`) : l'anti-chute n'a aucun événement pour se brancher,
`Player.isStayingOnGroundSurface` est le seul point qui décide. La méthode a été vérifiée à la
sonde, et `LocalPlayer` ne la redéfinit pas.

**Les recettes de `CraftMod`** rejoignent `data/palamod_crafts.json` : le relevé de
`tools/extract_crafts.py` sur un cinquième registre, les 282 recettes précédentes inchangées.

### 2026-11-08 (suite) — chapitre 10 : le Chasseur

**Demande** : porter les objets du Chasseur. Périmètre choisi par le joueur : canne à pêche en
paladium, épée en endium, épée et pierre de capture, marteau de caverne, spawner cassé, âmes et
spawner customisé. Sans contrôleur ni le reste ; le spawner se règle sur le wiki. Consignes en
route : **le spawner posé garde le fonctionnement vanilla** ; les paliers restent, plus de
créatures par palier (**3 / 6 / 9 / 12**) ; ses créatures **s'empilent en une seule** avec leur
nombre au-dessus, et tuer une pile n'en tue **qu'une à la fois**. Relevés et écarts :
`docs/PALAMOD.md` § 13.

**Le spawner qui ne s'arrêtait jamais.** Première version : la vague était annulée à
l'apparition. Lu au bytecode, `BaseSpawner.serverTick` ne relance son délai que si l'ajout au
monde a été tenté ; annulée plus tôt, la vague recommence au tick suivant, quatre fois par tick.
La fusion se fait donc à l'entrée dans le monde, après quoi le spawner attend ses 10 à 40 s.

**Noms de 26.2 trouvés à la sonde** : les types d'entités sont dans `EntityTypes`, ceux de block
entity dans `BlockEntityTypes` ; un bloc à soi reçoit la block entity du spawner par
`BlockEntityTypeAddBlocksEvent`.

### 2026-11-08 (suite) — chapitre 9 : le Fermier

**Demande** : porter les objets débloqués du Fermier. Consignes du joueur en route : **aucun
trône, pour aucun métier**, et l'économie viendra **après** tous les métiers.

Le Fermier était déjà presque complet (houes, seedplanters, cultures, crusher, totem, armure en
endium). Les herbes colorées et le racinier ont été portés, puis **retirés à la demande du
joueur** (« nul et moche ») : il garde la hache en endium et demande l'**eau angélique**. Les
relevés au bytecode de ces deux objets sont résumés dans `docs/PALAMOD.md` § 12.

**Premier retour en jeu** : l'eau angélique se traversait comme de l'air et ne soignait pas. Il
manquait `FluidType.Properties.isWaterLike(true)` : en 26.2 c'est ce drapeau, et non le seul fait
d'être un fluide, qui donne la physique de l'eau. Le soin lit maintenant le fluide dans le monde.

**Le rendu des fluides a changé en 26.2.** `IClientFluidTypeExtensions` n'a plus de textures ;
un fluide se dessine par un `FluidModel.Unbaked` (textures fixe, coulante, voile) enregistré dans
`RegisterFluidModelsEvent`. Trouvé à la sonde, en lisant comment le jeu construit l'eau et la
lave dans `FluidStateModelSet`.

**Sources disponibles chez le joueur** (dossiers connectés depuis l'app de bureau) : le dossier
`.paladium` en 1.7.10 (mods `.pala` complets, configs) et l'instance PrismLauncher 26.2 où il
teste le mod — ses `logs/latest.log` sont lisibles pour déboguer un retour en jeu.

### 2026-11-08 (suite) — chapitre 8 : le Mineur

**Demande** : « fais totalement le chapitre mineur, n'ajoute pas le /nether ». En cours de
route : « saute le trône ». Tout le reste des objets débloqués du Mineur est porté, avec les
prérequis que le wiki ne liste pas (coffres en améthyste et en titane, Palafurnace et son
amélioration, cave block). Détail et écarts : `docs/PALAMOD.md` § 11.

**Le relevé des verrous ratait 26 objets.** `extract_jobs.py` ne lisait que les registres
`palamod/api` ; trônes, spawner et houes à rayon sont ailleurs. 99 verrous au lieu de 73, et
**les houes à rayon sont maintenant verrouillées** (Fermier 10 à 100) — changement de
comportement hors du chapitre.

**Ce qui n'est pas porté** : `/nether` (demandé), le trône (demandé ; son verrou reste inerte),
l'amélioration de vitesse du spawner (aucun système de spawner), les cases d'anneaux des
coffres, l'obsidienne wither. Le minerai d'endium, qui ne naissait que dans la dimension de
minage, est placé au fond de l'overworld.

**Deux choix d'économie.** La Dollars Stone vend par le marché de DoHy au prix dynamique, par
lots d'une seconde, au lieu de 0,10 $ fixes. Les XP codées en dur (potion de dureté, God
Villager) sont des XP de PalaJobs, converties au rapport des deux courbes (0,357).

**Trois pièges 26.2 vus à la compilation ou à la sonde** : les constantes d'entités sont dans
`EntityTypes`, plus dans `EntityType` ; `Entity.getTags()` est devenu `entityTags()` ; et le
champ `render_type` des modèles n'est plus utile — depuis 26.1 le jeu choisit la passe cutout
d'après les pixels de la texture.

**À vérifier en jeu** (la CI ne voit ni le rendu ni les paquets) : le contour bleu du cave
block en endium, le modèle JSON des coffres et leur orientation, la flamme de la Palafurnace et
de la Palaforge, et l'entonnoir en paladium sur une chaîne.

### 2026-11-08 (suite) — les métiers remplacent les skills

**Demande** : « remplace les skills du DoHy par les métiers ». Trois décisions prises avec le
joueur avant d'écrire une ligne :

1. **Les cinq skills sans métier sont supprimés** — bûcheronnage, pêche, forge, construction,
   nucléaire — avec leurs sources d'XP et leurs perks. Partent avec eux l'abattage, la
   trouvaille de pêche, la chute amortie et la remise d'enclume.
2. **Récompenses : les deux.** Chaque niveau verse l'argent et les perks de DoHy, **et** les
   objets que Paladium donnait à ce palier.
3. **L'XP est migrée** : minage → Mineur, combat → Chasseur, agriculture → Fermier,
   alchimie → Alchimiste.

**Ce qui a changé dans le code.** Le paquet `skill` n'existe plus : `Job` est la seule
progression, avec `JobData` (pièce jointe `dohy:jobs`), `JobProgression`
(`job_progression.json`, l'ancien `skills.json` réduit aux quatre métiers), `JobPerks`,
`JobEffects`, `JobXpEvents`, `JobBossBar`. `JobsMenu` fusionne les deux écrans : grille des quatre
métiers, puis une fiche à trois onglets — déblocages, perks, récompenses. `/skills` ouvre les
métiers pour ceux qui l'ont dans les doigts. La vignette « Skills » du menu central est devenue
« Métiers ».

**La migration** (`JobMigration`) : l'ancienne pièce jointe `dohy:skills` reste enregistrée en
lecture seule. À la première connexion, son XP est versée dans `dohy:jobs` puis elle est
supprimée. Le joueur reçoit au passage les **objets** des paliers qu'il avait déjà franchis —
l'argent de ces niveaux avait été payé, les objets n'existaient pas. Les contrats
`SKILL_LEVELS` en cours sont relus sous leur nouveau nom `JOB_LEVELS`.

**Les récompenses, au bytecode.** 280 `Reward.builder` dans les quatre registerers : 204 objets,
76 montants d'argent. Seuls les objets sont portés (DoHy paie déjà le niveau). Piège trouvé :
la pioche, l'épée et l'armure enchantées sont construites hors de la chaîne et passées par une
variable locale — un relevé naïf en perd six. `extract_jobs.py` suit maintenant les
`astore`/`aload` et les `func_77966_a`. Les enchantements sont traduits par la lettre finale des
champs SRG, qui suit l'ordre de déclaration (`_p` efficacité, `_r` solidité, `_k` châtiment).

**Un bug d'extraction corrigé en route** : `extract_jobs.py` prenait le dernier entier empilé
avant l'appel comme niveau — la méta ou la quantité de l'`ItemStack` quand il y en avait une.
La boussole du chasseur tombait au niveau 15 au lieu de 100, et les quatre outils de construction
(quatre métas d'un même objet) ne faisaient qu'un verrou. 73 verrous au lieu de 70.

**Un perk inerte réparé** : les trois perks « récolte accrue » de l'Alchimiste ne s'appliquaient
à rien (l'effet ne lisait que l'agriculture). Ils portent maintenant sur la verrue du Nether
mûre — mûre seulement, sinon planter puis casser la dupliquerait.

**L'argent total baisse mécaniquement** : 4 métiers maxés font 80 M au lieu des 160 M des 8 skills,
la courbe par niveau n'a pas bougé. Les objets s'y ajoutent : 1 050 lingots de paladium et
autant de trixium par métier maxé — leur poids réel dépendra des prix PalaMod, chapitre 6.

### 2026-11-08 (suite) — onze recettes perdues, et des interfaces aux couleurs de Paladium

**Signalement** : pas de recette pour les pioches ni les charbons mixés ; il manque le
cobblebreaker et ses améliorations ; les interfaces sont « assez moches ».

**Les recettes perdues, lues dans le log** : onze rejetées au chargement,
`Invalid pattern: each row must be the same width`. Ma faute, pas celle du jeu : **javap rogne
les espaces de fin** des chaînes, même dans le pool de `javap -v`, et la grille `" Y "` sortait
`" Y"`. L'extracteur lit maintenant le pool de constantes dans le `.class` lui-même. Et les
recettes du chapitre 5a, que j'avais **recopiées à la main** depuis le relevé encore faux, sortent
désormais toutes du relevé : un seul émetteur, une seule source. Corriger l'extracteur corrige
toutes les recettes.

Deux garde-fous : le générateur refuse une grille non rectangulaire, et `check_assets.py` vérifie
largeurs, cases sans clé et clés inutilisées — les trois motifs de rejet de 26.2. Vérifié en
recassant la recette de la pioche.

**Le cobblebreaker, avec sa chaîne complète.** Il demande la voidstone et le modificateur de
fortune. J'avais refusé de porter la voidstone comme ingrédient inerte ; elle arrive donc **avec
son comportement** : une poubelle de poche (`VoidStoneInventory` ne garde rien), qui refuse les
outils et elle-même. Les modificateurs, eux, sont des `Item` nus dans PalaMod — c'est le grinder
qui les lit — donc les porter dès maintenant n'est pas un mensonge. À savoir : **l'amélioration
améthyste consomme un cobblebreaker**, c'est l'original.

**Un vrai défaut de sécurité trouvé en route.** Les cases de `MachineMenu` étaient des `Slot`
vanilla, dont `mayPlace` répond oui à tout : seul le shift-clic consultait le filtre. Un clic
direct pouvait bloquer un bac de sortie du cobblebreaker avec de la terre — ou laisser tomber sa
pioche dans la voidstone, qui la détruit. Le filtre s'applique maintenant aux deux gestes.

**Les interfaces.** Paladium ne dessinait pas d'images de fond : Paladium-UI composait par code,
en aplats sombres. Sa palette est relevée dans `ColorConstant` (`#1E1D23`, `#40404D`, `#EF3926`) et
reprise : panneau sombre, accent rouge sous le titre, flèche blanche comme
`arrow_furnace_filler.png`, coins de couleur par métal sur les sorties du cobblebreaker (la rareté
se lit de gauche à droite), silhouettes fantômes dans les cases d'entrée. Deux défauts de
disposition corrigés : la case de charbon du crusher mordait sur « Inventaire » (le crusher reprend
la géométrie exacte du fourneau vanilla), et la flèche du cobblebreaker était décentrée de 4,5 px.

Les libellés vanilla sont écrits en `0xFF404040` codé en dur dans `extractLabels` (relevé au
javap) : illisibles sur fond sombre. La méthode est protégée, donc surchargée avec les couleurs de
Paladium-UI.

### 2026-11-08 (suite) — chapitre 7 : l'equipement, et la formule d'armure qu'on ne peut pas lire

**Demande du joueur** : armures, epees, pioches, houes, haches et leurs effets, en s'aidant des
deux PalaMod, du wiki et des mods fournis. Le chapitre passe avant 5b et 6 a sa demande.

**Trois sources, et la troisieme etait inattendue.** `PToolMaterial` et `PArmorMaterial` pour les
chiffres, `PRegister_Items` pour la construction de chaque piece — et **PalaJobs** pour les
houes. Elles n'existent pas dans le registre principal de PalaMod : elles appartiennent au
metier de fermier (`ItemRadiusHoe`), et c'est en suivant leurs textures dans le pack que je les
ai trouvees. Leur geometrie est celle des seedplanters : on laboure le carre qu'on plantera.

**Ce qui se porte exactement.** Durabilite, efficacite, enchantabilite, et les degats de l'epee :
`4 + bonus` en 1.7.10, `1 + bonus + 3` en 26.2, meme formule. La durabilite des armures aussi,
`ArmorType.getDurability` multipliant par les memes bases {11, 16, 15, 13}.

**Ce qui ne se porte pas, et c'est le point du chapitre.** Les armures Paladium totalisent 36 a
46 points. En 1.7.10, Forge plafonne l'absorption a 100 % des 25 points : chacune rendait
**invulnerable aux coups**. Le jeu reel ne marche evidemment pas comme ca — le calcul de degats
de Paladium vit dans un plugin serveur. J'ai cherche `applyArmorCalculations`, `ISpecialArmor`
et `ArmorProperties` dans les dix jars fournis : rien. Cette formule-la, on ne la lira pas.

La defense est donc la **seule valeur calibree** du chapitre, et la calibration est dans le code
avec les valeurs d'origine a cote : ancree sur le diamant (identique dans les deux versions),
projetee **emplacement par emplacement** jusqu'au plafond de 30. La premiere version projetait
set par set, et rendait le casque en titane moins bon que celui en amethyste alors que les deux
valent 9 — une fonction croissante appliquee piece par piece ne peut pas faire ca.

A savoir avant de tester : **26.2 ecrase le haut de gamme.** Contre un coup de 10, tous les sets
Paladium sont au plafond de 80 %. Ce n'est pas trahir l'original — en 1.7.10 cote client ils
etaient tous a 100 %. La progression se lit sur les gros coups (61 → 66 → 75 → 80 % a 30
degats), la durabilite et les effets. Si l'ecart parait trop faible, le levier est la robustesse.

**Les effets, et deux choses qu'on ne devinerait pas.** Les bottes en endium mixe donnent une
**immunite** aux chutes, pas une reduction : `PotionFeatherFalling`, une potion propre a PalaMod,
lue par `PotionHandler` qui ramene les degats de chute a zero. Et la panoplie complete d'endium
rend **invisible** — or les verrous du chapitre 1 repartissent ses quatre pieces entre les quatre
metiers, au niveau 100. **L'invisibilite est la recompense des quatre metiers au maximum.** Deux
effets du code d'endium (force, vitesse II) sont du code mort, enjambes par un `goto` ; ils ne
s'appliquaient jamais et ne sont pas portes.

**Deux fautes silencieuses de plus, et leurs garde-fous.** Une armure dont la definition
d'equipement ou une couche manque est portee, protege — et ne se voit pas. Et en 26.2 ce sont des
**tags d'item** qui decident si Tranchant va sur une epee : une piece absente de `#swords` ou
`#head_armor` refuse ses enchantements sans erreur, ce qui pour du PvP Paladium serait un trou
beant. `check_assets.py` verifie les deux chaines ; verifie en les cassant.

**Les recettes viennent du relevé, pas d'une transcription.** `data/palamod_crafts.json` →
une table de correspondance explicite → 49 recettes. Un nom inconnu fait echouer le generateur.

**Une seule erreur de compilation sur tout le chapitre** : `LivingEntity.getSlotForHand`
n'existe pas en 26.2. `ToolMaterial`, `ArmorMaterial`, `humanoidArmor`, les effets renommes
(`SPEED` et `HASTE`, plus `MOVEMENT_SPEED` / `DIG_SPEED`), `LivingFallEvent` et le labour NeoForge
ont tous compile du premier coup — parce que chacun avait ete releve a la sonde avant d'etre ecrit.

**Une erreur de ma part a corriger dans le recit.** J'avais annonce les 15 recettes du chapitre 5a
dans la PR #38. Elle a ete mergee a 11 h 15, le commit des recettes a ete pousse un quart d'heure
apres : il n'y est jamais entre. Il voyage dans la PR de ce chapitre.

### 2026-11-08 (suite) — chapitre 5a : le totem, et l'ambiguite tranchee

**Le chapitre 5 est coupe en deux, et je dis pourquoi.** Le totem et les seedplanters sont des
machines de champ : ils travaillent sur la terre fertilisee du chapitre 3 et completent le
travail du fermier. Le palaforge, le grinder et la palamachine sont des machines de craft : ils
demandent un registre de recettes (`GrinderRecipe`, `PRegister_Craft`) et, pour le grinder, un
multiblock avec son blueprint. Deux surfaces techniques sans rien en commun ; les livrer
ensemble aurait donne un chapitre long et a moitie profond. 5a est complet, 5b suit.

**1. L'ambiguite du chapitre 4 est tranchee au bytecode.** J'avais refuse de deviner si
`waiting = 1000` et `timeforgrowth = 10000` etaient des millisecondes ou des ticks — un facteur
20 sur l'equilibrage. Le tick d'origine repond en une instruction :

```
 4: invokestatic System.currentTimeMillis():J   → now
36: ldc2_w 10000l ; ladd                        → timeforgrowth = now + 10000
66: ldc2_w 1000l  ; ladd                        → waiting = now + 1000
```

Ce sont des **millisecondes**. Donc 10 s entre deux poussees de croissance, 1 s entre deux
balayages. L'autre lecture aurait donne 10 000 ticks, soit huit minutes par poussee : un totem
inutilisable, et le genre de chiffre qu'on ne remet pas en cause avant des semaines de jeu.

**2. Une decouverte absente du wiki : le totem ne travaille que sur la terre fertilisee.** Le
balayage ne retient que les `BlockConnectedDirt`, et le boost revérifie la condition. Le totem
et la terre fertilisee sont un couple : un totem alimente pose sur un champ ordinaire ne fait
rien, et rien dans le jeu ne le dit. C'est pour ca que l'affichage de la zone (maj + clic droit)
ne montre pas le carre de 15x15 mais **les cases fertilisees** — montrer le carre entier aurait
laisse croire que tout le carre est accelere. Le balayage et l'affichage partagent la meme
methode, sinon l'affichage finirait par mentir.

**3. Pas d'interface pour le totem, et c'est un choix.** Son etat tient en deux nombres : des
lingots, et des poussees restantes. Une fenetre a une seule case aurait demande une troisieme
texture d'interface, une disposition, une entree dans le manifeste — pour moins d'information
qu'une ligne de chat. Les trois gestes d'origine sont conserves : lingot en main pour
alimenter, main vide pour consulter, accroupi pour voir la zone.

**4. Trois ecarts avec l'original, tous volontaires et notes dans la classe.**

- **Le temps est compte en ticks de jeu.** L'original lit l'horloge du systeme, donc il tourne
  quand le monde est en pause et brule du carburant pendant qu'on regarde un menu. Les durees
  sont identiques, 200 et 20 ticks.
- **La zone est rebalayee a chaque cycle.** L'original ne rebalaye que `if (blockList.isEmpty())`,
  et la liste ne faisant que grossir, elle n'est balayee qu'une fois : de la terre fertilisee
  posee **apres** le totem n'etait jamais prise en compte. C'est un piege, pas un equilibrage.
  225 blocs toutes les 10 s ne coutent rien.
- **Le carburant paie les croissances reelles, pas les tentatives.** L'original incremente son
  compteur quand la plante *pourrait* pousser (`IGrowable.canGrow`). On compare ici l'etat avant
  et apres : plus mesurable, legerement plus avantageux pour le joueur, et surtout ca evite de
  dependre d'une signature de `BonemealableBlock` qu'il aurait fallu deviner.

**5. Les seedplanters, et un mecanisme qu'on n'aurait pas invente.** Les graines doivent etre
dans **la case juste a droite** du planteur. Ce n'est pas arbitraire : ca laisse choisir la
plante sans interface et rend le geste reproductible. Releve a la sonde pour le lire en 26.2 :
`Inventory.getSelectedSlot()`, `Inventory.SELECTION_SIZE`.

Rayons de `PRegister_Items` : 3, 5, 7, 12, 12 → carres de 2x2, 4x4, 6x6, 12x12, 12x12. Le
paladium vert a le **meme rayon que l'endium pour un niveau plus bas** (90 contre 100) : version
alternative, pas palier superieur. Conserve.

La plante se deduit du `BlockItem` de la graine — `eggplant_seeds` porte `eggplant_crop` comme
`wheat_seeds` porte `wheat` — donc aucune table de correspondance a tenir, et une culture
ajoutee plus tard marche sans toucher le planteur.

**6. Deux jeux de niveaux se contredisent dans PalaMod, et ce n'est pas une faute de portage.**
Le champ `lvlmin` de l'item (5/10/15/20/17) et le niveau de `FarmerRegisterer` (3/6/15/18/20)
ne concordent que pour le paladium. C'est le registre de metier qui gouverne le verrou, et
c'est lui que `data/jobs.json` porte depuis le chapitre 1 ; `lvlmin` n'est qu'une infobulle.
Note des deux cotes pour que le prochain qui trouve l'ecart sache qu'il est d'origine.

**7. Un ecart visuel assume.** L'original dessine le totem avec un renderer de block entity
(`ModelTotem`, `RenderTotem`) : un mat sculpte, pas un cube. Ici c'est un cube texture avec
`blocks/totem.png`. Un renderer en monde est la partie vraiment difficile du rendu 26.2, et le
chapitre 4b vient tout juste d'introduire le premier ecran du mod. A reprendre si le cube gene.

**8. Un petit refactor que le totem a force.** `MachineBlock` tiquait sur `MachineBlockEntity`,
qui impose un type de menu et une disposition de cases. Le totem travaille a chaque tick sans
avoir d'interface : il aurait fallu lui inventer les deux. D'ou l'interface `ServerTicking`, que
le ticker teste a la place.

Les six entrees de `data/jobs.json` qui portaient sur ces blocs cessent d'etre inertes. Le
decompte de `/metiers audit` passe de 61 a 55.

### 2026-11-08 (suite) — « rien ne se passe » : l'erreur que le jeu avale

**Signalement** : clic droit sur un cobblebreaker et sur un crusher, rien, aucun message.

**La cause est dans le log, en une ligne**, et nulle part ailleurs :

```
java.lang.IllegalArgumentException: Container size 7 is smaller than expected 9
	at net.minecraft.world.inventory.ChestMenu.<init>
	at fr.atraxterra.dohy.palamod.machine.MachineBlockEntity.createMenu(MachineBlockEntity.java:151)
	at fr.atraxterra.dohy.palamod.machine.PalaMachineEvents.onRightClickBlock
[Server thread/ERROR] Failed to handle packet ServerboundUseItemOnPacket, suppressing error
```

Le coffre du chapitre 4 ouvrait un `GENERIC_9x1`, qui exige **neuf** cases ; le cobblebreaker
en a sept, le crusher trois. `checkContainerSize` jetait, et **le jeu supprime l'exception** :
« suppressing error ». 183 occurrences pour le cobblebreaker, 111 pour le crusher, et pas un
mot a l'ecran. C'est la pire variante du defaut qui revient a chaque chapitre — compile,
charge, demarre, et echoue sans trace visible.

**Ce n'etait pas le code courant.** Le jar installe avait la PR #37 (exemption creatif) mais
**pas** la #36 (interfaces) : la branche du creatif partait d'un `main` d'avant le merge des
interfaces, donc un build de cette branche gardait l'ancien `createMenu` a `ChestMenu`.
Verifie au `javap` sur le jar installe : ni `MachineMenu`, ni `PalaMenus`, et un
`invokespecial ChestMenu.<init>` dans `createMenu`. `main` a ete fusionne dans la branche pour
que les deux correctifs voyagent ensemble.

**Le garde-fou, pour que ce ne soit pas une lecon jetable.** L'invariant viole etait : la taille
de l'inventaire doit egaler le nombre de cases du menu. Il reviendra au chapitre 5, ou chaque
machine ajoute un `SLOT_COUNT` et une disposition. `check_assets.py` compare donc le
`SLOT_COUNT` de chaque `*BlockEntity` au nombre de cases de son interface. Verifie en passant
le cobblebreaker a 6 :

```
::error::gui : CobblebreakerBlockEntity.java declare SLOT_COUNT=6 mais l'interface a 7 cases. L'ouverture echouera en silence, l'erreur etant supprimee par le jeu
```

**Et la sonde voit enfin les membres proteges.** Deux fois dans la journee j'ai bute sur des
crochets invisibles a la reflexion : `renderLabels` (supprime, remplace par `extractContents`)
et `getRenderShape`. La reflexion ne montre que le public, et ne dit **jamais** ce qu'une
methode retourne. `gradle bytecodeProbe -Pjavap=<classe> -Pmember=<methode>` lance
`javap -p -c -constants` sur le classpath : membres proteges et corps des methodes. C'est la
technique qui a servi a relever le PalaMod depuis son jar, maintenant disponible pour Minecraft
lui-meme.

### 2026-11-08 (suite) — le creatif ne passe plus par les verrous

**Demande du joueur** : en creatif, pouvoir ouvrir et utiliser les items qui demandent un
niveau de metier.

**Fait**, et la ou il fallait. L'exemption est dans `JobGateEvents`, **pas** dans
`JobGate.allows`. La distinction n'est pas cosmetique : `allows` repond « ce joueur a-t-il le
niveau ? », et le Hub, `JobsMenu` et `/metiers` s'en servent pour compter les deverrouillages
et afficher la progression. Exempter la-bas aurait affiche **« 70/70 » a un administrateur de
niveau 1**, et masque sa vraie progression des qu'il repasse en survie — un bug de confiance
dans l'interface, pour une commodite de construction. Ici, `allows` dit toujours la verite et
seule l'application choisit de ne pas s'en servir.

Trois gestionnaires, trois appels a `exempt(player)`, qui teste `player.isCreative()` —
`isCreative()` releve a la sonde avec `hasInfiniteMaterials()` et `gameMode()`, pas pris de
memoire.

**La faute que ca ouvre, et qui arrivera au chapitre 5.** Les seedplanters, le totem et le
grinder ajouteront des verrous. Un quatrieme gestionnaire ecrit sur le modele des trois
autres mais sans le test d'exemption **compile, se charge, tourne** — et bloque les
administrateurs en creatif sans un mot dans les logs. Personne ne le remarque avant qu'un
joueur s'en plaigne.

`tools/check_job_gates.py` lit les gestionnaires `@SubscribeEvent` de la classe et exige que
chacun appelle `exempt(`. Il verifie aussi les deux autres facons de casser ca : une `exempt()`
qui ne teste plus aucun mode de jeu, et l'exemption migree dans `allows`. Verifie en provoquant
les trois ; les trois remontent nommement, dont le cas du chapitre 5 ecrit tel qu'il le sera :

```
::error::onSeedplanterUse n'appelle pas exempt() : ce verrou s'appliquerait aussi en creatif, et ca ne se voit qu'en jeu
::error::exempt() ne teste aucun mode de jeu : elle ne peut donc plus reconnaitre un joueur en creatif
::error::JobGate.allows teste isCreative : l'exemption appartient a JobGateEvents. Ici elle afficherait « tout deverrouille » dans /metiers et masquerait la vraie progression
```
### 2026-11-08 (suite) — des interfaces a nous, et ce que le coffre cachait

**Demande du joueur** : des interfaces customs au lieu du coffre vanilla. Option 2 retenue —
un vrai `AbstractContainerMenu` cote serveur et un `AbstractContainerScreen` cote client.

**Ce que le coffre cachait, et pourquoi c'etait un vrai probleme.** Le chapitre 4 adossait
l'inventaire des machines a un `ChestMenu` pour n'ecrire aucune ligne de code client. La limite
n'etait pas esthetique : **un coffre ne synchronise que des objets**. Aucun entier ne transite,
donc aucune jauge, aucune cadence. Le cobblebreaker a quatre paliers dont le seul effet est la
vitesse — et le joueur qui depensait un lingot de paladium pour passer de 400 a 100 ticks
**n'avait aucun moyen de voir que son amelioration avait pris**, sinon le chronometre. Une
machine qui cache son unique variable d'amelioration est une machine qui ne recompense pas.

**1. Le canal : `ContainerData`, deux entiers.** C'est le seul chemin qui synchronise des
entiers d'un menu ouvert sans ecrire de paquet reseau — `broadcastChanges` les envoie quand ils
changent. Le socle expose l'avancement du cycle **et sa duree totale**. La duree y figure parce
que celle du cobblebreaker depend de son palier, que le client ne peut pas deduire ; l'ecran ne
fait que le rapport des deux et n'a donc rien a savoir d'aucune machine. `cycleDuration()` rend
zero quand la machine ne peut pas tourner, ce qui donne a l'ecran « aucune progression » sans
qu'il connaisse les conditions de chacune.

**2. Un menu generique, deux dispositions.** `MachineMenu` est le meme pour les deux machines ;
seule change sa `MachineLayout`. Le cobblebreaker met son entree en haut et ses six bacs en
rangee, **ranges du metal le plus courant au plus rare de gauche a droite** — l'ordre dans
lequel ils se remplissent, donc la rarete lisible sans explication. Le crusher reprend la
disposition du fourneau vanilla (matiere, combustible, resultat), que tout le monde sait lire.

**3. Le shift-clic a fallu le filtrer.** Sans `canPlaceItem`, une pierre pouvait partir dans un
bac de sortie du cobblebreaker, **hors d'atteinte de la machine**. Les cases de sortie declarent
donc `input = false` et chaque machine filtre ce qu'elle accepte. Le crusher, lui, accepte tous
les fruits en haut et tous les charbons melanges en bas sans verifier qu'ils vont ensemble :
c'est le couple que `matchingRecipe` exige, et filtrer plus tot empecherait de preparer la
machine en deux gestes.

**4. Le sens de remplissage n'est pas l'axe.** La fleche du cobblebreaker est verticale et se
remplit **du haut vers le bas**, parce qu'elle pointe vers le bas ; la flamme du crusher est
verticale aussi mais **monte**. Reutiliser un seul booleen pour les deux remplissait la fleche a
l'envers. `Sprite` porte donc `vertical` (l'axe) et `fillUp` (le sens), separement.

**5. Le probleme reel de ce chapitre : deux sources pour un meme chiffre.** Les positions des
cases vivent forcement a deux endroits — `tools/gen_gui.py` dessine les creux dans la texture,
`MachineLayout` les declare au menu. Un decalage de deux pixels donne une interface ou les
objets flottent a cote de leur creux, et **rien ne le signale** : ni la compilation, ni le
chargement, ni un demarrage reussi. C'est la meme classe de faute que les textures violettes du
chapitre 2 et le crash d'initialisation statique d'hier : correcte pour le compilateur, fausse
en jeu.

Traitee de la meme facon : le generateur emet `data/gui_layout.json`, et `check_assets.py`
compare ce manifeste aux constantes Java — positions, roles, coordonnees et taille des sprites,
dimensions du panneau, inventaire du joueur, et la taille 256x256 que `MachineScreen` suppose a
chaque `blit`. Verifie en cassant volontairement trois choses : un slot decale de 2 px, un role
`fuel` declare non-entree, un `ARROW_FULL_V` desaccorde. Les trois sont remontees nommement.

**Ce que 26.2 change pour un ecran.** `GuiGraphics` n'existe plus : le rendu d'interface est
passe en mode retenu, un ecran **extrait** son etat dans un `GuiGraphicsExtractor` que le moteur
rend ensuite. `renderBg` devient `extractBackground`, et `blit` prend un pipeline
(`RenderPipelines.GUI_TEXTURED`) en premier argument. C'est le premier ecran du mod, et le
risque reste contenu : un ecran de conteneur ne touche pas au pipeline de soumission en monde,
qui est la vraie difficulte de cette version.

**Le compteur du crusher, branche apres la sonde.** Le crusher accumule des fruits par recette
avant de rendre quoi que ce soit — **jusqu'a 128 pour l'orangeblue**. C'etait l'etat le plus
volumineux du chapitre et il n'etait visible nulle part : un joueur ne pouvait pas savoir s'il
en etait au troisieme ou au cent-vingtieme fruit. Je ne l'ai pas branche a l'aveugle : une
sonde a d'abord liste `AbstractContainerScreen`, `GuiGraphicsExtractor` et `Font`.

Ce qu'elle a donne, et qu'aucune memoire ne pouvait donner :

- **`renderLabels` n'existe plus.** Le texte d'un ecran de conteneur se place dans
  `extractContents`, qui dessine les cases et les libelles. Ecrire le compteur dans
  `extractBackground` l'aurait mis **sous les objets**.
- **`getGuiLeft` / `getGuiTop` sont marques pour suppression**, remplaces par `getLeftPos` /
  `getTopPos`. Le premier jet compilait avec deux avertissements ; corrige.
- `GuiGraphicsExtractor.centeredText(Font, String, int x, int y, int color)`, ou `x` est le
  centre. Et `getFont()` est public sur l'ecran.

Le compteur affiche le bac de la recette chargee ; machine vide, celui qui est le plus avance,
plutot que rien — un joueur qui revient apres une pause veut savoir ou il en etait, pas
decouvrir un zero qui lui ferait croire son travail perdu. Tous les bacs a zero : rien
d'affiche, parce qu'un « 0/0 » vaut moins que le vide. La position du compteur est verifiee par
le meme garde-fou que les cases.

### 2026-11-08 (suite) — le mod ne demarrait plus, et pourquoi la CI ne pouvait pas le voir

**Crash au lancement du chapitre 4** : `ExceptionInInitializerError` pendant la construction du
mod. Cause trouvee en lisant le code, pas le rapport — celui-ci ne porte pas la trace de
l'initialiseur.

Dans `PalaMachines`, le champ `BLOCK_ITEMS` appelait `blockItems()`, qui parcourait
`ORDERED_BLOCKS` **declare trois lignes plus bas**. Les champs statiques s'initialisent dans
l'ordre du fichier : la liste valait encore `null`.

**Ce qui rend ce bug mauvais, c'est qu'il est invisible a la compilation.** Une lecture
*directe* d'un champ declare plus bas est refusee par le compilateur (« illegal forward
reference ») ; **passer par un appel de methode contourne la regle**. Le jar se construit, la CI
est verte, et le jeu refuse de demarrer. Reproduit a l'identique sur un exemple minimal de six
lignes, puis verifie que la forme corrigee, elle, est bien rejetee a la compilation.

**Deux parades, posees ensemble.**

1. **La liste est passee en argument** a `blockItems(ORDERED_BLOCKS)`. Le compilateur retrouve
   alors la forward reference : remonter le champ devient une **erreur de compilation** au lieu
   d'un plantage au demarrage.
2. **`tools/check_static_init.py`** suit le meme chemin que la JVM — champ statique, methode
   appelee, champs qu'elle lit — et signale ceux declares plus bas. Verifie en remettant la
   faute : il la nomme et dit quoi faire.

Lecon pour la suite : la CI de ce projet valide la **compilation**, pas le **chargement**. Tout
ce qui se passe entre les deux — ordre d'initialisation statique, enregistrements, datapacks —
ne se voit qu'en jeu. Les controles de `tools/` existent pour couvrir cet angle mort, un cas a
la fois.


### 2026-11-08 (suite) — chapitre 4 : cobblebreaker et crusher

**Le socle des block entities est pose**, et avec un choix qui tient tout le chapitre.

**1. L'interface d'une machine est un coffre vanilla.** Une machine demande normalement un
`AbstractContainerMenu` **et un ecran cote client** — donc du code de rendu, que ce mod evite
depuis le depart. En adossant l'inventaire de la machine a un `ChestMenu`
(`ChestMenu(MenuType, int, Inventory, Container, int)`, verifie a la sonde), on obtient une
interface fonctionnelle, compatible shift-clic et entonnoirs, **sans une ligne de code client**.

Ce qu'on y perd : pas de barre de progression dessinee. Les machines disent donc leur etat
autrement — et c'est pour ca que **le palier du cobblebreaker est une propriete d'etat du
bloc** : la machine change de texture quand on l'ameliore, donc le joueur voit son palier de
l'exterieur. Ce n'est pas cosmetique, c'est ce qui remplace la jauge.

**2. Le cobblebreaker, au tick pres.** Cadences 400 / 266 / 160 / 100 ticks, et un tirage sur
250 dont le wiki ne dit pas un mot :

| Tranche | Lot | Chance |
|---|---|---|
| [0 ; 0,111[ | paladium | 0,044 % |
| [0,111 ; 3[ | titane | 1,16 % |
| [3 ; 7[ | amethyste | 1,60 % |
| [7 ; 12[ | diamant | 2,00 % |
| [12 ; 20[ | or | 3,20 % |
| [20 ; 30[ | fer | 4,00 % |
| [30 ; 250[ | **rien** | **88 %** |

Une pierre sur huit rend quelque chose. Il faut en moyenne **20 250 pierres** pour un lingot de
paladium : le cobblebreaker est une rente de fond, pas une source de metal. Les multiplicateurs
annonces par le wiki (x1,5 / x2,5 / x4) tombent exactement juste a partir des cadences, ce qui
les confirme l'un l'autre.

**3. Le crusher, et une adaptation assumee.** 100 ticks par fruit, quatre recettes conformes au
wiki. L'original demandait de **cliquer un bouton** pour vider un bac plein ; sans interface
dessinee, le lot tombe automatiquement dans l'emplacement de sortie. Meme nombre de fruits pour
le meme nombre de lingots, un clic en moins.

Les deux machines ne traitent pas le manque de place pareil, et c'est voulu : le cobblebreaker
perd son lot quand le bac est plein (comportement d'origine, le cout est une pierre), le
crusher refuse de broyer le dernier fruit si le lot ne tient pas (le cout serait des dizaines
de minutes de recolte).

**4. Le totem passe au chapitre suivant, et je dis pourquoi.** Ses deux constantes de cadence
(`waiting` 1000, `timeforgrowth` 10000) sont **ambigues** : millisecondes ou ticks, un facteur
20 d'ecart sur l'equilibrage. Il vaut mieux l'etablir que le deviner.

**5. Deux defauts trouves dans l'outillage, et corriges.**

- `tag()` **ecrasait** au lieu d'accumuler. Minerais, blocs de stockage et machines ecrivent
  tous dans `mineable/pickaxe` : le dernier appel effacait les precedents. Un tag efface ne
  produit aucune erreur — juste un bloc qui se casse a la main a vitesse normale.
- `check_assets.py` ne lisait que le paquet racine (`glob` au lieu de `rglob`). Les machines
  vivant dans un sous-paquet, **tous leurs assets etaient declares morts a tort**. Le controle
  a donc attrape sa propre lacune, ce qui est exactement son role.

**6. Les verrous de metier cessent d'etre inertes.** `data/jobs.json` nommait
`palamod:cobblebreaker` et `palamod:crusher` depuis le chapitre 1 ; aucune ligne de logique de
verrou n'a ete ecrite ici. `PalaMachineEvents` lit `isCanceled()` avant d'ouvrir l'interface,
sinon le refus s'afficherait et l'interface s'ouvrirait quand meme.


### 2026-11-08 (suite) — terre fertilisee, et bascule sur le pack officiel

**Deux corrections demandees par le joueur apres essai en jeu.**

**1. La terre fertilisee manquait, et c'etait une omission.** Contrairement au totem, c'est un
bloc simple sans block entity : elle appartenait bien au chapitre des cultures. Son mecanisme
est dans `BlockConnectedDirt` et n'est **nulle part sur le wiki** — a chaque tick aleatoire, le
bloc fait passer **deux ticks de croissance supplementaires** a la plante du dessus. Avec celui
qu'elle recoit deja, elle avance environ **trois fois plus vite**.

Deux variantes, comme le booleen `tilled` d'origine : la brute porte l'herbe, les fleurs et les
pousses d'arbre, la labouree porte les cultures, et la houe fait passer de l'une a l'autre.
**Les deux accelerent** — la methode n'est pas conditionnee au booleen, donc la version brute
nourrit aussi les arbres.

Trois API trouvees a la sonde avant d'ecrire : `UseHoeEvent` est remplace par
`BlockToolModificationEvent` (avec `ItemAbilities.HOE_TILL`), NeoForge a **conserve**
`canSustainPlant` (il rend un `TriState`), et `BlockState.randomTick` est public — ce qui
compte, parce que la methode `randomTick` du bloc est protegee et donc inaccessible depuis une
autre classe. C'est par la que le serveur tique lui-meme les blocs.

Casser l'une ou l'autre variante rend de la terre **brute** : un coup de houe mal place ne
coute rien.

**Une seule recette inventee dans tout le portage, et elle est signalee.** Le PalaMod n'en
donne aucune — sur le serveur, la terre fertilisee s'achetait. Plutot que de la laisser
inaccessible hors creatif : un bloc d'os entoure de huit terres donne huit blocs. Thematique
(des os, donc de l'engrais), calibre pour une ferme, et dans un fichier de datapack donc
modifiable sans recompiler. Elle n'accelere que la croissance, jamais le rendement.

**2. Les textures viennent desormais du pack officiel, plus du jar.** 60 des 64 textures en
sortent ; le jar ne sert plus que pour les quatre que le pack n'a pas (`connectedDirt`,
`trixium_block`, `compressed_endium`, `particle_green_paladium`).

Benefice inattendu : **le pack corrige des defauts du jar**. C'est lui qui porte le bon
`endium_block` en 16x16, la ou le jar traine trois homonymes dont deux en 15x15 — le piege du
correctif precedent. Le repli n'est jamais silencieux : le generateur compte la provenance et
nomme chaque fichier repris au jar.


### 2026-11-08 — chapitre 3 : les cultures, et un mecanisme absent du wiki

**Le vrai mecanisme des cultures n'est pas celui que le wiki decrit.** Lu dans
`BaseBlockCrops.getDrops` : **a maturite, un tirage sur 10 000 decide entre un lingot et le
fruit** — le lingot *remplace* le fruit. Aubergine 8 % → lingot d'amethyste, cerfeuil 5 % →
titane, kiwano 2 % → paladium, orangeblue 0,25 % → pepite d'endium.

L'agriculture est donc une **voie d'acces aux metaux a part entiere**, parallele au minage. Ca
explique enfin pourquoi le crusher est verrouille sur le Fermier et non sur le Mineur, ce qui
semblait incoherent au chapitre 1.

**L'orangeblue ne s'auto-entretient pas** : un second tirage, sur 30, ne rend sa graine que
6,67 % du temps. Delibere — c'est la seule source d'endium du jeu.

**Une culture immature ne lache rien**, pas meme sa graine. Plus dur que le ble vanilla, et
reproduit tel quel : casser une pousse par erreur coute la graine.

**Le compromis de portage, et ce qu'on fait pour le payer.** `CropBlock` est cable sur `AGE_7`
(8 stades) en 26.2 et n'expose plus de `getAgeProperty()`. L'aubergine et le cerfeuil ont 8
stades d'origine : exacts. Le kiwano et l'orangeblue en ont 10 — les ramener a 8 les ferait
murir 20 % plus vite, ce qui n'est pas anodin pour la seule source d'endium. La compensation
porte sur la **cadence** : `PalaCropBlock` ignore 20 % des ticks pour ces deux cultures, donc le
*temps total* de maturation ne bouge pas. Huit etapes visibles, meme attente.

**XP d'agriculture ajoutee, et c'est necessaire et non cosmetique.** Sans elle la chaine de
deblocage se mordrait la queue : un joueur a Fermier 35 qui passe aux aubergines ne gagnerait
plus rien et devrait retourner au ble pour atteindre le cerfeuil au 60. Valeurs **calibrees**
(8 / 15 / 30 / 60) contre les reperes de `skills.json` — vanilla 2 a 3, cultures rares 40.
La condition de maturite de `SkillEvents` s'applique deja sans modification : elle teste
`AGE_7 >= 7`, ce que ces cultures utilisent.

**Le garde-fou d'assets est remplace par une vraie validation de chaine.** L'ancien comparait
des noms ; les cultures n'ont ni item de bloc ni texture a leur nom, ce qui aurait demande des
cas particuliers. `tools/check_assets.py` remonte desormais la chaine comme le jeu la remonte —
enregistrement Java → blockstate → modele → texture, plus definition d'item, butin et noms
francais. **Aucune** des fautes qu'il cherche ne fait echouer la compilation. Verifie en cassant
les trois cas a la main : texture de modele absente, definition d'item supprimee, blockstate
pointant sur un modele inexistant. Les trois sont remontes.

**Trois API changees en 26.2, trouvees a la sonde avant d'ecrire** : `ItemNameBlockItem`
n'existe plus (les graines sont de simples `BlockItem`, le detour par le nom n'a plus de raison
d'etre maintenant que l'identifiant est explicite) ; `BlockEntityType$Builder` non plus (il faut
le constructeur) ; et `noCollision` s'ecrit avec **un seul « s »** — la faute de frappe
historique `noCollission` a ete corrigee. Cette derniere aurait coute un aller-retour de CI.

**Decoupage revu** : le totem de fertilite et les cinq seedplanters passent au chapitre 4. Ils
sont annonces dans les cultures mais ce sont des **block entities et de l'automatisation** —
meme surface d'API que le cobblebreaker et le crusher (`BlockEntityType`, tickers,
`ValueInput`/`ValueOutput`). Les regrouper par technologie plutot que par theme fait un
chapitre 4 coherent, et laisse celui-ci livrable tout de suite. Les cultures sans totem sont
deja jouables de bout en bout : semer, attendre, recolter.


### 2026-11-07 (suite) — chapitre 2 : les minerais, et deux formats établis sur preuve

**Prérequis non demandé mais nécessaire** : le cobblebreaker rend des particules, le crusher
consomme des charbons mixés et rend des lingots. Sans ces items, les chapitres machines et
cultures n'ont ni entrée ni sortie.

**37 objets** sous le namespace `palamod` : 6 minerais avec leur génération, 7 blocs de
stockage, 7 particules, 5 lingots + findium/trixium/pépite/fragment d'endium, 4 compressés,
4 charbons mixés, un onglet créatif.

**1. Les assets sont générés, pas écrits.** `tools/palamod_assets.py` produit **206 fichiers**
depuis le jar de PalaMod. Un item demande trois fichiers, un bloc six ; à la main c'est une
faute de frappe garantie, et une faute de frappe dans un chemin de modèle **ne casse pas la
compilation** — elle donne une texture violette découverte des semaines plus tard.

Les textures viennent du **jar de PalaMod**, pas du pack Faithful : ce sont les textures par
défaut du mod, le pack officiel les remplace ensuite. C'est tout l'intérêt du namespace
`palamod`.

**2. Deux formats tranchés sur preuve, pas devinés.** La tâche `gradle packMeta`, ajoutée à la
sonde, lit le jar de Minecraft et celui de NeoForge au lieu de supposer :

- `pack.mcmeta` : MC 26.2 annonce `resource 88.0` / `data 107.1`, et le jar universel de
  NeoForge déclare `min_format` = `max_format` = `[107, 1]`. Ce sont des paires
  `[majeur, mineur]`, et l'ancienne forme `pack_format` + `supported_formats` est abandonnée.
  **Ça ferme un point resté ouvert depuis la phase 0** — et ce n'était pas cosmétique : un
  format refusé fait rejeter le pack entier, donc tout le chapitre.
- Dossiers de données **au singulier** : `loot_table/`, `recipe/`, `tags/`, `worldgen/`, et
  `assets/<ns>/items/` pour les définitions d'item. Listés dans le jar vanilla, pas supposés.

La sonde affiche aussi désormais la **valeur** des constantes et non juste leur type. Ça n'a
pas suffi ici — le `<clinit>` de `SharedConstants` touche au jeu et part en
`NoClassDefFoundError` — d'où la lecture directe du jar.

**3. Le fer, l'or et le diamant n'ont pas de lingot propre.** Leurs particules se craftent en
items **vanilla**. Un fer parallèle au fer du jeu casserait tout l'équilibrage du shop, qui
raisonne sur `minecraft:iron_ingot`. Seules les matières que Paladium ajoute vraiment ont leur
lingot.

**4. Les chiffres viennent du code, sauf un, et c'est dit.** Dureté, résistance et niveau de
pioche sont relevés dans `PWorld` ; les tailles de filon dans `BaseWorldGenerator` (améthyste 8,
titane 6, paladium 4, le reste 3). **Les hauteurs d'origine sont écartées volontairement** : en
1.7.10 le monde allait de 0 à 255 et la deepslate n'existait pas, donc les recopier
concentrerait les minerais au mauvais endroit d'un monde qui descend à −64. Nombre par chunk et
profondeur sont calibrés sur l'analogue vanilla de chaque niveau de pioche.

**5. Garde-fou de CI.** Les assets sont générés, l'enregistrement Java est écrit à la main :
les deux listes peuvent dériver, et une dérive **ne casse pas la compilation**. Un item
enregistré sans définition d'item sort violet ; un asset sans enregistrement est un fichier
mort. La CI compare les deux sens, vérifie les tables de butin, et refuse de passer à vide si
les motifs ne reconnaissent plus les fabriques.

**6. Trouvaille** : le code a **sept** particules de minerai, le wiki en annonce six. La
particule de paladium vert existe, sa texture est dans le jar, elle est enregistrée.

**Pas encore fait, volontairement** : les recettes des charbons mixés. Le wiki donne leurs
rendements (or ×6, améthyste ×8, titane ×8, paladium ×1) mais pas leurs ingrédients. Elles
arrivent au chapitre des machines, où le `CraftRegistry` de PalaMod les donnera — les inventer
ici serait un chiffre de plus à défaire.

**Le seul point non vérifiable sans lancer le jeu** : le chemin du modificateur de biome
NeoForge (`data/palamod/neoforge/biome_modifier/ores.json`). Le jar de NeoForge n'en embarque
aucun, donc rien à comparer. Si le chemin est faux, seule la génération des minerais est
muette — le reste du chapitre tient.

### 2026-11-07 — chapitre 1 : les métiers, et la vérité prise au bytecode

**Demandé** : convertir le PalaMod en 26.2, par chapitres, en commençant par les métiers.

**1. Les métiers sont un nom donné aux skills, pas un système de plus.** Choix du joueur
entre trois options. La conséquence pratique est qu'il n'y a **rien à sauvegarder** :
`JobApi.level()` délègue à `SkillApi.levelOf()`, donc aucun attachment, aucune migration, et
aucun moyen que les deux chiffres divergent. Un neuvième skill, `alchemy`, est créé pour
l'Alchimiste, qui était le seul métier sans équivalent.

**2. Le wiki ne suffisait pas, et il se trompe.** La première version de `data/jobs.json`
était écrite depuis le wiki. Le joueur a ensuite fourni `PalaMod-10.3.0.pala` : les vraies
tables y sont, `addBlacklistedCraft(niveau, item)` et `addBlacklistedUsage(niveau, item)`,
72 et 53 entrées. Deux scripts (`tools/extract_jobs.py`, `tools/palamod_jobs.py`) les lisent
au bytecode et génèrent le datapack — **70 verrous**, jamais écrits à la main.

Écart trouvé au passage : le wiki place le totem de fertilité au niveau 55, le code au 70.

**3. Le facteur d'échelle est vérifié, pas supposé.** PalaMod compte 20 niveaux par métier,
les skills 100 : les niveaux sont multipliés par 5. Deux contrôles indépendants contre le
wiki Java, lui déjà gradué sur 100 : cobblebreaker niveau 5 → 25, annoncé 25 ; crusher
niveau 8 → 40, annoncé 40. Deux correspondances exactes.

**4. Le verrou ne bloque pas le craft, et c'est un choix.** Paladium le bloquait
(`JobsConstants.CRAFTING_NOT_ALLOWED`). La sonde d'API a établi que
`PlayerEvent.ItemCraftedEvent` **n'implémente pas `ICancellableEvent`** en 26.2. Il ne reste
que des contournements, et tous détruisent les ingrédients déjà consommés — principe 4,
rien d'irréversible. Donc on verrouille la **pose** (`BlockEvent.EntityPlaceEvent`, annulable,
l'annulation rend l'item) et l'**usage** (`PlayerInteractEvent.RightClickBlock` et
`RightClickItem`). Une machine qu'on ne peut ni poser ni actionner est verrouillée pour de
bon ; l'objet attend dans un coffre, ce qui est plus doux que l'original sans être plus
permissif sur ce qui compte.

Anti-spam du refus : un clic droit maintenu part plusieurs fois par seconde, le message
noierait le chat. 40 ticks par joueur, indexés par UUID comme `SkillBossBar`.

**5. Les chapitres suivants n'écriront aucune logique de verrou.** Ils enregistrent leurs
blocs et ajoutent une ligne au datapack. Corollaire assumé : les 70 entrées nomment des items
qui n'existent pas encore, donc elles sont **inertes**. Le chargement les signale et
`/metiers audit` les liste — même filet que `UpgradeApi.EFFECTS` et
`SkillConfig.IMPLEMENTED`, posé pour la même raison : un verrou déclaré et jamais appliqué
fait croire que la porte est fermée.

**6. Garde ajouté dans `SkillsMenu`.** La grille était câblée pour huit skills
(`SLOTS_GRID.length == 8`) en lisant `Skill.values()[index]` : le neuvième aurait disparu de
l'écran **sans aucune erreur**. Grille passée en 3×3, et un débordement s'annonce désormais
au lieu de se taire.

**7. Sondes d'API lancées avant d'écrire**, six classes puis quatre. Confirmé :
`PlayerBrewedPotionEvent` existe et porte `getStack()` ; `RightClickBlock` et
`RightClickItem` sont annulables et exposent `getUseBlock`/`getUseItem` en `TriState` ;
`ItemStack.is(TagKey)` existe. C'est ce qui a permis de trancher le point 4 avant d'écrire
une ligne, au lieu de le découvrir à la compilation.

Spec complète de ce qui a été extrait : [`docs/PALAMOD.md`](docs/PALAMOD.md).

### 2026-11-06 (fin) — zéro perk inerte, et un puits à argent permanent

Carte blanche donnée, hors « raisons de quitter la base ».

**1. Les 33 perks inertes sont réglés — il en reste 0 sur 160.**

Six types sont désormais implémentés dans `skill/SkillEffects` :
`harvest_bonus`, `tree_chop`, `loot_bonus`, `treasure_chance`,
`no_fall_damage_below`, `anvil_cost_reduction`.

Six types sont **inimplémentables en 26.2** et ont été remplacés dans le
datapack par des perks équivalents qui fonctionnent. Ce que la sonde a établi :
pas d'évènement de durabilité, pas de `BonemealEvent`, **pas de
`BlockEvent.BreakEvent`** (il a disparu), et la vitesse d'un four ne se rattache
à aucun joueur. Donc :

| Type retiré | Devient | Pourquoi ce choix |
|---|---|---|
| `fishing_speed` | `double_drop_chance` sur les prises | Même effet économique, et le libellé ne mente pas |
| `tool_durability` | `attribute block_break_speed` | Un outil entretenu travaille plus vite |
| `smelt_speed` | `attribute armor` | Un forgeron porte ce qu'il forge |
| `smelt_fuel_efficiency` | `attribute armor_toughness` | idem |
| `scaffold_assist` | `attribute step_height` | Monter d'un bloc sans sauter : ce que l'échafaudage apportait |
| `bonemeal_efficiency` | `harvest_bonus` | Rejoint une échelle implémentée |

**Piège évité dans `tree_chop`** : `destroyBlock` refait passer chaque bûche par
`BlockDropsEvent`, donc l'abattage se serait rappelé pour chaque bûche qu'il
venait de casser — récursion exponentielle sur un grand arbre. Verrou statique
`felling`. Les *autres* effets continuent de s'appliquer aux bûches abattues
(XP et collections comptent l'arbre entier) ; seule la propagation est bloquée.

L'abattage respecte aussi le suivi des blocs posés : un plancher de bois à côté
de l'arbre ne part pas avec lui.

**Duplication supprimée** : `SkillsMenu` tenait sa propre liste des types actifs
en face de `SkillConfig.IMPLEMENTED`. Deux listes auraient dérivé, et c'est
l'écran qui aurait fini par mentir. Une seule source désormais,
`SkillConfig.isImplemented`.

**2. Arbre d'améliorations permanentes** (`upgrade/`), huit branches,
24 paliers, 14,83 G pour tout monter.

C'était le trou de conception le plus sérieux du mod : tous les autres puits à
argent sont consommables ou ponctuels — booster, caisse, assurance — et
l'autosell à 500 M est un achat **unique**. Passé le mois 4, l'argent n'avait
plus de destination.

**Recalibré une fois** : la première version chiffrait **328 G** (escalade ×4,
cinq paliers sur certaines branches), soit plus de seize mille heures même à
20 M/h. Les derniers paliers auraient été du contenu mort — pire que pas de
palier. Ramené à ×2,6 avec moins de paliers ; le premier palier de chaque
branche tient entre 25 M et 400 M, donc accessible dans les premiers mois.

**Une branche abandonnée parce qu'impossible** : elle devait ajouter des rangées
au coffre de vente, mais un menu de coffre plafonne à six rangées et le coffre
de vente y est déjà. Devenue « Negoce » (remise d'achat).

**La règle posée** : `UpgradeApi.EFFECTS` liste les huit effets que le code lit
réellement, et le chargement du datapack prévient pour tout effet absent. Même
filet que pour les perks, posé pour la même raison — une amélioration payée
plusieurs milliards doit faire quelque chose.

Deux garde-fous d'équilibrage : « Résilience du marché » est volontairement la
plus chère car elle atténue le seul vrai frein de l'économie, et son maximum
fait **mordre la borne `MAX_FLOOR`** de 0,75 (plancher cumulé 0,85 sur un
`FOUND`) — le frein survit donc à tous les achats possibles, par construction.
Et « Plafond de banque » relève le plafond et **jamais le taux**, sinon attendre
redeviendrait plus rentable que jouer.

### 2026-11-06 (soir) — barre de skills, 100 niveaux, 25 paliers

**1. Barre de boss pour les skills** (`skill/SkillBossBar`). Le point technique
qui décide tout : `ServerBossEvent` est **entièrement côté serveur** — le jeu
envoie les paquets, le client vanilla dessine. C'est donc le seul affichage
riche en haut de l'écran qui n'ajoute pas une ligne de code client, et le mod
reste avec un seul morceau de rendu (le HUD de solde), ce qui le met à l'abri
des refontes de rendu comme celle de 26.2.

Sondé avant d'écrire, et bien vu : le constructeur exige un **UUID**
(`ServerBossEvent(UUID, Component, BossBarColor, BossBarOverlay)`), ce que la
signature habituelle à trois arguments ne laissait pas deviner. Valeurs
d'énumération confirmées aussi : 7 couleurs, 5 recouvrements.

Une barre par joueur, renommée au changement d'activité. S'efface après 5 s sans
XP, 8 s sur une montée de niveau. État transitoire, hors sauvegarde — une barre
est de l'affichage, pas une donnée de jeu.

Les entrées sont retrouvées **par UUID** et non gardées comme références de
joueur : un joueur déconnecté n'est plus dans la liste, son entrée est jetée. Pas
besoin d'écouter la déconnexion, et aucune référence à une entité morte ne
traîne. `removeAllPlayers()` évité — il n'était pas dans la sonde.

**2. Skills à 100 niveaux**, avec recalibrage obligatoire. Garder `lvl^1.8`
aurait donné **961 h pour un seul skill** à 15 k XP/h, contre 140 h pour le
niveau 50 — trois fois la saison entière pour un huitième du contenu. Exposants
descendus : XP 1,8 → **1,6**, argent 1,5 → **1,4**.

Résultat : le 50 devient un jalon de milieu de partie (69 h au lieu de 140), le
100 l'horizon longue durée (412 h). Les 8 skills au maximum rapportent 160 M
cumulés, toujours sous les 500 M de l'autosell — le principe « un skill est un
bonus, pas un revenu » revérifié chiffre en main.

**20 perks par skill** au lieu de 10. Les 10 ajoutés n'utilisent **que les trois
types réellement appliqués** (`attribute`, `double_drop_chance`, `xp_bonus`) :
un perk annoncé dans l'interface mais sans effet en jeu est pire que pas de
perk. `nuclear` n'en avait **aucun** — il reçoit une échelle complète de 20.

Garde ajouté dans `SkillsMenu` : 20 perks pour 21 emplacements, ça tient de
justesse, donc le dernier emplacement annonce le débordement plutôt que de
laisser des perks disparaître sans bruit si la table s'allonge.

**3. Collections à 25 paliers.** Tête raide conservée (×2 à ×5 sur les dix
premiers), queue dense ajoutée (×1,11 sur les quinze suivants) : la tête est la
progression, la queue est la durée de vie. Un palier de queue vaut 10 à 60 h
d'activité ciblée. Les valeurs de tête n'ont pas bougé, pour ne pas déplacer le
palier des collections déjà entamées.

Le bonus de plancher passe en **courbe concave** jusqu'à 0,30 : `+0,060` au
premier palier, `+0,003` au dernier. Il ne suit délibérément pas le nombre de
paliers — vingt-cinq crans de 0,03 auraient donné 0,75, soit la borne entière
(voir `MAX_FLOOR`, resserrée ce matin) consommée par les seules collections.

Les exceptions gardent leur longueur propre : un item rare a moins de paliers,
donc moins de bonus.

### 2026-11-06 — dix paliers, vente libre, NTM par rareté

**1. Dix paliers de collection** au lieu de six. Trouvables jusqu'à 50 000,
farmables jusqu'à 5 M. Les quatre ajoutés sont des objectifs de durée de vie.

Le bonus de plancher ne monte que de **0,03 par palier** (au lieu de 0,05) :
c'est la variable qui peut éteindre le frein des prix dynamiques, donc elle est
la dernière à augmenter quand on allonge une échelle.

**2. Le verrou de vente par collection est retiré** (demandé). Tout item
vendable l'est dès la première unité. `sell_requires_collection` dans
`collections.json` le restaure sans toucher au code — la logique est conservée,
pas supprimée.

Conséquence traitée : le palier 0 ne donnait *que* ce déverrouillage. Il porte
désormais un bonus de plancher comme les autres, sinon il devenait vide.

**3. Bug trouvé en chemin** : le plancher cumulé (tier + collection + prestige)
était borné à **0,95**, c'est-à-dire nulle part. Un `RARE` à collection complète
et prestige maximal atteignait 0,90 — à ce niveau la dix-millième unité vendue
rapporte encore le plein tarif, ce qui est exactement ce que les prix dynamiques
doivent empêcher. La borne existait donc sans couvrir le cas qu'elle visait.
Resserrée à **0,75** (`DynamicPrice.MAX_FLOOR`), vérifié chiffré.

**4. NTM NEXT passe à deux dimensions.** Un tag ne dit que la *forme* d'un item,
donc un lingot de schrabidium coûtait un lingot de cuivre. Le prix devient
**ancre de la rareté × facteur de la forme**.

| Rareté | Matières | Lingot (achat) | Brute (vente) |
|---|---|---|---|
| Commune | uranium, titane, cuivre, plomb, aluminium, fluorite, soufre | 4 500 | 100 |
| Peu commune | thorium, tungstène, béryllium, cobalt, lithium | 112 500 | 800 |
| Rare | terres rares, niobium | 2,80 M | 6 400 |
| Très rare | schrabidium, australium, osmiridium | 70,00 M | 51 200 |

**Deux échelles, et c'est le point de conception.** L'achat monte de ×25 par
cran (4 500 × 25³ = 70,3 M, d'où les 70 M demandés), la vente de ×8 seulement.
Un achat est un puits qu'on ne peut pas exploiter ; une vente est un revenu
qu'on peut industrialiser. L'asymétrie va de ×30 au commun à ×911 au très rare.

Le rattachement se fait par **mot-cherché dans le chemin de l'identifiant**, pas
par identifiant complet : on ne sait pas si le mod nomme ses items
`uranium_ingot` ou `ingot_uranium`, et les deux contiennent « uranium ». Le
mot-clé le plus long gagne, sinon l'ordre d'itération d'une map décidrait du
prix de `rare_earth_ingot`.

**Australium et osmiridium ne se vendent jamais**, pas même en brut : le joueur
a lui-même signalé qu'ils « ne viennent que de sources spécifiques », donc ils
sont *productibles*, donc vendables = imprimante à billets. C'est exactement
l'exploit que la règle « seule la matière brute se vend » ferme ailleurs. Le
schrabidium a un minerai, sa brute reste vendable.

**Validation chiffrée** : la colonne commune reproduit l'ancien barème déjà
calibré (brute 3 000, lingot 4 500, plaque 7 200, nugget 500, cristal 13 500) —
bon signe que le modèle est le bon. Neutralité 9 nuggets = 1 lingot tenue à
0,01 % près aux quatre raretés. Revenu réel de la brute très rare calculé sur la
courbe dynamique : 2,62 M pour 64 unités, 21,2 M pour 1 024, plancher atteint à
304 unités écoulées.

Une matière inconnue retombe sur la règle de forme, au prix d'une matière
courante : si NTM ajoute un métal, le mod continue de fonctionner.

### 2026-11-05 — les cycles passent en temps réel

**Signalé par le joueur** : « si je me déconnecte un soir à 20h et que le timer
des contrats est de 24h, j'aimerais qu'il s'actualise ». Ce n'était pas une
préférence mais un **bug de conception** : `reroll_on_playtime_hours: 24`
comptait 24 h **de jeu**, soit douze soirées à son rythme. Les contrats « du
jour » se renouvelaient donc deux fois par mois.

**Tranché avec le joueur** (trois questions) : renouvellement à **heure fixe**
plutôt que 24 h après le dernier tirage, intérêts de banque en temps réel **avec
taux recalibré**, et remontée des prix en temps réel.

**La règle retenue** — deux horloges, et le choix dépend de ce qu'on mesure :

| Temps réel (cycles) | Temps de jeu (consommé en session) |
|---|---|
| Contrats du jour et de la semaine | Durée d'un booster (20 min) |
| Demande du jour | Intervalle de l'autosell (5 min) |
| Bonus de première vente | |
| Intérêts d'épargne | |
| Oubli de la pression sur les prix | |

Un booster payé 300 M ne doit pas fondre parce que la connexion a sauté, et
l'autosell n'a pas de sens joueur absent. Tout le reste modélise le monde, pas
l'activité du joueur, donc tourne monde fermé.

**Clés de période, pas comptes à rebours** — `util/RealClock` : on stocke la clé
du jour (ou de la semaine) où le tirage a eu lieu, et on retire dès que la clé
courante diffère. Trois conséquences voulues : le renouvellement tombe à heure
fixe donc il est anticipable, sauter trois jours ne produit qu'un seul tirage et
non trois de rattrapage, et se connecter à 19h mardi trouve bien les contrats de
mardi. Bascule à **5 h** locales : à minuit, une soirée qui dépasse l'heure
verrait ses contrats se renouveler sous son nez.

**Rattrapage hors ligne** — `economy/OfflineCatchUp`, branché à la connexion.
`ContractData.lastSeenMinute` est réécrit chaque minute en jeu, donc une
déconnexion brutale ne fait pas recompter une période déjà créditée. L'oubli du
marché se calcule en une fois : le facteur est multiplicatif, donc l'élever à la
puissance du nombre de minutes donne exactement le résultat de la boucle, sans
la boucle. Plafond de trente jours — pas de l'équilibrage, une protection
d'horloge contre une date système changée ou une sauvegarde recopiée.

**Recalibrage de la banque** : 2 %/jour de jeu → **0,25 %/jour réel**, plafond
2 M → **250 k**. Le rapport est celui d'une journée entière à une journée de jeu
(~3 h), soit ~12. Sans ce recalibrage, attendre devenait douze fois plus
rentable que jouer — précisément ce que le compteur en temps de jeu voulait
éviter. Le revenu par soirée est inchangé ; il ne dépend plus du moment où on
joue.

**Constat au passage** : la crainte d'origine sur l'oubli des prix (« le temps
réel avantage le week-end ») était l'inverse de la réalité. En temps de jeu, la
remontée exigeait *elle aussi* d'être en jeu, donc un prix écrasé le dimanche le
restait douze soirées et il fallait grinder sa propre remontée.

**Migration des sauvegardes** : les champs du codec sont renommés
(`daily_rolled_at` → `daily_period`, etc.), donc un fichier existant retombe sur
`-1` et provoque un tirage neuf à la première connexion. C'est le comportement
voulu.

### 2026-11-05 — refonte des interfaces

**Demandé** : une interface pour les contrats avec les noms et icônes des items
requis (« je n'aime pas trop voir `minecraft:stone_block` »), une interface
d'achat des boosters quitte à remplacer la catégorie Composants du shop, des
interfaces pour les skills et les collections, et un revamp de l'ensemble pour
que tout se ressemble, façon SkyBlock.

**Socle commun** — `ui/Gui.java` et `ui/DisplayMenu.java`. Sept écrans écrits
chacun à sa façon finissent par avoir sept conventions : le joueur réapprend
chaque fenêtre et une correction de style demande sept modifications. Le socle
fixe une fois pour toutes :

- `Gui.displayName(Identifier)` → le nom traduit de l'item, et seulement si
  l'item est absent du registre, le chemin embelli. **C'est le correctif de la
  demande : plus un seul identifiant brut dans une interface.**
- `Gui.button` / `filler` / `bar` / `field` / `hint` / `action` / `good` / `bad`
  — les briques de vignette, et une barre de progression en caractères pleins.
- `DisplayMenu` — conteneur d'affichage pur : `super.clicked` n'est jamais
  appelé, `quickMoveStack` rend vide. La sûreté (aucun item déplacé, dupliqué ou
  perdu) est acquise par héritage et non re-décidée par écran. `frame()` encadre
  l'écran, `footer()` remplit la dernière rangée, `open()` enchaîne vers un
  autre écran.

**Écrans neufs** : `ui/Hub` (`/menu`, le menu central, chaque vignette portant
le chiffre qui dit s'il faut y aller), `contract/ContractsMenu`,
`skill/SkillsMenu` (grille des huit skills + fiche détaillée avec les perks),
`collection/CollectionsMenu` (catégories → grille, prestige au clic droit),
`boost/BoutiqueMenu` (boosters, caisses, assurance, autosell, banque).

**Noms de contrats** : `label` et `icon` facultatifs sur chaque entrée de
`contracts.json`, renseignés pour les 28 contrats, portés par
`ContractConfig.Entry` puis `ActiveContract`. `ContractDisplay` les utilise avec
une dérivation de secours à trois niveaux — intitulé du datapack, nom de l'item
ou de l'entité visée, verbe générique du type. `ContractApi.describe` y délègue
pour que le chat et l'interface nomment un contrat de la même façon.

**Trouvaille** : la catégorie `COMPONENT` n'a jamais contenu d'item. L'onglet du
shop était vide depuis la phase 3, et l'aile de musée correspondante ne pouvait
jamais se compléter — sa remise d'achat de −10 % était donc inatteignable.
`ShopCategory` passe à cinq onglets, la boutique prend la place libérée, et la
remise est passée sur l'aile NTM (deux récompenses pour l'aile la plus longue du
mod).

**Corrigé au passage** : dans `ShopMenu.buy`, le garde testait `unitPrice <= 0`
après un `Math.max(1, …)` — donc jamais vrai. Un item à `buy_price` nul pouvait
être acheté pour 1. Le garde teste désormais `entry.buyPrice()`.
`Boosters.buy` annonçait son prix en chiffres bruts, sans `MoneyFormat`.

**Écrans migrés** sur le socle : `ShopMenu`, `BankMenu`, `MuseumBrowseMenu`.
`SellChestMenu` et `MuseumMenu` restent des conteneurs de dépôt réels — ils ne
peuvent pas hériter de `DisplayMenu`, qui refuse tout mouvement d'item.

**Commandes** : `/menu` et `/boutique` ; `/contracts`, `/skills` et
`/collections` ouvrent maintenant leur interface, le texte passant sous `list`,
`list` et `held`.

**Vérification locale** : `javac` 21 sans classpath Minecraft, en filtrant les
erreurs de résolution — ça ne valide rien de l'API 26.2 mais ça élimine les
fautes de syntaxe avant de dépenser un cycle de CI. À refaire à chaque session.

### 2026-11-04 — phase 10, NTM NEXT

**Lu dans le source du mod, pas deviné.** NTM NEXT déclare proprement les tags de
convention : `c:raw_materials` (14 types), `c:ingots` (92), `c:dusts` (77),
`c:nuggets` (48), `c:plates` (13), `c:gems` (12), `c:crystals` (2). Ses items
suivent `hbm:ingot_uranium`, `hbm:raw_titanium`.

**Conséquence de conception : une règle par tag, pas une ligne par item.** Lister
des centaines d'items serait à refaire à chaque version du mod. Et si le mod n'est
pas installé, les tags sont vides et rien n'est généré — **aucune dépendance de
compilation, aucun chargement conditionnel, aucune classe du mod référencée**.

**Décision d'équilibrage : NTM ne vend que sa matière brute.** Ses chaînes de
traitement multiplient la matière ; rendre lingots, poudres ou plaques vendables
transformerait ce rendement en revenu infini. Le reste est en achat seul. Exploit
fermé par construction, sans audit recette par recette.

`prices.json` reste toujours prioritaire sur une règle de tag, et l'ordre des
règles dans le fichier fait la priorité.

`/dohy scan [namespace]` liste les items enregistrés sans prix : c'est l'outil
pour intégrer **n'importe quel** mod futur depuis la réalité du registre.

Signature 26.2 ajoutée à la table : `ResourceKey.location()` a disparu avec le
renommage en `Identifier` — passer par `Registry.getKey(value)`.

### 2026-11-04 — interface de banque, phases 8 et 9

**Interface de banque** (demande du joueur). Coffre de 3 rangées, montants
proposés en parts du solde (10 %, 50 %, tout) plutôt que saisis au clavier.
`/bank` ouvre l'interface, `/bank info` garde l'affichage texte.

**Phase 8, contrats.** Une seule horloge pour tout le mod : un compteur de
**minutes de jeu** dans `ContractData`, qui n'avance que serveur en marche. Rien
n'expire pendant que le monde est fermé — c'est ce qui permet de n'avoir aucune
série à entretenir.
Le test de cible d'un contrat est **fourni par l'appelant** et non résolu dans
l'API : seul l'appelant dispose du sujet, un bloc sait tester ses propres tags et
un compteur de distance n'a pas de cible. `#minecraft:hostile` n'étant pas un tag
vanilla, il est traité à part via l'interface `Enemy`.
Les termes d'un contrat sont recopiés au tirage, pas relus à chaque progression :
si le datapack change, un contrat déjà accepté garde ses termes.
Bonus (demande ×2,5, première vente ×1,5) appliqués **après** le prix dynamique,
la pression enregistrée restant celle de la quantité réellement vendue.

**Phase 9, boosters, caisses, autosell.**
Boosters non cumulables, 20 min de jeu, avec un rappel à 5 minutes de la fin — un
booster payé des millions ne doit pas expirer inaperçu.
Caisses : tables de butin dans le datapack, calibrées pour rendre un peu moins
que leur prix en moyenne, donc un puits et non une source.
**Autosell sur coffre vanilla lié**, pas sur un bloc du mod : un bloc dédié
demanderait enregistrement, modèle, texture et table de butin pour une mécanique
qui n'a besoin que d'une position. Le passage **ne charge jamais le chunk** —
forcer le chargement ferait tourner une ferme à distance en permanence.

### 2026-11-05 — longévité : prestige et musée

Deux systèmes choisis pour allonger la durée de vie du monde, hors plan initial.

**Prestige des collections.** Une collection complète se remet à zéro contre un
gain permanent. Le gain porte sur le **S0** — la quantité écoulable avant que le
prix tombe — et non sur le prix de base : augmenter le prix serait inflationniste
sans fin, élargir le S0 est auto-limité puisque le plafond reste le prix de base.
Mesuré sur le blé : 4 350 unités écoulables avant de tomber à 50 % du prix au
prestige 0, contre 15 224 au prestige 5. Soit **3,5× le débit, zéro inflation**.
Le coût est réel (le compteur repart à zéro, les bonus de plancher sont à
regagner) ; la vente reste débloquée, un droit acquis ne se reperd pas. Plafond à
5, configurable.

**Le musée.** Un exemplaire de chaque item, donné définitivement. **Par aile et
non par item** : 152 micro-bonus seraient imperceptibles et illisibles, donc six
ailes dont seule la complétion paie, chaque don donnant de l'XP globale.
Décision du joueur : les items du tier `RARE` sont **exclus** des ailes
obligatoires — l'œuf du dragon est unique par monde et exiger son sacrifice
transformerait une collection en source de regret. Ils forment le panneau mécène,
optionnel. La règle porte sur le **tier**, pas sur une liste d'ids, donc elle
reste juste quand le catalogue grandit.
Récompenses limitées aux mécanismes déjà prouvés en jeu : attributs, double drop,
remise d'achat.

**Vitrine navigable** (demande du joueur, style Hypixel). Accueil avec les ailes,
barre de progression, récompense annoncée et valeur exposée ; puis une grille par
aile. Le choix d'affichage qui fait l'intérêt de la vue : une pièce exposée
apparaît telle quelle, une pièce **manquante en vitrail**, donc on voit le trou et
non la liste de ce qu'on a déjà.

**Les dix phases du plan sont faites.** Restent, hors plan :
- les perks de skill non encore appliqués (liste dans le journal au démarrage) ;
- ~~l'équilibrage des intérêts de banque~~ → **corrigé le 2026-11-05** : 2 %/jour
  de jeu plafonné à 2 M (10 M épargnés = 16,7 k par soirée, contre 4,2 k avant), et
  tous les chiffres de la banque et de la mort déplacés dans `data/economy.json`,
  rechargeable à chaud ;
- la liste d'items de DonutSMP (`donut.build/auction`), demandée puis mise de côté ;
- d'autres idées de longévité évoquées et non retenues pour l'instant : chantiers
  de construction (réutiliserait le suivi de blocs posés), événements sur
  l'horloge de jeu, contrats d'exploration géolocalisés, NTM en campagne verrouillée
  par niveau global.

### 2026-11-04 — phases 6 et 7

**Phase 6, skills.** L'XP totale est stockée, pas le niveau : rééquilibrer la
courbe recalcule les niveaux sans migration.
Les modificateurs d'attribut sont **transitoires** et recalculés à chaque
connexion depuis les niveaux. Un modificateur permanent survit à la sauvegarde,
donc le moindre bug de recalcul donnerait des bonus qui s'empilent à l'infini au
fil des connexions, sans retour possible. Même raison pour laquelle une montée de
niveau recalcule tout plutôt qu'un delta.
Les perks d'un même type ne s'additionnent pas, seul le plus haut palier compte.
Les huit attributs de `skills.json` existent bien en 26.2 (sonde) : aucun à
remplacer.
**Perks actifs** : `attribute`, `double_drop_chance`, `xp_bonus`. Les autres sont
chargés, ignorés, et listés dans un avertissement unique au chargement.

**Phase 7, banque et mort.** Pénalité indexée sur les **gains cumulés**, plafonnée
à `50 000 + 1 % des gains`. Trois premières morts gratuites.
Les nouveaux champs de `PlayerEconomy` sont en `optionalFieldOf` : les sauvegardes
antérieures se chargent toujours.
Écart assumé vs `DESIGN.md` : l'assurance est une charge achetée par commande, pas
un objet consommable — un objet demanderait enregistrement, modèle et texture pour
une mécanique qui n'en a pas besoin.

**À rééquilibrer, constat chiffré.** Les intérêts tels que spécifiés sont
négligeables : le plafond de 50 k/jour de jeu mord dès **10 M épargnés**, et une
soirée de 2 h rapporte donc au plus **4 166 $** — 17 % d'une seule récolte de blé.
L'intention de `BALANCE.md` était qu'une soirée sans grind fasse progresser ;
c'est raté d'un facteur 5 à 6. Les boutons sont `Bank.DAILY_RATE` et
`Bank.DAILY_CAP`. Décision laissée au joueur.

### 2026-11-04 — phase 5, collections

Le premier palier débloque la vente de l'item. Levier de rythme : on ne peut pas
tout vendre dès la première minute, et il devient utile de miner autre chose que
l'optimum du moment.

**Problème repéré en relisant la spec, et corrigé.** La règle « un bloc posé ne
rapporte rien » (phase 2) aurait **interdit l'agriculture** : une culture doit
être plantée pour être récoltée, donc le blé n'aurait jamais compté. Le tag
`#dohy:placement_exempt` liste les blocs qui mûrissent sur place. L'exemption est
sans danger — on ne duplique pas du blé en le plantant, on investit des graines
et du temps. La canne à sucre, le bambou et le cactus n'y sont **pas**
volontairement : seule la partie poussée au-dessus du bloc planté compte, ce qui
est exactement le rendement.

**Comptage à la source, pas au ramassage.** Compter au ramassage serait plus
simple et plus complet, mais ouvrirait un exploit immédiat : jeter une pile puis
la ramasser, en boucle. Compter à la casse, à la mort de mob et à la pêche exclut
de surcroît les achats au shop par construction, sans marquer les items achetés.

Limite assumée : les drops de mob ne comptent que si la mort est attribuable à un
joueur (directement, ou via `getLastHurtByMob`). Une ferme purement passive —
chute, suffocation — ne fera pas progresser les collections. Attribuer au joueur
le plus proche serait faux par principe.

Repli en dur si `collections.json` manque : sans paliers, **aucun item ne serait
vendable**, puisque le premier palier débloque la vente.

### 2026-11-04 — phase 4, prix dynamiques

Le paiement est l'**intégrale** du prix unitaire sur la quantité vendue, pas une
multiplication. C'est le point non évident de cette phase : vendre 10 000 blés
d'un coup au prix d'avant-vente serait l'inverse exact de l'effet recherché,
puisqu'il suffirait de tout stocker puis de tout écouler en une fois pour ignorer
la pression. Forme fermée, vérifiée numériquement contre une somme unité par
unité ; l'arrondi n'intervient qu'une fois à la fin, car arrondir chaque unité
fait perdre jusqu'à 12 % sur les items bon marché au plancher.

**Tous les chemins de vente agrègent par item avant de tarifer** — coffre de
vente, shop, `/sellall`, `/sell`. Sans ça, cinq piles du même item partiraient
toutes au prix d'avant-vente et l'agrégation serait contournée par accident.

**L'oubli est en temps de jeu**, appliqué chaque minute avec le facteur
équivalent à 10 % par 20 min. En temps réel, un week-end de grind écraserait les
prix et les cinq jours ouvrés les feraient remonter sans que le joueur y soit
pour rien.

Simulation retenue (blé, base 15) : 1ʳᵉ récolte de 2 000 → 23 963 $, 2ᵉ → 17 425 $,
3ᵉ → 14 194 $. Après une soirée de 2 h le prix unitaire remonte de 6,53 à 8,47 ;
après un week-end de 10 h, à 13,96 soit 93 % de la base.
Point à surveiller : les items `FOUND` (S0 = 64) atteignent le plancher vite — un
dump de 5 stacks de diamants demande ~12 h de jeu pour revenir à la base. C'est
voulu (forcer la diversification), mais si ça pèse, **S0 est le bouton**, pas la
formule.

### 2026-11-03 (suite) — phases 2 et 3

**Phase 2 — suivi des blocs posés.** Attachment de chunk, positions compactées en
`long` dans un ensemble fastutil, sérialisation conditionnelle, et jamais de
chargement forcé de chunk depuis un gestionnaire d'événement de bloc.
Point de conception à retenir : le verdict « ce bloc était-il posé ? » est
**mémoïsé par événement**, parce que plusieurs systèmes vont le demander pour la
même casse et que consommer la marque priverait le second appelant de la réponse.
La mémoïsation rend l'ordre des gestionnaires indifférent, sans toucher aux
priorités du bus.
Commandes de diagnostic `/dohy placed` et `/dohy chunk` : le suivi est invisible
par nature, et sans moyen de l'interroger une régression ne se verrait qu'au
moment où un skill distribue de l'XP sur des blocs reposés.

**Phase 3 — catalogue de prix.** Lu via le gestionnaire de ressources du serveur
depuis `data/dohy/prices.json`, donc remplaçable par un datapack. Le fichier du
jar est **copié au build** depuis `data/generated/prices.json` : une seule source
de vérité, et la CI vérifie que la copie a bien atterri dans le jar — si elle
casse, le mod se charge mais plus rien ne se vend, un symptôme qui ne ressemble
pas à sa cause.
`/worth`, `/sell`, `/sell stack`, `/dohy reload`.
**Phase 3b — le shop.** Choix d'implémentation retenu avec le joueur : **shop en
coffre** plutôt qu'écran custom. `ShopMenu` est une sous-classe de `ChestMenu`
déclarée avec le type vanilla `GENERIC_9x6`, donc **aucun code client** — ni
écran, ni `MenuType`, ni paquet. Le rendu en mode retenu de 26.2, qui est la plus
grosse inconnue du projet, est ainsi entièrement contourné pour un premier shop
fonctionnel.
Le conteneur ne contient que des copies d'affichage et `super.clicked` n'est
jamais appelé : aucun item ne peut être déplacé, dupliqué ou perdu.
`/sellall` passe par `getNonEquipmentItems()`, qui exclut l'équipement porté —
c'est la vérification qui avait fait reporter la commande.
Si un écran custom devient souhaitable (afficher les prix dynamiques, un
historique), c'est à ce moment-là qu'il faudra affronter `extractBackground`.

**Coffre de vente** (demande du joueur, hors plan initial). `SellChestMenu`, même
présentation de coffre, mais conteneur **réel** : les clics sont délégués à
`super`, donc vanilla gère tout le déplacement d'items. À la fermeture, le
vendable est payé et le reste rendu, au sol si l'inventaire est plein.
Deux protections qui méritent d'être connues : une garde contre le double
règlement (`removed` peut être appelé plusieurs fois, et payer deux fois le même
dépôt serait une machine à argent), et un rattrapage qui restitue le contenu si
le règlement lève une exception — elle surviendrait au pire moment, les items
étant déjà sortis du conteneur mais pas encore rendus.
`/sell` sans argument ouvre le coffre ; `/sell hand` et `/sell stack` restent.

Signatures 26.2 ajoutées à la table ci-dessous : `BlockEvent.BreakEvent`,
`LevelChunk.markUnsaved`, `Registry.getOptional`.

**Phases 2 et 3 validées en jeu** : `/worth`, `/dohy reload`, `/dohy placed`.
Les phases 1 à 3 sont donc confirmées de bout en bout, catalogue compris.

### 2026-11-03 (suite) — phase 1

Monnaie livree : `PlayerEconomy` immuable (codec de persistance + codec reseau),
`Economy` comme seul point de mutation pour que la synchronisation ne puisse pas
etre oubliee, `MoneyFormat`, HUD en mode retenu avec animation de gain,
sauvegardes de secours en trois copies glissantes, et `/money` avec ses
sous-commandes d'administration.

**Sonde d'API : six signatures de 26.2 que personne ne pouvait deviner.**
Elles sont consignees ici parce qu'elles vont se reposer a chaque phase :

| Sujet | 26.2 |
|---|---|
| `ResourceLocation` | renomme **`Identifier`**, fabrique `fromNamespaceAndPath` |
| `GuiGraphics` | **supprime**. Une couche de HUD est `GuiLayer.render(GuiGraphicsExtractor, DeltaTracker)` |
| `@EventBusSubscriber` | plus de `modid` ni de `bus`, seul `value = Dist` subsiste ; le bus est deduit du type de l'evenement |
| Builder d'attachment | `serialize(MapCodec)`, pas `Codec` ; `sync(StreamCodec)` existe nativement |
| `GameProfile` | devenu un **record** : `name()` |
| Permissions | `CommandSourceStack.hasPermission(int)` supprime → `Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)` |
| `net.minecraft.Util` | n'existe plus |
| `Options.hideGui` | n'existe plus — et c'est sans conséquence, le gestionnaire de couches ne rend rien quand l'interface est masquée (**vérifié en jeu**) |
| `BlockEvent.BreakEvent` | **supprimé** → `BlockDropsEvent` (position, état, casseur, drops, outil) |
| `LevelChunk` | `markUnsaved()` / `isUnsaved()` |
| `Registry` | `getOptional(Identifier)` → `Optional<T>`, `get(...)` → `Optional<Holder.Reference<T>>` |
| Permissions | `Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)` |
| `ClickType` | renommé **`ContainerInput`** (enum : PICKUP, QUICK_MOVE, SWAP, CLONE, THROW, PICKUP_ALL, QUICK_CRAFT) ; `clicked(int, int, ContainerInput, Player)` |
| `Inventory` | **`getNonEquipmentItems()`** → `NonNullList<ItemStack>`, exclut l'équipement porté |
| `ChestMenu` | constructeur public `(MenuType, int, Inventory, Container, int rows)` → sous-classable avec `MenuType.GENERIC_9x6` |
| `ServerPlayer.playNotifySound` | signature changée → passer par `Level.playSound` |
| `ResourceKey.location()` | **supprimé** → `Registry.getKey(value)` |
| `Item.getName()` | exige une `ItemStack` → `new ItemStack(item).getHoverName()` |
| `Level.random` | protégé → `Entity.getRandom()` |
| `EntityType.is(TagKey)` | absent → `Registry.get(id).map(h -> h.is(tag))` |
| Blocs colorés | **unifiés** en 26.x : `GRAY_STAINED_GLASS_PANE` n'existe plus (`STAINED_GLASS_PANE`, `DYE` sont des items uniques) |
| `ServerPlayer.server` / `getServer()` | inaccessibles → ouvrir un menu par appel direct |
| `SoundEvents` | certains sont des `Holder` (`.value()`), d'autres des `SoundEvent` direct — vérifier au cas par cas |
| `displayClientMessage` | **supprimé** → `player.connection.send(new ClientboundSetActionBarTextPacket(...))` |
| `ServerBossEvent` | ctor **exige un UUID** : `(UUID, Component, BossBarColor, BossBarOverlay)` — pas de variante à 3 arguments (sondé le 2026-11-06) |
| `BossEvent` | `setProgress(float)`, `setName`, `setColor`, `setOverlay`, `addPlayer`, `removePlayer` présents ; `removeAllPlayers` **non confirmé**, évité |
| `BossBarColor` / `BossBarOverlay` | PINK BLUE RED GREEN YELLOW PURPLE WHITE / PROGRESS NOTCHED_6 NOTCHED_10 NOTCHED_12 NOTCHED_20 (sondé le 2026-11-06) |
| `MenuType.GENERIC_9x1` … `9x6` | les **six** existent, typées `MenuType<ChestMenu>` (sondé le 2026-11-05) |
| `Player.closeContainer()` | **présent** (sondé le 2026-11-05) |
| `EntityType.getDescription()` | **présent**, rend un `Component` (sondé le 2026-11-05) |
| `Identifier.tryParse` | **non vérifié** — fabriquer avec `fromNamespaceAndPath` après découpe sur `:` (voir `ContractDisplay.parse`) |

**Phase 1 validée en jeu** : solde affiché, crédit et animation de gain,
`/money hide`, persistance au rechargement du monde, conservation à la mort, et
masquage par F1 — l'hypothèse sur le gestionnaire de couches était la bonne.
Le HUD a été déplacé au centre du bord droit à la demande du joueur.
**Sauvegarde de secours confirmée en jeu** : `<monde>/dohy/economy-backup-1.json`
est bien écrit. Le filet sous la progression longue est donc en place.

### 2026-11-03
Première session. Cadrage complet et production du doc + data.
Décisions notables, toutes justifiées dans `DESIGN.md` §12 :
- Catégorie « trouvable » par ID d'item, pas par tag posé sur l'ItemStack
- Oubli des prix en temps de **jeu**, pas en temps réel (sinon les soirées de semaine sont stérilisées)
- Pénalité de mort indexée sur les **gains cumulés**, plafonnée
- **Tout item craftable est en achat seul**, jamais vendable → supprime l'audit de 2 000 recettes
- Prix **générés** depuis un modèle $/h, jamais écrits à la main
Aucun code écrit dans un premier temps : le dépôt n'était pas encore accessible.

Puis, accès obtenu, PR #1 ouverte avec le doc et la data, et phase 0 posée sur `feat/socle-neoforge` :
- Un seul module NeoForge (décision ci-dessus), ModDevGradle 2.0.148, NeoForge 26.2.0.93, Java 25
- CI à deux jobs : compilation, et **cohérence des données** (si `rates.csv` change sans régénération, le build échoue)
- Correction d'une erreur de la session : NeoForge 26.2 n'est **pas** en beta, 26.2.0.93 est stable. Les hébergeurs listaient des builds `-beta` périmés.
- Trois contraintes 26.2 relevées et inscrites dans `DESIGN.md` §13 : rendu en mode retenu (`GuiGraphics` supprimé), `ChatFormatting` vidé au profit de `Style`, et sauvegarde via `ValueInput`/`ValueOutput` au lieu de `CompoundTag`.
