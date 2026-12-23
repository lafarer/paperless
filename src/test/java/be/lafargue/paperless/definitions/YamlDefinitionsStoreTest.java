package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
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
    void startsEmptyWhenNoFilesExist(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));

        assertThat(store.current().types()).isEmpty();
        assertThat(store.current().categories()).isEmpty();
        assertThat(store.current().tags()).isEmpty();
        assertThat(store.current().rules()).isEmpty();
    }

    @Test
    void creatingATypeGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);

        Type saved = store.saveType(null, "Facture Électricité", "desc", List.of("facture"), MatchMode.ANY,
                List.of(), null, true);

        assertThat(saved.id()).isEqualTo("facture-electricite");
        assertThat(dir.resolve("types.yaml")).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir);
        assertThat(reloaded.current().types()).containsExactly(saved);
    }

    @Test
    void creatingWithCollidingIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));
        store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, true);

        assertThatThrownBy(() -> store.saveType(null, "Facture", null, List.of("autre"), MatchMode.ANY,
                List.of(), null, true))
                .isInstanceOf(DuplicateTypeIdException.class);
    }

    @Test
    void updatingAnExistingTypeKeepsItsId(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));
        Type created = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, true);

        Type updated = store.saveType(created.id(), "Facture (renommé)", "nouvelle desc",
                List.of("facture", "invoice"), MatchMode.ALL, List.of(), null, false);

        assertThat(updated.id()).isEqualTo(created.id());
        assertThat(updated.name()).isEqualTo("Facture (renommé)");
        assertThat(updated.active()).isFalse();
        assertThat(store.current().types()).containsExactly(updated);
    }

    @Test
    void updatingAnUnknownTypeIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));

        assertThatThrownBy(() -> store.saveType("inconnu", "X", null, List.of("x"), MatchMode.ANY,
                List.of(), null, true))
                .isInstanceOf(TypeNotFoundException.class);
    }

    @Test
    void secondTypeWriteBacksUpPreviousVersion(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);
        store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, true);
        Path file = dir.resolve("types.yaml");
        String firstVersion = Files.readString(file, StandardCharsets.UTF_8);

        store.saveType(null, "Fiche de paie", null, List.of("salaire"), MatchMode.ANY, List.of(), null, true);

        Path backup = file.resolveSibling(file.getFileName() + ".bak");
        assertThat(backup).exists();
        assertThat(Files.readString(backup, StandardCharsets.UTF_8)).isEqualTo(firstVersion);
    }

    @Test
    void reloadsTypesAfterExternalModification(@TempDir Path tempDir) throws IOException, InterruptedException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);
        store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, true);
        assertThat(store.current().types()).hasSize(1);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(dir.resolve("types.yaml"), """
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
    void invalidExternalTypesFileKeepsLastGoodVersionAndExposesError(@TempDir Path tempDir)
            throws IOException, InterruptedException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);
        Type saved = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, true);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(dir.resolve("types.yaml"), "- id: \"facture\"\n  name: \"Facture\"\n", StandardCharsets.UTF_8);

        assertThat(store.current().types()).containsExactly(saved);
        assertThat(store.lastReloadErrors()).containsKey("types.yaml");
    }

    @Test
    void typesOwnRequestedCategoriesAndFileNameTemplatePersistAndReload(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);

        Type saved = store.saveType(null, "Facture véhicule", null, List.of("facture"), MatchMode.ANY,
                List.of("vehicule"), "{vehicule}_{date}", true);

        assertThat(saved.requestedCategoryIds()).containsExactly("vehicule");
        assertThat(saved.fileNameTemplate()).isEqualTo("{vehicule}_{date}");
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir);
        assertThat(reloaded.current().types()).containsExactly(saved);
    }

    @Test
    void creatingARuleGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);

        Rule saved = store.saveRule(null, "Fiches de paie Acme", "desc", List.of("fiche-de-paie"), List.of(),
                "personnes/acme", null, "Période du", true);

        assertThat(saved.id()).isEqualTo("fiches-de-paie-acme");
        assertThat(dir.resolve("rules.yaml")).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir);
        assertThat(reloaded.current().rules()).containsExactly(saved);
    }

    @Test
    void rulesAdditionalCategoryIdsPersistAndReload(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);

        Rule saved = store.saveRule(null, "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "divers", null, null, true);

        assertThat(saved.additionalCategoryIds()).containsExactly("vehicule");
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir);
        assertThat(reloaded.current().rules()).containsExactly(saved);
    }

    @Test
    void updatingAnUnknownRuleIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));

        assertThatThrownBy(() -> store.saveRule("inconnu", "X", null, List.of("facture"), List.of(), "divers",
                null, null, true))
                .isInstanceOf(RuleNotFoundException.class);
    }

    @Test
    void duplicateRuleIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));
        store.saveRule(null, "Facture Engie", null, List.of("facture"), List.of(), "divers", null, null, true);

        assertThatThrownBy(() -> store.saveRule(null, "Facture Engie", null, List.of("facture"), List.of(), "divers",
                null, null, true))
                .isInstanceOf(DuplicateRuleIdException.class);
    }

    @Test
    void creatingACategoryGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);

        Category saved = store.saveCategory(null, "Personne", "desc", "#3b82f6", true);

        assertThat(saved.id()).isEqualTo("personne");
        assertThat(dir.resolve("categories.yaml")).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir);
        assertThat(reloaded.current().categories()).containsExactly(saved);
    }

    @Test
    void duplicateCategoryIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));
        store.saveCategory(null, "Personne", null, null, true);

        assertThatThrownBy(() -> store.saveCategory(null, "Personne", null, null, true))
                .isInstanceOf(DuplicateCategoryIdException.class);
    }

    @Test
    void updatingAnExistingCategoryKeepsItsId(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));
        Category created = store.saveCategory(null, "Personne", null, null, true);

        Category updated = store.saveCategory(created.id(), "Personne (renommée)", "desc", "#ff0000", false);

        assertThat(updated.id()).isEqualTo(created.id());
        assertThat(updated.active()).isFalse();
        assertThat(store.current().categories()).containsExactly(updated);
    }

    @Test
    void updatingAnUnknownCategoryIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));

        assertThatThrownBy(() -> store.saveCategory("inconnu", "X", null, null, true))
                .isInstanceOf(CategoryNotFoundException.class);
    }

    @Test
    void creatingATagGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);

        Tag saved = store.saveTag(null, "Jean", "desc", "personne", List.of("jean"), MatchMode.ANY, true);

        assertThat(saved.id()).isEqualTo("jean");
        assertThat(dir.resolve("tags.yaml")).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir);
        assertThat(reloaded.current().tags()).containsExactly(saved);
    }

    @Test
    void duplicateTagIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));
        store.saveTag(null, "Jean", null, "personne", List.of("jean"), MatchMode.ANY, true);

        assertThatThrownBy(() -> store.saveTag(null, "Jean", null, "personne", List.of("jean"), MatchMode.ANY, true))
                .isInstanceOf(DuplicateTagIdException.class);
    }

    @Test
    void updatingAnUnknownTagIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"));

        assertThatThrownBy(() -> store.saveTag("inconnu", "X", null, "personne", List.of("x"), MatchMode.ANY, true))
                .isInstanceOf(TagNotFoundException.class);
    }

    @Test
    void brokenRulesFileDoesNotAffectValidTypesFile(@TempDir Path tempDir) throws IOException, InterruptedException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);
        store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, true);
        store.saveRule(null, "Facture Engie", null, List.of("facture"), List.of(), "divers", null, null, true);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(dir.resolve("rules.yaml"), "- id: \"r\"\n", StandardCharsets.UTF_8);

        assertThat(store.current().types()).hasSize(1);
        assertThat(store.lastReloadErrors()).containsOnlyKeys("rules.yaml");
    }

    @Test
    void brokenTagsFileDoesNotAffectValidCategoriesFile(@TempDir Path tempDir) throws IOException, InterruptedException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir);
        store.saveCategory(null, "Personne", null, null, true);
        store.saveTag(null, "Jean", null, "personne", List.of("jean"), MatchMode.ANY, true);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(dir.resolve("tags.yaml"), "- id: \"t\"\n", StandardCharsets.UTF_8);

        assertThat(store.current().categories()).hasSize(1);
        assertThat(store.lastReloadErrors()).containsOnlyKeys("tags.yaml");
    }
}
