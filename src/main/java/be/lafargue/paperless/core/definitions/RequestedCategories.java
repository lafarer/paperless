package be.lafargue.paperless.core.definitions;

import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.core.naming.Slugifier;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Catégories demandées effectives d'une règle (analyse §3.4) : celles héritées (lecture seule) des
 * types de {@code rule.typeIds()}, plus celles ajoutées librement sur la règle.
 */
public final class RequestedCategories {

    private RequestedCategories() {
    }

    /** Catégories héritées (lecture seule) des types donnés, sans doublon. */
    public static List<String> inheritedFor(List<String> typeIds, List<Type> types) {
        return typeIds.stream()
                .flatMap(typeId -> types.stream().filter(type -> type.id().equals(typeId)))
                .flatMap(type -> type.requestedCategoryIds().stream())
                .distinct()
                .toList();
    }

    public static List<String> effectiveFor(Rule rule, List<Type> types) {
        List<String> inherited = inheritedFor(rule.typeIds(), types);
        return Stream.concat(inherited.stream(), rule.additionalCategoryIds().stream())
                .distinct()
                .toList();
    }

    /**
     * Catégories dont le nom slugifié apparaît comme jeton dans le modèle de nom de fichier donné
     * (tranche 8 révisée : un type ne choisit plus ses catégories demandées, elles sont déduites
     * de son modèle de nom de fichier).
     */
    public static List<Category> deduceFromFileNameTemplate(String fileNameTemplate, List<Category> categories) {
        Set<String> tokenNames = Set.copyOf(ArchiveNaming.tokenNames(fileNameTemplate));
        if (tokenNames.isEmpty()) {
            return List.of();
        }
        return categories.stream()
                .filter(category -> tokenNames.contains(Slugifier.slugify(category.name())))
                .toList();
    }
}
