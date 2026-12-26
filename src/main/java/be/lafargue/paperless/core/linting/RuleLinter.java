package be.lafargue.paperless.core.linting;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.validation.StaticValidator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Diagnostics de cohérence entre règles actives (analyse §6.5, architecture §4.6). Fonction pure,
 * recalculée à la demande (la liste des règles actives reste petite, pas de cache nécessaire) :
 * purement informatif, ne modifie ni ne désactive rien.
 */
public final class RuleLinter {

    private RuleLinter() {
    }

    public static List<RuleDiagnostic> lint(Definitions definitions) {
        List<Type> types = definitions.types();
        List<Category> categories = definitions.categories();
        List<Tag> tags = definitions.tags();
        List<Rule> activeRules = definitions.rules().stream().filter(Rule::active).toList();

        List<RuleDiagnostic> diagnostics = new ArrayList<>();
        diagnostics.addAll(totalOverlaps(activeRules, types));
        diagnostics.addAll(disabledOrDeletedReferences(activeRules, types, categories));
        diagnostics.addAll(unknownCategoryTokens(types, activeRules, categories));
        diagnostics.addAll(unusedRequestedCategories(activeRules, categories));
        diagnostics.addAll(categoriesWithoutActiveTag(activeRules, types, categories, tags));
        diagnostics.addAll(rulesWithoutAnyType(activeRules));
        return diagnostics;
    }

    /** Mêmes types, mêmes catégories demandées : toujours proposées ensemble, jamais départagées. */
    private static List<RuleDiagnostic> totalOverlaps(List<Rule> activeRules, List<Type> types) {
        List<RuleDiagnostic> diagnostics = new ArrayList<>();
        for (int i = 0; i < activeRules.size(); i++) {
            Rule a = activeRules.get(i);
            Set<String> typesA = Set.copyOf(a.typeIds());
            Set<String> categoriesA = Set.copyOf(RequestedCategories.effectiveFor(a, types));
            for (int j = i + 1; j < activeRules.size(); j++) {
                Rule b = activeRules.get(j);
                if (typesA.equals(Set.copyOf(b.typeIds()))
                        && categoriesA.equals(Set.copyOf(RequestedCategories.effectiveFor(b, types)))) {
                    diagnostics.add(new RuleDiagnostic(
                            "Recouvrement total entre « " + a.name() + " » et « " + b.name()
                                    + " » : mêmes types, mêmes catégories demandées — elles seront toujours "
                                    + "proposées ensemble, jamais départagées automatiquement.",
                            List.of(a.id(), b.id()), List.of(), List.of(), false));
                }
            }
        }
        return diagnostics;
    }

    private static List<RuleDiagnostic> disabledOrDeletedReferences(List<Rule> activeRules, List<Type> types,
                                                                      List<Category> categories) {
        List<RuleDiagnostic> diagnostics = new ArrayList<>();
        for (Rule rule : activeRules) {
            for (String typeId : rule.typeIds()) {
                Optional<Type> type = types.stream().filter(t -> t.id().equals(typeId)).findFirst();
                if (type.isEmpty()) {
                    diagnostics.add(new RuleDiagnostic(
                            "La règle « " + rule.name() + " » cite un type supprimé (" + typeId + ").",
                            List.of(rule.id()), List.of(), List.of(), true));
                } else if (!type.get().active()) {
                    diagnostics.add(new RuleDiagnostic(
                            "La règle « " + rule.name() + " » cite le type désactivé « " + type.get().name() + " ».",
                            List.of(rule.id()), List.of(type.get().id()), List.of(), true));
                }
            }
            for (String categoryId : RequestedCategories.effectiveFor(rule, types)) {
                Optional<Category> category = categories.stream().filter(c -> c.id().equals(categoryId)).findFirst();
                if (category.isEmpty()) {
                    diagnostics.add(new RuleDiagnostic(
                            "La règle « " + rule.name() + " » demande une catégorie supprimée (" + categoryId + ").",
                            List.of(rule.id()), List.of(), List.of(), true));
                } else if (!category.get().active()) {
                    diagnostics.add(new RuleDiagnostic(
                            "La règle « " + rule.name() + " » demande la catégorie désactivée « "
                                    + category.get().name() + " ».",
                            List.of(rule.id()), List.of(), List.of(category.get().id()), true));
                }
            }
        }
        return diagnostics;
    }

    /** Un type désactivé/supprimé est déjà couvert par son propre écran (tranche 12) : règles actives seulement ici. */
    private static List<RuleDiagnostic> unknownCategoryTokens(List<Type> types, List<Rule> activeRules,
                                                                List<Category> categories) {
        List<RuleDiagnostic> diagnostics = new ArrayList<>();
        for (Type type : types) {
            List<String> unknown = StaticValidator.unknownTokenNames(type.fileNameTemplate(), categories, false);
            if (!unknown.isEmpty()) {
                diagnostics.add(new RuleDiagnostic(
                        "Le type « " + type.name() + " » utilise un jeton de catégorie inconnu dans son nom de "
                                + "fichier : " + String.join(", ", unknown) + ".",
                        List.of(), List.of(type.id()), List.of(), false));
            }
        }
        for (Rule rule : activeRules) {
            List<String> unknown = new ArrayList<>(StaticValidator.unknownTokenNames(rule.path(), categories, true));
            unknown.addAll(StaticValidator.unknownTokenNames(rule.fileNameTemplate(), categories, false));
            if (!unknown.isEmpty()) {
                diagnostics.add(new RuleDiagnostic(
                        "La règle « " + rule.name() + " » utilise un jeton de catégorie inconnu : "
                                + String.join(", ", unknown) + ".",
                        List.of(rule.id()), List.of(), List.of(), false));
            }
        }
        return diagnostics;
    }

    /**
     * En usage normal, {@code additionalCategoryIds} est lui-même déduit du chemin/nom à
     * l'enregistrement (tranche 8 révisée) : ce diagnostic ne peut donc apparaître que sur des
     * données devenues obsolètes (fichier modifié à la main, catégorie renommée depuis).
     */
    private static List<RuleDiagnostic> unusedRequestedCategories(List<Rule> activeRules, List<Category> categories) {
        List<RuleDiagnostic> diagnostics = new ArrayList<>();
        for (Rule rule : activeRules) {
            Set<String> usedIds = RequestedCategories
                    .deduceFromPathAndFileNameTemplate(rule.path(), rule.fileNameTemplate(), categories)
                    .stream().map(Category::id).collect(Collectors.toSet());
            for (String categoryId : rule.additionalCategoryIds()) {
                if (usedIds.contains(categoryId)) {
                    continue;
                }
                Optional<Category> category = categories.stream().filter(c -> c.id().equals(categoryId)).findFirst();
                if (category.isEmpty()) {
                    continue; // catégorie supprimée : déjà signalé par disabledOrDeletedReferences
                }
                diagnostics.add(new RuleDiagnostic(
                        "La règle « " + rule.name() + " » demande la catégorie « " + category.get().name()
                                + " » mais ne l'utilise ni dans son chemin ni dans son nom de fichier.",
                        List.of(rule.id()), List.of(), List.of(category.get().id()), false));
            }
        }
        return diagnostics;
    }

    /** Un diagnostic par catégorie concernée (pas par règle), pour éviter le bruit d'un même constat répété. */
    private static List<RuleDiagnostic> categoriesWithoutActiveTag(List<Rule> activeRules, List<Type> types,
                                                                     List<Category> categories, List<Tag> tags) {
        Map<String, List<String>> ruleIdsByCategoryId = new LinkedHashMap<>();
        for (Rule rule : activeRules) {
            for (String categoryId : RequestedCategories.effectiveFor(rule, types)) {
                ruleIdsByCategoryId.computeIfAbsent(categoryId, id -> new ArrayList<>()).add(rule.id());
            }
        }
        List<RuleDiagnostic> diagnostics = new ArrayList<>();
        ruleIdsByCategoryId.forEach((categoryId, ruleIds) -> {
            Optional<Category> category = categories.stream().filter(c -> c.id().equals(categoryId)).findFirst();
            if (category.isEmpty()) {
                return; // catégorie supprimée : déjà signalé par disabledOrDeletedReferences
            }
            boolean hasActiveTag = tags.stream().anyMatch(tag -> tag.categoryId().equals(categoryId) && tag.active());
            if (!hasActiveTag) {
                diagnostics.add(new RuleDiagnostic(
                        "La catégorie « " + category.get().name() + " » n'a aucun tag actif : la condition ne "
                                + "pourra jamais se résoudre automatiquement, toujours une saisie manuelle en review.",
                        List.copyOf(ruleIds), List.of(), List.of(category.get().id()), true));
            }
        });
        return diagnostics;
    }

    /** Atteignable seulement via un fichier de définitions modifié à la main (le formulaire l'interdit). */
    private static List<RuleDiagnostic> rulesWithoutAnyType(List<Rule> activeRules) {
        return activeRules.stream()
                .filter(rule -> rule.typeIds().isEmpty())
                .map(rule -> new RuleDiagnostic(
                        "La règle « " + rule.name() + " » n'a aucun type associé : elle ne pourra jamais "
                                + "s'appliquer à un document.",
                        List.of(rule.id()), List.of(), List.of(), true))
                .toList();
    }
}
