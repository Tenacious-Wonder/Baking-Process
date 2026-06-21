package org.bakingprocess.container;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.StringIdentifiable;
import org.bakingprocess.item.BreadBoatItem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.twcore.container.ContainerType;
import org.twcore.content.Content;
import org.twcore.content.FoodContent;
import org.twcore.registry.Contents;
import org.twcore.registry.TWRegistries;

import java.util.Objects;

/**
 * 硬面包船容器类型。
 * <p>
 * 用于承载汤类内容物的硬面包船。
 * </p>
 */
public class BreadBoatContainer extends ContainerType {
    public static final String SOUP_KEY = "soup_type";

    public BreadBoatContainer(ContainerSettings settings) {
        super(settings);
    }

    @Override
    public boolean matches(ItemStack stack) {
        return stack.getItem() instanceof BreadBoatItem;
    }

    @Override
    public boolean canContain(Content content) {
        return BreadBoatSoupType.fromContent(content) != null;
    }

    @Override
    public @Nullable Content extractContent(ItemStack stack) {
        NbtComponent nbt = stack.get(DataComponentTypes.CUSTOM_DATA);

        if (nbt != null && nbt.contains(SOUP_KEY)) {
            String soupKey = nbt.copyNbt().getString(SOUP_KEY);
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
                        .apply(nbtCompound -> nbtCompound.remove(SOUP_KEY)));
            }

            return stack;
        }

        // 替换内容物
        if (canContain(content)) {
            stack.set(DataComponentTypes.CUSTOM_DATA, stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT)
                    .apply(nbtCompound -> nbtCompound.putString(SOUP_KEY, TWRegistries.CONTENT.getId(content).toString())));
        }

        return stack;
    }

    /**
     * 允许装入硬面包船的汤类型枚举。
     */
    public enum BreadBoatSoupType implements StringIdentifiable {
        BEETROOT_SOUP((FoodContent) Contents.BEETROOT_SOUP),
        MUSHROOM_STEW((FoodContent) Contents.MUSHROOM_STEW);

        private final FoodContent content;

        BreadBoatSoupType(FoodContent content) {
            if (content.isIn(Contents.SOUP)) {
                this.content = content;
            } else {
                throw new IllegalArgumentException();
            }
        }

        /**
         * 获取对应的内容物。
         * @return 对应的内容物
         */
        public FoodContent getContent() {
            return content;
        }

        @Override
        public String asString() {
            return Objects.requireNonNull(TWRegistries.CONTENT.getId(content)).getPath();
        }

        public FoodComponent getFoodComponent() {
            return this.content.getFoodComponent();
        }

        /**
         * 从内容物获取对应的汤类型。
         *
         * @param content 内容物
         * @return 对应的汤类型，如果没有则返回null
         */
        @Nullable
        public static BreadBoatContainer.BreadBoatSoupType fromContent(@Nullable Content content) {
            if (content == null) {
                return null;
            }

            for (BreadBoatSoupType type : values()) {
                if (type.content.equals(content)) {
                    return type;
                }
            }
            return null;
        }
    }
}