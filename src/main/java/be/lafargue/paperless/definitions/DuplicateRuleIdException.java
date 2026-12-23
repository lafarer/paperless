package be.lafargue.paperless.definitions;

public class DuplicateRuleIdException extends RuntimeException {

    public DuplicateRuleIdException(String id) {
        super("Une règle avec l'identifiant « " + id + " » existe déjà");
    }
}
