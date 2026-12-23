package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Category;

import java.util.List;

/** Résultat de la détection des tags d'une catégorie (analyse §5.3 point 2). {@code preselectedTagId}
 * est non nul seulement si {@code candidates} contient exactement un élément. */
public record CategoryTagProposition(Category category, List<TagCandidate> candidates, String preselectedTagId) {
}
