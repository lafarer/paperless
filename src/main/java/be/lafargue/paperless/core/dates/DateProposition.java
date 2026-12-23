package be.lafargue.paperless.core.dates;

import java.util.List;

/** Résultat de la détection des dates (analyse §5.3 point 3). {@code preselected} est un élément
 * de {@code candidates}, ou {@code null} si le document n'en contient aucune. */
public record DateProposition(List<DateCandidate> candidates, DateCandidate preselected) {
}
