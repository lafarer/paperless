package be.lafargue.paperless.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JsonlArchivingHistoryStoreTest {

    @Test
    void persistsAcrossInstancesOnTheSameFile(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("historique.jsonl");
        JsonlArchivingHistoryStore store = new JsonlArchivingHistoryStore(file);
        store.record(new ArchivingEntry("entry-1", "facture.pdf", "divers/a-classer/facture.pdf",
                "hash-a", LocalDate.now(), false, List.of("facture")));

        JsonlArchivingHistoryStore reloaded = new JsonlArchivingHistoryStore(file);

        assertThat(reloaded.find("entry-1")).isPresent();
    }

    @Test
    void markCancelledAppendsANewLineInsteadOfRewritingTheFile(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("historique.jsonl");
        JsonlArchivingHistoryStore store = new JsonlArchivingHistoryStore(file);
        store.record(new ArchivingEntry("entry-1", "facture.pdf", "divers/a-classer/facture.pdf",
                "hash-a", LocalDate.now(), false, List.of("facture")));

        store.markCancelled("entry-1");

        assertThat(Files.readAllLines(file)).hasSize(2);
        assertThat(store.find("entry-1").orElseThrow().cancelled()).isTrue();
        assertThat(store.findAll()).hasSize(1);
    }

    @Test
    void markCancelledOnAnUnknownIdIsANoop(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("historique.jsonl");
        JsonlArchivingHistoryStore store = new JsonlArchivingHistoryStore(file);

        store.markCancelled("inconnu");

        assertThat(Files.exists(file)).isFalse();
    }

    @Test
    void findAllReturnsMostRecentFirst(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("historique.jsonl");
        JsonlArchivingHistoryStore store = new JsonlArchivingHistoryStore(file);
        store.record(new ArchivingEntry("entry-1", "a.pdf", "divers/a-classer/a.pdf",
                "hash-a", LocalDate.now(), false, List.of()));
        store.record(new ArchivingEntry("entry-2", "b.pdf", "divers/a-classer/b.pdf",
                "hash-b", LocalDate.now(), false, List.of()));

        assertThat(store.findAll()).extracting(ArchivingEntry::id).containsExactly("entry-2", "entry-1");
    }
}
