package net.mysterria.stuff.domain.chat.menu;

import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.mysterria.stuff.domain.chat.model.FeedLine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CaseNotes {

    private static final int PAGE_ROWS = 13;
    private static final int ROW_LETTERS = 19;
    private static final TextColor NAME = TextColor.color(0x5B2C86);

    public static Book book(List<FeedLine> lines) {
        Map<String, Set<String>> said = new LinkedHashMap<>();
        lines.forEach(line -> said.computeIfAbsent(line.getLabel(), name -> new LinkedHashSet<>()).add(line.getBody()));

        List<Component> pages = new ArrayList<>();
        TextComponent.Builder contents = Component.text().append(Component.text("What I have heard", NAME, TextDecoration.BOLD)).append(Component.text("\n\n"));
        said.forEach((name, sentences) -> {
            contents.append(Component.text(name + " (" + sentences.size() + ")\n", NAME).clickEvent(ClickEvent.changePage(pages.size() + 2)));
            pages.addAll(pages(name, sentences));
        });
        if (said.isEmpty()) {
            contents.append(Component.text("Nothing yet."));
        }
        pages.addFirst(contents.build());
        return Book.book(Component.text("Notes"), Component.empty(), pages);
    }

    private static List<Component> pages(String name, Set<String> sentences) {
        List<Component> pages = new ArrayList<>();
        TextComponent.Builder page = null;
        int rows = PAGE_ROWS;
        for (String sentence : sentences) {
            int height = sentence.length() / ROW_LETTERS + 2;
            if (page == null || rows + height > PAGE_ROWS) {
                if (page != null) {
                    pages.add(page.build());
                }
                page = Component.text().append(Component.text(name + "\n\n", NAME, TextDecoration.BOLD));
                rows = 2;
            }
            page.append(Component.text(sentence + "\n\n"));
            rows += height;
        }
        pages.add(page.build());
        return pages;
    }
}
