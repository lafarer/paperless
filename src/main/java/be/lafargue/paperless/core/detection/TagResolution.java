package be.lafargue.paperless.core.detection;

/**
 * Résout le choix effectif d'une catégorie (analyse §5.4) : un choix explicite (tag ou saisie)
 * prime toujours sur un recalcul. Contrairement à la règle, l'analyse ne décrit pas de
 * réconciliation à trois états pour les tags — comme pour la date, un choix explicite reste
 * respecté même s'il ne correspond plus aux candidates après recalcul.
 */
public final class TagResolution {

    private TagResolution() {
    }

    public static TagChoice effectiveChoice(CategoryTagProposition proposition, TagChoice chosen) {
        if (chosen != null && chosen.isPresent()) {
            return chosen;
        }
        return proposition.preselectedTagId() == null ? TagChoice.empty() : TagChoice.ofTag(proposition.preselectedTagId());
    }
}
