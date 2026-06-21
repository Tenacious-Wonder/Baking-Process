package org.bakingprocess.recipe.serializer;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.bakingprocess.recipe.StoveRecipe;
import org.twcore.content.Content;
import org.twcore.registry.TWRegistries;

import java.util.Objects;

public class StoveRecipeSerializer implements RecipeSerializer<StoveRecipe> {

    private static final Codec<Either<ItemStack, Content>> COMPONENT_CODEC =
            Codec.STRING.comapFlatMap(
                    s -> {
                        try {
                            return DataResult.success(parseComponentFromString(s));
                        } catch (Exception e) {
                            return DataResult.error(() -> "Invalid component string: " + s + " (" + e.getMessage() + ")");
                        }
                    },
                    StoveRecipeSerializer::componentToString
            );

    public static final MapCodec<StoveRecipe> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    COMPONENT_CODEC.fieldOf("ingredient").forGetter(StoveRecipe::getInput),
                    COMPONENT_CODEC.fieldOf("result").forGetter(StoveRecipe::getOutput),
                    Codec.INT.optionalFieldOf("MaxInputCount", 1).forGetter(StoveRecipe::getMaxInputCount),
                    Codec.INT.optionalFieldOf("stoveTime", 200).forGetter(StoveRecipe::getBakingTime)
            ).apply(instance, StoveRecipe::new)
    );

    public static final PacketCodec<RegistryByteBuf, StoveRecipe> PACKET_CODEC =
            PacketCodec.of(StoveRecipeSerializer::encode, StoveRecipeSerializer::decode);

    private static void encode(StoveRecipe recipe, RegistryByteBuf buf) {
        buf.writeString(componentToString(recipe.getInput()));
        buf.writeString(componentToString(recipe.getOutput()));
        buf.writeInt(recipe.getMaxInputCount());
        buf.writeVarInt(recipe.getBakingTime());
    }

    private static StoveRecipe decode(RegistryByteBuf buf) {
        Either<ItemStack, Content> input = parseComponentFromString(buf.readString());
        Either<ItemStack, Content> output = parseComponentFromString(buf.readString());
        int maxInputCount = buf.readInt();
        int bakingTime = buf.readVarInt();
        return new StoveRecipe(input, output, maxInputCount, bakingTime);
    }

    @Override
    public MapCodec<StoveRecipe> codec() {
        return CODEC;
    }

    @Override
    public PacketCodec<RegistryByteBuf, StoveRecipe> packetCodec() {
        return PACKET_CODEC;
    }

    /** 将 Either<ItemStack, Content> 转换为 "item|..." 或 "content|..." 字符串 */
    private static String componentToString(Either<ItemStack, Content> component) {
        return component.map(
                stack -> "item|" + Registries.ITEM.getId(stack.getItem()),
                content -> "content|" + TWRegistries.CONTENT.getId(content)
        );
    }

    /** 从 "type|value" 或纯 "value" 字符串解析组件 */
    private static Either<ItemStack, Content> parseComponentFromString(String s) {
        Objects.requireNonNull(s, "Input string cannot be null");
        s = s.trim();

        if (!s.contains("|")) {
            return parseItemStack(s);
        }

        String[] parts = s.split("\\|", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Invalid format: '" + s + "'");
        }

        return switch (parts[0].trim().toLowerCase()) {
            case "item"    -> parseItemStack(parts[1].trim());
            case "content" -> parseContent(parts[1].trim());
            default        -> throw new IllegalArgumentException("Unknown type: '" + parts[0] + "'");
        };
    }

    private static Either<ItemStack, Content> parseItemStack(String itemId) {
        Identifier id = Identifier.tryParse(itemId);
        if (id == null) throw new IllegalArgumentException("Invalid item ID: " + itemId);
        Item item = Registries.ITEM.getOrEmpty(id)
                .orElseThrow(() -> new IllegalArgumentException("Item not found: " + itemId));
        return Either.left(new ItemStack(item));
    }

    private static Either<ItemStack, Content> parseContent(String contentId) {
        Identifier id = Identifier.tryParse(contentId);
        if (id == null) throw new IllegalArgumentException("Invalid content ID: " + contentId);
        Content content = TWRegistries.CONTENT.get(id);
        if (content == null) throw new IllegalArgumentException("Content not found: " + contentId);
        return Either.right(content);
    }
}