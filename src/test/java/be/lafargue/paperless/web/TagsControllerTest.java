package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateTagIdException;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TagsController.class)
class TagsControllerTest {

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
        // veulent exercer un renommage effectif stubbent saveTag eux-mêmes.
        when(definitionsStore.saveTag(any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenAnswer(invocation -> {
                    String id = invocation.getArgument(0);
                    return new Tag(id == null || id.isBlank() ? "generated" : id, invocation.getArgument(1),
                            invocation.getArgument(2), invocation.getArgument(3),
                            new KeywordMatch(invocation.getArgument(4), invocation.getArgument(5)),
                            invocation.getArgument(6));
                });
    }

    @Test
    void listRendersExistingTags() throws Exception {
        Tag jean = new Tag("jean", "Jean", "desc", "personne", new KeywordMatch(List.of("jean"), MatchMode.ANY), true);
        Category personne = new Category("personne", "Personne", "desc", "#3b82f6", true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(personne), List.of(jean), List.of()));

        mockMvc.perform(get("/tags"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jean")))
                .andExpect(content().string(containsString("Personne")));
    }

    @Test
    void filteringByCategoryShowsOnlyTagsOfThatCategory() throws Exception {
        Category personne = new Category("personne", "Personne", null, "#3b82f6", true);
        Category vehicule = new Category("vehicule", "Vehicule", null, "#ef4444", true);
        Tag jean = new Tag("jean", "Jean", null, "personne", new KeywordMatch(List.of("jean"), MatchMode.ANY), true);
        Tag kia = new Tag("kia", "Kia", null, "vehicule", new KeywordMatch(List.of("kia"), MatchMode.ANY), true);
        when(definitionsStore.current())
                .thenReturn(new Definitions(List.of(), List.of(personne, vehicule), List.of(jean, kia), List.of()));

        mockMvc.perform(get("/tags").param("filter", "category:personne"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jean")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Kia"))));
    }

    @Test
    void newFormPrefillsCategoryAndValueFromQueryParams() throws Exception {
        Category personne = new Category("personne", "Personne", null, null, true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(personne), List.of(), List.of()));

        mockMvc.perform(get("/tags/new").param("categoryId", "personne").param("value", "Jeanne"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jeanne")));
    }

    @Test
    void creatingAValidTagRedirectsToList() throws Exception {
        mockMvc.perform(post("/tags")
                        .param("name", "Jean")
                        .param("categoryId", "personne")
                        .param("searchValuesText", "jean")
                        .param("mode", "ANY")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tags"));

        verify(definitionsStore).saveTag(eq(null), eq("Jean"), any(), eq("personne"), eq(List.of("jean")),
                eq(MatchMode.ANY), eq(true));
    }

    @Test
    void creatingWithBlankNameReRendersFormWithError() throws Exception {
        mockMvc.perform(post("/tags")
                        .param("name", "")
                        .param("categoryId", "personne")
                        .param("searchValuesText", "jean"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Le nom est obligatoire")));
    }

    @Test
    void creatingWithoutCategoryReRendersFormWithError() throws Exception {
        mockMvc.perform(post("/tags")
                        .param("name", "Jean")
                        .param("searchValuesText", "jean"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("La catégorie est obligatoire")));
    }

    @Test
    void creatingWithNoSearchValuesReRendersFormWithError() throws Exception {
        mockMvc.perform(post("/tags")
                        .param("name", "Jean")
                        .param("categoryId", "personne")
                        .param("searchValuesText", "   "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Au moins une valeur de recherche est requise")));
    }

    @Test
    void duplicateIdIsReportedOnTheForm() throws Exception {
        when(definitionsStore.saveTag(eq(null), any(), any(), any(), any(), any(), anyBoolean()))
                .thenThrow(new DuplicateTagIdException("jean"));

        mockMvc.perform(post("/tags")
                        .param("name", "Jean")
                        .param("categoryId", "personne")
                        .param("searchValuesText", "jean"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("existe déjà")));
    }

    @Test
    void editingPreservesId() throws Exception {
        Tag jean = new Tag("jean", "Jean", "desc", "personne", new KeywordMatch(List.of("jean"), MatchMode.ANY), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(jean), List.of()));

        mockMvc.perform(post("/tags/{id}", "jean")
                        .param("name", "Jean (renommé)")
                        .param("categoryId", "personne")
                        .param("searchValuesText", "jean")
                        .param("mode", "ANY"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tags"));

        verify(definitionsStore).saveTag(eq("jean"), eq("Jean (renommé)"), any(), eq("personne"), eq(List.of("jean")),
                eq(MatchMode.ANY), anyBoolean());
    }

    @Test
    void deletingATagDeletesItDirectly() throws Exception {
        mockMvc.perform(post("/tags/{id}/delete", "jean"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tags"));

        verify(definitionsStore).deleteTag("jean");
    }

    @Test
    void resetStatsResetsASingleTag() throws Exception {
        mockMvc.perform(post("/tags/{id}/reset-stats", "jean"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tags"));

        verify(usageStore).reset("jean");
    }

    @Test
    void listShowsTheInvalidIconForAnActiveTagReferencingADisabledCategory() throws Exception {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Tag kia = new Tag("kia-ev6", "Kia EV6", null, "vehicule",
                new KeywordMatch(List.of("kia ev6"), MatchMode.ANY), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(disabled), List.of(kia), List.of()));

        mockMvc.perform(get("/tags"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("référence la catégorie désactivée")));
    }

    @Test
    void editFormShowsTheWarningBannerForAnActiveTagReferencingADisabledCategory() throws Exception {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Tag kia = new Tag("kia-ev6", "Kia EV6", null, "vehicule",
                new KeywordMatch(List.of("kia ev6"), MatchMode.ANY), true);
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(disabled), List.of(kia), List.of()));

        mockMvc.perform(get("/tags/{id}/edit", "kia-ev6"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("n&#39;est plus valide")))
                .andExpect(content().string(containsString("référence la catégorie désactivée")));
    }
}
