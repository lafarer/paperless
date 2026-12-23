package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Type;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YamlDefinitionsStoreTest {

    @Test
    void startsEmptyWhenFileDoesNotExist(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions/types.yaml"));

        assertThat(store.current().types()).isEmpty();
    }

    @Test
    void creatingATypeGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("definitions/types.yaml");
        YamlDefinitionsStore store = new YamlDefinitionsStore(file);

        Type saved = store.save(null, "Facture Électricité", "desc", List.of("facture"), MatchMode.ANY, true);

        assertThat(saved.id()).isEqualTo("facture-electricite");
        assertThat(file).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(file);
        assertThat(reloaded.current().types()).containsExactly(saved);
    }

    @Test
    void creatingWithCollidingIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions/types.yaml"));
        store.save(null, "Facture", null, List.of("facture"), MatchMode.ANY, true);

        assertThatThrownBy(() -> store.save(null, "Facture", null, List.of("autre"), MatchMode.ANY, true))
                .isInstanceOf(DuplicateTypeIdException.class);
    }

    @Test
    void updatingAnExistingTypeKeepsItsId(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions/types.yaml"));
        Type created = store.save(null, "Facture", null, List.of("facture"), MatchMode.ANY, true);

        Type updated = store.save(created.id(), "Facture (renommé)", "nouvelle desc",
                List.of("facture", "invoice"), MatchMode.ALL, false);

        assertThat(updated.id()).isEqualTo(created.id());
        assertThat(updated.name()).isEqualTo("Facture (renommé)");
        assertThat(updated.active()).isFalse();
        assertThat(store.current().types()).containsExactly(updated);
    }

    @Test
    void updatingAnUnknownIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions/types.yaml"));

        assertThatThrownBy(() -> store.save("inconnu", "X", null, List.of("x"), MatchMode.ANY, true))
                .isInstanceOf(TypeNotFoundException.class);
    }

    @Test
    void secondWriteBacksUpPreviousVersion(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("definitions/types.yaml");
        YamlDefinitionsStore store = new YamlDefinitionsStore(file);
        store.save(null, "Facture", null, List.of("facture"), MatchMode.ANY, true);
        String firstVersion = Files.readString(file, StandardCharsets.UTF_8);

        store.save(null, "Fiche de paie", null, List.of("salaire"), MatchMode.ANY, true);

        Path backup = file.resolveSibling(file.getFileName() + ".bak");
        assertThat(backup).exists();
        assertThat(Files.readString(backup, StandardCharsets.UTF_8)).isEqualTo(firstVersion);
    }

    @Test
    void reloadsAfterExternalModification(@TempDir Path tempDir) throws IOException, InterruptedException {
        Path file = tempDir.resolve("definitions/types.yaml");
        YamlDefinitionsStore store = new YamlDefinitionsStore(file);
        store.save(null, "Facture", null, List.of("facture"), MatchMode.ANY, true);
        assertThat(store.current().types()).hasSize(1);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(file, """
                - id: "facture"
                  name: "Facture"
                  description: null
                  keywords:
                  - "facture"
                  - "invoice"
                  mode: "ANY"
                  active: true
                """, StandardCharsets.UTF_8);

        assertThat(store.current().types()).hasSize(1);
        assertThat(store.current().types().getFirst().keywords().keywords()).containsExactly("facture", "invoice");
    }

    @Test
    void invalidExternalFileKeepsLastGoodVersionAndExposesError(@TempDir Path tempDir)
            throws IOException, InterruptedException {
        Path file = tempDir.resolve("definitions/types.yaml");
        YamlDefinitionsStore store = new YamlDefinitionsStore(file);
        Type saved = store.save(null, "Facture", null, List.of("facture"), MatchMode.ANY, true);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(file, "- id: \"facture\"\n  name: \"Facture\"\n", StandardCharsets.UTF_8);

        assertThat(store.current().types()).containsExactly(saved);
        assertThat(store.lastReloadError()).isPresent();
    }
}
