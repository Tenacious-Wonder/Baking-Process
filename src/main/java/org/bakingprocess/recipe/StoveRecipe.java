package org.bakingprocess.recipe;

import com.mojang.datafixers.util.Either;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.RecipeInput;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import org.bakingprocess.registry.ModRecipeSerializers;
import org.bakingprocess.registry.ModRecipeTypes;
import org.twcore.api.content.ContainerUtil;
import org.twcore.content.Content;

public class StoveRecipe implements Recipe<RecipeInput> {
    protected final Either<ItemStack, Content> input;
    protected final Either<ItemStack, Content> output;
    protected final int bakingTime;
    protected final int MaxInputCount;

    public StoveRecipe(Either<ItemStack, Content> input, Either<ItemStack, Content> output, int MaxInputCount, int bakingTime) {
        this.input = input;
        this.output = output;
        this.MaxInputCount = MaxInputCount;
        this.bakingTime = bakingTime;
    }

    public int getMaxInputCount() {
        return MaxInputCount;
    }

    @Override
    public boolean matches(RecipeInput inventory, World world) {
        ItemStack stack = inventory.getStackInSlot(0);

        return input.map(inputStack -> ItemStack.areItemsEqual(stack, inputStack),
                inputContent -> inputContent.equals(ContainerUtil.extractContent(stack)));
    }

    @Override
    public ItemStack craft(RecipeInput inventory, RegistryWrapper.WrapperLookup registryManager) {
        ItemStack stack = inventory.getStackInSlot(0);
        int count = Math.min(stack.getCount(), MaxInputCount);

        return output.map(outputStack -> outputStack.copyWithCount(count),
                outputContent -> ContainerUtil.analyze(stack)
                        .map(containerStack -> containerStack.replaceContent(outputContent))
                        .orElse(stack));
    }

    @Override
    public boolean fits(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResult(RegistryWrapper.WrapperLookup registryManager) {
        return this.output.map(outputStack -> outputStack,
                outputContent -> ItemStack.EMPTY);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.STOVE;
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipeTypes.STOVE;
    }

    /**
     * 获取烘培该配方需要的总时间，这与输入的数量有关。
     * <p>输入的数量如果超过了此配方的{@linkplain StoveRecipe#MaxInputCount}</p>，则会按照配方的最大数量处理
     * @param count 烘烤的数量
     * @return 烘烤需要的总时间
     */
    public int getBakingTimeForInput(int count) {
        if (count <= 0) {
            return bakingTime;
        }
        return bakingTime * Math.min(MaxInputCount, count);
    }

    public int getBakingTime() {
        return bakingTime;
    }

    /**
     * 获取输入。
     */
    public Either<ItemStack, Content> getInput() {
        return input;
    }

    /**
     * 获取输出。
     */
    public Either<ItemStack, Content> getOutput() {
        return output;
    }
}