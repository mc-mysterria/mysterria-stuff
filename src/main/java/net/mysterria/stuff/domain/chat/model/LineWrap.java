package net.mysterria.stuff.domain.chat.model;

import lombok.Getter;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

// where a line breaks into the rows of the chat window; the same rule as the client's
public class LineWrap {

    private static final int PICTURE_WIDTH = 12;
    private static final int OTHER_WIDTH = 6;
    private static final Map<Integer, Integer> WIDTHS = widths();
    private static final int INDENT = WIDTHS.get((int) ' ');

    @Getter
    private final List<Integer> starts = new ArrayList<>(List.of(0));
    private final int chatWidth;
    private int limit;
    private int position;
    private int width;
    private int wordStart;
    private int wordStartWidth;

    public LineWrap(int chatWidth) {
        this.chatWidth = chatWidth;
        limit = chatWidth;
    }

    public void add(String text, boolean bold) {
        text.codePoints().forEach(c -> add(c, bold));
    }

    private void add(int c, boolean bold) {
        int next = position + Character.charCount(c);
        if (c == '\n') {
            breakAt(next, width, chatWidth);
        } else {
            int advance = WIDTHS.getOrDefault(c, picture(c) ? PICTURE_WIDTH : OTHER_WIDTH) + (bold ? 1 : 0);
            width += advance;
            if (c == ' ') {
                wordStart = next;
                wordStartWidth = width;
            } else if (width > limit) {
                boolean insideWord = wordStart == 0;
                breakAt(insideWord ? position : wordStart, insideWord ? width - advance : wordStartWidth, chatWidth - INDENT);
            }
        }
        position = next;
    }

    // Nexo hands out Yi letters for rank and chat icons
    private static boolean picture(int c) {
        return Character.getType(c) == Character.PRIVATE_USE || Character.UnicodeScript.of(c) == Character.UnicodeScript.YI;
    }

    private void breakAt(int start, int widthBefore, int nextLimit) {
        starts.add(start);
        width -= widthBefore;
        wordStart = 0;
        limit = nextLimit;
    }

    private static Map<Integer, Integer> widths() {
        Properties file = new Properties();
        try (InputStream in = LineWrap.class.getResourceAsStream("/chat-glyph-widths.properties")) {
            file.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<Integer, Integer> widths = new HashMap<>();
        file.forEach((c, width) -> widths.put(Integer.parseInt((String) c, 16), Integer.parseInt((String) width)));
        return widths;
    }
}
