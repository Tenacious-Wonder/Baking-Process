package org.bakingprocess.block.entity;

import net.minecraft.block.BlockState;
import net.minecraft.component.ComponentChanges;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import org.dfood.block.entity.ComplexFoodBlockEntity;
import org.bakingprocess.item.FlourItem;
import org.bakingprocess.item.FlourSackItem;
import org.bakingprocess.registry.ModBlockEntityTypes;

import java.util.Optional;

/**
 * 粉尘袋方块实体，专注于粉尘袋特殊方法
 */
public class FlourSackBlockEntity extends ComplexFoodBlockEntity {
    public static final int DEFAULT_FLOUR_COLOR = 0xFFFFFF; // 默认白色

    public FlourSackBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.FLOUR_SACK, pos, state);
    }

    /**
     * 获取指定位置的粉尘颜色
     */
    public int getFlourColor(int index) {
        ItemStack sackStack = getSackStack(index);
        if (!sackStack.isEmpty()) {
            Optional<ItemStack> flourStack = FlourSackItem.getBundledStack(sackStack);
            if (flourStack.isPresent() && flourStack.get().getItem() instanceof FlourItem flourItem) {
                return flourItem.getColor();
            }
        }
        return DEFAULT_FLOUR_COLOR;
    }

    /**
     * 获取所有粉尘袋堆叠的颜色数组
     */
    public int[] getAllFlourColors() {
        int count = getComponentChangesCount();
        int[] colors = new int[count];
        for (int i = 0; i < count; i++) {
            colors[i] = getFlourColor(i);
        }
        return colors;
    }

    /**
     * 获取指定位置的粉尘袋物品堆栈
     */
    public ItemStack getSackStack(int index) {
        ComponentChanges changes = getComponentChangesAt(index);
        if (changes != null && !changes.isEmpty()) {
            // 从方块物品创建粉尘袋堆栈，并应用组件更改
            ItemStack sackItem = new ItemStack(getCachedState().getBlock().asItem());
            sackItem.applyUnvalidatedChanges(changes);
            return sackItem;
        }
        return ItemStack.EMPTY;
    }

    /**
     * 获取所有内容物（每个粉尘袋内的面粉堆栈）
     */
    public DefaultedList<ItemStack> getAllContents() {
        DefaultedList<ItemStack> contents = DefaultedList.of();
        int count = getComponentChangesCount();
        for (int i = 0; i < count; i++) {
            ItemStack sack = getSackStack(i);
            if (!sack.isEmpty()) {
                FlourSackItem.getBundledStack(sack).ifPresent(contents::add);
            }
        }
        return contents;
    }

    /**
     * 检查指定索引是否有效
     */
    public boolean isValidSackIndex(int index) {
        return index >= 0 && index < getComponentChangesCount();
    }

    /**
     * 获取粉尘袋总占用空间（所有袋内面粉总数）
     */
    public int getTotalOccupancy() {
        int total = 0;
        int count = getComponentChangesCount();
        for (int i = 0; i < count; i++) {
            ItemStack sack = getSackStack(i);
            if (!sack.isEmpty()) {
                total += FlourSackItem.getBundledStack(sack)
                        .map(ItemStack::getCount)
                        .orElse(0);
            }
        }
        return total;
    }

    /**
     * 获取最大容量（每个粉尘袋最多16个粉尘）
     */
    public int getMaxCapacity() {
        return 16 * getComponentChangesCount();
    }



    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
        return this.createNbt(registryLookup);
    }

    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }
}