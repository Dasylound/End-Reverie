package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.phys.AABB;

/**
 * 末影龙碰撞箱布局：让各部位判定箱贴合 {@link DragonMeshFactory} 重铸、并在渲染时整体放大 2 倍的模型。
 * 数值按静息姿态下模型几何经渲染变换（根节点偏移 z=-48、y≈-29.6 单位，再乘 2 并叠加 translate(0,0,1)）换算成
 * 相对末影龙实体坐标的格数：lateral 右向偏移、vertical 竖直中心、forward 前向偏移。
 */
public final class DragonHitboxLayout {

    private DragonHitboxLayout() {}

    // 与 EnderDragon.getSubEntities() 顺序一致：0 头 1 颈 2 躯干 3~5 尾 6 翼1 7 翼2
    private static final int HEAD = 0, NECK = 1, BODY = 2, TAIL1 = 3, WING1 = 6;

    private static final float[] WIDTH    = {4.4F, 4.4F, 6.0F, 4.6F, 4.6F, 4.6F, 12.0F, 12.0F};
    private static final float[] HEIGHT   = {2.6F, 2.1F, 3.6F, 1.9F, 1.9F, 1.9F, 2.0F, 2.0F};
    private static final float[] LATERAL  = {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 8.6F, -8.6F};
    private static final float[] VERTICAL = {4.25F, 4.25F, 4.6F, 5.55F, 5.55F, 5.55F, 6.4F, 6.4F};
    private static final float[] FORWARD  = {13.4F, 8.6F, 1.0F, -6.0F, -10.6F, -15.2F, 0.0F, 0.0F};

    /** 按部件名（EnderDragonPart 传入的名称）返回自定义判定箱 {宽, 高}；未定义返回 null */
    public static float[] sizeFor(String partName) {
        return switch (partName) {
            case "head" -> new float[] {WIDTH[HEAD], HEIGHT[HEAD]};
            case "neck" -> new float[] {WIDTH[NECK], HEIGHT[NECK]};
            case "body" -> new float[] {WIDTH[BODY], HEIGHT[BODY]};
            case "tail" -> new float[] {WIDTH[TAIL1], HEIGHT[TAIL1]};
            case "wing" -> new float[] {WIDTH[WING1], HEIGHT[WING1]};
            default -> null;
        };
    }

    /** 原版各部位判定箱 {宽, 高}，顺序同 WIDTH/HEIGHT */
    private static final float[] VANILLA_WIDTH  = {1.0F, 3.0F, 5.0F, 2.0F, 2.0F, 2.0F, 4.0F, 4.0F};
    private static final float[] VANILLA_HEIGHT = {1.0F, 3.0F, 3.0F, 2.0F, 2.0F, 2.0F, 4.0F, 4.0F};

    /**
     * 撞墙判定（checkWalls）专用：把放大的各部判定箱收回原版尺寸，
     * 只保留攻击命中箱变大，避免巨龙飞过黑曜石柱 / 岛屿时因为大判定箱过早触发撞墙减速、扣血或破坏周围方块。
     */
    public static AABB wallCheckBox(AABB box) {
        double w = box.getXsize();
        double h = box.getYsize();
        int match = -1;
        for (int i = 0; i < WIDTH.length; i++) {
            if (Math.abs(w - WIDTH[i]) < 0.05D && Math.abs(h - HEIGHT[i]) < 0.05D) {
                match = i;
                break;
            }
        }
        if (match < 0) return box;
        double cx = (box.minX + box.maxX) * 0.5D;
        double cy = (box.minY + box.maxY) * 0.5D;
        double cz = (box.minZ + box.maxZ) * 0.5D;
        double hw = VANILLA_WIDTH[match] * 0.5D;
        double hh = VANILLA_HEIGHT[match] * 0.5D;
        return new AABB(cx - hw, cy - hh, cz - hw, cx + hw, cy + hh, cz + hw);
    }

    /** 将指定部件摆到贴合模型的位置（替代原版 tickPart） */
    public static void place(EnderDragon dragon, EnderDragonPart part,
                             double fallbackDx, double fallbackDy, double fallbackDz) {
        EnderDragonPart[] parts = dragon.getSubEntities();
        int index = -1;
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] == part) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            part.setPos(dragon.getX() + fallbackDx, dragon.getY() + fallbackDy, dragon.getZ() + fallbackDz);
            return;
        }

        double yaw = dragon.getYRot() * Math.PI / 180.0;
        double sinYaw = Math.sin(yaw);
        double cosYaw = Math.cos(yaw);
        // 渲染时整体俯仰：由 10 格高度差 * 10 度（与原版头部坐标系一致）
        double pitch = (dragon.flightHistory.get(5).y() - dragon.flightHistory.get(10).y()) * 10.0 * Math.PI / 180.0;
        double sinP = Math.sin(pitch);
        double cosP = Math.cos(pitch);

        double lateral = LATERAL[index];
        double forward = FORWARD[index];
        double vertical = VERTICAL[index];
        // 绕实体原点做俯仰旋转
        double v = vertical * cosP + forward * sinP;
        double f = forward * cosP - vertical * sinP;

        double x = dragon.getX() + cosYaw * lateral + sinYaw * f;
        double z = dragon.getZ() + sinYaw * lateral - cosYaw * f;
        double y = dragon.getY() + v - part.getBbHeight() * 0.5D;
        part.setPos(x, y, z);
    }
}
