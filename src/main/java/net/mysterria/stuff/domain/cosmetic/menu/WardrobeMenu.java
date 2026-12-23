package net.mysterria.stuff.domain.cosmetic.menu;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import io.papermc.paper.datacomponent.DataComponentTypes;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import net.mysterria.stuff.domain.cosmetic.service.ChronicleAuras;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticCatalog;
import net.mysterria.stuff.domain.cosmetic.service.SceneService;
import net.mysterria.stuff.domain.cosmetic.service.Wardrobe;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** /cosmetics: a tab for each kind along the top, what the player owns of it below. A click puts it on or takes it off. */
@RequiredArgsConstructor
public class WardrobeMenu {

    private static final int ROWS = 6;
    private static final int COLUMNS = 7;
    private static final int PAGE = 4 * COLUMNS;
    private static final int LAST_ROW = 5;
    private static final int OTHERS = 8;
    private static final int TAKE_OFF = 3;
    /** The buttons are drawn in the window, their items only take the click. */
    private static final String UNSEEN = "minecraft:air";

    private final CosmeticCatalog catalog;
    private final Wardrobe wardrobe;
    private final SceneService scenes;
    private final ChronicleAuras chronicle;
    private final Map<UUID, Tab> lastTab = new HashMap<>();

    public void open(Player player) {
        List<Tab> tabs = tabs(player);
        if (tabs.isEmpty()) {
            player.sendMessage(catalog.message(player, "none"));
            return;
        }
        Tab last = lastTab.get(player.getUniqueId());
        open(player, tabs.contains(last) ? last : tabs.getFirst(), 0);
    }

    /** Puts on or takes off what the player owns, or plays it. False when it is not theirs. */
    public boolean use(Player player, String id) {
        Cosmetic cosmetic = catalog.find(id);
        if (cosmetic == null || !player.hasPermission(cosmetic.permission())) {
            return false;
        }
        if (cosmetic.getSlot() == null) {
            player.performCommand("emote " + id);
        } else {
            toggle(player, cosmetic);
        }
        return true;
    }

    private void open(Player player, Tab tab, int page) {
        lastTab.put(player.getUniqueId(), tab);
        List<Tab> tabs = tabs(player);
        List<Cosmetic> owned = owned(player, tab);
        List<Cosmetic> shown = owned.subList(page * PAGE, Math.min(owned.size(), (page + 1) * PAGE));
        MenuArt art = new MenuArt();
        Map<Integer, GuiItem> items = new HashMap<>();
        for (int i = 0; i < tabs.size(); i++) {
            Tab other = tabs.get(i);
            if (other == tab) {
                art.openTab(i);
            }
            ItemStack icon = icon(other.getIcon(), other.getModel(), catalog.message(player, other.key()));
            items.put(i, new GuiItem(icon, event -> turnTo(player, other, 0)));
        }
        boolean hidden = wardrobe.hidesOthers(player);
        items.put(OTHERS, new GuiItem(icon(hidden ? Material.ENDER_PEARL : Material.ENDER_EYE, null,
                catalog.message(player, hidden ? "others-hidden" : "others-shown")), event -> {
            wardrobe.setHidesOthers(player, !hidden);
            scenes.update(player);
            turnTo(player, tab, page);
        }));
        List<Cosmetic> worn = new ArrayList<>();
        for (int i = 0; i < shown.size(); i++) {
            Cosmetic cosmetic = shown.get(i);
            int row = i / COLUMNS;
            int column = i % COLUMNS + 1;
            if (wardrobe.wears(player, cosmetic)) {
                art.worn(row, column);
                worn.add(cosmetic);
            }
            items.put((row + 1) * 9 + column, new GuiItem(picture(player, cosmetic), event -> {
                if (cosmetic.getSlot() == null) {
                    player.closeInventory();
                    use(player, cosmetic.getId());
                    return;
                }
                use(player, cosmetic.getId());
                turnTo(player, tab, page);
            }));
        }
        if (!worn.isEmpty()) {
            art.takeOff(TAKE_OFF);
            GuiItem button = new GuiItem(icon(Material.PAPER, UNSEEN, catalog.message(player, "take-off")), event -> {
                worn.forEach(cosmetic -> wardrobe.takeOff(player, cosmetic));
                scenes.update(player);
                turnTo(player, tab, page);
            });
            for (int i = 0; i < 3; i++) {
                items.put(LAST_ROW * 9 + TAKE_OFF + i, button);
            }
        }
        if (page > 0) {
            art.previous(1);
            items.put(LAST_ROW * 9 + 1, new GuiItem(icon(Material.PAPER, UNSEEN, Component.text("←")), event -> turnTo(player, tab, page - 1)));
        }
        if (owned.size() > (page + 1) * PAGE) {
            art.next(COLUMNS);
            items.put(LAST_ROW * 9 + COLUMNS, new GuiItem(icon(Material.PAPER, UNSEEN, Component.text("→")), event -> turnTo(player, tab, page + 1)));
        }
        Gui gui = Gui.gui().title(art.title(catalog.message(player, tab.key()))).rows(ROWS).disableAllInteractions().create();
        items.forEach(gui::setItem);
        gui.open(player);
    }

    private void turnTo(Player player, Tab tab, int page) {
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, 0.6f, 1.2f);
        open(player, tab, page);
    }

    private void toggle(Player player, Cosmetic cosmetic) {
        if (wardrobe.wears(player, cosmetic)) {
            wardrobe.takeOff(player, cosmetic);
        } else {
            wardrobe.wear(player, cosmetic);
            if (Slots.AURA.equals(cosmetic.getSlot()) && chronicle.isWorn(player)) {
                player.sendMessage(catalog.message(player, "chronicle"));
            }
        }
        scenes.update(player);
    }

    private List<Tab> tabs(Player player) {
        return List.of(Tab.values()).stream().filter(tab -> !owned(player, tab).isEmpty()).toList();
    }

    private List<Cosmetic> owned(Player player, Tab tab) {
        return catalog.all().stream().filter(tab::holds).filter(cosmetic -> player.hasPermission(cosmetic.permission())).toList();
    }

    private ItemStack picture(Player player, Cosmetic cosmetic) {
        ItemStack item = icon(cosmetic.getIcon(), cosmetic.getPicture(), Component.text(catalog.name(cosmetic, player)));
        List<Component> lines = new ArrayList<>();
        if (cosmetic.getPlate() != null) {
            lines.add(MiniMessage.miniMessage().deserialize(cosmetic.getPlate().inChat(player.getName())));
        }
        if (wardrobe.wears(player, cosmetic)) {
            lines.add(catalog.message(player, "worn").colorIfAbsent(NamedTextColor.GREEN));
        }
        item.lore(lines.stream().map(line -> line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)).toList());
        return item;
    }

    private static ItemStack icon(Material material, String model, Component name) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(name.colorIfAbsent(NamedTextColor.WHITE).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            meta.addItemFlags(ItemFlag.values());
        });
        if (model != null) {
            item.setData(DataComponentTypes.ITEM_MODEL, Key.key(model));
        }
        return item;
    }
}
