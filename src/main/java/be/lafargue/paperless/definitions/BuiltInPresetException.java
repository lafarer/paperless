package be.lafargue.paperless.definitions;

/** Un preset intégré (livré avec l'application, classpath) est en lecture seule. */
public class BuiltInPresetException extends RuntimeException {

    public BuiltInPresetException(String id) {
        super("Le preset « " + id + " » est intégré à l'application, il ne peut pas être supprimé");
    }
}
