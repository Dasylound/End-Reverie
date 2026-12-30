package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * 末狱亘古之炉方块实体：只存待烧原料、烧炼模式与龙息点火进度。
 * 普通燃料一律无效，必须用龙息瓶点火；每瓶龙息烧 1 个原料，
 * 40 tick 后产出对应锭：粗地狱铁 → 龙息铁锭；生龙鳞锭 → 龙鳞锭。
 */
public class AncientNetherFurnaceBlockEntity extends BlockEntity {
    public static final int SMELT_TICKS = 40;
    public static final int MODE_NETHER_IRON = 0;
    public static final int MODE_DRAGON_SCALE = 1;

    private static final String TAG_RAW = "raw_nether_iron";
    private static final String TAG_LIT = "dragon_breath_ticks";
    private static final String TAG_OWNER = "dragon_breath_owner";
    private static final String TAG_MODE = "dragon_breath_mode";

    private int rawCount = 0;
    private int litTicks = 0;
    private int mode = MODE_NETHER_IRON;
    private UUID owner = null;

    public AncientNetherFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.ANCIENT_NETHER_FURNACE_BE.get(), pos, state);
    }

    /** 返回该原料对应的烧炼模式，非本炉原料返回 -1。 */
    public static int modeOf(ItemStack stack) {
        if (stack.is(EndReverie.RAW_NETHER_IRON.get())) return MODE_NETHER_IRON;
        if (stack.is(EndReverie.RAW_DRAGON_SCALE_INGOT.get())) return MODE_DRAGON_SCALE;
        return -1;
    }

    private static Item rawItem(int mode) {
        return mode == MODE_DRAGON_SCALE
            ? EndReverie.RAW_DRAGON_SCALE_INGOT.get() : EndReverie.RAW_NETHER_IRON.get();
    }

    private static Item productItem(int mode) {
        return mode == MODE_DRAGON_SCALE
            ? EndReverie.DRAGON_SCALE_INGOT.get() : EndReverie.DRAGON_BREATH_IRON_INGOT.get();
    }

    public int getMode() { return mode; }
    public boolean hasRaw() { return rawCount > 0; }
    public int getRawCount() { return rawCount; }
    public boolean isBurning() { return litTicks > 0; }
    public boolean canAcceptRaw() { return rawCount < 64; }

    public void addRaw(int count, int newMode) {
        if (rawCount == 0) mode = newMode;
        rawCount = Math.min(64, rawCount + count);
        setChanged();
    }

    /** 消耗 1 瓶龙息与 1 个原料，点火开始烧炼。 */
    public boolean igniteWithDragonBreath(UUID playerId) {
        if (litTicks > 0 || rawCount <= 0) return false;
        rawCount--;
        litTicks = SMELT_TICKS;
        owner = playerId;
        setChanged();
        return true;
    }

    public static void tick(ServerLevel level, BlockPos pos, BlockState state,
                            AncientNetherFurnaceBlockEntity be) {
        if (be.litTicks <= 0) return;
        if (--be.litTicks > 0) {
            if (be.litTicks % 8 == 0) {
                level.sendParticles(ParticleTypes.PORTAL,
                    pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5,
                    4, 0.18, 0.25, 0.18, 0.01);
            }
            return;
        }
        int productMode = be.mode;
        level.setBlock(pos, state.setValue(AncientNetherFurnaceBlock.LIT, false), 3);
        ItemStack ingot = new ItemStack(productItem(productMode));
        Player player = be.owner == null ? null : level.getPlayerByUUID(be.owner);
        if (player != null && player.isAlive() && player.getInventory().add(ingot)) {
            ingot = ItemStack.EMPTY;
        }
        if (!ingot.isEmpty()) {
            ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, ingot);
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
        }
        level.sendParticles(ParticleTypes.PORTAL,
            pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5,
            24, 0.28, 0.35, 0.28, 0.02);
        be.owner = null;
        if (be.rawCount == 0) be.mode = MODE_NETHER_IRON;
        be.setChanged();
    }

    /** 破坏炉子时不吞掉炉内原料与正在烧炼的产物。 */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return;
        if (rawCount > 0) {
            server.addFreshEntity(new ItemEntity(server, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                new ItemStack(rawItem(mode), rawCount)));
        }
        if (litTicks > 0) {
            server.addFreshEntity(new ItemEntity(server, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                new ItemStack(productItem(mode))));
        }
        rawCount = 0;
        litTicks = 0;
        mode = MODE_NETHER_IRON;
        owner = null;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt(TAG_RAW, rawCount);
        output.putInt(TAG_LIT, litTicks);
        output.putInt(TAG_MODE, mode);
        if (owner != null) output.putString(TAG_OWNER, owner.toString());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        rawCount = input.getIntOr(TAG_RAW, 0);
        litTicks = input.getIntOr(TAG_LIT, 0);
        mode = input.getIntOr(TAG_MODE, MODE_NETHER_IRON);
        String id = input.getStringOr(TAG_OWNER, "");
        owner = id.isEmpty() ? null : UUID.fromString(id);
    }
}
