package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.detection.TagChoice;
import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.document.UnsupportedFormat;
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.Word;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.extraction.ExtractionQueue;
import be.lafargue.paperless.extraction.ExtractionTask;
import be.lafargue.paperless.extraction.TesseractAvailabilityChecker;
import be.lafargue.paperless.extraction.TesseractStatus;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.inbox.PathEscapesInboxException;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import be.lafargue.paperless.storage.UsageStore;
import be.lafargue.paperless.storage.ValidatedCountStore;
import be.lafargue.paperless.storage.UserChoices;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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

    @MockitoBean
    private DefinitionsStore definitionsStore;

    @MockitoBean
    private UsageStore usageStore;

    @MockitoBean
    private ValidatedCountStore validatedCountStore;

    @BeforeEach
    void stubTesseractAsAvailable() {
        when(tesseractAvailabilityChecker.currentStatus()).thenReturn(new TesseractStatus(true, List.of(), null));
        when(definitionsStore.lastReloadErrors()).thenReturn(java.util.Map.of());
        when(definitionsStore.current())
                .thenReturn(new be.lafargue.paperless.core.definitions.Definitions(List.of(), List.of(), List.of(), List.of()));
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
    void withoutAnyLanguageChoiceThePageIsInFrenchByDefault() throws Exception {
        when(scanner.currentDocuments()).thenReturn(List.of());

        mockMvc.perform(get("/inbox"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Réinitialiser toutes les statistiques")));
    }

    @Test
    void switchingLanguageViaQueryParamRendersThePageInThatLanguageAndSetsACookie() throws Exception {
        when(scanner.currentDocuments()).thenReturn(List.of());

        mockMvc.perform(get("/inbox").param("lang", "nl"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie()
                        .value("paperless-lang", "nl"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Alle statistieken resetten")));
    }

    @Test
    void aPreviouslySetLanguageCookieIsRememberedWithoutNeedingTheQueryParamAgain() throws Exception {
        when(scanner.currentDocuments()).thenReturn(List.of());

        mockMvc.perform(get("/inbox").cookie(new jakarta.servlet.http.Cookie("paperless-lang", "en")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Reset all statistics")));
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
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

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
    void validatingWithANextDocumentRedirectsWithTheArchivedPathAsAToastQueryParam() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        InboxDocument nextDocument = new InboxDocument(Path.of("salaire.pdf"), new SupportedFormat(DocumentFormat.PDF), "hash-salaire");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        when(scanner.currentDocuments()).thenReturn(List.of(document, nextDocument));
        when(validationService.summarize(document))
                .thenReturn(summaryFor(Path.of("habitations/rue-de-la-paix/energie/engie/facture.pdf")));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/validate", documentId))
                .andExpect(status().isOk())
                .andExpect(header().string("HX-Redirect", org.hamcrest.Matchers.containsString(
                        "validatedPath=habitations%2Frue-de-la-paix%2Fenergie%2Fengie%2Ffacture.pdf")));

        verify(validationService).validate(document);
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
    void documentPageShowsDetectedTypeCandidateAfterExtraction() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new be.lafargue.paperless.core.definitions.Definitions(List.of(facture), List.of(), List.of(), List.of()));
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(extractedAnalysis("hash-pdf", "facture", null)));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Facture")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("facture")));
    }

    @Test
    void chosenTypeOverridesDetectionPreselection() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Type autre = new Type("autre", "Autre", null, new KeywordMatch(List.of("xyz"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new be.lafargue.paperless.core.definitions.Definitions(List.of(facture, autre), List.of(), List.of(), List.of()));
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(extractedAnalysis("hash-pdf", "facture", "autre")));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("value=\"autre\" selected=\"selected\"")));
    }

    @Test
    void choosingATypePersistsItOnTheAnalysis() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = extractedAnalysis("hash-pdf", "facture", null);
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/type", documentId).param("typeId", "autre"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/inbox/" + documentId));

        verify(analysisStore).save(analysis.withChosenTypeId("autre"));
    }

    @Test
    void resettingTypeChoiceClearsIt() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = extractedAnalysis("hash-pdf", "facture", "autre");
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/type/reset", documentId))
                .andExpect(status().is3xxRedirection());

        verify(analysisStore).save(analysis.withChosenTypeId(null));
    }

    @Test
    void documentPageShowsRuleCandidate() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        be.lafargue.paperless.core.definitions.Rule rule = new be.lafargue.paperless.core.definitions.Rule(
                "r-facture", "Facture Engie", null, List.of("facture"), List.of(), "divers/{type}", null, null, true);
        when(definitionsStore.current())
                .thenReturn(new be.lafargue.paperless.core.definitions.Definitions(List.of(facture), List.of(), List.of(), List.of(rule)));
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(extractedAnalysis("hash-pdf", "facture", null)));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Facture Engie")));
    }

    @Test
    void choosingARuleOutsideCandidatesIsStoredAsFreeChoice() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        when(definitionsStore.current())
                .thenReturn(new be.lafargue.paperless.core.definitions.Definitions(List.of(), List.of(), List.of(), List.of()));
        StoredAnalysis analysis = extractedAnalysis("hash-pdf", "facture", null);
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/rule", documentId).param("ruleId", "r-autre"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/inbox/" + documentId));

        verify(analysisStore).save(analysis.withChosenRuleId("r-autre", true));
    }

    @Test
    void choosingNoRuleIsRespected() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = extractedAnalysis("hash-pdf", "facture", null);
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/rule/none", documentId))
                .andExpect(status().is3xxRedirection());

        verify(analysisStore).save(analysis.withNoRuleChosen());
    }

    @Test
    void resettingRuleChoiceClearsIt() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = extractedAnalysis("hash-pdf", "facture", null).withNoRuleChosen();
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/rule/reset", documentId))
                .andExpect(status().is3xxRedirection());

        verify(analysisStore).save(analysis.withRuleChoiceReset());
    }

    private static StoredAnalysis extractedAnalysis(String hash, String word, String chosenTypeId) {
        ExtractedText text = new ExtractedText(List.of(
                new Page(0, false, List.of(new Word(word, word, new NormalizedRect(0.1, 0.1, 0.3, 0.15), 1.0)))));
        return new StoredAnalysis(1, "facture.pdf", hash, AnalysisStatus.EXTRACTED, text,
                Instant.parse("2026-12-22T10:00:00Z"), null, UserChoices.empty().withChosenTypeId(chosenTypeId));
    }

    @Test
    void otherActiveTypesAreListedAlphabeticallyInTheCombobox() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        Type zebra = new Type("zebra", "Zebra", null,
                new KeywordMatch(List.of("inconnu"), MatchMode.ANY), List.of(), null, List.of(), true);
        Type alpha = new Type("alpha", "Alpha", null,
                new KeywordMatch(List.of("inconnu"), MatchMode.ANY), List.of(), null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(zebra, alpha), List.of(), List.of(), List.of()));
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(extractedAnalysis("hash-pdf", "facture", null)));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        String body = mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        org.junit.jupiter.api.Assertions.assertTrue(body.indexOf("Alpha") < body.indexOf("Zebra"),
                "Alpha (ordre alphabétique) devrait précéder Zebra dans la liste des autres types");
    }

    @Test
    void onlyCategoriesRequestedByTheTypeOrTheRuleAreShown() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));

        Category personne = new Category("personne", "Personne", null, "#f97316", true);
        Category employeur = new Category("employeur", "Employeur", null, "#3b82f6", true);
        Category habitation = new Category("habitation", "Habitation", null, "#22c55e", true);
        Category emetteur = new Category("emetteur", "Emetteur", null, "#a855f7", true);
        Category vehicule = new Category("vehicule", "Vehicule", null, "#ef4444", true);
        Type ficheDePaie = new Type("fiche-de-paie", "Fiche de paie", null,
                new KeywordMatch(List.of("fiche"), MatchMode.ANY), List.of("personne", "employeur"),
                "{annee}-{mois}_{type}_{personne}_{employeur}", List.of(), true);
        Rule rule = new Rule("r-fiche", "Fiche de paie", null, List.of("fiche-de-paie"), List.of(),
                "Personnes/{personne}/emploi/fiche-de-paie/{annee}", null, List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(ficheDePaie),
                List.of(personne, employeur, habitation, emetteur, vehicule), List.of(), List.of(rule)));
        when(analysisStore.find("hash-pdf"))
                .thenReturn(Optional.of(extractedAnalysis("hash-pdf", "rien", "fiche-de-paie")));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        String body = mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        org.hamcrest.MatcherAssert.assertThat(body, org.hamcrest.Matchers.containsString("Personne"));
        org.hamcrest.MatcherAssert.assertThat(body, org.hamcrest.Matchers.containsString("Employeur"));
        org.hamcrest.MatcherAssert.assertThat(body, org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Habitation")));
        org.hamcrest.MatcherAssert.assertThat(body, org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Emetteur")));
        org.hamcrest.MatcherAssert.assertThat(body, org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Vehicule")));
    }

    @Test
    void categoriesInheritedFromOtherTypesOfAMultiTypeRuleAreNotShownUnlessInThePathOrFileName() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));

        Category habitation = new Category("habitation", "Habitation", null, "#22c55e", true);
        Category vehicule = new Category("vehicule", "Vehicule", null, "#ef4444", true);
        Type facture = new Type("facture", "Facture", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
        // Ce type n'est pas celui retenu pour ce document, mais partage la même règle (ex. §3.4
        // "Gaz Engie" : facture + avis d'échéance vers le même chemin). Sa catégorie demandée
        // (vehicule) ne doit pas apparaître pour autant.
        Type avisEcheance = new Type("avis-echeance", "Avis d'echeance", null,
                new KeywordMatch(List.of("echeance"), MatchMode.ANY), List.of("vehicule"), "{vehicule}", List.of(), true);
        Rule rule = new Rule("r-gaz", "Gaz Engie", null, List.of("facture", "avis-echeance"), List.of("habitation"),
                "habitations/{habitation}/energie/gaz", null, List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture, avisEcheance),
                List.of(habitation, vehicule), List.of(), List.of(rule)));
        when(analysisStore.find("hash-pdf"))
                .thenReturn(Optional.of(extractedAnalysis("hash-pdf", "rien", "facture")));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        String body = mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        org.hamcrest.MatcherAssert.assertThat(body, org.hamcrest.Matchers.containsString("Habitation"));
        org.hamcrest.MatcherAssert.assertThat(body, org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Vehicule")));
    }

    @Test
    void documentPageShowsTheChosenRuleDescription() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        Type ficheDePaie = new Type("fiche-de-paie", "Fiche de paie", null,
                new KeywordMatch(List.of("fiche"), MatchMode.ANY), List.of(), null, List.of(), true);
        Rule rule = new Rule("r-fiche", "Fiche de paie Acme", "Paie mensuelle, employeur Acme",
                List.of("fiche-de-paie"), List.of(), "divers", null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(ficheDePaie), List.of(), List.of(), List.of(rule)));
        when(analysisStore.find("hash-pdf"))
                .thenReturn(Optional.of(extractedAnalysis("hash-pdf", "rien", "fiche-de-paie")));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Paie mensuelle, employeur Acme")));
    }

    @Test
    void documentPageShowsTheChosenTypeDescription() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        Type ficheDePaie = new Type("fiche-de-paie", "Fiche de paie", "Paie mensuelle versée par l'employeur",
                new KeywordMatch(List.of("fiche"), MatchMode.ANY), List.of(), null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(ficheDePaie), List.of(), List.of(), List.of()));
        when(analysisStore.find("hash-pdf"))
                .thenReturn(Optional.of(extractedAnalysis("hash-pdf", "rien", "fiche-de-paie")));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Paie mensuelle versée par l&#39;employeur")));
    }

    @Test
    void documentPageWithAValidatedPathParamShowsAConfirmationToast() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId).param("validatedPath", "habitations/engie/facture.pdf"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("habitations/engie/facture.pdf")));
    }

    @Test
    void documentPageWithoutAValidatedPathParamShowsNoToast() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Document validé"))));
    }

    @Test
    void documentPageShowsDetectedDateCandidate() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysisWithDateCandidate("hash-pdf", null, null)));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2023-04-17")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Date")));
    }

    @Test
    void dateCandidatesAreListedInChronologicalOrderRegardlessOfDocumentOrder() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        // L'échéance (juin, plus tardive) apparaît en premier dans le document, la date de facture
        // (avril, plus ancienne) en second : l'affichage doit trier par date, pas par ordre de
        // lecture (contrairement à la présélection par défaut, qui reste "la première du document").
        ExtractedText text = new ExtractedText(List.of(
                new Page(0, false, List.of(
                        new Word("Echeance:", "echeance", new NormalizedRect(0.10, 0.10, 0.20, 0.12), 1.0),
                        new Word("01/06/2023", "01062023", new NormalizedRect(0.25, 0.10, 0.40, 0.12), 1.0),
                        new Word("Facture:", "facture", new NormalizedRect(0.10, 0.20, 0.20, 0.22), 1.0),
                        new Word("17/04/2023", "17042023", new NormalizedRect(0.25, 0.20, 0.40, 0.22), 1.0)))));
        StoredAnalysis analysis = new StoredAnalysis(1, "facture.pdf", "hash-pdf", AnalysisStatus.EXTRACTED, text,
                Instant.parse("2026-12-22T10:00:00Z"), null, UserChoices.empty());
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        String body = mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Restreint à la balise du combobox lui-même (rendue en <select> natif par Shadleaf) : le
        // reste de la page (surlignage, texte extrait) répète les mêmes dates dans l'ordre du
        // document, sans rapport avec ce tri.
        int comboboxStart = body.indexOf("id=\"date-combobox\"");
        int comboboxEnd = body.indexOf("</select>", comboboxStart);
        String comboboxMarkup = body.substring(comboboxStart, comboboxEnd);

        org.junit.jupiter.api.Assertions.assertTrue(
                comboboxMarkup.indexOf("2023-04-17") < comboboxMarkup.indexOf("2023-06-01"),
                "17/04/2023 (plus ancienne) devrait précéder 01/06/2023 dans la liste triée par date");
    }

    @Test
    void choosingADateCandidatePersistsItOnTheAnalysis() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = analysisWithDateCandidate("hash-pdf", null, null);
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/date", documentId)
                        .param("choice", "2023-04-17~Date"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/inbox/" + documentId));

        verify(analysisStore).save(analysis.withChosenDate(LocalDate.of(2023, 4, 17), "Date"));
    }

    @Test
    void enteringADateManuallyStoresNoLabel() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = analysisWithDateCandidate("hash-pdf", null, null);
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/date", documentId)
                        .param("choice", "2023-06-01"))
                .andExpect(status().is3xxRedirection());

        verify(analysisStore).save(analysis.withChosenDate(LocalDate.of(2023, 6, 1), null));
    }

    @Test
    void resettingDateChoiceClearsIt() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = analysisWithDateCandidate("hash-pdf", LocalDate.of(2023, 6, 1), null);
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/date/reset", documentId))
                .andExpect(status().is3xxRedirection());

        verify(analysisStore).save(analysis.withDateChoiceReset());
    }

    private static StoredAnalysis analysisWithDateCandidate(String hash, LocalDate chosenDate, String chosenDateLabel) {
        ExtractedText text = new ExtractedText(List.of(
                new Page(0, false, List.of(
                        new Word("Date:", "date", new NormalizedRect(0.10, 0.10, 0.20, 0.12), 1.0),
                        new Word("17/04/2023", "17042023", new NormalizedRect(0.25, 0.10, 0.40, 0.12), 1.0)))));
        UserChoices choices = UserChoices.empty().withChosenDate(chosenDate, chosenDateLabel);
        return new StoredAnalysis(1, "facture.pdf", hash, AnalysisStatus.EXTRACTED, text,
                Instant.parse("2026-12-22T10:00:00Z"), null, choices);
    }

    @Test
    void documentPageShowsDetectedTagCandidate() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        Category personne = new Category("personne", "Personne", null, null, true);
        Tag jean = new Tag("jean", "Jean", null, "personne", new KeywordMatch(List.of("jean"), MatchMode.ANY), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(), List.of(personne), List.of(jean), List.of()));
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysisWithTagCandidate("hash-pdf", null)));
        when(validationService.summarize(document)).thenReturn(summaryFor(Path.of("divers/a-classer/facture.pdf")));

        mockMvc.perform(get("/inbox/{id}", documentId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Personne")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Jean")));
    }

    @Test
    void choosingATagCandidatePersistsItOnTheAnalysis() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = analysisWithTagCandidate("hash-pdf", null);
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/tags/{categoryId}", documentId, "personne")
                        .param("tagId", "jean"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/inbox/" + documentId));

        verify(analysisStore).save(analysis.withTagChoice("personne", TagChoice.ofTag("jean")));
    }

    @Test
    void enteringFreeTextStoresItForTheCategory() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = analysisWithTagCandidate("hash-pdf", null);
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/tags/{categoryId}", documentId, "personne")
                        .param("value", "Jeanne"))
                .andExpect(status().is3xxRedirection());

        verify(analysisStore).save(analysis.withTagChoice("personne", TagChoice.ofFreeText("Jeanne")));
    }

    @Test
    void resettingTagChoiceClearsIt() throws Exception {
        Path relativePath = Path.of("facture.pdf");
        InboxDocument document = new InboxDocument(relativePath, new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        String documentId = DocumentId.encode(relativePath);
        when(scanner.find(relativePath)).thenReturn(Optional.of(document));
        StoredAnalysis analysis = analysisWithTagCandidate("hash-pdf", TagChoice.ofTag("jean"));
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(analysis));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/inbox/{id}/tags/{categoryId}/reset", documentId, "personne"))
                .andExpect(status().is3xxRedirection());

        verify(analysisStore).save(analysis.withTagChoiceReset("personne"));
    }

    private static ValidationService.DocumentSummary summaryFor(Path relativePath) {
        return new ValidationService.DocumentSummary(false, null, null, 0,
                new ValidationService.NamingWarnings(false, false, List.of()), relativePath, Map.of());
    }

    private static StoredAnalysis analysisWithTagCandidate(String hash, TagChoice chosenTagChoice) {
        ExtractedText text = new ExtractedText(List.of(
                new Page(0, false, List.of(new Word("jean", "jean", new NormalizedRect(0.1, 0.1, 0.3, 0.15), 1.0)))));
        UserChoices choices = chosenTagChoice == null
                ? UserChoices.empty()
                : UserChoices.empty().withTagChoice("personne", chosenTagChoice);
        return new StoredAnalysis(1, "facture.pdf", hash, AnalysisStatus.EXTRACTED, text,
                Instant.parse("2026-12-22T10:00:00Z"), null, choices);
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

    @Test
    void indexDisplaysTheValidatedCount() throws Exception {
        when(scanner.currentDocuments()).thenReturn(List.of());
        when(validatedCountStore.count()).thenReturn(42);

        mockMvc.perform(get("/inbox"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("42")));
    }

    @Test
    void resettingOnlyUsageStatsLeavesTheValidatedCountAlone() throws Exception {
        mockMvc.perform(post("/inbox/reset-all-stats").param("usage", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inbox"));

        verify(validatedCountStore, never()).reset();
    }

    @Test
    void resettingOnlyTheValidatedCountLeavesUsageStatsAlone() throws Exception {
        mockMvc.perform(post("/inbox/reset-all-stats").param("validated", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inbox"));

        verify(validatedCountStore).reset();
        verify(usageStore, never()).reset(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void resettingBothResetsUsageStatsAndTheValidatedCount() throws Exception {
        Type facture = new Type("facture", "Facture", null,
                new be.lafargue.paperless.core.definitions.KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new be.lafargue.paperless.core.definitions.Definitions(List.of(facture), List.of(),
                        List.of(), List.of()));

        mockMvc.perform(post("/inbox/reset-all-stats").param("usage", "true").param("validated", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inbox"));

        verify(usageStore).reset("facture");
        verify(validatedCountStore).reset();
    }
}
