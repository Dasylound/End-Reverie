package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.client.event.RenderLivingEvent;
import org.joml.Quaternionf;

/**
 * 所有视角可见的浮空墨均：在实体渲染后提交一把悬浮的剑，
 * 由该玩家 swingTime 驱动空中劈砍姿态（服务端攻击会广播 swing）。
 */
public final class MojunFloatingSwordRenderer {
    private MojunFloatingSwordRenderer() {}

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void onRenderLiving(RenderLivingEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var state = event.getState();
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

        ItemStackRenderState renderState = new ItemStackRenderState();
        mc.getItemModelResolver().updateForNonLiving(
            renderState, owner.getMainHandItem(), ItemDisplayContext.FIXED, owner);
        if (renderState.isEmpty()) return;

        float swing = owner.swingTime > 0 ? (6.0F - owner.swingTime) / 6.0F : 0.0F;
        float arc = (float) Math.sin(swing * Math.PI);
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        // 悬浮于身前偏上；攻击时从空中下劈
        ps.translate(0.35F + 0.25F * arc, 1.45F + 0.35F * (1.0F - arc) - 0.25F * arc, -0.45F - 0.35F * arc);
        ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(20.0F - 90.0F * arc)));
        ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-15.0F + 55.0F * arc)));
        ps.scale(0.75F, 0.75F, 0.75F);
        renderState.submit(ps, event.getNodeCollector(), state.lightCoords, 0, 0);
        ps.popPose();
    }
}
