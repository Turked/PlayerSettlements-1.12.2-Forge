package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.network.PlannerSelection;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHandSide;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Renders supplied stacks without changing real equipment, even for a single render frame. */
@SideOnly(Side.CLIENT)
public final class PlannerAppearanceRenderer {
    private static final Map<UUID, Integer> REMOTE = new HashMap<>();
    private static final Map<UUID, Boolean> WORLD_FLAGS = new HashMap<>();
    private static final Field LAYERS = ReflectionHelper.findField(RenderLivingBase.class, "layerRenderers", "field_177097_h");
    private static Object world;
    private Object sentWorld;
    private UUID player;
    private int lastSelection = -1, ticks, lastSent;

    private static void ensureWorld() {
        Object current = Minecraft.getMinecraft().world;
        if (world != current) {
            REMOTE.clear();
            WORLD_FLAGS.clear();
            world = current;
        }
    }

    public static void accept(UUID player, int dimension, int selection, boolean worldFlag) {
        ensureWorld();
        Minecraft mc = Minecraft.getMinecraft();
        if (selection == PlannerSelection.NONE) { REMOTE.remove(player); WORLD_FLAGS.remove(player); }
        else if (mc.world != null && mc.world.provider.getDimension() == dimension) {
            REMOTE.put(player, selection); WORLD_FLAGS.put(player, worldFlag);
        }
    }

    private static int localSelection() {
        Minecraft mc = Minecraft.getMinecraft();
        ClientState state = ClientState.INSTANCE;
        boolean naming = mc.currentScreen instanceof SettlementScreen && ((SettlementScreen)mc.currentScreen).isProposalScreen();
        if (naming && mc.player != null && mc.player.isEntityAlive() && !mc.player.isSpectator()) return PlannerSelection.FLAG;
        return mc.player != null && mc.player.isEntityAlive() && !mc.player.isSpectator()
                && mc.currentScreen == null && state.planner
                ? state.slot == 0 ? PlannerSelection.FLAG : PlannerSelection.HAND : PlannerSelection.NONE;
    }

    private static int selection(EntityLivingBase entity) {
        ensureWorld();
        Minecraft mc = Minecraft.getMinecraft();
        if (!(entity instanceof EntityPlayer) || !entity.isEntityAlive() || ((EntityPlayer) entity).isSpectator()) {
            return PlannerSelection.NONE;
        }
        if (entity == mc.player) return localSelection();
        Integer value = REMOTE.get(entity.getUniqueID());
        return value == null ? PlannerSelection.NONE : value;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ++ticks;
        ensureWorld();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.getConnection() == null) {
            player = null;
            lastSelection = -1;
            return;
        }
        if (sentWorld != mc.world || !mc.player.getUniqueID().equals(player)) {
            sentWorld = mc.world;
            player = mc.player.getUniqueID();
            lastSelection = -1;
        }
        int selected = localSelection();
        if (selected != lastSelection || selected != PlannerSelection.NONE && ticks - lastSent >= 60) {
            PlayerSettlements.NETWORK.sendToServer(new PlannerSelection(selected));
            lastSelection = selected;
            lastSent = ticks;
        }
    }

    @SubscribeEvent public void disconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            REMOTE.clear();
            WORLD_FLAGS.clear();
            world = null;
            sentWorld = null;
            player = null;
            lastSelection = -1;
        });
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void player(RenderLivingEvent.Pre<?> event) {
        if (!(event.getRenderer() instanceof RenderPlayer) || selection(event.getEntity()) == PlannerSelection.NONE) return;
        RenderPlayer renderer = (RenderPlayer) event.getRenderer();
        wrapHeldItems(renderer);
        // RenderPlayer has already set its vanilla poses before RenderLivingEvent.Pre.
        // Reset both arms so a real bow/shield cannot leak its pose into the virtual item.
        ModelPlayer model = renderer.getMainModel();
        boolean right = event.getEntity().getPrimaryHand() == EnumHandSide.RIGHT;
        model.rightArmPose = right ? ModelBiped.ArmPose.ITEM : ModelBiped.ArmPose.EMPTY;
        model.leftArmPose = right ? ModelBiped.ArmPose.EMPTY : ModelBiped.ArmPose.ITEM;
    }

    @SuppressWarnings("unchecked")
    private static void wrapHeldItems(RenderPlayer renderer) {
        try {
            List<LayerRenderer<?>> layers = (List<LayerRenderer<?>>) LAYERS.get(renderer);
            boolean virtualLayer = false;
            for (int i = 0; i < layers.size(); i++) {
                LayerRenderer<?> layer = layers.get(i);
                if (layer instanceof LayerHeldItem) {
                    PlannerHeldItem wrapper = layer instanceof PlannerHeldItem ? (PlannerHeldItem) layer
                            : new PlannerHeldItem(renderer, (LayerHeldItem) layer);
                    wrapper.renderVirtual = !virtualLayer;
                    virtualLayer = true;
                    if (wrapper != layer) layers.set(i, wrapper);
                }
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Cannot access player held-item layer", error);
        }
    }

    private static final class PlannerHeldItem extends LayerHeldItem {
        private final LayerHeldItem original;
        private boolean renderVirtual;

        PlannerHeldItem(RenderPlayer renderer, LayerHeldItem original) {
            super(renderer);
            this.original = original;
        }

        @Override public void doRenderLayer(EntityLivingBase entity, float limbSwing, float limbSwingAmount,
                float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
            int selected = selection(entity);
            if (selected == PlannerSelection.NONE) {
                original.doRenderLayer(entity, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch, scale);
                return;
            }
            if (!renderVirtual) return;
            ItemStack virtual = selected == PlannerSelection.FLAG
                    ? entity == Minecraft.getMinecraft().player ? PlannerTools.flagStack()
                        : PlannerTools.flagStack(Boolean.TRUE.equals(WORLD_FLAGS.get(entity.getUniqueID())))
                    : new ItemStack(Items.LEATHER);
            EnumHandSide hand = entity.getPrimaryHand();
            boolean left = hand == EnumHandSide.LEFT;
            GlStateManager.pushMatrix();
            try {
                if (livingEntityRenderer.getMainModel().isChild) {
                    GlStateManager.translate(0, 0.75F, 0);
                    GlStateManager.scale(0.5F, 0.5F, 0.5F);
                }
                if (entity.isSneaking()) GlStateManager.translate(0, 0.2F, 0);
                translateToHand(hand);
                GlStateManager.rotate(-90, 1, 0, 0);
                GlStateManager.rotate(180, 0, 1, 0);
                GlStateManager.translate((left ? -1F : 1F) / 16F, 0.125F, -0.625F);
                Minecraft.getMinecraft().getItemRenderer().renderItemSide(entity, virtual,
                        left ? ItemCameraTransforms.TransformType.THIRD_PERSON_LEFT_HAND
                                : ItemCameraTransforms.TransformType.THIRD_PERSON_RIGHT_HAND, left);
            } finally {
                GlStateManager.popMatrix();
            }
        }

        @Override public boolean shouldCombineTextures() { return original.shouldCombineTextures(); }
    }
}
