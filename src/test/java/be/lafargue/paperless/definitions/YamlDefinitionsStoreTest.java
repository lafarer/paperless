package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.storage.UsageStats;
import be.lafargue.paperless.storage.UsageStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YamlDefinitionsStoreTest {

    /** Fausse implémentation en mémoire, juste pour vérifier que YamlDefinitionsStore l'appelle. */
    private static final class FakeUsageStore implements UsageStore {
        private final Map<String, UsageStats> entries = new HashMap<>();

        @Override
        public void recordCreated(String definitionId) {
            entries.putIfAbsent(definitionId, new UsageStats(definitionId, java.time.LocalDate.now(), null, 0));
        }

        @Override
        public void recordUsed(String definitionId) {
        }

        @Override
        public void reset(String definitionId) {
        }

        @Override
        public void decrement(String definitionId) {
        }

        @Override
        public void delete(String definitionId) {
            entries.remove(definitionId);
        }

        @Override
        public void rename(String oldId, String newId) {
            UsageStats existing = entries.remove(oldId);
            if (existing != null) {
                entries.put(newId, new UsageStats(newId, existing.createdAt(), existing.lastUsedAt(),
                        existing.usageCount()));
            }
        }

        @Override
        public Optional<UsageStats> find(String definitionId) {
            return Optional.ofNullable(entries.get(definitionId));
        }

        @Override
        public Map<String, UsageStats> all() {
            return Map.copyOf(entries);
        }
    }

    @Test
    void startsEmptyWhenNoFilesExist(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());

        assertThat(store.current().types()).isEmpty();
        assertThat(store.current().categories()).isEmpty();
        assertThat(store.current().tags()).isEmpty();
        assertThat(store.current().rules()).isEmpty();
    }

    @Test
    void creatingATypeGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());

        Type saved = store.saveType(null, "Facture Électricité", "desc", List.of("facture"), MatchMode.ANY,
                List.of(), null, List.of(), true);

        assertThat(saved.id()).isEqualTo("facture-electricite");
        assertThat(dir.resolve("types.yaml")).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir, new FakeUsageStore());
        assertThat(reloaded.current().types()).containsExactly(saved);
    }

    @Test
    void creatingWithCollidingIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());
        store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);

        assertThatThrownBy(() -> store.saveType(null, "Facture", null, List.of("autre"), MatchMode.ANY,
                List.of(), null, List.of(), true))
                .isInstanceOf(DuplicateTypeIdException.class);
    }

    @Test
    void updatingAnExistingTypeWithoutChangingTheSlugKeepsItsId(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());
        Type created = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);

        // "FACTURE" slugifie pareil que "Facture" : l'id ne doit pas bouger.
        Type updated = store.saveType(created.id(), "FACTURE", "nouvelle desc",
                List.of("facture", "invoice"), MatchMode.ALL, List.of(), null, List.of(), false);

        assertThat(updated.id()).isEqualTo(created.id());
        assertThat(updated.name()).isEqualTo("FACTURE");
        assertThat(updated.active()).isFalse();
        assertThat(store.current().types()).containsExactly(updated);
    }

    @Test
    void renamingATypeRecomputesItsIdAndUpdatesCitingRules(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);
        Type created = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null,
                List.of(), true);
        Rule citing = store.saveRule(null, "Facture Engie", null, List.of(created.id()), List.of(), "divers", null,
                List.of(), true);
        Rule other = store.saveRule(null, "Autre règle", null, List.of(), List.of(), "ailleurs", null, List.of(),
                true);
        usageStore.recordUsed(created.id());

        Type renamed = store.saveType(created.id(), "Factures EDF", null, List.of("facture"), MatchMode.ANY,
                List.of(), null, List.of(), true);

        assertThat(renamed.id()).isEqualTo("factures-edf");
        assertThat(renamed.id()).isNotEqualTo(created.id());
        Rule reloadedCiting = store.current().rules().stream().filter(rule -> rule.id().equals(citing.id()))
                .findFirst().orElseThrow();
        assertThat(reloadedCiting.typeIds()).containsExactly("factures-edf");
        Rule reloadedOther = store.current().rules().stream().filter(rule -> rule.id().equals(other.id()))
                .findFirst().orElseThrow();
        assertThat(reloadedOther.typeIds()).isEmpty();
        assertThat(usageStore.find("factures-edf")).isPresent();
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void renamingATypeToAnAlreadyTakenSlugGetsASuffixedId(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());
        store.saveType(null, "Avis", null, List.of("avis"), MatchMode.ANY, List.of(), null, List.of(), true);
        Type created = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null,
                List.of(), true);

        Type renamed = store.saveType(created.id(), "Avis", null, List.of("facture"), MatchMode.ANY, List.of(), null,
                List.of(), true);

        assertThat(renamed.id()).isEqualTo("avis-2");
    }

    @Test
    void updatingAnUnknownTypeIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());

        assertThatThrownBy(() -> store.saveType("inconnu", "X", null, List.of("x"), MatchMode.ANY,
                List.of(), null, List.of(), true))
                .isInstanceOf(TypeNotFoundException.class);
    }

    @Test
    void secondTypeWriteBacksUpPreviousVersion(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());
        store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);
        Path file = dir.resolve("types.yaml");
        String firstVersion = Files.readString(file, StandardCharsets.UTF_8);

        store.saveType(null, "Fiche de paie", null, List.of("salaire"), MatchMode.ANY, List.of(), null, List.of(), true);

        Path backup = file.resolveSibling(file.getFileName() + ".bak");
        assertThat(backup).exists();
        assertThat(Files.readString(backup, StandardCharsets.UTF_8)).isEqualTo(firstVersion);
    }

    @Test
    void reloadsTypesAfterExternalModification(@TempDir Path tempDir) throws IOException, InterruptedException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());
        store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);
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
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());
        Type saved = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(dir.resolve("types.yaml"), "- id: \"facture\"\n  name: \"Facture\"\n", StandardCharsets.UTF_8);

        assertThat(store.current().types()).containsExactly(saved);
        assertThat(store.lastReloadErrors()).containsKey("types.yaml");
    }

    @Test
    void typesOwnRequestedCategoriesAndFileNameTemplatePersistAndReload(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());
        store.saveCategory(null, "Véhicule", null, null, true);

        Type saved = store.saveType(null, "Facture véhicule", null, List.of("facture"), MatchMode.ANY,
                List.of("vehicule"), "{vehicule}_{date}", List.of(), true);

        assertThat(saved.requestedCategoryIds()).containsExactly("vehicule");
        assertThat(saved.fileNameTemplate()).isEqualTo("{vehicule}_{date}");
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir, new FakeUsageStore());
        assertThat(reloaded.current().types()).containsExactly(saved);
    }

    @Test
    void typesAndRulesPreferredDateLabelsPersistInOrderAndReload(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());

        Type savedType = store.saveType(null, "Fiche de paie", null, List.of("salaire"), MatchMode.ANY,
                List.of(), null, List.of("periode du", "date"), true);
        Rule savedRule = store.saveRule(null, "Fiches de paie Acme", null, List.of(savedType.id()), List.of(),
                "personnes/acme", null, List.of("echeance", "date de facture"), true);

        assertThat(savedType.preferredDateLabels()).containsExactly("periode du", "date");
        assertThat(savedRule.preferredDateLabels()).containsExactly("echeance", "date de facture");
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir, new FakeUsageStore());
        assertThat(reloaded.current().types()).containsExactly(savedType);
        assertThat(reloaded.current().rules()).containsExactly(savedRule);
    }

    @Test
    void creatingARuleGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());

        Rule saved = store.saveRule(null, "Fiches de paie Acme", "desc", List.of("fiche-de-paie"), List.of(),
                "personnes/acme", null, List.of("Période du"), true);

        assertThat(saved.id()).isEqualTo("fiches-de-paie-acme");
        assertThat(dir.resolve("rules.yaml")).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir, new FakeUsageStore());
        assertThat(reloaded.current().rules()).containsExactly(saved);
    }

    @Test
    void rulesAdditionalCategoryIdsPersistAndReload(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());

        Rule saved = store.saveRule(null, "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "divers", null, null, true);

        assertThat(saved.additionalCategoryIds()).containsExactly("vehicule");
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir, new FakeUsageStore());
        assertThat(reloaded.current().rules()).containsExactly(saved);
    }

    @Test
    void updatingAnUnknownRuleIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());

        assertThatThrownBy(() -> store.saveRule("inconnu", "X", null, List.of("facture"), List.of(), "divers",
                null, null, true))
                .isInstanceOf(RuleNotFoundException.class);
    }

    @Test
    void duplicateRuleIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());
        store.saveRule(null, "Facture Engie", null, List.of("facture"), List.of(), "divers", null, null, true);

        assertThatThrownBy(() -> store.saveRule(null, "Facture Engie", null, List.of("facture"), List.of(), "divers",
                null, null, true))
                .isInstanceOf(DuplicateRuleIdException.class);
    }

    @Test
    void renamingARuleRecomputesItsIdAndMovesItsUsageStats(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);
        Rule created = store.saveRule(null, "Facture Engie", null, List.of("facture"), List.of(), "divers", null,
                List.of(), true);

        Rule renamed = store.saveRule(created.id(), "Facture SWDE", null, List.of("facture"), List.of(), "divers",
                null, List.of(), true);

        assertThat(renamed.id()).isEqualTo("facture-swde");
        assertThat(usageStore.find("facture-swde")).isPresent();
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void creatingACategoryGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());

        Category saved = store.saveCategory(null, "Personne", "desc", "#3b82f6", true);

        assertThat(saved.id()).isEqualTo("personne");
        assertThat(dir.resolve("categories.yaml")).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir, new FakeUsageStore());
        assertThat(reloaded.current().categories()).containsExactly(saved);
    }

    @Test
    void duplicateCategoryIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());
        store.saveCategory(null, "Personne", null, null, true);

        assertThatThrownBy(() -> store.saveCategory(null, "Personne", null, null, true))
                .isInstanceOf(DuplicateCategoryIdException.class);
    }

    @Test
    void updatingAnExistingCategoryWithoutChangingTheSlugKeepsItsId(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());
        Category created = store.saveCategory(null, "Personne", null, null, true);

        // "PERSONNE" slugifie pareil que "Personne" : l'id ne doit pas bouger.
        Category updated = store.saveCategory(created.id(), "PERSONNE", "desc", "#ff0000", false);

        assertThat(updated.id()).isEqualTo(created.id());
        assertThat(updated.active()).isFalse();
        assertThat(store.current().categories()).containsExactly(updated);
    }

    @Test
    void renamingACategoryRecomputesItsIdAndUpdatesTagsTypesAndRules(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);
        Category created = store.saveCategory(null, "Vehicule", null, null, true);
        Tag tag = store.saveTag(null, "Kia", null, created.id(), List.of("kia"), MatchMode.ANY, true);
        Type type = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(created.id()),
                "{vehicule}_{date}", List.of(), true);
        Rule rule = store.saveRule(null, "Recharge", null, List.of(type.id()), List.of(created.id()), "vehicules",
                null, List.of(), true);

        Category renamed = store.saveCategory(created.id(), "Voiture", null, null, true);

        assertThat(renamed.id()).isEqualTo("voiture");
        Tag reloadedTag = store.current().tags().stream().filter(t -> t.id().equals(tag.id())).findFirst()
                .orElseThrow();
        assertThat(reloadedTag.categoryId()).isEqualTo("voiture");
        Type reloadedType = store.current().types().stream().filter(t -> t.id().equals(type.id())).findFirst()
                .orElseThrow();
        assertThat(reloadedType.requestedCategoryIds()).containsExactly("voiture");
        Rule reloadedRule = store.current().rules().stream().filter(r -> r.id().equals(rule.id())).findFirst()
                .orElseThrow();
        assertThat(reloadedRule.additionalCategoryIds()).containsExactly("voiture");
        assertThat(usageStore.find("voiture")).isPresent();
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void updatingAnUnknownCategoryIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());

        assertThatThrownBy(() -> store.saveCategory("inconnu", "X", null, null, true))
                .isInstanceOf(CategoryNotFoundException.class);
    }

    @Test
    void creatingATagGeneratesIdFromNameAndPersists(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());

        Tag saved = store.saveTag(null, "Jean", "desc", "personne", List.of("jean"), MatchMode.ANY, true);

        assertThat(saved.id()).isEqualTo("jean");
        assertThat(dir.resolve("tags.yaml")).exists();
        YamlDefinitionsStore reloaded = new YamlDefinitionsStore(dir, new FakeUsageStore());
        assertThat(reloaded.current().tags()).containsExactly(saved);
    }

    @Test
    void renamingATagRecomputesItsIdAndMovesItsUsageStats(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);
        Tag created = store.saveTag(null, "Jean", null, "personne", List.of("jean"), MatchMode.ANY, true);

        Tag renamed = store.saveTag(created.id(), "Jean-Pierre", null, "personne", List.of("jean-pierre"),
                MatchMode.ANY, true);

        assertThat(renamed.id()).isEqualTo("jean-pierre");
        assertThat(usageStore.find("jean-pierre")).isPresent();
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void duplicateTagIdIsRejected(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());
        store.saveTag(null, "Jean", null, "personne", List.of("jean"), MatchMode.ANY, true);

        assertThatThrownBy(() -> store.saveTag(null, "Jean", null, "personne", List.of("jean"), MatchMode.ANY, true))
                .isInstanceOf(DuplicateTagIdException.class);
    }

    @Test
    void updatingAnUnknownTagIdThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());

        assertThatThrownBy(() -> store.saveTag("inconnu", "X", null, "personne", List.of("x"), MatchMode.ANY, true))
                .isInstanceOf(TagNotFoundException.class);
    }

    @Test
    void brokenRulesFileDoesNotAffectValidTypesFile(@TempDir Path tempDir) throws IOException, InterruptedException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());
        store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);
        store.saveRule(null, "Facture Engie", null, List.of("facture"), List.of(), "divers", null, null, true);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(dir.resolve("rules.yaml"), "- id: \"r\"\n", StandardCharsets.UTF_8);

        assertThat(store.current().types()).hasSize(1);
        assertThat(store.lastReloadErrors()).containsOnlyKeys("rules.yaml");
    }

    @Test
    void brokenTagsFileDoesNotAffectValidCategoriesFile(@TempDir Path tempDir) throws IOException, InterruptedException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());
        store.saveCategory(null, "Personne", null, null, true);
        store.saveTag(null, "Jean", null, "personne", List.of("jean"), MatchMode.ANY, true);

        Thread.sleep(Duration.ofMillis(1100));
        Files.writeString(dir.resolve("tags.yaml"), "- id: \"t\"\n", StandardCharsets.UTF_8);

        assertThat(store.current().categories()).hasSize(1);
        assertThat(store.lastReloadErrors()).containsOnlyKeys("tags.yaml");
    }

    @Test
    void creatingATypeRecordsItsCreationButNotAnUpdate(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);

        Type created = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);
        assertThat(usageStore.find(created.id())).isPresent();

        usageStore.entries.clear();
        store.saveType(created.id(), "Facture (renommée)", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void deletingATypeRemovesItAndItsUsageStats(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);
        Type created = store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY, List.of(), null, List.of(), true);

        store.deleteType(created.id());

        assertThat(store.current().types()).isEmpty();
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void deletingAnUnknownTypeThrows(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());

        assertThatThrownBy(() -> store.deleteType("inconnu")).isInstanceOf(TypeNotFoundException.class);
    }

    @Test
    void deletingARuleRemovesItAndItsUsageStats(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);
        Rule created = store.saveRule(null, "Facture Engie", null, List.of("facture"), List.of(), "divers", null,
                null, true);

        store.deleteRule(created.id());

        assertThat(store.current().rules()).isEmpty();
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void deletingACategoryRemovesItAndItsUsageStats(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);
        Category created = store.saveCategory(null, "Personne", null, null, true);

        store.deleteCategory(created.id());

        assertThat(store.current().categories()).isEmpty();
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void deletingATagRemovesItAndItsUsageStats(@TempDir Path tempDir) throws IOException {
        FakeUsageStore usageStore = new FakeUsageStore();
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), usageStore);
        Tag created = store.saveTag(null, "Jean", null, "personne", List.of("jean"), MatchMode.ANY, true);

        store.deleteTag(created.id());

        assertThat(store.current().tags()).isEmpty();
        assertThat(usageStore.find(created.id())).isEmpty();
    }

    @Test
    void savingATypeWithAnUnknownCategoryTokenIsRejectedAndWritesNothing(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());

        assertThatThrownBy(() -> store.saveType(null, "Facture", null, List.of("facture"), MatchMode.ANY,
                List.of(), "{inconnu}", List.of(), true))
                .isInstanceOf(InvalidDefinitionException.class);

        assertThat(dir.resolve("types.yaml")).doesNotExist();
    }

    @Test
    void savingARuleWithAParentDirectorySegmentIsRejectedAndWritesNothing(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());

        assertThatThrownBy(() -> store.saveRule(null, "Facture", null, List.of("facture"), List.of(),
                "divers/../../etc", null, null, true))
                .isInstanceOf(InvalidDefinitionException.class);

        assertThat(dir.resolve("rules.yaml")).doesNotExist();
    }

    @Test
    void replaceAllOverwritesTypesCategoriesTagsAndRules(@TempDir Path tempDir) throws IOException {
        YamlDefinitionsStore store = new YamlDefinitionsStore(tempDir.resolve("definitions"), new FakeUsageStore());
        store.saveType(null, "Ancien", null, List.of("ancien"), MatchMode.ANY, List.of(), null, List.of(), true);

        Type newType = new Type("nouveau", "Nouveau", null, new KeywordMatch(List.of("nouveau"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Category newCategory = new Category("personne", "Personne", null, null, true);
        Tag newTag = new Tag("jean", "Jean", null, "personne", new KeywordMatch(List.of("jean"), MatchMode.ANY), true);
        Rule newRule = new Rule("r-nouveau", "Règle", null, List.of("nouveau"), List.of(), "divers", null, List.of(), true);

        store.replaceAll(List.of(newType), List.of(newCategory), List.of(newTag), List.of(newRule));

        assertThat(store.current().types()).containsExactly(newType);
        assertThat(store.current().categories()).containsExactly(newCategory);
        assertThat(store.current().tags()).containsExactly(newTag);
        assertThat(store.current().rules()).containsExactly(newRule);
    }

    @Test
    void replaceAllRejectsAnInconsistentBundleAndWritesNothing(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("definitions");
        YamlDefinitionsStore store = new YamlDefinitionsStore(dir, new FakeUsageStore());
        store.saveType(null, "Conserve", null, List.of("conserve"), MatchMode.ANY, List.of(), null, List.of(), true);

        Rule escaping = new Rule("r", "R", null, List.of(), List.of(), "../../etc", null, List.of(), true);

        assertThatThrownBy(() -> store.replaceAll(List.of(), List.of(), List.of(), List.of(escaping)))
                .isInstanceOf(InvalidDefinitionException.class);

        assertThat(store.current().types()).extracting(Type::id).containsExactly("conserve");
        assertThat(store.current().rules()).isEmpty();
    }
}
