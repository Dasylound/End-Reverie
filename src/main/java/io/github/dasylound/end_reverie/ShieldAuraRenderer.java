package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 锁血无敌护盾特效（纯客户端）：以实体原点为中心画一个单位球，
 * 调用方用 {@code poseStack.scale(rx, ry, rz)} 拉成贴合体型的外壳；
 * 贴图流动 + 明暗呼吸，半透明自发光，正反两面都发（相机在球内也不会消失）。
 */
@OnlyIn(Dist.CLIENT)
public final class ShieldAuraRenderer {

    private static final Identifier TEXTURE = EndReverie.id("textures/entity/shield_aura.png");
    private static final RenderType RENDER_TYPE = RenderTypes.entityTranslucentEmissive(TEXTURE);
    private static final int RINGS = 14;
    private static final int SEGMENTS = 24;

    private ShieldAuraRenderer() {}

    public static void renderSphere(PoseStack poseStack, SubmitNodeCollector collector,
                                    float ageInTicks, int lightCoords, float baseAlpha) {
        float pulse = 0.72F + 0.28F * Mth.sin(ageInTicks * 0.22F);
        int alpha = Mth.clamp((int) (255.0F * baseAlpha * pulse), 0, 255);
        int color = ARGB.color(alpha, 255, 236, 170);
        float scroll = ageInTicks * 0.02F;
        collector.submitCustomGeometry(poseStack, RENDER_TYPE, (pose, buf) -> {
            for (int r = 0; r < RINGS; r++) {
                float v0 = r / (float) RINGS;
                float v1 = (r + 1) / (float) RINGS;
                float theta0 = (v0 - 0.5F) * (float) Math.PI;
                float theta1 = (v1 - 0.5F) * (float) Math.PI;
                float y0 = Mth.sin(theta0);
                float rad0 = Mth.cos(theta0);
                float y1 = Mth.sin(theta1);
                float rad1 = Mth.cos(theta1);
                for (int s = 0; s < SEGMENTS; s++) {
                    float u0 = s / (float) SEGMENTS;
                    float u1 = (s + 1) / (float) SEGMENTS;
                    float phi0 = u0 * (float) (Math.PI * 2.0D);
                    float phi1 = u1 * (float) (Math.PI * 2.0D);
                    float x00 = rad0 * Mth.cos(phi0);
                    float z00 = rad0 * Mth.sin(phi0);
                    float x01 = rad0 * Mth.cos(phi1);
                    float z01 = rad0 * Mth.sin(phi1);
                    float x10 = rad1 * Mth.cos(phi0);
                    float z10 = rad1 * Mth.sin(phi0);
                    float x11 = rad1 * Mth.cos(phi1);
                    float z11 = rad1 * Mth.sin(phi1);
                    float tu0 = u0 * 2.0F + scroll;
                    float tu1 = u1 * 2.0F + scroll;
                    float tv0 = v0 * 2.0F - scroll * 0.7F;
                    float tv1 = v1 * 2.0F - scroll * 0.7F;
                    emitQuad(buf, pose, color, lightCoords,
                        x00, y0, z00, tu0, tv0,
                        x01, y0, z01, tu1, tv0,
                        x11, y1, z11, tu1, tv1,
                        x10, y1, z10, tu0, tv1);
                    emitQuad(buf, pose, color, lightCoords,
                        x10, y1, z10, tu0, tv1,
                        x11, y1, z11, tu1, tv1,
                        x01, y0, z01, tu1, tv0,
                        x00, y0, z00, tu0, tv0);
                }
            }
        });
    }

    private static void emitQuad(VertexConsumer buf, PoseStack.Pose pose, int color, int light,
                                 float ax, float ay, float az, float au, float av,
                                 float bx, float by, float bz, float bu, float bv,
                                 float cx, float cy, float cz, float cu, float cv,
                                 float dx, float dy, float dz, float du, float dv) {
        vertex(buf, pose, ax, ay, az, au, av, color, light);
        vertex(buf, pose, bx, by, bz, bu, bv, color, light);
        vertex(buf, pose, cx, cy, cz, cu, cv, color, light);
        vertex(buf, pose, dx, dy, dz, du, dv, color, light);
    }

    private static void vertex(VertexConsumer buf, PoseStack.Pose pose,
                               float x, float y, float z, float u, float v, int color, int light) {
        buf.addVertex(pose, x, y, z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light)
            .setNormal(pose, x, y, z);
    }
}
