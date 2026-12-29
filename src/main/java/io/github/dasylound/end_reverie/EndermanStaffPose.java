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
 *    不再切换模型、也不写 custom_model_data，避免横置长矛模型把武器从手中拽出去；
 * 2) 右键长按光束时，以原版握把位置为轴心，在数帧内平滑前倾 65° 到长矛前指姿态，
 *    松手平滑回位；挥剑与呼吸摆动始终叠加在原版手部动画之上，不生硬跳变；
 * 3) 杖首持续汇聚蓝紫末影粒子，与光束发射点严格重合。
 */
public final class EndermanStaffPose {

    /** 从原版 item/handheld 持握姿态前倾到「长矛直指前方」所需绕 X 轴角度。 */
    private static final float SPEAR_TILT_DEGREES = -65.0F;
    /** 原版 item/handheld（firstperson_righthand）下握把在手部坐标系中的位置：
     *  display translation [1.13,3.2,1.13] 反序列化时 ÷16，再沿杖轴把握把（模型 y≈2）从中心下移 0.375*0.68。 */
    private static final float GRIP_X = 0.0706F;
    private static final float GRIP_Y = -0.0311F;
    private static final float GRIP_Z = 0.1784F;
    /** 进入/退出长矛姿态的平滑速率（约 6 帧到位）。 */
    private static final float BLEND_STEP = 0.16F;

    private static final ColorParticleOption CORE_GLOW =
        ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x8A5CFF);
    private static final ColorParticleOption RIM_GLOW =
        ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x2E9BFF);

    private static float blend = 0.0F;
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

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean active = player != null && mc.level != null && isBeaming(player);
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
        if (blend <= 0.001F) return;
        if (!(event.getItemStack().getItem() instanceof EndermanStaffItem)) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !isBeaming(player)) return;
        InteractionHand used = player.getUsedItemHand();
        if (used != null && used != event.getHand()) return;
        if (used == null && event.getHand() != InteractionHand.MAIN_HAND) return;

        // 平滑曲线：起步与收尾都不突兀
        float eased = blend * blend * (3.0F - 2.0F * blend);
        boolean leftHanded = event.getHand() == InteractionHand.OFF_HAND
            || player.getMainArm() == HumanoidArm.LEFT;
        float gx = leftHanded ? -GRIP_X : GRIP_X;
        float time = (mc.level == null ? 0L : mc.level.getGameTime()) + event.getPartialTick();
        // 极轻的举杖呼吸，不破坏「一直指着前方」的稳定感
        float breath = (float) Math.sin(time * 0.09D) * 0.006F * eased;
        float pitch = (float) Math.sin(time * 0.07D) * 0.35F * eased;

        PoseStack ps = event.getPoseStack();
        // 以握把为轴心旋转：手掌始终扣在杖柄上，杖首从「正常持武器」平滑前倾成「长矛前指」
        ps.translate(gx, GRIP_Y + breath, GRIP_Z);
        ps.mulPose(new Quaternionf().rotateX(
            (float) Math.toRadians(SPEAR_TILT_DEGREES * eased + pitch)));
        ps.translate(-gx, -GRIP_Y, -GRIP_Z);
    }
}
