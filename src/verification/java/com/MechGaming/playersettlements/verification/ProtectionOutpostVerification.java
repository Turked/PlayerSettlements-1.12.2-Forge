package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.common.WorldProtection;
import com.MechGaming.playersettlements.core.FireTickTransformer;
import com.MechGaming.playersettlements.data.OutpostRecord;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompressedStreamTools;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.util.math.BlockPos;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.UUID;

final class ProtectionOutpostVerification {
    static void run() throws Exception {
        WorldSettlement boundary = new WorldSettlement();
        boundary.flag = BlockPos.ORIGIN;
        boundary.dimension = 0;
        boundary.radius = 10;
        require(WorldProtection.applies(true, boundary, 0, new BlockPos(10, 64, 0)), "Inside includes the boundary");
        require(!WorldProtection.applies(true, boundary, 0, new BlockPos(11, 64, 0)), "Outside is unaffected");
        require(!WorldProtection.applies(true, boundary, -1, BlockPos.ORIGIN), "Other dimensions are unaffected");
        require(!WorldProtection.applies(false, boundary, 0, BlockPos.ORIGIN), "Turning protection off allows vanilla behavior");
        try (InputStream in = ProtectionOutpostVerification.class.getResourceAsStream("/net/minecraft/block/BlockFire.class")) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1;) bytes.write(buffer, 0, n);
            ClassNode fire = new ClassNode();
            new ClassReader(new FireTickTransformer().transform("net.minecraft.block.BlockFire",
                    "net.minecraft.block.BlockFire", bytes.toByteArray())).accept(fire, 0);
            java.util.List<String> hooks = fire.methods.stream()
                    .flatMap(method -> java.util.Arrays.stream(method.instructions.toArray()))
                    .filter(node -> node instanceof MethodInsnNode)
                    .map(node -> (MethodInsnNode) node)
                    .filter(call -> call.owner.endsWith("/WorldProtection"))
                    .map(call -> call.name).collect(java.util.stream.Collectors.toList());
            require(hooks.contains("preventsNeighborBurn") && hooks.contains("spread")
                            && hooks.contains("igniteBurnedBlock") && !hooks.contains("fire"),
                    "Fire spread and neighbor burn are guarded without skipping the fire tick");
        }

        require(com.MechGaming.playersettlements.common.OutpostFlagTile.dawnAfterSleeping(18000L) == 24000L,
                "A successful Outpost sleep advances a frozen night to dawn");
        require(com.MechGaming.playersettlements.common.OutpostFlagTile.dawnAfterSleeping(24000L) == 24000L,
                "Other players waking on the same tick do not advance a second day");

        BlockPos rangeOrigin = new BlockPos(7, 64, -11);
        require(com.MechGaming.playersettlements.common.OutpostFlagTile.withinBedRange(10, 66, -14, rangeOrigin),
                "The Outpost allows the vanilla bed range at its boundary");
        require(!com.MechGaming.playersettlements.common.OutpostFlagTile.withinBedRange(10.01, 64, -11, rangeOrigin),
                "The Outpost rejects a player just beyond the horizontal bed range");
        require(!com.MechGaming.playersettlements.common.OutpostFlagTile.withinBedRange(7, 61.99, -11, rangeOrigin),
                "The Outpost rejects a player just beyond the vertical bed range");

        long now = 86_400_000L * 1000;
        UUID owner = UUID.randomUUID();
        BlockPos flag = new BlockPos(250, 64, -275);
        OutpostRecord record = new OutpostRecord();
        require(record.canPlace(now, 1), "Default daily allowance permits one placement");
        record.place(now, 3_600_000L, -1, flag);
        record.selected = true;
        SettlementData beforeRestart = new SettlementData();
        beforeRestart.outposts.put(owner, record);
        SettlementData afterRestart = new SettlementData();
        Path save = Files.createTempFile("playersettlements-outpost-", ".dat");
        try {
            try (java.io.OutputStream out = Files.newOutputStream(save)) {
                CompressedStreamTools.writeCompressed(beforeRestart.writeToNBT(new NBTTagCompound()), out);
            }
            try (InputStream in = Files.newInputStream(save)) {
                afterRestart.readFromNBT(CompressedStreamTools.readCompressed(in));
            }
        } finally {
            Files.deleteIfExists(save);
        }
        OutpostRecord stored = afterRestart.outposts.get(owner);
        require(stored.selected && stored.matches(-1, flag, now + 3_600_000L), "Selection and position survive a saved-world reload");
        require(stored.active(now + 3_599_999L), "Outpost still applies just before expiry");
        require(!stored.active(now + 3_600_000L), "Normal respawn applies at expiry, including after reload");
        require(!stored.canPlace(now + 3_600_000L, 1), "Expiry does not refund the daily placement");
        require(stored.canPlace(now + 86_400_000L, 1), "Allowance renews at midnight UTC");
        require(!stored.canPlace(now + 86_400_000L, 0), "Zero allowance disables placement");
        require(stored.pause(now + 1_000L), "Leaving pauses the timer");
        stored = OutpostRecord.read(stored.write());
        long returned = now + 10_000L;
        require(stored.remainingMillis(returned) == 3_599_000L, "The saved timer holds its remaining time while offline");
        require(stored.resume(returned), "Returning resumes a placed flag");
        require(stored.placedAt(-1, flag) && !stored.placedAt(0, flag),
                "Removal matches the saved dimension and position without a tile");
        stored.remove(returned + 1_000L);
        require(!stored.active(returned + 1_000L) && !stored.placedAt(-1, flag)
                        && stored.remainingMillis(returned + 1_000L) == 3_598_000L,
                "Breaking the flag clears the HUD destination and preserves unused time");
        require(stored.canPlace(returned, 1), "Mining makes unfinished time portable");
        stored.place(returned + 1_000L, 60_000L, 0, flag);
        require(stored.selected && stored.remainingMillis(returned + 1_000L) == 3_598_000L,
                "Replacing the flag immediately selects it and resumes its prior duration");
        stored.remove(returned + 3_599_000L);
        require(!stored.canPlace(now + 4_000_000L, 1), "An expired placement keeps its daily cooldown");
        stored.refreshAllowance();
        require(stored.canPlace(returned, 1), "The refresh command resets daily allowance");
        System.out.println("Passed boundary, fire hook, and persistent Outpost checks.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
