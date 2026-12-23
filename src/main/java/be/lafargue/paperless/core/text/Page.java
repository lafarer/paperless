package be.lafargue.paperless.core.text;

import java.util.List;

/**
 * @param ocr vrai si la page a été rendue en image et passée à l'OCR (couche texte absente ou
 *            jugée illisible), faux si la couche texte d'origine a été conservée.
 */
public record Page(int number, boolean ocr, List<Word> words) {
}
