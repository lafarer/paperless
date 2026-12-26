package be.lafargue.paperless.core.highlight;

import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.PageRect;
import be.lafargue.paperless.core.text.TextNormalizer;
import be.lafargue.paperless.core.text.Word;

import java.util.ArrayList;
import java.util.List;

/**
 * Calcule les rectangles de surlignage des mots-clés d'un type ou d'un tag (tranche 9). Même
 * principe de correspondance que {@link be.lafargue.paperless.core.definitions.KeywordMatch}
 * (séquence de mots normalisés, mot-clé à plusieurs mots cherché comme sous-séquence exacte et
 * contiguë), mais réimplémenté ici, **par page** plutôt que sur le texte entier du document : une
 * limitation acceptée (un mot-clé à cheval sur deux pages n'est pas surligné, cas marginal), qui
 * évite de faire dépendre ce calcul de position d'une classe testée pour un tout autre usage
 * (la correspondance booléenne de {@code KeywordMatch}, utilisée par les tranches 4/5/7/8 déjà
 * faites).
 */
public final class HighlightCalculator {

    private HighlightCalculator() {
    }

    public static List<PageRect> forKeywords(ExtractedText text, List<String> keywords) {
        List<PageRect> rects = new ArrayList<>();
        for (Page page : text.pages()) {
            List<Word> words = page.words();
            List<String> normalizedWords = words.stream().map(Word::normalized).toList();
            for (String keyword : keywords) {
                List<String> phraseWords = normalizedWordsOf(keyword);
                if (phraseWords.isEmpty()) {
                    continue;
                }
                for (int i = 0; i + phraseWords.size() <= normalizedWords.size(); i++) {
                    if (matchesAt(normalizedWords, phraseWords, i)) {
                        for (int j = i; j < i + phraseWords.size(); j++) {
                            rects.add(new PageRect(page.number(), words.get(j).rect()));
                        }
                    }
                }
            }
        }
        return rects;
    }

    private static List<String> normalizedWordsOf(String keyword) {
        return keyword.trim().isEmpty()
                ? List.of()
                : List.of(keyword.trim().split("\\s+")).stream().map(TextNormalizer::normalizeWord).toList();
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
