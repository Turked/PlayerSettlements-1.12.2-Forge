package com.MechGaming.playersettlements.item;

import com.MechGaming.playersettlements.common.OutpostFlagTile;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public final class OutpostFlagItem extends ItemBlock {
    public OutpostFlagItem(Block block) {
        super(block);
        setRegistryName(block.getRegistryName());
    }

    @Override public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                                   EnumFacing side, float x, float y, float z) {
        // Wait for server placement packets before changing the client's stack or block.
        if (world.isRemote) return EnumActionResult.SUCCESS;
        BlockPos target = world.getBlockState(pos).getBlock().isReplaceable(world, pos) ? pos : pos.offset(side);
        if (player instanceof EntityPlayerMP) {
            String error = OutpostFlagTile.placementError((EntityPlayerMP) player, target, System.currentTimeMillis());
            if (error != null) {
                EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
                OutpostFlagTile.notice(serverPlayer, new net.minecraft.util.text.TextComponentString(error));
                if ("You have used today's Outpost Flags.".equals(error)) {
                    serverPlayer.connection.sendPacket(new net.minecraft.network.play.server.SPacketSoundEffect(
                            net.minecraft.init.SoundEvents.ENTITY_VILLAGER_NO, net.minecraft.util.SoundCategory.PLAYERS,
                            player.posX, player.posY, player.posZ, 1, 1));
                }
                return EnumActionResult.FAIL;
            }
        }
        return super.onItemUse(player, world, pos, hand, side, x, y, z);
    }
}
