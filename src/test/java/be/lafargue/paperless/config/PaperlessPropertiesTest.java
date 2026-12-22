package be.lafargue.paperless.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class PaperlessPropertiesTest {

    @Test
    void expandsLeadingTildeToUserHome() {
        PaperlessProperties properties = new PaperlessProperties();
        properties.setInbox("~/paperless/inbox");

        Path expected = Path.of(System.getProperty("user.home"), "paperless", "inbox");
        assertThat(properties.inboxPath()).isEqualTo(expected);
    }

    @Test
    void leavesAbsolutePathUntouched() {
        PaperlessProperties properties = new PaperlessProperties();
        properties.setInbox("/var/paperless/inbox");

        assertThat(properties.inboxPath()).isEqualTo(Path.of("/var/paperless/inbox"));
    }

    @Test
    void defaultsAreSensible() {
        PaperlessProperties properties = new PaperlessProperties();

        assertThat(properties.getInboxIgnore())
                .containsExactly(".*", "._*", "@eaDir", "#recycle", "Thumbs.db", "desktop.ini");
        assertThat(properties.getInboxScanDelay()).isEqualTo(java.time.Duration.ofSeconds(5));
        assertThat(properties.getInboxStableDelay()).isEqualTo(java.time.Duration.ofSeconds(5));
    }
}
