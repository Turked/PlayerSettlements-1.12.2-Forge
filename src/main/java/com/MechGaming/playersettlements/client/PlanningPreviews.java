package com.MechGaming.playersettlements.client;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Stable replace-only view for terrain caching and raised-hand targeting. */
@SideOnly(Side.CLIENT)
public final class PlanningPreviews {
    private static NBTTagList previews = new NBTTagList();
    private static Object world;
    private PlanningPreviews() { }
    public static NBTTagList current() {
        Object currentWorld = Minecraft.getMinecraft().world;
        if (world != currentWorld) { previews = new NBTTagList(); world = currentWorld; }
        return previews;
    }
    public static void accept(NBTTagList incoming) {
        current();
        if (!previews.equals(incoming)) previews = incoming.copy();
    }
    public static NBTTagCompound own() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null) {
            NBTTagList list = current();
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = list.getCompoundTagAt(i);
                if (mc.player.getUniqueID().toString().equals(entry.getString("owner"))) return entry;
            }
        }
        return new NBTTagCompound();
    }

    static String bedsLabel(NBTTagCompound entry) {
        int beds = entry.getInteger("beds");
        return "Beds in zone " + (beds < 0 ? "-" : Integer.toString(beds)) + "/" + entry.getInteger("requiredBeds");
    }

    public static NBTTagCompound at(BlockPos pos) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return new NBTTagCompound();
        NBTTagList list = current();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (entry.getInteger("dimension") == mc.player.dimension
                    && Math.abs((long)pos.getX() - entry.getInteger("x")) <= entry.getInteger("radius")
                    && Math.abs((long)pos.getZ() - entry.getInteger("z")) <= entry.getInteger("radius")) return entry;
        }
        return new NBTTagCompound();
    }
}
