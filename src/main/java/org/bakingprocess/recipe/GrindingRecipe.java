package org.bakingprocess.recipe;

import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.RecipeInput;
import net.minecraft.world.World;
import org.bakingprocess.registry.ModRecipeSerializers;
import org.bakingprocess.registry.ModRecipeTypes;

public class GrindingRecipe extends SimpleCraftRecipe {
    protected final int inputCount;
    protected final int grindingTime;

    public GrindingRecipe(Ingredient input, int inputCount, ItemStack output, int grindingTime) {
        super(input, output);
        this.inputCount = inputCount;
        this.grindingTime = grindingTime;
    }

    @Override
    public boolean matches(RecipeInput inventory, World world) {
        ItemStack stack = inventory.getStackInSlot(0);
        return this.input.test(stack) && stack.getCount() >= this.inputCount;
    }

    public int getGrindingTime() {
        return this.grindingTime;
    }

    public int getInputCount() {
        return this.inputCount;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.GRINDING;
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipeTypes.GRINDING;
    }
}