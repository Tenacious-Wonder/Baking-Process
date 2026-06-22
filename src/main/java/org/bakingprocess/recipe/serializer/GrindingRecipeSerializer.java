package org.bakingprocess.recipe.serializer;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.bakingprocess.recipe.GrindingRecipe;

public class GrindingRecipeSerializer implements RecipeSerializer<GrindingRecipe> {

    private static final Codec<ItemStack> RESULT_CODEC = Codec.either(
            Codec.STRING,
            ItemStack.CODEC
    ).xmap(
            either -> either.map(
                    idStr -> {
                        Identifier id = Identifier.tryParse(idStr);
                        if (id == null) throw new IllegalArgumentException("Invalid item ID: " + idStr);
                        Item item = Registries.ITEM.getOrEmpty(id)
                                .orElseThrow(() -> new IllegalArgumentException("Unknown item: " + idStr));
                        return new ItemStack(item);
                    },
                    stack -> stack
            ),
            stack -> Either.left(Registries.ITEM.getId(stack.getItem()).toString())
    );

    public static final MapCodec<GrindingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Ingredient.DISALLOW_EMPTY_CODEC.fieldOf("ingredient").forGetter(GrindingRecipe::getInput),
                    Codec.INT.optionalFieldOf("MaxInputCount", 1).forGetter(GrindingRecipe::getInputCount),
                    RESULT_CODEC.fieldOf("result").forGetter(recipe -> recipe.output),
                    Codec.INT.optionalFieldOf("grindingTime", 200).forGetter(GrindingRecipe::getGrindingTime)
            ).apply(instance, GrindingRecipe::new)
    );

    public static final PacketCodec<RegistryByteBuf, GrindingRecipe> PACKET_CODEC =
            PacketCodec.of(GrindingRecipeSerializer::encode, GrindingRecipeSerializer::decode);

    private static void encode(GrindingRecipe recipe, RegistryByteBuf buf) {
        Ingredient.PACKET_CODEC.encode(buf, recipe.getInput());
        ItemStack.PACKET_CODEC.encode(buf, recipe.output);
        buf.writeVarInt(recipe.getInputCount());
        buf.writeVarInt(recipe.getGrindingTime());
    }

    private static GrindingRecipe decode(RegistryByteBuf buf) {
        Ingredient input = Ingredient.PACKET_CODEC.decode(buf);
        ItemStack output = ItemStack.PACKET_CODEC.decode(buf);
        int inputCount = buf.readVarInt();
        int grindingTime = buf.readVarInt();
        return new GrindingRecipe(input, inputCount, output, grindingTime);
    }

    @Override
    public MapCodec<GrindingRecipe> codec() {
        return CODEC;
    }

    @Override
    public PacketCodec<RegistryByteBuf, GrindingRecipe> packetCodec() {
        return PACKET_CODEC;
    }
}