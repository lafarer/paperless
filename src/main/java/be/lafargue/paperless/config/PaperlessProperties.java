package be.lafargue.paperless.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "paperless")
public class PaperlessProperties {

    private String inbox = "~/paperless/inbox";

    private List<String> inboxIgnore = List.of(".*", "._*", "@eaDir", "#recycle", "Thumbs.db", "desktop.ini");

    private Duration inboxScanDelay = Duration.ofSeconds(5);

    private Duration inboxStableDelay = Duration.ofSeconds(5);

    public Path inboxPath() {
        if (inbox.startsWith("~")) {
            String home = System.getProperty("user.home");
            return Path.of(home, inbox.substring(1)).normalize();
        }
        return Path.of(inbox);
    }
}
