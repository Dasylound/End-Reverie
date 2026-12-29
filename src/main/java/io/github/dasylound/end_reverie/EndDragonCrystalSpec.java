package io.github.dasylound.end_reverie;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 终焉龙晶的数值与形态参数集中定义（不散落在逻辑代码里）。
 * 配方由 data/end_reverie/recipe/end_dragon_crystal.json 数据驱动，
 * 终焉龙晶本身是标准可堆叠物品，可继续作为其它配方的素材。
 * 格式化终焉龙晶为创造栏专属纪念素材，无生存配方。
 */
public final class EndDragonCrystalSpec {
    /** 投掷后引爆延迟：3 秒 */
    public static final int FUSE_TICKS = 60;
    /** 原版末影水晶爆炸威力（EndCrystal.hurtServer 实测 6.0F） */
    public static final float END_CRYSTAL_POWER = 6.0F;
    /** 五倍末影水晶爆炸伤害 */
    public static final float DAMAGE_MULTIPLIER = 5.0F;
    /** 满伤 = 6.0F * 2 * 5 = 60 点（30 颗心） */
    public static final float BLAST_DAMAGE = END_CRYSTAL_POWER * 2.0F * DAMAGE_MULTIPLIER;
    /** 伤害判定立方体半边长：30×30×30 */
    public static final int DAMAGE_HALF_EXTENT = 15;
    /** 原版爆炸引擎威力：由原版射线破坏生成天然不规整弹坑（约 30 格直径） */
    public static final float BLAST_POWER = 15.0F;
    /** 坑底结晶铺层半径（水平） */
    public static final int FLOOR_RADIUS = 14;
    /** 坑底每个位置铺设结晶块的概率 */
    public static final float FLOOR_COVER_CHANCE = 0.62F;
    /** 坑底结晶向上再隆起尖刺的概率 */
    public static final float FLOOR_SPIKE_CHANCE = 0.30F;
    /** 坑底隆起最大额外高度 */
    public static final int FLOOR_SPIKE_HEIGHT = 2;
    /** 根须填充持续 5 秒 */
    public static final int ROOTS_DURATION_SECONDS = 5;
    /** 每秒每个方向主根推进 2 个方块 */
    public static final int ROOTS_PER_DIRECTION_PER_SECOND = 2;
    /** 填充间隔（tick） */
    public static final int ROOTS_STEP_TICKS = 20;
    /** 根须水平最大延伸距离 */
    public static final int ROOTS_MAX_REACH = 18;
    /** 每步产生侧向分叉枝的概率 */
    public static final float ROOTS_SIDE_BRANCH_CHANCE = 0.80F;
    /** 每步向上隆起结晶尖刺的概率 */
    public static final float ROOTS_SPIKE_CHANCE = 0.70F;
    /** 根须尖刺最大高度 */
    public static final int ROOTS_SPIKE_HEIGHT = 2;
    /** 根须方块池：黑曜石 / 哭泣的黑曜石 / 末地石 */
    public static final List<Block> ROOT_BLOCKS = List.of(
        Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.END_STONE);
    /** 四周八个水平方向（含斜向） */
    public static final int[] ROOT_DIR_X = {1, 1, 0, -1, -1, -1, 0, 1};
    public static final int[] ROOT_DIR_Z = {0, 1, 1, 1, 0, -1, -1, -1};

    private EndDragonCrystalSpec() {}
}
