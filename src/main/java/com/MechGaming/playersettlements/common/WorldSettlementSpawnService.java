package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.network.play.server.SPacketSpawnPosition;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Apply the settlement boundary to Minecraft's Overworld spawn fallback. */
public final class WorldSettlementSpawnService {
    private static final String SPAWN_RADIUS = "spawnRadius";

    public static void update(WorldServer overworld) {
        if (update(overworld.getWorldInfo(), SettlementData.get(overworld))) {
            overworld.getMinecraftServer().getPlayerList().sendPacketToAllPlayersInDimension(
                    new SPacketSpawnPosition(overworld.getSpawnPoint()), 0);
        }
    }

    static boolean update(WorldInfo info, SettlementData data) {
        WorldSettlement settlement = data.worldSettlement;
        SettlementData.WorldSpawn previous = data.previousWorldSpawn;
        BlockPos current = new BlockPos(info.getSpawnX(), info.getSpawnY(), info.getSpawnZ());
        GameRules rules = info.getGameRulesInstance();
        BlockPos position;
        String radius;
        if (SettlementConfig.worldSettlement && SettlementConfig.makeWorldSettlementWorldSpawn
                && settlement != null && settlement.dimension == 0) {
            if (previous == null) {
                data.previousWorldSpawn = new SettlementData.WorldSpawn(current, rules.getString(SPAWN_RADIUS));
                data.markDirty();
            }
            position = settlement.flag;
            // Forge samples width / 2 - nextInt(width), the opposite asymmetry of an even claim.
            // Use the largest centered square that fits. Forge rounds a positive width of 1 up to 2.
            int halfWidth = (settlement.sideLength() - 1) / 2;
            radius = Integer.toString(halfWidth == 0 ? 0 : 2 * halfWidth + 1);
        } else {
            if (previous == null) return false;
            position = previous.position;
            radius = previous.radius;
            data.previousWorldSpawn = null;
            data.markDirty();
        }
        setRadius(rules, radius);
        if (position.equals(current)) return false;
        info.setSpawn(position);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void load(WorldEvent.Load event) {
        // Global GameRules reapplies its configured radius when any dimension loads.
        WorldServer overworld = overworldSharingRules(event.getWorld());
        if (overworld != null) update(overworld);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void beforeUnload(WorldEvent.Unload event) {
        // Expose the original radius while Global GameRules saves the shared rules.
        WorldServer overworld = overworldSharingRules(event.getWorld());
        if (overworld == null) return;
        SettlementData.WorldSpawn previous = SettlementData.get(overworld).previousWorldSpawn;
        if (previous != null) setRadius(overworld.getGameRules(), previous.radius);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void afterUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world.provider.getDimension() == 0) return;
        WorldServer overworld = overworldSharingRules(world);
        if (overworld != null && overworld.getMinecraftServer().isServerRunning()) update(overworld);
    }

    private static WorldServer overworldSharingRules(World world) {
        if (world.isRemote) return null;
        WorldServer overworld = DimensionManager.getWorld(0);
        return overworld != null && overworld.getGameRules() == world.getGameRules() ? overworld : null;
    }

    private static void setRadius(GameRules rules, String radius) {
        if (!radius.equals(rules.getString(SPAWN_RADIUS))) rules.setOrCreateGameRule(SPAWN_RADIUS, radius);
    }
}
