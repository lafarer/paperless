package be.lafargue.paperless.core.document;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentFormatTest {

    @Test
    void exposesContentTypePerFormat() {
        assertThat(DocumentFormat.PDF.contentType()).isEqualTo("application/pdf");
        assertThat(DocumentFormat.JPEG.contentType()).isEqualTo("image/jpeg");
        assertThat(DocumentFormat.PNG.contentType()).isEqualTo("image/png");
    }
}
