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
 * 墨均第一人称动画（纯客户端，Forge 官方 RenderHandEvent / RenderArmEvent）：
 * 1) 抚剑入墨：剑完全脱离手、水平横在视野正中（剑尖在左、柄在右），手先不在剑上；
 *    随后真实右手从左边（剑尖）抚到右边（剑柄），整剑由白转黑（17 帧水墨羽化擦除）。
 *    中性 firstperson display 消除了 item/handheld 的 [0,-90,25] 干扰。
 * 2) 攻击三式：跟随原版挥剑节奏或服务端裁决波次触发，剑从空中劈砍，
 *    允许打断，沿轨迹撒亮色墨痕拖尾。长按状态发给服务端结算范围伤害与减速。
 *    非第一人称视角的浮空剑与目标穿身剑由 MojunFloatingSwordRenderer 负责。
 */
public final class MojunClientAnimation {
    private static final long DURATION_NANOS = 1_250_000_000L;
    private static final long[] ATTACK_DURATIONS_NANOS =
        {350_000_000L, 450_000_000L, 300_000_000L};
    private static final DustParticleOptions INK_PARTICLE =
        new DustParticleOptions(0x0F0F16, 1.15F);
    private static final DustParticleOptions SLASH_PARTICLE =
        new DustParticleOptions(0x6E7690, 0.95F);
    private static final DustParticleOptions SLASH_GLINT =
        new DustParticleOptions(0xD8E0F0, 0.65F);

    private static boolean wasHolding = false;
    private static long startNanos = -1L;
    private static int lastParticleFrame = -1;
    private static int attackType = -1;
    private static long attackStartNanos = -1L;
    private static int attackSequence = 0;
    private static int lastSwingTime = 0;
    private static int lastSlashStep = -1;
    private static boolean lastSentAttackDown = false;
    private static CustomModelData originalData = null;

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

    /** 服务端裁决波次到达时直接起攻击状态与墨痕，不依赖 swingTime 广播。 */
    public static void onVerdictWave() {
        triggerAttack();
    }

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            wasHolding = false;
            lastSwingTime = 0;
            lastSentAttackDown = false;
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
        int swing = player.swingTime;
        if (holding && swing > 0 && swing > lastSwingTime) triggerAttack();
        lastSwingTime = swing;
        wasHolding = holding;

        // 抚剑动画可被任何输入打断，打断后直接定格成剑态（frame_16）
        if (isActive() && anyInput(mc)) startNanos = -1L;

        // 长按状态同步给服务端（状态变化即发，另每 8 tick 续报防止超时）
        boolean down = mc.options.keyAttack.isDown();
        boolean sprinting = player.isSprinting();
        boolean keepAlive = down && (player.level().getGameTime() % 8 == 0);
        if (down != lastSentAttackDown || keepAlive) {
            MojunNetwork.sendToServer(new MojunNetwork.AttackState(holding && down, sprinting));
            lastSentAttackDown = down;
        }

        if (holding) {
            // 仅客户端视觉：custom_model_data.floats[0] 选择 0..16 帧（白→黑）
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
                spawnSlashParticles(mc.level, player, attackType, p, sprinting);
            }
        }
    }

    /** 浮空基线：墨均平时也悬浮在右手前一点点，不握在手上。 */
    private static void applyFloatingBase(PoseStack ps) {
        ps.translate(-0.14F, 0.10F, -0.22F);
    }

    /** 开场：剑脱离手、水平完整横在视野正中；非动画期回到浮空基线。 */
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getItemStack().getItem() instanceof MojunItem)) return;
        PoseStack ps = event.getPoseStack();
        if (isActive()) {
            float t = progress();
            float lift = smoothstep(0.0F, 0.16F, t);
            float fade = 1.0F - smoothstep(0.86F, 1.0F, t);
            float stroke = smoothstep(0.20F, 0.82F, t);
            float bob = (float) Math.sin(t * Math.PI * 6.0F) * 0.012F * lift;
            // 中性 display 下贴图平面正对相机；贴图剑轴为左上->右下，转 +45° 拉成水平，
            // 再前移到视野正中并放大，保证整剑完整可见
            ps.translate(-0.10F * lift, 0.06F * lift + bob, -0.62F * lift);
            float zoom = 1.0F + 0.55F * lift;
            ps.scale(zoom, zoom, zoom);
            ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(45.0F * lift * fade)));
            ps.translate(-0.06F * (float) Math.sin(stroke * Math.PI), 0.0F, 0.0F);
            return;
        }
        applyFloatingBase(ps);
        if (isAttackActive()) applyAttackPose(ps);
    }

    /** 右手：开场前段后撤出画（手没放上去），抚剑阶段真实手臂从左（剑尖）抚到右（剑柄）。 */
    public static void onRenderArm(RenderArmEvent event) {
        if (event.getArm() != HumanoidArm.RIGHT) return;
        if (isAttackActive()) {
            float k = attackCurve(attackProgress(), attackType);
            event.getPoseStack().translate(-0.18F * k, 0.12F * Math.abs(k), 0.32F * k);
            return;
        }
        if (!isActive()) return;
        float t = progress();
        PoseStack ps = event.getPoseStack();
        if (t < 0.20F) {
            float hide = smoothstep(0.0F, 0.12F, t);
            ps.translate(0.0F, 0.0F, -0.75F * hide);
            return;
        }
        float stroke = smoothstep(0.20F, 0.82F, t);
        float release = 1.0F - smoothstep(0.82F, 1.0F, t);
        // 手沿水平剑身自左（剑尖）向右（剑柄）抚过，前探到与剑同一深度
        ps.translate((-0.48F + 0.90F * stroke) * release,
            0.10F * release, -0.62F * release);
        ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(-18.0F * release)));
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
            if (type == 1 && t > 0.50F) return 1.0F;
            float u = (t - 0.18F) / 0.37F;
            return -0.18F + 1.18F * u * u;
        }
        float u = (t - 0.55F) / 0.45F;
        return (1.0F - u) + 0.14F * (float) Math.sin(u * Math.PI * 2.0F) * (1.0F - u);
    }

    /** 三式姿态：剑从空中劈砍（横斩 / 下劈 / 突刺）。 */
    private static void applyAttackPose(PoseStack ps) {
        float k = attackCurve(attackProgress(), attackType);
        float a = Math.abs(k);
        switch (attackType) {
            case 0 -> {  // 横斩
                ps.translate(-0.62F * (1.0F - k), 0.06F * a, 0.20F * a);
                ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(85.0F - 170.0F * (k + 0.18F) / 1.18F)));
                ps.mulPose(new Quaternionf().rotateY((float) Math.toRadians(28.0F * a)));
            }
            case 1 -> {  // 下劈
                ps.translate(0.0F, 0.60F * (1.0F - k) - 0.22F * k, 0.18F * a);
                ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-85.0F + 165.0F * (k + 0.18F) / 1.18F)));
                ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(14.0F * a)));
            }
            default -> {  // 突刺
                ps.translate(0.0F, 0.0F, -0.88F * k);
                ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-20.0F * k)));
            }
        }
    }

    /** 沿挥砍弧线撒渐变墨痕形成拖尾；冲刺时更密更亮。 */
    private static void spawnSlashParticles(ClientLevel level, LocalPlayer player, int type, float p, boolean sprinting) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
        Vec3 base = eye.add(look.scale(0.80)).add(new Vec3(0.0, -0.30, 0.0));
        int count = sprinting ? 44 : 30;
        for (int i = 0; i < count; i++) {
            float u = i / (count - 1.0F) * Math.min(1.0F, p * 1.4F);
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

    /** 任何玩家输入都能打断抚剑动画。 */
    private static boolean anyInput(Minecraft mc) {
        var o = mc.options;
        return o.keyAttack.isDown() || o.keyUse.isDown() || o.keyJump.isDown()
            || o.keyShift.isDown() || o.keyUp.isDown() || o.keyDown.isDown()
            || o.keyLeft.isDown() || o.keyRight.isDown() || o.keySprint.isDown()
            || o.keyDrop.isDown() || o.keySwapOffhand.isDown();
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Math.max(0.0F, Math.min(1.0F, (x - a) / (b - a)));
        return t * t * (3.0F - 2.0F * t);
    }
}
