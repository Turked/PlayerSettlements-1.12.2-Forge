package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.features.EntitySettler;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent.MissingMappings;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;

/** Exercises Forge's actual missing-mapping objects without loading a saved world. */
public final class RegistryRenameVerification {
    private static int checks;
    private RegistryRenameVerification() { }

    public static void run() {
        checks = 0;
        Bootstrap.register();
        IForgeRegistry<Block> blocks = registry(Block.class, RegistryHandler.SETTLEMENT_FLAG);
        MissingMappings.Mapping<Block> flagBlock = mapping(blocks, "settlements:settlement_flag");
        MissingMappings.Mapping<Block> otherBlock = mapping(blocks, "anothermod:settlement_flag");
        MissingMappings.Mapping<Block> unknownBlock = mapping(blocks, "settlements:unknown");
        RegistryHandler.missingBlocks(new MissingMappings<>(new ResourceLocation("minecraft:blocks"), blocks,
                Arrays.asList(flagBlock, otherBlock, unknownBlock)));
        remapped(flagBlock, RegistryHandler.SETTLEMENT_FLAG, "Legacy placed flags remap to the renamed block");
        untouched(otherBlock, "Another mod's block remains untouched");
        untouched(unknownBlock, "Unknown legacy blocks remain visible to Forge");

        IForgeRegistry<Item> items = registry(Item.class, RegistryHandler.FLAG_ITEM, RegistryHandler.DEV_TOOL);
        MissingMappings.Mapping<Item> flagItem = mapping(items, "settlements:settlement_flag");
        MissingMappings.Mapping<Item> devTool = mapping(items, "settlements:dev_tool");
        MissingMappings.Mapping<Item> otherItem = mapping(items, "anothermod:dev_tool");
        MissingMappings.Mapping<Item> unknownItem = mapping(items, "settlements:unknown");
        RegistryHandler.missingItems(new MissingMappings<>(new ResourceLocation("minecraft:items"), items,
                Arrays.asList(flagItem, devTool, otherItem, unknownItem)));
        remapped(flagItem, RegistryHandler.FLAG_ITEM, "Legacy inventory flags remap to the renamed item");
        remapped(devTool, RegistryHandler.DEV_TOOL, "Legacy developer tools remap to the renamed item");
        untouched(otherItem, "Another mod's item remains untouched");
        untouched(unknownItem, "Unknown legacy items remain visible to Forge");

        EntityEntry settler = new EntityEntry(EntitySettler.class, "settler")
                .setRegistryName(new ResourceLocation("playersettlements:settler"));
        IForgeRegistry<EntityEntry> entities = registry(EntityEntry.class, settler);
        MissingMappings.Mapping<EntityEntry> legacySettler = mapping(entities, "settlements:settler");
        MissingMappings.Mapping<EntityEntry> otherEntity = mapping(entities, "anothermod:settler");
        MissingMappings.Mapping<EntityEntry> unknownEntity = mapping(entities, "settlements:unknown");
        RegistryHandler.missingEntities(new MissingMappings<>(new ResourceLocation("minecraft:entities"), entities,
                Arrays.asList(legacySettler, otherEntity, unknownEntity)));
        remapped(legacySettler, settler, "Legacy settlers remap to the renamed entity");
        untouched(otherEntity, "Another mod's entity remains untouched");
        untouched(unknownEntity, "Unknown legacy entities remain visible to Forge");

        IForgeRegistry<EntityEntry> emptyEntities = registry(EntityEntry.class);
        MissingMappings.Mapping<EntityEntry> unavailableSettler = mapping(emptyEntities, "settlements:settler");
        RegistryHandler.missingEntities(new MissingMappings<>(new ResourceLocation("minecraft:entities"), emptyEntities,
                Collections.singletonList(unavailableSettler)));
        untouched(unavailableSettler, "An unavailable entity target does not suppress the missing mapping");
        net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> flags = net.minecraft.util.NonNullList.create();
        RegistryHandler.FLAG_ITEM.getSubItems(net.minecraft.creativetab.CreativeTabs.SEARCH, flags);
        check(flags.size() == 2 && flags.stream().noneMatch(net.minecraft.item.ItemStack::hasTagCompound),
                "Creative and recipe search publish one clean stack per flag subtype");
        check(flags.stream().filter(com.MechGaming.playersettlements.item.FlagItem::isWorldVariant).count() == 1
                        && com.MechGaming.playersettlements.item.FlagItem.worldStack(RegistryHandler.FLAG_ITEM).getMetadata() == 1,
                "World flags use their own metadata without NBT");
        check(RegistryHandler.DEV_TOOL.getCreativeTabs().length == 0,
                "Developer tool is omitted from creative and JEI enumeration");
        net.minecraft.block.Block outpost = RegistryHandler.OUTPOST_FLAG;
        check(outpost.isBed(outpost.getDefaultState(), null, net.minecraft.util.math.BlockPos.ORIGIN, null)
                        && !outpost.isBedFoot(null, net.minecraft.util.math.BlockPos.ORIGIN),
                "The single Outpost block is a Forge bed with no foot block");
        System.out.println("Passed " + checks + " registry rename checks.");
    }

    private static <T extends IForgeRegistryEntry<T>> MissingMappings.Mapping<T> mapping(IForgeRegistry<T> registry, String key) {
        return new MissingMappings.Mapping<>(registry, registry, new ResourceLocation(key), 1);
    }

    @SafeVarargs
    @SuppressWarnings("unchecked")
    private static <T extends IForgeRegistryEntry<T>> IForgeRegistry<T> registry(Class<T> type, T... entries) {
        Map<ResourceLocation, T> values = new LinkedHashMap<>();
        for (T entry : entries) values.put(entry.getRegistryName(), entry);
        return (IForgeRegistry<T>) Proxy.newProxyInstance(IForgeRegistry.class.getClassLoader(), new Class<?>[]{IForgeRegistry.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getRegistrySuperType": return type;
                        case "getValue": return values.get(args[0]);
                        case "getKey":
                            for (Map.Entry<ResourceLocation, T> entry : values.entrySet())
                                if (entry.getValue() == args[0]) return entry.getKey();
                            return null;
                        default: throw new AssertionError("Unexpected registry operation: " + method.getName());
                    }
                });
    }

    private static <T extends IForgeRegistryEntry<T>> void remapped(MissingMappings.Mapping<T> mapping, T target, String message) {
        check(mapping.getAction() == MissingMappings.Action.REMAP && mapping.getTarget() == target, message);
    }
    private static <T extends IForgeRegistryEntry<T>> void untouched(MissingMappings.Mapping<T> mapping, String message) {
        check(mapping.getAction() == MissingMappings.Action.DEFAULT && mapping.getTarget() == null, message);
    }
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
