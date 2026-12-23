package net.mysterria.stuff.domain.cosmetic.service;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.netty.buffer.ByteBufHelper;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPlayerInventory;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.key.Key;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shows a hat in the helmet slot of the packets, never in the inventory. The client draws an item without an equipment
 * asset on the head itself, so the hat follows every nod without an entity. Runs after HiddenArmor, which empties the
 * slot, and after the sword plugin, which redraws a player's own head there.
 */
class HatPackets extends PacketListenerAbstract {

    /** The model of the hat a player shows right now. The sword plugin puts it on its body rigs. */
    private static final String SHOWN = "mysterria_hat";
    /** Set by the sword plugin while a player sees their own rig, which wears the hat already. */
    private static final String OWN_RIG = "swords_own_rig";
    private static final String WORN = "_worn";
    private static final int MENU_SLOT = 5;
    private static final int INVENTORY_SLOT = 39;

    private final Plugin plugin;
    private final Wardrobe wardrobe;
    private final Map<Integer, Hat> byEntity = new ConcurrentHashMap<>();
    private final Map<UUID, Hat> byOwner = new ConcurrentHashMap<>();

    HatPackets(Plugin plugin, Wardrobe wardrobe) {
        super(PacketListenerPriority.HIGHEST);
        this.plugin = plugin;
        this.wardrobe = wardrobe;
    }

    void open() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    void close() {
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
    }

    Cosmetic shown(UUID player) {
        Hat hat = byOwner.get(player);
        return hat == null ? null : hat.cosmetic;
    }

    /** @param cosmetic null takes the hat off */
    void wear(Player player, Cosmetic cosmetic) {
        // in creative the client decides what is in its inventory, so it must never be told about the hat
        boolean toOwner = cosmetic != null && player.getGameMode() != GameMode.CREATIVE && !player.hasMetadata(OWN_RIG)
                && !Concealment.isBedrock(player);
        Hat before = byOwner.get(player.getUniqueId());
        if (before == null ? cosmetic == null : before.cosmetic == cosmetic && before.toOwner == toOwner) {
            return;
        }
        if (cosmetic == null) {
            byOwner.remove(player.getUniqueId());
            byEntity.remove(player.getEntityId());
            player.removeMetadata(SHOWN, plugin);
        } else {
            Hat hat = new Hat(player, cosmetic, toOwner);
            byOwner.put(player.getUniqueId(), hat);
            byEntity.put(player.getEntityId(), hat);
            player.setMetadata(SHOWN, new FixedMetadataValue(plugin, cosmetic.getModel().toString()));
        }
        if (toOwner || before != null && before.toOwner) {
            player.updateInventory();
        }
        if (before == null || before.cosmetic != cosmetic) {
            player.getTrackedBy().forEach(viewer -> send(viewer, player));
        }
    }

    void left(Player player) {
        byOwner.remove(player.getUniqueId());
        byEntity.remove(player.getEntityId());
        player.removeMetadata(SHOWN, plugin);
    }

    /** The server never mentions an empty helmet slot by itself. */
    void send(Player viewer, Player owner) {
        ItemStack helmet = owner.getInventory().getHelmet();
        viewer.sendEquipmentChange(owner, org.bukkit.inventory.EquipmentSlot.HEAD, helmet == null ? ItemStack.empty() : helmet);
    }

    void resendAll(Player viewer) {
        byOwner.values().stream().map(hat -> hat.owner).filter(owner -> owner.getTrackedBy().contains(viewer)).forEach(owner -> send(viewer, owner));
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (byOwner.isEmpty() || !(event.getPlayer() instanceof Player viewer)) {
            return;
        }
        var type = event.getPacketType();
        if (type == PacketType.Play.Server.ENTITY_EQUIPMENT) {
            dressOthers(event, viewer);
            return;
        }
        Hat hat = byOwner.get(viewer.getUniqueId());
        if (hat == null || !hat.toOwner) {
            return;
        }
        if (type == PacketType.Play.Server.WINDOW_ITEMS && firstNumber(event) == 0) {
            var packet = new WrapperPlayServerWindowItems(event);
            if (packet.getWindowId() == 0 && packet.getItems().size() > MENU_SLOT) {
                var items = new ArrayList<>(packet.getItems());
                items.set(MENU_SLOT, dressed(items.get(MENU_SLOT), hat));
                packet.setItems(items);
                event.markForReEncode(true);
            }
        } else if (type == PacketType.Play.Server.SET_SLOT && firstNumber(event) == 0) {
            var packet = new WrapperPlayServerSetSlot(event);
            if (packet.getWindowId() == 0 && packet.getSlot() == MENU_SLOT) {
                packet.setItem(dressed(packet.getItem(), hat));
                event.markForReEncode(true);
            }
        } else if (type == PacketType.Play.Server.SET_PLAYER_INVENTORY && firstNumber(event) == INVENTORY_SLOT) {
            var packet = new WrapperPlayServerSetPlayerInventory(event);
            if (packet.getSlot() == INVENTORY_SLOT) {
                packet.setStack(dressed(packet.getStack(), hat));
                event.markForReEncode(true);
            }
        }
    }

    /** The entity, window or slot a packet is about. A wrapper would decode its items and send them encoded again. */
    private static int firstNumber(PacketSendEvent event) {
        Object buffer = event.getByteBuf();
        int start = ByteBufHelper.readerIndex(buffer);
        int number = ByteBufHelper.readVarInt(buffer);
        ByteBufHelper.readerIndex(buffer, start);
        return number;
    }

    private void dressOthers(PacketSendEvent event, Player viewer) {
        Hat hat = byEntity.get(event.getLastUsedWrapper() instanceof WrapperPlayServerEntityEquipment decoded ? decoded.getEntityId() : firstNumber(event));
        if (hat == null || viewer.equals(hat.owner) || Concealment.isBedrock(viewer) || wardrobe.hidesOthers(viewer)) {
            return;
        }
        var packet = new WrapperPlayServerEntityEquipment(event);
        List<Equipment> equipment = packet.getEquipment();
        for (Equipment piece : equipment) {
            if (piece.getSlot() == EquipmentSlot.HELMET) {
                piece.setItem(hat.item);
                packet.setEquipment(equipment);
                event.markForReEncode(true);
            }
        }
    }

    /** What the owner gets: their real helmet, name, durability and all, drawn as the hat. Or just the hat. */
    private static com.github.retrooper.packetevents.protocol.item.ItemStack dressed(
            com.github.retrooper.packetevents.protocol.item.ItemStack sent, Hat hat) {
        if (sent == null || sent.isEmpty()) {
            return hat.item;
        }
        ItemStack helmet = SpigotConversionUtil.toBukkitItemStack(sent);
        Equippable equippable = helmet.getData(DataComponentTypes.EQUIPPABLE);
        if (equippable != null) {
            helmet.setData(DataComponentTypes.EQUIPPABLE, equippable.toBuilder().assetId(null).build());
        }
        helmet.setData(DataComponentTypes.ITEM_MODEL, hat.model);
        helmet.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, false);
        return SpigotConversionUtil.fromBukkitItemStack(helmet);
    }

    @RequiredArgsConstructor
    private static class Hat {
        private final Player owner;
        private final Cosmetic cosmetic;
        private final boolean toOwner;
        private final Key model;
        private final com.github.retrooper.packetevents.protocol.item.ItemStack item;

        private Hat(Player owner, Cosmetic cosmetic, boolean toOwner) {
            this(owner, cosmetic, toOwner, Key.key(cosmetic.getModel() + WORN), item(Key.key(cosmetic.getModel() + WORN)));
        }

        private static com.github.retrooper.packetevents.protocol.item.ItemStack item(Key model) {
            ItemStack item = new ItemStack(Material.PAPER);
            item.setData(DataComponentTypes.ITEM_MODEL, model);
            item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
            return SpigotConversionUtil.fromBukkitItemStack(item);
        }
    }
}
