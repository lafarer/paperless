package be.lafargue.paperless;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Charge le contexte Spring complet (toute la coquille : configuration, scheduler, dialectes
 * Thymeleaf/htmx/Shadleaf) plutôt que les seules tranches testées isolément ailleurs.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PaperlessApplicationTests {

    @TempDir
    static Path inbox;

    @TempDir
    static Path data;

    @TempDir
    static Path archive;

    @DynamicPropertySource
    static void overrideFilesystemLocations(DynamicPropertyRegistry registry) {
        registry.add("paperless.inbox", () -> inbox.toString());
        registry.add("paperless.data", () -> data.toString());
        registry.add("paperless.archive", () -> archive.toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoadsAndInboxPageRenders() throws Exception {
        mockMvc.perform(get("/inbox"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Inbox")));
    }
}
