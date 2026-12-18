package com.MechGaming.playersettlements.registry;
import com.MechGaming.playersettlements.block.SettlementFlagBlock;
import com.MechGaming.playersettlements.item.*;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public final class RegistryHandler {
    public static final Block SETTLEMENT_FLAG=new SettlementFlagBlock();
    public static final Item FLAG_ITEM=new FlagItem(SETTLEMENT_FLAG),DEV_TOOL=new DevToolItem();
    public static final Block OUTPOST_FLAG = new com.MechGaming.playersettlements.block.OutpostFlagBlock();
    public static final Item OUTPOST_ITEM = new OutpostFlagItem(OUTPOST_FLAG);
    @SubscribeEvent public static void blocks(RegistryEvent.Register<Block> event){event.getRegistry().registerAll(SETTLEMENT_FLAG, OUTPOST_FLAG);}
    @SubscribeEvent public static void items(RegistryEvent.Register<Item> event){event.getRegistry().registerAll(FLAG_ITEM,DEV_TOOL,OUTPOST_ITEM);}
    // The old namespace must be inspected across all mappings: it differs from this mod's ID.
    @SubscribeEvent public static void missingBlocks(RegistryEvent.MissingMappings<Block> event) {
        for (RegistryEvent.MissingMappings.Mapping<Block> mapping : event.getAllMappings())
            if (mapping.key.equals(new ResourceLocation("settlements", "settlement_flag"))) mapping.remap(SETTLEMENT_FLAG);
    }
    @SubscribeEvent public static void missingItems(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> mapping : event.getAllMappings()) {
            if (!mapping.key.getResourceDomain().equals("settlements")) continue;
            if (mapping.key.getResourcePath().equals("settlement_flag")) mapping.remap(FLAG_ITEM);
            else if (mapping.key.getResourcePath().equals("dev_tool")) mapping.remap(DEV_TOOL);
        }
    }
    @SubscribeEvent public static void missingEntities(RegistryEvent.MissingMappings<EntityEntry> event) {
        EntityEntry settler = event.getRegistry().getValue(new ResourceLocation("playersettlements", "settler"));
        if (settler == null) return;
        for (RegistryEvent.MissingMappings.Mapping<EntityEntry> mapping : event.getAllMappings())
            if (mapping.key.equals(new ResourceLocation("settlements", "settler"))) mapping.remap(settler);
    }
}
