package be.lafargue.paperless.definitions;

import be.lafargue.paperless.config.PaperlessProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class PresetConfiguration {

    @Bean
    PresetStore presetStore(PaperlessProperties properties) throws IOException {
        return new FilesystemPresetStore(properties.dataPath().resolve("presets"));
    }
}
