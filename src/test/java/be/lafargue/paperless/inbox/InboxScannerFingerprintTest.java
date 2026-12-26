package be.lafargue.paperless.inbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class InboxScannerFingerprintTest {

    private static final Duration STABLE_DELAY = Duration.ofSeconds(5);
    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");

    private final IgnoreMatcher ignoreMatcher = new IgnoreMatcher(List.of(".*"));

    @Test
    void distinctFilesGetDistinctContentHashes(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("a.pdf"), "contenu A");
        write(tempDir.resolve("b.pdf"), "contenu B");
        CountingInboxFiles files = new CountingInboxFiles(new FilesystemInboxFiles(tempDir, ignoreMatcher));
        InboxScanner scanner = new InboxScanner(files, new StabilityTracker(STABLE_DELAY));

        scanner.scan(T0);
        scanner.scan(T0.plusSeconds(5));

        List<InboxDocument> documents = scanner.currentDocuments();
        assertThat(documents).hasSize(2);
        assertThat(documents.get(0).contentHash()).isNotEqualTo(documents.get(1).contentHash());
    }

    @Test
    void unchangedFileIsNotRehashedOnSubsequentScans(@TempDir Path tempDir) throws IOException {
        write(tempDir.resolve("a.pdf"), "contenu stable");
        CountingInboxFiles files = new CountingInboxFiles(new FilesystemInboxFiles(tempDir, ignoreMatcher));
        InboxScanner scanner = new InboxScanner(files, new StabilityTracker(STABLE_DELAY));

        scanner.scan(T0);
        scanner.scan(T0.plusSeconds(5));
        scanner.scan(T0.plusSeconds(10));
        scanner.scan(T0.plusSeconds(15));

        assertThat(files.openCount.get()).isEqualTo(1);
    }

    @Test
    void listenerIsNotifiedWithScanResult() throws IOException {
        List<List<InboxDocument>> received = new ArrayList<>();
        InboxFiles files = new InboxFiles() {
            @Override
            public List<InboxFileSnapshot> list() {
                return List.of();
            }

            @Override
            public InputStream openStream(Path relativePath) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void delete(Path relativePath) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void moveTo(Path relativePath, Path destination) {
                throw new UnsupportedOperationException();
            }

            @Override
            public boolean exists(Path relativePath) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Path prepareDestination(Path relativePath) {
                throw new UnsupportedOperationException();
            }
        };
        InboxScanner scanner = new InboxScanner(files, new StabilityTracker(STABLE_DELAY),
                List.of(received::add));

        scanner.scan(T0);

        assertThat(received).hasSize(1);
        assertThat(received.getFirst()).isEmpty();
    }

    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static final class CountingInboxFiles implements InboxFiles {
        private final InboxFiles delegate;
        private final AtomicInteger openCount = new AtomicInteger();

        private CountingInboxFiles(InboxFiles delegate) {
            this.delegate = delegate;
        }

        @Override
        public List<InboxFileSnapshot> list() {
            return delegate.list();
        }

        @Override
        public InputStream openStream(Path relativePath) throws IOException {
            openCount.incrementAndGet();
            return delegate.openStream(relativePath);
        }

        @Override
        public void delete(Path relativePath) throws IOException {
            delegate.delete(relativePath);
        }

        @Override
        public void moveTo(Path relativePath, Path destination) throws IOException {
            delegate.moveTo(relativePath, destination);
        }

        @Override
        public boolean exists(Path relativePath) {
            return delegate.exists(relativePath);
        }

        @Override
        public Path prepareDestination(Path relativePath) throws IOException {
            return delegate.prepareDestination(relativePath);
        }
    }
}
