package org.bakingprocess.block.entity;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.pattern.BlockPattern;
import net.minecraft.block.pattern.CachedBlockPosition;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SidedInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.recipe.*;
import net.minecraft.recipe.input.RecipeInput;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.bakingprocess.BakingProcess;
import org.bakingprocess.block.CombustionFirewoodBlock;
import org.bakingprocess.block.FirewoodBlock;
import org.bakingprocess.block.HeatResistantSlateBlock;
import org.bakingprocess.item.ModSharpKitchenwareItem;
import org.bakingprocess.recipe.StoveRecipe;
import org.bakingprocess.registry.ModBlockEntityTypes;
import org.bakingprocess.registry.ModRecipeTypes;
import org.bakingprocess.util.BakingProcessUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.twcore.api.block.UpPlaceBlockEntity;
import org.twcore.api.blockpile.*;
import org.twcore.blockpile.*;

import java.util.*;

public class HeatResistantSlateBlockPileEntity extends UpPlaceBlockEntity implements CubeBlockPileEntity, SidedInventory, RecipeUnlocker, RecipeInputProvider {
    protected static final int MIN_CHECK_INTERVAL = 10;
    protected static final String PILE_REF_KEY = "CubeBlockPileRef";
    protected static final double INPUT_OFFSET_Y = 0.1;
    protected static final int MIN_BAKING_TIME = 100; // 最小烘烤时间
    protected static final Logger LOGGER = BakingProcess.LOGGER;

    protected CubeBlockPileReference cubeBlockPileRef;
    @Nullable
    protected BlockPattern.Result currentStoveResult;
    @Nullable
    protected Direction resultDirection;
    protected int stoveStructureType = -1;
    protected boolean isValidStove = false;
    protected NbtCompound refNbt;

    protected Set<BlockPos> firewoodPos = new HashSet<>(); // 绑定的柴火堆位置集合
    protected Set<CombustionFirewoodBlockEntity> firewoodEntities = new HashSet<>(); // 缓存的柴火堆方块实体集合

    /**@see HeatResistantSlateBlockPileEntity#getBakingSpeed() */
    protected int bakingTime;
    protected int bakingTimeTotal;

    protected final Object2IntOpenHashMap<Identifier> recipesUsed = new Object2IntOpenHashMap<>();
    protected final RecipeManager.MatchGetter<RecipeInput, StoveRecipe> matchGetter;
    @Nullable
    protected RecipeEntry<?> lastRecipe;

    public int age;
    protected int lastCheckTime = 0;

    public HeatResistantSlateBlockPileEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.HEAT_RESISTANT_SLATE, pos, state, 1);
        this.matchGetter = RecipeManager.createCachedMatchGetter(ModRecipeTypes.STOVE);
        this.bakingTime = 0;
        this.bakingTimeTotal = 0;
    }

    @Override
    public void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);

        // 保存多方块引用信息
        if (cubeBlockPileRef != null && !cubeBlockPileRef.isDisposed()) {
            nbt.put(PILE_REF_KEY, cubeBlockPileRef.toNbt());
        }

        nbt.putBoolean("IsStoveValid", isValidStove);
        nbt.putInt("StoveStructureType", stoveStructureType);

        // 保存柴火堆位置集合
        if (!firewoodPos.isEmpty()) {
            NbtList firewoodList = new NbtList();
            for (BlockPos pos : firewoodPos) {
                firewoodList.add(BakingProcessUtils.serializeBlockPos(pos));
            }
            nbt.put("FirewoodPositions", firewoodList);
        }

        if (resultDirection != null) {
            nbt.putString("resultDirection", resultDirection.asString());
        }

        // 保存烘烤进度
        nbt.putInt("BakingTime", bakingTime);
        nbt.putInt("BakingTimeTotal", bakingTimeTotal);
    }

    @Override
    public void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);

        // 保存nbt数据用于重建引用
        if (nbt.contains(PILE_REF_KEY)) {
            this.refNbt = nbt.getCompound(PILE_REF_KEY);
        }

        // 只在服务端重建功能性的CubeBlockPileReference
        if (world != null && !world.isClient) {
            if (this.refNbt != null) {
                CubeBlockPileReference ref = ServerCubeBlockPileReference.fromNbt(world, refNbt);
                if (ref != null) {
                    this.cubeBlockPileRef = ref;
                }
            }
        } else {
            // 在客户端，只重建显示信息
            if (this.refNbt != null) {
                this.cubeBlockPileRef = new ClientCubeBlockPileReference(refNbt);
            }
        }

        this.isValidStove = nbt.getBoolean("IsStoveValid");
        this.stoveStructureType = nbt.getInt("StoveStructureType");

        // 读取柴火堆位置集合
        firewoodPos.clear();
        if (nbt.contains("FirewoodPositions")) {
            NbtList firewoodList = nbt.getList("FirewoodPositions", 10);
            for (int i = 0; i < firewoodList.size(); i++) {
                NbtCompound posTag = firewoodList.getCompound(i);
                BlockPos pos = BakingProcessUtils.deserializeBlockPos(posTag);
                if (pos != null) {
                    firewoodPos.add(pos);
                }
            }
        }

        if (nbt.contains("resultDirection")){
            resultDirection = Direction.byName(nbt.getString("resultDirection"));
        }

        // 读取烘烤进度
        bakingTime = nbt.getInt("BakingTime");
        bakingTimeTotal = nbt.getInt("BakingTimeTotal");
    }

    @Override
    public VoxelShape getContentShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return getBlockShape(this.getInventoryBlockState(), world, pos);
    }

    private VoxelShape getBlockShape(BlockState blockState, BlockView world, BlockPos pos) {
        Block block = blockState.getBlock();

        if (block == Blocks.AIR) {
            return VoxelShapes.empty();
        }

        VoxelShape shape = block.getDefaultState().getOutlineShape(world, pos);

        return shape.offset(0.0, INPUT_OFFSET_Y, 0.0);
    }

    @Override
    public boolean isValidItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }

        Inventory tempInventory = new SimpleInventory(stack);
        return this.matchGetter.getFirstMatch(BakingProcessUtils.createRecipeInput(tempInventory), this.world).isPresent();
    }

    @Override
    public Result tryAddItem(ItemStack stack, BlockHitResult hit) {
        if (stack.isEmpty() || !isValidItem(stack)) {
            return Result.of(ActionResult.PASS);
        }

        // 尝试放置的新堆栈
        ItemStack newStack = stack.copy();

        // 直接放置物品
        int maxCount = getMaxInputCount(newStack);
        if (isEmpty() && maxCount != 0) {
            newStack.setCount(Math.min(newStack.getCount(), maxCount));
            this.setStack(0, newStack);
            this.markDirtyAndSync();
            return Result.of(newStack, ActionResult.SUCCESS);
        }
        return Result.of(ActionResult.PASS);
    }

    @Override
    public void onPlace(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit, ItemStack placeStack, List<ItemStack> itemStacks) {
        playSound(world, pos, placeStack, true);

        if (!player.isCreative()) {
            placeStack.decrement(getStack(0).getCount());
        }
    }

    @Override
    public Result tryFetchItem(PlayerEntity player, BlockHitResult hit) {
        ItemStack contentStack = this.getStack(0);

        if (contentStack.isEmpty()) {
            return Result.of(ActionResult.PASS);
        }

        // 普通物品的取出逻辑
        if (!player.isCreative() && !player.giveItemStack(contentStack)) {
            player.dropItem(contentStack, false);
        }

        this.setStack(0, ItemStack.EMPTY);

        this.markDirtyAndSync();
        return Result.of(contentStack.copy(), ActionResult.SUCCESS);
    }

    @Override
    public void onFetch(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit, List<ItemStack> fetchStacks) {
        super.onFetch(state, world, pos, player, hand, hit, fetchStacks);
        ItemStack handStack = player.getStackInHand(hand);

        if (handStack.getItem() instanceof ModSharpKitchenwareItem){
            handStack.damage(1, player, LivingEntity.getSlotForHand(hand));
        }
    }

    /**
     * 获取当前物品栏中的物品对应的方块状态
     * @return 物品对应的方块状态
     */
    public BlockState getInventoryBlockState() {
        ItemStack stack = this.inventory.get(0);
        Direction facing = Direction.EAST;

        if (resultDirection != null){
            facing = this.resultDirection;
        }
        return BakingProcessUtils.createCountBlockstate(stack, facing);
    }

    /**
     * 设置多方块引用，并标记需要同步
     */
    @Override
    public void setCubeBlockPileReference(@Nullable CubeBlockPileReference ref) {
        // 客户端不允许直接设置引用
        if (world != null && (world.isClient || ref instanceof ClientCubeBlockPileReference)) {
            return;
        }

        // 先清理旧的引用
        if (this.cubeBlockPileRef != null) {
            this.cubeBlockPileRef.dispose();
        }

        this.cubeBlockPileRef = ref;

        // 重置结构检查状态
        this.currentStoveResult = null;
        this.stoveStructureType = -1;
        this.isValidStove = false;

        // 标记需要保存和同步
        this.markDirty();

        if (world != null) {
            // 通知客户端更新
            world.updateListeners(pos, getCachedState(), getCachedState(), 3);
        }
    }

    /**
     * 获取多方块引用
     */
    @Nullable
    @Override
    public CubeBlockPileReference getCubeBlockPileReference() {
        return cubeBlockPileRef;
    }

    @Override
    public BlockPos getCubeBlockPilePos() {
        return this.pos;
    }

    /**
     * 检查是否为多方块结构的主方块
     */
    public boolean isMasterBlock() {
        return cubeBlockPileRef != null && cubeBlockPileRef.isMasterBlock();
    }

    @Override
    public void markRemoved() {
        super.markRemoved();
        // 清理引用
        if (cubeBlockPileRef != null) {
            cubeBlockPileRef.dispose();
            cubeBlockPileRef = null;
        }
    }

    /**
     * 检查方块堆是否符合炉子结构要求
     */
    public boolean isValidStoveStructure() {
        if (cubeBlockPileRef == null || cubeBlockPileRef.isDisposed()) {
            return false;
        }
        if (cubeBlockPileRef instanceof ServerCubeBlockPileReference multiBlockReference){
            CubeBlockPile.PatternRange range = multiBlockReference.getCubeBlockPile().getRange();

            int width = range.getWidth();
            int height = range.getHeight();
            int depth = range.getDepth();

            // 炉子结构要求：水平方向，高度为1
            if (height != 1) {
                return false;
            }

            // 检查是否为有效尺寸：1x1, 1x2, 2x2, 2x3
            return (width == 1 && depth == 1) ||  // 1x1
                    (width == 1 && depth == 2) ||  // 1x2
                    (width == 2 && depth == 1) ||
                    (width == 2 && depth == 2) ||  // 2x2
                    (width == 3 && depth == 2) ||
                    (width == 2 && depth == 3);    // 2x3
        }
        return false;
    }

    /**
     * 获取炉子结构的类型索引
     */
    public int getStoveStructureType() {
        if (!isValidStoveStructure()) {
            return -1;
        }

        if (cubeBlockPileRef instanceof ServerCubeBlockPileReference multiBlockReference){
            CubeBlockPile.PatternRange range = multiBlockReference.getCubeBlockPile().getRange();
            int width = range.getWidth();
            int depth = range.getDepth();

            if (width == 1 && depth == 1) return 1;  // 1x1
            if (width == 2 && depth == 1) return 2;  // 2x1
            if (width == 1 && depth == 2) return 2;  // 1x2
            if (width == 2 && depth == 2) return 3;  // 2x2
            if (width == 3 && depth == 2) return 4;  // 3x2
            if (width == 2 && depth == 3) return 4;  // 2x3
        }
        return -1;
    }

    /**
     * 获取对应的炉子图案
     * @param index 图案索引
     * @return 对应的炉子图案
     */
    @Nullable
    public BlockPattern getStovePattern(int index){
        if (getCachedState().getBlock() instanceof HeatResistantSlateBlock heatResistantSlateBlock){
            return heatResistantSlateBlock.getStovePattern(index);
        }
        return null;
    }

    /**
     * 获取当前炉子结构检查结果
     */
    @Nullable
    public BlockPattern.Result getCurrentStoveResult() {
        return currentStoveResult;
    }

    /**
     * 获取当前炉子结构类型
     */
    public int getCurrentStoveStructureType() {
        return stoveStructureType;
    }

    /**
     * 检查当前是否有效的炉子结构
     */
    public boolean isStoveValid() {
        return isValidStove;
    }

    /**
     * 当炉子结构有效时调用
     */
    private void onStoveStructureValid(World world, BlockPos pos, BlockPattern.Result result, int patternType) {
        // 结构匹配成功，绑定柴火堆
        bindFirewoodFromStructure(world, result, patternType);
        if (this.currentStoveResult != null) {
            this.resultDirection = this.currentStoveResult.getForwards();
        }
    }

    /**
     * 当炉子结构无效时调用
     */
    private void onStoveStructureInvalid(World world, BlockPos pos) {
        clearFirewoodBinding();
        if (this.currentStoveResult == null){
            this.resultDirection = null;
        }
    }

    /**
     * 扩大搜索范围以提高匹配成功率
     */
    private BlockPattern.Result searchAround(World world, BlockPos searchPos, int patternType, BlockPattern pattern) {
        for (int i = 0; i < patternType + 2; i++) {
            List<BlockPos> params = Arrays.asList(
                    searchPos.offset(Direction.EAST, i),
                    searchPos.offset(Direction.WEST, i),
                    searchPos.offset(Direction.NORTH, i),
                    searchPos.offset(Direction.SOUTH, i)
            );

            for (BlockPos pos : params) {
                BlockPattern.Result result = pattern.searchAround(world, pos);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private void bindFirewoodFromStructure(World world, BlockPattern.Result result, int patternType) {
        // 获取所有'~'字符对应的位置
        Set<BlockPos> newFirewoodPositions = BakingProcessUtils.findTargetPositionsFromPattern(result, HeatResistantSlateBlockPileEntity::isFirewoodPositionPredicate);

        if (!newFirewoodPositions.isEmpty()) {
            this.firewoodPos = newFirewoodPositions;
            this.firewoodEntities.clear(); // 将在下次tick时重新获取
            markDirty();
        } else {
            clearFirewoodBinding();
            LOGGER.warn("Failed to find firewood positions in pattern type: {}", patternType);
        }
    }

    /**
     * 检查位置是否匹配柴火堆的谓词条件
     * @param cachedPos 缓存的方块位置
     * @return 如果位置是空气或有效的柴火堆则返回true，否则返回false
     */
    private static boolean isFirewoodPositionPredicate(@NotNull CachedBlockPosition cachedPos) {
        BlockState state = cachedPos.getBlockState();
        return state.isAir() ||
                state.getBlock() instanceof FirewoodBlock ||
                state.getBlock() instanceof CombustionFirewoodBlock;
    }

    /**
     * 验证位置是否是有效的柴火堆
     * @param world 世界
     * @param pos 位置
     * @return 如果位置是有效的柴火堆则返回true，否则返回false
     */
    private boolean isValidFirewoodPosition(@NotNull World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof CombustionFirewoodBlock;
    }

    /**
     * 清除柴火堆绑定
     */
    private void clearFirewoodBinding() {
        this.firewoodPos.clear();
        this.firewoodEntities.clear();
        markDirty();
    }

    /**
     * 更新绑定的柴火堆
     */
    private void updateFirewood(World world) {
        if (world.isClient) return;

        // 如果没有绑定柴火堆位置，清空缓存
        if (firewoodPos.isEmpty()) {
            firewoodEntities.clear();
            return;
        }

        // 获取所有柴火堆方块实体
        if (firewoodEntities.isEmpty() || firewoodEntities.stream().anyMatch(BlockEntity::isRemoved)) {
            firewoodEntities.clear();
            for (BlockPos pos : firewoodPos) {
                BlockEntity be = world.getBlockEntity(pos);
                if (be instanceof CombustionFirewoodBlockEntity combustionBE) {
                    firewoodEntities.add(combustionBE);
                }
            }
        }
    }

    public Set<BlockPos> getFirewoodPositions() {
        return Collections.unmodifiableSet(firewoodPos);
    }

    /**
     * 注意：尝试修改此集合是没有效果的
     * @return 绑定的柴火堆方块实体的集合
     */
    public Set<CombustionFirewoodBlockEntity> getFirewoodEntities() {
        return firewoodEntities;
    }

    public int getActiveFirewoodCount() {
        return (int) firewoodEntities.stream()
                .filter(Objects::nonNull)
                .filter(CombustionFirewoodBlockEntity::isCombusting)
                .count();
    }

    /**
     * 处理烘烤逻辑
     */
    private void processBaking(World world) {
        // 检查是否有输入物品
        if (isEmpty()) {
            resetBakingProgress();
            return;
        }

        // 获取匹配的配方
        RecipeEntry<StoveRecipe> recipe = this.matchGetter.getFirstMatch(BakingProcessUtils.createRecipeInput(this), world).orElse(null);
        if (recipe == null) {
            resetBakingProgress();
            return;
        }

        // 初始化烘烤总时间
        if (bakingTimeTotal == 0) {
            bakingTimeTotal = Math.max(recipe.value().getBakingTimeForInput(getStack(0).getCount()), MIN_BAKING_TIME);
        }

        // 根据热量等级决定烘烤速度
        int bakingSpeed = getBakingSpeed();

        // 增加烘烤进度
        bakingTime += bakingSpeed;

        // 检查是否烘烤完成
        if (bakingTime >= bakingTimeTotal) {
            completeBaking(world, recipe);
        }

        // 标记需要同步（用于客户端渲染进度）
        markDirtyAndSync();
    }

    /**
     * 获取烘烤速度
     */
    private int getBakingSpeed() {
        if (firewoodEntities.isEmpty()) {
            return 0;
        }

        int activeFirewoodCount = 0;
        double totalEffectiveSpeed = 0;

        // 计算每个柴火堆的有效速度
        for (CombustionFirewoodBlockEntity firewoodBlock : firewoodEntities) {
            if (firewoodBlock != null && firewoodBlock.isCombusting()) {
                activeFirewoodCount++;

                // 单个柴火堆的基础速度 + 热量加成
                double individualSpeed = 10 + (firewoodBlock.getHeatLevel() - 1);

                // 应用收益递减：使用平方根函数
                double effectiveSpeed = individualSpeed / Math.pow(activeFirewoodCount, 0.7);
                totalEffectiveSpeed += effectiveSpeed;
            }
        }

        if (activeFirewoodCount == 0) {
            return 0;
        }

        // 最终结果取整，并确保至少为10
        int result = (int) Math.round(totalEffectiveSpeed);
        return Math.max(10, result);
    }

    /**
     * 完成烘烤，产出结果
     */
    private void completeBaking(World world, RecipeEntry<StoveRecipe> recipe) {
        ItemStack inputStack = getStack(0);
        ItemStack outputStack = recipe.value().craft(BakingProcessUtils.createRecipeInput(this), world.getRegistryManager());

        if (inputStack.isEmpty() || outputStack.isEmpty()) {
            resetBakingProgress();
            return;
        }

        // 消耗输入物品
        setStack(0, outputStack);

        setLastRecipe(recipe);
        recipesUsed.addTo(recipe.id(), 1);

        resetBakingProgress();
        world.playSound(null, pos, SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.BLOCKS, 0.5f, 1.0f);
    }

    /**
     * 重置烘烤进度
     */
    private void resetBakingProgress() {
        this.bakingTime = 0;
        this.bakingTimeTotal = 0;
        markDirty();
    }

    /**
     * 获取当前烘烤进度的百分比
     * @return 烘烤进度百分比（0.0 - 1.0）
     */
    public float getBakingProgress() {
        if (bakingTimeTotal > 0) {
            return (float) bakingTime / bakingTimeTotal;
        }
        return 0.0f;
    }

    /**
     * 检查是否可以开始烘烤
     */
    public boolean canBake() {
        if (isEmpty() || !hasHeat() || !isValidStove) {
            return false;
        }

        RecipeEntry<StoveRecipe> recipe = this.matchGetter.getFirstMatch(BakingProcessUtils.createRecipeInput(this), world).orElse(null);
        return recipe != null;
    }

    public int getBakingTime() {
        return bakingTime;
    }

    public int getBakingTimeTotal() {
        return bakingTimeTotal;
    }

    public boolean hasHeat(){
        for (CombustionFirewoodBlockEntity firewood : firewoodEntities) {
            if (firewood.isCombusting()) {
                return true;
            }
        }
        return false;
    }

    public boolean isBaking() {
        return bakingTime > 0;
    }

    /**
     * 获取该配方允许的最大输入数量
     * @param stack 要输入的物品堆栈
     * @return 该配方允许的最大输入数量，如果为0，表示为未找到匹配的配方
     */
    protected int getMaxInputCount(ItemStack stack){
        Inventory tempInventory = new SimpleInventory(stack);
        Optional<RecipeEntry<StoveRecipe>> expectedRecipe = this.matchGetter.getFirstMatch(BakingProcessUtils.createRecipeInput(tempInventory), this.world);

        return expectedRecipe.map(entry -> entry.value().getMaxInputCount()).orElse(0);
    }

    @Override
    public void provideRecipeInputs(RecipeMatcher finder) {
        for (ItemStack stack : this.inventory) {
            finder.addInput(stack);
        }
    }

    @Override
    public void setLastRecipe(@Nullable RecipeEntry<?> recipe) {
        this.lastRecipe = recipe;
    }

    @Override
    public @Nullable RecipeEntry<?> getLastRecipe() {
        return this.lastRecipe;
    }

    public static void tick(World world, BlockPos pos, BlockState state, @NotNull HeatResistantSlateBlockPileEntity blockEntity) {
        // 每tick增加方块寿命
        blockEntity.age++;
        if (blockEntity.age == Integer.MAX_VALUE) {
            blockEntity.age = 0;
        }

        // 尝试检查结构
        boolean interval = blockEntity.age - blockEntity.lastCheckTime < MIN_CHECK_INTERVAL;
        if (!interval) {
            blockEntity.checkPattern(world, pos, state);
            blockEntity.lastCheckTime = blockEntity.age;
        }

        // 更新绑定的柴火堆
        blockEntity.updateFirewood(world);

        // 如果有热量且炉子结构有效，处理烘烤逻辑
        if (blockEntity.hasHeat() && blockEntity.isValidStove) {
            blockEntity.processBaking(world);
        } else {
            // 没有热量时重置烘烤进度
            blockEntity.resetBakingProgress();
        }

        blockEntity.markDirty();
    }

    private void checkPattern(World world, BlockPos pos, BlockState state) {
        // 重置检查结果
        this.currentStoveResult = null;
        this.stoveStructureType = -1;
        this.isValidStove = false;

        if (world != null && !world.isClient &&
                (this.cubeBlockPileRef == null || this.cubeBlockPileRef instanceof ClientCubeBlockPileReference)){
            // 如果因为某些意外导致引用为空或者实现了客户端引用，则尝试重构引用
            CubeBlockPileReference ref = ServerCubeBlockPileReference.fromNbt(world, refNbt);
            if (ref != null) {
                setCubeBlockPileReference(ref);
            }
        }

        // 如果没有多方块引用，不进行检查
        if (cubeBlockPileRef == null || cubeBlockPileRef.isDisposed()) {
            return;
        }

        // 直接同步主方块的数据
        if (!cubeBlockPileRef.isMasterBlock()){
            if (world != null &&
                    world.getBlockEntity(this.cubeBlockPileRef.getMasterWorldPos()) instanceof HeatResistantSlateBlockPileEntity masterBlockEntity) {
                // 同步主方块的柴火堆信息
                this.firewoodPos = new HashSet<>(masterBlockEntity.firewoodPos);
                this.firewoodEntities = new HashSet<>(masterBlockEntity.firewoodEntities);

                // 同步主方块的方块图案数据
                this.currentStoveResult = masterBlockEntity.currentStoveResult;
                this.resultDirection = masterBlockEntity.resultDirection;
                this.stoveStructureType = masterBlockEntity.stoveStructureType;
                this.isValidStove = masterBlockEntity.isValidStove;

                return;
            }
        }

        // 检查多方块结构是否有效
        if (!cubeBlockPileRef.checkIntegrity()) {
            return;
        }

        // 检查是否符合炉子结构要求
        if (!isValidStoveStructure()) {
            return;
        }

        // 根据多方块尺寸获取对应的炉子图案类型
        int patternType = getStoveStructureType();
        if (patternType == -1) {
            return;
        }

        // 获取对应的BlockPattern
        BlockPattern pattern = getStovePattern(patternType);
        if (pattern == null) {
            return;
        }

        // 在周围搜索匹配的炉子结构
        // 使用主方块位置作为搜索起点
        BlockPos searchPos = cubeBlockPileRef.getMasterWorldPos();
        pattern.searchAround(world, searchPos);
        BlockPattern.Result result = searchAround(world, searchPos, patternType, pattern);

        if (result != null) {
            this.currentStoveResult = result;
            this.stoveStructureType = patternType;
            this.isValidStove = true;

            // 结构匹配成功
            onStoveStructureValid(world, pos, result, patternType);
        } else {
            // 结构不匹配
            onStoveStructureInvalid(world, pos);
        }
    }

    public @Nullable Direction getResultDirection(){
        return this.resultDirection;
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
        return this.createNbt(registryLookup);
    }

    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public int getMaxCountPerStack() {
        return 16;
    }

    @Override
    public int[] getAvailableSlots(Direction side) {
        return new int[]{0};
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack, @Nullable Direction dir) {
        return slot == 0;
    }

    @Override
    public boolean canExtract(int slot, ItemStack stack, Direction dir) {
        return slot == 0;
    }
}