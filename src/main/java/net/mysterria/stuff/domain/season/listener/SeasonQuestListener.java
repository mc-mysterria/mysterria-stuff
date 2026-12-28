package net.mysterria.stuff.domain.season.listener;

import com.mysterria.factions.event.FactionMissionCompleteEvent;
import dev.ua.ikeepcalm.coi.api.event.ActingMethodSuccessEvent;
import dev.ua.ikeepcalm.coi.api.event.BrewCompleteEvent;
import dev.ua.ikeepcalm.coi.api.event.CommissionCompletedEvent;
import dev.ua.ikeepcalm.coi.api.event.CreatureKilledEvent;
import dev.ua.ikeepcalm.raidstorm.api.event.RaidBossDefeatedEvent;
import dev.ua.ikeepcalm.vots.api.event.SubspaceRunFinishedEvent;
import net.advancedplugins.bp.impl.actions.containers.ExternalActionContainer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Counts our own systems for Battle Pass quests: a quest of type "mysterria_dungeon" goes up here. */
public class SeasonQuestListener extends ExternalActionContainer {

    public static final List<String> NEEDS = List.of("BattlePass", "CircleOfImagination", "VentureToTheSubspace",
            "MysterriaFactions", "Raidstorm");

    public SeasonQuestListener(JavaPlugin plugin) {
        super(plugin, "mysterria");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreature(CreatureKilledEvent event) {
        count("creature", event.getCreatureKey(), event.getShares().keySet());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDungeon(SubspaceRunFinishedEvent event) {
        count("dungeon", event.getDungeonName(), event.getFinishedPlayers());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMission(FactionMissionCompleteEvent event) {
        count("mission", event.faction(), event.participants());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRaidBoss(RaidBossDefeatedEvent event) {
        count("raid_boss", event.getBossId(), event.getContributors().keySet());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommission(CommissionCompletedEvent event) {
        count("commission", event.getArchetype(), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onActing(ActingMethodSuccessEvent event) {
        count("acting", event.getMethodKey(), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBrew(BrewCompleteEvent event) {
        if (event.isSuccess()) {
            count("brew", event.getPathway(), event.getPlayer());
        }
    }

    private void count(String type, String what, Collection<UUID> players) {
        for (UUID id : players) {
            count(type, what, Bukkit.getPlayer(id));
        }
    }

    private void count(String type, String what, Player player) {
        if (player != null) {
            executionBuilder(type).player(player).root(String.valueOf(what)).progressSingle().buildAndExecute();
        }
    }
}
