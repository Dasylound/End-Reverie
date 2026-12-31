package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 格式化终焉龙晶根须生长器：第一版原样复刻——
 * 从爆炸中心朝四周八个方向按根须状随机蜿蜒生长，
 * 每秒每方向填充 2 个方块（黑曜石 / 哭泣的黑曜石 / 末地石），持续 5 秒。
 * 8 个方向的前端坐标写入 NBT，重启后仍可继续生长。
 */
public class FormattedDragonCrystalRootsEntity extends Entity implements ItemSupplier {
    private static final int DIRECTIONS = 8;
    private static final String CENTER_KEY = "end_reverie_roots_center";
    private static final String TIPS_KEY = "end_reverie_roots_tips";
    private static final String ELAPSED_KEY = "end_reverie_roots_elapsed";

    private BlockPos center = BlockPos.ZERO;
    private final BlockPos[] tips = new BlockPos[DIRECTIONS];
    private int elapsed;
    private int lastPlacedSecond;

    public FormattedDragonCrystalRootsEntity(EntityType<?> type, Level level) {
        super(type, level);
        resetTips();
    }

    public FormattedDragonCrystalRootsEntity(Level level, BlockPos center) {
        super(EndReverie.FORMATTED_END_DRAGON_CRYSTAL_ROOTS.get(), level);
        this.center = center.immutable();
        resetTips();
    }

    private void resetTips() {
        for (int i = 0; i < DIRECTIONS; i++) {
            this.tips[i] = this.center;
        }
    }

    @Override
    public ItemStack getItem() {
        return EndReverie.FORMATTED_END_DRAGON_CRYSTAL.get().getDefaultInstance();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        String raw = input.getStringOr(CENTER_KEY, "");
        this.center = parsePos(raw, this.center);
        String tipRaw = input.getStringOr(TIPS_KEY, "");
        String[] parts = tipRaw.isEmpty() ? new String[0] : tipRaw.split(";");
        for (int i = 0; i < DIRECTIONS; i++) {
            this.tips[i] = i < parts.length ? parsePos(parts[i], this.center) : this.center;
        }
        this.elapsed = input.getIntOr(ELAPSED_KEY, 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putString(CENTER_KEY, formatPos(this.center));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < DIRECTIONS; i++) {
            if (i > 0) sb.append(';');
            sb.append(formatPos(this.tips[i]));
        }
        output.putString(TIPS_KEY, sb.toString());
        output.putInt(ELAPSED_KEY, this.elapsed);
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private static BlockPos parsePos(String raw, BlockPos fallback) {
        String[] parts = raw.split(",");
        if (parts.length != 3) return fallback;
        try {
            return new BlockPos(Integer.parseInt(parts[0]),
                Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        if (!(this.level() instanceof ServerLevel serverLevel)) return;

        this.elapsed++;
        int totalSeconds = FormattedDragonCrystalSpec.ROOTS_DURATION_SECONDS;
        if (this.elapsed > totalSeconds * FormattedDragonCrystalSpec.ROOTS_STEP_TICKS) {
            this.discard();
            return;
        }
        int second = (this.elapsed - 1) / FormattedDragonCrystalSpec.ROOTS_STEP_TICKS + 1;
        if (second <= this.lastPlacedSecond
            || this.elapsed % FormattedDragonCrystalSpec.ROOTS_STEP_TICKS != 0) return;
        this.lastPlacedSecond = second;
        growOneStep(serverLevel, second);
    }

    private void growOneStep(ServerLevel level, int second) {
        int half = FormattedDragonCrystalSpec.CLEAR_HALF_EXTENT;
        int minY = level.getMinY() + 1;
        int maxY = level.getMaxY() - 1;
        int maxReach = half + 3;

        for (int d = 0; d < DIRECTIONS; d++) {
            BlockPos tip = this.tips[d];
            int dx = FormattedDragonCrystalSpec.ROOT_DIR_X[d];
            int dz = FormattedDragonCrystalSpec.ROOT_DIR_Z[d];
            for (int n = 0; n < FormattedDragonCrystalSpec.ROOTS_PER_DIRECTION_PER_SECOND; n++) {
                // 根须状：主方向推进 2 格，横向随机偏移 -1..1，高度随机起伏 -1..1
                int side = level.getRandom().nextInt(3) - 1;
                int dy = level.getRandom().nextInt(3) - 1;
                BlockPos target = new BlockPos(
                    tip.getX() + dx * 2 - dz * side,
                    tip.getY() + dy,
                    tip.getZ() + dz * 2 + dx * side);
                if (Math.abs(target.getX() - this.center.getX()) > maxReach
                    || Math.abs(target.getZ() - this.center.getZ()) > maxReach
                    || target.getY() < minY || target.getY() > maxY) continue;

                BlockState state = level.getBlockState(target);
                if (!state.isAir() && !state.canBeReplaced()) continue;

                Block block = FormattedDragonCrystalSpec.ROOT_BLOCKS.get(
                    level.getRandom().nextInt(FormattedDragonCrystalSpec.ROOT_BLOCKS.size()));
                level.setBlock(target, block.defaultBlockState(), 3);
                this.tips[d] = target;
                level.sendParticles(ParticleTypes.PORTAL,
                    target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D,
                    4, 0.25D, 0.25D, 0.25D, 0.02D);
                level.sendParticles(ParticleTypes.END_ROD,
                    target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D,
                    2, 0.2D, 0.2D, 0.2D, 0.01D);
            }
        }
        level.playSound(null, this.center.getX(), this.center.getY(), this.center.getZ(),
            SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.7F, 0.65F + second * 0.03F);
        EndReverie.logInfo("[FormattedDragonCrystal] roots second " + second + "/"
            + FormattedDragonCrystalSpec.ROOTS_DURATION_SECONDS);
    }
}
