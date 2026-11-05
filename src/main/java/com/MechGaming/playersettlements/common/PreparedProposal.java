package com.MechGaming.playersettlements.common;

import net.minecraft.util.math.BlockPos;

/** A naming window remembers intent only; resources and all founding rules are rechecked on submit. */
public final class PreparedProposal {
    public static final long LIFETIME_MILLIS = 120000L;
    public final BlockPos pos;
    public final int dimension;
    public final boolean world;
    public final long expires;
    public final int sizeBlocks;

    public PreparedProposal(BlockPos pos, int dimension, boolean world, long now) {
        this(pos, dimension, world, now, 0);
    }

    public PreparedProposal(BlockPos pos, int dimension, boolean world, long now, int sizeBlocks) {
        this.pos = pos.toImmutable(); this.dimension = dimension; this.world = world;
        this.expires = now + LIFETIME_MILLIS;
        this.sizeBlocks = sizeBlocks;
    }

    public boolean matchesSize(int currentSize) { return sizeBlocks == 0 || sizeBlocks == currentSize; }

    public String contextError(BlockPos submitted, int currentDimension, boolean worldPending, long now) {
        if (now >= expires) return "Proposal naming timed out; propose this area again.";
        if (dimension != currentDimension) return "Your dimension changed; propose this area again.";
        if (!pos.equals(submitted)) return "The proposed settlement center changed; propose it again.";
        if (world != worldPending) return "The World Settlement changed; propose this area again.";
        return null;
    }
}
