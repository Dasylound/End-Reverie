package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import org.joml.Quaternionf;

/**
 * 墨均第一人称动画（纯客户端，使用 Forge 官方 RenderHandEvent / RenderArmEvent）：
 * 1) 抚剑入墨：主手拿到墨均时触发，约 1.25 秒——剑身悬空浮起（素白），右手自左向右抚过，
 *    剑身随抚过位置由白转黑（17 帧水墨羽化擦除 + 墨滴粒子），最后握柄回位。
 * 2) 攻击三式：左键轮换触发「横斩 / 下劈 / 突刺」，允许打断（含打断抚剑动画），
 *    各自动作姿态 + 沿轨迹的挥剑墨痕粒子。不做音效，不发包，仅第一人称。
 */
public final class MojunClientAnimation {
    private static final long DURATION_NANOS = 1_250_000_000L;
    private static final long[] ATTACK_DURATIONS_NANOS =
        {350_000_000L, 450_000_000L, 300_000_000L};  // 横斩 / 下劈 / 突刺
    private static final DustParticleOptions INK_PARTICLE =
        new DustParticleOptions(0x0F0F16, 1.15F);
    private static final DustParticleOptions SLASH_PARTICLE =
        new DustParticleOptions(0x161620, 0.85F);
    private static final DustParticleOptions SLASH_GLINT =
        new DustParticleOptions(0x4A4E60, 0.55F);

    private static boolean wasHolding = false;
    private static long startNanos = -1L;
    private static int lastParticleFrame = -1;
    private static int attackType = -1;
    private static long attackStartNanos = -1L;
    private static int attackSequence = 0;
    private static int lastSwingTime = 0;
    private static int lastSlashStep = -1;

    private MojunClientAnimation() {}

    public static void trigger() {
        startNanos = System.nanoTime();
        lastParticleFrame = -1;
    }

    public static boolean isActive() {
        return startNanos >= 0 && System.nanoTime() - startNanos < DURATION_NANOS;
    }

    public static float progress() {
        long elapsed = System.nanoTime() - startNanos;
        if (startNanos < 0 || elapsed >= DURATION_NANOS) return 1.0F;
        return (float) (elapsed / (double) DURATION_NANOS);
    }

    /** 当前是否正在播放攻击姿态。 */
    public static boolean isAttackActive() {
        return attackType >= 0 && attackStartNanos >= 0
            && System.nanoTime() - attackStartNanos < ATTACK_DURATIONS_NANOS[attackType];
    }

    public static float attackProgress() {
        if (attackType < 0 || attackStartNanos < 0) return 1.0F;
        long elapsed = System.nanoTime() - attackStartNanos;
        if (elapsed >= ATTACK_DURATIONS_NANOS[attackType]) return 1.0F;
        return (float) (elapsed / (double) ATTACK_DURATIONS_NANOS[attackType]);
    }

    /** 轮换触发三式之一；允许打断：直接覆盖拿出动画与上一次攻击。 */
    public static void triggerAttack() {
        attackType = attackSequence++ % ATTACK_DURATIONS_NANOS.length;
        attackStartNanos = System.nanoTime();
        startNanos = -1L;
        lastSlashStep = -1;
        originalData = null;
    }

    private static CustomModelData originalData = null;

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            wasHolding = false;
            lastSwingTime = 0;
            startNanos = -1L;
            attackType = -1;
            attackStartNanos = -1L;
            originalData = null;
            return;
        }
        ItemStack held = player.getMainHandItem();
        boolean holding = held.getItem() instanceof MojunItem;
        if (holding && !wasHolding) {
            originalData = held.get(DataComponents.CUSTOM_MODEL_DATA);
            trigger();
        }
        if (!holding) {
            startNanos = -1L;
            lastParticleFrame = -1;
            attackType = -1;
            attackStartNanos = -1L;
            originalData = null;
        }
        // 跟随原版挥剑节奏：swingTime 上升沿触发，按住左键连击也能逐次轮换
        int swing = player.swingTime;
        if (holding && swing > 0 && swing > lastSwingTime) triggerAttack();
        lastSwingTime = swing;
        wasHolding = holding;

        if (holding) {
            // 仅客户端视觉：用 custom_model_data.floats[0] 选择 0..16 帧（白→黑）
            float wipe = isActive() ? smoothstep(0.20F, 0.82F, progress()) : 1.0F;
            int frame = Math.round(wipe * 16.0F);
            CustomModelData prev = held.get(DataComponents.CUSTOM_MODEL_DATA);
            if (prev == null || prev.floats().isEmpty() || Math.abs(prev.floats().getFirst() - frame) > 0.01F) {
                CustomModelData base = prev != null ? prev : (originalData != null ? originalData : CustomModelData.EMPTY);
                held.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(
                    java.util.List.of((float) frame), base.flags(), base.strings(), base.colors()));
            }
        }

        if (isActive() && mc.level != null && holding) {
            float t = progress();
            if (lastParticleFrame != 99 && t >= 0.86F) lastParticleFrame = 99;
            int frame = (int) Math.round(smoothstep(0.20F, 0.82F, t) * 16.0F);
            if (frame != lastParticleFrame && t > 0.20F && t < 0.86F) {
                lastParticleFrame = frame;
                spawnInkParticles(mc.level, player, smoothstep(0.20F, 0.82F, t));
            }
        }

        if (isAttackActive() && mc.level != null && holding) {
            float p = attackProgress();
            int step = (int) (p * 12.0F);
            if (step != lastSlashStep && p > 0.18F && p < 0.80F) {
                lastSlashStep = step;
                spawnSlashParticles(mc.level, player, attackType, p);
            }
        }
    }

    /** 主手持剑整体姿态：攻击三式优先，其次抚剑入墨。 */
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getItemStack().getItem() instanceof MojunItem)) return;
        if (isAttackActive()) {
            applyAttackPose(event.getPoseStack());
            return;
        }
        if (!isActive()) return;

        float t = progress();
        // 先飘起，抚剑结束（stroke 0.82）之后才回握，避免动作重叠
        float lift = smoothstep(0.0F, 0.18F, t) * (1.0F - smoothstep(0.86F, 1.0F, t));
        float stroke = smoothstep(0.22F, 0.82F, t);
        float bob = (float) Math.sin(t * Math.PI * 6.0F) * 0.022F * lift;

        PoseStack ps = event.getPoseStack();
        // 抬升到视野中央偏右，随后回位
        ps.translate(-0.26F * lift, 0.14F * lift + bob, 0.10F * lift);
        // 抚过时轻微横向游走，剑身灵动不僵硬
        ps.translate(-0.10F * Math.sin(stroke * Math.PI), 0.015F * Math.sin(stroke * Math.PI * 2.0F), 0.0F);
        // 剑横置 -> 随抚过缓慢转正 -> 回握
        float tilt = -36.0F * lift + 14.0F * (float) Math.sin(stroke * Math.PI);
        ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(tilt)));
        ps.mulPose(new Quaternionf().rotateY((float) Math.toRadians(18.0F * Math.sin(stroke * Math.PI))));
        ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-10.0F * lift)));
    }

    /** 右手：攻击时前探配合挥剑，抚剑阶段额外前探配合擦除节奏。 */
    public static void onRenderArm(RenderArmEvent event) {
        if (event.getArm() != HumanoidArm.RIGHT) return;
        if (isAttackActive()) {
            float k = attackCurve(attackProgress(), attackType);
            event.getPoseStack().translate(-0.18F * k, 0.12F * Math.abs(k), 0.32F * k);
            return;
        }
        if (!isActive()) return;
        float t = progress();
        float stroke = (float) Math.sin(Math.PI * smoothstep(0.22F, 0.82F, t));
        if (stroke <= 0.001F) return;
        event.getPoseStack().translate(-0.09F * stroke, 0.025F * stroke, 0.05F * stroke);
    }

    private static void spawnInkParticles(ClientLevel level, LocalPlayer player, float wipe) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
        Vec3 base = eye.add(look.scale(0.75)).add(new Vec3(0.0, -0.28, 0.0));
        Vec3 pos = base.add(right.scale(-0.22 + 0.44 * wipe));
        for (int i = 0; i < 4; i++) {
            double dx = (Math.random() - 0.5) * 0.16;
            double dy = (Math.random() - 0.5) * 0.16;
            double dz = (Math.random() - 0.5) * 0.16;
            level.addParticle(INK_PARTICLE, pos.x + dx, pos.y + dy, pos.z + dz,
                (Math.random() - 0.5) * 0.02, 0.015 + Math.random() * 0.02, (Math.random() - 0.5) * 0.02);
        }
    }

    /** 蓄力(0..0.18) → 爆发(0.18..0.55) → 收势回弹(0.55..1)；下劈落点带顿挫。 */
    private static float attackCurve(float t, int type) {
        if (t < 0.18F) return -0.18F * smoothstep(0.0F, 0.18F, t);
        if (t < 0.55F) {
            if (type == 1 && t > 0.50F) return 1.0F;   // 力劈命中瞬间的顿帧
            float u = (t - 0.18F) / 0.37F;
            return -0.18F + 1.18F * u * u;             // easeIn 爆发
        }
        float u = (t - 0.55F) / 0.45F;
        return (1.0F - u) + 0.14F * (float) Math.sin(u * Math.PI * 2.0F) * (1.0F - u);  // 回弹
    }

    /** 三式姿态：横斩（平弧）、下劈（过顶力劈）、突刺（直送回抽）。 */
    private static void applyAttackPose(PoseStack ps) {
        float k = attackCurve(attackProgress(), attackType);
        float a = Math.abs(k);
        switch (attackType) {
            case 0 -> {  // 横斩：大幅平弧 + 腕部翻转
                ps.translate(-0.62F * (1.0F - k), 0.06F * a, 0.20F * a);
                ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(85.0F - 170.0F * (k + 0.18F) / 1.18F)));
                ps.mulPose(new Quaternionf().rotateY((float) Math.toRadians(28.0F * a)));
            }
            case 1 -> {  // 下劈：抬过顶 -> 竖直力劈
                ps.translate(0.0F, 0.60F * (1.0F - k) - 0.22F * k, 0.18F * a);
                ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-85.0F + 165.0F * (k + 0.18F) / 1.18F)));
                ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(14.0F * a)));
            }
            default -> {  // 突刺：剑尖直送、回抽
                ps.translate(0.0F, 0.0F, -0.88F * k);
                ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-20.0F * k)));
            }
        }
    }

    /** 沿挥砍弧线撒 24 个渐变墨痕，形成拖尾刀光。 */
    private static void spawnSlashParticles(ClientLevel level, LocalPlayer player, int type, float p) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
        Vec3 base = eye.add(look.scale(0.80)).add(new Vec3(0.0, -0.30, 0.0));
        for (int i = 0; i < 24; i++) {
            float u = i / 23.0F * Math.min(1.0F, p * 1.4F);
            Vec3 pos;
            if (type == 0) {
                pos = base.add(right.scale(0.65 - 1.30 * u)).add(new Vec3(0.0, 0.12 * Math.sin(u * Math.PI), 0.0));
            } else if (type == 1) {
                pos = base.add(new Vec3(0.0, 0.70 - 1.40 * u, 0.0)).add(right.scale(0.10 * Math.sin(u * Math.PI)));
            } else {
                pos = base.add(look.scale(0.55 * u)).add(right.scale(0.06 * Math.sin(u * Math.PI)));
            }
            double dx = (Math.random() - 0.5) * 0.12;
            double dy = (Math.random() - 0.5) * 0.12;
            double dz = (Math.random() - 0.5) * 0.12;
            DustParticleOptions particle = (i % 4 == 0) ? SLASH_GLINT : SLASH_PARTICLE;
            level.addParticle(particle, pos.x + dx, pos.y + dy, pos.z + dz,
                (Math.random() - 0.5) * 0.03, 0.02 + Math.random() * 0.03, (Math.random() - 0.5) * 0.03);
        }
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Math.max(0.0F, Math.min(1.0F, (x - a) / (b - a)));
        return t * t * (3.0F - 2.0F * t);
    }
}
