package be.lafargue.paperless.definitions;

public class PresetNotFoundException extends RuntimeException {

    public PresetNotFoundException(String id) {
        super("Aucun preset avec l'identifiant « " + id + " »");
    }
}
