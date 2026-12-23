package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Tag;

import java.util.Comparator;
import java.util.List;

/**
 * Détection des tags, par catégorie (analyse §5.3 point 2) : pour chaque catégorie active, un seul
 * tag trouvé est retenu automatiquement ; si plusieurs sont trouvés, aucun ne l'est (même forme que
 * {@link RuleDetector} : préselection seulement si un candidat unique, pas « meilleur score » comme
 * pour le type).
 */
public final class TagDetector {

    private TagDetector() {
    }

    public static List<CategoryTagProposition> detectByCategory(List<String> documentNormalizedWords,
                                                                  List<Category> activeCategories,
                                                                  List<Tag> activeTags) {
        return activeCategories.stream()
                .filter(Category::active)
                .sorted(Comparator.comparing(Category::name))
                .map(category -> detectForCategory(documentNormalizedWords, category, activeTags))
                .toList();
    }

    private static CategoryTagProposition detectForCategory(List<String> documentNormalizedWords, Category category,
                                                              List<Tag> activeTags) {
        List<TagCandidate> candidates = activeTags.stream()
                .filter(Tag::active)
                .filter(tag -> tag.categoryId().equals(category.id()))
                .filter(tag -> tag.searchValues().isSatisfied(documentNormalizedWords))
                .map(tag -> new TagCandidate(tag, tag.searchValues().matchedKeywords(documentNormalizedWords)))
                .sorted(Comparator.comparing(candidate -> candidate.tag().name()))
                .toList();

        String preselectedTagId = candidates.size() == 1 ? candidates.getFirst().tag().id() : null;
        return new CategoryTagProposition(category, candidates, preselectedTagId);
    }
}
