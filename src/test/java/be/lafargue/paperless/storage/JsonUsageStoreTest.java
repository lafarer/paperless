package be.lafargue.paperless.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class JsonUsageStoreTest {

    @Test
    void recordUsedCreatesAnEntryWithTodayAsFirstUse(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));

        store.recordUsed("facture");

        UsageStats stats = store.find("facture").orElseThrow();
        assertThat(stats.usageCount()).isEqualTo(1);
        assertThat(stats.lastUsedAt()).isEqualTo(LocalDate.now());
        assertThat(stats.createdAt()).isEqualTo(LocalDate.now());
    }

    @Test
    void recordUsedTwiceIncrementsTheCounterAndKeepsCreationDate(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordCreated("facture");

        store.recordUsed("facture");
        store.recordUsed("facture");

        UsageStats stats = store.find("facture").orElseThrow();
        assertThat(stats.usageCount()).isEqualTo(2);
    }

    @Test
    void recordCreatedDoesNotOverwriteAnExistingEntry(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordUsed("facture");

        store.recordCreated("facture");

        assertThat(store.find("facture").orElseThrow().usageCount()).isEqualTo(1);
    }

    @Test
    void resetKeepsCreationDateButZeroesCountAndLastUsed(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordUsed("facture");
        LocalDate createdAt = store.find("facture").orElseThrow().createdAt();

        store.reset("facture");

        UsageStats stats = store.find("facture").orElseThrow();
        assertThat(stats.usageCount()).isZero();
        assertThat(stats.lastUsedAt()).isNull();
        assertThat(stats.createdAt()).isEqualTo(createdAt);
    }

    @Test
    void resetOfAnUnknownDefinitionIsANoop(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));

        store.reset("inconnu");

        assertThat(store.find("inconnu")).isEmpty();
    }

    @Test
    void deleteRemovesTheEntry(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordUsed("facture");

        store.delete("facture");

        assertThat(store.find("facture")).isEmpty();
    }

    @Test
    void persistsAcrossInstancesOnTheSameFile(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("usage.json");
        JsonUsageStore store = new JsonUsageStore(file);
        store.recordUsed("facture");
        store.recordUsed("fiche-de-paie");

        JsonUsageStore reloaded = new JsonUsageStore(file);

        assertThat(reloaded.all()).containsKeys("facture", "fiche-de-paie");
    }

    @Test
    void decrementLowersTheCounterByOne(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordUsed("facture");
        store.recordUsed("facture");

        store.decrement("facture");

        assertThat(store.find("facture").orElseThrow().usageCount()).isEqualTo(1);
    }

    @Test
    void decrementNeverGoesBelowZero(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordUsed("facture");

        store.decrement("facture");
        store.decrement("facture");

        assertThat(store.find("facture").orElseThrow().usageCount()).isZero();
    }

    @Test
    void decrementDoesNotTouchLastUsedAt(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordUsed("facture");
        LocalDate lastUsedAt = store.find("facture").orElseThrow().lastUsedAt();

        store.decrement("facture");

        assertThat(store.find("facture").orElseThrow().lastUsedAt()).isEqualTo(lastUsedAt);
    }

    @Test
    void decrementOfAnUnknownDefinitionIsANoop(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));

        store.decrement("inconnu");

        assertThat(store.find("inconnu")).isEmpty();
    }

    @Test
    void sortByLastUsedPutsNeverUsedLast(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordUsed("used");
        store.recordCreated("never-used");

        var sorted = store.sortByLastUsed(java.util.List.of("never-used", "used"), id -> id);

        assertThat(sorted).containsExactly("used", "never-used");
    }

    @Test
    void renameMovesTheEntryKeepingItsStats(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));
        store.recordUsed("facture");
        store.recordUsed("facture");
        UsageStats before = store.find("facture").orElseThrow();

        store.rename("facture", "factures-edf");

        assertThat(store.find("facture")).isEmpty();
        UsageStats after = store.find("factures-edf").orElseThrow();
        assertThat(after.createdAt()).isEqualTo(before.createdAt());
        assertThat(after.lastUsedAt()).isEqualTo(before.lastUsedAt());
        assertThat(after.usageCount()).isEqualTo(before.usageCount());
    }

    @Test
    void renameOfAnUnknownDefinitionIsANoop(@TempDir Path tempDir) throws IOException {
        JsonUsageStore store = new JsonUsageStore(tempDir.resolve("usage.json"));

        store.rename("inconnu", "nouveau");

        assertThat(store.find("inconnu")).isEmpty();
        assertThat(store.find("nouveau")).isEmpty();
    }
}
