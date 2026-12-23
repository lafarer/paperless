package be.lafargue.paperless.definitions;

public class DuplicateTypeIdException extends RuntimeException {

    public DuplicateTypeIdException(String id) {
        super("Un type avec l'identifiant « " + id + " » existe déjà");
    }
}
