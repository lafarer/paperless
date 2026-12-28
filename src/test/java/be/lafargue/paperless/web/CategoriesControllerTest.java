package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateCategoryIdException;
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
import static org.mockito.ArgumentMatchers.anyBoolean;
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

@WebMvcTest(CategoriesController.class)
class CategoriesControllerTest {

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
        // veulent exercer un renommage effectif stubbent saveCategory eux-mêmes.
        when(definitionsStore.saveCategory(any(), any(), any(), any(), anyBoolean()))
                .thenAnswer(invocation -> {
                    String id = invocation.getArgument(0);
                    return new Category(id == null || id.isBlank() ? "generated" : id, invocation.getArgument(1),
                            invocation.getArgument(2), invocation.getArgument(3), invocation.getArgument(4));
                });
    }

    @Test
    void listRendersExistingCategories() throws Exception {
        Category personne = new Category("personne", "Personne", "desc", "#3b82f6", true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(personne), List.of(), List.of()));

        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Personne")));
    }

    @Test
    void creatingAValidCategoryRedirectsToList() throws Exception {
        mockMvc.perform(post("/categories")
                        .param("name", "Personne")
                        .param("color", "#3b82f6")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"));

        verify(definitionsStore).saveCategory(eq(null), eq("Personne"), any(), eq("#3b82f6"), eq(true));
    }

    @Test
    void creatingWithBlankNameReRendersFormWithError() throws Exception {
        mockMvc.perform(post("/categories").param("name", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Le nom est obligatoire")));
    }

    @Test
    void duplicateIdIsReportedOnTheForm() throws Exception {
        when(definitionsStore.saveCategory(eq(null), any(), any(), any(), anyBoolean()))
                .thenThrow(new DuplicateCategoryIdException("personne"));

        mockMvc.perform(post("/categories").param("name", "Personne"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("existe déjà")));
    }

    @Test
    void editingPreservesId() throws Exception {
        Category personne = new Category("personne", "Personne", "desc", "#3b82f6", true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(personne), List.of(), List.of()));

        mockMvc.perform(post("/categories/{id}", "personne")
                        .param("name", "Personne (renommée)"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"));

        verify(definitionsStore).saveCategory(eq("personne"), eq("Personne (renommée)"), any(), any(), anyBoolean());
    }

    @Test
    void deletingACategoryCitedByARuleIsBlocked() throws Exception {
        Rule rule = new Rule("r-vehicule", "Facture véhicule", null, List.of(), List.of("vehicule"), "divers", null,
                null, true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of(rule)));

        mockMvc.perform(post("/categories/{id}/delete", "vehicule"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"))
                .andExpect(flash().attribute("citingRules", List.of(rule)));

        verify(definitionsStore, never()).deleteCategory(any());
    }

    @Test
    void deletingACategoryNotCitedByAnyRuleDeletesIt() throws Exception {
        mockMvc.perform(post("/categories/{id}/delete", "vehicule"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"));

        verify(definitionsStore).deleteCategory("vehicule");
    }

    @Test
    void resetStatsOfACategoryAlsoResetsItsTags() throws Exception {
        Category personne = new Category("personne", "Personne", null, null, true);
        Tag jean = new Tag("jean", "Jean", null, "personne", new be.lafargue.paperless.core.definitions.KeywordMatch(
                List.of("jean"), be.lafargue.paperless.core.definitions.MatchMode.ANY), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(), List.of(personne), List.of(jean), List.of()));

        mockMvc.perform(post("/categories/{id}/reset-stats", "personne"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"));

        verify(usageStore).reset("personne");
        verify(usageStore).reset("jean");
    }

    @Test
    void listShowsTheInvalidIconForACategoryDisabledButStillDemanded() throws Exception {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of("vehicule"), "{vehicule}", List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(type), List.of(disabled), List.of(), List.of()));

        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("toujours demandée")));
    }

    @Test
    void editFormShowsTheWarningBannerForACategoryDisabledButStillDemanded() throws Exception {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of("vehicule"), "{vehicule}", List.of(), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(type), List.of(disabled), List.of(), List.of()));

        mockMvc.perform(get("/categories/{id}/edit", "vehicule"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("n&#39;est plus valide")))
                .andExpect(content().string(containsString("toujours demandée")));
    }
}
