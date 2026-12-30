package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.item.EndermanStaffItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import org.joml.Quaternionf;

/**
 * 终焉末地权杖的第一人称持握动画（纯视觉，不影响服务端裁决）：
 * 1) 平时完全沿用原版 item/handheld 的持握显示、走路摆动与挥剑动画，像拿正常武器一样；
 *    不切换模型、也不写 custom_model_data；
 * 2) 右键长按光束时，先补回原版对 useAnimation=NONE 物品跳过的手部定位
 *    applyItemArmTransform，再完成一次「回拉蓄力 → 长矛突刺 → 前伸持矛」的动作：
 *    手臂连杖沿视线前送约 0.30~0.40 格，杖尖压至水平略下，始终指着准星方向；
 *    同时以握把为轴平滑放大至 1.40 倍，抵消长杖由竖持转为前指时的透视缩短；
 *    松手平滑回位；
 * 3) 杖首持续汇聚蓝紫末影粒子，与光束发射点重合。
 *
 * 坐标系说明（1.21.11）：RenderHandEvent 的 PoseStack 位于相机空间，
 * 手部基准为 (±0.56, -0.52 - equip*0.6, -0.72)；display translation 在反序列化时 ÷16，
 * 故第一人称握把在手空间为 (±0.0706, -0.0311, 0.1784)，相机空间为
 * (±0.6306, -0.5511 - equip*0.6, -0.5416)。绕该点旋转 -78° 并前送 0.30 格后，
 * 杖首在 z≈-1.38、杖尾在 z≈-0.75，全部位于近裁剪面之外、视野之内。
 */
public final class EndermanStaffPose {

    /** 原版 applyItemArmTransform 的手部基准（单位：格）。 */
    private static final float ARM_X = 0.56F;
    private static final float ARM_Y = -0.52F;
    private static final float ARM_Z = -0.72F;
    /** 握把相对手部基准的偏移：display translation [1.13,3.2,1.13] ÷16，杖柄 y≈2。 */
    private static final float GRIP_LOCAL_X = 0.0706F;
    private static final float GRIP_LOCAL_Y = -0.0311F;
    private static final float GRIP_LOCAL_Z = 0.1784F;
    /** 稳定持矛姿态相对原版持握的绕 X 轴前倾角与放大倍数（握把为轴，抵消前指透视缩短）。 */
    private static final float SPEAR_TILT_DEGREES = -78.0F;
    private static final float SPEAR_SCALE = 1.40F;
    /** 突刺动作各阶段的位移（+Z 后拉，-Z 前刺，单位：格）与角度过冲（度）。 */
    private static final float CHARGE_BACK = 0.08F;
    private static final float THRUST_PEAK = -0.40F;
    private static final float THRUST_HOLD = -0.30F;
    private static final float CHARGE_PITCH = 10.0F;
    private static final float OVERSHOOT_PITCH = -10.0F;
    private static final float T_CHARGE_END = 0.09F;
    private static final float T_THRUST_END = 0.26F;
    private static final float T_SETTLE_END = 0.42F;
    /** 进入/退出长矛姿态的平滑速率（约 6 帧到位）。 */
    private static final float BLEND_STEP = 0.16F;

    private static final ColorParticleOption CORE_GLOW =
        ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x8A5CFF);
    private static final ColorParticleOption RIM_GLOW =
        ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x2E9BFF);

    private static float blend = 0.0F;
    private static boolean wasActive = false;
    private static long beamStartMs = 0L;
    private static int particlePhase = 0;

    private EndermanStaffPose() {}

    private static boolean isHeldStaff(LocalPlayer player, InteractionHand hand) {
        if (player == null) return false;
        return player.getItemInHand(hand).is(EndReverie.ENDMAN_STAFF.get());
    }

    private static boolean isBeaming(LocalPlayer player) {
        if (player == null || !EndermanStaffNetwork.isBeamHeld()) return false;
        InteractionHand used = player.getUsedItemHand();
        if (used != null) return isHeldStaff(player, used);
        return isHeldStaff(player, InteractionHand.MAIN_HAND)
            || isHeldStaff(player, InteractionHand.OFF_HAND);
    }

    private static float smooth(float u) {
        u = Math.max(0.0F, Math.min(1.0F, u));
        return u * u * (3.0F - 2.0F * u);
    }

    /** 突刺曲线：返回 [前送位移, 角度过冲]，全部以秒为时间轴。 */
    private static float[] thrustCurve(float elapsed) {
        if (elapsed < T_CHARGE_END) {
            float u = smooth(elapsed / T_CHARGE_END);
            return new float[] { CHARGE_BACK * u, CHARGE_PITCH * u };
        }
        if (elapsed < T_THRUST_END) {
            float u = smooth((elapsed - T_CHARGE_END) / (T_THRUST_END - T_CHARGE_END));
            return new float[] {
                CHARGE_BACK + (THRUST_PEAK - CHARGE_BACK) * u,
                CHARGE_PITCH + (OVERSHOOT_PITCH - CHARGE_PITCH) * u
            };
        }
        if (elapsed < T_SETTLE_END) {
            float u = smooth((elapsed - T_THRUST_END) / (T_SETTLE_END - T_THRUST_END));
            return new float[] {
                THRUST_PEAK + (THRUST_HOLD - THRUST_PEAK) * u,
                OVERSHOOT_PITCH * (1.0F - u)
            };
        }
        return new float[] { THRUST_HOLD, 0.0F };
    }

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean active = player != null && mc.level != null && isBeaming(player);
        if (active && !wasActive) beamStartMs = System.currentTimeMillis();
        wasActive = active;
        blend = Math.max(0.0F, Math.min(1.0F, blend + (active ? BLEND_STEP : -BLEND_STEP)));
        if (!active || mc.level.getGameTime() % 3L != 0L) return;

        Vec3 muzzle = EndermanStaffAim.muzzle(player, 1.0F);
        particlePhase++;
        for (int i = 0; i < 2; i++) {
            double jitter = (Math.random() - 0.5D) * 0.07D;
            mc.level.addParticle((particlePhase + i) % 2 == 0 ? CORE_GLOW : RIM_GLOW,
                muzzle.x + jitter, muzzle.y + jitter, muzzle.z + jitter,
                0.0D, 0.012D, 0.0D);
        }
    }

    public static void onRenderHand(RenderHandEvent event) {
        if (!(event.getItemStack().getItem() instanceof EndermanStaffItem)) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !isBeaming(player)) return;
        InteractionHand used = player.getUsedItemHand();
        if (used != null && used != event.getHand()) return;
        if (used == null && event.getHand() != InteractionHand.MAIN_HAND) return;

        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND
            ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float equipDrop = event.getEquipProgress() * 0.6F;
        float elapsed = (System.currentTimeMillis() - beamStartMs) / 1000.0F;
        float[] motion = thrustCurve(Math.max(0.0F, elapsed));
        float thrust = motion[0] * blend;
        float overshoot = motion[1] * blend;
        PoseStack ps = event.getPoseStack();

        // 关键：1.21.11 原版对 isUsingItem() 且 useAnimation=NONE 的物品直接跳到 renderItem，
        // 不做 applyItemArmTransform，物品会贴在相机原点被近裁剪面切掉（表现为「右键武器消失」）。
        // 这里手动补回与原版一致的手部定位，并沿视线加入突刺前送。
        if (player.isUsingItem() && used == event.getHand()) {
            ps.translate(side * ARM_X, ARM_Y - equipDrop, ARM_Z + thrust);
        }
        if (blend <= 0.001F) return;

        float eased = blend * blend * (3.0F - 2.0F * blend);
        float gx = side * (ARM_X + GRIP_LOCAL_X);
        float gy = ARM_Y - equipDrop + GRIP_LOCAL_Y;
        float gz = ARM_Z + thrust + GRIP_LOCAL_Z;
        float time = (mc.level == null ? 0L : mc.level.getGameTime()) + event.getPartialTick();
        // 极轻的举杖呼吸，不破坏「一直指着前方」的稳定感
        float breath = (float) Math.sin(time * 0.09D) * 0.006F * eased;
        float pitch = (float) Math.sin(time * 0.07D) * 0.35F * eased;

        // 以相机空间的握把为轴心缩放并旋转：手掌始终扣在杖柄上，杖首从「正常持武器」刺成「长矛前指」
        float scale = 1.0F + (SPEAR_SCALE - 1.0F) * eased;
        ps.translate(gx, gy + breath, gz);
        ps.scale(scale, scale, scale);
        ps.mulPose(new Quaternionf().rotateX(
            (float) Math.toRadians(SPEAR_TILT_DEGREES * eased + overshoot + pitch)));
        ps.translate(-gx, -gy, -gz);
    }
}
