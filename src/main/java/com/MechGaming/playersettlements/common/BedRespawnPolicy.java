package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.data.Settlement;
import com.MechGaming.playersettlements.data.SettlementData;
import net.minecraft.util.math.BlockPos;

/** Geometry-only bed policy; proposals never grant a respawn point. */
public final class BedRespawnPolicy {
    private BedRespawnPolicy() { }

    public static boolean allows(SettlementData data, boolean worldEnabled, int dimension, BlockPos bed) {
        if (bed == null) return false;
        if (worldEnabled) return data.worldSettlement != null && data.worldSettlement.contains(dimension, bed);
        for (Settlement settlement : data.settlements) if (settlement.contains(dimension, bed)) return true;
        return false;
    }

    public static String failureMessage(boolean worldEnabled) {
        return "Spawnpoint failed to set, bed outside of " + (worldEnabled ? "World Settlement" : "Settlement");
    }
}
