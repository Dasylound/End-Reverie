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
 * 所有视角可见的「六翼」浮空墨均：左右各 3 把如天使翅膀展开。
 * 服务端广播裁决波次后，6 把剑从背后发射、沿各自方向冲刺斩击再回位（天顶剑式）。
 */
public final class MojunFloatingSwordRenderer {
    private static final long WAVE_NANOS = 300_000_000L;
    private static final Map<Integer, Wave> WAVES = new HashMap<>();

    private record Wave(long start, float[] dirs) {}

    private MojunFloatingSwordRenderer() {}

    /** 客户端收到服务端裁决波次。 */
    public static void onWave(MojunNetwork.VerdictWave packet) {
        if (packet.dirs().length == 18) {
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

        for (int i = 0; i < 6; i++) {
            int side = (i % 2 == 0) ? -1 : 1;
            int level = i / 2;
            float bob = (float) Math.sin(age * 0.06 + level * 1.1) * 0.04F;
            float wx = side * (0.55F + 0.30F * level);
            float wy = 1.15F + 0.30F * level + bob;
            float wz = -0.35F - 0.10F * level;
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
            float wing = side * (15.0F + 22.0F * level) * (1.0F - dash);
            ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(wing)));
            ps.mulPose(new Quaternionf().rotateX((float) Math.toRadians(-10.0F + 65.0F * dash)));
            ps.mulPose(new Quaternionf().rotateY((float) Math.toRadians(side * 20.0F * dash)));
            ps.scale(0.62F, 0.62F, 0.62F);
            renderState.submit(ps, event.getNodeCollector(), state.lightCoords, 0, 0);
            ps.popPose();
        }
    }
}
