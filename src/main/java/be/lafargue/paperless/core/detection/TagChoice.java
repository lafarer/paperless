package be.lafargue.paperless.core.detection;

/**
 * Choix de l'utilisateur pour une catégorie (analyse §6.2) : au plus un des deux champs non nul
 * (un tag retenu, ou une valeur saisie librement) ; les deux nuls veut dire « pas encore choisi ».
 */
public record TagChoice(String tagId, String freeText) {

    public static TagChoice empty() {
        return new TagChoice(null, null);
    }

    public static TagChoice ofTag(String tagId) {
        return new TagChoice(tagId, null);
    }

    public static TagChoice ofFreeText(String freeText) {
        return new TagChoice(null, freeText);
    }

    public boolean isPresent() {
        return tagId != null || freeText != null;
    }
}
