package com.MechGaming.settlements.verification;

import com.MechGaming.settlements.config.SettlementConfigFiles;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class ConfigMigrationVerification {
    private ConfigMigrationVerification() { }

    public static void run() throws Exception {
        Path root = Files.createTempDirectory("settlements-config-verification-");
        try {
            Path legacy = root.resolve("settlements.cfg");
            String originalMain = "settlements {\n I:radius=47\n}\n";
            Files.write(legacy, originalMain.getBytes(StandardCharsets.UTF_8));
            File target = SettlementConfigFiles.resolve(root.toFile(), "settlements.cfg");
            require(target.toPath().equals(root.resolve("settlements/settlements.cfg")), "Main config lives inside the Settlements folder");
            require(!Files.exists(legacy), "Legacy config leaves root after migration");
            require(new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8).equals(originalMain), "Existing administrator values survive migration byte for byte");
            require(SettlementConfigFiles.resolve(root.toFile(), "settlements.cfg").equals(target), "Repeated resolution keeps migrated config");

            Files.write(legacy, "legacy settings".getBytes(StandardCharsets.UTF_8));
            SettlementConfigFiles.resolve(root.toFile(), "settlements.cfg");
            require(!Files.exists(legacy) && Files.isRegularFile(root.resolve("settlements/settlements.cfg.legacy")), "Conflicting old settings are preserved inside the folder");
            require(new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8).equals(originalMain), "Existing migrated settings win over a conflicting legacy file");

            Path featureLegacy = root.resolve("settlements-features.cfg");
            String originalFeatures = "raids {\n I:raidIntervalMinutes=17\n}\n";
            Files.write(featureLegacy, originalFeatures.getBytes(StandardCharsets.UTF_8));
            File featureTarget = SettlementConfigFiles.resolve(root.toFile(), "settlements-features.cfg");
            require(new String(Files.readAllBytes(featureTarget.toPath()), StandardCharsets.UTF_8).equals(originalFeatures) && !Files.exists(featureLegacy), "Feature settings migrate with their values intact");
            System.out.println("Passed 7 configuration migration checks.");
        } finally {
            List<Path> paths;
            try (Stream<Path> files = Files.walk(root)) { paths = files.sorted(Comparator.reverseOrder()).collect(Collectors.toList()); }
            for (Path path : paths) Files.deleteIfExists(path);
        }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
