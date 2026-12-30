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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 终焉根须生长器：从爆炸中心朝四周八个方向按根须状随机蜿蜒贴地生长，
 * 每秒每方向主根推进 2 格，附带侧向分叉与向上结晶尖刺，持续 5 秒。
 * 方块池：黑曜石 / 哭泣的黑曜石 / 末地石；前端坐标写入 NBT，重启后仍可继续生长。
 */
public class EndDragonCrystalRootsEntity extends Entity implements ItemSupplier {
    private static final int DIRECTIONS = 8;
    private static final String CENTER_KEY = "end_reverie_roots_center";
    private static final String TIPS_KEY = "end_reverie_roots_tips";
    private static final String ELAPSED_KEY = "end_reverie_roots_elapsed";

    private BlockPos center = BlockPos.ZERO;
    private final BlockPos[] tips = new BlockPos[DIRECTIONS];
    private int elapsed;
    private int lastPlacedSecond;

    public EndDragonCrystalRootsEntity(EntityType<?> type, Level level) {
        super(type, level);
        resetTips();
    }

    public EndDragonCrystalRootsEntity(Level level, BlockPos center) {
        super(EndReverie.END_DRAGON_CRYSTAL_ROOTS.get(), level);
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
        return EndReverie.END_DRAGON_CRYSTAL.get().getDefaultInstance();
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
        int totalSeconds = EndDragonCrystalSpec.ROOTS_DURATION_SECONDS;
        if (this.elapsed > totalSeconds * EndDragonCrystalSpec.ROOTS_STEP_TICKS) {
            this.discard();
            return;
        }
        int second = (this.elapsed - 1) / EndDragonCrystalSpec.ROOTS_STEP_TICKS + 1;
        if (second <= this.lastPlacedSecond
            || this.elapsed % EndDragonCrystalSpec.ROOTS_STEP_TICKS != 0) return;
        this.lastPlacedSecond = second;
        growOneStep(serverLevel, second);
    }

    private void growOneStep(ServerLevel level, int second) {
        int maxReach = EndDragonCrystalSpec.ROOTS_MAX_REACH;
        int placed = 0;

        for (int d = 0; d < DIRECTIONS; d++) {
            BlockPos tip = this.tips[d];
            int dx = EndDragonCrystalSpec.ROOT_DIR_X[d];
            int dz = EndDragonCrystalSpec.ROOT_DIR_Z[d];
            for (int n = 0; n < EndDragonCrystalSpec.ROOTS_PER_DIRECTION_PER_SECOND; n++) {
                // 根须状：主方向推进 1 格 + 横向随机偏移，贴着坑底/岩壁高度生长
                int side = level.getRandom().nextInt(3) - 1;
                int tx = tip.getX() + dx - dz * side;
                int tz = tip.getZ() + dz + dx * side;
                if (Math.abs(tx - this.center.getX()) > maxReach
                    || Math.abs(tz - this.center.getZ()) > maxReach) continue;

                int groundY = EndDragonCrystalBlast.surfaceBelow(level, tx, tz, this.center.getY() + 2);
                BlockPos main = new BlockPos(tx, groundY, tz);
                if (!EndDragonCrystalBlast.placeRoot(level, main)) continue;
                placed++;
                sparkle(level, main);

                // 侧向分叉：让根须呈分杈蔓延而非笔直一条线
                if (level.getRandom().nextFloat() < EndDragonCrystalSpec.ROOTS_SIDE_BRANCH_CHANCE) {
                    int branchSide = level.getRandom().nextBoolean() ? 1 : -1;
                    int bx = tx - dz * branchSide;
                    int bz = tz + dx * branchSide;
                    if (Math.abs(bx - this.center.getX()) <= maxReach
                        && Math.abs(bz - this.center.getZ()) <= maxReach) {
                        int by = EndDragonCrystalBlast.surfaceBelow(level, bx, bz, this.center.getY() + 2);
                        if (EndDragonCrystalBlast.placeRoot(level, new BlockPos(bx, by, bz))) {
                            placed++;
                        }
                    }
                }

                // 向上结晶尖刺：黑曜石岩脊隆起
                if (level.getRandom().nextFloat() < EndDragonCrystalSpec.ROOTS_SPIKE_CHANCE) {
                    int h = 1 + level.getRandom().nextInt(EndDragonCrystalSpec.ROOTS_SPIKE_HEIGHT);
                    for (int i = 1; i <= h; i++) {
                        if (!EndDragonCrystalBlast.placeRoot(level, main.above(i))) break;
                        placed++;
                    }
                }

                this.tips[d] = main;
                tip = main;
            }
        }

        level.playSound(null, this.center.getX(), this.center.getY(), this.center.getZ(),
            SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0F, 0.62F + second * 0.035F);
        EndReverie.logInfo("[EndDragonCrystal] roots second " + second + "/"
            + EndDragonCrystalSpec.ROOTS_DURATION_SECONDS + ", placed=" + placed);
    }

    private static void sparkle(ServerLevel level, BlockPos pos) {
        level.sendParticles(ParticleTypes.PORTAL,
            pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
            4, 0.25D, 0.25D, 0.25D, 0.02D);
        level.sendParticles(ParticleTypes.END_ROD,
            pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
            2, 0.2D, 0.2D, 0.2D, 0.01D);
    }
}
