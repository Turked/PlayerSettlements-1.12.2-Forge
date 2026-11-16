package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.common.StarterFlagAllowance;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.WorldSettlement;
import com.MechGaming.playersettlements.data.WorldSettlementVote;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.UUID;

/** Shared flag budget, independent player credits, and saved-world migration checks. */
public final class SharedWorldFlagVerification {
    private static int checks;
    private SharedWorldFlagVerification() { }

    public static void run() throws Exception {
        SettlementData shared = new SettlementData();
        NBTTagCompound alice = new NBTTagCompound(), bob = new NBTTagCompound();
        check(shared.remainingWorldFlags(1) == 1, "A new server shares one World Settlement flag");
        check(StarterFlagAllowance.remaining(alice) == 1 && StarterFlagAllowance.remaining(bob) == 1,
                "Every player also has their independent regular settlement flag");
        NBTTagCompound aliceBefore = alice.copy(), bobBefore = bob.copy();
        int aliceView = shared.remainingWorldFlags(1), bobView = shared.remainingWorldFlags(1);
        check(aliceView == bobView && aliceView == 1, "Different players read the same server-wide World flag pool");
        check(shared.consumeWorldFlag(1), "One player can spend the shared World flag");
        check(shared.remainingWorldFlags(1) == 0 && shared.worldFlagsUsed == 1,
                "The shared debit is visible to all players and is not repeated per player");
        check(alice.equals(aliceBefore) && bob.equals(bobBefore)
                && StarterFlagAllowance.remaining(alice) == 1 && StarterFlagAllowance.remaining(bob) == 1,
                "World placement leaves both founder and other players' regular flags untouched");
        check(!shared.consumeWorldFlag(1) && shared.worldFlagsUsed == 1,
                "A second debit from an empty shared pool fails without changing spent flags");
        check(StarterFlagAllowance.consume(alice, 1) == 1 && StarterFlagAllowance.remaining(bob) == 1,
                "The World founder can subsequently spend their regular flag without touching another player's flag");

        SettlementData withoutPersonalFlag = new SettlementData();
        check(StarterFlagAllowance.remaining(alice) == 0 && withoutPersonalFlag.consumeWorldFlag(1),
                "A player with no regular flag can still use the independent World flag pool");
        check(StarterFlagAllowance.remaining(alice) == 0,
                "World flag spending neither consumes nor restores personal flag credit");

        SettlementData loaded = reload(shared);
        check(loaded.worldFlagsUsed == 1 && loaded.remainingWorldFlags(1) == 0,
                "The shared debit survives compressed world saves even if the boundary is absent");
        check(loaded.remainingWorldFlags(3) == 2 && loaded.consumeWorldFlag(3)
                && loaded.remainingWorldFlags(3) == 1 && loaded.remainingWorldFlags(1) == 0,
                "Changing the configured shared allowance preserves already spent flags");
        loaded = reload(loaded);
        check(loaded.worldFlagsUsed == 2 && loaded.remainingWorldFlags(3) == 1,
                "A customized shared allowance uses the persisted server debit");

        WorldSettlement boundary = new WorldSettlement();
        boundary.radius = 32; boundary.flag = new BlockPos(20, 70, -40);
        NBTTagCompound legacy = new NBTTagCompound(); legacy.setTag("worldSettlement", boundary.write());
        loaded.readFromNBT(legacy);
        check(loaded.worldSettlement != null && loaded.worldFlagsUsed == 1 && loaded.remainingWorldFlags(1) == 0,
                "A legacy World Settlement counts its existing World flag as spent");
        loaded = reload(loaded);
        check(loaded.worldSettlement.flag.equals(boundary.flag) && loaded.worldFlagsUsed == 1
                && !loaded.consumeWorldFlag(1), "Migrated worlds cannot refresh the shared pool by restarting");
        legacy.setInteger("worldFlagsUsed", 3); loaded.readFromNBT(legacy);
        check(loaded.worldFlagsUsed == 3 && loaded.remainingWorldFlags(4) == 1,
                "An explicit saved shared debit takes precedence over legacy inference");
        loaded.clearWorldSettlement();
        loaded.clearWorldSettlement();
        loaded = reload(loaded);
        check(loaded.worldSettlement == null && loaded.worldFlagsUsed == 2 && loaded.remainingWorldFlags(4) == 2,
                "Disbanding survives restart and refunds exactly one flag even if retried");
        loaded.readFromNBT(legacy);
        loaded.worldFlagsUsed = 1;
        loaded.clearWorldSettlement();
        check(loaded.consumeWorldFlag(1), "Disbanding with the default allowance lets players found a new World Settlement");

        long opened = 1000L;
        WorldSettlementVote vote = new WorldSettlementVote(9, opened);
        UUID noVoter = UUID.randomUUID();
        vote.cast(noVoter, false);
        vote.cast(noVoter, true);
        check(vote.hasVoted(noVoter) && vote.noVotes() == 1 && vote.yesVotes() == 0,
                "A player's first ballot is counted once and cannot be recast");
        for (int i = 0; i < 7; i++) vote.cast(UUID.randomUUID(), true);
        check(!vote.passesWithOneMoreYes(), "Eight Yes votes fall short of the nine-player minimum");
        vote.cast(UUID.randomUUID(), true);
        check(vote.passesWithOneMoreYes(), "The ninth Yes vote passes even with a No ballot");
        check(!vote.expired(opened + WorldSettlementVote.DURATION_MILLIS - 1)
                && vote.expired(opened + WorldSettlementVote.DURATION_MILLIS), "A vote closes at the deadline");
        loaded.worldSettlement = boundary;
        loaded.worldSettlement.disbandVote = vote;
        check(reload(loaded).worldSettlement.disbandVote == null, "A restart closes ballots without removing the settlement");

        loaded.readFromNBT(new NBTTagCompound());
        check(loaded.worldSettlement == null && loaded.worldFlagsUsed == 0 && loaded.remainingWorldFlags(1) == 1,
                "A legacy world without a boundary starts with the shared flag and resets reused loader state");
        check(!loaded.consumeWorldFlag(0) && loaded.worldFlagsUsed == 0,
                "A disabled shared allowance rejects consumption without mutating the counter");
        NBTTagCompound malformed = new NBTTagCompound(); malformed.setInteger("worldFlagsUsed", -10); loaded.readFromNBT(malformed);
        check(loaded.worldFlagsUsed == 0 && loaded.remainingWorldFlags(1) == 1,
                "Negative saved debits cannot manufacture extra shared flags");
        loaded.worldFlagsUsed = Integer.MAX_VALUE;
        check(loaded.remainingWorldFlags(Integer.MIN_VALUE) == 0 && !loaded.consumeWorldFlag(Integer.MAX_VALUE)
                && loaded.worldFlagsUsed == Integer.MAX_VALUE, "Extreme exhausted budgets cannot overflow or be spent again");
        System.out.println("Passed " + checks + " shared World flag allowance checks.");
    }

    private static SettlementData reload(SettlementData data) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CompressedStreamTools.writeCompressed(data.writeToNBT(new NBTTagCompound()), bytes);
        SettlementData restored = new SettlementData();
        restored.readFromNBT(CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes.toByteArray())));
        return restored;
    }

    private static void check(boolean condition, String message) {
        checks++; if (!condition) throw new AssertionError(message);
    }
}
