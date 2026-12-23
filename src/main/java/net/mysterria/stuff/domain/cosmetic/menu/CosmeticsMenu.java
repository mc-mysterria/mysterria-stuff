package net.mysterria.stuff.domain.cosmetic.menu;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import dev.triumphteam.gui.guis.PaginatedGui;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import net.mysterria.stuff.domain.cosmetic.service.ChronicleAuras;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticCatalog;
import net.mysterria.stuff.domain.cosmetic.service.SceneService;
import net.mysterria.stuff.domain.cosmetic.service.Wardrobe;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

@RequiredArgsConstructor
public class CosmeticsMenu {

    private static final int ROWS = 6;
    private static final int PAGE = 45;

    private final CosmeticCatalog catalog;
    private final Wardrobe wardrobe;
    private final SceneService scenes;
    private final ChronicleAuras chronicle;

    public void open(Player player) {
        open(player, 1);
    }

    private void open(Player player, int page) {
        List<Cosmetic> owned = Slots.ALL.stream()
                .flatMap(slot -> catalog.all().stream().filter(cosmetic -> slot.equals(cosmetic.getSlot())))
                .filter(cosmetic -> player.hasPermission(cosmetic.permission())).toList();
        if (owned.isEmpty()) {
            player.sendMessage(catalog.message(player, "none"));
        }
        PaginatedGui gui = Gui.paginated().title(catalog.message(player, "title")).rows(ROWS).pageSize(PAGE).disableAllInteractions().create();
        for (Cosmetic cosmetic : owned) {
            gui.addItem(new GuiItem(icon(player, cosmetic), event -> {
                toggle(player, cosmetic);
                open(player, gui.getCurrentPageNum());
            }));
        }
        boolean hidden = wardrobe.hidesOthers(player);
        gui.setItem(ROWS, 5, new GuiItem(item(hidden ? Material.ENDER_PEARL : Material.ENDER_EYE,
                catalog.message(player, hidden ? "others-hidden" : "others-shown")), event -> {
            wardrobe.setHidesOthers(player, !hidden);
            scenes.update(player);
            click(player);
            open(player, gui.getCurrentPageNum());
        }));
        if (owned.size() > PAGE) {
            gui.setItem(ROWS, 1, new GuiItem(item(Material.ARROW, Component.text("←")), event -> gui.previous()));
            gui.setItem(ROWS, 9, new GuiItem(item(Material.ARROW, Component.text("→")), event -> gui.next()));
        }
        gui.open(player, page);
    }

    private void toggle(Player player, Cosmetic cosmetic) {
        if (wardrobe.wears(player, cosmetic)) {
            wardrobe.takeOff(player, cosmetic);
        } else if (player.hasPermission(cosmetic.permission())) {
            wardrobe.wear(player, cosmetic);
            if (Slots.AURA.equals(cosmetic.getSlot()) && chronicle.isWorn(player)) {
                player.sendMessage(catalog.message(player, "chronicle"));
            }
        }
        scenes.update(player);
        click(player);
    }

    private ItemStack icon(Player player, Cosmetic cosmetic) {
        ItemStack item = item(cosmetic.getIcon(), Component.text(catalog.name(cosmetic, player)));
        if (wardrobe.wears(player, cosmetic)) {
            item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        }
        return item;
    }

    private static ItemStack item(Material material, Component name) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> meta.displayName(name.colorIfAbsent(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)));
        return item;
    }

    private static void click(Player player) {
        player.playSound(player, Sound.UI_BUTTON_CLICK, 0.4f, 1.2f);
    }
}
