package be.lafargue.paperless.web;

import be.lafargue.paperless.extraction.ExtractionProgressBroadcaster;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

@WebMvcTest(ExtractionController.class)
class ExtractionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExtractionProgressBroadcaster broadcaster;

    @Test
    void eventsEndpointStartsAnAsyncSseStream() throws Exception {
        when(broadcaster.subscribe()).thenReturn(new SseEmitter(0L));

        mockMvc.perform(get("/inbox/progress/events"))
                .andExpect(request().asyncStarted());
    }
}
