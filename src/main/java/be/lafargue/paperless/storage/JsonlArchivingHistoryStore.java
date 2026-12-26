package be.lafargue.paperless.storage;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Journal d'évènements, pas un fichier réécrit par entrée (architecture D11 : {@code
 * historique.jsonl} n'est jamais compacté ni réécrit). Une validation ajoute une ligne ; une
 * annulation en ajoute une nouvelle pour le même id plutôt que de modifier la ligne d'origine. La
 * lecture ne garde que la dernière ligne par id.
 */
public class JsonlArchivingHistoryStore implements ArchivingHistoryStore {

    private final Path file;
    private final Map<String, ArchivingEntry> cache = new LinkedHashMap<>();

    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    public JsonlArchivingHistoryStore(Path file) throws IOException {
        this.file = file;
        Files.createDirectories(file.getParent());
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.isBlank()) {
                    continue;
                }
                ArchivingEntry entry = mapper.readValue(line, ArchivingEntry.class);
                cache.put(entry.id(), entry);
            }
        }
    }

    @Override
    public synchronized void record(ArchivingEntry entry) {
        cache.put(entry.id(), entry);
        append(entry);
    }

    @Override
    public synchronized void markCancelled(String id) {
        ArchivingEntry existing = cache.get(id);
        if (existing == null || existing.cancelled()) {
            return;
        }
        ArchivingEntry cancelled = existing.withCancelled();
        cache.put(id, cancelled);
        append(cancelled);
    }

    @Override
    public synchronized Optional<ArchivingEntry> find(String id) {
        return Optional.ofNullable(cache.get(id));
    }

    @Override
    public synchronized List<ArchivingEntry> findAll() {
        List<ArchivingEntry> all = new ArrayList<>(cache.values());
        Collections.reverse(all);
        return all;
    }

    private void append(ArchivingEntry entry) {
        try {
            String line = mapper.writeValueAsString(entry) + System.lineSeparator();
            Files.writeString(file, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
