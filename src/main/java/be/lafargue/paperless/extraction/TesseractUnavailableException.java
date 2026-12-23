package be.lafargue.paperless.extraction;

public class TesseractUnavailableException extends RuntimeException {

    public TesseractUnavailableException(String message) {
        super(message);
    }
}
