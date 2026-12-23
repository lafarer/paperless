package be.lafargue.paperless.definitions;

public class TagNotFoundException extends RuntimeException {

    public TagNotFoundException(String id) {
        super("Aucun tag avec l'identifiant « " + id + " »");
    }
}
