package org.bakingprocess.recipe;

import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.RecipeInput;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.world.World;
import org.bakingprocess.registry.ModRecipeSerializers;
import org.bakingprocess.registry.ModRecipeTypes;

import java.util.Map;

/**
 * 支持多步骤切割的切菜配方
 */
public class CutRecipe implements Recipe<RecipeInput> {
    private final Ingredient input;
    private final int totalCuts;
    private final Map<Integer, DefaultedList<ItemStack>> cutStateMap;
    private final DefaultedList<ItemStack> defaultState;

    public CutRecipe(Ingredient input, int totalCuts,
                     Map<Integer, DefaultedList<ItemStack>> cutStateMap,
                     DefaultedList<ItemStack> defaultState) {
        this.input = input;
        this.totalCuts = totalCuts;
        this.cutStateMap = cutStateMap;
        this.defaultState = defaultState;
    }

    @Override
    public boolean matches(RecipeInput inventory, World world) {
        // 只检查主槽位（索引0）
        return input.test(inventory.getStackInSlot(0));
    }

    @Override
    public ItemStack craft(RecipeInput input, RegistryWrapper.WrapperLookup registryManager) {
        DefaultedList<ItemStack> finalState = getCutState(totalCuts);
        if (!finalState.isEmpty() && !finalState.get(0).isEmpty()) {
            return finalState.get(0).copy();
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean fits(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResult(RegistryWrapper.WrapperLookup registryManager) {
        DefaultedList<ItemStack> finalState = getCutState(totalCuts);
        if (!finalState.isEmpty() && !finalState.get(0).isEmpty()) {
            return finalState.get(0).copy();
        }
        return ItemStack.EMPTY;
    }

    public ItemStack getOutput() {
        DefaultedList<ItemStack> finalState = getCutState(totalCuts);
        if (!finalState.isEmpty() && !finalState.get(0).isEmpty()) {
            return finalState.get(0).copy();
        }
        return ItemStack.EMPTY;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.CUT;
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipeTypes.CUT;
    }

    public Ingredient getInput() {
        return input;
    }

    public int getTotalCuts() {
        return totalCuts;
    }

    public DefaultedList<ItemStack> getCutState(int cutIndex) {
        return cutStateMap.getOrDefault(cutIndex, defaultState);
    }

    public DefaultedList<ItemStack> getDefaultState() {
        return defaultState;
    }

    public Map<Integer, DefaultedList<ItemStack>> getCutStateMap() {
        return cutStateMap;
    }

    @Override
    public DefaultedList<Ingredient> getIngredients() {
        DefaultedList<Ingredient> ingredients = DefaultedList.of();
        ingredients.add(input);
        return ingredients;
    }

    /**
     * 获取完成切割后的输出数量
     */
    public int getOutputCount() {
        DefaultedList<ItemStack> finalState = getCutState(totalCuts);
        if (!finalState.isEmpty() && !finalState.get(0).isEmpty()) {
            return finalState.get(0).getCount();
        }
        return 0;
    }
}