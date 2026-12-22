package be.lafargue.paperless.inbox;

import java.io.IOException;

public class UncheckedInboxIOException extends RuntimeException {

    public UncheckedInboxIOException(IOException cause) {
        super("Erreur de lecture de l'inbox", cause);
    }
}
