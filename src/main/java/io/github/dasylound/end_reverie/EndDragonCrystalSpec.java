package io.github.dasylound.end_reverie;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 终焉龙晶的数值与形态参数集中定义（不散落在逻辑代码里）。
 * 配方由 data/end_reverie/recipe/end_dragon_crystal.json 数据驱动，
 * 终焉龙晶本身是标准可堆叠物品，可继续作为其它配方的素材。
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
    /** 立方体半边长：30×30×30 范围（循环 -15..14） */
    public static final int CLEAR_HALF_EXTENT = 15;
    /** 根须填充持续 5 秒 */
    public static final int ROOTS_DURATION_SECONDS = 5;
    /** 每秒每个方向填充 2 个方块 */
    public static final int ROOTS_PER_DIRECTION_PER_SECOND = 2;
    /** 填充间隔（tick） */
    public static final int ROOTS_STEP_TICKS = 20;
    /** 根须方块池：黑曜石 / 哭泣的黑曜石 / 末地石 */
    public static final List<Block> ROOT_BLOCKS = List.of(
        Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.END_STONE);
    /** 四周八个水平方向（含斜向） */
    public static final int[] ROOT_DIR_X = {1, 1, 0, -1, -1, -1, 0, 1};
    public static final int[] ROOT_DIR_Z = {0, 1, 1, 1, 0, -1, -1, -1};

    private EndDragonCrystalSpec() {}
}
