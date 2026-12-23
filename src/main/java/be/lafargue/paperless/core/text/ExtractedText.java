package be.lafargue.paperless.core.text;

import java.util.List;

public record ExtractedText(List<Page> pages) {

    public List<Word> words() {
        return pages.stream().flatMap(page -> page.words().stream()).toList();
    }
}
