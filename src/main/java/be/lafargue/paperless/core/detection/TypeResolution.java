package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Type;

import java.util.List;

/** Résout le type effectif d'un document (analyse §5.4) : le choix explicite prime sur la détection. */
public final class TypeResolution {

    private TypeResolution() {
    }

    public static String effectiveTypeId(List<String> documentNormalizedWords, List<Type> activeTypes,
                                          String chosenTypeId) {
        if (chosenTypeId != null) {
            return chosenTypeId;
        }
        return TypeDetector.detect(documentNormalizedWords, activeTypes).preselectedTypeId();
    }
}
