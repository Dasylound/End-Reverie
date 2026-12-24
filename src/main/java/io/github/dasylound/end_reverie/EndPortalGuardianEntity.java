package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** 末影守门人：激活末地传送门时现身的四格高 Boss。 */
public class EndPortalGuardianEntity extends Monster {

    private static final String PORTAL_KEY = "GuardianPortalCorner";
    private static final int ATTACKS_PER_SLAM = 3;
    private static final float ATTACK_DAMAGE = 10.0F;

    private int attacksSinceSlam;

    public EndPortalGuardianEntity(EntityType<EndPortalGuardianEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 300.0)
            .add(Attributes.ARMOR, 10.0)
            .add(Attributes.ATTACK_DAMAGE, 10.0)
            .add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.FOLLOW_RANGE, 48.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        // 铁傀儡式近战攻击模组（近战 + 抬手击飞），配基础游荡与仇恨
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0, 0.0F));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }

    /** 铁傀儡 doHurtTarget 的节奏：广播攻击事件 → 固定 10 伤害 → 上抛击飞 → 攻击音效 */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        level.broadcastEntityEvent(this, (byte) 4);
        boolean hit = target.hurtServer(level, this.damageSources().mobAttack(this), ATTACK_DAMAGE);
        if (hit) {
            double resist = target instanceof LivingEntity living
                ? living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) : 0.0D;
            double scale = Math.max(0.0D, 1.0D - resist);
            target.setDeltaMovement(target.getDeltaMovement().add(0.0D, 0.4D * scale, 0.0D));
            target.hurtMarked = true;
            if (++this.attacksSinceSlam >= ATTACKS_PER_SLAM) {
                this.attacksSinceSlam = 0;
                this.slam(level);
            }
        }
        this.playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 1.0F);
        return hit;
    }

    /** 每三次攻击后固定踩地：5×5 内玩家击飞 + 10 伤害 + 主手武器掉地 */
    private void slam(ServerLevel level) {
        AABB area = new AABB(this.getX() - 2.5D, this.getY() - 1.0D, this.getZ() - 2.5D,
            this.getX() + 2.5D, this.getY() + 4.0D, this.getZ() + 2.5D);
        for (Player player : level.getEntitiesOfClass(Player.class, area)) {
            player.hurtServer(level, this.damageSources().mobAttack(this), ATTACK_DAMAGE);
            player.setDeltaMovement((player.getX() - this.getX()) * 0.25D, 0.9D,
                (player.getZ() - this.getZ()) * 0.25D);
            player.hurtMarked = true;
            ItemStack weapon = player.getMainHandItem();
            if (!weapon.isEmpty()) {
                player.spawnAtLocation(level, weapon.copy());
                player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            }
        }
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.0F, 0.6F);
    }

    /** 3×3 传送门区域左上角，击败后由 GuardianEvents 用来开门 */
    public void setPortalCorner(BlockPos corner) {
        this.getPersistentData().putLong(PORTAL_KEY, corner.asLong());
    }

    public BlockPos getPortalCorner() {
        CompoundTag data = this.getPersistentData();
        if (!data.contains(PORTAL_KEY)) {
            return null;
        }
        return BlockPos.of(data.getLongOr(PORTAL_KEY, 0L));
    }
}
