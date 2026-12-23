package net.mysterria.stuff.domain.cosmetic.service;

import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Whether a player wears an aura of CircleOfImagination's Chronicle, which wins over a store aura. Its API has no read
 * for this, so it is looked up by name.
 */
public class ChronicleAuras {

    private boolean found;
    private Method beyonderOf;
    private Method component;
    private Method equippedAura;
    private Object recordType;

    // CircleOfImagination enables after this plugin, so the first question looks it up
    private void find() {
        found = true;
        Plugin coi = Bukkit.getPluginManager().getPlugin("CircleOfImagination");
        if (coi == null) {
            return;
        }
        try {
            ClassLoader loader = coi.getClass().getClassLoader();
            Class<?> beyonder = Class.forName("dev.ua.ikeepcalm.coi.domain.beyonder.model.Beyonder", true, loader);
            Class<?> record = Class.forName("dev.ua.ikeepcalm.coi.domain.chronicle.model.ChronicleRecord", true, loader);
            recordType = record.getField("TYPE").get(null);
            component = beyonder.getMethod("component", Class.forName("dev.ua.ikeepcalm.coi.domain.beyonder.type.ComponentType", true, loader));
            equippedAura = record.getMethod("getEquippedAura");
            beyonderOf = beyonder.getMethod("of", Player.class);
        } catch (ReflectiveOperationException e) {
            unreadable(e);
        }
    }

    public boolean isWorn(Player player) {
        if (!found) {
            find();
        }
        if (beyonderOf == null) {
            return false;
        }
        try {
            Object beyonder = beyonderOf.invoke(null, player);
            return beyonder != null && equippedAura.invoke(component.invoke(beyonder, recordType)) != null;
        } catch (ReflectiveOperationException e) {
            unreadable(e);
            return false;
        }
    }

    private void unreadable(ReflectiveOperationException e) {
        beyonderOf = null;
        PrettyLogger.error("Chronicle auras can't be read any more, so a Chronicle aura and a store aura can show together: " + e);
    }
}
