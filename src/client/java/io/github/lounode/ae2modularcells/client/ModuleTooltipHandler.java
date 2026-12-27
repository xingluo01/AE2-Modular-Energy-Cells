package io.github.lounode.ae2modularcells.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import io.github.lounode.ae2modularcells.AE2ModularCells;
import io.github.lounode.ae2modularcells.client.gui.NumberDisplayMode;
import io.github.lounode.ae2modularcells.common.block.EnergyCellModuleBlock;
import io.github.lounode.ae2modularcells.common.block.UpgradeCapacityModuleBlock;

/**
 * 物品 tooltip 补充：储能模块方块物品的基础储能，以及升级容量模块的功能说明。
 *
 * <p><b>数值一律现推，不写死</b>：从物品底下的那个 {@link EnergyCellModuleBlock} 取它的
 * {@code EnergyCellTier}（{@code baseCapacity()}），再按当前 {@link NumberDisplayMode} 格式化为带合适后缀的
 * 数字，拼成「基础储能：<灰色>N AE</灰色>」的 tooltip——不靠语言文件手工登记每个等级的数字。谁注册的等级都
 * 自动带上这一行；旧版输入速率上限一行随模块不再提供输入上限一起删除。</p>
 *
 * <p><b>为什么不给物品写 {@code appendHoverText}</b>：那要求每个模块物品是一个自定义 Item 子类。而 KubeJS
 * 那边的 {@code ModuleItemBuilder} 交出来的就是普通 {@code BlockItem}，第三方也可能自己 {@code new BlockItem}——
 * 逐个去改就等于「新增一种注册方式就得记得再实现一次」。挂在事件上则只看「这个物品装的是不是模块方块」，
 * 判断口径与注册方式无关。</p>
 *
 * <p><b>数字走 {@link NumberDisplayMode}</b>：与终端里的读数同一个模式，玩家在终端那枚按钮上切了计数方式，
 * 这里跟着变。它是客户端的显示偏好（静态、不进存档），所以这个处理器也必须在客户端源集——服务端既不需要
 * 也读不到它。</p>
 */
@EventBusSubscriber(modid = AE2ModularCells.MOD_ID, value = Dist.CLIENT)
public final class ModuleTooltipHandler {

    /** 基础储能行的标签键；数字由代码按注册值生成，语言文件里只有标签、没有数字。 */
    private static final String BASE_CAPACITY_LABEL = "tooltip.ae2modularcells.base_capacity_label";

    private ModuleTooltipHandler() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        var lines = event.getToolTip();
        var module = moduleBlockOf(stack);
        if (module != null) {
            var tier = module.tier();
            var value = Component.literal(NumberDisplayMode.current().format(tier.baseCapacity()) + " AE")
                    .withStyle(ChatFormatting.GRAY);
            lines.add(Component.translatable(BASE_CAPACITY_LABEL).append(value));
            return;
        }
        if (stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof UpgradeCapacityModuleBlock) {
            var slots = Component.literal(String.valueOf(UpgradeCapacityModuleBlock.UPGRADE_SLOT_COUNT))
                    .withStyle(ChatFormatting.GRAY);
            lines.add(Component.translatable("tooltip.ae2modularcells.upgrade_capacity_module.1").append(slots));
            lines.add(Component.translatable("tooltip.ae2modularcells.upgrade_capacity_module.2"));
        }
    }

    /** 物品底下的方块是模块方块时给出它，否则 {@code null}。这是「是不是模块物品」的唯一判据。 */
    private static EnergyCellModuleBlock moduleBlockOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof EnergyCellModuleBlock module) {
            return module;
        }
        return null;
    }
}