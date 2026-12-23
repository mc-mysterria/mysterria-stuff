package net.mysterria.stuff.domain.cosmetic.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** The pieces of a font from mysterria-resources tools/cosmetics/build.py, in the order they are drawn. */
@Getter
@AllArgsConstructor
public class Plate {

    private static final char LEFT = '\ue000';
    private static final char RIGHT = '\ue001';
    private static final char CREST = '\ue002';
    private static final char MIDDLE = '\ue010';
    private static final char BACK = '\ue100';
    private static final char FORWARD = '\ue110';
    private static final char OPEN = '\u2000';
    private static final char CLOSE = '\u2001';
    private static final int CAPS = 26;
    private static final int CREST_WIDTH = 60;
    private static final int LARGEST_MIDDLE = 4;
    private static final int SHORTEST = 40;
    private static final int PADDING = 8;

    private final String font;
    private final String ink;

    public String overhead(String name) {
        int width = name.chars().map(Plate::advance).sum() - 1;
        int inner = Math.max(SHORTEST, width + PADDING);
        inner += (inner - width) % 2;
        int total = inner + CAPS;
        int crestAt = (total - CREST_WIDTH) / 2;
        int nameAt = (total - width) / 2;

        StringBuilder frame = new StringBuilder().append(LEFT).append(BACK);
        int left = inner;
        for (int i = LARGEST_MIDDLE; i >= 0; i--) {
            for (; left >= 1 << i; left -= 1 << i) {
                frame.append((char) (MIDDLE + i)).append(BACK);
            }
        }
        frame.append(RIGHT).append(BACK);
        move(frame, crestAt - total);
        String under = piece(frame);
        StringBuilder toName = new StringBuilder().append(BACK);
        move(toName, nameAt - crestAt - CREST_WIDTH);
        StringBuilder rest = new StringBuilder();
        move(rest, total - nameAt - width - 1);
        return under + forward("<white><font:" + font + ">" + CREST + "</font></white>") + piece(toName) + inked(name) + piece(rest);
    }

    public String inChat(String name) {
        return piece(String.valueOf(OPEN)) + inked(name) + piece(String.valueOf(CLOSE));
    }

    private String piece(CharSequence text) {
        return "<white><!shadow><font:" + font + ">" + text + "</font></!shadow></white>";
    }

    private String inked(String name) {
        return forward("<" + ink + ">" + name + "</" + ink + ">");
    }

    /**
     * The game draws text that has a shadow a little in front of text that has none. Without this the frame, the crest on
     * it and the name lie in one plane and flicker through each other. The shadow itself is too faint to be drawn.
     */
    private static String forward(String text) {
        return "<shadow:#00000001>" + text + "</shadow>";
    }

    private static void move(StringBuilder text, int pixels) {
        char first = pixels < 0 ? BACK : FORWARD;
        for (int i = 0, left = Math.abs(pixels); left > 0; i++, left >>= 1) {
            if ((left & 1) == 1) {
                text.append((char) (first + i));
            }
        }
    }

    private static int advance(int letter) {
        return switch (letter) {
            case 'i', '.' -> 2;
            case 'l' -> 3;
            case 't', 'I' -> 4;
            case 'f', 'k' -> 5;
            default -> 6;
        };
    }
}
