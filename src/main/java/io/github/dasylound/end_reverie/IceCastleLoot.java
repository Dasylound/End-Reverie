package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.HashSet;
import java.util.Set;

/**
 * 冰雪城堡奖励箱：在城堡里原本空无一物的房间里放置带战利品表的箱子
 * （战利品表 {@code end_reverie:chests/ice_castle_reward}，可能开出附魔书、银锭/铁锭/金锭/钻石/绿宝石/瑟瑟、
 * 蓝冰、霜降石角、银/金/锁链盔甲、银/金工具、雪球、空灵南瓜、山黛青、金粒、唱片、玻璃、原版药水、金苹果等）。
 *
 * <p>放置点均为模板坐标（对照 ice_castle.nbt 逐格核验：脚下为平滑石英地面、箱位及上方为空气），
 * 分布在四处空房间内，箱口朝房间内侧：
 * <ul>
 *   <li>左翼殿内室（x 6..20, z 78..98）：四角各 1 个，北墙两只朝南、南墙两只朝北；</li>
 *   <li>右翼殿内室（x 68..82, z 78..98）：与左翼对称，四角各 1 个；</li>
 *   <li>正门通道东西两侧的小侧室（x 26..29 / 59..62, z 64..69）：各 1 个，背靠北墙朝南。</li>
 * </ul>
 * 共 10 个。新生成区块由 {@link IceCastlePiece#postProcess} 在放置模板后调用
 * {@link #placeDuringWorldGen}；旧存档已生成的城堡由 {@link #retrofit} 在玩家进入城堡范围时补齐
 * （只处理已加载区块、只放在空气格，绝不覆盖玩家放的方块或已有箱子）。
 */
public final class IceCastleLoot {

    /** 奖励箱战利品表 */
    public static final ResourceKey<LootTable> REWARD_TABLE =
        ResourceKey.create(Registries.LOOT_TABLE, EndReverie.id("chests/ice_castle_reward"));

    /** 模板坐标下的箱子位置与朝向（front 面朝的方向为箱口方向） */
    private record Spot(int x, int y, int z, Direction facing) {}

    private static final Spot[] SPOTS = {
        // 左翼殿内室四角
        new Spot(6, 10, 78, Direction.SOUTH),
        new Spot(20, 10, 78, Direction.SOUTH),
        new Spot(6, 10, 98, Direction.NORTH),
        new Spot(20, 10, 98, Direction.NORTH),
        // 右翼殿内室四角
        new Spot(68, 10, 78, Direction.SOUTH),
        new Spot(82, 10, 78, Direction.SOUTH),
        new Spot(68, 10, 98, Direction.NORTH),
        new Spot(82, 10, 98, Direction.NORTH),
        // 正门东西侧室
        new Spot(27, 10, 64, Direction.SOUTH),
        new Spot(61, 10, 64, Direction.SOUTH),
    };

    /** 本次服务端生命周期内已补齐奖励箱的城堡（维度 + 原点） */
    private static final Set<String> RETROFITTED = new HashSet<>();

    private IceCastleLoot() {}

    // ==================== 世界生成时放置（区块生成工作线程，WorldGenLevel 安全读写） ====================

    /** 在新生成的冰雪城堡空房间里放奖励箱；只处理落在当前区块包围盒 chunkBox 内的位置 */
    public static void placeDuringWorldGen(WorldGenLevel level, BlockPos origin, BoundingBox chunkBox) {
        for (Spot s : SPOTS) {
            BlockPos pos = origin.offset(s.x, s.y, s.z);
            if (!chunkBox.isInside(pos)) {
                continue;
            }
            if (!canPlaceAt(level, pos)) {
                continue;
            }
            level.setBlock(pos, chestState(s.facing), 2);
            RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos, REWARD_TABLE);
        }
    }

    // ==================== 旧存档补齐（服务端主线程，只改已加载区块） ====================

    /**
     * 为旧存档里已生成的冰雪城堡补齐奖励箱。origin 为城堡模板最小角。
     * 每次只处理已加载区块；若仍有位置所在区块未加载则返回 false，之后玩家再靠近时继续补齐。
     * 箱位已有箱子（已放过或玩家自己放的）或不是空气（玩家改建过）时跳过，不覆盖。
     */
    public static boolean retrofit(ServerLevel level, BlockPos origin) {
        String key = level.dimension().identifier() + "@" + origin.asLong();
        if (RETROFITTED.contains(key)) {
            return true;
        }
        boolean allLoaded = true;
        int placed = 0;
        for (Spot s : SPOTS) {
            BlockPos pos = origin.offset(s.x, s.y, s.z);
            if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                allLoaded = false;
                continue;
            }
            BlockState current = level.getBlockState(pos);
            if (current.is(Blocks.CHEST)) {
                continue;
            }
            if (!canPlaceAt(level, pos)) {
                continue;
            }
            level.setBlock(pos, chestState(s.facing), 3);
            RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos, REWARD_TABLE);
            placed++;
        }
        if (allLoaded) {
            RETROFITTED.add(key);
        }
        if (placed > 0) {
            EndReverie.logInfo("[End-Reverie] 为已生成的冰雪城堡空房间补齐奖励箱：" + placed + " 个（" + origin + "）");
        }
        return allLoaded;
    }

    private static BlockState chestState(Direction facing) {
        return Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing);
    }

    /** 箱位及上方一格是空气、脚下是可站立的实心方块（非空气、非流体、非可替换方块） */
    private static boolean canPlaceAt(WorldGenLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        return !below.isAir() && below.getFluidState().isEmpty() && below.isSolidRender();
    }
}
