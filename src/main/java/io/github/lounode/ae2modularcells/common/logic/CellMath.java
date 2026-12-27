package io.github.lounode.ae2modularcells.common.logic;

import io.github.lounode.ae2modularcells.common.ModularCellConstants;
import io.github.lounode.ae2modularcells.common.UpgradeCards;
import io.github.lounode.ae2modularcells.common.UpgradeTotals;
import io.github.lounode.ae2modularcells.common.config.ModularCellConfig;

/**
 * 容量与速率的计算口径——只在这里实现一次。
 *
 * <pre>
 * 总容量   T    = Σ A_j × 1.0035^a' × 1.007^b' + 1.6M × n能源 + 12.8M × n高级能源
 * 总速率   T_v  = min(Σ V_j, Σ V_max_j)
 * 总输入   T_in = min(T_v × f_in, Σ V_in_max_j)
 * </pre>
 *
 * <p>符号：{@code Σ A_j} 是结构里所有储能模块的基础容量之和（逐块按自己那一档的 A）；{@code a} / {@code b} 是
 * 装在升级容量模块里的超容卡 / 高级超容卡张数，生效张数 {@code a'} / {@code b'} 由
 * {@link UpgradeTotals#effectiveSuperCards()} / {@link UpgradeTotals#effectiveAdvancedSuperCards()} 给出：
 * 每张超容卡必须占一个储能模块的配对名额（先配高级超容卡），多余的卡留在槽里但不参与乘算。两张能源卡不参与
 * 配对，装几张就平添几份固定 AE。</p>
 *
 * <p>旧版的「存储组件」体系已整体退役：储能模块不再有组件槽，速率只按每块自己的基础速率 V 求和（上限仍是逐块
 * {@code V_max} 之和）。{@code f_in} 描述输入口径，可配（默认值在 {@link ModularCellConstants}，运行时取
 * {@code ModularCellConfig}）。</p>
 */
public final class CellMath {

    private CellMath() {
    }

    /**
     * 整段结构的总容量 {@code T}。
     *
     * <p>乘算部分先按 {@code double} 算完再四舍五入，平添部分按整数加——能源卡的平添值不受任何倍率影响
     * （与血魔法的容量符文 / 超容符文分工一致：能源卡=容量符文，超容卡=超容符文）。</p>
     *
     * @param baseCapacitySum 结构里所有储能模块的基础容量之和 {@code Σ A_j}
     * @param totals          这一段结构的升级统计（含储能模块数与四类卡张数）；{@code null} 当零值
     */
    public static long totalCapacity(long baseCapacitySum, UpgradeTotals totals) {
        long base = Math.max(0L, baseCapacitySum);
        if (totals == null) {
            return base;
        }
        int effectiveSuper = totals.effectiveSuperCards();
        int effectiveAdvancedSuper = totals.effectiveAdvancedSuperCards();
        double multiplier = Math.pow(UpgradeCards.SUPER_MULTIPLIER, effectiveSuper)
                * Math.pow(UpgradeCards.ADVANCED_SUPER_MULTIPLIER, effectiveAdvancedSuper);
        double scaled = base * multiplier;
        long flat = UpgradeCards.ENERGY_CARD_AE * (long) totals.energyCards()
                + UpgradeCards.GREATER_ENERGY_CARD_AE * (long) totals.greaterEnergyCards();
        double total = scaled + (double) flat;
        if (!Double.isFinite(total) || total >= (double) Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return Math.max(0L, Math.round(total));
    }

    /** 总传输速率：各模块基础速率之和，再被「各块上限之和」收口：{@code T_v = min(Σ V_j, Σ V_max_j)}。 */
    public static long totalTransferRate(long summedModuleRates, long summedMaxTransferRates) {
        return Math.min(Math.max(0L, summedModuleRates), Math.max(0L, summedMaxTransferRates));
    }

    /** 总输入速率：{@code T_in = min(T_v × f_in, Σ V_in_max_j)}，充能方向比放电方向更紧。 */
    public static long totalInputRate(long totalTransferRate, long summedMaxInputRates) {
        long input = Math.round(totalTransferRate * ModularCellConfig.inputRatio());
        return Math.min(input, Math.max(0L, summedMaxInputRates));
    }
}