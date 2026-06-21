package org.bakingprocess.container;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.bakingprocess.registry.ModContents;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.twcore.container.ContainerType;
import org.twcore.content.Content;
import org.twcore.registry.TWRegistries;

public class DishesContainer extends ContainerType {
    public static final String DISHES_KEY = "dishes_type";

    public DishesContainer(ContainerSettings settings) {
        super(settings);
    }

    @Override
    public boolean matches(ItemStack stack) {
        return stack.isOf(getEmptyItem());
    }

    @Override
    public boolean canContain(Content content) {
        return content.isIn(ModContents.DISHES);
    }

    @Override
    public @Nullable Content extractContent(ItemStack stack) {
        NbtComponent nbt = stack.get(DataComponentTypes.CUSTOM_DATA);

        if (nbt != null && nbt.contains(DISHES_KEY)) {
            String soupKey = nbt.copyNbt().getString(DISHES_KEY);
            return TWRegistries.CONTENT.get(Identifier.tryParse(soupKey));
        }

        return null;
    }

    @Override
    public @NotNull ItemStack replaceContent(@NotNull ItemStack stack, @Nullable Content content) {
        validateReplace(stack, content);

        // 清空容器
        if (content == null) {
            if (stack.contains(DataComponentTypes.CUSTOM_DATA)) {
                stack.set(DataComponentTypes.CUSTOM_DATA, stack.get(DataComponentTypes.CUSTOM_DATA)
                        .apply(nbtCompound -> nbtCompound.remove(DISHES_KEY)));
            }

            return stack;
        }

        // 替换内容物
        if (canContain(content)) {
            stack.set(DataComponentTypes.CUSTOM_DATA, stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT)
                    .apply(nbtCompound -> nbtCompound.putString(DISHES_KEY, TWRegistries.CONTENT.getId(content).toString())));
        }

        return stack;
    }
}
