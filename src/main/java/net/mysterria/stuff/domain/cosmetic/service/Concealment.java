package net.mysterria.stuff.domain.cosmetic.service;

import dev.ua.ikeepcalm.coi.api.CircleOfImaginationApi;
import me.libraryaddict.disguise.DisguiseAPI;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;

public class Concealment {

    private static final NamespacedKey COMBAT_UNTIL = new NamespacedKey("mysterriamap", "combat_until");
    private static final NamespacedKey ONBOARDING = new NamespacedKey("mysterria", "onboarding");
    private static final NamespacedKey CINEMATIC = new NamespacedKey("mysterria", "cinematic");

    public boolean isHidden(Player player) {
        return player.isDead() || player.getGameMode() == GameMode.SPECTATOR
                || player.isInvisible() || player.hasPotionEffect(PotionEffectType.INVISIBILITY)
                || isVanished(player)
                || Bukkit.getPluginManager().isPluginEnabled("CircleOfImagination") && CoiStatus.isVanished(player)
                || Bukkit.getPluginManager().isPluginEnabled("LibsDisguises") && DisguiseAPI.isDisguised(player);
    }

    public static boolean isVanished(Player player) {
        return player.getMetadata("vanished").stream().anyMatch(MetadataValue::asBoolean);
    }

    /** CircleOfImagination draws a creature in the player's place, so what is on the body would show inside it. */
    public boolean isInForm(Player player) {
        return player.hasMetadata("mythical_form");
    }

    public boolean isInIntro(Player player) {
        var data = player.getPersistentDataContainer();
        return data.has(ONBOARDING) || data.has(CINEMATIC);
    }

    public boolean isFighting(Player player) {
        Long until = player.getPersistentDataContainer().get(COMBAT_UNTIL, PersistentDataType.LONG);
        return until != null && until > System.currentTimeMillis();
    }

    /** Bedrock clients can't draw these models. Floodgate gives them ids with an empty first half. */
    public static boolean isBedrock(Player player) {
        return player.getUniqueId().getMostSignificantBits() == 0;
    }

    private static class CoiStatus {
        private static boolean isVanished(Player player) {
            CircleOfImaginationApi coi = Bukkit.getServicesManager().load(CircleOfImaginationApi.class);
            return coi != null && coi.statuses().active(player.getUniqueId()).stream().anyMatch(status -> status.getType().equals("VANISH"));
        }
    }
}
