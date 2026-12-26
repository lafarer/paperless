package be.lafargue.paperless.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class JsonValidatedCountStoreTest {

    @Test
    void startsAtZeroWhenNoFileExists(@TempDir Path tempDir) throws IOException {
        JsonValidatedCountStore store = new JsonValidatedCountStore(tempDir.resolve("validated-count.json"));

        assertThat(store.count()).isZero();
    }

    @Test
    void incrementIncreasesTheCount(@TempDir Path tempDir) throws IOException {
        JsonValidatedCountStore store = new JsonValidatedCountStore(tempDir.resolve("validated-count.json"));

        store.increment();
        store.increment();

        assertThat(store.count()).isEqualTo(2);
    }

    @Test
    void resetBringsTheCountBackToZero(@TempDir Path tempDir) throws IOException {
        JsonValidatedCountStore store = new JsonValidatedCountStore(tempDir.resolve("validated-count.json"));
        store.increment();

        store.reset();

        assertThat(store.count()).isZero();
    }

    @Test
    void persistsAcrossInstancesOnTheSameFile(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("validated-count.json");
        JsonValidatedCountStore store = new JsonValidatedCountStore(file);
        store.increment();
        store.increment();
        store.increment();

        JsonValidatedCountStore reloaded = new JsonValidatedCountStore(file);

        assertThat(reloaded.count()).isEqualTo(3);
    }
}
