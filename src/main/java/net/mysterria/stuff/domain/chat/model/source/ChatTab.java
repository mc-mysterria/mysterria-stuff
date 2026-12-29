package net.mysterria.stuff.domain.chat.model.source;

import lombok.Getter;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

@Getter
public enum ChatTab {
    ALL("All", "Everything you have not switched off"),
    CHAT("Chat", "What players say in chat"),
    QUESTS("Quests", "Quests and the people in them", "Lesson", "Errand", "Case", "Story", "Whisper", "Mission", "Hunt", "Clash", "Town", "Courier", "Seal",
            "Church", "Faction", "Standing", "Prologue"),
    GROUPS("Groups", "Party, church, order, land and lineage", "Party", "Order", "Lineage"),
    NEWS("News", "Joins, deaths, events and reminders", "Players", "News", "Event", "Anchor", "Incursion", "Weekly Pool", "Emporium"),
    SYSTEM("System", "Rewards and answers to your actions");

    private final String title;
    private final String about;
    private final Set<String> labels;

    ChatTab(String title, String about, String... labels) {
        this.title = title;
        this.about = about;
        this.labels = Set.of(labels);
    }

    public static ChatTab labelled(String label) {
        return Arrays.stream(values()).filter(tab -> tab.labels.contains(label)).findFirst().orElse(SYSTEM);
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
