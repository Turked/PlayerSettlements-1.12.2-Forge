package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Presentation stacks only; planner tools do not replace inventory equipment. */
@SideOnly(Side.CLIENT)
public final class PlannerTools {
    private PlannerTools() { }
    public static ItemStack flagStack() {
        Object screen = Minecraft.getMinecraft().currentScreen;
        boolean world = screen instanceof SettlementScreen && ((SettlementScreen)screen).isProposalScreen()
                ? ((SettlementScreen)screen).isWorldProposal() : ClientState.INSTANCE.worldPending();
        return flagStack(world);
    }
    public static ItemStack flagStack(boolean world) {
        return world ? com.MechGaming.playersettlements.item.FlagItem.worldStack(RegistryHandler.FLAG_ITEM)
                : new ItemStack(RegistryHandler.FLAG_ITEM);
    }
}
