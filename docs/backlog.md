---
date: 2026-12-22
tags: [paperless, backlog]
---

# Backlog de Paperless

Tranches verticales, du domaine jusqu'à l'écran (voir CLAUDE.md, « Règles »). Une tranche à la
fois, chacune commencée en mode plan (critères d'acceptation puis étapes, validation avant
d'implémenter). Reprend et détaille la proposition de `docs/analyse-fonctionnelle.md` §12.

Statut possibles : **à faire**, **en cours**, **fait**.

## 1. Inbox — statut : fait

Parcours récursif, fichiers ignorés, stabilité, liste, prévisualisation, suppression.
Réfs : analyse §5.1, §6.1 (sans filtres ni validation groupée, voir tranche 10) · architecture §6.1.

**Critères d'acceptation :**
- Un fichier déposé dans l'inbox, à quelque niveau du dossier qu'il soit, apparaît comme un
  document indépendant dans la liste.
- Un chemin correspondant à `PAPERLESS_INBOX_IGNORE` n'apparaît jamais dans la liste.
- Un fichier dont la taille change encore n'apparaît pas tant qu'elle n'est pas stable quelques
  secondes.
- Un format non supporté (HEIC compris) apparaît comme « non supporté », avec la raison.
- La prévisualisation affiche la page (PDF via l'afficheur natif du navigateur, image via
  `<img>`), sans surlignage (voir tranche 9 : le pdf.js complet avec surlignage n'arrive qu'à ce
  moment-là, voir `docs/pdfjs-viewer.md`).
- Supprimer un document demande confirmation, supprime le fichier sans corbeille, et supprime le
  sous-dossier de l'inbox s'il devient vide.

## 2. Extraction — statut : fait

File d'attente, couche texte et OCR, avancement en direct, ré-analyse.
Réfs : analyse §5.2 · architecture §4.2 (détection illisible), §6.2, D6, D10.

**Critères d'acceptation :**
- Chaque document stable de l'inbox est mis en file et extrait dans l'ordre d'arrivée, avec
  `PAPERLESS_OCR_WORKERS` extractions simultanées.
- Pour un PDF, la couche texte existante est utilisée page par page si elle est jugée fiable
  (`GarbledTextDetector`, D10), sinon la page est rendue en image et passée à Tesseract.
- Pour une image (JPEG, PNG), l'OCR Tesseract est toujours utilisé.
- Le résultat (texte, position des mots, texte normalisé) est écrit dans
  `PAPERLESS_DATA/analyses/`, indexé par l'empreinte SHA-256 du fichier.
- L'avancement global (« 312 sur 450 analysés ») est poussé en direct vers l'écran (SSE).
- « Ré-analyser » refait l'extraction (OCR compris) et efface les choix de l'utilisateur.
- Un document déjà extrait peut être traité (review) sans attendre la fin des autres extractions.
- Un fichier remplacé dans l'inbox (empreinte différente) est traité comme un nouveau document.
- Au démarrage (et à chaque revérification périodique, voir architecture §6.2), on vérifie que
  Tesseract répond **et** que les trois langues (`fra`, `nld`, `eng`) sont installées. Si
  Tesseract est absent, ou qu'une langue manque, un encart d'avertissement s'affiche (inbox et
  écran de démarrage), nommant ce qui manque, avec un lien vers la documentation d'installation
  (<https://tesseract-ocr.github.io/tessdoc/Installation.html>). Tant que ce n'est pas résolu,
  l'extraction des documents concernés reste en attente plutôt que d'échouer silencieusement.

## 3. Validation — statut : fait

Repli `divers/a-classer/`, nom par défaut, slugification et `_2`.
Réfs : analyse §4.1, §4.2, §4.4, §5.3 point 5, §6.2 (action Valider) · architecture §4.4, §6.4.

**Critères d'acceptation :**
- Sans aucune définition, un document se voit proposer `divers/a-classer/` et le nom par défaut
  `{date}_{type}` (parties vides retirées).
- Chaque partie du nom et du chemin est slugifiée (accents, casse, caractères spéciaux).
- Si le nom cible existe déjà dans l'archive, un suffixe `_2`, `_3`, etc. est ajouté.
- Valider déplace le fichier (création des dossiers si besoin), jette l'analyse du document, et
  supprime le sous-dossier de l'inbox s'il devient vide.
- Une validation interrompue en cours de route laisse l'original dans l'inbox (pas de perte, pas
  de copie partielle dans l'archive).

## 4. Types — statut : fait

Définition (description, mots-clés, mode un seul/tous), détection, choix dans la review, choix
conservés, explication affichée.
Réfs : analyse §3.1, §3.5, §5.3 point 1, §5.4, §6.2 (choix type) · architecture §4.2.

**Critères d'acceptation :**
- Un type se crée, se modifie et se désactive depuis l'interface (identifiant stable, nom,
  description facultative, mots-clés, mode « un seul suffit » / « tous requis », actif).
- La détection trouve les mots-clés de chaque type actif sur le texte normalisé (mots entiers,
  voir §3.6) et présélectionne le type le plus probable ; les autres types trouvés sont proposés.
- La review affiche, pour chaque type proposé, les mots-clés détectés et le mode appliqué.
- Un choix de type fait à la main est conservé après un recalcul et survit à « laisser en
  attente » et à un redémarrage.
- « Revenir aux propositions » efface le choix et revient à la détection.

**Extension demandée après coup :** l'identifiant d'un type n'est plus figé à la création — il est
**recalculé au renommage** si le nouveau nom slugifie différemment, avec mise à jour en cascade des
règles qui le référencent (`Rule.typeIds()`). Même mécanisme pour les catégories (tranche 7) et,
sans cascade, pour les tags et les règles. Voir analyse §16 pour le détail (déclenchement, cascade
par sorte, redirection vers l'écran de cohérence si une incohérence apparaît).

## 5. Règles sans tags — statut : fait

Définition, évaluation, choix, création depuis la review avec test.
Réfs : analyse §3.4, §5.3 point 4, §5.4, §6.2 (choix règle, créer une règle) · architecture §4.2.

**Critères d'acceptation :**
- Une règle se crée, se modifie et se désactive (identifiant stable, nom, description, un ou
  plusieurs types, chemin, nom facultatif, libellé de date préféré facultatif, actif) — sans
  encore de catégorie demandée (voir tranche 8).
- Une seule règle valide pour un document est présélectionnée ; si plusieurs sont valides, aucune
  ne l'est et l'utilisateur choisit ; si aucune n'est valide, repli `divers/a-classer/`.
- La review liste les règles candidates de la plus précise à la moins précise, avec le chemin et
  le nom qu'elles donneraient et pourquoi elles conviennent.
- « Créer une règle » depuis la review la préremplit avec le type retenu et le chemin, affiche
  si elle convient au document, et permet de la tester sur le reste de l'inbox avant de
  l'enregistrer.
- Un choix de règle parmi les candidates reste valable tant qu'il en fait encore partie après
  recalcul ; un choix en dehors des candidates (recherche libre) prime sans être revérifié ;
  « Aucune règle » reste respecté même s'il ne reste qu'une seule candidate après recalcul.

**Extension demandée après coup :** l'identifiant d'une règle est lui aussi recalculé au
renommage — sans cascade, puisque rien d'autre ne référence une règle par id (voir note de la
tranche 4, analyse §16).

## 6. Dates — statut : fait

Détection, libellés, choix, saisie.
Réfs : analyse §5.3 point 3, §6.2 (choix date), §7 · architecture.

**Critères d'acceptation :**
- Toutes les dates reconnues dans le texte (formats du tableau §7, jour avant mois, années à 2
  chiffres) sont relevées avec leur libellé (texte précédent sur la ligne, sinon en-tête de
  colonne).
- Les formats écartés (8 chiffres collés, ordre américain, chiffres séparés par espaces) ne sont
  pas reconnus.
- Seules les dates entre 1950 et deux ans après aujourd'hui sont retenues.
- La présélection suit l'ordre : libellé préféré de la règle choisie, sinon libellé ressemblant à
  une date d'émission, sinon la première du document.
- Un clic sur une date surlignée la sélectionne (dépend du surlignage, tranche 9 — ici au moins
  la sélection dans la liste des dates trouvées).
- L'utilisateur peut saisir une date au lieu d'un candidat détecté.

**Extension demandée après coup :** le libellé de date préféré, jusque-là un `String` unique sur
`Rule`, devient une **liste ordonnée** (`preferredDateLabels`, virgules dans l'interface, l'ordre
indique la précédence), et le même champ apparaît désormais aussi sur **`Type`** — une règle peut
référencer plusieurs types (`Rule.typeIds()`) dont le vocabulaire de date diffère. Résolution avec
la même précédence que le nom de fichier (§4.2/§4.4 de l'architecture) :
`DateDetector.resolvePreferredDateLabels` retient la liste de la règle choisie dès qu'elle est non
vide, sinon celle du type retenu, sinon aucune (repli heuristique inchangé). Le repli heuristique
(« ressemble à une date d'émission ») est étendu aux 3 langues (fr/nl/en, même esprit que
`MonthNames` — union de mots, pas de détection de la langue du document) : il ne reconnaissait
jusque-là que des mots français. Le placeholder du champ, dans les deux formulaires, montre
désormais ce repli réel plutôt qu'un exemple arbitraire.

## 7. Catégories et tags — statut : fait

Définition, détection, choix, saisie, création depuis une saisie.
Réfs : analyse §3.2, §3.3, §3.5, §5.3 point 2, §6.2 (choix tags) · architecture §4.2.

**Critères d'acceptation :**
- Une catégorie de tag se crée, se modifie et se désactive (identifiant stable, nom, description
  facultative, couleur, actif).
- Un tag se crée, se modifie et se désactive (identifiant stable, nom slugifié, description
  facultative, catégorie, valeurs de recherche + mode, actif).
- Pour chaque catégorie, un seul tag trouvé dans le texte est retenu automatiquement ; si
  plusieurs sont trouvés, aucun ne l'est et l'utilisateur choisit.
- La review permet, par catégorie, de choisir parmi les tags trouvés, n'importe quel autre tag,
  ou de saisir une valeur libre avec l'option « créer un tag ».
- Une valeur saisie peut être transformée en tag (catégorie et valeurs de recherche indiquées à
  la volée).
- Un tag désactivé n'est plus détecté ; les règles qui demandent sa catégorie fonctionnent avec
  les autres tags actifs.

**Extension demandée après coup :** l'identifiant d'une catégorie est lui aussi recalculé au
renommage, avec mise à jour en cascade des tags de cette catégorie (`Tag.categoryId()`), des types
qui la demandent (`Type.requestedCategoryIds()`) et des règles qui l'ajoutent
(`Rule.additionalCategoryIds()`). L'identifiant d'un tag suit le même recalcul, sans cascade (voir
note de la tranche 4, analyse §16).

## 8. Catégories demandées — statut : fait

Au type (lecture seule pour la règle) et à la règle (ajout libre) ; résolution du nom de fichier
type → règle.
Réfs : analyse §3.1, §3.4, §4.2, §4.3 · architecture §4.4.

**Critères d'acceptation :**
- Un type ne choisit pas ses catégories demandées : elles sont déduites de son nom de fichier
  (toute catégorie dont le nom slugifié apparaît comme token du modèle), affichées en lecture
  seule, et proposées en lecture seule à toute règle qui sélectionne ce type.
- Une règle compose ses catégories demandées des catégories héritées des types sélectionnés
  (lecture seule) et de catégories ajoutées librement.
- Entre plusieurs règles par ailleurs valides (même type), seules celles dont chaque catégorie
  demandée a une valeur résolue restent candidates ; une règle seule n'est pas écartée pour
  autant (la review demande la valeur manquante).
- Le nom de fichier résout dans l'ordre : nom de la règle choisie, sinon nom du type retenu,
  sinon modèle par défaut global `{date}_{type}`.
- La validation statique (tranche 12) vérifie qu'un token de catégorie utilisé correspond à une
  catégorie existante et, pour un type, figure dans ses catégories demandées.

## 9. Surlignage et clic sur une date — statut : fait

Surlignage dans la prévisualisation, clic sur une date pour la sélectionner.
Réfs : analyse §4.3 (positions), §5.2 (position des mots), §6.2 · architecture §4.3, §6.3.

**Critères d'acceptation :**
- La prévisualisation surligne les mots-clés du type détecté, les tags trouvés (couleur de leur
  catégorie), et les dates trouvées.
- Un clic sur une date surlignée la sélectionne comme date retenue dans la review.
- Les rectangles de surlignage sont calculés par le serveur à partir des positions normalisées
  (0 à 1), indépendamment de la résolution d'affichage.

**Extension demandée après coup :** la légende à cases à cocher (une dans le PDF, construite en
JS dans l'iframe pdf.js ; une statique, sans interactivité, dans l'aperçu image) est retirée et
remplacée par un bouton (icône `eye`) à côté du type, de chaque catégorie de tag et de la date,
dans le panneau de droite — un seul mécanisme pour le PDF et l'image, piloté depuis `document.html`
(script inline) et relayé à l'iframe par `postMessage` (`highlight-overlay.mjs` garde la
persistance `sessionStorage` existante, globale à l'onglet navigateur, inchangée).

**Deuxième extension demandée après coup :** un onglet "Texte extrait", à côté de l'aperçu
(PDF/image), affiche le texte lu par l'extraction, page par page, avec un badge "OCR" sur les
pages repassées par Tesseract (`GarbledTextDetector`, D10). Même surlignage que l'aperçu (fond
coloré par mot, même `colorKey`), piloté par les mêmes boutons eye : un mot est corrélé à son
rectangle de surlignage par égalité de `NormalizedRect` (un mot occupe un rectangle unique sur sa
page, aucun changement dans `core` — `HighlightCalculator`/`DateDetector` restent géométriques).
Une date surlignée dans le texte est cliquable, comme dans l'aperçu. Masquer une couleur dans le
texte repasse son fond en transparent (le mot reste lisible), à la différence du PDF/image où
masquer retire le rectangle superposé — sémantique différente, même mécanisme de bascule.
Limite acceptée : un mot matché par deux couleurs à la fois ne montre que la première trouvée
(pas de superposition possible sur un seul fond, contrairement aux rectangles superposables du
PDF/image) — aucun cas réel rencontré à ce jour.

## 10. Filtres de l'inbox — statut : fait

Réfs : analyse §6.1 (filtres).

**Critères d'acceptation :**
- Filtre « prêts » : documents avec une seule règle valide, toutes les valeurs présentes, un seul
  type, une date présélectionnée.
- Filtres par règle et par type, pour traiter à la suite les documents d'une même sorte.
- Filtre « non supportés ».

La validation groupée (sélection multiple, prévisualisation, confirmation) a été implémentée puis
retirée (voir son historique) : le besoin reste, mais le design doit être repensé en mode plan avant
toute nouvelle tentative.

## 11. Pages de gestion des définitions — statut : fait

Désactivation, suppression avec avertissement, statistiques d'utilisation.
Réfs : analyse §3.7, §6.3.

**Critères d'acceptation :**
- Une page par sorte (types, catégories, tags, règles) : lister, créer, modifier, désactiver,
  réactiver, supprimer.
- La liste affiche date de création, date de dernière utilisation, nombre d'utilisations ; tri
  par dernière utilisation ; les définitions jamais utilisées sont signalées.
- Supprimer un type ou une catégorie cité par une règle affiche les règles concernées et propose
  de le désactiver à la place ; un tag se supprime directement (jamais cité par une règle).
- Supprimer une définition supprime aussi ses statistiques.
- « Réinitialiser les statistiques » disponible par élément, par sorte (écran liste), et toutes
  sortes confondues (écran inbox), toujours avec confirmation ; réinitialiser une catégorie
  réinitialise aussi ses tags (précisé dans la confirmation).
- Pour une règle ou un tag, on peut voir les documents de l'inbox qui lui correspondent.
- Une règle désactivée n'est plus proposée en détection, mais reste testable.

## 12. Validation statique des définitions — statut : fait

Réfs : analyse §4.3 (validation statique) · architecture §4.5, D12.

**Critères d'acceptation :**
- À l'enregistrement d'un type ou d'une règle (interface ou fichier modifié à la main), chaque
  token de catégorie utilisé est vérifié (existe, et pour un type figure dans ses catégories
  demandées).
- `{type}` n'est accepté que là où un type est effectivement résolu — satisfait par construction
  (le type effectif est toujours connu au moment où un modèle de nom est rendu, qu'il vienne de la
  règle ou du type), aucune vérification dédiée n'était nécessaire.
- Un chemin de règle ne peut pas sortir de l'archive : rejeté s'il est absolu ou contient `..`.
- Une définition invalide n'est pas enregistrée ; l'erreur est expliquée dans l'interface.
- Un token de catégorie est apparié par le nom slugifié de la catégorie (pas par son identifiant
  stable) : renommer une catégorie peut donc rendre invalide un type ou une règle existant sans que
  celui-ci ait été modifié. À l'ouverture d'un type ou d'une règle (pas seulement à l'enregistrement),
  les mêmes vérifications sont rejouées et toute erreur est signalée dans l'interface (bandeau
  d'avertissement sur la page, icône sur la ligne dans la liste), même si l'utilisateur ne change
  rien — sans bloquer la consultation, la désactivation ou la suppression depuis la liste.

**Écarts actés avec l'utilisateur :**
- Le critère « libellé de date préféré sans date plausible » est retiré : `StaticValidator` est
  document-libre par construction (`(Type|Rule, Definitions) → List<ValidationError>`, voir
  architecture §4.5), et la plausibilité d'un libellé ne se constate que face au texte d'un
  document réel — hors de portée d'une fonction pure sans document. Le signal utile (le libellé ne
  matche aucune date dans un document donné) reste visible à l'écran de review.
- Un fichier de définitions modifié à la main reste signalé comme invalide pour une erreur de
  format YAML (comportement déjà existant, inchangé : la dernière version valide du fichier reste
  en service). Une définition individuellement invalide au sens de `StaticValidator` (ex. catégorie
  renommée) n'entraîne pas de retour à une version antérieure de tout le fichier — elle reste
  chargée telle quelle, et le problème est signalé à l'ouverture de cette définition précise et
  dans sa liste, pas comme une erreur de fichier globale.

## 13. Historique des archivages et son annulation — statut : fait

Réfs : analyse §6.4 · architecture §6.5, D11.

**Critères d'acceptation :**
- Chaque validation ajoute une entrée à `historique.jsonl` (chemin d'origine, chemin
  d'archivage, date, empreinte), jamais réécrite.
- L'écran historique liste chaque archivage (origine, destination, date, annulé ou non).
- Annuler une entrée est refusé, avec explication, si le fichier n'est plus présent au chemin
  archivé ou si son empreinte a changé depuis.
- Sinon, le fichier est redéplacé vers son emplacement d'origine dans l'inbox (suffixe `_2` si la
  place est reprise entre-temps), l'entrée est marquée annulée, les statistiques d'utilisation
  concernées sont décrémentées, et le document redevient à analyser (pas de limite dans le
  temps).

**Écarts actés avec l'utilisateur :**
- Pas de limite de rétention dans le temps (quelques milliers d'entrées sont acceptables) : option
  envisagée puis écartée en cours de discussion, les critères ci-dessus sont restés inchangés.
- `ArchivingEntry` porte un champ supplémentaire non cité ci-dessus, `recordedUsageIds` (les
  identifiants exacts passés à `UsageStore.recordUsed` au moment de l'archivage) : nécessaire pour
  décrémenter précisément « les statistiques d'utilisation concernées » à l'annulation, sans
  dépendre de définitions qui ont pu changer ou disparaître entre-temps.
- `UsageStore.decrement` (nouvelle méthode, inverse de `recordUsed`) baisse le compteur d'une unité
  sans recalculer `lastUsedAt` : recalculer la vraie dernière utilisation après décrément
  demanderait tout l'historique des usages, hors de portée sans cas réel qui le justifie.
- `historique.jsonl` est un journal d'évènements : une annulation ajoute une nouvelle ligne pour le
  même identifiant plutôt que de réécrire la ligne d'origine (seule façon de respecter D11 tout en
  permettant qu'une entrée passe à « annulée »).

## 14. Cohérence des règles (lint) — statut : fait

Réfs : analyse §6.5 · architecture §4.6.

**Critères d'acceptation :**
- Un écran accessible depuis la page des règles signale, indépendamment du contenu actuel de
  l'inbox :
  - les recouvrements totaux entre règles actives (mêmes types, mêmes catégories demandées) ;
  - les règles citant un type ou une catégorie désactivé ou supprimé ;
  - les types et règles dont un token de catégorie dans le chemin ou le nom de fichier ne
    correspond plus à aucune catégorie existante (cas d'une catégorie renommée depuis, voir
    tranche 12) ;
  - les catégories demandées jamais utilisées dans le chemin ou le nom d'une règle ;
  - les catégories demandées sans aucun tag actif.

**Écarts actés avec l'utilisateur :**
- Les 4 bullets liés aux règles (recouvrement, référence désactivée/supprimée, catégorie jamais
  utilisée, catégorie sans tag actif) ne portent que sur les règles **actives** (architecture §4.6 :
  « chaque paire de règles actives ») ; le bullet « jeton de catégorie inconnu » porte sur tous les
  types (actif ou non, comme déjà fait dans leur propre liste, tranche 12) et sur les règles
  actives seulement (une règle désactivée est déjà vérifiée individuellement dans sa propre liste).
- « Catégories demandées jamais utilisées » ne porte que sur `rule.additionalCategoryIds()`, pas les
  catégories héritées d'un type (déduites automatiquement et garanties cohérentes par la tranche 8
  révisée côté type) : en usage normal (interface), ce champ est lui-même déjà déduit du chemin/nom
  à l'enregistrement, ce diagnostic ne peut donc apparaître que sur des données devenues obsolètes
  (fichier modifié à la main, catégorie renommée depuis).
- « Catégorie sans tag actif » produit un diagnostic par catégorie concernée (pas par règle), listant
  les règles qui la demandent, pour éviter le bruit d'un même constat répété pour chaque règle
  partageant la catégorie.
- Purement informatif : aucune définition n'est modifiée ou désactivée automatiquement.

**Extension demandée après coup :** certains constats du lint rendent une règle active réellement
inutilisable (pas juste informatifs) — type/catégorie demandée désactivé ou supprimé, catégorie
demandée sans aucun tag actif, règle sans aucun type (atteignable seulement via un fichier modifié à
la main). Ces cas remontent en plus comme l'icône "invalide" dans `/rules` et le bandeau
d'avertissement de `/rules/{id}/edit` (même mécanisme que `StaticValidator`, tranche 12), via un
second signal en lecture seule (`RuleDiagnostic.invalidatesDefinition`) distinct de `StaticValidator`
— qui lui bloque aussi l'enregistrement : il ne doit pas empêcher de sauvegarder une règle qui cite
un type qu'on vient de désactiver. Le recouvrement total et la catégorie demandée jamais utilisée
dans le chemin/nom restent informatifs uniquement (ni l'un ni l'autre ne casse la résolution de la
règle).

**Deuxième extension demandée après coup :** même signal, dans l'autre sens, sur les écrans types,
catégories et tags — qu'une définition affiche sa propre icône "invalide" quand elle dépend de
quelque chose de cassé, ou quand elle est la cause d'une règle cassée :
- un type qui demande une catégorie désactivée (la catégorie supprimée est déjà couverte par le
  décalage que `StaticValidator` détecte déjà entre `requestedCategoryIds` et ce que le nom de
  fichier déduit) ;
- un type désactivé mais toujours cité par une règle active (symétrique de ce qui existait déjà côté
  règle, affiché en plus côté type) ;
- une catégorie désactivée mais toujours demandée (par un type actif ou une règle active), ou
  demandée mais sans aucun tag actif — portée élargie : un type dont le nom de fichier déduit une
  catégorie compte déjà comme une demande, même si aucune règle ne sélectionne encore ce type ;
- un tag **actif** référençant une catégorie désactivée ou supprimée (un tag inactif sous une
  catégorie inactive n'est pas un problème, les deux sont déjà hors service).

`/categories` et `/tags` n'avaient aucun mécanisme d'icône/bandeau avant cette extension (`Category`
et `Tag` n'ont pas de `StaticValidator.validate`) : nouveaux attributs de modèle propres, nouveau
rendu dans leurs templates, sur le modèle visuel de `types/form.html`.

Point d'attention corrigé en cours de route : les constats sur une catégorie (sans tag actif,
désactivée mais demandée) ne portent **pas** les identifiants des types qui la demandent dans leur
propre `typeIds()` (seulement dans `ruleIds()`, pour l'escalade déjà voulue côté règles) — sinon
`TypesController` aurait affiché à tort ce constat sur l'icône du type demandeur, alors que c'est la
catégorie qui est cassée, pas lui.

## 15. Déploiement Docker derrière Traefik — statut : fait

Réfs : analyse §10 · architecture §10.1, §10.2.

**Critères d'acceptation :**
- Image Docker (JRE 25, Tesseract + langues fra/nld/eng), trois volumes (inbox, archive,
  données), aucun port publié, écoute sur `0.0.0.0` en profil `prod`.
- `docker-compose` avec labels Traefik (routeur, TLS Let's Encrypt, middleware `basicAuth`),
  inbox partagée en écriture et archive en lecture seule pour la famille.
- Au démarrage, l'application vérifie que les dossiers existent (ou les crée) et que Tesseract
  répond, avec un message clair sinon.
- CI GitHub Actions : image `amd64` construite et publiée sur GHCR à chaque push sur `main`
  (`:latest`), variante `arm64` sur déclenchement manuel.

**Extension demandée après coup :** un troisième workflow CI (`release.yml`), hors critères
ci-dessus (installeurs natifs, pas Docker) : sur tag `v*` ou déclenchement manuel, construit
`.dmg`/`.msi` via la tâche Gradle `jpackage` (déjà présente, voir architecture §10.1) sur
macOS/Windows, et publie une GitHub Release avec les deux artefacts.

## 16. Sélecteur de langue (fr/nl/en), mémorisé — statut : fait

Demande hors analyse-fonctionnelle.md (pas dans le découpage initial §12), ajoutée après coup.

**Critères d'acceptation :**
- Un sélecteur dans la barre latérale (à côté du bouton thème clair/sombre) permet de choisir la
  langue de l'interface parmi français, néerlandais, anglais (mêmes langues que
  `PAPERLESS_TESSERACT_LANGUAGES`).
- Le choix est mémorisé par navigateur (cookie `paperless-lang`, 1 an) : à la prochaine ouverture
  sur le même navigateur, la langue reste celle choisie, sans reposter le paramètre.
- Français reste la langue par défaut tant qu'aucun choix n'a été fait.

**Traduction complète** : barre latérale, dialogues partagés (`fragments/usage.html` : suppression,
réinitialisation des statistiques, blocage de suppression cité par), Inbox (liste, aperçu document,
review), et tous les écrans de définitions (types, catégories, tags, règles — listes, formulaires,
écran de cohérence des règles) et l'historique.

Les messages construits dynamiquement par `StaticValidator`/`RuleLinter` (core, sans dépendance
Spring — bannières d'invalidité types/règles/catégories/tags, écran `/rules/lint`) sont traduits
aussi : le cœur retourne une clé de message et des arguments (`ValidationError`, `RuleDiagnostic`)
plutôt qu'une phrase déjà formée, et `web/Messages.java` (utilitaire statique, pas un bean) les
résout via le `MessageSource` dans les contrôleurs. Point d'attention vérifié en bootRun :
`MessageSource.getMessage` ne passe par `MessageFormat` (et donc ne dédouble `''` → `'`) que si des
arguments sont fournis — les clés sans argument (ex. `history.cancel.notFound`) doivent donc garder
une apostrophe simple dans les bundles, pas doublée.

**Écarts actés avec l'utilisateur (ce qui reste en français quelle que soit la langue choisie)** :
- La phrase d'avancement SSE (« X sur Y analysés ») : une regex côté client (`inbox/index.html`) est
  calée sur ce format précis.
- Mécanique : `CookieLocaleResolver` + `LocaleChangeInterceptor` (Spring, `web/WebConfiguration.java`),
  bundles `messages.properties` (anglais, sert aussi de racine/repli du mécanisme de
  `ResourceBundle`), `messages_fr.properties`, `messages_nl.properties`. Point d'attention retenu en
  testant : sans bundle dédié pour une langue donnée (`messages_xx.properties` absent),
  `ResourceBundle` peut retomber sur le bundle de la locale **système** de la machine avant le bundle
  par défaut — d'où un bundle explicite pour chacune des 3 langues plutôt que de compter sur le
  repli implicite.
- Politique de traduction des placeholders de formulaire : seuls les placeholders **instructionnels**
  sont traduits (« Choisir une catégorie », « Ajouter un type »). Les placeholders qui sont des
  **valeurs d'exemple** (`Facture`, `Personne`, `Jean`, `échéance`...) restent tels quels.

## 17. Presets de configuration (types, catégories, tags, règles) — statut : fait

Demande hors analyse-fonctionnelle.md (pas dans le découpage initial §12), ajoutée après coup.
Réfs : analyse §15 · architecture §5 (port `PresetStore`), §8 (format).

**Critères d'acceptation :**
- Un preset a un nom, une description facultative, et contient des types, catégories, tags et
  règles (jamais les statistiques d'utilisation).
- Deux origines, visibles ensemble dans `/presets` : intégrés (classpath, lecture seule) et
  personnels (`PAPERLESS_DATA/presets/`, supprimables avec confirmation).
- Sauvegarder l'ensemble actuel comme nouveau preset personnel, avec une case « Inclure les tags »
  (identifiant dérivé du nom, suffixe `_2`/`_3` si déjà pris, même convention que partout ailleurs).
- Appliquer un preset (avec confirmation) : sauvegarde automatique de l'ensemble actuel s'il n'est
  pas vide (toujours avec les tags — filet de sécurité, pas une curation), réinitialisation des
  statistiques d'utilisation des définitions actuelles (pas le compteur global de validations),
  puis remplacement complet. Validé comme un tout avant d'écrire quoi que ce soit.
- Exporter (`.zip`) n'importe quel preset ; importer un `.zip` du même format comme nouveau preset
  personnel, après validation de son contenu.
- Un dossier de preset exporté, déposé sous `src/main/resources/presets/<id>/`, est détecté comme
  preset intégré au démarrage suivant — aucune liste à maintenir à jour (classpath scanné via
  `PathMatchingResourcePatternResolver`).

**Écarts actés avec l'utilisateur en cours de conception :**
- Remplacement complet plutôt que fusion avec suffixe `_2` sur les définitions du preset
  (proposition initiale) : plus simple à comprendre, et la sauvegarde automatique couvre déjà le
  besoin de ne rien perdre.
- Les tags font partie du preset (proposition initiale les excluait, comme donnée trop personnelle)
  — à titre d'exemple pour l'utilisateur, avec le choix d'inclusion à la sauvegarde pour couvrir
  les deux usages (sauvegarde de secours vs. preset réutilisable/embarquable).
- Les statistiques d'utilisation des définitions remplacées sont réinitialisées (même mécanisme que
  `InboxController.resetAllStats` déjà existant), le compteur global de validations n'est pas
  concerné — distinction déjà établie par cet écran.

**Extension demandée après coup : remplacer un preset personnel, l'éditer, et dates affichées.**
- **Remplacer** un preset personnel par la configuration actuelle (`/presets/{id}/overwrite`) : plus
  rapide que supprimer puis resauvegarder un preset du même nom. Réécrit le contenu sous le même
  id/nom/description (case « Inclure les tags » à la confirmation, comme à la sauvegarde initiale).
  Pas de sauvegarde automatique de filet de sécurité ici (à la différence d'« Appliquer ») : action
  volontaire déjà confirmée, comme « Supprimer » aujourd'hui.
- **Éditer** le nom et la description d'un preset personnel (`/presets/{id}/edit`), sans toucher à
  son contenu ni à son id.
- **Identifiant** devenu un UUID (au lieu d'un slug du nom) : le nom peut changer librement sans
  jamais affecter l'id, jamais recalculé (pas de mécanisme D17 ici — rien d'autre ne référence un
  preset par id). En contrepartie, le **nom doit être unique** (intégrés et personnels confondus) :
  il sert désormais au nom de fichier à l'export (slugifié, pas l'UUID, illisible) et à
  l'identification à l'écran.
- **Dates** « Créé le » / « Modifié le » affichées dans la liste (vides pour un preset intégré, ou
  personnel sauvegardé avant cette extension). `updatedAt` est rafraîchi par un renommage et par un
  remplacement de contenu (les deux sont des modifications).
