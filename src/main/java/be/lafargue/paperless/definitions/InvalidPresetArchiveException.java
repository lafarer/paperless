package be.lafargue.paperless.definitions;

/** Un {@code .zip} importé n'a pas le format attendu (manifeste absent, YAML illisible). */
public class InvalidPresetArchiveException extends RuntimeException {

    public InvalidPresetArchiveException(String message) {
        super(message);
    }

    public InvalidPresetArchiveException(String message, Throwable cause) {
        super(message, cause);
    }
}
