package be.lafargue.paperless.storage;

import be.lafargue.paperless.core.detection.TagChoice;
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.Word;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class JsonAnalysisStoreTest {

    @Test
    void roundTripsAFullyExtractedAnalysis(@TempDir Path tempDir) throws IOException {
        JsonAnalysisStore store = new JsonAnalysisStore(tempDir.resolve("analyses"));
        ExtractedText text = new ExtractedText(List.of(
                new Page(0, false, List.of(
                        new Word("Facture", "facture", new NormalizedRect(0.1, 0.1, 0.3, 0.15), 1.0)))));
        StoredAnalysis analysis = new StoredAnalysis(
                1, "travail/facture.pdf", "abc123", AnalysisStatus.EXTRACTED, text,
                Instant.parse("2026-12-22T10:00:00Z"), null, UserChoices.empty());

        store.save(analysis);
        Optional<StoredAnalysis> found = store.find("abc123");

        assertThat(found).contains(analysis);
    }

    @Test
    void roundTripsAPendingAnalysisWithNullFields(@TempDir Path tempDir) throws IOException {
        JsonAnalysisStore store = new JsonAnalysisStore(tempDir.resolve("analyses"));
        StoredAnalysis analysis = new StoredAnalysis(
                1, "facture.pdf", "pending-hash", AnalysisStatus.PENDING, null, null, null, UserChoices.empty());

        store.save(analysis);

        assertThat(store.find("pending-hash")).contains(analysis);
    }

    @Test
    void roundTripsTagChoicesMap(@TempDir Path tempDir) throws IOException {
        JsonAnalysisStore store = new JsonAnalysisStore(tempDir.resolve("analyses"));
        UserChoices choices = UserChoices.empty()
                .withTagChoice("personne", TagChoice.ofTag("t-jean"))
                .withTagChoice("vehicule", TagChoice.ofFreeText("Kia EV6"));
        StoredAnalysis analysis = new StoredAnalysis(
                1, "facture.pdf", "hash-tags", AnalysisStatus.PENDING, null, null, null, choices);

        store.save(analysis);
        Optional<StoredAnalysis> found = store.find("hash-tags");

        assertThat(found).contains(analysis);
        assertThat(found.get().tagChoices())
                .isEqualTo(Map.of("personne", TagChoice.ofTag("t-jean"), "vehicule", TagChoice.ofFreeText("Kia EV6")));
    }

    @Test
    void unknownContentHashIsAbsent(@TempDir Path tempDir) throws IOException {
        JsonAnalysisStore store = new JsonAnalysisStore(tempDir.resolve("analyses"));

        assertThat(store.find("does-not-exist")).isEmpty();
    }

    @Test
    void deleteRemovesTheFile(@TempDir Path tempDir) throws IOException {
        JsonAnalysisStore store = new JsonAnalysisStore(tempDir.resolve("analyses"));
        store.save(new StoredAnalysis(1, "a.pdf", "hash-a", AnalysisStatus.ERROR, null, null, "timeout",
                UserChoices.empty()));

        store.delete("hash-a");

        assertThat(store.find("hash-a")).isEmpty();
    }

    @Test
    void tolerantOfUnknownPropertyInStoredJson(@TempDir Path tempDir) throws IOException {
        Path analysesDir = tempDir.resolve("analyses");
        Files.createDirectories(analysesDir);
        Files.writeString(analysesDir.resolve("future-hash.json"), """
                {
                  "version": 1,
                  "relativePath": "facture.pdf",
                  "contentHash": "future-hash",
                  "status": "EXTRACTED",
                  "extractedText": { "pages": [] },
                  "extractedAt": "2026-12-22T10:00:00Z",
                  "errorMessage": null,
                  "userChoices": { "typeId": "facture" }
                }
                """);
        JsonAnalysisStore store = new JsonAnalysisStore(analysesDir);

        Optional<StoredAnalysis> found = store.find("future-hash");

        assertThat(found).isPresent();
        assertThat(found.get().contentHash()).isEqualTo("future-hash");
    }

    @Test
    void tolerantOfMissingOptionalFieldInStoredJson(@TempDir Path tempDir) throws IOException {
        Path analysesDir = tempDir.resolve("analyses");
        Files.createDirectories(analysesDir);
        Files.writeString(analysesDir.resolve("old-hash.json"), """
                {
                  "relativePath": "facture.pdf",
                  "contentHash": "old-hash",
                  "status": "PENDING"
                }
                """);
        JsonAnalysisStore store = new JsonAnalysisStore(analysesDir);

        Optional<StoredAnalysis> found = store.find("old-hash");

        assertThat(found).isPresent();
        assertThat(found.get().version()).isZero();
        assertThat(found.get().extractedText()).isNull();
        assertThat(found.get().extractedAt()).isNull();
    }

    @Test
    void findAllListsEverySavedAnalysis(@TempDir Path tempDir) throws IOException {
        JsonAnalysisStore store = new JsonAnalysisStore(tempDir.resolve("analyses"));
        store.save(new StoredAnalysis(1, "a.pdf", "hash-a", AnalysisStatus.PENDING, null, null, null,
                UserChoices.empty()));
        store.save(new StoredAnalysis(1, "b.pdf", "hash-b", AnalysisStatus.PENDING, null, null, null,
                UserChoices.empty()));

        assertThat(store.findAll()).hasSize(2);
    }
}
