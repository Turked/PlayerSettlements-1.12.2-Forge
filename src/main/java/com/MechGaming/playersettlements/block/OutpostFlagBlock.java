package com.MechGaming.playersettlements.block;

import com.MechGaming.playersettlements.common.OutpostFlagTile;
import com.MechGaming.playersettlements.registry.ModCreativeTabs;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public final class OutpostFlagBlock extends BlockContainer {
    public OutpostFlagBlock() {
        super(Material.CLOTH);
        setRegistryName("playersettlements", "outpost_flag");
        setUnlocalizedName("playersettlements.outpost_flag");
        setCreativeTab(ModCreativeTabs.PLAYER_SETTLEMENTS);
        setHardness(1);
        setSoundType(SoundType.CLOTH);
    }

    @Override public TileEntity createNewTileEntity(World world, int meta) { return new OutpostFlagTile(); }
    @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    @Override public boolean isOpaqueCube(IBlockState state) { return false; }
    @Override public boolean isFullCube(IBlockState state) { return false; }
    @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return new AxisAlignedBB(0.375, 0, 0, 0.625, 0.8125, 0.625);
    }

    @Override public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state,
                                          EntityLivingBase placer, ItemStack stack) {
        if (world.isRemote || !(placer instanceof EntityPlayerMP)) return;
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof OutpostFlagTile) ((OutpostFlagTile) tile).placedBy((EntityPlayerMP) placer, world, pos);
    }

    @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                               EnumHand hand, EnumFacing side, float x, float y, float z) {
        TileEntity tile = world.getTileEntity(pos);
        if (!world.isRemote && player instanceof EntityPlayerMP && tile instanceof OutpostFlagTile)
            ((OutpostFlagTile) tile).sleep((EntityPlayerMP) player, pos);
        return true;
    }

    @Override public boolean isBed(IBlockState state, IBlockAccess world, BlockPos pos, Entity player) {
        return true;
    }

    @Override public boolean isBedFoot(IBlockAccess world, BlockPos pos) { return false; }

    @Override public EnumFacing getBedDirection(IBlockState state, IBlockAccess world, BlockPos pos) {
        return EnumFacing.NORTH;
    }

    @Override public void setBedOccupied(IBlockAccess world, BlockPos pos, EntityPlayer player, boolean occupied) {
        // Only the flag owner can use it, so there is no shared occupied state.
    }

    @Override public BlockPos getBedSpawnPosition(IBlockState state, IBlockAccess world, BlockPos pos, EntityPlayer player) {
        return world instanceof World ? com.MechGaming.playersettlements.common.OutpostRespawn.safePosition((World) world, pos) : null;
    }

    @Override public void updateTick(World world, BlockPos pos, IBlockState state, java.util.Random random) {
        TileEntity tile = world.getTileEntity(pos);
        if (!world.isRemote && tile instanceof OutpostFlagTile && ((OutpostFlagTile) tile).tick(world, pos))
            world.scheduleUpdate(pos, this, 20);
    }

    @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) com.MechGaming.playersettlements.common.OutpostRespawn.flagRemoved(world, pos);
        super.breakBlock(world, pos, state);
    }
}
