package com.MechGaming.playersettlements.common;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import java.util.UUID;

/** Dedicated-server-safe entry points. Client implementations live behind @SidedProxy. */
public class CommonProxy {
    public void preInit() { }
    public void init() { }
    public void acceptState(NBTTagCompound data) { }
    public void acceptPlannerAppearance(UUID player, int dimension, int selection, boolean world) { }
    public void acceptPlanningPreviews(NBTTagList previews) { }
    public boolean isWorldOnlyForRecipes() {
        return com.MechGaming.playersettlements.config.SettlementConfig.onlyWorldMode();
    }
    public void openConfig() { }
    public void openZone() { }
}
