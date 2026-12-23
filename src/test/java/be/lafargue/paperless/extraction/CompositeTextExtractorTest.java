package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Word;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompositeTextExtractorTest {

    @Test
    void routesPdfWithCleanTextLayerToPdfBoxWithoutOcr() throws IOException {
        TesseractOcr ocr = mock(TesseractOcr.class);
        CompositeTextExtractor extractor = new CompositeTextExtractor(new PdfTextExtractor(ocr), new ImageTextExtractor(ocr));

        ExtractedText text = extractor.extract(
                new ByteArrayInputStream(createTestPdf("Bonjour le monde")), DocumentFormat.PDF);

        assertThat(text.pages().getFirst().ocr()).isFalse();
        verify(ocr, never()).run(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void routesPdfWithGarbledTextLayerToOcr() throws IOException {
        TesseractOcr ocr = mock(TesseractOcr.class);
        List<Word> ocrWords = List.of(new Word("Vrai", "vrai", new NormalizedRect(0, 0, 0.1, 0.1), 0.9));
        when(ocr.run(org.mockito.ArgumentMatchers.any())).thenReturn(ocrWords);
        CompositeTextExtractor extractor = new CompositeTextExtractor(new PdfTextExtractor(ocr), new ImageTextExtractor(ocr));

        String garbledSentence = "a1b2 c3d4 e5f6 g7h8 ".repeat(5);
        ExtractedText text = extractor.extract(
                new ByteArrayInputStream(createTestPdf(garbledSentence)), DocumentFormat.PDF);

        assertThat(text.pages().getFirst().ocr()).isTrue();
        assertThat(text.words()).isEqualTo(ocrWords);
    }

    @Test
    void routesImageDirectlyToOcr() throws IOException {
        TesseractOcr ocr = mock(TesseractOcr.class);
        List<Word> ocrWords = List.of(new Word("Photo", "photo", new NormalizedRect(0, 0, 0.2, 0.2), 0.8));
        when(ocr.run(org.mockito.ArgumentMatchers.any())).thenReturn(ocrWords);
        CompositeTextExtractor extractor = new CompositeTextExtractor(new PdfTextExtractor(ocr), new ImageTextExtractor(ocr));

        ExtractedText text = extractor.extract(createTestPng(), DocumentFormat.PNG);

        assertThat(text.pages()).hasSize(1);
        assertThat(text.pages().getFirst().ocr()).isTrue();
        assertThat(text.words()).isEqualTo(ocrWords);
    }

    private static InputStream createTestPng() throws IOException {
        BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new ByteArrayInputStream(out.toByteArray());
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
