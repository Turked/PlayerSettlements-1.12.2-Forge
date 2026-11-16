package com.MechGaming.playersettlements.data;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

/** A shared founding boundary, separate from player settlements and their memberships. */
public final class WorldSettlement {
    public static final int MAX_PLAYERS = 1024, MAX_RADIUS = 4112, MAX_SIDE = MAX_RADIUS * 2 + 1;
    public String name = "World Settlement";
    public int dimension, radius, players = 1;
    /** Zero preserves radius-only records; explicit sides also support even block widths. */
    public int sizeBlocks;
    public BlockPos flag = BlockPos.ORIGIN;
    public long created;
    /** Ballots are valid only during the current server session. */
    public WorldSettlementVote disbandVote;

    /** Scale square area by the configured count of regular settlement areas. */
    public static int radiusForSize(int normalRadius, int settlementAreas) {
        int boundedRadius = Math.max(1, Math.min(128, normalRadius));
        int size = Math.max(1, Math.min(1024, settlementAreas));
        return (int) Math.ceil(((boundedRadius * 2D + 1D) * Math.sqrt(size) - 1D) / 2D);
    }

    public static String normalizeSizeUnit(String unit) {
        String normalized = unit == null ? "" : unit.trim().toLowerCase(java.util.Locale.ROOT);
        if (!"settlements".equals(normalized) && !"blocks".equals(normalized) && !"chunks".equals(normalized))
            throw new IllegalArgumentException("World Settlement size unit must be settlements, blocks or chunks.");
        return normalized;
    }

    public static int maxSizeForUnit(String unit) {
        switch (normalizeSizeUnit(unit)) {
            case "blocks": return MAX_SIDE;
            case "chunks": return MAX_SIDE / 16;
            default: return 1024;
        }
    }

    /** PlayerSettlements measure square area; blocks and chunks measure the exact square side. */
    public static int sizeFor(int normalRadius, int value, String unit) {
        String normalized = normalizeSizeUnit(unit);
        if (value < 1 || value > maxSizeForUnit(normalized)) throw new IllegalArgumentException("World Settlement size is outside its unit's allowed range.");
        if ("blocks".equals(normalized)) return value;
        if ("chunks".equals(normalized)) return value * 16;
        return radiusForSize(normalRadius, value) * 2 + 1;
    }

    public void setSizeBlocks(int side) {
        if (side < 1 || side > MAX_SIDE) throw new IllegalArgumentException("Invalid World Settlement side length.");
        sizeBlocks = side; radius = side / 2;
    }

    public static WorldSettlement forSize(int dimension, BlockPos center, int side) {
        WorldSettlement boundary = new WorldSettlement();
        boundary.dimension = dimension; boundary.flag = center.toImmutable(); boundary.setSizeBlocks(side);
        return boundary;
    }

    public int sideLength() { return sizeBlocks > 0 ? sizeBlocks : radius * 2 + 1; }
    public int minX() { return flag.getX() - sideLength() / 2; }
    public int minZ() { return flag.getZ() - sideLength() / 2; }
    public int maxX() { return flag.getX() + (sideLength() - 1) / 2; }
    public int maxZ() { return flag.getZ() + (sideLength() - 1) / 2; }

    /** Shared client/server point test; older snapshots may only contain a radius. */
    public static boolean containsSnapshot(NBTTagCompound snapshot, int dimension, BlockPos position) {
        if (snapshot == null || position == null || !snapshot.hasKey("dimension", 3)
                || snapshot.getInteger("dimension") != dimension) return false;
        if (snapshot.hasKey("minX", 3) && snapshot.hasKey("maxX", 3)
                && snapshot.hasKey("minZ", 3) && snapshot.hasKey("maxZ", 3)) {
            long width = (long) snapshot.getInteger("maxX") - snapshot.getInteger("minX") + 1;
            long depth = (long) snapshot.getInteger("maxZ") - snapshot.getInteger("minZ") + 1;
            return width >= 1 && width <= MAX_SIDE && depth == width
                    && position.getX() >= snapshot.getInteger("minX") && position.getX() <= snapshot.getInteger("maxX")
                    && position.getZ() >= snapshot.getInteger("minZ") && position.getZ() <= snapshot.getInteger("maxZ");
        }
        try { return read(snapshot).contains(dimension, position); }
        catch (IllegalArgumentException ex) { return false; }
    }

    public boolean contains(int dim, BlockPos pos) { return containsClaim(dim, pos, 0); }

    public boolean containsClaim(int dim, BlockPos center, int claimRadius) {
        int side = sideLength();
        return side >= 1 && side <= MAX_SIDE && claimRadius >= 0 && dimension == dim
                && (long) center.getX() - claimRadius >= (long) flag.getX() - side / 2
                && (long) center.getX() + claimRadius <= (long) flag.getX() + (side - 1) / 2
                && (long) center.getZ() - claimRadius >= (long) flag.getZ() - side / 2
                && (long) center.getZ() + claimRadius <= (long) flag.getZ() + (side - 1) / 2;
    }

    /** Long arithmetic keeps malformed or distant coordinates from wrapping at claim edges. */
    public static boolean containsClaim(int worldDimension, BlockPos worldCenter, int worldRadius,
            int claimDimension, BlockPos claimCenter, int claimRadius) {
        return claimRadius >= 0 && worldRadius >= claimRadius && worldDimension == claimDimension
                && Math.abs((long) claimCenter.getX() - worldCenter.getX()) + claimRadius <= worldRadius
                && Math.abs((long) claimCenter.getZ() - worldCenter.getZ()) + claimRadius <= worldRadius;
    }

    public NBTTagCompound write() {
        NBTTagCompound n = new NBTTagCompound();
        n.setString("name", name); n.setInteger("dimension", dimension); n.setLong("flag", flag.toLong());
        n.setInteger("radius", sideLength() / 2); n.setInteger("sizeBlocks", sideLength()); n.setInteger("players", players); n.setLong("created", created);
        return n;
    }

    public static WorldSettlement read(NBTTagCompound n) {
        boolean exact = n.hasKey("sizeBlocks", 3);
        if (!n.hasKey("flag", 4) || (exact ? n.getInteger("sizeBlocks") < 1 || n.getInteger("sizeBlocks") > MAX_SIDE
                || n.hasKey("radius", 3) && n.getInteger("radius") != n.getInteger("sizeBlocks") / 2
                : !n.hasKey("radius", 3) || n.getInteger("radius") < 1 || n.getInteger("radius") > MAX_RADIUS))
            throw new IllegalArgumentException("Invalid World Settlement geometry");
        WorldSettlement s = new WorldSettlement();
        s.name = n.getString("name"); if (s.name.isEmpty()) s.name = "World Settlement";
        s.dimension = n.getInteger("dimension"); s.flag = BlockPos.fromLong(n.getLong("flag"));
        if (exact) s.setSizeBlocks(n.getInteger("sizeBlocks")); else s.radius = n.getInteger("radius");
        s.players = Math.max(1, Math.min(MAX_PLAYERS, n.getInteger("players")));
        s.created = n.getLong("created"); return s;
    }

    public NBTTagCompound snapshot() {
        NBTTagCompound n = write(); n.setBoolean("placed", true); n.setInteger("playerCount", players);
        n.setInteger("x", flag.getX()); n.setInteger("y", flag.getY()); n.setInteger("z", flag.getZ());
        n.setInteger("minX", minX()); n.setInteger("maxX", maxX()); n.setInteger("minZ", minZ()); n.setInteger("maxZ", maxZ());
        return n;
    }
}
