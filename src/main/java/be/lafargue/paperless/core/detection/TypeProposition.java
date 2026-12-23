package be.lafargue.paperless.core.detection;

import java.util.List;

/** Résultat de la détection de type (analyse §5.3 point 1). {@code preselectedTypeId} est nul si aucun type ne correspond. */
public record TypeProposition(List<TypeCandidate> candidates, String preselectedTypeId) {
}
