package be.lafargue.paperless.core.dates;

import be.lafargue.paperless.core.text.Word;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Regroupe les mots d'une page en lignes de lecture, par proximité verticale des rectangles
 * (analyse §7 : « le texte qui précède sur la même ligne »). Première utilisation réelle de
 * {@link Word#rect()} dans le code — le surlignage (tranche 9) en aura aussi besoin, mais ce
 * regroupement en lignes est propre à la détection des dates.
 */
public final class LineGrouper {

    private LineGrouper() {
    }

    public static List<List<Word>> groupLines(List<Word> pageWords) {
        List<Word> sorted = pageWords.stream()
                .sorted(Comparator.comparingDouble(LineGrouper::yCenter).thenComparingDouble(w -> w.rect().x0()))
                .toList();
        double tolerance = averageHeight(sorted) / 2;

        List<List<Word>> lines = new ArrayList<>();
        List<Word> currentLine = new ArrayList<>();
        double currentLineY = 0;
        for (Word word : sorted) {
            double y = yCenter(word);
            if (currentLine.isEmpty() || Math.abs(y - currentLineY) <= tolerance) {
                currentLine.add(word);
                currentLineY = currentLine.stream().mapToDouble(LineGrouper::yCenter).average().orElse(y);
            } else {
                lines.add(sortByX(currentLine));
                currentLine = new ArrayList<>(List.of(word));
                currentLineY = y;
            }
        }
        if (!currentLine.isEmpty()) {
            lines.add(sortByX(currentLine));
        }
        return lines;
    }

    private static List<Word> sortByX(List<Word> line) {
        return line.stream().sorted(Comparator.comparingDouble(w -> w.rect().x0())).toList();
    }

    private static double yCenter(Word word) {
        return (word.rect().y0() + word.rect().y1()) / 2;
    }

    private static double averageHeight(List<Word> words) {
        return words.stream()
                .mapToDouble(w -> w.rect().y1() - w.rect().y0())
                .average()
                .orElse(0.01);
    }
}
