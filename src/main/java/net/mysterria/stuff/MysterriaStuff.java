package net.mysterria.stuff;

import de.skyslycer.hmcwraps.HMCWraps;
import dev.ua.ikeepcalm.coi.api.CircleOfImaginationApi;
import lombok.Getter;
import net.luckperms.api.LuckPermsProvider;
import net.mysterria.stuff.command.admin.BoosterSubcommand;
import net.mysterria.stuff.command.admin.CosmeticSubcommand;
import net.mysterria.stuff.command.admin.JoinMessageSubcommand;
import net.mysterria.stuff.command.admin.LastSprintSubcommand;
import net.mysterria.stuff.command.admin.StuffCommand;
import net.mysterria.stuff.command.admin.Subcommand;
import net.mysterria.stuff.command.admin.TokenSubcommand;
import net.mysterria.stuff.command.player.ChatCommand;
import net.mysterria.stuff.command.player.CosmeticsCommand;
import net.mysterria.stuff.config.ConfigManager;
import net.mysterria.stuff.config.models.Features;
import net.mysterria.stuff.domain.booster.listener.BoosterJoinListener;
import net.mysterria.stuff.domain.booster.service.BoosterPatriarchService;
import net.mysterria.stuff.domain.chat.listener.ZelChatLifecycleListener;
import net.mysterria.stuff.domain.chat.service.ChatShortcutService;
import net.mysterria.stuff.domain.chat.service.ChatTabs;
import net.mysterria.stuff.domain.cosmetic.listener.CosmeticListener;
import net.mysterria.stuff.domain.cosmetic.listener.ShowcaseListener;
import net.mysterria.stuff.domain.cosmetic.listener.WindowListener;
import net.mysterria.stuff.domain.cosmetic.menu.WardrobeMenu;
import net.mysterria.stuff.domain.cosmetic.papi.CosmeticsExpansion;
import net.mysterria.stuff.domain.cosmetic.service.ArrivalService;
import net.mysterria.stuff.domain.cosmetic.service.ChronicleAuras;
import net.mysterria.stuff.domain.cosmetic.service.Concealment;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticCatalog;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticOwnership;
import net.mysterria.stuff.domain.cosmetic.service.SceneService;
import net.mysterria.stuff.domain.cosmetic.service.Showcase;
import net.mysterria.stuff.domain.cosmetic.service.Wardrobe;
import net.mysterria.stuff.domain.drunk.listener.DrunkLogListener;
import net.mysterria.stuff.domain.entity.listener.CamelAiListener;
import net.mysterria.stuff.domain.entity.listener.PlayerSearchListener;
import net.mysterria.stuff.domain.entity.listener.SkeletonHorseListener;
import net.mysterria.stuff.domain.inventory.SlotMemory;
import net.mysterria.stuff.domain.joinmessage.listener.JoinMessageSessionListener;
import net.mysterria.stuff.domain.joinmessage.listener.JoinQuitMessageListener;
import net.mysterria.stuff.domain.joinmessage.service.JoinMessageSessionService;
import net.mysterria.stuff.domain.joinmessage.service.JoinMessageStore;
import net.mysterria.stuff.domain.joinmessage.service.JoinSoundService;
import net.mysterria.stuff.domain.lastsprint.listener.LastSprintJoinListener;
import net.mysterria.stuff.domain.lastsprint.listener.LastSprintKitMenuListener;
import net.mysterria.stuff.domain.lastsprint.service.LastSprintService;
import net.mysterria.stuff.domain.season.listener.SeasonQuestListener;
import net.mysterria.stuff.domain.wrap.listener.UniversalTokenListener;
import net.mysterria.stuff.domain.wrap.menu.WrapExchangeMenu;
import net.mysterria.stuff.domain.wrap.service.WrapCategoryService;
import net.mysterria.stuff.util.file.FileQueue;
import net.mysterria.stuff.util.item.TokenItem;
import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.NamespacedKey;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MysterriaStuff extends JavaPlugin {

    // not in the listener: loading that class needs BattlePass itself
    private static final List<String> SEASON_QUESTS_NEED = List.of("BattlePass", "CircleOfImagination", "VentureToTheSubspace",
            "MysterriaFactions", "Raidstorm");

    private static final List<String> AFK_CHECKS_OF_A_STEP = List.of("EnabledDetections.Look", "EnabledDetections.Move",
            "MovementMagnitude.Enabled", "Protections.Bump", "Protections.HurtByMob");

    @Getter
    private ConfigManager configManager;
    @Getter
    private final List<String> activeFeatures = new ArrayList<>();
    private final List<Subcommand> subcommands = new ArrayList<>();
    private final FileQueue files = new FileQueue();
    private ChatShortcutService chatShortcuts;
    @Getter
    private ChatTabs chatTabs;
    private WrapCategoryService wrapCategories;
    private JoinMessageStore joinMessageStore;
    private JoinMessageSessionService joinMessageSessions;
    private BoosterPatriarchService boosterPatriarch;
    private CosmeticCatalog cosmetics;
    private SceneService scenes;
    private Showcase showcase;

    @Override
    public void onEnable() {
        configManager = new ConfigManager(this);
        PrettyLogger.setDebugMode(configManager.isDebugMode());
        Features features = configManager.getFeatures();

        CamelAiListener camelAi = new CamelAiListener(this);
        register(camelAi, new SkeletonHorseListener(), new PlayerSearchListener());
        camelAi.restoreAlreadyLoadedCamels();
        getServer().getScheduler().runTaskTimer(this, new SlotMemory(), 1L, 1L);
        dropIdleAfkChecks();

        CircleOfImaginationApi coi = loadCoi();
        if (features.isBoosterPatriarch()) {
            enableBoosterPatriarch(coi);
        }
        if (features.isRitualFallbacks()) {
            enableRitualFallbacks();
        }
        if (features.isUniversalToken()) {
            enableUniversalToken();
        }
        if (features.isJoinMessageToken()) {
            enableJoinMessages();
        }
        if (features.isLastSprint()) {
            enableLastSprint();
        }
        if (features.isCosmetics()) {
            enableCosmetics();
        }
        if (features.isChatAliases()) {
            chatShortcuts = new ChatShortcutService(this);
            register(new ZelChatLifecycleListener(chatShortcuts));
            chatShortcuts.scheduleRegistration();
            activeFeatures.add("chat shortcuts");
        }

        if (features.isChatTabs()) {
            chatTabs = new ChatTabs(this, files);
            register(chatTabs);
            ChatCommand chat = new ChatCommand(chatTabs);
            getCommand("chat").setExecutor(chat);
            getCommand("chat").setTabCompleter(chat);
            activeFeatures.add("chat tabs");
        }

        if (getServer().getPluginManager().isPluginEnabled("BreweryX")) {
            register(new DrunkLogListener(new File(getDataFolder(), "drunk-log"), files));
            activeFeatures.add("drunk log");
        }

        if (SEASON_QUESTS_NEED.stream().allMatch(getServer().getPluginManager()::isPluginEnabled)) {
            register(new SeasonQuestListener(this));
            activeFeatures.add("season quests");
        }

        StuffCommand command = new StuffCommand(this, subcommands);
        getCommand("mysterriastuff").setExecutor(command);
        getCommand("mysterriastuff").setTabCompleter(command);
        PrettyLogger.info("Enabled: " + String.join(", ", activeFeatures));
    }

    @Override
    public void onDisable() {
        if (chatShortcuts != null) {
            chatShortcuts.close();
        }
        if (boosterPatriarch != null) {
            boosterPatriarch.shutdown();
        }
        if (joinMessageSessions != null) {
            joinMessageSessions.abandonAll();
        }
        if (showcase != null) {
            showcase.closeAll();
        }
        if (scenes != null) {
            scenes.close();
        }
        files.close();
    }

    public void reload() {
        configManager.load();
        PrettyLogger.setDebugMode(configManager.isDebugMode());
        if (chatShortcuts != null) {
            chatShortcuts.reload();
        }
        if (wrapCategories != null) {
            wrapCategories.reload();
        }
        if (joinMessageStore != null) {
            joinMessageStore.reload();
        }
        if (cosmetics != null) {
            cosmetics.load();
            getServer().getOnlinePlayers().forEach(scenes::update);
        }
    }

    // AFKPlus reads its config at every step of every player, also when no setting needs steps
    private void dropIdleAfkChecks() {
        Plugin afkPlus = getServer().getPluginManager().getPlugin("AFKPlus");
        if (afkPlus == null || AFK_CHECKS_OF_A_STEP.stream().anyMatch(afkPlus.getConfig()::getBoolean)) {
            return;
        }
        PlayerMoveEvent.getHandlerList().unregister(afkPlus);
        activeFeatures.add("AFKPlus without step checks");
    }

    private void enableBoosterPatriarch(CircleOfImaginationApi coi) {
        if (coi == null) {
            PrettyLogger.warn("Booster Patriarch needs CircleOfImagination, skipping");
            return;
        }
        boosterPatriarch = new BoosterPatriarchService(this, coi, configManager.getBoosterSettings(), files);
        register(new BoosterJoinListener(boosterPatriarch));
        subcommands.add(new BoosterSubcommand(boosterPatriarch));
        activeFeatures.add("booster patriarch");
    }

    private void enableRitualFallbacks() {
        PrettyLogger.warn("Ritual fallbacks are disabled: CircleOfImagination 1.6 has no API to report ritual progress");
    }

    private void enableUniversalToken() {
        if (!getServer().getPluginManager().isPluginEnabled("HMCWraps")) {
            PrettyLogger.warn("Universal Wrap Token needs HMCWraps, skipping");
            return;
        }
        HMCWraps hmcWraps = (HMCWraps) getServer().getPluginManager().getPlugin("HMCWraps");
        TokenItem token = new TokenItem("Wrap Token", List.of(new NamespacedKey(this, "universal_token")), configManager::getUniversalToken);
        wrapCategories = new WrapCategoryService(this);
        WrapExchangeMenu menu = new WrapExchangeMenu(this, hmcWraps, configManager, token, wrapCategories);
        register(new UniversalTokenListener(token, menu));
        subcommands.add(new TokenSubcommand(token));
        activeFeatures.add("universal wrap token");
    }

    private void enableJoinMessages() {
        TokenItem token = new TokenItem("Join Message", List.of(new NamespacedKey(this, "joinmsg_token"),
                new NamespacedKey(this, "chatcontrol_token")), configManager::getJoinMessageToken);
        joinMessageStore = new JoinMessageStore(this, files);
        JoinSoundService joinSounds = new JoinSoundService(configManager::getJoinSounds);
        joinMessageSessions = new JoinMessageSessionService(joinMessageStore, joinSounds, token);
        register(new JoinQuitMessageListener(joinMessageStore, joinSounds), new JoinMessageSessionListener(this, token, joinMessageSessions));
        subcommands.add(new JoinMessageSubcommand(token, joinMessageStore, joinSounds, joinMessageSessions));
        activeFeatures.add("join/quit messages");
    }

    private void enableLastSprint() {
        LastSprintService lastSprint = new LastSprintService(this, files);
        register(new LastSprintJoinListener(this, configManager, lastSprint), new LastSprintKitMenuListener());
        subcommands.add(new LastSprintSubcommand(configManager, lastSprint));
        activeFeatures.add("last sprint");
    }

    private void enableCosmetics() {
        for (String needed : List.of("LuckPerms", "packetevents")) {
            if (!getServer().getPluginManager().isPluginEnabled(needed)) {
                PrettyLogger.warn("Cosmetics need " + needed + ", skipping");
                return;
            }
        }
        cosmetics = new CosmeticCatalog(this);
        Wardrobe wardrobe = new Wardrobe(cosmetics);
        Concealment concealment = new Concealment();
        ChronicleAuras chronicle = new ChronicleAuras();
        scenes = new SceneService(this, cosmetics, wardrobe, concealment, chronicle);
        scenes.open();
        CosmeticOwnership ownership = new CosmeticOwnership(this, LuckPermsProvider.get(), cosmetics, wardrobe, scenes, files);
        register(new CosmeticListener(scenes, new ArrivalService(this, wardrobe, concealment, scenes), ownership));
        subcommands.add(new CosmeticSubcommand(cosmetics, ownership));
        WardrobeMenu menu = new WardrobeMenu(cosmetics, wardrobe, scenes, chronicle);
        showcase = new Showcase(this, cosmetics);
        register(new ShowcaseListener(showcase, menu), new WindowListener(this));
        CosmeticsCommand command = new CosmeticsCommand(menu, showcase);
        getCommand("cosmetics").setExecutor(command);
        getCommand("cosmetics").setTabCompleter(command);
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new CosmeticsExpansion(this, cosmetics, wardrobe, scenes).register();
        }
        activeFeatures.add("cosmetics");
    }

    private CircleOfImaginationApi loadCoi() {
        if (!getServer().getPluginManager().isPluginEnabled("CircleOfImagination")) {
            return null;
        }
        return getServer().getServicesManager().load(CircleOfImaginationApi.class);
    }

    private void register(Listener... listeners) {
        for (Listener listener : listeners) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
    }
}
