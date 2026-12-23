package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.client.event.RenderLivingEvent;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

/**
 * 单侧「羽翼」浮空墨均：左侧 3 把剑沿一条弧线斜向展开，带呼吸浮动。
 * 服务端广播裁决波次后，3 把剑从背后发射、沿各自方向冲刺斩击再回位（天顶剑式）。
 */
public final class MojunFloatingSwordRenderer {
    private static final int SWORDS = 3;
    private static final long WAVE_NANOS = 300_000_000L;
    private static final Map<Integer, Wave> WAVES = new HashMap<>();

    private record Wave(long start, float[] dirs) {}

    private MojunFloatingSwordRenderer() {}

    public static void onWave(MojunNetwork.VerdictWave packet) {
        if (packet.dirs().length == SWORDS * 3) {
            WAVES.put(packet.ownerId(), new Wave(System.nanoTime(), packet.dirs()));
        }
    }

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

        Wave wave = WAVES.get(owner.getId());
        float wp = 0.0F;
        if (wave != null) {
            long elapsed = System.nanoTime() - wave.start();
            if (elapsed >= WAVE_NANOS) WAVES.remove(owner.getId());
            else wp = (float) (elapsed / (double) WAVE_NANOS);
        }
        float dash = wave != null && wp > 0.0F ? (float) Math.sin(wp * Math.PI) : 0.0F;
        float age = state.ageInTicks;
        PoseStack ps = event.getPoseStack();

        for (int i = 0; i < SWORDS; i++) {
            float t = i / (float) (SWORDS - 1);           // 0..1 沿翼弧
            float bob = (float) Math.sin(age * 0.06 + i * 1.1) * 0.04F;
            // 单侧弧线：越往外越高越后，三把依次倾斜成羽翼弧度
            float wx = -(0.42F + 0.62F * t);
            float wy = 1.02F + 0.52F * t + 0.10F * (float) Math.sin(t * Math.PI) + bob;
            float wz = -0.30F - 0.30F * t;
            float dx = 0.0F, dy = 0.0F, dz = 0.0F;
            if (dash > 0.0F) {
                float[] dirs = wave.dirs();
                dx = dirs[i * 3];
                dy = dirs[i * 3 + 1];
                dz = dirs[i * 3 + 2];
            }
            ps.pushPose();
            ps.translate(wx + dx * 3.2F * dash,
                wy + dy * 3.2F * dash,
                wz + dz * 3.2F * dash);
            float tilt = (14.0F + 34.0F * t) * (1.0F - dash);   // 递增倾斜，更有弧度
            ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(-tilt)));
            ps.mulPose(new Quaternionf().rotateY((float) Math.toRadians(-12.0F * t + 20.0F * dash)));
            ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-10.0F + 65.0F * dash)));
            ps.scale(0.62F, 0.62F, 0.62F);
            renderState.submit(ps, event.getNodeCollector(), state.lightCoords, 0, 0);
            ps.popPose();
        }
    }
}
