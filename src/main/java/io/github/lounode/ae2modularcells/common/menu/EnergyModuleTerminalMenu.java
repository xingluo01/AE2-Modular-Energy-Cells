package io.github.lounode.ae2modularcells.common.menu;

import java.util.Arrays;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.ItemLike;

import appeng.api.inventories.InternalInventory;
import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.slot.AppEngSlot;

import io.github.lounode.ae2modularcells.AE2ModularCells;
import io.github.lounode.ae2modularcells.AEModularCellsRegistries;
import io.github.lounode.ae2modularcells.common.ModularCellTiers;
import io.github.lounode.ae2modularcells.common.UpgradeCards;
import io.github.lounode.ae2modularcells.common.block.entity.EnergyCellModuleBlockEntity;
import io.github.lounode.ae2modularcells.common.logic.StructureStats;

/**
 * 模块管理终端：右键任意一块模块打开，显示<b>它所在那一整段结构</b>的账目与升级槽。
 *
 * <p>屏幕右侧固定 4 个 AE 标准升级槽（{@link SlotSemantics#UPGRADE}，由 AE2 的
 * {@code UpgradesPanel} 绘制与定位）。槽位仍然是「四类升级卡各一个聚合桶」的视图：一种卡占一格，
 * 格内显示件数；四类卡最多正好占满 4 格。每格能堆多少、整段结构总共能装多少张，都由结构里
 * <b>升级容量模块的方块数</b>（{@link #upgradeModules}）封顶——1 块提供 1 张卡的物理容量。</p>
 *
 * <p>底层数据与旧版一致：每张卡真实存放在某个升级容量模块自己的槽里，终端只是把它们按卡种聚合出来。
 * 放入时不必挑是哪一块，本类把新卡摊到各模块的空槽上；取出时按卡种从结构里逐个卸下。</p>
 *
 * <p>两侧的数据来源不同：服务端从方块实体现取（权威），客户端只有菜单同步过来的那份。所以槽位用的库存
 * 在客户端各自留一份镜像——同步写进来的栈会落到镜像里，读出来的也是镜像；服务端一侧则直连方块实体。</p>
 */
public class EnergyModuleTerminalMenu extends AEBaseMenu {

    public static final MenuType<EnergyModuleTerminalMenu> TYPE = MenuTypeBuilder
            .create(EnergyModuleTerminalMenu::new, EnergyCellModuleBlockEntity.class)
            // 用 buildUnregistered：菜单类型由本模组的 DeferredRegister 注册，走 build() 会与 AE2 自己的
            // 注册队列形成同实例双通道注册。
            .buildUnregistered(
                    ResourceLocation.fromNamespaceAndPath(AE2ModularCells.MOD_ID, "energy_module_terminal"));

    /** 右侧升级槽数量：AE 标准升级栏为 4 格，也正好对应四类升级卡。 */
    public static final int UPGRADE_SLOT_COUNT = 4;

    /** 报给原版的单格件数上限：搬运量按它封顶，真实件数由屏幕画。 */
    private static final int MAX_REPORTED_COUNT = 64;

    private final EnergyCellModuleBlockEntity host;

    /**
     * 四类已装升级卡的聚合桶：下标就是 {@link UpgradeCards.Kind#ordinal()}，空桶为 {@code null}。
     * 每种卡一个桶，四类卡正好占满 4 个升级槽。
     */
    private final ComponentKind[] upgradeBuckets = new ComponentKind[UPGRADE_SLOT_COUNT];

    /** 已装升级卡总张数（与 {@link #upgradeBuckets} 同拍刷新），用于校验总容量与界面上的动态可用数量。 */
    @GuiSync(79)
    public int upgradeUsed;

    private final ModuleComponentInventory moduleComponents = new ModuleComponentInventory();

    /** 一种已装组件：代表栈（件数恒为 1，真实件数由屏幕画）+ 件数。 */
    private record ComponentKind(ItemStack stack, int count) {
    }

    @Nullable
    private StructureStats lastRefreshedStats;

    /** 等级短 id（{@code basic} / {@code dense} / {@code superdense}）。 */
    @GuiSync(60)
    public String tierId = "";

    /** 结构边长；未成型单块是 1。 */
    @GuiSync(61)
    public int structureSide = 1;

    /** 结构里的模块数（边长³）。 */
    @GuiSync(62)
    public int totalModules = 1;

    @GuiSync(63)
    public long totalCapacity;

    @GuiSync(64)
    public long totalTransferRate;

    @GuiSync(65)
    public long totalInputRate;

    /**
     * 当前能量（AE）。M4（能量池与网格接入）之前恒为 0——储能进度条按它填，界面上是空条。
     */
    @GuiSync(66)
    public long currentEnergy;

    /**
     * 当前输入速率（AE/t）。同样是 M4 之前恒为 0。
     */
    @GuiSync(67)
    public long currentInputRate;

    /**
     * 四个升级槽各自的已装件数，逗号分隔、下标与槽位线性下标同序。
     *
     * <p>屏幕用它画格内数字。原版只会把栈的数量画到 {@link #MAX_REPORTED_COUNT}，超过的得自己补上，否则玩家
     * 看到的装配量是错的。</p>
     */
    @GuiSync(77)
    public String slotCountSnapshot = "0,0,0,0";

    /** 结构里升级容量模块的方块数（1 块 = 1 个升级卡槽，也是能装的升级卡总张数上限）。 */
    @GuiSync(78)
    public int upgradeModules;

    public EnergyModuleTerminalMenu(int id, Inventory playerInventory, EnergyCellModuleBlockEntity host) {
        super(TYPE, id, playerInventory, host);
        this.host = host;

        for (int index = 0; index < UPGRADE_SLOT_COUNT; index++) {
            addSlot(componentSlot(index), SlotSemantics.UPGRADE);
        }
        createPlayerInventorySlots(playerInventory);

        if (isServerSide()) {
            syncFromHost();
        }
    }

    /**
     * 终端在 AE2 升级卡登记表里的代表宿主：取当前模块物品（所有模块物品都已用同一个终端分组注册）。
     * 升级栏悬停时用它查 {@code Upgrades.getTooltipLinesForMachine}，列出本终端兼容的四类升级卡。
     */
    @Nullable
    public ItemLike upgradeHostItem() {
        var set = AEModularCellsRegistries.moduleBlockSet(host.tier());
        if (set != null) {
            return set.item();
        }
        return AEModularCellsRegistries.moduleItem(ModularCellTiers.BASIC.get());
    }

    /**
     * 建一个升级卡槽。
     *
     * <p>关掉原版那份数量（{@code setHideAmount}）：这一格的栈数量只是「报给原版的上限」，给左键取整格、右键
     * 取一半这些搬运量用（见 {@link #MAX_REPORTED_COUNT}），而真实件数由屏幕画。两处都画的结果是两个数字叠在
     * 同一个角落，超过一叠的格子看上去就是一团糊；关掉原版那份之后数字只有一个出处。</p>
     *
     * <p>作用机制在 AE2 侧：它用 {@code AbstractContainerScreenMixin} 把原版 {@code renderSlot} 里的栈换成
     * {@code AppEngSlot#getDisplayStack()}，只对 {@code AppEngSlot} 生效——所以这个开关必须在槽上，而不是在
     * 取数时。</p>
     */
    private AppEngSlot componentSlot(int index) {
        return new ComponentBucketSlot(index);
    }

    /**
     * 升级卡桶的槽：一格 = 一种升级卡的一个桶，而不是一个物品栈。
     *
     * <p><b>为何必须自己建槽类</b>：原版那套「读这一格 → 算能放多少 → 写回这一格」的搬运模型假定格子背后是
     * 一个物品栈，而桶的底料是「各升级容量模块的真实槽」（件数可能远超一叠，也可能散在十几块模块上）。
     * AE2 的 shift 点击走的是 {@code AEBaseMenu#quickMoveToOtherSlots} → {@code Slot#safeInsert}，而
     * {@code AppEngSlot} 没有覆写 {@code safeInsert}：它默认的实现会拿 {@code getMaxStackSize(stack)} 去夹那
     * 个封顶到 {@value #MAX_REPORTED_COUNT} 的代表栈，最后经 {@code setByPlayer → set → setItemDirect}
     * 写回——而 {@code setItemDirect} 在服务端是空实现（桶没有可整体替换的底料）。结果是物品被从手上扣掉、
     * 却哪儿都没进去：玩家看到的是「卡从背包消失了，GUI 里也没多出来」。</p>
     *
     * <p>所以这里把 {@code safeInsert} 接到聚合库存自己的 {@code insertItem} 上——它按「结构里真实剩余名额」
     * 算能放多少、并把卡摊到各模块的空槽（见 {@code installInto}）。</p>
     *
     * <p><b>但 {@code safeInsert} 只覆盖「往空位放」这一条</b>：原版的左键交换（光标非空、格非空、
     * {@code mayPlace} 为真、且两者不同种时，它会 {@code setCarried(slot.getItem())} 再把光标那件
     * {@code setByPlayer(...)} 回来）和数字键交换走的是「整体读、整体写」假设——而本格报出的 {@code getItem()}
     * 是<b>派生</b>代表栈（件数还封顶到 {@value #MAX_REPORTED_COUNT}），{@code set()} 只做底料的差量对账，
     * 两半不对称。于是交换的一半（代表栈交到光标）真的发生、另一半（手里的卡写回来）被「不同种不动」的守卫
     * 丢掉：<b>复刻一份格里的卡，同时吞掉手上那件</b>。这条复制链在 {@code mayPlace} 里从源头断掉，见该方法的
     * 说明。</p>
     */
    private final class ComponentBucketSlot extends AppEngSlot {

        /** 这一格在聚合库存里的下标（也就是卡种枚举序）。 */
        private final int bucketIndex;

        private ComponentBucketSlot(int bucketIndex) {
            super(moduleComponents, bucketIndex);
            this.bucketIndex = bucketIndex;
            // 格内数字由屏幕画（理由同外层那处），原版那份关掉。
            setHideAmount(true);
        }

        /**
         * 只有空桶格，或「和格里同一种」的卡，才允许原版走放置路径。
         *
         * <p><b>为什么必须卡在这里</b>：{@code AbstractContainerMenu#doClick} 在「光标非空 + 格非空 + 可放 +
         * 不同种 + 件数不超过格上限」时的写法是 {@code setCarried(slot.getItem())} 然后
         * {@code slot.setByPlayer(光标那件)}。对普通槽这是一次交换（读出来的那件正是被移出的），对本格却是「派生
         * 的代表栈交出去、底料没动」，而写回那一半在 {@code set} 里被当成「另一种卡，不动」丢掉——净效果是复制
         * 格里的卡并吞掉手上的卡。{@code ClickType.SWAP}（数字键）的非空分支同样是这一对调用。</p>
         *
         * <p>所以不同种直接在 {@code mayPlace} 否掉：原版随后只会落到「同种 → {@code safeInsert}」或什么都不做，
         * 交换路径根本进不去。空桶格仍可放（那一条走 {@code safeInsert}，底料按真实名额插入）。</p>
         */
        @Override
        public boolean mayPlace(ItemStack stack) {
            if (!super.mayPlace(stack)) {
                return false;
            }
            var current = getItem();
            return current.isEmpty() || UpgradeCards.isSameKind(current, stack);
        }

        /**
         * 空桶也要允许点击：原版在 {@code AbstractContainerScreen#slotClicked} 先问 {@code mayPickup}，
         * 而 {@link AppEngSlot} 默认要求「能抽出至少一件」——空槽抽出为空，于是永远点不进去。
         * AE2 自己的升级槽（{@code RestrictedInputSlot}）用可编辑标记绕开了这条；桶槽同样放开抽取闸门，
         * 真正的可放校验仍由 {@link #mayPlace} 负责。
         */
        @Override
        public boolean mayPickup(net.minecraft.world.entity.player.Player player) {
            return isSlotEnabled();
        }

        @Override
        public ItemStack safeInsert(ItemStack stack) {
            return safeInsert(stack, stack.getCount());
        }

        /**
         * 往桶里放：直接落到聚合库存的插入路径。
         *
         * <p>返回值是「没能放进去的那部分」（原版契约），调用方拿它决定还多少给玩家。所以这里绝不能像默认实现
         * 那样「先按手上扣、再把容器写丢弃」——那就是物品凭空消失。</p>
         */
        @Override
        public ItemStack safeInsert(ItemStack stack, int amount) {
            if (stack.isEmpty() || amount <= 0) {
                return stack;
            }
            var toInsert = stack.copyWithCount(Math.min(amount, stack.getCount()));
            var leftOver = moduleComponents.insertItem(this.bucketIndex, toInsert, false);
            int moved = toInsert.getCount() - leftOver.getCount();
            if (moved <= 0) {
                return stack;
            }
            setChanged();
            return stack.copyWithCount(stack.getCount() - moved);
        }

        /**
         * 对账式写入。
         *
         * <p>原版这几条路径（搬运后的回写、拖拽分发、取空后的清格）都以「这一格现在应该长这样」的口吻写回来，
         * 而它们眼里的这一格就是 {@code getStackInSlot} 报出去的那个<b>封顶值</b>——所以差值也在同一个域里算，
         * 得到的就是该动多少件底料。</p>
         *
         * <p><b>为何不能忽略写入</b>：从桶 shift 点击时，卡进的是玩家槽（那是原版槽、真的放下了），而桶这一
         * 侧唯一的扣量钩子就是这次回写——忽略它等于凭空复制。三种情形都对得上：整批搬走（写成空 ⇒ 差值 = 减去
         * 封顶值）、只搬走一部分（写成剩下那几件 ⇒ 差值 = 搬走的量）、整格原样写回（差值 = 0）。</p>
         */
        @Override
        public void set(ItemStack stack) {
            if (getMenu().getPlayer().level().isClientSide()) {
                // 客户端的槽内容来自同步包，底下没有底料：这里只把镜像改成同步过来的那一份
                // （AppEngSlot#set 原来的落点就是它）。不这么分，客户端会照着下面的对帐逻辑去改它那份
                // 方块实体副本，而镜像反而不更新。
                moduleComponents.setItemDirect(this.bucketIndex, stack);
                setChanged();
                return;
            }
            var current = moduleComponents.kindAt(this.bucketIndex);
            int currentCount = current == null ? 0 : Math.min(current.count(), MAX_REPORTED_COUNT);
            int desired = stack.isEmpty() ? 0 : stack.getCount();
            if (!stack.isEmpty() && current != null && !UpgradeCards.isSameKind(current.stack(), stack)) {
                // 原版不会把另一种卡写进同一格（同种的叠放、空的另放），真遇到了只当「不动」：
                // 照差值硬塞会把两种卡搅进同一格，而这一格只能是一种卡的桶。
                setChanged();
                return;
            }
            int delta = desired - currentCount;
            if (delta < 0) {
                moduleComponents.removeKind(this.bucketIndex, -delta);
            } else if (delta > 0) {
                // 原版的放格/拖拽若走 set 而不走 safeInsert，这一支就是常态（放一张就 +1）。装得下多少算多少，
                // 装不下的退回玩家——宁可退回，也不要静默丢件。
                var leftOver = moduleComponents.insertItem(this.bucketIndex, stack.copyWithCount(delta), false);
                var player = getMenu().getPlayer();
                if (!leftOver.isEmpty() && !player.level().isClientSide()) {
                    if (!player.getInventory().add(leftOver)) {
                        player.drop(leftOver, false);
                    }
                }
            }
            // 差值为 0 也要通知：客户端上那一格的内容可能变过。
            setChanged();
        }
    }

    /** 供屏幕显示状态用。 */
    public EnergyCellModuleBlockEntity host() {
        return this.host;
    }

    public InternalInventory moduleComponents() {
        return this.moduleComponents;
    }

    /**
     * 正在被搬运的那个槽（{@link #quickMoveStack} 期间有效，其余时候为 {@code null}）。
     *
     * <p>AE2 挑搬运目的地时不排除源槽，而源桶恰好是可放的（结构里还有名额）。玩家背包收不下时兜底就会轮到
     * 源槽自己——对桶而言那是实打实的错账。把栈搬进它自己本来就无意义，所以显式禁掉。</p>
     */
    @Nullable
    private Slot quickMoveSource;

    /** 搬运主入口：借它把「被点的槽」记下来，供 {@link #isValidQuickMoveDestination} 排除。 */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var previous = this.quickMoveSource;
        this.quickMoveSource = index >= 0 && index < this.slots.size() ? this.slots.get(index) : null;
        try {
            return super.quickMoveStack(player, index);
        } finally {
            // 搬运过程里可能嵌套调用（上游就是循环调），所以按栈恢复而不是清空。
            this.quickMoveSource = previous;
        }
    }

    /** 快速移动的目标筛选：源槽不当自己的目的地，其余行为交给 AE2。 */
    @Override
    protected boolean isValidQuickMoveDestination(Slot candidateSlot, ItemStack stackToMove,
            boolean fromPlayerSide) {
        if (candidateSlot == this.quickMoveSource) {
            return false;
        }
        return super.isValidQuickMoveDestination(candidateSlot, stackToMove, fromPlayerSide);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            if (!this.host.isCoreChunkLoaded()) {
                // 核心所在区块被卸（玩家走远）：这一拍不碰它——尤其是不能让它走下面的「结构没了」分支，
                // 那会把玩家的屏关掉（区块没加载 ≠ 结构被拆）。关屏留给真正拆掉核心那条路径。
                super.broadcastChanges();
                return;
            }
            if (!this.host.isFormed()) {
                // 结构没了就把玩家退出去：屏幕留着只会显示一份不成立的账目。
                if (getPlayer().containerMenu == this) {
                    getPlayer().closeContainer();
                }
                return;
            }
            syncFromHost();
        }
        super.broadcastChanges();
    }

    /** 服务端每一拍把结构账目与升级卡聚合对齐一次。 */
    private void syncFromHost() {
        var stats = this.host.stats();
        this.tierId = stats.tier().id();
        this.structureSide = stats.side();
        this.totalModules = stats.moduleCount();
        this.totalCapacity = stats.totalCapacity();
        this.totalTransferRate = stats.totalTransferRate();
        this.totalInputRate = stats.totalInputRate();
        // 两个「当前值」是实测的：储能取整段池子里的数，输入速率取本 tick 收进来的量（没人供电时就是 0）。
        this.currentEnergy = this.host.storedEnergy();
        // 与监控器同源：近 1 秒均值（不是本 tick 峰值 + 线性衰减的那个口径）。
        this.currentInputRate = this.host.averageInputRate();
        this.upgradeModules = stats.upgradeModules();

        // 升级容量模块数变化时卡也可能跟着掉/多出来，所以 stats 一变就重扫一次聚合桶。
        if (!stats.equals(this.lastRefreshedStats)) {
            refreshUpgradeBuckets();
            this.lastRefreshedStats = stats;
        }
    }

    /**
     * 扫一遍结构里的升级容量模块，按卡种聚合出 4 个桶与件数快照。
     *
     * <p>聚合键按 {@link UpgradeCards.Kind}：四类卡各占固定一格（能源卡 / 大型能源卡 / 超容卡 / 大型超容卡），
     * 因此槽位显示位置稳定，不会因为放入顺序不同而乱跳。</p>
     */
    private void refreshUpgradeBuckets() {
        var representatives = new ItemStack[UPGRADE_SLOT_COUNT];
        var counts = new int[UPGRADE_SLOT_COUNT];
        for (var module : this.host.structureUpgradeModules()) {
            var stack = module.card();
            if (stack.isEmpty()) {
                continue;
            }
            var kind = UpgradeCards.kindOf(stack);
            if (kind == null) {
                continue;
            }
            int index = kind.ordinal();
            if (index < 0 || index >= UPGRADE_SLOT_COUNT) {
                continue;
            }
            if (counts[index] == 0) {
                representatives[index] = stack.copyWithCount(1);
            }
            counts[index]++;
        }
        var snapshot = new StringBuilder();
        int used = 0;
        for (int index = 0; index < UPGRADE_SLOT_COUNT; index++) {
            this.upgradeBuckets[index] = counts[index] > 0
                    ? new ComponentKind(representatives[index], counts[index])
                    : null;
            used += counts[index];
            if (index > 0) {
                snapshot.append(',');
            }
            snapshot.append(counts[index]);
        }
        this.upgradeUsed = used;
        this.slotCountSnapshot = snapshot.toString();
    }

    /**
     * 把若干个同种升级卡摊到各升级容量模块的空槽上（放入路径的唯一落点）。
     *
     * <p>每块模块只有一个槽、一槽一张卡：按结构顺序填空槽，填满为止。</p>
     */
    private int installInto(ItemStack one, int count) {
        int placed = 0;
        for (var module : this.host.structureUpgradeModules()) {
            if (placed >= count) {
                break;
            }
            if (module.isEmpty() && module.insertCard(one)) {
                placed++;
            }
        }
        return placed;
    }

    /**
     * 从升级容量模块里取出若干个「和 {@code prototype} 同一种」的卡（按结构顺序取，取完为止）。
     *
     * <p>匹配先用 {@link UpgradeCards#isSameKind}（物品 + 数据组件），不够再按同物品兜底——与聚合桶同一套
     * 防复制口径：聚合缓存与真实底料在极短窗口内可能不同步，宁可少报也不要凭空多出一张卡。</p>
     */
    private int uninstallFrom(ItemStack prototype, int count) {
        int removed = uninstallMatching(prototype, count, true);
        if (removed < count) {
            removed += uninstallMatching(prototype, count - removed, false);
        }
        return removed;
    }

    private int uninstallMatching(ItemStack prototype, int count, boolean sameVariantOnly) {
        int removed = 0;
        for (var module : this.host.structureUpgradeModules()) {
            if (removed >= count) {
                break;
            }
            var stack = module.card();
            if (stack.isEmpty()) {
                continue;
            }
            boolean matches = sameVariantOnly ? UpgradeCards.isSameKind(stack, prototype)
                    : stack.getItem() == prototype.getItem();
            if (matches) {
                module.takeCard();
                removed++;
            }
        }
        return removed;
    }

    /**
     * 升级卡槽用的库存：按卡种聚合的视图，共 4 个桶。
     *
     * <p>底层没有第二份数据：读的时候扫一遍结构里的升级容量模块，把同种卡并成一格；写的时候不动那一格的
     * 「位置」，而是把卡摊到各模块的空槽上（{@link #installInto}）。总张数由升级容量模块数封顶。</p>
     *
     * <p>表示栈的件数按 {@link #MAX_REPORTED_COUNT} 封顶：真实件数常常远超一叠，而栈本身只是个桶（一格 =
     * 一种卡），给它个数只为搬运量服务；显示值由屏幕画。</p>
     */
    private final class ModuleComponentInventory implements InternalInventory {

        private final ItemStack[] clientMirror = new ItemStack[UPGRADE_SLOT_COUNT];

        private ModuleComponentInventory() {
            Arrays.fill(this.clientMirror, ItemStack.EMPTY);
        }

        @Override
        public int size() {
            return UPGRADE_SLOT_COUNT;
        }

        /** 从这一格代表的桶里抽走若干张（对帐写入用，见 {@code ComponentBucketSlot#set}）。 */
        private void removeKind(int slotIndex, int count) {
            var kind = kindAt(slotIndex);
            if (kind == null) {
                return;
            }
            int removed = uninstallFrom(kind.stack(), count);
            if (removed > 0) {
                refreshUpgradeBuckets();
            }
        }

        /** 该格对应的聚合条目；越界或这一格还没用到时给 {@code null}。 */
        @Nullable
        private ComponentKind kindAt(int slot) {
            return slot >= 0 && slot < UPGRADE_SLOT_COUNT ? upgradeBuckets[slot] : null;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot < 0 || slot >= UPGRADE_SLOT_COUNT) {
                return ItemStack.EMPTY;
            }
            if (!isServerSide()) {
                return this.clientMirror[slot];
            }
            var kind = kindAt(slot);
            if (kind == null) {
                return ItemStack.EMPTY;
            }
            // 件数要报出来，原版才知道「这一格有几张」（见 MAX_REPORTED_COUNT）；超过上限的部分由屏幕画。
            return kind.stack().copyWithCount(Math.min(kind.count(), MAX_REPORTED_COUNT));
        }

        @Override
        public void setItemDirect(int slot, ItemStack stack) {
            // 镜像只在客户端有意义（服务端读路径不问它），服务端写进来只会白占一格引用。
            if (!isServerSide() && slot >= 0 && slot < UPGRADE_SLOT_COUNT) {
                this.clientMirror[slot] = stack;
            }
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (!UpgradeCards.isUpgradeCard(stack)) {
                return false;
            }
            int kindIndex = UpgradeCards.kindOf(stack).ordinal();
            if (kindIndex < 0 || kindIndex >= UPGRADE_SLOT_COUNT) {
                return false;
            }
            if (upgradeUsed >= upgradeModules) {
                return false;
            }
            var current = kindAt(slot);
            return current == null || UpgradeCards.isSameKind(current.stack(), stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            // 一格能放多少由「结构还剩多少名额」封顶，而那名额随时在变。这里报一个不限额，真正拦在 insertItem 里
            // 按当时的名额算；报一个固定值会让 UI 把多余的量默默丢掉，玩家看到的是「放了却少了」。
            return Integer.MAX_VALUE;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !UpgradeCards.isUpgradeCard(stack)) {
                return stack;
            }
            int kindIndex = UpgradeCards.kindOf(stack).ordinal();
            if (kindIndex < 0 || kindIndex >= UPGRADE_SLOT_COUNT) {
                return stack;
            }
            var current = kindAt(slot);
            if (current != null && !UpgradeCards.isSameKind(current.stack(), stack)) {
                return stack;
            }
            int room = upgradeModules - upgradeUsed;
            if (room <= 0) {
                return stack;
            }
            int count = Math.min(stack.getCount(), room);
            if (!simulate) {
                int placed = installInto(stack.copyWithCount(1), count);
                if (placed > 0) {
                    refreshUpgradeBuckets();
                }
                return placed >= stack.getCount() ? ItemStack.EMPTY
                        : stack.copyWithCount(stack.getCount() - placed);
            }
            return count >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - count);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            var kind = kindAt(slot);
            if (kind == null || amount <= 0) {
                return ItemStack.EMPTY;
            }
            int count = Math.min(amount, kind.count());
            if (count <= 0) {
                return ItemStack.EMPTY;
            }
            if (!simulate) {
                int removed = uninstallFrom(kind.stack(), count);
                if (removed > 0) {
                    refreshUpgradeBuckets();
                }
                return removed <= 0 ? ItemStack.EMPTY : kind.stack().copyWithCount(removed);
            }
            return kind.stack().copyWithCount(count);
        }
    }
}