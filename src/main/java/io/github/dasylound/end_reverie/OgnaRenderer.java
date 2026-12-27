package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.LightLayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 海龙欧格娜·古希法路莎渲染器：使用烘焙自桌面 bbmodel 的 4 倍体积模型 {@link OgnaModel}。
 */
@OnlyIn(Dist.CLIENT)
public class OgnaRenderer extends MobRenderer<OgnaEntity, OgnaRenderer.OgnaRenderState, OgnaModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/ogna.png");

    public static class OgnaRenderState extends LivingEntityRenderState {
        /** 当前攻击方式 0=待机 1=俯首撕咬 2=抬尾拍下 3=毒水炮 4=巨浪 */
        public int attackState;
        /** 动画计时（tick） */
        public float animTick;
    }

    public OgnaRenderer(EntityRendererProvider.Context context) {
        super(context, new OgnaModel(context.bakeLayer(OgnaModel.LAYER_LOCATION)), 8.0F);
    }

    @Override
    public OgnaRenderState createRenderState() {
        return new OgnaRenderState();
    }

    @Override
    public void extractRenderState(OgnaEntity entity, OgnaRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.attackState = entity.getAttackState();
        state.animTick = entity.getAnimTick(partialTick);
    }

    @Override
    public Identifier getTextureLocation(OgnaRenderState state) {
        return TEXTURE;
    }

    /**
     * 海龙模型是 4 倍体积（高数十格、前后伸展），碰撞箱只有 6×6×6。
     * 玩家贴近头颈时，6×6 碰撞箱可能整个落在视锥外，原版剔除会把整条龙判定为不可见。
     * 近距离直接放行渲染，远距离仍交由父类按下面的大模型包围盒剔除。
     */
    @Override
    public boolean shouldRender(OgnaEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        double dx = entity.getX() - camX;
        double dy = entity.getY() - camY;
        double dz = entity.getZ() - camZ;
        if (dx * dx + dy * dy + dz * dz < 96.0D * 96.0D) return true;
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    /** 视锥剔除使用覆盖整条巨龙模型的包围盒，而不是 6×6 碰撞箱 */
    @Override
    protected AABB getBoundingBoxForCulling(OgnaEntity entity) {
        return new AABB(
            entity.getX() - 48.0D, entity.getY() - 48.0D, entity.getZ() - 48.0D,
            entity.getX() + 48.0D, entity.getY() + 56.0D, entity.getZ() + 48.0D);
    }

    /**
     * 海龙模型高约 43 格，但碰撞箱只有 6×6，默认光照探针落在脚底附近的深水里，
     * 于是整条龙（包括露出水面的头颈）都按深水光照渲染成黑影。
     * 改为取探针、头部高度与海面三处的最高天光，并给深海保底亮度，保留蓝色鳞片观感。
     */
    @Override
    protected int getSkyLightLevel(OgnaEntity entity, BlockPos pos) {
        Level level = entity.level();
        int maxY = level.getMinY() + level.getHeight() - 1;
        int headY = Mth.clamp(pos.getY() + 34, level.getMinY(), maxY);
        int seaY = Mth.clamp(level.getSeaLevel(), level.getMinY(), maxY);
        int light = Math.max(level.getBrightness(LightLayer.SKY, pos),
            level.getBrightness(LightLayer.SKY, pos.atY(headY)));
        light = Math.max(light, level.getBrightness(LightLayer.SKY, pos.atY(seaY)));
        return Math.max(light, 10);
    }
}
