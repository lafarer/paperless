package be.lafargue.paperless.core.validation;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.naming.ArchiveNaming;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validation statique d'un type ou d'une règle (analyse §4.3, architecture §4.5, D12) : fonction
 * pure, sans disque ni Spring, appelée par {@code DefinitionsStore} avant toute écriture, et
 * rejouée à l'ouverture d'un type/règle existant (une catégorie renommée depuis peut invalider une
 * définition qui n'a elle-même pas changé).
 */
public final class StaticValidator {

    private StaticValidator() {
    }

    public static List<ValidationError> validate(Type type, Definitions definitions) {
        List<ValidationError> errors = new ArrayList<>();
        addUnknownTokensError(errors, "fileNameTemplate", type.fileNameTemplate(), definitions.categories(), false);

        Set<String> deducedIds = RequestedCategories
                .deduceFromFileNameTemplate(type.fileNameTemplate(), definitions.categories())
                .stream().map(Category::id).collect(Collectors.toSet());
        if (!deducedIds.equals(Set.copyOf(type.requestedCategoryIds()))) {
            errors.add(new ValidationError("requestedCategoryIds",
                    "Les catégories demandées ne correspondent plus au nom de fichier "
                            + "(fichier de définitions modifié à la main ?)."));
        }
        return errors;
    }

    public static List<ValidationError> validate(Rule rule, Definitions definitions) {
        List<ValidationError> errors = new ArrayList<>();
        addUnknownTokensError(errors, "path", rule.path(), definitions.categories(), true);
        addUnknownTokensError(errors, "fileNameTemplate", rule.fileNameTemplate(), definitions.categories(), false);

        if (escapesArchive(rule.path())) {
            errors.add(new ValidationError("path", "Le chemin ne peut pas sortir de l'archive."));
        }
        return errors;
    }

    /** Jetons {@code {...}} présents dans {@code template} qui ne correspondent à rien de connu. */
    public static List<String> unknownTokenNames(String template, List<Category> categories, boolean isPath) {
        Set<String> known = RequestedCategories.knownTokenNames(categories);
        List<String> tokenNames = isPath ? ArchiveNaming.pathTokenNames(template) : ArchiveNaming.tokenNames(template);
        return tokenNames.stream().filter(name -> !known.contains(name)).distinct().toList();
    }

    private static void addUnknownTokensError(List<ValidationError> errors, String field, String template,
                                               List<Category> categories, boolean isPath) {
        List<String> unknown = unknownTokenNames(template, categories, isPath);
        if (!unknown.isEmpty()) {
            errors.add(new ValidationError(field, "Jeton(s) inconnu(s) : " + String.join(", ", unknown) + "."));
        }
    }

    private static boolean escapesArchive(String path) {
        if (path == null || path.isBlank()) {
            return false;
        }
        if (path.startsWith("/")) {
            return true;
        }
        return Arrays.stream(path.split("/")).anyMatch(".."::equals);
    }
}
