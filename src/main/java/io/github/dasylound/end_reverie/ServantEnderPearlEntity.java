package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * 末影仆从 / 末影狂暴仆从投出的末影珍珠：外观就是原版末影珍珠，
 * 命中敌人造成「投掷者普攻伤害的一半」，绝不触发任何传送。
 *
 * <p>刻意不使用 {@code DamageSources.thrown}：该伤害源带 IS_PROJECTILE 标签，
 * 原版 {@code EnderMan.hurtServer} 会循环调用 teleport() 闪避投射物；
 * 这里改用 mobAttack，既保证伤害数值就是普攻的一半（不绕过护甲），也不触发瞬移。
 * 本类不调用任何 teleport / connection.teleport，也不会把投掷者送到落点。
 */
public class ServantEnderPearlEntity extends ThrowableItemProjectile {

    private static final String DAMAGE_KEY = "end_reverie_servant_pearl_damage";

    /** 发射瞬间快照：末影仆从 3.5 点、末影狂暴仆从 7 点（各自普攻 7 / 14 的一半）。 */
    private float damage;
    private int age;

    public ServantEnderPearlEntity(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
    }

    public ServantEnderPearlEntity(EntityType<? extends ThrowableItemProjectile> type,
                                   EndermanServantEntity shooter, Level level, float damage) {
        super(type, shooter, level, new ItemStack(Items.ENDER_PEARL));
        this.damage = damage;
    }

    @Override
    protected Item getDefaultItem() {
        return Items.ENDER_PEARL;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity hit = result.getEntity();
        Entity shooter = this.getOwner();
        if (!this.level().isClientSide() && shooter instanceof EndermanServantEntity servant
            && hit instanceof LivingEntity living && living.isAlive()
            && hit != shooter && servant.isPearlEnemy(living) && this.damage > 0.0F) {
            ServerLevel level = (ServerLevel) this.level();
            living.hurtServer(level, level.damageSources().mobAttack(servant), this.damage);
            level.sendParticles(ParticleTypes.PORTAL,
                living.getX(), living.getY() + 1.0D, living.getZ(),
                18, 0.35D, 0.5D, 0.35D, 0.04D);
            level.playSound(null, living.getX(), living.getY(), living.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.45F, 1.5F);
        }
        // 命中即消失：没有落点传送、没有原地留仆从、没有末影珍珠的摔落伤害
        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        this.discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (++this.age >= 80) {
            this.discard();
            return;
        }
        if (this.level().isClientSide()) {
            this.level().addParticle(ParticleTypes.PORTAL,
                this.getX(), this.getY(), this.getZ(),
                (this.level().getRandom().nextDouble() - 0.5D) * 0.25D,
                (this.level().getRandom().nextDouble() - 0.5D) * 0.25D,
                (this.level().getRandom().nextDouble() - 0.5D) * 0.25D);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putFloat(DAMAGE_KEY, this.damage);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.damage = input.getFloatOr(DAMAGE_KEY, 0.0F);
    }
}
