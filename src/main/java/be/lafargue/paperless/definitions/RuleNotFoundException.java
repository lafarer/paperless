package be.lafargue.paperless.definitions;

public class RuleNotFoundException extends RuntimeException {

    public RuleNotFoundException(String id) {
        super("Aucune règle avec l'identifiant « " + id + " »");
    }
}
