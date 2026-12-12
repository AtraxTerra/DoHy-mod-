# Faction solo (chapitre 22)

La faction de Paladium (catégorie « Java | Faction » du wiki) remixée pour une partie **solo
PvE**. Choix du joueur :

- **progression seule** : la faction est ta base et ta progression ; pas de faction rivale vivante — seulement des
  **bases ennemies fictives**, générées sur demande pour être pillées (lot 22g) ;
- **pas de raids** de joueurs sur ta base (choix du joueur) ; depuis le lot 22l, ce sont les
  **nations rivales** qui l'assiègent, à l'heure que tu fixes (demandé le 2026-11-14) ;
- **tous les objets** de pillage et de défense de PalaMod ;
- **events aux vraies heures** du calendrier de Paladium.

La suite — la faction devenue une seule nation, et ses arbres de technologie bâtis sur NTM NEXT,
Space et Cursed — est au chapitre 23 : `docs/NATION.md`. Depuis son lot 23a, la faction **est**
ta nation : un seul menu à onglets (« Ma nation », neuf depuis le lot 24b), un rang affiché partout, la banque
nationale. Son organisation (régime, cadres PNJ), sa diplomatie et ses entreprises sont au
chapitre 24 : `docs/ORGANISATIONS.md`.

## Lots

| Lot | Contenu | État |
|-----|---------|------|
| 22a | Cœur : création, claims et protection, banque, homes, ELO et ligues, onglets, `/f` | fait |
| 22b | Arbre de technologie : Global, Pillage, Défense, Économie | fait |
| 22c | Objets de défense : obsidiennes à effet, spikes obsi, Fake Water, éponges, brouilleur, enclumes, amulettes… | fait |
| 22d | Objets de pillage : dynamites, TNT spéciales, Unclaim Finder, explorateur de coffre, arc en paladium, flèche de Switch… | fait |
| 22d-bis | Withers du pillage : réceptacle, gemmes de wither, améliorations | fait |
| 22e | Réserve d'or : multibloc, investissements à intérêts | fait |
| 22f | Events à heures fixes : le calendrier et le **Boss** | fait |
| 22f-2 | Events : KOTH à points et Totem | fait |
| 22f-3 | Event : Egg Hunt (l'End et les raids ne sont pas repris : choix du joueur) | fait |
| 22g | Bases ennemies sur demande, à plus de 9 000 blocs, à piller : trois tailles, cinq genres, terrain qui revient après le raid | fait |
| 22h | Notation de la semaine : une note sur 100 chaque lundi, une bourse à la banque de faction (repris de NationsGlory) | fait |
| 22i | Pays à prendre, sur une carte de la Terre : capitale, conquête des pays aux events contre les nations rivales | fait |
| 22j | Refonte : la faction est une nation (rangs, page unifiée), marché international à stock mondial, notation à cinq critères avec classement face aux nations | fait |
| 22k | La base tourne sans toi : claims tenus chargés (64 au plus, les plus actifs), le serveur vide ne se met plus en pause, rapport d'absence à la connexion | fait |
| 22l | La guerre des nations : IA stratégique des douze nations, diplomatie (ultimatum, tribut, paix), assaut à l'heure que tu fixes, siège tactique (plan de brèche, sapeurs, ingénieurs, moral), pillage de la banque, riposte, terrain qui revient | fait |
| 22m | Mines de la Terre à capturer : une balise de concession, rester à côté de 2 à 5 min ; revenus horaires (hors ligne compris) à la banque de faction, argent et minerais (coffre de la banque) ; reprise par la guerre | fait |
| 22l-2 | La riposte contre les nations : ta contre-offensive (ce qu'elles t'ont pris te revient quand leur place forte tombe), une IA qui apprend de tes défenses d'un assaut à l'autre, les coalitions de nations | fait |
| 22l-3 | Éclaireurs | à faire |
| 22n | La garnison : une caserne dans tes claims, des soldats recrutés et payés par la banque (fantassins, archers, médecins, un capitaine), ordres (garde, escorte, repos, congé), équipement fer → diamant → paladium, solde quotidienne et désertion ; pendant un assaut, elle tient ton coffre | fait (en validation) |

## Ce qui change en solo

| Paladium | DoHy solo |
|----------|-----------|
| Membres, grades, recrutement, annuaire | Pas d'objet : un seul membre, le chef |
| Claims protégés contre les autres factions | Claims protégés contre le monde : explosions de monstres, endermen, champs piétinés, foudre naturelle, intrus sur un serveur ; chaque claim peut refuser l'apparition des monstres ; tes claims tournent sans toi (22k) |
| Classement : part des factions actives (5 % en Diamant…) | Paliers d'ELO cumulé (Argent 5 000, Or 15 000, Platine 35 000, Diamant 75 000) |
| Semaine sans victoire : une ligue plus bas, pas de récompense | Pareil, le lundi à minuit (heure de Paris) ; l'ELO revient au seuil de la ligue |
| Récompenses : Points Boutique et 2 % de l'argent du serveur | Argent versé à la banque de faction (25 k à 1,25 M $ selon la ligue) |
| Touche F | Touche G par défaut (F échange les mains en vanilla) |

## Cœur (22a)

- **Création** : touche de faction ou `/f create`, 100 lingots de paladium (wiki, « Gestion d'une
  faction »). Nom (3 à 16 caractères, sans caractères spéciaux), description, deux tags parmi
  douze (Farmeur, Mineur, Chasseur…), blason parmi les seize couleurs. Le MOTD s'ajoute en
  modification et s'affiche à la connexion.
- **Données** : `FactionData`, pièce jointe du joueur (conservée à la mort) ; chaque chunk
  revendiqué porte aussi son propriétaire (`ClaimOwner`), pour que la protection réponde sans le
  joueur.
- **Claims** : 10 au départ (5 avant le 2026-12-12 ; l'arbre en ajoute, et la banque en achète :
  voir « Claims doublés et claims achetés » plus bas), dans le Monde, le Nether ou l'End. Tes propres
  explosions (TNT, dynamites) cassent ton claim, celles des monstres non. Depuis le 2026-11-23,
  aussi **sur la grande carte** (M, puce CLAIMS) : un clic ou une zone de 64 chunks au plus, à
  1 024 blocs de toi, avec les mêmes vérifications que `/f claim` (voir l'atlas dans
  `CONTENU_DOHY.md`).
- **Banque de faction** : dépôts et retraits, historique des 30 derniers mouvements ; elle paiera
  l'arbre de technologie.
- **F homes** : posés dans un claim, rejoints après quelques secondes immobile. Aucun avant le
  palier 5 de la branche Globale, comme sur Paladium.
- **ELO et ligues** : gagnés aux events et aux raids (lot 22f) ; une ligue franchie se gagne tout de
  suite, la chute pour inactivité se fait le lundi.
- **Écrans** : création et modification (`FactionEditScreen`), puis les onglets sur le kit — page de
  la faction, banque, claims, classement, paramètres.
- **Commandes** : `/f` (ou `/faction`), `create`, `claim`, `unclaim`, `unclaimall confirm`,
  `home [n]`, `sethome [n]`, `bank deposit|withdraw`, `info`, `map`, `disband confirm`.

### Claims doublés et claims achetés (2026-12-12)

Demandé : « augmente le nombre de claims que je peux avoir ». Choix du joueur : **tout doublé** et
**l'achat de claims**.

- **Doublés** : la base passe de 5 à **10** claims, et chaque récompense de claims de l'arbre compte
  deux fois (`FactionPerks.CLAIM_FACTOR`) : quatre par emplacement de membre de la Globale, 20 à 400
  par palier de la Défense ; l'écran de l'arbre affiche les nombres doublés. L'arbre complet donnait
  685 claims, il en donne 1 370. Les pays tenus (un chacun), la notation et les claims achetés ne
  sont pas doublés ; les conditions « N claims » de l'arbre ne changent pas.
- **Achetés** (`faction/ClaimShop`) : la **banque de faction** paie, sans plafond. Le premier coûte
  **10 000 $**, et chaque claim acheté rend le suivant plus cher de **2 000 $** (le 11e 30 000 $, le
  51e 110 000 $) : dix claims coûtent 190 000 $, cent 10,9 M$. Pendant un assaut, la banque est
  sous scellés et rien ne s'achète. Le compte (`claims:achetes`, dans les statistiques de la
  faction) part avec elle si elle est dissoute.
- **Où** : l'onglet Territoire, section « CLAIMS EN PLUS » (le solde de la banque dans son titre) :
  +1, +5 ou +10 claims, le prix exact sur la carte et dans la fenêtre de confirmation, grisés s'il
  manque de l'argent (la bulle dit combien), et le nombre déjà acheté ; ou `/f claim acheter
  [nombre]` (100 au plus d'un coup).
- Les claims permis (`FactionApi.claimCap`) : arbre doublé + pays tenus + notation + achetés ; le
  HUD, l'onglet, la grande carte et `/f claim` lisent tous ce total.

## Arbre de technologie (22b)

Quatre branches (`FactionTree`), douze paliers (six pour l'Économie). Un palier demande, tous
ensemble, son coût payé par la banque de faction (et de l'or liquide pour l'Économie), ses
conditions et le palier précédent ; il s'améliore ensuite pendant une durée réelle (2 h à 14 j),
une amélioration à la fois par branche. Coûts, durées et récompenses sont ceux du wiki.

**Conditions remixées solo** : « N membres » → « N claims » ; « membres connectés N h » → « N h de
jeu » ; « visiter N factions » → « visiter N structures » (villages, temples, avant-postes…) ;
« tuer N joueurs différents » → « tuer N espèces différentes ». Les compteurs viennent des
statistiques du jeu (blocs parcourus, temps de jeu, blocs cassés, objets fabriqués) ou des compteurs
de faction (`FactionStats` : stick of god, outil de construction, et ceux des lots suivants). Un
objet pas encore porté affiche son lot et ne progresse pas.

**Récompenses** : les « emplacements de membre » de la branche Globale deviennent quatre claims
chacun ; la Défense ajoute ses claims (20 à 400 par palier) — deux et 10 à 200 avant le
doublement du 2026-12-12 ; F homes (1, 2 puis 3) et leur délai
(10, 5, 3 puis 0 s) ; réduction des dégâts en event (-5 à -20 %, contre les raids sur Paladium) ; XP de donjon (+5 à +20 %) ; blason
personnalisé (palier 4 : copier une bannière à motifs) ; MOTD (palier 6) ; déblocages d'objets
(`use:ninja_dynamite`, `craft:hood_helmet`…, vérifiés par les objets des lots 22c et 22d) ; réserve d'or
(palier, valeur par or liquide, intérêts).

**Écrans** : l'arbre (quatre branches et ce qui est acquis), puis une branche : ses paliers, la
bulle de chaque condition avec sa progression, « PRÊT » quand tout est réuni. `/f arbre` ; pour les
opérateurs, `/f arbre finir` et `/f arbre palier <branche> <n>`.

**Depuis le lot 23b** (`docs/NATION.md`), ces quatre branches vivent dans les technologies de la
nation : la Globale fait le Gouvernement, l'Économie l'Économie, la Défense et le Pillage la
Défense. Leurs paliers s'appellent des « étapes » et n'ont pas changé ; l'écran Technologies les
montre dans leur domaine.

## Objets de défense (22c)

Tout est fabricable ; c'est la **pose ou l'usage** qui demande le palier de l'arbre (`DefenseGate`),
comme les verrous de métier : 26.2 ne sait pas annuler une fabrication sans détruire ses
ingrédients. Sans faction, rien n'est débloqué ; le créatif passe outre.

- **Obsidienne renforcée** (4 obsidiennes → 4), ses escaliers et sa dalle : on ne la mine pas,
  la TNT ordinaire ne l'entame pas (résistance 60), un wither la casse. **L'outil magique**
  (10 000 usages) la retire intacte, comme tout bloc du tag `palamod:magical_tool_removable`.
- **Recettes** : celles de PalaMod (`PRegister_Craft`, `ObsiEffect`, `PPRegisterer`, amulettes du
  Chasseur). Le coffre en fer d'Iron Chests (obsidienne à wither) devient un coffre ; discrétion et
  combat, désactivées sur Paladium, et le home remover reçoivent une recette.
- **Obsidiennes piégées** : empoisonnée, boom, méga boom, de lave, sulfurique, knockback, gelée,
  anti-aggro, compacte, slime, à wither, et une par spike (bois, fer, or, diamant, améthyste,
  titane, paladium). Détruites par un wither, une explosion assez forte (pillage, lot 22d) ou un
  raid, elles déclenchent leur effet au tick suivant ; l'outil magique ne les déclenche
  pas. Valeurs relevées au bytecode (`ObsiEffect`). **Solo** : le piège frappe tout ce qui vit
  autour sauf le propriétaire du claim ; le poison passe en Wither sur les morts-vivants ;
  l'anti-aggro calme tous les monstres à 6 blocs. Plus l'obsidienne à redstone (un fil en bloc)
  et un observateur en obsidienne.
- **Spikes** en bois, fer, or, diamant, améthyste et titane (2 à 12 points de dégâts), à côté de
  celui en paladium. Escaliers, dalle, porte (que les zombies n'enfoncent pas) et trappe en
  obsidienne.
- **Fake Water** (seau : eau + bâton en paladium) : de l'eau qui ronge, 2 points par seconde, sauf
  pour le propriétaire du claim. **Éponge à lave** (boit la lave comme l'éponge l'eau, se vide au
  four) et **éponge compressée** (ingrédient des TNT du pillage).
- **Enclumes** en améthyste, titane et paladium : l'enclume vanilla, qui ne s'abîme pas, qu'on ne
  mine pas, et qui encaisse 1, 2 ou 3 coups de wither.
- **Brouilleur de coordonnées** — Paladium : faux F3 aux joueurs proches. **Solo** : à 16 blocs,
  les monstres perdent de vue les joueurs à plus de 6 blocs. Sa recette demande l'Unclaim Finder
  rouge.
- **Pistolet à liquide** : pompe les sources (eau, lave, eau angélique, Fake Water ; 16 seaux) et
  les pose à 24 blocs. **Home remover** — Paladium : efface les homes ennemis d'un chunk.
  **Solo** : efface les monstres du chunk et y empêche leur apparition une heure. **Pierre
  d'aggro** : un monstre lâche sa cible et te prend pour la sienne (4 usages).
- **Amulettes**, fondues à l'enclume dans un plastron en paladium ou en endium : magma (résistance
  au feu, comme Paladium) ; **solo** pour les autres : voyance (les monstres à 24 blocs brillent),
  discrétion (ils te voient deux fois moins loin), combat (+15 % contre eux), chasseur (+25 % d'XP
  de Chasseur).

| Clé de l'arbre | Ce qu'elle débloque |
|----------------|---------------------|
| `craft:voyance_amulet` | fondre l'amulette de voyance |
| `craft:hardened_obsidian` | poser l'obsidienne renforcée, ses escaliers, sa dalle |
| `use:spikes_basic` / `_amethyst` / `_titane` / `_paladium` | poser les spikes et leurs obsidiennes |
| `use:<effet>_obsidian` | poser l'obsidienne piégée |
| `craft:coordinate_jammer`, `craft:lava_sponge` | poser le brouilleur, l'éponge à lave |
| `craft:aggro_stone`, `craft:fake_water` | utiliser la pierre d'aggro, vider le seau de Fake Water |
| `craft:<métal>_anvil` | poser l'enclume |
| `use:pistol_tank`, `use:home_remover` | utiliser le pistolet, le home remover |

## Objets de pillage (22d)

Mêmes verrous que la défense (`DefenseGate`) : tout se fabrique, l'usage demande le palier. Les
compteurs de la branche Pillage sont branchés (dynamites lancées, flèches de Switch, nappes vidées,
modificateurs posés, secondes de Fake Water évitées, Unclaim Helmet posé, withers invoqués).

- **Dynamites** (normale, ninja, big) : se lancent, se collent au premier bloc ou à la première
  créature touchée, et sautent 2 à 2,5 s plus tard (puissance 2,5, 3 et 4,5 ; la TNT vaut 4). La
  ninja est muette. La dynamite normale se lance **sans palier** (demande du 2026-11-29 : elle
  demandait le palier 1 du Pillage, qui ne débloque plus que la cagoule) ; la ninja et la big
  gardent leurs paliers 3 et 7. Explosion de TNT : l'obsidienne, les portes renforcées et l'eau tiennent.
- **TNT du pillage** — compacte (6), en **endium** (8,8, la valeur du wiki ; le code disait 13,2)
  qui **perce** : jusqu'à dix blocs d'obsidienne à trois blocs cèdent, les obsidiennes piégées se
  déclenchent ; **éponge** (boit les liquides d'un cube de 5, sans exploser) ; **magique** (4, plus
  cécité II et poison II à 5 blocs) ; **à wither** (un wither vanilla, un second une fois sur cent).
  Toutes s'allument comme la TNT ; les claims des autres ne sont ni percés ni asséchés.
- **Unclaim Finders** vert, orange, rouge et bleu (1, 9, 25, 49 chunks) — Paladium : la part de
  tile entities, qui trahit une base non claim. **Solo** : les conteneurs (coffres de structures,
  de donjons, de bases à piller), 10 % par conteneur ; le bleu donne la direction du plus proche.
  **Spawner Finder** : les spawners de 9 chunks. Tenus en main, ils s'usent (2 h 30) et un
  cartouche du kit s'affiche au milieu du bord gauche. Orange, rouge et bleu sortent de la
  palamachine ; ce qui en sort compte maintenant comme fabriqué.
- **Explorateur de coffre** : accroupi, clic droit sur un conteneur → son contenu en lecture seule,
  sans l'ouvrir (un coffre de structure scellé tire son butin).
- **Détecteur de présence** — Paladium : allumé quand un membre d'une faction donnée est
  connecté. **Solo** : allumé, avec un signal de redstone 15, quand un monstre rôde à 16 blocs.
- **Seau extrapolé** (32 usages) : vise un liquide, toute la nappe disparaît (512 blocs au plus).
- **Arc en paladium** (900 usages, flèches à 3 de dégâts) et ses modificateurs **Range** (flèche
  1,5 fois plus rapide) et **Speed** (se bande 1,5 fois plus vite), posés à l'**enclume** au lieu
  de la Bow Machine. **Flèche de Switch** : tirée à cet arc, tireur et cible échangent leur place.
- **Cagoule** (le casque en fer de 26.2, sur la couche de PalaMod). **Solo** : une fois débloquée,
  les monstres te repèrent à 60 % de leur distance.
- **Ficelle de diamant** : l'arc, la dynamite ; l'amulette du chasseur la retrouve.
- **Enchantements** de la table de l'Alchimiste : **Unclaim Helmet** (le casque vaut un finder
  vert) et **Fake Water Protection** (la Fake Water ne ronge plus ; débloqué au palier 6).

| Clé de l'arbre | Ce qu'elle débloque |
|----------------|---------------------|
| `use:ninja_dynamite`, `use:big_dynamite` | lancer la ninja, la big dynamite (la dynamite simple se lance sans palier depuis le 2026-11-29 ; `use:dynamite` reste le compteur des lancers) |
| `craft:hood_helmet` | l'effet de la cagoule |
| `craft:chest_explorer`, `use:online_detector` | utiliser l'explorateur, poser le détecteur |
| `craft:paladium_bow`, `craft:switch_arrow` | tirer à l'arc en paladium, l'échange de la flèche |
| `craft:extrapolated_bucket` | utiliser le seau extrapolé |
| `enchant:fake_water_protection` | l'enchantement à la table de l'Alchimiste |
| `use:wither` | poser la TNT à wither |

## Withers du pillage (22d-bis)

Les recettes viennent de PalaMod (`PPalaWither.init`), les comportements du wiki (« Réceptacle à
Wither », « Pour le pillage ») ; depuis le 2026-11-27, les modèles 3D, animations, textures et sons
viennent du jar **PalaWither 3.6.0** (Paladium Games, crédit dans le README), repris par
`tools/palawither_assets.py`.

- **Réceptacle à wither** (3 quartz électrifiés, un crâne de wither, des planches) : clic droit
  avec une gemme, et l'invocation commence. Il faut une faction, la clé de l'arbre de ce wither, le
  niveau d'Alchimiste des gemmes majeures (assoiffé 70, prédateur 90, suprême 100), et un réceptacle
  **hors de tout claim**. L'invocateur reste à 6 blocs (5 s à 20 min selon le wither) ; absent plus
  d'une minute, l'invocation échoue et la gemme est perdue. Le wither naît dans la charge du wither
  vanilla. **15 000 PV**, entamés par les explosions proches (une TNT à un bloc : environ 350), avec
  une barre quand on le regarde. Les withers à 6 blocs regagnent 2 PV par seconde.
- **Withers à combattre** : de base (le wither vanilla), **amusant** (même force, la peau et les sons
  du « funny wither » de PalaMod), **baby** (deux fois plus petit, 150 PV, des têtes deux fois moins
  fortes).
- **Withers alliés** — sur Paladium, « passifs » ou « non agressifs envers leur faction ». **Solo** :
  ils n'attaquent ni toi ni les joueurs, seulement les monstres, et cassent ce qu'ils touchent.
  **Passif** (300 PV) ; **assoiffé** (450 PV, insensible aux liquides, ne lance que des têtes
  bleues qui percent l'obsidienne, n'avance que poussé) ; **prédateur** (600 PV, immobile, va où le
  **laser de ciblage** l'envoie) ; **suprême** (intuable, guidé au laser, éveillé au bout d'une
  minute au lieu de douze heures, appelle un prédateur toutes les deux minutes, saute au bout de
  15 min, après les six secondes et demie de son animation de mort, immobile et sans viser).
- **Améliorations** (une par wither, une heure) : **discrétion** (ni barre de vie ni bruit),
  **résistance** (dégâts hors joueurs divisés par deux), **visqueuse** (casse la slime obsidienne
  sans la déclencher, +20 PV par bloc de slime). Ni discrétion ni résistance sur le suprême.
- **Selle de wither** et **canne à pêche de wither** : on s'assoit sur un wither (de base, amusant,
  baby, passif), la canne en main il suit le regard ; l'eau le desselle, et une selle ne sert qu'une
  fois. **Flèche de mi-vie** : tirée à l'arc en paladium, un wither perd la moitié de sa vie (ni le
  prédateur ni le suprême). **Poudre de wither** : une sorcière sur deux, dès Chasseur 20 ; quatre
  font un fragment de crâne.
- **Remplacements** : la pâte de camouflage de SecretRooms (amélioration de discrétion) devient la
  membrane de phantom, la boussole du chasseur (laser) une boussole, l'obsidienne infusée de
  paladium (tête suprême) l'obsidienne compacte. La gemme de base se fabrique dans la forme du
  wither vanilla ; l'amusante (Lucky Blocks sur Paladium) avec du colorant jaune.
- **TNT à wither** : elle invoque désormais le wither de base du pillage, compté à l'allumeur.
- **Apparence**, celle de PalaWither : le **baby** ardoise aux yeux cyan, le **passif** couvert de
  mousse et de fleurs, l'**assoiffé** couleur de sable, le **prédateur** anthracite aux yeux de braise,
  un anneau rouge sous lui, le **suprême** noir et rose aux deux grands bras griffus. Leurs modèles 3D et textures,
  l'animation d'attente (`client/wither/PalaWitherRenderer`, sur le moteur des monstres de donjon),
  aux tailles du jar : 0,6 × 1,8 pour le baby, 1,8 × 6 pour le suprême, celle du vanilla pour les
  autres. Sous la moitié de leurs PV, l'**armure** de PalaWither, une copie translucide du modèle qui
  bat (pas le suprême). L'anneau et les éclats du prédateur et du suprême brillent dans le noir. Le
  suprême dort pendant son éveil, un **compte à rebours** au-dessus de lui (jours, heures, minutes,
  secondes, comme sur Paladium), joue son animation de **réveil**, puis celle de sa **mort** avant
  de sauter. Le wither de base garde le vanilla, l'amusant la peau de PalaMod.
- **Objets** : les gemmes (de base et des cinq genres), les têtes, les améliorations et le laser de
  ciblage ont les icônes du jar (celles des têtes et du laser, rendues depuis leurs modèles 3D). Le
  **réceptacle** a son modèle : un socle, un autel bordé de pierre et une dalle inclinée tournée vers
  qui l'a posé, aux veines d'or allumées pendant l'invocation. La **barre de vie** d'un wither de
  PalaWither est remplie de la bande de son genre (l'overlay de PalaWither : crânes, herbe fleurie,
  sable, lave, rose), sa lueur à la couleur du genre.
- **Sons** de PalaWither : l'alerte d'invocation quand la gemme est posée (entendue à 32 blocs), la
  musique du wither attendu, en boucle au réceptacle tant que dure l'invocation, sa naissance, et un
  signal quand l'invocateur quitte la zone.
- **Écarts** avec PalaWither : sa liste des withers et invocations en cours (jusqu'à sept, en haut de
  l'écran) devient la barre de vie de chaque wither et la barre du réceptacle quand on le regarde ;
  la zone de 6 blocs surlignée autour d'un réceptacle actif et ses particules d'invocation ne sont
  pas reprises ; les têtes de wither tirées restent celles du vanilla (le jar a les siennes pour le
  baby, le prédateur et le suprême) ; têtes et laser sont des icônes plates en main (le jar les
  dessine en 3D) ; le point de ciblage (`wither_target_point`) n'existe pas, le laser guide
  directement. La charge du vanilla à la naissance, absente de PalaWither, est gardée : le wither
  rétrécit et clignote d'une teinte bleue, faute de peau de charge dans le jar.

| Clé de l'arbre | Ce qu'elle débloque |
|----------------|---------------------|
| `craft:receptacle` | poser le réceptacle |
| `use:baby_wither`, `use:wither`, `use:passive_wither`, `use:funny_wither` | invoquer ces withers |
| `use:thirsty_wither`, `use:predator_wither`, `use:supreme_wither` | invoquer les withers majeurs |
| `craft:wither_resistance_upgrade`, `craft:wither_slime_upgrade`, `craft:stealth_upgrade` | poser l'amélioration |

Compteurs branchés : `spawn:<wither>`, `regen:wither`, `wither:obsidian` (obsidiennes cassées ou
soufflées par un wither que tu as invoqué), `kill:baby_wither`.

## Bases ennemies (22g)

Seul, les objets de pillage n'avaient pas de cible. Sur demande (onglet **Bases ennemies** de la faction,
ou `/f base generer [1-3] [genre]`), une faction ennemie fictive bâtit une place forte dans le Monde :

- **À plus de 9 000 blocs** de toi *et* de chacun de tes claims (emprise comprise), entre 9 000 et
  10 500 blocs environ, dans la bordure du monde, hors océan, rivière et plage, sur le terrain le plus
  plat trouvé en 64 essais — la hauteur est lue dans le bruit du générateur, sans rien générer.
- Le site est cherché sur plusieurs ticks (8 ms au plus), ses chunks se chargent en tâche de fond (ticket
  forcé), puis la base est **bâtie par étapes**, 15 ms par tick : même la forteresse ne fige pas le
  serveur. Une **boussole** pointe vers elle (`/f base boussole` pour une autre). Une base à la fois.
- **Ses claims suivent la règle de Paladium** et débordent de **deux chunks de glacis** autour des
  murs : on n'y casse, n'y pose ni n'y ouvre rien à la main — **même en créatif**. La TNT ne s'y pose
  donc pas : elle arrive en **dynamite** lancée, tirée par un **canon à TNT** bâti hors des claims, ou
  c'est un **wither** invoqué dehors (le réceptacle veut un chunk libre) qu'on amène au mur. Les
  distributeurs tirent les dynamites et allument les TNT de PalaMod (grosse, endium, éponge, effet,
  wither) comme la TNT vanilla : les canons à TNT marchent avec toutes. Les
  explosions et les withers y cassent tout ; le seau extrapolé et le pistolet à liquide y travaillent.
  Ses pièges — et, avec NTM NEXT, ses tourelles, ses mines et ses barbelés — frappent l'assaillant.
- **Entrer dans la salle des coffres, c'est l'avoir pillée** : ELO, argent à la banque de
  faction, et ses claims tombent — les coffres s'ouvrent. Compteurs `raid:base` et `raid:<taille>`.
- **Abandonner** (`/f base abandonner`, deux clics dans l'onglet) l'oublie, sans récompense.
- **Cinq minutes après la fin du raid** (pillage ou abandon), la base s'efface et **le terrain revient
  tel qu'il était** — voir plus bas.

### Trois tailles, quatre genres militaires (refonte du 2026-11-13)

La **taille** fixe l'enceinte, la **récompense** et le nombre de défenseurs ; le **genre** fixe ce qu'il y
a entre les murs, la couleur du béton et la façon d'atteindre les coffres. Le genre se choisit dans
l'onglet (« Au hasard » par défaut) ou en dernier argument de la commande (`silo`, `bunker`,
`sovietique`, `radar`). La refonte du 2026-11-13 a remplacé les cinq genres d'avant (citadelle, domaine
agricole, entrepôt, usine, démonstration de force) par des bases militaires ; **le système de raid, lui,
n'a pas bougé** : mêmes couches, mêmes tailles, même salle des coffres. Une base d'avant la refonte
encore en cours s'affiche comme une forteresse soviétique.

| Taille | Emprise, claims | Enceintes | Salle forte | Défenseurs | Récompense |
|--------|-----------------|-----------|-------------|------------|------------|
| Avant-poste | 61 × 61, 9 × 9 chunks | une : béton · eau · béton, 8 de haut, fossé d'eau | 3 couches : béton · eau · obsidienne | une trentaine | +150 ELO, 40 000 $ |
| Base | 93 × 93, 11 × 11 chunks | deux : obsidienne · eau · obsidienne piégée · renforcée (11 de haut), puis béton · eau · renforcée, chacune entre deux parements de béton ; fossé et douve de Fake Water, rang de barbelés | 5 couches : renforcée · eau · obsidienne · boom · béton | une cinquantaine | +500 ELO, 200 000 $ |
| Forteresse | 129 × 129, 13 × 13 chunks | deux : renforcée · eau · piégée · obsidienne · eau · renforcée (15 de haut), puis renforcée · eau · piégée · obsidienne, entre deux parements ; douve de Fake Water, fossé de lave, rang de barbelés empoisonnés | 7 couches : renforcée · eau · enclumes en paladium et anti-aggro · obsidiennes à wither · eau · mega boom · blackstone | quatre-vingts environ | +1 500 ELO, 800 000 $ |

Le béton est du **béton du jeu** (et du grès pour la base radar) : il se casse à la TNT comme la pierre
qu'il remplace, et les parements s'ajoutent aux couches sans en retirer — une base n'est pas plus
facile qu'avant. Le béton de NTM, presque insensible aux explosifs, n'est jamais employé.

Le plan commun, du dehors au dedans :

- un **fossé** en eau et un pont d'asphalte bordé de grillage, devant la **porterie** au nord : la
  porte blindée coulissante de NTM (une herse sans le mod) entre deux miradors, un linteau, un seuil
  rayé ;
- l'**enceinte** à couches : de l'eau est prise entre deux murs, donc une TNT qui perce le premier mur
  explose ensuite dans l'eau sans rien casser ; il faut vider l'eau (seau extrapolé, TNT éponge).
  Dessus, un **chemin de ronde de béton**, un parapet et du **barbelé**. Des **miradors** d'angle, et
  de courtine à partir de la base : un fût de béton plein à bandes, un toit-terrasse à grillage, un
  garde, le drapeau du genre, un **projecteur halogène** allumé par un levier ; leur tourelle est sur
  un **balcon de tir** à leur pied ;
- l'anneau des **quartiers** : des terrains d'une quinzaine de blocs, tirés au sort, où le genre pose
  ses bâtiments, dont ses **nids de mitrailleuse** ;
- derrière la porterie, un **bastion** de béton et d'obsidienne renforcée en travers de l'allée ;
- à partir de la base, une **seconde enceinte**, un fossé et un rang de barbelés ;
- la **salle forte**, à couches sur ses six faces, dessous compris.

| Genre | Béton | Quartiers | Où sont les coffres |
|-------|-------|-----------|---------------------|
| **Silo de missiles** | blanc, bandes rayées jaune et noir | **puits de lancement** creusés dans le sol (un missile en blocs au fond, la **trappe de silo** de NTM au ras du sol), **dépôt de carburant** (cuves, échelles, canalisations, fûts, grillage), poste de tir (écrans radar), nid de mitrailleuse, caserne, armurerie, groupe électrogène, dépôt de munitions | poste de tir **enterré** sous un tablier de béton rayé et la **grande trappe** du silo : il faut creuser |
| **Bunker** | gris, bandes vert armée | **casemates** (blockhaus à meurtrières dans un talus, tourelle sur le toit), **tranchées** (parois et caillebotis de sapin, sacs de sable, sape couverte, barbelé devant), caserne, armurerie, groupe électrogène, entrepôt, dépôt de munitions ; sol de boue et de gravier | poste de commandement **enterré** sous le **blockhaus** (talus de terre, porte de bunker, écrans radar, table des cartes, classeurs) : il faut creuser |
| **Forteresse soviétique** | gris clair, bandes rouges | **miradors** de bois à projecteur, **garage de blindés** (un char en blocs, palaforge, établi), **place d'armes** à la grande étoile rouge, mâts à drapeau rouge, tribune sur les grands terrains, caserne, nid, armurerie, entrepôt, dépôt de munitions ; dalles de béton | **donjon de béton** au centre, au niveau du sol : fausses fenêtres, bandes rouges, **l'étoile rouge** au-dessus de la porte blindée, drapeau rouge sur le toit |
| **Base radar** | grès, bandes bleues | **radômes** (coupoles blanches), **mât d'antennes** en treillis à feu d'obstacle, **grand radar** de NTM sur son socle, **héliport** (cercle, H, balises, manche à air), salle de contrôle, nid, caserne, groupe électrogène, entrepôt, dépôt de munitions | **salle des opérations** au niveau du sol, sous le grand radar du toit |

Les **armureries** chargent des **palettes d'armement** (les caisses d'obus et de cartouches de NTM —
jamais de munitions nucléaires — ou des flèches et des fusées sans le mod) ; leurs caisses s'empilent
dès que le chunk tourne.

### Les défenses de NTM NEXT

Avec NTM NEXT installé, la base se défend avec les armes du mod (`NtmDefenses`, sans dépendance de
compilation : tout passe par le registre et la réflexion ; sans le mod, rien de tout cela n'est posé
et la base garde ses gardes, ses spikes et ses lanternes) :

- **Des tourelles armées** : la mitrailleuse « Mister Friendly » (5,56 mm), la mitrailleuse lourde
  « Chekhov's Gun » (.50 BMG), et à la forteresse le MASER « Maxwell » sur la salle forte. Elles ne visent
  **que les joueurs** (ni les gardes, ni les bêtes, ni les withers), en survie ou en aventure : jamais en
  créatif ni en spectateur. Les mitrailleuses portent à **32 blocs**, le Maxwell à **64** — moins que le
  glacis : on peut bâtir son canon à TNT hors de leur portée.
- **Basses, pour voir le sol** : une tourelle de NTM ne vise qu'à 30° sous l'horizon (35° pour le
  Maxwell). Posée en haut d'un mirador, elle ne verrait personne au sol. Les tourelles sont donc sur
  des **balcons de tir** à trois blocs du sol, au pied des miradors d'angle et de la porterie (et du
  mirador sud de la forteresse), dans les **nids de mitrailleuse** et sur les **casemates** des
  quartiers, et sur la salle forte : au ras du tablier du silo, aux coins du toit du blockhaus, sur
  deux balcons du donjon ou de la station radar — sauf les Maxwell de la forteresse, en surplomb aux
  coins du toit, assez hauts et assez longs pour tenir les quartiers.
- **Chargées et entretenues** : batterie pleine et deux piles de munitions à la pose. Leur batterie se
  vide en cinq secondes ; tant que la base est ta cible et que ses chunks sont chargés, elles sont
  **rechargées toutes les deux secondes** (batterie et munitions) : il faut les **détruire** — à la
  dynamite, au canon, au wither — ou les **éviter**. Le Maxwell ne tire que sur sa batterie.
- **Éteintes à la fin** : la base pillée (ou abandonnée, si ses chunks sont chargés), ses tourelles
  s'éteignent ; comme tout le reste, elles se démontent, leurs munitions comprises.

| Taille | Tourelles |
|--------|-----------|
| Avant-poste | 2 balcons d'angle (Friendly), 1 nid (ou 2 casemates au bunker), 2 sur la salle forte (Friendly) |
| Base | 4 balcons d'angle (Chekhov), 2 balcons de porterie (Friendly), 1 ou 2 nids (3 casemates au bunker), 2 sur la salle forte (Chekhov) |
| Forteresse | 4 balcons d'angle et 2 de porterie (Chekhov), 1 balcon au mirador sud (Friendly), 2 nids (4 casemates au bunker), 4 Maxwell sur la salle forte |

- **Un champ de mines** dans le glacis, sur le terrain naturel, en couronne de 3 blocs au-delà de
  l'emprise jusqu'à 17 (avant-poste), 21 (base) ou 25 blocs (forteresse), armé d'avance : mines antipersonnel (40 à l'avant-poste), plus des mines à éclats à
  partir de la base (90), plus des mines antichar à la forteresse (160). La **route de la porterie**
  reste libre. Elles sautent au passage d'un joueur… ou d'une bête du glacis. Jamais de mine nucléaire.
- **Du barbelé** sur tous les parapets, devant les tranchées, devant le bastion et en anneau autour de la
  salle forte (empoisonné à la forteresse).
- **Le décor du mod** : projecteurs halogènes, porte blindée coulissante, portes de bunker, trappes de
  silo, grand radar, écrans radar, classeurs, caisses d'acier, fûts, asphalte, béton rayé, sacs de
  sable, grillage.

Les gardes sont surtout des illageois (pillards, vindicateurs, sorcières, ravageurs, évocateur) : ils ne
brûlent pas au soleil. Ils sont persistants. Les coffres tirent leur butin à l'ouverture ou à
l'explosion : les tables de la salle forte (`palamod:chests/enemy_*` par taille), et celles des quartiers
(`enemy_vrac`, `enemy_entrepot`, `enemy_atelier`, `enemy_arsenal`).

### Le terrain reprend ses droits

Une base pillée laissait une ruine de 129 blocs de côté et des cratères autour. Désormais :

- **Avant le premier bloc**, le chantier relève tout le carré de claims (l'emprise et son glacis), de
  48 blocs sous le sol à 24 blocs au-dessus du plus haut relief. Le relevé est écrit, compressé, dans
  `<monde>/dohy/bases/<x>_<z>.terrain` : il survit aux redémarrages, la base peut attendre des jours.
- **À la fin du raid** — tu entres dans la salle forte, ou tu abandonnes — un compte à rebours de
  **5 minutes de jeu** part (`EnemyBaseRegen.DELAY_TICKS`). Le chat le dit, puis prévient à 1 minute et
  à 10 secondes. C'est le temps qu'il reste pour vider les coffres et démonter les machines.
- **À l'échéance**, les chunks sont chargés en tâche de fond et relus tranche par tranche, 15 ms par
  tick : seuls les blocs qui ont changé sont reposés, de bas en haut, sans mise à jour de voisinage
  (rien ne tombe, rien ne coule) et sans vider les coffres par terre. Une seconde passe rattrape ce qui a
  bougé pendant la première. Les murs, les machines et les
  cratères disparaissent ; les collines, les arbres et les rivières reviennent. Les gardes et les bêtes
  de la base disparaissent, ses derniers claims tombent.
- Un joueur resté sur place reçoit la **chute lente** (45 s) et, s'il se retrouve dans la roche, est
  remonté à la surface. Un chunk que tu as **revendiqué entre-temps** n'est pas touché.
- L'échéance est gardée dans `<x>_<z>.due` : quitter le monde la suspend, le rouvrir la reprend.

**Limites** : ce que tu as posé toi-même dans l'emprise pendant ces cinq minutes part avec la base ; le
contenu d'un coffre naturel (village, mine) rasé par la base ne revient pas, seulement le bloc ; une
base bâtie avant ce système n'a pas de relevé et reste en place.

## Réserve d'or (22e)

D'après le wiki (« Investissement Réserve d'or ») : la banque de faction place son argent dans une
réserve bâtie dans tes claims, et récolte des intérêts.

- **Trois blocs** :
  - **coffre-fort de faction** : 5 titanes compressés et 4 obsidiennes renforcées. L'obsidienne
    infusée (diamant) du wiki n'existe pas ici ;
  - **vitre de coffre-fort** : 8 vitres et 1 findium ;
  - **or liquide** : 8 quartz électrifiés et 1 pépite d'endium.

  Les trois résistent à toutes les explosions : seul un wither en vient à bout.
- **Le cube** :
  - 5, 6 ou 7 de côté (paliers 1, 2 et 3, débloqués par la branche Économie de l'arbre) ;
  - arêtes, dessus et dessous en coffres-forts, centre des quatre flancs en vitres, cœur en or
    liquide (ou vide) ;
  - le tout dans tes claims.

  | Palier | Cube | Coffres-forts | Vitres | Or liquide au plus |
  |--------|------|---------------|--------|--------------------|
  | 1 | 5 × 5 × 5 | 62 | 36 | 27 |
  | 2 | 6 × 6 × 6 | 88 | 64 | 64 |
  | 3 | 7 × 7 × 7 | 118 | 100 | 125 |

  Le palier 2 suit la même règle que les deux autres. Les chiffres du wiki pour lui (66, 48, 36) ne
  tombent pas juste sur un cube de 6.
- **Ouvrir** : clic droit mains nues sur un coffre-fort reconnaît le cube et ouvre l'onglet **Réserve
  d'or** (aussi sur la page de faction et par `/f reserve`). Un bloc en main, le coffre-fort se laisse
  bâtir contre. Le palier construit alimente le compteur `reserve:tier` de l'arbre.
- **Placer** :
  - chaque or liquide du cœur permet de placer 400 000 $, et jusqu'à 800 000 $ avec l'arbre ;
  - on choisit un montant (100 000, 1 M, 10 M ou le plus possible), puis une durée réelle :
    1 jour à +1 %, 3 jours à +4 %, 7 jours à +10 %, 14 jours à +25 % ;
  - le multiplicateur d'intérêts de l'arbre s'applique (×2, ×3) ;
  - l'argent sort de la banque de faction. Six placements au plus, 10 000 $ au moins ;
  - chaque placement alimente `reserve:invests`.
- **Récolter** : à l'échéance, la mise et les intérêts reviennent à la banque. Avant l'échéance, on
  peut retirer sa mise, moins 5 %, en deux clics.
- **Le risque** :
  - tant que de l'argent est placé, la réserve ne se démonte pas à la main ;
  - si un wither en casse un bloc, tout l'argent placé est perdu ;
  - un relevé par minute repère aussi une réserve abîmée.

## Events de faction (22f)

Le calendrier du wiki (« Java | Event faction », « Java | Boss », « Java | Totem »), **à l'heure du
serveur** : annonce à 10, 5 et 1 minute, départ à la minute pile. Un event ne part que si un joueur
en faction est connecté, et un seul à la fois.

| Event | Quand | ELO | État |
|---|---|---|---|
| Boss | tous les jours, 1 h et 18 h | 700 | fait |
| Egg Hunt | mardi et dimanche, 19 h (60 min) | 3 000 | fait |
| Totem | mercredi, 21 h | 10 000 | fait |
| KOTH à points | samedi, 21 h 30 (30 min) | 10 000 | fait |

- **Warzone** : `palamod:warzone`, une dimension vide au biome `the_void` (aucun monstre n'y
  apparaît). Chaque event a son arène, bâtie par le code la première fois. On y entre par l'écran des
  events ou `/f event rejoindre`, on en sort par `/f event quitter`, à la fin de l'event (30 s après)
  ou en mourant. **On y garde son inventaire** : en solo, l'arène n'est ouverte que le temps de
  l'event.
- **Factions rivales** : trois factions fictives par event (noms et couleurs tirés au sort) envoient
  deux combattants chacune, renouvelés toutes les 45 s — des vindicateurs à leur bannière. Au Boss,
  ils visent le boss et ses sbires et ne t'attaquent que si tu les frappes (hache de fer). Au KOTH et
  au Totem, c'est du PvP (épée de pierre) : ils se battent entre eux et contre toi, et filent vers
  la zone ou le totem quand personne n'est à portée. Elles prennent leur part du classement.
- **Blocs** : dans la Warzone, on ne casse que ce qu'on a posé pendant l'event (et les toiles
  d'Arachna) ; tout ce qui a été posé disparaît à la fin. Les explosions n'abîment pas les arènes.
- **ELO par rang** : comme le PalaMod (`ExponentialPool.distribute(n, 1.2, elo)`), chaque rang
  touche 1,2 fois la part du suivant. Seul, tu touches tout le pot ; à quatre factions, le premier
  prend 32 %, le dernier 19 %.
- **Écran** : l'event en cours (vie du boss, ton rang, rejoindre ou quitter, les rivaux), le
  calendrier avec le temps restant, les cinq boss et leurs attaques. Carte sur la vue de faction,
  `/f event`. Opérateurs : `/f event lancer <event> [boss]`, `/f event arreter`.

### Le Boss

Un des cinq boss du PalaMod, à tour de rôle (deux par jour). Modèles d'origine traduits du bytecode
(`tools/modelbase2java.py`, exports Blockbench 1.7.10 sans retouche), textures du jar, taille
`sizeMultiplier` : Beep Boop fait 6 × 11 blocs, Azhur 4 × 10, Tobalt 5,5 × 4,2.

| Boss | Attaques (wiki) |
|---|---|
| Beep Boop | Mécabras (saisit à 5 blocs, 3 s, 20/s, puis projette) ; Séisme (à chaque 15 % de vie perdue, 50 blocs, faiblesse et cécité) ; Tic-Tac (engrenage à travers l'armure, 5 à 25 blocs) |
| Tobalt | Koudboul (qui frappe au contact vole à 15 blocs) ; Éruption (25 blocs, immobilise 5 s) ; Bélier (charge ; un bloc posé sur sa route l'étourdit selon sa résistance) ; Épines IV tant qu'il n'est pas étourdi |
| Azhur | Jetsable (tornade, 7 blocs) ; Sunami (vague, 25 blocs) ; Déchaînement (à chaque 20 % : repousse à 15 blocs, cécité, zombies du désert) |
| Morsula | Stupéfreeze (gel, 15 blocs) ; Charge (projette à 7 blocs de haut) ; Picaglagla (pics de glace, dès deux cibles) |
| Arachna | Exploweb (toiles, Wither I, lenteur, cécité, 25 blocs) ; Morsure (poison II 10 s) ; Captoile (cage de toiles et araignées, 7 à 25 blocs) |

Épines I puis II sous 50 % et 25 % de vie pour tous sauf Tobalt, comme le wiki. **Solo** : 1 000
points de vie (6 500 sur Paladium, partagés ; l'attribut plafonne à 1 024 en 26.2), dégâts du wiki divisés par quatre, coups des rivaux
comptés à 30 % ; Déchaînement fait venir 8 zombies (25), Captoile 4 araignées (7), Picaglagla
compte les rivaux comme cibles. Le boss repart s'il n'a pas été frappé depuis 5 min, ou après 30 min.
À sa mort : 700 ELO par rang aux dégâts, bilan dans le chat (« Ta faction » 2e place »), compteur
`event:boss`.

### Le KOTH à points

Samedi, 21 h 30, trente minutes. Une arène ronde de 26 blocs de rayon, avec au centre une colline à
trois gradins : la **zone de capture** est son sommet (3,5 blocs de rayon, un phare au milieu).

- **Chaque seconde, un occupant de la zone est tiré au sort** : sa faction marque un point (wiki).
  Plus une faction a de monde dans la zone, plus elle a de chances ; en solo, il faut vider la zone
  des combattants rivaux pour marquer à coup sûr.
- **Après une mort, la zone ne te compte plus pendant 10 min** (wiki).
- Barre en haut de l'écran : temps restant, qui tient la zone, qui mène. 10 000 ELO par rang aux
  points ; titre du vainqueur et ta place pour chacun.

### Le Totem

Mercredi, 21 h. On arrive en surface et on **descend un long escalier jusqu'à une grotte** (wiki) :
un dôme de 24 blocs de rayon, le totem au centre, la zone de dépôt au nord.

- Le totem se casse **bloc par bloc, du sommet à la base** ; il fait douze blocs (or et pierre noire
  sculptée), et redevient de la bedrock hors event, comme sur Paladium.
- Le bloc cassé part avec toi (tu brilles) : il faut **rester 20 s d'affilée dans la zone de dépôt**
  (en sortir remet le compte à zéro). **1 point par seconde** dans la zone avec un bloc, **500 points**
  au dépôt (wiki).
- **Mort ou temps écoulé : le bloc retourne sur le totem.** Le wiki ne donne pas le temps de port :
  90 s.
- Les combattants rivaux cassent le totem eux aussi (3 s au pied) ; leur porteur brille, ne se bat
  plus et file à la zone : le tuer renvoie son bloc sur le totem. Une faction rivale ne porte qu'un
  bloc à la fois.
- Trente minutes au plus (le wiki ne dit rien), moins si les douze blocs sont déposés. 10 000 ELO par
  rang aux points.

### L'Egg Hunt

Mardi et dimanche, 19 h. L'île volcanique de **Volcania** : 40 blocs de rayon, bordée d'un muret,
un autel d'obsidienne au centre, quatre bassins de lave autour.

- **Abattre Volcania** : le dragon de l'Egg Hunt (`EntityCustomDragon` du PalaMod, copie du dragon
  de l'Ender). Ici c'est le dragon de l'Ender de 26.2 avec la texture `volcania.png` du PalaMod. Il
  tourne autour de l'île et pique toutes les 8 à 14 s sur un joueur ou un rival ; à 75, 50 et 25 %
  de vie, il rugit et plane 6 s juste au-dessus de l'autel, à portée d'épée (le dragon vanilla se
  pose sur son podium, Volcania n'en a pas). Il ne casse rien
  (aucun monstre ne casse de bloc dans la Warzone). Pas abattu en 20 min : il repart, sans œuf.
- **L'œuf** apparaît sur l'autel. On le prend d'un clic ; **le porteur fait gagner une seconde par
  seconde** à sa faction (classement au temps de port, wiki).
- **Tuer le porteur vole l'œuf** ; mort autrement, ou lâché (`/f event lacher`), il retombe là où il
  était. Qui l'a perdu ne peut le reprendre qu'après **10 min** (`PICKUP_LOCK_MILLIS` du PalaMod).
  Tomber dans le vide ou quitter l'arène le renvoie sur l'autel.
- **60 min de chasse** après la mort du dragon ; 3 000 ELO par rang au temps de port (facteur 1,2,
  comme `EggHuntManager`).
- **Rivaux** : pendant le combat, ils patrouillent loin de l'autel ; ils ne touchent pas l'œuf
  dans les 10 s où il apparaît (celui qui a abattu Volcania a sa chance), puis le ramassent,
  s'enfuient avec, et pourchassent quiconque le porte.

### Réduction des dégâts en event

La récompense « dégâts de raid » de la branche Défense (-5, -10, -15, -20 %) protège ici des boss,
de Volcania, de leurs sbires et des combattants rivaux, dans la Warzone : il n'y a pas de raids en
solo.

## Notation de la semaine (22h, refondue en 22j)

Reprise des **notations de pays de NationsGlory**, où chaque pays est noté toutes les semaines et
payé le lundi selon son rang. La note tombe le lundi à minuit, avec la ligue.

**Cinq critères**, 100 points :

| Critère | Plafond | Ce qui est mesuré | Sorte |
|---|---|---|---|
| Activité | 20 | 10 pour les jours joués (5 jours donnent le plafond), 10 pour les contrats (0,4 par contrat du jour ou commande de trixium, 3 pour celui de la semaine) | semaine |
| Économie | 20 | Argent gagné dans la semaine, retraits de la banque de faction déduits ; logarithmique de 10 k à 10 M | semaine |
| Commerce | 15 | Volume vendu et acheté au marché international ; logarithmique de 5 k à 2 M | semaine |
| Militaire | 20 | 4 points par victoire ELO de la semaine | semaine |
| Territoire | 25 | Capitale posée 3 ; pays tenus 12 (racine du nombre sur 12 : 1 pays 3,5, 3 pays 6) ; claims 5 (16 donnent le plafond) ; musée 5 | état |

Les métiers et le trésor ne comptent plus : ils ne faisaient que monter. Sans carte de la Terre,
les 15 points de la capitale et des pays vont pour moitié aux claims, pour moitié au musée.

**Le classement.** Chaque semaine, les douze nations rivales ont leur note, tirée de la graine du
monde et de la semaine : 38 à 72 au hasard, plus 8 points selon la part de leurs pays d'origine
qu'elles tiennent encore. Leur prendre des pays les fait reculer. La faction se classe parmi
elles, de 1re à 13e ; à note égale elle passe devant.

**Les récompenses** :
- **Bourse** : 2 500 $ le point, à la banque de faction (inchangée).
- **Conquête** : 5 points de conquête par point de note sur le pays visé ; × 2 pour la 1re place,
  × 1,5 pour la 2e, × 1,25 pour la 3e. Le pays tombe s'ils suffisent.
- **Podium** : trois, deux ou un lot de ressources du marché international, 10 000 $ pièce au
  prix de base.
- **Première place** : un claim de plus, qui reste (au plus 8).

- **Rang de note** : S dès 85, A dès 70, B dès 50, C dès 30, D en dessous.
- **Absence** : seule la semaine qui vient de finir est notée.
- **Écran** : carte « Notation » sur la page de faction (note et rang), puis la semaine critère
  par critère, les récompenses à ce rang, la dernière semaine, et le classement des treize.

Compteurs dans les stats de la faction, préfixe `note:` ; claims gagnés : `prestige:claims`.
Réglages : `data/notations.json`. Code : `FactionNotation`, `NotationConfig`, `FactionWeekly`.

## La faction est une nation (22j)

Sur une carte de la Terre, la page de faction devient celle d'une nation : une section
« Territoire » y montre la capitale, les pays tenus et la cible (clic : poser la capitale,
renoncer à la cible), avec un accès aux voisins et aux nations rivales. La faction a un **rang**,
selon les pays qu'elle tient :

| Rang | Condition | Taxe du marché international |
|---|---|---|
| Faction | pas de capitale | 15 % |
| Cité | une capitale, aucun pays | 14 % |
| État | 1 pays | 12 % |
| Royaume | 5 pays | 10 % |
| Empire | 15 pays | 8 % |
| Superpuissance | 40 pays | 6 % |

Code : `NationRank`.

## Marché international (22j)

Un stock mondial par ressource, et un cours qui le suit. Ouvert à toute faction : carte « Marché
international » de la page de faction, ou `/f marche`.

- **25 ressources cotées** : fer, or, cuivre, charbon, diamant, émeraude, redstone, lapis,
  quartz, obsidienne, chêne, blé, pomme de terre, carotte, canne à sucre, cuir, os, ficelle,
  poudre, slime, perle de l'Ender, bâton de blaze, améthyste, titane, paladium.
- **Le cours** vaut (stock de référence / stock)^0,6 : 1 à la référence (quatre fois la
  demi-saturation de la ressource : 8 000 pour le fer, 256 pour le diamant), jusqu'à 2 en pénurie,
  0,4 quand le marché est saturé.
- **Vendre** (clic : tout ce que tu portes) paie le prix de base × le cours, moins la taxe du
  rang. La vente gonfle le stock : le cours baisse à mesure, et l'échange est payé à l'intégrale
  — mille d'un coup ou en dix fois, même somme. **À 0,4 le marché est saturé : il n'achète plus.**
- **Acheter** (clic droit : une pile) coûte 2,8 fois le cours, jamais moins de 2,6 fois le prix
  de base. C'est moins cher que la boutique (4 fois) tant que le stock est là ; en pénurie, le
  marché n'a plus rien.
- **Les gros lots des nations.** Toutes les dix minutes de jeu — que des joueurs soient là ou non
  (lot 22k) —, une nation rivale achète ou vend
  15 à 40 % du stock de référence d'une ressource : le cours saute, et la dépêche passe dans le
  chat (« Nordheim vend 2 400 × Lingot de fer : le cours tombe à -14 % »). Une nation vend plutôt
  ce qui est cher et achète plutôt ce qui est bradé.
- **Le retour.** Entre deux lots, chaque stock revient vers sa référence : 10 % de l'écart par
  vingt minutes de jeu, le rythme d'oubli des ventes à la boutique.
- **Notation** : le volume échangé fait le critère Commerce.
- **Les caisses d'armes** (2026-11-29) : les caisses des ateliers d'armes (`docs/ORGANISATIONS.md`)
  sont cotées au bout de la liste, hors boutique — base 500 $, référence 400 caisses, lots des
  nations comme le reste. Elles se vendent depuis l'inventaire puis les stocks des entreprises,
  pour de l'argent sale (propre si les armes sont légales dans les lois de la nation), et ne
  s'achètent pas.

Chiffrage et garde-fous : `docs/BALANCE.md` § 6 vicies (les caisses : § 6 quinquadragesies). Code : `faction/market/WorldMarket`,
`WorldMarketMenu` ; l'état est sur le monde principal (`world_market`).

## Pays à prendre (22i)

Sur une carte de la Terre seulement (le datapack de la carte). La faction pose une **capitale**
dans un de ses claims, puis prend des pays entiers aux douze **nations rivales** — les factions
fictives des events, qui se partagent le monde par régions. La nation qui tient le pays visé est
mise parmi les trois rivaux du prochain event ; finir devant elle fait compter l'ELO gagné en
points de conquête, et le pays tombe quand ses points sont réunis. Chaque pays tenu ajoute un
claim, et compte pour quatre claims dans la notation. Pas de guerre entre joueurs : un pays tenu
par un joueur ne se vise pas.

**Depuis le 2026-12-12, un pays s'achète aussi** : 1 000 $ par point de conquête qui manque, payés
par la banque de faction, pour les mêmes pays que la conquête (la capitale, puis les voisins),
sans grief de la nation qui le vend (`EarthNations.buy`, section ACHETER de l'onglet Pays,
`/f pays acheter [pays]`).

Description complète : `docs/CONTENU_DOHY.md`, section « Les pays à prendre » ; chiffrage :
`docs/BALANCE.md` § 6 novodecies. Code : `earth/EarthNations`, `NationMenu`, `NationCommand` ;
`/f pays`.

## Les mines de la Terre (22m)

Sur une carte de la Terre seulement. Les 245 gisements géants de la carte (mines, cheminées de
kimberlite, champs de pétrole et de gaz) se capturent **sans combat** : une **balise de
concession** (Boutique, 25 000 $) posée dans la mine, puis rester à moins de 16 blocs d'elle
2, 3 ou 5 minutes selon le rang de la mine. Chaque heure de temps réel, **hors ligne compris**
(une semaine d'absence au plus), la mine verse **de l'argent à la banque de faction** et **des
minerais au coffre de la banque** (54 cases, onglet Banque). Elle reste ouverte au minage : ni
claim ni protection. La nation dépossédée en garde un grief ; **si son assaut réussit, elle
reprend la dernière mine capturée dans sa région** (`WarStrategy.reconquer`, avec le pays en
jeu). Dissoudre la faction rend les mines et vide le coffre ; entre joueurs, une mine tenue par un
autre ne se capture pas.

Description complète : `docs/CONTENU_DOHY.md`, section « Les mines de la Terre à capturer » ;
chiffrage : `docs/BALANCE.md` § 6 sexvicies. Code : `earth/mine/` (`EarthMines`, `MineLedger`,
`MineMenu`, `MineEvents`, `MineCommand`, la balise), `faction/FactionVault` ; `/mines`.

## La base tourne sans toi (22k)

Le serveur tourne 24 h/24 ; la base aussi. Demandé le 2026-11-14 (« ta base tourne sans toi »),
choix du joueur : **les claims les plus actifs**, **64 chunks au plus**, **un écran à la
connexion**, et dans le rapport **la production, l'argent, les nations et le monde**.

- **Ce qui reste chargé.** Tous les claims de ta faction, jusqu'à **64 chunks** ; au-delà, ceux
  qui ont le plus de machines et de coffres (les blocs à données du chunk, recomptés chaque fois que
  tu y passes). Un ticket de NeoForge les fait tourner comme si tu étais à côté : machines, fours,
  entonnoirs, Create, NTM, golem, et les **champs poussent** (ticks aléatoires). Ça tourne quand tu
  es loin, hors ligne, et la nuit quand le serveur est vide. Un claim posé ou rendu suit dans les
  cinq secondes.
- **Le serveur vide ne se met plus en pause.** Depuis 1.21.2, un serveur dédié sans joueur s'arrête
  de tourner au bout de `pause-when-empty-seconds` (60 s par défaut) : plus rien n'avancerait. Tant
  qu'une base est tenue, le mod lui répond « jamais de pause » ; sans base, le réglage du serveur
  s'applique comme avant.
- **La foudre naturelle ne tombe plus dans tes claims** (celle d'un trident à canalisation, si) :
  la base tourne la nuit sans personne pour éteindre un feu sous l'orage. Les explosions et les
  monstres y étaient déjà sans effet.
- **`/f charge`** : ce que la base tient (chunks, claims, machines et coffres) ; `/f charge off`
  l'éteint, `/f charge on` la rallume. Une base dont le joueur n'est pas revenu depuis **30 jours**
  s'endort, et repart à sa connexion.
- **Le rapport d'absence.** À la déconnexion (et toutes les cinq minutes en jeu, au cas où le
  serveur s'arrêterait net), le jeu relève l'heure, ton argent, le contenu des coffres et machines
  de la base, les cours du marché, ta ligue et ta notation. Revenu après **plus d'une demi-heure**,
  tu trouves trois secondes plus tard l'écran **« Pendant ton absence »** :
  - **ce que ta base a produit** et **ce qu'elle a consommé**, objet par objet, en vignettes (la
    différence entre les deux relevés, coffres et machines des chunks tenus) ;
  - **l'argent** : les intérêts de l'épargne, la banque de faction et ses lignes (récompense de
    ligue…), les prix revenus au plein tarif ;
  - **les nations** : leurs gros lots au marché international et les ressources qui ont le plus
    bougé, la notation de la semaine et la ligue si un lundi est passé, les events de faction joués
    sans toi (ils ne se lancent qu'avec un joueur connecté) et le prochain ;
  - **le monde** : les catastrophes, les terrains revenus, les bases ennemies effacées.

  Une ligne du chat le résume (cliquable), et **`/rapport`** le rouvre. Si le serveur s'est arrêté
  pendant l'absence, le rapport dit combien de temps la base a vraiment tourné.

**Vérifié en jeu** (2026-11-14) : sur un **serveur dédié vide** (`pause-when-empty-seconds=60`,
aucun joueur), une base tenue a cuit 11 lingots de fer en 110 s et fait mûrir un blé de l'âge 0 à
7, sans que le serveur se mette en pause. Dans le client de CI, une faction de 4 claims (4 chunks
tenus sur 64), le joueur parti à 5 000 blocs pendant deux minutes : les deux fours ont cuit 12
lingots chacun, passés par les entonnoirs dans les coffres, et le champ a mûri. Au retour
(absence de 2 h 19 simulée), l'écran : 24 objets produits (12 lingots de fer, 12 de cuivre), 26
consommés (minerais et charbon), les intérêts et les prix revenus, 4 gros lots des nations et les
deux cours qui ont le plus bougé, les events (aucun manqué, le prochain), le séisme de magnitude
6,8 au monde ; `/f charge` et `/rapport`.

Code : `faction/absence/` — `KeptBases` (les chunks tenus, le ticket), `BaseStock` (le contenu des
coffres et machines), `AbsenceJournal` (le journal du monde), `AbsenceReport` (les relevés, le
retour, `/rapport`, `/f charge`), `AbsenceMenu` (l'écran) ; `mixin/DedicatedServerPauseMixin`.

## La guerre des nations (22l)

Les douze nations rivales (celles des events et de la carte de la Terre) ne se contentent plus de
tenir des pays : elles viennent chez toi. Demandé le 2026-11-14 (« je veux une IA réaliste et très
compliquée »), choix du joueur : **toi qui fixes l'heure de l'assaut**, leur objectif est de
**vider ta banque de faction**, **le terrain revient** après la bataille, et l'IA couvre **la
stratégie des nations, la tactique sur le terrain, la diplomatie et ta riposte**. Le lot 22l-2
(plus bas) y a ajouté ta contre-offensive, une IA qui apprend de tes défenses d'un assaut à
l'autre et les coalitions de nations contre toi ; les éclaireurs restent à faire.

### Douze nations, douze caractères

Chaque nation a un caractère fixe : **agressivité**, **avidité**, **prudence**, **rancune**,
**honneur**, **ruse**, une **doctrine** (équilibrée, de siège, d'archers, de choc) qui fixe la
composition de son armée, un trésor et une armée de départ, et une **voix** (brutale, courtoise,
mielleuse, froide) qui colore ses messages. Nordheim et Fer de Lance sont belliqueux, les Corbeaux
et le Kraken avides, Solaris et Arcanum prudents, Valkyr d'honneur, Ombre Pourpre et le Basilic
sans parole et rancuniers, les Titans des hommes de siège.

### L'IA stratégique

Toutes les demi-heures que tu passes en ligne (décalées d'une nation à l'autre), chaque nation
pèse :

- **l'attrait de ta banque**, selon son avidité — il croît comme le logarithme de la banque : dix
  fois plus d'argent ne fait pas dix fois plus envie ;
- **ta croissance** (tes claims), qui fait de toi un rival à abattre pour une nation belliqueuse ;
- **ses griefs** : un pays que tu lui as pris sur la carte de la Terre, ses soldats tombés chez
  toi, un tribut refusé. Ils s'effacent avec les jours, lentement chez les rancuniers ;
- **sa confiance**, la taille de son armée ;
- **ce qui la retient** : tes défenses telles qu'elle les a vues à son dernier assaut, ta force
  (armure, vie), la crainte que tu lui inspires — d'autant plus qu'elle est prudente.

De quoi tirer une humeur cible ; son **hostilité** s'en approche par tiers, jamais d'un coup.
Au-delà de 58, si elle a une armée et de quoi la payer, elle passe à l'acte. **Son économie**
tourne même en ton absence : son trésor grandit de ses terres (les pays qu'elle tient encore sur la
carte de la Terre), son armée se reconstitue en recrutant ; les pertes d'un assaut se paient
longtemps. Une seule guerre à la fois, et un jour de calme après chacune.

### La diplomatie

- **L'ultimatum** (nation d'honneur, ou qui t'a déjà vu payer) : un tribut de 8 à 25 % de ta
  banque selon son avidité, sous 24 h. Trois boutons dans le chat : **payer** (une trêve de 3 à
  7 jours, plus longue chez les nations d'honneur), **négocier** (proposer la moitié : une nation
  peu avide, ou qui te craint, accepte plus volontiers ; un refus raccourcit le délai), **refuser**
  (c'est la guerre, et un grief).
- **La déclaration de guerre** (directe chez les nations sans parole). **Tu fixes l'heure de
  l'assaut** entre 30 minutes et 48 heures plus tard : dans l'écran de la guerre (des heures
  proposées, dont 18 h et 21 h des jours qui viennent) ou par `/guerre heure 21:00`,
  `/guerre heure demain 18h`. Sans choix en 24 h, la nation prend la fin de la fenêtre. Rappels
  à 30, 10 et 1 minute.
- **La paix** s'achète pendant une guerre (une part de ta banque) — sauf chez les rancuniers trop
  hostiles, qui veulent l'assaut. **Un cadeau** (`/guerre cadeau <nation> <montant>`, ou un clic
  sur sa carte : 1 000 $) adoucit une nation en paix ; le même cadeau compte moins pour un riche.
- **Jamais en ton absence** : un ultimatum qui expire hors ligne est prolongé de deux heures à ton
  retour ; un assaut dont l'heure passe hors ligne part **cinq minutes après ta connexion**. Te
  déconnecter en plein assaut le coupe : l'argent en route revient, l'armée rentre, le terrain
  revient ; la guerre continue, il faudra fixer une nouvelle heure.

### Ton coffre

`/guerre coffre` le pose là où tu te tiens, dans un de tes claims : c'est lui que l'armée vient
prendre. Sans coffre désigné, c'est le cœur du claim le plus garni en machines et coffres.

### L'assaut, la tactique sur le terrain

1. **Le plan.** Le commandant étudie ta base : un cube autour du coffre, de la hauteur de tes
   murs, où chaque bloc devient un coût — marcher, nager, sauter, se laisser tomber (au-delà de
   trois blocs la chute se paie), jeter une planche sur la lave ou sur un gouffre, creuser ce qui
   se creuse (terre, bois, pierre), faire sauter ce qui ne se creuse pas (fer, et l'obsidienne à
   la TNT en endium si la nation en a), poser une échelle contre un mur de 2 à 12 blocs, creuser
   vers le bas pour passer sous une muraille. Les pics, le magma, les cactus coûtent cher ; les
   pièges cachés (obsidiennes piégées, mines, plaques) aussi, s'ils sont connus — une nation rusée
   en connaît davantage ; les tourelles marquent ce qu'elles couvrent. Un A* cherche le chemin le
   moins cher depuis tout endroit où un camp peut se dresser (hors de tes claims, à 16 à 48 blocs de
   leur bord) : il dit où camper, où percer, où grimper, où jeter un pont. Une porte en bois
   s'ouvre, une porte en fer saute, un tunnel sous un mur d'obsidienne sort de lui-même. Les
   conteneurs et les machines ne sont jamais touchés. Une base sans aucune entrée est
   **imprenable** : la nation lève le siège avant de commencer, et te craint.
2. **Le camp** (une minute) : des tentes à ses couleurs, un feu, son **étendard** sur un mât ; la
   première vague arrive au son du cor. Le chat dit où, et le plan de bataille.
3. **L'armée** : 8 à 24 soldats selon son armée et son agressivité, composés selon sa doctrine.
   **Fantassins** (cuir à ses couleurs, casque de fer), **archers** (ils couvrent les travaux de
   loin et gardent leurs distances), **sapeurs** (un briquet à la main, de la dynamite au côté —
   pas de TNT à la main : avec NTM, un soldat qui prend feu avec de la TNT sur lui explose),
   **ingénieurs**
   (casque d'or, pioche, échelle), **médecins** (tunique blanche, potions de soin pour les
   blessés), le **commandant** (la bannière de sa nation sur la tête) et le **trésorier** (tout en
   or, un coffre dans les mains). Des textures originales, quatre visages.
4. **Les obstacles, l'un après l'autre.** La troupe se range à distance de l'obstacle — jamais
   sur un pont ni au bord de la lave — et recule davantage quand une charge va sauter. Un
   **sapeur** attend que personne ne soit à moins de six blocs, colle sa charge contre le bloc qui
   la demande (TNT, TNT compacte ou TNT en endium selon le bloc ; une brèche mêlée de pierre et de
   fer se perce en deux temps, la pioche puis la charge) et court s'abriter. Un **ingénieur**
   creuse, pose les échelles de bas en haut ou jette un pont de deux de large ; là où l'armée se
   laisse tomber de plus de deux blocs, il pose une **échelle de descente**, par laquelle elle
   remontera en repartant. On monte une échelle un par un. Ce que tu rebouches se reperce. Trois
   soldats égarés en une minute (tombés d'une échelle, coincés dans une cour), trois morts au même
   endroit, ou un coffre qui ne se prend pas : le commandant refait son plan depuis le front (au
   plus une fois par minute, huit fois par siège). Un siège qui n'avance plus depuis trois minutes
   **s'enlise** : le moral perd 6 points par minute.
5. **Le coffre** est pris quand des soldats le tiennent sans défenseur (toi, tes golems gardiens)
   pendant une demi-minute. **Le trésorier** vient alors **vider ta banque** : une part toutes les
   trois secondes, jusqu'à ce qu'il en ait assez (55 à 100 % selon l'avidité) ou que le moral
   flanche (sous 40). Il repart au camp par le chemin de l'aller, en remontant les échelles de
   descente, escorté à distance, une arrière-garde tenant le coffre derrière lui, brillant à
   travers les murs. **Arrivé, l'argent est perdu** (il grossit leur trésor) ; **tué en route, il
   le rend**. Tu as six minutes pour l'abattre ; un trésorier égaré que tu ne vois pas (à plus de
   24 blocs de toi) depuis 25 secondes trouve un autre chemin et reparaît au camp. Pendant
   l'assaut, rien ne sort de ta banque (retraits, achats) : tout y est sous scellé.
6. **Le moral** tient l'armée : chaque mort l'entame (davantage pour un sapeur qu'un fantassin,
   beaucoup pour le commandant), une brèche ouverte ou un coffre tenu le relèvent, ta mort l'exalte.
   Sous 35, la troupe hésite et ne monte plus à l'assaut ; sous 15, c'est la déroute. Tant que
   l'étendard tient et que le moral reste au-dessus de 25, des renforts arrivent du camp toutes les
   deux minutes (16 soldats au plus en même temps).

### Ta riposte

- **Abats l'étendard** (un bloc de bannière sur son mât, au camp) : plus de renforts, et le moral
  s'effondre. Tu gardes la bannière en trophée.
- **Tue le commandant** : la troupe perd sa tête — plus de nouveau plan.
- **Tue le trésorier** : ton argent revient.
- **Tes golems gardiens** attaquent les soldats d'eux-mêmes.
- Chaque soldat tué rapporte une prime (25 à 400 $). Un assaut brisé te vaut de l'ELO, la
  crainte de la nation, une trêve, et des **réparations** si c'est une nation d'honneur dont le
  commandant est tombé ou l'armée a fui.

### Le terrain revient

Tout ce que l'armée change — un mur soufflé, un bloc creusé, une échelle, une planche, une tente —
passe par un registre qui garde l'état d'origine. Aucun objet ne tombe (le mur qui revient ne
double pas sa pierre), rien ne s'écroule pendant la bataille (une torche reste accrochée, le sable
ne coule pas). Quinze secondes après la fin, le terrain revient, quelques dizaines de blocs par
tick ; un bloc que tu as posé entre-temps (une brèche rebouchée à la main) reste le tien. Le
registre est écrit avec le monde : un serveur qui tombe en plein siège rend le terrain au
démarrage suivant (et l'argent en route à ta connexion).

### L'écran

**`/guerre`** : l'assaut en cours (moral, soldats, étendard, ton coffre), l'ultimatum à
répondre, les heures à choisir et le prix de la paix, les douze nations (humeur, posture, armée et
trésor estimés, caractère, griefs, assauts), ta base vue par elles, et l'histoire de tes guerres.
Les guerres s'écrivent aussi au journal des nations du rapport d'absence. Opérateurs :
`/guerre admin menace|declarer|assaut <nation>`, `hostilite <nation> <valeur>`, `fin`, `etat`.

### Vérifié en jeu

Sur une forteresse de test bâtie par le CI (quatre claims, des douves de lave, une muraille de
pierre de six de haut, un socle, un donjon de fer fermé autour du coffre, 60 000 $ en banque), deux
assauts des Titans de bout en bout (le camp y durait 20 s au lieu d'une minute) :

- **le plan** : six obstacles — une échelle de 5 blocs, un pont de deux planches sur la lave, trois
  passages à creuser, une brèche à la TNT dans le fer — en 33 étapes depuis un camp dressé à
  33 blocs à l'ouest du coffre (82 470 cases explorées) ;
- **sans riposte** : 16 soldats, aucun tué par ses propres charges ; le coffre pris, le trésorier a
  vidé 46 500 $ sur 60 000, remonté l'échelle de descente et rejoint le camp — « pillage », une
  trêve, le trésor des Titans grossi d'autant ;
- **avec riposte** : l'étendard abattu (moral de 76 à 58, plus de renforts), puis le trésorier tué
  dans sa fuite — les 46 500 $ reviennent à la banque, « assaut brisé », +44 ELO, 150 $ de primes ;
- dans les deux cas, le terrain est revenu comme avant quinze secondes après la fin ;
- le serveur dédié démarre jusqu'à « Done » avec le lot, et `/summon dohy:soldier` y fait
  apparaître un soldat.

## La riposte contre les nations (22l-2)

Le deuxième lot de la guerre des nations, demandé le 2026-11-20. Choix du joueur : **ta
contre-offensive**, **une IA qui apprend** et **les alliances** (les éclaireurs attendront) ; et
quand la place forte d'une nation tombe, tu récupères **ce qu'elle t'a pris** — l'argent qu'elle
t'a pillé, le pays et la mine qu'elle t'a repris — en plus de 30 % de son trésor.

### Ta contre-offensive

- **Déclarer la guerre** : `/guerre declarer <nation>`, ou la section TA CONTRE-OFFENSIVE de
  l'écran de la guerre (un clic, avec confirmation). La section montre d'abord les nations qui
  t'ont pris quelque chose, puis les plus hostiles.
- **Elle riposte** : elle bâtit sa place forte (à 1 200 - 2 000 blocs, comme dans une guerre
  qu'elle déclare) et viendra attaquer ta base à l'heure que tu fixes, entre 30 minutes et
  48 heures plus tard ; son allié de coalition la rejoint. Elle ne peut pas renoncer à une guerre
  que tu as déclarée : pour l'arrêter, rase sa place forte ou achète la paix.
- **Ce qu'elle te doit** : chaque nation note ce qu'elle t'a pris — l'argent que son trésorier a
  rapporté au camp, le pays et la mine qu'elle reprend sur un assaut réussi. Les pillages d'avant
  ce lot comptent aussi.
- **Quand sa place forte tombe** (rasée par tes missiles, ou pillée), dans une guerre qu'elle a
  déclarée comme dans la tienne : elle te rend d'abord l'argent pillé, tant que son trésor le
  permet (le reste, elle le doit encore), puis les pays et les mines repris, s'ils sont encore à
  elle. Ensuite, comme avant : 30 % de ce qui reste de son trésor (10 % de plus partent en fumée),
  la moitié de son armée, sa crainte, une trêve de 7 jours, un de ses pays (+1 claim).
- **Les règles** : une guerre à la fois, et pas pendant l'ultimatum d'une autre nation
  (déclarer la guerre à celle qui te menace, c'est lui répondre). Une **trêve ne se rompt que
  pour reprendre ce qu'elle t'a pris**, et laisse un grief ; une nation **vaincue** (sa place forte
  tombée) **se relève une semaine** avant une nouvelle guerre. Chaque guerre que tu déclares
  compte deux semaines dans ta puissance.

### Une IA qui apprend

Chaque nation retient, d'un assaut à l'autre :

- **où ses soldats sont tombés** (les 40 derniers) : son prochain plan évite ces cases, comme les
  morts du siège en cours. Déplacer ton coffre de plus de 48 blocs efface cette carte ;
- **tes pièges cachés** : à chaque assaut, ses espions en voient un dixième de plus (quatre au
  plus), en plus de ce que sa ruse lui montre ;
- **de quoi ils sont morts** — ta lame, tes flèches, tes tourelles, tes pièges (explosions, pics,
  magma, cactus), le terrain (lave, eau, chutes), tes gardiens —, chaque assaut comptant moitié
  moins au suivant. La cause qui domine (trois morts au moins, et plus du tiers) est **sa leçon**,
  et elle change sa troupe :

| Sa leçon | Ce qu'elle change |
|---|---|
| ta lame | un quart des fantassins deviennent archers |
| tes flèches | la moitié des archers deviennent fantassins, un médecin de plus |
| tes tourelles | ce qu'elles couvrent pèse deux fois plus dans son plan, un médecin de plus |
| tes pièges, le terrain | deux ingénieurs de plus |
| tes gardiens | un tiers des archers deviennent fantassins |

Au camp, le commandant l'annonce (« Ils ont retenu la leçon de leurs assauts : plus d'archers,
loin de ta lame ; ils évitent les 12 cases où leurs soldats sont tombés »), et la fin d'un assaut
qui en tire une nouvelle le dit (« Nous retiendrons la leçon », au journal aussi). Une coalition
partage ce qu'elle apprend.

### Les coalitions

- **Ta puissance**, de 0 à 100, en tête de l'écran : ta banque (10 points par puissance de dix
  au-delà de 10 000 $, 30 au plus), tes pays et tes mines sur la Terre (5 chacun ; 25 et 20 au
  plus), tes claims (un quart de point, 10 au plus), leurs défaites (3 par assaut brisé ou place
  forte tombée, 15 au plus), les guerres que tu as déclarées ces deux dernières semaines (5
  chacune, 15 au plus).
- **Au-delà de 50**, à sa réflexion, une nation hostile (45 au moins) sans allié cherche un
  partenaire parmi celles qui sont en paix avec toi (la plus hostile, 35 au moins) ; une nation
  rusée s'y décide plus vite. Une seule coalition à la fois ; le chat et le serveur l'annoncent.
- **Alliées**, leurs humeurs s'entraînent (+6, plus 12 % de l'hostilité de l'autre) ; quand l'une
  entre en guerre (qu'elle la déclare ou que tu la lui déclares), l'autre la rejoint. À **chaque
  assaut**, l'alliée joint **4 à 10 soldats** à ses couleurs (fantassins et archers, payés sur son
  trésor) ; sur un assaut réussi, le butin se partage selon les soldats engagés, chacune te doit sa
  part et reprend son pays et sa mine en jeu. Leur place forte est plus grande (l'alliée y met la
  moitié de son armée).
- **Si la place forte de l'une tombe**, les deux te rendent ce qu'elles t'ont pris ; l'alliée recule
  aussi (crainte, trêve de 7 jours, vaincue une semaine), et la coalition se défait.
- **Elle se défait aussi** sous 35 de puissance, si l'une se radoucit sous 30 (un cadeau), ou à la
  fin du pacte (une semaine, renouvelée tant que tu fais peur) — jamais en pleine guerre.

### L'écran

- La statistique **PUISSANCE** en tête ; **LA COALITION CONTRE TOI** (les deux nations, leur
  humeur, le pacte ou l'assaut commun) ; **TA CONTRE-OFFENSIVE**, quand aucune guerre n'est en
  cours (jusqu'à quatre nations, ce qu'elles te doivent, le butin estimé de leur place forte,
  grisées avec leur raison) ; l'heure de l'assaut d'une guerre que tu as déclarée s'appelle **SA
  RIPOSTE**.
- **Les nations** : les pastilles ALLIÉE et TE DOIT, et dans la bulle ce qu'elle te doit, son
  pacte, ce qu'elle a appris, sa défaite.
- **Leur place forte** : « Si elle tombe » dit ce qu'elle te rendra.
- **Ta base vue par elles** : ta puissance (le détail dans la bulle) et ce qu'elles ont appris.
- Opérateurs : `/guerre admin pillage <nation> <montant>` (un assaut réussi, sans bataille),
  `coalition <nation> <nation>`, `lecon <nation> <cause> <morts>` ; `etat` dit aussi ce que
  chaque nation doit, son alliée, sa leçon, et ta puissance.

### Vérifié en jeu

Dans le client du CI, sur un monde plat avec la carte de la Terre : une faction de cinq claims,
400 000 $ en banque, sa capitale au Mali, l'Algérie et la mine de Sadiola données (toutes deux de
la région des Corbeaux).

- **Ce qu'elle a pris** : un pillage des Corbeaux sans bataille (`/guerre admin pillage`) : 30 000 $
  sortent de la banque, les Corbeaux reprennent l'Algérie et Sadiola et les notent (30 000 $, un
  pays, une mine) ; l'écran les met en tête de TA CONTRE-OFFENSIVE (« Te doit 30 000 $ · + 1 pays,
  1 mine »).
- **La contre-offensive** : un clic sur leur carte leur déclare la guerre (la trêve du pillage se
  rompt : ils te doivent quelque chose) ; leur réponse, l'heure de leur riposte à fixer, et ce que
  rendra la chute de leur place forte. Une deuxième guerre est refusée (« Une guerre à la fois »).
- **La chute** : leur place forte (un silo de missiles, avant-poste, à 365 blocs pour l'essai)
  rasée : **+42 000 $** — les 30 000 $ rendus, puis 30 % des 40 000 $ restés au trésor —,
  l'Algérie et Sadiola reviennent à la faction, le Mali passe à la faction (+1 claim), les Corbeaux
  perdent la moitié de leur armée ; vaincus, une nouvelle guerre contre eux est refusée
  (« reviens vendredi 13:01 »).
- **La coalition** : Nordheim et Ombre Pourpre alliés (`/guerre admin coalition`) : les annonces, la
  section LA COALITION CONTRE TOI, les pastilles ALLIÉE, ta puissance à 41.
- **L'assaut commun et la leçon** : avec la leçon « ta lame » (six morts), l'assaut de Nordheim
  aligne 24 soldats et 9 d'Ombre Pourpre (« Assaut de Nordheim et d'Ombre Pourpre ») : 17
  fantassins et 12 archers (quatre fantassins de Nordheim devenus archers), 1 sapeur, 1 ingénieur,
  2 médecins ; renseignement 66 % (35 de base, 21 de ruse, 10 d'un assaut appris). Au camp :
  « Ils ont retenu la leçon de leurs assauts : plus d'archers, loin de ta lame ». Parmi les seize
  premiers soldats, trois aux couleurs d'Ombre Pourpre.
- **Ce qu'elles retiennent** : trois soldats de Nordheim tués à l'épée (son armée 60 → 57), puis
  l'assaut arrêté : la leçon de Nordheim reste « ta lame » (les six morts d'avant comptés moitié,
  et trois nouveaux), les trois cases sont relevées, et Ombre Pourpre a appris la même chose. (Un
  premier essai avait touché un soldat d'Ombre Pourpre : sa perte allait à son armée, 35 → 34.)

Code : `faction/war/` — `WarData` (`Lessons`, ce qu'elle doit, la coalition, tes guerres
déclarées), `WarStrategy` (`counter`, `restitute`, `threat`, `coalition`, `comrade`, `learn`, les
commandes d'essai), `Siege` (le contingent allié, la troupe selon la leçon, `cause`), `Sieges.start`
(le renseignement, la mémoire des morts), `SiegePlanner.capture` (le poids des tourelles),
`Strongholds` (la récompense, la place forte d'une coalition), `WarMenu`, `WarCommand` ;
`earth/mine/EarthMines.restore`.

## La garnison (22n)

Demandée le 2026-11-24 (le point 4 de « Fais 1, 2, 4 et 5 ») : des soldats alliés à recruter,
qui gardent ta base, t'accompagnent et se battent dans les assauts. Ce sont les soldats des
nations rivales (lot 22l), passés de ton côté : mêmes corps, mêmes visages, le cuir teint à la
bannière de ta nation.

### La caserne

- **Une par joueur**, posée dans tes claims : hors de tes claims, sans nation ou s'il en existe
  déjà une, la pose est refusée et l'objet reste en main. Établi : briques de pierre en haut et en
  bas, deux blocs de fer et un bloc de paladium au milieu (onglet des machines de DoHy).
- Un corps de garde crénelé, porte ferrée tournée vers celui qui la pose, fanion aux épées
  croisées (dessin original, `tools/barracks_assets.py`). Un clic ouvre la garnison ; ailleurs,
  `/garnison`, ou la carte « Ta garnison » de l'écran de la guerre.
- **Niveaux** : 4 soldats ; 8 (100 000 $) ; 12 (300 000 $). Cassée, la garnison part en congé
  jusqu'à la prochaine ; les charges des sapeurs ne la touchent pas (elle a une entité de bloc,
  comme les coffres).

### Les soldats

| Rôle | Recrutement | Solde par jour | Vie | Dégâts | Ce qu'il fait |
|---|---|---|---|---|---|
| Fantassin | 20 000 $ | 2 000 $ | 26 | 4 | épée et bouclier, il charge |
| Archer | 25 000 $ | 2 500 $ | 20 | les flèches d'un squelette | il tire à l'arrêt, tourne autour de sa cible |
| Médecin | 35 000 $ | 3 500 $ | 20 | 1 | soigne le plus blessé des siens, ou toi, à 12 blocs (6 vie) |
| Capitaine (un seul) | 80 000 $ | 8 000 $ | 60 | 7 | Force et Résistance aux siens à 12 blocs |

**L'équipement**, pour toute la garnison d'un coup : fer (cuir teint aux couleurs de la nation),
diamant (150 000 $ : vie ×1,5, +2 dégâts), paladium (450 000 $ : vie ×2, +4 dégâts). Tout est payé
par la banque de la nation : rien ne sort d'une banque assiégée.

### Les ordres

- **Garder la base** (`/garnison garde`) : chacun à son poste, en cercle autour de la caserne (4 et
  6 blocs), tant que tu es à moins de 64 blocs d'elle (ils rentrent au-delà de 80). Ils engagent
  ce qui approche à 24 blocs de leur poste ; sans ennemi, ils pansent leurs plaies.
- **Me suivre** (`/garnison suivre`) : derrière toi, partout ; au-delà de 20 blocs, ils te
  rejoignent d'un saut ; dans une autre dimension, ils arrivent avec toi. Pas au spawn, où rien ne
  se bat : ils attendent dehors. C'est l'escorte des contre-offensives.
- **Au repos** : à la caserne, sans se battre. **En congé** : personne en jeu (la solde court).

Au combat, ils frappent ce que tu frappes et ce qui te frappe, les soldats des nations et les
monstres — pas les creepers. Ni toi ni eux ne vous blessez (flèches comprises).

### Pendant un assaut

Du camp à la fuite du trésorier, ceux qui gardent la base **se postent autour de ton coffre** (à
1 et 3 blocs) : comme tes golems gardiens, ils comptent pour le tenir, et la prise n'avance pas
tant qu'ils y sont. Les soldats de la nation les prennent pour cible ; la prime des soldats
qu'ils abattent est pour toi, et la nation retient la leçon « tes gardiens » (plus de
fantassins au prochain assaut).

### La solde, les blessés, les morts

- **La solde** se paie chaque jour réel (à 5 h, comme les contrats), depuis la banque, le premier
  moment où tu es en ligne ce jour-là : rien n'est dû pour les jours d'absence. Pendant un assaut,
  elle attend.
- **Deux jours sans solde** : un soldat déserte chaque jour (le dernier recruté).
- **Les blessés** gardent leurs blessures d'un déploiement à l'autre ; rappelés, ils reprennent
  une demi-vie par seconde à la caserne ; déployés, un point toutes les deux secondes à leur poste.
- **Un mort** quitte la garnison ; un renvoi (écran, clic avec confirmation) n'est pas remboursé.

### Ce qui se passe hors de ta vue

Les soldats ne sont jamais écrits sur disque : la garnison (sur le joueur, gardée à la mort) les
refait à chaque déploiement, avec leur vie. Déconnecté, ils sont rappelés : un siège ne vient
jamais en ton absence, ta base n'a besoin d'eux que quand tu es là.

Code : `faction/garrison/` — `Garrison` (les données), `GarrisonRole`, `GarrisonTier`,
`GarrisonSoldier` (l'entité, l'arc réécrit pour un soldat qui n'est pas un monstre),
`Garrisons` (déploiement, solde, actions, combats, `/garnison`), `GarrisonMenu`,
`BarracksBlock` ; `Siege.tickZone` et `Siege.onDeath`, `Soldier.installGoals`,
`Sieges.defendedVault`, la carte de `WarMenu` ; `client/war/GarrisonSoldierRenderer`.

## Le Base Claim Controller (lot 25, 2026-11-26)

Demandé le 2026-11-26 (point 5 de la liste des manques). Règles : le wiki de Paladium
(« Java | Base Claim Controller ») ; le BCC est un bloc du plugin de faction, absent du jar de
PalaMod : modèle et texture propres au mod (`tools/bcc_assets.py`).

### Le bloc

- **Achat** : 75 000 $ de la banque nationale, carte « Acheter un BCC » de l'onglet
  **Territoire**, quand la nation a passé le **niveau 10** (lu en paliers de l'arbre de
  technologie, toutes branches comprises : plus de 10). Sans remboursement si la pose échoue.
- **Pose** : au centre d'un claim d'au moins **3 × 3 chunks** (son chunk et les huit voisins à la
  nation), les **huit blocs autour** et les **neuf au-dessus** vides, à **1 500 blocs** de tout
  autre BCC (en solo : celui de la base rivale en cours), **un seul** à la fois, **14 jours**
  entre deux poses. Une condition manquée : il disparaît (message dans le chat).
- **Indestructible** : ni à la main (même par son maître), ni aux explosions, ni au wither ou au
  dragon, ni aux pistons. Seul le pillage le fait partir.
- **Coffre de 55 cases** (5 × 11), sans tiroirs (Vault Drawers) ; seul le maître l'ouvre.
- **Surveillance** : l'interface et le bloc (regardé de près) comptent les **intrus à 200 blocs**
  : les autres joueurs, les soldats rivaux et les pillards.

### Ce qu'il rapporte

- **120 ELO** à la pose (le wiki dit « 120 XP de faction » ; le mod n'a pas d'XP de faction).
- Chaque jour réel : **30 de gloire** (comptée sur le BCC) et de l'**ELO** qui croît de 5 % par
  jour : 10 le premier jour, 109 au cinquantième, puis plafonné. Ces gains comptent comme des
  victoires ELO de la semaine (critère Militaire de la notation).

### Le revers et le pillage

- **Repéré** : une nation sur le **podium de la dernière notation** (top 3) est repérée. En solo,
  ce sont les rivales qui la voient : quand son maître est à 200 blocs du BCC, un **raid de
  pillards** (deux vindicateurs, deux pillards, au nom d'une nation rivale) peut venir, une fois
  par jour au plus. Le pillard qui brille (son nom toujours affiché ; il porte un casque d'or,
  mais les illageois ne montrent pas leur casque) file vers le BCC ; s'il tient **deux minutes au
  contact**, le BCC est pillé. Le frapper remet son compte à zéro ; le tuer repousse le raid
  (+50 ELO). Le raid renonce au bout de dix minutes.
- **Piller un BCC** (les bases rivales en ont un) : **deux minutes de clic droit**, sans lâcher
  ni être frappé ; le temps s'affiche dans la barre d'action. Pillé, le BCC **prend feu et
  explose sans rien casser**, son contenu tombe. Le pillard gagne **300 ELO**, le maître en perd
  autant.
- **Les BCC rivaux** : chaque base ou forteresse ennemie (`EnemyBases`) en pose un au cœur de son
  bâtiment, rempli du butin des coffres-forts (une fois par palier de la base).

### Code

`faction/bcc/` : `DoHyBcc` (registres), `BccBlock`, `BccBlockEntity` (coffre, intrus),
`BccItem`, `BccData` (le BCC du joueur), `Bccs` (achat, pose, revenus, pillage, raids, BCC
rivaux) ; `FactionApi.removeElo` ; la carte de `FactionMenus.Claims` ; `EnemyBases.deliver`.
Client : `client/bcc/BccClient` (interface), `BccRenderer` (étiquettes).

### Écarts

- **Niveau de faction** : lu dans l'arbre de technologie ; **XP de faction** : de l'ELO.
- **« /f f »** et la révélation entre joueurs deviennent les raids des nations rivales.
- **Un seul BCC par serveur** : un par nation du joueur, plus ceux des bases rivales.

## À vos marques (lot 26, 2026-11-26)

Demandé le 2026-11-26 (point 7 de la liste des manques). Règles : le wiki de Paladium
(« Java | À vos marques ») — un event quotidien de farm, sur les serveurs de minage et de
farmland : en 30 minutes, atteindre un objectif (miner, tuer des créatures, couper du bois ou
pêcher une certaine quantité) ; chaque joueur qui l'atteint rapporte **7 ELO** à sa faction,
**70 au plus par faction et par jour** ; l'objectif et le compte à rebours restent affichés ; une
deuxième variante affiche aussi un compteur de points. Le wiki ne donne ni les heures, ni les
quantités, ni les règles de la variante : ce qui suit les fixe pour le solo.

### Les manches

- **Quand** : une manche de **30 minutes** chaque heure, de **10 h 30 à 23 h 30** (heure de
  `RealClock`, Paris par défaut) ; elle finit à l'heure pile, comme la remise à neuf de la Mine
  (10 h, 15 h, 20 h), qui ne coupe donc jamais une manche.
- **Quel objectif** : chaque jour tire un ordre des quatre objectifs, et les manches le suivent ;
  **une manche sur trois** (la 3ᵉ, la 6ᵉ…) est la **manche aux points**. Tout se déduit de
  l'heure : un redémarrage retrouve la même manche et la progression du joueur.
- **Où** : les serveurs de minage et de farmland de Paladium sont ici des mondes. Chaque
  objectif compte là où il se fait :

| Objectif | Quantité | Où | Points |
|---|---|---|---|
| Miner (blocs à la pioche) | 1 000 | la Mine, la dimension du Mineur | 1 |
| Couper du bois (bûches) | 250 | l'overworld, la dimension du Mineur | 4 |
| Tuer des créatures | 50 | la Farmland, la dimension du Mineur | 20 |
| Pêcher (prises) | 25 | la Farmland, la dimension du Mineur | 40 |
| Manche aux points | 1 000 points | chaque action dans ses mondes | — |

  La Mine est sous terre et la Farmland ne se casse pas : le bois se coupe dans l'overworld et
  la dimension du Mineur. Les quantités sont prévues pour un joueur seul en 30 minutes ; dans la
  manche aux points, les quatre actions valent autant (1 000 points = 1 000 blocs = 250 bûches =
  50 créatures = 25 prises).
- **Ce qui compte** : les blocs qui tombent d'un joueur (la pioche, ou la hache pour les bûches),
  sauf ceux qu'un joueur avait posés ; les créatures tuées par un joueur (ou mortes de ses
  coups) ; les prises de la canne du jeu et du mini-jeu des cannes de PalaMod. Rien en créatif.

### L'affichage

- **Au départ** : un message à tous (objectif, mondes, récompense), une cloche, et le titre
  « A vos marques ! » à ceux qui sont déjà dans un monde où l'objectif compte. Un joueur qui se
  connecte pendant une manche la voit annoncée.
- **Pendant** : une **barre en haut de l'écran** dans les mondes où l'objectif compte — objectif,
  compteur (ou points) et compte à rebours ; elle passe au vert une fois l'objectif atteint.
- **L'écran des events** (`/f event`) : section « A VOS MARQUES » — la manche en cours et ta
  progression, la prochaine manche, l'ELO du jour, et les cinq sortes de manches.
- **À la fin** : « Temps écoulé : 640 / 1 000 blocs » pour qui n'a pas fini.

### La récompense

- **7 ELO** pour la nation du joueur à l'objectif atteint (titre « Objectif atteint ! »).
- **70 au plus par jour** et par nation (remise à zéro à minuit) ; en solo, la nation est celle
  du joueur. Au-delà, ou sans nation, l'objectif atteint ne rapporte rien (et le dit).

### Code

`faction/marks/` : `MarksGoal` (les quatre objectifs), `MarksRound` (calendrier, rotation,
variante), `MarksData` (la progression du joueur, gardée à la mort), `Marks` (barres, compteurs,
annonces, ELO). Crochets : `FishingGame.catchFish` (les prises du mini-jeu),
`FactionEventMenu` (la section), `FactionCommand` (`/f event marques`).

Essai (opérateur) : `/f event marques lancer <mine|bois|creatures|peche|points>` lance une manche
de 30 minutes tout de suite, `/f event marques arreter` l'arrête.

### Écarts

- **Les serveurs** de minage et de farmland deviennent des mondes ; le bois, faute d'arbres dans
  la Mine et la Farmland, se coupe dans l'overworld et la dimension du Mineur.
- **Les heures, les quantités et la manche aux points** ne sont pas dans le wiki : choix du mod.

## Le patrimoine mondial : UNESCO et merveilles (lot 28, 2026-11-26)

Demandé le 2026-11-26 (point 22 de la liste des manques). Règles : NationsGlory — le programme
UNESCO (« UNESCO request » : un bâtiment d'une taille raisonnable, détaillé façade et intérieur,
cohérent avec le style du pays, intéressant pour le jeu de rôle, après le niveau 10 de la R&D
Générale ; une subvention de 12 500 $ au plus par pays, une protection contre les missiles et les
destructions sauf antimatière et matière rouge, un warp devant le bâtiment, un PNJ, 200 de
puissance ; cinq bâtiments au plus, un grand pouvant compter pour cinq ; pas de bunker dessous ;
pas de `/f home` dedans) et les merveilles du monde (une par serveur, élue par le conseil
inter-serveur de l'ONU). La plaque est propre au mod (`tools/unesco_assets.py`).

### Le dossier

- **La plaque UNESCO** (livre, 2 lingots d'or, 4 blocs de quartz) : une stèle à poser dans le
  bâtiment, tournée vers l'entrée ; nommée à l'enclume, elle donne son nom au monument (sinon
  « Monument de <nation> »).
- **Conditions** : une nation de **niveau 10** (paliers de l'arbre, comme le BCC), la plaque dans
  un de ses claims, un emplacement libre, une zone qui n'empiète sur aucun monument inscrit ; un
  dossier par minute.
- **Le jury** (en solo, le mod) arpente **33 × 33 blocs** autour de la plaque, de 6 dessous à 34
  dessus. Compte comme construit un bloc posé par un joueur, ou qui ne vient pas du terrain (terre,
  roche, sable, feuilles, bûches, minerais, eau... ne comptent que posés à la main) ; sous le sol de
  la plaque, seuls les blocs posés par un joueur comptent.

| Critère | Points | Pour tout |
|---|---|---|
| Taille | 25 | 1 500 blocs construits (300 au moins, sinon refusé) |
| Détails | 20 | 15 % de détails : escaliers, dalles, murets, barrières, portes, trappes, vitres et barreaux, bannières, bougies, pots, panneaux, lits, tapis, lumières |
| Intérieur | 15 | autant d'air sous un toit (8 blocs au plus) que 40 % des blocs |
| Style | 25 | 15 pour une palette tenue (les six blocs les plus posés font de 55 à 92 %), 10 pour 20 sortes de blocs |
| Fonctions | 15 | six sortes de blocs qui font vivre le lieu (coffres, fours, lits, lutrins, enclumes, machines...) |

  **Il faut 60 / 100.** Refusé, le jury dit le critère qui rapporterait le plus.

### Un monument inscrit

- **Emplacements** : un par tranche de 2 500 blocs construits, cinq au plus ; cinq par nation.
- **Subvention** : 2 500 $ par emplacement, à la banque nationale (12 500 $ au plus par nation).
- **Protection** : sa zone (les blocs construits relevés, en boîte) ne se casse plus aux explosions
  (TNT, dynamite, creepers, withers — pas les armes de NTM : l'antimatière et la matière rouge de
  NationsGlory), ni par un autre joueur que son maître. **Pas de F home** dedans.
- **Prestige** : un point de Territoire à la notation par emplacement (la « puissance » de
  NationsGlory).
- **Warp et guide** : l'écran (`/f unesco`) y emmène, devant la plaque ; clic droit, un guide (un
  villageois immobile, nommé) accueille les visiteurs et raconte le monument.
- **Casser la plaque** retire le monument du programme ; la subvention reste acquise.

### La merveille du monde

- **Le 1er de chaque mois à 21 h** (heure de `RealClock`), le conseil de l'ONU élit la merveille du
  mois parmi les monuments inscrits et cinq candidats des nations rivales (notés de 62 à 92) : la
  note, plus de 0 à 12 de « couloirs ». Au premier lancement, une première élection a lieu.
- **Élue** : 25 000 $ à la banque nationale (payés à la connexion si son maître est absent), trois
  points de plus à la notation, un halo sur sa plaque, jusqu'à l'élection suivante. Les six
  dernières merveilles restent à l'écran. Opérateur : `/f unesco elire`.

### Code

`faction/unesco/` : `DoHyUnesco` (registres), `UnescoPlaqueBlock`, `UnescoPlaqueBlockEntity`,
`UnescoData` (monuments, merveilles, sur l'overworld), `Unesco` (arpentage, note, inscription,
protection, guides, élections), `UnescoMenu` ; crochets : `FactionHomes.set`, `FactionNotation`
(Territoire), `FactionCommand` (`/f unesco`).

### Écarts

- Le jury de NationsGlory est l'équipe du serveur ; ici, une note calculée — « cohérent avec le
  style du pays » devient « une palette tenue ».
- Le bunker sous le bâtiment n'est pas vérifié.
