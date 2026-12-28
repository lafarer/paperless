package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.naming.Slugifier;
import be.lafargue.paperless.core.validation.StaticValidator;
import be.lafargue.paperless.core.validation.ValidationError;
import be.lafargue.paperless.storage.UsageStore;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Stockage YAML des définitions (analyse §9.3), un fichier par sorte : un champ obligatoire absent
 * fait échouer le rechargement de ce fichier (pas de tolérance comme {@code JsonAnalysisStore},
 * propre aux analyses), la dernière version valide reste en service et l'erreur est exposée via
 * {@link #lastReloadErrors()}.
 */
public class YamlDefinitionsStore implements DefinitionsStore {

    private final YamlFileStore<TypeRecord> typesStore;
    private final YamlFileStore<Category> categoriesStore;
    private final YamlFileStore<TagRecord> tagsStore;
    private final YamlFileStore<Rule> rulesStore;
    private final UsageStore usageStore;

    public YamlDefinitionsStore(Path definitionsDir, UsageStore usageStore) throws IOException {
        this.usageStore = usageStore;
        YAMLMapper mapper = YAMLMapper.builder()
                .disable(YAMLWriteFeature.MINIMIZE_QUOTES)
                .build();
        this.typesStore = new YamlFileStore<>(definitionsDir.resolve("types.yaml"), mapper, TypeRecord[].class, "types");
        this.categoriesStore = new YamlFileStore<>(definitionsDir.resolve("categories.yaml"), mapper,
                Category[].class, "categories");
        this.tagsStore = new YamlFileStore<>(definitionsDir.resolve("tags.yaml"), mapper, TagRecord[].class, "tags");
        this.rulesStore = new YamlFileStore<>(definitionsDir.resolve("rules.yaml"), mapper, Rule[].class, "rules");
    }

    @Override
    public Definitions current() {
        List<Type> types = typesStore.current().stream().map(TypeRecord::toType).toList();
        List<Tag> tags = tagsStore.current().stream().map(TagRecord::toTag).toList();
        return new Definitions(types, categoriesStore.current(), tags, rulesStore.current());
    }

    @Override
    public Map<String, String> lastReloadErrors() {
        Map<String, String> errors = new LinkedHashMap<>();
        typesStore.lastReloadError().ifPresent(error -> errors.put("types.yaml", error));
        categoriesStore.lastReloadError().ifPresent(error -> errors.put("categories.yaml", error));
        tagsStore.lastReloadError().ifPresent(error -> errors.put("tags.yaml", error));
        rulesStore.lastReloadError().ifPresent(error -> errors.put("rules.yaml", error));
        return errors;
    }

    @Override
    public synchronized Type saveType(String id, String name, String description, List<String> keywords,
                                       MatchMode mode, List<String> requestedCategoryIds, String fileNameTemplate,
                                       List<String> preferredDateLabels, boolean active) throws IOException {
        List<TypeRecord> types = new ArrayList<>(typesStore.current());
        List<Rule> rules = new ArrayList<>(rulesStore.current());
        boolean rulesChanged = false;
        TypeRecord saved;
        String previousId = null;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (types.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateTypeIdException(newId);
            }
            saved = new TypeRecord(newId, name, description, keywords, mode, requestedCategoryIds, fileNameTemplate,
                    preferredDateLabels, active);
            types.add(saved);
        } else {
            int index = indexOf(types, id, TypeRecord::id, TypeNotFoundException::new);
            String newId = freeId(Slugifier.slugify(name), types, TypeRecord::id, id);
            saved = new TypeRecord(newId, name, description, keywords, mode, requestedCategoryIds, fileNameTemplate,
                    preferredDateLabels, active);
            types.set(index, saved);
            if (!newId.equals(id)) {
                // Recalcul d'id au renommage (§3.1 de l'analyse) : répercuté sur les règles qui
                // citent ce type par id. `Rule.path`/`fileNameTemplate` ne sont jamais touchés ici
                // (les tokens `{nom-catégorie}` y sont appariés par nom slugifié courant, pas par
                // id — tranche 12, mécanisme distinct et inchangé).
                previousId = id;
                for (int i = 0; i < rules.size(); i++) {
                    Rule rule = rules.get(i);
                    if (rule.typeIds().contains(previousId)) {
                        rules.set(i, new Rule(rule.id(), rule.name(), rule.description(),
                                replaceId(rule.typeIds(), previousId, newId), rule.additionalCategoryIds(),
                                rule.path(), rule.fileNameTemplate(), rule.preferredDateLabels(), rule.active()));
                        rulesChanged = true;
                    }
                }
            }
        }
        validateOrThrow(StaticValidator.validate(saved.toType(), current()));
        typesStore.write(types);
        if (rulesChanged) {
            rulesStore.write(rules);
        }
        if (id == null || id.isBlank()) {
            usageStore.recordCreated(saved.id());
        } else if (previousId != null) {
            usageStore.rename(previousId, saved.id());
        }
        return saved.toType();
    }

    @Override
    public synchronized void deleteType(String id) throws IOException {
        List<TypeRecord> types = new ArrayList<>(typesStore.current());
        int index = indexOf(types, id, TypeRecord::id, TypeNotFoundException::new);
        types.remove(index);
        typesStore.write(types);
        usageStore.delete(id);
    }

    @Override
    public synchronized Rule saveRule(String id, String name, String description, List<String> typeIds,
                                       List<String> additionalCategoryIds, String path, String fileNameTemplate,
                                       List<String> preferredDateLabels, boolean active) throws IOException {
        List<Rule> rules = new ArrayList<>(rulesStore.current());
        Rule saved;
        String previousId = null;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (rules.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateRuleIdException(newId);
            }
            saved = new Rule(newId, name, description, typeIds, additionalCategoryIds, path, fileNameTemplate,
                    preferredDateLabels, active);
            rules.add(saved);
        } else {
            int index = indexOf(rules, id, Rule::id, RuleNotFoundException::new);
            // Aucune autre définition ne référence une règle par id (§3.4) : recalcul simple,
            // pas de cascade à répercuter ailleurs.
            String newId = freeId(Slugifier.slugify(name), rules, Rule::id, id);
            saved = new Rule(newId, name, description, typeIds, additionalCategoryIds, path, fileNameTemplate,
                    preferredDateLabels, active);
            rules.set(index, saved);
            if (!newId.equals(id)) {
                previousId = id;
            }
        }
        validateOrThrow(StaticValidator.validate(saved, current()));
        rulesStore.write(rules);
        if (id == null || id.isBlank()) {
            usageStore.recordCreated(saved.id());
        } else if (previousId != null) {
            usageStore.rename(previousId, saved.id());
        }
        return saved;
    }

    @Override
    public synchronized void deleteRule(String id) throws IOException {
        List<Rule> rules = new ArrayList<>(rulesStore.current());
        int index = indexOf(rules, id, Rule::id, RuleNotFoundException::new);
        rules.remove(index);
        rulesStore.write(rules);
        usageStore.delete(id);
    }

    @Override
    public synchronized Category saveCategory(String id, String name, String description, String color,
                                               boolean active) throws IOException {
        List<Category> categories = new ArrayList<>(categoriesStore.current());
        List<TagRecord> tags = new ArrayList<>(tagsStore.current());
        List<TypeRecord> types = new ArrayList<>(typesStore.current());
        List<Rule> rules = new ArrayList<>(rulesStore.current());
        boolean tagsChanged = false;
        boolean typesChanged = false;
        boolean rulesChanged = false;
        Category saved;
        String previousId = null;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (categories.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateCategoryIdException(newId);
            }
            saved = new Category(newId, name, description, color, active);
            categories.add(saved);
        } else {
            int index = indexOf(categories, id, Category::id, CategoryNotFoundException::new);
            String newId = freeId(Slugifier.slugify(name), categories, Category::id, id);
            saved = new Category(newId, name, description, color, active);
            categories.set(index, saved);
            if (!newId.equals(id)) {
                // Recalcul d'id au renommage (§3.2) : répercuté partout où cette catégorie est
                // référencée par id — jamais dans le texte des modèles de chemin/nom (tokens
                // `{nom-catégorie}`, appariés par nom slugifié courant, tranche 12, inchangé : un
                // renommage peut donc toujours en orpheliner un, signalé par l'écran de cohérence).
                previousId = id;
                for (int i = 0; i < tags.size(); i++) {
                    TagRecord tag = tags.get(i);
                    if (tag.categoryId().equals(previousId)) {
                        tags.set(i, new TagRecord(tag.id(), tag.name(), tag.description(), newId,
                                tag.searchValues(), tag.mode(), tag.active()));
                        tagsChanged = true;
                    }
                }
                for (int i = 0; i < types.size(); i++) {
                    TypeRecord type = types.get(i);
                    if (type.requestedCategoryIds().contains(previousId)) {
                        types.set(i, new TypeRecord(type.id(), type.name(), type.description(), type.keywords(),
                                type.mode(), replaceId(type.requestedCategoryIds(), previousId, newId),
                                type.fileNameTemplate(), type.preferredDateLabels(), type.active()));
                        typesChanged = true;
                    }
                }
                for (int i = 0; i < rules.size(); i++) {
                    Rule rule = rules.get(i);
                    if (rule.additionalCategoryIds().contains(previousId)) {
                        rules.set(i, new Rule(rule.id(), rule.name(), rule.description(), rule.typeIds(),
                                replaceId(rule.additionalCategoryIds(), previousId, newId), rule.path(),
                                rule.fileNameTemplate(), rule.preferredDateLabels(), rule.active()));
                        rulesChanged = true;
                    }
                }
            }
        }
        categoriesStore.write(categories);
        if (tagsChanged) {
            tagsStore.write(tags);
        }
        if (typesChanged) {
            typesStore.write(types);
        }
        if (rulesChanged) {
            rulesStore.write(rules);
        }
        if (id == null || id.isBlank()) {
            usageStore.recordCreated(saved.id());
        } else if (previousId != null) {
            usageStore.rename(previousId, saved.id());
        }
        return saved;
    }

    @Override
    public synchronized void deleteCategory(String id) throws IOException {
        List<Category> categories = new ArrayList<>(categoriesStore.current());
        int index = indexOf(categories, id, Category::id, CategoryNotFoundException::new);
        categories.remove(index);
        categoriesStore.write(categories);
        usageStore.delete(id);
    }

    @Override
    public synchronized Tag saveTag(String id, String name, String description, String categoryId,
                                     List<String> searchValues, MatchMode mode, boolean active) throws IOException {
        List<TagRecord> tags = new ArrayList<>(tagsStore.current());
        TagRecord saved;
        String previousId = null;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (tags.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateTagIdException(newId);
            }
            saved = new TagRecord(newId, name, description, categoryId, searchValues, mode, active);
            tags.add(saved);
        } else {
            int index = indexOf(tags, id, TagRecord::id, TagNotFoundException::new);
            // Aucune autre définition ne référence un tag par id (§3.3) : recalcul simple, pas de
            // cascade à répercuter ailleurs.
            String newId = freeId(Slugifier.slugify(name), tags, TagRecord::id, id);
            saved = new TagRecord(newId, name, description, categoryId, searchValues, mode, active);
            tags.set(index, saved);
            if (!newId.equals(id)) {
                previousId = id;
            }
        }
        tagsStore.write(tags);
        if (id == null || id.isBlank()) {
            usageStore.recordCreated(saved.id());
        } else if (previousId != null) {
            usageStore.rename(previousId, saved.id());
        }
        return saved.toTag();
    }

    @Override
    public synchronized void deleteTag(String id) throws IOException {
        List<TagRecord> tags = new ArrayList<>(tagsStore.current());
        int index = indexOf(tags, id, TagRecord::id, TagNotFoundException::new);
        tags.remove(index);
        tagsStore.write(tags);
        usageStore.delete(id);
    }

    @Override
    public synchronized void replaceAll(List<Type> types, List<Category> categories, List<Tag> tags,
                                         List<Rule> rules) throws IOException {
        Definitions candidate = new Definitions(types, categories, tags, rules);
        List<ValidationError> errors = new ArrayList<>();
        for (Type type : types) {
            errors.addAll(StaticValidator.validate(type, candidate));
        }
        for (Rule rule : rules) {
            errors.addAll(StaticValidator.validate(rule, candidate));
        }
        validateOrThrow(errors);
        typesStore.write(types.stream().map(TypeRecord::from).toList());
        categoriesStore.write(categories);
        tagsStore.write(tags.stream().map(TagRecord::from).toList());
        rulesStore.write(rules);
    }

    private static void validateOrThrow(List<ValidationError> errors) {
        if (!errors.isEmpty()) {
            throw new InvalidDefinitionException(errors);
        }
    }

    private static <T> int indexOf(List<T> items, String id, Function<T, String> idOf,
                                    Function<String, RuntimeException> notFound) {
        for (int i = 0; i < items.size(); i++) {
            if (idOf.apply(items.get(i)).equals(id)) {
                return i;
            }
        }
        throw notFound.apply(id);
    }

    /**
     * {@code candidateId} s'il est libre parmi {@code items} (en ignorant {@code excludeId}, la
     * définition en cours de renommage elle-même), sinon suffixé {@code -2}, {@code -3}... — même
     * convention que pour un nom de fichier archivé.
     */
    private static <T> String freeId(String candidateId, List<T> items, Function<T, String> idOf,
                                      String excludeId) {
        if (items.stream().noneMatch(item -> !idOf.apply(item).equals(excludeId) && idOf.apply(item).equals(candidateId))) {
            return candidateId;
        }
        int suffix = 2;
        while (true) {
            String candidate = candidateId + "-" + suffix;
            boolean taken = items.stream()
                    .anyMatch(item -> !idOf.apply(item).equals(excludeId) && idOf.apply(item).equals(candidate));
            if (!taken) {
                return candidate;
            }
            suffix++;
        }
    }

    /** Remplace {@code oldId} par {@code newId} dans {@code ids}, s'il y figure. */
    private static List<String> replaceId(List<String> ids, String oldId, String newId) {
        return ids.stream().map(existing -> existing.equals(oldId) ? newId : existing).toList();
    }
}
