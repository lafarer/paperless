package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateCategoryIdException;
import be.lafargue.paperless.inbox.InboxScanner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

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

@WebMvcTest(CategoriesController.class)
class CategoriesControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DefinitionsStore definitionsStore;

    @MockitoBean
    private InboxScanner scanner;

    @BeforeEach
    void noDefinitionsByDefault() {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));
        when(scanner.currentDocuments()).thenReturn(List.of());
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
}
