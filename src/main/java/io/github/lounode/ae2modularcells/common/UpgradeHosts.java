package io.github.lounode.ae2modularcells.common;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;

import io.github.lounode.ae2modularcells.AEModularCellsRegistries;
import io.github.lounode.ae2modularcells.api.ModularCellsApi;

/**
 * 模块管理终端的 AE 升级卡宿主注册。
 *
 * <p>AE2 的升级卡（{@code UpgradeCardItem}）自带一套自动 tooltip：{@code Upgrades.add(card, host, max, group)}
 * 登记过的宿主会出现在卡片的「可安装于」区段里，同一个 {@code tooltipGroup} 的多个宿主合并成一行。
 * 本模组的终端不是独立物品，而是从任意一块储能模块右键打开的，所以把全部已注册模块方块物品都登记成宿主，
 * 并用终端标题作 tooltip 分组名——卡片上显示的宿主就是「模块管理终端」。</p>
 *
 * <p>数量上限只用于 AE2 的 tooltip 显示：终端真正的可装张数由结构里的升级容量模块数动态决定
 * （见 {@code EnergyModuleTerminalMenu}），这里取结构方块数上界 {@link ModularCellConstants#MAX_BLOCKS}，
 * 不参与实际槽位校验。</p>
 *
 * <p>在 {@code FMLCommonSetupEvent} 里调用：此时方块/物品注册表已填满，AE2 与可选的 MEGA Cells 物品都能按
 * 注册名安全查到；MEGA 不在场时按 {@link Items#AIR} 跳过，不加载它的类。</p>
 */
public final class UpgradeHosts {

    /** 终端作为升级宿主的自动 tooltip 分组名（同时显示在卡片「可安装于」下）。 */
    private static final String TERMINAL_GROUP_KEY = "gui.ae2modularcells.energy_module_terminal.title";

    /** 静态显示用的可装上限：一个结构最多这么多块升级容量模块。 */
    private static final int MAX_INSTALLABLE = ModularCellConstants.MAX_BLOCKS;

    private UpgradeHosts() {
    }

    /** 把所有模块方块物品登记为四类升级卡的终端宿主。 */
    public static void register() {
        List<ItemLike> hosts = new ArrayList<>();
        for (var set : ModularCellsApi.allModuleBlockSets()) {
            hosts.add(set.item());
        }
        if (hosts.isEmpty()) {
            return;
        }

        List<ItemLike> cards = new ArrayList<>();
        cards.add(AEItems.ENERGY_CARD);
        Item greaterEnergy = BuiltInRegistries.ITEM.get(UpgradeCards.MEGA_GREATER_ENERGY_CARD);
        if (greaterEnergy != Items.AIR) {
            cards.add(greaterEnergy);
        }
        cards.add(AEModularCellsRegistries.SUPER_CAPACITY_CARD.get());
        cards.add(AEModularCellsRegistries.ADVANCED_SUPER_CAPACITY_CARD.get());

        for (var card : cards) {
            for (var host : hosts) {
                Upgrades.add(card, host, MAX_INSTALLABLE, TERMINAL_GROUP_KEY);
            }
        }
    }
}