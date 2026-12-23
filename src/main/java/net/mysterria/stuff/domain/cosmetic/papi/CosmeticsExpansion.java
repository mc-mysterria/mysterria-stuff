package net.mysterria.stuff.domain.cosmetic.papi;

import lombok.RequiredArgsConstructor;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.expansion.Relational;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.service.Concealment;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticCatalog;
import net.mysterria.stuff.domain.cosmetic.service.SceneService;
import net.mysterria.stuff.domain.cosmetic.service.Wardrobe;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * %rel_cosmetics_name%: the name over the head as this viewer sees it, framed or plain.
 * %rel_cosmetics_nameplate%: the nameplate's id when this viewer sees one, else empty.
 * %cosmetics_chat_name%: the name in chat, which is the same for everybody.
 */
@RequiredArgsConstructor
public class CosmeticsExpansion extends PlaceholderExpansion implements Relational {

    private final Plugin plugin;
    private final CosmeticCatalog catalog;
    private final Wardrobe wardrobe;
    private final SceneService scenes;

    @Override
    public String getIdentifier() {
        return "cosmetics";
    }

    @Override
    public String getAuthor() {
        return "ikeepcalm";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        if (player == null || !params.equals("chat_name")) {
            return null;
        }
        Cosmetic nameplate = scenes.shownNameplate(player);
        return nameplate == null ? plain(player) : nameplate.getPlate().inChat(player.getName());
    }

    @Override
    public String onPlaceholderRequest(Player viewer, Player owner, String params) {
        Cosmetic nameplate = scenes.shownNameplate(owner);
        if (Concealment.isBedrock(viewer) || !viewer.equals(owner) && wardrobe.hidesOthers(viewer)) {
            nameplate = null;
        }
        return switch (params) {
            case "name" -> nameplate == null ? plain(owner) : nameplate.getPlate().overhead(owner.getName());
            case "nameplate" -> nameplate == null ? "" : nameplate.getId();
            default -> null;
        };
    }

    private String plain(Player player) {
        return catalog.getPlainName().replace("{name}", player.getName());
    }
}
