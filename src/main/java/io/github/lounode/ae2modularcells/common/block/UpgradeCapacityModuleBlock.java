package io.github.lounode.ae2modularcells.common.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

import appeng.block.AEBaseEntityBlock;
import appeng.blockentity.AEBaseBlockEntity;
import appeng.util.SettingsFrom;

import io.github.lounode.ae2modularcells.common.UpgradeCards;
import io.github.lounode.ae2modularcells.common.block.entity.EnergyCellModuleBlockEntity;
import io.github.lounode.ae2modularcells.common.block.entity.UpgradeCapacityModuleBlockEntity;

/**
 * 升级容量模块：多方块里的「卡托」。未成型时六面铺自己的橙色底图，成型后与其余结构件按连接收边，
 * 并在共用底板上叠自己的橙色发光覆盖层（模型见 {@code client/render/UpgradeCapacityModuleBakedModel}）。
 * 结构判定走 {@link StructurePart}，拼进立方体时算合法成员。
 *
 * <p>一个模块只提供一个升级槽，槽里真实存着一张升级卡（存在方块实体的库存里）。右键空手转交给相邻模块打开
 * 终端；手持升级卡右键把卡装进槽里（要求模块已经拼在成型结构里）。</p>
 *
 * <p>与监控器同一条红线：没有 ticker，放置后只铺一格调度 tick 触发邻居重扫。</p>
 */
public class UpgradeCapacityModuleBlock extends AEBaseEntityBlock<UpgradeCapacityModuleBlockEntity>
        implements StructurePart {

    /** 成型与否（与模块 / 监控器同一口径，纯视觉、不影响结构判定）。 */
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");

    /** 每块升级容量模块提供的升级卡槽数（一槽一张卡）。 */
    public static final int UPGRADE_SLOT_COUNT = 1;

    public UpgradeCapacityModuleBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FORMED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FORMED);
    }

    /**
     * 手持升级卡右键：装进这一块的槽里（一槽一张）。
     *
     * <p>未拼入成型结构、或槽已占用时只给一句动作栏提示，不消费物品、也不让原版把方块放下去。</p>
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.isEmpty() || !UpgradeCards.isUpgradeCard(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!(level.getBlockEntity(pos) instanceof UpgradeCapacityModuleBlockEntity module)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!module.isAttachedToStructure()) {
            player.displayClientMessage(Component.translatable("msg.ae2modularcells.card_not_in_structure"), true);
            return ItemInteractionResult.SUCCESS;
        }
        if (!module.isEmpty()) {
            player.displayClientMessage(Component.translatable("msg.ae2modularcells.card_slot_occupied"), true);
            return ItemInteractionResult.SUCCESS;
        }
        var cardName = stack.getHoverName();
        if (module.insertCard(stack)) {
            stack.shrink(1);
            player.displayClientMessage(Component.translatable("msg.ae2modularcells.card_inserted", cardName), true);
        }
        return ItemInteractionResult.SUCCESS;
    }

    /** 空手右键：转交给相邻的储能模块（打开模块管理终端），与监控器同一口径。 */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        for (var direction : Direction.values()) {
            var neighbour = pos.relative(direction);
            if (level.getBlockState(neighbour).getBlock() instanceof EnergyCellModuleBlock module) {
                return module.useWithoutItem(level.getBlockState(neighbour), level, neighbour, player, hit);
            }
        }
        return net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level.isClientSide() || oldState.is(state.getBlock())) {
            return;
        }
        level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.tick(state, level, pos, random);
        EnergyCellModuleBlockEntity.rebuildAtNeighbour(level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide() && !newState.is(state.getBlock())
                && !(newState.getBlock() instanceof StructurePart)) {
            // 与监控器同一条守卫：先立「正在拆除」，否则这一刻的重扫会把即将消失的它写回原位。
            if (level.getBlockEntity(pos) instanceof UpgradeCapacityModuleBlockEntity module) {
                module.markBeingRemoved();
            }
            EnergyCellModuleBlockEntity.rebuildAtNeighbour(level, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level,
            BlockPos pos, BlockPos facingPos) {
        if (level.getBlockEntity(pos) instanceof UpgradeCapacityModuleBlockEntity module) {
            module.requestModelDataUpdate();
        }
        return super.updateShape(state, facing, facingState, level, pos, facingPos);
    }

    /**
     * 掉落：本体一件（本方块没有掉落表，与储能模块同一口径自己给），槽里的卡由父类
     * {@code addAdditionalDrops} 追加。返回可变列表（AE2 扳手拆解会往里加卡）。
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = new ArrayList<ItemStack>(1);
        if (asItem() == Items.AIR) {
            return drops;
        }
        var drop = new ItemStack(asItem());
        var lootContext = params.withParameter(LootContextParams.BLOCK_STATE, state)
                .create(LootContextParamSets.BLOCK);
        if (lootContext.getParamOrNull(LootContextParams.BLOCK_ENTITY) instanceof AEBaseBlockEntity blockEntity) {
            var looter = lootContext.getParamOrNull(LootContextParams.THIS_ENTITY);
            drop.applyComponents(blockEntity.exportSettings(SettingsFrom.DISMANTLE_ITEM,
                    looter instanceof Player player ? player : null));
            if (blockEntity instanceof appeng.blockentity.AEBaseInvBlockEntity inv
                    && lootContext.getLevel() != null) {
                inv.addAdditionalDrops(lootContext.getLevel(), blockEntity.getBlockPos(), drops);
            }
        }
        drops.add(drop);
        return drops;
    }
}