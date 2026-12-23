package be.lafargue.paperless.definitions;

public class DuplicateCategoryIdException extends RuntimeException {

    public DuplicateCategoryIdException(String id) {
        super("Une catégorie avec l'identifiant « " + id + " » existe déjà");
    }
}
