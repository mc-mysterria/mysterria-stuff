package net.mysterria.stuff.domain.joinmessage.service;

import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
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
import net.mysterria.stuff.util.text.ChatKind;

@RequiredArgsConstructor
public class JoinMessageSessionService {

    private static final String COMMAND = "/mysterriastuff joinmsg ";
    private static final int MAX_PAIRS = 3;
    private static final String NO_SOUND = "none";
    private static final TextColor VALUE = TextColor.color(0x7EC8E3);
    private static final TextColor YES = TextColor.color(0x80FF80);
    private static final TextColor NO = TextColor.color(0xFF8080);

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
            token.send(player, ChatKind.WARNING, "already-in-session");
            return;
        }
        if (token.takeOne(player)) {
            begin(player, false, "session-start");
        }
    }

    public void startFree(Player player) {
        if (isInSession(player)) {
            token.send(player, ChatKind.WARNING, "already-in-session");
            return;
        }
        MessageEntry entry = store.resolveEntry(player);
        if (entry == null || entry.isEmpty()) {
            token.send(player, ChatKind.WARNING, "change-needs-item");
        } else if (entry.nextFreeChange() > System.currentTimeMillis()) {
            token.send(player, ChatKind.WARNING, "change-on-cooldown", "date", Feedback.date(entry.nextFreeChange()));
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
                    token.send(player, ChatKind.WARNING, "join-missing-placeholder");
                    return;
                }
                session.setJoinMessage(message);
                session.setStep(SessionStep.AWAITING_QUIT);
                token.send(player, ChatKind.INFO, "join-received");
                token.send(player, ChatKind.INFO, "quit-prompt");
                sendRow(player, cancelButton());
            }
            case AWAITING_QUIT -> {
                if (!message.contains(JoinMessageStore.PLACEHOLDER)) {
                    token.send(player, ChatKind.WARNING, "quit-missing-placeholder");
                    return;
                }
                session.getPairs().add(new MessagePair(session.getJoinMessage(), message));
                token.send(player, ChatKind.INFO, "quit-received");
                if (session.getPairs().size() < MAX_PAIRS) {
                    offerAnother(player, session);
                } else {
                    offerSounds(player, session);
                }
            }
            case CHOOSING_NEXT -> token.send(player, ChatKind.WARNING, "another-use-buttons");
            case CHOOSING_SOUND -> sendSoundUsage(player);
            case AWAITING_CONFIRMATION -> token.send(player, ChatKind.WARNING, "use-buttons");
        }
    }

    public void another(Player player) {
        JoinMessageSession session = current(player);
        if (session == null) {
            return;
        }
        if (session.getStep() != SessionStep.CHOOSING_NEXT) {
            token.send(player, ChatKind.WARNING, "not-ready-to-confirm");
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
            token.send(player, ChatKind.WARNING, "not-ready-to-confirm");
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
            sendSoundUsage(player);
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
            sendSoundUsage(player);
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
            token.send(player, ChatKind.WARNING, "not-ready-to-confirm");
            return;
        }
        sessions.remove(player.getUniqueId());
        store.replaceMessages(player, session.getPairs(), session.getSound(), session.isFree()).thenAccept(saved -> {
            if (saved) {
                token.send(player, ChatKind.INFO, "success");
                player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            } else if (session.isFree()) {
                token.send(player, ChatKind.WARNING, "change-write-error");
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
        token.send(player, ChatKind.WARNING, "write-error");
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
        token.send(player, ChatKind.INFO, "session-cancelled");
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
        token.send(player, ChatKind.INFO, "session-restarted");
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
        token.send(player, ChatKind.INFO, greeting);
        promptJoin(player, session);
    }

    private JoinMessageSession current(Player player) {
        JoinMessageSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            token.send(player, ChatKind.WARNING, "no-active-session");
        }
        return session;
    }

    private void promptJoin(Player player, JoinMessageSession session) {
        token.send(player, ChatKind.INFO, "pair-header", "number", String.valueOf(session.getPairs().size() + 1),
                "max", String.valueOf(MAX_PAIRS));
        token.send(player, ChatKind.INFO, "join-prompt");
        token.send(player, ChatKind.INFO, "format-info");
        if (session.getPairs().isEmpty()) {
            sendRow(player, cancelButton());
        } else {
            sendRow(player, finishButton(), cancelButton());
        }
    }

    private void offerAnother(Player player, JoinMessageSession session) {
        session.setStep(SessionStep.CHOOSING_NEXT);
        token.send(player, ChatKind.INFO, "another-prompt", "count", String.valueOf(session.getPairs().size()),
                "max", String.valueOf(MAX_PAIRS));
        sendRow(player, button("[+ Add another]", VALUE, "another", "Write one more join and quit message"),
                finishButton(), cancelButton());
    }

    private void offerSounds(Player player, JoinMessageSession session) {
        session.setStep(SessionStep.CHOOSING_SOUND);
        token.send(player, ChatKind.INFO, "sound-prompt", "minutes", String.valueOf(sounds.cooldownMinutes()));
        for (JoinSound sound : sounds.sounds()) {
            sendRow(player, button("[▶ Listen]", VALUE, "listen " + sound.getId(), "Only you hear it"),
                    button("[✓ Choose]", YES, "sound " + sound.getId(), "Use this sound"),
                    Component.text(sound.getName()));
        }
        sendRow(player, button("[No sound]", VALUE, "sound " + NO_SOUND, "Join without a sound"), cancelButton());
    }

    private boolean canChooseSound(Player player, JoinMessageSession session) {
        if (session.getStep() == SessionStep.CHOOSING_SOUND || session.getStep() == SessionStep.AWAITING_CONFIRMATION) {
            return true;
        }
        token.send(player, ChatKind.WARNING, "not-ready-for-sound");
        return false;
    }

    private void sendSoundUsage(Player player) {
        token.send(player, ChatKind.WARNING, "sound-use-buttons", "sounds", String.join(", ", sounds.ids()));
    }

    private void showPreview(Player player, JoinMessageSession session, JoinSound sound) {
        token.send(player, ChatKind.INFO, "preview-header");
        List<MessagePair> pairs = session.getPairs();
        for (int i = 0; i < pairs.size(); i++) {
            String number = pairs.size() == 1 ? "" : " " + (i + 1);
            sendRow(player, previewLine("Join" + number + ": ", pairs.get(i).getJoin(), player));
            sendRow(player, previewLine("Quit" + number + ": ", pairs.get(i).getQuit(), player));
        }
        sendRow(player, Component.text("Sound: ").append(Component.text(sound == null ? "none" : sound.getName(), VALUE)));
        token.send(player, ChatKind.INFO, session.isFree() ? "change-confirm-prompt" : "confirm-prompt");
        sendRow(player, button("[✓ Confirm]", YES, "confirm", "Save these messages"),
                button("[↻ Restart]", VALUE, "restart", "Write everything again"),
                cancelButton());
    }

    private Component previewLine(String label, String message, Player player) {
        return Component.text(label)
                .append(AdventureUtil.parsePlayerText(message.replace(JoinMessageStore.PLACEHOLDER, player.getName())));
    }

    private void refund(Player player) {
        ItemDelivery.give(player, token.create(1));
        token.send(player, ChatKind.REWARD, "token-refunded");
    }

    private Component finishButton() {
        return button("[✓ Finish]", YES, "finish", "Go on to the join sound");
    }

    private Component cancelButton() {
        return button("[✗ Cancel]", NO, "cancel", "Stop and change nothing");
    }

    private Component button(String label, TextColor color, String action, String hover) {
        return Component.text(label, color)
                .clickEvent(ClickEvent.runCommand(COMMAND + action))
                .hoverEvent(HoverEvent.showText(Component.text(hover + "\nor type " + COMMAND + action, NamedTextColor.GRAY)));
    }

    private void sendRow(Player player, Component... parts) {
        ChatKind.INFO.send(player, token.getChatLabel(), Component.join(JoinConfiguration.separator(Component.text("  ")), parts));
    }
}
