---
date: 2026-12-22
tags: [paperless, analyse-fonctionnelle]
---

# Analyse fonctionnelle de Paperless

Toutes les données des exemples sont fictives.

## 1. Objectif et périmètre

Paperless classe, renomme et range dans une arborescence la paperasse d'un foyer (PDF, scans,
photos). Les documents arrivent dans une **inbox**. Chacun est validé dans une **review**, puis
déplacé dans l'**archive**.

**Dans l'application :**
- l'inbox et la review des documents, y compris la validation groupée ;
- la gestion des définitions : types, catégories de tags, tags, règles ;
- l'historique des archivages et leur annulation (voir §6.4) ;
- la vérification de cohérence des règles (voir §6.5).

**Hors de l'application :**
- consultation et recherche de l'archive (elles passent par le dossier partagé du NAS) ;
- comptes utilisateurs, base de données.

L'application sert aussi à **reprendre l'historique** : les anciens documents (habitations,
véhicules et employeurs passés compris) passent par l'inbox, ce qui permet de tester les règles et
de normaliser l'archive.

## 2. Principes

1. **Rien n'est déplacé sans validation.**
2. **Rien n'est jamais perdu ni écrasé** : si le nom existe déjà, on ajoute le suffixe `_2`, `_3`,
   etc.
3. **Le chemin est décidé uniquement par une règle.** Un type ou un tag ne fait que reconnaître et
   fournir une valeur ; il n'a ni domaine, ni catégorie, ni lien vers autre chose. Un type peut en
   revanche proposer un nom de fichier par défaut et déclarer les catégories qu'il utilise
   habituellement (voir §3.1) — jamais un chemin.
4. **Une règle se lit seule** : en la lisant, on sait quel chemin elle donne, et quel nom (le sien
   si elle le précise, sinon celui du type retenu — voir §4.2).
5. **Aucune définition n'est nécessaire pour archiver le premier document.** Les définitions
   naissent au fil des reviews.
6. **L'application propose, l'utilisateur tranche.** Quand il n'y a qu'un seul candidat, il est
   présélectionné. Quand il y en a plusieurs, l'utilisateur choisit. Quand il n'y en a aucun,
   l'utilisateur saisit ou crée.
7. **Un choix fait à la main n'est jamais écrasé** par un recalcul.
8. **Toute validation reste traçable et réversible** dans l'application, tant que le fichier
   archivé n'a pas été déplacé ou modifié en dehors d'elle (voir §6.4).

## 3. Concepts

| Concept | Rôle | Exemple |
|---|---|---|
| **Type** | Ce qu'est le document, d'après sa forme | Facture, Fiche de paie, Avis d'échéance |
| **Catégorie de tag** | Une sorte de tag | personne, habitation, véhicule, compte-bancaire, émetteur |
| **Tag** | Une chose concrète, reconnue dans le texte, qui fournit un nom de dossier | `Jean`, `Rue de la Paix`, `Kia EV6`, `Engie` |
| **Règle** | Dit, pour un cas, quel chemin et quel nom donner | Fiche de paie + « Acme » → `personnes/{personne}/travail/acme/...` |

Les quatre peuvent porter une **description** facultative : un texte libre, jamais utilisé dans la
détection, qui aide à se rappeler pourquoi la définition existe.

### 3.1 Type

- **Identifiant stable** : les règles désignent le type par cet identifiant — recalculé au
  renommage si le nom slugifie différemment, avec mise à jour en cascade des règles qui le
  référencent (voir §16) ;
- **Nom** (par exemple « Fiche de paie », qui donne `fiche-de-paie` dans les noms) ;
- **description** (facultative) ;
- **mots-clés et mode de correspondance** (voir §3.5, mécanisme commun avec les tags) ;
- **nom de fichier** (facultatif) : remplace, pour ce type, le modèle par défaut global
  `{date}_{type}` (voir §4.2) ;
- **catégories demandées** : déduites du nom de fichier ci-dessus, pas choisies — toute catégorie
  dont le nom (slugifié) apparaît comme token du modèle (ex. `{vehicule}`) est automatiquement une
  catégorie demandée du type, affichée en lecture seule. Elles sont proposées en lecture seule à
  toute règle qui sélectionne ce type (voir §3.4) ;
- **libellés de date préférés** (facultatif) : liste ordonnée, repli utilisé quand la règle retenue
  n'en a aucun (voir §7) ;
- **actif** : oui ou non.

Un type se reconnaît à sa forme, sans connaître l'expéditeur. « Facture » est un type. « Facture
d'eau » n'en est pas un : l'eau se distingue dans la règle.

### 3.2 Catégorie de tag

- **Identifiant stable** : tags, types et règles désignent la catégorie par cet identifiant —
  recalculé au renommage si le nom slugifie différemment, avec mise à jour en cascade partout où
  il est référencé (voir §16). Le texte des modèles de chemin/nom (`{vehicule}`), lui, s'apparie
  au nom slugifié **courant** de la catégorie, pas à son id : un renommage peut donc toujours
  laisser un token orphelin, signalé par l'écran de cohérence (§6.5) ;
- **Nom** : il devient le nom de la variable dans les chemins (`{vehicule}`) ;
- **description** (facultative) ;
- **couleur** de surlignage dans la prévisualisation ;
- **actif** : oui ou non.

Catégories de départ : personne, habitation, véhicule, compte-bancaire, émetteur.

### 3.3 Tag

- **Identifiant stable** : recalculé au renommage si le nom slugifie différemment (§16) — aucune
  autre définition ne référence un tag par id, rien à répercuter ailleurs ;
- **nom** : sa forme slugifiée sert dans les chemins (`Kia EV6` → `kia-ev6`) ;
- **description** (facultative) ;
- **catégorie** ;
- **valeurs de recherche et mode de correspondance** (voir §3.5, mécanisme commun avec les types).
  Exemple pour `Rue de la Paix` : « rue de la paix », « bruxelles », mode « tous requis » ;
- **actif** : oui ou non.

Les tags servent aux sujets (personnes, habitations, véhicules, comptes bancaires), actuels et
passés, et aux quelques émetteurs dont le nom apparaît dans un chemin ou qu'une règle doit
désigner. Ils ne servent ni aux domaines, ni aux catégories, ni aux contrats.

### 3.4 Règle

- **Identifiant stable** : recalculé au renommage si le nom slugifie différemment (§16) — aucune
  autre définition ne référence une règle par id, rien à répercuter ailleurs ;
- **Nom** (par exemple « Fiches de paie Acme ») ;
- **description** (facultative) ;
- **conditions** (toutes doivent être vraies) :
  - **types** (un ou plusieurs) : la règle s'applique dès que le document a l'un de ces types —
    utile pour éviter de dupliquer la même règle (même chemin, même nom) quand plusieurs types
    doivent aboutir au même endroit (par exemple une facture et un avis d'échéance du même
    fournisseur). `{type}` dans le chemin ou le nom désigne toujours le type effectivement retenu
    pour le document, pas un type particulier parmi ceux de la règle ;
  - **catégories demandées** : les catégories utilisées dans le chemin ou le nom (`{personne}`,
    `{vehicule}`). Elles se composent de deux parts : celles héritées des types sélectionnés (en
    lecture seule — voir §3.1), et celles ajoutées librement pour ce besoin précis. Entre plusieurs
    règles qui conviennent par ailleurs (même type), seules celles dont chaque catégorie demandée a
    une valeur résolue (tag retenu ou texte libre) restent candidates — c'est ce qui distingue, par
    exemple, une facture pour un véhicule d'une facture pour une habitation. Une règle seule n'est
    jamais écartée pour autant : si aucun tag de sa catégorie n'est retenu, la review demande la
    valeur plutôt que d'écarter la règle d'emblée ;
- **chemin** : modèle avec du texte fixe et des valeurs ;
- **nom** (facultatif) : remplace le nom de fichier du type retenu (lui-même facultatif — voir
  §4.2). Rare, puisque le type porte déjà le sien la plupart du temps ;
- **libellés de date préférés** (facultatif) : liste ordonnée qui oriente la présélection de la
  date (ex. « échéance, date de facture ») ; prime sur ceux du type retenu dès que non vide (même
  précédence que le nom de fichier, §4.2 — voir §7) ;
- **actif** : oui ou non.

Les contrats et les employeurs s'écrivent en dur dans la règle (`rc-familiale-xyz`, `acme`). Pas
besoin de tag pour eux.

Une règle n'a pas de condition « contient » : les distinctions nécessaires passent par le type et
les catégories demandées, ou par les valeurs de recherche propres à un tag (§3.3, §3.5). Quand deux
règles restent malgré tout valides pour un même document (même type, mêmes catégories demandées
résolues), la review les propose et l'utilisateur choisit (principe 6), comme pour tout autre cas
d'ambiguïté.

### 3.5 Mots-clés et mode de correspondance

Mécanisme commun au **type** (§3.1) et au **tag** (§3.3) : une liste de mots-clés, et un mode de
correspondance qui s'applique à toute la liste :
- **un seul suffit** : trouvé dès qu'un des mots-clés est présent ;
- **tous requis** : trouvé seulement si tous les mots-clés sont présents.

> mots-clés : « engie », « borne de recharge » · mode : tous requis
> → trouvé uniquement sur un document qui contient les deux textes.

> mots-clés : « engie », « electrabel » · mode : un seul suffit
> → trouvé dès que l'un des deux textes est présent.

Pas de structure imbriquée (pas d'« un seul suffit » combiné à un « tous requis » à l'intérieur) :
un mode s'applique à la liste entière. Pour un besoin plus complexe, plusieurs types ou plusieurs
tags valent mieux qu'une expression compliquée à lire.

Un mot-clé se recherche sur des **mots entiers**, jamais en sous-chaîne : `swde` trouve « swde
2026 » mais pas « swde2026 » collé en un seul mot ; `facture` ne se trouve pas à l'intérieur de
« facturation ».

Pour l'instant, ni « ne contient pas » ni expressions régulières (voir §13).

### 3.6 Normalisation du texte

Toute comparaison (mots-clés des types, valeurs des tags) se fait sur un texte normalisé : sans
accents ni diacritiques, en minuscules, sans apostrophes ni ponctuation, avec les espaces et
retours à la ligne multiples réduits à un seul espace. Ainsi, « ÉLECTRICITÉ » et « electricite »
sont équivalents.

### 3.7 Statistiques d'utilisation

Pour chaque type, catégorie, tag et règle, on garde :
- la **date de création** ;
- la **date de dernière utilisation** (dernier archivage où il a servi) ;
- le **nombre d'utilisations**.

Elles servent à repérer les définitions jamais ou peu utilisées. Elles sont stockées à part des
définitions (voir §9), pour que les fichiers de définitions ne soient pas réécrits à chaque
archivage.

**Réinitialiser** une définition remet sa date de dernière utilisation et son nombre d'utilisations
à zéro (la date de création est conservée). Possible à trois niveaux, toujours avec confirmation :
- **par élément**, depuis son écran liste ou son écran détail ;
- **par sorte**, une action « Réinitialiser toutes les statistiques » sur chaque écran liste
  (types, catégories, tags, règles), au même endroit que « Créer... » ;
- **toutes sortes confondues**, une action du même nom sur l'écran inbox.

Réinitialiser une **catégorie** réinitialise aussi tous ses tags : une statistique de tag n'a plus
de sens si on considère sa catégorie comme inutilisée. La confirmation le précise explicitement.

## 4. Nom et chemin

### 4.1 Slugification

Chaque partie d'un nom ou d'un chemin est slugifiée, qu'elle vienne d'un tag, d'une saisie ou d'un
texte fixe de la règle ou du type :
- minuscules, sans accents ni diacritiques ;
- tout ce qui n'est ni une lettre ni un chiffre devient un tiret, y compris les espaces et les
  underscores ;
- tirets répétés réduits à un seul, tirets de début et de fin retirés.

| Valeur | Partie |
|---|---|
| `RC Familiale` | `rc-familiale` |
| `Garage Dupont & Fils` | `garage-dupont-fils` |
| `Électricité – Été` | `electricite-ete` |

### 4.2 Nom de fichier

- **Modèle par défaut global** : `{date}_{type}`, par exemple `2026-10-15_facture.pdf`. Limité aux
  deux jetons toujours disponibles ; `{emetteur}` dépend d'une catégorie qui peut ne pas exister.
- **Résolution du modèle**, dans l'ordre : le nom de la règle choisie, sinon le nom du type
  effectivement retenu pour le document, sinon le modèle par défaut global. Un type ou une règle
  qui ne précise rien laisse la main au niveau suivant plutôt que de dupliquer `{date}_{type}`.
- **Séparateur entre parties** : l'underscore, qui n'apparaît donc jamais dans une partie.
- **Date** : toujours `aaaa-mm-jj`. Si le jour est inconnu, on met `01`.
- **Partie vide** (valeur facultative absente) : la partie et son underscore sont retirés.
- **Doublon** : suffixe `_2`, `_3`, etc. en dernière position (`2026-10-15_facture_engie_2.pdf`).
- **Extension** : celle du fichier d'origine, en minuscules. Le fichier est archivé tel quel, sans
  conversion.

### 4.3 Valeurs utilisables

| Valeur | Origine |
|---|---|
| `{date}` / `{datum}` | date retenue dans la review (`aaaa-mm-jj`) |
| `{annee}` / `{year}` / `{jaar}` | année de `{date}` (`aaaa`) |
| `{annee-1}` / `{year-1}` / `{jaar-1}` | année précédant celle de `{date}` (`aaaa`) |
| `{annee+1}` / `{year+1}` / `{jaar+1}` | année suivant celle de `{date}` (`aaaa`) |
| `{mois}` / `{month}` / `{maand}` | mois de `{date}` (`mm`) |
| `{jour}` / `{day}` / `{dag}` | jour de `{date}` (`jj`) |
| `{type}` | type retenu |
| `{emetteur}`, `{personne}`, `{habitation}`, `{vehicule}`, `{compte-bancaire}`, ou toute autre catégorie | tag retenu, ou valeur saisie dans la review |
| texte fixe | écrit dans la règle ou le type |

Le nom du token est le nom de la catégorie **slugifiée** (voir 4.1) : une catégorie nommée
« Émetteur » ou « Véhicule » se référence par `{emetteur}` ou `{vehicule}`, jamais avec la casse ou
les accents d'origine, ni avec un caractère diacritique.

Les tokens de date sont les seuls à avoir plusieurs orthographes équivalentes, une par langue de
l'application (français, anglais, néerlandais). Les tokens de catégorie, eux, n'ont qu'une seule
orthographe : celle du nom de la catégorie slugifiée, qui vient de l'utilisateur.

Une valeur obligatoire qui manque est demandée dans la review. Une valeur saisie peut être
transformée en tag : on indique alors sa catégorie et ses valeurs de recherche.

**Validation statique.** À l'enregistrement d'un type ou d'une règle, l'application vérifie, avant
d'écrire le fichier de définitions :
- que chaque token de catégorie utilisé dans un chemin ou un nom correspond à une catégorie
  existante, et — pour un type — figure dans ses propres catégories demandées ;
- que `{type}` n'est utilisé que là où un type est effectivement résolu (toujours le cas pour une
  règle, par construction) ;
- que les tokens de date sont cohérents : `{annee-1}`/`{annee+1}` n'ont de sens que parce que
  `{date}` existe toujours une fois la review complète ; un libellé de date préféré ne pointant
  vers aucune date plausible est signalé, pas bloquant ;
- que le chemin d'une règle ne peut pas sortir de l'archive : pas de segment de départ qui le
  rendrait absolu, pas de remontée de dossier (`..`). Un chemin de règle reste toujours relatif à
  la racine de l'archive.

Une définition invalide n'est pas enregistrée ; l'erreur est expliquée dans l'interface.

### 4.4 Arborescence de référence

Les variables sont les catégories de tags. Les contrats et les employeurs sont écrits en dur dans
les règles.

```
archive/
├── personnes/{personne}/
│   ├── identite/  sante/  scolarite/  pension/
│   ├── travail/<employeur>/contrats/
│   ├── travail/<employeur>/fiches-de-paie/{annee}/
│   ├── abonnements/{emetteur}/
│   └── assurances/<type>-<contrat>/
├── habitations/{habitation}/
│   ├── acquisition-bail/  eau/  taxes/
│   ├── assurances/<type>-<contrat>/
│   ├── energie/{emetteur}/
│   ├── abonnements/{emetteur}/
│   └── travaux-entretien/{annee}/
├── vehicules/{vehicule}/
│   ├── achat/  controle-technique/  taxes/
│   ├── assurances/<type>-<contrat>/
│   └── entretien/{annee}/
├── comptes-bancaires/{compte-bancaire}/
│   ├── contrats/  courriers/
│   ├── releves/{annee}/
│   └── assurances/<type>-<contrat>/
└── divers/
    ├── impots/{annee}/
    ├── assurances/<type>-<contrat>/
    ├── abonnements/{emetteur}/
    ├── achats-garanties/  administratif/
    └── a-classer/
```

`<...>` désigne un texte fixe écrit dans la règle.

## 5. Traitement d'un document

Le traitement se fait en deux temps : une **extraction** lente et conservée, puis une
**détection** rapide et recalculée à la demande.

### 5.1 Arrivée dans l'inbox

- L'inbox est parcourue **récursivement** : chaque fichier, à quelque niveau qu'il soit, est un
  document indépendant.
- Les fichiers et dossiers techniques sont **ignorés** (paramètre `PAPERLESS_INBOX_IGNORE`, voir
  §9.1). Ils n'apparaissent pas dans l'inbox.
- Un fichier n'est pris en compte que lorsque sa **taille est stable** depuis quelques secondes,
  pour ne pas lire un fichier en cours de copie.
- Un fichier d'un format non supporté apparaît comme « non supporté », avec la raison. Pour un
  HEIC : régler l'iPhone sur « Le plus compatible » ou utiliser le scanner de documents.

### 5.2 Extraction (worker)

Les extractions passent par une **file d'attente en arrière-plan**, dans l'ordre d'arrivée, avec un
nombre d'extractions simultanées réglable (`PAPERLESS_OCR_WORKERS`).

Pour chaque document, **page par page** :
- couche texte du PDF si elle existe **et semble fiable**, sinon OCR Tesseract (français,
  néerlandais, anglais) ;
- position de chaque mot ;
- texte normalisé et sa correspondance avec le texte original (pour le surlignage).

Certains PDF scannés par un logiciel tiers portent déjà une couche texte, issue d'un OCR fait à
l'époque, parfois de mauvaise qualité (colonnes mélangées, mots fusionnés — voir §6.2 de
l'architecture pour le détail de la détection). Une telle couche est détectée **page par page** et
traitée comme absente sur les pages concernées : l'extraction bascule sur l'OCR normal pour ces
pages-là plutôt que de reproduire indéfiniment le même texte illisible, y compris après
« Ré-analyser ». Un même document peut ainsi mélanger des pages gardant leur couche texte d'origine
et d'autres repassées par l'OCR.

Le résultat est écrit dans `PAPERLESS_DATA/analyses/`, indexé par l'empreinte du contenu du
fichier. Il ne change plus, sauf si on demande « ré-analyser ». Un fichier remplacé dans l'inbox a
une autre empreinte : c'est un nouveau document, extrait automatiquement.

### 5.3 Détection (à la demande)

Calculée en mémoire à partir du texte extrait et des définitions actuelles. Jamais conservée.

1. **Type** : on cherche les mots-clés de chaque type actif, selon son mode de correspondance
   (« un seul suffit » ou « tous requis » — voir §3.1). Le type le plus probable est
   présélectionné. Les autres types trouvés sont proposés.
2. **Tags** : on cherche les valeurs de chaque tag actif. Pour chaque catégorie, un seul tag trouvé
   est retenu automatiquement. Si plusieurs sont trouvés, aucun n'est retenu et l'utilisateur
   choisit.
3. **Dates** : toutes les dates sont relevées avec leur libellé (voir §7). Une est présélectionnée.
4. **Règles** : on évalue chaque règle active avec le type et les tags retenus. Une seule règle
   valide est présélectionnée. Si plusieurs sont valides, aucune ne l'est et l'utilisateur choisit.
   Si aucune n'est valide, on propose le repli `divers/a-classer/` avec le nom par défaut.
5. **Nom et chemin** proposés, d'après la résolution du §4.2.

**Score de confiance.** Chaque candidat (type, tag, règle) présélectionné affiche un indicateur de
confiance. Le calcul précis reste à spécifier (point ouvert, voir §14) ; il ne remplace pas le
principe 6 — un score bas n'empêche jamais la présélection, il aide seulement à repérer les cas à
vérifier de plus près.

La détection est donc **toujours à jour** : après la création ou la modification d'un type, d'une
catégorie, d'un tag ou d'une règle, toute l'inbox reflète immédiatement les nouvelles définitions,
sans refaire l'OCR.

### 5.4 Choix de l'utilisateur

Les choix faits dans la review (type, tags, date, règle, valeurs saisies) sont **enregistrés avec
l'analyse du document**. Ils survivent à « laisser en attente » et à un redémarrage. Ils **priment
sur la détection** : un recalcul ne les écrase jamais. Le bouton « revenir aux propositions » les
efface. Quand le type ou les tags changent, les règles sont réévaluées en tenant compte des choix.

Deux sortes de choix de règle, qui ne se comportent pas pareil face à un recalcul :
- **une règle choisie parmi les candidates détectées** : reste valable tant qu'elle fait encore
  partie des candidates après recalcul (le type ou les tags ont pu changer entre-temps) ; sinon, la
  détection reprend la main ;
- **une règle choisie à la main, en dehors des candidates** (voir §6.2, recherche libre) : prime
  toujours, sans être revérifiée — un choix explicite n'a pas besoin de continuer à correspondre ;
- **« Aucune règle »**, choisi explicitement : reste respecté même s'il ne reste plus qu'une seule
  règle candidate après recalcul. Sans cette distinction, la présélection automatique du candidat
  unique écraserait silencieusement ce choix.

## 6. Écrans

### 6.1 Inbox

La liste des documents en attente. Pour chacun : son sous-dossier éventuel, le nom et le chemin
proposés, ou l'indication de ce qui manque (règle à choisir, valeur à saisir). Un document en cours
d'extraction est signalé comme tel, et l'avancement global est affiché (« 312 sur 450 analysés »),
poussé en direct vers l'écran (voir architecture §6.3). Un document déjà extrait peut être traité
sans attendre les autres. Quand aucune règle active ne correspond, mais qu'une règle désactivée
aurait correspondu (même type, mêmes catégories demandées), un avertissement la signale par son nom
plutôt que de laisser le document tomber silencieusement dans le repli par défaut.

**Filtres :**
- **« prêts »** : une seule règle valide, toutes les valeurs présentes, un seul type, une date
  présélectionnée ;
- par **règle** et par **type**, pour traiter à la suite tous les documents d'une même sorte ;
- **non supportés**.

**Validation groupée :** on coche une partie ou la totalité des documents, puis « Valider la
sélection ». Avant de confirmer, on voit la liste des noms et chemins qui seront créés, et on peut
décocher ce qui ne va pas.

### 6.2 Review d'un document

**Prévisualisation** du document avec surlignage :
- mots-clés du type ;
- tags trouvés, dans la couleur de leur catégorie ;
- dates trouvées.

À côté du type, de chaque catégorie de tag et de la date, dans les choix de droite, un bouton
affiche ou masque le surlignage correspondant (plutôt qu'une légende séparée dans la
prévisualisation).

Un clic sur une date surlignée la sélectionne.

**Choix**, chacun présélectionné quand il n'y a qu'un candidat :
- **type** : parmi ceux trouvés, ou n'importe quel autre, ou un nouveau ; une fois une règle
  choisie, la liste regroupe d'abord ses types associés, puis les autres, et marque ceux détectés
  dans le texte (associés à la règle ou non). Pour chaque type proposé, on voit les mots-clés
  détectés et le mode de correspondance appliqué (un seul suffit / tous requis) — la même
  explication que pour les tags et les dates ;
- **tags** : par catégorie, parmi ceux trouvés, ou n'importe quel autre, ou une saisie (avec
  l'option « créer un tag ») ;
- **date** : parmi celles trouvées, avec leur libellé, ou une saisie ;
- **règle** : parmi les règles valides, de la plus précise (le plus de conditions) à la moins
  précise. Pour chacune, on voit le nom et le chemin qu'elle donnerait, et pourquoi elle convient.
  On peut aussi **chercher et choisir n'importe quelle autre règle**, active ou non, même si elle
  ne fait pas partie des candidates (voir §5.4 : ce choix explicite prime sans être revérifié).

**Résultat** : le nom et le chemin finaux, mis à jour à chaque choix.

**Actions :**
- **Valider** : déplace le fichier dans l'archive (en créant les dossiers, avec le suffixe `_2` si
  besoin), met à jour les statistiques d'utilisation du type, des tags retenus (et de leurs
  catégories) et de la règle choisie, ajoute une entrée à l'historique des archivages (voir §6.4),
  puis jette l'analyse du document. Si son sous-dossier de l'inbox devient vide, il est supprimé.
- **Supprimer** : supprime le fichier, après confirmation, sans corbeille.
- **Ré-analyser** : refait l'extraction (OCR compris) et efface les choix.
- **Laisser en attente** : passer à autre chose. Le document reste dans l'inbox avec ses choix.
- **Revenir aux propositions** : efface les choix et revient à la détection.
- **Créer une règle** : préremplie avec le type, les tags retenus et le chemin. On voit tout de
  suite si elle convient au document, avec l'explication de chaque condition, et on peut la tester
  sur le reste de l'inbox avant de l'enregistrer.

### 6.3 Définitions

Une page par sorte de définition (types, catégories, tags, règles) : lister, créer, modifier,
désactiver, réactiver, supprimer.

- La liste affiche la date de création, la date de dernière utilisation et le nombre
  d'utilisations. On peut trier par dernière utilisation, et les définitions jamais utilisées sont
  signalées.
- Une **règle désactivée** n'est plus proposée, mais on peut encore la tester.
- Un **tag désactivé** n'est plus détecté. Les règles qui demandent sa catégorie fonctionnent avec
  les autres tags.
- **Supprimer un type ou une catégorie qu'une règle cite** affiche les règles concernées et propose
  de le désactiver à la place. Un tag n'est jamais cité par une règle (seule sa catégorie peut
  l'être) : il se supprime directement.
- Supprimer une définition supprime aussi ses statistiques.
- Pour une règle ou un tag, on peut voir les documents de l'inbox qui lui correspondent.

### 6.4 Historique des archivages

Un écran listant chaque archivage effectué : document d'origine (chemin dans l'inbox au moment de
la validation), chemin et nom d'archivage obtenus, date, et s'il a depuis été annulé.

- **Annuler** une entrée : propose de redéplacer le fichier de l'archive vers son emplacement
  d'origine dans l'inbox, à condition que le fichier soit toujours présent à l'endroit archivé
  **et** que son empreinte n'ait pas changé depuis (sinon : modifié en dehors de l'application,
  annulation refusée avec explication).
- Si un fichier existe déjà à l'emplacement d'origine dans l'inbox (reconstitué entre-temps), le
  fichier qui revient prend le suffixe `_2`, `_3`, etc. (principe 2).
- L'annulation remet le document dans l'inbox avec une analyse à refaire (l'ancienne a été jetée à
  la validation) et décrémente les statistiques d'utilisation (type, tags, règle) de un.
- Pas de limite dans le temps : toute entrée reste annulable tant que les deux conditions
  ci-dessus tiennent.

### 6.5 Cohérence des règles

Un écran de vérification globale, indépendant du contenu actuel de l'inbox, accessible depuis la
page des règles. Il signale :
- les **recouvrements totaux** entre règles actives (mêmes types, mêmes catégories demandées) :
  elles seront toujours proposées ensemble, jamais départagées automatiquement ;
- les règles qui **citent un type ou une catégorie désactivé ou supprimé** ;
- les **catégories demandées jamais utilisées** dans le chemin ou le nom d'une règle (la condition
  filtre les candidats mais ne sert à rien d'autre : probablement une erreur de saisie) ;
- les **catégories demandées sans aucun tag actif** : la condition ne pourra jamais se résoudre
  automatiquement, toujours une saisie manuelle en review.

Purement informatif : rien n'est désactivé ou modifié automatiquement, l'utilisateur corrige à la
main s'il le souhaite.

## 7. Dates

Le jour est toujours lu avant le mois.

| Format | Exemples | Résultat |
|---|---|---|
| Jour-mois-année numérique, avec `/`, `.` ou `-`, jour et mois sur 1 ou 2 chiffres | `17/04/2023`, `2.4.2008` | date complète |
| Pareil, avec une année sur 2 chiffres | `31/01/00`, `03.05.22` | `00`–`49` → 20xx, `50`–`99` → 19xx |
| ISO | `2023-04-17` | date complète |
| Jour, mois en lettres (fr, nl, en, abrégé ou non), année | `17 avril 2023`, `1er mars 2003`, `17 mrt 2023` | date complète |
| Ordre anglais | `April 17, 2023` | date complète |
| Mois et année | `03/2003`, `mars 2003`, `maart 2003` | jour 01 |

**Écartés :** les 8 chiffres collés (`20230417`), l'ordre américain mois/jour, les chiffres séparés
par des espaces (`03 05 22`).

**Contrôles :** la date doit exister et tomber entre 1950 et deux ans après aujourd'hui.

**Libellé :** le texte qui précède sur la même ligne (« Date », « Échéance », « Liège, le »). Sinon,
l'en-tête de colonne juste au-dessus. « du 01/05/2008 au 01/08/2008 » donne deux dates, de libellés
« du » et « au ».

**Présélection :** la date dont le libellé correspond au premier libellé préféré trouvé, dans
l'ordre, parmi ceux de la règle choisie, sinon ceux du type retenu (même précédence que le nom de
fichier, §4.2) — le type et la règle se définissent chacun une liste ordonnée de libellés préférés
(ex. « échéance, date de facture »), la règle primant entièrement dès qu'elle en a au moins un —
le libellé préféré matché (comparé en fin de libellé trouvé, pas en égalité stricte : un libellé
préféré « du » matche un libellé trouvé « Bulletin de paie Période du ») est alors affiché tel quel
à la place du libellé brut trouvé, souvent chargé de texte en trop (titre du document, en-tête).
Sinon, celle dont le libellé ressemble à une date d'émission (fr, nl, en). Sinon, la première du
document.

## 8. Exemples de règles (fictifs)

> **Électricité Engie**
> type Facture · demande `{habitation}`, `{emetteur}` · tag Engie (catégorie émetteur) retenu
> → `habitations/{habitation}/energie/{emetteur}/` · nom par défaut (celui du type Facture, ou
> `{date}_facture_{emetteur}` à défaut)
> → `habitations/rue-de-la-paix/energie/engie/2026-10-15_facture_engie.pdf`

> **Eau SWDE**
> type Facture · demande `{habitation}`, `{emetteur}` · tag SWDE (catégorie émetteur) retenu
> → `habitations/{habitation}/eau/`

> **Gaz Engie**
> types Facture, Avis d'échéance · demande `{habitation}`, `{emetteur}` · tag Engie retenu
> → `habitations/{habitation}/energie/gaz/`
>
> Une facture et un avis d'échéance du même fournisseur archivent au même endroit : une seule
> règle, plutôt qu'une par type.

> **Fiches de paie Acme**
> type Fiche de paie · demande `{personne}` · date préférée « Période du »
> → `personnes/{personne}/travail/acme/fiches-de-paie/{annee}/` · nom `{date}_fiche-de-paie_acme`
> → `personnes/jean/travail/acme/fiches-de-paie/2026/2026-03-01_fiche-de-paie_acme.pdf`

> **RC familiale**
> type Avis d'échéance · aucune catégorie demandée (contrat écrit en dur dans la règle)
> → `divers/assurances/rc-familiale-12-345678/` · nom `{date}_avis-echeance_rc-familiale`

> **Recharge de la Kia chez Engie**
> type Facture · demande `{vehicule}`, `{emetteur}` · tag Engie retenu
> → `vehicules/{vehicule}/entretien/{annee}/`
> → `vehicules/kia-ev6/entretien/2026/`

Pour une facture Engie mentionnant une recharge de véhicule, les règles « Électricité Engie » et
« Recharge de la Kia chez Engie » sont toutes deux valides si les tags habitation et véhicule sont
tous deux retenus. La review les propose et l'utilisateur choisit (voir §3.4 : sans condition
« contient », ce cas se règle par la catégorie demandée résolue, ou par le choix manuel quand les
deux le sont).

## 9. Configuration et stockage

Deux sortes de configuration, séparées :
- la **configuration technique** (comment l'application tourne) : des paramètres à valeurs par
  défaut, modifiables par variable d'environnement ou dans le `docker-compose`, jamais dans
  l'interface ;
- les **définitions** (comment classer) : des fichiers dans `PAPERLESS_DATA/definitions/`, gérés
  dans l'interface.

### 9.1 Paramètres techniques

| Paramètre | Défaut | Rôle |
|---|---|---|
| `PAPERLESS_INBOX` | `~/paperless/inbox` | documents à valider (surveillé, récursif) |
| `PAPERLESS_ARCHIVE` | `~/paperless/archive` | documents archivés |
| `PAPERLESS_DATA` | `~/.paperless` | données internes de l'application |
| `PAPERLESS_INBOX_IGNORE` | `.*, ._*, @eaDir, #recycle, Thumbs.db, desktop.ini` | fichiers et dossiers ignorés dans l'inbox |
| `PAPERLESS_OCR_WORKERS` | 1 ou 2 | extractions simultanées |
| adresse d'écoute | `127.0.0.1` | à ouvrir au réseau si besoin (voir §10) |
| délai de stabilité | quelques secondes | attente avant de prendre en compte un fichier déposé |

### 9.2 Contenu de `PAPERLESS_DATA`

- `definitions/` : `types.yaml`, `categories.yaml`, `tags.yaml`, `rules.yaml`, lisibles et
  modifiables à la main ;
- `usage.json` : les statistiques d'utilisation (voir §3.7), indexées par l'identifiant de chaque
  définition ;
- `analyses/` : pour chaque document de l'inbox, le résultat de l'extraction (voir §5.2) et les
  choix de l'utilisateur (voir §5.4). Jetés à la validation ou à la suppression ;
- `historique.jsonl` : le journal des archivages (voir §6.4), ajouté à chaque validation, jamais
  réécrit (append-only).

Les définitions, les statistiques et l'historique sont personnels. Ils ne sont jamais dans le
dépôt Git.

### 9.3 Fichiers de définitions

- **YAML, un fichier par sorte.** Jackson (dé)sérialise directement les classes du modèle : les
  clés reprennent leurs noms de champ anglais (`name`, `active`, `typeIds`...), les textes sont
  toujours écrits entre guillemets, et un champ obligatoire absent du fichier fait échouer le
  rechargement avec une erreur explicite plutôt que silencieusement.
- Toute écriture (depuis l'interface comme après une modification à la main détectée) passe par la
  validation statique du §4.3 avant d'être acceptée.
- Les commentaires écrits à la main sont perdus quand l'application réécrit un fichier.
- **Écriture atomique** : fichier temporaire, puis renommage.
- **Copie de la version précédente** (`rules.yaml.bak`, etc.) à chaque écriture.
- **Rechargement automatique** après une modification à la main. Si le fichier est invalide,
  l'erreur est affichée et la dernière version valide est conservée.

Exemple :

```yaml
- id: "r-014"
  name: "Fiches de paie Acme"
  description: "Paie mensuelle, employeur Acme"
  typeIds:
  - "fiche-de-paie"
  path: "personnes/{personne}/travail/acme/fiches-de-paie/{annee}"
  preferredDateLabels:
  - "Période du"
  requestedCategories:
  - "personne"
  active: true
```

### 9.4 Formats acceptés

PDF, JPEG, PNG, archivés tels quels. Le HEIC n'est pas supporté. Chaque image est un document
indépendant : un recto et un verso donnent deux fichiers (le second avec `_2` si le nom est le
même).

## 10. Déploiement et sécurité

Accès **réseau local**. Sur le NAS, la protection est le **Basic Auth de Traefik** (un middleware
`basicAuth`), pas un mécanisme propre à l'application.

- **Machine locale** : l'application écoute sur `127.0.0.1` par défaut. Un paramètre permet de
  l'ouvrir au réseau. Les dossiers prennent leurs valeurs par défaut.
- **NAS (Docker)** :
  - le conteneur ne publie aucun port. Traefik le sert sur `paperless.home.<domaine>` avec le
    certificat Let's Encrypt existant (`*.home` pointe vers l'IP interne du NAS) ;
  - le middleware Traefik `basicAuth` protège l'accès en amont de l'application : un identifiant et
    un mot de passe partagés par le foyer, hash généré avec `htpasswd` ou `openssl passwd -apr1` ;
  - les trois dossiers sont montés comme volumes et fixés dans le `docker-compose` (dans le
    conteneur, `~` est le dossier personnel du conteneur) ;
  - l'inbox est partagée en écriture et l'archive en lecture seule pour la famille.
    `PAPERLESS_DATA` n'est pas partagé.

**Stack :** Java 25, Spring Boot 4, Thymeleaf, Shadleaf, htmx 4. Tesseract en outil externe. Tests
uniquement avec des données fictives.

## 11. Choix de conception

| Question | Réponse |
|---|---|
| Combien de choses définir avant le premier document ? | Aucune. Sans règle, le document est proposé dans `divers/a-classer/`. Types, tags et règles se créent depuis la review. |
| En lisant une seule règle, peut-on prévoir le nom et le chemin ? | Oui, à deux indirections près : la valeur des tags (`{personne}` devient le slug du tag retenu), et le nom de fichier quand il vient du type plutôt que de la règle elle-même. |
| Pour changer un chemin, un seul endroit ? | La règle. Pour changer le dossier d'un sujet : le nom du tag. |
| Pour changer un nom de fichier par défaut pour toute une sorte de document ? | Le type. |
| Plusieurs règles conviennent ? | La review les propose toutes et l'utilisateur choisit. |
| Mécanisme ou règle de plus ? | Tags pour les sujets et quelques émetteurs (ils évitent de répéter adresses, plaques et noms). Tout le reste se fait par des règles. |
| Protection sans comptes ? | `127.0.0.1` en local. Sur le NAS : Traefik derrière un `basicAuth` (identifiant/mot de passe partagés, pas de comptes individuels). |
| Corbeille ? | Non. Suppression après confirmation. Un archivage, lui, reste annulable (voir §6.4) — ce n'est pas une corbeille, juste la traçabilité d'une action que l'application a elle-même effectuée. |
| Définitions modifiables dans l'interface ? | Oui, entièrement. Les fichiers YAML restent modifiables à la main. |

## 12. Découpage en tranches verticales (proposition)

Ce découpage est une proposition de départ ; le détail (critères d'acceptation, ordre définitif)
se construit dans `docs/backlog.md`.

1. Inbox : parcours récursif, fichiers ignorés, stabilité, liste, prévisualisation, suppression.
2. Extraction : file d'attente, couche texte et OCR, avancement en direct, ré-analyse.
3. Validation avec le repli `divers/a-classer/`, le nom par défaut, la slugification et `_2`.
4. Types : définition (description, mots-clés, mode un seul/tous), détection, choix dans la
   review, choix conservés, explication affichée.
5. Règles sans tags : définition, évaluation, choix, création depuis la review avec test.
6. Dates : détection, libellés, choix, saisie.
7. Catégories et tags : définition, détection, choix, saisie, création depuis une saisie.
8. Catégories demandées : au type (RO pour la règle) et à la règle (ajout libre) ; résolution du
   nom de fichier type → règle.
9. Surlignage dans la prévisualisation et clic sur une date.
10. Filtres de l'inbox et validation groupée.
11. Pages de gestion des définitions (désactivation, suppression avec avertissement, statistiques
    d'utilisation).
12. Validation statique des définitions à l'écriture.
13. Historique des archivages et son annulation.
14. Cohérence des règles (lint).
15. Déploiement Docker derrière Traefik.

## 13. Évolutions possibles, écartées pour l'instant

- **Conversion des HEIC** en JPEG à l'extraction (avec `heif-convert`, en appliquant
  l'orientation), l'original n'étant supprimé qu'après l'archivage du JPEG.
- **Fusion de plusieurs documents** de l'inbox en un PDF (PDFBox), pour les recto-verso et les
  lettres photographiées page par page.
- **Archivage en PDF cherchable** : couche texte invisible issue de l'OCR, pour retrouver le
  contenu par la recherche du NAS. Facile pour les images (sortie `pdf` de Tesseract), plus lourd
  pour les PDF scannés (OCRmyPDF). C'est l'évolution la plus utile, puisque l'application ne
  cherche pas dans l'archive.
- **Nom du sous-dossier de l'inbox comme indice** pour présélectionner un tag.
- **Conditions « ne contient pas »** et **expressions régulières**.
- **Priorité manuelle par règle** pour départager les candidats à égalité : le choix doit rester à
  la review, pas préréglé à l'avance.
- **Tag multi-valeurs par catégorie** (deux personnes sur un même document) : rendrait le tag
  difficile à utiliser comme token simple dans un chemin.

## 14. Points ouverts

- **Score de confiance (§5.3, §6.2)** : le principe est accepté, mais le calcul (à partir de quoi,
  affiché comment) reste à spécifier avant implémentation.
- **Cohérence des règles (§6.5)** : la liste des vérifications ci-dessus est un point de départ, à
  affiner une fois l'écran dessiné.

## 15. Presets de configuration

Demande hors découpage initial (§12), ajoutée après coup — voir tranche 17 du backlog. Un preset
est un jeu nommé de types, catégories, tags et règles, prêt à l'emploi : un point de départ pour un
nouveau foyer ou une nouvelle langue de documents, plutôt que de tout construire à la main depuis
la review.

- **Contenu** : types, catégories, tags et règles. Jamais les statistiques d'utilisation —
  propres au foyer, sans rapport avec un jeu de définitions partageable.
- **Deux origines** : intégrés (livrés avec l'application, lecture seule, pas de suppression) ou
  personnels (sauvegardés depuis l'interface ou importés, modifiables, exportables, supprimables).
- **Appliquer un preset remplace** entièrement les types, catégories, tags et règles actuels — pas
  de fusion, pas de résolution de collision d'identifiant : plus simple à comprendre (« je démarre
  avec ce preset »). Pour ne jamais rien perdre, l'ensemble actuel est automatiquement sauvegardé
  comme un nouveau preset personnel avant le remplacement (sauf s'il est déjà vide, où rien n'est
  à sauvegarder) ; le réappliquer plus tard restaure l'état précédent — c'est l'annulation. Les
  statistiques d'utilisation des définitions actuelles sont réinitialisées à cette occasion ; le
  nombre total de documents archivés, indépendant des définitions, ne l'est pas.
- **Sauvegarder** l'ensemble actuel comme preset personnel : nommé par l'utilisateur, avec le choix
  d'inclure ou non les tags. Les tags sont des valeurs concrètes du foyer (noms, plaques,
  adresses) — à inclure pour une sauvegarde de secours, à exclure pour un preset destiné à être
  réutilisé ou partagé ailleurs (y compris embarqué dans le dépôt, qui ne doit alors contenir que
  des tags fictifs, comme tout le reste du dépôt).
- **Exporter**/**importer** : un fichier autonome, au même format que le stockage (voir
  architecture §8) — un preset exporté puis importé ailleurs redonne exactement le même contenu.
  Un import est validé comme n'importe quelle définition avant d'être accepté (tokens de catégorie
  connus, chemins de règle qui ne sortent pas de l'archive — §4.3).

## 16. Recalcul de l'identifiant au renommage

Demande hors découpage initial (§12), ajoutée après coup — notes de tranches 4/5/7 du backlog.
L'identifiant d'un type, d'une catégorie, d'un tag ou d'une règle n'est pas figé à la création : il
est **recalculé au renommage** si le nouveau nom slugifie différemment, avec mise à jour en
cascade de toute référence stockée par id. Avant ce choix, l'identifiant restait celui de la
création pour toujours ; problème repéré à l'usage, en renommant un type sans que le segment de
chemin obtenu par `{type}` ne change jamais en conséquence (voir §4.4).

- **Déclenchement** : seulement si le nom slugifié change (`Slugifier.slugify(nouveau nom)` diffère
  de l'id actuel) — une casse ou des accents qui slugifient pareil ne changent rien. En cas de
  collision avec un id existant, même convention de suffixe `_2`/`_3` qu'à la création.
- **Cascade, par sorte** :
  - Type renommé → les règles qui le citent (leur liste de types) suivent sur le nouvel id.
  - Catégorie renommée → les tags de cette catégorie, les types qui la demandent, et les règles qui
    l'ajoutent, suivent tous sur le nouvel id.
  - Tag ou règle renommé → rien à répercuter : aucune autre définition ne les référence par id.
  - Dans tous les cas, les statistiques d'utilisation suivent sur le nouvel id (elles ne sont ni
    réinitialisées, ni perdues).
- **Ce que la cascade ne touche jamais** : le texte des modèles de chemin/nom (`{vehicule}`), qui
  s'apparie au nom slugifié **courant** de la catégorie, pas à son id (§3.2, §4.4 — mécanisme
  distinct, déjà existant). Un renommage de catégorie peut donc toujours laisser un token orphelin
  dans un modèle, indépendamment de la cascade d'id : signalé par l'écran de cohérence (§6.5), pas
  corrigé automatiquement.
- **Si la cascade — ou un token devenu orphelin — laisse l'état incohérent**, le renommage redirige
  vers l'écran de cohérence des règles plutôt que vers la liste habituelle, avec un message
  expliquant que le renommage en est la cause. Sans incohérence, redirection normale.
