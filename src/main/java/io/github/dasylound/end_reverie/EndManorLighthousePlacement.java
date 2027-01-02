package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;

/**
 * 末地庄园灯塔的候选网格：与 {@link EndManorStructure} 完全相同的 random_spread 候选区块
 * （相同 spacing / separation / salt / spread_type，因此候选区块一一对应、同生同灭），
 * 只是 {@link #getLocatePos(ChunkPos)} 把 /locate 返回的坐标从庄园锚点平移到灯塔模块中心，
 * 这样 {@code /locate structure end_reverie:end_manor_lighthouse} 会直接指向这一座庄园的灯塔。
 */
public class EndManorLighthousePlacement extends RandomSpreadStructurePlacement {
    public static final MapCodec<EndManorLighthousePlacement> CODEC =
        RecordCodecBuilder.mapCodec(inst -> placementCodec(inst)
            .and(inst.group(
                com.mojang.serialization.Codec.intRange(0, 4096).fieldOf("spacing")
                    .forGetter(RandomSpreadStructurePlacement::spacing),
                com.mojang.serialization.Codec.intRange(0, 4096).fieldOf("separation")
                    .forGetter(RandomSpreadStructurePlacement::separation),
                RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR)
                    .forGetter(RandomSpreadStructurePlacement::spreadType)))
            .apply(inst, EndManorLighthousePlacement::new));

    public static final StructurePlacementType<EndManorLighthousePlacement> TYPE = () -> CODEC;

    public EndManorLighthousePlacement(Vec3i locateOffset,
                                       StructurePlacement.FrequencyReductionMethod frequencyReductionMethod,
                                       float frequency, int salt,
                                       Optional<StructurePlacement.ExclusionZone> exclusionZone,
                                       int spacing, int separation, RandomSpreadType spreadType) {
        super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone, spacing, separation, spreadType);
    }

    @Override
    public BlockPos getLocatePos(ChunkPos chunkPos) {
        // 庄园锚点 = 候选区块左上角；灯塔模块中心相对锚点的偏移取自庄园数据（模块 "lighthouse"）
        EndManorData.Module lighthouse = EndManorData.module("lighthouse");
        int dx = lighthouse == null ? 104 : lighthouse.cx();
        int dz = lighthouse == null ? 0 : lighthouse.cz();
        Vec3i offset = locateOffset();
        return new BlockPos(
            chunkPos.getMinBlockX() + dx + offset.getX(),
            offset.getY(),
            chunkPos.getMinBlockZ() + dz + offset.getZ());
    }

    @Override
    public StructurePlacementType<?> type() {
        return TYPE;
    }
}
