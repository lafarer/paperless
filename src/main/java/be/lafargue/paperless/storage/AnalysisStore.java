package be.lafargue.paperless.storage;

import java.util.List;
import java.util.Optional;

public interface AnalysisStore {

    Optional<StoredAnalysis> find(String contentHash);

    void save(StoredAnalysis analysis);

    void delete(String contentHash);

    List<StoredAnalysis> findAll();
}
