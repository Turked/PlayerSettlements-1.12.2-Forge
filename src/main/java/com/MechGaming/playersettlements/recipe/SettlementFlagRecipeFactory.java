package com.MechGaming.playersettlements.recipe;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.google.gson.JsonObject;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.crafting.IRecipeFactory;
import net.minecraftforge.common.crafting.JsonContext;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.registries.IForgeRegistryEntry;

public final class SettlementFlagRecipeFactory implements IRecipeFactory {
    @Override public IRecipe parse(JsonContext context, JsonObject json) {
        return new RegularFlagRecipe(ShapedRecipes.deserialize(json));
    }

    private static final class RegularFlagRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IShapedRecipe {
        private final ShapedRecipes recipe;

        private RegularFlagRecipe(ShapedRecipes recipe) { this.recipe = recipe; }

        @Override public boolean matches(InventoryCrafting inventory, World world) {
            boolean worldOnly = world.isRemote && PlayerSettlements.PROXY != null
                    ? PlayerSettlements.PROXY.isWorldOnlyForRecipes() : SettlementConfig.onlyWorldMode();
            return !worldOnly && recipe.matches(inventory, world);
        }

        @Override public ItemStack getCraftingResult(InventoryCrafting inventory) { return recipe.getCraftingResult(inventory); }
        @Override public boolean canFit(int width, int height) { return recipe.canFit(width, height); }
        @Override public ItemStack getRecipeOutput() { return recipe.getRecipeOutput(); }
        @Override public NonNullList<Ingredient> getIngredients() { return recipe.getIngredients(); }
        @Override public NonNullList<ItemStack> getRemainingItems(InventoryCrafting inventory) { return recipe.getRemainingItems(inventory); }
        @Override public String getGroup() { return recipe.getGroup(); }
        @Override public int getRecipeWidth() { return recipe.getRecipeWidth(); }
        @Override public int getRecipeHeight() { return recipe.getRecipeHeight(); }
    }
}
