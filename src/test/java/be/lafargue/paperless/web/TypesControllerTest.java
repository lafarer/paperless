package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.validation.ValidationError;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateTypeIdException;
import be.lafargue.paperless.definitions.InvalidDefinitionException;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.storage.UsageStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TypesController.class)
class TypesControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DefinitionsStore definitionsStore;

    @MockitoBean
    private InboxScanner scanner;

    @MockitoBean
    private UsageStore usageStore;

    @BeforeEach
    void noDefinitionsByDefault() throws IOException {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));
        when(scanner.currentDocuments()).thenReturn(List.of());
        // Écho par défaut (id inchangé, donc pas de redirection vers /rules/lint) : les tests qui
        // veulent exercer un renommage effectif stubbent saveType eux-mêmes avec un id différent.
        when(definitionsStore.saveType(any(), any(), any(), any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean()))
                .thenAnswer(invocation -> {
                    String id = invocation.getArgument(0);
                    return new Type(id == null || id.isBlank() ? "generated" : id, invocation.getArgument(1),
                            invocation.getArgument(2),
                            new KeywordMatch(invocation.getArgument(3), invocation.getArgument(4)),
                            invocation.getArgument(5), invocation.getArgument(6), invocation.getArgument(7),
                            invocation.getArgument(8));
                });
    }

    @Test
    void listRendersExistingTypes() throws Exception {
        Type facture = new Type("facture", "Facture", "desc",
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of()));

        mockMvc.perform(get("/types"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Facture")));
    }

    @Test
    void creatingAValidTypeRedirectsToList() throws Exception {
        mockMvc.perform(post("/types")
                        .param("name", "Facture")
                        .param("keywordsText", "facture, invoice")
                        .param("mode", "ANY")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"));

        verify(definitionsStore).saveType(eq(null), eq("Facture"), any(), eq(List.of("facture", "invoice")),
                eq(MatchMode.ANY), any(), any(), any(), eq(true));
    }

    @Test
    void preferredDateLabelsTextIsSplitTrimmedAndFiltered() throws Exception {
        mockMvc.perform(post("/types")
                        .param("name", "Facture")
                        .param("keywordsText", "facture")
                        .param("mode", "ANY")
                        .param("preferredDateLabelsText", "date,  emission ,, ")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"));

        verify(definitionsStore).saveType(eq(null), eq("Facture"), any(), eq(List.of("facture")),
                eq(MatchMode.ANY), any(), any(), eq(List.of("date", "emission")), eq(true));
    }

    @Test
    void creatingWithFileNameTemplateDeducesRequestedCategories() throws Exception {
        Category vehicule = new Category("vehicule", "Véhicule", "desc", "#3b82f6", true);
        Category personne = new Category("personne", "Personne", "desc", "#f97316", true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(), List.of(vehicule, personne), List.of(), List.of()));

        mockMvc.perform(post("/types")
                        .param("name", "Facture")
                        .param("keywordsText", "facture")
                        .param("fileNameTemplate", "{date}_{type}_{vehicule}")
                        .param("mode", "ANY")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"));

        verify(definitionsStore).saveType(eq(null), eq("Facture"), any(), any(), eq(MatchMode.ANY),
                eq(List.of("vehicule")), eq("{date}_{type}_{vehicule}"), any(), eq(true));
    }

    @Test
    void creatingWithBlankNameReRendersFormWithError() throws Exception {
        mockMvc.perform(post("/types")
                        .param("name", "")
                        .param("keywordsText", "facture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Le nom est obligatoire")));
    }

    @Test
    void creatingWithNoKeywordsReRendersFormWithError() throws Exception {
        mockMvc.perform(post("/types")
                        .param("name", "Facture")
                        .param("keywordsText", "   "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Au moins un mot-clé est requis")));
    }

    @Test
    void duplicateIdIsReportedOnTheForm() throws Exception {
        when(definitionsStore.saveType(eq(null), any(), any(), any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean()))
                .thenThrow(new DuplicateTypeIdException("facture"));

        mockMvc.perform(post("/types")
                        .param("name", "Facture")
                        .param("keywordsText", "facture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("existe déjà")));
    }

    @Test
    void editingPreservesId() throws Exception {
        Type facture = new Type("facture", "Facture", "desc",
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/types/{id}", "facture")
                        .param("name", "Facture (renommée)")
                        .param("keywordsText", "facture")
                        .param("mode", "ANY"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"));

        verify(definitionsStore).saveType(eq("facture"), eq("Facture (renommée)"), any(), eq(List.of("facture")),
                eq(MatchMode.ANY), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void renamingATypeRedirectsToTheListWhenNothingBecomesInconsistent() throws Exception {
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        Type renamed = new Type("factures-edf", "Factures EDF", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
        // Après la sauvegarde (id recalculé côté store, ici simulé), plus aucune règle ne cite
        // l'ancien id : rien d'incohérent pour RuleLinter.
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(renamed), List.of(), List.of(), List.of()));
        when(definitionsStore.saveType(eq("facture"), any(), any(), any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(renamed);

        mockMvc.perform(post("/types/{id}", "facture")
                        .param("name", "Factures EDF")
                        .param("keywordsText", "facture")
                        .param("mode", "ANY"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"));
    }

    @Test
    void renamingATypeRedirectsToTheLintScreenWhenAnInconsistencyAppears() throws Exception {
        Type renamed = new Type("factures-edf", "Factures EDF", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
        // Une règle active dont le chemin référence un token de catégorie inconnu : RuleLinter le
        // relève — pas causé par le renommage lui-même (déjà là avant), juste pour vérifier que
        // la redirection en tient compte quand quelque chose est à signaler après le renommage.
        Rule staleRule = new Rule("r-facture", "Facture", null, List.of("factures-edf"), List.of(),
                "divers/{inconnu}", null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(renamed), List.of(), List.of(), List.of(staleRule)));
        when(definitionsStore.saveType(eq("facture"), any(), any(), any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(renamed);

        mockMvc.perform(post("/types/{id}", "facture")
                        .param("name", "Factures EDF")
                        .param("keywordsText", "facture")
                        .param("mode", "ANY"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules/lint"))
                .andExpect(flash().attributeExists("renameNotice"));
    }

    @Test
    void deletingATypeCitedByARuleIsBlocked() throws Exception {
        Rule rule = new Rule("r-facture", "Facture Engie", null, List.of("facture"), List.of(), "divers", null,
                null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(post("/types/{id}/delete", "facture"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"))
                .andExpect(flash().attribute("citingRules", List.of(rule)));

        verify(definitionsStore, never()).deleteType(any());
    }

    @Test
    void deletingATypeNotCitedByAnyRuleDeletesIt() throws Exception {
        mockMvc.perform(post("/types/{id}/delete", "facture"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"));

        verify(definitionsStore).deleteType("facture");
    }

    @Test
    void resetStatsResetsASingleType() throws Exception {
        mockMvc.perform(post("/types/{id}/reset-stats", "facture"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"));

        verify(usageStore).reset("facture");
    }

    @Test
    void resetStatsResetsAllTypes() throws Exception {
        Type facture = new Type("facture", "Facture", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
        Type salaire = new Type("salaire", "Salaire", null,
                new KeywordMatch(List.of("salaire"), MatchMode.ANY), List.of(), null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture, salaire), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/types/reset-stats"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/types"));

        verify(usageStore).reset("facture");
        verify(usageStore).reset("salaire");
    }

    @Test
    void savingWithAnUnknownTokenReRendersFormWithTheStoreErrorOnTheRightField() throws Exception {
        when(definitionsStore.saveType(eq(null), any(), any(), any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean()))
                .thenThrow(new InvalidDefinitionException(
                        List.of(new ValidationError("fileNameTemplate", "validation.unknownTokens", List.of("inconnu")))));

        mockMvc.perform(post("/types")
                        .param("name", "Facture")
                        .param("keywordsText", "facture")
                        .param("fileNameTemplate", "{inconnu}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jeton(s) inconnu(s) : inconnu.")));
    }

    @Test
    void editingATypeMadeStaleByACategoryRenameShowsAWarningBanner() throws Exception {
        Type facture = new Type("facture", "Facture", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of("vehicule"), "{vehicule}", List.of(), true);
        // la catégorie "vehicule" a disparu (renommée ou supprimée) depuis l'enregistrement du type
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of()));

        mockMvc.perform(get("/types/{id}/edit", "facture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("n&#39;est plus valide")))
                .andExpect(content().string(containsString("Jeton(s) inconnu(s) : vehicule")));
    }

    @Test
    void listShowsTheRuleThatCitesAType() throws Exception {
        Type facture = new Type("facture", "Facture", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
        Rule rule = new Rule("r-facture", "Facture Engie", null, List.of("facture"), List.of(), "divers", null,
                null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(get("/types"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Facture Engie")));
    }

    @Test
    void filteringByRuleShowsOnlyTypesCitedByThatRule() throws Exception {
        Type facture = new Type("facture", "Facture", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
        Type salaire = new Type("salaire", "Salaire", null,
                new KeywordMatch(List.of("salaire"), MatchMode.ANY), List.of(), null, List.of(), true);
        Rule rule = new Rule("r-facture", "Facture Engie", null, List.of("facture"), List.of(), "divers", null,
                null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture, salaire), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(get("/types").param("filter", "rule:r-facture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Facture")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Salaire"))));
    }

    @Test
    void filteringByCategoryShowsOnlyTypesRequestingThatCategory() throws Exception {
        Category vehicule = new Category("vehicule", "Véhicule", null, "#3b82f6", true);
        Type facture = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of("vehicule"), "{vehicule}", List.of(), true);
        Type salaire = new Type("salaire", "Salaire", null,
                new KeywordMatch(List.of("salaire"), MatchMode.ANY), List.of(), null, List.of(), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(facture, salaire), List.of(vehicule), List.of(), List.of()));

        mockMvc.perform(get("/types").param("filter", "category:vehicule"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Facture")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Salaire"))));
    }

    @Test
    void listShowsTheInvalidIconForATypeDemandingADisabledCategory() throws Exception {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of("vehicule"), "{vehicule}", List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(type), List.of(disabled), List.of(), List.of()));

        mockMvc.perform(get("/types"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("demande la catégorie désactivée")));
    }

    @Test
    void editFormShowsTheWarningBannerForATypeDemandingADisabledCategory() throws Exception {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of("vehicule"), "{vehicule}", List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(type), List.of(disabled), List.of(), List.of()));

        mockMvc.perform(get("/types/{id}/edit", "facture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("n&#39;est plus valide")))
                .andExpect(content().string(containsString("demande la catégorie désactivée")));
    }
}
