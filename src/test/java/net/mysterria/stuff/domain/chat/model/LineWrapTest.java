package net.mysterria.stuff.domain.chat.model;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LineWrapTest {

    @Test
    void breaksWhereTheClientDoes() {
        assertEquals(List.of(""), rows(""));
        assertEquals(List.of("i".repeat(160)), rows("i".repeat(160)));
        assertEquals(List.of("i".repeat(160), "i"), rows("i".repeat(161)));
        assertEquals(List.of("one\n", "", "two"), rows("one\n\ntwo").stream().map(row -> row.equals("\n") ? "" : row).toList());
        assertEquals(List.of("Mr. Rook » He stole my pattern, and now he wants me hanged ", "for a book? I never crossed the street."),
                rows("Mr. Rook » He stole my pattern, and now he wants me hanged for a book? I never crossed the street."));
    }

    private static List<String> rows(String text) {
        LineWrap wrap = new LineWrap(320);
        wrap.add(text, false);
        List<Integer> starts = wrap.getStarts();
        return IntStream.range(0, starts.size())
                .mapToObj(row -> text.substring(starts.get(row), row + 1 == starts.size() ? text.length() : starts.get(row + 1))).toList();
    }
}
