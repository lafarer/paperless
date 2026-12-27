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
import java.util.Set;

/**
 * Détection des dates (analyse §5.3 point 3, §7). Fonction pure : ni horloge système
 * ({@code today} est un paramètre), ni dépendance au disque.
 */
public final class DateDetector {

    /** fr, nl, en (voir {@link #resemblesIssueDate}). */
    private static final Set<String> ISSUE_DATE_WORDS =
            Set.of("date", "emission", "issue", "datum", "afgifte", "uitgifte");

    private DateDetector() {
    }

    /**
     * Résolution règle-ou-type du champ (même précédence que
     * {@link be.lafargue.paperless.core.naming.ArchiveNaming#resolveFileNameTemplate}) : les
     * libellés de la règle choisie priment dès qu'elle en a au moins un, sinon ceux du type
     * retenu, sinon aucun (le repli {@link #resemblesIssueDate} prend alors le relais dans
     * {@link #preselect}).
     */
    public static List<String> resolvePreferredDateLabels(List<String> ruleLabels, List<String> typeLabels) {
        if (ruleLabels != null && !ruleLabels.isEmpty()) {
            return ruleLabels;
        }
        return typeLabels != null ? typeLabels : List.of();
    }

    public static DateProposition detect(ExtractedText extractedText, List<String> preferredDateLabels, LocalDate today) {
        List<DateCandidate> candidates = new ArrayList<>();
        List<DateHighlight> highlights = new ArrayList<>();
        for (Page page : extractedText.pages()) {
            List<List<Word>> lines = LineGrouper.groupLines(page.words());
            for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
                List<Word> line = lines.get(lineIndex);
                List<String> originalTokens = line.stream().map(Word::original).toList();
                int fromIndex = 0;
                for (DateSpan span : DateTextParser.findIn(originalTokens)) {
                    if (!DatePlausibility.isPlausible(span.date(), today)) {
                        fromIndex = span.endIndexExclusive();
                        continue;
                    }
                    String label = DateLabelFinder.findLabel(lines, lineIndex, fromIndex, span);
                    fromIndex = span.endIndexExclusive();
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
        Preselection preselection = preselect(candidates, preferredDateLabels);
        List<DateHighlight> relabeledHighlights = preselection.relabeledFrom() == null ? highlights
                : highlights.stream()
                        .map(highlight -> highlight.date().equals(preselection.relabeledFrom().date())
                                        && highlight.label().equals(preselection.relabeledFrom().label())
                                ? new DateHighlight(highlight.date(), preselection.preselected().label(),
                                        highlight.page(), highlight.rect())
                                : highlight)
                        .toList();
        return new DateProposition(preselection.candidates(), preselection.preselected(), relabeledHighlights);
    }

    /**
     * {@code relabeledFrom} est le candidat brut (avant substitution) quand {@code preselected}
     * vient d'un libellé préféré matché, {@code null} sinon (repli ou première date) — sert à
     * répercuter la même substitution sur {@link DateHighlight} dans {@link #detect}, pour qu'un
     * clic sur un mot surligné produise la même valeur {@code date~libellé} que l'option du
     * sélecteur correspondante (même mot-clé de corrélation dans les deux cas).
     */
    private record Preselection(List<DateCandidate> candidates, DateCandidate preselected,
                                 DateCandidate relabeledFrom) {
    }

    /**
     * Quand un libellé préféré matche (en suffixe, voir {@link #labelMatches}), le libellé
     * configuré lui-même est affiché à la place du libellé brut trouvé (qui porte souvent du
     * texte en trop devant, ex. le titre du document) — remplacé dans {@code candidates} et pas
     * seulement sur la valeur retournée, pour que l'égalité utilisée côté web (quelle option du
     * sélecteur est actuellement choisie) reste cohérente entre les deux.
     */
    private static Preselection preselect(List<DateCandidate> candidates, List<String> preferredDateLabels) {
        for (String preferredLabel : preferredDateLabels) {
            for (int i = 0; i < candidates.size(); i++) {
                DateCandidate candidate = candidates.get(i);
                if (labelMatches(candidate.label(), preferredLabel)) {
                    DateCandidate relabeled = new DateCandidate(candidate.date(), preferredLabel);
                    List<DateCandidate> relabeledCandidates = new ArrayList<>(candidates);
                    relabeledCandidates.set(i, relabeled);
                    return new Preselection(relabeledCandidates, relabeled, candidate);
                }
            }
        }
        Optional<DateCandidate> issueDate = candidates.stream()
                .filter(candidate -> resemblesIssueDate(candidate.label()))
                .findFirst();
        if (issueDate.isPresent()) {
            return new Preselection(candidates, issueDate.get(), null);
        }
        return new Preselection(candidates, candidates.isEmpty() ? null : candidates.getFirst(), null);
    }

    /**
     * Comparaison en suffixe, pas en égalité stricte : le libellé trouvé (tout ce qui précède sur
     * la ligne, {@link DateLabelFinder}) porte souvent du texte devant le mot-clé réel (titre du
     * document, en-tête) pour la première date d'une ligne — seule la fin du libellé doit
     * correspondre au libellé préféré.
     */
    private static boolean labelMatches(String label, String preferredLabel) {
        List<String> labelWords = normalizedWords(label);
        List<String> preferredWords = normalizedWords(preferredLabel);
        if (preferredWords.isEmpty() || preferredWords.size() > labelWords.size()) {
            return false;
        }
        return labelWords.subList(labelWords.size() - preferredWords.size(), labelWords.size()).equals(preferredWords);
    }

    /**
     * Hypothèse (pas précisée dans l'analyse) : un libellé « ressemble à une date d'émission »
     * s'il contient l'un des mots d'émission/date en français, néerlandais ou anglais (même
     * esprit que {@link MonthNames} — union de mots, pas de détection de la langue du document),
     * ou se termine par « le » (fr uniquement, couvre l'exemple « Liège, le » du §7 — pas
     * d'équivalent nl/en à ce jour).
     */
    private static boolean resemblesIssueDate(String label) {
        List<String> words = normalizedWords(label);
        if (words.isEmpty()) {
            return false;
        }
        if (words.stream().anyMatch(ISSUE_DATE_WORDS::contains)) {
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
