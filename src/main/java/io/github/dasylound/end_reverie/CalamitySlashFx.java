package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 灾厄之子护符斩击的客户端表现：
 * <ul>
 *   <li>斩击命中生物时，在生物身上播放一次性特效：横斩（左键，横扫）→ 环绕生物腰部的横扫弧光；
 *       纵斩（右键，贯穿）→ 迎面劈在生物身上的竖直气浪刃。</li>
 *   <li>被斩击击杀的生物，其死亡过程交给 {@link SlicedCorpseRenderer} 以「一分为二」的方式呈现，
 *       这里只保存每具尸体对应的斩击类型与动画起始时间。</li>
 * </ul>
 * 所有数据都由服务端在结算伤害后通过 {@link AccessoryNetwork} 的 FX 包广播，纯客户端显示。
 */
@OnlyIn(Dist.CLIENT)
public final class CalamitySlashFx {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 命中特效持续时间（tick）。 */
    public static final int HIT_DURATION = 10;
    /** 一分为二尸体动画持续时间（tick），与原版死亡动画 20 tick 对齐。 */
    public static final int CORPSE_DURATION = 20;

    private static final Identifier SWEEP_TEX = EndReverie.id("textures/entity/calamity_slash_sweep.png");
    private static final Identifier WAVE_TEX = EndReverie.id("textures/entity/calamity_slash_wave.png");
    private static final RenderType SWEEP_RT = RenderTypes.entityTranslucentEmissive(SWEEP_TEX);
    private static final RenderType WAVE_RT = RenderTypes.entityTranslucentEmissive(WAVE_TEX);
    private static final int FULL_LIGHT = 0xF000F0;

    /** 命中生物时播放的一次性特效。 */
    public static final class HitFx {
        final byte action;
        final int startTime;
        final float fwdX;
        final float fwdZ;
        final float rightX;
        final float rightZ;

        HitFx(byte action, int startTime, float fwdX, float fwdZ, float rightX, float rightZ) {
            this.action = action;
            this.startTime = startTime;
            this.fwdX = fwdX;
            this.fwdZ = fwdZ;
            this.rightX = rightX;
            this.rightZ = rightZ;
        }
    }

    /** 被斩击击杀、需要「一分为二」渲染的生物。 */
    public static final class Corpse {
        final byte action;
        final int startTime;
        final float rightX;
        final float rightZ;
        int debugFrames;

        Corpse(byte action, int startTime, float rightX, float rightZ) {
            this.action = action;
            this.startTime = startTime;
            this.rightX = rightX;
            this.rightZ = rightZ;
        }
    }

    private static final Map<Integer, HitFx> HITS = new HashMap<>();
    private static final Map<Integer, Corpse> CORPSES = new HashMap<>();

    private CalamitySlashFx() {}

    /** 收到服务端 FX 包：登记命中特效；若这一击击杀目标，则同时登记「一分为二」死亡。 */
    public static void onSlashFx(int entityId, byte action, boolean sliced,
                                 float fwdX, float fwdZ, float rightX, float rightZ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        int now = (int) mc.level.getGameTime();
        LOGGER.info("[CalamityFX] slashFx id={} action={} sliced={} fwd=({},{}) right=({},{})",
            entityId, action, sliced, fwdX, fwdZ, rightX, rightZ);
        HITS.put(entityId, new HitFx(action, now, fwdX, fwdZ, rightX, rightZ));
        if (sliced) {
            CORPSES.put(entityId, new Corpse(action, now, rightX, rightZ));
        }
    }

    public static Corpse corpse(int entityId) {
        return CORPSES.get(entityId);
    }

    /** 当前渲染帧的插值时刻（世界游戏刻 + 部分刻）。 */
    public static double nowTime() {
        return Minecraft.getInstance().level.getGameTime() + partialTick();
    }

    public static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public static double ageTicks(int startTime) {
        return nowTime() - startTime;
    }

    /** 客户端 tick：清理过期特效；离开世界时全部清空。 */
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            HITS.clear();
            CORPSES.clear();
            return;
        }
        if (mc.isPaused()) return;
        double now = mc.level.getGameTime();
        Iterator<Map.Entry<Integer, HitFx>> hitIt = HITS.entrySet().iterator();
        while (hitIt.hasNext()) {
            Map.Entry<Integer, HitFx> e = hitIt.next();
            if (now - e.getValue().startTime > HIT_DURATION + 4) {
                hitIt.remove();
            }
        }
        Iterator<Map.Entry<Integer, Corpse>> corpseIt = CORPSES.entrySet().iterator();
        while (corpseIt.hasNext()) {
            Map.Entry<Integer, Corpse> e = corpseIt.next();
            if (now - e.getValue().startTime > CORPSE_DURATION + 6) {
                corpseIt.remove();
            }
        }
    }

    /** RenderLivingEvent.Post：生物本体渲染完后，在生物身上补画命中特效。 */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void onRenderLivingPost(RenderLivingEvent.Post event) {
        Object stateObj = event.getState();
        if (!(stateObj instanceof LivingEntityRenderState state)) return;
        submitHitFx(state, event.getPoseStack(), event.getNodeCollector());
    }

    /**
     * 在实体局部坐标系（原点 = 生物脚底，坐标轴与世界轴同向）中绘制命中特效。
     * 调用时 poseStack 应处于「平移到生物位置（相对相机）」的层级，例如 RenderLivingEvent 的 poseStack。
     */
    public static void submitHitFx(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        int entityId = ((EntityRenderStateIdAccess) (Object) state).endReverie$getEntityId();
        HitFx fx = HITS.get(entityId);
        if (fx == null) return;
        double age = ageTicks(fx.startTime);
        if (age < 0.0D || age > HIT_DURATION) return;

        double u = clamp(age / HIT_DURATION, 0.0D, 1.0D);
        float intro = (float) clamp(age / 1.2D, 0.0D, 1.0D);
        float fade = (float) Math.pow(1.0D - u, 1.25D) * intro;
        float easeOut = (float) (1.0D - (1.0D - u) * (1.0D - u));
        float bodyScale = Math.max(0.05F, state.scale);
        float wb = Math.max(0.2F, state.boundingBoxWidth * bodyScale);
        float hb = Math.max(0.2F, state.boundingBoxHeight * bodyScale);

        if (fx.action == AccessoryNetwork.ACTION_HORIZONTAL) {
            // 横扫：绕生物腰部的水平弧光，从一侧扫到另一侧并向外扩散
            float cy = hb * 0.52F;
            float radius = (0.5F * wb + 0.26F) + 0.66F * easeOut;
            float halfThickness = (0.11F + 0.075F * wb) * (1.0F - 0.25F * (float) u);
            float sweepEase = (float) (1.0D - Math.pow(1.0D - Math.min(1.0D, age / 5.0D), 2.0D));
            float halfAngle = 2.15F * sweepEase;
            int color = ARGB.color(Math.max(0, (int) (255.0F * fade)), 255, 214, 214);

            float rx = fx.rightX;
            float rz = fx.rightZ;
            float fxx = fx.fwdX;
            float fzz = fx.fwdZ;
            collector.submitCustomGeometry(poseStack, SWEEP_RT, (pose, buf) -> {
                int segments = 22;
                for (int i = 0; i < segments; i++) {
                    float s0 = i / (float) segments;
                    float s1 = (i + 1) / (float) segments;
                    float th0 = (float) Math.pow(Math.sin(Math.PI * s0), 0.55D) * halfThickness;
                    float th1 = (float) Math.pow(Math.sin(Math.PI * s1), 0.55D) * halfThickness;
                    float a0 = -halfAngle + 2.0F * halfAngle * s0;
                    float a1 = -halfAngle + 2.0F * halfAngle * s1;
                    // 弧线经过生物正面（朝向玩家的一侧 = -fwd），向两侧展开
                    float sin0 = (float) Math.sin(a0);
                    float cos0 = (float) Math.cos(a0);
                    float sin1 = (float) Math.sin(a1);
                    float cos1 = (float) Math.cos(a1);
                    float x0 = (rx * sin0 - fxx * cos0) * radius;
                    float z0 = (rz * sin0 - fzz * cos0) * radius;
                    float x1 = (rx * sin1 - fxx * cos1) * radius;
                    float z1 = (rz * sin1 - fzz * cos1) * radius;

                    float ny = 1.0F;
                    // 内圈（下缘）与外圈（上缘）构成一条有厚度的弧带
                    emitQuadBothSides(buf, pose,
                        x0, cy - th0, z0, s0, 0.0F,
                        x1, cy - th1, z1, s1, 0.0F,
                        x1, cy + th1, z1, s1, 1.0F,
                        x0, cy + th0, z0, s0, 1.0F,
                        0.0F, ny, 0.0F, color);
                }
            });
        } else {
            // 贯穿纵斩：迎面劈在生物身上的竖直气浪刃（平面朝向斩击方向，从远侧向玩家可视）
            float halfW = (0.42F * wb + 0.52F) * (0.82F + 0.48F * easeOut);
            float halfH = (0.50F * hb + 0.34F) * (0.82F + 0.40F * easeOut);
            float cy = hb * 0.5F;
            int color = ARGB.color(Math.max(0, (int) (255.0F * fade)), 255, 232, 232);

            float rx = fx.rightX;
            float rz = fx.rightZ;
            float nx = fx.fwdX;
            float nz = fx.fwdZ;
            collector.submitCustomGeometry(poseStack, WAVE_RT, (pose, buf) -> {
                // 竖直刃面：由 right（横向）与竖直方向张成，沿 fwd 方向微移形成前后层次
                emitQuadBothSides(buf, pose,
                    -rx * halfW, cy - halfH, -rz * halfW, 0.0F, 1.0F,
                     rx * halfW, cy - halfH,  rz * halfW, 1.0F, 1.0F,
                     rx * halfW, cy + halfH,  rz * halfW, 1.0F, 0.0F,
                    -rx * halfW, cy + halfH, -rz * halfW, 0.0F, 0.0F,
                    nx, 0.0F, nz, color);
                // 稍小、偏向生物前方的第二层气浪，增强纵深
                float k = 0.72F;
                float ox = nx * 0.06F;
                float oz = nz * 0.06F;
                int color2 = ARGB.color(Math.max(0, (int) (255.0F * fade * 0.55F)), 255, 236, 236);
                emitQuadBothSides(buf, pose,
                    ox - rx * halfW * k, cy - halfH * k, oz - rz * halfW * k, 0.0F, 1.0F,
                    ox + rx * halfW * k, cy - halfH * k, oz + rz * halfW * k, 1.0F, 1.0F,
                    ox + rx * halfW * k, cy + halfH * k, oz + rz * halfW * k, 1.0F, 0.0F,
                    ox - rx * halfW * k, cy + halfH * k, oz - rz * halfW * k, 0.0F, 0.0F,
                    nx, 0.0F, nz, color2);
            });
        }
    }

    /** 在实体局部坐标系中发一个四边形（正反两面各发一次，避免被背面剔除）。 */
    private static void emitQuadBothSides(VertexConsumer buf, PoseStack.Pose pose,
                                          float ax, float ay, float az, float au, float av,
                                          float bx, float by, float bz, float bu, float bv,
                                          float cx, float cy, float cz, float cu, float cv,
                                          float dx, float dy, float dz, float du, float dv,
                                          float nx, float ny, float nz, int color) {
        localVertex(buf, pose, ax, ay, az, au, av, nx, ny, nz, color);
        localVertex(buf, pose, bx, by, bz, bu, bv, nx, ny, nz, color);
        localVertex(buf, pose, cx, cy, cz, cu, cv, nx, ny, nz, color);
        localVertex(buf, pose, dx, dy, dz, du, dv, nx, ny, nz, color);

        localVertex(buf, pose, dx, dy, dz, du, dv, -nx, -ny, -nz, color);
        localVertex(buf, pose, cx, cy, cz, cu, cv, -nx, -ny, -nz, color);
        localVertex(buf, pose, bx, by, bz, bu, bv, -nx, -ny, -nz, color);
        localVertex(buf, pose, ax, ay, az, au, av, -nx, -ny, -nz, color);
    }

    private static void localVertex(VertexConsumer buf, PoseStack.Pose pose,
                                    float x, float y, float z, float u, float v,
                                    float nx, float ny, float nz, int color) {
        buf.addVertex(pose, x, y, z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(FULL_LIGHT)
            .setNormal(pose, nx, ny, nz);
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
