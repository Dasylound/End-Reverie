package io.github.dasylound.end_reverie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * 记录已生成的狼人巢穴中心，供下级吸血鬼等系统按距离避让。
 * 由 {@link WerewolfDenPiece} 在模板放置阶段登记，随存档持久化。
 */
public class WerewolfDenRegistry extends SavedData {

    private static final Codec<WerewolfDenRegistry> CODEC = RecordCodecBuilder.create(inst ->
        inst.group(BlockPos.CODEC.listOf().fieldOf("dens").forGetter(r -> r.dens))
            .apply(inst, WerewolfDenRegistry::new)
    );

    public static final SavedDataType<WerewolfDenRegistry> TYPE = new SavedDataType<>(
        "end_reverie_werewolf_dens", WerewolfDenRegistry::new, CODEC,
        DataFixTypes.SAVED_DATA_STRUCTURE_FEATURE_INDICES
    );

    private final List<BlockPos> dens;

    public WerewolfDenRegistry() {
        this(new ArrayList<>());
    }

    private WerewolfDenRegistry(List<BlockPos> dens) {
        this.dens = new ArrayList<>(dens);
    }

    public static WerewolfDenRegistry get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /** 水平方向上到最近狼人巢穴中心的距离；无巢穴时返回 Double.MAX_VALUE */
    public static double distanceToNearestDen(ServerLevel level, int x, int z) {
        double best = Double.MAX_VALUE;
        for (BlockPos den : get(level).dens) {
            double dx = x - den.getX();
            double dz = z - den.getZ();
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d < best) best = d;
        }
        return best;
    }

    /** 登记巢穴中心；同一 32 格范围内不重复登记（模板按区块逐次 postProcess） */
    public void register(BlockPos center) {
        for (BlockPos existing : dens) {
            if (existing.distSqr(center) < 32L * 32L) {
                return;
            }
        }
        dens.add(center.immutable());
        setDirty();
    }
}
