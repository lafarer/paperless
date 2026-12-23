package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExtractionTaskTest {

    private final InboxFiles inboxFiles = mock(InboxFiles.class);
    private final TextExtractor textExtractor = mock(TextExtractor.class);
    private final AnalysisStore analysisStore = mock(AnalysisStore.class);
    private final ExtractionProgressBroadcaster broadcaster = mock(ExtractionProgressBroadcaster.class);
    private final ExtractionTask task = new ExtractionTask(inboxFiles, textExtractor, analysisStore, broadcaster);

    @Test
    void savesExtractedAnalysisOnSuccess() throws Exception {
        InboxDocument document = supported("facture.pdf", "hash-a");
        InputStream content = new ByteArrayInputStream(new byte[0]);
        when(inboxFiles.openStream(Path.of("facture.pdf"))).thenReturn(content);
        ExtractedText extractedText = new ExtractedText(List.of());
        when(textExtractor.extract(eq(content), eq(DocumentFormat.PDF))).thenReturn(extractedText);

        task.run(document);

        verify(analysisStore).save(argThatMatches(a ->
                a.status() == AnalysisStatus.EXTRACTED
                        && a.contentHash().equals("hash-a")
                        && a.extractedText() == extractedText
                        && a.extractedAt() != null));
        verify(broadcaster).notifyChanged();
    }

    @Test
    void savesErrorAnalysisOnExtractionFailure() throws Exception {
        InboxDocument document = supported("facture.pdf", "hash-a");
        when(inboxFiles.openStream(Path.of("facture.pdf")))
                .thenReturn(new ByteArrayInputStream(new byte[0]));
        when(textExtractor.extract(any(), eq(DocumentFormat.PDF)))
                .thenThrow(new ExtractionFailedException("PDF corrompu"));

        task.run(document);

        verify(analysisStore).save(argThatMatches(a ->
                a.status() == AnalysisStatus.ERROR && "PDF corrompu".equals(a.errorMessage())));
        verify(broadcaster).notifyChanged();
    }

    @Test
    void leavesNothingSavedWhenTesseractIsUnavailable() throws Exception {
        InboxDocument document = supported("facture.pdf", "hash-a");
        when(inboxFiles.openStream(Path.of("facture.pdf")))
                .thenReturn(new ByteArrayInputStream(new byte[0]));
        when(textExtractor.extract(any(), eq(DocumentFormat.PDF)))
                .thenThrow(new TesseractUnavailableException("indisponible"));

        task.run(document);

        verify(analysisStore, never()).save(any());
        verify(broadcaster).notifyChanged();
    }

    private static InboxDocument supported(String name, String hash) {
        return new InboxDocument(Path.of(name), new SupportedFormat(DocumentFormat.PDF), hash);
    }

    private static StoredAnalysis argThatMatches(java.util.function.Predicate<StoredAnalysis> predicate) {
        return org.mockito.ArgumentMatchers.argThat(predicate::test);
    }
}
