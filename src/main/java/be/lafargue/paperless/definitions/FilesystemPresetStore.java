package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.naming.Slugifier;
import be.lafargue.paperless.core.validation.StaticValidator;
import be.lafargue.paperless.core.validation.ValidationError;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.core.JacksonException;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Presets personnels sous {@code PAPERLESS_DATA/presets/<id>/} (mêmes formats YAML que
 * {@code definitions/}, pas de nouveau format) ; presets intégrés lus en lecture seule depuis le
 * classpath ({@code presets/<id>/...}), listés via {@link PathMatchingResourcePatternResolver}
 * (motif {@code classpath*:presets/*&#47;manifest.yaml}) — aucun index à maintenir à jour, un
 * dossier déposé sous {@code src/main/resources/presets/} est détecté au prochain démarrage.
 */
public class FilesystemPresetStore implements PresetStore {

    private static final String CLASSPATH_PATTERN = "classpath*:presets/*/manifest.yaml";

    private final Path presetsDir;
    private final YAMLMapper mapper;

    public FilesystemPresetStore(Path presetsDir) throws IOException {
        this.presetsDir = presetsDir;
        Files.createDirectories(presetsDir);
        this.mapper = YAMLMapper.builder().disable(YAMLWriteFeature.MINIMIZE_QUOTES).build();
    }

    @Override
    public List<PresetSummary> list() {
        try {
            List<PresetSummary> builtIn = new ArrayList<>(listBuiltIn());
            List<PresetSummary> personal = new ArrayList<>(listPersonal());
            builtIn.sort(Comparator.comparing(PresetSummary::name));
            personal.sort(Comparator.comparing(PresetSummary::name));
            List<PresetSummary> all = new ArrayList<>(builtIn);
            all.addAll(personal);
            return all;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public PresetContent read(String id) throws IOException {
        if (isBuiltIn(id)) {
            return readContent(filename -> {
                ClassPathResource resource = new ClassPathResource("presets/" + id + "/" + filename);
                return resource.exists() ? resource.getInputStream() : null;
            });
        }
        Path dir = presetsDir.resolve(id);
        if (!Files.isDirectory(dir)) {
            throw new PresetNotFoundException(id);
        }
        return readContent(filename -> {
            Path file = dir.resolve(filename);
            return Files.exists(file) ? Files.newInputStream(file) : null;
        });
    }

    @Override
    public synchronized PresetSummary save(String name, String description, PresetContent content) throws IOException {
        requireUniqueName(name, null);
        String id = UUID.randomUUID().toString();
        Path dir = presetsDir.resolve(id);
        Files.createDirectories(dir);
        LocalDate now = LocalDate.now();
        mapper.writeValue(dir.resolve("manifest.yaml").toFile(), new PresetManifestFile(name, description, now, now));
        mapper.writeValue(dir.resolve("types.yaml").toFile(),
                content.types().stream().map(TypeRecord::from).toList());
        mapper.writeValue(dir.resolve("categories.yaml").toFile(), content.categories());
        mapper.writeValue(dir.resolve("tags.yaml").toFile(),
                content.tags().stream().map(TagRecord::from).toList());
        mapper.writeValue(dir.resolve("rules.yaml").toFile(), content.rules());
        return new PresetSummary(id, name, description, false, now, now);
    }

    @Override
    public synchronized PresetSummary rename(String id, String name, String description) throws IOException {
        PresetManifestFile manifest = personalManifest(id);
        requireUniqueName(name, id);
        LocalDate updatedAt = LocalDate.now();
        Path manifestFile = presetsDir.resolve(id).resolve("manifest.yaml");
        mapper.writeValue(manifestFile.toFile(), new PresetManifestFile(name, description, manifest.createdAt(), updatedAt));
        return new PresetSummary(id, name, description, false, manifest.createdAt(), updatedAt);
    }

    @Override
    public synchronized PresetSummary overwrite(String id, PresetContent content) throws IOException {
        PresetManifestFile manifest = personalManifest(id);
        Path dir = presetsDir.resolve(id);
        LocalDate updatedAt = LocalDate.now();
        mapper.writeValue(dir.resolve("manifest.yaml").toFile(),
                new PresetManifestFile(manifest.name(), manifest.description(), manifest.createdAt(), updatedAt));
        mapper.writeValue(dir.resolve("types.yaml").toFile(),
                content.types().stream().map(TypeRecord::from).toList());
        mapper.writeValue(dir.resolve("categories.yaml").toFile(), content.categories());
        mapper.writeValue(dir.resolve("tags.yaml").toFile(),
                content.tags().stream().map(TagRecord::from).toList());
        mapper.writeValue(dir.resolve("rules.yaml").toFile(), content.rules());
        return new PresetSummary(id, manifest.name(), manifest.description(), false, manifest.createdAt(), updatedAt);
    }

    /** Lit le manifeste d'un preset personnel existant. Erreur si intégré ou introuvable. */
    private PresetManifestFile personalManifest(String id) throws IOException {
        if (isBuiltIn(id)) {
            throw new BuiltInPresetException(id);
        }
        Path manifestFile = presetsDir.resolve(id).resolve("manifest.yaml");
        if (!Files.exists(manifestFile)) {
            throw new PresetNotFoundException(id);
        }
        return mapper.readValue(manifestFile.toFile(), PresetManifestFile.class);
    }

    /**
     * Le nom sert à l'export et à l'identification à l'écran (intégrés et personnels confondus) :
     * doit être unique, comparé normalisé (slugifié) pour éviter deux noms qui ne diffèrent que par
     * la casse ou les accents. {@code excludedId} exclut le preset lui-même lors d'un renommage.
     */
    private void requireUniqueName(String name, String excludedId) {
        String normalized = Slugifier.slugify(name);
        boolean taken = list().stream()
                .filter(preset -> !preset.id().equals(excludedId))
                .anyMatch(preset -> Slugifier.slugify(preset.name()).equals(normalized));
        if (taken) {
            throw new DuplicatePresetNameException(name);
        }
    }

    @Override
    public synchronized void delete(String id) throws IOException {
        if (isBuiltIn(id)) {
            throw new BuiltInPresetException(id);
        }
        Path dir = presetsDir.resolve(id);
        if (!Files.isDirectory(dir)) {
            throw new PresetNotFoundException(id);
        }
        try (var paths = Files.walk(dir)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    @Override
    public byte[] exportZip(String id) throws IOException {
        PresetSummary summary = list().stream().filter(preset -> preset.id().equals(id)).findFirst()
                .orElseThrow(() -> new PresetNotFoundException(id));
        PresetContent content = read(id);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            putEntry(zip, "manifest.yaml",
                    mapper.writeValueAsBytes(new PresetManifestFile(summary.name(), summary.description())));
            putEntry(zip, "types.yaml",
                    mapper.writeValueAsBytes(content.types().stream().map(TypeRecord::from).toList()));
            putEntry(zip, "categories.yaml", mapper.writeValueAsBytes(content.categories()));
            putEntry(zip, "tags.yaml", mapper.writeValueAsBytes(content.tags().stream().map(TagRecord::from).toList()));
            putEntry(zip, "rules.yaml", mapper.writeValueAsBytes(content.rules()));
        }
        return buffer.toByteArray();
    }

    @Override
    public synchronized PresetSummary importZip(InputStream zip) throws IOException {
        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(zip)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entries.put(entry.getName(), zis.readAllBytes());
            }
        }
        byte[] manifestBytes = entries.get("manifest.yaml");
        if (manifestBytes == null) {
            throw new InvalidPresetArchiveException("manifest.yaml absent de l'archive");
        }
        try {
            PresetManifestFile manifest = mapper.readValue(manifestBytes, PresetManifestFile.class);
            List<Type> types = readRecords(entries.get("types.yaml"), TypeRecord[].class).stream()
                    .map(TypeRecord::toType).toList();
            List<Category> categories = readRecords(entries.get("categories.yaml"), Category[].class);
            List<Tag> tags = readRecords(entries.get("tags.yaml"), TagRecord[].class).stream()
                    .map(TagRecord::toTag).toList();
            List<Rule> rules = readRecords(entries.get("rules.yaml"), Rule[].class);

            Definitions candidate = new Definitions(types, categories, tags, rules);
            List<ValidationError> errors = new ArrayList<>();
            for (Type type : types) {
                errors.addAll(StaticValidator.validate(type, candidate));
            }
            for (Rule rule : rules) {
                errors.addAll(StaticValidator.validate(rule, candidate));
            }
            if (!errors.isEmpty()) {
                throw new InvalidDefinitionException(errors);
            }
            return save(manifest.name(), manifest.description(), new PresetContent(types, categories, tags, rules));
        } catch (JacksonException e) {
            throw new InvalidPresetArchiveException("Contenu YAML illisible dans l'archive", e);
        }
    }

    private boolean isBuiltIn(String id) {
        return new ClassPathResource("presets/" + id + "/manifest.yaml").exists();
    }

    private List<PresetSummary> listBuiltIn() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        List<PresetSummary> result = new ArrayList<>();
        for (Resource resource : resolver.getResources(CLASSPATH_PATTERN)) {
            String id = builtInIdOf(resource);
            PresetManifestFile manifest = mapper.readValue(resource.getInputStream(), PresetManifestFile.class);
            result.add(new PresetSummary(id, manifest.name(), manifest.description(), true));
        }
        return result;
    }

    private static String builtInIdOf(Resource resource) throws IOException {
        String path = resource.getURL().toString();
        String[] parts = path.split("/");
        return parts[parts.length - 2];
    }

    private List<PresetSummary> listPersonal() throws IOException {
        if (!Files.isDirectory(presetsDir)) {
            return List.of();
        }
        List<PresetSummary> result = new ArrayList<>();
        try (var dirs = Files.list(presetsDir)) {
            for (Path dir : dirs.filter(Files::isDirectory).toList()) {
                Path manifestFile = dir.resolve("manifest.yaml");
                if (!Files.exists(manifestFile)) {
                    continue;
                }
                PresetManifestFile manifest = mapper.readValue(manifestFile.toFile(), PresetManifestFile.class);
                result.add(new PresetSummary(dir.getFileName().toString(), manifest.name(), manifest.description(),
                        false, manifest.createdAt(), manifest.updatedAt()));
            }
        }
        return result;
    }

    private interface EntryOpener {
        InputStream open(String filename) throws IOException;
    }

    private PresetContent readContent(EntryOpener opener) throws IOException {
        List<Type> types = readRecords(opener.open("types.yaml"), TypeRecord[].class).stream()
                .map(TypeRecord::toType).toList();
        List<Category> categories = readRecords(opener.open("categories.yaml"), Category[].class);
        List<Tag> tags = readRecords(opener.open("tags.yaml"), TagRecord[].class).stream()
                .map(TagRecord::toTag).toList();
        List<Rule> rules = readRecords(opener.open("rules.yaml"), Rule[].class);
        return new PresetContent(types, categories, tags, rules);
    }

    private <T> List<T> readRecords(InputStream in, Class<T[]> arrayType) throws IOException {
        if (in == null) {
            return List.of();
        }
        try (in) {
            return List.of(mapper.readValue(in, arrayType));
        }
    }

    private <T> List<T> readRecords(byte[] bytes, Class<T[]> arrayType) throws IOException {
        return bytes == null ? List.of() : readRecords(new ByteArrayInputStream(bytes), arrayType);
    }

    private static void putEntry(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }
}
