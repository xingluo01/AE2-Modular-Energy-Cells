package io.github.lounode.ae2modularcells.client.render;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;

import appeng.client.render.cablebus.CubeBuilder;

import io.github.lounode.ae2modularcells.common.block.UpgradeCapacityModuleBlock;

/**
 * 升级容量模块的方块模型：未接入结构时铺独占的底图，成型后与储能模块/监控器同规格连接收边，
 * 并在统一底板 {@code energy_cell_light_base} 上叠一张独占的橙色发光覆盖层。
 *
 * <p>连接位与储能模块、监控器共用 {@link io.github.lounode.ae2modularcells.common.block.entity.EnergyCellModuleModelData}，
 * 由方块实体从六邻的结构件实时推导（{@link io.github.lounode.ae2modularcells.common.block.entity.UpgradeCapacityModuleBlockEntity#getModelData()}）；
 * 成型与否读方块状态 {@link UpgradeCapacityModuleBlock#FORMED}。未成型时不补边框，避免孤立方块看起来零碎。</p>
 */
public final class UpgradeCapacityModuleBakedModel implements IDynamicBakedModel {

    private static final ChunkRenderTypeSet RENDER_TYPES = ChunkRenderTypeSet.of(RenderType.CUTOUT);

    /** 未成型（未接入网络结构）时的六面底图，也是破坏粒子图标。 */
    private final TextureAtlasSprite face;

    /** 成型后的共用底板，与三档储能模块的成型底层一致。 */
    private final TextureAtlasSprite lightBase;

    /** 成型后的橙色发光覆盖层。 */
    private final TextureAtlasSprite light;

    private final TextureAtlasSprite ringCorner;
    private final TextureAtlasSprite ringHor;
    private final TextureAtlasSprite ringVer;

    public UpgradeCapacityModuleBakedModel(TextureAtlasSprite face, TextureAtlasSprite lightBase,
            TextureAtlasSprite light, TextureAtlasSprite ringCorner, TextureAtlasSprite ringHor,
            TextureAtlasSprite ringVer) {
        this.face = face;
        this.lightBase = lightBase;
        this.light = light;
        this.ringCorner = ringCorner;
        this.ringHor = ringHor;
        this.ringVer = ringVer;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
            ModelData extraData, @Nullable RenderType renderType) {
        // 物品、破坏粒子不由这里出：物品用的是另一份普通立方体模型（见 blockstates 的 #inventory 排除）。
        if (side == null) {
            return List.of();
        }

        var quads = new ArrayList<BakedQuad>(8);
        var builder = new CubeBuilder(quads);
        builder.setDrawFaces(EnumSet.of(side));

        // 成型与否读方块状态：与储能模块、监控器同一口径，避免模型数据缓存漏同步导致外观不切换。
        if (state == null || !state.getOptionalValue(UpgradeCapacityModuleBlock.FORMED).orElse(false)) {
            builder.setTexture(this.face);
            builder.addCube(0, 0, 0, ConnectedModuleBakedModel.OUTER, ConnectedModuleBakedModel.OUTER,
                    ConnectedModuleBakedModel.OUTER);
            return quads;
        }

        var connections = ConnectedModuleBakedModel.getConnections(extraData);
        ConnectedModuleBakedModel.addCornerCaps(builder, connections, side, this.ringCorner);
        ConnectedModuleBakedModel.addRingStrips(builder, connections, side, this.ringHor, this.ringVer);

        float[] bounds = innerBounds(connections, side);

        // 与储能模块成型态同序：统一底板 → 独占发光覆盖层（自发光恒定亮度，表达模块身份而非储电量）。
        builder.setTexture(this.lightBase);
        builder.addCube(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);

        builder.setTexture(this.light);
        builder.setEmissiveMaterial(true);
        builder.addCube(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
        builder.setEmissiveMaterial(false);

        return quads;
    }

    /** 面在「有连接铺满、无连接收进 3px」口径下的内面坐标，与监控器/储能模块同构。 */
    private static float[] innerBounds(EnumSet<Direction> connections, Direction side) {
        float x1 = connections.contains(Direction.WEST) ? 0 : ConnectedModuleBakedModel.INNER_MIN;
        float x2 = connections.contains(Direction.EAST) ? ConnectedModuleBakedModel.OUTER
                : ConnectedModuleBakedModel.INNER_MAX;
        float y1 = connections.contains(Direction.DOWN) ? 0 : ConnectedModuleBakedModel.INNER_MIN;
        float y2 = connections.contains(Direction.UP) ? ConnectedModuleBakedModel.OUTER
                : ConnectedModuleBakedModel.INNER_MAX;
        float z1 = connections.contains(Direction.NORTH) ? 0 : ConnectedModuleBakedModel.INNER_MIN;
        float z2 = connections.contains(Direction.SOUTH) ? ConnectedModuleBakedModel.OUTER
                : ConnectedModuleBakedModel.INNER_MAX;

        switch (side) {
            case DOWN, UP -> {
                y1 = 0;
                y2 = ConnectedModuleBakedModel.OUTER;
            }
            case NORTH, SOUTH -> {
                z1 = 0;
                z2 = ConnectedModuleBakedModel.OUTER;
            }
            case WEST, EAST -> {
                x1 = 0;
                x2 = ConnectedModuleBakedModel.OUTER;
            }
        }
        return new float[] { x1, y1, z1, x2, y2, z2 };
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return RENDER_TYPES;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return this.face;
    }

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
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}