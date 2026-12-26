package be.lafargue.paperless.storage;

import java.util.List;
import java.util.Optional;

public interface ArchivingHistoryStore {

    void record(ArchivingEntry entry);

    void markCancelled(String id);

    Optional<ArchivingEntry> find(String id);

    /** Plus récent en premier (architecture §6.4). */
    List<ArchivingEntry> findAll();
}
