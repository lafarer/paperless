package be.lafargue.paperless.storage;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class JsonUsageStore implements UsageStore {

    private final Path file;
    private final Map<String, UsageStats> cache = new ConcurrentHashMap<>();

    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    public JsonUsageStore(Path file) throws IOException {
        this.file = file;
        Files.createDirectories(file.getParent());
        if (Files.exists(file)) {
            UsageStats[] records = mapper.readValue(file.toFile(), UsageStats[].class);
            for (UsageStats record : records) {
                cache.put(record.definitionId(), record);
            }
        }
    }

    @Override
    public synchronized void recordCreated(String definitionId) {
        if (cache.containsKey(definitionId)) {
            return;
        }
        cache.put(definitionId, new UsageStats(definitionId, LocalDate.now(), null, 0));
        persist();
    }

    @Override
    public synchronized void recordUsed(String definitionId) {
        UsageStats existing = cache.get(definitionId);
        LocalDate createdAt = existing != null ? existing.createdAt() : LocalDate.now();
        int usageCount = existing != null ? existing.usageCount() : 0;
        cache.put(definitionId, new UsageStats(definitionId, createdAt, LocalDate.now(), usageCount + 1));
        persist();
    }

    @Override
    public synchronized void reset(String definitionId) {
        UsageStats existing = cache.get(definitionId);
        if (existing == null) {
            return;
        }
        cache.put(definitionId, new UsageStats(definitionId, existing.createdAt(), null, 0));
        persist();
    }

    @Override
    public synchronized void decrement(String definitionId) {
        UsageStats existing = cache.get(definitionId);
        if (existing == null) {
            return;
        }
        int usageCount = Math.max(0, existing.usageCount() - 1);
        cache.put(definitionId, new UsageStats(definitionId, existing.createdAt(), existing.lastUsedAt(), usageCount));
        persist();
    }

    @Override
    public synchronized void delete(String definitionId) {
        if (cache.remove(definitionId) != null) {
            persist();
        }
    }

    @Override
    public synchronized void rename(String oldId, String newId) {
        UsageStats existing = cache.remove(oldId);
        if (existing == null) {
            return;
        }
        cache.put(newId, new UsageStats(newId, existing.createdAt(), existing.lastUsedAt(), existing.usageCount()));
        persist();
    }

    @Override
    public Optional<UsageStats> find(String definitionId) {
        return Optional.ofNullable(cache.get(definitionId));
    }

    @Override
    public Map<String, UsageStats> all() {
        return Map.copyOf(cache);
    }

    private void persist() {
        try {
            Path temp = Files.createTempFile(file.getParent(), "usage", ".tmp");
            try {
                mapper.writeValue(temp.toFile(), cache.values().toArray(new UsageStats[0]));
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
