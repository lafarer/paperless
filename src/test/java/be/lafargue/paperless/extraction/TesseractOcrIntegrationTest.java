package be.lafargue.paperless.extraction;

import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.core.text.Word;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;

/**
 * Exercice un vrai processus Tesseract. Passe sans erreur mais sans rien vérifier si Tesseract
 * n'est pas installé sur la machine qui exécute les tests (§9 de l'architecture).
 */
class TesseractOcrIntegrationTest {

    @Test
    void realTesseractExtractsKnownTextFromARenderedImage() {
        PaperlessProperties properties = new PaperlessProperties();
        TesseractAvailabilityChecker checker = new TesseractAvailabilityChecker(
                new RealTesseractProcessLauncher(), properties, mock(TaskScheduler.class));
        checker.check();
        assumeTrue(checker.isAvailable(), "Tesseract ou une des langues fra/nld/eng est absent de cette machine");

        TesseractOcr ocr = new TesseractOcr(new RealTesseractProcessLauncher(), checker, properties);
        BufferedImage image = renderTextImage("FACTURE ENGIE");

        List<Word> words = ocr.run(image);

        assertThat(words)
                .extracting(word -> word.original().toUpperCase())
                .contains("FACTURE", "ENGIE");
        for (Word word : words) {
            assertThat(word.rect().x0()).isBetween(0.0, 1.0);
            assertThat(word.rect().y0()).isBetween(0.0, 1.0);
            assertThat(word.confidence()).isBetween(0.0, 1.0);
        }
    }

    private static BufferedImage renderTextImage(String text) {
        BufferedImage image = new BufferedImage(800, 200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 48));
        g.drawString(text, 40, 110);
        g.dispose();
        return image;
    }
}
