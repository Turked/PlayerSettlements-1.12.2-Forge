package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

/** Only natural fire and the mob block-change paths use these rules. */
public final class WorldProtection {
    private WorldProtection() {}

    public static boolean applies(boolean enabled, WorldSettlement claim, int dimension, BlockPos pos) {
        return enabled && claim != null && claim.contains(dimension, pos);
    }

    private static boolean applies(World world, BlockPos pos, boolean enabled) {
        return enabled && SettlementConfig.worldSettlement && !world.isRemote
                && applies(true, SettlementData.get(world).worldSettlement, world.provider.getDimension(), pos);
    }

    public static boolean preventsFire(World world, BlockPos pos) {
        return applies(world, pos, SettlementConfig.worldSettlementPreventFire);
    }

    public static boolean blocksFireSpread(World world, BlockPos source, BlockPos target) {
        return !target.equals(source) && (preventsFire(world, target) || source != null && preventsFire(world, source));
    }

    public static boolean preventsNeighborBurn(World world, BlockPos target, EnumFacing face) {
        return face != EnumFacing.UP && blocksFireSpread(world, target.offset(face), target);
    }

    public static boolean spread(World world, BlockPos target, IBlockState state, int flags, BlockPos source) {
        // A write to the source updates the age of the existing flame.
        return !blocksFireSpread(world, source, target) && world.setBlockState(target, state, flags);
    }

    public static boolean igniteBurnedBlock(World world, BlockPos target, IBlockState state, int flags, EnumFacing face) {
        if (!blocksFireSpread(world, target.offset(face), target)) return world.setBlockState(target, state, flags);
        // Let fire consume its supporting fuel without igniting a new flame one block down.
        return face == EnumFacing.UP && world.setBlockToAir(target);
    }

    public static boolean spawning(World world, BlockPos pos) {
        return applies(world, pos, SettlementConfig.preventMobSpawning);
    }

    public static boolean mob(World world, BlockPos pos) {
        return applies(world, pos, SettlementConfig.worldSettlementPreventMobGriefing);
    }
}
