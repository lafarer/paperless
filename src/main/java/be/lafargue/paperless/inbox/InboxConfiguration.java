package be.lafargue.paperless.inbox;

import be.lafargue.paperless.config.PaperlessProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.List;

@Configuration
@EnableConfigurationProperties(PaperlessProperties.class)
public class InboxConfiguration {

    @Bean
    IgnoreMatcher ignoreMatcher(PaperlessProperties properties) {
        return new IgnoreMatcher(properties.getInboxIgnore());
    }

    @Bean
    InboxFiles inboxFiles(PaperlessProperties properties, IgnoreMatcher ignoreMatcher) throws IOException {
        return new FilesystemInboxFiles(properties.inboxPath(), ignoreMatcher);
    }

    @Bean
    StabilityTracker stabilityTracker(PaperlessProperties properties) {
        return new StabilityTracker(properties.getInboxStableDelay());
    }

    @Bean
    InboxScanner inboxScanner(InboxFiles inboxFiles, StabilityTracker stabilityTracker,
                              List<InboxScanListener> listeners) {
        return new InboxScanner(inboxFiles, stabilityTracker, listeners);
    }
}
