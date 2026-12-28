package net.advancedplugins.bp.impl.actions.containers;

import net.advancedplugins.bp.impl.actions.ActionExecutionBuilder;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public class ActionContainer implements Listener {
    public ActionContainer(JavaPlugin plugin) {
    }

    public ActionExecutionBuilder executionBuilder(String type) {
        throw new UnsupportedOperationException();
    }
}
