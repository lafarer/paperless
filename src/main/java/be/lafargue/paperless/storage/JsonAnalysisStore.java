package be.lafargue.paperless.storage;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;

public class JsonAnalysisStore implements AnalysisStore {

    private final Path analysesDir;

    // FAIL_ON_NULL_FOR_PRIMITIVES désactivé : un champ manquant (version écrite par une version
    // antérieure du code) doit prendre sa valeur par défaut plutôt que d'empêcher la lecture du
    // fichier (architecture §8 — tolérance à l'évolution du format, propre aux analyses, pas aux
    // définitions où un champ obligatoire absent doit au contraire échouer explicitement).
    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    public JsonAnalysisStore(Path analysesDir) throws IOException {
        this.analysesDir = analysesDir;
        Files.createDirectories(analysesDir);
    }

    @Override
    public Optional<StoredAnalysis> find(String contentHash) {
        Path file = fileFor(contentHash);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        return Optional.of(mapper.readValue(file.toFile(), StoredAnalysis.class));
    }

    @Override
    public void save(StoredAnalysis analysis) {
        try {
            Path temp = Files.createTempFile(analysesDir, analysis.contentHash(), ".tmp");
            try {
                mapper.writeValue(temp.toFile(), analysis);
                Files.move(temp, fileFor(analysis.contentHash()),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void delete(String contentHash) {
        try {
            Files.deleteIfExists(fileFor(contentHash));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public List<StoredAnalysis> findAll() {
        try (var paths = Files.list(analysesDir)) {
            return paths
                    .filter(p -> p.toString().endsWith(".json"))
                    .map(p -> mapper.readValue(p.toFile(), StoredAnalysis.class))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path fileFor(String contentHash) {
        return analysesDir.resolve(contentHash + ".json");
    }
}
