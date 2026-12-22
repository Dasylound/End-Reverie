package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 石像鬼渲染器：使用独立模型 {@link GargoyleModel}（Blockbench 导出 29 cube）。
 * 白天石化时切到去色灰石版贴图 {@code gargoyle_stone.png}，入夜恢复蓝灰主体 {@code gargoyle.png}。
 * 模型已按 Blockbench Java Entity 规则转换为 Minecraft 坐标系（+Y 向下），
 * 足底对齐实体原点 y=0，无需像幻翼那样额外抬高。
 */
@OnlyIn(Dist.CLIENT)
public class GargoyleRenderer extends MobRenderer<GargoyleEntity, GargoyleRenderer.GargoyleRenderState, GargoyleModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/gargoyle.png");
    private static final Identifier STONE_TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/gargoyle_stone.png");

    public static class GargoyleRenderState extends LivingEntityRenderState {
        public boolean petrified;
        /** 入夜螺旋升空阶段：加快并加大翅膀扑扇 */
        public boolean ascending;
        /** 翅膀扑扇相位（参考幻翼：实体 ID 唯一偏移 + tickCount + partialTick） */
        public float flapPhase;
        /** 白天挖掘裂痕阶段：0=无，1..10 对应原版 destroy_stage_0..9 */
        public int crackStage;
    }

    public GargoyleRenderer(EntityRendererProvider.Context context) {
        super(context, new GargoyleModel(context.bakeLayer(GargoyleModel.LAYER_LOCATION)), 0.75F);
        this.addLayer(new GargoyleCrackLayer(this));
    }

    @Override
    public GargoyleRenderState createRenderState() {
        return new GargoyleRenderState();
    }

    @Override
    public void extractRenderState(GargoyleEntity entity, GargoyleRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.petrified = entity.isPetrified();
        state.ascending = entity.isAscending();
        state.flapPhase = entity.getId() * 3 + entity.tickCount + partialTick;
        state.crackStage = entity.getCrackStage();
    }

    @Override
    public Identifier getTextureLocation(GargoyleRenderState state) {
        return state.petrified ? STONE_TEXTURE : TEXTURE;
    }
}
