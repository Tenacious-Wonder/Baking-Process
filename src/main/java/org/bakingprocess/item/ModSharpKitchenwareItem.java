package org.bakingprocess.item;

import com.google.common.base.Suppliers;
import net.minecraft.block.Block;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.resource.featuretoggle.FeatureSet;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import org.dfood.item.HaveBlock;
import org.dfood.util.DFoodUtils;
import org.bakingprocess.registry.ModItems;

import java.util.List;
import java.util.function.Supplier;

/**
 * 表示可以作为武器的锋利厨具
 */
public class ModSharpKitchenwareItem extends SwordItem implements HaveBlock {
    protected final Block block;

    public ModSharpKitchenwareItem(Block block, Settings settings, SpatulaMaterials materials) {
        super(materials, settings);
        this.block = block;
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        Item item = context.getStack().getItem();
        // 仅当父类方法失败时才尝试放置方块
        if (super.useOnBlock(context) != ActionResult.PASS || (player != null && !player.isSneaking() && DFoodUtils.isModFoodItem(item))){
            return ActionResult.PASS;
        }
        ActionResult actionResult = this.place(new ItemPlacementContext(context));
        if (!actionResult.isAccepted()) {
            ActionResult actionResult2 = this.use(context.getWorld(), context.getPlayer(), context.getHand()).getResult();
            return actionResult2 == ActionResult.CONSUME ? ActionResult.CONSUME_PARTIAL : actionResult2;
        } else {
            return actionResult;
        }
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        this.getBlock().appendTooltip(stack, context, tooltip, type);
    }

    @Override
    public Block getBlock() {
        return this.block;
    }

    @Override
    public boolean canBeNested() {
        return !(this.block instanceof ShulkerBoxBlock);
    }

    @Override
    public FeatureSet getRequiredFeatures() {
        return this.getBlock().getRequiredFeatures();
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (stack.getItem() == ModItems.KITCHEN_KNIFE) {
            stack.damage(1, attacker, EquipmentSlot.MAINHAND);
            return true;
        }

        return super.postHit(stack, target, attacker);
    }

    public enum SpatulaMaterials implements ToolMaterial {
        KITCHEN_KNIFE(BlockTags.INCORRECT_FOR_IRON_TOOL, 1400, 1.0F, 1, 5, () -> Ingredient.ofItems(Items.IRON_INGOT)),
        BREAD_SPATULA(BlockTags.INCORRECT_FOR_IRON_TOOL, 100, -3.5F, 4, 14, () -> Ingredient.ofItems(Items.IRON_INGOT));

        private final TagKey<Block> inverseTag;
        private final int itemDurability;
        private final float miningSpeed;
        private final float attackDamage;
        private final int enchantAbility;
        private final Supplier<Ingredient> repairIngredient;

        SpatulaMaterials(final TagKey<Block> inverseTag,
                         final int itemDurability,
                         final float miningSpeed,
                         final float attackDamage,
                         final int enchantAbility,
                         final Supplier<Ingredient> repairIngredient) {
            this.inverseTag = inverseTag;
            this.itemDurability = itemDurability;
            this.miningSpeed = miningSpeed;
            this.attackDamage = attackDamage;
            this.enchantAbility = enchantAbility;
            this.repairIngredient = Suppliers.memoize(repairIngredient::get);
        }

        @Override
        public int getDurability() {
            return this.itemDurability;
        }

        @Override
        public float getMiningSpeedMultiplier() {
            return this.miningSpeed;
        }

        @Override
        public float getAttackDamage() {
            return this.attackDamage;
        }

        @Override
        public TagKey<Block> getInverseTag() {
            return this.inverseTag;
        }

        @Override
        public int getEnchantability() {
            return this.enchantAbility;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return this.repairIngredient.get();
        }
    }
}
