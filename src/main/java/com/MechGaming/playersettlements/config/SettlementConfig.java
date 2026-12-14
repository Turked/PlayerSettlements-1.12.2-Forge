package com.MechGaming.playersettlements.config;

import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Core rules and optional systems have separate files but one server snapshot. */
public final class SettlementConfig {
    public static final String OPTIONAL_FILE = "PlayerSettlements-optional-features.cfg";
    private static Configuration config, optionalConfig;
    public static int worldSettlementSize=20,worldSettlementFlags=1,worldSettlementMinimumPlayers=9,radius=32,requiredFlags=1,requiredPlayers=1,maxPlayers=64,
            proposalMinutes=10,maxSettlements=512,maxZones=512,maxZoneSize=4096,spawnMinDistance=16,spawnMaxDistance=64,
            firstSettlementDistance=0,decaySeconds=300;
    public static boolean worldSettlement=true,onlyWorldSettlement=true,showFlagCount=false,respawnOnlyInSettlements=true,defaultAllowed=true,
            protectClaims=true,preventBuildOutsideZones=false,decayOutsideZones=false,advancedZoneSettings=false,
            mobsAttackSettlement=false,requireMobZone=false,raidsWithoutRuin=false,warsWithoutRuin=false;
    public static boolean makeWorldSettlementWorldSpawn=true,worldSettlementRequireRespawnPoints=false,countWaystones=true;
    public static String worldSettlementSizeUnit="settlements";
    public static String[] settlementRequiredBlocks=new String[0],worldSettlementRequiredBlocks={"minecraft:bed"};
    public static String[] blacklist=new String[0];
    public static boolean mobDestruction=false,mobPlacement=false,autoRepair=true,enableNpcs=true,warGhostProtection=true,
            allowNpcStructures=false;
    public static int maxNpcs=8,maxBlueprintVolume=32768,raidWaves=3,raidMobsPerWave=4,raidRewardEmeralds=4,raidIntervalMinutes=0;
    public static String[] raidEntities={"minecraft:zombie","minecraft:skeleton","minecraft:spider"};
    private SettlementConfig() { }

    public static void load(File file) {
        File coreFile=SettlementConfigFiles.resolve(file.getParentFile(),"playersettlements.cfg");
        File optionalFile=SettlementConfigFiles.resolve(file.getParentFile(),OPTIONAL_FILE);
        File oldFeatures=SettlementConfigFiles.resolve(file.getParentFile(),"playersettlements-features.cfg");
        config=new Configuration(coreFile);
        optionalConfig=new Configuration(optionalFile);
        // Explicit values in the new optional file win, one property at a time.
        SettlementConfigFiles.normalizeOptionalCategories(optionalConfig);
        boolean split=SettlementConfigFiles.copyOptionalCategories(config,optionalConfig);
        if(split)SettlementConfigFiles.backup(coreFile,".before-optional-split");
        if(oldFeatures.isFile())SettlementConfigFiles.copyLegacyFeatures(new Configuration(oldFeatures),optionalConfig);
        read();
        optionalConfig.save();
        SettlementConfigFiles.removeOptionalCategories(config);
        save();
        if(oldFeatures.isFile())SettlementConfigFiles.archive(oldFeatures);
    }

    private static void read() {
        radius=config.getInt("radius","settlements",32,4,128,"Settlement half-width in blocks; 32 gives a 65 x 65 claim. New settlements only.");
        worldSettlement=config.getBoolean("worldSettlement","settlements",true,"Require a World Settlement first; later settlements must fit inside it.");
        onlyWorldSettlement=config.getBoolean("onlyWorldSettlement","settlements",true,"Allow only the World Settlement. Ignored when worldSettlement is false.");
        showFlagCount=config.getBoolean("showFlagCount","settlements",false,"Show available flag counts above the settlement hotbar.");
        worldSettlementSizeUnit=WorldSettlement.normalizeSizeUnit(config.getString("worldSettlementSizeUnit","settlements","settlements",
                "Size unit: settlements = regular claim areas; blocks or chunks = square side length.",new String[]{"settlements","blocks","chunks"}));
        worldSettlementSize=config.getInt("worldSettlementSize","settlements",20,1,WorldSettlement.maxSizeForUnit(worldSettlementSizeUnit),
                "20 means 20 regular settlement areas with the default unit. Blocks/chunks set each side. New World Settlements only.");
        worldSettlementFlags=config.getInt("worldSettlementFlags","settlements",1,0,1024,"World flags shared by the server, separate from personal flags; 1 allows one founding.");
        worldSettlementMinimumPlayers=config.getInt("worldSettlementMinimumPlayers","settlements",9,1,WorldSettlement.MAX_PLAYERS,
                "Minimum online non-spectators needed to found the World Settlement; all must stand inside its proposed bounds.");
        settlementRequiredBlocks=requiredBlocks(config.getStringList("settlementRequiredBlocks","settlements",new String[0],
                "Placed blocks needed inside a regular proposal, not consumed. Use namespace:block or namespace:block=count (1-4096); bed halves count as one bed."));
        worldSettlementRequiredBlocks=requiredBlocks(config.getStringList("worldSettlementRequiredBlocks","settlements",new String[]{"minecraft:bed"},
                "Placed blocks needed inside the World proposal, not consumed. Use namespace:block or namespace:block=count (1-4096); bed halves count as one bed."));
        requiredFlags=config.getInt("requiredFlags","settlements",1,1,64,"Personal flags spent per settlement. Each player starts with one personal flag.");
        requiredPlayers=config.getInt("requiredPlayers","settlements",1,1,64,"Online settlemates needed to establish a regular settlement.");
        maxPlayers=config.getInt("maxPlayers","settlements",64,1,1024,"Maximum settlemates per regular settlement; existing members stay if lowered.");
        maxPlayers=Math.max(requiredPlayers,maxPlayers);
        proposalMinutes=config.getInt("proposalMinutes","settlements",10,1,120,"Minutes before a submitted settlement proposal expires.");
        protectClaims=config.getBoolean("protectClaims","settlements",true,"Protect settlements from outsiders, explosions, fire and hostile block changes.");
        respawnOnlyInSettlements=config.getBoolean("respawnOnlyInSettlements","respawn",true,"Beds set respawn points only inside settlements. Outside beds still skip the night.");
        makeWorldSettlementWorldSpawn=config.getBoolean("makeWorldSettlementWorldSpawn","respawn",true,
                "Use the Overworld World Settlement flag as the world spawn and keep random player spawns inside the settlement.");
        worldSettlementRequireRespawnPoints=config.getBoolean("worldSettlementRequireRespawnPoints","respawn",false,
                "Require one complete bed per online nonspectator when founding a World Settlement, with a floor of worldSettlementMinimumPlayers.");
        countWaystones=config.getBoolean("countWaystones","respawn",true,
                "Allow one placed Waystone inside the proposed World Settlement to satisfy the respawn point requirement. Requires worldSettlementRequireRespawnPoints.");
        maxSettlements=config.getInt("maxSettlements","limits",512,1,2048,"Maximum regular settlements per world.");
        maxZones=config.getInt("maxZones","limits",512,1,2048,"Maximum administrator build or spawn zones per world.");
        maxZoneSize=config.getInt("maxZoneSize","limits",4096,1,30000000,"Maximum administrator zone side length in blocks.");
        defaultAllowed=config.getBoolean("defaultAllowed","zones",true,"Allow settlements outside administrator build zones, within any World Settlement.");
        preventBuildOutsideZones=config.getBoolean("preventBuildOutsideZones","zones",false,"Prevent building in areas where settlements are disallowed.");
        decayOutsideZones=config.getBoolean("decayOutsideZones","zones",false,"Remove newly placed blocks in disallowed areas after decaySeconds; existing terrain stays.");
        advancedZoneSettings=config.getBoolean("advancedZoneSettings","zones",false,"Enable per-zone building, decay and block-blacklist overrides.");
        decaySeconds=config.getInt("decaySeconds","zones",300,10,86400,"Seconds before newly placed blocks decay in disallowed areas.");
        firstSettlementDistance=config.getInt("firstSettlementDistance","zones",0,0,1000000,"Maximum blocks from the first regular settlement for later flags; 0 disables.");
        blacklist=config.getStringList("blacklist","zones",new String[0],"Block IDs banned in restricted build areas, one namespace:block per line.");

        autoRepair=optionalConfig.getBoolean("autoRepair","blueprints",true,"Enable blueprint repair using the owner's inventory materials.");
        maxBlueprintVolume=optionalConfig.getInt("maxBlueprintVolume","blueprints",32768,1,262144,"Maximum blocks of volume saved in one blueprint.");
        enableNpcs=optionalConfig.getBoolean("enableNpcs","npc",true,"Enable settlement NPC room checks and residents.");
        maxNpcs=optionalConfig.getInt("maxNpcs","npc",8,0,64,"Maximum NPC residents per settlement.");
        allowNpcStructures=optionalConfig.getBoolean("allowNpcStructures","npc",false,"Allow NPC definitions to place their structure blocks in empty rooms.");
        mobsAttackSettlement=optionalConfig.getBoolean("mobsAttackSettlement","raids",false,"Enable settlement raids.");
        requireMobZone=optionalConfig.getBoolean("requireMobZone","raids",false,"New settlements need an allowed spawn zone touching their outer spawn ring.");
        spawnMinDistance=optionalConfig.getInt("spawnMinDistance","raids",16,0,256,"Nearest raid spawning distance in blocks outside a settlement.");
        spawnMaxDistance=optionalConfig.getInt("spawnMaxDistance","raids",64,1,512,"Farthest raid spawning distance in blocks outside a settlement.");
        spawnMaxDistance=Math.max(spawnMinDistance+1,spawnMaxDistance);
        raidsWithoutRuin=optionalConfig.getBoolean("raidsWithoutRuin","raids",false,"Restore a saved blueprint after a raid ends.");
        mobDestruction=optionalConfig.getBoolean("mobDestruction","raids",false,"Allow raid mobs to break ordinary blocks in their path.");
        mobPlacement=optionalConfig.getBoolean("mobPlacement","raids",false,"Allow raid mobs to place temporary climbing blocks.");
        raidWaves=optionalConfig.getInt("raidWaves","raids",3,1,20,"Waves in each raid.");
        raidMobsPerWave=optionalConfig.getInt("raidMobsPerWave","raids",4,1,64,"Mobs spawned in each raid wave.");
        raidRewardEmeralds=optionalConfig.getInt("raidRewardEmeralds","raids",4,0,64,"Emeralds awarded for surviving a raid.");
        raidIntervalMinutes=optionalConfig.getInt("raidIntervalMinutes","raids",0,0,1440,"Minutes between automatic raids while a member is present; 0 means manual raids only.");
        raidEntities=optionalConfig.getStringList("entities","raids",new String[]{"minecraft:zombie","minecraft:skeleton","minecraft:spider"},"Raid entity IDs, one namespace:entity per line; invalid or non-living entities are skipped.");
        warsWithoutRuin=optionalConfig.getBoolean("warsWithoutRuin","war",false,"Enable mutually agreed settlement wars.");
        warGhostProtection=optionalConfig.getBoolean("warGhostProtection","war",true,"Protect opted-out members from damage inside settlements during active wars.");
    }

    public static NBTTagCompound snapshot() {
        NBTTagCompound n=new NBTTagCompound();
        n.setBoolean("worldSettlement",worldSettlement);n.setBoolean("onlyWorldSettlement",onlyWorldSettlement);
        n.setBoolean("showFlagCount",showFlagCount);
        n.setBoolean("respawnOnlyInSettlements",respawnOnlyInSettlements);
        n.setBoolean("makeWorldSettlementWorldSpawn",makeWorldSettlementWorldSpawn);
        n.setBoolean("worldSettlementRequireRespawnPoints",worldSettlementRequireRespawnPoints);
        n.setBoolean("countWaystones",countWaystones);
        n.setInteger("worldSettlementSize",worldSettlementSize);n.setString("worldSettlementSizeUnit",worldSettlementSizeUnit);
        n.setInteger("worldSettlementFlags",worldSettlementFlags);n.setInteger("worldSettlementMinimumPlayers",worldSettlementMinimumPlayers);
        n.setString("settlementRequiredBlocks",String.join(",",settlementRequiredBlocks));
        n.setString("worldSettlementRequiredBlocks",String.join(",",worldSettlementRequiredBlocks));
        n.setInteger("radius",radius);n.setInteger("requiredFlags",requiredFlags);n.setInteger("requiredPlayers",requiredPlayers);
        n.setInteger("maxPlayers",maxPlayers);n.setInteger("proposalMinutes",proposalMinutes);
        n.setInteger("maxSettlements",maxSettlements);n.setInteger("maxZones",maxZones);n.setInteger("maxZoneSize",maxZoneSize);
        n.setInteger("firstSettlementDistance",firstSettlementDistance);n.setInteger("decaySeconds",decaySeconds);
        n.setBoolean("defaultAllowed",defaultAllowed);n.setBoolean("protectClaims",protectClaims);
        n.setBoolean("preventBuildOutsideZones",preventBuildOutsideZones);n.setBoolean("decayOutsideZones",decayOutsideZones);
        n.setBoolean("advancedZoneSettings",advancedZoneSettings);n.setString("blacklist",String.join(",",blacklist));
        featureSnapshot(n);return n;
    }

    /** apply() accepts a partial snapshot from either settings page. */
    public static NBTTagCompound optionalSnapshot() {NBTTagCompound n=new NBTTagCompound();featureSnapshot(n);return n;}
    private static void featureSnapshot(NBTTagCompound n) {
        n.setBoolean("mobsAttackSettlement",mobsAttackSettlement);n.setBoolean("requireMobZone",requireMobZone);
        n.setBoolean("raidsWithoutRuin",raidsWithoutRuin);n.setBoolean("warsWithoutRuin",warsWithoutRuin);
        n.setInteger("spawnMinDistance",spawnMinDistance);n.setInteger("spawnMaxDistance",spawnMaxDistance);
        n.setBoolean("warGhostProtection",warGhostProtection);n.setBoolean("mobDestruction",mobDestruction);
        n.setBoolean("mobPlacement",mobPlacement);n.setBoolean("autoRepair",autoRepair);n.setBoolean("enableNpcs",enableNpcs);
        n.setBoolean("allowNpcStructures",allowNpcStructures);n.setInteger("maxNpcs",maxNpcs);
        n.setInteger("maxBlueprintVolume",maxBlueprintVolume);n.setInteger("raidWaves",raidWaves);
        n.setInteger("raidMobsPerWave",raidMobsPerWave);n.setInteger("raidRewardEmeralds",raidRewardEmeralds);
        n.setInteger("raidIntervalMinutes",raidIntervalMinutes);n.setString("raidEntities",String.join(",",raidEntities));
    }

    public static void apply(NBTTagCompound n) {
        String[] newBlacklist=n.hasKey("blacklist",8)?parseBlacklist(n.getString("blacklist")):blacklist;
        String[] newRaidEntities=n.hasKey("raidEntities",8)?parseBlacklist(n.getString("raidEntities")):raidEntities;
        String[] newRequiredBlocks=n.hasKey("settlementRequiredBlocks",8)?parseRequiredBlocks(n.getString("settlementRequiredBlocks")):settlementRequiredBlocks;
        String[] newWorldRequiredBlocks=n.hasKey("worldSettlementRequiredBlocks",8)?parseRequiredBlocks(n.getString("worldSettlementRequiredBlocks")):worldSettlementRequiredBlocks;
        String newWorldSizeUnit=n.hasKey("worldSettlementSizeUnit",8)?WorldSettlement.normalizeSizeUnit(n.getString("worldSettlementSizeUnit")):worldSettlementSizeUnit;
        worldSettlementSizeUnit=newWorldSizeUnit;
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
        worldSettlement=bool(n,"worldSettlement",worldSettlement);onlyWorldSettlement=bool(n,"onlyWorldSettlement",onlyWorldSettlement);
        showFlagCount=bool(n,"showFlagCount",showFlagCount);
        respawnOnlyInSettlements=bool(n,"respawnOnlyInSettlements",respawnOnlyInSettlements);
        makeWorldSettlementWorldSpawn=bool(n,"makeWorldSettlementWorldSpawn",makeWorldSettlementWorldSpawn);
        worldSettlementRequireRespawnPoints=bool(n,"worldSettlementRequireRespawnPoints",worldSettlementRequireRespawnPoints);
        countWaystones=bool(n,"countWaystones",countWaystones);
        defaultAllowed=bool(n,"defaultAllowed",defaultAllowed);protectClaims=bool(n,"protectClaims",protectClaims);
        preventBuildOutsideZones=bool(n,"preventBuildOutsideZones",preventBuildOutsideZones);
        decayOutsideZones=bool(n,"decayOutsideZones",decayOutsideZones);advancedZoneSettings=bool(n,"advancedZoneSettings",advancedZoneSettings);
        blacklist=newBlacklist;raidEntities=newRaidEntities;settlementRequiredBlocks=newRequiredBlocks;worldSettlementRequiredBlocks=newWorldRequiredBlocks;applyFeatures(n);save();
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
        if(config==null)return;
        NBTTagCompound values=snapshot();
        config.getCategory("settlements").get("worldSettlementSize").setMaxValue(WorldSettlement.maxSizeForUnit(worldSettlementSizeUnit));
        write(config,"settlements",values,"radius","worldSettlement","onlyWorldSettlement","showFlagCount","worldSettlementSize","worldSettlementSizeUnit","worldSettlementFlags","worldSettlementMinimumPlayers",
                "requiredFlags","requiredPlayers","maxPlayers","proposalMinutes","protectClaims");
        config.getCategory("settlements").get("settlementRequiredBlocks").set(settlementRequiredBlocks);
        config.getCategory("settlements").get("worldSettlementRequiredBlocks").set(worldSettlementRequiredBlocks);
        write(config,"respawn",values,"respawnOnlyInSettlements","makeWorldSettlementWorldSpawn","worldSettlementRequireRespawnPoints","countWaystones");
        write(config,"limits",values,"maxSettlements","maxZones","maxZoneSize");
        write(config,"zones",values,"defaultAllowed","preventBuildOutsideZones","decayOutsideZones","advancedZoneSettings","decaySeconds","firstSettlementDistance");
        config.getCategory("zones").get("blacklist").set(blacklist);
        write(optionalConfig,"blueprints",values,"autoRepair","maxBlueprintVolume");
        write(optionalConfig,"npc",values,"enableNpcs","maxNpcs","allowNpcStructures");
        write(optionalConfig,"raids",values,"mobsAttackSettlement","requireMobZone","spawnMinDistance","spawnMaxDistance","raidsWithoutRuin",
                "mobDestruction","mobPlacement","raidWaves","raidMobsPerWave","raidRewardEmeralds","raidIntervalMinutes");
        optionalConfig.getCategory("raids").get("entities").set(raidEntities);
        write(optionalConfig,"war",values,"warsWithoutRuin","warGhostProtection");
        config.save();optionalConfig.save();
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
