package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.item.EndermanStaffItem;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import org.joml.Quaternionf;

/**
 * 终焉末地权杖长按姿态的客户端润色（纯视觉，不影响服务端裁决）：
 * 1) 长矛前指模型由 items 定义的 minecraft:using_item 条件切换；
 * 2) 进入/退出长按用 5 帧平滑过渡，稳定后叠加极轻的举枪呼吸摆动；
 * 3) 杖首持续汇聚蓝紫末影粒子，与光束发射点严格重合。
 */
public final class EndermanStaffPose {

    private static final ColorParticleOption CORE_GLOW =
        ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x8A5CFF);
    private static final ColorParticleOption RIM_GLOW =
        ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x2E9BFF);

    private static float blend = 0.0F;
    private static int particlePhase = 0;

    private EndermanStaffPose() {}

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean active = mc.player != null && mc.level != null
            && EndermanStaffNetwork.isBeamHeld()
            && mc.player.getMainHandItem().is(EndReverie.ENDMAN_STAFF.get());
        blend = Math.max(0.0F, Math.min(1.0F, blend + (active ? 0.22F : -0.22F)));
        // 客户端模型数据兜底：对着可交互方块右键时原版不进入 using_item 状态，
        // 用 custom_model_data 让长矛姿态仍与光束严格同步
        if (mc.player != null) {
            ItemStack held = mc.player.getMainHandItem();
            if (held.getItem() instanceof EndermanStaffItem) {
                float wanted = active ? 1.0F : 0.0F;
                CustomModelData prev = held.get(DataComponents.CUSTOM_MODEL_DATA);
                if (prev == null || prev.floats().isEmpty()
                    || Math.abs(prev.floats().getFirst() - wanted) > 0.01F) {
                    CustomModelData base = prev != null ? prev : CustomModelData.EMPTY;
                    held.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(
                        List.of(wanted), base.flags(), base.strings(), base.colors()));
                }
            }
        }
        if (!active || mc.level.getGameTime() % 3L != 0L) return;

        Vec3 muzzle = EndermanStaffAim.muzzle(mc.player, 1.0F);
        particlePhase++;
        for (int i = 0; i < 2; i++) {
            double jitter = (Math.random() - 0.5D) * 0.07D;
            mc.level.addParticle((particlePhase + i) % 2 == 0 ? CORE_GLOW : RIM_GLOW,
                muzzle.x + jitter, muzzle.y + jitter, muzzle.z + jitter,
                0.0D, 0.012D, 0.0D);
        }
    }

    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || blend <= 0.001F) return;
        if (!(event.getItemStack().getItem() instanceof EndermanStaffItem)) return;
        Minecraft mc = Minecraft.getInstance();
        float time = (mc.level == null ? 0L : mc.level.getGameTime()) + event.getPartialTick();
        float breath = (float) Math.sin(time * 0.09D) * 0.008F * blend;
        PoseStack ps = event.getPoseStack();
        // 前推量很小：手仍握在杖上，只把整支长矛送出一点，形成「一直指着前方」的稳定感
        ps.translate(0.0F, breath, -0.055F * blend);
        ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-1.2D * blend)));
    }
}
