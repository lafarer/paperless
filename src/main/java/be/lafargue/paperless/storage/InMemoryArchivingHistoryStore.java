package be.lafargue.paperless.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryArchivingHistoryStore implements ArchivingHistoryStore {

    private final Map<String, ArchivingEntry> entries = new LinkedHashMap<>();

    @Override
    public synchronized void record(ArchivingEntry entry) {
        entries.put(entry.id(), entry);
    }

    @Override
    public synchronized void markCancelled(String id) {
        ArchivingEntry existing = entries.get(id);
        if (existing != null && !existing.cancelled()) {
            entries.put(id, existing.withCancelled());
        }
    }

    @Override
    public synchronized Optional<ArchivingEntry> find(String id) {
        return Optional.ofNullable(entries.get(id));
    }

    @Override
    public synchronized List<ArchivingEntry> findAll() {
        List<ArchivingEntry> all = new ArrayList<>(entries.values());
        Collections.reverse(all);
        return all;
    }
}
