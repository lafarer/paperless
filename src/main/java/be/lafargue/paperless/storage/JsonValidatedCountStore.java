package be.lafargue.paperless.storage;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class JsonValidatedCountStore implements ValidatedCountStore {

    private record ValidatedCount(int count) {
    }

    private final Path file;
    private volatile int count;

    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    public JsonValidatedCountStore(Path file) throws IOException {
        this.file = file;
        Files.createDirectories(file.getParent());
        this.count = Files.exists(file) ? mapper.readValue(file.toFile(), ValidatedCount.class).count() : 0;
    }

    @Override
    public synchronized void increment() {
        count++;
        persist();
    }

    @Override
    public int count() {
        return count;
    }

    @Override
    public synchronized void reset() {
        count = 0;
        persist();
    }

    private void persist() {
        try {
            Path temp = Files.createTempFile(file.getParent(), "validated-count", ".tmp");
            try {
                mapper.writeValue(temp.toFile(), new ValidatedCount(count));
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
