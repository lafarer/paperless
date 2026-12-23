package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.naming.Slugifier;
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

    public YamlDefinitionsStore(Path definitionsDir) throws IOException {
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
                                       boolean active) throws IOException {
        List<TypeRecord> types = new ArrayList<>(typesStore.current());
        TypeRecord saved;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (types.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateTypeIdException(newId);
            }
            saved = new TypeRecord(newId, name, description, keywords, mode, requestedCategoryIds, fileNameTemplate,
                    active);
            types.add(saved);
        } else {
            int index = indexOf(types, id, TypeRecord::id, TypeNotFoundException::new);
            saved = new TypeRecord(id, name, description, keywords, mode, requestedCategoryIds, fileNameTemplate,
                    active);
            types.set(index, saved);
        }
        typesStore.write(types);
        return saved.toType();
    }

    @Override
    public synchronized Rule saveRule(String id, String name, String description, List<String> typeIds,
                                       List<String> additionalCategoryIds, String path, String fileNameTemplate,
                                       String preferredDateLabel, boolean active) throws IOException {
        List<Rule> rules = new ArrayList<>(rulesStore.current());
        Rule saved;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (rules.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateRuleIdException(newId);
            }
            saved = new Rule(newId, name, description, typeIds, additionalCategoryIds, path, fileNameTemplate,
                    preferredDateLabel, active);
            rules.add(saved);
        } else {
            int index = indexOf(rules, id, Rule::id, RuleNotFoundException::new);
            saved = new Rule(id, name, description, typeIds, additionalCategoryIds, path, fileNameTemplate,
                    preferredDateLabel, active);
            rules.set(index, saved);
        }
        rulesStore.write(rules);
        return saved;
    }

    @Override
    public synchronized Category saveCategory(String id, String name, String description, String color,
                                               boolean active) throws IOException {
        List<Category> categories = new ArrayList<>(categoriesStore.current());
        Category saved;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (categories.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateCategoryIdException(newId);
            }
            saved = new Category(newId, name, description, color, active);
            categories.add(saved);
        } else {
            int index = indexOf(categories, id, Category::id, CategoryNotFoundException::new);
            saved = new Category(id, name, description, color, active);
            categories.set(index, saved);
        }
        categoriesStore.write(categories);
        return saved;
    }

    @Override
    public synchronized Tag saveTag(String id, String name, String description, String categoryId,
                                     List<String> searchValues, MatchMode mode, boolean active) throws IOException {
        List<TagRecord> tags = new ArrayList<>(tagsStore.current());
        TagRecord saved;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (tags.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateTagIdException(newId);
            }
            saved = new TagRecord(newId, name, description, categoryId, searchValues, mode, active);
            tags.add(saved);
        } else {
            int index = indexOf(tags, id, TagRecord::id, TagNotFoundException::new);
            saved = new TagRecord(id, name, description, categoryId, searchValues, mode, active);
            tags.set(index, saved);
        }
        tagsStore.write(tags);
        return saved.toTag();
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
}
