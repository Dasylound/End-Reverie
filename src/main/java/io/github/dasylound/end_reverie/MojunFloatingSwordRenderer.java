package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLivingEvent;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

/**
 * 单侧「羽翼」浮空墨均：左侧 3 把剑沿一条弧线斜向展开，带呼吸浮动。
 * 服务端广播裁决波次后，剑不再从背后僵硬飞出，而是在被锁定目标身上
 * 从任意一侧穿刺贯穿（天顶剑式），其他视角同样可见。
 */
public final class MojunFloatingSwordRenderer {
    private static final int SWORDS = 3;
    private static final long WAVE_NANOS = 300_000_000L;
    private static final Map<Integer, Wave> WAVES = new HashMap<>();
    private static final DustParticleOptions PIERCE_GLINT =
        new DustParticleOptions(0xD8E0F0, 0.7F);

    private record Wave(long start, float[] dirs, int[] targetIds, float[] angles) {}

    private MojunFloatingSwordRenderer() {}

    public static void onWave(MojunNetwork.VerdictWave packet) {
        if (packet.dirs().length == SWORDS * 3
            && packet.targetIds().length == SWORDS
            && packet.angles().length == SWORDS) {
            WAVES.put(packet.ownerId(),
                new Wave(System.nanoTime(), packet.dirs(), packet.targetIds(), packet.angles()));
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void onRenderLiving(RenderLivingEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var state = event.getState();
        WAVES.entrySet().removeIf(e -> System.nanoTime() - e.getValue().start() >= WAVE_NANOS);

        // 被裁决的目标：从任意一侧穿刺进来、贯穿后消失
        boolean pierced = false;
        for (Wave wave : WAVES.values()) {
            float p = (float) ((System.nanoTime() - wave.start()) / (double) WAVE_NANOS);
            for (int i = 0; i < SWORDS; i++) {
                int id = wave.targetIds()[i];
                if (id < 0) continue;
                Entity target = mc.level.getEntity(id);
                if (target == null || target.distanceToSqr(state.x, state.y, state.z) > 2.25) continue;
                pierced = true;
                submitPierce(event, mc, p, wave.angles()[i], i);
            }
        }
        if (pierced) return;

        // 御剑飞行：仅在该玩家自身的实体渲染里画脚下飞剑，避免给附近怪物也画剑
        Player rider = null;
        double riderDist = 0.25;
        for (Player candidate : mc.level.players()) {
            if (!MojunFlightVisual.isVisualizing(candidate)) continue;
            double d = candidate.distanceToSqr(state.x, state.y, state.z);
            if (d < riderDist) {
                riderDist = d;
                rider = candidate;
            }
        }
        if (rider != null) {
            submitFlightSword(event, mc, rider, rider.getYRot());
            return;
        }

        Player owner = null;
        double best = 2.25;
        for (Player p : mc.level.players()) {
            double d = p.distanceToSqr(state.x, state.y, state.z);
            if (d < best) {
                best = d;
                owner = p;
            }
        }
        if (owner == null || !(owner.getMainHandItem().getItem() instanceof MojunItem)) return;
        // 御剑期间绝不渲染旧的背侧三把翼剑，避免和脚下飞剑混淆
        if (MojunFlightVisual.isVisualizing(owner)) return;

        ItemStackRenderState renderState = new ItemStackRenderState();
        mc.getItemModelResolver().updateForNonLiving(
            renderState, owner.getMainHandItem(), ItemDisplayContext.FIXED, owner);
        if (renderState.isEmpty()) return;

        Wave wave = WAVES.get(owner.getId());
        float wp = wave == null ? 0.0F
            : (float) ((System.nanoTime() - wave.start()) / (double) WAVE_NANOS);
        float pulse = wave != null ? (float) Math.sin(wp * Math.PI) : 0.0F;
        float age = state.ageInTicks;
        PoseStack ps = event.getPoseStack();

        for (int i = 0; i < SWORDS; i++) {
            float t = i / (float) (SWORDS - 1);           // 0..1 沿翼弧
            float bob = (float) Math.sin(age * 0.06 + i * 1.1) * 0.04F;
            // 单侧弧线：越往外越高越后，三把依次倾斜成羽翼弧度
            float wx = -(0.42F + 0.62F * t);
            float wy = 1.02F + 0.52F * t + 0.10F * (float) Math.sin(t * Math.PI) + bob;
            float wz = -0.30F - 0.30F * t;
            ps.pushPose();
            ps.translate(wx, wy + 0.06F * pulse, wz - 0.12F * pulse);
            float tilt = 14.0F + 34.0F * t;               // 递增倾斜，更有弧度
            ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(-tilt)));
            ps.mulPose(new Quaternionf().rotateY((float) Math.toRadians(-12.0F * t + 10.0F * pulse)));
            ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-10.0F + 14.0F * pulse)));
            ps.scale(0.62F, 0.62F, 0.62F);
            renderState.submit(ps, event.getNodeCollector(), state.lightCoords, 0, 0);
            ps.popPose();
        }
    }

    /** 在目标身上渲染一把从随机方位冲入、刺穿躯干、飞出的墨均。 */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void submitPierce(RenderLivingEvent.Post event, Minecraft mc, float p, float angle, int index) {
        if (mc.player == null) return;
        ItemStackRenderState renderState = new ItemStackRenderState();
        ItemStack stack = EndReverie.MOJUN.get().getDefaultInstance();
        mc.getItemModelResolver().updateForNonLiving(
            renderState, stack, ItemDisplayContext.FIXED, mc.player);
        if (renderState.isEmpty()) return;

        float fade = p < 0.10F ? p / 0.10F : (p > 0.84F ? (1.0F - p) / 0.16F : 1.0F);
        if (fade <= 0.0F) return;
        float travel = (0.5F - p) * 4.2F;                 // 从一侧 +2.1 贯穿到另一侧 -2.1
        float vertical = 0.95F + 0.22F * (float) Math.sin(angle * 2.0 + index);
        var state = event.getState();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(0.0F, vertical, 0.0F);
        ps.mulPose(new Quaternionf().rotateY(angle));      // 任意一侧
        ps.translate(travel, 0.0F, 0.0F);
        ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(45.0F)));  // 斜 45° 贴图拉成水平
        ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-8.0F + 16.0F * p)));
        float s = 0.72F * fade;
        ps.scale(s, s, s);
        renderState.submit(ps, event.getNodeCollector(), state.lightCoords, 0, 0);
        ps.popPose();

        // 穿刺线上的亮银墨闪
        if (p > 0.14F && p < 0.80F) {
            double cx = Math.cos(angle) * travel;
            double cz = -Math.sin(angle) * travel;
            for (int i = 0; i < 2; i++) {
                mc.level.addParticle(PIERCE_GLINT,
                    state.x + cx + (Math.random() - 0.5) * 0.3,
                    state.y + vertical + (Math.random() - 0.5) * 0.3,
                    state.z + cz + (Math.random() - 0.5) * 0.3,
                    0.0, 0.02, 0.0);
            }
        }
    }

    /**
     * 御剑飞行：一把水平横置于脚下的墨均，剑尖朝飞行方向。
     * 起飞时自手中划弧落到脚下并拉平，降落时逆向回到手中；飞行中随速度前倾、轻微浮动与侧摆。
     * 使用不带 custom_model_data 的干净 ItemStack，且抬高最低亮度，保证暗处也能看出是剑。
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void submitFlightSword(RenderLivingEvent.Post event, Minecraft mc, Player player, float renderedYRot) {
        ItemStackRenderState renderState = new ItemStackRenderState();
        // 关键：必须用 NONE 而非 FIXED。item/generated 的 display.fixed 自带 rotation [0,180,0]，
        // 在 [0,1] 模型空间绕原点旋转会产生 ~1 格位移、方向翻转并把偏移旋进高度；
        // NONE 走 NO_TRANSFORM，只做 translate(-0.5,-0.5,-0.5) 把模型中心归零。
        mc.getItemModelResolver().updateForNonLiving(
            renderState, EndReverie.MOJUN.get().getDefaultInstance(),
            ItemDisplayContext.NONE, player);
        if (renderState.isEmpty()) return;

        float appear = MojunFlightVisual.appearProgress(player);
        float ease = appear * appear * (3.0F - 2.0F * appear);
        float age = event.getState().ageInTicks;
        float bob = (float) Math.sin(age * 0.14F) * 0.015F * ease;
        Vec3 vel = player.getDeltaMovement();
        double speed = Math.hypot(vel.x, vel.z);
        // 剑尖在局部 (-X,+Y)：rotateZ(+45°) 拉平到 -X，rotateX(-90°) 让剑面水平平躺，
        // rotateY(90 - yRot) 把 -X 旋到玩家头部朝向 (-sin yRot, 0, cos yRot)。
        float pitchDeg = -Math.min(4.0F, (float) speed * 0.6F) * ease;

        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        // 姿态栈原点已是当前实体插值后的脚底位置，直接相对它定位即可
        double x = Mth.lerp(0.36F, 0.0F, ease);
        double y = Mth.lerp(0.90F, -0.10F, ease)
            + 0.12F * (float) Math.sin(ease * Math.PI) + bob;
        double z = Mth.lerp(-0.22F, 0.0F, ease);
        ps.translate(x, y, z);
        ps.mulPose(new Quaternionf().rotateY((float) Math.toRadians(90.0F - renderedYRot) * ease));
        ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-90.0F + pitchDeg) * ease));
        ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(45.0F * ease)));
        float scale = 0.80F + 0.35F * ease;
        ps.scale(scale, scale, scale);
        int light = Math.max(event.getState().lightCoords, 0xD000D0);
        renderState.submit(ps, event.getNodeCollector(), light, 0, 0);
        ps.popPose();
    }
}
