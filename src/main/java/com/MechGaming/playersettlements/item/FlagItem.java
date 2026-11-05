package com.MechGaming.playersettlements.item;
import com.MechGaming.playersettlements.common.SettlementService;
import com.MechGaming.playersettlements.PlayerSettlements;
import net.minecraft.block.Block;
import net.minecraft.entity.player.*;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Only the service may place the anchor; using the physical item starts the same validation path. */
public final class FlagItem extends ItemBlock {
    public FlagItem(Block block){super(block);setRegistryName(block.getRegistryName());addPropertyOverride(new ResourceLocation("playersettlements","world_settlement"),(stack,world,entity)->worldFlag(stack)?1F:0F);}
    private static boolean worldFlag(ItemStack stack){return stack.hasTagCompound()&&stack.getTagCompound().getBoolean("WorldSettlement")||PlayerSettlements.PROXY!=null&&PlayerSettlements.PROXY.worldFlagPresentation();}
    @Override public String getItemStackDisplayName(ItemStack stack){return worldFlag(stack)?"World Settlement":super.getItemStackDisplayName(stack);}
    @Override public EnumActionResult onItemUse(EntityPlayer player,World world,BlockPos pos,EnumHand hand,EnumFacing face,float x,float y,float z){if(!world.isRemote&&player instanceof EntityPlayerMP){EntityPlayerMP founder=(EntityPlayerMP)player;BlockPos target=com.MechGaming.playersettlements.common.PlanningPreviewService.target(founder);SettlementService.handle(founder,"prepare_proposal",target,0,"",null);}return EnumActionResult.SUCCESS;}
}
