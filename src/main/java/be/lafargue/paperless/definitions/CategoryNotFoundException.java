package be.lafargue.paperless.definitions;

public class CategoryNotFoundException extends RuntimeException {

    public CategoryNotFoundException(String id) {
        super("Aucune catégorie avec l'identifiant « " + id + " »");
    }
}
