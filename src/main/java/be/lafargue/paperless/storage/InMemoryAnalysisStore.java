package be.lafargue.paperless.storage;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryAnalysisStore implements AnalysisStore {

    private final Map<String, StoredAnalysis> analyses = new ConcurrentHashMap<>();

    @Override
    public Optional<StoredAnalysis> find(String contentHash) {
        return Optional.ofNullable(analyses.get(contentHash));
    }

    @Override
    public void save(StoredAnalysis analysis) {
        analyses.put(analysis.contentHash(), analysis);
    }

    @Override
    public void delete(String contentHash) {
        analyses.remove(contentHash);
    }

    @Override
    public List<StoredAnalysis> findAll() {
        return List.copyOf(analyses.values());
    }
}
