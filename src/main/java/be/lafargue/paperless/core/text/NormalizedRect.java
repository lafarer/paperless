package be.lafargue.paperless.core.text;

/**
 * Rectangle normalisé entre 0 et 1 par rapport à la page, origine en haut à gauche (convention
 * écran/CSS, pas celle de PDFBox qui place l'origine en bas à gauche).
 */
public record NormalizedRect(double x0, double y0, double x1, double y1) {
}
