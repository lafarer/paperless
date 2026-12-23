package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.GarbledTextDetector;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.TextNormalizer;
import be.lafargue.paperless.core.text.Word;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
public class PdfTextExtractor {

    private static final int RENDER_DPI = 300;

    private final TesseractOcr tesseractOcr;

    public PdfTextExtractor(TesseractOcr tesseractOcr) {
        this.tesseractOcr = tesseractOcr;
    }

    ExtractedText extract(byte[] bytes) {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            WordCollectingStripper stripper = new WordCollectingStripper();
            stripper.getText(document);

            PDFRenderer renderer = new PDFRenderer(document);
            List<Page> pages = new ArrayList<>();
            List<List<Word>> wordsByPage = stripper.wordsByPage();
            for (int i = 0; i < wordsByPage.size(); i++) {
                List<Word> words = wordsByPage.get(i);
                if (words.isEmpty() || GarbledTextDetector.isPageGarbledByWords(words)) {
                    BufferedImage image = renderer.renderImageWithDPI(i, RENDER_DPI);
                    pages.add(new Page(i, true, tesseractOcr.run(image)));
                } else {
                    pages.add(new Page(i, false, words));
                }
            }
            return new ExtractedText(pages);
        } catch (IOException e) {
            throw new ExtractionFailedException("Lecture du PDF impossible", e);
        }
    }

    /**
     * Découpe chaque {@code writeString} en mots (séparés par des espaces) et reconstitue, pour
     * chaque mot, le rectangle englobant de ses {@link TextPosition}. {@code getX()}/{@code
     * getY()}/{@code getWidth()} sont déjà ajustés par PDFBox pour la rotation de page, origine
     * en haut à gauche — aucune conversion d'axe nécessaire ici.
     */
    private static final class WordCollectingStripper extends PDFTextStripper {

        private final List<List<Word>> pages = new ArrayList<>();
        private List<Word> currentPage;

        WordCollectingStripper() throws IOException {
            setSortByPosition(true);
        }

        List<List<Word>> wordsByPage() {
            return pages;
        }

        @Override
        protected void startPage(PDPage page) throws IOException {
            currentPage = new ArrayList<>();
            super.startPage(page);
        }

        @Override
        protected void endPage(PDPage page) throws IOException {
            pages.add(currentPage);
            super.endPage(page);
        }

        @Override
        protected void writeString(String text, List<TextPosition> textPositions) throws IOException {
            int length = text.length();
            int start = 0;
            while (start < length) {
                while (start < length && Character.isWhitespace(text.charAt(start))) {
                    start++;
                }
                int end = start;
                while (end < length && !Character.isWhitespace(text.charAt(end))) {
                    end++;
                }
                if (end > start) {
                    int safeEnd = Math.min(end, textPositions.size());
                    if (start < safeEnd) {
                        currentPage.add(toWord(text.substring(start, end), textPositions.subList(start, safeEnd)));
                    }
                }
                start = end;
            }
        }

        private static Word toWord(String text, List<TextPosition> positions) {
            double x0 = Double.MAX_VALUE;
            double y0 = Double.MAX_VALUE;
            double x1 = -Double.MAX_VALUE;
            double y1 = -Double.MAX_VALUE;
            for (TextPosition position : positions) {
                x0 = Math.min(x0, position.getX());
                y0 = Math.min(y0, position.getY());
                x1 = Math.max(x1, position.getX() + position.getWidth());
                y1 = Math.max(y1, position.getY() + position.getHeight());
            }
            float pageWidth = positions.getFirst().getPageWidth();
            float pageHeight = positions.getFirst().getPageHeight();
            NormalizedRect rect = new NormalizedRect(
                    x0 / pageWidth, y0 / pageHeight, x1 / pageWidth, y1 / pageHeight);
            return new Word(text, TextNormalizer.normalizeWord(text), rect, 1.0);
        }
    }
}
