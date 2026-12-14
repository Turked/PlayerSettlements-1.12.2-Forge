package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.storage.WorldInfo;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/** Exercise the world-spawn override using Minecraft's world metadata, game rules and saved data. */
public final class WorldSettlementSpawnVerification {
    private static final String SPAWN_RADIUS = "spawnRadius";
    private static int checks;

    private WorldSettlementSpawnVerification() { }

    public static void run() throws Exception {
        checks = 0;
        boolean worldMode = SettlementConfig.worldSettlement;
        boolean makeWorldSpawn = SettlementConfig.makeWorldSettlementWorldSpawn;
        try {
            SettlementConfig.worldSettlement = true;
            SettlementConfig.makeWorldSettlementWorldSpawn = true;
            verifyFoundingResizeAndDisband();
            verifySpawnRanges();
            verifyLegacyAndConfigChanges();
        } finally {
            SettlementConfig.worldSettlement = worldMode;
            SettlementConfig.makeWorldSettlementWorldSpawn = makeWorldSpawn;
        }
        System.out.println("Passed " + checks + " World Settlement spawn checks.");
    }

    private static void verifyFoundingResizeAndDisband() throws Exception {
        BlockPos original = new BlockPos(140, 72, -295);
        WorldInfo info = worldInfo(original, "20000");
        SettlementData data = new SettlementData();
        check(!WorldSettlementSpawnService.update(info, data) && data.previousWorldSpawn == null,
                "A world without a World Settlement has no spawn override");
        check(spawn(info).equals(original) && spawnRadius(info).equals("20000"),
                "An ordinary world's center and configured radius are retained");

        data.worldSettlement = WorldSettlement.forSize(0, BlockPos.ORIGIN, 1001);
        check(WorldSettlementSpawnService.update(info, data) && spawn(info).equals(BlockPos.ORIGIN),
                "Founding changes the raw world spawn to the settlement flag");
        check(spawnRadius(info).equals("1001"), "A 500-block radius changes Forge's spawn width to 1001");
        check(data.previousWorldSpawn != null && data.previousWorldSpawn.position.equals(original) && data.isDirty(),
                "Founding records the displaced spawn and marks the saved data dirty");

        data.worldSettlement.setSizeBlocks(500);
        check(!WorldSettlementSpawnService.update(info, data) && spawnRadius(info).equals("499"),
                "Resizing updates the width while retaining the flag as world spawn");
        check(data.previousWorldSpawn.position.equals(original), "Resizing keeps the original restore point");

        // Global GameRules has just loaded the original pack value into the restarted world.
        WorldInfo reloadedInfo = worldInfo(spawn(info), "20000");
        SettlementData reloaded = new SettlementData();
        reloaded.readFromNBT(roundTrip(data.writeToNBT(new NBTTagCompound())));
        check(reloaded.previousWorldSpawn != null && reloaded.previousWorldSpawn.position.equals(original)
                        && reloaded.previousWorldSpawn.radius.equals("20000"),
                "The displaced spawn survives compressed world-saved-data round trips");
        check(!WorldSettlementSpawnService.update(reloadedInfo, reloaded) && spawnRadius(reloadedInfo).equals("499"),
                "Reapplying after a load restores the settlement width after the pack reapplies its gamerule");

        reloaded.clearWorldSettlement();
        check(WorldSettlementSpawnService.update(reloadedInfo, reloaded) && spawn(reloadedInfo).equals(original)
                        && spawnRadius(reloadedInfo).equals("20000") && reloaded.previousWorldSpawn == null,
                "Disbanding after reload restores the displaced spawn and the pack's original gamerule");
        check(!WorldSettlementSpawnService.update(reloadedInfo, reloaded),
                "Reapplying after disband leaves the restored spawn alone");
    }

    private static void verifySpawnRanges() {
        BlockPos flag = new BlockPos(-140, 70, 295);
        SettlementData data = new SettlementData();
        WorldInfo info = worldInfo(BlockPos.ORIGIN, "10");
        data.worldSettlement = WorldSettlement.forSize(0, flag, 1);
        int[] sides = {1, 2, 3, 4, 500, 1001, WorldSettlement.MAX_SIDE};
        int[] expectedWidths = {0, 0, 3, 3, 499, 1001, WorldSettlement.MAX_SIDE};
        for (int i = 0; i < sides.length; i++) {
            int side = sides[i];
            data.worldSettlement.setSizeBlocks(side);
            WorldSettlementSpawnService.update(info, data);
            int width = info.getGameRulesInstance().getInt(SPAWN_RADIUS);
            check(width == expectedWidths[i] && spawn(info).equals(flag),
                    "The spawn width for side " + side + " is bounded and centered on the flag");
            // Forge draws each axis with width / 2 - nextInt(width) and promotes a positive width below 2.
            int fuzz = width == 0 ? 0 : Math.max(2, width);
            int lower = fuzz == 0 ? 0 : fuzz / 2 - fuzz + 1;
            int upper = fuzz / 2;
            check(data.worldSettlement.contains(0, flag.add(lower, 0, lower))
                            && data.worldSettlement.contains(0, flag.add(upper, 0, upper)),
                    "Forge's extreme random offsets fit within settlement side " + side);
        }
    }

    private static void verifyLegacyAndConfigChanges() {
        BlockPos original = new BlockPos(-23, 64, 51);
        BlockPos flag = new BlockPos(10, 71, 17);
        WorldInfo info = worldInfo(original, "23");
        NBTTagCompound legacy = new NBTTagCompound();
        NBTTagCompound originalSettlement = WorldSettlement.forSize(-1, flag, 15).write();
        originalSettlement.removeTag("sizeBlocks");
        legacy.setTag("worldSettlement", originalSettlement);
        SettlementData data = new SettlementData();
        data.readFromNBT(legacy);
        check(!WorldSettlementSpawnService.update(info, data) && spawn(info).equals(original)
                        && spawnRadius(info).equals("23") && data.previousWorldSpawn == null,
                "A settlement in a non-Overworld dimension does not change the Overworld spawn");

        data.worldSettlement.dimension = 0;
        SettlementConfig.makeWorldSettlementWorldSpawn = false;
        check(!WorldSettlementSpawnService.update(info, data) && spawn(info).equals(original)
                        && data.previousWorldSpawn == null,
                "An existing settlement leaves spawn alone when the new setting is disabled");
        SettlementConfig.makeWorldSettlementWorldSpawn = true;
        check(WorldSettlementSpawnService.update(info, data) && spawn(info).equals(flag)
                        && spawnRadius(info).equals("15"),
                "Enabling applies to older saves with only the settlement radius and no spawn backup");
        SettlementConfig.makeWorldSettlementWorldSpawn = false;
        check(WorldSettlementSpawnService.update(info, data) && spawn(info).equals(original)
                        && spawnRadius(info).equals("23") && data.worldSettlement != null && data.previousWorldSpawn == null,
                "Disabling the setting restores the previous custom spawn without disbanding");

        SettlementConfig.makeWorldSettlementWorldSpawn = true;
        WorldSettlementSpawnService.update(info, data);
        SettlementConfig.worldSettlement = false;
        check(WorldSettlementSpawnService.update(info, data) && spawn(info).equals(original)
                        && spawnRadius(info).equals("23") && data.previousWorldSpawn == null,
                "Disabling World Settlement mode also releases the spawn override");
    }

    private static WorldInfo worldInfo(BlockPos position, String radius) {
        WorldInfo info = new WorldInfo(new NBTTagCompound());
        info.setSpawn(position);
        info.getGameRulesInstance().setOrCreateGameRule(SPAWN_RADIUS, radius);
        return info;
    }

    private static BlockPos spawn(WorldInfo info) {
        return new BlockPos(info.getSpawnX(), info.getSpawnY(), info.getSpawnZ());
    }

    private static String spawnRadius(WorldInfo info) {
        return info.getGameRulesInstance().getString(SPAWN_RADIUS);
    }

    private static NBTTagCompound roundTrip(NBTTagCompound data) throws Exception {
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        CompressedStreamTools.writeCompressed(data, encoded);
        return CompressedStreamTools.readCompressed(new ByteArrayInputStream(encoded.toByteArray()));
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
