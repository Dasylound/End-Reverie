package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.dasylound.end_reverie.WeepingFrostModelData.Face;
import io.github.dasylound.end_reverie.WeepingFrostModelData.Part;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 「恸哭吧，霜天中的小世界。」手持渲染（纯客户端）：第一人称接管模型与动画，
 * 第二/第三人称在原版静态模型之上补画环绕冰晶。
 *
 * <p>武器模型即桌面 bbmodel：中央一个大冰蓝色方块（第 0 号部件），周围环绕 11 个小方块
 * （金边 / 蓝色冰晶碎片）。模型几何数据在 {@link WeepingFrostModelData}，由
 * {@code Temp/gen_weeping_frost_model.py} 自动生成；GUI / 掉落物 / 第三人称等静态展示走
 * 原版物品模型 {@code models/item/weeping_frost.json}，第一人称由本类接管（取消原版提交后
 * 自己绘制），这样才能逐个部件做动画：
 * <ul>
 *   <li><b>静止</b>：完全按模型原本的摆放绘制（与静态模型一致）；</li>
 *   <li><b>攻击（挥手 0.75 秒）</b>：中央冰蓝色方块绕自身中心平稳自转一圈，周围 11 个小方块
 *       作为整体刚体绕中央方块公转一圈并沿径向等距外推后收回，避免部件互相穿模；</li>
 *   <li><b>蓄力完成</b>：8 枚小冰晶在武器周围的内外两层立体轨道上环绕旋转，持续到本次冻结结束
 *       （与 {@link WeepingFrostVisualState} 的计时一致）。</li>
 * </ul>
 *
 * <p>长按蓄力时的冰蓝雾气粒子由 {@link WeepingFrostClient} 生成：本类每帧把武器挂点的位置
 * 换算成「相对眼睛在视线坐标系里的偏移」（右 / 上 / 前三个分量），供粒子精确定位到武器周围。
 */
public final class WeepingFrostHandRender {
    private static final float U = 1.0F / 16.0F;
    /** 顶点全亮：冰晶与武器在暗处也保持通透的发光感。 */
    private static final int FULL_LIGHT = 0xF000F0;

    /** 武器挂点：整个模型包围盒中心（模型单位 → 物品模型空间 0..1）。 */
    private static final float ANCHOR_X = (WeepingFrostModelData.MIN_X + WeepingFrostModelData.MAX_X) * 0.5F * U;
    private static final float ANCHOR_Y = (WeepingFrostModelData.MIN_Y + WeepingFrostModelData.MAX_Y) * 0.5F * U;
    private static final float ANCHOR_Z = (WeepingFrostModelData.MIN_Z + WeepingFrostModelData.MAX_Z) * 0.5F * U;

    // ---- 攻击动画参数 ----
    /** 中央方块自转圈数 / 小方块绕中央方块公转圈数（都取整数，动画结束时正好回到原位）。 */
    private static final float CORE_SPIN_TURNS = 1.0F;
    private static final float ORBIT_TURNS = 1.0F;
    /**
     * 公转过程中所有小方块沿各自径向向外推开的距离（模型单位，sin 曲线，结束收回）。
     * 用「统一绝对距离」而不是比例缩放：近处碎片也能被推出核心的扫掠半径，
     * 且刚体公转 + 等距外推不会让碎片彼此挤到一起，杜绝穿模。
     */
    private static final float ORBIT_PUSH = 2.4F;

    // ---- 模型贴图 ----
    private static final RenderType[] MODEL_TYPES = {
        RenderTypes.entityCutoutNoCull(EndReverie.id("textures/item/weeping_frost_0.png")),
        RenderTypes.entityCutoutNoCull(EndReverie.id("textures/item/weeping_frost_1.png")),
        RenderTypes.entityCutoutNoCull(EndReverie.id("textures/item/weeping_frost_2.png")),
        RenderTypes.entityCutoutNoCull(EndReverie.id("textures/item/weeping_frost_3.png")),
    };
    private static final RenderType CRYSTAL_TYPE = RenderTypes.entityTranslucentEmissive(
        EndReverie.id("textures/entity/weeping_frost_crystal.png"));

    /** 六个面：法线与明暗系数（顺序与 {@link WeepingFrostModelData.Face#dir} 一致：下上北南西东）。 */
    private static final float[][] FACE_NORMALS = {
        {0.0F, -1.0F, 0.0F}, {0.0F, 1.0F, 0.0F}, {0.0F, 0.0F, -1.0F},
        {0.0F, 0.0F, 1.0F}, {-1.0F, 0.0F, 0.0F}, {1.0F, 0.0F, 0.0F},
    };
    private static final float[] FACE_SHADE = {0.55F, 1.0F, 0.82F, 0.82F, 0.68F, 0.68F};
    /** 每个面四个顶点的位置选择（0=min 1=max），顶点顺序与原版 FaceInfo 一致（从外侧看逆时针）。 */
    private static final int[][][] FACE_CORNERS = {
        {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}}, // down
        {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}}, // up
        {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}}, // north
        {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}}, // south
        {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}}, // west
        {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}, // east
    };
    /** 每个面四个顶点的 UV 选择（0=min 1=max）：(minU,minV) (minU,maxV) (maxU,maxV) (maxU,minV)。 */
    private static final int[][] FACE_UV_SEL = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};

    // ---- 每次 renderItem 调用的上下文 ----
    private static boolean active;
    private static boolean leftHand;
    private static int playerId = -1;
    private static boolean submitted;

    // ---- 第二/第三人称实体手持渲染上下文（ItemInHandLayer）----
    private static int renderingEntityId = -1;
    private static ItemTransform entityTransform;

    // ---- 武器挂点（供雾气粒子定位）----
    private static volatile boolean anchorValid;
    private static volatile float anchorRight;
    private static volatile float anchorUp;
    private static volatile float anchorForward;

    private WeepingFrostHandRender() {
    }

    /** 由 {@code ItemInHandRenderer.renderItem} 注入调用：仅在本地玩家第一人称手持本武器时启用接管。 */
    public static void begin(ItemStack stack, ItemDisplayContext context, LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
            || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        active = stack.getItem() instanceof WeepingFrostItem && firstPerson
            && entity != null && entity == mc.player;
        leftHand = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        playerId = entity == null ? -1 : entity.getId();
        submitted = false;
    }

    /** 由 {@code ItemInHandRenderer.renderItem} 返回时注入调用。 */
    public static void end() {
        active = false;
        submitted = false;
    }

    /** 当前是否处于「本地玩家第一人称手持本武器」的渲染阶段（供图层注入判断是否接管）。 */
    public static boolean isWeepingFrostContext() {
        return active;
    }

    /**
     * 由 {@code ItemStackRenderState.LayerRenderState.submit} 的 HEAD 注入调用并取消原版提交：
     * 自己应用该物品在当前显示上下文下的 {@link ItemTransform}，然后绘制带部件动画的模型。
     */
    public static void submitFirstPerson(PoseStack poseStack, SubmitNodeCollector collector, ItemTransform transform) {
        if (!active || submitted) {
            return;
        }
        submitted = true;
        poseStack.pushPose();
        (transform == null ? ItemTransform.NO_TRANSFORM : transform).apply(leftHand, poseStack.last());
        // 此时 PoseStack 处于物品模型空间：模型占据 0..1 立方体。记录下来用于换算雾气挂点。
        captureAnchor(new Matrix4f(poseStack.last().pose()));

        long now = System.nanoTime();
        float attack = WeepingFrostClient.attackProgress(now);
        renderModel(poseStack, collector, attack);

        float crystalFade = WeepingFrostVisualState.chargedFade(playerId, now);
        if (crystalFade > 0.0F) {
            poseStack.pushPose();
            // 以中央冰蓝色方块的中心为圆心，小冰晶在武器周围环绕
            poseStack.translate(WeepingFrostModelData.CORE_X * U, WeepingFrostModelData.CORE_Y * U,
                WeepingFrostModelData.CORE_Z * U);
            renderChargedCrystals(poseStack, collector, playerId, now, crystalFade, 1.0F);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** 由 {@code ItemInHandLayer.submitArmWithItem} HEAD 注入调用。 */
    public static void beginEntityRendering(int entityId) {
        renderingEntityId = entityId;
        entityTransform = null;
    }

    /** 由 {@code LayerRenderState.submit} HEAD 注入调用，记录该物品在实体手持中的显示变换。 */
    public static void recordEntityTransform(ItemTransform transform) {
        if (renderingEntityId >= 0) {
            entityTransform = transform;
        }
    }

    public static boolean isEntityRendering() {
        return renderingEntityId >= 0;
    }

    /**
     * 由 {@code ItemInHandLayer.submitArmWithItem} RETURN 注入调用：第二/第三人称
     * （其他玩家看施法者、或自己按 F5 看自己）手持本武器时补画环绕冰晶。
     * 与 {@link #submitFirstPerson} 互斥：本地玩家第一人称走 ItemInHandRenderer，不经过实体手持图层。
     */
    public static void submitEntityCrystals(PoseStack poseStack, SubmitNodeCollector collector, ItemStack stack) {
        int entityId = renderingEntityId;
        if (!(stack.getItem() instanceof WeepingFrostItem) || entityId < 0) {
            return;
        }
        long now = System.nanoTime();
        float fade = WeepingFrostVisualState.chargedFade(entityId, now);
        if (fade <= 0.0F) {
            return;
        }
        poseStack.pushPose();
        (entityTransform == null ? ItemTransform.NO_TRANSFORM : entityTransform).apply(false, poseStack.last());
        poseStack.translate(WeepingFrostModelData.CORE_X * U, WeepingFrostModelData.CORE_Y * U,
            WeepingFrostModelData.CORE_Z * U);
        // 第三人称距离较远，把冰晶稍微放大，保证同样醒目
        renderChargedCrystals(poseStack, collector, entityId, now, fade, 1.35F);
        poseStack.popPose();
    }

    /** 由 {@code ItemInHandLayer.submitArmWithItem} RETURN 注入调用。 */
    public static void endEntityRendering() {
        renderingEntityId = -1;
        entityTransform = null;
    }

    // ==================== 雾气挂点 ====================

    /**
     * 每帧把武器挂点从视线空间换算成「相对眼睛、沿视线坐标系（右 / 上 / 前）的偏移」。
     * 这样粒子在 tick 里用玩家当前朝向重建位置时，移动中也基本贴着武器。
     */
    private static void captureAnchor(Matrix4f modelToView) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer == null) {
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vector3f view = modelToView.transformPosition(new Vector3f(ANCHOR_X, ANCHOR_Y, ANCHOR_Z));
        Quaternionf rot = camera.rotation();
        Vector3f rel = rot.transform(new Vector3f(view));
        Vector3f right = rot.transform(new Vector3f(1.0F, 0.0F, 0.0F));
        Vector3f up = rot.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        Vector3f fwd = rot.transform(new Vector3f(0.0F, 0.0F, -1.0F));
        anchorRight = rel.dot(right);
        anchorUp = rel.dot(up);
        anchorForward = rel.dot(fwd);
        anchorValid = true;
    }

    /**
     * 武器当前在世界里的挂点位置（第一人称手部渲染时记录，下一 tick 使用）；尚未渲染过时返回 {@code null}。
     */
    public static Vec3 mistAnchor(Player player) {
        float r = anchorRight;
        float u = anchorUp;
        float f = anchorForward;
        if (!anchorValid) {
            return null;
        }
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 look = player.getLookAngle();
        Vec3 right = new Vec3(-Mth.cos(yaw), 0.0D, -Mth.sin(yaw));
        Vec3 up = right.cross(look);
        if (up.lengthSqr() < 1.0E-4D) {
            up = new Vec3(0.0D, 1.0D, 0.0D);
        } else {
            up = up.normalize();
        }
        return player.getEyePosition(1.0F).add(right.scale(r)).add(up.scale(u)).add(look.scale(f));
    }

    // ==================== 模型绘制 ====================

    /**
     * 每帧算出每个部件的变换矩阵（模型单位 → 物品模型空间 0..1）：
     * {@code 动画 · 模型自带旋转 · 缩放到 0..1}。{@code attack < 0} 表示不在攻击动画中，全部取静态姿态。
     *
     * <p>防穿模要点：中央方块只绕竖直轴平稳自转（不前后摇摆，扫掠半径恒为 3√2≈4.24）；
     * 周围小方块整体做刚体公转 + 沿径向等距外推，彼此相对姿态不变、不各自翻滚，
     * 因此既不会插进中央方块，也不会互相挤穿，起止处外推量归零回到原始造型。
     */
    private static Matrix4f[] partMatrices(float attack) {
        boolean animating = attack >= 0.0F;
        float p = animating ? Math.max(0.0F, Math.min(1.0F, attack)) : 0.0F;
        float twoPi = (float) (Math.PI * 2.0);
        // smoothstep 缓入缓出：起止角速度为零，旋转更顺滑
        float ease = p * p * (3.0F - 2.0F * p);
        float orbit = ease * twoPi * ORBIT_TURNS;
        float push = animating ? ORBIT_PUSH * Mth.sin(p * (float) Math.PI) : 0.0F;
        float coreSpin = ease * twoPi * CORE_SPIN_TURNS;
        float coreX = WeepingFrostModelData.CORE_X;
        float coreY = WeepingFrostModelData.CORE_Y;
        float coreZ = WeepingFrostModelData.CORE_Z;

        Matrix4f[] mats = new Matrix4f[WeepingFrostModelData.PARTS.length];
        for (int i = 0; i < mats.length; i++) {
            Part part = WeepingFrostModelData.PARTS[i];
            Matrix4f m = new Matrix4f();
            if (animating) {
                if (i == WeepingFrostModelData.CORE_PART) {
                    // 中央冰蓝色方块：只绕竖直轴平稳自转，不摇摆，保证扫掠半径恒定
                    m.translate(coreX, coreY, coreZ);
                    m.rotateY(coreSpin);
                    m.translate(-coreX, -coreY, -coreZ);
                } else {
                    // 先沿原始径向等距外推，再让整个碎片群绕中央方块刚体公转
                    if (push > 0.0F) {
                        float dx = part.cx - coreX;
                        float dz = part.cz - coreZ;
                        float len = (float) Math.sqrt(dx * dx + dz * dz);
                        if (len > 1.0E-4F) {
                            float f = push / len;
                            m.translate(dx * f, 0.0F, dz * f);
                        }
                    }
                    m.translate(coreX, coreY, coreZ);
                    m.rotateY(orbit);
                    m.translate(-coreX, -coreY, -coreZ);
                }
            }
            // 模型自带的旋转（欧拉角 x/y/z 绕 origin，与原版 EulerXYZRotation 完全同构：
            // Matrix4f.rotationZYX(z, y, x)），在动画之后叠加
            if (part.hasRotation) {
                m.translate(part.orgX, part.orgY, part.orgZ);
                m.mul(new Matrix4f().rotationZYX(
                    part.rotZ * Mth.DEG_TO_RAD, part.rotY * Mth.DEG_TO_RAD, part.rotX * Mth.DEG_TO_RAD));
                m.translate(-part.orgX, -part.orgY, -part.orgZ);
            }
            m.scale(U, U, U);
            mats[i] = m;
        }
        return mats;
    }

    private static void renderModel(PoseStack ps, SubmitNodeCollector collector, float attack) {
        final Matrix4f[] mats = partMatrices(attack);
        for (int tex = 0; tex < WeepingFrostModelData.TEXTURE_COUNT; tex++) {
            final int texture = tex;
            collector.submitCustomGeometry(ps, MODEL_TYPES[texture], (pose, vc) -> {
                for (int i = 0; i < WeepingFrostModelData.PARTS.length; i++) {
                    Part part = WeepingFrostModelData.PARTS[i];
                    Matrix4f m = mats[i];
                    for (Face face : part.faces) {
                        if (face.tex == texture) {
                            emitFace(pose, vc, m, part, face);
                        }
                    }
                }
            });
        }
    }

    private static void emitFace(PoseStack.Pose pose, VertexConsumer vc, Matrix4f m, Part part, Face face) {
        int d = face.dir;
        int[][] corners = FACE_CORNERS[d];
        float shade = FACE_SHADE[d];
        Vector3f normal = m.transformDirection(new Vector3f(FACE_NORMALS[d][0], FACE_NORMALS[d][1], FACE_NORMALS[d][2]))
            .normalize();
        for (int v = 0; v < 4; v++) {
            int[] c = corners[v];
            float x = c[0] == 0 ? part.x0 : part.x1;
            float y = c[1] == 0 ? part.y0 : part.y1;
            float z = c[2] == 0 ? part.z0 : part.z1;
            Vector3f p = m.transformPosition(new Vector3f(x, y, z));
            int[] sel = FACE_UV_SEL[v];
            float u = (sel[0] == 0 ? face.u0 : face.u1) * U;
            float fv = (sel[1] == 0 ? face.v0 : face.v1) * U;
            vc.addVertex(pose, p.x, p.y, p.z)
                .setColor(shade, shade, shade, 1.0F)
                .setUv(u, fv)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_LIGHT)
                .setNormal(pose, normal.x, normal.y, normal.z);
        }
    }

    // ==================== 蓄力完成：环绕武器旋转的小冰晶 ====================

    private static void renderChargedCrystals(PoseStack ps, SubmitNodeCollector collector,
                                              int playerId, long now, float fade, float scale) {
        float t = WeepingFrostVisualState.chargedSeconds(playerId, now);
        int count = 8;
        for (int i = 0; i < count; i++) {
            boolean outer = (i & 1) == 0;
            // 轨道半径留出中央方块半对角（≈0.265）+ 冰晶半对角（≈0.11）+ 安全间隙，避免冰晶切入武器
            float radius = outer ? 0.56F : 0.46F;
            float speed = outer ? 1.9F : -2.55F;
            float ang = t * speed + i * ((float) Math.PI * 2.0F / count);
            float tiltX = 0.14F + 0.07F * (i % 3);
            float tiltZ = outer ? 0.22F : -0.20F;
            ps.pushPose();
            ps.mulPose(new Quaternionf().rotateX(tiltX).rotateZ(tiltZ));
            ps.translate(
                Mth.cos(ang) * radius,
                0.050F * Mth.sin(ang * 2.0F + i * 1.1F),
                Mth.sin(ang) * radius);
            ps.mulPose(new Quaternionf()
                .rotateY(t * 2.6F + i)
                .rotateX(t * 1.7F + i * 0.6F));
            float stretch = 0.92F + 0.10F * Mth.sin(t * 3.0F + i * 1.4F);
            ps.scale(scale, scale * stretch, scale);
            submitCrystal(ps, collector, fade);
            ps.popPose();
        }
    }

    /** 小冰晶：两根细长冰柱十字交叉，呈棱柱状晶体。 */
    private static void submitCrystal(PoseStack ps, SubmitNodeCollector collector, float alpha) {
        collector.submitCustomGeometry(ps, CRYSTAL_TYPE, (pose, vc) -> {
            PoseStack local = new PoseStack();
            local.last().set(pose);
            // 主晶体：细长竖向棱柱
            local.pushPose();
            local.scale(0.060F, 0.200F, 0.060F);
            drawBox(local, vc, 0.5F, alpha);
            local.popPose();
            // 交叉副晶体：绕 Y 旋转 45°、略短，形成冰晶的十字切面
            local.pushPose();
            local.mulPose(new Quaternionf().rotateY(0.7853982F).rotateZ(0.10F));
            local.scale(0.050F, 0.168F, 0.050F);
            drawBox(local, vc, 0.5F, alpha);
            local.popPose();
        });
    }

    /**
     * 以当前姿态绘制中心在原点、半边长 half 的立方体；
     * 每个面使用整幅 0..1 UV，面绕序为从外侧看的逆时针。
     */
    private static void drawBox(PoseStack ps, VertexConsumer vc, float half, float alpha) {
        PoseStack.Pose pose = ps.last();
        float a = Math.max(0.0F, Math.min(1.0F, alpha));
        float x0 = -half, x1 = half;
        float y0 = -half, y1 = half;
        float z0 = -half, z1 = half;

        // +Z 前
        quad(pose, vc, a,
            x0, y0, z1, 0.0F, 1.0F,
            x1, y0, z1, 1.0F, 1.0F,
            x1, y1, z1, 1.0F, 0.0F,
            x0, y1, z1, 0.0F, 0.0F,
            0.0F, 0.0F, 1.0F);
        // -Z 后
        quad(pose, vc, a,
            x1, y0, z0, 0.0F, 1.0F,
            x0, y0, z0, 1.0F, 1.0F,
            x0, y1, z0, 1.0F, 0.0F,
            x1, y1, z0, 0.0F, 0.0F,
            0.0F, 0.0F, -1.0F);
        // +X 右
        quad(pose, vc, a,
            x1, y0, z1, 0.0F, 1.0F,
            x1, y0, z0, 1.0F, 1.0F,
            x1, y1, z0, 1.0F, 0.0F,
            x1, y1, z1, 0.0F, 0.0F,
            1.0F, 0.0F, 0.0F);
        // -X 左
        quad(pose, vc, a,
            x0, y0, z0, 0.0F, 1.0F,
            x0, y0, z1, 1.0F, 1.0F,
            x0, y1, z1, 1.0F, 0.0F,
            x0, y1, z0, 0.0F, 0.0F,
            -1.0F, 0.0F, 0.0F);
        // +Y 顶
        quad(pose, vc, a,
            x0, y1, z1, 0.0F, 1.0F,
            x1, y1, z1, 1.0F, 1.0F,
            x1, y1, z0, 1.0F, 0.0F,
            x0, y1, z0, 0.0F, 0.0F,
            0.0F, 1.0F, 0.0F);
        // -Y 底
        quad(pose, vc, a,
            x0, y0, z0, 0.0F, 1.0F,
            x1, y0, z0, 1.0F, 1.0F,
            x1, y0, z1, 1.0F, 0.0F,
            x0, y0, z1, 0.0F, 0.0F,
            0.0F, -1.0F, 0.0F);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vc, float alpha,
                             float x0, float y0, float z0, float u0, float v0,
                             float x1, float y1, float z1, float u1, float v1,
                             float x2, float y2, float z2, float u2, float v2,
                             float x3, float y3, float z3, float u3, float v3,
                             float nx, float ny, float nz) {
        vertex(pose, vc, x0, y0, z0, u0, v0, alpha, nx, ny, nz);
        vertex(pose, vc, x1, y1, z1, u1, v1, alpha, nx, ny, nz);
        vertex(pose, vc, x2, y2, z2, u2, v2, alpha, nx, ny, nz);
        vertex(pose, vc, x3, y3, z3, u3, v3, alpha, nx, ny, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer vc,
                               float x, float y, float z, float u, float v, float alpha,
                               float nx, float ny, float nz) {
        vc.addVertex(pose, x, y, z)
            .setColor(1.0F, 1.0F, 1.0F, alpha)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(FULL_LIGHT)
            .setNormal(pose, nx, ny, nz);
    }
}
