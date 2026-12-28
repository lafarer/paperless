package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Type;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FilesystemPresetStoreTest {

    @Test
    void listIncludesTheBuiltInFixture(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));

        List<PresetSummary> presets = store.list();

        assertThat(presets).contains(
                new PresetSummary("fixture-builtin", "Preset de test", "Fixture pour FilesystemPresetStoreTest", true));
    }

    @Test
    void readBuiltInReturnsItsContent(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));

        PresetContent content = store.read("fixture-builtin");

        assertThat(content.types()).extracting(Type::id).containsExactly("facture");
        assertThat(content.categories()).isEmpty();
        assertThat(content.tags()).isEmpty();
        assertThat(content.rules()).isEmpty();
    }

    @Test
    void savingCreatesAPersonalPresetAndPersists(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetContent content = new PresetContent(List.of(facture()), List.of(), List.of(), List.of());

        PresetSummary saved = store.save("Mon preset", "desc", content);

        assertThat(saved.id()).isNotBlank();
        assertThat(saved.builtIn()).isFalse();
        assertThat(saved.createdAt()).isEqualTo(saved.updatedAt());
        assertThat(store.list()).contains(saved);
        assertThat(store.read(saved.id()).types()).containsExactly(facture());
    }

    @Test
    void savingWithANameAlreadyTakenThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetContent content = new PresetContent(List.of(), List.of(), List.of(), List.of());

        store.save("Mon preset", null, content);

        assertThatThrownBy(() -> store.save("Mon preset", null, content))
                .isInstanceOf(DuplicatePresetNameException.class);
    }

    @Test
    void savingWithANameCollidingOnlyByCaseOrAccentsThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetContent content = new PresetContent(List.of(), List.of(), List.of(), List.of());

        store.save("Électricité", null, content);

        assertThatThrownBy(() -> store.save("electricite", null, content))
                .isInstanceOf(DuplicatePresetNameException.class);
    }

    @Test
    void savingWithANameAlreadyUsedByABuiltInPresetThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));

        assertThatThrownBy(() -> store.save("Preset de test", null,
                new PresetContent(List.of(), List.of(), List.of(), List.of())))
                .isInstanceOf(DuplicatePresetNameException.class);
    }

    @Test
    void renamingAPersonalPresetUpdatesNameAndDescriptionOnlyAndRefreshesUpdatedAt(@TempDir Path tempDir)
            throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetSummary saved = store.save("Mon preset", "desc",
                new PresetContent(List.of(facture()), List.of(), List.of(), List.of()));

        PresetSummary renamed = store.rename(saved.id(), "Renommé", "nouvelle desc");

        assertThat(renamed.id()).isEqualTo(saved.id());
        assertThat(renamed.name()).isEqualTo("Renommé");
        assertThat(renamed.description()).isEqualTo("nouvelle desc");
        assertThat(renamed.createdAt()).isEqualTo(saved.createdAt());
        assertThat(store.read(saved.id()).types()).containsExactly(facture());
    }

    @Test
    void renamingToANameAlreadyTakenThrowsAndChangesNothing(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetContent content = new PresetContent(List.of(), List.of(), List.of(), List.of());
        store.save("Premier", null, content);
        PresetSummary second = store.save("Second", null, content);

        assertThatThrownBy(() -> store.rename(second.id(), "Premier", null))
                .isInstanceOf(DuplicatePresetNameException.class);
        assertThat(store.read(second.id()).types()).isEmpty();
    }

    @Test
    void renamingAPresetToItsOwnCurrentNameIsAllowed(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetSummary saved = store.save("Mon preset", null, new PresetContent(List.of(), List.of(), List.of(), List.of()));

        PresetSummary renamed = store.rename(saved.id(), "Mon preset", "desc ajoutée");

        assertThat(renamed.description()).isEqualTo("desc ajoutée");
    }

    @Test
    void renamingABuiltInPresetThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));

        assertThatThrownBy(() -> store.rename("fixture-builtin", "Autre nom", null))
                .isInstanceOf(BuiltInPresetException.class);
    }

    @Test
    void renamingAnUnknownPresetThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));

        assertThatThrownBy(() -> store.rename("inconnu", "Autre nom", null))
                .isInstanceOf(PresetNotFoundException.class);
    }

    @Test
    void overwritingAPersonalPresetReplacesItsContentUnderTheSameIdNameAndDescription(@TempDir Path tempDir)
            throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetSummary saved = store.save("Mon preset", "desc",
                new PresetContent(List.of(facture()), List.of(), List.of(), List.of()));
        Type salaire = new Type("salaire", "Salaire", null, new KeywordMatch(List.of("salaire"), MatchMode.ANY),
                List.of(), null, List.of(), true);

        PresetSummary overwritten = store.overwrite(saved.id(), new PresetContent(List.of(salaire), List.of(), List.of(), List.of()));

        assertThat(overwritten.id()).isEqualTo(saved.id());
        assertThat(overwritten.name()).isEqualTo("Mon preset");
        assertThat(overwritten.description()).isEqualTo("desc");
        assertThat(store.read(saved.id()).types()).containsExactly(salaire);
    }

    @Test
    void overwritingABuiltInPresetThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));

        assertThatThrownBy(() -> store.overwrite("fixture-builtin", new PresetContent(List.of(), List.of(), List.of(), List.of())))
                .isInstanceOf(BuiltInPresetException.class);
    }

    @Test
    void overwritingAnUnknownPresetThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));

        assertThatThrownBy(() -> store.overwrite("inconnu", new PresetContent(List.of(), List.of(), List.of(), List.of())))
                .isInstanceOf(PresetNotFoundException.class);
    }

    @Test
    void deletingAPersonalPresetRemovesIt(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetSummary saved = store.save("Mon preset", null, new PresetContent(List.of(), List.of(), List.of(), List.of()));

        store.delete(saved.id());

        assertThat(store.list()).doesNotContain(saved);
        assertThatThrownBy(() -> store.read(saved.id())).isInstanceOf(PresetNotFoundException.class);
    }

    @Test
    void deletingABuiltInPresetThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));

        assertThatThrownBy(() -> store.delete("fixture-builtin")).isInstanceOf(BuiltInPresetException.class);
    }

    @Test
    void exportThenImportRoundTrips(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        PresetContent content = new PresetContent(List.of(facture()), List.of(), List.of(), List.of());
        PresetSummary original = store.save("Mon preset", "desc", content);

        byte[] zip = store.exportZip(original.id());
        store.delete(original.id());
        PresetSummary imported = store.importZip(new ByteArrayInputStream(zip));

        assertThat(imported.name()).isEqualTo("Mon preset");
        assertThat(imported.description()).isEqualTo("desc");
        assertThat(store.read(imported.id()).types()).containsExactly(facture());
    }

    @Test
    void importingAnArchiveWithoutManifestThrows(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        byte[] zip = zipOf(Map.of("types.yaml", "[]".getBytes()));

        assertThatThrownBy(() -> store.importZip(new ByteArrayInputStream(zip)))
                .isInstanceOf(InvalidPresetArchiveException.class);
    }

    @Test
    void importingAnInconsistentArchiveThrowsAndSavesNothing(@TempDir Path tempDir) throws IOException {
        FilesystemPresetStore store = new FilesystemPresetStore(tempDir.resolve("presets"));
        byte[] zip = zipOf(Map.of(
                "manifest.yaml", "name: \"Cassé\"\ndescription: null\n".getBytes(),
                "rules.yaml", ("- id: \"r\"\n  name: \"R\"\n  description: null\n  typeIds: []\n"
                        + "  additionalCategoryIds: []\n  path: \"../../etc\"\n  fileNameTemplate: null\n"
                        + "  preferredDateLabels: []\n  active: true\n").getBytes()));

        assertThatThrownBy(() -> store.importZip(new ByteArrayInputStream(zip)))
                .isInstanceOf(InvalidDefinitionException.class);
        assertThat(store.list()).noneMatch(preset -> "casse".equals(preset.id()));
    }

    private static Type facture() {
        return new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
    }

    private static byte[] zipOf(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }
}
