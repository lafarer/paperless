package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.document.UnsupportedFormat;
import be.lafargue.paperless.extraction.ExtractionQueue;
import be.lafargue.paperless.extraction.ExtractionTask;
import be.lafargue.paperless.extraction.TesseractAvailabilityChecker;
import be.lafargue.paperless.extraction.TesseractStatus;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.inbox.PathEscapesInboxException;
import be.lafargue.paperless.storage.AnalysisStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InboxController.class)
class InboxControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InboxScanner scanner;

    @MockitoBean
    private InboxFiles inboxFiles;

    @MockitoBean
    private AnalysisStore analysisStore;

    @MockitoBean
    private ExtractionQueue extractionQueue;

    @MockitoBean
    private ExtractionTask extractionTask;

    @MockitoBean
    private TesseractAvailabilityChecker tesseractAvailabilityChecker;

    @MockitoBean
    private ValidationService validationService;

    @BeforeEach
    void stubTesseractAsAvailable() {
        when(tesseractAvailabilityChecker.currentStatus()).thenReturn(new TesseractStatus(true, List.of(), null));
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        PaperlessProperties paperlessProperties() {
            PaperlessProperties properties = new PaperlessProperties();
            properties.setInboxScanDelay(Duration.ofSeconds(5));
            return properties;
        }
    }

    @Test
    void fullPageRendersWithoutError() throws Exception {
        when(scanner.currentDocuments()).thenReturn(List.of());

        mockMvc.perform(get("/inbox"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("every 5s")));
    }

    @Test
    void documentsFragmentListsSupportedAndUnsupportedDocuments() throws Exception {
        InboxDocument supported = new InboxDocument(
                Path.of("travail/facture.pdf"), new SupportedFormat(DocumentFormat.PDF), "hash-facture");
        InboxDocument unsupported = new InboxDocument(
                Path.of("photo.heic"), new UnsupportedFormat("Format HEIC non pris en charge."), "hash-heic");
        when(scanner.currentDocuments()).thenReturn(List.of(supported, unsupported));

        mockMvc.perform(get("/inbox/documents"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("facture.pdf")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("travail")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("photo.heic")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Format HEIC non pris en charge")));
    }

    @Test
    void previewServesPdfBytesWithCorrectContentType() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        InputStream stream = new ByteArrayInputStream("contenu-pdf-fictif".getBytes(StandardCharsets.UTF_8));
        when(inboxFiles.openStream(relativePath)).thenReturn(stream);

        mockMvc.perform(get("/inbox/{id}/content", documentId))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes("contenu-pdf-fictif".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void previewOfUnsupportedDocumentIs404() throws Exception {
        Path relativePath = Path.of("photo.heic");
        InboxDocument document = new InboxDocument(relativePath, new UnsupportedFormat("raison"), "hash-unsupported");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));

        mockMvc.perform(get("/inbox/{id}/content", documentId))
                .andExpect(status().isNotFound());
    }

    @Test
    void previewOfUnknownDocumentIs404() throws Exception {
        String documentId = DocumentId.encode(Path.of("ne-pas-connu.pdf"));
        when(scanner.find(Path.of("ne-pas-connu.pdf"))).thenReturn(Optional.empty());

        mockMvc.perform(get("/inbox/{id}/content", documentId))
                .andExpect(status().isNotFound());
    }

    @Test
    void previewWithInvalidIdIs400() throws Exception {
        mockMvc.perform(get("/inbox/{id}/content", "not-a-valid-base64-id!!"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteRemovesFileAndRescans() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        when(scanner.currentDocuments()).thenReturn(List.of());

        mockMvc.perform(delete("/inbox/{id}", documentId).header("HX-Target", "inbox-list"))
                .andExpect(status().isOk());

        verify(inboxFiles).delete(eq(relativePath));
        verify(scanner).scan();
    }

    @Test
    void deleteOfUnknownDocumentIs404AndNeverTouchesDisk() throws Exception {
        String documentId = DocumentId.encode(Path.of("inconnu.pdf"));
        when(scanner.find(Path.of("inconnu.pdf"))).thenReturn(Optional.empty());

        mockMvc.perform(delete("/inbox/{id}", documentId))
                .andExpect(status().isNotFound());

        verify(inboxFiles, never()).delete(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void deleteRejectedByFilesystemAsPathEscapeIs400() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        org.mockito.Mockito.doThrow(new PathEscapesInboxException(relativePath))
                .when(inboxFiles).delete(relativePath);

        mockMvc.perform(delete("/inbox/{id}", documentId))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reanalyzeClearsAnalysisAndResubmitsToQueue() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/reanalyze", documentId))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/inbox/" + documentId));

        verify(analysisStore).delete("hash-pdf");
        verify(extractionQueue).submit(eq("hash-pdf"), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void reanalyzeOfUnknownDocumentIs404() throws Exception {
        String documentId = DocumentId.encode(Path.of("inconnu.pdf"));
        when(scanner.find(Path.of("inconnu.pdf"))).thenReturn(Optional.empty());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/reanalyze", documentId))
                .andExpect(status().isNotFound());

        verify(analysisStore, never()).delete(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void documentPageShowsProposedArchivePath() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        when(validationService.previewRelativePath(document)).thenReturn(Path.of("divers/a-classer/facture.pdf"));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("divers/a-classer/facture.pdf")));
    }

    @Test
    void validateMovesDocumentAndRescans() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        when(scanner.currentDocuments()).thenReturn(List.of());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/validate", documentId).header("HX-Target", "inbox-list"))
                .andExpect(status().isOk());

        verify(validationService).validate(document);
        verify(scanner).scan();
    }

    @Test
    void validateOfUnknownDocumentIs404() throws Exception {
        String documentId = DocumentId.encode(Path.of("inconnu.pdf"));
        when(scanner.find(Path.of("inconnu.pdf"))).thenReturn(Optional.empty());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/validate", documentId))
                .andExpect(status().isNotFound());

        verify(validationService, never()).validate(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void validateOfUnsupportedDocumentIs404() throws Exception {
        Path relativePath = Path.of("photo.heic");
        InboxDocument document = new InboxDocument(relativePath, new UnsupportedFormat("raison"), "hash-heic");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/validate", documentId))
                .andExpect(status().isNotFound());

        verify(validationService, never()).validate(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void tesseractRecheckTriggersImmediateCheckAndReturnsRefreshedList() throws Exception {
        when(scanner.currentDocuments()).thenReturn(List.of());
        when(tesseractAvailabilityChecker.recheckNow())
                .thenReturn(new TesseractStatus(true, List.of(), null));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/tesseract-recheck"))
                .andExpect(status().isOk());

        verify(tesseractAvailabilityChecker).recheckNow();
    }
}
