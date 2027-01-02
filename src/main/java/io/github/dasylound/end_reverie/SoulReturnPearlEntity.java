package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.Set;

/**
 * 回魂末影珠的投掷物：正常受重力飞行的末影珠，命中方块/生物或飞行超时后，
 * 把仍在世的投掷者传送回其上次死亡点（支持跨维度）；随后自身消散。
 * 因掉出世界之外（坠落虚空）死亡的，传送到坠落点最近的地表上。
 */
public class SoulReturnPearlEntity extends ThrowableItemProjectile {

    /** 最长飞行刻数：即使扔向天空/虚空没有命中，也会在此时触发回魂 */
    private static final int MAX_FLIGHT_TICKS = 40;

    private int age;
    private boolean triggered;

    public SoulReturnPearlEntity(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
    }

    public SoulReturnPearlEntity(Level level, LivingEntity owner, ItemStack stack) {
        super(EndReverie.SOUL_RETURN_PEARL_ENTITY.get(), owner, level, stack);
    }

    @Override
    protected Item getDefaultItem() {
        // 注册对象在连入不含该物品的服务器后会变成 not present，这里安全取值，避免崩客户端
        return EndReverie.SOUL_RETURN_ENDER_PEARL.isPresent()
            ? EndReverie.SOUL_RETURN_ENDER_PEARL.get() : Items.AIR;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            // 飞行拖尾：紫色末影粒子 + 少量反向传送门粒子
            this.level().addParticle(ParticleTypes.PORTAL,
                this.getX(), this.getY(), this.getZ(),
                (this.level().getRandom().nextDouble() - 0.5D) * 0.3D,
                (this.level().getRandom().nextDouble() - 0.5D) * 0.3D,
                (this.level().getRandom().nextDouble() - 0.5D) * 0.3D);
            return;
        }
        if (++this.age >= MAX_FLIGHT_TICKS && !this.triggered) {
            if (this.level() instanceof ServerLevel serverLevel) {
                this.returnOwnerToDeathPoint(serverLevel);
            }
            this.discard();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (this.level() instanceof ServerLevel serverLevel) {
            this.returnOwnerToDeathPoint(serverLevel);
        }
    }

    /** 触发回魂：把投掷者送到其上次死亡点 */
    private void returnOwnerToDeathPoint(ServerLevel currentLevel) {
        if (this.triggered) {
            return;
        }
        this.triggered = true;
        Entity owner = this.getOwner();
        if (!(owner instanceof ServerPlayer player) || !player.isAlive()) {
            this.discard();
            return;
        }
        Optional<GlobalPos> death = player.getLastDeathLocation();
        if (death.isEmpty()) {
            player.displayClientMessage(Component
                .translatable("message.end_reverie.soul_return_pearl.no_death")
                .withStyle(ChatFormatting.RED), true);
            this.discard();
            return;
        }
        ResourceKey<Level> deathDimension = death.get().dimension();
        ServerLevel targetLevel = currentLevel.getServer().getLevel(deathDimension);
        if (targetLevel == null) {
            player.displayClientMessage(Component
                .translatable("message.end_reverie.soul_return_pearl.no_dimension")
                .withStyle(ChatFormatting.RED), true);
            this.discard();
            return;
        }

        // 掉出世界之外（坠落虚空）死亡：死亡点本身在虚空里，传回坠落点附近最近的地表
        BlockPos origin = death.get().pos();
        Vec3 arrival = origin.getY() < targetLevel.getMinY()
            ? findSurfaceArrivalSpot(targetLevel, origin)
            : findArrivalSpot(targetLevel, origin);

        // 出发地：末影粒子 + 瞬移音效
        currentLevel.sendParticles(ParticleTypes.PORTAL,
            player.getX(), player.getY() + 1.0D, player.getZ(),
            48, 0.4D, 0.6D, 0.4D, 0.25D);
        currentLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.8F);

        player.teleportTo(targetLevel, arrival.x, arrival.y, arrival.z, Set.of(),
            player.getYRot(), player.getXRot(), false);
        player.resetFallDistance();

        // 落点（死亡点）：更密的粒子 + 瞬移音效
        targetLevel.sendParticles(ParticleTypes.PORTAL,
            arrival.x, arrival.y + 1.0D, arrival.z,
            64, 0.5D, 0.8D, 0.5D, 0.35D);
        targetLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
            arrival.x, arrival.y + 1.0D, arrival.z,
            24, 0.35D, 0.6D, 0.35D, 0.06D);
        targetLevel.playSound(null, arrival.x, arrival.y, arrival.z,
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        this.discard();
    }

    /**
     * 在死亡点附近寻找可站立的落点：优先正上方/死亡点本身所在列，
     * 再向四周扩散搜 2 格；要求脚部与头部两格无碰撞、不是岩浆。
     */
    private static Vec3 findArrivalSpot(ServerLevel level, BlockPos origin) {
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (int radius = 0; radius <= 2; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    int bx = origin.getX() + dx;
                    int bz = origin.getZ() + dz;
                    for (int y = origin.getY() + 4; y >= origin.getY() - 4; y--) {
                        probe.set(bx, y, bz);
                        if (isOpenSpace(level, probe) && isOpenSpace(level, probe.above())) {
                            return new Vec3(bx + 0.5D, y + 0.05D, bz + 0.5D);
                        }
                    }
                }
            }
        }
        // 兜底：直接回到记录点
        return new Vec3(origin.getX() + 0.5D, origin.getY() + 0.1D, origin.getZ() + 0.5D);
    }

    /**
     * 掉出世界之外（坠落虚空）死亡时的落点：以坠落点（死亡点 x/z，虚空下落横向漂移极小）
     * 为中心螺旋向外搜索最近一块真实地表，站到地表之上；整列无地形（虚空列）时跳过继续向外找。
     */
    private static Vec3 findSurfaceArrivalSpot(ServerLevel level, BlockPos origin) {
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (int radius = 0; radius <= 8; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    int bx = origin.getX() + dx;
                    int bz = origin.getZ() + dz;
                    int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz);
                    if (y <= level.getMinY()) {
                        continue; // 整列虚空
                    }
                    probe.set(bx, y, bz);
                    if (isOpenSpace(level, probe) && isOpenSpace(level, probe.above())) {
                        return new Vec3(bx + 0.5D, y + 0.05D, bz + 0.5D);
                    }
                }
            }
        }
        // 兜底：找不到任何地表时按普通死亡点逻辑处理
        return findArrivalSpot(level, origin);
    }

    private static boolean isOpenSpace(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.getFluidState().isEmpty() && state.getFluidState().is(FluidTags.LAVA)) {
            return false;
        }
        return state.getCollisionShape(level, pos).isEmpty();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("FlightAge", this.age);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.age = input.getIntOr("FlightAge", 0);
    }
}
