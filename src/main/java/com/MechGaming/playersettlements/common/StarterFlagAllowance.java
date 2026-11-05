package com.MechGaming.playersettlements.common;

import net.minecraft.nbt.NBTTagCompound;

/** One free planner flag, stored in Forge's player-persisted data across deaths and logins. */
public final class StarterFlagAllowance {
    // Retain the serialized key so existing worlds and player credits survive the mod rename.
    private static final String USED = "settlementsStarterFlagUsed";
    private StarterFlagAllowance() { }

    public static int remaining(NBTTagCompound persisted) { return persisted.getBoolean(USED) ? 0 : 1; }

    public static int consume(NBTTagCompound persisted, int requested) {
        if (requested <= 0 || remaining(persisted) == 0) return 0;
        persisted.setBoolean(USED, true);
        return 1;
    }
}
