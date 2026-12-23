package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.document.UnsupportedFormat;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import be.lafargue.paperless.storage.UserChoices;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExtractionProgressBroadcasterTest {

    private final InboxScanner scanner = mock(InboxScanner.class);
    private final AnalysisStore analysisStore = mock(AnalysisStore.class);
    private final ExtractionProgressBroadcaster broadcaster =
            new ExtractionProgressBroadcaster(scanner, analysisStore);

    @Test
    void countsExtractedAndErroredAsAnalysedButNotPending() {
        InboxDocument a = supported("a.pdf", "hash-a");
        InboxDocument b = supported("b.pdf", "hash-b");
        InboxDocument c = supported("c.pdf", "hash-c");
        when(scanner.currentDocuments()).thenReturn(List.of(a, b, c));
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(analysis("hash-a", AnalysisStatus.EXTRACTED)));
        when(analysisStore.find("hash-b")).thenReturn(Optional.of(analysis("hash-b", AnalysisStatus.ERROR)));
        when(analysisStore.find("hash-c")).thenReturn(Optional.empty());

        assertThat(broadcaster.computeMessage()).isEqualTo("2 sur 3 analysés");
    }

    @Test
    void ignoresUnsupportedDocumentsInTheCount() {
        InboxDocument supported = supported("a.pdf", "hash-a");
        InboxDocument unsupported = new InboxDocument(
                Path.of("photo.heic"), new UnsupportedFormat("raison"), "hash-b");
        when(scanner.currentDocuments()).thenReturn(List.of(supported, unsupported));
        when(analysisStore.find("hash-a")).thenReturn(Optional.empty());

        assertThat(broadcaster.computeMessage()).isEqualTo("0 sur 1 analysés");
    }

    @Test
    void zeroOutOfZeroWhenInboxIsEmpty() {
        when(scanner.currentDocuments()).thenReturn(List.of());

        assertThat(broadcaster.computeMessage()).isEqualTo("0 sur 0 analysés");
    }

    private static InboxDocument supported(String name, String hash) {
        return new InboxDocument(Path.of(name), new SupportedFormat(DocumentFormat.PDF), hash);
    }

    private static StoredAnalysis analysis(String hash, AnalysisStatus status) {
        return new StoredAnalysis(1, "x.pdf", hash, status, null, null, null, UserChoices.empty());
    }
}
