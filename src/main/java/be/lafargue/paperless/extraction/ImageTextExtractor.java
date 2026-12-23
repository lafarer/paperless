package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.Page;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

@Component
public class ImageTextExtractor {

    private final TesseractOcr tesseractOcr;

    public ImageTextExtractor(TesseractOcr tesseractOcr) {
        this.tesseractOcr = tesseractOcr;
    }

    ExtractedText extract(InputStream content) {
        BufferedImage image;
        try {
            image = ImageIO.read(content);
        } catch (IOException e) {
            throw new ExtractionFailedException("Lecture de l'image impossible", e);
        }
        if (image == null) {
            throw new ExtractionFailedException("Format d'image non reconnu");
        }
        return new ExtractedText(List.of(new Page(0, true, tesseractOcr.run(image))));
    }
}
