package be.lafargue.paperless.inbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FilesystemInboxFilesTest {

    private final IgnoreMatcher ignoreMatcher = new IgnoreMatcher(
            List.of(".*", "._*", "@eaDir", "#recycle", "Thumbs.db", "desktop.ini"));

    @Test
    void createsRootIfAbsent(@TempDir Path tempDir) throws IOException {
        Path root = tempDir.resolve("inbox");

        new FilesystemInboxFiles(root, ignoreMatcher);

        assertThat(root).isDirectory();
    }

    @Test
    void listsFilesRecursivelyAcrossLevels(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("facture.pdf"), "a");
        write(tempDir.resolve("travail/fiche-de-paie.pdf"), "b");
        write(tempDir.resolve("travail/2026/bonus.pdf"), "c");

        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        assertThat(files.list())
                .extracting(InboxFileSnapshot::relativePath)
                .containsExactlyInAnyOrder(
                        Path.of("facture.pdf"),
                        Path.of("travail/fiche-de-paie.pdf"),
                        Path.of("travail/2026/bonus.pdf"));
    }

    @Test
    void ignoredFileAtRootIsAbsentFromList(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("facture.pdf"), "a");
        write(tempDir.resolve(".DS_Store"), "junk");

        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        assertThat(files.list())
                .extracting(InboxFileSnapshot::relativePath)
                .containsExactly(Path.of("facture.pdf"));
    }

    @Test
    void ignoredDirectoryIsPrunedEntirely(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("facture.pdf"), "a");
        write(tempDir.resolve("@eaDir/thumbnail.jpg"), "junk");
        write(tempDir.resolve("@eaDir/nested/deep.jpg"), "junk");

        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        assertThat(files.list())
                .extracting(InboxFileSnapshot::relativePath)
                .containsExactly(Path.of("facture.pdf"));
    }

    @Test
    void openStreamReturnsExactContent(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("facture.pdf"), "contenu-fictif");
        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        try (var in = files.openStream(Path.of("facture.pdf"))) {
            assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("contenu-fictif");
        }
    }

    @Test
    void deletingRootFileNeverDeletesRoot(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("facture.pdf"), "a");
        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        files.delete(Path.of("facture.pdf"));

        assertThat(tempDir).isDirectory();
        assertThat(tempDir.resolve("facture.pdf")).doesNotExist();
    }

    @Test
    void deletingLastFileInSubfolderRemovesEmptySubfolder(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("travail/fiche-de-paie.pdf"), "a");
        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        files.delete(Path.of("travail/fiche-de-paie.pdf"));

        assertThat(tempDir.resolve("travail")).doesNotExist();
    }

    @Test
    void deletingOneFileKeepsSubfolderIfAnotherFileRemains(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("travail/fiche-de-paie.pdf"), "a");
        write(tempDir.resolve("travail/autre.pdf"), "b");
        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        files.delete(Path.of("travail/fiche-de-paie.pdf"));

        assertThat(tempDir.resolve("travail")).isDirectory();
        assertThat(tempDir.resolve("travail/autre.pdf")).exists();
    }

    @Test
    void deletionCascadesUpUntilAnAncestorStillHasContent(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("travail/2026/mars/fiche.pdf"), "a");
        write(tempDir.resolve("travail/autre.pdf"), "b");
        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        files.delete(Path.of("travail/2026/mars/fiche.pdf"));

        assertThat(tempDir.resolve("travail/2026")).doesNotExist();
        assertThat(tempDir.resolve("travail")).isDirectory();
        assertThat(tempDir.resolve("travail/autre.pdf")).exists();
    }

    @Test
    void movingFileRemovesSourceAndPlacesBytesAtDestination(@TempDir Path tempDir) throws IOException {
        Path inboxRoot = tempDir.resolve("inbox");
        write(inboxRoot.resolve("facture.pdf"), "contenu-fictif");
        Path destination = tempDir.resolve("archive/divers/a-classer/facture.pdf");
        Files.createDirectories(destination.getParent());
        FilesystemInboxFiles files = new FilesystemInboxFiles(inboxRoot, ignoreMatcher);

        files.moveTo(Path.of("facture.pdf"), destination);

        assertThat(inboxRoot.resolve("facture.pdf")).doesNotExist();
        assertThat(Files.readString(destination)).isEqualTo("contenu-fictif");
    }

    @Test
    void movingLastFileInSubfolderRemovesEmptySubfolder(@TempDir Path tempDir) throws IOException {
        Path inboxRoot = tempDir.resolve("inbox");
        write(inboxRoot.resolve("travail/fiche-de-paie.pdf"), "a");
        Path destination = tempDir.resolve("archive/fiche-de-paie.pdf");
        Files.createDirectories(destination.getParent());
        FilesystemInboxFiles files = new FilesystemInboxFiles(inboxRoot, ignoreMatcher);

        files.moveTo(Path.of("travail/fiche-de-paie.pdf"), destination);

        assertThat(inboxRoot.resolve("travail")).doesNotExist();
    }

    @Test
    void pathEscapingRootIsRejectedAndSentinelFileIsUntouched(@TempDir Path tempDir) throws IOException {
        Path root = tempDir.resolve("inbox");
        Files.createDirectories(root);
        Path sentinel = tempDir.resolve("sentinel.txt");
        write(sentinel, "ne-pas-toucher");

        FilesystemInboxFiles files = new FilesystemInboxFiles(root, ignoreMatcher);

        assertThatThrownBy(() -> files.delete(Path.of("../sentinel.txt")))
                .isInstanceOf(PathEscapesInboxException.class);
        assertThat(sentinel).exists();
        assertThat(Files.readString(sentinel)).isEqualTo("ne-pas-toucher");
    }

    @Test
    void existsReturnsFalseForAbsentFile(@TempDir Path tempDir) throws IOException {
        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        assertThat(files.exists(Path.of("facture.pdf"))).isFalse();
    }

    @Test
    void existsReturnsTrueForRealFile(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("facture.pdf"), "a");
        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        assertThat(files.exists(Path.of("facture.pdf"))).isTrue();
    }

    @Test
    void prepareDestinationCreatesParentDirectories(@TempDir Path tempDir) throws IOException {
        FilesystemInboxFiles files = new FilesystemInboxFiles(tempDir, ignoreMatcher);

        Path destination = files.prepareDestination(Path.of("travail/fiche-de-paie.pdf"));

        assertThat(tempDir.resolve("travail")).isDirectory();
        assertThat(destination).isEqualTo(tempDir.toAbsolutePath().normalize().resolve("travail/fiche-de-paie.pdf"));
    }

    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
