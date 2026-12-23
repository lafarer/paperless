package be.lafargue.paperless.definitions;

public class TypeNotFoundException extends RuntimeException {

    public TypeNotFoundException(String id) {
        super("Aucun type avec l'identifiant « " + id + " »");
    }
}
