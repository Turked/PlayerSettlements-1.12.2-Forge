package com.MechGaming.playersettlements.item;
import com.MechGaming.playersettlements.common.SettlementService;
import net.minecraft.block.Block;
import net.minecraft.entity.player.*;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Only the service may place the anchor; using the physical item starts the same validation path. */
public final class FlagItem extends ItemBlock {
    public static final int WORLD_METADATA = 1;

    public FlagItem(Block block) {
        super(block);
        setRegistryName(block.getRegistryName());
        setHasSubtypes(true);
        // Keep saved legacy NBT stacks green. New items use metadata and a direct model.
        addPropertyOverride(new ResourceLocation("playersettlements", "world_settlement"),
                (stack, world, entity) -> isWorldVariant(stack) ? 1F : 0F);
    }

    public static ItemStack worldStack(net.minecraft.item.Item item) {
        return new ItemStack(item, 1, WORLD_METADATA);
    }

    @Override public void getSubItems(net.minecraft.creativetab.CreativeTabs tab,
                                      net.minecraft.util.NonNullList<ItemStack> items) {
        super.getSubItems(tab, items);
        if (isInCreativeTab(tab)) items.add(worldStack(this));
    }

    public static boolean isWorldVariant(ItemStack stack) {
        return stack.getMetadata() == WORLD_METADATA
                || stack.hasTagCompound() && stack.getTagCompound().getBoolean("WorldSettlement");
    }

    @Override public String getItemStackDisplayName(ItemStack stack) {
        return isWorldVariant(stack) ? "World Settlement Flag" : super.getItemStackDisplayName(stack);
    }

    @Override public EnumActionResult onItemUse(EntityPlayer player,World world,BlockPos pos,EnumHand hand,EnumFacing face,float x,float y,float z){if(!world.isRemote&&player instanceof EntityPlayerMP){EntityPlayerMP founder=(EntityPlayerMP)player;BlockPos target=com.MechGaming.playersettlements.common.PlanningPreviewService.target(founder);SettlementService.handle(founder,"prepare_proposal",target,0,"",null);}return EnumActionResult.SUCCESS;}
}
