package be.lafargue.paperless.web;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentIdTest {

    @Test
    void roundTripsASimpleRelativePath() {
        Path original = Path.of("facture.pdf");

        assertThat(DocumentId.decode(DocumentId.encode(original))).isEqualTo(original);
    }

    @Test
    void roundTripsANestedRelativePath() {
        Path original = Path.of("travail/2026/fiche-de-paie.pdf");

        assertThat(DocumentId.decode(DocumentId.encode(original))).isEqualTo(original);
    }

    @Test
    void encodedIdContainsNoSlash() {
        String id = DocumentId.encode(Path.of("travail/2026/fiche-de-paie.pdf"));

        assertThat(id).doesNotContain("/");
    }

    @Test
    void invalidBase64IsRejected() {
        assertThatThrownBy(() -> DocumentId.decode("not a valid base64 id!!"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
