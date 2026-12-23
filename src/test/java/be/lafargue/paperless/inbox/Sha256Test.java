package be.lafargue.paperless.inbox;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class Sha256Test {

    @Test
    void hashesAKnownValueCorrectly() throws IOException {
        // echo -n "paperless" | shasum -a 256
        String hash = Sha256.of(new ByteArrayInputStream("paperless".getBytes(StandardCharsets.UTF_8)));

        assertThat(hash).isEqualTo("3aabed2fdda7ceef39fbc0a23b8a586d536973e32c27f462646a1daab496832c");
    }

    @Test
    void differentContentProducesDifferentHash() throws IOException {
        String hashA = Sha256.of(new ByteArrayInputStream("a".getBytes(StandardCharsets.UTF_8)));
        String hashB = Sha256.of(new ByteArrayInputStream("b".getBytes(StandardCharsets.UTF_8)));

        assertThat(hashA).isNotEqualTo(hashB);
    }

    @Test
    void hashIsLowercaseHex() throws IOException {
        String hash = Sha256.of(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)));

        assertThat(hash).matches("[0-9a-f]{64}");
    }
}
