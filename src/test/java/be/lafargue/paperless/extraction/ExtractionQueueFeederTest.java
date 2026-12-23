package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.document.UnsupportedFormat;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import be.lafargue.paperless.storage.UserChoices;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExtractionQueueFeederTest {

    private final ExtractionQueue queue = mock(ExtractionQueue.class);
    private final ExtractionTask task = mock(ExtractionTask.class);
    private final AnalysisStore analysisStore = mock(AnalysisStore.class);
    private final ExtractionProgressBroadcaster broadcaster = mock(ExtractionProgressBroadcaster.class);
    private final ExtractionQueueFeeder feeder = new ExtractionQueueFeeder(queue, task, analysisStore, broadcaster);

    @Test
    void submitsDocumentWithNoAnalysisAtAll() {
        InboxDocument document = supported("facture.pdf", "hash-a");
        when(analysisStore.find("hash-a")).thenReturn(Optional.empty());

        feeder.onScanCompleted(List.of(document));

        verify(queue).submit(eq("hash-a"), any());
    }

    @Test
    void doesNotResubmitAnExtractedDocument() {
        InboxDocument document = supported("facture.pdf", "hash-a");
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(analysis("hash-a", AnalysisStatus.EXTRACTED)));

        feeder.onScanCompleted(List.of(document));

        verify(queue, never()).submit(eq("hash-a"), any());
    }

    @Test
    void doesNotAutomaticallyRetryAnErroredDocument() {
        InboxDocument document = supported("facture.pdf", "hash-a");
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(analysis("hash-a", AnalysisStatus.ERROR)));

        feeder.onScanCompleted(List.of(document));

        verify(queue, never()).submit(eq("hash-a"), any());
    }

    @Test
    void retriesAPendingDocument() {
        InboxDocument document = supported("facture.pdf", "hash-a");
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(analysis("hash-a", AnalysisStatus.PENDING)));

        feeder.onScanCompleted(List.of(document));

        verify(queue).submit(eq("hash-a"), any());
    }

    @Test
    void neverSubmitsAnUnsupportedDocument() {
        InboxDocument document = new InboxDocument(
                Path.of("photo.heic"), new UnsupportedFormat("raison"), "hash-b");

        feeder.onScanCompleted(List.of(document));

        verify(queue, never()).submit(any(), any());
    }

    @Test
    void notifiesProgressBroadcasterAfterEveryScan() {
        feeder.onScanCompleted(List.of());

        verify(broadcaster).notifyChanged();
    }

    private static InboxDocument supported(String name, String hash) {
        return new InboxDocument(Path.of(name), new SupportedFormat(DocumentFormat.PDF), hash);
    }

    private static StoredAnalysis analysis(String hash, AnalysisStatus status) {
        return new StoredAnalysis(1, "facture.pdf", hash, status, null, null, null, UserChoices.empty());
    }
}
