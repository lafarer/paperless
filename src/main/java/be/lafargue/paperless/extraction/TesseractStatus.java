package be.lafargue.paperless.extraction;

import java.util.List;

public record TesseractStatus(boolean available, List<String> missingLanguages, String errorMessage) {

    static TesseractStatus optimistic() {
        return new TesseractStatus(true, List.of(), null);
    }
}
