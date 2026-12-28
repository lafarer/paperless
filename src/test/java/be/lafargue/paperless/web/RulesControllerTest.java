package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.Word;
import be.lafargue.paperless.core.validation.ValidationError;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateRuleIdException;
import be.lafargue.paperless.definitions.InvalidDefinitionException;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import be.lafargue.paperless.storage.UsageStore;
import be.lafargue.paperless.storage.UserChoices;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RulesController.class)
class RulesControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DefinitionsStore definitionsStore;

    @MockitoBean
    private InboxScanner scanner;

    @MockitoBean
    private AnalysisStore analysisStore;

    @MockitoBean
    private ValidationService validationService;

    @MockitoBean
    private UsageStore usageStore;

    @BeforeEach
    void defaultSaveRuleEchoesItsInput() throws java.io.IOException {
        // Écho par défaut (id inchangé, donc pas de redirection vers /rules/lint) : les tests qui
        // veulent exercer un renommage effectif stubbent saveRule eux-mêmes.
        when(definitionsStore.saveRule(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenAnswer(invocation -> {
                    String id = invocation.getArgument(0);
                    return new Rule(id == null || id.isBlank() ? "generated" : id, invocation.getArgument(1),
                            invocation.getArgument(2), invocation.getArgument(3), invocation.getArgument(4),
                            invocation.getArgument(5), invocation.getArgument(6), invocation.getArgument(7),
                            invocation.getArgument(8));
                });
    }

    @Test
    void listRendersExistingRules() throws Exception {
        Rule rule = new Rule("r-facture", "Facture Engie", null, List.of("facture"), List.of(), "divers", null, null, true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(get("/rules"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Facture Engie")));
    }

    @Test
    void creatingAValidRuleRedirectsToList() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/rules")
                        .param("name", "Facture Engie")
                        .param("typeIds", "facture")
                        .param("path", "divers/engie")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"));

        verify(definitionsStore).saveRule(eq(null), eq("Facture Engie"), any(), eq(List.of("facture")), any(),
                eq("divers/engie"), any(), any(), eq(true));
    }

    @Test
    void preferredDateLabelsTextIsSplitTrimmedAndFiltered() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/rules")
                        .param("name", "Facture Engie")
                        .param("typeIds", "facture")
                        .param("path", "divers/engie")
                        .param("preferredDateLabelsText", "echeance,  date de facture ,, ")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"));

        verify(definitionsStore).saveRule(eq(null), eq("Facture Engie"), any(), eq(List.of("facture")), any(),
                eq("divers/engie"), any(), eq(List.of("echeance", "date de facture")), eq(true));
    }

    @Test
    void creatingWithoutTypeReRendersFormWithError() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/rules")
                        .param("name", "Facture Engie")
                        .param("path", "divers/engie"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Au moins un type est requis")));
    }

    @Test
    void duplicateRuleIdIsReportedOnTheForm() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));
        when(definitionsStore.saveRule(eq(null), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenThrow(new DuplicateRuleIdException("facture-engie"));

        mockMvc.perform(post("/rules")
                        .param("name", "Facture Engie")
                        .param("typeIds", "facture")
                        .param("path", "divers/engie"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("existe déjà")));
    }

    @Test
    void testingADraftRuleListsMatchingInboxDocuments() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(
                List.of(new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                        List.of(), null, List.of(), true)),
                List.of(), List.of(), List.of()));
        InboxDocument document = new InboxDocument(Path.of("facture-engie.pdf"),
                new SupportedFormat(DocumentFormat.PDF), "hash-pdf");
        when(scanner.currentDocuments()).thenReturn(List.of(document));
        ExtractedText text = new ExtractedText(List.of(
                new Page(0, false, List.of(new Word("facture", "facture", new NormalizedRect(0.1, 0.1, 0.3, 0.15), 1.0)))));
        when(analysisStore.find("hash-pdf")).thenReturn(Optional.of(new StoredAnalysis(1, "facture-engie.pdf",
                "hash-pdf", AnalysisStatus.EXTRACTED, text, Instant.parse("2026-12-22T10:00:00Z"), null,
                UserChoices.empty())));

        mockMvc.perform(post("/rules/test")
                        .param("name", "Facture Engie")
                        .param("typeIds", "facture")
                        .param("path", "divers/engie"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("facture-engie.pdf")));
    }

    @Test
    void editingPreservesId() throws Exception {
        Rule rule = new Rule("r-facture", "Facture Engie", null, List.of("facture"), List.of(), "divers", null, null, true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(post("/rules/{id}", "r-facture")
                        .param("name", "Facture Engie (renommée)")
                        .param("typeIds", "facture")
                        .param("path", "divers/engie"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"));

        verify(definitionsStore).saveRule(eq("r-facture"), eq("Facture Engie (renommée)"), any(),
                eq(List.of("facture")), any(), eq("divers/engie"), any(), any(), anyBoolean());
    }

    @Test
    void deletingARuleDeletesItDirectly() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/rules/{id}/delete", "r-facture"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"));

        verify(definitionsStore).deleteRule("r-facture");
    }

    @Test
    void resetStatsResetsASingleRule() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/rules/{id}/reset-stats", "r-facture"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"));

        verify(usageStore).reset("r-facture");
    }

    @Test
    void savingWithAPathThatEscapesTheArchiveReRendersFormWithTheStoreError() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));
        when(definitionsStore.saveRule(eq(null), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenThrow(new InvalidDefinitionException(
                        List.of(new ValidationError("path", "validation.pathEscapesArchive"))));

        mockMvc.perform(post("/rules")
                        .param("name", "Facture")
                        .param("typeIds", "facture")
                        .param("path", "divers/../../etc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Le chemin ne peut pas sortir de l")));
    }

    @Test
    void editingARuleMadeStaleByACategoryRenameShowsAWarningBanner() throws Exception {
        Rule rule = new Rule("r-facture", "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "vehicules/{vehicule}", null, null, true);
        // la catégorie "vehicule" a disparu (renommée ou supprimée) depuis l'enregistrement de la règle
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(get("/rules/{id}/edit", "r-facture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("n&#39;est plus valide")))
                .andExpect(content().string(containsString("Jeton(s) inconnu(s) : vehicule")));
    }

    @Test
    void lintRendersNoIssueMessageWhenDefinitionsAreClean() throws Exception {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(get("/rules/lint"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Aucune incohérence détectée")));
    }

    @Test
    void lintRendersADetectedOverlap() throws Exception {
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Rule a = new Rule("r-a", "Règle A", null, List.of("facture"), List.of(), "a", null, null, true);
        Rule b = new Rule("r-b", "Règle B", null, List.of("facture"), List.of(), "b", null, null, true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of(a, b)));

        mockMvc.perform(get("/rules/lint"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Recouvrement total")));
    }

    @Test
    void listShowsTheInvalidIconForARuleCitingADisabledType() throws Exception {
        Type disabled = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), false);
        Rule rule = new Rule("r-facture", "Facture", null, List.of("facture"), List.of(), "a", null, null, true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(disabled), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(get("/rules"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("cite le type désactivé")));
    }

    @Test
    void editFormShowsTheWarningBannerForARuleCitingADisabledType() throws Exception {
        Type disabled = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), false);
        Rule rule = new Rule("r-facture", "Facture", null, List.of("facture"), List.of(), "a", null, null, true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(disabled), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(get("/rules/{id}/edit", "r-facture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("n&#39;est plus valide")))
                .andExpect(content().string(containsString("cite le type désactivé")));
    }
}
