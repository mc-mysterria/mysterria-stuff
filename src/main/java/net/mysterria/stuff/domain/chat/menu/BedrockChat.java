package net.mysterria.stuff.domain.chat.menu;

import net.mysterria.stuff.domain.chat.model.ChatSettings;
import net.mysterria.stuff.domain.chat.model.FeedLine;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

// Bedrock has neither clickable chat nor our shader, so the tabs are forms there
public class BedrockChat {

    private static final int LINES = 40;
    private static final String PICTURES = "[\\p{IsYi}\\uE000-\\uF8FF]\\s*";

    public static void tabs(Player player, Consumer<ChatTab> open, Runnable choose) {
        SimpleForm.Builder form = SimpleForm.builder().title("Chat").content("What do you want to read?");
        for (ChatTab tab : ChatTab.values()) {
            form.button(tab.getTitle() + "\n" + tab.getAbout());
        }
        form.button("Choose what chat shows");
        form.validResultHandler(answer -> {
            if (answer.clickedButtonId() < ChatTab.values().length) {
                open.accept(ChatTab.values()[answer.clickedButtonId()]);
            } else {
                choose.run();
            }
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    public static void lines(Player player, ChatTab tab, List<FeedLine> lines, Runnable back) {
        List<FeedLine> latest = lines.subList(Math.max(0, lines.size() - LINES), lines.size()).reversed();
        String text = latest.isEmpty() ? "Nothing here yet."
                : "Newest first.\n\n" + latest.stream().map(BedrockChat::text).collect(Collectors.joining("\n\n"));
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), SimpleForm.builder().title(tab.getTitle()).content(text)
                .button("Back").validResultHandler(answer -> back.run()));
    }

    public static void choose(Player player, ChatSettings settings, Consumer<ChatSettings> save) {
        CustomForm.Builder form = CustomForm.builder().title(ChatChoice.QUESTION).label(ChatChoice.RULE);
        ChatChoice.CHOICES.forEach(tab -> form.toggle(tab.getAbout(), !settings.getMuted().contains(tab)));
        form.validResultHandler(answer -> {
            Set<ChatTab> muted = EnumSet.noneOf(ChatTab.class);
            for (ChatTab tab : ChatChoice.CHOICES) {
                if (!answer.<Boolean>next()) {
                    muted.add(tab);
                }
            }
            save.accept(new ChatSettings(muted, settings.getWidth()));
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private static String text(FeedLine line) {
        String text = line.getLabel().isEmpty() ? line.getBody() : "§e" + line.getLabel() + "§r » " + line.getBody();
        return text.replaceAll(PICTURES, "");
    }
}
