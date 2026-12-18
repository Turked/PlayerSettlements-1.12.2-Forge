package com.MechGaming.playersettlements.data;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

/** An allowance, a portable timer, and its current flag location. */
public final class OutpostRecord {
    private static final long DAY_MS = 86_400_000L;
    private long day = -1;
    private int placements;
    private long expiresAt;
    private long pausedMillis;
    private long durationMillis;
    private long token;
    public int dimension;
    public BlockPos flag = BlockPos.ORIGIN;
    public boolean selected;

    public boolean canPlace(long now, int allowance) {
        long today = Math.floorDiv(now, DAY_MS);
        return allowance > 0 && !active(now) && (pausedMillis > 0 && token == 0
                || today > day || placements < allowance);
    }

    public void place(long now, long lifetimeMs, int dim, BlockPos position) {
        long remaining = token == 0 ? pausedMillis : 0;
        if (remaining == 0) {
            long today = Math.floorDiv(now, DAY_MS);
            if (today > day) { day = today; placements = 0; }
            placements++;
            durationMillis = lifetimeMs;
            remaining = lifetimeMs;
        }
        expiresAt = now + remaining;
        pausedMillis = 0;
        token = expiresAt;
        dimension = dim;
        flag = position.toImmutable();
        selected = true;
    }

    public long token() { return token; }
    public long durationMillis() { return durationMillis; }
    public long remainingMillis(long now) {
        return expiresAt == 0 ? pausedMillis : Math.max(0, expiresAt - now);
    }
    public boolean active(long now) { return token != 0 && remainingMillis(now) > 0; }

    public boolean placedAt(int dim, BlockPos pos) {
        return token != 0 && dimension == dim && flag.equals(pos);
    }

    public boolean matches(int dim, BlockPos pos, long expectedToken) {
        return placedAt(dim, pos) && expectedToken == token;
    }

    public boolean pause(long now) {
        if (token == 0 || expiresAt == 0) return false;
        pausedMillis = remainingMillis(now);
        expiresAt = 0;
        return true;
    }

    public boolean resume(long now) {
        if (token == 0 || expiresAt != 0 || pausedMillis == 0) return false;
        expiresAt = now + pausedMillis;
        pausedMillis = 0;
        return true;
    }

    public void remove(long now) {
        pausedMillis = remainingMillis(now);
        expiresAt = 0;
        token = 0;
        selected = false;
    }

    public void refreshAllowance() {
        day = -1;
        placements = 0;
    }

    public NBTTagCompound write() {
        NBTTagCompound n = new NBTTagCompound();
        n.setLong("day", day);
        n.setInteger("placements", placements);
        n.setLong("expiresAt", expiresAt);
        n.setLong("pausedMillis", pausedMillis);
        n.setLong("durationMillis", durationMillis);
        n.setLong("token", token);
        n.setInteger("dimension", dimension);
        n.setLong("flag", flag.toLong());
        n.setBoolean("selected", selected);
        return n;
    }

    public static OutpostRecord read(NBTTagCompound n) {
        OutpostRecord record = new OutpostRecord();
        record.day = n.hasKey("day") ? n.getLong("day") : -1;
        record.placements = Math.max(0, n.getInteger("placements"));
        record.expiresAt = n.getLong("expiresAt");
        record.pausedMillis = Math.max(0, n.getLong("pausedMillis"));
        record.durationMillis = n.hasKey("durationMillis") ? Math.max(0, n.getLong("durationMillis"))
                : Math.max(0, record.expiresAt - System.currentTimeMillis());
        record.token = n.hasKey("token") ? n.getLong("token") : record.expiresAt;
        record.dimension = n.getInteger("dimension");
        record.flag = BlockPos.fromLong(n.getLong("flag"));
        record.selected = n.getBoolean("selected");
        return record;
    }
}
