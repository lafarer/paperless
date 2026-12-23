package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.text.ExtractedText;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;

@Component
public class CompositeTextExtractor implements TextExtractor {

    private final PdfTextExtractor pdfTextExtractor;
    private final ImageTextExtractor imageTextExtractor;

    public CompositeTextExtractor(PdfTextExtractor pdfTextExtractor, ImageTextExtractor imageTextExtractor) {
        this.pdfTextExtractor = pdfTextExtractor;
        this.imageTextExtractor = imageTextExtractor;
    }

    @Override
    public ExtractedText extract(InputStream content, DocumentFormat format) {
        if (format == DocumentFormat.PDF) {
            byte[] bytes;
            try {
                bytes = content.readAllBytes();
            } catch (IOException e) {
                throw new ExtractionFailedException("Lecture du flux impossible", e);
            }
            return pdfTextExtractor.extract(bytes);
        }
        return imageTextExtractor.extract(content);
    }
}
