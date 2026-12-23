package net.mysterria.stuff.domain.cosmetic.service;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Seats displays on a player for their viewers' clients only, so they move with the player without a lag. The server
 * must not know: Paper refuses to teleport a player with real passengers to another world. Name tags, Model Engine and
 * the sword plugin seat things on players too, so whatever else a viewer was last told rides along.
 */
class PassengerMounts extends PacketListenerAbstract {

    private final Map<Integer, Mount> mounts = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Integer, int[]>> others = new ConcurrentHashMap<>();
    private final Set<Integer> players = ConcurrentHashMap.newKeySet();

    PassengerMounts() {
        // before UnlimitedNameTags, which adds its rows at the highest priority
        super(PacketListenerPriority.LOW);
    }

    void open() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    void close() {
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
    }

    void joined(Player player) {
        players.add(player.getEntityId());
    }

    void left(Player player) {
        int id = player.getEntityId();
        players.remove(id);
        mounts.remove(id);
        others.remove(player.getUniqueId());
        others.values().forEach(seen -> seen.remove(id));
    }

    void set(Scene scene) {
        mounts.put(scene.getOwner().getEntityId(), new Mount(scene.displayIds(),
                scene.getViewers().stream().map(Player::getUniqueId).collect(Collectors.toUnmodifiableSet())));
    }

    void clear(Player owner) {
        mounts.remove(owner.getEntityId());
    }

    void send(Player viewer, Player owner) {
        int[] rest = others.getOrDefault(viewer.getUniqueId(), Map.of()).getOrDefault(owner.getEntityId(), new int[0]);
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, new WrapperPlayServerSetPassengers(owner.getEntityId(), rest));
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.SET_PASSENGERS) {
            return;
        }
        WrapperPlayServerSetPassengers packet = new WrapperPlayServerSetPassengers(event);
        UUID viewer = event.getUser().getUUID();
        if (viewer == null || !players.contains(packet.getEntityId())) {
            return;
        }
        Mount mount = mounts.get(packet.getEntityId());
        int[] rest = mount == null ? packet.getPassengers()
                : Arrays.stream(packet.getPassengers()).filter(id -> !mount.holds(id)).toArray();
        others.computeIfAbsent(viewer, ignored -> new ConcurrentHashMap<>()).put(packet.getEntityId(), rest);
        if (mount != null && mount.viewers().contains(viewer)) {
            packet.setPassengers(IntStream.concat(Arrays.stream(rest), Arrays.stream(mount.displays())).toArray());
            event.markForReEncode(true);
        }
    }

    private record Mount(int[] displays, Set<UUID> viewers) {
        boolean holds(int id) {
            return Arrays.stream(displays).anyMatch(display -> display == id);
        }
    }
}
