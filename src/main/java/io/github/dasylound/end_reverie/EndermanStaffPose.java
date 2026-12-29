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
 *    applyItemArmTransform，再以握把为轴心平滑前倾 65° 到长矛前指姿态，
 *    手与杖始终留在相机前方，松手平滑回位；
 * 3) 杖首持续汇聚蓝紫末影粒子，与光束发射点重合。
 *
 * 坐标系说明（1.21.11）：RenderHandEvent 的 PoseStack 位于相机空间，
 * 手部基准为 (±0.56, -0.52 - equip*0.6, -0.72)；display translation 在反序列化时 ÷16，
 * 故第一人称握把在手空间为 (±0.0706, -0.0311, 0.1784)， caps 到相机空间即
 * (±0.6306, -0.5511, -0.5416)。绕该点旋转 -65° 后杖轴精确指向 (0,0,-1)，
 * 杖首在 z≈-1.09、杖尾在 z≈-0.46，全部位于近裁剪面之外、视野之内。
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
    /** 从原版 item/handheld 持握姿态前倾到「长矛直指前方」所需绕 X 轴角度。 */
    private static final float SPEAR_TILT_DEGREES = -65.0F;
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
        PoseStack ps = event.getPoseStack();

        // 关键：1.21.11 原版对 isUsingItem() 且 useAnimation=NONE 的物品直接跳到 renderItem，
        // 不做 applyItemArmTransform，物品会贴在相机原点被近裁剪面切掉（表现为「右键武器消失」）。
        // 这里手动补回与原版一致的手部定位，保证手臂与权杖留在正常持握位置。
        if (player.isUsingItem() && used == event.getHand()) {
            ps.translate(side * ARM_X, ARM_Y - equipDrop, ARM_Z);
        }
        if (blend <= 0.001F) return;

        // 平滑曲线：起步与收尾都不突兀
        float eased = blend * blend * (3.0F - 2.0F * blend);
        float gx = side * (ARM_X + GRIP_LOCAL_X);
        float gy = ARM_Y - equipDrop + GRIP_LOCAL_Y;
        float gz = ARM_Z + GRIP_LOCAL_Z;
        float time = (mc.level == null ? 0L : mc.level.getGameTime()) + event.getPartialTick();
        // 极轻的举杖呼吸，不破坏「一直指着前方」的稳定感
        float breath = (float) Math.sin(time * 0.09D) * 0.006F * eased;
        float pitch = (float) Math.sin(time * 0.07D) * 0.35F * eased;

        // 以相机空间的握把为轴心旋转：手掌始终扣在杖柄上，杖首从「正常持武器」平滑前倾成「长矛前指」
        ps.translate(gx, gy + breath, gz);
        ps.mulPose(new Quaternionf().rotateX(
            (float) Math.toRadians(SPEAR_TILT_DEGREES * eased + pitch)));
        ps.translate(-gx, -gy, -gz);
    }
}
