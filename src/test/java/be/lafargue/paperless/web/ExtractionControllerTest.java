package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.extraction.ExtractionProgressBroadcaster;
import be.lafargue.paperless.inbox.InboxScanner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

@WebMvcTest(ExtractionController.class)
class ExtractionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExtractionProgressBroadcaster broadcaster;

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
    void eventsEndpointStartsAnAsyncSseStream() throws Exception {
        when(broadcaster.subscribe()).thenReturn(new SseEmitter(0L));

        mockMvc.perform(get("/inbox/progress/events"))
                .andExpect(request().asyncStarted());
    }
}
