package com.MechGaming.playersettlements.registry;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;

public final class ModCreativeTabs {
    public static final CreativeTabs PLAYER_SETTLEMENTS = new CreativeTabs("playersettlements") {
        @Override public ItemStack getTabIconItem() { return new ItemStack(RegistryHandler.FLAG_ITEM); }
    };
    private ModCreativeTabs() { }
}
