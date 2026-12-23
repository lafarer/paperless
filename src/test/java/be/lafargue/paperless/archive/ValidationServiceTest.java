package be.lafargue.paperless.archive;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.storage.AnalysisStore;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ValidationServiceTest {

    private final InboxFiles inboxFiles = mock(InboxFiles.class);
    private final ArchiveFiles archiveFiles = mock(ArchiveFiles.class);
    private final AnalysisStore analysisStore = mock(AnalysisStore.class);
    private final ValidationService service = new ValidationService(inboxFiles, archiveFiles, analysisStore);

    @Test
    void validateMovesToDefaultFallbackPathAndDiscardsAnalysis() throws IOException {
        InboxDocument document = supported("Facture Électricité.pdf", "hash-a");
        Path destination = Path.of("/archive/divers/a-classer/facture-electricite.pdf");
        when(archiveFiles.prepareDestination(Path.of("divers/a-classer/facture-electricite.pdf")))
                .thenReturn(destination);

        service.validate(document);

        verify(archiveFiles).prepareDestination(Path.of("divers/a-classer/facture-electricite.pdf"));
        verify(inboxFiles).moveTo(Path.of("Facture Électricité.pdf"), destination);
        verify(analysisStore).delete("hash-a");
    }

    @Test
    void collisionOnDefaultNameAppendsSuffix() throws IOException {
        InboxDocument document = supported("facture.pdf", "hash-a");
        when(archiveFiles.exists(Path.of("divers/a-classer/facture.pdf"))).thenReturn(true);
        when(archiveFiles.exists(Path.of("divers/a-classer/facture_2.pdf"))).thenReturn(false);

        service.validate(document);

        verify(archiveFiles).prepareDestination(eq(Path.of("divers/a-classer/facture_2.pdf")));
        verify(inboxFiles).moveTo(eq(Path.of("facture.pdf")), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void previewRelativePathComputesWithoutMutatingAnything() throws IOException {
        InboxDocument document = supported("facture.pdf", "hash-a");

        Path preview = service.previewRelativePath(document);

        org.assertj.core.api.Assertions.assertThat(preview)
                .isEqualTo(Path.of("divers/a-classer/facture.pdf"));
        verifyNoInteractions(inboxFiles, analysisStore);
        verify(archiveFiles, never()).prepareDestination(org.mockito.ArgumentMatchers.any());
    }

    private static InboxDocument supported(String name, String hash) {
        return new InboxDocument(Path.of(name), new SupportedFormat(DocumentFormat.PDF), hash);
    }
}
