package com.MechGaming.playersettlements.config;

import com.MechGaming.playersettlements.common.SettlementModePolicy;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Core rules and optional systems have separate files but one server snapshot. */
public final class SettlementConfig {
    // Config Name variables
    public static final String CORE_FILE = "PlayerSettlements.cfg";
    public static final String WORLD_SETTLEMENT_FILE = "PlayerSettlements-World-Settlement.cfg";
    public static final String ZONES_FILE = "PlayerSettlements-Zones.cfg";
    public static final String Misc_FEATURES_FILE = "PlayerSettlements-Miscellaneous-Features.cfg";

    // The config files
    private static Configuration config, miscFeaturesConfig, worldSettlementConfig, zonesConfig;
    public static boolean worldSettlementPreventFire, preventMobSpawning, worldSettlementPreventMobGriefing, outpostEnabled = false;
    public static int outpostLifetimeMinutes = 60, outpostDailyAllowance = 1;

    // Declare variables
    public static int worldSettlementSize=20,worldSettlementFlags=1,worldSettlementMinimumPlayers=9,
            radius=32,requiredFlags=1,requiredPlayers=1,maxPlayers=64,proposalMinutes=10,
            maxSettlements=512,maxZones=512,maxZoneSize=4096,spawnMinDistance=16,
            spawnMaxDistance=64, firstSettlementDistance=0,decaySeconds=300, maxNpcs=8,
            maxBlueprintVolume=32768,raidWaves=3,raidMobsPerWave=4,raidRewardEmeralds=4,
            raidIntervalMinutes=0;
    public static boolean worldSettlement=true,onlyWorldSettlement=true,showFlagCount=false,
            respawnOnlyInSettlements=true,defaultAllowed=true, protectClaims=true,
            preventBuildOutsideZones=false,decayOutsideZones=false,advancedZoneSettings=false,
            mobsAttackSettlement=false,requireMobZone=false,raidsWithoutRuin=false,warsWithoutRuin=false,
            makeWorldSettlementWorldSpawn=true,worldSettlementRequireRespawnPoints=false,
            countWaystones=true, mobDestruction=false,mobPlacement=false,autoRepair=true,
            enableNpcs=true,warGhostProtection=true,allowNpcStructures=false,zones=false,
            miscFeatures=false;
    public static String worldSettlementSizeUnit="settlements";
    public static String[] settlementRequiredBlocks=new String[0],worldSettlementRequiredBlocks={"minecraft:bed"},
            blacklist=new String[0], raidEntities={"minecraft:zombie","minecraft:skeleton","minecraft:spider"};

    // Other stuff
    private SettlementConfig() { }

    /** Open optional files only when enabled, already present, or holding legacy data. */
    public static void load(File file) {
        File directory = file.getParentFile();
        File coreFile = SettlementConfigFiles.resolve(directory, CORE_FILE);
        File worldFile = SettlementConfigFiles.resolve(directory, WORLD_SETTLEMENT_FILE);
        File zonesFile = SettlementConfigFiles.resolve(directory, ZONES_FILE);
        File miscFile = SettlementConfigFiles.resolve(directory, Misc_FEATURES_FILE);
        File oldFeatures = SettlementConfigFiles.resolve(directory, "playersettlements-features.cfg");
        File oldOptional = SettlementConfigFiles.resolve(directory, "PlayerSettlements-Optional-Features.cfg");
        for (String alias : new String[] {"PlayerSettlements-optional-features.cfg",
                "playersettlements-optional-features.cfg"}) {
            File older = SettlementConfigFiles.resolve(directory, alias);
            SettlementConfigFiles.migrateConfiguration(older, oldOptional);
        }
        for (String name : new String[] {"PlayerSettlements-World-Colony.cfg",
                "PlayerSettlements-WorldColony.cfg", "PlayerSettlements-WorldSettlement.cfg",
                "PlayerSettlements-World-Settlements.cfg"}) {
            SettlementConfigFiles.migrateConfiguration(SettlementConfigFiles.resolve(directory, name), worldFile);
        }
        File lowercaseCore = SettlementConfigFiles.resolve(directory, "playersettlements.cfg");
        if (!coreFile.equals(lowercaseCore)) SettlementConfigFiles.migrateConfiguration(lowercaseCore, coreFile);
        config = open(coreFile);
        boolean legacyWorld = config.hasKey("settlements", "worldSettlement");
        boolean worldDefault = !legacyWorld || config.getCategory("settlements").get("worldSettlement").getBoolean(true);
        worldSettlement = config.getBoolean("worldSettlement", "extrafeatures", worldDefault,
                "Enable World Settlement.");
        boolean legacyZones = config.hasCategory("zones");
        boolean legacyMisc = oldOptional.isFile() || oldFeatures.isFile();
        for (String category : new String[] {"blueprints", "npc", "npcs", "defense", "raids", "war"})
            legacyMisc |= config.hasCategory(category);
        zones = config.getBoolean("zones", "extrafeatures", legacyZones, "Enable Zones.");
        miscFeatures = config.getBoolean("miscFeatures", "extrafeatures", legacyMisc, "Enable Miscellaneous Features.");

        boolean legacyLimits = config.hasKey("limits", "maxZones") || config.hasKey("limits", "maxZoneSize");
        worldSettlementConfig = worldSettlement || worldFile.isFile() || legacyWorld
                || config.hasKey("settlements", "worldSettlementSize")
                || config.hasKey("settlements", "onlyWorldSettlement") ? open(worldFile) : null;
        zonesConfig = zones || zonesFile.isFile() || legacyZones ? open(zonesFile) : null;
        miscFeaturesConfig = miscFeatures || miscFile.isFile() || legacyMisc || legacyLimits
                ? open(miscFile) : null;

        if (worldSettlementConfig != null && worldFile.isFile()
                && SettlementConfigFiles.normalizeWorldCategories(worldSettlementConfig))
            SettlementConfigFiles.backup(worldFile, ".before-world-layout");
        if (miscFeaturesConfig != null) {
            SettlementConfigFiles.normalizeOptionalCategories(miscFeaturesConfig);
            if (oldOptional.isFile())
                SettlementConfigFiles.copyLegacyFeatures(open(oldOptional), miscFeaturesConfig);
            SettlementConfigFiles.copyOptionalCategories(config, miscFeaturesConfig);
            if (oldFeatures.isFile())
                SettlementConfigFiles.copyLegacyFeatures(open(oldFeatures), miscFeaturesConfig);
            if (legacyMisc) SettlementConfigFiles.removeOptionalCategories(config);
        }
        boolean split = SettlementConfigFiles.copyOldFatCoreConfig(
                config, worldSettlementConfig, zonesConfig, miscFeaturesConfig);
        if (split || legacyMisc) SettlementConfigFiles.backup(coreFile, ".before-config-split");

        read();
        save();
        if (oldOptional.isFile()) SettlementConfigFiles.archive(oldOptional);
        if (oldFeatures.isFile()) SettlementConfigFiles.archive(oldFeatures);
    }

    private static Configuration open(File file) {
        Configuration source = new Configuration(file);
        // Forge leaves the whitespace after '=' in the value.
        for (String name : source.getCategoryNames()) {
            for (Property prop : source.getCategory(name).values()) {
                if (!prop.isList() && prop.getType() != Property.Type.STRING)
                    prop.set(prop.getString().trim());
            }
        }
        return source;
    }

    public static List<net.minecraftforge.common.config.ConfigCategory> guiSections(String filename) {
        List<net.minecraftforge.common.config.ConfigCategory> sections = new ArrayList<>();
        switch (filename) {
            case CORE_FILE:
                addSections(sections, config, "world limits", "respawn", "settlements", "outpost", "extrafeatures");
                break;
            case WORLD_SETTLEMENT_FILE:
                if (worldSettlement) addSections(sections, worldSettlementConfig,
                        "world limits", "player_spawning", "settlements", "requirements", "protections");
                break;
            case ZONES_FILE:
                if (zones) addSections(sections, zonesConfig, "zones");
                break;
            case Misc_FEATURES_FILE:
                if (miscFeatures) addSections(sections, miscFeaturesConfig,
                        "blueprints", "npc", "raids", "war", "administrator zones");
                break;
            default:
                throw new IllegalArgumentException("Unknown configuration file " + filename);
        }
        return sections;
    }

    private static void addSections(List<net.minecraftforge.common.config.ConfigCategory> sections,
                                    Configuration source, String... names) {
        if (source == null) return;
        for (String name : names) sections.add(source.getCategory(name));
    }

    /** The GUI edits Forge properties, so persist those edits before reloading runtime settings. */
    public static void commitGui() {
        if (config == null) return;
        if (config.hasKey("settlements", "settlementRequiredBlocks"))
            requiredBlocks(config.getCategory("settlements").get("settlementRequiredBlocks").getStringList());
        if (worldSettlementConfig != null) {
            WorldSettlement.normalizeSizeUnit(worldSettlementConfig.getCategory("settlements")
                    .get("worldSettlementSizeUnit").getString());
            requiredBlocks(worldSettlementConfig.getCategory("requirements")
                    .get("worldSettlementRequiredBlocks").getStringList());
        }
        if (zonesConfig != null)
            parseBlacklist(String.join(",", zonesConfig.getCategory("zones").get("blacklist").getStringList()));
        if (miscFeaturesConfig != null)
            parseBlacklist(String.join(",", miscFeaturesConfig.getCategory("raids").get("entities").getStringList()));
        writeLayout(worldSettlementConfig);
        writeLayout(zonesConfig);
        writeLayout(miscFeaturesConfig);
        writeLayout(config);
        reload();
    }

    public static void reload() {
        if (config == null) throw new IllegalStateException("Player Settlements has no loaded configuration.");
        Configuration oldCore = config, oldWorld = worldSettlementConfig;
        Configuration oldZones = zonesConfig, oldMisc = miscFeaturesConfig;
        NBTTagCompound previous = snapshot();
        try {
            load(new File(oldCore.getConfigFile().getParentFile().getParentFile(), CORE_FILE));
        } catch (RuntimeException failure) {
            config = oldCore;
            worldSettlementConfig = oldWorld;
            zonesConfig = oldZones;
            miscFeaturesConfig = oldMisc;
            zones = previous.getBoolean("zones");
            miscFeatures = previous.getBoolean("miscFeatures");
            applyValues(previous);
            throw failure;
        }
    }

    private static void writeLayout(Configuration source) {
        if (source != null) ConfigLayout.save(source, source.getConfigFile());
    }

    public static boolean onlyWorldMode() {
        return SettlementModePolicy.onlyWorld(worldSettlement, onlyWorldSettlement);
    }

    public static boolean regularOnlySetting(String name) {
        switch (name) {
            case "maxSettlements":
            case "maxPlayers":
            case "proposalMinutes":
            case "requiredFlags":
            case "requiredPlayers":
            case "settlementRequiredBlocks":
            case "firstSettlementDistance":
            case "requireMobZone":
                return true;
            default:
                return false;
        }
    }

    private static void readRegularSettings() {
        if (onlyWorldMode()) {
            maxSettlements = 512;
            // Already-placed regular settlements still retain their saved member cap.
            maxPlayers = config.hasKey("settlements", "maxPlayers")
                    ? Math.max(1, Math.min(1024, config.getCategory("settlements").get("maxPlayers").getInt(64))) : 64;
            proposalMinutes = 10;
            requiredFlags = 1;
            requiredPlayers = 1;
            settlementRequiredBlocks = new String[0];
            return;
        }
        maxSettlements = config.getInt("maxSettlements", "world limits", 512, 1, 2048,
                "Maximum Settlements per world.");
        maxPlayers = config.getInt("maxPlayers", "settlements", 64, 1, 1024,
                "Maximum settlemates per regular settlement; existing members stay if lowered.");
        proposalMinutes = config.getInt("proposalMinutes", "settlements", 10, 1, 120,
                "Minutes before a submitted settlement proposal expires.");
        requiredFlags = config.getInt("requiredFlags", "settlements", 1, 1, 64,
                "Personal flags spent per settlement. Each player starts with one personal flag.");
        requiredPlayers = config.getInt("requiredPlayers", "settlements", 1, 1, 64,
                "Online settlemates needed to establish a regular settlement.");
        maxPlayers = Math.max(requiredPlayers, maxPlayers);
        settlementRequiredBlocks = requiredBlocks(config.getStringList(
                "settlementRequiredBlocks", "settlements", new String[0],
                "Placed blocks needed inside a proposal. Use namespace:block or namespace:block=count (1-4096)."));
    }

    // Load settings into variables
    private static void read() {
        outpostEnabled = config.getBoolean("outpostEnabled", "outpost", false, "Allow temporary Outpost Flags.");
        outpostLifetimeMinutes = config.getInt("outpostLifetimeMinutes", "outpost", 60, 1, 10080,
                "Real-time minutes until a placed flag expires.");
        outpostDailyAllowance = config.getInt("outpostDailyAllowance", "outpost", 1, 0, 64,
                "Placements per player per UTC day. Zero disables placement.");
        if (worldSettlementConfig != null) {
            worldSettlementPreventFire = worldSettlementConfig.getBoolean("worldSettlementPreventFire",
                    "protections", false, "Prevent fire spreading inside the World Settlement while keeping normal fire ticks.");
            preventMobSpawning = worldSettlementConfig.getBoolean("preventMobSpawning",
                    "protections", false, "Prevent mob spawning inside the World Settlement.");
            worldSettlementPreventMobGriefing = worldSettlementConfig.getBoolean("worldSettlementPreventMobGriefing",
                    "protections", false, "Prevent mobs from changing blocks in the World Settlement.");
        }
        onlyWorldSettlement = worldSettlementConfig == null || worldSettlementConfig.getBoolean(
                "onlyWorldSettlement", "settlements", true, "Allow only the World Settlement.");
        readRegularSettings();

        // Respawn
        respawnOnlyInSettlements = config.getBoolean("respawnOnlyInSettlements", "respawn", true,
                "Beds set respawn points only inside settlements.");

        // Settlements
        protectClaims = config.getBoolean("protectClaims", "settlements", true,
                "Protect settlements from outsiders, explosions, fire and hostile block changes.");
        radius = config.getInt("radius", "settlements", 32, 4, 128,
                "Settlement half-width in blocks; 32 gives a 65 x 65 claim.");
        showFlagCount = config.getBoolean("showFlagCount", "settlements", false,
                "Show available flag counts above the settlement hotbar.");

        if (worldSettlementConfig != null) {
            // Limits
            worldSettlementFlags = worldSettlementConfig.getInt("WorldSettlements", "world limits", 1, 0, 1024,
                    "Amount of World Settlements per world.");

            // Player Spawning
            makeWorldSettlementWorldSpawn = worldSettlementConfig.getBoolean(
                    "makeWorldSettlementWorldSpawn", "player_spawning", true,
                    "World Settlement becomes the world spawn.");

            // Settlements
            onlyWorldSettlement = worldSettlementConfig.getBoolean("onlyWorldSettlement", "settlements", true,
                    "Allow only the World Settlement.");
            worldSettlementMinimumPlayers = worldSettlementConfig.getInt(
                    "worldSettlementMinimumPlayers", "requirements", 9, 1, WorldSettlement.MAX_PLAYERS,
                    "Minimum players to declare a World Settlement.");
            worldSettlementSizeUnit = WorldSettlement.normalizeSizeUnit(worldSettlementConfig.getString(
                    "worldSettlementSizeUnit", "settlements", "settlements",
                    "Size unit: settlements = regular claim areas; blocks or chunks = square side length.",
                    new String[]{"settlements", "blocks", "chunks"}));
            worldSettlementSize = worldSettlementConfig.getInt("worldSettlementSize", "settlements", 20, 1,
                    WorldSettlement.maxSizeForUnit(worldSettlementSizeUnit),
                    "20 means 20 regular settlement areas with the default unit. Blocks/chunks set each side.");

            // Requirements
            worldSettlementRequiredBlocks = requiredBlocks(worldSettlementConfig.getStringList(
                    "worldSettlementRequiredBlocks", "requirements", new String[]{"minecraft:bed"},
                    "Placed blocks needed inside the World proposal, not consumed. Use namespace:block or "
                            + "namespace:block=count (1-4096); bed halves count as one bed."));
            worldSettlementRequireRespawnPoints = worldSettlementConfig.getBoolean(
                    "worldSettlementRequireRespawnPoints", "requirements", false,
                    "Require one complete bed per online nonspectator when founding a World Settlement, "
                            + "with a floor of worldSettlementMinimumPlayers.");
            countWaystones = worldSettlementConfig.getBoolean("countWaystones", "requirements", true,
                    "One Waystone inside the proposed World Settlement satisfies the respawn point requirement.");
        }
        if (zonesConfig != null) {
            // Zones
            advancedZoneSettings = zonesConfig.getBoolean("advancedZoneSettings", "zones", false,
                    "Enable per-zone building, decay and block-blacklist overrides.");
            blacklist = zonesConfig.getStringList("blacklist", "zones", new String[0],
                    "Block IDs banned in restricted build areas, one namespace:block per line.");
            decayOutsideZones = zonesConfig.getBoolean("decayOutsideZones", "zones", false,
                    "Remove newly placed blocks in disallowed areas after decaySeconds; existing terrain stays.");
            decaySeconds = zonesConfig.getInt("decaySeconds", "zones", 300, 10, 86400,
                    "Seconds before newly placed blocks decay in disallowed areas.");
            defaultAllowed = zonesConfig.getBoolean("defaultAllowed", "zones", true,
                    "Allow settlements outside administrator build zones, within any World Settlement.");
            firstSettlementDistance = onlyWorldMode() ? 0 : zonesConfig.getInt("firstSettlementDistance", "zones", 0, 0, 1000000,
                    "Maximum blocks from the first regular settlement for later flags; 0 disables.");
            preventBuildOutsideZones = zonesConfig.getBoolean("preventBuildOutsideZones", "zones", false,
                    "Prevent building in areas where settlements are disallowed.");
        }

        if (miscFeaturesConfig != null) {
            // Blueprints
            autoRepair = miscFeaturesConfig.getBoolean("autoRepair", "blueprints", true,
                    "Enable blueprint repair using the owner's inventory materials.");
            maxBlueprintVolume = miscFeaturesConfig.getInt("maxBlueprintVolume", "blueprints", 32768, 1, 262144,
                    "Maximum blocks of volume saved in one blueprint.");

            // NPC
            allowNpcStructures = miscFeaturesConfig.getBoolean("allowNpcStructures", "npc", false,
                    "Allow NPC definitions to place their structure blocks in empty rooms.");
            enableNpcs = miscFeaturesConfig.getBoolean("enableNpcs", "npc", true,
                    "Enable settlement NPC room checks and residents.");
            maxNpcs = miscFeaturesConfig.getInt("maxNpcs", "npc", 8, 0, 64,
                    "Maximum NPC residents per settlement.");

            // Raids
            raidEntities = miscFeaturesConfig.getStringList("entities", "raids",
                    new String[]{"minecraft:zombie", "minecraft:skeleton", "minecraft:spider"},
                    "Raid entity IDs, one namespace:entity per line; invalid or non-living entities are skipped.");
            mobDestruction = miscFeaturesConfig.getBoolean("mobDestruction", "raids", false,
                    "Allow raid mobs to break ordinary blocks in their path.");
            mobPlacement = miscFeaturesConfig.getBoolean("mobPlacement", "raids", false,
                    "Allow raid mobs to place temporary climbing blocks.");
            mobsAttackSettlement = miscFeaturesConfig.getBoolean("mobsAttackSettlement", "raids", false,
                    "Enable settlement raids.");
            raidIntervalMinutes = miscFeaturesConfig.getInt("raidIntervalMinutes", "raids", 0, 0, 1440,
                    "Minutes between automatic raids while a member is present; 0 means manual raids only.");
            raidMobsPerWave = miscFeaturesConfig.getInt("raidMobsPerWave", "raids", 4, 1, 64,
                    "Mobs spawned in each raid wave.");
            raidRewardEmeralds = miscFeaturesConfig.getInt("raidRewardEmeralds", "raids", 4, 0, 64,
                    "Emeralds awarded for surviving a raid.");
            raidWaves = miscFeaturesConfig.getInt("raidWaves", "raids", 3, 1, 20,
                    "Waves in each raid.");
            raidsWithoutRuin = miscFeaturesConfig.getBoolean("raidsWithoutRuin", "raids", false,
                    "Restore a saved blueprint after a raid ends.");
            requireMobZone = !onlyWorldMode() && miscFeaturesConfig.getBoolean("requireMobZone", "raids", false,
                    "New settlements need an allowed spawn zone touching their outer spawn ring.");
            spawnMaxDistance = miscFeaturesConfig.getInt("spawnMaxDistance", "raids", 64, 1, 512,
                    "Farthest raid spawning distance in blocks outside a settlement.");
            spawnMinDistance = miscFeaturesConfig.getInt("spawnMinDistance", "raids", 16, 0, 256,
                    "Nearest raid spawning distance in blocks outside a settlement.");
            spawnMaxDistance = Math.max(spawnMinDistance + 1, spawnMaxDistance);

            // War
            warGhostProtection = miscFeaturesConfig.getBoolean("warGhostProtection", "war", true,
                    "Protect opted-out members from damage inside settlements during active wars.");
            warsWithoutRuin = miscFeaturesConfig.getBoolean("warsWithoutRuin", "war", false,
                    "Enable mutually agreed settlement wars.");

            // Administrator Zones
            maxZoneSize = miscFeaturesConfig.getInt("maxZoneSize", "administrator zones", 4096, 1, 30000000,
                    "Maximum administrator zone side length in blocks.");
            maxZones = miscFeaturesConfig.getInt("maxZones", "administrator zones", 512, 1, 2048,
                    "Maximum administrator build or spawn zones per world.");
        }
    }

    // PlayerSettlements.cfg and the complete snapshot used by save()
    public static NBTTagCompound snapshot() {
        NBTTagCompound n = new NBTTagCompound();

        // Limits
        n.setInteger("maxSettlements", maxSettlements);

        // Respawn
        n.setBoolean("respawnOnlyInSettlements", respawnOnlyInSettlements);

        // Settlements
        n.setInteger("maxPlayers", maxPlayers);
        n.setInteger("proposalMinutes", proposalMinutes);
        n.setBoolean("protectClaims", protectClaims);
        n.setInteger("radius", radius);
        n.setInteger("requiredFlags", requiredFlags);
        n.setInteger("requiredPlayers", requiredPlayers);
        n.setString("settlementRequiredBlocks", String.join(",", settlementRequiredBlocks));
        n.setBoolean("showFlagCount", showFlagCount);

        // Extra Features
        n.setBoolean("worldSettlement", worldSettlement);
        n.setBoolean("zones", zones);
        n.setBoolean("miscFeatures", miscFeatures);

        n.setBoolean("outpostEnabled", outpostEnabled);
        n.setInteger("outpostLifetimeMinutes", outpostLifetimeMinutes);
        n.setInteger("outpostDailyAllowance", outpostDailyAllowance);
        n.merge(worldSettlementSnapshot());
        n.merge(zonesSnapshot());
        n.merge(miscSnapshot());
        return n;
    }

    // PlayerSettlements-WorldSettlement.cfg
    public static NBTTagCompound worldSettlementSnapshot() {
        NBTTagCompound n = new NBTTagCompound();

        // Limits
        n.setInteger("worldSettlementFlags", worldSettlementFlags);
        n.setBoolean("worldSettlementPreventFire", worldSettlementPreventFire);
        n.setBoolean("preventMobSpawning", preventMobSpawning);
        n.setBoolean("worldSettlementPreventMobGriefing", worldSettlementPreventMobGriefing);

        // Player Spawning
        n.setBoolean("makeWorldSettlementWorldSpawn", makeWorldSettlementWorldSpawn);

        // Settlements
        n.setBoolean("onlyWorldSettlement", onlyWorldSettlement);
        n.setInteger("worldSettlementMinimumPlayers", worldSettlementMinimumPlayers);
        n.setInteger("worldSettlementSize", worldSettlementSize);
        n.setString("worldSettlementSizeUnit", worldSettlementSizeUnit);

        // Requirements
        n.setString("worldSettlementRequiredBlocks", String.join(",", worldSettlementRequiredBlocks));
        n.setBoolean("worldSettlementRequireRespawnPoints", worldSettlementRequireRespawnPoints);
        n.setBoolean("countWaystones", countWaystones);

        return n;
    }

    // PlayerSettlements-Zones.cfg
    public static NBTTagCompound zonesSnapshot() {
        NBTTagCompound n = new NBTTagCompound();

        n.setBoolean("advancedZoneSettings", advancedZoneSettings);
        n.setString("blacklist", String.join(",", blacklist));
        n.setBoolean("decayOutsideZones", decayOutsideZones);
        n.setInteger("decaySeconds", decaySeconds);
        n.setBoolean("defaultAllowed", defaultAllowed);
        n.setInteger("firstSettlementDistance", firstSettlementDistance);
        n.setBoolean("preventBuildOutsideZones", preventBuildOutsideZones);

        return n;
    }

    // PlayerSettlements-Miscellaneous-Features.cfg
    public static NBTTagCompound miscSnapshot() {
        NBTTagCompound n = new NBTTagCompound();
        featureSnapshot(n);

        // Administrator Zones
        n.setInteger("maxZoneSize", maxZoneSize);
        n.setInteger("maxZones", maxZones);

        return n;
    }

    public static NBTTagCompound optionalSnapshot() {
        NBTTagCompound n = new NBTTagCompound();
        featureSnapshot(n);
        return n;
    }

    private static void featureSnapshot(NBTTagCompound n) {
        // Blueprints
        n.setBoolean("autoRepair", autoRepair);
        n.setInteger("maxBlueprintVolume", maxBlueprintVolume);

        // NPC
        n.setBoolean("allowNpcStructures", allowNpcStructures);
        n.setBoolean("enableNpcs", enableNpcs);
        n.setInteger("maxNpcs", maxNpcs);

        // Raids
        n.setString("raidEntities", String.join(",", raidEntities));
        n.setBoolean("mobDestruction", mobDestruction);
        n.setBoolean("mobPlacement", mobPlacement);
        n.setBoolean("mobsAttackSettlement", mobsAttackSettlement);
        n.setInteger("raidIntervalMinutes", raidIntervalMinutes);
        n.setInteger("raidMobsPerWave", raidMobsPerWave);
        n.setInteger("raidRewardEmeralds", raidRewardEmeralds);
        n.setInteger("raidWaves", raidWaves);
        n.setBoolean("raidsWithoutRuin", raidsWithoutRuin);
        n.setBoolean("requireMobZone", requireMobZone);
        n.setInteger("spawnMaxDistance", spawnMaxDistance);
        n.setInteger("spawnMinDistance", spawnMinDistance);

        // War
        n.setBoolean("warGhostProtection", warGhostProtection);
        n.setBoolean("warsWithoutRuin", warsWithoutRuin);
    }

    public static void apply(NBTTagCompound n) {
        applyValues(n);
        save();
    }

    private static void applyValues(NBTTagCompound n) {
        String[] newBlacklist=n.hasKey("blacklist",8)?parseBlacklist(n.getString("blacklist")):blacklist;
        String[] newRaidEntities=n.hasKey("raidEntities",8)?parseBlacklist(n.getString("raidEntities")):raidEntities;
        String[] newRequiredBlocks=n.hasKey("settlementRequiredBlocks",8)?parseRequiredBlocks(n.getString("settlementRequiredBlocks")):settlementRequiredBlocks;
        String[] newWorldRequiredBlocks=n.hasKey("worldSettlementRequiredBlocks",8)?parseRequiredBlocks(n.getString("worldSettlementRequiredBlocks")):worldSettlementRequiredBlocks;
        String newWorldSizeUnit=n.hasKey("worldSettlementSizeUnit",8)?WorldSettlement.normalizeSizeUnit(n.getString("worldSettlementSizeUnit")):worldSettlementSizeUnit;
        boolean wasOnlyWorld = onlyWorldMode();
        worldSettlement = bool(n, "worldSettlement", worldSettlement);
        onlyWorldSettlement = bool(n, "onlyWorldSettlement", onlyWorldSettlement);
        if (wasOnlyWorld && !onlyWorldMode() && config != null) {
            readRegularSettings();
            if (zonesConfig != null) firstSettlementDistance = zonesConfig.getInt(
                    "firstSettlementDistance", "zones", 0, 0, 1000000, "Maximum blocks from the first settlement.");
            if (miscFeaturesConfig != null) requireMobZone = miscFeaturesConfig.getBoolean(
                    "requireMobZone", "raids", false, "Require a mob spawn zone for regular settlements.");
            if (!n.hasKey("settlementRequiredBlocks", 8)) newRequiredBlocks = settlementRequiredBlocks;
        }
        worldSettlementSizeUnit=newWorldSizeUnit;
        worldSettlementPreventFire = bool(n, "worldSettlementPreventFire", bool(n, "doNotDoFireTick", worldSettlementPreventFire));
        preventMobSpawning = bool(n, "preventMobSpawning", preventMobSpawning);
        worldSettlementPreventMobGriefing = bool(n, "worldSettlementPreventMobGriefing", worldSettlementPreventMobGriefing);
        outpostEnabled = bool(n, "outpostEnabled", outpostEnabled);
        outpostLifetimeMinutes = integer(n, "outpostLifetimeMinutes", outpostLifetimeMinutes, 1, 10080);
        outpostDailyAllowance = integer(n, "outpostDailyAllowance", outpostDailyAllowance, 0, 64);
        worldSettlementSize=integer(n,"worldSettlementSize",worldSettlementSize,1,WorldSettlement.maxSizeForUnit(worldSettlementSizeUnit));
        worldSettlementSize=Math.min(worldSettlementSize,WorldSettlement.maxSizeForUnit(worldSettlementSizeUnit));
        worldSettlementFlags=integer(n,"worldSettlementFlags",worldSettlementFlags,0,1024);
        worldSettlementMinimumPlayers=integer(n,"worldSettlementMinimumPlayers",worldSettlementMinimumPlayers,1,WorldSettlement.MAX_PLAYERS);
        radius=integer(n,"radius",radius,4,128);requiredFlags=integer(n,"requiredFlags",requiredFlags,1,64);
        requiredPlayers=integer(n,"requiredPlayers",requiredPlayers,1,64);
        maxPlayers=Math.max(requiredPlayers,integer(n,"maxPlayers",maxPlayers,1,1024));
        proposalMinutes=integer(n,"proposalMinutes",proposalMinutes,1,120);
        maxSettlements=integer(n,"maxSettlements",maxSettlements,1,2048);maxZones=integer(n,"maxZones",maxZones,1,2048);
        maxZoneSize=integer(n,"maxZoneSize",maxZoneSize,1,30000000);
        firstSettlementDistance=integer(n,"firstSettlementDistance",firstSettlementDistance,0,1000000);
        decaySeconds=integer(n,"decaySeconds",decaySeconds,10,86400);
        showFlagCount=bool(n,"showFlagCount",showFlagCount);
        respawnOnlyInSettlements=bool(n,"respawnOnlyInSettlements",respawnOnlyInSettlements);
        makeWorldSettlementWorldSpawn=bool(n,"makeWorldSettlementWorldSpawn",makeWorldSettlementWorldSpawn);
        worldSettlementRequireRespawnPoints=bool(n,"worldSettlementRequireRespawnPoints",worldSettlementRequireRespawnPoints);
        countWaystones=bool(n,"countWaystones",countWaystones);
        defaultAllowed=bool(n,"defaultAllowed",defaultAllowed);protectClaims=bool(n,"protectClaims",protectClaims);
        preventBuildOutsideZones=bool(n,"preventBuildOutsideZones",preventBuildOutsideZones);
        decayOutsideZones=bool(n,"decayOutsideZones",decayOutsideZones);advancedZoneSettings=bool(n,"advancedZoneSettings",advancedZoneSettings);
        blacklist=newBlacklist;raidEntities=newRaidEntities;settlementRequiredBlocks=newRequiredBlocks;worldSettlementRequiredBlocks=newWorldRequiredBlocks;applyFeatures(n);
    }

    private static void applyFeatures(NBTTagCompound n) {
        mobsAttackSettlement=bool(n,"mobsAttackSettlement",mobsAttackSettlement);requireMobZone=bool(n,"requireMobZone",requireMobZone);
        raidsWithoutRuin=bool(n,"raidsWithoutRuin",raidsWithoutRuin);warsWithoutRuin=bool(n,"warsWithoutRuin",warsWithoutRuin);
        spawnMinDistance=integer(n,"spawnMinDistance",spawnMinDistance,0,256);
        spawnMaxDistance=Math.max(spawnMinDistance+1,integer(n,"spawnMaxDistance",spawnMaxDistance,1,512));
        warGhostProtection=bool(n,"warGhostProtection",warGhostProtection);mobDestruction=bool(n,"mobDestruction",mobDestruction);
        mobPlacement=bool(n,"mobPlacement",mobPlacement);autoRepair=bool(n,"autoRepair",autoRepair);enableNpcs=bool(n,"enableNpcs",enableNpcs);
        allowNpcStructures=bool(n,"allowNpcStructures",allowNpcStructures);maxNpcs=integer(n,"maxNpcs",maxNpcs,0,64);
        maxBlueprintVolume=integer(n,"maxBlueprintVolume",maxBlueprintVolume,1,262144);raidWaves=integer(n,"raidWaves",raidWaves,1,20);
        raidMobsPerWave=integer(n,"raidMobsPerWave",raidMobsPerWave,1,64);
        raidRewardEmeralds=integer(n,"raidRewardEmeralds",raidRewardEmeralds,0,64);
        raidIntervalMinutes=integer(n,"raidIntervalMinutes",raidIntervalMinutes,0,1440);
    }

    public static String[] parseBlacklist(String text) {
        if(text.length()>2048)throw new IllegalArgumentException("Blacklist is too long");
        List<String> ids=new ArrayList<>();
        for(String part:text.split(",")) {
            String id=part.trim();
            if(!id.isEmpty()) {
                if(!id.matches("[a-z0-9_.-]+:[a-z0-9_/.-]+"))throw new IllegalArgumentException("Entries need namespace:registry_name IDs");
                ids.add(id);
            }
        }
        return ids.toArray(new String[0]);
    }
    public static String[] parseRequiredBlocks(String text) {
        return com.MechGaming.playersettlements.common.SettlementBlockRequirements.parse(text);
    }
    private static String[] requiredBlocks(String[] entries) {
        return com.MechGaming.playersettlements.common.SettlementBlockRequirements.validate(entries);
    }
    private static int integer(NBTTagCompound n,String k,int d,int min,int max) {return n.hasKey(k,3)?Math.max(min,Math.min(max,n.getInteger(k))):d;}
    private static boolean bool(NBTTagCompound n,String k,boolean d) {return n.hasKey(k,1)?n.getBoolean(k):d;}

    /** Preserve comments, ranges and defaults when writing changed server values. */
    public static void save() {
        // if theirs no config, don't save
        if(config==null)return;

        // Collect mods current settings & store them in values
        NBTTagCompound values=snapshot();

        // PlayerSettlements.cfg
        if (!onlyWorldMode()) {
            write(config, "world limits", values, "maxSettlements");
            write(config, "settlements", values, "maxPlayers", "proposalMinutes", "requiredFlags", "requiredPlayers");
            config.getCategory("settlements").get("settlementRequiredBlocks").set(settlementRequiredBlocks);
        }
        write(config,"respawn",values,"respawnOnlyInSettlements");
        write(config,"settlements",values,"protectClaims","radius","showFlagCount");
        write(config, "extraFeatures", values,"worldSettlement","zones","miscFeatures");
        write(config, "outpost", values, "outpostEnabled", "outpostLifetimeMinutes", "outpostDailyAllowance");

        if (worldSettlementConfig != null) {
            write(worldSettlementConfig, "protections", values, "worldSettlementPreventFire", "preventMobSpawning", "worldSettlementPreventMobGriefing");
            worldSettlementConfig.getCategory("world limits").get("WorldSettlements").set(worldSettlementFlags);
            write(worldSettlementConfig, "player_spawning", values, "makeWorldSettlementWorldSpawn");
            write(worldSettlementConfig, "settlements", values, "onlyWorldSettlement",
                    "worldSettlementSize", "worldSettlementSizeUnit");
            worldSettlementConfig.getCategory("settlements").get("worldSettlementSize")
                    .setMaxValue(WorldSettlement.maxSizeForUnit(worldSettlementSizeUnit));
            write(worldSettlementConfig, "requirements", values,
                    "worldSettlementMinimumPlayers", "worldSettlementRequireRespawnPoints", "countWaystones");
            worldSettlementConfig.getCategory("requirements").get("worldSettlementRequiredBlocks")
                    .set(worldSettlementRequiredBlocks);
        }

        if (zonesConfig != null) {
            // PlayerSettlements-Zones.cfg
            write(zonesConfig, "zones", values, "advancedZoneSettings", "decayOutsideZones",
                    "decaySeconds", "defaultAllowed", "preventBuildOutsideZones");
            if (!onlyWorldMode()) write(zonesConfig, "zones", values, "firstSettlementDistance");
            zonesConfig.getCategory("zones").get("blacklist").set(blacklist);
        }

        if (miscFeaturesConfig != null) {
            // PlayerSettlements-Miscellaneous-Features.cfg
            write(miscFeaturesConfig, "blueprints", values, "autoRepair", "maxBlueprintVolume");
            write(miscFeaturesConfig, "npc", values, "allowNpcStructures", "enableNpcs", "maxNpcs");
            write(miscFeaturesConfig, "raids", values, "mobDestruction", "mobPlacement",
                    "mobsAttackSettlement", "raidIntervalMinutes", "raidMobsPerWave", "raidRewardEmeralds",
                    "raidWaves", "raidsWithoutRuin", "spawnMaxDistance", "spawnMinDistance");
            if (!onlyWorldMode()) write(miscFeaturesConfig, "raids", values, "requireMobZone");
            miscFeaturesConfig.getCategory("raids").get("entities").set(raidEntities);
            write(miscFeaturesConfig, "war", values, "warGhostProtection", "warsWithoutRuin");
            write(miscFeaturesConfig, "administrator zones", values, "maxZoneSize", "maxZones");
        }

        writeLayout(worldSettlementConfig);
        writeLayout(zonesConfig);
        writeLayout(miscFeaturesConfig);
        writeLayout(config);
    }
    private static void write(Configuration target,String category,NBTTagCompound values,String... keys) {
        for(String key:keys) {
            Property property=target.getCategory(category).get(key);
            if(values.hasKey(key,1))property.set(values.getBoolean(key));
            else if(values.hasKey(key,8))property.set(values.getString(key));
            else property.set(values.getInteger(key));
        }
    }
}
