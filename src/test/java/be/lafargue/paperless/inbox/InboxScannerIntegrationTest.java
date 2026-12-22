package be.lafargue.paperless.inbox;

import be.lafargue.paperless.core.document.UnsupportedFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InboxScannerIntegrationTest {

    private static final Duration STABLE_DELAY = Duration.ofSeconds(5);
    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");

    private final IgnoreMatcher ignoreMatcher = new IgnoreMatcher(
            List.of(".*", "._*", "@eaDir", "#recycle", "Thumbs.db", "desktop.ini"));

    @Test
    void fileIsAbsentThenPresentOnceStable(@TempDir Path tempDir) throws IOException {
        InboxScanner scanner = scannerOn(tempDir);
        write(tempDir.resolve("facture.pdf"), "a");

        scanner.scan(T0);
        assertThat(scanner.currentDocuments()).isEmpty();

        scanner.scan(T0.plusSeconds(5));
        assertThat(scanner.currentDocuments())
                .extracting(InboxDocument::fileName)
                .containsExactly("facture.pdf");
    }

    @Test
    void sizeChangeBetweenTicksDelaysAppearance(@TempDir Path tempDir) throws IOException {
        InboxScanner scanner = scannerOn(tempDir);
        Path file = tempDir.resolve("facture.pdf");
        write(file, "a");

        scanner.scan(T0);
        write(file, "a-grown-a-lot-bigger");
        scanner.scan(T0.plusSeconds(5));

        assertThat(scanner.currentDocuments()).isEmpty();

        scanner.scan(T0.plusSeconds(10));
        assertThat(scanner.currentDocuments())
                .extracting(InboxDocument::fileName)
                .containsExactly("facture.pdf");
    }

    @Test
    void stableHeicAppearsAsUnsupported(@TempDir Path tempDir) throws IOException {
        InboxScanner scanner = scannerOn(tempDir);
        write(tempDir.resolve("photo.heic"), "a");

        scanner.scan(T0);
        scanner.scan(T0.plusSeconds(5));

        assertThat(scanner.currentDocuments()).hasSize(1);
        assertThat(scanner.currentDocuments().getFirst().format()).isInstanceOf(UnsupportedFormat.class);
    }

    @Test
    void ignoredFileNeverAppearsRegardlessOfStability(@TempDir Path tempDir) throws IOException {
        InboxScanner scanner = scannerOn(tempDir);
        write(tempDir.resolve(".DS_Store"), "junk");

        scanner.scan(T0);
        scanner.scan(T0.plusSeconds(5));
        scanner.scan(T0.plusSeconds(50));

        assertThat(scanner.currentDocuments()).isEmpty();
    }

    private InboxScanner scannerOn(Path root) throws IOException {
        FilesystemInboxFiles files = new FilesystemInboxFiles(root, ignoreMatcher);
        return new InboxScanner(files, new StabilityTracker(STABLE_DELAY));
    }

    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
