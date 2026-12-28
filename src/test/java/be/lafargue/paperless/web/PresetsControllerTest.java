package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.definitions.BuiltInPresetException;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicatePresetNameException;
import be.lafargue.paperless.definitions.PresetContent;
import be.lafargue.paperless.definitions.PresetStore;
import be.lafargue.paperless.definitions.PresetSummary;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.storage.UsageStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PresetsController.class)
class PresetsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PresetStore presetStore;

    @MockitoBean
    private DefinitionsStore definitionsStore;

    @MockitoBean
    private UsageStore usageStore;

    @MockitoBean
    private InboxScanner scanner;

    @BeforeEach
    void defaults() {
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(), List.of(), List.of(), List.of()));
        when(scanner.currentDocuments()).thenReturn(List.of());
    }

    @Test
    void listShowsPresets() throws Exception {
        when(presetStore.list()).thenReturn(List.of(
                new PresetSummary("documents-belges-fr", "Documents belges en français", "desc", true)));

        mockMvc.perform(get("/presets"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Documents belges en français")));
    }

    @Test
    void savingTheCurrentSetIncludesTagsWhenChecked() throws Exception {
        Type type = facture();
        Tag tag = jean();
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(type), List.of(), List.of(tag), List.of()));

        mockMvc.perform(post("/presets")
                        .param("name", "Mon preset")
                        .param("description", "desc")
                        .param("includeTags", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presets"));

        verify(presetStore).save(eq("Mon preset"), eq("desc"),
                eq(new PresetContent(List.of(type), List.of(), List.of(tag), List.of())));
    }

    @Test
    void savingTheCurrentSetExcludesTagsWhenUnchecked() throws Exception {
        Type type = facture();
        Tag tag = jean();
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(type), List.of(), List.of(tag), List.of()));

        mockMvc.perform(post("/presets")
                        .param("name", "Mon preset")
                        .param("includeTags", "false"))
                .andExpect(status().is3xxRedirection());

        verify(presetStore).save(eq("Mon preset"), any(),
                eq(new PresetContent(List.of(type), List.of(), List.of(), List.of())));
    }

    @Test
    void savingWithoutANameReRendersFormWithError() throws Exception {
        mockMvc.perform(post("/presets").param("name", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("obligatoire")));
    }

    @Test
    void savingWithANameAlreadyTakenReRendersFormWithError() throws Exception {
        when(presetStore.save(eq("Mon preset"), any(), any()))
                .thenThrow(new DuplicatePresetNameException("Mon preset"));

        mockMvc.perform(post("/presets").param("name", "Mon preset"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("existe déjà")));
    }

    @Test
    void editFormPrefillsNameAndDescription() throws Exception {
        when(presetStore.list()).thenReturn(List.of(
                new PresetSummary("abc-123", "Mon preset", "desc", false)));

        mockMvc.perform(get("/presets/{id}/edit", "abc-123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mon preset")))
                .andExpect(content().string(containsString("desc")));
    }

    @Test
    void editFormOfABuiltInPresetRedirectsWithAnErrorMessage() throws Exception {
        when(presetStore.list()).thenReturn(List.of(
                new PresetSummary("documents-belges-fr", "Documents belges en français", null, true)));

        mockMvc.perform(get("/presets/{id}/edit", "documents-belges-fr"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presets"))
                .andExpect(flash().attributeExists("presetError"));
    }

    @Test
    void renamingUpdatesNameAndDescription() throws Exception {
        mockMvc.perform(post("/presets/{id}", "abc-123").param("name", "Nouveau nom").param("description", "nouvelle desc"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presets"));

        verify(presetStore).rename("abc-123", "Nouveau nom", "nouvelle desc");
    }

    @Test
    void renamingWithANameAlreadyTakenReRendersFormWithError() throws Exception {
        when(presetStore.rename(eq("abc-123"), eq("Pris"), any()))
                .thenThrow(new DuplicatePresetNameException("Pris"));

        mockMvc.perform(post("/presets/{id}", "abc-123").param("name", "Pris"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("existe déjà")));
    }

    @Test
    void overwritingAPresetIncludesTagsWhenChecked() throws Exception {
        Type type = facture();
        Tag tag = jean();
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(type), List.of(), List.of(tag), List.of()));

        mockMvc.perform(post("/presets/{id}/overwrite", "mon-preset").param("includeTags", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presets"));

        verify(presetStore).overwrite(eq("mon-preset"),
                eq(new PresetContent(List.of(type), List.of(), List.of(tag), List.of())));
    }

    @Test
    void overwritingAPresetExcludesTagsWhenUnchecked() throws Exception {
        Type type = facture();
        Tag tag = jean();
        when(definitionsStore.current()).thenReturn(new Definitions(List.of(type), List.of(), List.of(tag), List.of()));

        mockMvc.perform(post("/presets/{id}/overwrite", "mon-preset"))
                .andExpect(status().is3xxRedirection());

        verify(presetStore).overwrite(eq("mon-preset"),
                eq(new PresetContent(List.of(type), List.of(), List.of(), List.of())));
    }

    @Test
    void overwritingABuiltInPresetRedirectsWithAnErrorMessage() throws Exception {
        org.mockito.Mockito.doThrow(new BuiltInPresetException("documents-belges-fr")).when(presetStore)
                .overwrite(eq("documents-belges-fr"), any());

        mockMvc.perform(post("/presets/{id}/overwrite", "documents-belges-fr"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presets"))
                .andExpect(flash().attributeExists("presetError"));
    }

    @Test
    void applyingAPresetBacksUpCurrentDefinitionsResetsStatsAndReplaces() throws Exception {
        Type presetType = new Type("salaire", "Salaire", null, new KeywordMatch(List.of("salaire"), MatchMode.ANY),
                List.of(), null, List.of(), true);
        when(presetStore.read("documents-belges-fr"))
                .thenReturn(new PresetContent(List.of(presetType), List.of(), List.of(), List.of()));

        Type currentType = facture();
        Category currentCategory = new Category("personne", "Personne", null, null, true);
        Tag currentTag = jean();
        Rule currentRule = new Rule("r-facture", "Facture", null, List.of("facture"), List.of(), "divers", null,
                List.of(), true);
        when(definitionsStore.current()).thenReturn(
                new Definitions(List.of(currentType), List.of(currentCategory), List.of(currentTag), List.of(currentRule)));

        mockMvc.perform(post("/presets/{id}/apply", "documents-belges-fr"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presets"));

        verify(presetStore).save(anyString(), any(),
                eq(new PresetContent(List.of(currentType), List.of(currentCategory), List.of(currentTag), List.of(currentRule))));
        verify(usageStore).reset("facture");
        verify(usageStore).reset("personne");
        verify(usageStore).reset("jean");
        verify(usageStore).reset("r-facture");
        verify(definitionsStore).replaceAll(List.of(presetType), List.of(), List.of(), List.of());
    }

    @Test
    void applyingAPresetSkipsAutoBackupWhenCurrentIsEmpty() throws Exception {
        when(presetStore.read("documents-belges-fr"))
                .thenReturn(new PresetContent(List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/presets/{id}/apply", "documents-belges-fr"))
                .andExpect(status().is3xxRedirection());

        verify(presetStore, never()).save(anyString(), any(), any());
        verify(usageStore, never()).reset(anyString());
        verify(definitionsStore).replaceAll(List.of(), List.of(), List.of(), List.of());
    }

    @Test
    void exportingDownloadsAZipNamedAfterTheSlugifiedPresetNameNotItsId() throws Exception {
        when(presetStore.exportZip("abc-123")).thenReturn(new byte[] {1, 2, 3});
        when(presetStore.list()).thenReturn(List.of(
                new PresetSummary("abc-123", "Documents belges en français", null, false)));

        mockMvc.perform(get("/presets/{id}/export", "abc-123"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("documents-belges-en-francais.zip")));
    }

    @Test
    void importingDelegatesToPresetStore() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "preset.zip", "application/zip", new byte[] {1, 2, 3});

        mockMvc.perform(multipart("/presets/import").file(file))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presets"));

        verify(presetStore).importZip(any());
    }

    @Test
    void deletingABuiltInPresetRedirectsWithAnErrorMessage() throws Exception {
        org.mockito.Mockito.doThrow(new BuiltInPresetException("documents-belges-fr")).when(presetStore)
                .delete("documents-belges-fr");

        mockMvc.perform(post("/presets/{id}/delete", "documents-belges-fr"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presets"))
                .andExpect(flash().attributeExists("presetError"));
    }

    private static Type facture() {
        return new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), true);
    }

    private static Tag jean() {
        return new Tag("jean", "Jean", null, "personne", new KeywordMatch(List.of("jean"), MatchMode.ANY), true);
    }
}
