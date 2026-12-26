package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.storage.ArchivingEntry;
import be.lafargue.paperless.storage.ArchivingHistoryStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HistoryController.class)
class HistoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ArchivingHistoryStore historyStore;

    @MockitoBean
    private ValidationService validationService;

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
    void listRendersExistingEntries() throws Exception {
        ArchivingEntry entry = new ArchivingEntry("entry-1", "facture.pdf", "divers/a-classer/facture.pdf",
                "hash-a", LocalDate.now(), false, List.of());
        when(historyStore.findAll()).thenReturn(List.of(entry));

        mockMvc.perform(get("/history"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("facture.pdf")));
    }

    @Test
    void cancellingSuccessfullyRedirectsWithoutAFlashError() throws Exception {
        when(validationService.cancel("entry-1")).thenReturn(ValidationService.CancellationResult.CANCELLED);

        mockMvc.perform(post("/history/{id}/cancel", "entry-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/history"))
                .andExpect(flash().attributeCount(0));

        verify(validationService).cancel("entry-1");
    }

    @Test
    void cancellingAMissingFileSetsAFlashError() throws Exception {
        when(validationService.cancel("entry-1")).thenReturn(ValidationService.CancellationResult.FILE_MISSING);

        mockMvc.perform(post("/history/{id}/cancel", "entry-1"))
                .andExpect(redirectedUrl("/history"))
                .andExpect(flash().attribute("cancelError",
                        containsString("n'est plus présent")));
    }

    @Test
    void cancellingAChangedFileSetsAFlashError() throws Exception {
        when(validationService.cancel("entry-1")).thenReturn(ValidationService.CancellationResult.HASH_CHANGED);

        mockMvc.perform(post("/history/{id}/cancel", "entry-1"))
                .andExpect(redirectedUrl("/history"))
                .andExpect(flash().attribute("cancelError",
                        containsString("modifié")));
    }
}
