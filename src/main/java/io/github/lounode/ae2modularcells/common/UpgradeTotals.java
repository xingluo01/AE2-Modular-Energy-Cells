package io.github.lounode.ae2modularcells.common;

/**
 * 一段结构里与「升级」有关的数：储能模块数、升级容量模块数，以及四类升级卡的张数。
 *
 * <p>它只装数，不算容量公式——公式在 {@link io.github.lounode.ae2modularcells.common.logic.CellMath}。
 * 超容卡生效张数的配对规则也在这里给出（{@link #effectiveAdvancedSuperCards()} /
 * {@link #effectiveSuperCards()}）：</p>
 *
 * <pre>
 * b' = min(b, s)              （大型超容卡先配，最多与储能模块数相同）
 * a' = min(a, s − b')         （超容卡再配剩下的储能模块）
 * </pre>
 *
 * <p>{@code s} 是结构里<b>储能模块</b>的方块数（不是升级容量模块数）。超出的超容卡仍留在槽里、结构照常成型，
 * 只是不参与乘算——这就是「每张超容卡至少要有一个储能模块配对，否则不生效」的全部实现。能源卡与大型能源卡
 * 不参与配对，装几张就平添几份。</p>
 *
 * @param storageModules           储能模块方块数（s）
 * @param upgradeModules           升级容量模块方块数
 * @param energyCards              AE2 能源卡张数
 * @param greaterEnergyCards       MEGA 大型能源卡张数
 * @param superCapacityCards       超容卡张数（a）
 * @param advancedSuperCapacityCards 大型超容卡张数（b）
 */
public record UpgradeTotals(int storageModules, int upgradeModules, int energyCards, int greaterEnergyCards,
        int superCapacityCards, int advancedSuperCapacityCards) {

    /** 什么卡都没有、也没有升级模块时的零值（未成型的单块用）。 */
    public static final UpgradeTotals ZERO = new UpgradeTotals(0, 0, 0, 0, 0, 0);

    public UpgradeTotals {
        storageModules = Math.max(0, storageModules);
        upgradeModules = Math.max(0, upgradeModules);
        energyCards = Math.max(0, energyCards);
        greaterEnergyCards = Math.max(0, greaterEnergyCards);
        superCapacityCards = Math.max(0, superCapacityCards);
        advancedSuperCapacityCards = Math.max(0, advancedSuperCapacityCards);
    }

    /** 实际参与乘算的大型超容卡张数 {@code b'}。 */
    public int effectiveAdvancedSuperCards() {
        return Math.min(advancedSuperCapacityCards, storageModules);
    }

    /** 实际参与乘算的超容卡张数 {@code a'}：先扣掉大型超容卡占用的配对名额。 */
    public int effectiveSuperCards() {
        return Math.min(superCapacityCards, Math.max(0, storageModules - effectiveAdvancedSuperCards()));
    }

    /** 已装升级卡总张数（四类相加），终端标题行的「已装配 a / b」与聚合桶计数用。 */
    public int installedCards() {
        return energyCards + greaterEnergyCards + superCapacityCards + advancedSuperCapacityCards;
    }

    /** 每增加一张卡后的新计数（结构重算时逐块累加用）。 */
    public UpgradeTotals plusCard(UpgradeCards.Kind kind) {
        return switch (kind) {
            case ENERGY -> new UpgradeTotals(storageModules, upgradeModules, energyCards + 1, greaterEnergyCards,
                    superCapacityCards, advancedSuperCapacityCards);
            case GREATER_ENERGY -> new UpgradeTotals(storageModules, upgradeModules, energyCards,
                    greaterEnergyCards + 1, superCapacityCards, advancedSuperCapacityCards);
            case SUPER_CAPACITY -> new UpgradeTotals(storageModules, upgradeModules, energyCards, greaterEnergyCards,
                    superCapacityCards + 1, advancedSuperCapacityCards);
            case ADVANCED_SUPER_CAPACITY -> new UpgradeTotals(storageModules, upgradeModules, energyCards,
                    greaterEnergyCards, superCapacityCards, advancedSuperCapacityCards + 1);
        };
    }
}