package be.lafargue.paperless.extraction;

public class ExtractionFailedException extends RuntimeException {

    public ExtractionFailedException(String message, Throwable cause) {
        super(message, cause);
    }

    public ExtractionFailedException(String message) {
        super(message);
    }
}
