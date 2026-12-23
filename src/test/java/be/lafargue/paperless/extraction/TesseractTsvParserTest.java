package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.text.Word;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TesseractTsvParserTest {

    private static final String SAMPLE_TSV = """
            level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext
            1\t1\t0\t0\t0\t0\t0\t0\t1000\t1200\t-1\t
            2\t1\t1\t0\t0\t0\t50\t50\t400\t30\t-1\t
            3\t1\t1\t1\t0\t0\t50\t50\t400\t30\t-1\t
            4\t1\t1\t1\t1\t0\t50\t50\t400\t30\t-1\t
            5\t1\t1\t1\t1\t1\t50\t50\t100\t30\t95.5\tBonjour
            5\t1\t1\t1\t1\t2\t160\t50\t120\t30\t92.1\tmonde
            """;

    @Test
    void keepsOnlyWordLevelLines() {
        List<Word> words = TesseractTsvParser.parse(SAMPLE_TSV, 1000, 1200);

        assertThat(words).hasSize(2);
        assertThat(words).extracting(Word::original).containsExactly("Bonjour", "monde");
    }

    @Test
    void computesNormalizedRectFromPixelCoordinates() {
        List<Word> words = TesseractTsvParser.parse(SAMPLE_TSV, 1000, 1200);

        Word bonjour = words.getFirst();
        assertThat(bonjour.rect().x0()).isCloseTo(0.05, within(0.0001));
        assertThat(bonjour.rect().y0()).isCloseTo(50.0 / 1200, within(0.0001));
        assertThat(bonjour.rect().x1()).isCloseTo(0.15, within(0.0001));
        assertThat(bonjour.rect().y1()).isCloseTo(80.0 / 1200, within(0.0001));
    }

    @Test
    void convertsConfidenceToZeroOneRange() {
        List<Word> words = TesseractTsvParser.parse(SAMPLE_TSV, 1000, 1200);

        assertThat(words.getFirst().confidence()).isCloseTo(0.955, within(0.0001));
    }

    @Test
    void normalizesWordAlongsideOriginal() {
        List<Word> words = TesseractTsvParser.parse(SAMPLE_TSV, 1000, 1200);

        assertThat(words.getFirst().normalized()).isEqualTo("bonjour");
    }

    @Test
    void ignoresBlankTrailingLine() {
        List<Word> words = TesseractTsvParser.parse(SAMPLE_TSV + "\n\n", 1000, 1200);

        assertThat(words).hasSize(2);
    }
}
