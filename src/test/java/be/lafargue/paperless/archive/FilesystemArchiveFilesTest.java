package be.lafargue.paperless.archive;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FilesystemArchiveFilesTest {

    @Test
    void createsRootIfAbsent(@TempDir Path tempDir) throws IOException {
        Path root = tempDir.resolve("archive");

        new FilesystemArchiveFiles(root);

        assertThat(root).isDirectory();
    }

    @Test
    void existsReturnsFalseForAbsentFile(@TempDir Path tempDir) throws IOException {
        FilesystemArchiveFiles files = new FilesystemArchiveFiles(tempDir);

        assertThat(files.exists(Path.of("divers/a-classer/facture.pdf"))).isFalse();
    }

    @Test
    void existsReturnsTrueForRealFile(@TempDir Path tempDir) throws IOException {
        Files.createDirectories(tempDir.resolve("divers/a-classer"));
        Files.writeString(tempDir.resolve("divers/a-classer/facture.pdf"), "a", StandardCharsets.UTF_8);
        FilesystemArchiveFiles files = new FilesystemArchiveFiles(tempDir);

        assertThat(files.exists(Path.of("divers/a-classer/facture.pdf"))).isTrue();
    }

    @Test
    void prepareDestinationCreatesParentDirectories(@TempDir Path tempDir) throws IOException {
        FilesystemArchiveFiles files = new FilesystemArchiveFiles(tempDir);

        Path destination = files.prepareDestination(Path.of("divers/a-classer/facture.pdf"));

        assertThat(tempDir.resolve("divers/a-classer")).isDirectory();
        assertThat(destination).isEqualTo(tempDir.toAbsolutePath().normalize().resolve("divers/a-classer/facture.pdf"));
    }

    @Test
    void pathEscapingRootIsRejected(@TempDir Path tempDir) throws IOException {
        Path root = tempDir.resolve("archive");
        Files.createDirectories(root);
        FilesystemArchiveFiles files = new FilesystemArchiveFiles(root);

        assertThatThrownBy(() -> files.prepareDestination(Path.of("../escaped.pdf")))
                .isInstanceOf(PathEscapesArchiveException.class);
    }

    @Test
    void openStreamReturnsExactContent(@TempDir Path tempDir) throws IOException {
        Files.createDirectories(tempDir.resolve("divers/a-classer"));
        Files.writeString(tempDir.resolve("divers/a-classer/facture.pdf"), "contenu-fictif", StandardCharsets.UTF_8);
        FilesystemArchiveFiles files = new FilesystemArchiveFiles(tempDir);

        try (var in = files.openStream(Path.of("divers/a-classer/facture.pdf"))) {
            assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("contenu-fictif");
        }
    }

    @Test
    void moveToSendsFileOutOfTheArchiveAndCleansUpEmptyFolders(@TempDir Path tempDir) throws IOException {
        Path archiveRoot = tempDir.resolve("archive");
        Files.createDirectories(archiveRoot.resolve("divers/a-classer"));
        Files.writeString(archiveRoot.resolve("divers/a-classer/facture.pdf"), "contenu-fictif", StandardCharsets.UTF_8);
        Path destination = tempDir.resolve("inbox/facture.pdf");
        Files.createDirectories(destination.getParent());
        FilesystemArchiveFiles files = new FilesystemArchiveFiles(archiveRoot);

        files.moveTo(Path.of("divers/a-classer/facture.pdf"), destination);

        assertThat(archiveRoot.resolve("divers/a-classer/facture.pdf")).doesNotExist();
        assertThat(archiveRoot.resolve("divers/a-classer")).doesNotExist();
        assertThat(Files.readString(destination)).isEqualTo("contenu-fictif");
    }
}
