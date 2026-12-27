package io.github.lounode.ae2modularcells.common.logic;

import io.github.lounode.ae2modularcells.common.EnergyCellTier;
import io.github.lounode.ae2modularcells.common.ModularCellTiers;
import io.github.lounode.ae2modularcells.common.UpgradeTotals;

/**
 * 一段结构（或一块独立模块）的能量账目快照。
 *
 * <p>只装结果，不算公式——数由 {@link CellMath} 算好后传进来。菜单展示、后续的能量池接入都从这里取数，
 * 免得同一个结构在两处各算一遍、算出两个值。</p>
 *
 * <p><b>混等级后「等级」是两个不同的东西</b>：{@link #tier} 是这段里最高的那一档，只用于界面文案；
 * {@link #tierMask} 记录出现了哪几档，用于界面区分「一段同等级」与「混拼」。两个上限（{@code V_max} /
 * {@code V_in_max}）是**逐块提供量之和**（见 {@link #rateCapSum} / {@link #inputCapSum}），与代表等级无关。</p>
 *
 * <p><b>升级卡统计也在快照里</b>（{@link #upgrades}）：卡一装一卸账目就变，快照自然变化，终端靠
 * {@link #equals} 判断要不要重填窗口——不需要另加一条「卡内容比对」。它同样是结构级稳定的（只随结构/卡变）。</p>
 *
 * @param tier              整段的代表等级 = 出现过的最高档（只用于界面文案）
 * @param tierMask          出现过的等级位掩码
 * @param side              边长；未成型的单块按展示口径记 1
 * @param totalCapacity     总容量 T
 * @param summedModuleRate  未收口的模块速率之和 Σ V_j
 * @param totalTransferRate 总速率 T_v = min(Σ V_j, Σ V_max_j)
 * @param totalInputRate    总输入速率 T_in = min(T_v × f_in, Σ V_in_max_j)
 * @param rateCapSum        整段速率上限之和 Σ V_max_j
 * @param inputCapSum       整段输入上限之和 Σ V_in_max_j
 * @param upgrades          升级统计（储能模块数、升级容量模块数、四类卡张数）
 */
public record StructureStats(EnergyCellTier tier, int tierMask, int side, long totalCapacity,
        long summedModuleRate, long totalTransferRate, long totalInputRate, long rateCapSum,
        long inputCapSum, UpgradeTotals upgrades) {

    public StructureStats {
        upgrades = upgrades == null ? UpgradeTotals.ZERO : upgrades;
    }

    /** 结构内的方块数（边长³）。 */
    public int moduleCount() {
        return side * side * side;
    }

    /** 储能模块（贡献容量的那几块）的方块数；未成型的单块记 0。 */
    public int storageModules() {
        return upgrades.storageModules();
    }

    /** 升级容量模块的方块数。 */
    public int upgradeModules() {
        return upgrades.upgradeModules();
    }

    /** 这一段里出现过几种等级；1 表示整段同等级，>1 表示混拼。 */
    public int tierCount() {
        return Integer.bitCount(tierMask);
    }

    /** 整段是不是混拼了多档模块。 */
    public boolean isMixedTiers() {
        return tierCount() > 1;
    }

    /** 按容量、速率与两级上限收口账目，避免每个调用方各写一次 min。 */
    public static StructureStats of(EnergyCellTier tier, int tierMask, int side, long totalCapacity,
            long summedModuleRates, long summedMaxTransferRates, long summedMaxInputRates, UpgradeTotals upgrades) {
        long transfer = CellMath.totalTransferRate(summedModuleRates, summedMaxTransferRates);
        return new StructureStats(tier, tierMask, side, totalCapacity, summedModuleRates, transfer,
                CellMath.totalInputRate(transfer, summedMaxInputRates), summedMaxTransferRates,
                summedMaxInputRates, upgrades);
    }

    /** 没有升级卡时的 {@link #of} 重载。 */
    public static StructureStats of(EnergyCellTier tier, int tierMask, int side, long totalCapacity,
            long summedModuleRates, long summedMaxTransferRates, long summedMaxInputRates) {
        return of(tier, tierMask, side, totalCapacity, summedModuleRates, summedMaxTransferRates,
                summedMaxInputRates, UpgradeTotals.ZERO);
    }

    /**
     * 单块（未成型的独立元件）的账目：边长记 1，容量与速率按这一块自己的基础值算。
     *
     * <p>独立元件挂不上升级容量模块（卡只能存在结构里的升级模块上），所以升级统计全部为零。</p>
     */
    public static StructureStats single(EnergyCellTier tier) {
        return of(tier, tierBit(tier), 1, tier.baseCapacity(), tier.baseTransferRate(),
                tier.maxTransferRate(), tier.maxInputRate(), UpgradeTotals.ZERO);
    }

    /** 某一档对应的位掩码位：位号就是等级在注册表里的整数 id（也就是注册顺序）。 */
    public static int tierBit(EnergyCellTier tier) {
        return ModularCellTiers.bitOf(tier);
    }
}