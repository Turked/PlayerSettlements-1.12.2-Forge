package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.data.WorldSettlement;
import com.MechGaming.playersettlements.common.SettlementModePolicy;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;

import java.util.Arrays;
import java.util.BitSet;

/** Cached horizontal rules, using the server's inclusive squares and ordered zone overrides. */
final class GroundVisionPolicy {
    private final int left, top, width, radius, negativeExtent, positiveExtent;
    private final boolean[] occupied;
    private final Coverage build, spawn;
    private final int outer, inner, firstDistance, dimension;
    private final NBTTagCompound first;
    private final NBTTagCompound worldSettlement;
    private final boolean worldPending, flagPlanningAllowed;

    GroundVisionPolicy(NBTTagCompound snapshot, int dimension, int left, int top, int width) {
        this.left = left;
        this.top = top;
        this.width = width;
        this.dimension = dimension;
        worldSettlement = snapshot.getBoolean("worldSettlementEnabled")
                ? snapshot.getCompoundTag("worldSettlement") : null;
        worldPending = worldSettlement != null && !worldSettlement.getBoolean("placed");
        flagPlanningAllowed = SettlementModePolicy.allowsFlagPlanning(snapshot.getBoolean("worldSettlementEnabled"),
                snapshot.getBoolean("onlyWorldSettlement"), worldSettlement != null && !worldPending);
        radius = worldPending ? Math.max(0, Math.min(WorldSettlement.MAX_RADIUS, snapshot.getInteger("worldSettlementRadius")))
                : Math.max(0, Math.min(128, snapshot.getInteger("radius")));
        int side = worldPending && snapshot.hasKey("worldSettlementSizeBlocks", 3)
                ? Math.max(1, Math.min(WorldSettlement.MAX_SIDE, snapshot.getInteger("worldSettlementSizeBlocks"))) : radius * 2 + 1;
        negativeExtent = worldPending ? side / 2 : radius;
        positiveExtent = worldPending ? side - negativeExtent - 1 : radius;
        occupied = new boolean[width * width];
        // The World Settlement establishes the outer barrier. It does not compete with
        // ordinary claims or build zones, and can be much larger than their bounded scans.
        if (worldPending) {
            first = null;
            firstDistance = 0;
            build = null;
            outer = inner = 0;
            spawn = null;
            return;
        }
        NBTTagList entries = snapshot.getTagList("entries", 10);
        NBTTagCompound firstSettlement = null;
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            if (!entry.getBoolean("proposal") && firstSettlement == null) firstSettlement = entry;
            if (entry.getInteger("dimension") != dimension) continue;
            int reach = Math.max(0, entry.getInteger("radius")) + radius;
            int x1 = clamp((long) entry.getInteger("x") - reach - left, width);
            int x2 = clamp((long) entry.getInteger("x") + reach + 1 - left, width);
            int z1 = clamp((long) entry.getInteger("z") - reach - top, width);
            int z2 = clamp((long) entry.getInteger("z") + reach + 1 - top, width);
            for (int z = z1; z < z2; z++) Arrays.fill(occupied, z * width + x1, z * width + x2, true);
        }
        first = firstSettlement;
        firstDistance = snapshot.getInteger("firstSettlementDistance");
        NBTTagList zones = snapshot.getTagList("zones", 10);
        build = new Coverage(zones, "build", dimension,
                !snapshot.hasKey("defaultAllowed", 1) || snapshot.getBoolean("defaultAllowed"),
                left - radius, top - radius, width + radius * 2, false);
        outer = radius + Math.max(1, Math.min(512, snapshot.getInteger("spawnMaxDistance")));
        inner = radius + Math.max(0, Math.min(256, snapshot.getInteger("spawnMinDistance")));
        spawn = snapshot.getBoolean("requireMobZone")
                ? new Coverage(zones, "spawn", dimension, false, left - outer, top - outer,
                width + outer * 2, true) : null;
    }

    boolean allows(BlockPos flag) {
        if (!flagPlanningAllowed) return false;
        int x = flag.getX() - left, z = flag.getZ() - top;
        if (x < 0 || z < 0 || x >= width || z >= width || occupied[z * width + x]) return false;
        if (worldPending) return true;
        if (worldSettlement != null && !containsClaim(worldSettlement, dimension, flag.getX(), flag.getZ(), radius)) return false;
        if (build.count(flag.getX(), flag.getZ(), radius) != 0) return false;
        if (firstDistance > 0 && first != null && (first.getInteger("dimension") != dimension
                || new BlockPos(first.getInteger("x"), first.getInteger("y"), first.getInteger("z"))
                .distanceSq(flag) > (double) firstDistance * firstDistance)) return false;
        return spawn == null || spawn.count(flag.getX(), flag.getZ(), outer)
                - spawn.count(flag.getX(), flag.getZ(), inner - 1) > 0;
    }

    int radius() { return radius; }
    int negativeExtent() { return negativeExtent; }
    int positiveExtent() { return positiveExtent; }

    /** A placed World boundary is a membership map, independent of flag placement rules. */
    static boolean showWorldBoundary(NBTTagCompound snapshot, boolean boundaries) {
        return boundaries && SettlementModePolicy.onlyWorld(snapshot.getBoolean("worldSettlementEnabled"),
                snapshot.getBoolean("onlyWorldSettlement")) && snapshot.getCompoundTag("worldSettlement").getBoolean("placed");
    }

    static boolean insideWorldBoundary(NBTTagCompound snapshot, int dimension, int x, int z) {
        NBTTagCompound world = snapshot.getCompoundTag("worldSettlement");
        return snapshot.getBoolean("worldSettlementEnabled") && world.getBoolean("placed")
                && containsClaim(world, dimension, x, z, 0);
    }

    private static boolean containsClaim(NBTTagCompound world, int dimension, int x, int z, int claimRadius) {
        return claimRadius >= 0 && world.getInteger("dimension") == dimension
                && (long) x - claimRadius >= minX(world) && (long) x + claimRadius <= maxX(world)
                && (long) z - claimRadius >= minZ(world) && (long) z + claimRadius <= maxZ(world);
    }

    // Exact bounds preserve even block/chunk sizes; radius-only packets retain their old square.
    static long minX(NBTTagCompound area) { return exactBounds(area) ? area.getInteger("minX") : (long) area.getInteger("x") - area.getInteger("radius"); }
    static long maxX(NBTTagCompound area) { return exactBounds(area) ? area.getInteger("maxX") : (long) area.getInteger("x") + area.getInteger("radius"); }
    static long minZ(NBTTagCompound area) { return exactBounds(area) ? area.getInteger("minZ") : (long) area.getInteger("z") - area.getInteger("radius"); }
    static long maxZ(NBTTagCompound area) { return exactBounds(area) ? area.getInteger("maxZ") : (long) area.getInteger("z") + area.getInteger("radius"); }

    private static boolean exactBounds(NBTTagCompound area) {
        return area.hasKey("minX", 3) && area.hasKey("maxX", 3) && area.hasKey("minZ", 3) && area.hasKey("maxZ", 3);
    }

    private static int clamp(long value, int maximum) {
        return (int) Math.max(0, Math.min(maximum, value));
    }

    /** Prefix sums make whole-claim and spawning-ring checks constant time per terrain tile. */
    private static final class Coverage {
        private final int left, top, stride;
        private final int[] sums;

        Coverage(NBTTagList zones, String type, int dimension, boolean defaultAllowed,
                 int left, int top, int width, boolean countAllowed) {
            this.left = left;
            this.top = top;
            stride = width + 1;
            BitSet[] rows = new BitSet[width];
            for (int z = 0; z < width; z++) {
                rows[z] = new BitSet(width);
                if (defaultAllowed) rows[z].set(0, width);
            }
            for (int i = 0; i < zones.tagCount(); i++) {
                NBTTagCompound zone = zones.getCompoundTagAt(i);
                if (zone.getInteger("dimension") != dimension || !type.equals(zone.getString("type"))) continue;
                int x1 = clamp((long) zone.getInteger("minX") - left, width);
                int x2 = clamp((long) zone.getInteger("maxX") + 1 - left, width);
                int z1 = clamp((long) zone.getInteger("minZ") - top, width);
                int z2 = clamp((long) zone.getInteger("maxZ") + 1 - top, width);
                if (x1 >= x2 || z1 >= z2) continue;
                for (int z = z1; z < z2; z++) rows[z].set(x1, x2, zone.getBoolean("allowed"));
            }
            sums = new int[stride * stride];
            for (int z = 0; z < width; z++) {
                int row = 0;
                for (int x = 0; x < width; x++) {
                    if (rows[z].get(x) == countAllowed) row++;
                    sums[(z + 1) * stride + x + 1] = sums[z * stride + x + 1] + row;
                }
            }
        }

        int count(int x, int z, int radius) {
            if (radius < 0) return 0;
            int x1 = x - radius - left, z1 = z - radius - top;
            int x2 = x + radius + 1 - left, z2 = z + radius + 1 - top;
            return sums[z2 * stride + x2] - sums[z1 * stride + x2]
                    - sums[z2 * stride + x1] + sums[z1 * stride + x1];
        }
    }
}
