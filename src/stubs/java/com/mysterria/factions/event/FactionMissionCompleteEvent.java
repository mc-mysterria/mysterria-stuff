package com.mysterria.factions.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.*;

public final class FactionMissionCompleteEvent extends Event {
    public Set<UUID> participants() {
        throw new UnsupportedOperationException();
    }

    public String faction() {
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
