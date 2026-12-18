package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.SettlementData;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.BlockBed;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Restrict bed spawn storage without changing whether a player can sleep. */
public final class BedRespawnEvents {
    private final Map<UUID, Long> lastNotice = new HashMap<>();
    private final Set<UUID> pendingNotices = new HashSet<>();

    // LOWEST lets Comforts reject its non-respawn sleeping bags/hammocks first.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void setSpawn(PlayerSetSpawnEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        BlockPos bed = event.getNewSpawn();
        if (!enabled(player) || bed == null || event.isForced() && !isBed(player.world, bed, player)) return;
        if (!allowed(player, player.dimension, bed)) {
            event.setCanceled(true);
            notifyFailure(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void useBed(PlayerInteractEvent.RightClickBlock event) {
        EntityPlayer player = event.getEntityPlayer();
        if (enabled(player) && respawnBed(player.world, event.getPos(), player)
                && !allowed(player, player.dimension, event.getPos())) notifyFailure(player);
        // Never cancel interaction: an outside bed can still pass the night.
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void sleep(PlayerSleepInBedEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        if (enabled(player) && respawnBed(player.world, event.getPos(), player)
                && !allowed(player, player.dimension, event.getPos())) notifyFailure(player);
        // Do not change the sleep result, time checks, or another mod's sleep rules.
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void login(PlayerEvent.PlayerLoggedInEvent event) { prune(event.player); }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void death(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP) prune((EntityPlayerMP) event.getEntityLiving());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !enabled(event.player)) return;
        if (event.player.ticksExisted % 20 == 0) prune(event.player);
        if (pendingNotices.remove(event.player.getUniqueID())) sendFailure(event.player);
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        lastNotice.remove(event.player.getUniqueID());
        pendingNotices.remove(event.player.getUniqueID());
    }

    /** Clear newly ineligible beds before a waiting player respawns, including a Reinforcements group wipe. */
    public static void refreshOnlineBedSpawns(MinecraftServer server) {
        if (!SettlementConfig.respawnOnlyInSettlements) return;
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) prune(player);
    }

    /** Clear old invalid bed points before PlayerList resolves a death respawn. */
    private static void prune(EntityPlayer player) {
        if (!enabled(player) || player.getServer() == null) return;
        SettlementData data = SettlementData.get(player.world);
        Set<Integer> dimensions = new HashSet<>();
        dimensions.add(0);
        dimensions.add(player.dimension);
        dimensions.add(player.getSpawnDimension());
        dimensions.add(player.world.provider.getRespawnDimension((EntityPlayerMP) player));
        for (WorldServer world : player.getServer().worlds) if (world != null) dimensions.add(world.provider.getDimension());
        for (int dimension : dimensions) {
            BlockPos bed = player.getBedLocation(dimension);
            if (bed == null || BedRespawnPolicy.allows(data, SettlementConfig.worldSettlement, dimension, bed)) continue;
            World world = DimensionManager.getWorld(dimension);
            // Forced /spawnpoint and Waystones destinations are independent of beds.
            if (player.isSpawnForced(dimension) && (world == null || !isBed(world, bed, player))) continue;
            player.setSpawnChunk(null, false, dimension);
        }
        // Leaving a null bed lets Minecraft use the current world spawn and spawn radius.
        // BedBreakBegone changes only safe-position lookup, after this storage check.
    }

    private static boolean enabled(EntityPlayer player) {
        return SettlementConfig.respawnOnlyInSettlements && player instanceof EntityPlayerMP && !player.world.isRemote;
    }

    private static boolean allowed(EntityPlayer player, int dimension, BlockPos bed) {
        // Vanilla interaction may target the foot, but spawn storage uses the head.
        if (player.world.isBlockLoaded(bed)) {
            IBlockState state = player.world.getBlockState(bed);
            if (state.getBlock() instanceof BlockBed && state.getValue(BlockBed.PART) == BlockBed.EnumPartType.FOOT)
                bed = bed.offset(state.getValue(BlockBed.FACING));
        }
        return BedRespawnPolicy.allows(SettlementData.get(player.world), SettlementConfig.worldSettlement, dimension, bed);
    }

    private static boolean isBed(World world, BlockPos bed, EntityPlayer player) {
        if (bed == null || !world.isBlockLoaded(bed)) return false;
        IBlockState state = world.getBlockState(bed);
        return state.getBlock().isBed(state, world, bed, player);
    }

    private static boolean respawnBed(World world, BlockPos bed, EntityPlayer player) {
        if (!isBed(world, bed, player)
                || world.getBlockState(bed).getBlock() == com.MechGaming.playersettlements.registry.RegistryHandler.OUTPOST_FLAG) return false;
        ResourceLocation name = world.getBlockState(bed).getBlock().getRegistryName();
        // Comforts sleeping bags and hammocks deliberately never set spawn points.
        return name == null || !"comforts".equals(name.getResourceDomain());
    }

    private void notifyFailure(EntityPlayer player) {
        // Send after the interaction finishes so vanilla's daytime-bed message
        // cannot immediately overwrite the spawn rejection in the action bar.
        pendingNotices.add(player.getUniqueID());
    }

    private void sendFailure(EntityPlayer player) {
        long tick = player.world.getTotalWorldTime();
        Long previous = lastNotice.get(player.getUniqueID());
        if (previous != null && tick >= previous && tick - previous < 20) return;
        lastNotice.put(player.getUniqueID(), tick);
        player.sendStatusMessage(new TextComponentString(TextFormatting.RED
                + BedRespawnPolicy.failureMessage(SettlementConfig.worldSettlement)), true);
    }
}
