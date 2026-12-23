package be.lafargue.paperless.core.text;

import java.util.List;
import java.util.Set;

/**
 * Détecte une couche texte PDF illisible (D10) : certains PDF scannés par un logiciel tiers
 * portent déjà un OCR historique de mauvaise qualité (colonnes mélangées, lettres et chiffres
 * entrelacés au milieu d'un même mot, ou caractère de bruit d'une cellule de tableau voisine
 * collé au mot). Deux signaux indépendants, détail des seuils en architecture §6.2.
 */
public final class GarbledTextDetector {

    static final int MIN_ALTERNATIONS = 3;
    static final int MIN_SUSPECT_WORDS = 3;
    static final double MIN_SUSPECT_RATIO = 0.03;

    private static final Set<Character> NOISE_CHARACTERS = Set.of('{', '}', '[', ']', '|');

    private GarbledTextDetector() {
    }

    public static boolean isSuspectWord(String word) {
        StringBuilder letterOrDigit = new StringBuilder();
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isLetter(c) || Character.isDigit(c)) {
                letterOrDigit.append(c);
            }
        }
        int alternations = 0;
        for (int i = 1; i < letterOrDigit.length(); i++) {
            boolean previousIsLetter = Character.isLetter(letterOrDigit.charAt(i - 1));
            boolean currentIsLetter = Character.isLetter(letterOrDigit.charAt(i));
            if (previousIsLetter != currentIsLetter) {
                alternations++;
            }
        }
        return alternations >= MIN_ALTERNATIONS;
    }

    public static boolean isPageGarbled(List<String> words) {
        if (words.isEmpty()) {
            return false;
        }
        long suspectCount = words.stream().filter(GarbledTextDetector::isSuspectWord).count();
        if (suspectCount >= MIN_SUSPECT_WORDS && suspectCount >= words.size() * MIN_SUSPECT_RATIO) {
            return true;
        }
        return words.stream().anyMatch(GarbledTextDetector::hasGluedNoiseCharacter);
    }

    static boolean hasGluedNoiseCharacter(String word) {
        boolean hasAlphanumeric = false;
        boolean hasNoise = false;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                hasAlphanumeric = true;
            } else if (NOISE_CHARACTERS.contains(c)) {
                hasNoise = true;
            }
        }
        return hasAlphanumeric && hasNoise;
    }

    public static boolean isPageGarbledByWords(List<Word> words) {
        return isPageGarbled(words.stream().map(Word::original).toList());
    }
}
