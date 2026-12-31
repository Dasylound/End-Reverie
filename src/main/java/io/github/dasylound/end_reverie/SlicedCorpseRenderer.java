package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.dasylound.end_reverie.accessor.LivingEntityRendererAccessor;
import io.github.dasylound.end_reverie.accessor.ModelPartAccessor;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 被灾厄之子护符斩击击杀的生物的「一分为二」死亡渲染。
 *
 * <p>服务端在击杀该生物的 FX 包中带上 sliced=true，这里在 {@code LivingEntityRenderer.submit} 入口拦截原版渲染，
 * 自己遍历生物模型的每个方块、用剖切平面把每个面多边形裁成两半（几何级精确裁剪，不需要自定义着色器），
 * 再分两次提交：一半保留剖切面一侧、另一半保留另一侧。两半是互补的精确半体（不是两具完整的身体），
 * 断口处补上实心截面（暗红色），并各自做「倒下」的动画，最后一起淡出：
 * <ul>
 *   <li>横斩（左键，横扫）→ 水平剖切面：上、下两半；上半被掀起后向一侧翻倒、落地，下半原地微微塌下；</li>
 *   <li>纵斩（右键，贯穿）→ 竖直剖切面（法线为斩击时的玩家右方向）：左、右两半，各自绕底部外沿向外倒下。</li>
 * </ul>
 * 尸体动画时长与原版死亡动画（20 tick）对齐，实体被移除后动画也随之结束。
 */
@OnlyIn(Dist.CLIENT)
public final class SlicedCorpseRenderer {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 断口颜色（暗红）。 */
    private static final int CAP_R = 0xC2;
    private static final int CAP_G = 0x33;
    private static final int CAP_B = 0x3C;

    /** 断口截面用的纯白贴图与渲染类型（延迟初始化，避免触发主类静态注册）。 */
    private static final class Cap {
        static final Identifier TEX = Identifier.fromNamespaceAndPath("end_reverie", "textures/entity/calamity_cut_cap.png");
        static final RenderType RT = RenderTypes.entityTranslucent(TEX);
    }

    private SlicedCorpseRenderer() {}

    /**
     * 若该生物处于「被斩击杀」状态则接管渲染并返回 true（调用方取消原版渲染）；否则返回 false。
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean trySubmit(LivingEntityRenderer renderer, LivingEntityRenderState state,
                                    PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        CalamitySlashFx.Corpse corpse = CalamitySlashFx.corpse(
            ((EntityRenderStateIdAccess) (Object) state).endReverie$getEntityId());
        if (corpse == null) return false;

        // 命中特效照常叠加在尸体上
        CalamitySlashFx.submitHitFx(state, poseStack, collector);
        if (state.isInvisible) return true;

        int debugId = ((EntityRenderStateIdAccess) (Object) state).endReverie$getEntityId();
        double age = Math.max(0.0D, CalamitySlashFx.ageTicks(corpse.startTime));
        float bodyScale = Math.max(0.05F, state.scale);
        float wb = Math.max(0.2F, state.boundingBoxWidth * bodyScale);
        float hb = Math.max(0.2F, state.boundingBoxHeight * bodyScale);

        // 横斩（左键）→ 上下两半（水平剖切面）；纵斩（右键）→ 左右两半（竖直剖切面）
        boolean horizontalCut = corpse.action == AccessoryNetwork.ACTION_HORIZONTAL;
        float nx;
        float ny;
        float nz;
        if (horizontalCut) {
            nx = 0.0F;
            ny = 1.0F;
            nz = 0.0F;
        } else {
            float len = (float) Math.sqrt(corpse.rightX * corpse.rightX + corpse.rightZ * corpse.rightZ);
            if (len < 1.0E-4F) {
                nx = 1.0F;
                ny = 0.0F;
                nz = 0.0F;
            } else {
                nx = corpse.rightX / len;
                ny = 0.0F;
                nz = corpse.rightZ / len;
            }
        }
        // 斩击时的玩家右方向（水平单位向量），横斩时作为「翻倒方向」
        float rx = nx;
        float rz = nz;
        if (horizontalCut) {
            rx = corpse.rightX;
            rz = corpse.rightZ;
            float len = (float) Math.sqrt(rx * rx + rz * rz);
            if (len < 1.0E-4F) {
                rx = 1.0F;
                rz = 0.0F;
            } else {
                rx /= len;
                rz /= len;
            }
        }

        // 剖切平面：横斩过腰胯（略低于包围盒中心，避免把整条腿切走），纵斩过身体中轴
        float cutH = horizontalCut ? hb * 0.46F : hb * 0.5F;
        float px = (float) (state.x - camera.pos.x);
        float py = (float) (state.y + cutH - camera.pos.y);
        float pz = (float) (state.z - camera.pos.z);

        // 淡出：最后 8 tick 线性透明
        float fade = (float) Math.max(0.0D, Math.min(1.0D, (CalamitySlashFx.CORPSE_DURATION + 1.0D - age) / 8.0D));
        int color = ARGB.color((int) (255.0F * fade), 255, 244, 244);
        int capColor = ARGB.color((int) (255.0F * fade), CAP_R, CAP_G, CAP_B);
        int light = state.lightCoords;
        int overlay = OverlayTexture.NO_OVERLAY;

        RenderType bodyRt = RenderTypes.entityTranslucent(renderer.getTextureLocation(state));
        EntityModel<?> model = (EntityModel<?>) renderer.getModel();
        ((EntityModel) model).setupAnim(state);
        if (corpse.debugFrames < 3) {
            LOGGER.info("[CalamityCorpse] id={} frame={} age={} action={} type={} renderer={} model={} pos=({},{},{}) cam=({},{},{}) scale={} bbox={}x{} cutH={} cut=({},{},{}) n=({},{},{}) right=({},{})",
                debugId, corpse.debugFrames, age, corpse.action, state.entityType, renderer.getClass().getName(), model.getClass().getName(),
                state.x, state.y, state.z, camera.pos.x, camera.pos.y, camera.pos.z,
                state.scale, state.boundingBoxWidth, state.boundingBoxHeight, cutH,
                px, py, pz, nx, ny, nz, corpse.rightX, corpse.rightZ);
            corpse.debugFrames++;
        }

        for (int half = 0; half < 2; half++) {
            final int side = half == 0 ? 1 : -1;

            poseStack.pushPose();
            if (horizontalCut) {
                if (side > 0) {
                    // 上半：先被掀起一点，再向玩家右侧翻倒、落到地面
                    float t = clamp01((float) ((age - 1.0D) / 11.0D));
                    float ease = t * t;
                    float pop = age < 2.0D ? 0.12F * (float) Math.sin(Math.PI * age / 2.0D) : 0.0F;
                    float sideways = (0.62F * wb + 0.12F) * ease;
                    float drop = (cutH - 0.10F) * ease;
                    poseStack.translate(rx * sideways, pop - drop, rz * sideways);
                    // 绕「向上叉乘翻倒方向」的水平轴旋转：把身体的上方向转向 rightDir
                    float angle = 1.78F * ease;
                    rotateAbout(poseStack, rx * (0.45F * wb), cutH, rz * (0.45F * wb),
                        rz, 0.0F, -rx, angle);
                } else {
                    // 下半：原地略微塌下并向反方向轻倒
                    float t = clamp01((float) (age / 12.0D));
                    float ease = t * t;
                    poseStack.translate(0.0F, -0.06F * ease, 0.0F);
                    rotateAbout(poseStack, 0.0F, 0.04F, 0.0F, rz, 0.0F, -rx, -0.10F * ease);
                }
            } else {
                // 纵斩：左右两半沿切面法线向外滑开，同时绕竖直轴向外翻开（像翻开的书页），
                // 让暗红色的断口转向玩家；再绕各自底部外沿略向外倾倒。
                // 之前是「向外平躺」，躺下后每半的侧面正好是完整的熊形侧影，看起来像两只熊（分身）；
                // 现在保持立体地翻开，正面只露出半张脸 + 单侧两条腿，断口截面正对玩家，一眼就是被劈开的半只。
                float ox = nx * side;
                float oz = nz * side;
                float dur = side > 0 ? 7.0F : 8.0F;
                float t = clamp01((float) (age / dur));
                float ease = 1.0F - (1.0F - t) * (1.0F - t);
                float slide = (0.10F + 0.32F * wb) * ease;
                float yaw = 0.95F * side * ease;
                float tilt = 0.55F * ease;
                poseStack.translate(ox * slide, 0.0F, oz * slide);
                poseStack.mulPose(new Quaternionf().rotateAxis(yaw, 0.0F, 1.0F, 0.0F));
                rotateAbout(poseStack, ox * (0.5F * wb), 0.03F, oz * (0.5F * wb),
                    oz, 0.0F, -ox, tilt);
            }
            applyEntityPose(renderer, state, poseStack);

            // 本体（保留剖切面 side 一侧）
            collector.submitCustomGeometry(poseStack, bodyRt, (pose, buf) ->
                emitClippedModel(model, pose, buf, px, py, pz, nx, ny, nz, side, color, light, overlay, false));
            // 断口截面（实心封口，让每一半看起来是被切开的实体）；用满亮度照明，避免夜里被压成黑色看不出断面
            collector.submitCustomGeometry(poseStack, Cap.RT, (pose, buf) ->
                emitClippedModel(model, pose, buf, px, py, pz, nx, ny, nz, side, capColor, 0xF000F0, overlay, true));

            poseStack.popPose();
        }
        return true;
    }

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }

    /** 绕经过 (pivot) 、方向为 (ax, ay, az) 的轴旋转 angle 弧度（世界方向，轴需为单位向量）。 */
    private static void rotateAbout(PoseStack ps, float px, float py, float pz,
                                    float ax, float ay, float az, float angle) {
        if (Math.abs(angle) < 1.0E-5F) return;
        ps.translate(px, py, pz);
        ps.mulPose(new Quaternionf().rotateAxis(angle, ax, ay, az));
        ps.translate(-px, -py, -pz);
    }

    /** 复刻 LivingEntityRenderer.submit 里对模型的外层变换（不含死亡倒地旋转，避免尸体乱转）。 */
    @SuppressWarnings("rawtypes")
    private static void applyEntityPose(LivingEntityRenderer renderer, LivingEntityRenderState state, PoseStack poseStack) {
        float scale = state.scale;
        poseStack.scale(scale, scale, scale);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - state.bodyRot));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        ((LivingEntityRendererAccessor) (Object) renderer).endReverie$scale(state, poseStack);
        poseStack.translate(0.0F, -1.501F, 0.0F);
    }

    /**
     * 沿剖切平面把整个模型裁成两半并只提交保留 {@code side} 一侧的几何：
     * {@code side * ((p - P0) · N) >= 0} 的点保留。
     * {@code capPass=true} 时不提交本体面，只为每个方块提交位于剖切面上的断口截面。
     */
    private static void emitClippedModel(EntityModel<?> model, PoseStack.Pose basePose, VertexConsumer vc,
                                         float px, float py, float pz, float nx, float ny, float nz,
                                         int side, int color, int light, int overlay, boolean capPass) {
        PoseStack local = new PoseStack();
        local.last().set(basePose);
        emitPart(model.root(), local, vc, px, py, pz, nx, ny, nz, side, color, light, overlay, capPass);
    }

    private static void emitPart(ModelPart part, PoseStack ps, VertexConsumer vc,
                                 float px, float py, float pz, float nx, float ny, float nz,
                                 int side, int color, int light, int overlay, boolean capPass) {
        if (!part.visible) return;
        ModelPartAccessor accessor = (ModelPartAccessor) (Object) part;
        ps.pushPose();
        part.translateAndRotate(ps);
        if (!part.skipDraw) {
            for (ModelPart.Cube cube : accessor.endReverie$getCubes()) {
                emitCube(cube, ps.last(), vc, px, py, pz, nx, ny, nz, side, color, light, overlay, capPass);
            }
        }
        for (ModelPart child : accessor.endReverie$getChildren().values()) {
            emitPart(child, ps, vc, px, py, pz, nx, ny, nz, side, color, light, overlay, capPass);
        }
        ps.popPose();
    }

    private static void emitCube(ModelPart.Cube cube, PoseStack.Pose pose, VertexConsumer vc,
                                 float px, float py, float pz, float nx, float ny, float nz,
                                 int side, int color, int light, int overlay, boolean capPass) {
        if (cube == null || cube.polygons == null) return;
        Matrix4f matrix = pose.pose();
        Vector3f tmp = new Vector3f();
        Vector3f normalTmp = new Vector3f();
        // 仅断口通道需要：收集该方块各面与剖切面的交点（都在剖切面上）
        List<float[]> cutPoints = capPass ? new ArrayList<>() : null;

        for (ModelPart.Polygon poly : cube.polygons) {
            if (poly == null) continue;
            ModelPart.Vertex[] verts = poly.vertices();
            int n = verts.length;
            if (n < 3) continue;

            float[] xs = new float[n];
            float[] ys = new float[n];
            float[] zs = new float[n];
            float[] us = new float[n];
            float[] vs = new float[n];
            float[] ds = new float[n];
            for (int i = 0; i < n; i++) {
                ModelPart.Vertex v = verts[i];
                matrix.transformPosition(v.worldX(), v.worldY(), v.worldZ(), tmp);
                xs[i] = tmp.x();
                ys[i] = tmp.y();
                zs[i] = tmp.z();
                us[i] = v.u();
                vs[i] = v.v();
                ds[i] = side * ((xs[i] - px) * nx + (ys[i] - py) * ny + (zs[i] - pz) * nz);
            }

            if (capPass) {
                // 只记录与剖切面相交的棱上的交点
                for (int i = 0; i < n; i++) {
                    int j = (i + 1) % n;
                    boolean inI = ds[i] >= 0.0F;
                    boolean inJ = ds[j] >= 0.0F;
                    if (inI != inJ) {
                        float denom = ds[i] - ds[j];
                        float t = Math.abs(denom) < 1.0E-9F ? 0.0F : ds[i] / denom;
                        cutPoints.add(new float[]{
                            xs[i] + (xs[j] - xs[i]) * t,
                            ys[i] + (ys[j] - ys[i]) * t,
                            zs[i] + (zs[j] - zs[i]) * t
                        });
                    }
                }
                continue;
            }

            // Sutherland–Hodgman：保留 ds >= 0 的一侧
            float[] ox = new float[n + 1];
            float[] oy = new float[n + 1];
            float[] oz = new float[n + 1];
            float[] ou = new float[n + 1];
            float[] ov = new float[n + 1];
            int count = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                boolean inI = ds[i] >= 0.0F;
                boolean inJ = ds[j] >= 0.0F;
                if (inI) {
                    ox[count] = xs[i];
                    oy[count] = ys[i];
                    oz[count] = zs[i];
                    ou[count] = us[i];
                    ov[count] = vs[i];
                    count++;
                }
                if (inI != inJ) {
                    float denom = ds[i] - ds[j];
                    float t = Math.abs(denom) < 1.0E-9F ? 0.0F : ds[i] / denom;
                    ox[count] = xs[i] + (xs[j] - xs[i]) * t;
                    oy[count] = ys[i] + (ys[j] - ys[i]) * t;
                    oz[count] = zs[i] + (zs[j] - zs[i]) * t;
                    ou[count] = us[i] + (us[j] - us[i]) * t;
                    ov[count] = vs[i] + (vs[j] - vs[i]) * t;
                    count++;
                }
            }
            if (count < 3) continue;

            pose.transformNormal(poly.normal(), normalTmp);
            float tnx = normalTmp.x();
            float tny = normalTmp.y();
            float tnz = normalTmp.z();

            // 凸多边形扇形拆成四边形（顶点缓冲按 QUADS 提交，退化四边形不影响光栅化）
            int i = 1;
            while (i + 1 < count) {
                int a = 0;
                int b = i;
                int c = i + 1;
                int d = i + 2 < count ? i + 2 : c;
                putVertex(vc, ox[a], oy[a], oz[a], ou[a], ov[a], tnx, tny, tnz, color, light, overlay);
                putVertex(vc, ox[b], oy[b], oz[b], ou[b], ov[b], tnx, tny, tnz, color, light, overlay);
                putVertex(vc, ox[c], oy[c], oz[c], ou[c], ov[c], tnx, tny, tnz, color, light, overlay);
                putVertex(vc, ox[d], oy[d], oz[d], ou[d], ov[d], tnx, tny, tnz, color, light, overlay);
                i += 2;
            }
        }

        if (capPass) {
            emitCap(cutPoints, vc, px, py, pz, nx, ny, nz, side, color, light, overlay);
        }
    }

    /**
     * 用该方块在剖切面上的全部交点求凸包（模型方块都是凸的长方体，截面必为凸多边形），
     * 然后以扇形三角化提交断口截面；法线朝向被切开的一侧（{@code -side * N}），正反两面都发一次。
     */
    private static void emitCap(List<float[]> pts, VertexConsumer vc,
                                float px, float py, float pz, float nx, float ny, float nz,
                                int side, int color, int light, int overlay) {
        if (pts == null || pts.size() < 3) return;

        // 在剖切面内建立正交基 (u, v)，与原平面法线构成右手系
        float refX;
        float refY;
        float refZ;
        if (Math.abs(ny) < 0.9F) {
            refX = 0.0F; refY = 1.0F; refZ = 0.0F;
        } else {
            refX = 1.0F; refY = 0.0F; refZ = 0.0F;
        }
        float ux = ny * refZ - nz * refY;
        float uy = nz * refX - nx * refZ;
        float uz = nx * refY - ny * refX;
        float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (ul < 1.0E-6F) return;
        ux /= ul; uy /= ul; uz /= ul;
        float vx = ny * uz - nz * uy;
        float vy = nz * ux - nx * uz;
        float vz = nx * uy - ny * ux;

        // 投影到平面二维坐标并去重
        List<float[]> p2 = new ArrayList<>();
        for (float[] p : pts) {
            float dx = p[0] - px;
            float dy = p[1] - py;
            float dz = p[2] - pz;
            float a = dx * ux + dy * uy + dz * uz;
            float b = dx * vx + dy * vy + dz * vz;
            boolean dup = false;
            for (float[] q : p2) {
                if (Math.abs(q[0] - a) < 1.0E-3F && Math.abs(q[1] - b) < 1.0E-3F) {
                    dup = true;
                    break;
                }
            }
            if (!dup) p2.add(new float[]{a, b, p[0], p[1], p[2]});
        }
        int m = p2.size();
        if (m < 3) return;

        // Andrew 单调链求凸包（二维，按 u 再按 v 排序）
        p2.sort((p, q) -> p[0] != q[0] ? Float.compare(p[0], q[0]) : Float.compare(p[1], q[1]));
        List<float[]> hull = new ArrayList<>(m * 2);
        for (int pass = 0; pass < 2; pass++) {
            int start = hull.size();
            for (int idx = 0; idx < m; idx++) {
                float[] p = p2.get(pass == 0 ? idx : m - 1 - idx);
                while (hull.size() >= start + 2) {
                    float[] o = hull.get(hull.size() - 2);
                    float[] a = hull.get(hull.size() - 1);
                    float cross = (a[0] - o[0]) * (p[1] - o[1]) - (a[1] - o[1]) * (p[0] - o[0]);
                    if (cross > 1.0E-6F) break;
                    hull.remove(hull.size() - 1);
                }
                hull.add(p);
            }
            if (pass == 0) hull.remove(hull.size() - 1);
        }
        if (hull.size() > 1) hull.remove(hull.size() - 1);
        int h = hull.size();
        if (h < 3) return;

        float onx = -nx * side;
        float ony = -ny * side;
        float onz = -nz * side;
        for (int i = 1; i + 1 < h; i++) {
            float[] a = hull.get(0);
            float[] b = hull.get(i);
            float[] c = hull.get(i + 1);
            // 正面
            putVertex(vc, a[2], a[3], a[4], 0.5F, 0.5F, onx, ony, onz, color, light, overlay);
            putVertex(vc, b[2], b[3], b[4], 0.5F, 0.5F, onx, ony, onz, color, light, overlay);
            putVertex(vc, c[2], c[3], c[4], 0.5F, 0.5F, onx, ony, onz, color, light, overlay);
            putVertex(vc, c[2], c[3], c[4], 0.5F, 0.5F, onx, ony, onz, color, light, overlay);
            // 背面
            putVertex(vc, c[2], c[3], c[4], 0.5F, 0.5F, -onx, -ony, -onz, color, light, overlay);
            putVertex(vc, b[2], b[3], b[4], 0.5F, 0.5F, -onx, -ony, -onz, color, light, overlay);
            putVertex(vc, a[2], a[3], a[4], 0.5F, 0.5F, -onx, -ony, -onz, color, light, overlay);
            putVertex(vc, a[2], a[3], a[4], 0.5F, 0.5F, -onx, -ony, -onz, color, light, overlay);
        }
    }

    private static void putVertex(VertexConsumer vc, float x, float y, float z, float u, float v,
                                  float nx, float ny, float nz, int color, int light, int overlay) {
        vc.addVertex(x, y, z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(nx, ny, nz);
    }
}
