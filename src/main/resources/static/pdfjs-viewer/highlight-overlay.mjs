// Code de Paperless (pas vendoré, pas une partie du dist pdf.js) : surlignage des mots-clés du
// type retenu, des tags retenus par catégorie et des dates candidates (tranche 9), avec clic sur
// une date pour la sélectionner. Importé par web/viewer.mjs (seule modification de ce fichier en
// plus des chemins d'assets, voir docs/pdfjs-viewer.md).
//
// Attention : côté serveur, Page.number() (be.lafargue.paperless.core.text.Page) est indexé à
// partir de 0, alors que PDFPageView.id de pdf.js (pageNumber dans l'évènement "pagerendered",
// data-page-number dans le DOM) est indexé à partir de 1. La conversion se fait ici, une seule
// fois (pageNumber - 1).

const HIDDEN_COLOR_KEYS_STORAGE_KEY = "paperless-highlight-hidden-colors";
const LAYER_CLASS = "paperless-highlight-layer";

export function initHighlightOverlay(app) {
    const documentId = new URLSearchParams(window.location.search).get("doc");
    if (!documentId) {
        return;
    }

    const hiddenColorKeys = readHiddenColorKeys();
    let highlightData = null;

    fetch(`/inbox/${documentId}/highlights`)
        .then(response => response.json())
        .then(data => {
            highlightData = data;
            buildLegend(data.legend, hiddenColorKeys, () => redrawAllRenderedPages(highlightData, hiddenColorKeys));
            redrawAllRenderedPages(highlightData, hiddenColorKeys);
        });

    app.eventBus.on("pagerendered", event => {
        if (highlightData) {
            drawPage(event.source.div, event.pageNumber - 1, highlightData, hiddenColorKeys);
        }
    });

    document.addEventListener("click", event => {
        const clickedRect = event.target.closest("[data-click-value]");
        if (!clickedRect) {
            return;
        }
        selectDate(documentId, clickedRect.getAttribute("data-click-value"));
    });
}

function selectDate(documentId, choice) {
    fetch(`/inbox/${documentId}/date`, {
        method: "POST",
        headers: {"Content-Type": "application/x-www-form-urlencoded"},
        body: `choice=${encodeURIComponent(choice)}`
    }).then(() => {
        window.parent.location.reload();
    });
}

function redrawAllRenderedPages(highlightData, hiddenColorKeys) {
    for (const pageDiv of document.querySelectorAll(".page[data-page-number]")) {
        const pageIndex = Number.parseInt(pageDiv.getAttribute("data-page-number"), 10) - 1;
        drawPage(pageDiv, pageIndex, highlightData, hiddenColorKeys);
    }
}

function drawPage(pageDiv, pageIndex, highlightData, hiddenColorKeys) {
    pageDiv.querySelector(`.${LAYER_CLASS}`)?.remove();

    const layer = document.createElement("div");
    layer.className = LAYER_CLASS;
    layer.style.cssText = "position:absolute; inset:0; pointer-events:none;";

    for (const rect of highlightData.rects) {
        if (rect.page !== pageIndex || hiddenColorKeys.has(rect.colorKey)) {
            continue;
        }
        layer.appendChild(buildRectElement(rect));
    }

    pageDiv.appendChild(layer);
}

function buildRectElement(rect) {
    const isClickable = Boolean(rect.clickValue);
    const element = document.createElement(isClickable ? "button" : "div");
    element.style.cssText = `position:absolute; left:${rect.x0 * 100}%; top:${rect.y0 * 100}%; `
        + `width:${(rect.x1 - rect.x0) * 100}%; height:${(rect.y1 - rect.y0) * 100}%; `
        + `background:${rect.color}; opacity:0.35; border-radius:2px; margin:0; padding:0; border:none;`;
    if (isClickable) {
        element.style.pointerEvents = "auto";
        element.style.cursor = "pointer";
        element.setAttribute("data-click-value", rect.clickValue);
        element.title = "Sélectionner cette date";
    }
    return element;
}

function buildLegend(legend, hiddenColorKeys, onToggle) {
    if (legend.length === 0) {
        return;
    }
    const bar = document.createElement("div");
    bar.className = "paperless-highlight-legend";
    bar.style.cssText = "position:fixed; top:34px; left:8px; z-index:10000; display:flex; gap:10px; "
        + "flex-wrap:wrap; background:var(--toolbar-bg-color, #fff); padding:4px 8px; border-radius:6px; "
        + "font-size:12px; box-shadow:0 1px 4px rgba(0,0,0,.2);";

    for (const entry of legend) {
        const label = document.createElement("label");
        label.style.cssText = "display:flex; align-items:center; gap:4px; cursor:pointer;";

        const checkbox = document.createElement("input");
        checkbox.type = "checkbox";
        checkbox.checked = !hiddenColorKeys.has(entry.colorKey);
        checkbox.addEventListener("change", () => {
            if (checkbox.checked) {
                hiddenColorKeys.delete(entry.colorKey);
            } else {
                hiddenColorKeys.add(entry.colorKey);
            }
            writeHiddenColorKeys(hiddenColorKeys);
            onToggle();
        });

        const swatch = document.createElement("span");
        swatch.style.cssText = `display:inline-block; width:10px; height:10px; border-radius:2px; `
            + `background:${entry.color};`;

        label.append(checkbox, swatch, document.createTextNode(entry.label));
        bar.appendChild(label);
    }

    document.body.appendChild(bar);
}

function readHiddenColorKeys() {
    try {
        return new Set(JSON.parse(sessionStorage.getItem(HIDDEN_COLOR_KEYS_STORAGE_KEY) ?? "[]"));
    } catch {
        return new Set();
    }
}

function writeHiddenColorKeys(hiddenColorKeys) {
    sessionStorage.setItem(HIDDEN_COLOR_KEYS_STORAGE_KEY, JSON.stringify([...hiddenColorKeys]));
}
