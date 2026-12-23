package be.lafargue.paperless.core.definitions;

import be.lafargue.paperless.core.text.TextNormalizer;

import java.util.ArrayList;
import java.util.List;

/**
 * Mots-clés et mode de correspondance (analyse §3.5), mécanisme commun au type et au tag.
 * Recherche sur des mots entiers (comparaison de séquences de mots normalisés, pas une
 * sous-chaîne) : {@code swde} ne trouve pas {@code swde2026}, {@code facture} ne se trouve pas
 * dans {@code facturation}. Un mot-clé à plusieurs mots (« borne de recharge ») est cherché comme
 * sous-séquence exacte et contiguë.
 */
public record KeywordMatch(List<String> keywords, MatchMode mode) {

    public List<String> matchedKeywords(List<String> documentNormalizedWords) {
        List<String> matched = new ArrayList<>();
        for (String keyword : keywords) {
            if (containsPhrase(documentNormalizedWords, normalizedWordsOf(keyword))) {
                matched.add(keyword);
            }
        }
        return matched;
    }

    /**
     * Une liste de mots-clés vide n'est jamais satisfaite, même en mode {@code ALL} : sinon un
     * type mal configuré (aucun mot-clé) correspondrait à tout document par vacuité logique.
     */
    public boolean isSatisfied(List<String> documentNormalizedWords) {
        if (keywords.isEmpty()) {
            return false;
        }
        List<String> matched = matchedKeywords(documentNormalizedWords);
        return mode == MatchMode.ANY ? !matched.isEmpty() : matched.size() == keywords.size();
    }

    private static List<String> normalizedWordsOf(String keyword) {
        return keyword.trim().isEmpty()
                ? List.of()
                : List.of(keyword.trim().split("\\s+")).stream().map(TextNormalizer::normalizeWord).toList();
    }

    private static boolean containsPhrase(List<String> documentWords, List<String> phraseWords) {
        if (phraseWords.isEmpty()) {
            return false;
        }
        for (int i = 0; i + phraseWords.size() <= documentWords.size(); i++) {
            if (matchesAt(documentWords, phraseWords, i)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesAt(List<String> documentWords, List<String> phraseWords, int start) {
        for (int j = 0; j < phraseWords.size(); j++) {
            if (!documentWords.get(start + j).equals(phraseWords.get(j))) {
                return false;
            }
        }
        return true;
    }
}
