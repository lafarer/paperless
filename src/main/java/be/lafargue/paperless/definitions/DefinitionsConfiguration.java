package be.lafargue.paperless.definitions;

import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.storage.UsageStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class DefinitionsConfiguration {

    @Bean
    DefinitionsStore definitionsStore(PaperlessProperties properties, UsageStore usageStore) throws IOException {
        return new YamlDefinitionsStore(properties.dataPath().resolve("definitions"), usageStore);
    }
}
