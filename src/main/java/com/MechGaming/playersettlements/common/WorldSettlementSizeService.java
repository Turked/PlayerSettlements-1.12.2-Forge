package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.Settlement;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/** Validates the whole resize before changing either the saved boundary or future founding settings. */
public final class WorldSettlementSizeService {
    public static final int BUILD_COORDINATE_LIMIT = 29999984;
    private WorldSettlementSizeService() { }

    public static int change(EntityPlayerMP player, int value, String unit) {
        if (!SettlementService.isOperator(player)) throw new IllegalArgumentException("Operator permission level 2 required.");
        String normalized = WorldSettlement.normalizeSizeUnit(unit);
        int side = WorldSettlement.sizeFor(SettlementConfig.radius, value, normalized);
        SettlementData data = SettlementService.data(player.world);
        WorldSettlement current = data.worldSettlement;
        if (current != null) {
            WorldSettlement candidate = WorldSettlement.forSize(current.dimension, current.flag, side);
            if (!withinBuildCoordinates(candidate)) throw new IllegalArgumentException("The resized World Settlement would exceed Minecraft's build coordinates.");
            WorldServer world = player.getServer().getWorld(current.dimension);
            if (world == null) throw new IllegalArgumentException("The World Settlement's dimension is unavailable; retry when it is loaded.");
            if (!world.getWorldBorder().contains(new BlockPos(candidate.minX(), current.flag.getY(), candidate.minZ()))
                    || !world.getWorldBorder().contains(new BlockPos(candidate.maxX(), current.flag.getY(), candidate.maxZ())))
                throw new IllegalArgumentException("The resized World Settlement would extend outside the world border.");
            for (Settlement settlement : data.settlements) if (!preservesExistingClaim(current,candidate,settlement))
                throw new IllegalArgumentException("The resized World Settlement would exclude settlement: " + settlement.name + ".");
        }
        NBTTagCompound settings = new NBTTagCompound();
        settings.setString("worldSettlementSizeUnit", normalized); settings.setInteger("worldSettlementSize", value);
        SettlementConfig.apply(settings);
        if (current != null) { current.setSizeBlocks(side); data.markDirty(); }
        SettlementService.syncAll(player.world);
        return side;
    }

    public static boolean withinBuildCoordinates(WorldSettlement boundary) {
        int side = boundary.sideLength();
        return side >= 1 && side <= WorldSettlement.MAX_SIDE
                && (long) boundary.flag.getX() - side / 2 >= -BUILD_COORDINATE_LIMIT
                && (long) boundary.flag.getX() + (side - 1) / 2 <= BUILD_COORDINATE_LIMIT
                && (long) boundary.flag.getZ() - side / 2 >= -BUILD_COORDINATE_LIMIT
                && (long) boundary.flag.getZ() + (side - 1) / 2 <= BUILD_COORDINATE_LIMIT;
    }

    public static boolean containsExistingClaim(WorldSettlement boundary, Settlement settlement) {
        return boundary.containsClaim(settlement.dimension, settlement.flag, settlement.radius);
    }

    public static boolean preservesExistingClaim(WorldSettlement current,WorldSettlement candidate,Settlement settlement) {
        return !containsExistingClaim(current,settlement)||containsExistingClaim(candidate,settlement);
    }
}
