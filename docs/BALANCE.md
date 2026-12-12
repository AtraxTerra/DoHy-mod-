# DoHy — Équilibrage

Ce fichier contient **tous les chiffres**. Il change souvent ; `DESIGN.md` change rarement.
Tous les prix sont **générés**, jamais écrits à la main : `data/rates.csv` → `tools/gen_prices.py` → `data/prices.csv` + `data/generated/prices.json`.

---

## 1. Le modèle de prix

```
base_price = ( TARGET_RATE[tier] / rate_per_hour ) × MONEY_MULTIPLIER
```

- `rate_per_hour` = combien d'exemplaires un joueur solo compétent obtient en une heure, au stade où l'item apparaît (colonne de `rates.csv`, c'est la seule donnée réellement subjective)
- `TARGET_RATE[tier]` = revenu horaire visé pour ce tier
- Prix arrondis à 2 chiffres significatifs : `750` est plus lisible que `748`

**Conséquence voulue :** deux items du même tier rapportent le même $/h. Le bambou à 6 000/h et la pomme à 150/h rapportent autant à l'heure — ce qui départage, c'est l'effort d'installation, pas une prime arbitraire.

### Tiers

| Tier | Cible $/h | S₀ | Plancher | Contenu |
|---|---|---|---|---|
| `FOOD` | 12 000 | 2 000 | 15 % | viandes, poissons bruts |
| `FARM` | 18 000 | 2 000 | 15 % | tout l'automatisable, métaux renouvelables |
| `MOB` | 25 000 | 256 | 20 % | drops de mobs |
| `FOUND` | 40 000 | 64 | 35 % | non renouvelable |
| `RARE` | 60 000 | 8 | 50 % | élytres, œuf du dragon, nether star, totems |

**Pourquoi FOUND rapporte plus que FARM :** une ferme se construit une fois et produit indéfiniment ; un minerai trouvé ne revient jamais. Si le non-renouvelable ne payait pas mieux à l'heure, personne n'explorerait.

**Pourquoi S₀ chute avec le tier :** vendre 64 diamants doit déjà faire baisser le prix, alors que 2 000 blés c'est une récolte normale.

### Plafonds villageois

Un villageois qui vend un item contre `N` émeraudes impose un plafond : au-delà de `N × prix_émeraude`, le circuit *hall de troc → émeraudes → achat → revente* devient un revenu infini. Avec l'émeraude à 2 $, le générateur appliqué donne :

| Item | Prix du modèle | Plafonné à | Troc (et ce qu'il donne) |
|---|---|---|---|
| pomme | 120 | **1** | fermier : 1 ém. → 4 |
| perle de l'ender | 83 | **10** | clerc : 5 ém. → 1 |
| dripstone (bloc) | 60 | **1** | maçon : 1 ém. → 4 |
| cuir | 60 | **4** | tanneur : armure de cheval en cuir, 6 ém., broyée par Create → 3 cuirs en moyenne (sa selle, 6 ém., en donne 2,5 à la meule) |
| poudre de glowstone | 42 | **2** | clerc : 4 ém. → 1 glowstone, cassée à Fortune ou broyée par Create → 4 poudres au plus |
| terracotta | 33 | **2** | maçon : 4 dripstone pour 1 ém. → 4 argiles à la meule de Create → 1 bloc d'argile cuit |
| morue | 30 | **6** | pêcheur : seau de morue, 3 ém. |
| argile (boule) | 30 | **1** | maçon : 4 dripstone pour 1 ém., à la meule de Create |
| ficelle | 28 | **1** | berger : 1 laine pour 1 ém., broyée par Create → 2,5 ficelles en moyenne |
| redstone | 28 | **1** | clerc : 1 ém. → 2 |
| flèche | 17 | **1** | archer : 1 ém. → 16 |
| laine blanche | 15 | **2** | berger : 1 ém. → 1 (ses laines teintes aussi, lavées par Create) |
| charbon de bois | 15 | **2** | pêcheur : feu de camp, 2 ém., cassé → 2 charbons de bois |
| lapis | 15 | **2** | clerc : 1 ém. → 1 |

**Audit du 2026-11-23** sur les 388 trocs de 26.2 (les données du jeu, plus de table recopiée à la
main) et les recettes de Create 6.0.9 (Create Fly) : chaque vente d'un villageois, et ce que l'objet
acheté donne une fois cassé, fondu ou passé dans une machine de Create. La table d'avant se
trompait : la redstone se vend 2 pour une émeraude, le clerc vend la glowstone (le bloc) et non sa
poudre, le maçon ne vend ni quartz ni terracotta nature. Le **quartz** sort donc des plafonds et
retrouve son prix (20 $) ; la **terracotta** y reste, par la chaîne du dripstone. Sans objet : les
briques, le papier, le verre, la cloche (pas vendables au shop), le fer (une armure ou un outil de
fer fondu donne une pépite, déjà plafonnée par `CRAFT_CAPS`). Le marchand ambulant n'entre pas en
compte : il passe rarement, ses stocks sont limités, il ne se met pas en hall.

**Choix du joueur** (2026-11-23) : plafonner plutôt que retirer les trocs fautifs par datapack. Les
prix de la pomme, du cuir, de la ficelle et de l'argile s'effondrent ; c'était l'autre voie, et le
joueur l'a écartée. **Non vérifié** : le broyeur de NTM NEXT (des armures ou des outils de
villageois broyés en poudres de leur matière) — à voir en jeu.

### Blocs de masse

Vingt blocs que les outils de zone et la corne du Dancarok cassent par dizaines ou par centaines
(liste dans `DESIGN.md` § 3.3) gardent leur prix de base mais un **plancher de 5 %** (colonne
`floor` de `rates.csv`), sans bonus de collection ni de prestige. À la corne, 100 000 blocs
de granite par heure rapportaient 940 k au plancher de 35 % ; à 5 %, 135 k. C'est une borne
haute : les poches de granite s'épuisent et la pierre autour ne vaut que 0,15. Le joueur qui mine
à la main, lui, ne vend jamais assez d'un même bloc pour descendre si bas.

| Bloc | Prix | Plancher avant | Plancher après |
|---|---|---|---|
| granite, diorite, andésite, sable | 27 | 9,45 | 1,35 |
| tuf | 33 | 11,55 | 1,65 |
| ardoise, netherrack, end stone | 13 | 4,55 | 0,65 |
| cobblestone, pierre | 3 | 0,45 | 0,15 |

La colonne `buy_markup` est l'autre correction par item : `0` retire l'achat (les bûches de
PalaMod), une valeur supérieure à 4 le renchérit. En dessous de 4, le générateur refuse.

Désactivable : `python3 tools/gen_prices.py --no-villager-caps`. À ne faire que si la partie se joue **sans hall de troc** — sinon l'économie est cassée en une après-midi.

### Levier unique

`MONEY_MULTIPLIER` dans `gen_prices.py` (ou `--multiplier`). Économie trop généreuse → `0.6` et on régénère. Un seul chiffre, toute la cohérence conservée.

```bash
python3 tools/gen_prices.py --multiplier 0.6
```

### Prix constatés (multiplicateur 1.0)

| Item | Taux/h | Prix |
|---|---|---|
| bambou | 6 000 | 3 |
| blé | 1 200 | 15 |
| lingot de fer | 1 200 | 15 |
| poudre à canon | 600 | 42 |
| perle de l'ender | 300 | 83 |
| émeraude | 12 000 | 2 |
| diamant | 40 | 1 000 |
| débris antique | 8 | 5 000 |
| nether star | 4 | 15 000 |
| élytre | 2 | 30 000 |
| œuf du dragon | 1 | 60 000 |

---

## 2. Courbe des métiers

`xp(lvl) = 100 × lvl^1.6` · `money(lvl) = 750 × lvl^1.4` · **100 niveaux**

### Pourquoi la courbe a changé en passant de 50 à 100 niveaux

Garder `lvl^1.8` aurait donné **961 h pour un seul métier** à 15 k XP/h, contre
140 h pour le niveau 50 — soit trois fois la saison entière pour un huitième du
contenu. Les exposants descendent donc : l'XP de 1,8 à 1,6, l'argent de 1,5 à 1,4.

Le niveau 50 devient un **jalon de milieu de partie** (69 h au lieu de 140) et le
100 l'**horizon longue durée** (412 h). C'est la bonne forme : 100 niveaux doivent
être une progression plus fine, pas le même mur vingt fois plus haut.

| Niveau | XP du niveau | XP cumulé | Money du niveau | Money cumulé | Heures (à 15 k XP/h) |
|---|---|---|---|---|---|
| 5 | 1 313 | 3 215 | 7 139 | 18 583 | 0,2 |
| 10 | 3 981 | 17 353 | 18 839 | 88 111 | 1,2 |
| 15 | 7 616 | 47 814 | 33 234 | 224 566 | 3,2 |
| 25 | 17 247 | 174 545 | 67 948 | 742 060 | 11,6 |
| 35 | 29 547 | 412 627 | 108 832 | 1 641 887 | 27,5 |
| 50 | 52 282 | 1 031 699 | 179 316 | 3 825 801 | 68,8 |
| 65 | 79 554 | 2 028 785 | 258 905 | 7 141 893 | 135,3 |
| 75 | 100 023 | 2 935 452 | 316 335 | 10 044 097 | 195,7 |
| 90 | 133 902 | 4 702 225 | 408 320 | 15 516 666 | 313,5 |
| 100 | 158 489 | 6 175 195 | 473 218 | 19 954 551 | 411,7 |

Lecture pour le rythme de jeu visé :

- **Niveau 10 en ~1 h** → la première soirée donne déjà 2 primes de palier
- **Niveau 25 en ~12 h** → première semaine
- **Niveau 50 en ~69 h** → premier mois, et il reste la moitié de l'échelle
- **Niveau 100 en ~412 h** → ~21 semaines de jeu *entièrement consacrées à ce métier*. En pratique le temps se répartit, donc un favori se maxe sur une saison ou deux et les autres suivent.
- **Un métier maxé rapporte 20 M cumulés par ses niveaux, 28 M avec ses primes.** Les 4 métiers réunis ≈ **113 M**, à comparer aux 500 M de l'autosell : les métiers restent un bonus, jamais la source de revenu. C'est le principe 2 de `DESIGN.md`. Les 8 skills d'avant le remplacement (2026-11-08) en donnaient 160 M ; la courbe par niveau n'a pas bougé, il y a seulement moins de progressions.
- **Les objets de Paladium s'y ajoutent** (`jobs.json`) : 1 050 lingots de paladium et autant de trixium par métier maxé, plus une pioche, une épée et une armure en paladium enchantées. Aux prix du chapitre économique, environ 76 k de paladium et 840 k de trixium par métier : l'argent des niveaux reste la part principale.

Levier unique : `xp_base` dans `data/job_progression.json`. Le passer à 75 réduit tout de 25 %.

### Les sources : le barème de Paladium Bedrock (2026-11-15)

Depuis le 2026-11-15, les sources du Mineur, du Fermier et du Chasseur sont celles du calculateur
de PalaTracker pour Paladium Bedrock, **une XP de Bedrock pour une XP de DoHy**, aux niveaux de
Bedrock fois 5 (détail : `PALAMOD.md`, « Les métiers sur le barème de Paladium Bedrock » ; données :
`tools/bedrock_jobs.py`). La courbe ne change pas. Ce rapport est celui qui égalise le niveau 50
(1 031 699 XP ici, 1 061 305 pour le 10 de Bedrock) : avant, un palier demande jusqu'à deux fois
plus d'XP que sur Bedrock (le 25 : 174 545 contre 87 023), après, de moins en moins (le 100 :
6,2 M contre 35,8 M pour le 20). Les « 15 k XP/h » du tableau restent la référence de rythme ;
le rythme réel dépend maintenant du geste — la pierre ne rapporte plus rien, la fonte des lingots
de PalaMod beaucoup (150 XP le lingot de paladium dès le 40), les animaux et les monstres davantage
qu'avant. Garde-fous : un quarantième pour une créature de spawner, rien pour un petit.

### Primes de palier

Les perks ont été remplacés par de l'argent le 2026-11-11. Tous les 5 niveaux, le palier verse
une **prime de deux fois l'argent du niveau**, en plus de cet argent, arrondie à deux chiffres
significatifs (`prime_factor` et `prime_every_n_levels` dans `job_progression.json`).

| Niveau | Argent du niveau | Prime | Primes cumulées |
|---|---|---|---|
| 5 | 7 139 | 14 000 | 14 000 |
| 10 | 18 839 | 38 000 | 52 000 |
| 15 | 33 234 | 66 000 | 118 000 |
| 25 | 67 948 | 140 000 | 357 000 |
| 35 | 108 832 | 220 000 | 757 000 |
| 50 | 179 316 | 360 000 | 1 687 000 |
| 65 | 258 905 | 520 000 | 3 077 000 |
| 75 | 316 335 | 630 000 | 4 277 000 |
| 90 | 408 320 | 820 000 | 6 537 000 |
| 100 | 473 218 | 950 000 | 8 367 000 |

**8,4 M par métier maxé, 33 M pour les quatre.** Ce qui disparaît avec les perks : vitesse de
minage, portée, points de vie, armure et dégâts, chances de double drop sur les minerais et les
cultures (jusqu'à 35 %), récolte accrue, butin double, bonus d'XP de métier (jusqu'à +25 %). Le
musée garde sa propre chance de double drop, l'amélioration *Apprentissage* et les amulettes
leur bonus d'XP.

**Rattrapage** : un joueur qui avait déjà franchi des paliers reçoit leurs primes à sa première
connexion, en une fois. Le dernier palier payé est noté par métier, si bien qu'une prime ne se
paie jamais deux fois, même si la courbe est rééquilibrée.

### Renaissance (2026-11-20)

Au niveau 100, un métier peut renaître : retour au niveau 0, déblocages gardés, **+10 % d'XP et
d'argent par renaissance**, cumulés, **sans limite**, et les récompenses des niveaux **repayées en
entier** en remontant (choix du joueur). Le palier des primes repart de zéro avec l'XP : la règle
« une prime ne se paie qu'une fois » devient « une fois par tour ».

**Ce que vaut un tour** après *n* renaissances : 28,3 M (20 M d'argent de niveau, 8,4 M de primes)
× (1 + 0,1 *n*), plus les objets de Paladium des paliers (1 050 lingots de paladium et autant de
trixium, l'équipement enchanté). L'XP d'un tour ne change pas (6,2 M), mais le bonus la fait venir
1 + 0,1 *n* fois plus vite. L'argent par heure croît donc comme le **carré** de (1 + 0,1 *n*) :

| Renaissances | Un tour rapporte | Heures par tour à 15 k XP/h | Par heure | Heures par tour à 150 k XP/h | Par heure |
|---|---|---|---|---|---|
| 0 (le premier tour) | 28,3 M | 412 | 69 k | 41 | 688 k |
| 1 | 31,2 M | 374 | 83 k | 37 | 832 k |
| 5 | 42,5 M | 274 | 155 k | 27 | 1,5 M |
| 10 | 56,6 M | 206 | 275 k | 21 | 2,8 M |
| 20 | 85,0 M | 137 | 619 k | 14 | 6,2 M |

À 15 k XP/h (le rythme de référence, § 2), dix renaissances demandent ~3 000 heures : un horizon de
plusieurs saisons, et un métier qui reste un bonus. **Le point à surveiller est le Fermier avec
quatre bots** (§ 6 quinvicies) : ~150 k XP/h de betteraves le mènent au 100 en ~41 heures, soit
~690 k $ par heure de présence dès le premier tour (le revenu de fin de partie du § 3 est de 1 M) ;
dix renaissances en ~300 heures, puis près de 3 M par heure. C'est le choix du joueur (« en entier », « sans limite ») ; si
l'économie s'emballe, les leviers sont, du plus doux au plus fort : `JobRebirth.BONUS` (le bonus par
renaissance), la part de l'argent repayée en remontant (aujourd'hui entière : `JobApi.levelMoney`
et `JobPrimes.amount`), un plafond de renaissances, et pour le seul Fermier la taille des champs des
bots (`BotZone.MAX_SIDE`).

---

## 3. Progression attendue

Hypothèses : **2 h/soir en semaine (10 h), ~10 h le week-end** → **~20 h/semaine**.
Revenu effectif estimé : 25 k/h au début (le prix dynamique et les déplacements mangent la cible théorique), 200 k/h une fois les fermes en place, 1 M/h+ avec autosell et boosters.

| Jalon | Coût | Atteint vers | Heures cumulées |
|---|---|---|---|
| Premier palier de collection | — | soirée 1 | 2 |
| 3 contrats quotidiens + hebdo | — | semaine 1 | 20 |
| **Booster x2** | 2 M | fin semaine 2 | ~40 |
| **Box Saharia** | 1 M | semaine 2 (estimé) | ~30 |
| **Box Paladium** | 5 M | semaine 3-4 | ~70 |
| Banque rentable (dépôt > 10 M) | — | mois 2 | ~110 |
| **Booster x3** | 25 M | mois 2 | ~130 |
| **Box Halloween** | 20 M | mois 2 (estimé) | ~120 |
| **Box Trixium** | 50 M | mois 2-3 (estimé) | ~160 |
| **Box Endium** | 150 M | mois 3 | ~200 |
| **Booster x4** | 300 M | mois 3-4 | ~250 |
| **Autosell** | 500 M | mois 4 | ~300 |

Arc visé : **une saison de 4 mois**, avec un palier franchi chaque semaine et un gros déblocage par mois.

**À surveiller en jeu :**
- Si le x2 tombe avant la fin de la semaine 1 → baisser `MONEY_MULTIPLIER` à 0,6
- Si l'autosell n'est pas atteint au mois 6 → le monter à 1,4
- Si une soirée de semaine ne fait franchir aucun palier → le problème est dans les contrats, pas dans les prix

---

## 4. Sinks

### Banque — barème corrigé

Le barème initial était négligeable : plafond de 50 k par jour de jeu, qui mordait
dès **10 M épargnés**, soit 4 166 $ par soirée de 2 h. L'intention écrite était
qu'une soirée sans grind fasse progresser ; c'était raté d'un facteur 5 à 6.

Barème retenu dans un premier temps : **2 % par jour de temps de jeu, plafonné à 2 M**.

### Passage au temps réel — 2026-11-05

Les cycles sont passés en temps réel (voir `DESIGN.md`, principe 2). Si on garde
2 %/jour en changeant l'unité, le rendement est multiplié par le rapport entre un
jour entier et une journée de jeu — soit **environ 12** au rythme visé (~3 h de jeu
par jour en moyenne, 2 h en semaine et beaucoup le week-end). Attendre serait alors
devenu douze fois plus rentable que jouer : exactement ce que le compteur en temps
de jeu cherchait à empêcher.

Le taux est donc divisé par le même rapport, ce qui laisse le revenu d'une soirée
inchangé et le rend seulement indépendant du moment où on joue :

Barème retenu : **0,25 % par jour réel, plafonné à 250 k**.

| Épargné | Par jour réel | Par semaine | Ancien équivalent par soirée de 2 h |
|---|---|---|---|
| 1 M | 2 500 | 17 500 | 1 667 |
| 10 M | 25 k | 175 k | 16 667 |
| 50 M | 125 k | 875 k | 83 333 |
| 100 M et plus | 250 k (plafond) | 1,75 M | 166 667 |

Les intérêts courent monde fermé : ils sont rattrapés à la connexion, plafonnés à
trente jours d'un coup. Ce plafond n'est pas de l'équilibrage — trente jours
plafonnés font 7,5 M, c'est modeste — mais une protection d'horloge : une date
système changée ou une sauvegarde recopiée d'une machine à l'autre ne doit pas se
traduire en crédit absurde.

Volontairement négligeable en début de partie, comparable à une récolte au milieu,
et largement dépassé par le jeu actif en fin : **une épargne ne doit jamais
remplacer le jeu**.

Tous ces chiffres, ainsi que ceux de la pénalité de mort, vivent dans
`data/economy.json` et se rechargent par `/dohy reload`.

| Sink | Coût | Rôle |
|---|---|---|
| Frais de dépôt banque | 3 % | friction permanente |
| Assurance de mort | 50 k | récurrent, début/milieu |
| Clé commune | 100 k | récurrent |
| Booster x2 | 2 M | premier objectif réel |
| Clé rare | 5 M | milieu de partie |
| Booster x3 | 25 M | milieu |
| Clé légendaire | 150 M | fin |
| Booster x4 | 300 M | pari de week-end |
| Autosell | 500 M | objectif terminal |

Prix d'achat des items : `base_price × 4` (`BUY_MARKUP`). Racheter ce qu'on a vendu coûte 4× — pas de boucle rentable.

---

## 4 bis. Améliorations permanentes — le puits à argent qui ne s'épuise pas

### Le trou qu'elles bouchent

Tous les autres puits à argent sont **consommables ou ponctuels** : un booster se
dépense, une caisse est un pari, une assurance se consomme, et l'autosell à 500 M
est un achat **unique**. Passé ce point — vers le mois 4 — l'argent n'avait plus
de destination : on continuait à en gagner sans que ça change quoi que ce soit.
C'est comme ça que meurt une économie de jeu.

### Le barème

| Branche | Effet | Paliers | Prix |
|---|---|---|---|
| Negoce | −5 / −10 / −15 % à l'achat | 3 | 25 M · 65 M · 170 M |
| Patrimoine protégé | −20 / −40 / −60 % à la mort | 3 | 50 M · 130 M · 340 M |
| Plafond de banque | ×2 / ×4 / ×8 / ×16 | 4 | 80 M · 210 M · 540 M · 1,4 G |
| Carnet de contrats | +1 / +2 contrats par jour | 2 | 120 M · 360 M |
| Apprentissage | +15 / +30 / +50 % d'XP de métier | 3 | 150 M · 390 M · 1,0 G |
| Endurance des boosters | +10 / +25 / +45 min | 3 | 200 M · 520 M · 1,4 G |
| Cadence d'autosell | toutes les 4 / 3 / 2 min | 3 | 300 M · 780 M · 2,0 G |
| Résilience du marché | +3 / +6 / +10 points de plancher | 3 | 400 M · 1,1 G · 3,1 G |

**24 paliers, 14,83 G pour tout monter.** Environ un an de jeu à 15 M/h, deux ans
et demi à 6 M/h. Chaque palier coûte ~2,6× le précédent, et le **premier palier
de chaque branche tient entre 25 M et 400 M** — donc accessible dans les premiers
mois, ce qui est l'essentiel : les premiers paliers font la sensation de jeu, la
queue est l'horizon.

**Une première version chiffrait 328 G** (escalade ×4, cinq paliers sur certaines
branches), soit plus de seize mille heures même à 20 M/h. Les derniers paliers
auraient été du contenu mort — pire que pas de palier.

### Deux garde-fous

- **Résilience du marché est volontairement la plus chère** : c'est la seule
  branche qui atténue le vrai frein de l'économie. Son maximum porte le plancher
  cumulé d'un `FOUND` à 0,85, donc **la borne de 0,75 mord** (`MAX_FLOOR`) — le
  frein survit à tous les achats possibles, par construction.
- **Plafond de banque relève le plafond et jamais le taux.** Relever le taux
  aurait rendu l'attente plus rentable que le jeu, ce que tout le calibrage de la
  banque cherche à éviter.

### Un effet déclaré est un effet branché

`UpgradeApi.EFFECTS` liste les huit effets que le code lit réellement, et le
chargement du datapack **prévient pour tout effet absent de cette liste**. Même
filet que pour les perks de métier, posé pour la même raison : on a découvert 33
perks déclarés et inertes. Une amélioration payée plusieurs milliards doit faire
quelque chose.

Une neuvième branche était prévue — ajouter des rangées au coffre de vente — et a
été **abandonnée parce qu'elle est impossible** : un menu de coffre plafonne à six
rangées et le coffre de vente y est déjà. Elle est devenue Negoce.

---

## 5. Pénalité de mort

```
perte = 0                                     si morts < 3
perte = min( 0.08 × solde_liquide ,
             50 000 + 0.01 × gains_cumules )  sinon
perte = perte × 0.5                           si assurance
```

Valeurs constatées : à 1 M liquide et 3 M de gains cumulés → perte de 80 k, plafond à 80 k. À 500 M liquide et 2 B de gains → perte plafonnée à 20,05 M, soit 4 % du liquide au lieu de 8 %. Le plafond devient la contrainte dominante en fin de partie, ce qui est l'effet voulu : la mort reste une gêne, jamais un abandon.

---

## 6. Prix dynamiques — comportement attendu

```
prix = base × clamp( (S₀/(S₀+vendu))^0.6 , plancher , 1.8 )
```

| Vendu (tier FARM, S₀ = 2 000) | Multiplicateur |
|---|---|
| 0 | 1,00 |
| 500 | 0,87 |
| 2 000 | 0,66 |
| 10 000 | 0,38 |
| 50 000 | 0,19 |
| 120 000 + | 0,15 (plancher) |

Oubli : **−10 % de `vendu` par 20 min de temps réel**, soit retour à ~5 % du pic après 20 h — donc en une nuit, hors ligne comprise (révisé le 2026-11-05).

En temps de jeu, la remontée exigeait d'être en jeu : un prix écrasé le dimanche
restait écrasé une douzaine de soirées, et il fallait grinder sa propre remontée.
En temps réel, se reconnecter le lundi soir retrouve des prix largement refaits.

| Vendu (tier FOUND, S₀ = 64) | Multiplicateur |
|---|---|
| 0 | 1,00 |
| 64 | 0,66 |
| 256 | 0,44 |
| 1 000 | 0,35 (plancher) |

Un stack de diamants vendu d'un coup fait déjà tomber le prix à 66 %. Voulu : ça récompense l'étalement et la diversification.

---

## 6 bis. NTM NEXT — minerais et pièces de machine

Révisé le 2026-11-11. La première version mettait au shop tout ce que NTM range sous sept tags
de forme (brut, gemme, lingot, plaque, poudre, pépite, cristal) : **223 items**, isotopes,
déchets et alliages exotiques compris, et une matière inconnue y prenait le prix d'une matière
courante. Il n'en reste que deux familles, **65 items** :

- **les minerais** : dix matières brutes minées, à la vente, et leurs lingots, à l'achat ;
- **les pièces de machine** : plaques, fils, bobines, tuyaux, boulons, moteurs et circuits,
  à l'achat.

Ni alliage, ni plastique, ni isotope, ni matière exotique : ils se fabriquent. Une matière hors
du catalogue n'a pas de prix du tout. Le rattachement passe par le sous-tag exact
(`c:ingots/thorium` contient `ingot_th232`), plus par un mot-clé dans l'identifiant : l'ancien
système classait `ingot_schraranium` comme de l'uranium.

### Les huit crans du wiki

La rareté vient de la ligne *Difficulty of Production* du wiki du mod
([nucleartech.wiki](https://nucleartech.wiki)). L'achat est multiplié par **5** à chaque cran,
la vente par **2,83** seulement, pour la même raison qu'avant : un achat est un puits à argent
qu'on ne peut pas exploiter, une vente est un revenu.

| Cran | Lingot à l'achat | Matière brute à la vente |
|---|---|---|
| Very Easy | 900 | 35 |
| Easy | 4 500 | 100 |
| Easy-Medium | 22 500 | 283 |
| Medium | 112 500 | 800 |
| Medium-Hard | 562 500 | 2 267 |
| Hard | 2,80 M | 6 400 |
| Very Hard | 14,00 M | 18 000 |
| Extremely Hard | 70,00 M | 51 203 |

Les quatre anciennes raretés tombent exactement sur les crans pairs : commune = Easy, peu
commune = Medium, rare = Hard, très rare = Extremely Hard. Les 70 M du lingot très rare
demandés à l'origine sont conservés. Les crans intermédiaires du wiki s'intercalent entre eux.

### Les minerais

La matière brute **se vend et ne s'achète pas** : achetée puis traitée, elle donnerait plus
d'un lingot, donc un lingot moins cher que celui du shop. Le lingot **s'achète et ne se vend
pas** : vendu, il ferait du rendement des chaînes de traitement un revenu infini.

| Matière | Cote du wiki | Brut, vente | Lingot, achat |
|---|---|---|---|
| plomb | Very Easy | 35 | 900 |
| uranium | Easy | 100 | 4 500 |
| thorium | Easy | 100 | 4 500 |
| tungstène | Easy | 100 | 4 500 |
| béryllium | Easy | 100 | 4 500 |
| titane | *aucune* (Easy retenu) | 100 | 4 500 |
| aluminium | Easy-Medium | 283 | 22 500 |
| cobalt | Easy-Medium | 283 | 22 500 |
| plutonium | Easy-Medium | 283 | 22 500 |
| lithium | Medium | 800 | 112 500 |

Le wiki ne cote pas le titane ; c'est le minerai le plus répandu du mod (veines, amas,
gisements), d'où Easy. Par rapport à l'ancienne grille, thorium, tungstène et béryllium
descendent d'un cran, l'aluminium monte d'un, le plomb descend d'un.

**Le schrabidium n'est plus vendable.** L'ancienne grille vendait sa matière brute 51 203
l'unité au motif qu'il « a un minerai ». Lu dans le source : ce minerai ne se génère pas, il
naît d'une explosion nucléaire sur du minerai d'uranium (`ExplosionNukeGeneric`). Une bombe sur
un filon d'uranium aurait imprimé des millions.

### Ce que rapporte la matière brute

Le lithium, la plus chère des dix, sous le prix dynamique (`FOUND` : S0 = 64, plancher 35 %) :

| Vendu d'un coup | Recette | Par unité | % du prix de base |
|---|---|---|---|
| 16 | 12 001 | 750 | 94 % |
| 64 | 41 034 | 641 | 80 % |
| 256 | 115 916 | 453 | 57 % |
| 1 024 | 331 538 | 324 | 40 % |

Le haut de l'échelle de vente était à 51 203 l'unité ; il est à 800. C'est voulu : les
matières qui valaient ce prix ne se minent pas.

### Les pièces de machine

**45 pièces, en achat seul.** Leur prix est **115 % de ce que coûtent leurs ingrédients, par la
recette la moins chère du mod**, calculé hors du jeu par `tools/gen_ntm_prices.py` à partir des
recettes de NTM NEXT. Une pièce ne coûte donc jamais moins au shop que ce qu'il faut pour la
fabriquer : le détour se paie 15 %.

Ce que coûte un ingrédient :

- un item vanilla : son prix d'achat de `prices.csv` (lingot de fer 60, de cuivre 120, d'or 330) ;
- un métal du shop : son lingot ;
- un alliage ou un plastique, qui ne sont pas au shop : le prix du lingot de son cran, comme
  s'il y était. Compter leur recette ne marcherait pas : la plupart sortent d'une usine chimique
  dont les fluides n'ont pas de prix, et le polymère passerait pour gratuit.

| Matière de référence | Cran | Source |
|---|---|---|
| acier | Easy | wiki |
| cuivre rouge | Easy | *non coté* — cuivre et redstone au haut fourneau, comme l'acier |
| carbone | Easy | *non coté* — du charbon au four |
| acier rapide, niobium | Easy-Medium | wiki |
| silicium | Easy-Medium | *non coté* — du sable au four à arc |
| polymère | Medium | wiki |
| caoutchouc | Medium | *non coté* — il remplace le polymère dans plusieurs recettes |
| desh, tantale, tungstène magnétisé | Medium-Hard | wiki |

Les fluides et l'énergie ne comptent pas, d'où les 15 %. Les recettes de recyclage, à sortie
aléatoire ou derrière une option de NTM désactivée par défaut (mode 528, LBSM, mode cher) sont
ignorées.

| Famille | Pièces et prix |
|---|---|
| plaques | fer 69 · cuivre 140 · or 380 · plomb 1 000 · titane 5 200 · aluminium 26 000 |
| fils fins | cuivre 17 · or 47 · plomb 130 · tungstène 650 · aluminium 3 200 |
| fils denses | cuivre 140 · or 380 |
| bobines | or 450 · or torique 900 · cuivre 5 200 · tungstène 5 200 · cuivre torique 10 000 · tungstène magnétisé 650 000 |
| tuyaux | fer 210 · cuivre 410 · plomb 3 100 · acier 16 000 · aluminium 78 000 · acier rapide 78 000 · caoutchouc 390 000 |
| boulons | plomb 130 · tungstène 650 · acier 650 · acier rapide 3 200 |
| moteurs | moteur 7 900 · moteur en desh 1,6 M |
| circuits | circuit imprimé 110 · tube à vide 760 · afficheur à sept segments 1 800 · condensateur 3 000 · circuit analogique 9 200 · wafer de silicium imprimé 17 000 · micropuce 17 000 · circuit intégré 70 000 · condensateur au tantale 72 000 · carte de condensateurs 220 000 · circuit militaire 550 000 · boîtier d'unité de contrôle 790 000 · unité de contrôle 3,1 M |

Les écarts suivent les ingrédients : une bobine d'or (or vanilla, 330 le lingot) coûte moins
qu'une bobine de cuivre, faite de fil de cuivre rouge, un alliage de NTM au cran Easy. C'est la
règle de toute la grille NTM : ce qui ne demande que du vanilla reste bon marché, ce qui passe
par une machine de NTM se paie au prix de la machine qu'on n'a pas.

**Hors du shop** : le palier bismuth et au-delà (puces bismoïdes et quantiques, horloge atomique,
circuits bismoïde, quantique et cristallin, unités de contrôle avancée et quantique, moteur au
bismuth), contenu de fin de partie. Le fil dense de titane, celui de tungstène et les tuyaux
d'acier n'ont pas de recette dans NTM NEXT.

**À refaire si NTM change ses recettes** :

```bash
python3 -I tools/gen_ntm_prices.py <ntm-next>/neoforge/src/main/resources/data
```

## 6 ter. PalaMod

Vingt-quatre matières premières, au modèle commun (tableau complet et raisons dans
`PALAMOD.md` § 19). Les métaux renouvelables — améthyste 30, titane 45, paladium 72 — sont
`FARM` : crusher, cultures, sève et golems en produisent sans fin, comme les golems de fer
produisent le fer à 15. Ce qui ne sort que de la mine est `FOUND` : paladium vert 500, findium
400, trixium 800, minerais à la pioche soie de 100 à 1 600. La pépite d'endium est `RARE`,
40 000. Les rapports de conversion des machines sont tenus : au crusher, 15 titanes coûtent
16 améthystes et 15 paladiums 32 titanes, donc aucun prix ne rend une conversion gratuite.

## 6 quater. Loot boxes — le butin

Six boxes, celles de PalaMod, chacune avec sa clé, son prix et sa table (`data/crates.json`). Les
trois caisses d'avant — commune, rare, légendaire — sont devenues les boxes d'**améthyste**, de
**paladium** et d'**endium**, sans changer de prix ni de butin ; **Saharia**, **Halloween** et
**Trixium** s'intercalent, chacune avec un thème. Décidé par le joueur le 2026-11-11 (« six
boxes, six butins »).

| Box | Clé | Le thème | Gros lot |
|---|---|---|---|
| Améthyste | 100 k | les matériaux du début : paladium, paladium vert, trixium, findium, panoplie en paladium, pièces NTM | lingot d'endium, enderchest de poche |
| Saharia | 1 M | le pillage : TNT en endium, éponge et à wither, kit du pilleur, obsidiennes piégées, spikes, withers de siège | gemme de wither suprême, 5 lingots d'endium |
| Paladium | 5 M | l'endium en pépites et en outils, la poche du voyageur, les machines NTM avancées | pierre légendaire aléatoire |
| Halloween | 20 M | la chasse et les withers : rituels suprêmes, obsidiennes infusées, améliorations de spawner, pierre légendaire | cinq pierres légendaires |
| Trixium | 50 M | le voyage et l'endium en lingots : enderchests de poche, coffres et seedplanters en endium, pierres légendaires | 24 blocs d'endium |
| Endium | 150 M | panoplies en endium, pierres, usine NTM | gant en endium complet |

Le butin vient de PalaMod et de **NTM NEXT** (lingots par tag, pièces de machine), plus de
l'argent. Les six boxes portent des lots NTM :

| Box | Lots NTM NEXT | Part du tirage |
|---|---|---|
| Améthyste | lingots de plomb, d'uranium et d'aluminium, moteurs, circuits de base et avancés | 24 % |
| Saharia | 22 lingots de plutonium, pièces de machine (carte à condensateurs, circuits, moteurs), 11 lingots de lithium, 5 circuits avancés | 14,5 % |
| Paladium | lingots de lithium, machines avancées, contrôleurs | 26 % |
| Halloween | 3 contrôleurs, 6 moteurs en desh, l'automate (5 et 5), 16 contrôleurs | 14,5 % |
| Trixium | 8 contrôleurs, 16 moteurs en desh, la chaîne de montage (12 et 15), l'atelier (24 et 32) | 14,5 % |
| Endium | 24 contrôleurs, 48 moteurs en desh, l'usine (64 et 64) | 22 % |

### La règle

Chaque box rend **80 à 95 % de son prix en valeur boutique** : le prix d'achat au shop, ou, pour
un objet qui ne s'achète pas, ce que coûtent ses ingrédients au shop. `tools/crate_values.py` le
calcule et sort en erreur hors de la fourchette. En liquide, la box prend bien plus : un objet
se revend au prix de base, le quart du prix boutique, et seule une partie du butin est de l'argent.

| Classe | Chance | Lot moyen | Exemples |
|---|---|---|---|
| Commun | ~68 % | ~0,5 × le prix | 16 blocs de paladium, 12 TNT en endium, 22 lingots de lithium, 17 lingots d'endium |
| Rare | ~24 % | ~1,2 × | outils en paladium vert enchantés, arsenal de siège, trois pierres, les six pierres |
| Épique | ~7 % | ~2,5 × | 2 pépites d'endium, 64 TNT en endium, plastron en endium, 28 blocs d'endium |
| Légendaire | ~1 % | 5 à 14 × (2 × pour l'endium) | lingot d'endium, pierre légendaire aléatoire, gant complet, argent |

| Box | Avec NTM | Sans NTM |
|---|---|---|
| Améthyste (100 k) | 87,8 % | 89,0 % |
| Saharia (1 M) | 89,3 % | 90,3 % |
| Paladium (5 M) | 87,5 % | 88,0 % |
| Halloween (20 M) | 86,0 % | 87,4 % |
| Trixium (50 M) | 88,4 % | 89,5 % |
| Endium (150 M) | 84,5 % | 90,2 % |

### Les pierres légendaires, box par box

La pierre est cotée 20 M. Trois boxes de plus en donnent, ce qui les rend moins rares qu'avant —
mais jamais moins chères qu'au marché, où elles passent deux jours sur cinq entre 14 M et 32 M
(§ 6 decies) :

| Box | Pierres par clé, en moyenne (avec NTM) | Soit, par pierre |
|---|---|---|
| Paladium | 0,006 | ~830 M |
| Halloween | 0,12 | ~170 M |
| Trixium | 0,26 | ~190 M |
| Endium | 0,76 (et le gant : 0,04 de plus) | ~190 M |

### Les cotes fixées à la main

- **Pierre légendaire** : 20 M. Elle ne s'achète pas à la boutique ; c'est quatre clés Paladium,
  et le gros lot de la box Paladium.
- **Gant complet** : six pierres plus sa recette, ~123 M. C'est le lot légendaire de la box
  Endium, en dessous du prix de la clé : sa rareté (0,7 %) et ses effets font sa valeur.
- **Enderchest de poche** 1,5 M et **fabrique à nuage** 400 k : les récompenses du concours Trixium.
- **Enchantement** : 1 500 par niveau. Un outil en paladium enchanté vaut surtout son enchantement.

### Sans NTM NEXT

Une entrée dont un objet n'existe pas (mod absent, tag vide) sort du tirage, et les chances se
répartissent sur le reste. Les lots NTM sont répartis entre les classes pour que le rendement bouge
peu : les deux colonnes du tableau restent dans la fourchette.

## 6 quinquies. Donjons — les jarres

Une jarre brisée donne, une fois sur quatre, **un** tirage de la réserve du donjon (la même que
celle des coffres, bornée par le palier). Une salle en compte de 3 à 6 : en moyenne un tirage de
plus par salle de combat, à comparer aux `2 + palier / 50` tirages du coffre de chaque joueur. La
jarre est au premier qui la casse, pas à chacun : en groupe, le gain par joueur baisse d'autant.
Les récompenses uniques, le butin des boss et les notes ne passent jamais par une jarre.

## 6 sexies. Clicker — le Clic Shop

Le clicker a sa propre monnaie, les ClicCoins, qui ne se convertit pas en argent et ne sort du
clicker que par le Clic Shop. C'est donc lui, et lui seul, qu'il faut borner.

**La règle.** Une offre s'ouvre avec un bâtiment et coûte une part de son prix de base (de 0,2 à
2 fois) : acheter une offre, c'est renoncer à un bâtiment. Elle se paie un tiers de plus à chaque
achat et s'épuise après 1 à 3 achats par rotation.

**Ce que ça donne.** La production ne tourne qu'en jeu. À 1 h 30 par jour et quelques minutes de
clic, un joueur possède 9 bâtiments au jour 30 et 14 au jour 90 (simulation, achats au meilleur
retour) ; à 3 h par jour, 13 et 21. Les offres ouvertes à ces rangs :

| Rang atteint | Offres de la semaine les plus chères (valeur boutique) |
|---|---|
| 5 à 9 | 64 lingots de paladium (18,6 k), 16 diamants (64 k), une clé de Talikus ou de Nimbria (11 k) |
| 11 à 15 | 8 blocs de paladium (20,9 k), 16 lingots de paladium vert (32 k), clé de Vitalys |
| 21 et plus | 3 fragments d'endium (53 k), puis une pépite (160 k), puis un lingot d'endium (1,44 M) au rang 31 |

Huit offres par semaine, deux achats au plus de chacune : quelques centaines de milliers par
semaine au milieu du jeu, soit moins d'une heure de revenu. Le lingot d'endium demande le 31ᵉ
bâtiment (1 550 milliards de ClicCoins), hors de portée d'un joueur qui ne laisse pas tourner le
jeu. **Le Clic Shop est un bonus, pas un revenu** ; s'il devait le devenir, baisser `quantity`
dans `tools/clicker_data.py` suffit.

Le rayon des métiers vend des bouteilles d'XP (1 000 XP chacune) : 1, 3 puis 5 par offre, deux
achats par semaine et par métier tiré — au plus 40 000 XP par semaine, tous métiers confondus.

## 6 septies. Contrôleur de spawners

Les chiffres sont ceux de PalaSpawner, non retouchés. Ce que rend **un** spawner customisé
compté par un contrôleur, à son palier :

| Palier | Âmes | Créatures par vague | Vague | Créatures par heure |
|---|---|---|---|---|
| I | 100 | 2 à 3 | 12 s | 750 |
| II | 150 | 3 à 5 | 15 s | 960 |
| III | 200 | 5 à 7 | 15 s | 1 440 |
| IV | 250 | 6 à 11 | 7 s | 4 370 |

Une structure pleine (27 à 108 spawners) irait de 20 000 à 470 000 créatures par heure, soit
dix à deux cents fois les 2 000 chairs putréfiées par heure du modèle des prix. Trois choses
bornent ce chiffre :

- **les âmes** : une âme, c'est un spawner de donjon cassé au marteau (256 coups par marteau).
  Un spawner de palier I en demande 100, une structure IV pleine 27 000 — la ressource rare est
  là, et elle ne se fabrique pas ;
- **le prix plancher** : les butins de créatures saturent vite (`s0` = 256, plancher 20 %). Dix
  spawners de palier I en automatique, c'est 7 500 chairs par heure vendues 2,40 $ pièce au
  plancher : 18 000 $ par heure, moins qu'une heure d'activité ordinaire (24 000 $) ;
- **les coffres** : cinq inventaires ; pleins, la production s'arrête. Et le contrôleur ne
  travaille que tronçon chargé.

Le mode manuel donne en plus l'XP et l'XP de métier d'une créature tuée, à deux coups par
seconde au plus : 7 200 créatures par heure, clic tenu. C'est mieux qu'une ferme à créatures,
pas d'un autre ordre.

Si un serveur voyait ses prix de butin s'effondrer, les quatre lignes de `SpawnerTier` sont le
seul réglage à toucher.

## 6 octies. Les coffres à poser

Le coffre animé d'une box, posé chez soi, ouvre la même table que la roulette avec la même clé :
il ne change **aucune** espérance de gain (§ 6 quater). Ce qu'on paie est le coffre.

| | Prix |
|---|---|
| Un coffre à poser, n'importe lequel | 25 000 $, une fois |
| Une clé | celui de sa box : 100 k, 1 M, 5 M, 20 M, 50 M, 150 M |

25 000 $, c'est une heure d'activité ordinaire au début du jeu (24 000 $ par heure) et un quart
de clé Améthyste : assez pour être un achat, trop peu pour retarder la première box. Les six ont
le même prix : le coffre est un décor, la clé est le pari. `PalaBoxes.PRICE` est le seul réglage.

## 6 nonies. Clés en butin

Une clé vaut son prix à la boutique, mais ce qu'elle rapporte **en liquide** à qui revend tout
est bien moindre : la box rend ~88 % en valeur boutique et la revente se fait au quart. C'est ce
chiffre qui borne les sources.

| Clé | Prix | En liquide |
|---|---|---|
| Améthyste | 100 k | ~22 k |
| Saharia | 1 M | ~220 k |
| Paladium | 5 M | ~1,1 M |
| Halloween | 20 M | ~4,3 M |
| Trixium | 50 M | ~11 M |
| Endium | 150 M | ~33 M |

Chaque box à thème a sa source, en plus de la boutique et du marché.

**Coffre de la note d'un donjon réussi** (quatre tirages séparés) :

| Note | Clé Améthyste | Clé Paladium (palier 40 et plus) | Clé Trixium (palier 60 et plus) | Clé Endium (palier 80 et plus) |
|---|---|---|---|---|
| D, C | — | — | — | — |
| B | 10 % | — | — | — |
| A | 20 % | 0,5 % | 0,1 % | — |
| S | 35 % | 1,5 % | 0,4 % | 0,25 % |

En liquide, une note S rapporte donc en moyenne ~8 k avant le palier 40, ~24 k ensuite, ~68 k à
partir du palier 60, ~150 k à partir du palier 80. À quatre donjons par heure, c'est de 30 k à
600 k par heure : au-dessus d'une heure ordinaire du début de partie pour qui tient la note S, et
un cinquième du revenu de fin de partie (~3 M par heure quand la box Endium devient abordable).
Une note médiocre ne donne rien.

**Boss d'événement vaincu** : une clé Améthyste à chaque joueur qui l'a frappé, une clé Paladium
dans 5 % des cas, une clé **Halloween** dans 1 % — ~120 k en liquide par boss, pour un combat qui
peut durer trente minutes.

**Base ennemie pillée** : des clés **Saharia**, la box du pillage — de quoi préparer le raid
suivant. Un avant-poste en laisse une une fois sur quatre, une base une, une forteresse trois :
~56 k, ~220 k et ~670 k en liquide, à côté des 40 k, 200 k et 800 k versés à la banque de faction.
Le butin d'un raid double à peu près, en TNT plutôt qu'en argent.

Les réglages sont les quatre tableaux `KEY_*` de `DungeonRewards`, `PALADIUM_KEY_CHANCE` et
`HALLOWEEN_KEY_CHANCE` de `BossFight`, et `OUTPOST_KEY_CHANCE` de `EnemyBases`.

## 6 decies. Marché — l'hôtel des ventes

Jusqu'au 2026-11-19, le marché **ne payait jamais** : c'était un puits. Il **achète** maintenant
aussi, ce que le joueur met en vente (`PALAMOD.md` § 34, « Vendre ») : c'est une source d'argent,
tenue par trois règles.

**Pas de revente gagnante.** Les acheteurs paient au plus **0,69 fois la cote** (0,6 au prix
conseillé, fois 1,15 au prix fort). L'annonce la moins chère d'un vendeur fictif est à 0,70 fois
la cote, une clé en promotion à 0,75 et à la boutique à son prix plein : acheter pour revendre
perd toujours. Pour les clés et les coffres à poser, le facteur est même de **0,35** (au plus 0,40
fois leur prix). `tools/market_offers.py` le vérifie à chaque génération, et la CI aussi, contre
les bornes des annonces et contre le shop (remise la plus forte et cours le plus bas compris).
Seule exception, bornée : la marchandise volée du marché noir (0,5 à 0,7 de sa valeur, quatre
offres par jour, un grief contre la faction) peut se revendre un peu plus cher qu'achetée — un
écart de quelques pièces par jour, pas une machine.

**Pas de contournement du shop.** Ce qui se fabrique surtout avec des matières que le shop vend ou
rachète (lingots, obsidienne, étoile du Nether, pépites d'endium, crânes de wither squelette...)
n'est pas pris : le vendre ici, c'était vendre ces matières sans que leur prix baisse, à 2,4 fois
leur prix de base. Le script mesure, recette par recette, la part de la cote qui vient de telles
matières ; au-delà de 30 %, l'objet est marqué `buyers: false`. 14 objets de la réserve sont ainsi
écartés (toute la chasse et le wither, le gant et le lingot d'endium, l'amulette du chasseur), et
la pépite d'endium, que le shop rachète. Restent 78 objets dont la valeur vient du butin : pierres
légendaires, récompenses du trixium, runes, essences, équipement de donjon, clés, coffres à poser.

**Ce que ça rapporte.** Au prix conseillé, une pierre légendaire rapporte 12 M, une pièce de
donjon renforcée 1,2 M (basique 240 k), une rune épique 1,5 M, un fragment de rune commune 24 k ;
une clé Paladium 1,75 M, une clé Endium 52,5 M (ouverte, elle rend ~22 % de son prix en liquide :
la revendre est un peu mieux, pas trois fois mieux). Le receleur du marché noir prend les mêmes
pièces à 25-40 % tout de suite, trois par jour : il reste la vente immédiate, l'hôtel des ventes
la vente patiente. Le débit est celui du butin : six annonces à la fois, et ce que les donjons, les
boxes et les events donnent.

**Les clés.** Une clé en promotion coûte de 75 à 100 % de son prix. La box rend ~88 % de ce
prix en valeur boutique et ~22 % en liquide : même à 75 %, ouvrir pour revendre perd de l'argent,
et revendre la clé à l'hôtel des ventes (au plus 40 %) aussi. Ce que la promotion change, c'est le
prix d'accès — une clé Endium à 112 M au lieu de 150 M, quand elle passe (une annonce sur
quarante-trois du rayon). Les six clés sont au rayon, d'autant plus rares que la box est chère
(`KEY_OFFERS`).

**Les pierres légendaires.** Cotées 20 M (§ 6 quater), elles étaient le gros lot de la box
Paladium (alors « caisse rare ») et ne s'achetaient nulle part. Elles sont maintenant en vente environ **deux jours sur cinq**,
entre 14 M et 32 M. C'est le changement d'équilibrage du marché, voulu par le joueur (« raretés
de PalaMod ») : la pierre devient un achat de milieu de partie plutôt qu'un coup de chance. Si
c'est trop, baisser les poids des pierres dans `tools/market_offers.py`. Revendue, elle rapporte
de 10,2 M (vente rapide) à 13,8 M (prix fort).

| Réglage | Valeur | Où |
|---|---|---|
| Annonces par jour | 3 + 4 + 2 + 3 | `CATEGORIES` |
| Bonne affaire / courant / gourmand | 15 % / 65 % / 20 % | `PRICES` |
| Renouvellement payé | 250 k, doublé, 4 par jour (3,75 M au plus) | `per_reroll`, `max_rerolls` |
| Cotes sans valeur boutique | fragment de rune 40 k et 150 k, rune 170 k, 620 k, 2,5 M ; essence 20 k, 80 k, 300 k ; pièce de donjon 400 k et 2 M ; capacité de spawner 450 k | `QUOTES` |
| Prix conseillé des acheteurs | 0,6 fois la cote ; 0,35 pour les clés et coffres à poser | `BUYERS` |
| Vente rapide / conseillé / fort | 0,85 / 1 / 1,15 fois le conseillé ; 20 min / 3 h / 27 h en moyenne | `BUYERS["presets"]` |
| Annonces du joueur | 6 à la fois, invendu rendu au bout de 48 h | `BUYERS` |
| Part de matières du shop tolérée | 30 % | `FARMABLE_LIMIT` |

## 6 undecies. Ruines à spawner de la dimension du Mineur

Les ruines (`docs/PALAMOD.md` § 18) sont la source des **âmes** du marteau des cavernes ; leur
fréquence règle donc le rythme du spawner customisé.

- **Âmes** : un spawner customisé s'éveille à 100 âmes d'une même créature, et plafonne à 250. Six
  créatures à parts égales : il faut vider environ 600 ruines pour un premier palier d'une créature
  donnée, 1 500 pour le plafond. Mesuré : une ruine tous les 18 chunks en surface, une salle tous
  les 12 chunks sous terre. Une section de 5 000 × 5 000 (97 656 chunks) de terre ferme porterait
  donc environ 5 400 ruines et 7 900 salles, soit 900 et 1 300 par créature : une section suffit à
  monter plusieurs spawners, sans que cela se fasse en une soirée.
- **XP de Chasseur** : 1 250 XP de PalaJobs par spawner cassé à partir du niveau 40, soit environ
  446 XP d'ici (rapport 0,357). À une ruine par minute, 27 000 XP à l'heure : 0,4 % de la courbe
  entière (6 175 195 XP pour le niveau 100). Pas de quoi court-circuiter la chasse.
- **Argent** : aucun. Les ruines n'ont pas de coffre, et un spawner cassé ne rend rien sans marteau.
- **Risque** : les spawners de monstres tournent. La mort reste évitée dans la dimension (retour à
  l'arrivée) et une explosion n'y casse rien ; un creeper ne coûte donc que de la vie.

Leviers : `chance` dans `placed_feature/miner/ruin.json` (9) et `crypt.json` (10).

## 6 duodecies. Musée — des pièces rares seulement

Jusqu'au 2026-11-11 le musée demandait un exemplaire de **chaque objet du catalogue de prix** :
six ailes calquées sur les onglets du shop, 152 vitrines au départ, 176 avec PalaMod, 241 avec les
65 pièces de machine de NTM. L'essentiel se remplissait en vidant un coffre de blé et de pierre.
Il n'expose plus que ce qui se mérite. Les pièces sont **nommées une à une** dans
`data/museum.json` : la rareté ne se déduit pas d'un prix.

| Aile | Pièces | Ce qu'on y expose | Bonus de l'aile complète |
|---|---|---|---|
| Trésors du monde | 6 | élytres, cœur de la mer, pomme dorée enchantée, noyau lourd, éclat d'écho, éponge | +12 % de double drop |
| Trophées | 6 | étoile du Nether, tête de dragon, crâne de wither squelette, totem d'immortalité, trident, carapace de shulker | +1,5 dégât |
| Reliques de PalaMod | 11 | lingot d'endium, les six pierres légendaires, gant en endium, enderchest de poche, fabrique à nuage, amulette du chasseur | +2 armure, +15 % d'efficacité de minage |
| Donjons et pillage | 9 | les quatre épées légendaires de donjon, rune épique, les quatre têtes de wither (passif, assoiffé, prédateur, suprême) | +4 points de vie |
| NTM NEXT | 4 | The Gadget, Little Boy, Fat Man, Ivy Mike | +1 de portée, −10 % à l'achat |
| Trophées du Crépuscule | 8 | les trophées des huit boss de The Twilight Forest | +2 robustesse d'armure |
| Mécène (optionnel) | 1 | œuf du dragon | +2 chance |

**36 pièces obligatoires, 37 avec l'œuf** ; 44 et 45 avec The Twilight Forest (2026-12-11).

- **Les bonus n'ont pas changé, ils ont changé d'aile.** Les sept bonus de l'ancien musée sont
  tous là, à la même valeur. Le double drop des « trouvables » va aux trésors, les dégâts des
  « drops de mobs » aux trophées, l'armure de l'aile PalaMod et l'efficacité des « fermes » aux
  reliques, les points de vie de la « nourriture » aux donjons, la portée et la remise restent sur
  NTM, la chance sur le mécène.
- **Ce que coûte une aile.** Les trésors et les trophées se trouvent sans rien acheter. Les
  reliques pèsent le plus : six pierres légendaires (le marché, la box Endium ou des pierres
  aléatoires), un lingot d'endium (1,44 M), un gant. Les donjons demandent le palier 65 des quatre
  donjons. L'aile NTM demande d'assembler quatre bombes atomiques et de ne pas s'en servir.
- **XP globale** : 100 par don au lieu de 25 (un niveau global = 500). 37 dons donnent 3 700 XP,
  à peu près ce que donnaient les 176 dons d'avant à 25 (4 400) : le musée pèse un poids comparable
  dans le niveau global.
- **L'œuf du dragon reste à part** : unique par monde, il se donne par choix. Les **pièces
  antiques** (palier 100 d'un donjon, une par donjon) ne sont pas demandées, pour la même raison.
- **Sans NTM NEXT**, les quatre bombes n'existent pas : l'aile ne s'ouvre pas, et le musée compte
  quatre ailes et 32 pièces. La remise d'achat de 10 % est alors hors d'atteinte, comme l'était
  l'ancienne aile NTM.
- **Sans The Twilight Forest**, ses huit trophées n'existent pas : l'aile du Crépuscule ne s'ouvre
  pas. Avec lui, chaque trophée ne tombe qu'une fois par boss vaincu : le donner, c'est renoncer à
  le poser chez soi (§ 6 sexquinquagesies).
- **Un monde d'avant** : les dons déjà faits restent enregistrés. Ceux qui sont encore des pièces
  (étoile du Nether, élytres…) comptent ; les autres ne comptent plus. **Les bonus des anciennes
  ailes tombent** jusqu'à ce que les nouvelles soient complètes.

Leviers : la liste `items` de chaque aile, `rewards`, et `global_xp_per_donation`.
`tools/check_museum.py` vérifie le fichier (pièce inconnue, doublon, ligne d'indice manquante).

## 6 terdecies. Commande de trixium, et le God Villager au bout de sept jours

Demande du joueur (2026-11-12) : « dans les contrats, ajoutes-en un pour obtenir du trixium, où
l'item demandé change tous les jours à midi », puis « ajoute aussi le God Villager issu des
métiers » — lié à la commande, à son choix.

- **Une commande par jour** : un objet à livrer, payé **16 trixium** et 15 XP globale. Elle se
  livre depuis l'écran des contrats, qui prend dans le sac ce que le joueur porte ; une livraison
  partielle compte, on peut apporter en plusieurs fois.
- **Elle bascule à midi**, heure de Paris, et non à 5 h comme les autres contrats.
- **L'objet du jour se calcule**, il ne se tire pas : il se déduit du numéro du jour. Rien n'est
  sauvegardé, il ne peut pas être relancé, et il est le même après un redémarrage. Les
  commandes (42 à l'origine, 52 avec l'agriculture) sont battues une fois par tour : chacune
  passe une fois par tour, jamais deux jours de suite.
- **Quantités** : un quart d'heure de production au taux du catalogue (`rate_per_hour / 4`,
  arrondi en piles) — 256 blés, 320 bûches, 128 lingots d'améthyste, 64 lingots de paladium,
  10 diamants, 24 findiums… Au prix de vente, une commande pèse entre 640 $ (perles de l'ender)
  et 10 000 $ (diamants, lingots de paladium vert), 4 700 $ en moyenne.
- **Récompense** : 16 trixium, soit vingt minutes de minage pur (50 par heure) et 12 800 $ à la
  vente. La commande échange donc du temps de métier contre du temps de mine, avec un gain net.
  **Un mois sans rien manquer donne 480 trixium** : entre la 10e place du concours (600) et la
  30e (300), sans avoir miné. C'est le levier à surveiller ; le podium (≈ 2 500) reste un mois
  de mine.
- **La série** : sept commandes livrées de suite font apparaître le **God Villager** sur le
  joueur, puis le compte repart de zéro. Un jour manqué remet la série à zéro et **ne retire rien
  d'autre**. Par cette voie il ne demande pas le Mineur 95 de son apparition au hasard, qui reste
  inchangée (une chance sur 500 000 000 par tick). Son échange est le même : 64 blocs de
  paladium contre une pépite d'endium (40 000 $), et environ 5 350 XP de Mineur. Au mieux,
  **une pépite d'endium par semaine**, pour 576 lingots de paladium.

Leviers, dans `data/contracts.json` → `trixium_order` : `reset_hour`, `reward`, `reward_item`,
`god_villager_streak` (0 coupe la série), et le `pool`.

## 6 quaterdecies. Notation de la semaine — ce que vaut la bourse

Détail des critères : `docs/FACTION.md` § Notation de la semaine (22h).

- **2 500 $ le point**, à la banque de faction : 250 000 $ pour 100 points. À comparer au contrat
  de la semaine (110 000 $) et aux récompenses de ligue (25 000 $ en Bronze, 1,25 M $ en Diamant).
- **Une semaine ordinaire** — cinq soirs, 300 000 $ gagnés, une dizaine de contrats, deux
  victoires — tourne autour de 45 à 55 points en milieu de partie, soit 110 000 à 140 000 $ :
  un second contrat de la semaine.
- **Un début de partie** (aucun niveau de métier, banque vide, musée vide) plafonne vers 65 : les
  35 points des critères d'état sont à construire.
- **L'argent va à la banque de faction**, pas au joueur : il paie l'arbre de technologie, et un
  retrait ne compte pas comme un gain de la semaine suivante (sinon la bourse se noterait
  elle-même).
- **Échelles logarithmiques** pour l'économie et le trésor : multiplier ses gains par dix
  rapporte toujours le même nombre de points (6,7 pour l'économie, 3,3 pour le trésor). Le
  critère reste lisible à 50 000 $ comme à 5 M $ par semaine.

Leviers : `data/notations.json` — `bourse_per_point`, le `max` de chaque critère, les bornes
`zero_at` / `full_at`, `full_days`, `full_claims`, les trois valeurs de contrat, `per_win`.

## 6 quindecies. Serveur de trading — un revenu passif borné

Description : `docs/CONTENU_DOHY.md`.

- **9 000 $ par heure et par serveur**, soit un contrat du jour par heure de fonctionnement.
  **Quatre serveurs au plus** : 36 000 $ par heure, dans l'ordre de grandeur d'un métier de début
  de partie pratiqué activement, et très en dessous d'une ferme de fin de partie.
- **Il coûte de l'énergie** : 50 FE par tick, soit 250 HE par tick sur un réseau NTM NEXT, 1 000
  pour quatre. Il demande donc une production d'énergie installée, pas seulement sa recette.
- **Il ne tourne que chunk chargé**, et sa caisse plafonne à 8 h (72 000 $). En solo, le monde ne
  tourne que quand on joue : sur une soirée de 2 h, quatre serveurs rapportent 72 000 $.
- **Ce qu'il n'est pas** : l'autosell (500 M $), qui vend la production de fermes entières. Le
  serveur arrive bien plus tôt et rapporte bien moins.
- L'argent encaissé est un gain comme un autre : il compte dans le critère d'économie de la
  notation et dans les gains cumulés (pénalité de mort).

Leviers : `data/trading_server.json`. Si NTM rend l'énergie triviale, monter `energy_per_tick`
plutôt que baisser le revenu.

## 6 sexdecies. Agriculture — une filière, et des prix qui bougent

Description : `docs/CONTENU_DOHY.md`.

**Le cours de l'heure.** Chaque objet de la catégorie `AGRI` tire, chaque heure réelle, un facteur
entre 0,7 et 1,4 (moyenne de deux tirages : les extrêmes sont rares, la moyenne est 1,05). Il
multiplie la vente **et** l'achat, et s'ajoute à la pression de vente habituelle. Le shop garde sa
marge d'achat de 4 : au pire, acheter au plus bas et revendre au plus haut rend 1,4 / (0,7 × 4)
= 50 %.

**Les prix de base** (générés depuis `rates.csv`) :

| Objet | Vente | Achat |
|---|---|---|
| Céréale naturelle | 15 $ | 60 $ |
| Grain d'OGM | 60 $ | — |
| Farine | 50 $ (OGM : 200 $) | 200 $ (OGM : —) |
| Crème, saindoux | 100 $ | 400 $ |
| Pains simples | 60 à 70 $ | 240 à 280 $ |
| Pains d'orge, de soja, de tournesol, du mineur | 160 à 340 $ | 640 à 1 400 $ |
| Pains d'OGM | 800 à 1 100 $ | 4 800 à 6 600 $ (marge de 6) |

- **Transformer ajoute de la valeur** : 3 céréales (45 $) font une farine (50 $), une farine fait
  un pain simple (60 $). C'est peu, mais chaque étape repart d'une courbe de vente neuve : là où
  1 200 grains d'une même céréale écrasent leur prix, les mêmes en farine puis en pain ne
  l'écrasent pas.
- **Aucune recette n'est une pompe** : `tools/check_agri_prices.py` rejoue les 50 recettes
  (moulin, fournées, bêtes nourries) en achetant chaque ingrédient au cours le plus bas et en
  vendant le produit au plus haut. La ration de 4 céréales par bête vient de là : à 1 céréale, la
  crème revendue aurait payé plus que la céréale achetée.
- **Les pains d'OGM** valent cher parce qu'ils demandent une recherche (une trentaine d'essais,
  environ 1 500 objets courants), puis 9 ingrédients pour 8 graines, qui ne rendent que 2 à 4
  grains chacune et aucune semence. Ils sont au tier `FOUND` : leur prix s'effondre vite si on en
  vend beaucoup.
- **L'énergie** : une farine coûte 120 FE, un pain simple 250 FE, un pain d'OGM jusqu'à 1 200 FE.
  Une céréale brûlée en rend 400 : le biogénérateur mange à peu près une céréale par pain. Sur un
  réseau NTM NEXT, 120 FE font 600 HE.
- **Le pain du mineur** rend au plus un minerai toutes les 20 secondes, soit 15 par pain, pour
  une valeur moyenne d'environ 110 $ pièce. Sans ce délai, un outil de zone en aurait fait une
  rente.

**L'automate et le métier.** Le moulin et la machine à pain travaillent seuls quand on les
alimente par entonnoir (une farine en 10 ticks, une fournée en 40) ; en pratique c'est l'entonnoir
(un objet toutes les 8 ticks) et l'énergie qui limitent. **L'XP de Fermier ne vient que du travail
à la main** : 2 par farine, 12 par fournée de pain simple (soit 3 par pain, moins qu'une récolte),
8 à 12 pour un pain à effet, 30 à 40 pour un pain d'OGM, 20 pour le pain d'épices. Une chaîne
automatique ne fait donc pas monter le métier pendant que le joueur est ailleurs ; elle fait
avancer ses contrats, qui sont bornés.

**Contrats** : 300 céréales, 120 farines (360 céréales) ou 60 pains par jour, 600 pains par
semaine — la même échelle que « récolter 400 cultures ». **Commandes de trixium** : 52 au lieu de
42, les dix nouvelles au même calibrage (un quart d'heure de production).

**Le pain d'épices** (240 $) demande Fermier niveau 50 et ne se cuit qu'à la main : c'est la
récompense du métier, pas un produit de chaîne.

**Le tracteur** (description : `docs/CONTENU_DOHY.md`). Il ne change ni le prix d'une céréale ni
ce que rend une culture : il change **la surface qu'un joueur peut tenir**. Les prix sont
générés pour 1 200 céréales à l'heure ; au travail, un tracteur traite trois rangs à 5 blocs par
seconde, soit une quinzaine de cases par seconde — un champ de 64 × 64 (4 096 cases) se moissonne
en cinq minutes. Ce qui borne alors le revenu, dans l'ordre :

- **la pousse** : le tracteur ne fait pas mûrir plus vite (l'épandeur donne une poudre d'os par
  pousse et par passage, payée au prix de la poudre d'os) ;
- **la pression de vente** (§ 6) : chaque céréale a sa courbe, S₀ = 2 000. Vendues d'un coup,
  1 200 céréales rapportent 15 500 $ (86 % du prix de base en moyenne), 4 096 en rapportent
  42 100 $ (69 %), 10 000 en rapportent 78 600 $ (52 %). Trois fois et demie la récolte ne fait
  pas trois fois et demie le revenu, et l'oubli demande une nuit ;
- **le carburant** : 2 unités par bloc au travail, soit 0,67 unité par case. Le champ de 4 096
  cases coûte 2 700 unités par passage — 11 charbons, ou 2,7 seaux de diesel. C'est un coût
  d'usage, pas un mur : le mur est la recette (16 plaques d'acier, 2 moteurs, 1 circuit avec
  NTM NEXT) et le niveau 10 de Fermier, celui de la houe en améthyste qui récolte déjà en zone.

**L'XP de Fermier** d'une moisson au tracteur est celle d'une récolte à la main, case par case :
le métier monte donc avec la surface, comme avec les houes de zone de PalaMod. Si la courbe
s'avère trop rapide en jeu, le levier est `tractor_level`, puis `work_speed` (le débit) et
`move_cost` / `work_factor` (le coût), dans `data/agriculture.json`.

**Le silo** achète au prix d'achat de la boutique (marge de 4, cours de l'heure et remises
compris) : il n'ouvre aucun arbitrage que la boutique n'ouvre pas, `check_agri_prices.py` couvre
déjà ce cas. Les grains d'OGM, qui ne s'achètent pas, ne s'y achètent pas non plus.

Leviers : `data/agriculture.json` (recherche, machines, fournées, effets, élevage, bloc `farming`
du tracteur), bloc `course` de `data/economy.json`, lignes `dohy:` de `data/rates.csv`.

## 6 octodecies. La Terre — où sont les minerais

Description : `docs/CONTENU_DOHY.md`, section « La Terre ». Ne vaut que dans un monde dont un
datapack décrit la carte.

**Le principe.** Les prix ne bougent pas : ils sont générés depuis un rythme de production
(`rates.csv`) qui suppose qu'on trouve un minerai en creusant là où l'on est. Sur la Terre, ce
n'est plus vrai pour tout : ce qui change, c'est **le trajet**.

| Ressource | Sur la carte | Où |
|---|---|---|
| Charbon, fer, cuivre | partout (génération du jeu), plus riches dans leurs pays (4 filons de plus par chunk) | — |
| Or, diamant, émeraude, lapis, redstone | **gisements seulement** (1,5 à 4 filons par chunk) | 3 à 15 pays chacun ; et la dimension du Mineur |
| Métaux courants de NTM NEXT | gisements seulement (2 à 6 filons par chunk, proches de ses densités d'origine) | 10 à 21 pays chacun, sur chaque continent |
| Uranium, thorium, terres rares, lithium, cobalt, coltan | gisements seulement | 7 à 13 pays ou régions |
| Pétrole | ses poches rares partout (NTM NEXT), une poche pour 7 chunks dans les bassins pétroliers | 29 pays, 13 bassins dont 4 en mer |
| Minerais de PalaMod | inchangés (leur génération, et la dimension du Mineur) | — |

- **Un gisement est riche** : dans son pays, un minerai stratégique sort à la densité que NTM NEXT
  lui donne d'ordinaire partout. On ne trouve pas moins, on trouve *ailleurs*. Le revenu horaire
  d'un mineur installé sur un gisement est donc celui du chiffrage existant ; hors gisement, il
  est nul pour cette ressource, et c'est voulu.
- **La dimension du Mineur** reste la mine de secours des minerais du jeu et de PalaMod : ses
  1 000 points par session bornent déjà ce qu'on en sort (§ 6 undecies).
- **Le saut** est gratuit et aléatoire : il ne permet pas de choisir un gisement. Rejoindre le
  Kazakhstan depuis la France, c'est 5 000 blocs.
- Leviers : `tools/earth_deposits.py` (pays, rectangles, `veins`, `size`), puis `version` dans
  `deposits.json` pour resservir les chunks déjà visités.

**Les zones irradiées.** Leurs minerais de Sellafield ne sortent nulle part ailleurs sur la Terre.
Tchernobyl couvre une vingtaine de chunks, Fukushima une dizaine :

| Minerai | Filons par chunk | Blocs par filon | Sur Tchernobyl (≈ 20 chunks) |
|---|---|---|---|
| Schrabidium de Sellafield | 0,3 | 3 | ≈ 6 filons, ≈ 18 blocs |
| Radgem | 0,8 | 3 | ≈ 16 filons |
| Uranium brûlé | 2 | 5 | ≈ 40 filons |
| Diamant, émeraude de Sellafield | 1 et 0,8 | 4 et 3 | ≈ 20 et 16 filons |

- Le schrabidium est le matériau le plus cher de NTM NEXT ; il n'existait jusqu'ici que dans les
  cratères de Sellafield, les météorites et le Nether. Une zone en contient une poignée, une fois :
  les filons ne repoussent pas.
- **Le prix du risque** : 0,5 RAD/s dans la zone, 4 RAD/s au cœur (1 000 RAD tuent). Une heure de
  minage sans protection dans la zone, c'est 1 800 RAD : il faut la combinaison de NTM NEXT, ou le
  RadAway. Le cœur, sans combinaison, tue en quatre minutes. Leviers : `rad_per_second` dans
  `data/dohy/hbm/biome_radiation/`.
- **Le corium du réacteur** (vérifié le 2026-11-20, chasse aux bugs) : ces chiffres sont ceux du
  biome seul. Le corium posé au centre (150 RAD/s par bloc chez NTM NEXT) irradie les chunks
  voisins bien plus fort : un joueur sans combinaison y est mort en une dizaine de secondes, à
  une vingtaine de blocs du réacteur, en ouvrant un largage. Les largages tombent donc hors du
  cœur, au point le moins irradié de ceux qu'ils essaient, et l'annonce donne les RAD/s du point
  de chute (au-delà de 15 RAD/s : « combinaison indispensable »).
- **Le butin irradie qui le porte** : une caisse entière, c'est 15 RAD/s en médiane, plus de 20 dans
  40 % des cas, plus de 40 dans 16 % (gemme radioactive 25 RAD/s pièce, polonium 7,5 la pépite,
  plutonium brut 7,5). Celui qui ouvre la caisse en est prévenu.

**Les bases de lancement** ne rapportent rien : elles obligent à s'installer loin. De Paris,
Baïkonour est à environ 4 200 blocs, Kourou à 5 000.

## 6 novodecies. Pays à prendre — ce que coûte un pays

Un pays se paie en **points de conquête** : l'ELO gagné aux events de faction en finissant devant
la nation qui le tient (`docs/CONTENU_DOHY.md`, « Les pays à prendre »).

**Le prix** : 200 + 37 × √(cases de terre du pays sur la grille), arrondi à la centaine, 200 au
moins. La racine tient l'écart entre un micro-État et un continent dans un rapport de 1 à 110, au
lieu de 1 à 350 000 en surface. La grille est celle de la carte (projection de Miller) : les pays
du Nord y sont plus grands qu'en vrai, et donc un peu plus chers.

| Pays | Cases de terre | Points |
|---|---|---|
| Cité du Vatican, Monaco | 1 et 2 | 200 et 300 |
| Luxembourg | 33 | 400 |
| Belgique | 395 | 900 |
| Suisse, Pays-Bas | 531 et 605 | 1 100 |
| Royaume-Uni, Japon | 4 000 environ | 2 500 |
| Allemagne | 4 545 | 2 700 |
| France | 6 606 | 3 200 |
| Brésil | 53 728 | 8 800 |
| Chine | 80 852 | 10 700 |
| États-Unis | 108 560 | 12 400 |
| Canada | 207 352 | 17 000 |
| Russie | 346 282 | 22 000 |

Les 256 pays valent 459 700 points en tout ; la moitié coûte 1 100 ou moins, 84 coûtent 500 ou
moins (des îles, surtout).

**Ce que rapporte un event.** Quatre factions y jouent (toi et trois rivales) ; le pot se partage
par rang, chaque rang touchant 1,2 fois le suivant :

| Event | Pot | 1er | 2e | 3e | 4e |
|---|---|---|---|---|---|
| Boss | 700 | 227 | 187 | 156 | 130 |
| Egg Hunt | 3 000 | 968 | 804 | 670 | 558 |
| Totem, KOTH | 10 000 | 3 221 | 2 682 | 2 235 | 1 862 |

Ne compte que ce qui est gagné **devant** la nation qui tient le pays : 2e derrière une autre
rivale compte, derrière elle non.

**Le rythme.** Une semaine où l'on gagne tout (14 Boss, 2 Egg Hunt, le Totem et le KOTH) rapporte
environ 11 500 points ; en ne jouant que le soir (un Boss par jour, le KOTH du samedi), environ
4 800. La France tombe en un KOTH gagné, ou en quinze Boss ; la Russie demande deux semaines
pleines ; le monde entier, une quarantaine de semaines pleines. C'est le but long de la partie.

**Ce que donne un pays.** Un claim de plus (sans plafond : 256 pays, 256 claims), et quatre claims
de territoire dans la notation : quatre pays tenus remplissent la moitié « territoire » du
patrimoine (5 points sur 100, soit 12 500 $ de bourse par semaine). Pas d'argent : les revenus de
territoire n'ont pas été retenus. Le gain est d'abord la carte qui se dore.

Leviers : `EarthNations.cost` (la formule), `NEAR_BLOCKS` (la portée des voisins, quatre carreaux
de 64 blocs), `FactionNotation.COUNTRY_CLAIMS` (le poids d'un pays dans la notation).

## 6 vicies. Marché international

Règles : `docs/FACTION.md`, « Marché international ». Cours = (R / stock)^0,6, borné à [0,4 ; 2],
R = 4 × la demi-saturation de la fiche de prix.

**Ce que rapporte une vente** (fer, base 15 $, R = 8 000, taxe 12 % d'un État) :

| Vendu d'un coup, stock à la référence | Cours après | Reçu | Par lingot |
|---|---|---|---|
| 1 000 | -7 % | 12 700 $ | 12,7 $ |
| 2 000 | -13 % | 24 700 $ | 12,3 $ |
| 8 000 | -34 % | 84 400 $ | 10,5 $ |
| 28 800 (jusqu'à saturation) | -60 % | 222 000 $ | 7,7 $ |

Pour comparer, 8 000 lingots à la boutique (pression de vente personnelle) rapportent environ
67 700 $ : le marché international paie mieux le gros, tant qu'une nation n'a pas inondé le cours.
Les deux débouchés s'ajoutent : c'est voulu, la boutique pour le courant, le marché pour les
stocks. Le retour à la référence (10 % de l'écart par vingt minutes de jeu) borne le revenu par
ressource au même ordre que celui de la boutique.

**Pas de boucle d'argent** :
- vendre rapporte au plus 2 × la base, moins la taxe (au mieux 1,88 ×) ;
- acheter coûte au moins 2,6 × la base : acheter pour revendre au marché perd toujours au moins
  28 % ;
- à la boutique, la revente monte au plus à 2,5 × la base (demande du jour) et retombe aussitôt
  avec la pression de vente ; seule la première vente du jour (× 1,5 en plus) passe au-dessus de
  2,6, sur une vente ;
- la boutique vend à 4 × la base : rien à gagner à y acheter pour vendre au marché ;
- le marché saturé n'achète plus : pas de vente infinie au plancher.

**Les lots des nations** : 15 à 40 % de R toutes les dix minutes de jeu, sur une des 25
ressources. Une ressource donnée bouge donc en moyenne toutes les quatre heures de jeu, d'un
facteur 0,82 à 1,22 sur le cours quand elle part de la référence.

**Notation** (`data/notations.json`) : les nations rivales notent entre 38 et 80 (moyenne 59 avec
tous leurs pays). Une semaine moyenne du joueur (50 points) le place vers la 9e place, 65 points
dans le premier tiers, 80 en tête presque à coup sûr. Récompenses à 60 points : 150 000 $ de
bourse et 300 points de conquête (un Boss gagné en vaut 227) ; en 1re place, 600 points, trois
lots (30 000 $ au prix de base) et un claim.

Leviers : `WorldMarket` (`GOODS`, `K`, `MIN_FACTOR`, `MAX_FACTOR`, `REFERENCE_PER_S0`,
`BUY_MARKUP`, `BUY_FLOOR`, `MOVE_MINUTES`), `NationRank` (les taxes), `notations.json`.

## 6 unvicies. Create — ce que rapporte le broyage

Les roues de broyage donnent 1,75 fois la matière d'un minerai de PalaMod (9 particules, plus
75 % de chance de 9 autres ; la pierre et 75 % pour le findium et le trixium). La question est de
savoir si broyer puis vendre les lingots rapporte plus que vendre le minerai tel quel. Revenu d'une
vente d'une traite, courbe du § 6, sans l'oubli :

| Minerai | N | Vendre le minerai | Four, lingots vendus | Create, lingots vendus |
|---|---|---|---|---|
| Améthyste | 64 / 256 / 1 000 | 5 129 / 14 489 / 40 602 | 1 902 / 7 405 / 26 415 | 3 306 / 12 633 / 42 887 |
| Titane | 64 / 256 / 1 000 | 6 668 / 18 836 / 52 783 | 2 853 / 11 107 / 39 623 | 4 958 / 18 949 / 64 330 |
| Paladium | 64 / 256 / 1 000 | 13 849 / 39 122 / 109 626 | 4 565 / 17 771 / 63 396 | 7 934 / 30 319 / 102 928 |
| Paladium vert | 64 / 256 / 1 000 | 51 292 / 144 895 / 406 023 | 25 646 / 72 447 / 203 012 | 40 015 / 106 412 / 334 262 |
| Findium | 64 / 256 / 1 000 | 41 034 / 115 916 / 324 818 | 20 517 / 57 958 / 162 409 | 32 012 / 85 129 / 267 409 |
| Trixium | 64 / 256 / 1 000 | 82 067 / 231 832 / 649 637 | 41 034 / 115 916 / 324 818 | 64 024 / 170 258 / 534 818 |

Vendre le minerai reste le meilleur choix, sauf pour l'améthyste et le titane au-delà de quelques
centaines d'un coup : leurs lingots sont au tier `FARM` (S₀ = 2 000, des golems et des sèves en
donnent par centaines à l'heure), leurs minerais au tier `FOUND` (S₀ = 64), et 1 000 minerais
broyés rapportent 6 et 22 % de plus. C'est l'ordre de grandeur des fermes qui fixent ces prix ; le
broyage sert d'abord à fabriquer. Le minerai de pépites d'endium n'a pas de recette : une pépite vaut
40 000 $, 75 % de plus en ferait une rente.

**NTM NEXT** : les lingots et les poudres ne se vendent pas (§ 6 bis) ; broyer un minerai de NTM
donne plus de matière à fabriquer, jamais plus d'argent. La matière brute, qui se vend, ne gagne
rien à la roue (un broyé, comme chez Create).

**Céréales** : un tiers de chance de farine par grain à la meule, le `mill_ratio` de 3 du moulin
(`data/agriculture.json`) : la farine ne coûte pas moins de grain à la meule qu'au moulin.

**Zinc** : `create:raw_zinc`, `create:zinc_ore` et `create:deepslate_zinc_ore` au tier `FOUND`, au
rythme du fer (400 par heure : 100 $, 400 $ à l'achat). Le lingot n'a pas de prix. Le zinc brut
acheté 400 $, broyé puis lavé, rend 9 pépites (sans prix) et 0,75 poudre à canon (42 $) : pas de
boucle.

**Pépite de fer** : son taux de troc (400 par heure) lui donnait 45 $, et le lingot (15 $) en
donne 9 à l'établi : 405 $ par lingot. Le lavage de Create en faisait une rente automatique (un
minerai de fer acheté 400 $, broyé et lavé : 15,75 pépites en moyenne, 708 $). `gen_prices.py`
applique désormais des **plafonds d'établi** (`CRAFT_CAPS`) : le prix d'un objet ne dépasse pas
celui de sa source divisé par le nombre d'unités qu'elle donne, arrondi en dessous. La pépite de
fer passe à 1 $ (4 $ à l'achat). La pépite d'or (9 $, 81 $ les neuf contre 82 $ le lingot) était
déjà dans la règle.

Leviers : `tools/create_recipes.py` (rendements, minerais repris), `data/rates.csv` (zinc),
`CRAFT_CAPS` dans `tools/gen_prices.py`.

## 6 duovicies. Potions d'XP de métier — ce que vaut une heure doublée

La référence est celle du marché noir : **10 000 XP de métier valent 40 000 $** (l'argent des
niveaux qu'elles font franchir, et le temps de métier qu'elles remplacent), soit 4 $ l'XP. Au
rythme de référence de la courbe (15 000 XP par heure, § 2), une heure de Double XP rapporte
15 000 XP de plus, environ **60 000 $** ; une heure de Triple, 30 000 XP de plus, environ
**120 000 $**.

| Potion | Prix | XP en plus au rythme de référence | Ce qu'elle vaut | Prix / valeur |
|---|---|---|---|---|
| Double XP 1 h | 120 000 $ | 15 000 | 60 000 $ | 2,0 |
| Double XP 4 h | 400 000 $ | 60 000 | 240 000 $ | 1,7 |
| Triple XP 1 h | 300 000 $ | 30 000 | 120 000 $ | 2,5 |
| Triple XP 4 h | 1 000 000 $ | 120 000 | 480 000 $ | 2,1 |

La potion se paie donc environ **deux fois** ce qu'elle rapporte au joueur moyen : c'est un
achat de progression (les déblocages arrivent plus tôt), pas une source d'argent. Elle devient
rentable au-delà de 30 000 XP par heure — fonte de lingots de PalaMod, session de bonbons et de
bouteilles : la boire avant une grosse session est le bon geste. **Pas de boucle** : l'argent des
métiers est borné (28 M par métier maxé, primes comprises), et une potion ne fait que l'avancer.

Les prix tombent au milieu du jeu (200 000 $ par heure, § 3) : la Double d'une heure coûte un
peu plus d'une demi-heure de revenu, la Triple de quatre heures cinq heures. En fin de partie (1 M$ par heure et
plus), elles deviennent un réflexe ; les quatre métiers maxés, elles ne servent plus à rien.

**Donjons** : la Double de 30 min tombe dans la table des boss avec un poids de 3 (celui d'une
bouteille de 1 000 XP), la Triple de 30 min dès le palier 50 avec un poids de 1. Leviers :
`PalaXpPotions.SHOP` (prix et durées vendues), `DungeonRewards.bossPool` (poids).

## 6 tervicies. Lucky blocks — ce que vaut un lancer du Lucky Pass

Les valeurs sont au **prix de base** (`data/prices.csv`, ce qu'un objet se revend) et les chances
celles du tirage de DoHy, bonus du pass compris (`PALAMOD.md` § 37). Ne sont pas comptés : les
événements d'argent (± 10 % du solde, 0,01 à 0,03 % chacun), les pierres légendaires et le gant,
l'XP de métier, les effets, les blocs posés (obsidienne durcie, boîte à golem).

| Événement | Ce qu'il donne | Valeur | Paladium | Endium |
|---|---|---|---|---|
| Diamond Beacon | 83 blocs de diamant (747 diamants) et une balise | 747 000 $ | 0,28 % | 0,55 % |
| Quelle dinguerie ! | 10 lucky blocks en endium, qui ne refont pas le coup | ~58 000 $ | 1,1 % | 2,2 % |
| Paladium Beacon | 83 blocs de paladium | 53 800 $ | 0,05 % | 0,09 % |
| Trop chanceux pour ce monde | une pépite d'endium | 40 000 $ | 0,06 % | 0,12 % |
| Titane, Amethyst Beacon | 83 blocs | 33 600 $, 22 400 $ | 0,07 %, 0,14 % | 0,14 %, 0,27 % |
| Mineral Shower | 15 × 3 diamants, lingots de paladium ou de titane | 16 800 $ | 1,1 % | 2,2 % |
| Expala-osion | 128 lingots de paladium | 9 200 $ | 0,38 % | 0,73 % |
| Carte au trésor | un coffre en paladium de 108 lingots, à 20 000 blocs au plus | 7 800 $ | 0,28 % | 0,55 % |
| Pala-Pillone | 8 blocs de paladium | 5 200 $ | 5,7 % | 11,0 % |
| Consolation | 30 à 123 lingots de paladium | 5 500 $ | 0,56 % | 1,1 % |

Ce que vaut un lucky block, en moyenne : **3 600 $** en paladium, **6 900 $** en endium,
**230 $** en findium (cinquième lot ; 5 800 $, 11 300 $ et 1 500 $ avant lui). Au findium pèsent
l'Endium Block (3,24 M$, 0,004 %), DoubleXP (15 min, environ 15 000 $, 0,13 %), Coucou (un golem
et ses 64 blocs de paladium, 41 500 $, 0,13 %), Je t'aime tôt (64 lingots dans un totem, 4 600 $,
0,37 %) et les lancers offerts de la Roulette et de la Boule de Crystal (un lancer du pass, environ
2 800 $, 0,23 % à eux deux). (Troisième lot, `PALAMOD.md` § 39 : les nouveaux bons, modestes,
diluent les gros lots du paladium et de l'endium, dont la part des bons ne bouge pas. Quatrième
lot, § 40 : les objets des lucky blocks — armures, pomme de vitesse, brique de lait, épée Couac —
n'ont pas de prix de revente et ne comptent pour rien ici ; ils diluent encore le findium. Les deux
pièges au slimepad du paladium sont des malus sans argent : le repesage des bons les compense.) Le
diamant fait plus de la moitié de la valeur du paladium : c'est une loterie, pas un revenu.

**Cinquième lot** (`PALAMOD.md` § 41) : 68 événements classiques de plus et les onze lucky blocks
saisonniers. Presque tous donnent des objets, des effets ou des épreuves sans prix de revente : ils
diluent les gros lots (la part des bons ne bouge pas), et le cinquième des lancers qui va aux
saisonniers vaut peu d'argent — ~560 $ au noir (Easy Cash, 25 000 $ à 0,4 % ; l'énigme ;
Pa-rtout-ladium), ~530 $ à Halloween (huit lucky blocks en paladium à 1,1 %), presque rien aux
autres mois.

Le Lucky Pass donne un bloc et demi par jour, quatre sur dix en paladium, un sur cinq saisonnier :
**environ 2 800 $ par jour** (~6 400 $ avant le cinquième lot), une à deux minutes de revenu au
milieu du jeu (§ 3) ; ses lancers sont devenus une loterie d'objets plus qu'un revenu. Une Diamond
Beacon tous les **475 jours** de lancers ; l'Endium Block n'est plus qu'une curiosité.

**Pas de vraie boucle** : le pass est la seule source de lucky blocks ; Try Again en redonne trois
(0,09 % au findium), Quelle dinguerie ! dix, qui ne peuvent pas se relancer, la Roulette ou la
Boule de Crystal un lancer (un lancer sur quatre cents à peine en ramène un autre), le cadeau
multicolore de Noël trois, Case départ huit. Leviers : `LuckyPass.draw` (cases et sortes),
`LuckyType` (poids), `LuckyEvents` (`PALADIUM_GOOD`, `FINDIUM_GOOD`), la rareté de chaque
événement.

## 6 quatervicies. Grades — ce que coûte le confort

Les grades (`PALAMOD.md` § 42) s'achètent une fois pour toutes ; monter d'un grade coûte la
différence. Ils ne donnent pas d'argent : du confort (homes, Ender Chest, commandes), de l'XP, et
des ventes un peu plus faciles. Leur prix les place sur la progression du § 3.

| Grade | Prix | Monter depuis le précédent | Atteint vers |
|---|---|---|---|
| Héros | 10 M | — | semaine 3 (~60 h), entre la box Paladium et le booster x3 |
| Légende | 100 M | 90 M | mois 3, avec la box Endium |
| Divinité | 1 G | 900 M | fin de partie, après l'autosell : un horizon, comme les derniers paliers d'amélioration |
| Premium | 15 M les 30 jours | — | milieu de partie ; ensuite, un puits qui revient chaque mois |

**L'XP de métier** : +5, +10, +15 % (et +5 % avec Premium), **ajoutés** aux autres bonus
(Apprentissage +15 à +50 %, amulettes) avant les potions, qui multiplient le tout. Au rythme de
référence (15 000 XP par heure, § 2) et au prix du marché noir (4 $ l'XP, § 6 duovicies), +5 %
valent ~3 000 $ par heure, +20 % ~12 000 $ : Divinité avec Premium vaut à peu près Apprentissage I
(150 M) sur ce seul point. Aucune boucle : l'argent des métiers est borné, le bonus ne fait que
l'avancer.

**L'XP du pass** : +5 à +20 % sur les quêtes. Un mois moyen donne déjà ~51 600 XP pour 35 000
nécessaires (`tools/check_pass.py`) : le grade fait finir le pass plus tôt, pas gagner plus de
récompenses. **L'XP classique** : +10 à +40 %, pour les enchantements et le raccommodage ; rien qui
se vende.

**L'hôtel des ventes** : 16 annonces à la fois au lieu de 6. Le débit reste celui du butin (§ 6
decies), et les acheteurs paient au plus 0,69 fois la cote : plus d'annonces, pas de revente
gagnante.

**La taxe du marché international** : réduite de 10 % (Légende), 20 % (Divinité), 10 % de plus
avec Premium. Au mieux, Superpuissance (6 %) et Divinité avec Premium : 4,2 %. Une vente rapporte
alors au plus 2 × 0,958 = 1,92 fois la base, toujours sous les 2,6 fois de l'achat le moins cher :
**pas de boucle** (§ 6 vicies).

**Premium** : 15 M, c'est 75 heures au milieu de partie (200 k par heure), 15 heures à 1 M par
heure, une broutille au-delà. Il vient après les achats uniques comme un puits récurrent, à la
manière de l'assurance, mais pour du confort. Le temps est réel : un mois sans jouer le consomme
(c'est un abonnement, choix du joueur).

Leviers : `PlayerGrade` (prix et valeurs de chaque grade), `Premium` (prix, durée, bonus).

## 6 quinvicies. Bots de farming — un champ qui se récolte seul

Description : `docs/CONTENU_DOHY.md`. Comme le tracteur (§ 6 sexdecies), le bot ne change ni le
prix d'une culture ni ce qu'elle rend : il change **qui récolte**. Ce qui borne son revenu, dans
l'ordre :

- **la pousse** : il ne fait rien mûrir (ni poudre d'os, ni accélération). Une culture vanilla sur
  terre humide met de 25 à 50 minutes à mûrir selon la disposition des rangs ; son plus grand champ
  (48 × 48, 2 304 cases, ~2 050 cultures une fois l'eau posée) donne donc de **2 400 à 4 800
  récoltes à l'heure** ;
- **son débit** : mesuré en jeu, 80 récoltes et replantations en 51 secondes dans un champ serré
  de 9 × 9 (une toutes les 0,65 s, marche comprise), soit ~5 500 à l'heure. Un bot suit la pousse
  de son plus grand champ, guère plus : la limite de 48 × 48 est faite pour ça ;
- **la zone chargée** : il ne travaille que près d'un joueur. Ce n'est pas une rente qui tourne
  la nuit ni pendant qu'on est à la Mine : en solo, il récolte pendant qu'on fait autre chose à
  côté de sa base ;
- **la pression de vente** (§ 6) : chaque culture a sa courbe, S₀ = 2 000. Vendues d'un coup,
  2 400 céréales rapportent 27 800 $ (77 % du prix de base), 4 800 en rapportent 47 400 $ (66 %),
  9 600 (deux bots sur la même céréale) 76 500 $ (53 %). Quatre bots rapportent quatre fois plus
  seulement sur quatre cultures différentes, ou en passant par la farine et le pain, qui repartent
  chacun d'une courbe neuve.

**Le prix.** 100 k, fixé par le joueur le 2026-11-20 (5 M étaient prévus, au niveau de la box
Paladium). C'est quatre heures d'activité du début de partie (25 k$/h, § 3) : les bots deviennent
un outil de la première semaine, pas un jalon. À plein, un bot rapporte de 28 à 47 k$ par heure de
présence et se rembourse en deux à quatre heures près du champ ; les quatre (400 k), sur quatre
cultures, approchent les 200 k$ par heure des « fermes en place » du § 3 dès que les champs sont
plantés. Ce qui les borne n'est donc plus le prix mais le reste : la pousse, la présence, la
pression de vente et le plafond de quatre bots. La télécommande (10 k) n'est qu'un outil.

**L'XP de Fermier** (choix du joueur : comme à la main). Une récolte du bot vaut une récolte à la
main, mesurée en jeu au point près : 1 le blé, 3 la verrue, 5 le cacao ; 2 la pomme de terre
(Fermier 5), 3 la carotte (15), 8 la betterave (25), 2 la canne (45), 3 la citrouille (55), 5 la
pastèque (65). Les grades, les potions et le reste s'y appliquent comme à la main ; les baies
cueillies ne donnent rien, comme à la main ; propriétaire déconnecté, rien non plus. Un champ de
48 × 48 de betteraves à plein donne jusqu'à ~38 000 XP par heure, deux fois et demie le rythme de
référence (15 000 XP/h, § 2), et quatre bots le quadruplent : c'est l'échelle du tracteur (le
métier monte avec la surface), sans le conduire. **C'est le point à surveiller** : si le Fermier
monte trop vite, le levier le plus doux est la surface (`BotZone.MAX_SIDE`), puis le nombre de
bots. À 100 k, ce point arrive dès la première semaine.

**Rien ne se perd, rien ne se crée** : le bot ne ramasse que ce que rend la casse normale du bloc
(et la copie du double drop du musée, qui va désormais dans la liste des drops, pour lui comme pour
la trémie du tracteur) ; il replante avec une graine de la récolte ; sac et coffres pleins, il
s'arrête au lieu de jeter. Invulnérable, il ne meurt que par le vide ou `/kill`, et rend alors son
sac.

Leviers : `DoHyFarmBots.BOT_PRICE` et `REMOTE_PRICE`, `BotRegistry.MAX_PER_PLAYER` (quatre),
`BotZone.MAX_SIDE` (la surface), `FarmBot.HARVEST_PAUSE` (le débit), `FarmBot.MAX_CHESTS`.

## 6 sexvicies. Mines de la Terre — un revenu de territoire, borné par le voyage

Description : `docs/CONTENU_DOHY.md`. Les pays (§ 6 novodecies) ne rapportaient pas d'argent :
« les revenus de territoire n'ont pas été retenus ». Les mines sont ce revenu, demandé par le
joueur, versé à la banque de faction en argent et en minerais, chaque heure de temps réel, hors
ligne compris.

| Rang | Mines | Argent par heure | Minerai par heure | Capture |
|---|---|---|---|---|
| 1 | 47 (29 mines, 2 cheminées, 16 champs) | 1 500 $ (3 000 pour un champ) | 6 blocs (2 pour une cheminée) | 5 min |
| 2 | 100 (62 mines, 7 cheminées, 31 champs) | 800 $ (1 600) | 3 blocs (1) | 3 min |
| 3 | 98 (97 mines, 1 cheminée) | 400 $ | 2 blocs (1) | 2 min |

Les champs de pétrole et de gaz ne rendent pas d'objets (ni barils ni gaz en bouteille) : leur
argent double. Les blocs de minerai rendent ce que rendrait la pioche en diamant sans fortune ;
une cheminée de kimberlite est plafonnée à 1 ou 2 diamants par heure (un diamant vaut 1 000 $).

**Ce que ça donne.** Trois mines de rang 3 près de chez soi : 1 200 $ par heure, 28 800 $ par jour
et 144 blocs de minerai, pour trois balises (75 000 $) remboursées en moins de trois jours. Dix
mines de tous rangs : ~8 000 $ par heure, ~190 000 $ par jour, une heure d'activité du milieu de
partie (§ 3). **Toutes** (245) : 238 500 $ par heure, 5,7 M par jour et 566 blocs de minerai par
heure — cinq à six heures de jeu de fin de partie chaque jour, la récompense de qui a fait le tour
du monde.

**Ce qui le borne**, dans l'ordre :

- **le voyage** : la carte fait 40 000 blocs de tour (111,952 blocs par degré) ; chaque mine
  demande d'y aller, puis 2 à 5 minutes sur place, et une balise de 25 000 $ ;
- **la guerre** : chaque mine prise laisse un grief à la nation de sa région (5 à 12 selon le
  rang ; un pays en vaut 25) et grossit la banque qu'elle convoite ; un assaut réussi reprend la
  dernière mine de sa région et emporte une part de la banque, que les mines remplissent ;
- **le coffre de la banque** : 54 cases. Une semaine d'absence avec dix mines de fer de rang 1, c'est
  10 000 blocs : le coffre en garde 3 456, le reste est perdu. Les minerais ne s'accumulent pas
  sans fin ;
- **l'absence** : une semaine au plus est rattrapée ; au-delà, la mine ne produit plus ;
- **la pression de vente** (§ 6) : le fer, le cuivre et l'or bruts sont au tier `FOUND` (S₀ = 64,
  plancher 35 %) ; vendre la production d'une semaine d'un coup en écrase le prix. Les minerais
  servent d'abord à fabriquer (NTM, Create), l'argent est le revenu.

**Pas de boucle** : la balise coûte 25 000 $ et n'est jamais rendue par la capture ; une mine ne
produit rien de plus qu'elle-même ; deux factions de joueurs ne se disputent pas une mine.

Leviers : `EarthMines.moneyPerHour`, `blocksPerHour`, `captureSeconds`, `MAX_HOURS` (la semaine),
`DoHyMines.BEACON_PRICE`, `FactionVault.SLOTS`, et le grief (`EarthMines.grief`).

## 6 septvicies. La riposte contre les nations — ce que rend une place forte

Règles : `docs/FACTION.md`, « La riposte contre les nations (22l-2) ». Ce lot ne crée pas de
nouvelle source d'argent : il rend ce qu'on t'a pris, et rend les nations plus dures à battre.

**La restitution sort de son trésor.** Ce qu'une nation rend, c'est ton argent, qui dormait dans son
trésor depuis son pillage (il ne paie que ses recrues, ses soldats engagés, ses missiles et ses
réparations). Elle rend au plus ce qu'elle a ; le reste reste dû. Le butin de 30 % se prend ensuite
sur ce qui reste : une nation de 70 000 $ qui te rend 30 000 $ ne te laisse plus que 12 000 $ de
butin, au lieu de 21 000. La chute rapporte donc le plus quand on ne t'a rien pris — et quand on t'a
pris, elle te remet d'abord à flot.

**La contre-offensive ne se farme pas.**

- Une nation **vaincue se relève une semaine** : pas de nouvelle guerre contre elle avant.
- Chaque chute ampute son trésor de 40 % (30 % pour toi, 10 % en fumée), et il ne se reconstitue
  que de 1 % de son trésor de départ par heure (plus ses pays) : le butin suivant est maigre.
- **Déclarer coûte** : la nation riposte sur ta base (son assaut, à l'heure que tu fixes, peut
  te piller de nouveau), et chaque guerre déclarée compte 5 points de puissance deux semaines ;
  au-delà de 50, les nations s'allient.
- Une trêve ne se rompt que si elle te doit quelque chose.

**La coalition, en chiffres.**

| | Une nation seule | Une coalition |
|---|---|---|
| Soldats à l'assaut | 8 à 24 | + 4 à 10 de l'alliée (120 $ chacun sur son trésor) |
| Repris sur un assaut réussi | 1 pays, 1 mine | 2 pays, 2 mines (chacune ceux de sa région) |
| Sa place forte | selon son armée | + la moitié de l'armée de l'alliée |
| Ce que rend sa chute | ce qu'elle t'a pris | ce que les deux t'ont pris |

**Ta puissance**, sur trois parties types :

| Partie | Banque | Pays | Mines | Claims | Victoires | Puissance |
|---|---|---|---|---|---|---|
| Début | 20 000 $ (5) | 0 | 0 | 8 (2) | 0 | **7** |
| Milieu | 300 000 $ (15) | 2 (10) | 1 (5) | 25 (6) | 2 (6) | **42** |
| Fin | 3 M$ (25) | 6 (25) | 4 (20) | 40 (10) | 5 (15) | **95** |

Les coalitions arrivent au milieu de partie, quand la faction tient des terres sur la Terre et a
déjà battu des assauts : pas avant. Une guerre déclarée (+5) peut faire passer le seuil.

**L'IA qui apprend** rend chaque nation plus dure au fil des assauts, sans la rendre imbattable :
ses espions voient au plus quatre dixièmes de plus de tes pièges (une nation rusée les voit déjà
presque tous), sa troupe ne change que de quelques soldats (un quart des fantassins, au plus), et
déplacer ton coffre de plus de 48 blocs efface la carte de ses morts. Varier ses défenses paie :
la leçon suit la cause qui a tué le plus, chaque assaut comptant moitié moins au suivant.

Leviers : `WarStrategy.BEATEN_MS` (la semaine de la vaincue), `COALITION_AT`, `DISSOLVE_AT`,
`PACT_MS`, `CONTINGENT_MIN` et `CONTINGENT_MAX`, `threat` (les poids), `WarData.Lessons` (`DEATHS`,
`MOVED`, `insight`, la leçon : trois morts et plus du tiers), `Siege.compose` (ce que change une
leçon), le poids des tourelles dans `Siege.requestPlan`.

## 6 octovicies. Technologies de la nation — ce que coûte un palier

Règles : `docs/NATION.md`, chapitre 23. Tranché au lot 23i (2026-11-23) : **les chiffres des lots
23b et 23c restent**, parce que les trois limites d'un palier (les points, l'argent, les pièces)
tombent au même moment de la partie ; ce qui change, c'est **où l'on livre les pièces**. Le calcul
se refait avec `tools/tech_balance.py` (avec le jar de NTM NEXT pour les composants) :

```bash
python3 -I tools/tech_balance.py <mods>/hbm-neoforge-1.0.5-mc26.2.jar
```

**Les points.** Un laboratoire fait 3 600 points par heure de marche. Dans un domaine, un palier
remplace le bonus du précédent ; d'un domaine à l'autre, ils s'ajoutent : la vitesse de recherche
monte à +45 % (Industrie V +10, Nucléaire VI +15, Espace VI +20), l'apport des pays à +110 % (100 %
au plus, +10 % au Gouvernement V) : ×3,04 au plus fort, et trois laboratoires.

| Palier | Points | 1 labo, ×1 | 2 labos, ×1,25 (5 pays) | 3 labos, ×3,04 | Argent | Au revenu du moment |
|---|---:|---:|---:|---:|---:|---|
| II | 1 500 | 25 min | 10 min | 3 min | 25 k | 1 h à 25 k/h |
| III | 6 000 | 1,7 h | 40 min | 11 min | 100 k | 4 h à 25 k/h |
| IV | 20 000 | 5,6 h | 2,2 h | 36 min | 500 k | 2,5 h à 200 k/h |
| V | 60 000 | 16,7 h | 6,7 h | 1,8 h | 2 M | 2 h à 1 M/h |
| VI | 180 000 | 50 h | 20 h | 5,5 h | 10 M | 10 h à 1 M/h |

L'Espace a un cran d'avance (son I coûte un II, son VI 360 000 points et 20 M). Tout l'arbre des
six domaines nouveaux : **1 605 000 points et 75,75 M $**. Un joueur seul dont le laboratoire ne
manque jamais de recherche (un laboratoire, deux à 48 h de jeu, trois à 72 h — ce que demandent les
étapes du Gouvernement III et V) en vient à bout en **~127 h de jeu** ; au plus fort des bonus, les
points de tout l'arbre se font en 49 h de marche. Vérifié en jeu (lot 23i) : tout l'arbre acquis,
×1,45 sans carte de la Terre, trois laboratoires, trois recherches en parallèle.

**L'argent arrive au même moment.** Au revenu du paragraphe 3, les paliers II et III des six
domaines (750 k) se paient dans les quarante premières heures, les IV (3 M) entre 40 et 80 h, les
V (12 M avec l'Espace IV) vers 100 h, les VI (60 M avec l'Espace V et VI) au mois 3, quand le
revenu passe le million par heure : la Box Endium (150 M) et l'autosell (500 M) restent devant.
Points et argent finissent ensemble vers 130 à 200 h : **un domaine fini par mois de saison**, pas
plus tôt.

**Les pièces montent par composants, pas par temps de machine.** Ramenées à leurs composants par
les recettes par défaut de NTM NEXT :

| Palier | Pièces (cas courant) | Composants | Machines |
|---|---|---|---|
| II | 32 plaques d'acier, 16 bobines de cuivre | — | presse, établi |
| III | 16 circuits intégrés, 16 condensateurs | 64 puces, 16 condensateurs, 64 PCB | 6 min |
| IV | 16 circuits militaires, 32 micropuces | 288 puces, 64 condensateurs, 128 PCB | 16 min |
| V | 8 circuits polyvalents, 8 unités de contrôle | 384 puces, 448 condensateurs, 128 au tantale, 32 puces bismoïdes | 24 min |
| VI | 4 processeurs quantiques, 4 horloges atomiques | 60 puces, 64 puces bismoïdes, 16 puces quantiques | 17 min |

Le temps de machine (assembleuse et soudeuse) reste de quelques minutes : ce qui coûte, ce sont les
matières (polymère, silicium, niobium, tantale, puis bismuth, BSCCO, hélium 4) et les machines qui
les font — c'est-à-dire la progression de NTM elle-même. Le VI demande moins de composants que le V,
mais des composants de fin de partie. L'Industrie III (16 tubes à vide) et l'Agriculture III
(16 moteurs) sont plus légères que les autres III : la soudeuse des circuits intégrés n'arrive
qu'avec l'Industrie III, l'Agriculture III ne demande que l'Énergie II (`tools/tech_crafting.py`).

**Pourquoi rien ne bouge.** Baisser les points ferait finir l'arbre avant la fin du mois 2, quand
l'argent manque encore ; les monter laisserait les laboratoires seuls juges de la progression, alors
que la fin de l'arbre est déjà tenue par les composants de fin de partie. L'apport des pays
plafonne vite (vingt pays, deux semaines de conquête) : il récompense la conquête sans la rendre
obligatoire.

**Ce qui change : les pièces se livrent au laboratoire.** Une recherche les prend sur le joueur,
puis dans les laboratoires chargés de sa nation ; un entonnoir, un convoyeur ou un tuyau d'objets
de NTM les y amène depuis la chaîne qui les fabrique. Le laboratoire garde 18 piles (le plus gros
palier demande deux sortes de pièces, une pile de chaque au plus : de quoi en préparer neuf
d'avance), ne prend que les pièces des paliers et ne se vide pas : ni un tuyau ni
un entonnoir n'en tirent quoi que ce soit, il ne sert pas de coffre.

Leviers : `data/tech/*.json` (`cost` : `points`, `money`, `items`), `data/research_lab.json`
(`points_per_hour`, `buffer_points`, `country_percent`, `capital_percent`, `country_cap_percent`),
`ResearchLabBlockEntity.PART_SLOTS`.

## 6 novovicies. Niveau global — le barème des jalons (2026-11-23)

Outil : `python3 -I tools/global_level.py`. Un niveau global vaut 500 XP ; chaque niveau ajoute
35 % aux récompenses des contrats et à l'argent du jour du spawn, et tous les cinq niveaux une prime
(50 000 $ fois le rang du palier).

| Jalon | XP globale | Au plus |
|---|---|---|
| Contrat du jour | 15 | 3 par jour |
| Contrat de la semaine | 250 | 1 par semaine |
| Commande de trixium | 15 | 1 par jour |
| Niveau de métier | 20 | 4 métiers × 100 niveaux : 8 000 |
| Don au musée | 100 | 36 pièces : 3 600 |
| Palier de collection | tête 10 → 130 (paliers 1 à 10), queue 150 → 290 (+10 par cran) | 3 795 par objet mené au bout |
| Prestige de collection | 500 | 5 par objet |
| Blocs de masse (20) | **aucune** (ni paliers ni prestige) | — |

**Ce qui a changé.** La queue des paliers montait de 170 à **9 390** (×1,33 par cran) alors que
ses seuils ne montent que de ×1,11 : au palier 24 d'une courbe `FOUND`, un objet récolté valait
cinquante fois l'XP d'un objet du palier 9, et un seul palier dix-neuf niveaux globaux. Avec la
corne du Dancarok sur un bloc de masse (100 000 blocs par heure, § 1), trois heures menaient une
collection au bout : **37 815 XP, 75 niveaux**, une récompense de contrat multipliée par 27, et
chaque prestige rendait le tout, la collection repartant à zéro. Les blocs de masse ne donnent plus
d'XP globale (`global_xp_disabled` dans `collections.json`), la queue monte de dix en dix, et un
objet mené au bout rapporte 3 795 XP au lieu de 37 815. La tête ne change pas.

**Le rythme.** Pour un joueur seul à 20 h par semaine (§ 3), tous les contrats faits, les quatre
métiers à parts égales, le musée rempli au fil de la saison, et pour les collections un modèle
grossier (trois objets qui avancent ensemble par heure de jeu, sur un roulement de quarante) :

| Semaine | Contrats | Métiers | Musée | Collections | Niveau | Récompense des contrats |
|---|---|---|---|---|---|---|
| 1 | 670 | 1 360 | 200 | 650 | 5 | ×2,75 |
| 4 | 2 680 | 2 400 | 900 | 1 187 | 14 | ×5,9 |
| 8 | 5 360 | 3 200 | 1 800 | 1 494 | 23 | ×9,05 |
| 16 | 10 720 | 4 240 | 3 600 | 2 034 | 41 | ×15,35 |

Le jeu ordinaire ne touche pas la queue des paliers en une saison (le palier le plus haut du
modèle est le septième) : le nouveau barème ne change rien à ce rythme, il ferme les fontaines.
Au niveau 41, les contrats rapportent ~4,6 M par semaine, moins du quart du revenu attendu au
mois 4 (1 M/h, § 3) ; en semaine 1 (du niveau 0 au niveau 5), ils pèsent autant que la vente,
~0,5 M chacun : c'est le rôle qu'on leur donne, structurer les premières soirées. **À surveiller** : si le booster ×2 tombe en
semaine 1, c'est `money_base` des contrats qu'il faut baisser, pas l'XP.

Leviers : `data/collections.json` (`rewards_per_tier[].global_xp`, `prestige.global_xp`,
`exceptions[].global_xp_disabled`), `data/contracts.json` (`global_xp` des quotidiens, de l'hebdo
et de la commande de trixium), `data/museum.json` (`global_xp_per_donation`), `JobApi`
(20 par niveau de métier), `ContractApi` (500 par niveau, +35 %).

## 6 trigesies. Kits — ce que vaut un kit (2026-11-23)

Les kits (`PALAMOD.md` § 43) ne doivent ni remplacer le début de partie ni devenir un revenu : le
kit de départ fait gagner les deux premières soirées, les kits de grade donnent une petite raison
de revenir chaque semaine. Les valeurs « pour le joueur » sont celles des autres sections : une box
rend de 80 à 95 % de son prix (§ 6 quater, ~85 % ici), une potion d'XP de métier la moitié du sien
(§ 6 duovicies). Steaks, torches, pommes et carottes dorées, outils et armures **ne se vendent
pas** au shop (absents du catalogue) : ils n'apportent pas un dollar.

| Kit | Délai | Prix boutique | Valeur pour le joueur | Par mois (valeur) | Part du prix par mois |
|---|---|---|---|---|---|
| Départ | une fois | 100 k de clé, 10 k $, l'équipement de fer | ~95 k et 10 k $ | — | — |
| Joueur | 24 h | rien qui se vende | ~10 min de récolte par jour | — | — |
| Héros | 7 j | 220 k | ~145 k (clé 85 k, potion 60 k) | ~0,62 M | 6,2 % de 10 M |
| Légende | 7 j | 1,3 M | ~0,97 M (clé 850 k, potion 120 k) | ~4,2 M | 4,2 % de 100 M |
| Divinité | 7 j | 5,6 M | ~4,5 M (clé 4,25 M, deux potions 240 k, pomme enchantée 15 k) | ~19 M | 1,9 % de 1 G |
| Premium | 7 j | 220 k | ~145 k | ~0,62 M les 30 jours | 4,1 % de 15 M |

- **Le kit de départ** vaut ~105 k : environ quatre jours des trois contrats quotidiens au niveau
  0 (~27 k par jour, § 6 novovicies), le cinquième de ce que la vente rapporte la première semaine
  (~0,5 M). L'armure et les outils de fer épargnent la première heure de minage, sans plus : le
  PalaMod commence au-delà.
- **Les kits de grade** rendent de 2 à 6 % de la valeur du grade par mois : un grade ne se
  rembourse pas par ses kits (seize mois pour Héros), il reste du confort (§ 6 quatervicies). Un
  Divinité qui cumule tout (joueur, Héros, Légende, Divinité, Premium) reçoit ~5,8 M de valeur par
  semaine, l'équivalent de six heures de revenu en fin de partie (1 M par heure, § 3).
- **Pas de boucle** : un kit est lié au joueur et à l'horloge réelle ; ce qu'il donne n'achète
  rien qui le fasse revenir plus vite. Un ancien joueur qui n'a jamais pris le kit de départ le
  prend une fois, comme un nouveau.

Leviers : `data/kits.json` (contenu, délais, grades), relu au démarrage du monde.

## 6 untrigesies. Le chanvre de NTM NEXT (2026-11-23)

Une culture comme une autre : un champ de chanvre doit rapporter le revenu horaire du tier FARM
(18 000 $/h, § 1), pas plus. Une couronne repousse en une dizaine de minutes ; un joueur qui
tient un grand champ en casse environ 600 par heure. Elles rendent ensemble 600 fleurs, 1 800
fibres et 900 graines, et le revenu se partage entre les trois :

| Objet | Par heure | Part du revenu | Débit retenu (`rates.csv`) | Prix |
|---|---|---|---|---|
| Fibre | 1 800 | ~50 % | 3 600 | 5 $ |
| Graines | 900 | ~30 % | 2 600 | 6 $ (vente seule) |
| Fleur | 600 | ~17 % | 3 600 | 5 $ (achat 20 $) |
| Toile (4 fibres) | — | — | 900 | 20 $ |

- 600 × 5 + 1 800 × 5 + 900 × 6 = **17 400 $/h**, sous la cible : le chanvre ne bat pas les
  céréales, il les complète (et donne en plus de l'XP de Fermier, 6 par couronne).
- **Les graines ne s'achètent pas** : fourrage, elles feraient une pompe à crème (quatre graines
  achetées 28 $ au plus bas du cours, 4 × 28 × 0,7 = 78 $, pour une crème revendue 100 × 1,4 =
  140 $). `tools/check_agri_prices.py` les compte désormais dans l'élevage, comme la toile.
- **La toile** vaut ses quatre fibres : la tisser ne crée pas de valeur, elle sert au papier et aux
  tableaux. Le papier et les tableaux ne se vendent pas.
- **La fibre en ficelle** (1 pour 1) ne rapporte rien : la ficelle vaut 1 $, la fibre 5 $.
- Le biogénérateur tire 400 FE d'une graine comme d'une céréale : les graines (6 $) sont le
  combustible le moins cher de la ferme, sans arbitrage puisqu'elles ne s'achètent pas.

## 6 duotrigesies. Le calendrier de l'Avent — ce que vaut décembre (2026-11-24)

Un cadeau de saison : il doit faire plaisir chaque jour sans devenir un revenu, et le grand cadeau
récompenser la régularité. Valeurs « pour le joueur » des autres sections : une clé Améthyste
~85 k, une Saharia ~850 k (§ 6 quater), une potion d'XP de métier ~60 k (§ 6 duovicies), une
pépite d'endium 40 k (prix de base du catalogue) ; les objets de Noël (cadeaux, lucky blocks de
Noël, lait chaud, sapin, hache, pierre) n'ont pas de prix de revente et ne comptent pour rien
ici, comme les lucky blocks (§ 6 tervicies).

| Ce que donnent les 24 cases | Valeur |
|---|---|
| Argent liquide (5, 13, 23, 24 décembre) | 100 000 $ |
| Deux clés Améthyste (6 et 18) | ~170 k |
| Deux potions d'XP de métier (10 et 19) | ~120 k |
| Une pépite d'endium (20) | ~40 k |
| Lingots (4) | ~4 k |
| **Total** | **~0,43 M** |
| Le grand cadeau (une clé Saharia) | ~0,85 M |

- **~0,43 M sur le mois**, ~18 k par jour : moins qu'une journée de contrats au niveau 0
  (~27 k, § 6 novovicies), une demi-heure de revenu en fin de partie (1 M par heure, § 3). Le grand
  cadeau double la mise pour qui vient chaque jour.
- **Le rattrapage à 25 000 $** coûte plus que ce que rendent la plupart des cases : il ne vaut que
  pour les clés (~85 k), les potions (~60 k), la pépite (~40 k), les 50 000 $ du 23 et les 25 000 $
  du 24 — et pour le grand cadeau, qui exige les vingt-quatre. Manquer cinq jours et tout rattraper
  coûte 125 000 $ : le grand cadeau reste rentable (~0,85 M), sans rendre l'oubli gratuit.
- **Pas de boucle** : le calendrier est lié au joueur et à la date réelle ; rien de ce qu'il donne
  n'ouvre une case plus tôt. Une saison ouverte ne se rouvre pas (l'attachement garde l'année).

Leviers : `data/advent.json` (contenu des cases, grand cadeau, `catch_up_price`), relu au
démarrage du monde.

## 6 tritrigesies. La garnison — ce que coûte une armée (2026-11-24)

Description : `docs/FACTION.md` (22n). Une dépense de milieu et de fin de partie : elle doit
coûter assez pour qu'on la choisisse, et rendre assez (la base tenue, l'escorte) pour qu'on la
garde. Tout passe par la banque de la nation, jamais par la bourse du joueur.

| Ce qu'on achète | Prix | Par jour |
|---|---|---|
| Fantassin | 20 000 $ | 2 000 $ |
| Archer | 25 000 $ | 2 500 $ |
| Médecin | 35 000 $ | 3 500 $ |
| Capitaine (un seul) | 80 000 $ | 8 000 $ |
| Caserne niveau 2 (8 places) / 3 (12 places) | 100 000 $ / 300 000 $ | — |
| Équipement diamant / paladium (toute la garnison) | 150 000 $ / 450 000 $ | — |

- **Une première garde** : quatre fantassins, 80 000 $ et **8 000 $ par jour** — moins d'un tiers
  d'une journée de contrats au niveau 0 (~27 k, § 6 novovicies).
- **Une armée complète** (niveau 3 : un capitaine, deux médecins, quatre archers, cinq
  fantassins, en paladium) : ~1,35 M d'installation (350 k de recrues, 400 k de caserne, 600 k
  d'équipement) et **35 000 $ par jour** — une dizaine de minutes du revenu du milieu de partie
  (~190 k de l'heure, § 6 sexvicies), deux minutes de celui de fin de partie (1 M, § 3).
- **La solde ne court que joueur en ligne** : un jour d'absence ne coûte rien. En solo, c'est le
  juste prix : la garnison ne sert que quand tu es là (un assaut ne vient jamais en ton absence).
- **Les morts coûtent leur recrutement** : un assaut qui en tue trois coûte 60 000 à 100 000 $ ;
  la prime des soldats ennemis qu'ils abattent (25 à 400 $) ne rembourse pas une recrue. Le
  médecin et le repos à la caserne évitent l'essentiel des pertes.

**Ce qui le borne** : douze places au plus, la solde de chaque jour joué, la désertion (deux jours
sans solde, un soldat par jour), les morts, et la banque sous scellé pendant un assaut (ni
recrue, ni solde, ni équipement).

**Pas de boucle** : un soldat ne rapporte rien qu'un golem de fer ne rapporte (les monstres qu'il
tue laissent leur butin, sans expérience) ; il ne mine, ne récolte ni ne vend rien.

Leviers : `GarrisonRole` (prix, solde, vie, dégâts), `GarrisonTier` (multiplicateurs, prix),
`Garrison.CAPACITY` et `LEVEL_COST`, `Garrisons.PATIENCE` (jours avant désertion), `NEAR`/`FAR`
(rayon de déploiement), `REST_HEAL`.

## 6 quatertrigesies. Le gardien des cristaux — ce que vaut un combat (2026-11-24)

Description : `docs/PALAMOD.md` § 18. Le butin est celui de l'original : **de 0 à 2 pépites
d'endium** (une en moyenne), plus de 0 à Butin (2,5 en moyenne avec Butin III), et 5 XP. Une
pépite vaut ~40 k au catalogue (§ 6 ter).

- **Ce qu'il coûte** : une Pierre d'Invocation, qui ne manque pas (un filon de minerai par chunk
  dans la dimension, sans points de session), et l'accès à la dimension (Mineur 90).
- **Ce qu'il prend** : douze étourdissements pour six cristaux, et l'étourdissement ne vient que
  de la frappe au sol (15 à 25 % des attaques selon l'état), une attaque toutes les 6,5 s : ~66
  attaques à esquiver, **~7 minutes**, puis 1 000 PV à abattre. Le temps des cristaux ne se
  raccourcit pas avec l'équipement.
- **Ce qu'il rend** : ~40 k par combat, ~100 k avec Butin III, soit **~280 k à 700 k de l'heure**
  sans erreur — le revenu du milieu de partie (~190 k, § 6 sexvicies), en dessous de celui de fin
  de partie (1 M, § 3), pour un joueur Mineur 90. Le prix dynamique de la pépite baisse à mesure
  qu'on en vend.
- **Ce qui le borne** : une erreur le reforme (six cristaux, pleine vie) ; un seul à la fois à
  128 blocs ; les pierres se cassent à l'usage.

Leviers : `MinerBoss.Attack` (durées, chances), `STUN_TICKS`, `THORNS`, `ATTACK_DELAY`,
`dropCustomDeathLoot`.

## 6 quinquatrigesies. Graines minérales — ce que rapporte un plant (2026-11-27)

Description : `docs/PALAMOD.md` § 47. Les chiffres de Paladium sont dans la configuration de son
serveur, pas dans le jar : tout est calibré ici, sur la valeur des matières au catalogue (§ 6 ter).

**Ce qui borne la culture, c'est la graine, pas le champ.** La terre labourée ne manque pas ; les
graines, si. Un joueur en reçoit 74 sur toute sa progression (16 + 16 + 16 + 8 + 8 + 4 + 4 + 2,
récompenses de Fermier), et une récolte n'en rend qu'une partie : 0,5 graine en moyenne avec 2
tirages, 0,75 avec 3 (Fermier 50), 1 avec 4 (Fermier 100) ; 0,4 à 0,8 pour l'endium. Une graine
donne donc en moyenne 2 à 4 récoltes avant que sa lignée s'éteigne, sauf au Fermier 100 où les
sept premières se maintiennent (une graine par récolte). Le laboratoire (lot suivant) sera la
source durable de graines.

| Graine | Pousse | Minerai par récolte (F 50 / F 100) | $ par heure et par plant (F 50 / F 100) | Ce que rendent les graines données, au niveau du déblocage |
|---|---|---|---|---|
| Améthyste | 30 min | 5,6 / 7,5 | 340 / 450 | ~120 lingots (~3,6 k) |
| Titane | 45 min | 5,6 / 7,5 | 340 / 450 | ~120 lingots (~5,4 k) |
| Paladium | 1 h | 3,4 / 4,5 | 240 / 320 | ~215 lingots (~15,5 k) |
| Paladium vert | 1 h 30 | 2,1 / 2,8 | 700 / 930 | ~67 lingots (~34 k) |
| Findium | 1 h 30 | 2,1 / 2,8 | 560 / 750 | ~67 (~27 k) |
| Trixium | 3 h | 1,8 / 2,4 | 480 / 640 | ~29 (~23 k) |
| Invoker | 3 h | 1,8 / 2,4 | 1 200 / 1 600 | ~29 pierres (~58 k) |
| Endium | 6 h | — / 0,4 | — / 2 700 | ~4 pépites (~160 k) en ~60 h de pousse |

Les plants poussent **chargés** (sauf les graines hors ligne, 5 à 15 % des graines récoltées) :
dans les claims tenus chargés (§ 22k de `FACTION.md`), ils poussent sans le joueur, comme le blé,
mais la récolte reste à la main. Le prix dynamique fait le reste : paladium vert, findium,
trixium et Pierre d'Invocation ont un S₀ de 64, l'endium de 8 ; vendre une saison de récolte d'un
coup en fait baisser le cours.

**À surveiller** : si un champ de graines au Fermier 100 grossit trop (les lignées critiques
fluctuent), le levier le plus doux est le poids de la graine dans la liste (`MineralSeed`), puis
le nombre de tirages (`MineralSeed.draws`).

Leviers : `MineralSeed` (pousse, quantités, poids, niveaux, récompenses), `SeedSpeed`
(facteurs, chances), `SeedTraits.offlineChance`.

## 6 sexatrigesies. Laboratoire du botaniste — ce que rapporte un pot (2026-11-27)

Description : `docs/PALAMOD.md` § 48. Comme pour les graines minérales, les chiffres de Paladium
sont dans la configuration de son serveur ; tout est calibré ici.

**Un pot rapporte surtout de l'XP de Fermier, et demande de la présence.** La plante ne compte
son temps que si son maître est à moins de 48 blocs, et réclame quatre fois dans sa vie (un
besoin par stade de pousse, 90 secondes pour répondre). Ce que rapporte un pot, besoins remplis :

| Plante | Vie (3 fleurs) | XP (3 fleurs + 4 besoins) | XP par heure de présence | Récolte de la vie |
|---|---|---|---|---|
| Blé de fer | 40 min | 3 × 60 + 4 × 15 = 240 | ~360 | ~4,5 blé, ~13,5 pépites de fer (~1,5 lingot) |
| Givrelune | 41 min | 3 × 70 + 60 = 270 | ~395 | ~9 boules de neige, ~4,5 glace, ~4,5 glowstone |
| Corail des sables | 45 min | 3 × 80 + 60 = 300 | ~400 | ~9 sable, ~10,5 pépites d'or (~1,2 lingot), ~1,5 cactus |

Un besoin raté coûte une minute et ses 15 XP. Pour comparer : un plant d'améthyste rapporte
60 XP par demi-heure (120 par heure) sans rien demander, mais il faut en avoir les graines.

- **Au niveau 15**, un niveau de Fermier vaut 100 × 15^1,6 ≈ 7 600 XP : quatre pots (ceux des
  récompenses) en donnent ~1 500 par heure de présence, une dizaine ~3 600.
- **Les graines** : une plante en rend 1,5 en moyenne ; replantées, elles multiplient le stock par
  1,5 à chaque vie (deux graines deviennent une dizaine en quatre vies, ~3 h). Ce n'est donc pas la
  graine qui borne le laboratoire, c'est le **nombre de pots** (6 terre cuite et 1 terre l'un) et
  surtout l'**attention** : avec vingt pots, on répond à un besoin toutes les minutes.
- **La récolte** vaut peu au catalogue (fer, or, glowstone en petites quantités) : c'est voulu, la
  valeur du laboratoire est l'XP et, au lot 2b, les mutations à la floraison.

**À surveiller** : si un mur de pots devient une ferme d'XP sans effort, le levier le plus doux est
le temps de réponse (`Need.TIMEOUT`), puis l'XP par besoin (`Mutation.NEED_XP`), puis la portée
(`BotanistPotBlockEntity.RANGE`).

Leviers : `Mutation` (durées, XP, récoltes, besoins), `Need` (délai, retard), `Mutation.HARVESTS`,
`WILT_TICKS`, `GONE_TICKS`, `SEEDS_MIN` / `SEEDS_MAX`.

## 6 septtrigesies. Mutations du botaniste — ce que vaut une plante rare (2026-11-28)

Description : `docs/PALAMOD.md` § 49. Les niveaux, chances, durées du scanner et XP de JobsReborn
sont dans la configuration de son serveur : tout est calibré ici, par rareté (`Rarity`).

| Rareté | Fermier | Mutation par floraison | Une mutation par vie (3 fleurs) | XP de découverte | Nibblers par besoin |
|---|---|---|---|---|---|
| Commune | 10 | 8 % | 22 % (une vie sur 4,5) | 150 | — |
| Rare | 25 | 5 % | 14 % (une sur 7) | 300 | 1 |
| Épique | 45 | 3 % | 9 % (une sur 11,5) | 800 | 2 |
| Légendaire | 70 | — | — | 2 000 | 3 |

Une fleur mutée récoltée met fin à la plante (sans graines rendues), d'où au plus une mutation par
vie : 1 − (1 − p)³. Ce que rapporte un pot, besoins remplis (vie = bourgeon + fleur + deux
refloraisons ; XP = 3 fleurs + 4 besoins de 15) :

| Plante | Vie | XP de la vie | XP par heure de présence |
|---|---|---|---|
| Communes (lot 2a) | 40 à 45 min | 240 à 300 | ~360 à 400 |
| Luminelle, Mèche-épine | 49 min | 3 × 100 + 60 = 360 | ~440 |
| Duvetine | 48 min | 360 | ~450 |
| Lys chantant, Fleur solaire | 50 min | 360 | ~430 |
| Cosse fumante | 51 min | 360 | ~425 |
| Gueule de jade, Aurelys | 58 min | 3 × 160 + 60 = 540 | ~560 |
| Fleur des miasmes | 59 min | 540 | ~550 |
| Racine-mère, Arcanium | 73 min | 3 × 260 + 60 = 840 | ~690 |
| Orchidée de braise | 74 min | 840 | ~680 |

- **Le temps d'une mutation**, pour un pot : ~3 h de présence pour qu'une commune donne une rare
  (4,5 vies de ~42 min), ~5,7 h d'une rare à l'épique, ~11 h d'une épique à la légendaire. Les
  pots travaillent en parallèle, mais une plante nouvelle arrive en **une seule graine** : il faut
  la replanter (1,5 graine par vie) avant d'en remplir ses pots. Simulé (2 000 parties, toujours
  la graine la plus rare dans chaque pot libre, un climat) : une première légendaire vient en
  **~5 h de présence avec dix pots** (3 à 7,5 h pour huit parties sur dix), ~6,5 h avec cinq,
  ~4 h avec vingt.
- **Le vrai verrou est le niveau** : la légendaire se plante au Fermier 70, soit ~2,4 M d'XP de
  Fermier cumulée depuis le niveau 1 (~160 k au 25, ~740 k au 45). Le laboratoire (~500 XP par
  heure et par pot) y contribue, il ne suffit pas à lui seul.
- **L'XP de découverte** est un bonus, pas un moteur : un niveau de Fermier vaut 100 × N^1,6 XP,
  soit ~17 200 au niveau 25, ~44 200 au 45 et ~89 600 au 70 ; une découverte en vaut 2 % environ
  (300, 800, 2 000). Les quinze découvertes rapportent 3 × 150 + 6 × 300 + 3 × 800 + 3 × 2 000
  = 10 650 XP en tout.
- **Le scanner** coûte un charbon par scan (15 s pour une plante connue, 45 s pour une
  découverte) : négligeable, il borne seulement le rythme (une mutation à la fois par scanner).
- **Les récoltes** restent modestes au catalogue : la racine-mère donne ~7,5 lingots de paladium
  par vie (~540 $ au prix du chapitre économique, ~72 $ le lingot), l'aurelys ~27 pépites et
  ~4,5 lingots d'or, l'arcanium ~27 lapis. La valeur du laboratoire reste l'XP de Fermier, et la
  collection du codex.
- **Les nibblers** rendent un besoin plus long à remplir (les attraper au filet, puis les
  relâcher), pas plus rare : ils comptent comme un besoin parmi les autres de la plante.

**À surveiller** : si les légendaires arrivent trop vite (un mur de pots de rares), le levier le
plus doux est la chance de muter des rares et des épiques (`Rarity`), puis l'XP par fleur des
légendaires (`Mutation`). Si elles n'arrivent jamais, c'est la chance des épiques (3 %) qu'on
relève d'abord.

Leviers : `Rarity` (niveau, chance, XP de découverte, nibblers), `Mutation` (durées, XP, récoltes,
besoins, cibles), `GeneScannerBlockEntity.KNOWN_TICKS` / `DISCOVERY_TICKS`, `NetItem.CAPACITY`.

## 6 octotrigesies. Centrifugeuse, réserve et centre de contrôle — ce que coûte une mutation (2026-11-28)

Description : `docs/PALAMOD.md` § 50. Les objets de centrifugation, l'XP de la réserve, les
boosts et les améliorations de JobsReborn sont dans la configuration de son serveur : tout est
calibré ici.

**La centrifugeuse change de l'argent et des graines en mutations.** Une centrifugation prend une
graine de mutation et un objet par case ; sa chance `c` est la somme de celles des six cases. Elle
réussit avec `c` (une mutation inconnue), sinon rend la graine une fois sur deux : elle use
(1 + c) / 2 graine en moyenne. La mutation inconnue passe au scanner, qui en tire une plante au
hasard parmi celles que le joueur peut planter (§ 49) :

| Fermier | Plantes à tirer | Rare | Épique | Légendaire |
|---|---|---|---|---|
| 25 à 44 | 9 | 67 % | — | — |
| 45 à 69 | 12 | 50 % | 25 % | — |
| 70 et plus | 15 | 40 % | 20 % | 20 % |

Les objets : 1 % par case pour les objets bon marché (redstone, glowstone, lapis, émeraude, poudre
d'os, déchet de mutation), 2 % l'améthyste, 3 % le titane, 5 % le paladium, 8 % le diamant, 10 % le
paladium vert, 20 % l'endium organique. Une case ne comptant qu'une fois, c'est la qualité de
l'objet qui fait la chance, pas la quantité. Six cases, aux prix du chapitre économique :

| Six cases de | Chance | Coût | Une rare au 25 | Une épique au 45 | Une légendaire au 70 |
|---|---|---|---|---|---|
| Redstone | 6 % | ~6 $ | 25 essais, 13 graines | 67 essais, 36 graines | 83 essais, 44 graines |
| Paladium | 30 % | ~430 $ | 5 essais (~2 200 $), 3,3 graines | 13 essais (~5 800 $), 9 graines | 17 essais (~7 200 $), 11 graines |
| Paladium vert | 60 % | 3 000 $ | 2,5 essais (~7 500 $), 2 graines | 6,7 essais (~20 000 $), 5,3 graines | 8,3 essais (~25 000 $), 6,7 graines |
| Endium organique (cinq) | 100 % | cinq pépites d'endium (~200 000 $) | 1,5 essai | 4 essais | 5 essais (~1 M$) |

- **Comparé au pot** (§ 6 septtrigesies) : par la floraison, une commune donne une rare en ~3 h de
  présence, et la première légendaire vient en ~5 h avec dix pots. Au Fermier 70, la centrifugeuse
  au paladium la donne pour ~11 graines et ~7 200 $ ; dix pots de communes rendent ~21 graines par
  heure de présence, ~7 de plus qu'il n'en faut pour les replanter, soit ~1 h 30 de présence au
  lieu de ~5 h. C'est le raccourci voulu de la fin du jeu, payé en graines et en argent.
- **Le vrai verrou reste le niveau** : le scanner ne tire qu'une plante que le joueur peut planter.
  La centrifugeuse accélère le codex (XP de découverte une fois par plante, § 6 septtrigesies), pas
  l'XP de Fermier : elle ne rapporte pas d'XP, et la graine centrifugée n'est pas plantée (~240 à
  840 XP la vie).
- **L'endium organique** (graine minérale du Fermier 100, § 47) donne la seule graine boostée : un
  luxe, une pépite valant ~40 000 $.
- **Le temps** : dix secondes par centrifugation, puis 15 à 45 s de scan : la machine ne borne pas.

**La réserve** rapporte une fois 50, 100, 250 ou 600 XP par plante : 3 × 50 + 6 × 100 + 3 × 250 +
3 × 600 = **3 300 XP** pour les quinze, ~4 % d'un niveau de Fermier au 70. Dix graines par plante,
150 au plus, gardées à la mort : un coffre sûr pour les graines rares, pas un stock.

**Le centre de contrôle** :

- **Le boost** (5 000 $ et quatre poudres d'os, un par jour et par module) : pendant 30 minutes, la
  graine et le bourgeon poussent × 1,5, soit jusqu'à 15 minutes de pousse gagnées par pot du
  module, et la floraison mute avec 2 points de plus : 10 % au lieu de 8 % pour une commune, 7 au
  lieu de 5 pour une rare, **5 au lieu de 3 pour une épique** (le gain le plus fort). 5 000 $,
  c'est douze minutes de revenu du début de partie (24 000 $ par heure, § 3).
- **Les améliorations** (+10 % de pousse par niveau, trois niveaux) :

| Niveau | Fermier | Coût | Construction | XP à la fin | En revenu (§ 3) |
|---|---|---|---|---|---|
| 1 | 25 | 50 000 $, 16 poudres d'os | 1 h | 500 | 2 h du début de partie |
| 2 | 45 | 200 000 $, 16 glowstone, 4 émeraudes | 4 h | 1 500 | 1 h du milieu (200 000 $ par heure) |
| 3 | 70 | 750 000 $, 2 diamants, 8 lingots de paladium | 12 h | 4 000 | 45 min de la fin (1 M$ par heure) |

  Un module au niveau 3 coûte ~1 M$ et 17 h de construction (en temps réel, hors ligne compris) ;
  les trois, ~3 M$. +30 % de pousse sur la graine et le bourgeon, c'est jusqu'à +30 % d'XP par
  heure de présence quand on récolte sans attendre (la fleur, elle, attend sa récolte) : ~+1 500 XP
  par heure pour dix pots.
  C'est un puits d'argent de long terme pour le Fermier, qui rend un peu d'XP (6 000 par module).

**À surveiller** : si les légendaires arrivent trop vite par la centrifugeuse, le levier le plus
doux est la chance du paladium (`Catalysts`), puis le tirage du scanner (uniforme parmi les plantes
à portée). Si les modules au niveau 3 font des pots une ferme d'XP, c'est `GROWTH_PER_LEVEL` ; si le
boost fait muter les épiques trop souvent, `BOOST_MUTATION`.

Leviers : `Catalysts` (objets et chances), `CentrifugeBlockEntity.DURATION` et `SEED_BACK`,
`SeedReserve.LIMIT` et `rewardXp`, `BotanistLab` (`UNLOCK_LEVEL`, `GROWTH_PER_LEVEL`, `BOOST_*`,
`UPGRADE_*`, les objets des coûts).

## 6 novotrigesies. L'Aventurier — ce que rapporte une conquête (2026-11-28)

Description : `docs/PALAMOD.md` § 51. JobsReborn passe le palier, la durée, la difficulté et la
performance à des formules qui sont dans la configuration de son serveur : tout est calibré ici,
sur l'XP des donjons qui existait déjà (600 + 40 par palier, × 0,5 en Facile, × 1,5 en Difficile).

**Terminer** ne change pas pour une note de D à B, et monte de 10 % en A, de 25 % en S. Au palier 50
en Normal : 2 600 XP, 2 860 en A, 3 250 en S.

**Conquérir** rapporte une fois l'XP du palier, au mode de la première victoire :

| | Palier 1 | Palier 50 | Palier 100 | Les cent paliers d'un donjon |
|---|---|---|---|---|
| Facile | +320 | +1 300 | +2 300 | 131 000 |
| Normal | +640 | +2 600 | +4 600 | 262 000 |
| Difficile | +960 | +3 900 | +6 900 | 393 000 |

- **En tout**, un donjon conquis en Normal rapporte 262 000 XP de plus à son métier, soit
  ~1 M$ au cours de l'XP (10 000 XP pour 40 000 $, § 6 duovicies) ; les quatre, ~1 M d'XP
  répartis sur les quatre métiers. C'est ~11 % de l'XP qui mène un métier du niveau 1 au 70
  (~2,4 M), ou environ trois niveaux au 70 (89 600 XP le niveau).
- **À l'heure**, au rythme de quatre paliers (§ 6 nonies, coffre de la note) : le premier passage
  rapporte le double, ~21 000 XP par heure au palier 50 (~26 000 en S) et ~37 000 au palier 100,
  contre 15 000 au rythme de référence de la courbe (§ 2). Un passage seulement : la conquête
  récompense la progression, pas la répétition.
- **Le mode** : conquérir en Facile ne rapporte que la moitié, et le palier n'est plus à conquérir
  ensuite en Normal ; le Difficile paie la moitié de plus. La récompense suit l'effort, sans
  obliger à rien : on peut conquérir au mode qu'on tient.
- **La note** : un joueur seul a vite ses dégâts et son implication pleins ; c'est la survie qui
  fait le S (`PALAMOD.md` § 23). Le bonus reste petit à côté de la conquête, et une note médiocre
  ne retire rien.

**À surveiller** : si les métiers montent trop vite au premier passage des donjons, le levier le
plus doux est la conquête (`DungeonManager.conquestXp`, aujourd'hui l'XP du palier entière), puis
le bonus de la note (`Grade.xpBonus`).

Leviers : `DungeonManager.jobXp`, `finishXp`, `conquestXp`, `Grade.xpBonus`, `DungeonMode` (le
facteur des récompenses).

## 6 quadragesies. La fidélité — ce que vaut une semaine de connexions (2026-11-28)

Description : `docs/PALAMOD.md` § 52. Dans PalaLoyalty, les gains sont des commandes de la
configuration du serveur de Paladium : rien à reprendre, tout est calibré ici. Une récompense de
fidélité doit faire venir chaque jour sans devenir un revenu. Valeurs « pour le joueur » des
autres sections : une clé Améthyste ~85 k, une Saharia ~850 k, une Paladium ~4,4 M (la box rend
87,5 % de ses 5 M, § 6 quater), une pépite d'endium 40 k ; les lingots au prix de base du
catalogue (paladium 72 $, titane 45 $, améthyste 30 $, paladium vert 500 $).

**Le Gashapon**, une pièce dorée par tirage :

| Rareté | Chance | Gains | Part de l'espérance |
|---|---|---|---|
| Commune | 64 % | 5 000 $, 16 lingots de paladium, 32 de titane ou 64 d'améthyste (16 % chacun) | ~1,5 k |
| Rare | 28 % | 20 000 $ (11 %), une clé Améthyste (9 %), 8 lingots de paladium vert (8 %) | ~10,2 k |
| Épique | 7 % | deux clés Améthyste (3 %), 75 000 $ (2 %), une pépite d'endium (2 %) | ~7,4 k |
| Légendaire | 1 % | une clé Saharia (0,8 %), une clé Paladium (0,2 %) | ~15,6 k |
| **Une pièce** | | | **~34,6 k** |

**Le calendrier**, un cycle de sept jours :

| Jour | Gain | Valeur |
|---|---|---|
| I | 5 000 $ et 16 lingots de paladium | ~6,2 k |
| II | 32 lingots de titane | ~1,4 k |
| III | une pièce dorée | ~34,6 k |
| IV | 10 000 $ et 4 lingots de paladium vert | 12 k |
| V | une pièce dorée | ~34,6 k |
| VI | 8 lingots de paladium vert | 4 k |
| VII | deux pièces dorées et 25 000 $ | ~94 k |
| **La semaine** | | **~0,19 M** |

- **~0,19 M la semaine**, ~27 k par jour de connexion : une journée de contrats au niveau 0
  (~27 k, § 6 novovicies), un peu plus que le calendrier de l'Avent (~18 k par jour, § 6
  duotrigesies), qui s'y ajoute en décembre. C'est ~37 % du revenu d'une semaine de début de
  partie (25 k/h, 20 h), ~5 % une fois les fermes en place (200 k/h) : un coup de pouce pour qui
  commence, presque rien pour qui est installé, comme PalaLoyalty qui visait les nouveaux joueurs.
- **Les trois quarts sont dans les pièces** : le septième jour pèse la moitié de la semaine, ce
  qui récompense qui va au bout. En liquide (clés revendues au quart, § 6 quater), une pièce ne
  vaut que ~13,6 k : le Gashapon paie surtout en clés.
- **L'aléa reste doux** : quatre tirages par semaine, une chance sur quatre (~28 %) d'au moins un
  gain épique ou mieux, ~4 % d'un légendaire. Avec une connexion par jour, une clé Saharia tombe
  en moyenne tous les sept mois, une clé Paladium tous les deux ans et demi.
- **Pas de boucle** : la pièce ne s'obtient que par le calendrier, lié au joueur et au jour réel ;
  rien de ce que donne le Gashapon ne fait avancer le calendrier. Les pièces s'échangent entre
  joueurs : elles ne valent que ce que vaut un tirage.
- **Le délai de quatorze jours** laisse manquer jusqu'à sept jours sans perdre le septième ; au
  delà, le cycle repart du jour I.

Leviers : `data/loyalty.json` — les sept jours (`calendar.days`), la durée du cycle
(`cycle_days`, sept au plus) et son délai (`claim_days`), les gains du Gashapon, leurs raretés et
leurs poids (`gashapon`) —, relu au démarrage du monde.

## 6 unquadragesies. Les maîtrises — ce que vaut une gemme d'arcanium (2026-11-28)

Description : `docs/PALAMOD.md` § 54. Le jar Yggdrasil ne livre ni arbre ni prix : tout est
calibré ici. Une maîtrise doit se sentir sans devenir un multiplicateur de plus à empiler.

**Les gemmes**, sur toute une vie de joueur :

| Source | Barème | Au plus |
|---|---|---|
| Niveaux de métier | une tous les cinq niveaux | 80 au niveau 100 des quatre métiers, +20 par renaissance |
| Paliers de donjon conquis | une tous les dix | 40 (quatre donjons de cent paliers) |
| Gardiens de métier vaincus | deux par victoire, les dix premières de chaque métier | 80 |
| Pluie d'arcanium (cristal) | cinq par joueur connecté | ~1,25 par éveil en moyenne (une chance sur quatre) |

**L'arbre** coûte 70 gemmes par voie (4 + 6 + 6 + 9 + 9 + 14 + 22), 280 en tout : sans renaissance
ni pluie, les 200 gemmes de la progression complète n'en paient que les deux tiers. On choisit ;
la réinitialisation (gratuite une fois, puis 25 k, 50 k, 100 k… jusqu'à 1,6 M) permet de changer
d'avis sans que ce soit gratuit à répétition.

**Ce que vaut une voie complète**, comparé à ce qui existe :

- **+23 % d'XP du métier** (+18 % pour le Fermier) : un peu plus de deux renaissances (+10 %
  chacune), mais pour un seul métier ; les potions d'XP, qui multiplient le tout, restent bien
  au-dessus. Le premier nœud (+3 %) coûte 4 gemmes, soit vingt niveaux de métier.
- **+7 % d'argent des contrats par voie**, +21 % pour les trois voies qui en donnent : moins qu'un
  seul niveau global (+35 %, § 6 novovicies).
- **+5 % sur la récompense du jour par voie**, +15 % au plus : ~6 k de plus par semaine complète
  au niveau 0 (42 k).
- **Le botaniste** : +13 % de pousse et +5 points de mutation, à côté des trois améliorations du
  centre de contrôle (+10 % chacune) et de son boost du jour (×1,5, +2 points, § 6 octotrigesies).

**Le Grand cristal** : plein à 40 + 10 par joueur connecté ; il se charge d'une gemme par gemme
dépensée pour la première fois et d'un point par joueur connecté toutes les trois minutes. Seul,
un éveil toutes les deux heures et demie de jeu environ, plus vite quand on dépense ; à trois,
environ toutes les soixante-dix minutes ; trois par jour au plus, de midi à minuit. Un éveil de
vingt minutes : le Souffle des métiers vaut une potion ×1,5 pour tout le serveur, la Floraison un
boost de laboratoire renforcé (×2 et +3 points) pour tous les pots, la Pluie cinq gemmes par joueur.

- **Pas de boucle** : les gemmes rendues par une réinitialisation ne rechargent pas le cristal
  (chaque gemme ne le nourrit qu'une fois), et les gemmes de progression sont un plafond compté, pas
  un flux : réinitialiser ou se reconnecter n'en donne pas de nouvelles.
- **Rien de verrouillé** : aucun objet existant ne dépend d'une maîtrise.

Leviers : `data/yggdrasil.json` — les nœuds (`branches` : prix, prérequis, parents, valeurs), les
sources de gemmes (`gems`), la réinitialisation (`reset`), le cristal (`crystal` : cible, charge,
fenêtre, compte à rebours, repos, maximum par jour, évènements et leurs poids) —, relu au
démarrage du monde.

## 6 duoquadragesies. La Fonderie ancestrale — ce que coûte un objet ancestral (2026-11-28)

Description : `docs/PALAMOD.md` § 55. Le jar PalaFoundry ne livre ni recette ni prix : tout est
calibré ici. Un objet ancestral doit valoir le détour sans rendre caduc ce qui existe : il part
d'un outil que le joueur sait déjà faire, au niveau de la maîtrise qui ouvre sa recette, et le
pousse au-delà de ce qu'une table d'enchantement donne (Efficacité VI ou VII, Solidité V ou VI,
Tranchant VII, Puissance VI), sans toucher à ce qui rapporte de l'argent sans fin (Fortune ne
dépasse pas III, Butin non plus).

**Les coûts**, en prix de base (`data/prices.csv`), l'outil de base compris :

| Palier (niveau du métier) | Recettes | Ingrédients | Ce qui les rend chers |
|---|---|---|---|
| 2 (niveau 20) | Pioche du prospecteur, Houe des racines, Arc du traqueur, trois Élixirs du prospecteur | 4 à 14 k (1,3 k l'élixir) | findium, trixium, diamants |
| 4 (niveau 50) | Marteau ancestral, deux Pommes d'or ancestrales, Bottes de la traque, deux Élixirs ancestraux | 14 à 75 k (7 k l'élixir, 25 k la pomme) | une pépite d'endium (40 k), sauf l'élixir |
| 5 (niveau 70) | Pioche ancestrale, Houe ancestrale, Épée ancestrale, deux Quintessences | 73 à 129 k (37 k la quintessence) | deux pépites d'endium (une pour la quintessence), une étoile du Nether ou un cœur de la mer |

- **La pépite d'endium** (40 k, une par session de la dimension du Mineur) fait le prix des paliers
  4 et 5 : forger l'outil d'un palier 5, c'est deux sessions de dimension, en plus des trixiums.
  Une pioche en endium coûte 1,08 M ; la Pioche ancestrale (en paladium vert, Efficacité VII,
  Fortune III) en vaut un huitième et ne la rattrape pas — l'endium reste au-dessus.
- **Les élixirs** sont des consommables : ils font de la fonderie un puits qui ne s'épuise pas. La
  Quintessence (huit effets dix minutes, Force II et Résistance II) coûte 37 k la gorgée, un peu
  plus de dix minutes de revenu au milieu du jeu (200 k par heure, § 3) ; l'Élixir du prospecteur
  (Célérité II huit minutes) 1,3 k.
- **Les pommes d'or ancestrales** sont des pommes dorées enchantées, qui ne se fabriquent nulle part
  ailleurs : 25 k la pomme, une pépite d'endium pour deux.
- **Un rituel à la fois** sur le serveur (5,4 s) : sans effet sur l'économie, c'est le jar.

**Rien de verrouillé** : aucune recette existante n'est touchée, les outils de base se fabriquent
comme avant ; seules les douze recettes de la fonderie attendent une maîtrise.

Leviers : `data/foundry.json` — les recettes (objet, composants, ingrédients, maîtrise), la durée
du rituel (`duration`) et la distance à la forge (`max_distance`) —, relu au démarrage du monde.

## 6 tresquadragesies. Les quêtes et les jetons de métier — ce que valent une journée et un jeton (2026-11-29)

Description : `docs/PALAMOD.md` § 56. Les chiffres sont ceux de PalaJobs 8.0.0 et de PalaMod
10.3.0, convertis : niveaux × 5, XP × 0,357 (§ 1 de PALAMOD.md), argent à la part de la paie du
niveau.

**Une journée de quêtes** : trois quêtes de 179 à 357 XP (268 en moyenne), soit ~800 XP de
métier, répartis sur les métiers tirés. C'est peu — un demi-niveau au niveau 10 (3 981 XP), 1,5 %
d'un niveau au 50 (52 282 XP) — comme dans PalaJobs, où une quête valait quelques millièmes d'un
niveau. Le vrai gain est l'**assiduité** : après trois jours complets, +3 % sur toute l'XP de
métier, quêtes comprises ; à 15 k XP/h (§ 2), c'est ~450 XP/h de plus, tant qu'on ne manque pas de
jour. Un jour manqué en coûte la moitié.

**Un jeton**, selon son niveau (l'argent moyen pondère les trois raretés, 70/25/5) :

| Niveau | Argent offert (commun → épique) | Argent moyen | XP offerte |
|---|---|---|---|
| 10 | 6 300 → 7 800 $ | 6,8 k | 230 → 710 |
| 30 | 24 700 → 30 300 $ | 26,5 k | 890 → 2 860 |
| 50 | 40 300 → 49 100 $ | 43,1 k | 1 610 → 4 640 |
| 75 | 107 k → 131 k $ | 114 k | 3 750 → 10 710 |
| 100 | 162 k → 198 k $ | 173 k | 5 180 → 15 170 |

- **Le tiers d'un niveau** : l'argent d'un jeton vaut 0,33 à 0,42 fois la paie de son niveau,
  comme dans PalaMod (335 $ pour 1 000 $ au niveau 2). L'XP, 6 à 10 % du niveau suivant.
- **Quinze jetons par métier** : pris toujours en argent, ~1,3 M par métier mené au 100, 5,3 M
  pour les quatre — 6,6 % des 20 M que paient les niveaux d'un métier (§ 2). Un bonus, pas un
  revenu.
- **Les objets** gardent les quantités du jar, et valent souvent moins que l'argent aux petits
  niveaux (deux lingots d'améthyste au niveau 10) : ils sont là pour ce qu'on ne trouve pas
  ailleurs à ce moment (livres Experience Bottler et Overwhelmed II, pioches enchantées, étoiles du
  Nether, potions de Double XP, bonbons à déballer, fragments d'endium au 100).
- **Les jetons rattrapés** : une sauvegarde qui a déjà des niveaux reçoit d'un coup les jetons de
  son cycle en cours — au plus 60 pour quatre métiers au 100, ~5 M en argent s'ils sont tous pris
  ainsi : quelques heures du revenu d'une partie installée (200 k/h).

Leviers : `data/job_quests.json` — le nombre de quêtes par jour (`daily`), l'assiduité
(`streak` : `per_day`, `max`, `reset_below`), chaque quête (quantité, XP), les niveaux des jetons,
les poids des raretés et chaque récompense —, relu au démarrage du monde. Il se régénère depuis le
relevé : `python3 -I tools/palajobs_quests.py --build`.

## 6 quaterquadragesies. Les contrats d'exploration — ce que vaut un voyage (2026-11-29)

Description : `docs/CONTENU_DOHY.md`, « Les contrats d'exploration ». Chiffres pris sur la carte du
serveur (Earth40k, 111,952 blocs par degré, projection de Miller : un bloc vaut à peu près un
kilomètre) : Paris–Londres fait 473 blocs, Paris–Lyon 521, Paris–Rome 1 493, Paris–Moscou 4 083,
Paris–New York 8 617.

| Éloignement | Distance | Argent au niveau 0 | XP globale | Trajet en courant (~5,6 blocs/s) |
|---|---|---|---|---|
| Proche | 150 à 1 000 blocs | 1 500 à 2 500 $ (1 900 en moyenne) | 5 | 0,5 à 3 min |
| Lointaine | 1 000 à 3 000 | 2 500 à 7 500 $ (5 200) | 10 | 3 à 9 min |
| Expédition | 3 000 à 8 000 | 7 500 à 20 000 $ (13 700) | 15 | 9 à 24 min |

Les moyennes viennent de 400 tirages simulés depuis les lieux eux-mêmes (là où l'on vit). **Une
journée** rapporte ~20 800 $ au niveau 0, ~31 000 $ si les trois lieux sont nouveaux, pour une
vingtaine de minutes de route à l'aller : un peu moins que les trois contrats du jour (27 000 $),
pour moins de temps, et borné à trois par jour. Comme les contrats, l'argent suit le niveau global
(+35 % par niveau) et les maîtrises : ×2,75 en semaine 1, ×15 en semaine 16 (~310 000 $ par jour),
toujours sous la moitié des contrats de la même semaine (§ 6 novovicies).

- **L'XP globale** : 30 par jour au plus, ~3 400 en seize semaines — 16 % de plus que les autres
  sources du tableau du § 6 novovicies (20 600), soit six à sept niveaux de plus à la semaine 16.
- **Le carnet** paie 4,13 M en tout, pour 400 lieux : 20 000 $ à 10, 60 000 à 25, 150 000 à 50,
  400 000 à 100, 1 M à 200, 2,5 M à 400. Trois destinations par jour et les lieux croisés en route
  font ~100 lieux en un mois (400 000 $, deux à quatre heures du revenu d'alors), 400 en quelques
  mois : la récompense de qui a fait le tour du monde, comme les mines (§ 6 sexvicies).
- **Pas de boucle** : la récompense est fixée au tirage par la distance depuis le joueur, pas par
  le chemin ; un lieu n'entre qu'une fois au carnet ; changer de destination se fait une fois par
  jour et garde l'éloignement. Le saut (le puits du spawn) pose sur une terre au hasard : il peut
  tomber près d'une destination, rarement, et remplit le carnet sans le payer plus.

Leviers : `data/exploration.json` — `per_block` (2,5), `minimum` (1 500), `first_visit` (0,5),
`radius` (48 blocs), les éloignements (`bands` : bornes, XP globale, couleur), les paliers
(`milestones`), `daily` (3) —, relu au démarrage du monde. `python3 -I tools/exploration_places.py
--build <ne_10m_populated_places.geojson>` réécrit le fichier depuis les réglages du script.

## 6 quinquadragesies. Les caisses d'armes au marché international (2026-11-29)

Règles : `docs/ORGANISATIONS.md`, « Les caisses au marché international ». Base 500 $ (le gros),
référence R = 400 caisses, cours (R / stock)^0,6 dans [0,4 ; 2] ; saturé à 1 842 caisses en
stock mondial.

| Vendu d'un coup, stock à la référence, taxe 12 % | Cours après | Reçu | Par caisse |
|---|---|---|---|
| 16 | -2 % | 6 960 $ | 435 $ |
| 50 | -7 % | 21 200 $ | 425 $ |
| 100 | -13 % | 41 100 $ | 411 $ |
| 400 | -34 % | 140 600 $ | 351 $ |
| 1 442 (jusqu'à saturation) | -60 % | 370 500 $ | 257 $ |

**Où cela se range** : un trafic d'armes vend 900 $ la caisse (1 260 en guerre), mais 5 caisses
par heure au niveau 1 ; le Lotus rachète le surplus 400 $ (avec un accord), qui se perdait sans.
Le marché paie autour de 400 $ en petite quantité : le débouché du surplus et des nations sans
trafic, deux fois moins que la rue. Un atelier au niveau 5 monte ~17 caisses par heure, ~400 par
jour : vendues d'un coup, 140 000 $ (sales) ; le stock revient presque entièrement vers la
référence en une journée (10 % de l'écart par vingt minutes de jeu), le cours aussi.

**Les lots des nations** : 60 à 160 caisses, le cours de ×0,82 à ×1,36 quand il part de la
référence. Une caisse revient une fois sur 26 tirages, un peu plus de quatre heures de jeu en
moyenne.

**Pas de boucle** : le marché n'en vend pas (rien à racheter pour revendre) ; une caisse coûte
2 fers du coffre de la banque ou 150 $ sales de pièces, et rapporte au mieux 1 000 $ moins la
taxe en pénurie — la marge de l'atelier, qui existait déjà par les trafics. L'argent est sale
tant que les armes ne sont pas légales : il passe par le blanchiment (15 à 20 % de commission),
et ne contourne donc ni les sociétés écrans ni les casinos.

## 6 sexquadragesies. Les géodes de Fallendor — ce que vaut une géode (2026-12-01)

Règles : `docs/CONTENU_DOHY.md`, « Les géodes et l'équipement ». Comme dans la V13, une géode se
pré-ouvre (broyeur ou concasseur) puis s'ouvre : cinq paliers par grotte, 2 à 4 tirages selon la
rareté, et 1 %, 4 % ou 12 % d'un endium tellurique (rare, épique, légendaire), qui donne une
**pépite d'endium** (40 000 $) au lieu d'un fragment. Valeurs aux prix de base de `data/prices.csv`
(fer 15, améthyste 30, titane 45, or 82, paladium 72, findium 400, paladium vert 500, trixium 800,
diamant 1 000) :

| Grotte | Commune | Rare | Épique | Légendaire | Moyenne (raretés de la grotte) | Pépites pour 100 géodes |
|---|---|---|---|---|---|---|
| 1 Plaine | 121 $ | 744 $ | 2 174 $ | 6 073 $ | 171 $ | 0,08 |
| 2 Pierre | 191 $ | 860 $ | 2 322 $ | 6 284 $ | 369 $ | 0,29 |
| 3 Toxique | 346 $ | 1 106 $ | 2 631 $ | 6 725 $ | 843 $ | 0,78 |
| 4 Aquatique | 562 $ | 1 592 $ | 3 314 $ | 7 872 $ | 1 655 $ | 1,47 |
| 5 Volcanique | 939 $ | 2 250 $ | 3 912 $ | 8 453 $ | 2 752 $ | 2,3 |

Le module de butin du concasseur ajoute 10 % à tout (l'endium tellurique compris). Le fuel coûte
environ 30 $ par géode (un charbon mixte de paladium, quatre lingots de paladium et un charbon mixte
d'or, pour seize géodes) ; le broyeur ne coûte rien, mais une géode à la fois et un clic chacune.

**Ce qui a changé** : le concasseur des PR #252 à #254 broyait chaque
géode en 1 à 3 endiums telluriques, donc 1 à 1,4 fragment d'endium par géode (4 600 à 6 200 $), soit
11 à 16 pépites pour 100 géodes. C'était la meilleure source d'endium du jeu de loin, et sans limite
puisque les ressources des grottes repoussent : à soixante géodes par heure à la strate volcanique,
neuf pépites par heure, quand une session de dimension en donne une. Avec la V13, l'endium des
grottes tombe à 0,3 à 2,3 pépites pour 100 géodes, et la géode vaut surtout les lingots et les gemmes
de sa grotte : plus on descend, plus elle rapporte (×7,5 de la Pierre à la strate volcanique).

## 6 septquadragesies. Les quatorze minerais dans chaque strate de Fallendor (2026-12-02)

Règles : `docs/CONTENU_DOHY.md`, « Les règles » de Fallendor (la table des parts). Chaque strate a
désormais les treize minerais et le buisson d'XP (sauf l'aquatique, sous l'eau) : ses minerais
gardent l'essentiel de la place, ceux du fond y sont à 0,2 à 1 % en haut, ceux du haut à 1 à 3 % en
bas. Ce que vaut une ressource en moyenne, aux prix de base de `data/prices.csv` (le minerai pour
les minerais de PalaMod, fer et or bruts, un charbon, une émeraude, un diamant ; quatre redstones ;
le buisson ne compte pas ; la géode à sa valeur de la section précédente), sans fortune :

| Strate | Avant | Après | Écart | Part des minerais ajoutés |
|---|---|---|---|---|
| 1 Plaine | 54 $ | 79 $ | +45 % | 8,8 % (géodes comprises) |
| 2 Pierre | 102 $ | 133 $ | +31 % | 5,5 % |
| 3 Toxique | 273 $ | 286 $ | +5 % | 6,6 % |
| 4 Aquatique | 567 $ | 562 $ | −1 % | 8,5 % |
| 5 Volcanique | 1 253 $ | 1 162 $ | −7 % | 7,7 % |

Le haut gagne surtout par l'invoker, le trixium et le diamant : à 0,2 % un invoker vaut 4 $ par
ressource, autant que tout le charbon de la Plaine. La Plaine a aussi ses géodes (5 %, à 171 $ en
moyenne : 2026-12-02, comme la V13). L'échelle reste très raide (×15 de la Plaine à la strate
volcanique, ×23 avant) : descendre rapporte toujours bien plus que de miner les raretés
du haut. Les commandes des PNJ ne changent pas (les ressources qu'elles demandent restent les
principales de leur strate).

## 6 octoquadragesies. Les événements communautaires — ce que rapporte un mois de dépôts (2026-12-02)

Règles : `docs/CONTENU_DOHY.md`, « Les événements communautaires ». Le jar ne fixe ni les objets
ni les objectifs (ils venaient des serveurs de Paladium) : ce sont les nôtres, dans
`data/community_events.json`.

**L'objectif d'un joueur vaut deux à quatre heures de l'activité du thème**, au rythme du modèle des
prix, et 27 000 à 96 000 $ d'objets à leur prix de base (les objets déposés sortent du jeu : c'est
un puits d'objets). Les points d'un objet suivent son prix, pour que tous les objets demandés
reviennent à peu près au même coût par point :

| Événement | Ton objectif | Le moins cher par point | Valeur déposée | Temps |
|---|---|---|---|---|
| La galette des rois | 2 000 | œuf, 20 $ (farine 50, sucre 42) | 40 000 $ | 2,2 h (900 œufs/h) |
| Le trésor des pirates | 800 | or, 82 $ (diamant 1 000 pour 12) | 65 600 $ | 3,6 h (220 or/h) |
| La course au trixium | 120 | trixium, 800 $ | 96 000 $ | 2,4 h (50/h) |
| Summer Rush | 1 200 | ~23 $ le poisson pêché (morue 6, saumon 30, tropical 60, globe 80) | 27 000 $ | 3 h (400/h) |
| Les forges d'août | 4 000 | 15 $ (fer 15, cuivre 30 pour 2, titane 45 pour 3, paladium 72 pour 5) | 60 000 $ | 3,3 h (1 200 fer/h) |
| La nuit d'Halloween | 2 500 | os, 21 $ (citrouille 30, œil 62 pour 2) | 52 500 $ | 2,1 h (1 200 os/h) |
| Les biscuits du Père Noël | 8 000 | biscuit, 6,25 $ (2 blés et 1 cacao pour 8) ; pain d'épices 240 pour 20 | 50 000 $ | 1,7 h (4 800 biscuits/h) |

**L'objectif commun vaut deux fois et demie celui d'un joueur.** Le village en apporte 85 % sur le
mois, au même rythme chaque jour ; les 15 % qui restent viennent des joueurs. Seul, il faut donc
déposer au moins 37,5 % de son objectif pour finir la barre commune, le dernier jour ; avec tout
son objectif, elle est pleine au 22ᵉ jour (85 % × 22 / 31 + 40 % ≥ 100 %). Le dernier palier commun
demande en plus 75 % de son objectif : il récompense qui a vraiment participé.

**Ce que rapporte un événement mené au bout** (aux valeurs de boutique des box : une clé Améthyste
rend ~90 000 $, une clé Saharia ~900 000 $) :

| | Argent | Lingots | Clés | Lucky blocks du thème | Total (hors lucky blocks) |
|---|---|---|---|---|---|
| Six paliers personnels | 40 000 $ | 16 paladium, 32 titane (2 600 $) | 2 Améthyste (~180 000 $) | 10 | ~223 000 $ |
| Quatre paliers communs | 10 000 $ | 32 paladium (2 300 $) | 1 Améthyste, 1 Saharia (~990 000 $) | 5 | ~1 000 000 $ |
| **Total** | 50 000 $ | ~4 900 $ | ~1 170 000 $ | 15 | **~1 225 000 $** |

C'est **six heures de revenu du milieu de partie** (200 000 $ par heure, § 3) pour deux à quatre
heures de jeu du thème et un mois de présence, et autant qu'un niveau 20 du pass ou que le grand
cadeau du calendrier de l'Avent (une clé Saharia chacun). Sept événements par an ajoutent donc sept
clés Saharia à l'année d'un joueur assidu ; un joueur qui ne fait que 25 % de son objectif touche
deux paliers personnels et les deux premiers paliers communs (~106 000 $ et 4 lucky blocks).

## 6 novoquadragesies. AE2 dans la progression — succès et contrats à livrer (2026-12-06)

Description : `docs/CONTENU_DOHY.md`, AE2, « AE2 dans la progression ».

- **Les deux contrats à livrer** paient comme tout contrat du jour : 9 000 $ au niveau 0, +35 % par
  niveau global, 15 XP globale. Ils se tirent parmi 26 (trois par jour) et seulement avec AE2.
  - **64 silicium** : 64 cristaux de quartz certus broyés à l'inscripteur, puis cuits au four ou au
    palafurnace ; une demi-heure avec une petite ferme de quartz, comme les autres contrats du
    jour. Au pire, acheté au shop : 64 cristaux coûtent 3 840 $ (60 $ pièce), 5 160 $ de marge, une
    fois par jour au plus — l'écart de « cuire 200 objets », qui s'achètent aussi.
  - **16 processeurs** : 48 passages à l'inscripteur (16 silicium imprimés, 16 circuits, puis
    l'assemblage avec 16 redstone), et les presses d'une météorite. Le moins cher, le processeur de
    calcul : 32 cristaux de quartz certus (1 920 $ au shop) et 16 redstone.
  - Les objets livrés sortent du jeu : un puits, pas une source.
- **Les cinq succès** : 1 200 000 $ en tout. Quatre à 50 000 $ (R2, comme le grinder ou le marteau
  de fortune : une étape d'AE2 franchie). Le dernier, 1 000 000 $ (R4), demande le disque en
  endium : son composant prend 3 composants en paladium, 9 en titane, 27 en améthyste et 81
  composants 256k d'AE2, avec 40 processeurs d'ingénierie et 160 lingots (4 d'endium, 12 de
  paladium, 36 de titane, 108 d'améthyste). La prime est un trophée, très en dessous de ce que
  vaut la matière.

Leviers : `data/contracts.json` (`amount`, `requires` des deux contrats), les primes dans
`AchievementCatalogue.ae2`.

## 6 quinquagesies. NTM NEXT dans la progression — succès et contrats à livrer (2026-12-07)

Description : `docs/CONTENU_DOHY.md`, « NTM NEXT dans la progression ».

- **Les deux contrats à livrer** paient comme tout contrat du jour : 9 000 $ au niveau 0, +35 % par
  niveau global, 15 XP globale. Ils se tirent parmi 28 (trois par jour) et seulement avec NTM NEXT.
  - **64 lingots d'acier** : du fer et du charbon au haut fourneau, l'étape 5 du parcours. L'acier
    est un alliage : le shop de NTM ne le vend ni ne le rachète (`data/tag_prices.json` : « ni
    alliage, ni plastique ») ; pas d'écart d'achat possible.
  - **16 barres de polymère** : le pétrole foré, raffiné, puis l'usine chimique (le chapitre
    Pétrole du parcours). Un plastique : hors du shop, lui aussi.
  - Les objets livrés sortent du jeu : un puits, pas une source.
- **Les six succès** : 1 450 000 $ avec NTM Space, 1 200 000 $ sans, comme les cinq d'AE2. Quatre à
  50 000 $ (R2 : une marche de NTM franchie), Vers la Mun à 250 000 $ (R3 : une fusée orbitale et
  le voyage), Soleil artificiel à 1 000 000 $ (R4 : la fusion, la dernière marche du parcours). Le
  parcours NTM paie déjà ses 64 étapes (environ 1 700 000 $) ; les succès y ajoutent des trophées
  aux mêmes marches, loin de ce que coûte la fusion en matière et en temps.

Leviers : `data/contracts.json` (`amount`, `requires` des deux contrats), les primes dans
`AchievementCatalogue.ntm`.

## 6 unquinquagesies. Le cadeau du Nouvel An (2026-12-07)

Description : `docs/CONTENU_DOHY.md`, « Le Nouvel An au spawn ».

- **20 270 $ une fois par an** (dix dollars par an du millésime), avec deux fusées du nouvel an,
  seize fusées et un gâteau, qui n'ont pas de prix de revente. Un peu plus d'une case moyenne du
  calendrier de l'Avent (~18 k par jour, § 6 duotrigesies), moins d'une journée de contrats au
  niveau 0 (~27 k, § 6 novovicies) : un clin d'œil, pas un revenu.
- **Une fois par joueur** (l'année est gardée sur le joueur, même à la mort) ; les bots
  coéquipiers n'en reçoivent pas. Du 1er au 6 janvier : qui ne passe pas cette semaine-là ne le
  reçoit pas.

Levier : `NewYear.money` (le montant), `NewYear.presents` (le contenu).

## 6 duoquinquagesies. Les abris anti-radiation — ce qui traverse un bloc (2026-12-08)

**La règle** : le rayonnement des retombées perd un facteur 10 tous les **70 g/cm²** de matière
traversée. Le chiffre vient des épaisseurs qui divisent par 10 le rayonnement gamma des retombées
(OTA, *The Effects of Nuclear War*, chap. III) : acier 3,7 po, béton 12 po, terre 18 po, eau 26 po,
bois 50 po. Rapportées à la densité, elles donnent toutes 66 à 74 g/cm² : c'est la masse qui fait
écran, presque indépendamment du matériau (l'effet Compton domine vers 1 MeV). Avec un bloc de
1 m, il passe `10^(-densité × 100 / 70)` à travers un bloc plein ; un rayon qui traverse plusieurs
blocs additionne leurs g/cm². Rien ne donne exactement zéro, mais NTM NEXT tient pour nulle une
radiation sous 10⁻⁵ RAD/s.

| Bloc | Densité réelle (g/cm³) | Ce qui traverse un bloc |
|---|---|---|
| Laine | 0,25 | 1 sur 2 |
| Bois (planches, bûches) | 0,55 | 1 sur 6 |
| Glace | 0,92 | 1 sur 21 |
| Eau | 1,0 | 1 sur 27 |
| Terre | 1,5 | 1 sur 140 |
| Sable, sacs de sable | 1,6 | 1 sur 190 |
| Brique | 1,9 | 1 sur 520 |
| Terre cuite | 2,0 | 1 sur 720 |
| Béton | 2,3 | 1 sur 1 900 |
| Obsidienne | 2,4 | 1 sur 2 700 |
| Verre (bloc entier) | 2,5 | 1 sur 3 700 |
| Pierre taillée, quartz, améthyste | 2,65 | 1 sur 6 100 |
| Ardoise des abîmes | 2,8 | 1 sur 10 000 |
| Titane ; endium, findium, trixium | 4,51 | 10⁻⁶ |
| Ducrete (béton à l'uranium appauvri) | 6,0 | 10⁻⁹ |
| Fer | 7,87 | 10⁻¹¹ |
| Cinabre (sulfure de mercure) | 8,1 | 10⁻¹² |
| Cuivre | 8,96 | 10⁻¹³ |
| Plomb | 11,34 | 10⁻¹⁶ |
| Paladium (palladium) | 12,02 | 10⁻¹⁷ |
| Or, tungstène | 19,3 | 10⁻²⁸ |

Les blocs incomplets comptent pour leur forme : une vitre (12,5 cm de verre) laisse passer 1 sur 2,8,
une porte en chêne (18,75 cm) 1 sur 1,4, une porte en fer 1 sur 130, une dalle de pierre (50 cm)
1 sur 78. Les matériaux inventés prennent un équivalent réel : le paladium est le palladium, le titane
le titane, l'améthyste du quartz ; l'endium, le findium et le trixium n'en ont pas et suivent le
titane ; le schrabidium de NTM est mis à 25, plus lourd que tout métal réel. Les blocs des autres mods
sans nom parlant prennent la densité de leur son (métal 7,8, pierre 2,5, bois 0,55, laine 0,25...).

**Avant** (NTM NEXT seul) : seuls quelques blocs de NTM fermaient une pièce ; une maison en fer, en
pierre taillée ou en paladium avait la radiation du dehors. **Après** : une pièce fermée reçoit la
radiation de derrière ses murs multipliée par ce qui passe, en moyenne sur 96 directions. Pour une
pièce de 3 × 3 × 3 aux murs d'un bloc, sous 3,9 RAD/s dehors (mesuré en CI, journal du
2026-12-08) : laine 1,43 RAD/s, bois 0,44 (0,51 avec une porte en chêne fermée), verre 3 × 10⁻⁴,
pierre taillée 1,7 × 10⁻⁴ (5,7 × 10⁻³ avec deux vitres), fer et plomb 0 (2 × 10⁻¹² et 2 × 10⁻¹⁷
calculés, sous le seuil de NTM). En moyenne sur toutes les directions, il passe moins qu'à travers
un mur pris de face : les rayons en biais traversent plus de matière (bois : 1 sur 9 au lieu de 1
sur 6). Le calcul coûte 0,17 ms par joueur et par seconde.

## 6 tresquinquagesies. Le rayonnement direct — la distance (2026-12-09)

*Unités : ce paragraphe compte en RAD, l'unité interne de NTM. En jeu, tout s'affiche en
millisieverts depuis le 2026-12-09 : 1 RAD = 10 mSv (voir `docs/CONTENU_DOHY.md`, « Les doses en
millisieverts »). 425 RAD/s s'affichent 4 250 mSv/s.*

**La règle** : une source compacte donne `force × T / max(1, d)²` RAD/s, où `d` est la distance (en
blocs) entre le centre de la source et le point du corps, et `T = 10^(-masse / 70)` ce qui passe à
travers la matière d'entre les deux (la règle du § 6 duoquinquagesies, sans compter la source
elle-même ni la case du point). La dose d'une créature est la moyenne de deux points : à 30 % et à
80 % de sa hauteur (le torse et la tête). Au-delà de 48 blocs, ou sous 10⁻⁴ RAD/s par source, rien
n'est compté.

**La force** est la dose au contact, la plus grande de deux valeurs : le danger d'objet de NTM, ce
que le bloc donne tenu dans l'inventaire (NTM : `matière × 10` pour un bloc de stockage, `matière`
étant le danger d'un lingot) ; et la radiation que sa règle `rad_source` (de NTM ou d'un addon)
entretiendrait seule dans une section d'air, `émission / (décroissance + émission / saturation)`, la
décroissance étant de 0,000 29 par tick (demi-vie de 120 s). Pour les blocs de stockage, la règle de NTM
donne 0,95 fois le danger d'objet : c'est le danger d'objet qui compte, et poser le bloc pour s'y
coller ou le porter, c'est pareil.

| Source | Force (RAD/s au contact) | À 4 blocs | À 16 blocs |
|---|---|---|---|
| Thorium, trinitite | 1 | 0,06 | 0,004 |
| Uranium 238 / naturel | 2,5 / 3,5 | 0,16 / 0,22 | 0,01 / 0,014 |
| Combustible à l'uranium | 5 | 0,31 | 0,02 |
| Uranium 235 | 10 | 0,63 | 0,04 |
| Schrabidate, schraranium | 15 | 0,94 | 0,06 |
| Minerai de schrabidium (sa règle : 0,005 / 0,000 29) | 17,3 | 1,1 | 0,07 |
| Combustible au thorium / MOX / au plutonium / au schrabidium | 17,5 / 25 / 42,5 / 58,5 | 1,1 à 3,7 | 0,07 à 0,23 |
| Neptunium | 25 | 1,6 | 0,1 |
| Baril de déchets vitrifiés | 46 | 2,9 | 0,18 |
| Uranium 233, plutonium 239 | 50 | 3,1 | 0,2 |
| Plutonium de qualité réacteur | 62,5 | 3,9 | 0,24 |
| Plutonium, plutonium 240, radium 226, déchets vitrifiés | 75 | 4,7 | 0,29 |
| Plutonium 238 | 100 | 6,3 | 0,39 |
| Corium solide (bloc et pavés), schrabidium, déchets | 150 | 9,4 | 0,59 |
| Bloc de corium solide avec NTM: Cursed (sa règle : 2,25 / (0,000 29 + 2,25 / 450)) | 425 | 27 | 1,7 |
| Solinium | 175 | 11 | 0,68 |
| Actinium 227 | 300 | 19 | 1,2 |
| Polonium 210 | 750 | 47 | 2,9 |

(Distances mesurées du centre de la source, à hauteur du corps ; sans rien entre.) Le baril de déchets
vitrifiés n'a pas de danger d'objet : sa force est celle de sa règle (0,025 / (0,000 29 + 0,000 25) =
46). NTM laisse le corium solide inerte une fois posé ; NTM: Cursed (installé sur le serveur) lui donne
une règle bien plus forte que son danger d'objet : 425 RAD/s au contact au lieu de 150, et les pavés de
corium, sans règle, restent à 150. Si plusieurs règles visent un bloc, la plus forte compte.

**Avec NTM: Cursed** (sur le serveur), la radioactivité est classée par type (alpha, bêta, gamma,
neutrons, rayons X, radon) et l'« activation », la seule part que NTM appelle radiation, est nulle pour
les émetteurs alpha. Force nulle, donc pas de rayonnement à distance, pour les blocs d'uranium (naturel,
233, 235, 238), de thorium, de plutonium (et 238, 239, 240, de réacteur), de neptunium, de polonium, de
radium, d'actinium, de schrabidium, de solinium, de schrabidate, de schraranium, et pour les pavés de
corium : l'alpha s'arrête dans quelques centimètres d'air. NTM ne les faisait déjà plus émettre dans
l'air (sa règle de source lit la même valeur). Gardent leur force : le bloc de corium solide (425), les
combustibles, les déchets, les déchets vitrifiés et leur baril, la trinitite et le minerai de
schrabidium (sa règle ne dépend pas du danger d'objet).

**Avant / après** (sans NTM: Cursed) : avec NTM seul, un bloc d'uranium à l'air libre mettait environ 3,3 RAD/s dans
toute sa section de 16 blocs (1,74 mesuré à deux blocs le 2026-12-08, avant l'équilibre), et un bloc de
polonium environ 700 RAD/s : la mort en une à deux secondes n'importe où dans la section. Désormais, le
polonium tue en 1,3 s au contact (750 RAD/s), en 21 s à 4 blocs, en 6 minutes à 16 blocs ; derrière un
bloc de béton à 8 blocs, il faut près de deux jours. Un tas se protège lui-même : un cube de 3 × 3 × 3
blocs d'uranium donne 8,8 fois un bloc seul à 8 blocs de sa face, pas 27 fois (le bloc du cœur est
laissé de côté, ceux de derrière sont arrêtés par ceux de devant).

| Vérifié en jeu (captures CI, NTM NEXT 1.0.5, 2026-12-09) | Calculé par DoHy | Compteur Geiger |
|---|---|---|
| Polonium à 1 / 2 / 4 / 8 / 16 blocs (centre à centre) | 573 / 170 / 45,6 / 11,6 / 2,92 RAD/s | identique |
| Rapport 8 blocs / 16 blocs | 3,98 (4 attendu) | — |
| Polonium à 8 blocs, derrière un bloc de béton | 5,9 × 10⁻³ RAD/s (231 g/cm², 1 sur 1 982) | identique |
| Idem, derrière des planches de chêne | 1,90 RAD/s (55 g/cm², 1 sur 6) | identique |
| Deux blocs de polonium à 8 blocs de part et d'autre | 23,3 RAD/s (2,000 fois un seul) | identique |
| Vache à 7,2 blocs du polonium | 57 RAD accumulés en 4 s (elle devient une champimeuh) | 14,4 RAD/s |
| Air à côté du polonium (poche de NTM) | 0 (NTM n'émet plus) | — |
| Air à côté d'un bloc de yellowcake (resté à NTM) | 9,9 RAD/s (NTM émet toujours) | — |
| Herbe morte autour du polonium après 70 secondes | 195 blocs à moins de 13 blocs, aucun au-delà | — |
| Cube 3 × 3 × 3 d'uranium / bloc seul, à 8 blocs | 0,479 / 0,054 RAD/s (26 sources lues, 9 atteignent) | — |
| Coût : une seconde complète (2 sections, 1 joueur) / un `/abri` | 2,0 ms / 0,54 ms | — |

Le coût mesuré inclut le démarrage à froid de la JVM (cinq secondes rejouées d'affilée) ; il ne dépend
que des sections qui contiennent des sources et des créatures autour, pas du nombre de joueurs loin de
toute source.

| Vérifié en jeu avec Space 1.0.2 et Cursed 1.0.1 (les jars du serveur, 2026-12-09) | Résultat |
|---|---|
| Démarrage | 47 sources de NTM (dont la règle du corium de Cursed), 30 confiées au rayonnement direct ; 12 blocs sources, 19 sans rayonnement pénétrant |
| Forces | corium 425,4 ; pavés de corium, uranium, polonium : 0 ; minerai de schrabidium 17,3 ; déchets 150 ; combustible à l'uranium 5 ; baril 46,4 |
| Bloc de déchets à 4 / 8 blocs | 9,13 / 2,33 RAD/s calculés (rapport 3,92), le Geiger identique à 4 blocs |
| Idem à 8 blocs derrière un bloc de béton | 1,2 × 10⁻³ RAD/s (231 g/cm²) |
| Bloc de corium solide à 4 blocs | 25,9 RAD/s, le Geiger identique ; air à côté : 0 |
| Air de la section du bloc de déchets | monte à 18,5 RAD/s en 30 s puis redescend : le radon et les retombées que le bloc relâche (NTM) |

Le Geiger lit la somme : le rayonnement direct du bloc de déchets et l'air chargé de son radon.

## 6 quattuorquinquagesies. La piscine de combustible — rayonnement, chaleur, accident (2026-12-09)

Le fût de piscine de NTM NEXT, redessiné en ratelier (voir `docs/CONTENU_DOHY.md`, « La piscine de
combustible »). Les valeurs internes restent en RAD, comme le reste de DoHy (1 RAD = 10 mSv).

### Le ratelier rayonne son contenu, l'eau le protège

Le ratelier est une source du rayonnement direct (§ 6 tresquinquagesies), de la force de son contenu :
la somme de ce que donne chaque objet tenu en main, chez NTM (`getRawRadsFromStack`), plus, si NTM:
Cursed classe la radiation, ses gamma (× 0,05), rayons X (× 0,2) et neutrons (× 1,3), ses propres
facteurs de dose ; les alpha et les bêta ne sortent pas du ratelier. Elle se relit à chaque passage :
un déchet qui refroidit rayonne aussitôt moins. NTM ne fait pas rayonner le fût : rien n'est compté deux
fois. Le tag `dohy:sources_conteneurs` désigne les conteneurs concernés.

L'eau arrête le rayonnement comme un mur, à sa densité réelle (1 g/cm³) : un facteur 10 tous les 70 cm,
1 sur 27 par bloc d'eau traversé. Douze déchets d'uranium encore chauds (900 RAD/s au contact) :

| Eau au-dessus du ratelier | À 3 ou 4 blocs du ratelier |
|---|---|
| aucune | ~75 RAD/s (750 mSv/s) : la mort en une dizaine de secondes |
| 1 bloc | ~2,8 RAD/s (28 mSv/s) |
| 2 blocs | ~0,1 RAD/s (1 mSv/s) : on peut se pencher sur la piscine |
| 3 blocs | ~0,004 RAD/s (0,04 mSv/s) : on peut s'y baigner |

Un ratelier voisin, plein (densité des déchets, 3 g/cm³), arrête presque tout : les rateliers d'une
rangée se protègent l'un l'autre.

| Vérifié en jeu (captures CI, NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1) | Résultat |
|---|---|
| Force d'un ratelier : 12 / 5 / 1 déchets d'uranium chauds, 1 refroidi | 900 / 375 / 75 / 5,6 RAD/s |
| Ratelier plein à sec, à 4,07 blocs | 54,32 RAD/s (force / distance² : 54,27) |
| Ratelier plein sous 2 blocs d'eau, 3 blocs au-dessus | 0,140 RAD/s (189 g/cm² d'eau) contre 74,1 RAD/s à l'air : 1 sur 530 |

### La chaleur résiduelle et l'échangeur

En TU, l'unité de chaleur de NTM (un mB de caloporteur en prend 300 pour devenir chaud, un mB de vapeur
en rend 200 dans une turbine). Les rapports de l'eau sont gardés : la vaporiser coûte 6,75 fois ce qu'il
faut pour la porter de 20 à 100 degrés, comme dans la vraie vie.

| Grandeur | Valeur |
|---|---|
| Déchet chaud de NTM (`hbm:decay_heat`) / plaque de réacteur de recherche / assemblage chaud du REP | 8 / 3 / 12 TU/t |
| Crayon RBMK, crayon de NTM: Cursed | 0,5 TU/t par degré de gaine au-dessus de l'eau |
| Bloc d'eau : chaleur pour un degré / pour le vaporiser | 500 TU / 270 000 TU |
| Pertes de la surface | 0,02 TU/t par degré au-dessus de 20 et par bloc de surface |
| Échangeur : débit | 25 TU/t par degré au-dessus de 20, au plus 1 500 TU/t (5 mB/t de caloporteur) |
| Échangeur : cuves | 8 000 mB de froid, 8 000 mB de chaud |

Un ratelier plein (12 déchets chauds, 96 TU/t) :

| Piscine | Ce qui arrive |
|---|---|
| 3 × 3 × 3 (27 blocs, 9 en surface) | +0,14 degré/s : bout en une dizaine de minutes, perd ensuite une couche d'eau toutes les 25 minutes environ |
| 7 × 7 × 5 (245 blocs, 49 en surface) | +0,016 degré/s au départ : il lui faudrait trois heures pour bouillir ; NTM refroidit les déchets bien avant (12 min en moyenne avec cinq faces d'eau) |
| Avec un échangeur | 96 TU/t retirés dès 24 degrés : la piscine reste froide |

| Vérifié en jeu (captures CI, NTM NEXT 1.0.5, Space 1.0.2, Cursed 1.0.1) | Résultat |
|---|---|
| Bassin 3 × 3 × 3, un ratelier de 12 déchets chauds | 21,03 → 25,70 degrés en 34 s : 0,138 degré/s (0,142 attendu) |
| Puits d'un bloc d'eau sur un ratelier de 12 crayons RBMK à 1 500 degrés | 100 degrés, l'eau du dessus vaporisée puis celle du ratelier : à sec en moins de 30 s |
| Bassin 3 × 3 × 3 à 80 degrés, un échangeur dans le mur, 8 000 mB de caloporteur | 66,9 degrés après 6,5 s (1 215 TU/t), 35,4 degrés après 40 s ; 2 237 mB de caloporteur chaud |
| Cuves de l'échangeur par la capacité de fluide | 8 000 mB de froid versés ; chaud refusé à l'entrée, froid refusé à la sortie |
| Crayon RBMK à 80 degrés dans une piscine à 79 degrés | gaine à 79,4 degrés (NTM l'aurait menée vers 20), bloqué dans le ratelier |

### L'accident de dénoyage

| Seuil | Valeur |
|---|---|
| Un ratelier est « chaud » | plus de 1 TU/t de chaleur résiduelle |
| Fumée, avertissement | 30 s à sec |
| Feu, radon, retombées | 120 s à sec |
| Feu | un essai toutes les 5 s, dans une case d'air voisine (le dessus d'abord) |
| Radon dense de NTM | chaque seconde avec la probabilité 0,2 + chaleur / 100 (toujours, plein de déchets chauds) |
| Retombées de NTM | toutes les 10 s, 1 + chaleur / 100 couches (au plus 5), à moins de 6 blocs, si NTM abîme le monde |
| Retour de l'eau | le compteur redescend de 5 par seconde |

| Vérifié en jeu | Résultat |
|---|---|
| Ratelier plein de déchets chauds, à sec depuis 169 s | 3 feux autour, 10 couches de retombées à moins de 7 blocs (le radon, gaz, s'était dissipé), herbe morte alentour |
| Ratelier posé à sec il y a 43 s | compteur à 44 s |

## 6 quinquinquagesies. Le réacteur EPR — recette, cœur, vapeur, sûreté (2026-12-09)

Le réacteur EPR (voir `docs/CONTENU_DOHY.md`, « Le réacteur EPR ») se pose d'un bloc et se déploie en
5 × 5 × 15. Sa recette, à l'établi et seulement avec NTM NEXT, réunit les pièces du PWR de NTM qui
correspondent à ses organes :

| Ingrédient | Nombre | Ce qu'il coûte chez NTM | Ce qu'il figure |
|---|---|---|---|
| Chaudière industrielle | 4 | 8 plaques coulées d'acier, 8 lingots de cuivre, 4 plastiques (enclume de rang 3) | les générateurs de vapeur |
| Contrôleur PWR | 1 | 4 plaques coulées de plomb, 4 caoutchouc, 4 circuits | le contrôle-commande |
| Cuve PWR | 1 | 4 plaques de plomb et 4 bétons pour 4 | la cuve |
| Ducrete renforcé | 2 | brique de ducrete, acier, billette d'uranium 238 (4 par recette) | la double enceinte |
| Bloc de zirconium | 1 | 9 lingots de zirconium | les gaines, le récupérateur |

Soit, pour l'essentiel, 32 plaques coulées d'acier, 32 lingots de cuivre et 16 plastiques (les quatre
chaudières), du plomb, de l'uranium 238 et du zirconium : une machine de fin de parcours sans être hors
de portée. Le reste du prix est sa place (375 cases) et son combustible, chiffré avec son cœur.

### L'échelle et la puissance

| Grandeur | EPR réel (Wikipédia) | Dans DoHy |
|---|---|---|
| Puissance thermique | 4 590 MW | 459 000 TU/t (1 TU/t = 10 kW) |
| Assemblages | 241 | 241 places, un objet `hbm:pwr_fuel_*` chacun |
| Eau à l'entrée / à la sortie du cœur | 295,2 / 320 degrés | 295,2 / 319,8 degrés à pleine puissance |
| Pression primaire | 155 bar | 155 bar (± 0,5 bar par degré d'écart rapide) |
| Vapeur | 77 bar, vers la turbine | vapeur dense de NTM (300 degrés), 187 770 mB/t |

La puissance se paie en combustible au prix de NTM : un assemblage donne l'énergie que NTM lui prête
dans son propre REP (rendement × chaleur par flux : 5 milliards de TU pour `meu`). À pleine puissance,
l'EPR use donc un assemblage `meu` toutes les 9 minutes environ (459 000 TU/t contre 5 milliards de TU),
un cœur entier en 36 heures de jeu ; chaque assemblage reste 36 h dans la cuve.

### Le rendement

Chez NTM, la chaleur vaut le courant : 220 TU font d'un mB d'eau 10 mB de vapeur dense, que deux
détentes rendent en 220 HE (22 HE par mB de vapeur dense), au rendement de la turbine près (1 pour
l'industrielle, 0,85 pour le Léviathan). Jusqu'au 2026-12-10 l'EPR faisait de même : 20 860 mB/t de
vapeur dense, 459 000 HE/t, que deux turbines industrielles sur la vapeur dense et deux derrière
avalaient (mesuré : 457 956 HE/t).

Demandé : « Augmente le rendement de EPR pour qu'il ne fonctionne qu'avec des turbines leviathan » ;
**neuf fois**, choisi à la question. Pour la même chaleur, l'EPR vaporise neuf fois plus d'eau.

| Grandeur | Avant | Depuis le rendement × 9 | Pourquoi |
|---|---|---|---|
| Vapeur dense à pleine puissance | 20 860 mB/t | 187 770 mB/t | 459 000 / 220 × 10, fois 9 |
| Turbines qui l'avalent | 2 + 2 industrielles (15 000 mB/t de vapeur dense chacune) | 2 Léviathan en cascade ; il faudrait 13 + 13 industrielles | la cuve d'une industrielle, un cinquième par tick ; le Léviathan vide la sienne (un milliard de mB) à chaque tick |
| Courant | 459 000 HE/t (industrielles, rendement 1) | 3,51 MHE/t (Léviathan, rendement 0,85) ; mesuré : 3 496 151 | 459 000 × 9 × 0,85 |
| Tours de refroidissement | une grande (2 086 mB/t sur 10 000) | deux grandes (18 777 mB/t sur 20 000) | la vapeur basse pression à condenser |
| Un assemblage `meu` (5 milliards de TU) | 5 milliards de HE | 38 milliards de HE | il dure autant, 36 h |

La turbine modulaire de NTM: Cursed prend aussi toute la vapeur de l'EPR, mais son courant ne dépend que
de ses générateurs : 28 424 HE/t chacun, régulée à 60 tours/s, 98 au plus sur ses 300 blocs, soit
2,79 MHE/t (0,80 fois les deux Léviathan) ; avec l'Overdrive III de NTM, près de 9 MHE/t (2,57 fois),
mesuré le 2026-12-10. C'est l'équilibrage de Cursed, pas celui de l'EPR.

Le prix de ce courant est la salle des machines : deux Léviathan, deux grandes tours, un stockage qui
reçoit 70 MHE par seconde. Le cœur, lui, n'a pas changé : sa chaleur, ses délais et ses protections
sont ceux d'avant ; seul le secondaire a changé d'échelle (tableau « L'eau »). À consigne réduite
(16 %), quatre turbines industrielles suffisent encore : le rendement ne l'interdit pas.

### L'eau

| Grandeur | Valeur | Pourquoi |
|---|---|---|
| Chaleur par mB d'eau | 24,4 TU (220 / 9) | chez NTM, 220 TU : 200 pour la vaporiser, 20 pour en faire de la vapeur dense (l'eau en vapeur, 1 → 100 mB ; la vapeur en vapeur dense, 10 → 1) ; l'EPR en vaporise neuf fois plus pour la même chaleur |
| Eau à pleine puissance | 18 777 mB/t | 459 000 / 220 × 9 |
| Réserve des générateurs | 36 000 000 mB | environ 1 400 ticks (72 s) à pleine puissance sans eau, comme la minute et demie d'un vrai GV ; neuf fois les 4 000 000 mB d'avant le rendement, pour la même durée |
| Arrêt d'urgence | sous 25 % | le niveau bas-bas des GV |
| Réserve de vapeur | 9 000 000 mB | 48 ticks ; au-delà, les soupapes rejettent |

Deux grandes tours de refroidissement de NTM referment la boucle (la vapeur basse pression redevient de
l'eau, mB pour mB ; 10 000 mB/t par tour).

### La neutronique et la conduite

| Grandeur | Valeur |
|---|---|
| Neutrons retardés | 650 pcm (uranium) ; 160 à 540 pour les autres combustibles |
| Grappes | pilotage 2 500 pcm, arrêt 7 500 pcm ; 2 % par seconde, chute en 2 s |
| Bore | 9 pcm par ppm (6 avec du plutonium) ; dilution 2 à 10 ppm/s ; boration 2 ppm/s (10 pour la marge), de la réserve |
| Xénon | 2 700 pcm à l'équilibre à pleine puissance ; pic de 5 000 pcm 50 min après un arrêt ; temps divisé par 10 |
| Contre-réactions | Doppler −2,5 pcm/degré ; modérateur −30 pcm/degré (+0,012 par ppm de bore) |
| Chaleur résiduelle | 6,5 % : 3 % (10 s), 2 % (2 min), 1 % (15 min), 0,5 % (2 h) |
| Marges d'arrêt | 1 000 pcm pour sortir les grappes d'arrêt ; 2 000 pcm pour charger un assemblage |
| Plafond de la régulation | 2 500 TU/t par assemblage chargé ; protection à 2 860 |
| Rampe | 1 % de la puissance nominale par seconde |

Démarrer un cœur neuf (2 500 ppm) : environ 2 min 30 pour sortir les grappes et diluer jusqu'à la
criticité, 2 min pour monter de la source à quelques pour cent, puis la rampe : pleine puissance en 7 min
30 environ. Le temps compte (le vrai EPR met des heures), sans lasser.

| Vérifié en jeu (simulé en accéléré dans le monde de test) | Résultat |
|---|---|
| Cœur neuf de 241 `meu`, 10 min | 99,9 % ; 295,2 → 319,5 degrés ; bore 1 538 ppm |
| Eau coupée à pleine puissance | arrêt d'urgence sur niveau bas après 1 450 ticks |
| 3 s après l'arrêt | puissance 5,2 % ; chaleur résiduelle 20 564 TU/t (4,5 %) |

### La sûreté

| Grandeur | EPR réel | Dans DoHy |
|---|---|---|
| Trains de sauvegarde | 4 systèmes de refroidissement de secours indépendants, « 300 % de redondance » (Wikipédia) | 4, chacun suffit seul ; 2 en service pour démarrer |
| Eau de secours des GV (ASG) | un train par générateur de vapeur | 4 × 3 600 000 mB, 1 350 mB/t par train sous 30 % d'eau dans les GV (neuf fois les 400 000 mB et 150 mB/t d'avant le rendement : les mêmes durées) |
| Injection de sécurité | l'eau borée de l'IRWST (NRC, U.S. EPR) | 250 mB/t par train (1 000 avec les 4), eau à 2 500 ppm et 50 degrés, sous 90 % d'eau ou 131 bar |
| Bâche de l'enceinte (IRWST) | dans l'enceinte, sous le cœur | 2 000 000 mB |
| Remplissage | — | l'eau alimentaire au-dessus de 50 % des GV : 900 mB/t par bâche ASG, puis 500 mB/t pour l'IRWST (4 500 mB d'eau alimentaire : l'eau du primaire n'a pas changé d'échelle) |
| Eau du primaire | environ 300 t | 300 000 mB ; chaleur 3,3 millions de TU par degré, au prorata de l'eau restante |
| Soupapes du pressuriseur | décharge dans l'enceinte | 176 bar (355 degrés) ; 220 TU par mB qui bout |
| Cœur découvert | — | sous 35 % d'eau : 10 000 TU par degré pour les gaines à nu ; arrêt d'urgence sous 50 % |
| Oxydation du zirconium | au-delà de 1 200 degrés | la chaleur résiduelle chauffe trois fois plus vite |
| Fusion | 2 800 degrés environ | 2 800 degrés ; la cuve cède 300 s plus tard |
| Récupérateur | chambre d'étalement d'environ 170 m², noyée sans pompe (IRSN) | noyé par l'IRWST, qui bout de la chaleur résiduelle (220 TU par mB) |
| Radier | béton sacrificiel, canal de décharge en zircone | 600 s de corium à sec pour le percer |

Le rayonnement à la porte, au contact (un bloc), en RAD/s comme le rayonnement direct de DoHy :

| État du cœur | RAD/s | mSv/s | Pourquoi |
|---|---|---|---|
| Intact | 0 | 0 | la double enceinte arrête tout |
| Dégradé (par % de dégradation) | jusqu'à 20 | jusqu'à 200 | des produits de fission dans le primaire, que l'enceinte retient mal à la porte |
| Fondu, cuve ou récupérateur noyé | 30 | 300 | retenu par l'enceinte : dangereux de près, rien au loin (0,3 RAD/s à 10 blocs) |
| Récupérateur à sec | 300 | 3 000 | le corium à nu chauffe et fume |
| Radier percé | 3 000 | 30 000 | le corium hors de l'enceinte, plus celui de NTM posé dessous (425 RAD/s le bloc avec Cursed) |
| Assemblages sortis | le danger de NTM de chacun | | le combustible chaud hors de l'eau |

La dose baisse avec le carré de la distance et passe à travers la matière comme pour toute source
directe : le réacteur, d'acier (7,8 g/cm³), arrête tout ce qui part vers l'arrière ou le haut ; la porte
est le point faible.

Pourquoi ces durées : sans eau alimentaire, l'ASG tient environ une heure (les quatre pompes primaires,
3 600 TU/t, chauffent plus que la chaleur résiduelle au bout de quelques minutes), le gavé-ouvert plus
de 24 heures ; il faut isoler les quatre trains pour faire fondre le cœur, en une heure, comme dans les
études de sûreté (une heure à trois après la perte totale de l'eau). Le récupérateur noyé tient
indéfiniment ; le percer demande l'IRWST vide, d'un accident précédent jamais réparé. L'EPR pardonne,
mais il ne pardonne pas tout.

| Vérifié en jeu (simulé en accéléré dans le monde de test) | Résultat |
|---|---|
| Eau alimentaire coupée, cœur à l'équilibre | arrêt d'urgence à 1 338 ticks ; l'ASG verse 811 800 mB en 5 min ; GV au plus bas 22 % |
| ASG vides, GV à sec | soupapes à 33 208 ticks ; injection 1 000 mB/t ; primaire au plus bas 90 % |
| IRWST vide, primaire à 30 % | gaines oxydées à 6 356 ticks, fusion à 9 431 |
| Fusion, IRWST pleine | la cuve cède 5 min plus tard ; le corium reste noyé |
| Récupérateur à sec | radier percé en 12 002 ticks (10 min) ; 15 blocs de corium dessous |

## 6 sexquinquagesies. The Twilight Forest dans la progression — succès des boss, trophées (2026-12-11)

Description : `docs/CONTENU_DOHY.md`, « The Twilight Forest dans la progression ».

- **Neuf succès, 2 200 000 $ en tout**, seulement avec le mod. Les primes suivent les marches du
  mod : 50 000 $ (R2) pour les boss qui ouvrent une branche (la Naga, la Liche, le Minoshroom, le
  Yéti alpha), 250 000 $ (R3) pour ceux qui la ferment et demandent les précédents (l'Hydre, les
  chevaliers fantômes, l'Ur-Ghast, la Reine des neiges), 1 000 000 $ (R4) pour les huit. C'est plus
  que NTM ou AE2 (1 200 000 $ chacun) : la Forêt est une aventure entière, plusieurs heures de
  donjon par branche, et un succès ne se gagne qu'une fois.
- **Ce qui compte** : un boss tué par le joueur, ou son trophée eu une fois. Rien ne se rachète : le
  trophée ne tombe que du boss, et le shop ne le vend pas.
- **L'aile du musée** : les huit trophées, +2 de robustesse d'armure. Aucune autre aile ne la
  donnait ; +2, c'est ce que donne une pièce d'armure en diamant (une armure complète en netherite
  en donne 12). Le bonus réduit les gros coups, pas les petits : il sert contre les boss, pas contre
  les monstres de tous les jours.

Leviers : les primes de `AchievementCatalogue.TWILIGHT_BOSSES`, les `rewards` de l'aile
`crepuscule` dans `data/museum.json`.

## 6 septquinquagesies. The Twilight Forest — prix de l'onglet Crépuscule, XP du Chasseur (2026-12-11)

Description : `docs/CONTENU_DOHY.md`, « The Twilight Forest dans l'économie et les métiers ».

- **Le modèle du § 1, sans exception** : un tier et un rendement horaire par objet dans
  `data/rates.csv`, le prix par `tools/gen_prices.py`. Les rendements supposent un joueur qui
  chasse dans la Forêt : un boss par structure, et chaque structure se cherche. Écaille de Naga :
  6 à 11 par Naga, une Naga par demi-heure de recherche et de combat, 20 par heure ; sang ardent :
  7 à 10 par Hydre, après le labyrinthe et le marais de feu, 8 par heure ; larmes ardentes et
  carminite : 1 à 5 et 1 à 3 par Ur-Ghast, au sommet d'une tour sombre, 3 par heure.
- **Ce qui s'achète** : le bois seulement (× 4, comme le bois vanilla). Le reste, acheté, sauterait
  la progression du mod (ses armures et ses outils sortent de ces butins), d'où `buy_markup` à 0.
- **Ce qui ne se vend pas** : les lingots (bois de fer, métal chevalier, lingot ardent), faits des
  butins vendables ; vendus, ils en multiplieraient la valeur (la règle de NTM, § 6 bis). Les
  trophées, réservés au musée (§ 6 sexquinquagesies).
- **Ce que rapporte un boss** : une Hydre, 8,5 sangs ardents à 7 500 $, environ 64 000 $ à la
  vente ; un Ur-Ghast, environ 100 000 $ (larmes et carminite). C'est le revenu RARE (60 000 $/h)
  sur le temps qu'ils prennent, en plus de leur succès (250 000 $). Le prix baisse vite avec la
  quantité vendue (S₀ = 8) : un second Ur-Ghast le même jour rapporte moins.
- **L'XP du Chasseur** : l'XP et le niveau de Bedrock de la créature vanilla la plus proche (le
  barème du § 2), entrées dans `EXTRA` de `tools/bedrock_jobs.py` pour survivre à une
  régénération. Les donjons du mod sont faits de spawners : leurs créatures ne rapportent qu'un
  quarantième, comme partout. Une Hydre au niveau 80 donne autant qu'un warden (29 000 XP).

Leviers : les lignes `twilightforest:` de `data/rates.csv` (tier, rendement, `buy_markup`), les
créatures de `EXTRA["hunter"]` dans `tools/bedrock_jobs.py`.

## 6 octoquinquagesies. Clicker — la galerie (2026-12-11)

Description : `docs/PALAMOD.md` § 31, « La galerie ».

- **Rien ne sort du clicker** : une carte ne se vend pas, ne donne ni argent ni objet ni bonus.
  La galerie est un puits de ClicCoins, comme les bâtiments ; elle ne touche ni à l'économie en
  dollars ni au Clic Shop (§ 6 sexies).
- **Le prix d'une pochette suit la production** : dix minutes de ce que rapportent les namuus,
  jamais moins de 5 K, arrondi à deux chiffres. Il reste le même effort à tous les stades du
  clicker, au prix de bâtiments que l'on n'achète pas : une pochette au lieu d'un bâtiment
  ralentit la croissance, et c'est le choix du joueur.
- **Les pochettes offertes** : une à la première visite, puis une par palier de ClicCoins
  récoltés, de 10 K en multipliant par dix — une douzaine sur toute la vie d'un clicker (le
  dernier bâtiment se compte en billions).
- **Les raretés** : 60, 27, 10 et 3 % au tirage (parmi celles qui ont des cartes). Un doublon
  rend 1, 3, 8 ou 20 éclats ; une carte se fabrique pour 5, 15, 40 ou 100 éclats. Simulé (4 000
  collections, en fabriquant dès qu'on peut la carte la plus chère à portée), il faut, en
  médiane, **32 pochettes pour 10 cartes** (4 communes, 3 rares, 2 épiques, 1 légendaire ; 18 à
  61 du premier au dernier décile), **75 pour 20 cartes** (49 à 105) et **153 pour 40** (116 à
  200) : de cinq à vingt-cinq heures de production, payées une pochette à la fois.

Leviers, dans `config/dohy/galerie.json` du serveur : `pack.seconds` et `pack.minimum` (le prix),
`milestones.first` et `milestones.factor` (les pochettes offertes), et pour chaque rareté
`weight`, `duplicate` et `craft`.

## 6 novoquinquagesies. Claims doublés et claims achetés (2026-12-12)

**Doublés.** La base passe de 5 à 10, l'arbre de 680 à 1 360 : l'arbre complet plus la base, de
685 à 1 370 claims. Les pays (256 au plus), la notation (8 au plus) et les achats s'y ajoutent sans
doublement.

**Achetés.** Le n-ième claim acheté (n depuis 0) coûte 10 000 + 2 000 n dollars, payés par la
banque de faction ; k claims coûtent donc 10 000 k + 1 000 k (k − 1).

| Claims achetés | Le dernier | En tout |
|---|---|---|
| 1 | 10 000 $ | 10 000 $ |
| 5 | 18 000 $ | 70 000 $ |
| 10 | 28 000 $ | 190 000 $ |
| 50 | 108 000 $ | 2,95 M$ |
| 100 | 208 000 $ | 10,9 M$ |
| 250 | 508 000 $ | 64,75 M$ |

Avec les revenus du § 3 (25 k$/h au début, 200 k$/h avec les fermes, 1 M$/h et plus ensuite), les
dix premiers valent quelques heures de début de partie, les cent premiers une dizaine d'heures de
fin de partie : un usage pour la banque, sans remplacer l'arbre, qui reste la grosse source.

## 6 sexagesies. Acheter un pays — 1 000 $ le point (2026-12-12)

Le prix d'un pays à l'achat : ses points de conquête (§ 6 novodecies) moins ceux déjà gagnés
dessus, fois **1 000 $**, payés par la banque de faction. Choix du joueur, parmi 250, 1 000 et
5 000 $ le point.

| Pays | Points | Prix |
|---|---|---|
| Cité du Vatican | 200 | 200 000 $ |
| Belgique | 900 | 900 000 $ |
| Royaume-Uni, Japon | 2 500 | 2,5 M$ |
| France | 3 200 | 3,2 M$ |
| Brésil | 8 800 | 8,8 M$ |
| États-Unis | 12 400 | 12,4 M$ |
| Russie | 22 000 | 22 M$ |
| Les 256 pays | 459 700 | 459,7 M$ |

Ces points sont ceux de la grille Earth24k (§ 6 novodecies). Le prix suit la grille de la carte :
sur celle du datapack de la Terre du dépôt (l'essai en CI), les pays sont plus grands — la France
5 100 points (5,1 M$), l'Espagne 4 400, l'Allemagne 4 300, le Royaume-Uni 3 900, Andorre 400,
Jersey, Guernesey et Monaco 300.

La moitié des pays coûte 1,1 M$ ou moins. Aux revenus du § 3 (200 k$/h avec les fermes, 1 M$/h
et plus ensuite), un petit voisin vaut une heure ou deux, la France trois heures de fin de
partie, le monde entier quelques centaines d'heures : l'achat raccourcit la conquête sans la
remplacer, et les events gardent leur prix (un KOTH gagné devant la France la fait tomber).

## 7. Ce qui n'est pas encore chiffré

- **NTM NEXT** : la grille est cohérente, pas éprouvée. Les cotes que le wiki ne donne pas
  (titane, cuivre rouge, carbone, silicium, caoutchouc) sont les premières à revoir si une
  partie montre un écart.
- ~~**COMPONENT**~~ : catégorie supprimée le 2026-11-05, elle n'a jamais contenu d'item
- ~~**Caisses**~~ : tables écrites le 2026-11-11, devenues six boxes le même jour (§ 6 quater)
- ~~**Niveau global**~~ : barème fixé le 2026-11-23 (§ 6 novovicies)
