package net.mysterria.stuff.domain.cosmetic.menu;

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
import net.mysterria.stuff.util.text.ChatKind;

/** /cosmetics: a tab for each kind along the top, what the player owns of it below. A click puts it on or takes it off. */
@RequiredArgsConstructor
public class WardrobeMenu {

    private static final int ROWS = 6;
    private static final int COLUMNS = 7;
    private static final int PAGE = 4 * COLUMNS;
    private static final int LAST_ROW = 5;
    private static final int OTHERS = 8;
    private static final int OWN = 7;
    private static final int TAKE_OFF = 3;
    /** The buttons are drawn in the window, their items only take the click. */
    public static final String CHAT_LABEL = "Cosmetics";
    private static final String UNSEEN = "minecraft:air";

    private final CosmeticCatalog catalog;
    private final Wardrobe wardrobe;
    private final SceneService scenes;
    private final ChronicleAuras chronicle;
    private final Map<UUID, Tab> lastTab = new HashMap<>();

    public void open(Player player) {
        List<Tab> tabs = tabs(player);
        if (tabs.isEmpty()) {
            ChatKind.INFO.send(player, CHAT_LABEL, catalog.message(player, "none"));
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

    public void takeOffAll(Player player) {
        wardrobe.takeOffAll(player);
        scenes.update(player);
    }

    private void open(Player player, Tab tab, int page) {
        lastTab.put(player.getUniqueId(), tab);
        List<Tab> tabs = tabs(player);
        List<Cosmetic> owned = owned(player, tab);
        List<Cosmetic> shown = owned.subList(page * PAGE, Math.min(owned.size(), (page + 1) * PAGE));
        MenuArt art = new MenuArt();
        Window window = new Window();
        for (int i = 0; i < tabs.size(); i++) {
            Tab other = tabs.get(i);
            if (other == tab) {
                art.openTab(i);
            }
            ItemStack icon = icon(other.getIcon(), other.getModel(), catalog.message(player, other.key()));
            window.put(i, icon, () -> turnTo(player, other, 0));
        }
        boolean hidden = wardrobe.hidesOthers(player);
        window.put(OTHERS, icon(hidden ? Material.ENDER_PEARL : Material.ENDER_EYE, null,
                catalog.message(player, hidden ? "others-hidden" : "others-shown")), () -> {
            wardrobe.setHidesOthers(player, !hidden);
            scenes.update(player);
            turnTo(player, tab, page);
        });
        if (tab == Tab.AURAS) {
            boolean own = wardrobe.seesOwnAura(player);
            window.put(OWN, icon(own ? Material.PLAYER_HEAD : Material.SKELETON_SKULL, null,
                    catalog.message(player, own ? "own-shown" : "own-hidden")), () -> {
                wardrobe.setSeesOwnAura(player, !own);
                scenes.update(player);
                turnTo(player, tab, page);
            });
        }
        List<Cosmetic> worn = new ArrayList<>();
        for (int i = 0; i < shown.size(); i++) {
            Cosmetic cosmetic = shown.get(i);
            int row = i / COLUMNS;
            int column = i % COLUMNS + 1;
            if (wardrobe.wears(player, cosmetic)) {
                art.worn(row, column);
                worn.add(cosmetic);
            }
            window.put((row + 1) * 9 + column, picture(player, cosmetic), () -> {
                if (cosmetic.getSlot() == null) {
                    player.closeInventory();
                    use(player, cosmetic.getId());
                    return;
                }
                use(player, cosmetic.getId());
                turnTo(player, tab, page);
            });
        }
        if (!worn.isEmpty()) {
            art.takeOff(TAKE_OFF);
            ItemStack button = icon(Material.PAPER, UNSEEN, catalog.message(player, "take-off"));
            for (int i = 0; i < 3; i++) {
                window.put(LAST_ROW * 9 + TAKE_OFF + i, button, () -> {
                    worn.forEach(cosmetic -> wardrobe.takeOff(player, cosmetic));
                    scenes.update(player);
                    turnTo(player, tab, page);
                });
            }
        }
        if (page > 0) {
            art.previous(1);
            window.put(LAST_ROW * 9 + 1, icon(Material.PAPER, UNSEEN, Component.text("←")), () -> turnTo(player, tab, page - 1));
        }
        if (owned.size() > (page + 1) * PAGE) {
            art.next(COLUMNS);
            window.put(LAST_ROW * 9 + COLUMNS, icon(Material.PAPER, UNSEEN, Component.text("→")), () -> turnTo(player, tab, page + 1));
        }
        window.open(player, ROWS, art.title(catalog.message(player, tab.key())));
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
            scenes.preview(player);
            if (Slots.AURA.equals(cosmetic.getSlot()) && chronicle.isWorn(player)) {
                ChatKind.INFO.send(player, CHAT_LABEL, catalog.message(player, "chronicle"));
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
