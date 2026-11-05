package com.MechGaming.playersettlements.common;

/** Founding policy shared by the server and its terrain preview. Saved claims stay intact. */
public final class SettlementModePolicy {
    public static final String ONLY_WORLD_MESSAGE = "Only the World Settlement is enabled.";

    private SettlementModePolicy() { }

    public static boolean onlyWorld(boolean worldEnabled, boolean onlyWorldEnabled) {
        return worldEnabled && onlyWorldEnabled;
    }

    public static boolean allowsFlagPlanning(boolean worldEnabled, boolean onlyWorldEnabled, boolean worldPlaced) {
        return !onlyWorld(worldEnabled, onlyWorldEnabled) || !worldPlaced;
    }

    public static String worldPopulationError(int online, int minimum) {
        if (online < minimum) return "Require at least " + minimum + " online player" + (minimum == 1 ? "" : "s") + " to create the World Settlement.";
        if (online > com.MechGaming.playersettlements.data.WorldSettlement.MAX_PLAYERS)
            return "The World Settlement supports at most " + com.MechGaming.playersettlements.data.WorldSettlement.MAX_PLAYERS + " online players.";
        return null;
    }
}
