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

    @Bean
    UsageStore usageStore(PaperlessProperties properties) throws IOException {
        return new JsonUsageStore(properties.dataPath().resolve("usage.json"));
    }

    @Bean
    ValidatedCountStore validatedCountStore(PaperlessProperties properties) throws IOException {
        return new JsonValidatedCountStore(properties.dataPath().resolve("validated-count.json"));
    }

    @Bean
    ArchivingHistoryStore archivingHistoryStore(PaperlessProperties properties) throws IOException {
        return new JsonlArchivingHistoryStore(properties.dataPath().resolve("historique.jsonl"));
    }
}
