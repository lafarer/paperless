package be.lafargue.paperless.extraction;

import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.Word;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PdfTextExtractorIntegrationTest {

    @Test
    void extractsWordsWithNormalizedPositionsWithoutInvokingOcr() throws IOException {
        byte[] pdfBytes = createTestPdf("Bonjour le monde");
        TesseractOcr neverCalledOcr = neverCalledOcr();
        PdfTextExtractor extractor = new PdfTextExtractor(neverCalledOcr);

        ExtractedText text = extractor.extract(pdfBytes);

        assertThat(text.pages()).hasSize(1);
        assertThat(text.pages().getFirst().ocr()).isFalse();
        assertThat(text.words()).extracting(Word::original).containsExactly("Bonjour", "le", "monde");
        assertThat(text.words()).extracting(Word::normalized).containsExactly("bonjour", "le", "monde");
        for (Word word : text.words()) {
            assertThat(word.confidence()).isEqualTo(1.0);
            assertThat(word.rect().x0()).isBetween(0.0, 1.0);
            assertThat(word.rect().y0()).isBetween(0.0, 1.0);
            assertThat(word.rect().x1()).isBetween(0.0, 1.0).isGreaterThan(word.rect().x0());
            assertThat(word.rect().y1()).isBetween(0.0, 1.0).isGreaterThan(word.rect().y0());
        }
    }

    @Test
    void wordsAreOrderedLeftToRight() throws IOException {
        byte[] pdfBytes = createTestPdf("Bonjour le monde");
        PdfTextExtractor extractor = new PdfTextExtractor(neverCalledOcr());

        ExtractedText text = extractor.extract(pdfBytes);

        double previousX = -1;
        for (Word word : text.words()) {
            assertThat(word.rect().x0()).isGreaterThan(previousX);
            previousX = word.rect().x0();
        }
    }

    private static TesseractOcr neverCalledOcr() {
        TesseractProcessLauncher launcher = command -> {
            throw new UnsupportedOperationException("Tesseract ne doit jamais être appelé pour un PDF avec couche texte propre");
        };
        PaperlessProperties properties = new PaperlessProperties();
        TesseractAvailabilityChecker checker =
                new TesseractAvailabilityChecker(launcher, properties, mock(TaskScheduler.class));
        return new TesseractOcr(launcher, checker, properties);
    }

    private static byte[] createTestPdf(String text) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700);
                content.showText(text);
                content.endText();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }
}
