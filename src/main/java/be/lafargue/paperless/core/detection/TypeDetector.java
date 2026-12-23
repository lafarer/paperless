package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Type;

import java.util.Comparator;
import java.util.List;

/**
 * Détection du type d'un document (analyse §5.3 point 1). Le classement « type le plus probable »
 * est un critère provisoire (nombre de mots-clés trouvés, le plus grand en tête, départagé par nom)
 * en attendant le calcul de score de confiance (point ouvert, analyse §14).
 */
public final class TypeDetector {

    private TypeDetector() {
    }

    public static TypeProposition detect(List<String> documentNormalizedWords, List<Type> activeTypes) {
        List<TypeCandidate> candidates = activeTypes.stream()
                .filter(Type::active)
                .filter(type -> type.keywords().isSatisfied(documentNormalizedWords))
                .map(type -> new TypeCandidate(type, type.keywords().matchedKeywords(documentNormalizedWords)))
                .sorted(Comparator
                        .comparingInt((TypeCandidate c) -> c.matchedKeywords().size()).reversed()
                        .thenComparing(c -> c.type().name()))
                .toList();

        String preselectedTypeId = candidates.isEmpty() ? null : candidates.getFirst().type().id();
        return new TypeProposition(candidates, preselectedTypeId);
    }
}
