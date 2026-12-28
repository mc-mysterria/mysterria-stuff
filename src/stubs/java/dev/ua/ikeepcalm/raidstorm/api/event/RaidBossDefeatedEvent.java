package dev.ua.ikeepcalm.raidstorm.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.*;

public class RaidBossDefeatedEvent extends Event {
    public Map<UUID, Double> getContributors() {
        throw new UnsupportedOperationException();
    }

    public String getBossId() {
        throw new UnsupportedOperationException();
    }

    @Override
    public HandlerList getHandlers() {
        throw new UnsupportedOperationException();
    }

    public static HandlerList getHandlerList() {
        throw new UnsupportedOperationException();
    }
}
