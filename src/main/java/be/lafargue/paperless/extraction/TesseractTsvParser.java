package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.TextNormalizer;
import be.lafargue.paperless.core.text.Word;

import java.util.ArrayList;
import java.util.List;

/**
 * Parse la sortie TSV de {@code tesseract ... tsv} (colonnes : level, page_num, block_num,
 * par_num, line_num, word_num, left, top, width, height, conf, text). Ne garde que les lignes de
 * niveau mot (level == 5).
 */
final class TesseractTsvParser {

    private static final int WORD_LEVEL = 5;
    private static final int COLUMN_COUNT = 12;

    private TesseractTsvParser() {
    }

    static List<Word> parse(String tsv, int imageWidth, int imageHeight) {
        List<Word> words = new ArrayList<>();
        String[] lines = tsv.split("\n");
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].stripTrailing();
            if (line.isEmpty()) {
                continue;
            }
            String[] columns = line.split("\t", COLUMN_COUNT);
            if (columns.length < COLUMN_COUNT || Integer.parseInt(columns[0].trim()) != WORD_LEVEL) {
                continue;
            }
            String text = columns[11].trim();
            if (text.isEmpty()) {
                continue;
            }
            double left = Double.parseDouble(columns[6].trim());
            double top = Double.parseDouble(columns[7].trim());
            double width = Double.parseDouble(columns[8].trim());
            double height = Double.parseDouble(columns[9].trim());
            double confidence = Double.parseDouble(columns[10].trim()) / 100.0;

            NormalizedRect rect = new NormalizedRect(
                    left / imageWidth,
                    top / imageHeight,
                    (left + width) / imageWidth,
                    (top + height) / imageHeight);
            words.add(new Word(text, TextNormalizer.normalizeWord(text), rect, confidence));
        }
        return words;
    }
}
