package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.common.SettlementModePolicy;
import com.MechGaming.playersettlements.common.SettlementService;
import com.MechGaming.playersettlements.common.PlanningPreviewService;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.Proposal;
import com.MechGaming.playersettlements.network.PlannerSelection;
import net.minecraft.nbt.NBTTagCompound;

/** Disabled ordinary founding must stop before reading or changing any world data. */
public final class OnlyWorldVerification {
    private OnlyWorldVerification() { }

    public static void run() {
        boolean worldEnabled = SettlementConfig.worldSettlement;
        boolean onlyWorldEnabled = SettlementConfig.onlyWorldSettlement;
        int checks = 0;
        try {
            SettlementConfig.worldSettlement = true;
            SettlementConfig.onlyWorldSettlement = true;
            check(SettlementService.onlyWorldMode(), "Both enabled settings activate Only-World mode"); checks++;
            check(SettlementModePolicy.worldPopulationError(1, 9) != null && SettlementModePolicy.worldPopulationError(8, 9) != null,
                    "A lone player and a population below nine cannot found the World Settlement"); checks++;
            check(SettlementModePolicy.worldPopulationError(9, 9) == null && SettlementModePolicy.worldPopulationError(10, 9) == null,
                    "The minimum is inclusive and does not cap all-online participation"); checks++;
            check(SettlementModePolicy.worldPopulationError(1, 1) == null && SettlementModePolicy.worldPopulationError(1025, 9) != null,
                    "Configured solo founding and the maximum supported population are respected"); checks++;
            check(PlannerSelection.forMode(PlannerSelection.HAND, true, false) == PlannerSelection.FLAG,
                    "A pending World-only planner hand request becomes the shared flag"); checks++;
            check(PlannerSelection.forMode(PlannerSelection.FLAG, true, false) == PlannerSelection.FLAG,
                    "A pending World-only planner keeps its shared flag"); checks++;
            check(PlannerSelection.forMode(PlannerSelection.NONE, true, false) == PlannerSelection.NONE,
                    "Exiting a pending World-only planner does not equip a flag"); checks++;
            check(PlannerSelection.forMode(PlannerSelection.HAND, true, true) == PlannerSelection.NONE,
                    "A placed World-only settlement clears a stale hand selection"); checks++;
            check(PlannerSelection.forMode(PlannerSelection.FLAG, true, true) == PlannerSelection.NONE,
                    "A placed World-only settlement clears a stale flag selection"); checks++;
            check(!PlanningPreviewService.support(null, null),
                    "World-only readiness does not use explicit raised-hand support"); checks++;
            check(SettlementModePolicy.ONLY_WORLD_MESSAGE.equals(SettlementService.claimError(null, null, 32, null)),
                    "Ordinary founding, including OP-created claims, rejects before accessing a world"); checks++;
            for (boolean serverOwned : new boolean[] {false, true}) {
                Proposal proposal = new Proposal();
                proposal.owner = java.util.UUID.randomUUID();
                proposal.serverOwned = serverOwned;
                proposal.expires = Long.MAX_VALUE;
                NBTTagCompound before = proposal.write();
                check(!SettlementService.tryFinalize(null, proposal), "Saved player and server proposals cannot become ordinary claims"); checks++;
                check(proposal.write().equals(before), "Blocked saved proposals retain their existing data"); checks++;
            }
            SettlementConfig.onlyWorldSettlement = false;
            check(!SettlementService.onlyWorldMode(), "Disabling Only-World mode restores the ordinary founding policy"); checks++;
            check(PlannerSelection.forMode(PlannerSelection.HAND, false, true) == PlannerSelection.HAND,
                    "Disabling Only-World mode restores the raised hand after World placement"); checks++;
            SettlementConfig.onlyWorldSettlement = true;
            SettlementConfig.worldSettlement = false;
            check(!SettlementService.onlyWorldMode(), "Disabling World Settlement takes precedence over Only-World mode"); checks++;
            check(PlannerSelection.forMode(PlannerSelection.HAND, SettlementService.onlyWorldMode(), false) == PlannerSelection.HAND,
                    "World disabled leaves the ordinary raised hand available"); checks++;
        } finally {
            SettlementConfig.worldSettlement = worldEnabled;
            SettlementConfig.onlyWorldSettlement = onlyWorldEnabled;
        }
        System.out.println("Passed " + checks + " Only-World server policy checks.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
