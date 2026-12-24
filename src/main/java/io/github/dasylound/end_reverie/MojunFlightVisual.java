package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

/**
 * 御剑飞行的客户端视觉同步（所有旁观者可见）：
 * 1) 接收服务端广播的飞行状态，记录起飞/降落过渡时间；
 * 2) 飞行中剑尖偶尔掠过细小银光，脚下剑身与轮廓始终清晰可见；
 * 3) 第一人称在视野下方补画一截脚踏的飞剑；
 * 4) 手持墨均的隐藏由 MojunFlightHandMixin 在渲染层完成，背包图标不受影响。
 * 脚下水平飞剑本体与起落弧线动画由 MojunFloatingSwordRenderer 在实体渲染时绘制。
 */
public final class MojunFlightVisual {
    /** 起飞 / 降落弧线动画时长（纳秒）。 */
    public static final long TRANSITION_NANOS = 380_000_000L;

    /** 仅保留极稀疏的银亮星点点缀剑尖，绝不用黑色粒子糊住脚下的剑。 */
    private static final DustParticleOptions GLINT_TRAIL = new DustParticleOptions(0xE6EDFF, 0.25F);

    private record Mark(boolean flying, long changedAt) {}

    private static final Map<Integer, Mark> MARKS = new HashMap<>();

    /** 当前正在渲染的实体状态与玩家，供第三人称手持层精准隐藏御剑者的墨均。 */
    private static Object renderedState;
    private static Player renderedEntity;

    private MojunFlightVisual() {}

    /** 在实体渲染开始前锁定当前渲染状态与御剑玩家，供手持层与脚下飞剑使用。 */
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?, ?> event) {
        renderedState = event.getState();
        renderedEntity = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var state = event.getState();
        Player nearest = null;
        double best = 4.0; // 2 格内，容忍飞行插值差
        for (Player player : mc.level.players()) {
            if (!isVisualizing(player)) continue;
            double d = player.distanceToSqr(state.x, state.y, state.z);
            if (d < best) {
                best = d;
                nearest = player;
            }
        }
        renderedEntity = nearest;
    }

    /** 当前 RenderLivingEvent.Post 对应的御剑玩家（按渲染状态对象比对）。 */
    public static Player renderedPlayerFor(Object state) {
        return state == renderedState ? renderedEntity : null;
    }

    /** 世界里是否有玩家正在御剑（含起落过渡）。 */
    public static boolean isAnyVisualizing() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        for (Player player : mc.level.players()) {
            if (isVisualizing(player)) return true;
        }
        return false;
    }

    /** 第三人称手持层是否应隐藏当前正在渲染的墨均。 */
    public static boolean shouldHideHeldForRendered(Object state) {
        return state == renderedState && isAnyVisualizing();
    }

    public static void onFlightState(MojunNetwork.FlightState msg) {
        // 服务端每 20 tick 续报一次，只有状态真正变化时才重置过渡时间，避免起飞动画反复重播
        Mark prev = MARKS.get(msg.playerId());
        if (prev == null || prev.flying() != msg.flying()) {
            MARKS.put(msg.playerId(), new Mark(msg.flying(), System.nanoTime()));
        }
    }

    public static Mark mark(Player player) {
        return MARKS.get(player.getId());
    }

    public static boolean isFlying(Player player) {
        Mark mark = MARKS.get(player.getId());
        return mark != null && mark.flying();
    }

    /** 是否处于飞行或降落的过渡动画中（此时手中剑保持隐藏、脚下剑仍可见）。 */
    public static boolean isVisualizing(Player player) {
        Mark mark = MARKS.get(player.getId());
        return mark != null && (mark.flying() || System.nanoTime() - mark.changedAt() < TRANSITION_NANOS);
    }

    /** 脚下飞剑的显现程度 0..1：起飞时 0→1，降落时 1→0。 */
    public static float appearProgress(Player player) {
        Mark mark = MARKS.get(player.getId());
        if (mark == null) return 0.0F;
        float t = clamp((float) ((System.nanoTime() - mark.changedAt()) / (double) TRANSITION_NANOS), 0.0F, 1.0F);
        return mark.flying() ? t : 1.0F - t;
    }

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            MARKS.clear();
            return;
        }
        long now = System.nanoTime();
        MARKS.entrySet().removeIf(e ->
            level.getEntity(e.getKey()) == null
                || (!e.getValue().flying() && now - e.getValue().changedAt() >= TRANSITION_NANOS));

        for (Player player : level.players()) {
            if (isFlying(player)) {
                spawnTrail(level, player);
            }
        }
    }

    /** 剑尖偶尔掠过一颗细小银光，不遮挡脚下剑身轮廓。 */
    private static void spawnTrail(ClientLevel level, Player player) {
        if (player.level().getGameTime() % 4 != 0) return;
        Vec3 forward = horizontalForward(player);
        Vec3 tip = player.position().add(forward.scale(0.95));
        level.addParticle(GLINT_TRAIL,
            tip.x + (Math.random() - 0.5) * 0.16,
            tip.y - 0.02 + (Math.random() - 0.5) * 0.08,
            tip.z + (Math.random() - 0.5) * 0.16,
            forward.x * 0.08, 0.01, forward.z * 0.08);
    }

    public static Vec3 horizontalForward(Player player) {
        float yaw = (float) Math.toRadians(player.getYRot());
        Vec3 f = new Vec3(-Mth.sin(yaw), 0.0, Math.cos(yaw));
        return f.lengthSqr() > 1.0E-6 ? f.normalize() : new Vec3(0.0, 0.0, 1.0);
    }

    /** 第一人称：手中墨均已由 Mixin 摘掉，在视野下方补画一截水平飞剑表示脚下踏剑。 */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getItemStack().getItem() instanceof MojunItem)) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !isFlying(player)) return;
        float appear = appearProgress(player);
        if (appear <= 0.0F) return;

        ItemStackRenderState renderState = new ItemStackRenderState();
        // 与脚下飞剑保持同一套 FIXED 上下文与朝向，仅恢复上一版数值
        mc.getItemModelResolver().updateForNonLiving(
            renderState, EndReverie.MOJUN.get().getDefaultInstance(),
            ItemDisplayContext.FIXED, player);
        if (renderState.isEmpty()) return;

        float age = (float) (System.nanoTime() / 1_000_000_000.0) * 20.0F;
        float bob = (float) Math.sin(age * 0.14F) * 0.012F;
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(0.18F, -0.75F + bob * appear, -0.55F);
        ps.mulPose(new Quaternionf().rotateY((float) Math.toRadians(-20.0F)));
        ps.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(45.0F)));
        ps.mulPose(new Quaternionf().rotateX((float) Math.sin(age * 0.10F) * 0.05F));
        float scale = 0.80F * appear;
        ps.scale(scale, scale, scale);
        renderState.submit(ps, event.getNodeCollector(), event.getPackedLight(), 0, 0);
        ps.popPose();
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
