package dev.ua.ikeepcalm.vots.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.*;

public class SubspaceRunFinishedEvent extends Event {
    public Set<UUID> getFinishedPlayers() {
        throw new UnsupportedOperationException();
    }

    public String getDungeonName() {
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
