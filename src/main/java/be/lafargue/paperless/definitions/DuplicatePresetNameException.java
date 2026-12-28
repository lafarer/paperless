package be.lafargue.paperless.definitions;

public class DuplicatePresetNameException extends RuntimeException {

    public DuplicatePresetNameException(String name) {
        super("Un preset nommé « " + name + " » existe déjà");
    }
}
