package io.github.lounode.ae2modularcells.client.gui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.UpgradesPanel;
import appeng.core.localization.GuiText;
import appeng.menu.SlotSemantics;

import io.github.lounode.ae2modularcells.AEModularCellsRegistries;
import io.github.lounode.ae2modularcells.common.UpgradeCards;
import io.github.lounode.ae2modularcells.common.menu.EnergyModuleTerminalMenu;

/**
 * 模块管理终端的屏幕。
 *
 * <p>布局与几何全部来自样式文档（{@code assets/ae2/screens/ae2modularcells/energy_module_terminal.json}）：
 * 代码只按 id 取贴图，不写死坐标；文档里少声明一个 id 就会在开屏时抛异常把玩家踢下线（自检脚本
 * {@code tools/check-screen-widgets.cjs} 就是为此存在）。</p>
 *
 * <p>面板采用 AE 风格的紧凑布局（176×168）：上方内框里是储能与输入速率两条横向进度条，下方是玩家物品栏；
 * 升级槽不占面板格子，而是挂载在面板右侧的 AE 标准升级栏（{@link UpgradesPanel}），固定 4 格。升级卡的
 * 真实张数与每格可放入上限由结构里的升级容量模块数决定（见菜单）。</p>
 */
public class EnergyModuleTerminalScreen extends AEBaseScreen<EnergyModuleTerminalMenu> {

    /** 数值文字的最小缩放：放不下时缩到这里为止（再小就看不清了）。 */
    private static final float VALUE_MIN_SCALE = 0.4F;

    /** 数值左缘留白：数值右对齐到锚点，向左最多延伸到面板左缘往里这么多。 */
    private static final int VALUE_LEFT_MARGIN = 12;

    private final Blitter unavailableSlot;
    private final Blitter componentSlot;
    private final Blitter storageBar;
    private final Blitter inputBar;
    private final Blitter storageBarOverlay;
    private final Blitter inputBarOverlay;
    private final int textColor;

    /** 两条进度条数值的右对齐锚点（取自样式文档的 widget position）。 */
    private final int storageValueX;
    private final int storageValueY;
    private final int inputValueX;
    private final int inputValueY;

    public EnergyModuleTerminalScreen(EnergyModuleTerminalMenu menu, Inventory playerInventory, Component title,
            ScreenStyle style) {
        super(menu, playerInventory, title, style);

        this.unavailableSlot = style.getImage("unavailableSlot");
        this.componentSlot = style.getImage("componentSlot");
        this.storageBar = style.getImage("storageBar");
        this.inputBar = style.getImage("inputBar");
        this.storageBarOverlay = style.getImage("storageBarOverlay");
        this.inputBarOverlay = style.getImage("inputBarOverlay");
        this.textColor = style.getColor(PaletteColor.DEFAULT_TEXT_COLOR).toARGB();

        var bounds = new Rect2i(0, 0, imageWidth, imageHeight);
        var storageAnchor = style.getWidget("storageValue").resolve(bounds);
        this.storageValueX = storageAnchor.getX();
        this.storageValueY = storageAnchor.getY();
        var inputAnchor = style.getWidget("inputValue").resolve(bounds);
        this.inputValueX = inputAnchor.getX();
        this.inputValueY = inputAnchor.getY();

        // AE 标准右侧升级槽：槽位坐标由 UpgradesPanel 每帧按 widgets.upgrades 的位置摆（样式文档来自
        // common/common.json 的 right:2, top:0，正好贴在 176 宽面板右侧）。
        this.widgets.add("upgrades",
                new UpgradesPanel(menu.getSlots(SlotSemantics.UPGRADE), this::getCompatibleUpgrades));

        addToolbarButtons();
    }

    /**
     * 左侧工具栏：指南（基类在构造期加的）→ 显示方式。
     *
     * <p>新面板高度固定，不再提供「终端样式」档位按钮——旧版靠它决定显示几条 18px 模块带。</p>
     */
    private void addToolbarButtons() {
        this.addToLeftToolbar(new DisplayModeButton(NumberDisplayMode::cycle));
    }

    /**
     * 升级栏悬停提示：AE2 标准的「兼容升级」标题 + 逐张卡的动态可用数量。
     *
     * <p>AE2 的 {@code Upgrades.getTooltipLinesForMachine} 读的是宿主登记时的静态上限，这里不能直接用——
     * 终端真正的可用张数随结构内升级容量模块数与已装卡数实时变化（{@code upgradeModules} / {@code upgradeUsed}）。
     * 每种卡的可安装上限 = 结构总容量 − 已装其他种类 = 剩余空位 + 本种已装张数。</p>
     */
    private List<Component> getCompatibleUpgrades() {
        var lines = new ArrayList<Component>();
        lines.add(GuiText.CompatibleUpgrades.text());
        var menu = getMenu();
        int total = Math.max(0, menu.upgradeModules);
        int used = Math.min(Math.max(0, menu.upgradeUsed), total);
        int free = Math.max(0, total - used);

        addCompatibleUpgradeLine(lines, UpgradeCards.Kind.ENERGY.ordinal(),
                BuiltInRegistries.ITEM.get(UpgradeCards.AE2_ENERGY_CARD), free);
        addCompatibleUpgradeLine(lines, UpgradeCards.Kind.GREATER_ENERGY.ordinal(),
                BuiltInRegistries.ITEM.get(UpgradeCards.MEGA_GREATER_ENERGY_CARD), free);
        addCompatibleUpgradeLine(lines, UpgradeCards.Kind.SUPER_CAPACITY.ordinal(),
                AEModularCellsRegistries.SUPER_CAPACITY_CARD.get(), free);
        addCompatibleUpgradeLine(lines, UpgradeCards.Kind.ADVANCED_SUPER_CAPACITY.ordinal(),
                AEModularCellsRegistries.ADVANCED_SUPER_CAPACITY_CARD.get(), free);
        return lines;
    }

    /**
     * 某类卡的「兼容升级」行：上限 = 剩余空位 + 本类已装张数，即这类卡在当前结构里最多能有几张。
     */
    private void addCompatibleUpgradeLine(List<Component> lines, int kindIndex, Item card, int freeSlots) {
        if (card == null || card == Items.AIR) {
            return;
        }
        int installed = installedCount(kindIndex);
        var name = new ItemStack(card).getHoverName();
        lines.add(GuiText.CompatibleUpgrade.text(name, freeSlots + installed).withStyle(ChatFormatting.GRAY));
    }

    /** 第 {@code kindIndex} 格（与卡种枚举序同序）当前的堆叠数；槽里报告的栈数量就是真实张数。 */
    private int installedCount(int kindIndex) {
        var slots = getMenu().getSlots(SlotSemantics.UPGRADE);
        if (kindIndex < 0 || kindIndex >= slots.size()) {
            return 0;
        }
        return Math.max(0, slots.get(kindIndex).getItem().getCount());
    }

    /**
     * 面板 = 样式文档背景 + 两条进度条；升级栏的底板由 {@link UpgradesPanel} 在控件背景层自己画。
     */
    @Override
    public void drawBG(GuiGraphics guiGraphics, int offsetX, int offsetY, int mouseX, int mouseY,
            float partialTicks) {
        super.drawBG(guiGraphics, offsetX, offsetY, mouseX, mouseY, partialTicks);

        drawBar(guiGraphics, offsetX, offsetY, this.storageBar, this.storageBarOverlay,
                getMenu().currentEnergy, getMenu().totalCapacity);
        drawBar(guiGraphics, offsetX, offsetY, this.inputBar, this.inputBarOverlay,
                getMenu().currentInputRate, getMenu().totalInputRate);
    }

    /**
     * 一条进度条：先贴轨道，再把覆盖层的内部填充按比例裁左端、贴到轨道内区。
     *
     * <p>比例算不出来时（上限非正）当空条处理：宁可看到空条，也不能让这里抛异常——那一帧之后玩家看到的
     * 是整个屏幕塔掉。</p>
     */
    private void drawBar(GuiGraphics guiGraphics, int offsetX, int offsetY, Blitter track,
            Blitter overlay, long current, long max) {
        int x = offsetX + track.getSrcX();
        int y = offsetY + track.getSrcY();
        track.copy().dest(x, y).blit(guiGraphics);

        if (max <= 0L) {
            return;
        }
        double ratio = Mth.clamp((double) current / (double) max, 0.0D, 1.0D);
        int fillWidth = (int) Math.round(overlay.getSrcWidth() * ratio);
        fillWidth = Mth.clamp(fillWidth, 0, overlay.getSrcWidth());
        if (fillWidth <= 0) {
            return;
        }
        // 覆盖层素材只取轨道 1px 白框里面的纯色条（148×6），落点同样内缩 1px，避免把白框裁出半截。
        overlay.copy()
                .src(overlay.getSrcX(), overlay.getSrcY(), fillWidth, overlay.getSrcHeight())
                .dest(x + 1, y + 1)
                .blit(guiGraphics);
    }

    /**
     * 升级槽的可用/不可用覆盖层。
     *
     * <p>覆盖层必须画在 {@link UpgradesPanel} 画完槽背景之后、槽物品之前——所以挂在 {@code renderSlot}
     * 开头，而不是 {@link #drawBG}（那里会被控件背景盖住）。结构里没有升级容量模块时所有槽都不可用，画叉；
     * 否则画升级卡槽标识。</p>
     */
    @Override
    public void renderSlot(GuiGraphics guiGraphics, Slot slot) {
        if (getMenu().getSlotSemantic(slot) == SlotSemantics.UPGRADE) {
            Blitter overlay = getMenu().upgradeModules > 0 ? this.componentSlot : this.unavailableSlot;
            overlay.copy().dest(slot.x, slot.y).blit(guiGraphics);
        }
        super.renderSlot(guiGraphics, slot);
    }

    /** 前景：两条进度条数值（固定标题/标签由样式文档的 text 段自动画；升级槽数量由原版直接画）。 */
    @Override
    public void drawFG(GuiGraphics guiGraphics, int offsetX, int offsetY, int mouseX, int mouseY) {
        drawBarValues(guiGraphics);
    }

    /**
     * 两条进度条的数值：{@code 当前 / 上限}，右对齐到样式文档给的锚点。
     *
     * <p>数值标签（「储能：」「输入速率：」）与面板标题、物品栏标题都是静态文字，由 AE2 按样式文档 text 段
     * 自动绘制；这里只补每帧变化的数值。</p>
     */
    private void drawBarValues(GuiGraphics guiGraphics) {
        var menu = getMenu();
        drawValue(guiGraphics,
                barValue("gui.ae2modularcells.storage.value", menu.currentEnergy, menu.totalCapacity),
                this.storageValueX, this.storageValueY);
        drawValue(guiGraphics,
                barValue("gui.ae2modularcells.input.value", menu.currentInputRate, menu.totalInputRate),
                this.inputValueX, this.inputValueY);
    }

    /**
     * 一行数值：右对齐到 {@code anchorX}；放不下就整体缩小到左侧留白以内（不换行、不裁切）。
     */
    private void drawValue(GuiGraphics guiGraphics, Component text, int anchorX, int y) {
        String line = text.getString();
        int available = Math.max(1, anchorX - VALUE_LEFT_MARGIN);
        int width = font.width(line);
        float scale = width <= available ? 1.0F : Math.max(VALUE_MIN_SCALE, (float) available / width);
        int drawX = anchorX - Math.round(width * scale);
        if (scale >= 1.0F) {
            guiGraphics.drawString(font, text, drawX, y, this.textColor, false);
            return;
        }
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(drawX, y, 0F);
        guiGraphics.pose().scale(scale, scale, 1F);
        guiGraphics.drawString(font, text, 0, 0, this.textColor, false);
        guiGraphics.pose().popPose();
    }

    /**
     * 数值 + 单位。单位写在语言文件的模板里（储能是 {@code AE}、输入速率是 {@code AE/t}），不在代码里拼
     * 字符串——不同语言里单位的位置与写法可能不同。
     */
    private static Component barValue(String key, long current, long max) {
        var mode = NumberDisplayMode.current();
        return Component.translatable(key, mode.format(Math.max(0L, current)), mode.format(Math.max(0L, max)));
    }
}