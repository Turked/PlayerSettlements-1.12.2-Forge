package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.common.WorldSettlementSizeService;
import com.MechGaming.playersettlements.data.Settlement;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/** Exact block/chunk widths, legacy saves and resize safety at claim and world edges. */
public final class WorldSizeVerification {
    private static int checks;
    private WorldSizeVerification() { }

    public static void run() throws Exception {
        check(WorldSettlement.sizeFor(32, 20, "settlements") == 291, "Default size remains 291 x 291");
        check(WorldSettlement.sizeFor(32, 500, "blocks") == 500, "Block units specify the exact side");
        check(WorldSettlement.sizeFor(32, 20, "chunks") == 320, "Chunk units specify 16 blocks per side unit");
        check(WorldSettlement.sizeFor(32, 1, "BLOCKS") == 1, "Unit parsing accepts vanilla-style case differences");
        check(WorldSettlement.maxSizeForUnit("settlements") == 1024 && WorldSettlement.maxSizeForUnit("blocks") == 8225
                && WorldSettlement.maxSizeForUnit("chunks") == 514, "Each unit has a bounded integer range");
        check(WorldSettlement.sizeFor(128, 1024, "settlements") == WorldSettlement.MAX_SIDE,
                "The largest legacy area setting retains the geometry limit");
        rejects(() -> WorldSettlement.sizeFor(32, 0, "blocks"), "Zero side is rejected");
        rejects(() -> WorldSettlement.sizeFor(32, Integer.MAX_VALUE, "blocks"), "Oversized block counts are rejected before multiplication");
        rejects(() -> WorldSettlement.sizeFor(32, 515, "chunks"), "Chunk side stays below the geometry limit");
        rejects(() -> WorldSettlement.sizeFor(32, 20, "meters"), "Unknown units are rejected");

        BlockPos flag = new BlockPos(100, 70, -200);
        WorldSettlement boundary = WorldSettlement.forSize(-1, flag, 500);
        check(boundary.sideLength() == 500 && boundary.maxX() - boundary.minX() + 1 == 500
                && boundary.maxZ() - boundary.minZ() + 1 == 500, "Both square sides contain exactly 500 blocks");
        check(boundary.minX() == -150 && boundary.maxX() == 349 && boundary.minZ() == -450 && boundary.maxZ() == 49,
                "Even sides place their extra block on the flag's negative axes");
        check(boundary.contains(-1, new BlockPos(-150, 0, -450)) && boundary.contains(-1, new BlockPos(349, 255, 49)),
                "The complete minimum and maximum corners are included at any height");
        check(!boundary.contains(-1, new BlockPos(350, 70, 49)) && !boundary.contains(-1, new BlockPos(-151, 70, -450))
                && !boundary.contains(0, flag), "Outside edges and other dimensions are excluded");
        check(boundary.containsClaim(-1, new BlockPos(317, 70, 0), 32)
                && !boundary.containsClaim(-1, new BlockPos(318, 70, 0), 32), "Ordinary claims respect the even positive edge");
        check(boundary.containsClaim(-1, new BlockPos(-118, 70, 0), 32)
                && !boundary.containsClaim(-1, new BlockPos(-119, 70, 0), 32), "Ordinary claims respect the even negative edge");

        WorldSettlement loaded = reload(boundary);
        check(loaded.sideLength() == 500 && loaded.minX() == -150 && loaded.maxX() == 349 && loaded.radius == 250,
                "Exact even sides survive compressed NBT saves");
        check(WorldSettlement.containsSnapshot(loaded.snapshot(), -1, new BlockPos(349, 70, 49))
                && !WorldSettlement.containsSnapshot(loaded.snapshot(), -1, new BlockPos(350, 70, 49)),
                "Client point checks use exact snapshot bounds");
        NBTTagCompound legacy = boundary.write(); legacy.removeTag("sizeBlocks"); legacy.setInteger("radius", 145);
        loaded = WorldSettlement.read(legacy);
        check(loaded.sideLength() == 291 && loaded.radius == 145, "Old radius-only saves retain their existing odd side");
        check(WorldSettlement.containsSnapshot(legacy, -1, flag.add(145, 0, 145))
                && !WorldSettlement.containsSnapshot(legacy, -1, flag.add(146, 0, 145)), "Old radius-only client snapshots remain supported");
        check(!WorldSettlement.containsSnapshot(new NBTTagCompound(), 0, BlockPos.ORIGIN), "Missing World geometry never matches origin");
        NBTTagCompound malformed = boundary.snapshot(); malformed.setInteger("maxX", Integer.MAX_VALUE);
        check(!WorldSettlement.containsSnapshot(malformed, -1, flag), "Malformed snapshot bounds cannot overflow into validity");
        malformed = boundary.write(); malformed.setInteger("sizeBlocks", 0);
        final NBTTagCompound invalidSide = malformed;
        rejects(() -> WorldSettlement.read(invalidSide), "Malformed exact size is not silently replaced with a radius");
        WorldSettlement single = WorldSettlement.forSize(0, flag, 1);
        check(reload(single).sideLength() == 1 && single.contains(0, flag) && !single.contains(0, flag.east()),
                "A one-block side is saved and checked without a legacy radius requirement");

        Settlement claim = new Settlement(); claim.dimension = -1; claim.flag = flag; claim.radius = 32;
        check(WorldSettlementSizeService.containsExistingClaim(boundary, claim), "Contained settlements permit a resize");
        claim.flag = flag.add(218, 0, 0);
        check(!WorldSettlementSizeService.containsExistingClaim(boundary, claim), "A resize cannot exclude an existing claim edge");
        WorldSettlement smaller = WorldSettlement.forSize(-1,flag,100);
        claim.flag = flag;
        check(!WorldSettlementSizeService.preservesExistingClaim(boundary,WorldSettlement.forSize(-1,flag,20),claim),
                "Shrinking cannot newly exclude a currently enclosed settlement");
        claim.flag = flag.add(1000,0,0);
        check(WorldSettlementSizeService.preservesExistingClaim(boundary,smaller,claim),
                "Legacy settlements already outside the World boundary do not block resizing");
        claim.flag = flag;claim.dimension=0;
        check(WorldSettlementSizeService.preservesExistingClaim(boundary,smaller,claim),
                "Legacy settlements in another dimension do not block resizing");
        check(WorldSettlementSizeService.withinBuildCoordinates(boundary), "Ordinary resize coordinates are accepted");
        WorldSettlement edge = WorldSettlement.forSize(0, new BlockPos(WorldSettlementSizeService.BUILD_COORDINATE_LIMIT, 70, 0), 3);
        check(!WorldSettlementSizeService.withinBuildCoordinates(edge), "A flag inside the build range cannot expand beyond its edge");
        edge = WorldSettlement.forSize(0, new BlockPos(Integer.MAX_VALUE, 70, Integer.MIN_VALUE), 500);
        check(!WorldSettlementSizeService.withinBuildCoordinates(edge), "Distant coordinates cannot wrap past the resize safety check");
        System.out.println("Passed " + checks + " World Settlement size and resize checks.");
    }

    private static WorldSettlement reload(WorldSettlement boundary) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CompressedStreamTools.writeCompressed(boundary.write(), bytes);
        return WorldSettlement.read(CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes.toByteArray())));
    }
    private static void rejects(Runnable action, String message) {
        boolean rejected = false; try { action.run(); } catch (IllegalArgumentException ex) { rejected = true; }
        check(rejected, message);
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
}
