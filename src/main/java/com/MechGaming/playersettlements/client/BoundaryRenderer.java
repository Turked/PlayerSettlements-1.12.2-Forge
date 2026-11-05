package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.Set;

/** Terrain-following settlement vision, independent of any minimap mod. */
@SideOnly(Side.CLIENT)
public final class BoundaryRenderer {
    private static final int MAX_GROUND_RANGE = 96;
    private static final byte GREEN = 1, RED = 2, GRAY = 3, GOLD = 4;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final ClientState state = ClientState.INSTANCE;
    private double cameraX, cameraY, cameraZ;
    private int left, top, width, cachedSlot = -1, cachedDimension, cachedRange;
    private long rebuiltAt = Long.MIN_VALUE;
    private Object cachedWorld;
    private NBTTagCompound cachedSnapshot;
    private NBTTagList cachedPreviews;
    private boolean cachedWorldBoundary;
    private double[] heights = new double[0];
    private byte[] colors = new byte[0];
    private byte[] surfaces = new byte[0];
    private short[] surfaceY = new short[0];

    @SubscribeEvent
    public void render(RenderWorldLastEvent event) {
        if (mc.world == null || mc.player == null || mc.gameSettings.hideGUI) return;
        // World-only supporters participate by standing in the zone, without a hand tool.
        boolean worldProposal = state.snapshot().getBoolean("onlyWorldSettlement") && state.worldPending()
                && PlanningPreviews.current().tagCount() > 0;
        boolean showGround = state.planner || state.boundaries || worldProposal;
        boolean highlightRequest = mc.world.getTotalWorldTime() < state.highlightUntil;
        if (!showGround && !highlightRequest) {
            cachedWorld = null;
            return;
        }
        Entity camera = mc.getRenderViewEntity();
        if (camera == null) return;
        float partial = event.getPartialTicks();
        cameraX = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partial;
        cameraY = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partial;
        cameraZ = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partial;
        int range = Math.min(MAX_GROUND_RANGE, Math.max(16, mc.gameSettings.renderDistanceChunks * 16 - 16));
        int slot = state.planner ? state.slot : 1;
        boolean worldBoundary = GroundVisionPolicy.showWorldBoundary(state.snapshot(), state.boundaries);
        if (showGround) updateGround(range, slot, worldBoundary);

        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        if (showGround) {
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            for (int z = 0; z < width; z++) for (int x = 0; x < width; x++) {
                int index = z * width + x;
                if (colors[index] == 0 && colors[index + width * width] == 0) continue;
                double distance = Math.sqrt((left + x + 0.5 - cameraX) * (left + x + 0.5 - cameraX)
                        + (top + z + 0.5 - cameraZ) * (top + z + 0.5 - cameraZ));
                float alpha = 0.33F * (float) Math.max(0, Math.min(1, (range - distance) / 12));
                if (alpha > 0) {
                    if (colors[index] != 0) ground(buffer, left + x, heights[index], top + z, colors[index], alpha);
                    int localIndex = index + width * width;
                    if (colors[localIndex] != 0) ground(buffer, left + x, heights[localIndex], top + z, colors[localIndex], alpha);
                }
            }
            Tessellator.getInstance().draw();
        }

        GL11.glLineWidth(1.5F);
        buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        Set<String> readyPlayers = new HashSet<>();
        if (showGround && slot == 1) {
            NBTTagList entries = state.entries();
            for (int i = 0; i < entries.tagCount(); i++) {
                NBTTagCompound entry = entries.getCompoundTagAt(i);
                if (!entry.getBoolean("proposal") || entry.getInteger("dimension") != mc.player.dimension) continue;
                NBTTagList supporters = entry.getTagList("supporters", 10);
                for (int j = 0; j < supporters.tagCount(); j++) {
                    NBTTagCompound person = supporters.getCompoundTagAt(j);
                    if (person.getBoolean("ready")) readyPlayers.add(person.getString("id"));
                }
            }
        }
        for (EntityPlayer player : mc.world.playerEntities) {
            if (!(readyPlayers.contains(player.getUniqueID().toString()) || player == mc.player && highlightRequest)
                    || player.getDistanceSq(mc.player) > range * range) continue;
            AxisAlignedBB bounds = player.getEntityBoundingBox().offset(
                    player.lastTickPosX + (player.posX - player.lastTickPosX) * partial - player.posX,
                    player.lastTickPosY + (player.posY - player.lastTickPosY) * partial - player.posY,
                    player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partial - player.posZ).grow(0.05);
            box(buffer, bounds.minX, bounds.minY, bounds.minZ, bounds.maxX, bounds.maxY, bounds.maxZ, 0.2F, 1, 0.35F, 0.9F);
        }
        // Blueprint diagnostics remain in the independent overlay, outside the planner's ground palette.
        NBTTagList missing = showGround && !state.planner ? state.features().getTagList("blueprintMissing", 10) : new NBTTagList();
        for (int i = 0; i < missing.tagCount() && i < 256; i++) {
            BlockPos pos = BlockPos.fromLong(missing.getCompoundTagAt(i).getLong("pos"));
            if (pos.distanceSq(mc.player.getPosition()) > range * range) continue;
            box(buffer, pos.getX() + 0.02, pos.getY() + 0.02, pos.getZ() + 0.02,
                    pos.getX() + 0.98, pos.getY() + 0.98, pos.getZ() + 0.98, 0.3F, 0.85F, 1, 0.65F);
        }
        Tessellator.getInstance().draw();
        GL11.glLineWidth(1);
        GlStateManager.enableCull();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }

    private void updateGround(int range, int slot, boolean worldBoundary) {
        long now = mc.world.getTotalWorldTime();
        int centerX = MathHelper.floor(mc.player.posX / 8) * 8;
        int centerZ = MathHelper.floor(mc.player.posZ / 8) * 8;
        NBTTagCompound snapshot = state.snapshot();
        NBTTagList previews = PlanningPreviews.current();
        boolean rebuild = cachedWorld != mc.world || cachedDimension != mc.player.dimension
                || cachedRange != range || left != centerX - range || top != centerZ - range
                || now < rebuiltAt || now - rebuiltAt >= 10;
        if (!rebuild && cachedSnapshot == snapshot && (slot != 1 || cachedPreviews == previews)
                && cachedSlot == slot && cachedWorldBoundary == worldBoundary) return;
        cachedWorld = mc.world;
        cachedSnapshot = snapshot;
        cachedPreviews = previews;
        cachedDimension = mc.player.dimension;
        cachedSlot = slot;
        cachedWorldBoundary = worldBoundary;
        cachedRange = range;
        left = centerX - range;
        top = centerZ - range;
        width = range * 2 + 1;
        int size = width * width;
        if (heights.length != size * 2) {
            heights = new double[size * 2];
            colors = new byte[size * 2];
            surfaces = new byte[size * 2];
            surfaceY = new short[size * 2];
        }
        java.util.Arrays.fill(colors, (byte) 0);
        GroundVisionPolicy placement = slot == 0 && !worldBoundary ? new GroundVisionPolicy(snapshot, mc.player.dimension, left, top, width) : null;
        byte[] settlementColors = worldBoundary ? worldBoundaryColors(snapshot) : slot == 1 ? settlementColors(previews) : null;
        int negativeExtent = placement == null ? 0 : placement.negativeExtent();
        int positiveExtent = placement == null ? 0 : placement.positiveExtent();
        BlockPos worldAnchor = placement == null ? null : reusableWorldAnchor(snapshot);
        BlockPos.MutableBlockPos ground = new BlockPos.MutableBlockPos();
        // Moving proposals refresh color masks independently of terrain sampling. Frequent
        // preview packets never trigger another full column scan through loaded chunks.
        if (rebuild) {
            rebuiltAt = now;
            java.util.Arrays.fill(surfaces, (byte) 0);
            for (int z = 0; z < width; z++) for (int x = 0; x < width; x++) {
                int index = z * width + x;
                int worldX = left + x, worldZ = top + z;
                if ((long) (worldX - centerX) * (worldX - centerX) + (long) (worldZ - centerZ) * (worldZ - centerZ) > (long) range * range) continue;
                ground.setPos(worldX, 0, worldZ);
                if (!mc.world.isBlockLoaded(ground)) continue;
                int highest = Math.min(mc.world.getHeight() - 1, mc.world.getHeight(worldX, worldZ));
                int highestSurface = findSurface(ground, highest, false);
                if (highestSurface >= 0) cacheSurface(index, ground);
                // Follow the floor below the player's eyes as well as the outdoor roof.
                int localTop = Math.min(highest, MathHelper.floor(mc.player.posY + mc.player.getEyeHeight()));
                if (highestSurface > localTop && findSurface(ground, localTop, true) >= 0) cacheSurface(index + size, ground);
            }
        }
        for (int z = 0; z < width; z++) for (int x = 0; x < width; x++) {
            int index = z * width + x;
            int worldX = left + x, worldZ = top + z;
            if ((worldBoundary || slot == 1) && settlementColors[index] == 0) continue;
            byte handColor = worldBoundary || slot == 1 ? settlementColors[index] : 0;
            for (int layer = 0; layer < 2; layer++) {
                int surfaceIndex = index + layer * size;
                if (surfaces[surfaceIndex] == 0) continue;
                boolean reuse = worldAnchor != null && worldX == worldAnchor.getX() && worldZ == worldAnchor.getZ()
                        && (surfaceY[surfaceIndex] == worldAnchor.getY() || surfaceY[surfaceIndex] + 1 == worldAnchor.getY());
                ground.setPos(worldX, reuse ? worldAnchor.getY() : surfaceY[surfaceIndex] + 1, worldZ);
                colors[surfaceIndex] = handColor != 0 ? handColor : (surfaces[surfaceIndex] == 2 || reuse)
                        && mc.world.getWorldBorder().contains(ground.add(-negativeExtent, 0, -negativeExtent))
                        && mc.world.getWorldBorder().contains(ground.add(positiveExtent, 0, positiveExtent))
                        && placement.allows(ground) ? GREEN : RED;
            }
        }
    }

    /** A founding banner can also anchor the first ordinary settlement at the same center. */
    private BlockPos reusableWorldAnchor(NBTTagCompound snapshot) {
        NBTTagCompound shared = snapshot.getCompoundTag("worldSettlement");
        if (!shared.getBoolean("placed") || shared.getInteger("dimension") != mc.player.dimension) return null;
        BlockPos anchor = new BlockPos(shared.getInteger("x"), shared.getInteger("y"), shared.getInteger("z"));
        if (anchor.getY() < 1 || anchor.getY() >= mc.world.getHeight() - 1 || !mc.world.isBlockLoaded(anchor)
                || mc.world.getBlockState(anchor).getBlock() != RegistryHandler.SETTLEMENT_FLAG) return null;
        return mc.world.getBlockState(anchor.down()).isSideSolid(mc.world, anchor.down(), EnumFacing.UP) ? anchor : null;
    }

    private int findSurface(BlockPos.MutableBlockPos ground, int highest, boolean exposed) {
        for (int y = highest; y >= 0; y--) {
            ground.setY(y);
            IBlockState surface = mc.world.getBlockState(ground);
            Block block = surface.getBlock();
            if (block.isAir(surface, mc.world, ground) || block.isLeaves(surface, mc.world, ground)) continue;
            AxisAlignedBB shape = surface.getCollisionBoundingBox(mc.world, ground);
            if (shape == Block.NULL_AABB && !surface.getMaterial().isLiquid()) continue;
            if (exposed) {
                if (surface.getMaterial().isLiquid()) continue;
                BlockPos above = ground.up();
                IBlockState cover = mc.world.getBlockState(above);
                if (cover.getCollisionBoundingBox(mc.world, above) != Block.NULL_AABB
                        && !cover.getBlock().isReplaceable(mc.world, above)) continue;
            }
            return y;
        }
        return -1;
    }

    private void cacheSurface(int index, BlockPos ground) {
        IBlockState surface = mc.world.getBlockState(ground);
        AxisAlignedBB shape = surface.getCollisionBoundingBox(mc.world, ground);
        heights[index] = ground.getY() + (shape == Block.NULL_AABB ? 1 : shape.maxY) + 0.015;
        surfaceY[index] = (short) ground.getY();
        BlockPos flag = ground.up();
        boolean supported = flag.getY() > 0 && flag.getY() < mc.world.getHeight() - 1
                && surface.isSideSolid(mc.world, ground, EnumFacing.UP)
                && mc.world.getBlockState(flag).getBlock().isReplaceable(mc.world, flag);
        surfaces[index] = supported ? (byte) 2 : (byte) 1;
    }

    private byte[] worldBoundaryColors(NBTTagCompound snapshot) {
        byte[] result = new byte[width * width];
        java.util.Arrays.fill(result, RED);
        NBTTagCompound world = snapshot.getCompoundTag("worldSettlement");
        if (world.getInteger("dimension") != mc.player.dimension) return result;
        int x1 = clamp(GroundVisionPolicy.minX(world) - left);
        int x2 = clamp(GroundVisionPolicy.maxX(world) + 1 - left);
        int z1 = clamp(GroundVisionPolicy.minZ(world) - top);
        int z2 = clamp(GroundVisionPolicy.maxZ(world) + 1 - top);
        for (int z = z1; z < z2; z++) java.util.Arrays.fill(result, z * width + x1, z * width + x2, GREEN);
        return result;
    }

    private byte[] settlementColors(NBTTagList previews) {
        byte[] result = new byte[width * width];
        NBTTagList entries = state.entries();
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            if (entry.getInteger("dimension") != mc.player.dimension) continue;
            int x1 = clamp(GroundVisionPolicy.minX(entry) - left);
            int x2 = clamp(GroundVisionPolicy.maxX(entry) + 1 - left);
            int z1 = clamp(GroundVisionPolicy.minZ(entry) - top);
            int z2 = clamp(GroundVisionPolicy.maxZ(entry) + 1 - top);
            boolean full = entry.getBoolean("full") || entry.getInteger("maxPlayers") > 0
                    && entry.getInteger("players") >= entry.getInteger("maxPlayers");
            byte color = entry.getBoolean("proposal") ? GOLD : full ? RED : GRAY;
            for (int z = z1; z < z2; z++) java.util.Arrays.fill(result, z * width + x1, z * width + x2, color);
        }
        // Holding the flag is a live proposal, visible in gold to every raised hand.
        for (int i = 0; i < previews.tagCount(); i++) {
            NBTTagCompound preview = previews.getCompoundTagAt(i);
            if (preview.getInteger("dimension") != mc.player.dimension) continue;
            int x1 = clamp(GroundVisionPolicy.minX(preview) - left);
            int x2 = clamp(GroundVisionPolicy.maxX(preview) + 1 - left);
            int z1 = clamp(GroundVisionPolicy.minZ(preview) - top);
            int z2 = clamp(GroundVisionPolicy.maxZ(preview) + 1 - top);
            for (int z = z1; z < z2; z++) java.util.Arrays.fill(result, z * width + x1, z * width + x2, GOLD);
        }
        return result;
    }

    private int clamp(long value) { return (int) Math.max(0, Math.min(width, value)); }

    private void ground(BufferBuilder buffer, int x, double y, int z, byte color, float alpha) {
        float red = color == GREEN ? 0.15F : color == GRAY ? 0.68F : 1;
        float green = color == RED ? 0.12F : color == GREEN ? 0.95F : color == GOLD ? 0.72F : 0.68F;
        float blue = color == GRAY ? 0.68F : 0.12F;
        vertex(buffer, x, y, z, red, green, blue, alpha);
        vertex(buffer, x, y, z + 1, red, green, blue, alpha);
        vertex(buffer, x + 1, y, z + 1, red, green, blue, alpha);
        vertex(buffer, x + 1, y, z, red, green, blue, alpha);
    }

    private void box(BufferBuilder b, double x1, double y1, double z1, double x2, double y2, double z2,
                     float red, float green, float blue, float alpha) {
        line(b, x1, y1, z1, x2, y1, z1, red, green, blue, alpha);
        line(b, x2, y1, z1, x2, y1, z2, red, green, blue, alpha);
        line(b, x2, y1, z2, x1, y1, z2, red, green, blue, alpha);
        line(b, x1, y1, z2, x1, y1, z1, red, green, blue, alpha);
        line(b, x1, y2, z1, x2, y2, z1, red, green, blue, alpha);
        line(b, x2, y2, z1, x2, y2, z2, red, green, blue, alpha);
        line(b, x2, y2, z2, x1, y2, z2, red, green, blue, alpha);
        line(b, x1, y2, z2, x1, y2, z1, red, green, blue, alpha);
        line(b, x1, y1, z1, x1, y2, z1, red, green, blue, alpha);
        line(b, x2, y1, z1, x2, y2, z1, red, green, blue, alpha);
        line(b, x2, y1, z2, x2, y2, z2, red, green, blue, alpha);
        line(b, x1, y1, z2, x1, y2, z2, red, green, blue, alpha);
    }

    private void line(BufferBuilder b, double x1, double y1, double z1, double x2, double y2, double z2,
                      float red, float green, float blue, float alpha) {
        vertex(b, x1, y1, z1, red, green, blue, alpha);
        vertex(b, x2, y2, z2, red, green, blue, alpha);
    }

    private void vertex(BufferBuilder b, double x, double y, double z, float red, float green, float blue, float alpha) {
        b.pos(x - cameraX, y - cameraY, z - cameraZ).color(red, green, blue, alpha).endVertex();
    }
}
