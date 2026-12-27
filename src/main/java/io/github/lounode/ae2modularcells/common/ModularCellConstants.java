package io.github.lounode.ae2modularcells.common;

/**
 * 多方块的尺寸、上限与系数的默认值。
 *
 * <p>尺寸与上界（{@link #MIN_SIDE} / {@link #MAX_SIDE} / {@link #MAX_BLOCKS}）是编译期常量：它们决定数组、
 * 位图与迭代上限，不进配置。</p>
 *
 * <p>旧的「存储组件」折扣、数量加成与速率侧折扣已随组件槽体系一起移除；容量公式现在由升级卡给出
 * （见 {@link io.github.lounode.ae2modularcells.common.logic.CellMath} 与 {@link UpgradeCards}），
 * 这里只剩输入比例 {@link #INPUT_RATIO}（f_in）——它是唯一还开放的公式系数，运行时取值见
 * {@code common.config.ModularCellConfig}。</p>
 */
public final class ModularCellConstants {

    /** 多方块最小边长（3×3×3 = 27 个方块）。 */
    public static final int MIN_SIDE = 3;

    /** 多方块最大边长（16×16×16）。 */
    public static final int MAX_SIDE = 16;

    /**
     * 单段结构的方块数上限 = {@link #MAX_SIDE}³。
     *
     * <p>上界针对的是「结构边长」。未成型的单个方块在 GUI 里显示为边长 1，那是展示口径，不在
     * {@link #isValidSide} 的合法区间里——别拿它去当合法结构判断。</p>
     */
    public static final int MAX_BLOCKS = MAX_SIDE * MAX_SIDE * MAX_SIDE;

    /**
     * 输入比例系数 f_in：充能速率 = 总速率 × f_in，再被等级的 V_in_max 夹住。
     *
     * <p>取 0.5 而不是 1.0：放电（供应网络）保持全速，充能侧折半，避免一座超大结构在几秒内被灌满
     * 而失去「容量」这件事的意义。这里是默认值，运行时取值见 {@code common.config.ModularCellConfig}。</p>
     */
    public static final double INPUT_RATIO = 0.5D;

    private ModularCellConstants() {
    }

    /** 边长是否在合法区间内。 */
    public static boolean isValidSide(int side) {
        return side >= MIN_SIDE && side <= MAX_SIDE;
    }
}