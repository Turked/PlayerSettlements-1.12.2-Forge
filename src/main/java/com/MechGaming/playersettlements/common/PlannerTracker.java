package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.network.PlannerAppearance;
import com.MechGaming.playersettlements.network.PlannerSelection;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Transient presentation state; never stores, equips, consumes or drops inventory items. */
public final class PlannerTracker {
    private static final Map<UUID, Appearance> ACTIVE = new HashMap<>();
    private static long ticks;

    private static final class Appearance {
        final EntityPlayerMP player;
        final int dimension;
        int selection;
        boolean world;
        long expires;
        Appearance(EntityPlayerMP player, int selection) {
            this.player = player;
            this.dimension = player.dimension;
            this.selection = selection;
            this.world = selection == PlannerSelection.FLAG && SettlementService.isWorldPending(player.world);
            this.expires = ticks + 200;
        }
    }

    public static void select(EntityPlayerMP player, int selection) {
        if (!player.isEntityAlive() || player.isSpectator()) selection = PlannerSelection.NONE;
        else if (selection == PlannerSelection.NONE && PlanningPreviewService.naming(player)) selection = PlannerSelection.FLAG;
        selection = forMode(player, selection);
        PlanningPreviewService.selection(player, selection);
        Appearance previous = ACTIVE.get(player.getUniqueID());
        if (selection == PlannerSelection.NONE) {
            clear(player);
        } else if (previous != null && previous.player == player && previous.dimension == player.dimension
                && previous.selection == selection && previous.world == (selection == PlannerSelection.FLAG && SettlementService.isWorldPending(player.world))) {
            previous.expires = ticks + 200;
        } else {
            ACTIVE.put(player.getUniqueID(), new Appearance(player, selection));
            broadcast(player, player.dimension, selection);
        }
    }

    public static int selection(EntityPlayerMP player) {
        Appearance appearance = ACTIVE.get(player.getUniqueID());
        return appearance != null && appearance.player == player && appearance.dimension == player.dimension
                ? forMode(player, appearance.selection) : PlannerSelection.NONE;
    }

    private static int forMode(EntityPlayerMP player, int selection) {
        boolean onlyWorld = SettlementService.onlyWorldMode();
        return PlannerSelection.forMode(selection, onlyWorld, onlyWorld && !SettlementService.isWorldPending(player.world));
    }

    private static void broadcast(EntityPlayerMP player, int dimension, int selection) {
        PlannerAppearance message = new PlannerAppearance(player.getUniqueID(), dimension, selection,
                selection == PlannerSelection.FLAG && SettlementService.isWorldPending(player.world));
        PlayerSettlements.NETWORK.sendToAllTracking(message, player);
    }

    private static void clear(EntityPlayerMP player) {
        PlanningPreviewService.releaseDraft(player);
        Appearance previous = ACTIVE.remove(player.getUniqueID());
        if (previous != null) broadcast(player, previous.dimension, PlannerSelection.NONE);
    }

    @SubscribeEvent public void tracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntityPlayer() instanceof EntityPlayerMP) || !(event.getTarget() instanceof EntityPlayerMP)) return;
        EntityPlayerMP target = (EntityPlayerMP) event.getTarget();
        int selection = target.isEntityAlive() && !target.isSpectator() ? selection(target) : PlannerSelection.NONE;
        PlayerSettlements.NETWORK.sendTo(new PlannerAppearance(target.getUniqueID(), target.dimension, selection,
                        selection == PlannerSelection.FLAG && SettlementService.isWorldPending(target.world)),
                (EntityPlayerMP) event.getEntityPlayer());
    }

    @SubscribeEvent public void untracking(PlayerEvent.StopTracking event) {
        if (event.getEntityPlayer() instanceof EntityPlayerMP && event.getTarget() instanceof EntityPlayerMP) {
            EntityPlayerMP target = (EntityPlayerMP) event.getTarget();
            PlayerSettlements.NETWORK.sendTo(new PlannerAppearance(target.getUniqueID(), target.dimension, PlannerSelection.NONE),
                    (EntityPlayerMP) event.getEntityPlayer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public void death(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP) clear((EntityPlayerMP) event.getEntityLiving());
    }

    @SubscribeEvent public void logout(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP) clear((EntityPlayerMP) event.player);
    }

    @SubscribeEvent public void dimension(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) clear((EntityPlayerMP) event.player);
    }

    @SubscribeEvent public void respawn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) clear((EntityPlayerMP) event.player);
    }

    @SubscribeEvent public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ++ticks;
        net.minecraft.server.MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (ticks % 5 == 0) PlanningPreviewService.tick(server);
        if (ticks % 20 != 0) return;
        Iterator<Appearance> iterator = ACTIVE.values().iterator();
        while (iterator.hasNext()) {
            Appearance appearance = iterator.next();
            EntityPlayerMP player = appearance.player;
            int selection = forMode(player, appearance.selection);
            if (server == null || appearance.expires <= ticks || !player.isEntityAlive() || player.isSpectator()
                    || selection == PlannerSelection.NONE
                    || player.dimension != appearance.dimension || player.connection == null
                    || server.getPlayerList().getPlayerByUUID(player.getUniqueID()) != player) {
                iterator.remove();
                PlanningPreviewService.releaseDraft(player);
                if (server != null) broadcast(player, appearance.dimension, PlannerSelection.NONE);
            } else {
                boolean worldFlag = selection == PlannerSelection.FLAG && SettlementService.isWorldPending(player.world);
                if (appearance.selection != selection || appearance.world != worldFlag) {
                    appearance.selection = selection;
                    appearance.world = worldFlag;
                    PlanningPreviewService.selection(player, selection);
                    broadcast(player, appearance.dimension, selection);
                }
            }
        }
    }

    @SubscribeEvent public void unload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote && event.getWorld().provider.getDimension() == 0) {
            ACTIVE.clear();
            PlanningPreviewService.clear();
            ticks = 0;
        }
    }
}
