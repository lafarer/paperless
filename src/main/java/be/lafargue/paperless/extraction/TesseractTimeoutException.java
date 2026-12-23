package be.lafargue.paperless.extraction;

public class TesseractTimeoutException extends RuntimeException {

    public TesseractTimeoutException(String message) {
        super(message);
    }
}
