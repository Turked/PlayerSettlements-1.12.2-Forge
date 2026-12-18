package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderSpecificHandEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

@SideOnly(Side.CLIENT)
public final class ClientEvents {
    @SubscribeEvent
    public void filterCreativeFlags(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (!state.snapshot().getBoolean("onlyWorldSettlement")
                || !(event.getGui() instanceof net.minecraft.client.gui.inventory.GuiContainerCreative)) return;
        net.minecraft.client.gui.inventory.GuiContainerCreative gui =
                (net.minecraft.client.gui.inventory.GuiContainerCreative) event.getGui();
        net.minecraft.client.gui.inventory.GuiContainerCreative.ContainerCreative inventory =
                (net.minecraft.client.gui.inventory.GuiContainerCreative.ContainerCreative) gui.inventorySlots;
        if (inventory.itemList.removeIf(stack -> stack.getItem() == RegistryHandler.FLAG_ITEM
                && !com.MechGaming.playersettlements.item.FlagItem.isWorldVariant(stack))) inventory.scrollTo(0);
    }

    public static final KeyBinding PLANNER = new KeyBinding("key.playersettlements.planner", Keyboard.KEY_K, "key.categories.playersettlements");
    public static final KeyBinding BOUNDARIES = new KeyBinding("key.playersettlements.boundaries", Keyboard.KEY_J, "key.categories.playersettlements");
    public static final KeyBinding WORLD_MENU = new KeyBinding("key.playersettlements.world_menu", KeyConflictContext.IN_GAME,
            KeyModifier.SHIFT, Keyboard.KEY_K, "key.categories.playersettlements");
    private final Minecraft mc = Minecraft.getMinecraft();
    private final ClientState state = ClientState.INSTANCE;
    private int ticks;
    private int suppressedDrop = Integer.MIN_VALUE;
    private Boolean heldTooltips;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void key(InputEvent.KeyInputEvent event) {
        if (mc.player == null) return;
        int code = Keyboard.getEventKey() == 0 ? Keyboard.getEventCharacter() + 256 : Keyboard.getEventKey();
        if (!Keyboard.getEventKeyState()) {
            if (code == suppressedDrop) suppressedDrop = Integer.MIN_VALUE;
            return;
        }
        if (code == suppressedDrop) { clear(mc.gameSettings.keyBindDrop); return; }
        if (Keyboard.isRepeatEvent()) return;
        if (mc.currentScreen != null) return;
        if (mc.gameSettings.keyBindUseItem.isActiveAndMatches(code) && openLookedAtWorldFlag()) {
            clear(mc.gameSettings.keyBindUseItem);
            return;
        }
        if (BOUNDARIES.isActiveAndMatches(code)) {
            state.boundaries = !state.boundaries;
            if (state.boundaries) state.send("sync", "");
            mc.player.sendStatusMessage(new TextComponentString("Settlement boundaries: " + (state.boundaries ? "shown" : "hidden")), true);
        }
        boolean worldMenu = WORLD_MENU.isActiveAndMatches(code) || code == PLANNER.getKeyCode()
                && (mc.gameSettings.keyBindSneak.isKeyDown() || net.minecraft.client.gui.GuiScreen.isCtrlKeyDown());
        if (worldMenu && state.snapshot().getBoolean("worldSettlementEnabled")) {
            openWorld();
            return;
        }
        if (PLANNER.isActiveAndMatches(code) || worldMenu) {
            NBTTagCompound shared = state.snapshot().getCompoundTag("worldSettlement");
            boolean onlyWorld = state.snapshot().getBoolean("onlyWorldSettlement");
            if (state.snapshot().getBoolean("worldSettlementEnabled") && shared.getBoolean("placed")) {
                if (!state.insideWorld()) WorldSettlementGuide.start(shared);
                if (onlyWorld) {
                    state.planner = false;
                    if (state.insideWorld()) openWorld();
                    return;
                }
            }
            NBTTagCompound here = onlyWorld ? new NBTTagCompound() : state.entryAt(mc.player.getPosition());
            if (!here.hasNoTags() && !here.getBoolean("proposal")) {
                state.planner = false;
                state.activeSettlementId = here.getString("id");
                if (here.getBoolean("owned")) state.activeOwnedId = here.getString("id");
                state.send("sync", "");
                mc.displayGuiScreen(SettlementScreen.home(null, here));
            } else if (state.planner) {
                state.planner = false;
            } else {
                equipPlanner(0);
                suppressPlannerActions();
            }
            return;
        }
        if (!state.planner) return;
        if (code == mc.gameSettings.keyBindDrop.getKeyCode()) {
            clear(mc.gameSettings.keyBindDrop);
            suppressedDrop = code;
            state.planner = false;
        } else if (code == Keyboard.KEY_ESCAPE || code == mc.gameSettings.keyBindInventory.getKeyCode()
                || code == mc.gameSettings.keyBindChat.getKeyCode() || code == mc.gameSettings.keyBindCommand.getKeyCode()) {
            state.planner = false;
        } else {
            for (int i = 0; i < mc.gameSettings.keyBindsHotbar.length; i++) {
                KeyBinding binding = mc.gameSettings.keyBindsHotbar[i];
                if (binding.isActiveAndMatches(code)) {
                    if (i < 2) {
                        state.slot = state.plannerSlot(i);
                        clear(binding);
                    } else state.planner = false;
                }
            }
        }
        if (state.planner && code == mc.gameSettings.keyBindSwapHands.getKeyCode()) {
            // Inventory actions release the planner and retain their normal vanilla behavior.
            state.planner = false;
        }
        if (state.planner) suppressPlannerActions();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void mouse(MouseEvent event) {
        if (mc.player == null || mc.currentScreen != null) return;
        if (event.isButtonstate() && mc.gameSettings.keyBindUseItem.isActiveAndMatches(event.getButton() - 100)
                && openLookedAtWorldFlag()) {
            clear(mc.gameSettings.keyBindUseItem);
            event.setCanceled(true);
            return;
        }
        if (!state.planner) return;
        if (event.getDwheel() != 0) {
            state.slot = state.plannerSlot(1 - state.slot);
            event.setCanceled(true);
        }
        if (event.getButton() == 0 || event.getButton() == 1) {
            event.setCanceled(true);
            clear(mc.gameSettings.keyBindAttack);
            clear(mc.gameSettings.keyBindUseItem);
            if (event.getButton() == 1 && event.isButtonstate()) interact();
        } else if (event.getButton() >= 2) {
            // Custom mouse bindings may manipulate inventory; release the planner first.
            state.planner = false;
        }
    }

    private void interact() {
        if (mc.player == null || mc.player.isDead || openLookedAtWorldFlag()) return;
        RayTraceResult hit = mc.objectMouseOver;
        BlockPos target = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK ? hit.getBlockPos() : mc.player.getPosition();
        if (state.slot == 0) {
            if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK
                    && !mc.world.getBlockState(target).getBlock().isReplaceable(mc.world, target)) target = target.up();
            state.send("prepare_proposal", target, 0, "", null);
        } else {
            NBTTagCompound entry = plannerTarget();
            if (entry.hasNoTags()) {
                mc.player.sendStatusMessage(new TextComponentString("Look at or stand in Settlement"), true);
            } else if (entry.getBoolean("proposal")) {
                state.send("support", entry.getString("id"));
            } else if (entry.getBoolean("full")) {
                mc.player.sendStatusMessage(new TextComponentString("Can't join, settlement full"), true);
            } else {
                state.send("join", entry.getString("id"));
            }
        }
    }

    private NBTTagCompound plannerTarget() {
        RayTraceResult hit = mc.objectMouseOver;
        NBTTagCompound live = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK
                ? PlanningPreviews.at(hit.getBlockPos()) : new NBTTagCompound();
        if (live.hasNoTags()) live = PlanningPreviews.at(mc.player.getPosition());
        if (!live.hasNoTags()) return live;
        NBTTagCompound entry = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK
                ? state.entryAt(hit.getBlockPos()) : new NBTTagCompound();
        return entry.hasNoTags() ? state.entryAt(mc.player.getPosition()) : entry;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        restoreTooltips();
        if (mc.player == null || mc.world == null) {
            if (state.world != null) state.clear();
            suppressedDrop = Integer.MIN_VALUE;
            return;
        }
        if (state.world != mc.world || state.dimension != mc.player.dimension) {
            state.planner = false;
            state.highlightUntil = 0;
            state.world = mc.world;
            state.dimension = mc.player.dimension;
            state.send("sync", "");
        }
        if (++ticks % 100 == 0) state.send("sync", "");
        if (state.planner && (mc.player.isDead || mc.player.getHealth() <= 0 || mc.player.isSpectator()
                || mc.currentScreen != null || state.inventoryHash != inventoryHash())) state.planner = false;
        if (state.planner) {
            suppressPlannerActions();
        }
    }

    @SubscribeEvent
    public void gui(GuiOpenEvent event) { if (event.getGui() != null) state.planner = false; }

    private boolean openLookedAtWorldFlag() {
        RayTraceResult hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK || mc.player == null || !mc.player.isEntityAlive()
                || mc.player.isSpectator() || mc.player.getHeldItemMainhand().getItem() == RegistryHandler.DEV_TOOL
                || !state.insideWorld()) return false;
        BlockPos pos = hit.getBlockPos();
        NBTTagCompound world = state.snapshot().getCompoundTag("worldSettlement");
        if (!world.getBoolean("placed") || !world.hasKey("flag", 4) || world.getLong("flag") != pos.toLong()
                || mc.world.getBlockState(pos).getBlock() != RegistryHandler.SETTLEMENT_FLAG) return false;
        // Reading the synced menu doesn't require block-edit rights, including at protected spawn.
        openWorld();
        return true;
    }

    @SubscribeEvent
    public void developerAirClick(PlayerInteractEvent.LeftClickEmpty event) {
        if (state.planner || mc.player == null) return;
        ItemStack held = mc.player.getHeldItemMainhand();
        Item tool = ForgeRegistries.ITEMS.getValue(new ResourceLocation(PlayerSettlements.MODID, "dev_tool"));
        if (held.getItem() != tool) return;
        int current = held.hasTagCompound() ? held.getTagCompound().getInteger("zoneMode") : 0;
        state.send("zone_mode", mc.player.getPosition(), mc.player.isSneaking() ? 2 : current == 0 ? 1 : 0, "", null);
    }

    @SubscribeEvent
    public void disconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) { mc.addScheduledTask(state::clear); }

    public static void equipPlanner(int slot) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.player.isDead || mc.player.isSpectator()) return;
        ClientState state = ClientState.INSTANCE;
        if (state.snapshot().getBoolean("onlyWorldSettlement") && state.snapshot().getCompoundTag("worldSettlement").getBoolean("placed")) {
            state.planner = false;
            openWorld();
            return;
        }
        state.planner = true;
        state.slot = state.plannerSlot(slot);
        state.inventoryHash = inventoryHash();
        state.dimension = mc.player.dimension;
        state.world = mc.world;
        state.send("sync", "");
    }

    public static void openWorld() {
        Minecraft mc = Minecraft.getMinecraft();
        ClientState state = ClientState.INSTANCE;
        if (state.worldPending()) {
            mc.displayGuiScreen(null);
            equipPlanner(0);
        } else {
            state.planner = false;
            if (state.insideWorld()) {
                WorldSettlementGuide.clear();
                state.send("sync", "");
                mc.displayGuiScreen(SettlementScreen.world(null));
            } else WorldSettlementGuide.start(state.snapshot().getCompoundTag("worldSettlement"));
        }
    }

    private static int inventoryHash() {
        Minecraft mc = Minecraft.getMinecraft();
        int result = mc.player.inventory.currentItem;
        for (int i = 0; i < mc.player.inventory.getSizeInventory(); i++) {
            ItemStack stack = mc.player.inventory.getStackInSlot(i);
            result = 31 * result + (stack.isEmpty() ? 0 : Item.getIdFromItem(stack.getItem()));
            result = 31 * result + stack.getCount();
            result = 31 * result + stack.getMetadata();
            result = 31 * result + (stack.hasTagCompound() ? stack.getTagCompound().hashCode() : 0);
        }
        return result;
    }

    private static void clear(KeyBinding binding) {
        KeyBinding.setKeyBindState(binding.getKeyCode(), false);
        while (binding.isPressed()) { /* Drain vanilla's queued action as well as its held state. */ }
    }

    private void suppressPlannerActions() {
        clear(mc.gameSettings.keyBindAttack);
        clear(mc.gameSettings.keyBindUseItem);
        clear(mc.gameSettings.keyBindPickBlock);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void hideVanilla(RenderGameOverlayEvent.Pre event) {
        if (!state.planner) return;
        if (event.getType() == RenderGameOverlayEvent.ElementType.ALL && heldTooltips == null) {
            heldTooltips = mc.gameSettings.heldItemTooltips;
            mc.gameSettings.heldItemTooltips = false;
        }
        switch (event.getType()) {
            case HOTBAR: case HEALTH: case ARMOR: case FOOD: case EXPERIENCE: case HEALTHMOUNT: case JUMPBAR:
                event.setCanceled(true);
                break;
            default: break;
        }
    }

    @SubscribeEvent
    public void plannerChat(RenderGameOverlayEvent.Chat event) {
        if (state.planner) event.setPosY(Math.min(event.getPosY(), event.getResolution().getScaledHeight() - 86));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void plannerHand(RenderSpecificHandEvent event) {
        if (!state.planner || mc.player == null) return;
        event.setCanceled(true);
        if (event.getHand() != EnumHand.MAIN_HAND) return;
        // This overload renders a supplied stack directly; it does not re-fire the hand event
        // or change the inventory/equipped stack used by the game and other mods.
        mc.getItemRenderer().renderItemInFirstPerson(mc.player, event.getPartialTicks(), event.getInterpolatedPitch(),
                EnumHand.MAIN_HAND, 0, state.slot == 0 ? PlannerTools.flagStack() : new ItemStack(Items.LEATHER), 0);
    }

    @SubscribeEvent
    public void hud(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        restoreTooltips();
        if (mc.player == null || mc.gameSettings.hideGUI) return;
        ScaledResolution res = event.getResolution();
        OutpostHud.draw(mc, res, state.outpostMillis(), state.snapshot().getLong("outpostDuration"));
        String outpostNotice = state.outpostNotice();
        if (!outpostNotice.isEmpty()) {
            mc.fontRenderer.drawStringWithShadow(outpostNotice,
                    (res.getScaledWidth() - mc.fontRenderer.getStringWidth(outpostNotice)) / 2F,
                    res.getScaledHeight() - (state.planner ? 82 : 66), 0xFF5555);
        }
        if (!state.planner) return;
        int x = res.getScaledWidth() / 2;
        int y = res.getScaledHeight() - 30;
        // One or two 24-pixel slots, with two-pixel padding on every edge and between slots.
        int slots = state.plannerSlots();
        int left = x - (slots * 26 + 2) / 2;
        Gui.drawRect(left, y - 3, left + slots * 26 + 2, y + 25, 0xCC101418);
        Gui.drawRect(left + 2 + state.slot * 26, y - 1, left + 26 + state.slot * 26, y + 23, 0xCCB4A66B);
        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableDepth();
        mc.getRenderItem().renderItemAndEffectIntoGUI(PlannerTools.flagStack(), left + 6, y + 3);
        // Vanilla glove-like leather is a replaceable visual placeholder for the raised hand.
        if (slots == 2) mc.getRenderItem().renderItemAndEffectIntoGUI(new ItemStack(Items.LEATHER), left + 32, y + 3);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableDepth();
        NBTTagCompound entry = plannerTarget();
        boolean worldFlag = state.worldPending();
        drawCentered(state.slot == 0 ? worldFlag ? "Right click: Place World Settlement" : "Right click: Place Settlement"
                : "Right click: Become Settlemate", x, y - 29, 0xBBBBBB);
        if (state.slot == 0) {
            int flags = state.snapshot().getInteger(worldFlag ? "worldFlags" : "flags");
            int required = state.snapshot().getInteger(worldFlag ? "requiredWorldFlags" : "requiredFlags");
            NBTTagCompound own = PlanningPreviews.own();
            int supporters = own.hasNoTags() ? 1 : own.getInteger("players");
            int people = state.snapshot().getInteger("requiredPlayers");
            if (worldFlag) {
                people = own.hasKey("requiredPlayers", 3) ? own.getInteger("requiredPlayers")
                        : Math.max(state.snapshot().getInteger("onlinePlayers"), state.snapshot().getInteger("worldSettlementMinimumPlayers"));
            }
            String flagCount = state.snapshot().getBoolean("showFlagCount")
                    ? (worldFlag ? "World flags " : "Flags ") + flags + "/" + required + "    " : "";
            boolean showRespawns = worldFlag && PlanningPreviews.showsRespawnRequirement(own);
            boolean respawnsReady = !showRespawns || PlanningPreviews.respawnRequirementMet(own);
            drawCentered(flagCount + (worldFlag ? "Players in zone " : "Settlemates ") + supporters + "/" + people, x, y - 16,
                    flags >= required && supporters >= people && respawnsReady ? 0x85E68A : 0xF3CD83,
                    showRespawns ? own : null);
        } else {
            String action = entry.hasNoTags() ? "Look at or stand in Settlement"
                    : entry.getBoolean("proposal") ? "Support Settlement"
                    : entry.getBoolean("full") ? "Can't join, settlement full" : "Join Settlement";
            drawCentered(action, x, y - 16, entry.getBoolean("full") ? 0xEF7777 : 0xDDDDDD);
        }
        GlStateManager.enableDepth();
        GlStateManager.color(1, 1, 1, 1);
    }

    private void restoreTooltips() {
        if (heldTooltips != null) {
            mc.gameSettings.heldItemTooltips = heldTooltips;
            heldTooltips = null;
        }
    }

    private void drawCentered(String text, int x, int y, int color) {
        drawCentered(text, x, y, color, null);
    }

    private void drawCentered(String text, int x, int y, int color, NBTTagCompound respawnPreview) {
        int textWidth = mc.fontRenderer.getStringWidth(text);
        String respawnText = respawnPreview == null ? "" : PlanningPreviews.respawnRequirementLabel(respawnPreview);
        int respawnGap = 8;
        int width = textWidth + (respawnPreview == null ? 0
                : respawnGap + PlanningPreviews.RESPAWN_ICON_SPACE + mc.fontRenderer.getStringWidth(respawnText));
        float scale = Math.min(1F, (new ScaledResolution(mc).getScaledWidth() - 16F) / Math.max(1, width));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(scale, scale, 1);
        float left = -width / 2F;
        mc.fontRenderer.drawStringWithShadow(text, left, 0, color);
        if (respawnPreview != null) {
            float iconX = left + textWidth + respawnGap;
            PlanningPreviews.drawRespawnIcon(mc, respawnPreview, iconX, 0);
            mc.fontRenderer.drawStringWithShadow(respawnText, iconX + PlanningPreviews.RESPAWN_ICON_SPACE, 0, color);
        }
        GlStateManager.popMatrix();
    }
}
