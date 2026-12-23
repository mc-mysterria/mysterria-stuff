package net.mysterria.stuff.domain.joinmessage.model;

import lombok.Getter;
import lombok.Setter;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class MessageEntry {

    private static final Duration FREE_CHANGE_EVERY = Duration.ofDays(30);

    private UUID uuid;
    private String name;
    private List<MessagePair> pairs = new ArrayList<>();
    private String sound;
    private long lastFreeChange;

    public MessageEntry(UUID uuid, String name, String join, String quit) {
        this.uuid = uuid;
        this.name = name;
        pairs.add(new MessagePair(join, quit));
    }

    public MessagePair first() {
        return pairs.getFirst();
    }

    public boolean isPending() {
        return uuid == null;
    }

    public boolean isEmpty() {
        return pairs.stream().allMatch(MessagePair::isEmpty);
    }

    public long nextFreeChange() {
        return lastFreeChange == 0 ? 0 : lastFreeChange + FREE_CHANGE_EVERY.toMillis();
    }
}
