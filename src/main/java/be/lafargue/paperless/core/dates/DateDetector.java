package be.lafargue.paperless.core.dates;

import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.TextNormalizer;
import be.lafargue.paperless.core.text.Word;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Détection des dates (analyse §5.3 point 3, §7). Fonction pure : ni horloge système
 * ({@code today} est un paramètre), ni dépendance au disque.
 */
public final class DateDetector {

    private DateDetector() {
    }

    public static DateProposition detect(ExtractedText extractedText, String preferredDateLabel, LocalDate today) {
        List<DateCandidate> candidates = new ArrayList<>();
        List<DateHighlight> highlights = new ArrayList<>();
        for (Page page : extractedText.pages()) {
            List<List<Word>> lines = LineGrouper.groupLines(page.words());
            for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
                List<Word> line = lines.get(lineIndex);
                List<String> originalTokens = line.stream().map(Word::original).toList();
                for (DateSpan span : DateTextParser.findIn(originalTokens)) {
                    if (!DatePlausibility.isPlausible(span.date(), today)) {
                        continue;
                    }
                    String label = DateLabelFinder.findLabel(lines, lineIndex, span);
                    DateCandidate candidate = new DateCandidate(span.date(), label);
                    if (!candidates.contains(candidate)) {
                        candidates.add(candidate);
                    }
                    for (Word word : line.subList(span.startIndex(), span.endIndexExclusive())) {
                        highlights.add(new DateHighlight(span.date(), label, page.number(), word.rect()));
                    }
                }
            }
        }
        return new DateProposition(candidates, preselect(candidates, preferredDateLabel), highlights);
    }

    private static DateCandidate preselect(List<DateCandidate> candidates, String preferredDateLabel) {
        if (preferredDateLabel != null) {
            Optional<DateCandidate> preferred = candidates.stream()
                    .filter(candidate -> labelMatches(candidate.label(), preferredDateLabel))
                    .findFirst();
            if (preferred.isPresent()) {
                return preferred.get();
            }
        }
        Optional<DateCandidate> issueDate = candidates.stream()
                .filter(candidate -> resemblesIssueDate(candidate.label()))
                .findFirst();
        if (issueDate.isPresent()) {
            return issueDate.get();
        }
        return candidates.isEmpty() ? null : candidates.getFirst();
    }

    private static boolean labelMatches(String label, String preferredLabel) {
        return normalizedWords(label).equals(normalizedWords(preferredLabel));
    }

    /**
     * Hypothèse (pas précisée dans l'analyse) : un libellé « ressemble à une date d'émission »
     * s'il contient le mot « date » ou « émission », ou se termine par « le » (couvre l'exemple
     * « Liège, le » du §7).
     */
    private static boolean resemblesIssueDate(String label) {
        List<String> words = normalizedWords(label);
        if (words.isEmpty()) {
            return false;
        }
        if (words.contains("date") || words.contains("emission")) {
            return true;
        }
        return words.getLast().equals("le");
    }

    private static List<String> normalizedWords(String label) {
        if (label == null || label.isBlank()) {
            return List.of();
        }
        return Arrays.stream(label.trim().split("\\s+")).map(TextNormalizer::normalizeWord).toList();
    }
}
