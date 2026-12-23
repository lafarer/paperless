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
        assertThat(properties.getOcrWorkers()).isEqualTo(2);
        assertThat(properties.getOcrTimeout()).isEqualTo(java.time.Duration.ofSeconds(120));
        assertThat(properties.getTesseractCommand()).isEqualTo("tesseract");
        assertThat(properties.getTesseractLanguages()).isEqualTo("fra+nld+eng");
        assertThat(properties.getTesseractCheckDelay()).isEqualTo(java.time.Duration.ofMinutes(5));
    }

    @Test
    void expandsLeadingTildeToUserHomeForDataPath() {
        PaperlessProperties properties = new PaperlessProperties();
        properties.setData("~/.paperless");

        Path expected = Path.of(System.getProperty("user.home"), ".paperless");
        assertThat(properties.dataPath()).isEqualTo(expected);
    }

    @Test
    void leavesAbsoluteDataPathUntouched() {
        PaperlessProperties properties = new PaperlessProperties();
        properties.setData("/var/paperless/data");

        assertThat(properties.dataPath()).isEqualTo(Path.of("/var/paperless/data"));
    }

    @Test
    void expandsLeadingTildeToUserHomeForArchivePath() {
        PaperlessProperties properties = new PaperlessProperties();
        properties.setArchive("~/paperless/archive");

        Path expected = Path.of(System.getProperty("user.home"), "paperless", "archive");
        assertThat(properties.archivePath()).isEqualTo(expected);
    }

    @Test
    void leavesAbsoluteArchivePathUntouched() {
        PaperlessProperties properties = new PaperlessProperties();
        properties.setArchive("/var/paperless/archive");

        assertThat(properties.archivePath()).isEqualTo(Path.of("/var/paperless/archive"));
    }
}
