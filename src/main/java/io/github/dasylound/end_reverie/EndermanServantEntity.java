package io.github.dasylound.end_reverie;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 末影仆从：全部数值与末影人完全相等（EnderMan.createAttributes()），
 * 蓝色眼睛 + 蓝色粒子（由 FrenziedEndermanPortalMixin 与 EndermanServantEyesLayer 实现）。
 * 攻击所有攻击召唤者的生物，以及召唤者所攻击的生物；可受下蹲左键标记指引前往指定格子。
 */
public class EndermanServantEntity extends EnderMan {

    private static final String OWNER_KEY = "end_reverie_servant_owner";
    private static final String MARK_KEY = "end_reverie_servant_mark";

    private UUID ownerId;
    private BlockPos markPos;
    private int regenTick;

    public EndermanServantEntity(EntityType<? extends EnderMan> type, Level level) {
        super(type, level);
        // 常驻、有名有姓的召唤物
        this.setPersistenceRequired();
        this.setCustomName(Component.translatable("entity.end_reverie.enderman_servant"));
        this.setCustomNameVisible(true);
    }

    /** 数值同末影人，额外 +6 点护甲值。 */
    public static AttributeSupplier.Builder createAttributes() {
        return EnderMan.createAttributes().add(Attributes.ARMOR, 6.0D);
    }

    /** 脱离战斗后也不会自然消失。 */
    @Override
    public void checkDespawn() {}

    /** 攻击命中敌人固定回复 1 点血。 */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit) this.heal(1.0F);
        return hit;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0, 0.0F));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class,
            10, true, false, (living, lvl) -> this.isEnemyOfOwner(living)));
    }

    /** 粒子颜色：普通仆从蓝色，狂暴仆从红色。 */
    public int getAuraColor() {
        return 0x2E9BFF;
    }

    /** 不随机搬走玩家方块。 */
    @Override
    public BlockState getCarriedBlock() {
        return null;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    public UUID getOwnerId() {
        return this.ownerId;
    }

    public boolean isOwnedBy(UUID id) {
        return id != null && id.equals(this.ownerId);
    }

    public void setMarkPos(BlockPos pos) {
        this.markPos = pos == null ? null : pos.immutable();
    }

    public BlockPos getMarkPos() {
        return this.markPos;
    }

    /** 普通仆从：只攻击攻击召唤者的生物，以及召唤者主动攻击过的生物。 */
    protected boolean isEnemyOfOwner(LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive()) return false;
        if (candidate instanceof EndermanServantEntity) return false;
        if (this.ownerId != null && candidate.getUUID().equals(this.ownerId)) return false;
        return EndermanStaffEvents.isOwnerEnemy(this.ownerId, candidate);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        // 每秒回复 5 点血（20 tick）
        if (++this.regenTick >= 20) {
            this.regenTick = 0;
            if (this.getHealth() < this.getMaxHealth()) this.heal(5.0F);
        }
        followMark();
    }

    /** 下蹲左键标记后，引导仆从前往标记格子（远距离以末影人瞬移方式赶路）。 */
    private void followMark() {
        BlockPos mark = this.markPos;
        if (mark == null) return;
        double dx = mark.getX() + 0.5D - this.getX();
        double dz = mark.getZ() + 0.5D - this.getZ();
        double horizontal = Math.hypot(dx, dz);
        if (horizontal <= 1.6D) {
            this.markPos = null;
            return;
        }
        if (horizontal > 18.0D) {
            this.teleportTo(mark.getX() + 0.5D,
                Math.max(this.level().getMinY() + 2, mark.getY() + 1.0D),
                mark.getZ() + 0.5D);
            this.getNavigation().stop();
        } else {
            this.getNavigation().moveTo(mark.getX() + 0.5D, mark.getY(), mark.getZ() + 0.5D, 1.35D);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String ownerRaw = input.getStringOr(OWNER_KEY, "");
        if (ownerRaw.isEmpty()) {
            this.ownerId = null;
        } else {
            try {
                this.ownerId = UUID.fromString(ownerRaw);
            } catch (IllegalArgumentException ignored) {
                this.ownerId = null;
            }
        }
        String raw = input.getStringOr(MARK_KEY, "");
        if (raw.isEmpty()) {
            this.markPos = null;
        } else {
            String[] parts = raw.split(",");
            if (parts.length == 3) {
                try {
                    this.markPos = new BlockPos(Integer.parseInt(parts[0]),
                        Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                } catch (NumberFormatException ignored) {
                    this.markPos = null;
                }
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (this.ownerId != null) output.putString(OWNER_KEY, this.ownerId.toString());
        if (this.markPos != null) {
            output.putString(MARK_KEY,
                this.markPos.getX() + "," + this.markPos.getY() + "," + this.markPos.getZ());
        }
    }
}
