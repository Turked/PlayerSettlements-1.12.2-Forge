package com.MechGaming.playersettlements.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Stable replace-only view for terrain caching and raised-hand targeting. */
@SideOnly(Side.CLIENT)
public final class PlanningPreviews {
    static final int RESPAWN_ICON_SPACE = 13;
    private static final ResourceLocation WAYSTONE_ITEM = new ResourceLocation("waystones", "waystone");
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

    static boolean showsRespawnRequirement(NBTTagCompound entry) {
        return entry.hasKey("requiredBeds", 3) || entry.getInteger("waystones") > 0;
    }

    static boolean respawnRequirementMet(NBTTagCompound entry) {
        return entry.getInteger("waystones") > 0 || entry.getInteger("beds") >= entry.getInteger("requiredBeds");
    }

    static String respawnRequirementLabel(NBTTagCompound entry) {
        int waystones = entry.getInteger("waystones");
        if (waystones > 0) return "Waystones in zone " + waystones + "/1";
        int beds = entry.getInteger("beds");
        return "Beds in zone " + (beds < 0 ? "-" : Integer.toString(beds)) + "/" + entry.getInteger("requiredBeds");
    }

    static void drawRespawnIcon(Minecraft mc, NBTTagCompound entry, float x, int y) {
        Item item = entry.getInteger("waystones") > 0 ? ForgeRegistries.ITEMS.getValue(WAYSTONE_ITEM) : Items.BED;
        if (item == null || item == Items.AIR) return;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y - 1, 0);
        GlStateManager.scale(0.625F, 0.625F, 1);
        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableDepth();
        mc.getRenderItem().renderItemIntoGUI(new ItemStack(item), 0, 0);
        GlStateManager.disableDepth();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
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
