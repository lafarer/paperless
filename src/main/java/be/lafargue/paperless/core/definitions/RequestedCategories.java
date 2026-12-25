package be.lafargue.paperless.core.definitions;

import be.lafargue.paperless.core.dates.DateTokens;
import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.core.naming.Slugifier;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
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
        return byTokenNames(Set.copyOf(ArchiveNaming.tokenNames(fileNameTemplate)), categories);
    }

    /**
     * Catégories dont le nom slugifié apparaît comme jeton dans le chemin ou le nom de fichier
     * propres à une règle (tranche 8 révisée : une règle ne choisit plus ses catégories ajoutées,
     * elles sont déduites de son chemin et de son modèle de nom de fichier).
     */
    public static List<Category> deduceFromPathAndFileNameTemplate(String path, String fileNameTemplate,
                                                                     List<Category> categories) {
        Set<String> tokenNames = Stream
                .concat(ArchiveNaming.pathTokenNames(path).stream(), ArchiveNaming.tokenNames(fileNameTemplate).stream())
                .collect(Collectors.toSet());
        return byTokenNames(tokenNames, categories);
    }

    /**
     * Noms de jetons valides dans un chemin ou un modèle de nom de fichier : les jetons de date
     * (toutes orthographes), {@code type}, et le nom slugifié de chaque catégorie. Utilisé pour
     * détecter les jetons inconnus (probables erreurs de saisie) dans un pattern.
     */
    public static Set<String> knownTokenNames(List<Category> categories) {
        Set<String> tokens = new HashSet<>(DateTokens.tokensFor(LocalDate.now()).keySet());
        tokens.add("type");
        categories.forEach(category -> tokens.add(Slugifier.slugify(category.name())));
        return tokens;
    }

    /** Jetons utilisables dans un chemin ou un nom de fichier, pour aider l'utilisateur à le saisir. */
    public static List<String> availableTokenNames(List<Category> categories) {
        List<String> tokens = new ArrayList<>(List.of("date", "annee", "annee-1", "annee+1", "mois", "jour", "type"));
        categories.stream()
                .filter(Category::active)
                .map(category -> Slugifier.slugify(category.name()))
                .forEach(tokens::add);
        return tokens;
    }

    private static List<Category> byTokenNames(Set<String> tokenNames, List<Category> categories) {
        if (tokenNames.isEmpty()) {
            return List.of();
        }
        return categories.stream()
                .filter(category -> tokenNames.contains(Slugifier.slugify(category.name())))
                .toList();
    }
}
