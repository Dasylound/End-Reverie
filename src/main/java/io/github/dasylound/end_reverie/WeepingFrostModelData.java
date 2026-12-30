package io.github.dasylound.end_reverie;

/**
 * 「恸哭吧，霜天中的小世界。」模型几何数据（由 {@code Temp/gen_weeping_frost_model.py} 从桌面
 * bbmodel 自动生成，请勿手改；改模型请改 bbmodel 后重新生成）。
 *
 * <p>坐标全部使用模型单位（0..16，Y 向上，与 Blockbench / 原版模型 JSON 一致），渲染时再乘 1/16
 * 换算到物品模型空间。{@code dir}：0=down 1=up 2=north 3=south 4=west 5=east。
 */
final class WeepingFrostModelData {
    static final int TEXTURE_COUNT = 4;
    /** 中央冰蓝色大方块是第 0 个部件，其余 11 个是周围的小方块（金边 / 蓝色冰晶碎片）。 */
    static final int CORE_PART = 0;
    static final float CORE_X = 9F;
    static final float CORE_Y = 16F;
    static final float CORE_Z = 9F;
    /** 整个模型的包围盒（用于确定雾气/冰晶的挂点）。 */
    static final float MIN_X = 6F, MIN_Y = 10F, MIN_Z = 6F;
    static final float MAX_X = 16F, MAX_Y = 22F, MAX_Z = 12F;

    static final class Face {
        final int dir, tex;
        final float u0, v0, u1, v1; // 贴图 UV（0..16 单位）

        Face(int dir, int tex, float u0, float v0, float u1, float v1) {
            this.dir = dir; this.tex = tex; this.u0 = u0; this.v0 = v0; this.u1 = u1; this.v1 = v1;
        }
    }

    static final class Part {
        final float x0, y0, z0, x1, y1, z1;   // 未旋转的方块范围
        final float cx, cy, cz;               // 方块中心（自转/公转的基准点）
        final boolean hasRotation;            // 模型自带的旋转（欧拉角 x/y/z，角度制，绕 origin）
        final float rotX, rotY, rotZ;
        final float orgX, orgY, orgZ;
        final Face[] faces;

        Part(float x0, float y0, float z0, float x1, float y1, float z1,
             float rotX, float rotY, float rotZ, float orgX, float orgY, float orgZ, Face[] faces) {
            this.x0 = x0; this.y0 = y0; this.z0 = z0; this.x1 = x1; this.y1 = y1; this.z1 = z1;
            this.cx = (x0 + x1) * 0.5F; this.cy = (y0 + y1) * 0.5F; this.cz = (z0 + z1) * 0.5F;
            this.hasRotation = rotX != 0.0F || rotY != 0.0F || rotZ != 0.0F;
            this.rotX = rotX; this.rotY = rotY; this.rotZ = rotZ;
            this.orgX = orgX; this.orgY = orgY; this.orgZ = orgZ;
            this.faces = faces;
        }
    }

    static final Part[] PARTS = {
        // 0: 中央冰蓝色大方块
        new Part(6F, 13F, 6F, 12F, 19F, 12F, 0F, 0F, 0F, 0F, 0F, 0F, new Face[]{
            new Face(0, 0, 6F, 0F, 9F, 3F), new Face(1, 0, 0F, 6F, 3F, 9F),
            new Face(2, 0, 0F, 0F, 3F, 3F), new Face(3, 0, 3F, 0F, 6F, 3F),
            new Face(4, 0, 3F, 3F, 6F, 6F), new Face(5, 0, 0F, 3F, 3F, 6F)
        }),
        // 1: 小方块
        new Part(14F, 16F, 8F, 16F, 18F, 10F, 0F, 0F, 0F, 0F, 0F, 0F, new Face[]{
            new Face(0, 1, 4F, 0F, 6F, 2F), new Face(1, 1, 0F, 4F, 2F, 6F),
            new Face(2, 1, 0F, 0F, 2F, 2F), new Face(3, 1, 2F, 0F, 4F, 2F),
            new Face(4, 1, 2F, 2F, 4F, 4F), new Face(5, 1, 0F, 2F, 2F, 4F)
        }),
        // 2: 小方块
        new Part(13F, 14F, 8F, 15F, 16F, 10F, 0F, 0F, 0F, 0F, 0F, 0F, new Face[]{
            new Face(0, 2, 4F, 0F, 6F, 2F), new Face(1, 2, 0F, 4F, 2F, 6F),
            new Face(2, 2, 0F, 0F, 2F, 2F), new Face(3, 2, 2F, 0F, 4F, 2F),
            new Face(4, 2, 2F, 2F, 4F, 4F), new Face(5, 2, 0F, 2F, 2F, 4F)
        }),
        // 3: 小方块
        new Part(14F, 12F, 9F, 15F, 14F, 10F, 0F, 0F, 0F, 0F, 0F, 0F, new Face[]{
            new Face(0, 2, 4F, 0F, 6F, 2F), new Face(1, 2, 0F, 4F, 2F, 6F),
            new Face(2, 2, 0F, 0F, 2F, 2F), new Face(3, 2, 2F, 0F, 4F, 2F),
            new Face(4, 2, 2F, 2F, 4F, 4F), new Face(5, 2, 0F, 2F, 2F, 4F)
        }),
        // 4: 小方块
        new Part(13F, 11F, 9F, 14F, 12F, 10F, 0F, 0F, 0F, 0F, 0F, 0F, new Face[]{
            new Face(0, 2, 4F, 0F, 6F, 2F), new Face(1, 2, 0F, 4F, 2F, 6F),
            new Face(2, 2, 0F, 0F, 2F, 2F), new Face(3, 2, 2F, 0F, 4F, 2F),
            new Face(4, 2, 2F, 2F, 4F, 4F), new Face(5, 2, 0F, 2F, 2F, 4F)
        }),
        // 5: 小方块
        new Part(12F, 10F, 9F, 13F, 12F, 10F, 127.5F, -90F, 180F, 12F, 10F, 9F, new Face[]{
            new Face(0, 2, 4F, 0F, 6F, 2F), new Face(1, 2, 0F, 4F, 2F, 6F),
            new Face(2, 2, 0F, 0F, 2F, 2F), new Face(3, 2, 2F, 0F, 4F, 2F),
            new Face(4, 2, 2F, 2F, 4F, 4F), new Face(5, 2, 0F, 2F, 2F, 4F)
        }),
        // 6: 小方块
        new Part(10F, 11F, 9F, 11F, 13F, 10F, 67.5F, -90F, 180F, 10F, 11F, 9F, new Face[]{
            new Face(0, 2, 4F, 0F, 6F, 2F), new Face(1, 2, 0F, 4F, 2F, 6F),
            new Face(2, 2, 0F, 0F, 2F, 2F), new Face(3, 2, 2F, 0F, 4F, 2F),
            new Face(4, 2, 2F, 2F, 4F, 4F), new Face(5, 2, 0F, 2F, 2F, 4F)
        }),
        // 7: 小方块
        new Part(11F, 10F, 9F, 12F, 11F, 10F, 0F, 0F, -20F, 11F, 10F, 9F, new Face[]{
            new Face(0, 2, 4F, 0F, 6F, 2F), new Face(1, 2, 0F, 4F, 2F, 6F),
            new Face(2, 2, 0F, 0F, 2F, 2F), new Face(3, 2, 2F, 0F, 4F, 2F),
            new Face(4, 2, 2F, 2F, 4F, 4F), new Face(5, 2, 0F, 2F, 2F, 4F)
        }),
        // 8: 小方块
        new Part(13F, 18F, 8F, 15F, 20F, 10F, 0F, 0F, 0F, 0F, 0F, 0F, new Face[]{
            new Face(0, 3, 4F, 0F, 6F, 2F), new Face(1, 3, 0F, 4F, 2F, 6F),
            new Face(2, 3, 0F, 0F, 2F, 2F), new Face(3, 3, 2F, 0F, 4F, 2F),
            new Face(4, 3, 2F, 2F, 4F, 4F), new Face(5, 3, 0F, 2F, 2F, 4F)
        }),
        // 9: 小方块
        new Part(13F, 19F, 8F, 14F, 21F, 9F, 0F, 0F, 37.5F, 13F, 19F, 8F, new Face[]{
            new Face(0, 3, 4F, 0F, 6F, 2F), new Face(1, 3, 0F, 4F, 2F, 6F),
            new Face(2, 3, 0F, 0F, 2F, 2F), new Face(3, 3, 2F, 0F, 4F, 2F),
            new Face(4, 3, 2F, 2F, 4F, 4F), new Face(5, 3, 0F, 2F, 2F, 4F)
        }),
        // 10: 小方块
        new Part(12F, 20F, 8F, 13F, 22F, 9F, 0F, 0F, 75F, 12F, 20F, 8F, new Face[]{
            new Face(0, 3, 4F, 0F, 6F, 2F), new Face(1, 3, 0F, 4F, 2F, 6F),
            new Face(2, 3, 0F, 0F, 2F, 2F), new Face(3, 3, 2F, 0F, 4F, 2F),
            new Face(4, 3, 2F, 2F, 4F, 4F), new Face(5, 3, 0F, 2F, 2F, 4F)
        }),
        // 11: 小方块
        new Part(10F, 20F, 8F, 11F, 21F, 9F, 0F, 0F, 42.5F, 10F, 20F, 8F, new Face[]{
            new Face(0, 2, 4F, 0F, 6F, 2F), new Face(1, 2, 0F, 4F, 2F, 6F),
            new Face(2, 2, 0F, 0F, 2F, 2F), new Face(3, 2, 2F, 0F, 4F, 2F),
            new Face(4, 2, 2F, 2F, 4F, 4F), new Face(5, 2, 0F, 2F, 2F, 4F)
        }),
    };

    private WeepingFrostModelData() {
    }
}
