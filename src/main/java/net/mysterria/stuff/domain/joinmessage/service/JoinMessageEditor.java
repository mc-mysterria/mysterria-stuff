package net.mysterria.stuff.domain.joinmessage.service;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.mysterria.stuff.config.models.JoinSound;
import net.mysterria.stuff.domain.chat.service.ChatTabs;
import net.mysterria.stuff.domain.joinmessage.model.JoinMessageDraft;
import net.mysterria.stuff.domain.joinmessage.model.MessageEntry;
import net.mysterria.stuff.domain.joinmessage.model.MessagePair;
import net.mysterria.stuff.util.item.ItemDelivery;
import net.mysterria.stuff.util.item.TokenItem;
import net.mysterria.stuff.util.text.AdventureUtil;
import net.mysterria.stuff.util.text.ChatKind;
import net.mysterria.stuff.util.text.Feedback;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

@RequiredArgsConstructor
public class JoinMessageEditor {

    private static final String USE_PERMISSION = "mysterriastuff.joinmsg.use";
    private static final String MONTHLY_PERMISSION = "mysterriastuff.joinmsg.monthly";
    private static final int MAX_PAIRS = 3;
    private static final int MAX_LENGTH = 256;
    private static final String JOIN = "join";
    private static final String QUIT = "quit";
    private static final MessagePair EXAMPLE = new MessagePair("&b%player% &7has arrived!", "&b%player% &7has left.");
    private static final Duration LIFETIME = Duration.ofHours(1);
    private static final int TEXT_WIDTH = 320;
    private static final int BUTTON_WIDTH = 150;
    private static final TextColor VALUE = TextColor.color(0x7EC8E3);
    private static final TextColor YES = TextColor.color(0x80FF80);
    private static final TextColor NO = TextColor.color(0xFF8080);

    private final JoinMessageStore store;
    private final JoinSoundService sounds;
    private final TokenItem token;
    private final Map<UUID, JoinMessageDraft> drafts = new HashMap<>();
    private final Map<UUID, Integer> owed = new HashMap<>();

    public void open(Player player) {
        if (!player.hasPermission(USE_PERMISSION)) {
            token.send(player, ChatKind.WARNING, "no-permission");
        } else if (!hasFreeChange(player) && token.count(player) == 0) {
            refuse(player);
        } else {
            overview(player, drafts.computeIfAbsent(player.getUniqueId(), id -> draftOf(store.resolveEntry(player))));
        }
    }

    public void discard(Player player) {
        drafts.remove(player.getUniqueId());
    }

    public void joined(Player player) {
        Integer tokens = owed.remove(player.getUniqueId());
        for (int i = 0; tokens != null && i < tokens; i++) {
            refundFailed(player.getUniqueId());
        }
    }

    private void overview(Player player, JoinMessageDraft draft) {
        List<Component> text = new ArrayList<>();
        text.add(Component.text("Everyone online reads your join message when you arrive and your quit message when you leave. "
                + "Write up to " + MAX_PAIRS + " pairs and they take turns."));
        List<ActionButton> buttons = new ArrayList<>();
        List<MessagePair> pairs = draft.getPairs();
        for (int i = 0; i < pairs.size(); i++) {
            int index = i;
            text.add(Component.text("Pair " + (i + 1), VALUE).appendNewline().append(preview(player, pairs.get(i))));
            buttons.add(button("Change pair " + (i + 1), VALUE, answers -> write(player, draft, index, pairs.get(index), null)));
        }
        if (pairs.size() < MAX_PAIRS) {
            buttons.add(button(pairs.isEmpty() ? "Write your messages" : "Add another pair", VALUE,
                    answers -> write(player, draft, pairs.size(), EXAMPLE, null)));
        }
        text.add(Component.text("Join sound: ").append(Component.text(soundName(draft.getSound()), VALUE)));
        buttons.add(button("Choose a join sound", VALUE, answers -> chooseSound(player, draft, draft.getSound())));
        if (!pairs.isEmpty()) {
            text.add(Component.text(hasFreeChange(player)
                    ? "Saving uses your free change. You get the next one in 30 days."
                    : "Saving uses one Custom Message Token.", NamedTextColor.YELLOW));
            buttons.add(button("Save", YES, answers -> save(player, draft)));
        }
        show(player, "Join and quit messages", text, List.of(), buttons, button("Close", NO, answers -> player.closeDialog()));
    }

    private void write(Player player, JoinMessageDraft draft, int index, MessagePair typed, String problem) {
        List<Component> text = new ArrayList<>();
        text.add(Component.text("Write ").append(Component.text(JoinMessageStore.PLACEHOLDER, VALUE))
                .append(Component.text(" where your name goes. An empty field keeps the server's usual line, two empty fields remove the pair.")));
        text.add(colourHelp());
        text.add(Component.text("How it looks", VALUE).appendNewline().append(preview(player, typed)));
        if (problem != null) {
            text.add(Component.text(problem, NO));
        }
        List<DialogInput> inputs = List.of(field(JOIN, "Join message", typed.getJoin()), field(QUIT, "Quit message", typed.getQuit()));
        List<ActionButton> buttons = List.of(
                button("Show how it looks", VALUE, answers -> write(player, draft, index, read(answers), null)),
                button("Done", YES, answers -> keep(player, draft, index, read(answers))));
        show(player, "Pair " + (index + 1), text, inputs, buttons, button("Back", NO, answers -> overview(player, draft)));
    }

    private void keep(Player player, JoinMessageDraft draft, int index, MessagePair typed) {
        if (misses(typed.getJoin()) || misses(typed.getQuit())) {
            write(player, draft, index, typed, "Your " + (misses(typed.getJoin()) ? JOIN : QUIT) + " message needs "
                    + JoinMessageStore.PLACEHOLDER + " where your name goes.");
            return;
        }
        List<MessagePair> pairs = draft.getPairs();
        if (index < pairs.size()) {
            pairs.remove(index);
        }
        if (!typed.isEmpty() && pairs.size() < MAX_PAIRS) {
            pairs.add(Math.min(index, pairs.size()), typed);
        }
        overview(player, draft);
    }

    private void chooseSound(Player player, JoinMessageDraft draft, String picked) {
        List<Component> text = List.of(
                Component.text("Press a sound to hear it. For now only you hear it. When you join, everyone online does, at most once every "
                        + sounds.cooldownMinutes() + " minutes."),
                Component.text("Selected: ").append(Component.text(soundName(picked), VALUE)));
        List<ActionButton> buttons = new ArrayList<>();
        for (JoinSound sound : sounds.sounds()) {
            boolean selected = sound.getId().equals(picked);
            buttons.add(button((selected ? "✔ " : "▶ ") + sound.getName(), selected ? YES : VALUE, answers -> {
                sounds.play(player, sound);
                chooseSound(player, draft, sound.getId());
            }));
        }
        buttons.add(button(picked == null ? "✔ No sound" : "No sound", picked == null ? YES : VALUE,
                answers -> chooseSound(player, draft, null)));
        buttons.add(button("Use this choice", YES, answers -> {
            draft.setSound(picked);
            overview(player, draft);
        }));
        show(player, "Join sound", text, List.of(), buttons, button("Back", NO, answers -> overview(player, draft)));
    }

    private void save(Player player, JoinMessageDraft draft) {
        if (draft.getPairs().isEmpty() || drafts.get(player.getUniqueId()) != draft) {
            return;
        }
        player.closeDialog();
        boolean free = hasFreeChange(player);
        if (!free && !token.takeOne(player)) {
            refuse(player);
            return;
        }
        drafts.remove(player.getUniqueId());
        store.replaceMessages(player, draft.getPairs(), draft.getSound(), free).thenAccept(saved -> {
            if (saved) {
                token.send(player, ChatKind.INFO, "success");
                player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            } else if (free) {
                token.send(player, ChatKind.WARNING, "change-write-error");
            } else {
                refundFailed(player.getUniqueId());
            }
        });
    }

    private void refundFailed(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            owed.merge(id, 1, Integer::sum);
            return;
        }
        ItemDelivery.give(player, token.create(1));
        token.send(player, ChatKind.WARNING, "write-error");
    }

    private boolean hasFreeChange(Player player) {
        MessageEntry entry = store.resolveEntry(player);
        return player.hasPermission(MONTHLY_PERMISSION) && entry != null && !entry.isEmpty()
                && entry.nextFreeChange() <= System.currentTimeMillis();
    }

    private void refuse(Player player) {
        MessageEntry entry = store.resolveEntry(player);
        if (entry == null || entry.isEmpty()) {
            token.send(player, ChatKind.WARNING, "change-needs-item");
        } else if (player.hasPermission(MONTHLY_PERMISSION)) {
            token.send(player, ChatKind.WARNING, "change-on-cooldown", "date", Feedback.date(entry.nextFreeChange()));
        } else {
            token.send(player, ChatKind.WARNING, "change-needs-token");
        }
    }

    private JoinMessageDraft draftOf(MessageEntry entry) {
        JoinMessageDraft draft = new JoinMessageDraft();
        if (entry != null) {
            entry.getPairs().stream().filter(pair -> !pair.isEmpty())
                    .map(pair -> new MessagePair(store.toTyped(pair.getJoin()), store.toTyped(pair.getQuit())))
                    .forEach(draft.getPairs()::add);
            draft.setSound(entry.getSound());
        }
        return draft;
    }

    private MessagePair read(DialogResponseView answers) {
        return new MessagePair(typed(answers.getText(JOIN)), typed(answers.getText(QUIT)));
    }

    private String typed(String text) {
        return text == null || text.isBlank() ? null : cut(text.strip());
    }

    private String cut(String text) {
        return text.substring(0, Math.min(text.length(), MAX_LENGTH));
    }

    private boolean misses(String message) {
        return message != null && !message.contains(JoinMessageStore.PLACEHOLDER);
    }

    private String soundName(String id) {
        JoinSound sound = sounds.find(id);
        return sound == null ? "none" : sound.getName();
    }

    private Component preview(Player player, MessagePair pair) {
        return line(player, "Join: ", pair.getJoin()).appendNewline().append(line(player, "Quit: ", pair.getQuit()));
    }

    private Component line(Player player, String label, String message) {
        return Component.text(label, NamedTextColor.GRAY).append(message == null
                ? Component.text("the server's usual line", NamedTextColor.DARK_GRAY)
                : Component.empty().color(NamedTextColor.WHITE)
                        .append(AdventureUtil.parsePlayerText(message.replace(JoinMessageStore.PLACEHOLDER, player.getName()))));
    }

    private Component colourHelp() {
        Component help = Component.text("Colours: put a code before the text it should change", VALUE).appendNewline();
        for (String sample : List.of("&c", "&6", "&e", "&a", "&b", "&9", "&d", "&7", "&f")) {
            help = help.append(sample(sample, sample)).appendSpace();
        }
        return help.appendNewline()
                .append(sample("&l", "&l bold")).append(Component.text("   "))
                .append(sample("&o", "&o italic")).append(Component.text("   "))
                .append(sample("&n", "&n underlined")).append(Component.text("   &r back to normal"))
                .appendNewline().append(Component.text("Any colour: ")).append(sample("&#FF8AD8", "&#FF8AD8 text"))
                .appendNewline().append(Component.text("Fade: ")).append(example("<gradient:#FFCF72:#FF5555>your text</gradient>"))
                .appendNewline().append(Component.text("Rainbow: ")).append(example("<rainbow>your text</rainbow>"));
    }

    private Component sample(String code, String shown) {
        return AdventureUtil.parsePlayerText(code + "~").replaceText(text -> text.matchLiteral("~").replacement(shown));
    }

    private Component example(String typed) {
        return Component.text(typed, NamedTextColor.GRAY).append(Component.text(" = ")).append(AdventureUtil.parsePlayerText(typed));
    }

    private DialogInput field(String key, String label, String initial) {
        return DialogInput.text(key, Component.text(label)).width(TEXT_WIDTH).maxLength(MAX_LENGTH)
                .initial(initial == null ? "" : cut(initial)).build();
    }

    private ActionButton button(String label, TextColor color, Consumer<DialogResponseView> pressed) {
        return ActionButton.builder(Component.text(label, color)).width(BUTTON_WIDTH)
                .action(DialogAction.customClick((answers, audience) -> pressed.accept(answers),
                        ClickCallback.Options.builder().uses(1).lifetime(LIFETIME).build()))
                .build();
    }

    private void show(Player player, String title, List<Component> text, List<DialogInput> inputs, List<ActionButton> buttons, ActionButton exit) {
        boolean bedrock = ChatTabs.bedrock(player);
        player.showDialog(Dialog.create(dialog -> dialog.empty()
                .base(DialogBase.builder(Component.text(title))
                        // a phone refuses a form while its chat is open, without Escape Geyser sends it again
                        .canCloseWithEscape(!bedrock)
                        .pause(false)
                        // NONE keeps the cursor in place on Java, on Bedrock it sends the old form once more
                        .afterAction(bedrock ? DialogBase.DialogAfterAction.CLOSE : DialogBase.DialogAfterAction.NONE)
                        .body(text.stream().map(paragraph -> DialogBody.plainMessage(paragraph, TEXT_WIDTH)).toList())
                        .inputs(inputs).build())
                .type(DialogType.multiAction(buttons).exitAction(exit).columns(2).build())));
    }
}
