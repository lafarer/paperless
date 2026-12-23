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

    private String archive = "~/paperless/archive";

    private List<String> inboxIgnore = List.of(".*", "._*", "@eaDir", "#recycle", "Thumbs.db", "desktop.ini");

    private Duration inboxScanDelay = Duration.ofSeconds(5);

    private Duration inboxStableDelay = Duration.ofSeconds(5);

    private String data = "~/.paperless";

    private int ocrWorkers = 2;

    private Duration ocrTimeout = Duration.ofSeconds(120);

    private String tesseractCommand = "tesseract";

    private String tesseractLanguages = "fra+nld+eng";

    private Duration tesseractCheckDelay = Duration.ofMinutes(5);

    public Path inboxPath() {
        return expandHome(inbox);
    }

    public Path archivePath() {
        return expandHome(archive);
    }

    public Path dataPath() {
        return expandHome(data);
    }

    private static Path expandHome(String rawPath) {
        if (rawPath.startsWith("~")) {
            String home = System.getProperty("user.home");
            return Path.of(home, rawPath.substring(1)).normalize();
        }
        return Path.of(rawPath);
    }
}
