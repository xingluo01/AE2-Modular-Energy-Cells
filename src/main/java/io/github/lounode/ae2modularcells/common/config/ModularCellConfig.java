package io.github.lounode.ae2modularcells.common.config;

import net.mezzdev.config.api.Configs;
import net.mezzdev.config.api.schema.IConfigSchema;
import net.mezzdev.config.api.value.IConfigValue;

import io.github.lounode.ae2modularcells.AE2ModularCells;
import io.github.lounode.ae2modularcells.api.ModularCellsApi;
import io.github.lounode.ae2modularcells.common.ModularCellConstants;
import io.github.lounode.ae2modularcells.common.ModularCellTiers;

/**
 * 模组配置：只保留公式里还开放的那一个系数——输入比例 {@code f_in}。
 *
 * <p>旧的「存储组件清单（componentGains）」与容量 / 速率数量加成已随组件槽体系一起移除：容量现在由升级卡
 * 给出（{@link io.github.lounode.ae2modularcells.common.UpgradeCards} 里的常数，与旧组件常量一样不进配置），
 * 速率只按每块自己的基础速率求和；输入侧不再有逐块上限，只按总速率乘输入比例。</p>
 *
 * <p>配置由 MezzConfig 托管，schema 取<b>服务端归属</b>：值存在存档侧、由服务端下发给客户端，联机时两端
 * 用同一份数。配置项的显示名与说明走语言键
 * {@code ae2modularcells.config.cells.<分类>.<项名>}（见 {@code assets/ae2modularcells/lang/}）。</p>
 */
public final class ModularCellConfig {

    /** 配置 schema。建值顺序即界面上的顺序。 */
    public static final IConfigSchema SCHEMA;

    private static final IConfigValue<Double> INPUT_RATIO;

    static {
        var registration = Configs.forMod(AE2ModularCells.MOD_ID);
        var builder = registration.createServerSchemaBuilder("cells.ini", "ae2modularcells.config.cells");

        var coefficients = builder.addCategory("coefficients");
        INPUT_RATIO = coefficients
                .addDouble("inputRatio", ModularCellConstants.INPUT_RATIO, 0.0D, 1.0D)
                .build();

        SCHEMA = builder.build();
    }

    private ModularCellConfig() {
    }

    /**
     * 触发本类初始化（模组构造期调用一次，保证 schema 先于配置界面建好）。
     */
    public static void init() {
    }

    /** 输入比例 f_in。 */
    public static double inputRatio() {
        return INPUT_RATIO.get();
    }

    /**
     * 服务器启动：校验等级与方块套装注册表，触发一次读值。
     */
    public static void onServerStarted() {
        ModularCellTiers.validateRegistry();
        ModularCellsApi.validateAll();
        // 兜底读一次：配置读值失败只降级，不影响启动（与旧实现同一口径）。
        try {
            INPUT_RATIO.get();
        } catch (RuntimeException ignored) {
            // 配置尚未就绪时读值会抛；真正使用时会再次读取。
        }
    }
}