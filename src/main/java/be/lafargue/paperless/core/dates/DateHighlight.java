package be.lafargue.paperless.core.dates;

import be.lafargue.paperless.core.text.NormalizedRect;

import java.time.LocalDate;

/**
 * Rectangle de surlignage pour un mot d'une date trouvée (tranche 9). Une entrée par mot du span
 * (pas un seul rectangle fusionné par date) : plus simple, et visuellement équivalent (des mots
 * adjacents de la même couleur se lisent comme un seul surlignage).
 *
 * <p>Porté séparément de {@link DateCandidate} (pas un champ de ce record) : {@code DateCandidate}
 * sert de clé d'égalité (dédoublonnage en détection, comparaison avec la date choisie) — y ajouter
 * des rectangles casserait ces comparaisons dès qu'une même date apparaît avec des positions
 * différentes.
 */
public record DateHighlight(LocalDate date, String label, int page, NormalizedRect rect) {
}
