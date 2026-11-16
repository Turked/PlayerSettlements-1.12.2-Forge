package com.MechGaming.playersettlements.data;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** One ballot per player, with the founding minimum fixed when the vote opens. */
public final class WorldSettlementVote {
    public static final long DURATION_MILLIS = 5 * 60 * 1000L;
    public final UUID id = UUID.randomUUID();
    public final int requiredYes;
    private final long endsAt;
    private final Set<UUID> voters = new HashSet<>();
    private int yesVotes;

    public WorldSettlementVote(int requiredYes, long now) {
        this.requiredYes = requiredYes;
        endsAt = now + DURATION_MILLIS;
    }

    public boolean expired(long now) { return now >= endsAt; }
    public boolean hasVoted(UUID player) { return voters.contains(player); }
    public int yesVotes() { return yesVotes; }
    public int noVotes() { return voters.size() - yesVotes; }
    public boolean passesWithOneMoreYes() { return yesVotes + 1 >= requiredYes; }

    public void cast(UUID player, boolean yes) {
        if (voters.add(player) && yes) yesVotes++;
    }
}
