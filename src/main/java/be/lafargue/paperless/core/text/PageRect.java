package be.lafargue.paperless.core.text;

/** Un rectangle normalisé situé sur une page donnée (1-indexée), pour le surlignage (tranche 9). */
public record PageRect(int page, NormalizedRect rect) {
}
