package be.lafargue.paperless.archive;

import be.lafargue.paperless.config.PaperlessProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class ArchiveConfiguration {

    @Bean
    ArchiveFiles archiveFiles(PaperlessProperties properties) throws IOException {
        return new FilesystemArchiveFiles(properties.archivePath());
    }
}
