package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/**
 * 可放置玻璃瓶的 3D 模型渲染器。
 *
 * <p>每种物品对应一套「造型」（{@link Shape}），与 2D 贴图一一对应：
 * 怪力药引是深色窄长瓶、海洋药引是蓝色鼓形瓶、根源药引是白色方瓶；三种药水沿用标准玻璃瓶，
 * 但液体带各自贴图的双色纹样（紫中带绿 / 橙中带红 / 蓝色浪花）。
 *
 * <p>喷溅 / 滞留药水按原版 {@code splash_potion.png} 与 {@code lingering_potion.png} 的轮廓特征建模：
 * 瓶身与标准药水完全一致，区别在于瓶口——喷溅药水是向右上斜折的破裂瓶口（无瓶塞，带溢出液滴），
 * 滞留药水是去掉高瓶颈与瓶塞后的敞口瓶（可见液面，并缓缓升起滞留云雾）。
 *
 * <p>关键设计：液体用不透明实体渲染（纯色、全亮），玻璃只画外框棱边不覆盖液体正面，
 * 点缀色纹样直接贴在液体表面外侧，因此不同药水一眼就能区分，也不会出现半透明串色/遮挡。
 */
public class PlaceableBottleRenderer implements BlockEntityRenderer<PlaceableBottleBlockEntity, PlaceableBottleRenderer.State> {

    /** 纯白不透明贴图：液体、点缀纹样、纯色瓶塞共用，颜色完全由顶点色决定。 */
    private static final RenderType PLAIN = RenderTypes.entityCutoutNoCull(
        EndReverie.id("textures/block/placed_bottle_plain.png"));
    private static final RenderType GLASS = RenderTypes.entityTranslucent(
        EndReverie.id("textures/block/placed_bottle_glass.png"));
    private static final RenderType CORK = RenderTypes.entityCutoutNoCull(
        EndReverie.id("textures/block/placed_bottle_cork.png"));
    private static final RenderType LABEL = RenderTypes.entityCutoutNoCull(
        EndReverie.id("textures/block/placed_bottle_label.png"));
    private static final RenderType SPRITE = RenderTypes.entityTranslucentEmissive(
        EndReverie.id("textures/block/placed_bottle_sprite.png"));

    private static final int WHITE = ARGB.color(255, 255, 255, 255);
    private static final int FULL_LIGHT = 0xF000F0;
    private static final java.util.concurrent.atomic.AtomicInteger DIAG = new java.util.concurrent.atomic.AtomicInteger();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(PlaceableBottleRenderer.class);

    // 正面点缀纹样
    private static final int PATTERN_GLOW = 0;  // 竖向高光条（原版 potion_overlay）
    private static final int PATTERN_LEAF = 1;  // 暗红叶/爪纹（怪力）
    private static final int PATTERN_WAVE = 2;  // 白色浪花（海洋）
    private static final int PATTERN_RUNE = 3;  // 绿色符文（根源）

    // 瓶口类型（对应原版 potion / splash_potion / lingering_potion 三张轮廓贴图）
    private static final int NECK_STRAIGHT = 0; // 竖直瓶颈 + 木塞
    private static final int NECK_SPLASH = 1;   // 向右上斜折的破裂瓶口（无塞）
    private static final int NECK_OPEN = 2;     // 敞口短颈（无塞，冒滞留雾）

    /** 瓶身各段几何（方块空间 0..1，XZ 居中于 0.5）与配色。 */
    private static final class Shape {
        final float b0, b1, bTop;                 // 瓶身
        final float s0, s1, sTop;                 // 收肩（bTop → sTop）
        final float n0, n1, nTop;                 // 瓶颈（sTop → nTop）
        final float l0, l1, lTop;                 // 瓶口唇（nTop → lTop）
        final float c0, c1, cBottom, cTop;        // 瓶塞
        final int glassTint, corkColor, pattern, neck;
        final boolean vivid, label, texturedCork;

        Shape(float b0, float b1, float bTop, float s0, float s1, float sTop,
              float n0, float n1, float nTop, float l0, float l1, float lTop,
              float c0, float c1, float cBottom, float cTop,
              int glassTint, int corkColor, int pattern, boolean vivid, boolean label, boolean texturedCork,
              int neck) {
            this.b0 = b0; this.b1 = b1; this.bTop = bTop;
            this.s0 = s0; this.s1 = s1; this.sTop = sTop;
            this.n0 = n0; this.n1 = n1; this.nTop = nTop;
            this.l0 = l0; this.l1 = l1; this.lTop = lTop;
            this.c0 = c0; this.c1 = c1; this.cBottom = cBottom; this.cTop = cTop;
            this.glassTint = glassTint; this.corkColor = corkColor; this.pattern = pattern;
            this.vivid = vivid; this.label = label; this.texturedCork = texturedCork;
            this.neck = neck;
        }
    }

    private static Shape std(int glass, int cork, int pattern, boolean vivid) {
        return new Shape(0.335F, 0.665F, 0.440F, 0.375F, 0.625F, 0.520F,
            0.430F, 0.570F, 0.616F, 0.405F, 0.595F, 0.680F,
            0.450F, 0.550F, 0.655F, 0.750F, glass, cork, pattern, vivid, true, true,
            NECK_STRAIGHT);
    }

    private static final Shape[] SHAPES = {
        // 0 标准玻璃瓶（原版药水）
        std(ARGB.color(175, 230, 250, 255), 0, PATTERN_GLOW, true),
        // 1 怪力药引：深色窄长瓶，暗红叶纹，浅灰瓶塞
        new Shape(0.375F, 0.625F, 0.500F, 0.405F, 0.595F, 0.560F,
            0.445F, 0.555F, 0.660F, 0.425F, 0.575F, 0.690F,
            0.462F, 0.538F, 0.668F, 0.755F,
            ARGB.color(210, 46, 52, 70), 0xC6D0DC, PATTERN_LEAF, false, false, false, NECK_STRAIGHT),
        // 2 海洋药引：蓝色鼓形瓶，白色浪花，米黄瓶塞
        new Shape(0.300F, 0.700F, 0.400F, 0.345F, 0.655F, 0.480F,
            0.435F, 0.565F, 0.600F, 0.415F, 0.585F, 0.630F,
            0.455F, 0.545F, 0.608F, 0.690F,
            ARGB.color(200, 60, 120, 225), 0xE0C088, PATTERN_WAVE, false, false, false, NECK_STRAIGHT),
        // 3 根源药引：白色方瓶（平顶直筒），紫液绿符文，棕色瓶塞
        new Shape(0.325F, 0.675F, 0.440F, 0.325F, 0.675F, 0.465F,
            0.440F, 0.560F, 0.570F, 0.420F, 0.580F, 0.600F,
            0.455F, 0.545F, 0.578F, 0.665F,
            ARGB.color(210, 245, 245, 250), 0x9A6A3C, PATTERN_RUNE, false, false, false, NECK_STRAIGHT),
        // 4 怪力药水：橙中带红
        std(ARGB.color(175, 230, 250, 255), 0, PATTERN_LEAF, true),
        // 5 海洋药水：蓝色带浅蓝浪花
        std(ARGB.color(175, 230, 250, 255), 0, PATTERN_WAVE, true),
        // 6 根源药水：紫中带绿
        std(ARGB.color(175, 230, 250, 255), 0, PATTERN_RUNE, true),
        // 7 瓶装末影精灵：淡紫玻璃
        std(ARGB.color(185, 226, 200, 255), 0, PATTERN_GLOW, true),
        // 8 喷溅药水：原版 splash_potion.png 特征——与标准瓶同瓶身，右上斜折破裂瓶口、无瓶塞
        new Shape(0.335F, 0.665F, 0.440F, 0.375F, 0.625F, 0.520F,
            0.460F, 0.540F, 0.850F, 0.440F, 0.560F, 0.870F,
            0.0F, 0.0F, 0.0F, 0.0F,
            ARGB.color(175, 230, 250, 255), 0, PATTERN_GLOW, true, false, false, NECK_SPLASH),
        // 9 滞留药水：原版 lingering_potion.png 特征——与标准瓶同瓶身，截去高颈与瓶塞，敞口 + 滞留云雾
        new Shape(0.335F, 0.665F, 0.440F, 0.375F, 0.625F, 0.520F,
            0.425F, 0.575F, 0.558F, 0.400F, 0.600F, 0.588F,
            0.0F, 0.0F, 0.0F, 0.0F,
            ARGB.color(175, 230, 250, 255), 0, PATTERN_GLOW, true, false, false, NECK_OPEN),
    };

    private static Shape shape(int style) {
        return SHAPES[style >= 0 && style < SHAPES.length ? style : 0];
    }

    public PlaceableBottleRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PlaceableBottleBlockEntity be, State state, float partialTick,
                                   Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTick, cameraPos, overlay);
        PlaceableBottleColors.Look look = be.visualLook();
        if (DIAG.getAndIncrement() < 8) {
            LOG.info("[PlacedBottle] client BE at {}: synced={} style={} rgb={} accent={} look={}",
                be.getBlockPos(), be.visualSynced, look.style(),
                Integer.toHexString(look.rgb()), Integer.toHexString(look.accentRgb()), look);
        }
        state.liquidRgb = look.rgb();
        state.accentRgb = look.accentRgb();
        state.style = look.style();
        state.hasLiquid = look.hasLiquid();
        state.hasLabel = look.hasLabel();
        state.hasSprite = look.hasSprite();
        state.yaw = be.yaw;
        Minecraft mc = Minecraft.getInstance();
        state.time = mc.level != null ? mc.level.getGameTime() + partialTick : 0.0F;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.blockState == null) return;
        Shape sh = shape(state.style);

        pose.pushPose();
        pose.translate(0.5F, 0.0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        pose.translate(-0.5F, 0.0F, -0.5F);

        int light = state.lightCoords;

        // 1. 液体：不透明实心色块 + 液面高光 + 瓶颈同色封蜡环
        if (state.hasLiquid) {
            int base = sh.vivid ? vividColor(state.liquidRgb) : opaque(state.liquidRgb);
            int r = (base >> 16) & 0xFF;
            int g = (base >> 8) & 0xFF;
            int b = base & 0xFF;
            int liquidColor = ARGB.color(255, r, g, b);
            int surfaceColor = mixWithWhite(r, g, b, 0.42F);
            int bandColor = ARGB.color(255, (int) (r * 0.80F), (int) (g * 0.80F), (int) (b * 0.80F));
            float liq0 = sh.b0 + 0.015F;
            float liq1 = sh.b1 - 0.015F;
            float ly0 = 0.040F;
            float ly1 = sh.bTop - 0.045F;
            collector.submitCustomGeometry(pose, PLAIN, (p, buf) -> {
                box(buf, p, liq0, ly0, liq0, liq1, ly1, liq1, liquidColor, FULL_LIGHT);
                box(buf, p, liq0 + 0.005F, ly1 - 0.008F, liq0 + 0.005F,
                    liq1 - 0.005F, ly1 + 0.012F, liq1 - 0.005F, surfaceColor, FULL_LIGHT);
                if (sh.neck == NECK_STRAIGHT) {
                    // 标准瓶瓶颈封蜡环（对应原版 potion.png 的深色颈带）
                    box(buf, p, sh.n0 - 0.010F, sh.nTop - 0.036F, sh.n0 - 0.010F,
                        sh.n1 + 0.010F, sh.nTop, sh.n1 + 0.010F, bandColor, FULL_LIGHT);
                } else if (sh.neck == NECK_OPEN) {
                    // 滞留瓶敞口可见的液面（原版 lingering_potion.png 顶部开口）
                    box(buf, p, sh.n0 + 0.008F, sh.lTop - 0.020F, sh.n0 + 0.008F,
                        sh.n1 - 0.008F, sh.lTop - 0.004F, sh.n1 - 0.008F, surfaceColor, FULL_LIGHT);
                }
            });
        }

        // 2. 点缀色纹样：贴纸一样印在液体正反两面，实现「紫中带绿 / 橙中带红 / 浪花」
        if (state.hasLiquid) {
            int ar = (state.accentRgb >> 16) & 0xFF;
            int ag = (state.accentRgb >> 8) & 0xFF;
            int ab = state.accentRgb & 0xFF;
            int accent = ARGB.color(255, ar, ag, ab);
            float zf0 = sh.b1 - 0.012F, zf1 = sh.b1 - 0.002F;
            float zb0 = sh.b0 + 0.002F, zb1 = sh.b0 + 0.012F;
            collector.submitCustomGeometry(pose, PLAIN, (p, buf) -> {
                drawPattern(buf, p, sh, zf0, zf1, accent, FULL_LIGHT);
                drawPattern(buf, p, sh, zb0, zb1, accent, FULL_LIGHT);
            });
        }

        // 3. 瓶装末影精灵：瓶内漂浮的紫色发光核心与两枚环绕光点
        if (state.hasSprite) {
            float t = state.time * 0.08F;
            float bob = 0.014F * (float) Math.sin(t);
            collector.submitCustomGeometry(pose, SPRITE, (p, buf) -> {
                box(buf, p, 0.44F, 0.18F + bob, 0.44F, 0.56F, 0.30F + bob, 0.56F, WHITE, FULL_LIGHT);
                for (int i = 0; i < 2; i++) {
                    float ang = t * 0.9F + i * (float) Math.PI;
                    float cx = 0.5F + 0.075F * (float) Math.cos(ang);
                    float cz = 0.5F + 0.075F * (float) Math.sin(ang);
                    float cy = 0.24F + 0.03F * (float) Math.sin(t * 1.4F + i * 2.0F);
                    box(buf, p, cx - 0.022F, cy - 0.022F, cz - 0.022F,
                        cx + 0.022F, cy + 0.022F, cz + 0.022F, WHITE, FULL_LIGHT);
                }
            });
        }

        // 4. 玻璃外框：四条竖棱 + 底/肩横圈 + 收肩（贴图中心近透明，只剩棱框）
        int tint = sh.glassTint;
        collector.submitCustomGeometry(pose, GLASS, (p, buf) -> {
            float t = 0.018F;
            box(buf, p, sh.b0, 0.000F, sh.b0, sh.b0 + t, sh.bTop, sh.b0 + t, tint, light);
            box(buf, p, sh.b1 - t, 0.000F, sh.b0, sh.b1, sh.bTop, sh.b0 + t, tint, light);
            box(buf, p, sh.b0, 0.000F, sh.b1 - t, sh.b0 + t, sh.bTop, sh.b1, tint, light);
            box(buf, p, sh.b1 - t, 0.000F, sh.b1 - t, sh.b1, sh.bTop, sh.b1, tint, light);
            box(buf, p, sh.b0, 0.000F, sh.b0, sh.b1, 0.022F, sh.b1, tint, light);
            box(buf, p, sh.b0, sh.bTop - 0.020F, sh.b0, sh.b1, sh.bTop + 0.002F, sh.b1, tint, light);
            box(buf, p, sh.s0, sh.bTop, sh.s0, sh.s1, sh.sTop, sh.s1, tint, light);
        });

        // 5. 瓶口：按原版 potion / splash_potion / lingering_potion 三张轮廓贴图分别建模
        if (sh.neck == NECK_STRAIGHT) {
            collector.submitCustomGeometry(pose, GLASS, (p, buf) -> {
                box(buf, p, sh.n0, sh.sTop, sh.n0, sh.n1, sh.nTop, sh.n1, tint, light);
                box(buf, p, sh.l0, sh.nTop, sh.l0, sh.l1, sh.lTop, sh.l1, tint, light);
            });
        } else if (sh.neck == NECK_SPLASH) {
            // 原版 splash_potion.png：与标准瓶同瓶身，瓶颈向右上斜折、末端碎裂无塞
            pose.pushPose();
            pose.translate(0.5F, 0.50F, 0.5F);
            pose.mulPose(Axis.ZP.rotationDegrees(-42.0F));
            pose.translate(-0.5F, -0.50F, -0.5F);
            collector.submitCustomGeometry(pose, GLASS, (p, buf) -> {
                float n0 = sh.n0, n1 = sh.n1, y0 = 0.49F, y1 = sh.nTop;
                float t = 0.022F;
                box(buf, p, n0, y0, n0, n0 + t, y1, n0 + t, tint, light);
                box(buf, p, n1 - t, y0, n0, n1, y1, n0 + t, tint, light);
                box(buf, p, n0, y0, n1 - t, n0 + t, y1, n1, tint, light);
                box(buf, p, n1 - t, y0, n1 - t, n1, y1, n1, tint, light);
                // 斜口厚唇与一小片残留碎玻璃
                box(buf, p, sh.l0, y1 - 0.055F, sh.l0, sh.l1, y1, sh.l1, tint, light);
                box(buf, p, sh.l0 - 0.012F, y1 - 0.010F, sh.l0 - 0.012F,
                    sh.l0 + 0.014F, y1 + 0.040F, sh.l0 + 0.014F, tint, light);
            });
            if (state.hasLiquid) {
                int base = vividColor(state.liquidRgb);
                int liquid = ARGB.color(255, (base >> 16) & 0xFF, (base >> 8) & 0xFF, base & 0xFF);
                collector.submitCustomGeometry(pose, PLAIN, (p, buf) -> {
                    box(buf, p, sh.n0 + 0.022F, 0.50F, sh.n0 + 0.022F,
                        sh.n1 - 0.022F, sh.nTop - 0.045F, sh.n1 - 0.022F, liquid, FULL_LIGHT);
                });
            }
            pose.popPose();
            // 斜口外溅出的两滴同色药液（呼应「喷溅」与斜破口）
            if (state.hasLiquid) {
                int base = vividColor(state.liquidRgb);
                int drop = ARGB.color(255, (base >> 16) & 0xFF, (base >> 8) & 0xFF, base & 0xFF);
                collector.submitCustomGeometry(pose, PLAIN, (p, buf) -> {
                    box(buf, p, 0.748F, 0.745F, 0.470F, 0.780F, 0.778F, 0.502F, drop, FULL_LIGHT);
                    box(buf, p, 0.710F, 0.650F, 0.560F, 0.736F, 0.676F, 0.586F, drop, FULL_LIGHT);
                });
            }
        } else if (sh.neck == NECK_OPEN) {
            // 原版 lingering_potion.png：去掉高瓶颈与木塞，保留短颈与敞口平沿
            collector.submitCustomGeometry(pose, GLASS, (p, buf) -> {
                float t = 0.022F;
                box(buf, p, sh.n0, sh.sTop, sh.n0, sh.n0 + t, sh.nTop, sh.n0 + t, tint, light);
                box(buf, p, sh.n1 - t, sh.sTop, sh.n0, sh.n1, sh.nTop, sh.n0 + t, tint, light);
                box(buf, p, sh.n0, sh.sTop, sh.n1 - t, sh.n0 + t, sh.nTop, sh.n1, tint, light);
                box(buf, p, sh.n1 - t, sh.sTop, sh.n1 - t, sh.n1, sh.nTop, sh.n1, tint, light);
                // 敞口口沿：四条细框，中间留空露出液面
                float l0 = sh.l0, l1 = sh.l1, y0 = sh.nTop - 0.006F, y1 = sh.lTop;
                box(buf, p, l0, y0, l0, l1, y1, l0 + t, tint, light);
                box(buf, p, l0, y0, l1 - t, l1, y1, l1, tint, light);
                box(buf, p, l0, y0, l0, l0 + t, y1, l1, tint, light);
                box(buf, p, l1 - t, y0, l0, l1, y1, l1, tint, light);
            });
            // 敞口缓缓升起的滞留云雾（随时间循环上浮淡出）
            collector.submitCustomGeometry(pose, GLASS, (p, buf) -> {
                for (int i = 0; i < 3; i++) {
                    float phase = ((state.time * 0.012F + i * 0.333F) % 1.0F + 1.0F) % 1.0F;
                    float cy = sh.lTop + 0.015F + phase * 0.22F;
                    float cx = 0.5F + 0.045F * (float) Math.sin(phase * 5.0F + i * 2.1F);
                    float cz = 0.5F + 0.045F * (float) Math.cos(phase * 4.3F + i * 1.7F);
                    float half = 0.022F + 0.014F * phase;
                    int mist = ARGB.color((int) (80 * (1.0F - phase)), 215, 240, 245);
                    box(buf, p, cx - half, cy, cz - half, cx + half, cy + half * 1.4F, cz + half, mist, FULL_LIGHT);
                }
            });
        }

        // 6. 正面窄条标签（仅标准瓶与药引贴有；原版喷溅/滞留贴图无标签）
        if (state.hasLabel && sh.label) {
            collector.submitCustomGeometry(pose, LABEL, (p, buf) ->
                box(buf, p, 0.400F, 0.070F, sh.b1 + 0.003F, 0.600F, 0.175F, sh.b1 + 0.009F, WHITE, light));
        }

        // 7. 瓶塞：仅竖直瓶颈使用木纹/专属色；喷溅与滞留均为无塞瓶口
        if (sh.neck == NECK_STRAIGHT) {
            if (sh.texturedCork) {
                collector.submitCustomGeometry(pose, CORK, (p, buf) ->
                    box(buf, p, sh.c0, sh.cBottom, sh.c0, sh.c1, sh.cTop, sh.c1, WHITE, light));
            } else {
                int cc = sh.corkColor;
                int top = mixWithWhite((cc >> 16) & 0xFF, (cc >> 8) & 0xFF, cc & 0xFF, 0.28F);
                int cork = ARGB.color(255, (cc >> 16) & 0xFF, (cc >> 8) & 0xFF, cc & 0xFF);
                collector.submitCustomGeometry(pose, PLAIN, (p, buf) -> {
                    box(buf, p, sh.c0, sh.cBottom, sh.c0, sh.c1, sh.cTop, sh.c1, cork, light);
                    box(buf, p, sh.c0, sh.cTop - 0.014F, sh.c0, sh.c1, sh.cTop, sh.c1, top, light);
                });
            }
        }

        pose.popPose();
    }

    /** 在指定 Z 薄层上画出与 2D 贴图呼应的点缀纹样。 */
    private static void drawPattern(VertexConsumer buf, PoseStack.Pose pose, Shape sh,
                                    float z0, float z1, int color, int light) {
        float top = sh.bTop;
        switch (sh.pattern) {
            case PATTERN_LEAF -> {
                // 中央主干 + 三对斜叶（怪力药引的暗红叶 / 怪力药水的橙中带红）
                box(buf, pose, 0.488F, 0.10F, z0, 0.512F, top - 0.10F, z1, color, light);
                for (int i = 0; i < 3; i++) {
                    float y = 0.13F + i * (top - 0.30F) / 3.0F;
                    box(buf, pose, sh.b0 + 0.055F, y, z0, 0.485F, y + 0.026F, z1, color, light);
                    box(buf, pose, 0.515F, y + 0.032F, z0, sh.b1 - 0.055F, y + 0.058F, z1, color, light);
                }
            }
            case PATTERN_WAVE -> {
                // 两道错位浪花（海洋药引白浪 / 海洋药水浅蓝浪花）
                for (int i = 0; i < 2; i++) {
                    float y = 0.11F + i * (top - 0.28F) / 2.0F;
                    box(buf, pose, sh.b0 + 0.050F, y, z0, 0.500F, y + 0.028F, z1, color, light);
                    box(buf, pose, 0.500F, y + 0.042F, z0, sh.b1 - 0.050F, y + 0.070F, z1, color, light);
                }
            }
            case PATTERN_RUNE -> {
                // 方框 + 中心方块（根源药引绿符 / 根源药水紫中带绿）
                float u0 = sh.b0 + 0.055F, u1 = sh.b1 - 0.055F;
                float v0 = 0.12F, v1 = top - 0.09F, t = 0.026F;
                box(buf, pose, u0, v0, z0, u1, v0 + t, z1, color, light);
                box(buf, pose, u0, v1 - t, z0, u1, v1, z1, color, light);
                box(buf, pose, u0, v0, z0, u0 + t, v1, z1, color, light);
                box(buf, pose, u1 - t, v0, z0, u1, v1, z1, color, light);
                box(buf, pose, 0.482F, (v0 + v1) * 0.5F - 0.018F, z0,
                    0.518F, (v0 + v1) * 0.5F + 0.018F, z1, color, light);
            }
            default -> {
                // 竖向高光条（普通药水）
                box(buf, pose, sh.b0 + 0.045F, 0.10F, z0,
                    sh.b0 + 0.068F, top - 0.10F, z1, color, light);
                box(buf, pose, sh.b0 + 0.080F, 0.16F, z0,
                    sh.b0 + 0.092F, top - 0.16F, z1, color, light);
            }
        }
    }

    /** 提亮并略微增强饱和度：把最亮通道拉到约 225，保留色相。 */
    private static int vividColor(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        if (max == 0) return 0x5A5A5A;
        float scale = 225.0F / max;
        return (Math.min(255, Math.round(r * scale)) << 16)
            | (Math.min(255, Math.round(g * scale)) << 8)
            | Math.min(255, Math.round(b * scale));
    }

    private static int opaque(int rgb) {
        return rgb & 0x00FFFFFF;
    }

    private static int mixWithWhite(int r, int g, int b, float amount) {
        return ARGB.color(255,
            Math.round(r + (255 - r) * amount),
            Math.round(g + (255 - g) * amount),
            Math.round(b + (255 - b) * amount));
    }

    /** 绘制一个六面立方体，法线朝外、逆时针绕序、每面 UV 完整映射 0..1。 */
    private static void box(VertexConsumer buf, PoseStack.Pose pose,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            int color, int light) {
        quad(buf, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, color, light);
        quad(buf, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, color, light);
        quad(buf, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, color, light);
        quad(buf, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, color, light);
        quad(buf, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, color, light);
        quad(buf, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, color, light);
    }

    private static void quad(VertexConsumer buf, PoseStack.Pose pose,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float nx, float ny, float nz, int color, int light) {
        vertex(buf, pose, ax, ay, az, 0.0F, 0.0F, nx, ny, nz, color, light);
        vertex(buf, pose, bx, by, bz, 1.0F, 0.0F, nx, ny, nz, color, light);
        vertex(buf, pose, cx, cy, cz, 1.0F, 1.0F, nx, ny, nz, color, light);
        vertex(buf, pose, dx, dy, dz, 0.0F, 1.0F, nx, ny, nz, color, light);
    }

    private static void vertex(VertexConsumer buf, PoseStack.Pose pose,
                               float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int color, int light) {
        buf.addVertex(pose, x, y, z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(0)
            .setLight(light)
            .setNormal(pose, nx, ny, nz);
    }

    public static class State extends BlockEntityRenderState {
        public int liquidRgb;
        public int accentRgb;
        public int style;
        public boolean hasLiquid;
        public boolean hasLabel;
        public boolean hasSprite;
        public float yaw;
        public float time;
    }
}
