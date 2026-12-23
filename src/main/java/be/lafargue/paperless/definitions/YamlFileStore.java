package be.lafargue.paperless.definitions;

import tools.jackson.core.JacksonException;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Optional;

/**
 * Chargement/écriture d'un fichier de définitions YAML (analyse §9.3) : rechargement si la date de
 * modification a changé (fichier modifié à la main), dernière version valide conservée en mémoire
 * si le fichier devient invalide, écriture atomique précédée d'une copie {@code .bak}. Un seul
 * fichier, une seule sorte de définition par instance — {@link YamlDefinitionsStore} en compose
 * une par sorte.
 */
final class YamlFileStore<T> {

    private final Path file;
    private final YAMLMapper mapper;
    private final Class<T[]> arrayType;
    private final String tempPrefix;

    private volatile List<T> cached = List.of();
    private volatile FileTime lastLoadedMtime;
    private volatile String lastReloadError;

    YamlFileStore(Path file, YAMLMapper mapper, Class<T[]> arrayType, String tempPrefix) throws IOException {
        this.file = file;
        this.mapper = mapper;
        this.arrayType = arrayType;
        this.tempPrefix = tempPrefix;
        Files.createDirectories(file.getParent());
        reloadIfChanged();
    }

    synchronized List<T> current() {
        reloadIfChanged();
        return cached;
    }

    Optional<String> lastReloadError() {
        return Optional.ofNullable(lastReloadError);
    }

    synchronized void write(List<T> items) throws IOException {
        if (Files.exists(file)) {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        }
        Path temp = Files.createTempFile(file.getParent(), tempPrefix, ".tmp");
        try {
            mapper.writeValue(temp.toFile(), items);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
        cached = items;
        lastLoadedMtime = Files.getLastModifiedTime(file);
        lastReloadError = null;
    }

    private void reloadIfChanged() {
        if (!Files.exists(file)) {
            cached = List.of();
            lastLoadedMtime = null;
            return;
        }
        try {
            FileTime mtime = Files.getLastModifiedTime(file);
            if (mtime.equals(lastLoadedMtime)) {
                return;
            }
            T[] records = mapper.readValue(file.toFile(), arrayType);
            cached = List.of(records);
            lastLoadedMtime = mtime;
            lastReloadError = null;
        } catch (IOException | JacksonException e) {
            lastReloadError = e.getMessage();
        }
    }
}
