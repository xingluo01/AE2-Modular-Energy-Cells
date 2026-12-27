package io.github.lounode.ae2modularcells.common.logic;

import java.util.List;
import java.util.function.IntFunction;

import org.jetbrains.annotations.Nullable;

import io.github.lounode.ae2modularcells.common.EnergyCellTier;

/**
 * 终端行表：把「整段结构有哪些可配置的东西」摊成一行一行，给滚动窗口用。
 *
 * <p>行表是幂等的纯函数——同样的输入永远得到同样的行序。服务端按它填窗口内容，客户端按它算本地行表；
 * 两端必须算出同一张表，否则滚动后槽位会错位。所以两端拿到的是同一组数（储能模块按档计数、升级容量模块数、
 * 已装升级卡的种类数），构建口径都在这里。</p>
 *
 * <p>行序：</p>
 * <ol>
 *   <li><b>升级容量模块组</b>（只要有至少一块才出现）：一条标题行 {@link #upgradeTitle()}，随后是若干聚合卡槽行
 *       {@link #upgradeSlots(int)}。每行 {@value #SLOTS_PER_ROW} 格；一格一种已装升级卡（相同卡聚合计数），
 *       行数按已装卡的<b>种类数</b>延伸，至少一行（空表也留一行给玩家装第一张卡）。</li>
 *   <li><b>储能模块各档标题行</b>（只出现结构里实际有的档）：{@link #title(EnergyCellTier)}。储能模块不再有
 *       自己的组件槽，所以标题行后面没有槽位行。</li>
 * </ol>
 */
public final class TerminalRows {

    /** 每个聚合行能放的槽位数（12 格，与界面一行 12 个组件格一致）。 */
    public static final int SLOTS_PER_ROW = 12;

    /**
     * 行表里的一行。
     *
     * @param tier      这一行属于哪一档储能模块；{@code null} 表示升级容量模块组（与档位无关）
     * @param title     是标题行（显示图标与文案，不画槽位）还是槽位行
     * @param firstKind 槽位行的起始种类下标（第 {@code column} 格对应种类 {@code firstKind + column}）
     */
    public record Row(@Nullable EnergyCellTier tier, boolean title, int firstKind) {

        /** 是不是升级容量模块组（{@link #tier()} 为 null 的那一组）。 */
        public boolean isUpgradeGroup() {
            return this.tier == null;
        }

        /** 某一档的标题行。 */
        public static Row title(EnergyCellTier tier) {
            return new Row(tier, true, 0);
        }

        /** 某一档的槽位行（储能模块已无组件槽，保留工厂给外部/旧调用口径，界面不再为它排槽）。 */
        public static Row slots(EnergyCellTier tier, int firstKind) {
            return new Row(tier, false, firstKind);
        }

        /** 升级容量模块组的标题行。 */
        public static Row upgradeTitle() {
            return new Row(null, true, 0);
        }

        /** 升级容量模块组的聚合槽位行。 */
        public static Row upgradeSlots(int firstKind) {
            return new Row(null, false, firstKind);
        }
    }

    private TerminalRows() {
    }

    /**
     * 组一张行表（先清空 {@code out}）。
     *
     * @param moduleCounts     按「等级在注册表里的下标」给储能模块数；越界或负数当 0
     * @param upgradeModules   结构里的升级容量模块方块数（0 表示不排升级组）
     * @param upgradeCardKinds 已装升级卡的种类数（决定升级组后面排几行聚合槽）
     * @param out              输出列表
     */
    public static void build(IntFunction<Integer> moduleCounts, int upgradeModules, int upgradeCardKinds,
            List<Row> out) {
        out.clear();
        if (upgradeModules > 0) {
            out.add(Row.upgradeTitle());
            int lines = Math.max(0, upgradeCardKinds) / SLOTS_PER_ROW + 1;
            for (int line = 0; line < lines; line++) {
                out.add(Row.upgradeSlots(line * SLOTS_PER_ROW));
            }
        }
        var tiers = io.github.lounode.ae2modularcells.common.ModularCellTiers.all();
        for (int index = 0; index < tiers.size(); index++) {
            Integer count = moduleCounts.apply(index);
            if (count != null && count > 0) {
                out.add(Row.title(tiers.get(index)));
            }
        }
    }
}