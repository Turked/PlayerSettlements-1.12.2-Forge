package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.OutpostRecord;
import com.MechGaming.playersettlements.data.SettlementData;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import java.util.Map;
import java.util.UUID;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/** Apply a temporary destination after vanilla respawn and leave the player's stored spawn alone. */
public final class OutpostRespawn {
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) return;
        SettlementData data = SettlementData.get(event.player.world);
        OutpostRecord record = data.outposts.get(event.player.getUniqueID());
        if (record != null && record.resume(System.currentTimeMillis())) data.markDirty();
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) return;
        SettlementData data = SettlementData.get(event.player.world);
        OutpostRecord record = data.outposts.get(event.player.getUniqueID());
        if (record != null && record.pause(System.currentTimeMillis())) data.markDirty();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void interact(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (event.getWorld().isRemote || event.getHand() != net.minecraft.util.EnumHand.MAIN_HAND
                || !(event.getEntityPlayer() instanceof EntityPlayerMP)
                || event.getUseBlock() == net.minecraftforge.fml.common.eventhandler.Event.Result.DENY
                || event.getWorld().getBlockState(event.getPos()).getBlock() != RegistryHandler.OUTPOST_FLAG) return;
        TileEntity tile = event.getWorld().getTileEntity(event.getPos());
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.util.EnumActionResult.SUCCESS);
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        if (tile instanceof OutpostFlagTile) ((OutpostFlagTile) tile).sleep(player, event.getPos());
        else OutpostFlagTile.notice(player, new net.minecraft.util.text.TextComponentString("This Outpost Flag is unavailable."));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void wake(PlayerWakeUpEvent event) {
        if (!event.shouldSetSpawn() || !(event.getEntityPlayer() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        if (!player.isPlayerFullyAsleep() || player.bedLocation == null || !player.world.isBlockLoaded(player.bedLocation))
            return;
        TileEntity tile = player.world.getTileEntity(player.bedLocation);
        if (tile instanceof OutpostFlagTile) ((OutpostFlagTile) tile).finishSleep(player, player.bedLocation);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void preserveNormalSpawn(PlayerSetSpawnEvent event) {
        World world = event.getEntityPlayer().world;
        BlockPos pos = event.getNewSpawn();
        if (!world.isRemote && pos != null && world.isBlockLoaded(pos)
                && world.getBlockState(pos).getBlock() == RegistryHandler.OUTPOST_FLAG) event.setCanceled(true);
    }

    /** The block can be removed after another mod or the chunk has already discarded its tile. */
    public static void flagRemoved(World world, BlockPos pos) {
        if (world.getMinecraftServer() == null) return;
        SettlementData data = SettlementData.get(world);
        int dimension = world.provider.getDimension();
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, OutpostRecord> entry : data.outposts.entrySet()) {
            if (!entry.getValue().placedAt(dimension, pos)) continue;
            entry.getValue().remove(now);
            data.markDirty();
            EntityPlayerMP owner = world.getMinecraftServer().getPlayerList().getPlayerByUUID(entry.getKey());
            if (owner != null && owner.connection != null) PlayerSettlements.sendState(owner);
        }
    }

    /** Check a loaded flag without loading a chunk simply to update the HUD. */
    public static OutpostRecord activeRecord(EntityPlayerMP player, long now) {
        SettlementData data = SettlementData.get(player.world);
        OutpostRecord record = data.outposts.get(player.getUniqueID());
        if (record == null || !record.active(now)) return null;
        WorldServer world = DimensionManager.getWorld(record.dimension);
        if (world != null && world.isBlockLoaded(record.flag)) {
            TileEntity tile = world.getTileEntity(record.flag);
            if (world.getBlockState(record.flag).getBlock() != RegistryHandler.OUTPOST_FLAG
                    || tile instanceof OutpostFlagTile
                    && !((OutpostFlagTile) tile).belongsTo(player.getUniqueID(), record.token())) {
                record.remove(now);
                data.markDirty();
                return null;
            }
        }
        return record;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.isEndConquered() || !SettlementConfig.outpostEnabled
                || !(event.player instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        OutpostRecord record = activeRecord(player, System.currentTimeMillis());
        if (record == null || !record.selected
                || !DimensionManager.isDimensionRegistered(record.dimension)) return;
        WorldServer destination = player.getServer().getWorld(record.dimension);
        if (destination == null || !destination.getWorldBorder().contains(record.flag)) return;

        // Load only the destination chunk, as a normal bed respawn would.
        destination.getChunkFromBlockCoords(record.flag);
        TileEntity tile = destination.getTileEntity(record.flag);
        if (!(tile instanceof OutpostFlagTile)
                || !((OutpostFlagTile) tile).belongsTo(player.getUniqueID(), record.token())
                || !OutpostFlagTile.outsideClaims(destination, record.flag)) return;

        BlockPos feet = safePosition(destination, record.flag);
        if (feet == null || !OutpostFlagTile.outsideClaims(destination, feet)) return;
        double x = feet.getX() + 0.5, y = feet.getY(), z = feet.getZ() + 0.5;
        // Forge fires PlayerRespawnEvent before its callers rebind this connection.
        // setPlayerLocation operates on the connection's player, so bind the fresh entity first.
        player.connection.player = player;
        if (player.dimension != record.dimension) {
            player.getServer().getPlayerList().transferPlayerToDimension(player, record.dimension,
                    (world, entity, yaw) -> entity.setLocationAndAngles(x, y, z, yaw, entity.rotationPitch));
        }
        if (player.dimension == record.dimension) {
            player.setLocationAndAngles(x, y, z, player.rotationYaw, player.rotationPitch);
            player.connection.setPlayerLocation(x, y, z, player.rotationYaw, player.rotationPitch);
            player.fallDistance = 0;
        }
    }

    public static BlockPos safePosition(World world, BlockPos flag) {
        for (EnumFacing side : EnumFacing.HORIZONTALS) {
            BlockPos feet = flag.offset(side);
            if (safeFeet(world, feet)) return feet;
        }
        for (int x : new int[] {-1, 1}) {
            for (int z : new int[] {-1, 1}) {
                BlockPos feet = flag.add(x, 0, z);
                if (safeFeet(world, feet)) return feet;
            }
        }
        return null;
    }

    private static boolean safeFeet(World world, BlockPos feet) {
        if (!world.isBlockLoaded(feet) || !world.getWorldBorder().contains(feet)
                || !world.isSideSolid(feet.down(), EnumFacing.UP)) return false;
        Material floor = world.getBlockState(feet).getMaterial();
        Material head = world.getBlockState(feet.up()).getMaterial();
        return !floor.isSolid() && !floor.isLiquid() && !head.isSolid() && !head.isLiquid()
                && world.getBlockState(feet).getBlock() != Blocks.FIRE;
    }
}
