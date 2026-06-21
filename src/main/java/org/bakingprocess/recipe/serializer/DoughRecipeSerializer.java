package org.bakingprocess.recipe.serializer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.util.Identifier;
import org.bakingprocess.item.FlourItem;
import org.bakingprocess.recipe.DoughRecipe;
import org.twcore.content.Content;
import org.twcore.registry.TWRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * <h1>面团配方序列化器</h1>
 *
 * <ul>
 *   <li>支持面粉类型（FlourType）到数量的映射</li>
 *   <li>支持液体内容物（Content）到数量的映射</li>
 *   <li>支持额外物品的数组格式和旧格式</li>
 *   <li>自动合并相同物品的数量</li>
 * </ul>
 *
 * <h2>JSON格式示例</h2>
 * <pre>{@code
 * {
 *   "type": "baking_process:dough_making",
 *   "output": {"item": "baking_process:dough", "count": 1},
 *   "flours": {
 *     "wheat": 2,
 *     "rice": 1
 *   },
 *   "liquids": {
 *     "baking_process:water": 1,
 *     "baking_process:milk": 2
 *   },
 *   "extra_items": {
 *     "items": [
 *       {"item": "minecraft:sugar", "count": 1},
 *       {"item": "minecraft:egg", "count": 2}
 *     ]
 *   }
 * }
 * }</pre>
 *
 * <h2>字段说明</h2>
 * <table border="1">
 *   <tr><th>字段</th><th>类型</th><th>必选</th><th>描述</th></tr>
 *   <tr><td>output</td><td>object</td><td>是</td><td>输出物品，包含item和count字段</td></tr>
 *   <tr><td>flours</td><td>object</td><td>是</td><td>面粉要求，键为面粉类型，值为数量</td></tr>
 *   <tr><td>liquids</td><td>object</td><td>是</td><td>液体要求，键为内容物标识符，值为数量（单位数）</td></tr>
 *   <tr><td>extra_items</td><td>object</td><td>否</td><td>额外物品要求，推荐使用items数组格式</td></tr>
 * </table>
 *
 * @see DoughRecipe
 * @see RecipeSerializer
 * @see FlourItem.FlourType
 */
public class DoughRecipeSerializer implements RecipeSerializer<DoughRecipe> {

    /** FlourType 的 Codec：通过字符串 id 转换 */
    private static final Codec<FlourItem.FlourType> FLOUR_TYPE_CODEC =
            Codec.STRING.xmap(FlourItem.FlourType::fromId, FlourItem.FlourType::asString);

    /** Content 的 Codec：通过标识符从注册表获取 */
    private static final Codec<Content> CONTENT_CODEC =
            Identifier.CODEC.xmap(
                    id -> {
                        Content content = TWRegistries.CONTENT.get(id);
                        if (content == null) {
                            throw new IllegalArgumentException("Unknown content: " + id);
                        }
                        return content;
                    },
                    content -> TWRegistries.CONTENT.getId(content)
            );

    /** Map<FlourType, Integer> 的 Codec */
    private static final Codec<Map<FlourItem.FlourType, Integer>> FLOUR_MAP_CODEC =
            Codec.unboundedMap(FLOUR_TYPE_CODEC, Codec.INT).xmap(HashMap::new, HashMap::new);

    /** Map<Content, Integer> 的 Codec */
    private static final Codec<Map<Content, Integer>> LIQUID_MAP_CODEC =
            Codec.unboundedMap(CONTENT_CODEC, Codec.INT).xmap(HashMap::new, HashMap::new);

    /** Map<Ingredient, Integer> 的 Codec */
    private static final Codec<Map<Ingredient, Integer>> EXTRA_MAP_CODEC =
            Codec.unboundedMap(Ingredient.DISALLOW_EMPTY_CODEC, Codec.INT).xmap(HashMap::new, HashMap::new);

    // ---------- 主配方 Codec ----------

    public static final MapCodec<DoughRecipe> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    ItemStack.CODEC.fieldOf("output").forGetter(DoughRecipe::getOutput),

                    FLOUR_MAP_CODEC.fieldOf("flours").forGetter(DoughRecipe::getFlourRequirements),

                    LIQUID_MAP_CODEC.fieldOf("liquids").forGetter(DoughRecipe::getLiquidRequirements),

                    EXTRA_MAP_CODEC.optionalFieldOf("extra_items", Map.of())
                            .forGetter(DoughRecipe::getExtraRequirements)
            ).apply(instance, DoughRecipe::new)
    );

    public static final PacketCodec<RegistryByteBuf, DoughRecipe> PACKET_CODEC =
            PacketCodec.of(DoughRecipeSerializer::encode, DoughRecipeSerializer::decode);

    private static void encode(DoughRecipe recipe, RegistryByteBuf buf) {
        // 1. 输出物品
        ItemStack.PACKET_CODEC.encode(buf, recipe.getResult(null));

        // 2. 面粉要求
        Map<FlourItem.FlourType, Integer> flours = recipe.getFlourRequirements();
        buf.writeVarInt(flours.size());
        for (var entry : flours.entrySet()) {
            buf.writeEnumConstant(entry.getKey());
            buf.writeVarInt(entry.getValue());
        }

        // 3. 液体要求
        Map<Content, Integer> liquids = recipe.getLiquidRequirements();
        buf.writeVarInt(liquids.size());
        for (var entry : liquids.entrySet()) {
            buf.writeIdentifier(TWRegistries.CONTENT.getId(entry.getKey()));
            buf.writeVarInt(entry.getValue());
        }

        // 4. 额外物品要求（使用 Ingredient.PACKET_CODEC 完整序列化）
        Map<Ingredient, Integer> extras = recipe.getExtraRequirements();
        buf.writeVarInt(extras.size());
        for (var entry : extras.entrySet()) {
            Ingredient.PACKET_CODEC.encode(buf, entry.getKey());
            buf.writeVarInt(entry.getValue());
        }
    }

    private static DoughRecipe decode(RegistryByteBuf buf) {
        // 1. 输出物品
        ItemStack output = ItemStack.PACKET_CODEC.decode(buf);

        // 2. 面粉要求
        int flourCount = buf.readVarInt();
        Map<FlourItem.FlourType, Integer> flours = new HashMap<>(flourCount);
        for (int i = 0; i < flourCount; i++) {
            FlourItem.FlourType type = buf.readEnumConstant(FlourItem.FlourType.class);
            int count = buf.readVarInt();
            flours.put(type, count);
        }

        // 3. 液体要求
        int liquidCount = buf.readVarInt();
        Map<Content, Integer> liquids = new HashMap<>(liquidCount);
        for (int i = 0; i < liquidCount; i++) {
            Identifier id = buf.readIdentifier();
            int count = buf.readVarInt();
            Content content = TWRegistries.CONTENT.get(id);
            // 忽略无效 content，保持与原逻辑一致（原代码直接跳过）
            if (content != null) {
                liquids.put(content, count);
            }
        }

        // 4. 额外物品要求
        int extraCount = buf.readVarInt();
        Map<Ingredient, Integer> extras = new HashMap<>(extraCount);
        for (int i = 0; i < extraCount; i++) {
            Ingredient ingredient = Ingredient.PACKET_CODEC.decode(buf);
            int count = buf.readVarInt();
            extras.put(ingredient, count);
        }

        return new DoughRecipe(output, flours, liquids, extras);
    }

    @Override
    public MapCodec<DoughRecipe> codec() {
        return CODEC;
    }

    @Override
    public PacketCodec<RegistryByteBuf, DoughRecipe> packetCodec() {
        return PACKET_CODEC;
    }
}