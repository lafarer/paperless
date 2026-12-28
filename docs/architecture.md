---
date: 2026-12-22
tags: [paperless, architecture]
---

# Architecture de Paperless

Ce document décrit la structure du code et les décisions techniques. Le besoin et les règles
métier sont dans `docs/analyse-fonctionnelle.md`, auquel il renvoie par numéro de section (§).

## 1. Contexte technique

- Application web **mono-utilisateur**, **une seule instance**, sur une machine locale ou dans un
  conteneur Docker sur le NAS.
- **Aucune base de données** : définitions en YAML, analyses et statistiques en fichiers JSON.
- **Deux dépendances externes lourdes** : l'extraction de texte des PDF (PDFBox, dans le processus)
  et l'OCR (Tesseract, en processus externe).
- **Stack** : Java 25, Spring Boot 4, Thymeleaf, Shadleaf, htmx 4. Pages rendues côté serveur, sans
  application JavaScript monopage.

## 2. Style d'architecture

**Un cœur métier pur, des ports seulement pour les vraies dépendances externes, et des packages
organisés par fonctionnalité.**

- **Le cœur (`core`)** contient toute la logique de classement : normalisation, slugification,
  dates, définitions, détection, calcul du nom et du chemin. C'est du Java simple, sans Spring,
  sans entrées-sorties, sans horloge système (la date du jour est passée en paramètre). Il est
  entièrement testable par des tests unitaires rapides.
- **Des ports** (interfaces) seulement là où le cœur ou les cas d'usage dépendent de l'extérieur :
  extraction du texte, stockage des définitions, stockage des analyses, stockage des statistiques,
  stockage de l'historique des archivages, fichiers de l'inbox et de l'archive. Chacun a une
  implémentation réelle et une implémentation en mémoire pour les tests.
- **Une coquille Spring mince** : configuration, scan de l'inbox, worker d'extraction, contrôleurs
  web.

**Ce qu'on ne fait pas :** une classe par cas d'usage, des objets de transfert et des conversions à
chaque frontière, des modules Gradle séparés. Si une couche n'apporte rien, on ne la crée pas.

## 3. Structure des packages

```
paperless/
├── core/                       pur, sans Spring
│   ├── document/                format de fichier (DocumentFormat), partagé par inbox/extraction/storage/web
│   ├── text/                   normalisation, correspondance texte normalisé ↔ original
│   ├── naming/                 slugification, modèles de nom et de chemin, résolution type→règle, suffixe _2
│   ├── dates/                  reconnaissance des dates, libellés, présélection
│   ├── definitions/            Type, Category, Tag, Règle, KeywordMatch (mots-clés + mode), Definitions (instantané)
│   ├── detection/               Detector : texte + définitions + choix → Proposition (avec score de confiance)
│   ├── validation/             StaticValidator : vérifie un Type/Rule avant écriture (§4.3 de l'analyse)
│   └── linting/                 RuleLinter : diagnostics de cohérence entre règles actives (§6.5 de l'analyse)
├── inbox/                      scan, fichiers ignorés, stabilité, liste des documents
├── extraction/                 port TextExtractor, adaptateurs PDFBox et Tesseract, file d'extraction
├── storage/                    adaptateurs YAML (définitions), JSON (analyses, usage.json, historique.jsonl)
├── archiving/                  validation unitaire et groupée, statistiques, nettoyage, journal + annulation
├── config/                     paramètres techniques (PaperlessProperties)
└── web/                        contrôleurs, vues Thymeleaf, fragments htmx, flux SSE
```

**Règles de dépendance :**
- `core` ne dépend d'aucun autre package, ni de Spring.
- `web` dépend des autres packages, aucun ne dépend de `web`.
- Les adaptateurs (`storage`, `extraction`, fichiers dans `inbox` et `archiving`) implémentent des
  ports définis dans le package qui les utilise.

Ces règles sont vérifiées par un test (Spring Modulith ou ArchUnit).

## 4. Le cœur métier

### 4.1 Modèle

| Élément | Rôle | Référence |
|---|---|---|
| `Type`, `Category`, `Tag`, `Rule` | définitions, objets immuables (`record`), chacun avec un identifiant stable | §3.1 à §3.4 |
| `KeywordMatch` | liste de mots-clés + mode (`ANY`/`ALL`), utilisée aussi bien par `Type` que par `Tag` | §3.1, §3.3, §3.5 |
| `Definitions` | instantané immuable de toutes les définitions, avec un numéro de version | §3 |
| `ExtractedText` | texte original, mots et positions par page, texte normalisé et correspondance | §5.2 |
| `UserChoices` | choix faits dans la review (type, tags, date, règle, valeurs saisies) | §5.4 |
| `Proposition` | résultat de la détection : candidats, sélections, valeurs manquantes, nom, chemin, explications, score de confiance | §5.3 |
| `ArchivingEntry` | une ligne de l'historique : chemin d'origine, chemin d'archivage, date, annulée ou non | §6.4 |
| `RuleDiagnostic` | un constat du linter : recouvrement, référence orpheline, catégorie inutile ou sans tag | §6.5 |

### 4.2 Détection

```
Detector.detect(ExtractedText, Definitions, UserChoices, LocalDate aujourdhui) → Proposition
```

Fonction pure, déterministe. Étapes (§5.3) : type, tags, dates, règles, nom et chemin. Les choix de
l'utilisateur priment à chaque étape. Chaque correspondance porte son **explication** (quel
mot-clé, quelle valeur de recherche, quelle condition) et ses **positions** dans le texte original,
pour le surlignage (§6.2).

**Mots-clés et mode de correspondance.** `Type.keywords` et `Tag.searchValues` sont tous deux un
`KeywordMatch` (liste de mots-clés + mode `ANY`/`ALL`, §3.5 de l'analyse). La détection applique la
même fonction de correspondance aux deux, sans dupliquer la logique.

**Score de confiance.** `Proposition` porte un score par candidat présélectionné (type, tag,
règle). Le calcul reste à spécifier (voir §14 de l'analyse) ; en attendant, prévoir le champ comme
un simple nombre normalisé (0 à 1) ou une énumération (faible/moyen/fort) pour ne pas bloquer le
reste du cœur sur cette décision.

**Libellés de date préférés.** `Rule.preferredDateLabels`/`Type.preferredDateLabels` (listes
ordonnées) se résolvent avec la même précédence que le nom de fichier (§4.4) :
`DateDetector.resolvePreferredDateLabels` retient la liste de la règle choisie dès qu'elle est non
vide, sinon celle du type retenu. Résolu par la couche orchestration (`ValidationService`,
`InboxController`), pas par `DateDetector` lui-même, qui reste agnostique de `Rule`/`Type`.

### 4.3 Normalisation et surlignage

La normalisation (§3.6) produit le texte normalisé **et une table de correspondance** vers les
positions du texte original. Une correspondance trouvée dans le texte normalisé est ramenée aux
mots d'origine, puis à leurs rectangles sur la page.

### 4.4 Nommage

`naming` calcule le nom et le chemin à partir des modèles et des valeurs (§4 de l'analyse). Il ne
connaît pas le disque : la recherche d'un suffixe libre (`_2`, `_3`) reçoit en paramètre une
fonction « ce nom existe-t-il ? ».

**Résolution du nom de fichier** (§4.2 de l'analyse) : `naming` reçoit la règle choisie **et** le
type effectivement retenu, et applique dans l'ordre le modèle de la règle, puis celui du type,
puis le modèle par défaut global. Cette résolution est une fonction pure du cœur, testée
indépendamment des deux autres paliers.

**`{type}` et l'id du type retenu.** Le jeton réservé `{type}` ne résout pas sur le nom courant du
type mais sur son identifiant stable (D17) — un type renommé continue donc à classer ses
documents sous le même segment d'archive tant que son id n'a pas lui-même changé (voir §3.1-§3.4
de l'analyse, recalcul de l'id au renommage).

### 4.5 Validation statique

```
StaticValidator.validate(Type|Rule, Definitions) → List<ValidationError>
```

Fonction pure, appelée par `DefinitionsStore` avant toute écriture (interface ou fichier modifié à
la main). Vérifie les tokens de catégorie, l'usage de `{type}`, la cohérence des tokens de date,
et qu'un chemin de règle ne peut pas sortir de l'archive : un segment de départ qui le rendrait
absolu (`Path.resolve` traiterait sinon un chemin commençant par `/` comme absolu, en ignorant la
racine de l'archive) et toute remontée de dossier (`..`) sont rejetés (§4.3 de l'analyse). Une
liste vide veut dire « valide ». Ne connaît ni le disque, ni Spring.

### 4.6 Linter de règles

```
RuleLinter.lint(Definitions) → List<RuleDiagnostic>
```

Fonction pure, recalculée à la demande (pas de cache nécessaire : la liste des règles actives est
petite). Compare chaque paire de règles actives pour les recouvrements totaux, vérifie les
références à des types/catégories désactivés ou supprimés, et repère les catégories demandées
inutilisées ou sans tag actif (§6.5 de l'analyse). Purement informatif : ne modifie rien.

**Redirection après un renommage (D17).** `RenameRedirect` (`web`), appelé par les 4 contrôleurs
de définitions après chaque sauvegarde : si l'id a changé, rappelle `RuleLinter.lint` sur l'état
tout juste écrit et redirige vers `/rules/lint` (avec un message nommant la définition renommée)
dès qu'un constat apparaît, plutôt que vers la liste habituelle — le plus souvent un token de
modèle de chemin/nom devenu orphelin suite au renommage d'une catégorie (tranche 12, mécanisme
distinct de la cascade d'id elle-même, qui ne touche jamais ce texte).

## 5. Ports et adaptateurs

| Port | Rôle | Adaptateur réel | Adaptateur de test |
|---|---|---|---|
| `TextExtractor` | fichier → `ExtractedText` | PDFBox (couche texte) puis Tesseract (OCR) | textes fixes |
| `DefinitionsStore` | lire et écrire les définitions (validées — §4.5) | YAML dans `PAPERLESS_DATA/definitions/` | mémoire |
| `AnalysisStore` | extraction et choix par document | JSON dans `PAPERLESS_DATA/analyses/` | mémoire |
| `UsageStore` | statistiques d'utilisation | `PAPERLESS_DATA/usage.json` | mémoire |
| `ArchivingHistoryStore` | journal des archivages, ajout et lecture, jamais réécrit | `PAPERLESS_DATA/historique.jsonl` (append-only) | mémoire |
| `InboxFiles` | lister, lire, supprimer dans l'inbox | système de fichiers | dossier temporaire |
| `ArchiveFiles` | tester l'existence, écrire, redéplacer vers l'inbox (annulation) dans l'archive | système de fichiers | dossier temporaire |
| `PresetStore` | lister/lire/sauvegarder/supprimer/exporter/importer les presets (tranche 17) | YAML dans `PAPERLESS_DATA/presets/` (personnels) + classpath `presets/` (intégrés, lecture seule) | dossier temporaire |

`InboxFiles` et `ArchiveFiles` revérifient eux-mêmes, au moment d'agir, que le chemin résolu reste
sous leur racine respective — second filet derrière la validation statique du §4.5, pour la même
raison qu'on ne fait jamais confiance une seule fois à une entrée utilisateur qui finit en chemin
disque.

## 6. Flux principaux

### 6.1 Scan de l'inbox

- Un **scan périodique** parcourt l'inbox récursivement, toutes les `PAPERLESS_INBOX_SCAN_DELAY`
  secondes. On n'utilise pas `WatchService`, dont les notifications ne sont pas fiables sur un
  volume monté depuis un partage NAS (SMB, NFS).
- Les chemins correspondant à `PAPERLESS_INBOX_IGNORE` sont écartés.
- Un fichier est pris en compte quand sa taille et sa date de modification n'ont pas changé depuis
  `PAPERLESS_INBOX_STABLE_DELAY` secondes.
- Un fichier stable reçoit son **empreinte SHA-256**, qui identifie le document. Si aucune analyse
  n'existe pour cette empreinte, il est mis dans la file d'extraction.
- Les analyses dont l'empreinte ne correspond plus à aucun fichier de l'inbox (fichier supprimé ou
  remplacé en dehors de l'application) sont supprimées.
- Deux fichiers au contenu identique partagent la même empreinte : ils sont signalés comme
  doublons dans l'inbox.

### 6.2 Extraction

- Une **file bornée**, traitée par `PAPERLESS_OCR_WORKERS` workers (threads virtuels).
- **PDF** : PDFBox extrait le texte et la position des mots, **page par page**. Une page sans texte
  exploitable, **ou dont le texte est jugé illisible** (`GarbledTextDetector`, D10 — détail
  ci-dessous), est rendue en image (300 dpi) et passée à Tesseract à la place de sa couche texte.
  Un même document peut ainsi mélanger des pages gardant leur couche d'origine et d'autres OCRisées.
- **JPEG, PNG** : directement Tesseract.
- **Tesseract** est lancé en **processus externe** :
  `tesseract <image> stdout -l fra+nld+eng tsv`
  La sortie TSV donne les mots, leur position et leur confiance. Le processus a un délai maximal
  (`PAPERLESS_OCR_TIMEOUT`). S'il est dépassé, le processus est tué et le document passe en erreur,
  avec un bouton « ré-analyser ».
- Les positions sont stockées **normalisées entre 0 et 1** par rapport à la page, pour être
  indépendantes de la résolution d'affichage.
- Le résultat est écrit atomiquement dans `analyses/<sha256>.json`.
- **Reprise après un arrêt brutal** : la file d'extraction ne garde en mémoire que les documents en
  cours de traitement par le processus courant ; cette liste repart vide à chaque démarrage. Un
  document resté « en attente » dans son analyse suite à un arrêt en plein traitement est donc
  simplement repris par le scan suivant, sans état à nettoyer ni intervention manuelle.
- **Lecture de Tesseract sur un fil séparé** de l'attente du processus (`waitFor`) : un gros
  résultat TSV peut remplir le tampon de sortie du système d'exploitation avant que le processus ne
  se termine ; sans lecture concurrente, l'attente et la production du résultat se bloqueraient
  mutuellement.
- **Disponibilité de Tesseract vérifiée périodiquement** (`PAPERLESS_TESSERACT_CHECK_DELAY`),
  optimiste tant que la première vérification n'a pas eu lieu (pour qu'une installation saine
  n'affiche jamais un bandeau « indisponible » au tout premier démarrage) ; un échec de lancement
  déclenche en plus une revérification immédiate, mais seulement si Tesseract n'est pas déjà
  marqué indisponible (pour ne pas relancer une vérification par document pendant une panne).

**Détection d'une couche texte illisible (`GarbledTextDetector`, D10).** Certains PDF scannés par
un logiciel tiers portent déjà une couche texte, issue d'un OCR ancien de mauvaise qualité
(colonnes mélangées, lettres et chiffres entrelacés au milieu d'un même mot). Fonction pure, sans
dépendance, appliquée aux mots d'une page une fois extraits par PDFBox, avant de décider s'il faut
tout de même passer cette page à Tesseract :
- un **mot** est jugé suspect dès qu'il contient au moins 3 alternances lettre→chiffre ou
  chiffre→lettre (la ponctuation est ignorée, elle n'interrompt pas le comptage) — un vrai mot, un
  IBAN ou une référence de contrat reste dans une seule catégorie de caractères et ne déclenche
  presque jamais ce test ;
- la **page** est jugée illisible si le nombre de mots suspects atteint au moins 3, **et** au moins
  3 % du nombre total de mots de la page (le plus grand des deux) — ce double seuil évite qu'un
  unique mot bizarre dans un texte par ailleurs normal fasse basculer toute la page vers l'OCR.
- Ces trois valeurs (3 alternances, 3 mots, 3 %) sont des constantes du code, pas des paramètres de
  configuration : pas de cas réel à ce jour justifiant de les rendre réglables (voir CLAUDE.md,
  « garder simple »).
- Second signal, indépendant du premier : un **mot** est aussi jugé suspect s'il mélange un
  caractère alphanumérique et un caractère de bruit peu probable en prose ou en chiffres normaux
  (`{ } [ ] |`) — signature d'une cellule de tableau mal découpée par l'OCR d'origine (ex.
  `5.042]`, `8:00|`). La **page** est alors jugée illisible dès qu'une seule occurrence apparaît,
  sans passer par le seuil 3 mots/3 % du premier signal : ce motif est beaucoup plus spécifique
  (quasi aucun faux positif observé), un plancher proportionnel n'aurait fait que rater les pages
  n'ayant que quelques cellules mal découpées au milieu d'un texte par ailleurs correct.

### 6.3 Détection et affichage

- Les définitions sont gardées en mémoire comme un **instantané immuable**, remplacé d'un bloc
  après chaque modification (par l'interface ou par un fichier modifié à la main).
- La détection est recalculée à la demande. Elle peut être mise en cache par document, avec pour
  clé (empreinte, version des définitions, version des choix).
- La prévisualisation affiche la page (pdf.js pour les PDF, `<img>` pour les images) et superpose
  les rectangles de surlignage calculés par le serveur.
- **L'avancement de l'extraction est poussé par SSE** (`SseEmitter` de Spring MVC, pas besoin de
  WebFlux) vers un fragment htmx. Un seul flux partagé par les clients connectés (mono-utilisateur :
  pas de problème de montée en charge) ; il se ferme et se rouvre tout seul si la connexion tombe
  (comportement standard des `EventSource` côté navigateur).

### 6.4 Validation

Pour un document, puis pour chaque document d'une validation groupée :
1. Recalcul de la proposition avec les choix enregistrés. Elle doit être complète.
2. Sous un **verrou d'archivage** (une seule validation à la fois) : recherche d'un nom libre
   (`_2`, `_3`), création des dossiers.
3. **Déplacement** : `Files.move` atomique si l'inbox et l'archive sont sur le même système de
   fichiers. Sinon, copie, vérification de la taille et de l'empreinte, puis suppression de
   l'original.
4. Mise à jour de `usage.json`, ajout d'une entrée à `historique.jsonl` (chemin d'origine, chemin
   d'archivage, date, empreinte), suppression de l'analyse, suppression du sous-dossier de l'inbox
   s'il est vide.

Si une étape échoue, l'original reste dans l'inbox. Une copie partielle dans l'archive est
supprimée.

L'**aperçu** du nom et du chemin affiché dans la review (avant validation) recalcule la même
recherche de nom libre, mais **sans prendre le verrou d'archivage** : une validation concurrente
d'un autre document peut, en théorie, rendre l'aperçu légèrement périmé entre son calcul et la
validation réelle (le suffixe `_2`/`_3` proposé n'est alors plus exactement celui qui sera
utilisé). Accepté : l'aperçu n'a aucun effet de bord, et la validation elle-même, sous verrou,
recalcule et obtient toujours un nom réellement libre.

### 6.5 Annulation d'un archivage

1. L'utilisateur choisit une entrée non annulée de l'historique.
2. Vérification : le fichier existe-t-il encore au chemin d'archivage, avec la même empreinte
   SHA-256 ? Sinon, annulation refusée (message explicite : fichier déplacé, modifié ou supprimé
   depuis).
3. Sous le même **verrou d'archivage** que la validation : recherche d'un nom libre au chemin
   d'origine dans l'inbox (`_2`, `_3` si quelque chose occupe déjà la place), déplacement du
   fichier de l'archive vers l'inbox.
4. L'entrée de l'historique est marquée annulée (jamais supprimée : append-only, §9.2 de l'analyse).
   Décrément des statistiques d'utilisation concernées.
5. Le fichier revenu dans l'inbox n'a plus d'analyse : il repasse par l'extraction normalement au
   prochain scan.

### 6.6 Modification des définitions

- Toute écriture passe par `DefinitionsStore` : validation statique (§4.5), copie `.bak`, écriture
  dans un fichier temporaire, renommage atomique, puis remplacement de l'instantané en mémoire.
- Les écritures sont sérialisées (une à la fois).
- Un scan périodique des fichiers de définitions détecte les modifications faites à la main. Un
  fichier invalide (format YAML incorrect, ou rejeté par la validation statique) est signalé dans
  l'interface, et l'instantané précédent reste en service.

## 7. Configuration

Paramètres techniques regroupés dans `PaperlessProperties` (`@ConfigurationProperties`),
modifiables par variable d'environnement.

| Paramètre | Défaut |
|---|---|
| `PAPERLESS_INBOX` | `~/paperless/inbox` |
| `PAPERLESS_ARCHIVE` | `~/paperless/archive` |
| `PAPERLESS_DATA` | `~/.paperless` |
| `PAPERLESS_INBOX_IGNORE` | `.*, ._*, @eaDir, #recycle, Thumbs.db, desktop.ini` |
| `PAPERLESS_INBOX_SCAN_DELAY` | 5 s |
| `PAPERLESS_INBOX_STABLE_DELAY` | 5 s |
| `PAPERLESS_FALLBACK_PATH` | `divers/a-classer` (sous-dossier de l'archive) |
| `PAPERLESS_OCR_WORKERS` | 2 |
| `PAPERLESS_OCR_TIMEOUT` | 120 s |
| `PAPERLESS_TESSERACT_COMMAND` | `tesseract` |
| `PAPERLESS_TESSERACT_LANGUAGES` | `fra+nld+eng` |
| `PAPERLESS_TESSERACT_CHECK_DELAY` | 5 min |
| `SERVER_ADDRESS` | `127.0.0.1` |

Au démarrage, l'application vérifie que les dossiers existent (ou les crée) et que Tesseract
répond. Sinon, elle affiche un message clair plutôt qu'une erreur technique.

## 8. Formats de stockage

- `definitions/*.yaml` : un fichier par sorte, une liste d'éléments, textes entre guillemets (§9.3
  de l'analyse).
- `analyses/<sha256>.json` : chemin du fichier dans l'inbox, empreinte, statut (en attente,
  extrait, erreur), `ExtractedText`, `UserChoices`, date d'extraction.
- `usage.json` : par identifiant de définition, date de création, date de dernière utilisation,
  nombre d'utilisations.
- `historique.jsonl` : une ligne JSON par archivage (append-only, jamais réécrit ni compacté) —
  chemin d'origine, chemin d'archivage, empreinte, date, statut (actif/annulé).
- Chaque fichier JSON porte un champ `version` de format, pour pouvoir le faire évoluer.

**Tolérance à l'évolution du format.** Un fichier de définitions absent (premier lancement, ou
sorte encore jamais créée) est traité comme une liste vide, pas comme une erreur. À la lecture des
fichiers JSON (`analyses/*.json`, `usage.json`, `historique.jsonl`), un champ absent qu'une version
plus récente du code a ajouté prend sa valeur par défaut plutôt que de faire échouer tout le
chargement — un fichier écrit par une version antérieure doit rester lisible après une mise à jour.

**Presets (tranche 17).** Un preset est un dossier `<id>/` contenant `manifest.yaml` (`name`,
`description`, `createdAt`, `updatedAt` — l'id est le nom du dossier, jamais répété dans le
manifeste) et les 4 fichiers de définitions au même format que `definitions/*.yaml` (`types.yaml`,
`categories.yaml`, `tags.yaml`, `rules.yaml`) — aucun nouveau format inventé. Les presets personnels
vivent sous `PAPERLESS_DATA/presets/<id>/` ; les presets intégrés sont lus en lecture seule depuis le
classpath (`src/main/resources/presets/<id>/`), listés via `PathMatchingResourcePatternResolver` sur
`classpath*:presets/*/manifest.yaml` — aucun index à maintenir à jour, un dossier ajouté sous
`src/main/resources/presets/` est détecté automatiquement au démarrage suivant.

**Identifiant (extension demandée après coup).** `id` est un UUID aléatoire attribué à la création
d'un preset personnel, jamais recalculé ensuite (ni au renommage : pas de mécanisme D17 ici, rien
d'autre ne référence un preset par id). Le nom, lui, doit être unique (intégrés et personnels
confondus, comparé slugifié pour ignorer casse/accents) : `DuplicatePresetNameException` sinon — il
sert à l'export (nom de fichier `.zip` slugifié depuis le nom, jamais depuis l'UUID, illisible) et à
l'identification à l'écran. `createdAt`/`updatedAt` (`LocalDate`, même convention que
`UsageStats`) absents d'un manifeste antérieur à cette extension (ou d'un preset intégré) restent
`null` plutôt que de faire échouer le chargement (tolérance à l'évolution du format, cohérent avec le
reste du stockage JSON/YAML). `updatedAt` est rafraîchi par `PresetStore.rename` (nom/description
seuls, jamais le contenu ni l'id) et par `overwrite` (le contenu est aussi une modification).

Export/import : les 5 fichiers du dossier, zippés à plat (pas de sous-dossier dans l'archive) — un
export dézippé est directement le dossier à déposer sous `src/main/resources/presets/<id>/`.

**Pour embarquer un preset dans une prochaine distribution** (jar, Docker, jpackage) : curer le
preset via l'interface (`/presets`), l'exporter (`.zip`), dézipper son contenu sous
`src/main/resources/presets/<id>/` dans le dépôt, committer. Rien d'autre à modifier — pas de
liste à mettre à jour, pas de configuration Gradle à toucher (`processResources` embarque déjà tout
`src/main/resources/**` dans le jar). Un preset embarqué ne doit contenir que des tags **fictifs**
(CLAUDE.md : jamais de vraie donnée personnelle dans le dépôt) — décocher « Inclure les tags » à la
sauvegarde si le preset est destiné à être embarqué.

## 9. Tests

| Niveau | Cible | Outils |
|---|---|---|
| Unitaire | tout `core` : normalisation, slugification, dates (tests paramétrés par tableau de cas), expressions, détection, nommage, validation statique, linter | JUnit 5, AssertJ |
| Intégration | adaptateurs YAML et JSON, journal d'historique et annulation, scan et validation sur dossiers temporaires, Tesseract sur des images générées pendant le test à partir de textes fictifs | JUnit 5, `@TempDir` |
| Web | quelques tests des contrôleurs et des fragments htmx, flux SSE | Spring MVC test |
| Architecture | règles de dépendance du §3 | Spring Modulith ou ArchUnit |

Toutes les données de test sont **fictives**. Aucun vrai document dans le dépôt. Les tests qui
demandent Tesseract sont marqués et peuvent être exclus si l'outil est absent.

## 10. Déploiement

### 10.1 Environnements

- **Local** : `./gradlew bootRun`, Tesseract installé avec les langues `fra`, `nld`, `eng`
  (`brew install tesseract tesseract-lang`). Port dynamique (`server.port=0`), navigateur ouvert
  automatiquement au démarrage (détail au §10.2).
- **Docker** : image avec un JRE 25 et `tesseract-ocr` avec les paquets de langues `fra`, `nld`,
  `eng`. Trois volumes (inbox, archive, données). Aucun port publié. Labels Traefik : routeur sur
  `paperless.home.<domaine>`, TLS, middleware `basicAuth` (identifiant/mot de passe partagés par le
  foyer, hash généré avec `htpasswd` ou `openssl passwd -apr1`). Dans le conteneur, l'application
  écoute sur `0.0.0.0` (`SERVER_ADDRESS`), puisque seul Traefik peut la joindre. Jamais de
  navigateur, pas de verrou d'instance unique (l'orchestrateur garantit déjà une instance par
  conteneur).
- **Paquet natif Mac/Windows** : `.dmg`/`.msi` produits par `jpackage` (tâche Gradle `jpackage`,
  icônes dans `packaging/`), même profil que le local (port dynamique, navigateur ouvert
  automatiquement), avec en plus un verrou d'instance unique (détail au §10.2) puisqu'un second
  lancement ne peut pas connaître le port choisi par l'OS autrement qu'en le lisant quelque part.
  Pas d'icône dans le Dock (`-Dapple.awt.UIElement=true`) : une icône dans la barre d'état système
  (menu bar Mac / tray Windows) est la seule surface d'interaction, avec « Ouvrir » et « Quitter ».
- **CI/CD (GitHub Actions)** : l'image Docker est construite et publiée sur GHCR
  (`ghcr.io/lafarer/paperless`) automatiquement à chaque push sur `main` (`amd64`, tag `:latest`) ;
  une variante `arm64` (tag `:arm64`, pour des NAS ARM type Synology/QNAP) se construit uniquement
  sur déclenchement manuel, pour ne pas ralentir le flux normal. Les installeurs `.dmg`/`.msi` sont
  produits par la même CI sur un tag `v*` (ou déclenchement manuel) et attachés à une Release
  GitHub. Le déploiement effectif sur le NAS (Traefik, domaine, volumes réels) reste une étape
  manuelle, propre à l'infra de chacun, hors du dépôt.

À mettre en place quand le backlog atteint la tranche correspondante (Dockerfile, docker-compose,
packaging/icônes, workflow CI) — rien de tout cela n'existe encore dans ce squelette.

### 10.2 Ouverture automatique, icône système, instance unique

Comportement, résumé par scénario :

| Scénario | Profil détecté « local » | Mode headless AWT | Verrou de port | Navigateur ouvert | Icône système |
|---|---|---|---|---|---|
| `./gradlew bootRun` (DevTools présent) | oui | désactivé | **non** (DevTools exclu) | oui, à chaque redémarrage | **non** (DevTools exclu) |
| Paquet natif, premier lancement | oui | désactivé | oui (instance principale) | oui | oui |
| Paquet natif, second lancement (déjà en cours) | oui | désactivé | non (secondaire) ; lit le port dans le fichier de verrou et ouvre le navigateur dessus, sans démarrer de second contexte Spring | oui (par le second processus, avant tout démarrage Spring) | n/a |
| Docker / profil `prod` | non | reste headless | non | non | non |

**Détection du profil « local ».** Lue en tout début de `main()`, avant que le contexte Spring
n'existe (donc pas via `Environment`) : `-Dspring.profiles.active` ou `SPRING_PROFILES_ACTIVE`,
sinon `true` par défaut (cohérent avec `spring.profiles.default=local` dans
`application.properties`). Le profil `prod` n'active jamais ce qui suit.

**Mode headless.** Spring Boot force `java.awt.headless=true` avant même la lecture des fichiers de
propriétés ; pour pouvoir utiliser `Desktop`/`SystemTray`, `java.awt.headless` est donc mis à `false`
explicitement dans `main()`, mais seulement quand le profil local est détecté — jamais en
production, qui tourne sans affichage.

**Ouverture du navigateur.** Un appel unique (`BrowserOpener`) utilisé à la fois au démarrage normal
et lors d'un second lancement. Avant d'appeler `Desktop.getDesktop().browse(...)`, il vérifie
`Desktop.isDesktopSupported()` **et** que l'action `BROWSE` est supportée ; sur un JRE Linux minimal
sans bibliothèques X11, cette vérification elle-même peut lancer une `LinkageError` plutôt que
renvoyer `false` — à intercepter explicitement, sans jamais faire échouer le démarrage pour autant.
Gating : profil local uniquement (pas exclu sous DevTools, contrairement au verrou et à l'icône).

**Icône système (menu bar / tray).** Installée uniquement si profil local **et** DevTools absent :
un redémarrage DevTools ré-exécute `main()` dans la même JVM, et rien ne retire une icône déjà
ajoutée — sans cette exclusion, chaque redémarrage en ajouterait une de plus. Le menu propose
« Ouvrir » (rouvre le navigateur sur le port connu) et « Quitter » (`System.exit(0)`). Sur macOS,
recliquer l'icône de l'application ne relance pas de nouveau processus (contrairement à Windows) :
l'icône du menu bar est donc la seule façon d'y rouvrir le navigateur une fois l'onglet fermé.

**Port dynamique et verrou d'instance unique.** `server.port=0` laisse l'OS choisir un port libre ;
le port réellement obtenu n'est connu qu'à la réception de l'événement de démarrage du serveur web
(pas en relisant la propriété, qui resterait `0`). Le verrou (`FileLock` sur
`PAPERLESS_DATA/paperless.lock`) est acquis en tout début de `main()`, avant Spring, uniquement en
profil local et hors DevTools :
- verrou acquis → cette instance est la principale ; elle écrit son port réel dans le fichier dès
  que le serveur web est démarré ;
- verrou déjà détenu par un autre processus → cette instance est secondaire : elle relit le port
  dans le fichier (avec de courtes tentatives répétées, le temps que la principale ait fini
  d'écrire) et ouvre directement le navigateur dessus, sans démarrer de contexte Spring ;
- port illisible ou absent (fichier vide, verrou pris mais port pas encore écrit) → elle renonce
  silencieusement à ouvrir un navigateur plutôt que de bloquer ;
- toute erreur d'accès au fichier de verrou lui-même → l'instance se traite par défaut comme
  principale plutôt que de bloquer le démarrage.

Ce verrou n'a de sens qu'en local (port choisi par l'OS, donc imprévisible d'un lancement à
l'autre) : en conteneur, l'orchestrateur garantit déjà une seule instance, et le port est fixe
(`server.port=8000` en profil `prod`).

## 11. Décisions

| # | Décision | Raison |
|---|---|---|
| D1 | Cœur pur, ports limités, packages par fonctionnalité | la valeur est dans la logique de classement, qu'on veut tester facilement, sans cérémonie inutile |
| D2 | Pas de base de données | peu de définitions, une seule instance, fichiers lisibles et sauvegardables |
| D3 | Document identifié par l'empreinte SHA-256 de son contenu | un fichier remplacé est un nouveau document, les doublons sont détectés |
| D4 | Extraction conservée, détection recalculée à la demande | la détection est toujours à jour, sans état à synchroniser |
| D5 | Scan périodique de l'inbox (délai configurable), pas de `WatchService` | fiabilité sur les volumes montés depuis le NAS |
| D6 | Tesseract en processus externe, avec délai maximal et file bornée | isolation, un OCR bloqué ne bloque pas l'application |
| D7 | Positions des mots normalisées entre 0 et 1 et surlignage calculé par le serveur | même traitement pour les PDF à couche texte et les images |
| D8 | Écritures atomiques et sérialisées, verrou d'archivage | ne jamais perdre ni écraser un fichier |
| D9 | Instance unique du paquet natif garantie par un verrou de fichier (`FileLock` sur `PAPERLESS_DATA/paperless.lock`), actif uniquement hors profil `prod` et hors Spring DevTools ; un second lancement lit le port dans ce fichier et ouvre le navigateur dessus plutôt que de démarrer un second contexte | le port est choisi par l'OS (dynamique), un second lancement ne peut pas le deviner autrement ; en conteneur, l'orchestrateur garantit déjà une seule instance, le verrou n'apporterait rien |
| D10 | Couche texte PDF jugée illisible page par page (`GarbledTextDetector`, deux signaux indépendants à seuils fixes — détail §6.2) traitée comme absente, fallback OCR pour cette page | certains PDF scannés portent déjà une couche OCR historique de mauvaise qualité (colonnes mélangées) ; sans cette détection, elle serait relue telle quelle indéfiniment, même après « Ré-analyser » |
| D11 | Historique des archivages en fichier séparé append-only (`historique.jsonl`), jamais compacté ni réécrit | une entrée annulable doit survivre à tout redémarrage et ne jamais se faire écraser par une écriture concurrente ; append-only évite le verrou d'écriture complexe qu'imposerait un fichier réécrit en entier |
| D12 | Validation statique des types et règles au moment de l'écriture, dans `core` (pure, sans Spring) | rattraper les erreurs de token à la source plutôt qu'en détection, où elles seraient découvertes document par document ; rester testable sans aucune I/O |
| D13 | Avancement de l'extraction poussé par SSE (`SseEmitter`, Spring MVC) plutôt que fragment htmx interrogé périodiquement | supprime l'attente moyenne d'un cycle de polling ; pas besoin de WebFlux pour un seul flux, mono-utilisateur |
| D14 | Détection du profil « local » par lecture directe de la propriété système / variable d'environnement en tout début de `main()`, pas via `Environment` | le contexte Spring n'existe pas encore à ce stade (`main()` décide du mode headless et du verrou avant `SpringApplication.run`) |
| D15 | Verrou d'instance et icône système désactivés quand Spring DevTools est présent sur le classpath | DevTools ré-exécute `main()` dans la même JVM à chaque redémarrage ; sans cette exclusion, le verrou se verrait détenu par lui-même et une icône de tray s'ajouterait à chaque redémarrage |
| D16 | Tout paramètre de retour (« revenir à la page précédente » après une création/modification) est validé avant réutilisation en redirection, rejeté au profit de la page par défaut s'il ne pointe pas vers l'application elle-même | une valeur comme `//exemple.com` fournie telle quelle à une redirection serait une redirection ouverte (l'utilisateur quitte l'application sans s'en rendre compte) |
| D17 | L'identifiant stable d'un type/catégorie/tag/règle est recalculé au renommage (si le nouveau nom slugifie différemment), avec cascade sur les références stockées par id ailleurs (`Rule.typeIds()`, `Tag.categoryId()`, `Type.requestedCategoryIds()`, `Rule.additionalCategoryIds()`) et sur `UsageStore` ; redirection vers `/rules/lint` si une incohérence apparaît | l'id est substitué tel quel partout où `{type}` est utilisé dans un chemin/nom (§4.4) : un renommage qui laisse l'id figé ferait durablement diverger le nom affiché et le segment d'archive réellement produit |
