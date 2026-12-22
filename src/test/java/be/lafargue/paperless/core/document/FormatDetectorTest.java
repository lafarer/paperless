package be.lafargue.paperless.core.document;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FormatDetectorTest {

    @ParameterizedTest
    @CsvSource({
            "facture.pdf, PDF",
            "facture.PDF, PDF",
            "scan.jpg, JPEG",
            "scan.JPG, JPEG",
            "scan.jpeg, JPEG",
            "photo.png, PNG",
            "photo.PNG, PNG",
    })
    void detectsSupportedFormats(String fileName, DocumentFormat expected) {
        FormatDetection detection = FormatDetector.detect(fileName);

        assertThat(detection).isEqualTo(new SupportedFormat(expected));
    }

    @ParameterizedTest
    @CsvSource({"photo.heic", "photo.HEIC", "photo.heif"})
    void heicAndHeifAreUnsupportedWithDedicatedReason(String fileName) {
        FormatDetection detection = FormatDetector.detect(fileName);

        assertThat(detection).isInstanceOfSatisfying(UnsupportedFormat.class,
                unsupported -> assertThat(unsupported.reason())
                        .contains("HEIC")
                        .contains("Le plus compatible")
                        .contains("scanner de documents"));
    }

    @Test
    void unknownExtensionIsUnsupportedWithGenericReason() {
        FormatDetection detection = FormatDetector.detect("document.docx");

        assertThat(detection).isInstanceOfSatisfying(UnsupportedFormat.class,
                unsupported -> assertThat(unsupported.reason()).contains(".docx"));
    }

    @Test
    void missingExtensionIsUnsupported() {
        FormatDetection detection = FormatDetector.detect("README");

        assertThat(detection).isInstanceOf(UnsupportedFormat.class);
    }

    @Test
    void trailingDotWithNoExtensionIsUnsupported() {
        FormatDetection detection = FormatDetector.detect("document.");

        assertThat(detection).isInstanceOf(UnsupportedFormat.class);
    }
}
