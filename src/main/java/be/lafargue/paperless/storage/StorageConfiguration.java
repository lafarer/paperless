package be.lafargue.paperless.storage;

import be.lafargue.paperless.config.PaperlessProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class StorageConfiguration {

    @Bean
    AnalysisStore analysisStore(PaperlessProperties properties) throws IOException {
        return new JsonAnalysisStore(properties.dataPath().resolve("analyses"));
    }
}
