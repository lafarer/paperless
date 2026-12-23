package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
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
    private final YamlFileStore<Rule> rulesStore;

    public YamlDefinitionsStore(Path definitionsDir) throws IOException {
        YAMLMapper mapper = YAMLMapper.builder()
                .disable(YAMLWriteFeature.MINIMIZE_QUOTES)
                .build();
        this.typesStore = new YamlFileStore<>(definitionsDir.resolve("types.yaml"), mapper, TypeRecord[].class, "types");
        this.rulesStore = new YamlFileStore<>(definitionsDir.resolve("rules.yaml"), mapper, Rule[].class, "rules");
    }

    @Override
    public Definitions current() {
        List<Type> types = typesStore.current().stream().map(TypeRecord::toType).toList();
        return new Definitions(types, rulesStore.current());
    }

    @Override
    public Map<String, String> lastReloadErrors() {
        Map<String, String> errors = new LinkedHashMap<>();
        typesStore.lastReloadError().ifPresent(error -> errors.put("types.yaml", error));
        rulesStore.lastReloadError().ifPresent(error -> errors.put("rules.yaml", error));
        return errors;
    }

    @Override
    public synchronized Type saveType(String id, String name, String description, List<String> keywords,
                                       MatchMode mode, boolean active) throws IOException {
        List<TypeRecord> types = new ArrayList<>(typesStore.current());
        TypeRecord saved;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (types.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateTypeIdException(newId);
            }
            saved = new TypeRecord(newId, name, description, keywords, mode, active);
            types.add(saved);
        } else {
            int index = indexOf(types, id, TypeRecord::id, TypeNotFoundException::new);
            saved = new TypeRecord(id, name, description, keywords, mode, active);
            types.set(index, saved);
        }
        typesStore.write(types);
        return saved.toType();
    }

    @Override
    public synchronized Rule saveRule(String id, String name, String description, List<String> typeIds, String path,
                                       String fileNameTemplate, String preferredDateLabel, boolean active)
            throws IOException {
        List<Rule> rules = new ArrayList<>(rulesStore.current());
        Rule saved;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (rules.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateRuleIdException(newId);
            }
            saved = new Rule(newId, name, description, typeIds, path, fileNameTemplate, preferredDateLabel, active);
            rules.add(saved);
        } else {
            int index = indexOf(rules, id, Rule::id, RuleNotFoundException::new);
            saved = new Rule(id, name, description, typeIds, path, fileNameTemplate, preferredDateLabel, active);
            rules.set(index, saved);
        }
        rulesStore.write(rules);
        return saved;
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
