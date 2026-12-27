package io.github.lounode.ae2modularcells.common;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import io.github.lounode.ae2modularcells.AEModularCellsRegistries;

/**
 * 升级卡识别与数值的唯一入口。
 *
 * <p>升级容量模块（{@link io.github.lounode.ae2modularcells.common.block.UpgradeCapacityModuleBlock}）的
 * 一个槽只收这四类卡：</p>
 * <ul>
 *   <li>{@code ae2:energy_card}（AE2 能源卡）：平添 {@value #ENERGY_CARD_AE} AE；</li>
 *   <li>{@code megacells:greater_energy_card}（MEGA 大型能源卡）：平添 {@value #GREATER_ENERGY_CARD_AE} AE；</li>
 *   <li>本模组「超容卡」：对结构的基础储能乘 {@value #SUPER_MULTIPLIER}（可叠加）；</li>
 *   <li>本模组「大型超容卡」：对结构的基础储能乘 {@value #ADVANCED_SUPER_MULTIPLIER}（可叠加）。</li>
 * </ul>
 *
 * <p>外部模组的卡按<b>注册名</b>识别，不引用它们的类：MEGA 是可选邻居，装机里没有它时只是认不出那张卡，
 * 不会因为类加载失败把整个模组拖下水。</p>
 *
 * <p>倍率与平添值是容量公式的一部分，属于卡常量，<b>不进配置</b>（与旧的存储组件口径一致）。</p>
 */
public final class UpgradeCards {

    /** AE2 能源卡的注册名。 */
    public static final ResourceLocation AE2_ENERGY_CARD = ResourceLocation.fromNamespaceAndPath("ae2", "energy_card");

    /** MEGA Cells 大型能源卡的注册名。 */
    public static final ResourceLocation MEGA_GREATER_ENERGY_CARD = ResourceLocation.fromNamespaceAndPath("megacells",
            "greater_energy_card");

    /** AE2 能源卡平添的 AE 数（与 AE2 本体给能量元件加的值一致）。 */
    public static final long ENERGY_CARD_AE = 1_600_000L;

    /** MEGA 大型能源卡平添的 AE 数。 */
    public static final long GREATER_ENERGY_CARD_AE = 12_800_000L;

    /** 超容卡对基础储能的倍率：每张生效 ×1.0035。 */
    public static final double SUPER_MULTIPLIER = 1.0035D;

    /** 大型超容卡对基础储能的倍率：每张生效 ×1.007。 */
    public static final double ADVANCED_SUPER_MULTIPLIER = 1.007D;

    /** 四类升级卡。枚举顺序同时是终端里聚合桶的稳定排序口径。 */
    public enum Kind {
        /** AE2 能源卡：平添固定 AE。 */
        ENERGY,
        /** MEGA 大型能源卡：平添更多固定 AE。 */
        GREATER_ENERGY,
        /** 超容卡：乘基础储能。 */
        SUPER_CAPACITY,
        /** 大型超容卡：乘更高的基础储能倍率。 */
        ADVANCED_SUPER_CAPACITY
    }

    private UpgradeCards() {
    }

    /** 这张卡属于哪一类；不是升级卡时给 {@code null}。 */
    @Nullable
    public static Kind kindOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (AE2_ENERGY_CARD.equals(id)) {
            return Kind.ENERGY;
        }
        if (MEGA_GREATER_ENERGY_CARD.equals(id)) {
            return Kind.GREATER_ENERGY;
        }
        if (stack.is(AEModularCellsRegistries.SUPER_CAPACITY_CARD.get())) {
            return Kind.SUPER_CAPACITY;
        }
        if (stack.is(AEModularCellsRegistries.ADVANCED_SUPER_CAPACITY_CARD.get())) {
            return Kind.ADVANCED_SUPER_CAPACITY;
        }
        return null;
    }

    /** 是不是能插进升级容量模块的升级卡。 */
    public static boolean isUpgradeCard(ItemStack stack) {
        return kindOf(stack) != null;
    }

    /**
     * 同一口径的「同一种卡」：物品 + 数据组件都要一致。
     *
     * <p>终端聚合分格、取件匹配与槽位守卫三处必须同口径，否则客户端画出来的格子与服务端取出来的东西会对不上。</p>
     */
    public static boolean isSameKind(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b);
    }

    /** 这张卡给整段结构带来的平添 AE（只对两类能源卡有意义，其余给 0）。 */
    public static long flatAe(Kind kind) {
        return switch (kind) {
            case ENERGY -> ENERGY_CARD_AE;
            case GREATER_ENERGY -> GREATER_ENERGY_CARD_AE;
            default -> 0L;
        };
    }
}