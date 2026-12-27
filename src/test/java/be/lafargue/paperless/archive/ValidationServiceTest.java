package be.lafargue.paperless.archive;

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
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.Word;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.ArchivingEntry;
import be.lafargue.paperless.storage.ArchivingHistoryStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import be.lafargue.paperless.storage.UsageStore;
import be.lafargue.paperless.storage.UserChoices;
import be.lafargue.paperless.storage.ValidatedCountStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
    private final DefinitionsStore definitionsStore = mock(DefinitionsStore.class);
    private final UsageStore usageStore = mock(UsageStore.class);
    private final ValidatedCountStore validatedCountStore = mock(ValidatedCountStore.class);
    private final ArchivingHistoryStore historyStore = mock(ArchivingHistoryStore.class);
    private final ValidationService service = new ValidationService(inboxFiles, archiveFiles, analysisStore,
            definitionsStore, usageStore, validatedCountStore, historyStore);

    @BeforeEach
    void noDefinitionsByDefault() {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));
    }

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
        verify(inboxFiles).moveTo(eq(Path.of("facture.pdf")), any());
    }

    @Test
    void previewRelativePathComputesWithoutMutatingAnything() throws IOException {
        InboxDocument document = supported("facture.pdf", "hash-a");

        Path preview = service.previewRelativePath(document);

        assertThat(preview).isEqualTo(Path.of("divers/a-classer/facture.pdf"));
        verifyNoInteractions(inboxFiles);
        verify(analysisStore, never()).save(any());
        verify(analysisStore, never()).delete(any());
        verify(archiveFiles, never()).prepareDestination(any());
    }

    @Test
    void resolvedTypeFeedsTheDefaultNameTemplateEvenWithoutARule() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture",
                UserChoices.empty().withChosenTypeId("facture"))));

        Path preview = service.previewRelativePath(document);

        assertThat(preview).isEqualTo(Path.of("divers/a-classer/facture.pdf"));
    }

    @Test
    void effectiveRuleDrivesPathAndFileName() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Rule rule = new Rule("r-facture", "Facture Engie", null, List.of("facture"), List.of(), "factures/{type}",
                "Acme_{type}", null, true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of(rule)));
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture",
                UserChoices.empty().withChosenTypeId("facture"))));

        Path preview = service.previewRelativePath(document);

        assertThat(preview).isEqualTo(Path.of("factures/facture/acme_facture.pdf"));
    }

    @Test
    void explicitNoRuleChoiceFallsBackToDefaultPathEvenWithACandidate() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Rule rule = new Rule("r-facture", "Facture Engie", null, List.of("facture"), List.of(), "factures/{type}",
                null, null, true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of(rule)));
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture",
                UserChoices.empty().withChosenTypeId("facture").withNoRuleChosen())));

        Path preview = service.previewRelativePath(document);

        assertThat(preview).isEqualTo(Path.of("divers/a-classer/facture.pdf"));
    }

    @Test
    void typesOwnFileNameTemplateAppliesWithoutAnEffectiveRule() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), "Scan_{type}", List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of()));
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture",
                UserChoices.empty().withChosenTypeId("facture"))));

        Path preview = service.previewRelativePath(document);

        assertThat(preview).isEqualTo(Path.of("divers/a-classer/scan_facture.pdf"));
    }

    @Test
    void resolvedCategoryFeedsItsSlugifiedNameToken() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Category vehicule = new Category("vehicule", "Véhicule", null, null, true);
        Rule rule = new Rule("r-facture", "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "vehicules/{vehicule}", null, null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture), List.of(vehicule), List.of(), List.of(rule)));
        UserChoices choices = UserChoices.empty().withChosenTypeId("facture")
                .withTagChoice("vehicule", TagChoice.ofFreeText("Kia EV6"));
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture", choices)));

        Path preview = service.previewRelativePath(document);

        assertThat(preview).isEqualTo(Path.of("vehicules/kia-ev6/facture.pdf"));
    }

    @Test
    void tokenNotDeclaredAsRequestedCategoryIsReportedAsMissingAndBreaksReadiness() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        // additionalCategoryIds vide : "vehicule" n'est pas déclaré alors que le chemin l'utilise —
        // reproduit le gabarit périmé (catégorie renommée, ou simplement jamais déclarée).
        Rule rule = new Rule("r-facture", "Facture véhicule", null, List.of("facture"), List.of(),
                "vehicules/{vehicule}", null, null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of(rule)));
        UserChoices choices = UserChoices.empty().withChosenTypeId("facture")
                .withChosenDate(LocalDate.of(2023, 4, 17), null);
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture", choices)));

        ValidationService.DocumentSummary summary = service.summarize(document);

        assertThat(summary.warnings().missingTokenNames()).containsExactly("vehicule");
        assertThat(summary.ready()).isFalse();
    }

    @Test
    void noEffectiveRuleReportsBothDefaultFallbacks() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of()));
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture",
                UserChoices.empty().withChosenTypeId("facture"))));

        ValidationService.DocumentSummary summary = service.summarize(document);

        assertThat(summary.warnings().usingDefaultPath()).isTrue();
        assertThat(summary.warnings().usingDefaultFileNameTemplate()).isTrue();
        assertThat(summary.ready()).isFalse();
    }

    @Test
    void fullyResolvedDocumentHasNoWarningsAndIsReady() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Category vehicule = new Category("vehicule", "Véhicule", null, null, true);
        Rule rule = new Rule("r-facture", "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "vehicules/{vehicule}", "Acme_{type}", null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture), List.of(vehicule), List.of(), List.of(rule)));
        UserChoices choices = UserChoices.empty().withChosenTypeId("facture")
                .withTagChoice("vehicule", TagChoice.ofFreeText("Kia EV6"))
                .withChosenDate(LocalDate.of(2023, 4, 17), null);
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture", choices)));

        ValidationService.DocumentSummary summary = service.summarize(document);

        assertThat(summary.warnings().isEmpty()).isTrue();
        assertThat(summary.ready()).isTrue();
    }

    @Test
    void validateRecordsUsageOfTypeRuleCategoryAndTag() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Category vehicule = new Category("vehicule", "Véhicule", null, null, true);
        Rule rule = new Rule("r-facture", "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "vehicules/{vehicule}", "Acme_{type}", null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture), List.of(vehicule), List.of(), List.of(rule)));
        UserChoices choices = UserChoices.empty().withChosenTypeId("facture")
                .withTagChoice("vehicule", TagChoice.ofTag("kia-ev6"))
                .withChosenDate(LocalDate.of(2023, 4, 17), null);
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture", choices)));

        service.validate(document);

        verify(usageStore).recordUsed("facture");
        verify(usageStore).recordUsed("r-facture");
        verify(usageStore).recordUsed("vehicule");
        verify(usageStore).recordUsed("kia-ev6");
    }

    @Test
    void validateRecordsCategoryUsageButNotTagWhenFreeTextIsChosen() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Category vehicule = new Category("vehicule", "Véhicule", null, null, true);
        Rule rule = new Rule("r-facture", "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "vehicules/{vehicule}", null, null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture), List.of(vehicule), List.of(), List.of(rule)));
        UserChoices choices = UserChoices.empty().withChosenTypeId("facture")
                .withTagChoice("vehicule", TagChoice.ofFreeText("Kia EV6"));
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture", choices)));

        service.validate(document);

        verify(usageStore).recordUsed("vehicule");
        verify(usageStore, never()).recordUsed("kia-ev6");
    }

    @Test
    void validateIncrementsTheValidatedCount() throws IOException {
        InboxDocument document = supported("facture.pdf", "hash-a");

        service.validate(document);

        verify(validatedCountStore).increment();
    }

    @Test
    void previewRelativePathDoesNotFailOnAnErroredAnalysisWithoutExtractedText() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(new StoredAnalysis(1, "scan001.pdf", "hash-a",
                AnalysisStatus.ERROR, null, null, "Lecture du PDF impossible", UserChoices.empty())));

        Path preview = service.previewRelativePath(document);

        assertThat(preview).isEqualTo(Path.of("divers/a-classer/scan001.pdf"));
    }

    @Test
    void validateRecordsAnArchivingEntryWithTheRecordedUsageIds() throws IOException {
        InboxDocument document = supported("scan001.pdf", "hash-a");
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Category vehicule = new Category("vehicule", "Véhicule", null, null, true);
        Tag kiaEv6 = new Tag("kia-ev6", "Kia EV6", null, "vehicule", new KeywordMatch(List.of("kia ev6"), MatchMode.ANY), true);
        Rule rule = new Rule("r-facture", "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "vehicules/{vehicule}", "Acme_{type}", null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture), List.of(vehicule), List.of(kiaEv6), List.of(rule)));
        UserChoices choices = UserChoices.empty().withChosenTypeId("facture")
                .withTagChoice("vehicule", TagChoice.ofTag("kia-ev6"))
                .withChosenDate(LocalDate.of(2023, 4, 17), null);
        when(analysisStore.find("hash-a")).thenReturn(Optional.of(extractedAnalysis("hash-a", "facture", choices)));
        Path destination = Path.of("/archive/vehicules/kia-ev6/acme_facture.pdf");
        when(archiveFiles.prepareDestination(Path.of("vehicules/kia-ev6/acme_facture.pdf"))).thenReturn(destination);

        service.validate(document);

        ArgumentCaptor<ArchivingEntry> captor = ArgumentCaptor.forClass(ArchivingEntry.class);
        verify(historyStore).record(captor.capture());
        ArchivingEntry entry = captor.getValue();
        assertThat(entry.originPath()).isEqualTo("scan001.pdf");
        assertThat(entry.archivePath()).isEqualTo("vehicules/kia-ev6/acme_facture.pdf");
        assertThat(entry.contentHash()).isEqualTo("hash-a");
        assertThat(entry.archivedAt()).isEqualTo(LocalDate.now());
        assertThat(entry.cancelled()).isFalse();
        assertThat(entry.recordedUsageIds()).containsExactly("facture", "r-facture", "vehicule", "kia-ev6");
    }

    @Test
    void cancelMovesFileBackToInboxAndDecrementsUsage() throws IOException {
        String hash = be.lafargue.paperless.inbox.Sha256
                .of(new ByteArrayInputStream("contenu".getBytes(StandardCharsets.UTF_8)));
        ArchivingEntry entry = new ArchivingEntry("entry-1", "facture.pdf", "divers/a-classer/facture.pdf",
                hash, LocalDate.now(), false, List.of("facture", "r-facture"));
        when(historyStore.find("entry-1")).thenReturn(Optional.of(entry));
        when(archiveFiles.exists(Path.of("divers/a-classer/facture.pdf"))).thenReturn(true);
        when(archiveFiles.openStream(Path.of("divers/a-classer/facture.pdf")))
                .thenReturn(new ByteArrayInputStream("contenu".getBytes(StandardCharsets.UTF_8)));
        Path destination = Path.of("/inbox/facture.pdf");
        when(inboxFiles.prepareDestination(Path.of("facture.pdf"))).thenReturn(destination);

        ValidationService.CancellationResult result = service.cancel("entry-1");

        assertThat(result).isEqualTo(ValidationService.CancellationResult.CANCELLED);
        verify(archiveFiles).moveTo(Path.of("divers/a-classer/facture.pdf"), destination);
        verify(historyStore).markCancelled("entry-1");
        verify(usageStore).decrement("facture");
        verify(usageStore).decrement("r-facture");
    }

    @Test
    void cancelOfAnUnknownEntryIsRefused() throws IOException {
        when(historyStore.find("unknown")).thenReturn(Optional.empty());

        ValidationService.CancellationResult result = service.cancel("unknown");

        assertThat(result).isEqualTo(ValidationService.CancellationResult.NOT_FOUND);
        verify(archiveFiles, never()).moveTo(any(), any());
        verify(historyStore, never()).markCancelled(any());
    }

    @Test
    void cancelOfAnAlreadyCancelledEntryIsRefused() throws IOException {
        ArchivingEntry entry = new ArchivingEntry("entry-1", "facture.pdf", "divers/a-classer/facture.pdf",
                "hash-a", LocalDate.now(), true, List.of());
        when(historyStore.find("entry-1")).thenReturn(Optional.of(entry));

        ValidationService.CancellationResult result = service.cancel("entry-1");

        assertThat(result).isEqualTo(ValidationService.CancellationResult.ALREADY_CANCELLED);
        verify(archiveFiles, never()).moveTo(any(), any());
        verify(historyStore, never()).markCancelled(any());
    }

    @Test
    void cancelIsRefusedWhenTheArchivedFileIsMissing() throws IOException {
        ArchivingEntry entry = new ArchivingEntry("entry-1", "facture.pdf", "divers/a-classer/facture.pdf",
                "hash-a", LocalDate.now(), false, List.of());
        when(historyStore.find("entry-1")).thenReturn(Optional.of(entry));
        when(archiveFiles.exists(Path.of("divers/a-classer/facture.pdf"))).thenReturn(false);

        ValidationService.CancellationResult result = service.cancel("entry-1");

        assertThat(result).isEqualTo(ValidationService.CancellationResult.FILE_MISSING);
        verify(archiveFiles, never()).moveTo(any(), any());
        verify(historyStore, never()).markCancelled(any());
    }

    @Test
    void cancelIsRefusedWhenTheArchivedFileHashChanged() throws IOException {
        ArchivingEntry entry = new ArchivingEntry("entry-1", "facture.pdf", "divers/a-classer/facture.pdf",
                "hash-a", LocalDate.now(), false, List.of());
        when(historyStore.find("entry-1")).thenReturn(Optional.of(entry));
        when(archiveFiles.exists(Path.of("divers/a-classer/facture.pdf"))).thenReturn(true);
        when(archiveFiles.openStream(Path.of("divers/a-classer/facture.pdf")))
                .thenReturn(new ByteArrayInputStream("contenu-modifie".getBytes(StandardCharsets.UTF_8)));

        ValidationService.CancellationResult result = service.cancel("entry-1");

        assertThat(result).isEqualTo(ValidationService.CancellationResult.HASH_CHANGED);
        verify(archiveFiles, never()).moveTo(any(), any());
        verify(historyStore, never()).markCancelled(any());
    }

    private static StoredAnalysis extractedAnalysis(String hash, String word, UserChoices choices) {
        ExtractedText text = new ExtractedText(List.of(
                new Page(0, false, List.of(new Word(word, word, new NormalizedRect(0.1, 0.1, 0.3, 0.15), 1.0)))));
        return new StoredAnalysis(1, "scan001.pdf", hash, AnalysisStatus.EXTRACTED, text,
                Instant.parse("2026-12-22T10:00:00Z"), null, choices);
    }

    private static InboxDocument supported(String name, String hash) {
        return new InboxDocument(Path.of(name), new SupportedFormat(DocumentFormat.PDF), hash);
    }
}
