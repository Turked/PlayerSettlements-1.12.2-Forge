package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.config.SettlementConfigFiles;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.relauncher.FMLInjectionData;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class ConfigMigrationVerification {
    private static int checks;
    private ConfigMigrationVerification() { }

    public static void run() throws Exception {
        checks = 0;
        Path root = Files.createTempDirectory("playersettlements-config-verification-");
        Field home = FMLInjectionData.class.getDeclaredField("minecraftHome"); home.setAccessible(true);
        Object savedHome = home.get(null);
        try {
            home.set(null, root.toFile());
            Path legacy = root.resolve("playersettlements.cfg");
            String originalMain = "settlements {\n I:radius=47\n}\n";
            Files.write(legacy, originalMain.getBytes(StandardCharsets.UTF_8));
            File target = SettlementConfigFiles.resolve(root.toFile(), "playersettlements.cfg");
            require(target.toPath().equals(root.resolve("playersettlements/playersettlements.cfg")), "Main config lives inside the PlayerSettlements folder");
            require(!Files.exists(legacy), "Legacy config leaves root after migration");
            require(new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8).equals(originalMain), "Existing administrator values survive migration byte for byte");
            require(SettlementConfigFiles.resolve(root.toFile(), "playersettlements.cfg").equals(target), "Repeated resolution keeps migrated config");

            String conflicting = "settlements {\n I:radius=11\n I:maxPlayers=13\n}\n";
            Files.write(legacy, conflicting.getBytes(StandardCharsets.UTF_8));
            SettlementConfigFiles.resolve(root.toFile(), "playersettlements.cfg");
            require(!Files.exists(legacy) && Files.isRegularFile(root.resolve("playersettlements/playersettlements.cfg.legacy")), "Conflicting old settings are preserved inside the folder");
            Configuration merged = new Configuration(target);
            require(merged.getCategory("settlements").get("radius").getInt() == 47
                    && merged.getCategory("settlements").get("maxPlayers").getInt() == 13, "Explicit new values win while missing values migrate individually");
            require(read(root.resolve("playersettlements/playersettlements.cfg.legacy")).equals(conflicting), "Conflicting original file is archived byte for byte");

            Path featureLegacy = root.resolve("playersettlements-features.cfg");
            String originalFeatures = "raids {\n I:raidIntervalMinutes=17\n}\n";
            Files.write(featureLegacy, originalFeatures.getBytes(StandardCharsets.UTF_8));
            File featureTarget = SettlementConfigFiles.resolve(root.toFile(), "playersettlements-features.cfg");
            require(new String(Files.readAllBytes(featureTarget.toPath()), StandardCharsets.UTF_8).equals(originalFeatures) && !Files.exists(featureLegacy), "Feature settings migrate with their values intact");
            Path renamed = Files.createDirectories(root.resolve("renamed"));
            Path oldFolder = Files.createDirectories(renamed.resolve("settlements"));
            String oldFolderMain = "settlements {\n I:radius=41\n I:maxPlayers=14\n}\n";
            write(oldFolder.resolve("settlements.cfg"), oldFolderMain);
            write(renamed.resolve("settlements.cfg"), "settlements {\n I:radius=9\n I:requiredPlayers=3\n}\n");
            Configuration renamedMain = new Configuration(SettlementConfigFiles.resolve(renamed.toFile(), "playersettlements.cfg"));
            require(renamedMain.getCategory("settlements").get("radius").getInt() == 41
                    && renamedMain.getCategory("settlements").get("requiredPlayers").getInt() == 3, "Former mod folder takes precedence over old root settings, filling missing values");
            require(!Files.exists(oldFolder.resolve("settlements.cfg")) && !Files.exists(renamed.resolve("settlements.cfg")), "Former mod core filenames no longer remain active");
            write(oldFolder.resolve("Settlements-optional-features.cfg"), originalFeatures);
            File optional = SettlementConfigFiles.resolve(renamed.toFile(), "PlayerSettlements-optional-features.cfg");
            require(read(optional.toPath()).equals(originalFeatures), "Old optional filename and folder migrate with contents intact");
            write(renamed.resolve("settlements-features.cfg"), originalFeatures);
            require(read(SettlementConfigFiles.resolve(renamed.toFile(), "playersettlements-features.cfg").toPath()).equals(originalFeatures), "Old root extras filename migrates under the new identity");

            Path oldNpcs = Files.createDirectories(oldFolder.resolve("npcs"));
            Path newNpcs = Files.createDirectories(renamed.resolve("playersettlements/npcs"));
            write(oldNpcs.resolve("custom.json"), "custom NPC");
            write(oldNpcs.resolve("settler.json"), "old settler");
            write(newNpcs.resolve("settler.json"), "new settler");
            require(SettlementConfigFiles.npcDirectory(renamed.toFile()).toPath().equals(newNpcs), "NPC loader resolves the new mod folder");
            require(read(newNpcs.resolve("custom.json")).equals("custom NPC") && !Files.exists(oldNpcs.resolve("custom.json")), "Custom NPC definitions migrate unchanged");
            require(read(newNpcs.resolve("settler.json")).equals("new settler")
                    && read(newNpcs.resolve("settler.json.legacy")).equals("old settler"), "Explicit new NPC definitions win and conflicting originals remain backed up");
            SettlementConfigFiles.npcDirectory(renamed.toFile());
            require(!Files.exists(newNpcs.resolve("settler.json.legacy.1")), "Repeated NPC migration does not create extra backups");
            System.out.println("Passed " + checks + " configuration migration checks.");
        } finally {
            home.set(null, savedHome);
            List<Path> paths;
            try (Stream<Path> files = Files.walk(root)) { paths = files.sorted(Comparator.reverseOrder()).collect(Collectors.toList()); }
            for (Path path : paths) Files.deleteIfExists(path);
        }
    }
    private static void write(Path path, String text) throws Exception { Files.write(path, text.getBytes(StandardCharsets.UTF_8)); }
    private static String read(Path path) throws Exception { return new String(Files.readAllBytes(path), StandardCharsets.UTF_8); }
    private static void require(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
}
