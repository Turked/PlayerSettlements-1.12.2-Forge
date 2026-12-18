package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.relauncher.FMLInjectionData;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Exercise the real Forge parser, migration precedence, comments and both save paths. */
public final class ConfigSplitVerification {
    private static int checks;
    private ConfigSplitVerification() { }

    public static void run() throws Exception {
        checks=0;
        Path root=Files.createTempDirectory("playersettlements-config-split-");
        Field home=field(FMLInjectionData.class,"minecraftHome");
        Field core=field(SettlementConfig.class,"config"),optional=field(SettlementConfig.class,"miscFeaturesConfig");
        Field world=field(SettlementConfig.class,"worldSettlementConfig"), zones=field(SettlementConfig.class,"zonesConfig");
        Object savedWorld=world.get(null),savedZones=zones.get(null);
        Object savedHome=home.get(null),savedCore=core.get(null),savedOptional=optional.get(null);
        NBTTagCompound savedValues=SettlementConfig.snapshot();
        try {
            // Configuration normally receives this path from the Forge launcher.
            home.set(null,root.toFile());
            String oldMain="settlements {\n I:radius=47\n I:worldSettlementSize=30\n}\n"
                    +"blueprints {\n B:autoRepair=false\n I:maxBlueprintVolume=9500\n}\n"
                    +"npc {\n B:enableNpcs=false\n I:maxNpcs=12\n}\n"
                    +"defense {\n B:mobDestruction=true\n I:raidWaves=7\n}\n"
                    +"war {\n B:warsWithoutRuin=true\n}\n";
            String oldExtras="npcs {\n B:allowNpcStructures=true\n}\n"
                    +"raids {\n I:raidIntervalMinutes=17\n S:entities <\n minecraft:creeper\n example:raider\n >\n}\n";
            Path legacyFolder=Files.createDirectories(root.resolve("settlements"));
            write(legacyFolder.resolve("settlements.cfg"),oldMain);
            write(root.resolve("settlements-features.cfg"),oldExtras);
            write(legacyFolder.resolve("Settlements-optional-features.cfg"),"npc {\n B:enableNpcs=true\n I:maxNpcs=12\n}\nraids {\n I:raidWaves=3\n}\n");
            Path folder=Files.createDirectories(root.resolve("playersettlements"));
            write(folder.resolve(SettlementConfig.Misc_FEATURES_FILE),"blueprints {\n B:autoRepair=true\n}\n"
                    +"npcs {\n I:maxNpcs=13\n}\ndefense {\n I:raidWaves=9\n}\n");
            SettlementConfig.load(root.resolve("playersettlements.cfg").toFile());
            require(SettlementConfig.radius==47&&SettlementConfig.worldSettlementSize==30,"Core values survive the split");
            require("settlements".equals(SettlementConfig.worldSettlementSizeUnit)&&SettlementConfig.worldSettlementMinimumPlayers==9,"Existing configs gain settlement-area units and the nine-player World minimum");
            require(SettlementConfig.settlementRequiredBlocks.length==0&&SettlementConfig.worldSettlementRequiredBlocks.length==1
                    &&"minecraft:bed".equals(SettlementConfig.worldSettlementRequiredBlocks[0]),"Existing configs gain no regular block requirement and one World bed");
            require(SettlementConfig.snapshot().getString("settlementRequiredBlocks").isEmpty()
                    &&"minecraft:bed".equals(SettlementConfig.snapshot().getString("worldSettlementRequiredBlocks")),"Default block requirement arrays synchronize to operator settings");
            require(SettlementConfig.onlyWorldSettlement&&SettlementConfig.respawnOnlyInSettlements,"New World-only and bed restrictions default on");
            require(SettlementConfig.makeWorldSettlementWorldSpawn&&SettlementConfig.snapshot().getBoolean("makeWorldSettlementWorldSpawn"),
                    "Existing configs enable the World Settlement spawn and synchronize the setting by default");
            require(!SettlementConfig.worldSettlementRequireRespawnPoints&&SettlementConfig.countWaystones
                    &&!SettlementConfig.snapshot().getBoolean("worldSettlementRequireRespawnPoints")
                    &&SettlementConfig.snapshot().getBoolean("countWaystones"),"The dynamic World respawn requirement defaults off with Waystone support available");
            require(!SettlementConfig.showFlagCount&&!SettlementConfig.snapshot().getBoolean("showFlagCount"),"Flag counts default off in settings and the client snapshot");
            require(SettlementConfig.autoRepair&&SettlementConfig.maxNpcs==13&&SettlementConfig.raidWaves==9,"New optional values win over conflicting old values");
            require(!new Configuration(folder.resolve(SettlementConfig.Misc_FEATURES_FILE).toFile()).hasCategory("defense")
                    &&SettlementConfig.raidWaves==9&&SettlementConfig.maxNpcs==13,"Explicit new legacy-category aliases take precedence over old canonical categories");
            require(SettlementConfig.maxBlueprintVolume==9500&&SettlementConfig.enableNpcs&&SettlementConfig.mobDestruction&&SettlementConfig.warsWithoutRuin,"Missing optional values migrate individually, with old optional-file values ahead of mixed core settings");
            require(SettlementConfig.allowNpcStructures&&SettlementConfig.raidIntervalMinutes==17,"Old extras migrate into the shared optional configuration");
            require(SettlementConfig.raidEntities.length==2&&"example:raider".equals(SettlementConfig.raidEntities[1]),"Modded raid entity list survives migration");
            require(!Files.exists(legacyFolder.resolve("settlements.cfg"))&&!Files.exists(root.resolve("settlements-features.cfg")),"Former mod configs migrate out of the old folder and root");
            require(!Files.exists(legacyFolder.resolve("Settlements-optional-features.cfg"))
                    &&read(folder.resolve("PlayerSettlements-Optional-Features.cfg.legacy")).contains("B:enableNpcs=true"),"Conflicting old optional file is archived under the new identity");
            require(!Files.exists(folder.resolve("playersettlements-features.cfg")),"Retired extras config is no longer active");
            require(read(folder.resolve("PlayerSettlements.cfg.before-config-split")).equals(oldMain),"Raw mixed-config backup retains superseded values");
            require(read(folder.resolve("playersettlements-features.cfg.legacy")).equals(oldExtras),"Retired extras archive retains its exact contents");
            Configuration parsedCore=new Configuration(folder.resolve("PlayerSettlements.cfg").toFile());
            Configuration parsedWorld = new Configuration(folder.resolve(SettlementConfig.WORLD_SETTLEMENT_FILE).toFile());
            Configuration parsedOptional=new Configuration(folder.resolve(SettlementConfig.Misc_FEATURES_FILE).toFile());
            for(String category:new String[]{"blueprints","npc","npcs","defense","raids","war"})
                require(!parsedCore.hasCategory(category),"Main config has no optional category "+category);
            require(parsedOptional.hasCategory("blueprints")&&parsedOptional.hasCategory("npc")&&parsedOptional.hasCategory("raids")&&parsedOptional.hasCategory("war"),"All optional systems have their own categories in the optional file");
            // Forge's parser deliberately discards comments on load: verify saved text too.
            require(read(folder.resolve(SettlementConfig.WORLD_SETTLEMENT_FILE)).contains("20 means 20 regular settlement areas"),"World size comment states its actual area unit");
            require(read(folder.resolve(SettlementConfig.WORLD_SETTLEMENT_FILE)).contains("blocks or chunks = square side length"),"World size unit comment explains how blocks and chunks are measured");
            require(read(folder.resolve(SettlementConfig.WORLD_SETTLEMENT_FILE)).contains("Min players to declare a World Settlement"),"World minimum comment explains which players count");
            require(read(folder.resolve("PlayerSettlements.cfg")).contains("Beds set respawn points only inside settlements"),"Bed setting comment explains sleep remains available");
            require(read(folder.resolve(SettlementConfig.WORLD_SETTLEMENT_FILE)).contains("bed halves count as one bed"),"Block requirement comments explain counting a complete bed");
            require(parsedWorld.getCategory("requirements").get("worldSettlementRequiredBlocks").isList()
                    && !parsedCore.hasKey("settlements", "settlementRequiredBlocks"), "Only World mode omits unused regular requirements");
            require(!parsedWorld.getCategory("requirements").get("worldSettlementRequireRespawnPoints").getBoolean()
                    &&parsedWorld.getCategory("requirements").get("countWaystones").getBoolean(),"Both defaults are saved in the respawn config section");
            require(parsedWorld.getCategory("player_spawning").get("makeWorldSettlementWorldSpawn").getBoolean()
                    &&!SettlementConfig.miscSnapshot().hasKey("makeWorldSettlementWorldSpawn"),"World Settlement spawn is saved as a core respawn setting");
            require(commentedProperties(folder.resolve("PlayerSettlements.cfg"))==10,"All core properties have a short saved comment");
            require(commentedProperties(folder.resolve(SettlementConfig.Misc_FEATURES_FILE))==20,"All optional properties have a short saved comment");

            NBTTagCompound changes=new NBTTagCompound();
            changes.setBoolean("onlyWorldSettlement",false);changes.setBoolean("respawnOnlyInSettlements",false);
            changes.setBoolean("makeWorldSettlementWorldSpawn",false);
            changes.setBoolean("worldSettlementRequireRespawnPoints",true);changes.setBoolean("countWaystones",false);
            changes.setBoolean("showFlagCount",true);
            changes.setInteger("worldSettlementMinimumPlayers",12);changes.setInteger("worldSettlementSize",500);
            changes.setString("worldSettlementSizeUnit","BLOCKS");
            changes.setInteger("radius",49);changes.setInteger("raidIntervalMinutes",23);changes.setBoolean("allowNpcStructures",false);
            changes.setString("raidEntities","minecraft:zombie,example:other_raider");
            changes.setString("settlementRequiredBlocks","minecraft:chest=2,example:workbench");
            changes.setString("worldSettlementRequiredBlocks","minecraft:bed,minecraft:bed,example:beacon=3");
            SettlementConfig.apply(changes);
            SettlementConfig.load(root.resolve("playersettlements.cfg").toFile());
            require(!SettlementConfig.onlyWorldSettlement&&!SettlementConfig.respawnOnlyInSettlements&&SettlementConfig.radius==49,"Core GUI values save and reload in the core file");
            require(!SettlementConfig.makeWorldSettlementWorldSpawn&&!SettlementConfig.snapshot().getBoolean("makeWorldSettlementWorldSpawn"),
                    "Disabling the World Settlement spawn persists and synchronizes");
            require(SettlementConfig.worldSettlementRequireRespawnPoints&&!SettlementConfig.countWaystones
                    &&SettlementConfig.snapshot().getBoolean("worldSettlementRequireRespawnPoints")
                    &&!SettlementConfig.snapshot().getBoolean("countWaystones"),"The dynamic requirement and Waystone option save, reload and synchronize independently");
            require(SettlementConfig.showFlagCount&&SettlementConfig.snapshot().getBoolean("showFlagCount"),"Flag count setting saves, reloads and synchronizes when enabled");
            require(SettlementConfig.worldSettlementMinimumPlayers==12&&SettlementConfig.snapshot().getInteger("worldSettlementMinimumPlayers")==12,"World minimum saves, reloads and synchronizes");
            require(SettlementConfig.worldSettlementSize==500&&"blocks".equals(SettlementConfig.worldSettlementSizeUnit)
                    &&"blocks".equals(SettlementConfig.snapshot().getString("worldSettlementSizeUnit")),"An exact 500-block World size and normalized unit save, reload and synchronize");
            require(SettlementConfig.raidIntervalMinutes==23&&!SettlementConfig.allowNpcStructures&&"example:other_raider".equals(SettlementConfig.raidEntities[1]),"Extra feature GUI values save and reload in the optional file");
            require(SettlementConfig.settlementRequiredBlocks.length==2&&"minecraft:chest=2".equals(SettlementConfig.settlementRequiredBlocks[0])
                    &&"example:workbench".equals(SettlementConfig.settlementRequiredBlocks[1]),"Regular block IDs and counts save and reload separately");
            require(SettlementConfig.worldSettlementRequiredBlocks.length==2&&"minecraft:bed=2".equals(SettlementConfig.worldSettlementRequiredBlocks[0])
                    &&"example:beacon=3".equals(SettlementConfig.worldSettlementRequiredBlocks[1]),"Repeated World block entries combine counts and preserve modded IDs");
            require("minecraft:bed=2,example:beacon=3".equals(SettlementConfig.snapshot().getString("worldSettlementRequiredBlocks")),"Configured block counts synchronize after save/reload");
            require(!Files.exists(folder.resolve("PlayerSettlements.cfg.before-config-split.1")),"Repeated startup does not repeat the category migration");
            require(commentedProperties(folder.resolve("PlayerSettlements.cfg"))==16&&commentedProperties(folder.resolve(SettlementConfig.Misc_FEATURES_FILE))==21,"Saving settings preserves all comments");
            NBTTagCompound beforeInvalid=SettlementConfig.snapshot();
            for(String invalidRequirement:new String[]{"bed","minecraft:bed=0","minecraft:bed=4097","minecraft:bed=2.5","minecraft:bed,"}) {
                NBTTagCompound invalid=new NBTTagCompound();invalid.setString("worldSettlementRequiredBlocks",invalidRequirement);
                invalid.setInteger("radius",7);invalid.setString("settlementRequiredBlocks","minecraft:chest=4");
                boolean invalidRejected=false;
                try {SettlementConfig.apply(invalid);}catch(IllegalArgumentException expected){invalidRejected=true;}
                require(invalidRejected&&SettlementConfig.snapshot().equals(beforeInvalid),"Invalid World block requirements reject the full settings change: "+invalidRequirement);
            }
            NBTTagCompound invalidRegular=new NBTTagCompound();invalidRegular.setString("settlementRequiredBlocks","minecraft:chest=-1");
            invalidRegular.setString("worldSettlementRequiredBlocks","minecraft:bed=4");
            boolean invalidRegularRejected=false;
            try {SettlementConfig.apply(invalidRegular);}catch(IllegalArgumentException expected){invalidRegularRejected=true;}
            require(invalidRegularRejected&&SettlementConfig.snapshot().equals(beforeInvalid),"Invalid regular block requirements do not change the World list or other settings");
            NBTTagCompound clearBlocks=new NBTTagCompound();clearBlocks.setString("settlementRequiredBlocks","");clearBlocks.setString("worldSettlementRequiredBlocks","");
            SettlementConfig.apply(clearBlocks);SettlementConfig.load(root.resolve("playersettlements.cfg").toFile());
            require(SettlementConfig.settlementRequiredBlocks.length==0&&SettlementConfig.worldSettlementRequiredBlocks.length==0,"Clearing each list disables its requirement and persists");
            require(!SettlementConfig.makeWorldSettlementWorldSpawn,"Changing unrelated settings preserves the disabled World Settlement spawn");

            NBTTagCompound limits=new NBTTagCompound();
            limits.setInteger("worldSettlementMinimumPlayers",0);limits.setInteger("worldSettlementSize",Integer.MAX_VALUE);
            SettlementConfig.apply(limits);
            require(SettlementConfig.worldSettlementMinimumPlayers==1,"World minimum cannot be set below one player");
            require(SettlementConfig.worldSettlementSize==WorldSettlement.maxSizeForUnit("blocks"),"Block size is clamped using its own geometry limit");
            require(new Configuration(folder.resolve(SettlementConfig.WORLD_SETTLEMENT_FILE).toFile()).getCategory("settlements").get("worldSettlementSize").getInt() == WorldSettlement.maxSizeForUnit("blocks"),"Saved size range follows the selected unit");
            limits.setInteger("worldSettlementMinimumPlayers",Integer.MAX_VALUE);
            limits.setString("worldSettlementSizeUnit","chunks");
            SettlementConfig.apply(limits);
            SettlementConfig.load(root.resolve("playersettlements.cfg").toFile());
            require(SettlementConfig.worldSettlementMinimumPlayers==WorldSettlement.MAX_PLAYERS,"World minimum clamps to the supported online-player limit");
            require(SettlementConfig.worldSettlementSize==WorldSettlement.maxSizeForUnit("chunks")&&"chunks".equals(SettlementConfig.worldSettlementSizeUnit),"Chunk size limit persists without being clamped as settlement areas");
            NBTTagCompound invalidUnit=new NBTTagCompound();invalidUnit.setString("worldSettlementSizeUnit","meters");
            boolean rejected=false;
            try {SettlementConfig.apply(invalidUnit);}catch(IllegalArgumentException expected){rejected=true;}
            require(rejected&&"chunks".equals(SettlementConfig.worldSettlementSizeUnit),"Invalid size units are rejected without changing the selected unit");
            NBTTagCompound onlyUnit=new NBTTagCompound();onlyUnit.setString("worldSettlementSizeUnit","settlements");
            SettlementConfig.apply(onlyUnit);
            require(SettlementConfig.worldSettlementSize==WorldSettlement.maxSizeForUnit("chunks"),"Changing only the size unit preserves an in-range value");
            onlyUnit.setInteger("worldSettlementSize",-1);SettlementConfig.apply(onlyUnit);
            require(SettlementConfig.worldSettlementSize==1,"World size cannot be set below one");

            Path fresh=Files.createDirectories(root.resolve("fresh"));
            SettlementConfig.load(fresh.resolve("playersettlements.cfg").toFile());
            require(SettlementConfig.worldSettlement&&SettlementConfig.onlyWorldSettlement&&SettlementConfig.respawnOnlyInSettlements,"Fresh installations enable the requested defaults");
            require(SettlementConfig.makeWorldSettlementWorldSpawn,"Fresh installations enable the World Settlement spawn");
            require(!SettlementConfig.worldSettlementRequireRespawnPoints&&SettlementConfig.countWaystones,"Fresh installations leave the dynamic requirement off and Waystone support on");
            require(SettlementConfig.worldSettlementSize==20&&"settlements".equals(SettlementConfig.worldSettlementSizeUnit)&&SettlementConfig.worldSettlementFlags==1,"Fresh World Settlement uses 20 regular areas and one shared flag");
            require(SettlementConfig.worldSettlementMinimumPlayers==9,"Fresh World Settlements require at least nine online non-spectators");
            require(SettlementConfig.settlementRequiredBlocks.length==0&&SettlementConfig.worldSettlementRequiredBlocks.length==1
                    &&"minecraft:bed".equals(SettlementConfig.worldSettlementRequiredBlocks[0]),"Fresh Worlds require exactly one complete bed and regular claims require no blocks");
            require(!SettlementConfig.showFlagCount,"Fresh installations hide flag counts");
            require(!SettlementConfig.outpostEnabled && !SettlementConfig.worldSettlementPreventFire && !SettlementConfig.preventMobSpawning,
                    "Optional Outposts and new protections default off");
            Configuration freshWorld = new Configuration(fresh.resolve("playersettlements")
                    .resolve(SettlementConfig.WORLD_SETTLEMENT_FILE).toFile());
            require(freshWorld.hasKey("requirements", "worldSettlementMinimumPlayers")
                    && freshWorld.hasKey("world limits", "WorldSettlements"),
                    "World requirements and limits use their new categories");
            require(!Files.exists(fresh.resolve("playersettlements/playersettlements-features.cfg")),"Fresh installations never leave a third active config");
            Path freshFolder = fresh.resolve("playersettlements");
            try (Stream<Path> files = Files.list(freshFolder)) {
                require(files.map(path -> path.getFileName().toString()).sorted().collect(Collectors.toList())
                        .equals(Stream.of(SettlementConfig.CORE_FILE, SettlementConfig.WORLD_SETTLEMENT_FILE)
                        .sorted().collect(Collectors.toList())), "A fresh install creates exactly two files");
            }
            String layout = read(freshFolder.resolve(SettlementConfig.CORE_FILE));
            require(layout.indexOf("\"World Limits\" {") < layout.indexOf("respawn {")
                    && layout.indexOf("settlements {") < layout.indexOf("extraFeatures {"),
                    "Saved layout preserves section order and casing");
            SettlementConfig.guiSections(SettlementConfig.CORE_FILE).get(4).get("zones").set(true);
            SettlementConfig.commitGui();
            require(SettlementConfig.zones && Files.isRegularFile(freshFolder.resolve(SettlementConfig.ZONES_FILE))
                    && !SettlementConfig.guiSections(SettlementConfig.ZONES_FILE).isEmpty(),
                    "The config GUI commit creates the enabled Zones file and exposes its controls immediately");
            Path activeCore = freshFolder.resolve(SettlementConfig.CORE_FILE);
            write(activeCore, read(activeCore).replace("I:outpostLifetimeMinutes=60", "I:outpostLifetimeMinutes=42"));
            Path worldFile = freshFolder.resolve(SettlementConfig.WORLD_SETTLEMENT_FILE);
            write(worldFile, read(worldFile).replace("B:worldSettlementPreventFire=false", "B:doNotDoFireTick=true"));
            SettlementConfig.reload();
            require(SettlementConfig.outpostLifetimeMinutes == 42, "Reload reads an external on-disk edit");
            require(SettlementConfig.worldSettlementPreventFire && read(worldFile).contains("B:worldSettlementPreventFire=true")
                            && !read(worldFile).contains("B:doNotDoFireTick="),
                    "The previous fire switch migrates to spread-only protection without losing its value");
            System.out.println("Passed "+checks+" configuration split and comment checks.");
        } finally {
            core.set(null,null);optional.set(null,null);world.set(null,null);zones.set(null,null);
            SettlementConfig.apply(savedValues);
            core.set(null,savedCore);optional.set(null,savedOptional);world.set(null,savedWorld);zones.set(null,savedZones);home.set(null,savedHome);
            List<Path> paths;
            try(Stream<Path> files=Files.walk(root)) {paths=files.sorted(Comparator.reverseOrder()).collect(Collectors.toList());}
            for(Path path:paths)Files.deleteIfExists(path);
        }
    }

    private static int commentedProperties(Path path) throws Exception {
        int count=0;boolean comment=false;
        for(String line:Files.readAllLines(path,StandardCharsets.UTF_8)) {
            String trimmed=line.trim();
            if(trimmed.startsWith("#")&&trimmed.length()>1)comment=true;
            else if(trimmed.matches("[BISD]:[A-Za-z].*")) {
                require(comment,"Setting has an explanatory comment: "+trimmed);
                count++;comment=false;
            } else if(trimmed.endsWith("{")||trimmed.equals("}"))comment=false;
        }
        return count;
    }
    private static Field field(Class<?> type,String name) throws Exception {Field f=type.getDeclaredField(name);f.setAccessible(true);return f;}
    private static void write(Path path,String text) throws Exception {Files.write(path,text.getBytes(StandardCharsets.UTF_8));}
    private static String read(Path path) throws Exception {return new String(Files.readAllBytes(path),StandardCharsets.UTF_8);}
    private static void require(boolean condition,String message) {checks++;if(!condition)throw new AssertionError(message);}
}
