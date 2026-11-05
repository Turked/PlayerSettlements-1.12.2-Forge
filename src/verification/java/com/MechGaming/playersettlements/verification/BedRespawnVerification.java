package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.common.BedRespawnPolicy;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.Proposal;
import com.MechGaming.playersettlements.data.Settlement;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.util.math.BlockPos;

/** Bed permission follows placed claims, dimensions and the active world mode. */
public final class BedRespawnVerification {
    private static int checks;
    private BedRespawnVerification() { }

    public static void run() {
        checks = 0;
        check(SettlementConfig.respawnOnlyInSettlements, "Bed respawn restriction defaults on");
        SettlementData data = new SettlementData();
        BlockPos bed = new BlockPos(100, 64, 200);
        check(!BedRespawnPolicy.allows(data, true, 0, bed), "No World Settlement means no bed respawn yet");
        check(!BedRespawnPolicy.allows(data, false, 0, bed), "Unclaimed ground cannot set bed respawn in ordinary mode");
        data.proposals.add(new Proposal());
        check(!BedRespawnPolicy.allows(data, false, 0, BlockPos.ORIGIN), "A proposal cannot grant bed respawn permission");
        WorldSettlement world = new WorldSettlement();
        world.dimension = 0; world.flag = bed; world.radius = 20; data.worldSettlement = world;
        check(BedRespawnPolicy.allows(data, true, 0, bed), "A bed inside the placed world boundary is permitted");
        check(BedRespawnPolicy.allows(data, true, 0, bed.add(20, 100, -20)), "World edges are inclusive and claims cover every height");
        check(!BedRespawnPolicy.allows(data, true, 0, bed.add(21, 0, 0)), "A bed beyond the World boundary is rejected");
        check(!BedRespawnPolicy.allows(data, true, -1, bed), "The World Settlement never grants beds in another dimension");
        check(!BedRespawnPolicy.allows(data, false, 0, bed), "Disabling World Settlement excludes its saved boundary");
        Settlement settlement = new Settlement(); settlement.dimension = -1; settlement.flag = bed; settlement.radius = 5;
        data.settlements.add(settlement);
        check(BedRespawnPolicy.allows(data, false, -1, bed.add(-5, 0, 5)), "Ordinary mode permits beds in established settlements");
        check(!BedRespawnPolicy.allows(data, false, -1, bed.add(-6, 0, 5)), "Ordinary claim edges reject outside beds");
        check(!BedRespawnPolicy.allows(data, false, 0, bed), "Ordinary bed permission is dimension specific");
        check(!BedRespawnPolicy.allows(data, true, -1, bed), "Hybrid mode still uses the World boundary");
        check(!BedRespawnPolicy.allows(data, true, 0, null), "A missing bed is not a permitted spawn location");
        check(BedRespawnPolicy.failureMessage(true).equals("Spawnpoint failed to set, bed outside of World Settlement"), "World rejection explains the required boundary");
        check(BedRespawnPolicy.failureMessage(false).equals("Spawnpoint failed to set, bed outside of Settlement"), "Ordinary rejection names Settlement");
        System.out.println("Passed " + checks + " bed respawn policy checks.");
    }

    private static void check(boolean condition, String message) {
        checks++; if (!condition) throw new AssertionError(message);
    }
}
