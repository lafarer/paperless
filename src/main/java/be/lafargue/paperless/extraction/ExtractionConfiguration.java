package be.lafargue.paperless.extraction;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ExtractionConfiguration {

    @Bean
    TesseractProcessLauncher tesseractProcessLauncher() {
        return new RealTesseractProcessLauncher();
    }
}
