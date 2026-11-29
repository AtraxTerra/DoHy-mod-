# Organisations, entreprises et économie souterraine (chapitre 24)

> Demande du joueur (2026-11-22) : fusionner factions et pays en un système politique unifié
> (hiérarchie, diplomatie, alliances, pactes, guerres, territoires, influence), ajouter des
> entreprises légales et illégales (stupéfiants, armement, blanchiment, contrebande, marché
> noir, racket, casinos, façades, recel) avec leur économie, les faire interagir avec les
> nations et les territoires, les intégrer à l'interface, créer les objets et leurs textures, et
> une dimension « farmland » du Chasseur.
>
> **Choix du joueur** : des **PNJ**, pour jouer seul — les membres, grades et employés sont des
> personnages non joueurs qui travaillent pour lui (« PNJ, pour jouer seul »).
>
> Ce chapitre s'appuie sur le lot 23a (`docs/NATION.md`) : la faction **est** la nation. Les
> arbres de technologie NTM (lots 23b à 23i) restent prévus après ce chapitre.

## Ce qui existait et sert de socle

| Système | Où | Réutilisé pour |
|---|---|---|
| La nation (faction solo) : claims, banque nationale, arbre, ligues | `faction/` | le propriétaire des entreprises, la caisse |
| Les pays de la carte de la Terre, capitale, conquête | `earth/EarthNations` | la localisation, l'influence, les lois |
| Les douze nations rivales : humeur, ultimatums, guerres, sièges, coalitions | `faction/war/` | la diplomatie, les autorités |
| Les mines de la Terre, versement horaire hors ligne | `earth/mine/` | le modèle des revenus horaires |
| La réserve d'or, le marché international | `faction/reserve`, `faction/market` | la finance, le commerce |
| Le marché noir du receleur, la marchandise volée et ses griefs | `blackmarket/` | la revente des produits illégaux, le recel |
| L'horloge réelle à l'heure de Paris, le journal d'absence | `RealClock`, `faction/absence` | les échéances, les notifications |

## Les lots

| Lot | Contenu | État |
|---|---|---|
| 24a | Régime de la nation, hiérarchie de cadres PNJ (grades, postes, salaires, loyauté), diplomatie avec les douze nations (pacte, accord commercial, alliance, rivalité), onglets Organisation et Diplomatie | fait |
| 24b | Entreprises : le modèle commun (propriétaire, catégorie, niveau, capital, coûts, revenus, employés, stock, lieu, risque, améliorations), les catégories légales et illégales, les revenus horaires hors ligne, l'influence par pays, les six organisations criminelles, l'onglet Entreprises | fait |
| 24c | Objets, blocs et textures : plantes, produits, conditionnement, caisses, balance, matériel de laboratoire, protections, bidons, laboratoire clandestin, table de conditionnement, coffres sécurisés — chacun branché sur une entreprise | fait |
| 24d | Interactions : lois des pays, descentes de police, opérations contre le crime, rivalités qui coûtent, alliances qui rapportent, contrats entre organisations, notifications | fait |
| 24e | La farmland : dimension du Chasseur où n'apparaissent que les créatures du métier | fait |

## Lot 24a — régime, cadres et diplomatie (fait, 2026-11-22)

### Le régime

La nation choisit ce qu'elle est. Le premier choix est libre ; ensuite, une fois par semaine.

| Régime | Légal | Illégal | Risque | Confiance des nations | Crainte |
|---|---|---|---|---|---|
| Groupe indépendant (départ) | ×1,00 | ×1,00 | ×1,00 | 0 | 0 |
| État officiel | ×1,15 | ×0,85 | ×1,20 | +8 | 0 |
| Organisation criminelle | ×0,90 | ×1,25 | ×0,85 | −8 | +3 |
| Faction militaire | ×0,95 | ×1,05 | ×1,00 | −4 | +10 |

Les multiplicateurs de revenus et de risque servent aux entreprises (lot 24b). La confiance et
la crainte pèsent dès maintenant sur l'humeur des nations (pondérées par leur honneur et leur
prudence).

### La hiérarchie : cadres PNJ

- **Cinq grades** : Recrue (150 $/j), Membre (300), Lieutenant (600), Capitaine (1 200),
  Haut cadre (2 500) ; le talent (1 à 5) module le salaire de ×0,9 à ×1,3. Monter coûte une
  semaine du nouveau salaire et demande d'avoir servi (0, 1, 2, 3 puis 4 jours au grade).
- **Cinq postes**, chacun avec un grade minimal :

  | Poste | Grade | Effet |
  |---|---|---|
  | Bras droit | Haut cadre | les autres postes +15 %, leur loyauté s'use moitié moins |
  | Trésorier | Capitaine | salaires (et frais, lot 24b) jusqu'à −20 % |
  | Général | Capitaine | les nations craignent de t'attaquer (jusqu'à −10 d'humeur) |
  | Diplomate | Capitaine | traités jusqu'à −30 %, seuils +10, une ou deux places de plus |
  | Chef des opérations | Capitaine | risque des affaires illégales jusqu'à −30 % (lot 24b) |

  L'efficacité d'un poste suit le talent et l'écart de grade, moitié moins si le cadre n'est
  plus loyal (moins de 30).
- **Recrutement** : trois candidats par jour (grade Recrue à Lieutenant, talent, caractère),
  prime d'embauche de deux jours de salaire. 3 cadres au plus, un de plus par palier du
  Gouvernement.
- **Caractères** : fidèle (sa loyauté monte deux fois plus vite), ambitieux (sans promotion
  depuis deux semaines, il s'impatiente), mercenaire (un salaire en retard compte double),
  prudent (sa loyauté bouge moitié moins).
- **La paie** : chaque heure pleine, même hors ligne (une semaine au plus), depuis la banque
  nationale. Payés, +0,5 de loyauté par jour ; impayés, −5 et une dette. À zéro, le cadre
  s'en va. Pendant un siège, rien ne sort de la banque : la dette court.

### La diplomatie

Un traité par nation, signé contre un cadeau d'usage (prix × avidité de la nation, moins le
diplomate). La nation refuse au-dessus d'un seuil d'hostilité, en pleine crise (ultimatum,
guerre), ou si tu l'as déclarée rivale.

| Traité | Seuil | Prix de base | Durée | Effets |
|---|---|---|---|---|
| Pacte de non-agression | 50 | 20 000 $ | 14 j | ni ultimatum ni guerre, hors des coalitions, humeur −10 |
| Accord commercial | 40 | 15 000 $ | 14 j | taxe du marché −1 point, humeur −6 (revenus de ses pays au lot 24b) |
| Alliance | 25 | 60 000 $ | 30 j | pas de guerre, taxe −2 points, humeur −18 ; demande un pacte ou un accord, qu'elle remplace |

- Deux traités au plus, trois avec un diplomate, quatre avec un diplomate haut cadre. La taxe
  du marché ne descend pas sous 2 % par les traités.
- **Rompre** un pacte ou une alliance est une trahison : l'hostilité monte aussitôt de 12 (20
  pour une alliance) et la nation en garde un grief ; un accord tombe sans suite. Renouveler
  prolonge depuis l'échéance.
- **Rivalité déclarée** : le traité tombe, l'hostilité monte de 10 (et un grief), son humeur
  tend à monter de 12 ; ses pays rapportent un quart de points de conquête en plus.
- **Dans l'IA de guerre** (`WarStrategy`) : la diplomatie s'ajoute à l'humeur (`mood`), un pacte
  ou une alliance empêche l'ultimatum et la guerre (`think`) et retire la nation des
  coalitions (`coalition`).

### L'interface

« Ma nation » avait huit onglets au lot 24a (neuf depuis le lot 24b, avec **Entreprises**) : Vue d'ensemble, Territoire, **Organisation** (régime, postes,
cadres, candidats, paramètres, journal), **Diplomatie** (traités, les douze nations, la guerre
et le pillage), Technologies, Économie, Events, Classement. Fiches : un cadre (promotion,
poste, renvoi), une nation (les trois traités, la rivalité, son caractère). La guerre, les
bases ennemies et les paramètres deviennent des pages de détail de leur onglet.

Commandes : `/f organisation`, `/f diplomatie` ; pour les opérateurs,
`/f organisation avancer <heures>` fait passer le temps (paie, service, traités) pour essayer.

### Données

`Organisation`, pièce jointe du joueur gardée à la mort : régime et sa date, cadres, candidats
et leur date, traités, rivales, paie réglée jusqu'à, dette, journal (24 lignes). Dissoudre la
nation la remet à zéro.

## Lot 24b — les entreprises (fait, 2026-11-22)

### Le modèle commun

Une entreprise (`Enterprise`) appartient à la nation : un nom (`/f entreprises renommer`), un
**secteur**, une drogue pour une plantation ou un laboratoire, un **niveau** de 1 à 5, le
**capital** investi (ouverture, niveaux, améliorations), son **siège** (le pays et le point où
le joueur se tenait), ses **employés PNJ**, ses **améliorations**, une fermeture éventuelle
(descente, sabotage, grève) et ce qu'elle a rapporté. Son **gérant** est un cadre libre de
l'organisation (lot 24a) : son poste vaut `@id`, si bien qu'un cadre tient un poste **ou** une
gérance, jamais les deux.

| Réglage | Valeur |
|---|---|
| Entreprises tenues | 4, plus 2 par palier du Gouvernement (16 au plus) |
| Niveau 1 → 5 | production ×1 · 1,8 · 2,6 · 3,4 · 4,2 ; frais ×1 · 1,5 · 2 · 2,5 · 3 |
| Prix d'un niveau | 0,8 · 1,2 · 1,8 · 2,6 fois le prix d'ouverture (vers 2, 3, 4, 5) |
| Employés | *n* par niveau selon le secteur, 12 $/h chacun ; une équipe incomplète produit de 30 % à 100 % |
| Gérant | production +20 % × sa force, risque −20 % × sa force (talent, grade, moitié sous 30 de loyauté) |
| Améliorations | équipement +20 % · logistique/planques frais −20 % · assurance (catastrophes et guerre deux fois moins) ou guetteurs (risque −25 %) · formation (salaires −25 %, production +10 %) |
| Fermer | rend 40 % du capital (à la banque, ou en argent sale pour une affaire illégale) |

### Les secteurs

| Secteur | Prix | Chaque heure (niveau 1) | Frais/h | Condition, particularité |
|---|---|---|---|---|
| Ferme | 20 000 | 420 $ propres | 120 | la saison (croissance des cultures à sa latitude) |
| Carrière | 35 000 | 650 $ | 200 | +20 % avec une mine de la Terre de la nation dans le pays |
| Usine | 60 000 | 1 100 $ | 380 | 20 d'influence dans le pays |
| Commerce | 30 000 | 560 $ | 160 | l'influence compte double (60 % à 180 %) |
| Banque | 120 000 | 1 900 $ | 500 | un pays que tient la nation |
| Transport | 45 000 | 750 $ | 260 | +3 %/niveau aux usines et commerces (25 % au plus), −5 %/niveau de risque à la contrebande |
| Plantation | 30 000 | matière première (cannabis 24, coca 14, pavot 12 u/h) | 150 | le climat : cannabis jusqu'à 60°, coca sous les tropiques, pavot entre 15 et 45° |
| Laboratoire | 60 000 | transforme 16 u/h | 300 | matière de ses plantations, sinon achetée |
| Entrepôt | 25 000 | +800 places par stock et par niveau | 100 | saisies divisées par deux |
| Réseau | 40 000 | vend 24 u/h au prix de la rue | 220 | les produits les plus chers d'abord |
| Atelier d'armes | 90 000 | 4 caisses/h | 450 | 2 fers du coffre de la banque par caisse, sinon 150 $ sales de pièces |
| Trafic d'armes | 70 000 | vend 5 caisses/h (900 $, +40 % en guerre) | 300 | |
| Contrebande | 50 000 | 900 $ sales | 250 | +10 % par pays où la nation fait affaire (doublé au plus) |
| Société écran | 45 000 | blanchit 3 000 $/h, +300 $ propres | 180 | commission 15 % (−2 points par niveau) |
| Casino | 80 000 | 1 300 $ sales, blanchit 1 500 $/h | 400 | commission 20 % |
| Racket | 35 000 | 900 $ sales × influence/50 | 150 | 30 d'influence |
| Recel | 30 000 | 600 $ sales | 120 | le receleur du spawn paie +5 %/niveau (25 % au plus) |

Les drogues, toutes **abstraites** (des unités, aucun procédé) :

| Drogue | Matière première | Fournisseur | Gros | Rue | Risque |
|---|---|---|---|---|---|
| Cannabis | feuilles | 30 $ | 120 $ | 200 $ | +0 |
| Cocaïne | feuilles de coca | 70 $ | 260 $ | 420 $ | +8 |
| Héroïne | pavot | 80 $ | 290 $ | 460 $ | +10 |
| Synthèse | précurseurs (90 $ sans accord, 60 $ avec) | — | 210 $ | 330 $ | +5 |

Chaque stock tient 300 unités, plus ce qu'ajoutent les entrepôts ; le surplus se revend au
fournisseur avec un accord (75 % du gros, 70 % de la matière, 400 $ la caisse), se perd sinon.

### Les caisses au marché international (2026-11-29)

> Demande du joueur : « ajoute la vente des caisses d'armes de l'entreprise au marché
> international qui fluctue ».

Les caisses d'armes sont cotées au marché international (`faction/market/WorldMarket`), hors
boutique, comme une 26ᵉ ressource : prix de base **500 $** (le gros), stock de référence **400
caisses**, cours (référence / stock)^0,6 entre 0,4 et 2 comme le reste. Les nations rivales en
achètent et en vendent par lots (15 à 40 % de la référence, 60 à 160 caisses), la dépêche passe
dans le chat, et le stock revient vers sa référence au rythme commun : le cours fluctue.

- **Vendre** : un clic sur la carte « Caisses d'armes » du marché (ou sur la carte des caisses
  dans les stocks de l'onglet Entreprises, qui y mène) vend tout, d'abord les caisses scellées
  que porte le joueur, puis les stocks des entreprises, autant que le marché absorbe ; payé à
  l'intégrale du cours, taxe du rang déduite.
- **L'argent** est **sale** (il rejoint celui de la nation, au journal et aux comptes du jour, à
  blanchir) ; **propre**, sur le compte du joueur comme toute vente du marché, si la nation a
  rendu les armes **légales** dans ses lois.
- **Le marché les achète, il n'en vend pas.** Pas de caisse dans les lots de récompense de la
  notation.

Ce que cela rapporte : `BALANCE.md` § 6 quinquadragesies — environ 400 $ la caisse en petite
quantité, la moitié de la rue d'un trafic (900 $) et autour du rachat du Lotus (400 $) : un
débouché pour le surplus, pas une rente de plus.

### L'heure

`Payout` fait tourner les entreprises heure pleine par heure pleine, **une semaine au plus hors
ligne** (comme les mines) : pousser et monter, transformer, rapporter, vendre, ranger,
payer la part des alliés, les frais, blanchir, puis la police. Une entreprise ouverte pendant
l'heure ne compte qu'à la suivante. La même simulation, sans police, donne l'aperçu des menus.

Ce qui fait la production d'une entreprise : niveau, équipe, améliorations, gérant, **régime**
(légal ou illégal), **influence**, **saison** (ferme, plantation), **catastrophe** en cours
dans le pays (−50 % pour ce qui a des murs, des champs ou des machines, −20 % sinon), et la
nation qui tient le pays : la tienne +10 % (légal), alliance +20 %, accord commercial +15 %,
rivale −15 %, guerre −40 % (légal) ou +10 % (illégal).

Le versement : l'argent propre et le blanchi, moins les frais, vont à la banque nationale en
une ligne (« Entreprises (n h) »). Des frais que ni la banque ni l'argent sale ne couvrent
mettent les employés en grève 6 h. Un toast chaque heure, un message au retour, et une ligne
« Entreprises » dans le rapport d'absence.

### Argent sale, risque et descentes

L'argent sale paie d'abord les affaires illégales, les accords et les tributs ; il se blanchit
par les sociétés écran (les moins chères d'abord) puis les casinos. Le **risque** d'une affaire
illégale (sur 100, 95 au plus) : son secteur et sa drogue, +3 par niveau, +0,5 par employé, ×
le régime, × le pays (le tien −25 %, une alliance −10 %, une rivale +10 %, une guerre +20 %), ×
l'influence (120 % à 60 %), − le chef des opérations (30 % au plus), − le gérant, − les
guetteurs, + 15 en guerre de territoire, + jusqu'à 15 pour l'argent sale qui dort (5 par
200 000 $). Chaque heure, une **descente** a une chance de 5·10⁻⁷ × risque^2,5 (1 %/h vers
60) : fermée 24 h, la moitié de son stock saisie (un quart avec un entrepôt), 15 % de l'argent
sale saisi, 250 000 $ au plus ; deux descentes au plus par versement.

### L'influence

Calculée, jamais gardée (`Influence`), de 0 à 100 : tenir le pays +40, capitale +15, claims +1
(15 au plus), entreprises +3 par niveau (30 au plus), traité avec la nation qui le tient (pacte
+3, accord +6, alliance +10), rivale −10, guerre −15, organisation criminelle de la région (−10
en guerre, +5 alliée). Revenus de 80 % à 140 %, risque de 120 % à 60 %.

### Les six organisations criminelles

Une par région (le cœur du pays décide : `Region`), toutes inventées :

| Organisation | Région | Spécialité (avec un accord) |
|---|---|---|
| Le Syndicat des Docks | Amérique du Nord | contrebande +25 % (+35 % alliée) |
| La Compagnie du Condor | Amérique du Sud | recel +25 % (+35 %), receleur +5 % |
| La Famille Valcorte | Europe | casinos : +25 % de blanchiment, −5 points de commission |
| La Caravane Écarlate | Afrique et Moyen-Orient | réseaux : +25 % de ventes (+35 %) |
| La Confrérie du Lotus | Asie | vend des caisses à tes trafics (550 $, −15 % alliée ; la moitié de ce qu'ils peuvent encore vendre), rachète le surplus |
| Le Cartel des Récifs | Océanie | vend matière première et produits (−15 % alliée ; des produits pour la moitié de ce que tes réseaux peuvent encore écouler), rachète le surplus |

Chaque jour, une organisation **neutre** s'échauffe de 2 × la présence (niveaux des affaires
illégales dans sa région) × (0,5 + son agressivité), puis revient de 3 vers 30 − l'estime du
régime (crime : 15 ; État : 40). Neutre, elle coûte −10 % aux affaires de sa région. À **75**,
c'est la **guerre de territoire** (7 jours) : −40 %, +15 de risque, un sabotage probable par
jour (fermée 12 h). Un **accord** (14 jours, 30 000 $ selon son avidité, sous 60 d'hostilité)
la calme et la met au service de la nation ; une **alliance** (30 jours, 90 000 $, sur un accord
et sous 25) donne +15 % et −10 % de risque sur son territoire contre 5 % des gains de la
région. Rompre fâche (+25 ou +40, selon sa rancune). En guerre : un **tribut** l'arrête, une
**riposte** (30 000 $, de 10 à 90 % selon le général et le régime) aussi, et l'affaiblit 14 jours ;
ratée, deux jours de guerre en plus et une affaire fermée.

### L'interface

Un neuvième onglet **Entreprises** (pastille : GUERRE, FERMEE ou le nombre d'entreprises) :
tableau de bord (revenus propres et sales, frais, blanchiment, stocks, prochain versement), les
entreprises (niveau, pays, revenu, risque), « Ouvrir et gérer », les six organisations, le
journal. Pages : le catalogue de ce qu'on peut ouvrir là où l'on est (prix, estimation, risque,
raison d'un refus), la fiche d'une entreprise (activité, frais, lieu, état, niveau, employés,
gérant, fermeture, améliorations, et le détail de chaque facteur), les comptes (courbe des
48 dernières heures, 7 jours, argent sale, stocks, chaque entreprise), le territoire et
l'influence pays par pays, une organisation (relation, gestes, poids, affaires sur son
territoire). La vue d'ensemble, l'Économie et le Territoire y renvoient ; l'onglet
Organisation montre les gérants.

Commandes : `/f entreprises`, `/f entreprises renommer <id> <nom>` ; pour les opérateurs,
`/f entreprises avancer <heures>`.

### Données

`Holdings`, pièce jointe du joueur gardée à la mort : entreprises, argent sale, stocks, heure
payée, relations avec les organisations, 7 jours de comptes, 48 heures de revenus et de frais,
journal (30 lignes), dernier versement. Dissoudre la nation la remet à zéro.

## Lot 24c — objets, blocs et textures (fait, 2026-11-22)

Paquet `underground/`, onglet créatif « Berskar — économie souterraine ». Textures 16×16
**originales**, dessinées par `tools/underground_assets.py` (qui écrit aussi modèles, états de
blocs, définitions d'objets, butins, recettes et tags). Tout reste **abstrait** : des étapes de
jeu, aucun procédé.

| Objet ou bloc | D'où il vient | À quoi il sert |
|---|---|---|
| Graines de cannabis, de coca, de pavot | l'herbe sauvage (une sur quarante, celles qui poussent là), les plantes mûres, les fournisseurs (Comptes) | se plantent à la latitude de leur drogue (cannabis jusqu'à 60°, coca sous les tropiques, pavot entre 15 et 45° ; sans carte, la température du biome) |
| Plant de cannabis, arbuste de coca, pavot | les graines | huit stades ; mûrs, ils donnent feuilles ou capsules et des graines |
| Feuilles de cannabis, de coca, capsule de pavot | les plantes | le séchoir, le laboratoire ; une unité de matière dans les stocks |
| Bidon de précurseurs | les fournisseurs (90 $ sans accord, 60 $ avec le Cartel des Récifs) | le laboratoire ; une unité de matière de synthèse |
| Herbe séchée, cocaïne, héroïne, pilules, cristaux | le séchoir, le laboratoire | la table de conditionnement ; une portion (les cristaux deux) |
| Sachet vide | 3 papiers → 6 | la table de conditionnement |
| Sachets (herbe, cocaïne, héroïne, pilules, cristaux) | la table : 4 portions + 1 sachet, la balance s'use | 4 portions (cristaux 8) dans les stocks ; 8 sachets font un colis |
| Colis (herbe, cocaïne, héroïne, synthèse) | la table : 8 sachets + 1 papier | 32 portions dans les stocks |
| Balance de précision | recette | obligatoire pour peser un sachet, 256 pesées |
| Matériel de laboratoire | recette | la recette du laboratoire, et sur soi pour faire des cristaux |
| Masque et combinaison de protection | recettes (cuir) | portés, ils arrêtent les vapeurs : sans rien, nausée et poison ; avec une pièce, nausée |
| Pièces usinées, caisse d'armes scellée | l'établi : 3 fers → 2 pièces ; 4 pièces + 2 fers → 1 caisse | une caisse dans les stocks, que les trafics d'armes vendent |
| Séchoir | recette (bâtons, ficelle) | 4 feuilles de cannabis, 2 minutes, 3 portions d'herbe ; une fournée à la fois |
| Laboratoire clandestin | recette (matériel, alambic, chaudron) | herbe (4 feuilles → 3), cocaïne et héroïne (4 + 1 bidon → 3), pilules (2 bidons → 4), cristaux (3 bidons → 3, matériel sur soi) |
| Table de conditionnement | recette | sachets et colis |
| Établi d'armurier | recette | pièces et caisses scellées |
| Planque sécurisée | recette | 27 cases, à son seul propriétaire, résiste aux explosions ; à la fermeture, verse aux stocks ce qu'elle peut, garde le reste |

Les comptes de l'onglet Entreprises gagnent deux sections : **Sortir des stocks** (un colis,
un sachet ou une caisse, en objet) et **Fournisseurs** (16 bidons, 8 graines, payés en argent
sale d'abord). Les trois postes ont leur écran (clic gauche une fois, clic droit jusqu'à seize
fois) ; la planque a celui des coffres du kit.

### Postes en relief

Les cinq blocs sont des **modèles à éléments**, comme l'alambic ou le lutrin du jeu, et leur
forme de collision suit leurs pièces (tournée comme le poste, `TurnedShapes`) :

- **Laboratoire clandestin** : un meuble d'acier à deux portes et bandeau de danger, un plan de
  travail noir, une hotte grillagée au fond ; dessus, une plaque chauffante et son ballon, un
  pont de distillation vers un erlenmeyer, deux tubes à essai sur leur portoir, un bidon de
  précurseurs.
- **Table de conditionnement** : une table de chêne à étagère ; dessus, la balance (écran vert,
  plateau, un peu de poudre), trois sachets fermés d'un trait rouge, un colis au ruban, un
  rouleau ; dessous, des cartons à plat et des sachets vides.
- **Établi d'armurier** : un caisson à trois tiroirs, un plateau d'acier, un étau (vis et barre,
  une pièce serrée), une caisse scellée cerclée, un bac de pièces, un marteau ; sur l'étagère,
  une caisse à outils.
- **Planque sécurisée** : un coffre-fort sur pieds, porte en saillie, gonds, cadran, poignée en
  croix et fente de dépôt.
- **Séchoir** : quatre montants de pin, trois ficelles et, chargé, trois rangées de bottes
  pendues tête en bas (vertes puis sèches), décalées pour qu'on voie entre elles.

Les grandes pièces n'ont pas d'uv : le jeu les cale sur leur position, et chaque poste se
dessine comme un plan (façade, flanc, dessus). Les petits objets prennent leur matière dans une
planche commune de 32×32 (`underground_parts`).

### Avec Create et NTM NEXT

Toutes ces recettes portent leur condition `neoforge:mod_loaded` : sans le mod, elles
n'existent pas. Les rapports sont ceux des postes ; l'avantage de la machine, c'est qu'elle
travaille seule, sans balance ni vapeurs.

| Machine | Ce qu'elle fait |
|---|---|
| Create — bassin chauffé (mélangeur) | 4 feuilles de cannabis → 3 herbes ; 4 feuilles de coca + 1 bidon → 3 cocaïne ; 4 capsules + 1 bidon → 3 héroïne |
| Create — bassin surchauffé | 3 bidons → 3 cristaux |
| Create — presse sur bassin | 2 bidons → 4 pilules ; 4 portions + 1 sachet vide → 1 sachet (les cinq) ; 8 sachets + 1 papier → 1 colis (les quatre) |
| Create — presse | 1 papier → 2 sachets vides |
| Create — scie | 1 plaque de fer → 1 pièce usinée (75 %) |
| Create — chaîne d'assemblage | plaque de fer, 2 × (pièce, pièce, presse) → 1 caisse scellée (objet de passage : la caisse en cours de montage) |
| NTM — usine chimique | 1 plaque d'acier + 500 mB de gaz de pétrole → 2 bidons de précurseurs |
| NTM — presse, matrice plate | 1 cristal → 2 pilules (deux unités, comme lui) |
| NTM — assembleuse | 2 plaques d'acier → 3 pièces usinées ; 6 pièces + 2 plaques → 2 caisses scellées |

Au laboratoire, les masques à gaz et les casques hazmat de NTM comptent comme masque, ses
plastrons hazmat comme combinaison (tags `dohy:lab_masks` et `dohy:lab_suits`).

La planque s'ouvre aux machines : tapis et entonnoirs de Create, convoyeurs de NTM, entonnoirs
du jeu y mettent ce que les stocks prennent (et rien d'autre), et rien n'en sort par une
machine. Chaque minute, si son propriétaire est en ligne, elle verse d'elle-même aux stocks ce
qu'elle a reçu, autant qu'il y a de place ; le journal des entreprises en fait le compte toutes
les dix minutes. Les plantes sont des cultures comme les autres : la moissonneuse de Create les
récolte et les replante.

## Lot 24d — lois, police et contrats (fait, 2026-11-23)

### Les lois

Sept sujets de loi, chacun pour une famille d'affaires illégales ; chacun est **interdit**,
**toléré** ou **légal** dans un pays.

| Sujet | Affaires | Peut être légal | Loi commune |
|---|---|---|---|
| Cannabis | plantations et laboratoires de cannabis | oui | interdit |
| Drogues dures | coca, pavot, synthèse, réseaux de rue, entrepôts | oui | interdit |
| Armes | ateliers et trafics d'armes | oui | interdit |
| Jeux d'argent | casinos | oui | toléré |
| Contrebande | routes de contrebande | non | toléré |
| Racket et recel | racket, recel | non | interdit |
| Blanchiment | sociétés écrans | non | toléré |

| Statut | Risque | Frais | Argent |
|---|---|---|---|
| Interdit | ×1 | ×1 | sale |
| Toléré | ×0,6 | ×1,15 (pots-de-vin) | sale |
| Légal | ×0,3 (de simples contrôles) | ×1 | **propre**, ×0,8 (taxes et concurrence) |

- **Chez toi** : une loi pour tous les pays que tient ta nation (`/f lois`), la loi commune tant
  que rien n'est voté ; une loi change au plus une fois par jour, d'un cran (clic gauche :
  assouplir, clic droit : durcir).
- **Ailleurs** : la loi de la nation qui tient le pays, tirée de son caractère (l'honneur la
  rend stricte, l'avidité et la ruse coulante, l'agressivité aime les armes), et le zèle de sa
  police : ×(0,8 + 0,5 × honneur), de ×0,88 à ×1,25. Hors de toute nation, la loi commune.

| Nation | Cannabis | Drogues | Armes | Jeu | Contrebande | Racket | Blanchiment | Police |
|---|---|---|---|---|---|---|---|---|
| Les Corbeaux | légal | toléré | interdit | légal | toléré | interdit | toléré | ×0,98 |
| Nordheim | toléré | interdit | toléré | toléré | interdit | interdit | interdit | ×1,13 |
| Ombre Pourpre | légal | toléré | interdit | légal | toléré | toléré | toléré | ×0,88 |
| Les Loups Gris | toléré | interdit | interdit | toléré | interdit | interdit | interdit | ×1,15 |
| Valkyr | interdit | interdit | interdit | interdit | interdit | interdit | interdit | ×1,25 |
| Kraken | légal | toléré | toléré | légal | toléré | interdit | interdit | ×1,00 |
| Solaris | interdit | interdit | interdit | toléré | interdit | interdit | interdit | ×1,23 |
| Arcanum | toléré | interdit | interdit | toléré | toléré | interdit | toléré | ×1,10 |
| Les Titans | toléré | interdit | toléré | toléré | interdit | interdit | interdit | ×1,08 |
| Fer de Lance | toléré | interdit | toléré | interdit | interdit | interdit | interdit | ×1,10 |
| Basilic | légal | toléré | interdit | toléré | toléré | toléré | toléré | ×0,93 |
| Aube Rouge | légal | toléré | légal | toléré | interdit | toléré | interdit | ×0,95 |

Ce que tes lois font autour de toi, dès que ta nation tient un pays :

- **Les nations** : chaque cran de laxisme de plus que leur propre loi fâche, +1,2 × (0,5 +
  honneur) d'humeur, 10 au plus (`Diplomacy.moodShift`).
- **Les organisations criminelles** des régions où tu tiens des pays, chaque jour : chaque
  activité tolérée −0,4 d'hostilité ; cannabis ou drogues légales +1 (leur marché disparaît),
  armes ou jeu légaux +0,5.

### La police

Un passage de la police a désormais trois gravités (`Police`) :

| Gravité | Amende (du capital de l'affaire) | Fermeture | Saisies | Gérant |
|---|---|---|---|---|
| Contrôle | 2 % (1 000 à 50 000 $) | — | — | — |
| Descente | 5 % (2 000 à 100 000 $) | 24 h | moitié des stocks (quart avec un entrepôt), 15 % de l'argent sale (250 000 $ au plus) | — |
| Coup de filet | 10 % (5 000 à 200 000 $) | 72 h | une fois et demie, 25 % de l'argent sale (400 000 $ au plus) | arrêté 3 jours |

La gravité suit le risque : coup de filet de 0 à 35 % (risque 35 à 70), contrôle de 50 à 10 %.
Une affaire légale n'a que des contrôles ; une organisation alliée de la région change le coup
de filet en descente. L'amende se paie en argent sale d'abord, la banque nationale pour le
reste.

**Le gérant arrêté** part en prison trois jours (son poste vaut `#prison:<heure>`) : il ne gère
plus rien, sa loyauté perd 5. Sa **caution** (cinq jours de salaire, depuis la banque) le fait
sortir aussitôt, loyauté +5 ; sans caution, il sort à l'heure dite, loyauté −10. En prison, ni
poste, ni gérance, ni promotion ; la paie continue.

### Les opérations

**Contre toi.** Chaque jour, une nation dont la loi interdit (ou tolère, avec moins de poids)
des affaires de ta nation dans ses pays peut annoncer une opération, une par semaine au plus,
jamais une alliée : chance 5 % × exposition (une affaire interdite compte 1, tolérée 0,4 ;
4 au plus) × (0,5 + honneur) × (0,5 + hostilité / 100), moitié moins avec un accord, trois
quarts avec un pacte, une fois et demie si rivale ou en guerre. Elle frappe **12 heures** plus
tard (24 si une organisation alliée de la région t'a prévenu) toutes les affaires visées encore
ouvertes, sans limite, plus durement (coup de filet +25 points, jamais un simple contrôle).
D'ici là, depuis la section **Menaces** de l'onglet Entreprises :

- **l'acheter** : (20 000 + 8 000 par affaire visée) × (0,6 + avidité) $, argent sale d'abord ;
  chance 25 % + 60 % × avidité − 30 % × honneur, +20 % avec une organisation alliée dans ses pays,
  moitié moins si tu l'as déclarée rivale (5 à 90 %) ; ratée, l'argent est perdu et l'opération
  frappe un quart plus fort ; impossible en guerre ;
- **se mettre au vert** : les affaires visées ferment jusqu'à six heures après l'opération, qui
  ne trouve rien.

**Les tiennes.** Un État (État officiel ou faction militaire) qui tient des pays dans la région
d'une organisation peut y mener une **opération de police** : 40 000 $ propres, une par semaine
et par organisation ; chance 30 % + 10 % par pays tenu (3 au plus) + 20 % × général + 10 % pour
l'État officiel − 25 % × agressivité (+10 % affaiblie), de 10 à 90 %. S'entendre avec elle puis
la frapper, c'est la trahir (hostilité +25 ou +40 selon sa rancune). Réussie : affaiblie 14 jours,
sa guerre s'arrête, 20 000 à 50 000 $ de biens saisis à la banque, et deux semaines durant les
nations apprécient (−3 × (0,5 + honneur) d'humeur). Ratée : hostilité +20, et une fois sur deux
elle ferme une de tes affaires de la région 12 h.

### Rivalités qui coûtent, alliances qui rapportent

- Une organisation **hostile** (50 et plus, neutre, avec tes affaires dans sa région) se sert,
  chaque jour avec une chance de (hostilité − 50) % : 15 % du plus gros stock de produits ou de
  caisses, ou 5 % de l'argent sale (20 000 $ au plus).
- Une organisation **alliée** prévient des opérations dans sa région (24 h au lieu de 12), aide
  à les acheter (+20 %), évite les coups de filet et paie mieux ses contrats.
- Une nation **alliée** ne lance jamais d'opération contre toi ; un accord en divise la chance par
  deux ; une rivale ou une guerre la multiplie par 1,5 et une rivale se laisse moins acheter.

### Les contrats

Chaque jour, une organisation qui n'est pas en guerre avec toi peut proposer un contrat (22 %,
+18 % avec un accord, −12 % au-delà de 50 d'hostilité ; un à la fois par organisation, trois
propositions au plus) : livrer 32 à 128 unités d'un produit, ou 4 à 16 caisses, selon sa
spécialité (Docks : caisses ou synthèse ; Condor : cocaïne ; Valcorte : synthèse ou cocaïne ;
Caravane : cannabis ; Lotus : caisses ou héroïne ; Récifs : n'importe quel produit).

| Étape | Délai | Effet |
|---|---|---|
| Proposé | 2 jours pour accepter | refuser ne coûte rien |
| En cours | 3 jours pour livrer | « Livrer » prend d'abord ce que tu portes (colis, sachets, caisses de ce produit, jamais plus que ce qui manque), puis les stocks |
| Rempli | — | prix de gros × 1,35 (× 1,55 alliée) en argent sale, hostilité −8 |
| Manqué | — | hostilité +12 |

Les offres sont tirées chaque jour, mais les délais se vérifient **à chaque heure** : une offre
expire et un contrat est manqué dans l'heure qui suit son échéance, et on ne peut plus accepter
une offre ni livrer passé le délai.

### Les fournisseurs, quand l'argent sale manque

Les achats aux fournisseurs (pièces d'armes faute de fer, matière première des laboratoires,
héroïne des Récifs, caisses du Lotus) se paient en argent sale d'abord. Une nation aux lois
souples ne gagne parfois plus d'argent sale (casinos et réseaux légaux, blanchiment qui vide le
solde) : sans recours, ses ateliers et ses laboratoires s'arrêteraient pour de bon, faute de quoi
payer les pièces qui relanceraient leurs ventes. La **banque nationale** prend donc le relais,
**25 % plus cher** (il faut maquiller le paiement), sans jamais passer à découvert ; la carte
« Achats aux fournisseurs » montre la part payée par la banque, comptée dans les frais. Pour
que cela reste un recours, le blanchiment laisse de côté, chaque heure, l'argent sale que les
fournisseurs viennent de demander : il servira l'heure suivante au lieu d'être blanchi (avec
commission) puis racheté plus cher.

### Les notifications

Chaque événement passe par le journal des entreprises, le chat et une notification : contrôle,
descente, coup de filet, gérant arrêté, opération annoncée, opération menée (ou qui ne trouve
rien), vol, racket, contrat proposé, contrat manqué. Les gestes (acheter, se mettre au vert,
accepter, livrer, opération de l'État, loi votée, caution) répondent dans le chat et s'inscrivent
au journal.

### L'interface

- **Lois** (`faction_laws`, `/f lois`, carte « Lois » du tableau de bord) : tes sept lois (clic
  gauche assouplir, clic droit durcir), celles des douze nations et la loi commune, ce que
  changent les lois ; la pastille dit la loi en couleur (légale en vert, tolérée en jaune,
  interdite en rouge).
- **Tableau de bord** : une section **Menaces** (pour chaque opération : l'acheter, se mettre au
  vert) en tête, une section **Contrats** (accepter, refuser, livrer) juste sous les chiffres,
  avant la liste des entreprises.
- **Une organisation** : ses contrats, le geste **Opération de police**.
- **Une nation** (Diplomatie) : ses lois et le zèle de sa police, ce que tes lois font à son humeur.
- **Le catalogue** : la loi du pays où tu te tiens sur chaque affaire illégale, le risque estimé
  en tient compte.
- **La fiche d'une entreprise** : la loi et la police dans le détail des facteurs.
- **Organisation** : un cadre en prison (pastille PRISON) et sa caution.

### Données

`Justice`, dans `Holdings` (champ `justice`, absent des anciennes sauvegardes) : les lois votées
et leur date, les opérations (annoncées, achetées, esquivées, menées) et les contrats (proposés,
en cours, remplis, manqués, expirés), les douze derniers de chaque, la fin de l'effet de ta
dernière opération contre le crime. `Standing` garde la date de ta dernière opération contre
chaque organisation. Rien de nouveau dans `Organisation` : la prison est dans le poste du cadre.

## Lot 24e — la farmland (fait, 2026-11-23)

D'après le wiki de Paladium : une carte construite et indestructible, avec un lac, une forêt,
un coin du Nether et un coin de l'End ; PvP inactif, PvE actif ; on peut y mourir mais la faim
ne baisse pas ; les commandes de faction n'y marchent pas ; n'y apparaissent que les créatures
du Chasseur ; les animaux y vivent dix minutes s'ils ne sont pas attaqués. Le plan, les
bâtiments et les textures sont ceux de DoHy (rien n'est repris de la carte du serveur).

### La carte

Une dimension à part, `dohy:farmland` (générateur plat vide ; un jour sans fin, le temps y est
arrêté en plein jour, et `monsters_burn` à faux : les morts-vivants n'y brûlent pas au soleil —
avec le cycle de l'overworld, sa chronologie du jour les faisait brûler). `FarmlandMap` dessine
le sol colonne par colonne, de façon déterministe ; `FarmlandDecor` pose ce qui s'élève.

| Coin | Où | Ce qu'on y voit |
|---|---|---|
| Le camp | au centre, 13 blocs | parvis d'andésite, lanternes, bancs, la borne RETOUR, des panneaux flottants vers chaque coin |
| La forêt | nord-ouest | chênes, bouleaux, bosquets de chênes noirs, podzol, mousse, litière |
| La prairie | nord-est | herbes, fleurs, un enclos ; le **hameau** (trois maisons, un puits, du foin) ; les **champignons** (mycélium, trois champignons géants) |
| Les collines | est | trois sommets de roche, épicéas ; la **grotte** : un tunnel dans le flanc ouest, une salle sous le sommet (toiles, lanternes) |
| La jungle | sud-est | bambous, arbres de la jungle et leurs lianes, fougères, melons |
| Le lac | sud-ouest | jusqu'à 8 blocs de fond, varech et herbes, nénuphars, un îlot et son chêne ; la **plage** de sable et ses cannes à sucre |
| Le marais | ouest, autour du lac | boue, flaques, nénuphars, chênes à lianes, orchidées |
| Le coin du Nether | angle sud-ouest | netherrack, nylium carmin et biscornu, sable des âmes, champignons géants, piliers de basalte et pierre lumineuse, bassins de lave, une ruine de forteresse et son carré de verrues |
| Le coin de l'End | angle sud-est | plateau de pierre de l'End, cinq piliers d'obsidienne, plantes de chorus fanées, une ruine de purpur et sa tête de dragon |
| Les falaises | tout autour (92 à 104 blocs) | roche qui monte de 24 blocs, une couronne de barrières au sommet ; au-delà, le vide |

Des chemins de terre (de briques de pierre noire au Nether, de briques de l'End à l'End) mènent
du camp à chaque coin. Les biomes sont peints coin par coin (forêt, prairie, champs de
champignons, collines venteuses, jungle de bambous, rivière, plage, marais, forêt carmin, End) :
couleurs de l'herbe et de l'eau, brouillard rouge du Nether, ciel de l'End.

La carte se construit à la première visite : 8 000 blocs par tick, chunk par chunk depuis le
camp, puis les formes (barrières, vitres, chorus), les panneaux et les biomes ; les joueurs
attendent quelques secondes et partent dès qu'elle est prête. Sa version est gardée sur la
dimension (`farmland_built`) ; la changer la fait vider et redessiner.

### Les créatures

`FarmlandSpawner` : toutes les deux secondes, près de chaque joueur, jusqu'à six créatures
arrivent à 14-72 blocs (jamais à moins de 10 d'un joueur). Chacune est tirée parmi les réserves
à sa portée — un coin dont une colonne est à 14-72 blocs de lui, la grotte à moins de 96 —,
d'autant plus qu'il leur en manque. Plafonds pour toute la carte, 200 créatures au plus :

| Réserve | Coin | Plafond | Espèces (poids) |
|---|---|---|---|
| foret | forêt | 28 | zombie 30, squelette 25, araignée 20, creeper 15, sorcière 6 |
| foret_betes | forêt | 10 | loup 3, lapin 7 |
| prairie | prairie | 32 | vache 10, mouton 10, poule 8, cochon 8, lapin 3 |
| prairie_chevaux | prairie | 3 | cheval 2, âne 1 |
| hameau | hameau | 4 | villageois |
| champignons | champignons | 4 | champimeuh |
| collines | collines | 4 | chèvre |
| grotte | salle et tunnel | 10 | araignée venimeuse |
| grotte_chauves_souris | salle et tunnel | 5 | chauve-souris |
| grotte_soufre | salle et tunnel | 3 | cube de soufre |
| jungle | jungle | 5 | panda 3, perroquet 4 |
| jungle_elephants | jungle | 5 | éléphant |
| lac | eau profonde | 3 | dauphin |
| lac_gardiens | eau profonde | 6 | gardien |
| plage | plage | 4 | tortue |
| marais | marais | 12 | slime 1, sorcière 2 |
| nether | coin du Nether | 24 | squelette wither 6, blaze 5, cube de magma 5, piglin zombifié 4 |
| nether_brutes | coin du Nether | 2 | brute piglin (elle ne se change pas en piglin zombifié) |
| nether_ciel | au-dessus du Nether | 4 | ghast |
| end | coin de l'End | 12 | enderman |
| end_shulkers | coin de l'End | 4 | shulker |
| monture_prairie, monture_collines, monture_foret | prairie, collines, forêt | 1 chacune | Dancarok, Ravirok, Tedarok |

**Plus de créatures du métier (2026-11-25).** Celles qui rapportent de l'XP de Chasseur ou
d'Alchimiste passent d'environ 53 à 145 sur la carte : plafonds doublés ou plus, et sept espèces
du barème qui manquaient (cochon, niveau 15 ; cube de soufre, 50 ; chauve-souris et gardien, 60 ;
blaze, shulker et brute piglin, 80). Les autres (loups, chevaux, ânes, villageois, champimeuh,
chèvres, pandas, perroquets, dauphins, tortues, slimes, piglins zombifiés, montures) gardent
leurs nombres. Avant, chaque essai tirait une réserve sur toute la carte, et ceux qui visaient
un coin hors de portée du joueur (souvent vide : les monstres disparaissent à 128 blocs de lui)
se perdaient. Mesuré en CI, même scénario avant et après — après quatre minutes de remplissage,
un chasseur tue pendant une minute, toutes les deux secondes, tout ce qui rapporte à moins de
72 blocs : forêt 63 → 236 créatures, prairie 75 → 272, Nether 85 → 331 (dont 126 cubes de
magma, qui se divisent) ; au départ, autour de lui, 30 → 84, 24 → 93 et 19 → 70. Le tick moyen
du serveur intégré reste entre 12 et 17 ms.

En paisible, seulement les animaux. Ces créatures naissent « naturelles » : le Chasseur en tire
toute son XP. Les animaux (et les villageois) qu'aucun joueur n'a frappés, nourris, apprivoisés,
pris en laisse ou nommés s'en vont au bout de dix minutes ; les monstres disparaissent comme
ailleurs, loin des joueurs. Ce qui quitte la carte est retiré. Le jeu, lui, n'y fait rien
apparaître (créatures des biomes peints, patrouilles) et la foudre n'y tombe pas.

### Les règles

- Rien ne se casse ni ne se pose (le mode créatif excepté) ; ni seaux, ni briquet, ni poudre
  d'os, ni hache, houe ou pelle sur les blocs ; les explosions et les créatures (endermen,
  moutons) n'abîment rien.
- Pas de PvP ; une créature peut tuer, et l'on réapparaît au spawn.
- La faim et la saturation sont gardées telles qu'à l'arrivée (manger les remonte).
- `/f`, `/faction`, `/nation` ne marchent pas.
- Qui tombe ou passe les falaises revient au camp.

### Entrer, sortir

- La borne **DONJONS** du spawn : carte **Farmland** → la page de la farmland (ses coins, ce qui
  y apparaît et combien, ses règles, le départ).
- `/farmland`, au grade Héros (comme sur Paladium), depuis l'overworld, le Nether, l'End, le
  spawn, la Mine ou Arrakis, après les trois secondes des téléportations de grade.
- Sortie : la borne **RETOUR** du camp, ou `/spawn` ; la borne RETOUR du spawn ramène ensuite là
  où l'on était avant la farmland (elle ne devient pas une navette vers la farmland). Les
  téléportations de grade (`/home`, `/tpa`) partent aussi de la farmland ; on n'y pose pas de
  home.

### Données

`farmland_built` (la version de la carte) sur la dimension ; sur les créatures, les marques
`dohy_farmland`, `dohy_farmland_<réserve>`, `dohy_farmland_hit` et la date de naissance des
animaux. Rien sur les joueurs.

## Lot 27 — le casino et la loterie (fait, 2026-11-26)

Demandé le 2026-11-26 (point 13 de la liste des manques). Règles : NationsGlory — l'« Entreprise
de casino » (machine aléatoire, panneaux `[Casino]` et `[Casino2]`, ticket, gain, taux de gain,
somme jouée, somme distribuée, taux de redistribution) et la loterie du spawn (`/loto`, tickets,
candidats, date du tirage, cagnotte). Aucun de ces blocs n'existe dans un jar à disposition :
dessins propres au mod (`tools/casino_assets.py`). Le **casino clandestin** des entreprises
(lot 24b) ne change pas : c'est une affaire abstraite qui rapporte de l'argent sale ; le casino
d'ici est un vrai bâtiment de redstone.

### Les blocs

| Bloc | Rôle | Recette |
|---|---|---|
| Machine aléatoire | le signal entre par l'arrière, sort par la flèche du dessus avec une chance réglée de 1 à 99 % (50 % neuve) ; un tirage à chaque front montant, la sortie suit l'entrée si le tirage est réussi | torche de redstone, comparateur, 2 lingots d'or, 3 pierres lisses |
| Dé de casino | un clic droit ou un front de redstone le lance ; il roule une demi-seconde, s'arrête sur une face de 1 à 6 (tirée sur les six), qu'un comparateur lit | 4 quartz, 4 colorants rouges, 1 bloc d'os |
| Monnayeur | payer son panneau `[Casino]` fait partir une impulsion de 10 ticks sur ses six faces | 5 lingots d'or, entonnoir, 2 lingots de fer, redstone |
| Caisse des gains | quand elle s'allume, son panneau `[Casino2]` paie la dernière mise de son jeu, faite dans les 5 s | 4 lingots d'or, distributeur, coffre, 2 lingots de fer, redstone |

Les quatre blocs sont à qui les pose et ne conduisent pas le courant (la machine ne laisse jamais
filer par son corps un signal refusé). Le maître règle la machine d'un clic droit ; les autres y
lisent sa chance (une machine de casino doit être honnête).

### Les panneaux

Un panneau ordinaire, écrit comme sur NationsGlory : `[Casino]` sur un monnayeur — le nom du
casino, le prix du ticket (`1000`, `1 000`, `2k`, `1,5M` ; de 1 $ à 10 millions), le nom du jeu ;
`[Casino2]` sur une caisse — le nom du casino, la somme gagnée, le nom du jeu (le même). Un clic
d'un joueur sur `[Casino]` lui prend le ticket et lance le jeu ; le clic du maître, debout, ouvre
le jeu aux clients et lance une partie d'essai sans argent ; accroupi, il réécrit le panneau.

### Les clients (« joueurs fictifs selon les lois »)

En solo, personne ne vient jouer : des joueurs fictifs le font. Chaque jeu ouvert en reçoit
environ **12 par heure**, fois **1,5** si le jeu est légal dans le pays du monnayeur, **1** s'il
est toléré, **0,4** s'il est interdit (la loi « Jeux d'argent » du lot 24d, la tienne chez toi) ;
fois l'attrait du jeu, selon son taux de redistribution (80 % et plus : tous ; 40 % : un sur dix)
et selon le prix du ticket (1 000 $ est la norme, entre ×0,25 et ×1,5). **60 parties par heure au
plus** par casino.

- **Près de toi** (monnayeur chargé), le client joue vraiment : il paie, l'impulsion part, et c'est
  ton circuit qui décide s'il gagne.
- **Loin**, sa partie suit les chiffres du jeu (il en faut dix pour les connaître).
- **La recette** : le ticket entre au coffre du casino, moins 20 % de taxes si le jeu est légal ou
  des pots-de-vin (÷1,15) s'il est toléré ; les gains en sortent. Coffre vide : le gagnant n'est
  pas payé (« non payé » dans les chiffres), et le jeu rend moins.
- **Interdit** : chaque heure, 6 % de risque d'une descente de police qui saisit la moitié du
  coffre.

`/casino` (ou un clic sur son monnayeur ou sa caisse) : le coffre (retirer, remplir), les jeux
avec la somme jouée, la somme distribuée, les non-payés, le taux de redistribution, la loi et les
clients par heure. Essai d'opérateur : `/casino clients` fait venir tout de suite un client à
chaque jeu.

### La loterie du spawn

- **Où** : chez l'hôtesse du spawn (section « LA LOTERIE » de son écran) ou par `/loto`.
- **Tickets** : 5 000 $, cent par tirage au plus ; 80 % de chaque ticket vont à la **cagnotte**,
  qui part de 50 000 $.
- **Joueurs fictifs** : chaque heure, à peu près une fois sur deux, un candidat de plus prend un ou
  deux tickets.
- **Tirage** : chaque **dimanche à 20 h** (heure de `RealClock`), un ticket au hasard parmi tous
  gagne la cagnotte. Le gagnant absent est payé à sa connexion ; sans aucun ticket, la cagnotte est
  reportée. L'écran montre la cagnotte, le tirage, tes tickets et ta chance, et les cinq derniers
  tirages. Opérateur : `/loto tirer` tire tout de suite.

### Code

`casino/` : `DoHyCasino` (registres), `CasinoBlock`, `CasinoBlockEntity`, `RandomMachineBlock`,
`DiceBlock`, `CoinSlotBlock`, `PayoutBoxBlock`, `CasinoSigns` (lecture des panneaux, clics),
`CasinoBook` (coffres et jeux, sur l'overworld), `Casinos` (mises, gains, clients, police,
`/casino`), `CasinoMenus` (livre du casino, réglage de la machine), `LotteryData`, `Lottery`
(ventes fictives, tirage, `/loto`), `LotteryMenu` ; la carte de l'hôtesse dans `SpawnDaily`.

### Écarts

- Sur NationsGlory, les clients sont des joueurs et le casino est une entreprise à plusieurs ;
  ici, des clients fictifs et un casino par joueur.
- Le panneau `[Casino]` lance le circuit par un monnayeur et `[Casino2]` paie par une caisse : un
  panneau ne peut pas porter de courant lui-même.
- Le dé, les heures du tirage, le prix du ticket et la part de la cagnotte sont des choix du mod.

## Lots suivants

Les arbres de technologie NTM (lots 23b à 23i), prévus après ce chapitre.
