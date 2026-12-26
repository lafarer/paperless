---
date: 2026-12-26
tags: [paperless, pdfjs, tranche-9]
---

# Viewer pdf.js vendoré

Le webjar `pdfjs-dist` (`gradle/libs.versions.toml`) ne fournit que l'API bas niveau de pdf.js
(`build/pdf.mjs`, `build/pdf.worker.mjs`, etc.) et les ressources associées (`cmaps/`, `iccs/`,
`standard_fonts/`, `wasm/`, `web/images/`), **pas** le viewer complet (`viewer.html`, sa barre
d'outils, `viewer.mjs`, `viewer.css`). Ce viewer complet n'existe que dans l'archive de release
GitHub du projet, et est vendoré manuellement sous
`src/main/resources/static/pdfjs-viewer/web/`, servi par Spring Boot comme n'importe quel fichier
statique (`/pdfjs-viewer/web/viewer.html`).

## Origine et version

Téléchargé depuis
<https://github.com/mozilla/pdf.js/releases/download/v6.5.438/pdfjs-6.5.438-dist.zip> — version
alignée exactement sur `pdfjs-dist = "6.5.438"` de `gradle/libs.versions.toml` (une release GitHub
portant ce numéro de version existe, donc pas de décalage de version à gérer entre le webjar et le
viewer).

Seuls ces fichiers de l'archive sont vendorés (tout le reste — `build/`, `cmaps/`, `iccs/`,
`standard_fonts/`, `wasm/` — est déjà servi par le webjar, pas besoin de dupliquer) :
- `web/viewer.html`, `web/viewer.css`, `web/viewer.mjs`
- `web/images/` (icônes de la barre d'outils, référencées en relatif par `viewer.css`)
- `web/locale/locale.json`, `web/locale/fr/viewer.ftl`, `web/locale/en-US/viewer.ftl` — **seules
  ces deux langues sont gardées** (l'archive en propose ~200) : l'interface de Paperless est en
  français (voir CLAUDE.md), l'anglais ne sert que de repli. `locale.json` est réécrit en
  conséquence (`{"fr":"fr/viewer.ftl","en-us":"en-US/viewer.ftl"}`) pour ne pas référencer de
  fichiers absents.

Volontairement **non vendorés** : `web/debugger.mjs`/`debugger.css` (outil de debug interne de
pdf.js, inutile ici), le PDF d'exemple fourni dans l'archive, les fichiers `.map` (sourcemaps d'un
bundle tiers qu'on ne débogue pas ligne à ligne).

## Les deux fichiers patchés

Le layout du webjar (racine du paquet npm) diffère de celui de l'archive de release : dans le
webjar, `cmaps/`, `iccs/`, `standard_fonts/`, `wasm/` et `build/` sont à la racine du paquet,
**pas** sous `web/` comme dans l'archive. Les deux fichiers vendorés qui référencent ces chemins
en relatif (conçus pour un viewer ouvert directement depuis la racine de l'archive extraite) sont
patchés pour pointer vers le webjar à la place :

**`web/viewer.html`** — un seul changement :
```html
<script src="/webjars/pdfjs-dist/build/pdf.mjs" type="module"></script>
```
(remplace `<script src="../build/pdf.mjs" type="module"></script>`.)

**`web/viewer.mjs`** — les valeurs par défaut de `AppOptions` (table `defaultOptions`), toutes
réécrites en chemins absolus vers le webjar :

| Option | Valeur d'origine | Valeur patchée |
|---|---|---|
| `sandboxBundleSrc` | `../build/pdf.sandbox.mjs` | `/webjars/pdfjs-dist/build/pdf.sandbox.mjs` |
| `cMapUrl` | `../web/cmaps/` | `/webjars/pdfjs-dist/cmaps/` |
| `iccUrl` | `../web/iccs/` | `/webjars/pdfjs-dist/iccs/` |
| `standardFontDataUrl` | `../web/standard_fonts/` | `/webjars/pdfjs-dist/standard_fonts/` |
| `wasmUrl` | `../web/wasm/` | `/webjars/pdfjs-dist/wasm/` |
| `rendererSrc` | `../build/pdf.renderer.mjs` | `/webjars/pdfjs-dist/build/pdf.renderer.mjs` |
| `workerSrc` | `../build/pdf.worker.mjs` | `/webjars/pdfjs-dist/build/pdf.worker.mjs` |

Toutes ces URL sont vérifiées manuellement (`curl` sur chaque chemin après `bootRun`) à chaque
changement de version vendorée.

## Le troisième fichier : `highlight-overlay.mjs`

Le surlignage (mots-clés du type, tags, dates — tranche 9) est implémenté dans
`src/main/resources/static/pdfjs-viewer/highlight-overlay.mjs`, **notre code, pas vendoré**.
`viewer.mjs` l'importe et l'appelle avec une seule ligne ajoutée (pas une réécriture de la logique
du viewer) : il se branche sur l'`eventBus` de pdf.js (`pagerendered`) pour dessiner les
rectangles par-dessus chaque page rendue, et gère le clic sur une date surlignée.

## Mise à jour d'une nouvelle version

1. Vérifier qu'une release GitHub du même numéro que `pdfjs-dist` dans
   `gradle/libs.versions.toml` existe (`gh release view vX.Y.Z --repo mozilla/pdf.js` ou l'API
   `https://api.github.com/repos/mozilla/pdf.js/releases/tags/vX.Y.Z`). Sinon, prendre la plus
   proche et noter l'écart ici.
2. Télécharger `pdfjs-X.Y.Z-dist.zip`, en extraire les fichiers listés ci-dessus vers
   `static/pdfjs-viewer/web/` (écraser).
3. Réappliquer les deux patchs ci-dessus (ils sont perdus à chaque réextraction, ce ne sont pas
   des fichiers générés automatiquement par un script — le volume est trop faible pour justifier
   un outillage dédié, voir CLAUDE.md « garder simple »).
4. Vérifier que l'ajout de `highlight-overlay.mjs` dans `viewer.mjs` est toujours présent après la
   réextraction (à refaire aussi).
5. `curl` chaque chemin webjar utilisé (tableau ci-dessus) + `web/viewer.html`,
   `web/viewer.mjs`, `web/locale/locale.json` pour confirmer un code 200 avant de tester dans un
   navigateur.
