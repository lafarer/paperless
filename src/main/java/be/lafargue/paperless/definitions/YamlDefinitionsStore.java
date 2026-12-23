package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.naming.Slugifier;
import tools.jackson.core.JacksonException;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stockage YAML des types (analyse §9.3) : un champ obligatoire absent fait échouer le
 * rechargement (pas de tolérance comme {@code JsonAnalysisStore}, propre aux analyses), la
 * dernière version valide reste en service et l'erreur est exposée via {@link #lastReloadError()}.
 */
public class YamlDefinitionsStore implements DefinitionsStore {

    private final Path file;
    private final YAMLMapper mapper = YAMLMapper.builder()
            .disable(YAMLWriteFeature.MINIMIZE_QUOTES)
            .build();

    private volatile Definitions cached = new Definitions(List.of());
    private volatile FileTime lastLoadedMtime;
    private volatile String lastReloadError;

    public YamlDefinitionsStore(Path file) throws IOException {
        this.file = file;
        Files.createDirectories(file.getParent());
        reloadIfChanged();
    }

    @Override
    public synchronized Definitions current() {
        reloadIfChanged();
        return cached;
    }

    @Override
    public Optional<String> lastReloadError() {
        return Optional.ofNullable(lastReloadError);
    }

    @Override
    public synchronized Type save(String id, String name, String description, List<String> keywords, MatchMode mode,
                                   boolean active) throws IOException {
        reloadIfChanged();
        List<Type> types = new ArrayList<>(cached.types());
        KeywordMatch keywordMatch = new KeywordMatch(keywords, mode);
        Type saved;
        if (id == null || id.isBlank()) {
            String newId = Slugifier.slugify(name);
            if (types.stream().anyMatch(existing -> existing.id().equals(newId))) {
                throw new DuplicateTypeIdException(newId);
            }
            saved = new Type(newId, name, description, keywordMatch, active);
            types.add(saved);
        } else {
            int index = indexOf(types, id);
            saved = new Type(id, name, description, keywordMatch, active);
            types.set(index, saved);
        }
        write(types);
        return saved;
    }

    private static int indexOf(List<Type> types, String id) {
        for (int i = 0; i < types.size(); i++) {
            if (types.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new TypeNotFoundException(id);
    }

    private void write(List<Type> types) throws IOException {
        if (Files.exists(file)) {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        }
        List<TypeRecord> records = types.stream().map(TypeRecord::from).toList();
        Path temp = Files.createTempFile(file.getParent(), "types", ".tmp");
        try {
            mapper.writeValue(temp.toFile(), records);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
        cached = new Definitions(types);
        lastLoadedMtime = Files.getLastModifiedTime(file);
        lastReloadError = null;
    }

    private void reloadIfChanged() {
        if (!Files.exists(file)) {
            cached = new Definitions(List.of());
            lastLoadedMtime = null;
            return;
        }
        try {
            FileTime mtime = Files.getLastModifiedTime(file);
            if (mtime.equals(lastLoadedMtime)) {
                return;
            }
            TypeRecord[] records = mapper.readValue(file.toFile(), TypeRecord[].class);
            cached = new Definitions(List.of(records).stream().map(TypeRecord::toType).toList());
            lastLoadedMtime = mtime;
            lastReloadError = null;
        } catch (IOException | JacksonException e) {
            lastReloadError = e.getMessage();
        }
    }
}
