package io.github.lounode.ae2modularcells.common.block.entity;

import java.util.EnumSet;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.energy.IEnergyStorage;

import appeng.api.inventories.InternalInventory;
import appeng.blockentity.AEBaseInvBlockEntity;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;

import io.github.lounode.ae2modularcells.common.UpgradeCards;
import io.github.lounode.ae2modularcells.common.block.StructurePart;
import io.github.lounode.ae2modularcells.common.block.UpgradeCapacityModuleBlock;

/**
 * 升级容量模块方块实体：<b>一个槽，只收一张升级卡</b>，卡真实地存在这里（掉落、扳手拆解、读档都随它走）。
 *
 * <p>模块本身不储能、不提供速率，也不接入 ME 网格——它只是挂在结构上的「卡托」：结构重算时核心会扫到这一段里
 * 所有本类实例，把槽里的卡计入 {@link io.github.lounode.ae2modularcells.common.UpgradeTotals}。卡一变（装入、
 * 取出、被自动化改动）就请核心重扫一次结构，账目与终端随之刷新。</p>
 *
 * <p>与监控器同一套结构身份口径：{@link #corePos} 由核心在结构重算时写入（只在成型结构里非空），成型态写进
 * 方块状态 {@link UpgradeCapacityModuleBlock#FORMED}；读档时 {@link #onLoad()} 自愈一次。</p>
 */
public class UpgradeCapacityModuleBlockEntity extends AEBaseInvBlockEntity {

    private static final Logger LOG = LoggerFactory.getLogger(UpgradeCapacityModuleBlockEntity.class);

    /** 同一条「位置已不是本模组的方块」告警的最短间隔（tick）。 */
    private static final int WARN_INTERVAL_TICKS = 100;

    /** 筛选器：只准插入升级卡（四类）。 */
    private static final IAEItemFilter CARD_FILTER = new IAEItemFilter() {
        @Override
        public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
            return UpgradeCards.isUpgradeCard(stack);
        }
    };

    /** 唯一的升级卡槽。 */
    private final AppEngInternalInventory cards;

    /** 我所属结构的核心位置；未拼入成型结构时为 null。 */
    @Nullable
    private BlockPos corePos;

    /** 正在被拆除（见 {@code UpgradeCapacityModuleBlock#onRemove}）：之后不再写方块状态。 */
    private boolean beingRemoved;

    /** 读档中：屏蔽库存回调，不拿半截数据去请求重扫。 */
    private boolean loading;

    private long lastWarnTick = Long.MIN_VALUE;

    public UpgradeCapacityModuleBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.cards = new AppEngInternalInventory(this, 1, 1, CARD_FILTER);
    }

    public void markBeingRemoved() {
        this.beingRemoved = true;
    }

    @Override
    public InternalInventory getInternalInventory() {
        return this.cards;
    }

    /** 槽里那张卡（只读副本；空槽给空栈）。 */
    public ItemStack card() {
        return this.cards.getStackInSlot(0);
    }

    /** 槽是不是空的。 */
    public boolean isEmpty() {
        return this.cards.getStackInSlot(0).isEmpty();
    }

    /**
     * 往空槽里放一张卡（调用方已确认槽是空的且卡合法）。返回是否真的放进去了。
     */
    public boolean insertCard(ItemStack stack) {
        if (stack.isEmpty() || !UpgradeCards.isUpgradeCard(stack) || !isEmpty()) {
            return false;
        }
        this.cards.setItemDirect(0, stack.copyWithCount(1));
        this.setChanged();
        if (!this.loading) {
            requestStructureRescan();
        }
        return true;
    }

    /** 取走槽里的卡并返回它（空槽给空栈）。 */
    public ItemStack takeCard() {
        var current = this.cards.getStackInSlot(0);
        if (current.isEmpty()) {
            return ItemStack.EMPTY;
        }
        this.cards.setItemDirect(0, ItemStack.EMPTY);
        this.setChanged();
        if (!this.loading) {
            requestStructureRescan();
        }
        return current;
    }

    /** 清空槽（退化为未挂结构或核心被拆时不需要动卡；这里只给清理路径用）。 */
    public void clearCard() {
        this.cards.setItemDirect(0, ItemStack.EMPTY);
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        if (!this.loading) {
            requestStructureRescan();
        }
    }

    /**
     * 卡变了：请核心重扫一次结构（走统一的合并队列，不在交互路径上直接扫 4096 块）。
     *
     * <p>核心位置已知就直接排核心；拿不到（未挂结构）退回到「找四周的储能模块」。两种都找不到就不排——
     * 孤立摆放的升级模块本来就不影响任何结构。</p>
     */
    private void requestStructureRescan() {
        var level = this.level;
        if (level == null || level.isClientSide() || this.beingRemoved) {
            return;
        }
        if (this.corePos != null && level.isLoaded(this.corePos)
                && level.getBlockEntity(this.corePos) instanceof EnergyCellModuleBlockEntity) {
            EnergyCellModuleBlockEntity.rebuildAt(level, this.corePos);
        } else {
            EnergyCellModuleBlockEntity.rebuildAtNeighbour(level, this.worldPosition);
        }
    }

    @Nullable
    public BlockPos corePos() {
        return this.corePos;
    }

    /** 是否已经拼在一段成型结构里（核心在重算时写过引用）。 */
    public boolean isAttachedToStructure() {
        return this.corePos != null;
    }

    /** 结构重算时由核心写入（见 {@code EnergyCellModuleBlockEntity#applyStructure}）。 */
    public void setCorePos(@Nullable BlockPos corePos) {
        if (Objects.equals(this.corePos, corePos)) {
            return;
        }
        this.corePos = corePos;
        setChanged();
        updateFormedState(corePos != null);
    }

    /** FE 接收面：模块自己不存能量，原样转交核心（与监控器同口径，理由见 {@code MonitorBlockEntity#getFeInput}）。 */
    @Nullable
    public IEnergyStorage getFeInput(@Nullable Direction side) {
        var level = this.level;
        if (this.corePos == null || level == null || !level.isLoaded(this.corePos)) {
            return null;
        }
        return level.getBlockEntity(this.corePos) instanceof EnergyCellModuleBlockEntity core ? core.getFeInput(null)
                : null;
    }

    /**
     * 读档 / 区块加载后自愈成型态（与监控器 {@code onLoad} 同一套三重判断）。
     */
    @Override
    public void onLoad() {
        super.onLoad();
        if (this.corePos == null) {
            updateFormedState(false);
            return;
        }
        if (this.level == null || !this.level.isLoaded(this.corePos)) {
            updateFormedState(true);
            return;
        }
        if (!(this.level.getBlockEntity(this.corePos) instanceof EnergyCellModuleBlockEntity core)
                || !core.isFormed()) {
            setCorePos(null);
            return;
        }
        updateFormedState(true);
    }

    /** 把「是否成型」写进方块状态（与监控器同一口径与同一套守卫）。 */
    private void updateFormedState(boolean formed) {
        var level = this.level;
        if (level == null || level.isClientSide()) {
            return;
        }
        if (isRemoved() || this.beingRemoved || !level.hasChunkAt(worldPosition)) {
            return;
        }
        var state = getBlockState();
        if (!(state.getBlock() instanceof UpgradeCapacityModuleBlock)) {
            long now = level.getGameTime();
            if (now - this.lastWarnTick >= WARN_INTERVAL_TICKS) {
                this.lastWarnTick = now;
                LOG.warn("[结构] 写升级容量模块成型态时发现位置上的方块已不是本模组的：{} 现为 {}（写 FORMED={} 已跳过）",
                        worldPosition, state.getBlock(), formed);
            }
            return;
        }
        if (state.getValue(UpgradeCapacityModuleBlock.FORMED) != formed) {
            level.setBlock(worldPosition, state.setValue(UpgradeCapacityModuleBlock.FORMED, formed),
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void saveAdditional(CompoundTag data, HolderLookup.Provider registries) {
        super.saveAdditional(data, registries);
        if (this.corePos != null) {
            data.putLong("core", this.corePos.asLong());
        }
    }

    @Override
    public void loadTag(CompoundTag data, HolderLookup.Provider registries) {
        this.loading = true;
        try {
            super.loadTag(data, registries);
        } finally {
            this.loading = false;
        }
        this.corePos = data.contains("core") ? BlockPos.of(data.getLong("core")) : null;
    }

    /**
     * 连接位：哪几面贴着结构件。与模块 / 监控器同一套 {@link EnergyCellModuleModelData}，客户端拿它按连接收边。
     */
    @Override
    public ModelData getModelData() {
        return EnergyCellModuleModelData.create(connections());
    }

    /** 六面里哪几面贴着结构件；与结构判定同口径（只看是不是 {@link StructurePart}），渲染路径不触发区块加载。 */
    private EnumSet<Direction> connections() {
        var out = EnumSet.noneOf(Direction.class);
        var level = this.level;
        if (level == null) {
            return out;
        }
        var cursor = new BlockPos.MutableBlockPos();
        for (var direction : Direction.values()) {
            cursor.setWithOffset(this.worldPosition, direction);
            if (level.isLoaded(cursor) && level.getBlockState(cursor).getBlock() instanceof StructurePart) {
                out.add(direction);
            }
        }
        return out;
    }

    /** 客户端同步走 NBT（与监控器 / 模块同口径）。 */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}