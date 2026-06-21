package org.bakingprocess.integration.dfood;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.component.type.SuspiciousStewEffectsComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import org.dfood.block.entity.SuspiciousStewBlockEntity;
import org.jetbrains.annotations.Nullable;

public class CrippledSuspiciousStewBlock extends CrippledStewBlock implements BlockEntityProvider {
    public CrippledSuspiciousStewBlock(Settings settings, int maxUse, FoodComponent foodComponent, Block baseBlock) {
        super(settings, maxUse, foodComponent, baseBlock);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new SuspiciousStewBlockEntity(pos, state);
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        super.onPlaced(world, pos, state, placer, itemStack);

        BlockEntity blockEntity = world.getBlockEntity(pos);
        if (blockEntity instanceof SuspiciousStewBlockEntity suspiciousStewBlockEntity) {
            SuspiciousStewEffectsComponent stewEffects = itemStack.getOrDefault(
                    DataComponentTypes.SUSPICIOUS_STEW_EFFECTS,
                    SuspiciousStewEffectsComponent.DEFAULT
            );
            suspiciousStewBlockEntity.readCustomDataFromItem(stewEffects);
        }
    }

    @Override
    protected ActionResult tryUse(WorldAccess world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (!player.canConsume(false)) {
            return ActionResult.PASS;
        }
        if (world instanceof World) {
            BlockEntity blockEntity = world.getBlockEntity(pos);
            if (blockEntity instanceof SuspiciousStewBlockEntity suspiciousStewBlockEntity) {
                suspiciousStewBlockEntity.getEffectMap().forEach((effectId, duration) -> {
                    // 从注册表中获取 RegistryEntry<StatusEffect>
                    RegistryKey<StatusEffect> key = RegistryKey.of(Registries.STATUS_EFFECT.getKey(), effectId);
                    Registries.STATUS_EFFECT.getEntry(key).ifPresent(entry -> {
                        player.addStatusEffect(new StatusEffectInstance(entry, (duration / 4) + 1));
                    });
                });
            }
        }
        return super.tryUse(world, pos, state, player);
    }

    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        // 修复无限递归：调用父类的 onBreak
        BlockState result = super.onBreak(world, pos, state, player);
        if (!world.isClient && state.get(NUMBER_OF_USE) > 0) {
            BlockEntity blockEntity = world.getBlockEntity(pos);
            if (blockEntity instanceof SuspiciousStewBlockEntity suspiciousStewBlockEntity) {
                suspiciousStewBlockEntity.getEffectMap().forEach((effectId, duration) -> {
                    RegistryKey<StatusEffect> key = RegistryKey.of(Registries.STATUS_EFFECT.getKey(), effectId);
                    Registries.STATUS_EFFECT.getEntry(key).ifPresent(entry -> {
                        int Duration = duration / 4;
                        int numberOfEat = state.get(NUMBER_OF_USE);
                        player.addStatusEffect(new StatusEffectInstance(entry, Duration * numberOfEat));
                    });
                });
            }
        }
        return result;
    }
}