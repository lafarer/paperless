package be.lafargue.paperless.definitions;

public class DuplicateTagIdException extends RuntimeException {

    public DuplicateTagIdException(String id) {
        super("Un tag avec l'identifiant « " + id + " » existe déjà");
    }
}
