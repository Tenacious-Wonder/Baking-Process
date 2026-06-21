package org.bakingprocess.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.bakingprocess.block.entity.PotsBlockEntity;
import org.jetbrains.annotations.Nullable;
import org.twcore.api.sound.Item2BlockSounds;

public class PotsBlock extends BlockWithEntity {
    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    public static final MapCodec<PotsBlock> CODEC = createCodec(PotsBlock::new);
    public static final VoxelShape SHAPE = Block.createCuboidShape(1.0, 0.0, 1.0, 15.0, 5.0, 15.0);

    public PotsBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState()
                .with(FACING, net.minecraft.util.math.Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new PotsBlockEntity(pos, state);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        return this.getDefaultState()
                .with(FACING, ctx.getHorizontalPlayerFacing());
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(FACING)));
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos,
                              PlayerEntity player, BlockHitResult hit) {
        BlockEntity blockEntity = world.getBlockEntity(pos);
        Hand hand = player.getActiveHand();

        if (blockEntity instanceof PotsBlockEntity potsBlockEntity) {
            if (world.isClient) {
                return ActionResult.SUCCESS;
            }

            // 如果槽位不为空，优先取出物品
            if (!potsBlockEntity.getStack(0).isEmpty()) {
                ItemStack storedStack = potsBlockEntity.removeStack(0);
                player.giveItemStack(storedStack);

                BlockSoundGroup sounds = Item2BlockSounds.getSoundGroup(storedStack);
                world.playSound(null, pos,
                        sounds.getBreakSound(),
                        SoundCategory.BLOCKS, 0.5F, 1.0F);

                return ActionResult.SUCCESS;
            }

            return potsBlockEntity.tryKnead(state, world, pos, player, hand, hit);
        }

        return ActionResult.PASS;
    }
}