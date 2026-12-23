package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.text.ExtractedText;

import java.io.InputStream;

public interface TextExtractor {

    ExtractedText extract(InputStream content, DocumentFormat format);
}
