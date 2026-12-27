package io.github.lounode.ae2modularcells.client.render;

/*
 * 本文件里的收边算法（边框宽度、八个角、横/竖贴图的选法、相邻方向让位的缩进）改编自 Applied Energistics 2 的
 * appeng.client.render.crafting.CraftingCubeBakedModel（LGPL-3.0，同一许可证），以便“按合成单元的规则收边”
 * 不是一句口头描述。方块侧的数据流（ModelData 现算 + requestModelDataUpdate）同样照它的做法。
 * 上游改动时，这里要跟着看。
 */

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;

import appeng.client.render.cablebus.CubeBuilder;

import io.github.lounode.ae2modularcells.AE2ModularCells;
import io.github.lounode.ae2modularcells.api.ModularCellsApi;
import io.github.lounode.ae2modularcells.common.EnergyCellTier;
import io.github.lounode.ae2modularcells.common.block.EnergyCellModuleBlock;
import io.github.lounode.ae2modularcells.common.block.entity.EnergyCellModuleModelData;

/**
 * 连接状态渲染：照 AE2 合成单元（crafting cube）那套规则画边框与内面。
 *
 * <p>规则只有两条，都只看「六个方向上有没有模块」（不分等级：与结构判定同口径）：</p>
 * <ul>
 * <li>有连接的方向：内面一直铺到方块边界，那一侧的边框省掉；</li>
 * <li>没有连接的方向：内面往里收 3px，空出来的 3px 用边框贴图补；两条边框相遇的角再用角贴图补。</li>
 * </ul>
 *
 * <p>成型与否不改方块模型（成型不替换模型）：这个类只按连接位画，所以一块孤零零的模块四周是完整边框，
 * 拼起来之后内缝自然消失——与合成单元拼成 CPU 时的观感一致。</p>
 *
 * <p>注册方式没走「自定义模型加载器」：NeoForge 给内建模型开的口子是 {@code ModelBakery} 的 mixin（AE2 自己
 * 就是那么做的），本模组不引 mixin，改用公开的 {@link ModelEvent.ModifyBakingResult}——模型照常由 blockstate
 * 与 JSON 烘出来，烘完之后把对应那几条换成这里这份。JSON 里的贴图声明因此仍然有效：这份替换万一没装上，方块
 * 只是退回一个普通立方体，不会变成紫黑格。</p>
 */
public final class ConnectedModuleBakedModel implements IDynamicBakedModel {

    private static final Logger LOG = LoggerFactory.getLogger(ConnectedModuleBakedModel.class);

    private static final ChunkRenderTypeSet RENDER_TYPES = ChunkRenderTypeSet.of(RenderType.CUTOUT);

    /** 边框宽度：内面往里收的量，与 AE2 合成单元同值。 */
    static final float RING = 3.0F;

    /** 方块外沿尺寸（单位与模型坐标系一致：16 = 一整格）。 */
    static final float OUTER = 16.0F;

    /**
     * 内面在没有连接的方向上收进约 3px，把那一圈让给边框贴图。
     *
     * <p>取 2.99 / 13.01 而不是 3 / 13，与上游一致：这 0.01 的尾巴是避让共面（内面边缘正好压在条纹内边）用的。
     * 取值照抄 {@code CraftingCubeBakedModel#getQuads}，不要“四舍五入”成整数。</p>
     */
    static final float INNER_MIN = 2.99F;

    /** 内面在无连接方向上的外沿，见 {@link #INNER_MIN}。 */
    static final float INNER_MAX = 13.01F;

    private final TextureAtlasSprite face;
    private final TextureAtlasSprite ringCorner;
    private final TextureAtlasSprite ringHor;
    private final TextureAtlasSprite ringVer;

    /**
     * 发光层贴图：三档各自的 {@code <tier>_energy_cell_light}。
     *
     * <p>发光层与基础面共用同一套几何，差别只在于它不吃世界光照（见 {@code getQuads} 里的
     * {@code setEmissiveMaterial}）——这是 AE2 控制器那种泛光的做法，不是自写 RenderType。</p>
     */
    private final TextureAtlasSprite light;

    /**
     * 发光层的底板贴图（三档共用 {@code energy_cell_light_base}）。
     *
     * <p>它是 16×16 <b>全不透明</b>的，所以不能盖在面板上（会把面板糊掉）；它用的是「空电那一格」：
     * 发光网格在 0 档时整片透明、什么都不画，底板正好补上这个位置的暗态外观。</p>
     */
    private final TextureAtlasSprite lightBase;

    /**
     * 未成型外观：四周没有同类模块时，这一块还没拼进结构。
     *
     * <p>是「模块化空白能量单元」那张 {@code unit}。它只用在空白单元方块自己的模型上；
     * 模块未成型时铺的是各档自己的面板贴图（{@code face}），成型后才换成「统一基础层 + 档位覆盖层」那一套。</p>
     */
    private final TextureAtlasSprite unit;

    private ConnectedModuleBakedModel(TextureAtlasSprite face, TextureAtlasSprite ringCorner,
            TextureAtlasSprite ringHor, TextureAtlasSprite ringVer, TextureAtlasSprite light,
            TextureAtlasSprite lightBase, TextureAtlasSprite unit) {
        this.face = face;
        this.ringCorner = ringCorner;
        this.ringHor = ringHor;
        this.ringVer = ringVer;
        this.light = light;
        this.lightBase = lightBase;
        this.unit = unit;
    }

    /**
     * 把三档模块方块的模型换成这一份。
     *
     * <p>匹配口径是这一段的坑：烘焙表（{@code ModifyBakingResult}）的键是
     * <b>{@code <方块 id>#<状态串>}</b>——取自 {@code BlockModelShaper.stateToModelLocation}，不是模型文件名
     * （{@code block/<名>}）。按模型文件名找会一个都匹配不上，而且不会有任何报错，表现为“方块就是普通立方体”。</p>
     *
     * <p>同一张表里还有物品模型 {@code <方块 id>#inventory}——它与方块模型<b>共用 id</b>，只靠变体区分。
     * 不过滤掉它的话，物品会拿到这份模型，而这份模型不出无朝向的面（{@code side == null} 返回空），物品会变透明。</p>
     *
     * <p>替换是按 id 全量匹配：{@code fill=0..4} × {@code formed=false/true} 共十个状态变体都会被换成这一份
     * ——这是刻意的，这份模型自身无状态
     * （每次 {@code getQuads} 现建 builder，档位从方块状态现读）。计数会把三档模块与两个监控器的状态变体
     * 一起算进去，所以资源重载日志里的数字随方块数变化，不要拿它当固定值对。</p>
     */
    public static void install(ModelEvent.ModifyBakingResult event) {
        Map<ResourceLocation, net.minecraft.client.resources.model.BakedModel> byBlockId = new HashMap<>();
        // 遍历全局清单而不是等级表：第三方可以给自己的方块取别名，而匹配键是方块 id（见上面那段注释）。
        // getId() 在这里安全——模型烘焙是运行期，注册表早已就绪。
        for (var set : ModularCellsApi.allModuleBlockSets()) {
            var tier = set.tier();
            byBlockId.put(
                    set.id(),
                    new ConnectedModuleBakedModel(
                            // 贴图名必须是**文件路径**（`block/<名>`），不是模型 JSON 里的槽名：
                            // 面板与边框的实际文件名不带 `_module` 后缀，写错会在资源重载时报「没进方块图集」并在游戏里
                            // 显示紫黑格——三档各错四个（face + 三个 ring），正是实测看到的紫黑面板与边框。
                            //
                            // 等级那两张按**方块自己的命名空间**取：第三方（Java 注册或 KubeJS 脚本）把贴图放在自己的
                            // 命名空间下，这里硬编码本模组会逼所有人往 ae2modularcells 里塞图、不同整合包互相覆盖。
                            // 缺了会回退到基础档（tierSprite），所以第三方可以先把档位跑通再补外观。
                            // 另五张是共享件（边框与通用块），只存在于本模组，所以走单参重载、且不回退。
                            tierSprite(event, set.id().getNamespace(), tier.id() + "_energy_cell"),
                            sprite(event, "ring_corner"),
                            sprite(event, "ring_side_hor"),
                            sprite(event, "ring_side_ver"),
                            tierSprite(event, set.id().getNamespace(), tier.id() + "_energy_cell_light"),
                            sprite(event, "energy_cell_light_base"),
                            sprite(event, "unit")));
        }

        // 两个监控器：正面面板 + 三层光板，五个侧面按连接收边（与模块同一套 ring 贴图）。
        // 侧面底色由用户指定：未成型 unit、成型 unit_base；正面两张也是用户指定的，别按上游口径自调。
        var monitorModel = new MonitorBakedModel(
                sprite(event, "unit_base"),
                sprite(event, "unit"),
                sprite(event, "monitor"),
                sprite(event, "monitor_base"),
                sprite(event, "ring_corner"),
                sprite(event, "ring_side_hor"),
                sprite(event, "ring_side_ver"),
                sprite(event, "monitor_light_dark"),
                sprite(event, "monitor_light_medium"),
                sprite(event, "monitor_light_bright"));
        byBlockId.put(ResourceLocation.fromNamespaceAndPath(AE2ModularCells.MOD_ID, "energy_monitor"), monitorModel);
        byBlockId.put(ResourceLocation.fromNamespaceAndPath(AE2ModularCells.MOD_ID, "flow_monitor"), monitorModel);

        // 升级容量模块：未成型铺独占底图，成型后按连接收边并在共用底板上叠独占发光覆盖层。
        byBlockId.put(
                ResourceLocation.fromNamespaceAndPath(AE2ModularCells.MOD_ID, "upgrade_capacity_module"),
                new UpgradeCapacityModuleBakedModel(
                        sprite(event, "upgrade_capacity_module"),
                        sprite(event, "energy_cell_light_base"),
                        sprite(event, "upgrade_capacity_module_light"),
                        sprite(event, "ring_corner"),
                        sprite(event, "ring_side_hor"),
                        sprite(event, "ring_side_ver")));

        int[] replaced = { 0 };
        event.getModels().replaceAll((location, model) -> {
            if (ModelResourceLocation.INVENTORY_VARIANT.equals(location.variant())) {
                return model;
            }
            var replacement = byBlockId.get(location.id());
            if (replacement == null) {
                return model;
            }
            replaced[0]++;
            return replacement;
        });

        if (replaced[0] == 0) {
            // 这条日志是故意的：匹配不上时没有任何报错，只顾“方块看起来正常”，排查会从渲染一路查到方块实体。
            LOG.warn("没找到任何模块方块的烘焙模型（预期 {} 个）——连接边框不会生效", byBlockId.size());
        } else {
            // 故意用 INFO：这一条是「连接渲染到底接上了没有」的唯一直接证据（资源重载只有几次，不至于刷屏）。
            LOG.info("连接边框模型已替换 {} 个方块状态变体", replaced[0]);
        }
    }

    /**
     * 发光强度：按储能档位取，0 档（空）不发光 → 4 档（满）满亮。
     *
     * <p>没有状态时（理论上不会发生：{@code side == null} 早就返回了）按 0 档处理，宁可少画一层也不报错。</p>
     */
    private static float fillIntensity(@Nullable BlockState state) {
        if (state == null) {
            return 0.0F;
        }
        return state.getOptionalValue(EnergyCellModuleBlock.FILL).orElse(0) / 4.0F;
    }

    /** 共享贴图（边框与通用块）一律用本模组的命名空间；缺失时只告警、不回退（那五张是本模组自己的东西）。 */
    private static TextureAtlasSprite sprite(ModelEvent.ModifyBakingResult event, String textureName) {
        return sprite(event, AE2ModularCells.MOD_ID, textureName);
    }

    /**
     * 取图集里的贴图，顺手确认它真的进了图集。
     *
     * <p>手写几何的边框贴图不被任何 {@code elements} 引用，靠 {@code models/block/*.json} 的 {@code textures} 段
     * 声明入图集；漏声明不会报错，只会拿到 missingno（紫黑格），那比编译错误难查得多。</p>
     */
    private static TextureAtlasSprite sprite(ModelEvent.ModifyBakingResult event, String namespace, String textureName) {
        var texture = ResourceLocation.fromNamespaceAndPath(namespace, "block/" + textureName);
        var sprite = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, texture));
        if (!texture.equals(sprite.contents().name())) {
            LOG.warn("贴图 {} 没进方块图集（拿到的是 {}）——检查 models/block/*.json 的 textures 段有没有声明它",
                    texture, sprite.contents().name());
        }
        return sprite;
    }

    /**
     * 等级自己的两张贴图：缺失时回退到内置基础档。
     *
     * <p>只对这两张回退，不挂在共用那个重载上：那五张共享件是本模组自己的东西，缺了就是本模组出了错，
     * 拿面板图当边框只会把问题掩盖过去。</p>
     *
     * <p>告警保留——回退只是不让画面变成紫黑格，不代表那两张图不用准备。</p>
     */
    private static TextureAtlasSprite tierSprite(ModelEvent.ModifyBakingResult event, String namespace,
            String textureName) {
        var texture = ResourceLocation.fromNamespaceAndPath(namespace, "block/" + textureName);
        var sprite = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, texture));
        if (texture.equals(sprite.contents().name())) {
            return sprite;
        }
        var fallback = textureName.endsWith("_light") ? "basic_energy_cell_light" : "basic_energy_cell";
        LOG.warn("贴图 {} 没进方块图集（拿到的是 {}）——回退到内置基础档的 {}；要自己的外观就把两张图放进 {} 的 textures/block/ 下",
                texture, sprite.contents().name(), fallback, namespace);
        // 直接取，不再过 sprite()：否则回退失败时会再打一条告警，指向的还是同一个命名空间。
        return event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS,
                ResourceLocation.fromNamespaceAndPath(AE2ModularCells.MOD_ID, "block/" + fallback)));
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
            ModelData extraData, @Nullable RenderType renderType) {
        // 没有朝向的面（物品栏、破坏粒子）不由这里出：物品用的是另一份普通立方体模型。
        if (side == null) {
            return List.of();
        }

        var connections = getConnections(extraData);
        var quads = new ArrayList<BakedQuad>(8);
        var builder = new CubeBuilder(quads);
        // 每次只为当前这一面出几何：六个面各调一次，在这里算别的面是白花的。
        builder.setDrawFaces(EnumSet.of(side));

        // 未成型：读**方块状态**里的 formed（照 AE2 合成单元：crafting_unit.json 的 formed=false/true 指向两套模型）。
        // 以前这个判定读模型数据，而模型数据在客户端按位置缓存、靠自定义包推—— 漏一环就出现「结构成型了、
        // 方块还是未成型纹理」。方块状态不会有这个问题。
        if (state == null || !state.getOptionalValue(EnergyCellModuleBlock.FORMED).orElse(false)) {
            // 未成型：用**自己那一张**面板贴图铺满六面——各档长得不一样，摆放时一眼能分清是哪一档储能元件。
            // unit（模块化空白能量单元那张）是空白单元方块自己的外观，不是模块未成型时的样子。
            builder.setTexture(this.face);
            builder.addCube(0, 0, 0, OUTER, OUTER, OUTER);
            return quads;
        }

        addCornerCaps(builder, connections, side, this.ringCorner);
        addRingStrips(builder, connections, side, this.ringHor, this.ringVer);

        // 内面：没有连接的方向收进 3px，有连接的方向铺到边界（铺到正 16，与上游同值：
        // 两块的内面本来就会在接缝处共面，上游也没有为此向外多铺）；当前这一轴本来就占满整个面。
        float x1 = connections.contains(Direction.WEST) ? 0 : INNER_MIN;
        float x2 = connections.contains(Direction.EAST) ? OUTER : INNER_MAX;
        float y1 = connections.contains(Direction.DOWN) ? 0 : INNER_MIN;
        float y2 = connections.contains(Direction.UP) ? OUTER : INNER_MAX;
        float z1 = connections.contains(Direction.NORTH) ? 0 : INNER_MIN;
        float z2 = connections.contains(Direction.SOUTH) ? OUTER : INNER_MAX;

        switch (side) {
            case DOWN, UP -> {
                y1 = 0;
                y2 = OUTER;
            }
            case NORTH, SOUTH -> {
                z1 = 0;
                z2 = OUTER;
            }
            case WEST, EAST -> {
                x1 = 0;
                x2 = OUTER;
            }
        }

        // 成型后的层序（美术口径）：统一基础层 → 档位覆盖层。
        // 面板 {tier}_energy_cell 不再画在方块上（只给物品与破块粒子用，见 getParticleIcon）：
        // 成型后的基础层是三档共用的 energy_cell_light_base——这就是「成型后所有模块长得一样，
        // 靠覆盖层区分原来是哪种模块」那套口径。
        builder.setTexture(this.lightBase);
        builder.addCube(x1, y1, z1, x2, y2, z2);

        // ② 档位覆盖层：每档一张 {tier}_energy_cell_light，用来区分「这一块原本是哪种模块」。
        // 恒定亮度（用户口径）：不再按整段储能调制——这一层表达的是「本块是哪一档模块」，与存了多少电无关。
        // 自发光，所以黑天也亮。
        builder.setTexture(this.light);
        builder.setEmissiveMaterial(true);
        builder.addCube(x1, y1, z1, x2, y2, z2);
        // 这个 builder 是复用的：自发光标记要归位，否则后面画的普通面也会满地发光。
        builder.setEmissiveMaterial(false);

        return quads;
    }

    /** 角贴图只用在「三条面都没有连接」的角上。 */
    static void addCornerCaps(CubeBuilder builder, EnumSet<Direction> connections, Direction side,
            TextureAtlasSprite ringCorner) {
        builder.setTexture(ringCorner);
        for (var y : new Direction[] { Direction.UP, Direction.DOWN }) {
            for (var x : new Direction[] { Direction.EAST, Direction.WEST }) {
                for (var z : new Direction[] { Direction.NORTH, Direction.SOUTH }) {
                    // 一个角由「上/下、东/西、南/北」各取一条面确定，八种组合正好八个角；
                    // 正在画的这一面必须是这个角的三条面之一，否则这个角不在当前面上。
                    if (side != y && side != x && side != z) {
                        continue;
                    }
                    if (connections.contains(y) || connections.contains(x) || connections.contains(z)) {
                        continue;
                    }
                    float x1 = x == Direction.WEST ? 0 : OUTER - RING;
                    float y1 = y == Direction.DOWN ? 0 : OUTER - RING;
                    float z1 = z == Direction.NORTH ? 0 : OUTER - RING;
                    builder.addCube(x1, y1, z1, x1 + RING, y1 + RING, z1 + RING);
                }
            }
        }
    }

    /**
     * 四条边框条纹：没有连接的方向才补，且在与「相邻方向也没连接」的那一端缩进 3px，把角让给角贴图。
     *
     * <p>条纹贴图分工：面内横向的条用 {@code *_ring_hor}，纵向的用 {@code *_ring_ver}——与 AE2 合成单元同一
     * 套取值口径，贴图可以照那套资源的结构画。</p>
     */
    static void addRingStrips(CubeBuilder builder, EnumSet<Direction> connections, Direction side,
            TextureAtlasSprite ringHor, TextureAtlasSprite ringVer) {
        for (var direction : Direction.values()) {
            if (direction == side || direction == side.getOpposite()) {
                continue;
            }
            builder.setTexture(isVerticalStrip(side, direction) ? ringVer : ringHor);

            // 有连接的那一侧，内面已经铺到边界，不需要再补条纹。
            if (connections.contains(direction)) {
                continue;
            }

            float x1 = 0;
            float y1 = 0;
            float z1 = 0;
            float x2 = OUTER;
            float y2 = OUTER;
            float z2 = OUTER;
            switch (direction) {
                case DOWN -> {
                    y1 = 0;
                    y2 = RING;
                }
                case UP -> {
                    y1 = OUTER - RING;
                    y2 = OUTER;
                }
                case WEST -> {
                    x1 = 0;
                    x2 = RING;
                }
                case EAST -> {
                    x1 = OUTER - RING;
                    x2 = OUTER;
                }
                case NORTH -> {
                    z1 = 0;
                    z2 = RING;
                }
                case SOUTH -> {
                    z1 = OUTER - RING;
                    z2 = OUTER;
                }
            }

            // 与条纹垂直的那条轴上，如果对面也没连接，说明那里要画角贴图，条纹让出 3px。
            var perpendicular = rotateAround(direction, side);
            for (var neighbour : new Direction[] { perpendicular, perpendicular.getOpposite() }) {
                if (connections.contains(neighbour)) {
                    continue;
                }
                switch (neighbour) {
                    case DOWN -> y1 = RING;
                    case UP -> y2 = OUTER - RING;
                    case NORTH -> z1 = RING;
                    case SOUTH -> z2 = OUTER - RING;
                    case WEST -> x1 = RING;
                    case EAST -> x2 = OUTER - RING;
                }
            }

            builder.addCube(x1, y1, z1, x2, y2, z2);
        }
    }

    /** 在 {@code side} 这个面上，条纹沿哪个方向延伸——决定取横贴图还是竖贴图。与 AE2 合成单元同判据。 */
    private static boolean isVerticalStrip(Direction side, Direction direction) {        if (side.getAxis() != Direction.Axis.Y
                && (direction == Direction.NORTH || direction == Direction.EAST || direction == Direction.WEST
                        || direction == Direction.SOUTH)) {
            return true;
        }
        return side.getAxis() == Direction.Axis.Y
                && (direction == Direction.EAST || direction == Direction.WEST);
    }

    /** 把 {@code a} 绕 {@code side} 转 90°：得到同在该面上、与 {@code a} 垂直的那条方向。 */
    private static Direction rotateAround(Direction a, Direction side) {
        int x = side.getStepY() * a.getStepZ() - side.getStepZ() * a.getStepY();
        int y = side.getStepZ() * a.getStepX() - side.getStepX() * a.getStepZ();
        int z = side.getStepX() * a.getStepY() - side.getStepY() * a.getStepX();
        for (var candidate : Direction.values()) {
            if (candidate.getStepX() == x && candidate.getStepY() == y && candidate.getStepZ() == z) {
                return candidate;
            }
        }
        // 理论上到不了这里：side × a 一定是六向之一，且与 a 垂直。
        return a;
    }

    static EnumSet<Direction> getConnections(ModelData modelData) {
        if (modelData.has(EnergyCellModuleModelData.CONNECTIONS)) {
            var connections = modelData.get(EnergyCellModuleModelData.CONNECTIONS);
            if (connections != null) {
                return connections;
            }
        }
        return EnumSet.noneOf(Direction.class);
    }

    // 光照口径是此前有意与上游不同，现已对齐上游的地方：上游合成单元是 AO=false / usesBlockLight=false（它的边框是一圈薄框，
    // 按自己那套发光处理），本模组画的是一整块带内面的立方体，所以按普通方块走 true / true。
    // 实机若发现边框与内面明暗不一致，再按上游改（已记在 docs/TODO.md）。

    @Override
    public boolean useAmbientOcclusion() {
        return false;
    }

    @Override
    public boolean isGui3d() {
        return false;
    }

    @Override
    public boolean usesBlockLight() {
        return false;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        // 照 AE2 CraftingCubeBakedModel：粒子用边框贴图，不是面板。
        return this.ringCorner;
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        // 边框贴图带透明像素，必须走 CUTOUT，否则透明处会画成黑块。
        return RENDER_TYPES;
    }
}
