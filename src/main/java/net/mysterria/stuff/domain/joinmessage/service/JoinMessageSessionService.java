package net.mysterria.stuff.domain.joinmessage.service;

import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.mysterria.stuff.config.models.JoinSound;
import net.mysterria.stuff.domain.joinmessage.model.JoinMessageSession;
import net.mysterria.stuff.domain.joinmessage.model.MessageEntry;
import net.mysterria.stuff.domain.joinmessage.model.MessagePair;
import net.mysterria.stuff.domain.joinmessage.model.source.SessionStep;
import net.mysterria.stuff.util.item.ItemDelivery;
import net.mysterria.stuff.util.item.TokenItem;
import net.mysterria.stuff.util.text.AdventureUtil;
import net.mysterria.stuff.util.text.Feedback;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@RequiredArgsConstructor
public class JoinMessageSessionService {

    private static final String COMMAND = "/mysterriastuff joinmsg ";
    private static final int MAX_PAIRS = 3;
    private static final String NO_SOUND = "none";

    private final JoinMessageStore store;
    private final JoinSoundService sounds;
    private final TokenItem token;
    private final Map<UUID, JoinMessageSession> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> owed = new HashMap<>();

    public boolean isInSession(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    public void start(Player player) {
        if (isInSession(player)) {
            player.sendMessage(token.message("already-in-session"));
            return;
        }
        if (token.takeOne(player)) {
            begin(player, false, "session-start");
        }
    }

    public void startFree(Player player) {
        if (isInSession(player)) {
            player.sendMessage(token.message("already-in-session"));
            return;
        }
        MessageEntry entry = store.resolveEntry(player);
        if (entry == null || entry.isEmpty()) {
            player.sendMessage(token.message("change-needs-item"));
        } else if (entry.nextFreeChange() > System.currentTimeMillis()) {
            player.sendMessage(token.message("change-on-cooldown", "date", Feedback.date(entry.nextFreeChange())));
        } else {
            begin(player, true, "change-start");
        }
    }

    public void handleChat(Player player, String message) {
        JoinMessageSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        switch (session.getStep()) {
            case AWAITING_JOIN -> {
                if (!message.contains(JoinMessageStore.PLACEHOLDER)) {
                    player.sendMessage(token.message("join-missing-placeholder"));
                    return;
                }
                session.setJoinMessage(message);
                session.setStep(SessionStep.AWAITING_QUIT);
                player.sendMessage(token.message("join-received"));
                player.sendMessage(Component.empty());
                player.sendMessage(token.message("quit-prompt"));
                player.sendMessage(buttons(cancelButton()));
            }
            case AWAITING_QUIT -> {
                if (!message.contains(JoinMessageStore.PLACEHOLDER)) {
                    player.sendMessage(token.message("quit-missing-placeholder"));
                    return;
                }
                session.getPairs().add(new MessagePair(session.getJoinMessage(), message));
                player.sendMessage(token.message("quit-received"));
                if (session.getPairs().size() < MAX_PAIRS) {
                    offerAnother(player, session);
                } else {
                    offerSounds(player, session);
                }
            }
            case CHOOSING_NEXT -> player.sendMessage(token.message("another-use-buttons"));
            case CHOOSING_SOUND -> player.sendMessage(soundUsage());
            case AWAITING_CONFIRMATION -> player.sendMessage(token.message("use-buttons"));
        }
    }

    public void another(Player player) {
        JoinMessageSession session = current(player);
        if (session == null) {
            return;
        }
        if (session.getStep() != SessionStep.CHOOSING_NEXT) {
            player.sendMessage(token.message("not-ready-to-confirm"));
            return;
        }
        session.setStep(SessionStep.AWAITING_JOIN);
        promptJoin(player, session);
    }

    public void finish(Player player) {
        JoinMessageSession session = current(player);
        if (session == null) {
            return;
        }
        boolean betweenPairs = session.getStep() == SessionStep.CHOOSING_NEXT || session.getStep() == SessionStep.AWAITING_JOIN;
        if (session.getPairs().isEmpty() || !betweenPairs) {
            player.sendMessage(token.message("not-ready-to-confirm"));
            return;
        }
        offerSounds(player, session);
    }

    public void listen(Player player, String id) {
        JoinMessageSession session = current(player);
        if (session == null || !canChooseSound(player, session)) {
            return;
        }
        JoinSound sound = sounds.find(id);
        if (sound == null) {
            player.sendMessage(soundUsage());
            return;
        }
        sounds.play(player, sound);
    }

    public void chooseSound(Player player, String id) {
        JoinMessageSession session = current(player);
        if (session == null || !canChooseSound(player, session)) {
            return;
        }
        JoinSound sound = sounds.find(id);
        if (sound == null && !id.equalsIgnoreCase(NO_SOUND)) {
            player.sendMessage(soundUsage());
            return;
        }
        session.setSound(sound == null ? null : sound.getId());
        session.setStep(SessionStep.AWAITING_CONFIRMATION);
        showPreview(player, session, sound);
    }

    public void confirm(Player player) {
        JoinMessageSession session = current(player);
        if (session == null) {
            return;
        }
        if (session.getStep() != SessionStep.AWAITING_CONFIRMATION) {
            player.sendMessage(token.message("not-ready-to-confirm"));
            return;
        }
        sessions.remove(player.getUniqueId());
        store.replaceMessages(player, session.getPairs(), session.getSound(), session.isFree()).thenAccept(saved -> {
            if (saved) {
                player.sendMessage(token.message("success"));
                player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            } else if (session.isFree()) {
                player.sendMessage(token.message("change-write-error"));
            } else {
                refundFailed(player.getUniqueId());
            }
        });
    }

    /** Whoever left while the file was written gets the token when they join again. */
    private void refundFailed(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            owed.merge(id, 1, Integer::sum);
            return;
        }
        player.sendMessage(token.message("write-error"));
        refund(player);
    }

    public void joined(Player player) {
        Integer tokens = owed.remove(player.getUniqueId());
        for (int i = 0; tokens != null && i < tokens; i++) {
            refundFailed(player.getUniqueId());
        }
    }

    public void cancel(Player player) {
        JoinMessageSession session = current(player);
        if (session == null) {
            return;
        }
        sessions.remove(player.getUniqueId());
        player.sendMessage(token.message("session-cancelled"));
        if (!session.isFree()) {
            refund(player);
        }
    }

    public void restart(Player player) {
        JoinMessageSession session = current(player);
        if (session == null) {
            return;
        }
        session.setStep(SessionStep.AWAITING_JOIN);
        session.getPairs().clear();
        player.sendMessage(token.message("session-restarted"));
        promptJoin(player, session);
    }

    public void abandon(Player player) {
        JoinMessageSession session = sessions.remove(player.getUniqueId());
        if (session != null && !session.isFree()) {
            ItemDelivery.give(player, token.create(1));
        }
    }

    public void abandonAll() {
        sessions.keySet().stream().map(Bukkit::getPlayer).filter(player -> player != null).forEach(this::abandon);
    }

    private void begin(Player player, boolean free, String greeting) {
        JoinMessageSession session = new JoinMessageSession(free);
        sessions.put(player.getUniqueId(), session);
        player.sendMessage(Component.empty());
        player.sendMessage(token.message(greeting));
        promptJoin(player, session);
    }

    private JoinMessageSession current(Player player) {
        JoinMessageSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            player.sendMessage(token.message("no-active-session"));
        }
        return session;
    }

    private void promptJoin(Player player, JoinMessageSession session) {
        player.sendMessage(Component.empty());
        player.sendMessage(token.message("pair-header", "number", String.valueOf(session.getPairs().size() + 1),
                "max", String.valueOf(MAX_PAIRS)));
        player.sendMessage(token.message("join-prompt"));
        player.sendMessage(token.message("format-info"));
        player.sendMessage(session.getPairs().isEmpty() ? buttons(cancelButton()) : buttons(finishButton(), cancelButton()));
    }

    private void offerAnother(Player player, JoinMessageSession session) {
        session.setStep(SessionStep.CHOOSING_NEXT);
        player.sendMessage(Component.empty());
        player.sendMessage(token.message("another-prompt", "count", String.valueOf(session.getPairs().size()),
                "max", String.valueOf(MAX_PAIRS)));
        player.sendMessage(buttons(
                button("[+ Add another]", NamedTextColor.AQUA, "another", "Write one more join and quit message"),
                finishButton(), cancelButton()));
    }

    private void offerSounds(Player player, JoinMessageSession session) {
        session.setStep(SessionStep.CHOOSING_SOUND);
        player.sendMessage(Component.empty());
        player.sendMessage(token.message("sound-prompt", "minutes", String.valueOf(sounds.cooldownMinutes())));
        for (JoinSound sound : sounds.sounds()) {
            player.sendMessage(buttons(
                    button("[▶ Listen]", NamedTextColor.YELLOW, "listen " + sound.getId(), "Only you hear it"),
                    button("[✓ Choose]", NamedTextColor.GREEN, "sound " + sound.getId(), "Use this sound"),
                    Component.text(sound.getName(), NamedTextColor.GRAY)));
        }
        player.sendMessage(buttons(
                button("[No sound]", NamedTextColor.WHITE, "sound " + NO_SOUND, "Join without a sound"), cancelButton()));
    }

    private boolean canChooseSound(Player player, JoinMessageSession session) {
        if (session.getStep() == SessionStep.CHOOSING_SOUND || session.getStep() == SessionStep.AWAITING_CONFIRMATION) {
            return true;
        }
        player.sendMessage(token.message("not-ready-for-sound"));
        return false;
    }

    private Component soundUsage() {
        return token.message("sound-use-buttons", "sounds", String.join(", ", sounds.ids()));
    }

    private void showPreview(Player player, JoinMessageSession session, JoinSound sound) {
        player.sendMessage(Component.empty());
        player.sendMessage(token.message("preview-header"));
        List<MessagePair> pairs = session.getPairs();
        for (int i = 0; i < pairs.size(); i++) {
            String number = pairs.size() == 1 ? "" : " " + (i + 1);
            player.sendMessage(previewLine("Join" + number + ": ", pairs.get(i).getJoin(), player));
            player.sendMessage(previewLine("Quit" + number + ": ", pairs.get(i).getQuit(), player));
        }
        player.sendMessage(Component.text("Sound: ", NamedTextColor.GRAY)
                .append(Component.text(sound == null ? "none" : sound.getName(), NamedTextColor.WHITE)));
        player.sendMessage(Component.empty());
        player.sendMessage(token.message(session.isFree() ? "change-confirm-prompt" : "confirm-prompt"));
        player.sendMessage(buttons(
                button("[✓ Confirm]", NamedTextColor.GREEN, "confirm", "Save these messages"),
                button("[↻ Restart]", NamedTextColor.YELLOW, "restart", "Write everything again"),
                cancelButton()));
    }

    private Component previewLine(String label, String message, Player player) {
        return Component.text(label, NamedTextColor.GRAY)
                .append(AdventureUtil.parsePlayerText(message.replace(JoinMessageStore.PLACEHOLDER, player.getName())));
    }

    private void refund(Player player) {
        ItemDelivery.give(player, token.create(1));
        player.sendMessage(token.message("token-refunded"));
    }

    private Component finishButton() {
        return button("[✓ Finish]", NamedTextColor.GREEN, "finish", "Go on to the join sound");
    }

    private Component cancelButton() {
        return button("[✗ Cancel]", NamedTextColor.RED, "cancel", "Stop and change nothing");
    }

    private Component button(String label, NamedTextColor color, String action, String hover) {
        return Component.text(label, color, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand(COMMAND + action))
                .hoverEvent(HoverEvent.showText(Component.text(hover + "\nor type " + COMMAND + action, NamedTextColor.GRAY)));
    }

    private Component buttons(Component... buttons) {
        return Component.join(JoinConfiguration.separator(Component.text("  ")), buttons);
    }
}
