package io.github.dasylound.end_reverie;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 末影狂暴仆从：蓝眼末影人外形 + 红色粒子；
 * 生命值为末影人的 1.5 倍（40 × 1.5 = 60），伤害为末影人的两倍（7 × 2 = 14）。
 * 主动攻击身边所有「非玩家、非和平生物、非玩家宠物、非玩家召唤物」的其余单位。
 */
public class FrenziedEndermanServantEntity extends EndermanServantEntity {

    public FrenziedEndermanServantEntity(EntityType<? extends EnderMan> type, Level level) {
        super(type, level);
        this.setCustomName(Component.translatable("entity.end_reverie.frenzied_enderman_servant"));
        this.setCustomNameVisible(true);
    }

    /** 继承普通仆从的 +6 护甲，再叠 1.5 倍血与 2 倍伤害。 */
    public static AttributeSupplier.Builder createAttributes() {
        return EndermanServantEntity.createAttributes()
            .add(Attributes.MAX_HEALTH, 60.0D)
            .add(Attributes.ATTACK_DAMAGE, 14.0D);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.targetSelector.addGoal(0, new NearestAttackableTargetGoal<>(this, LivingEntity.class,
            16, true, false, (living, lvl) -> this.isFrenziedEnemy(living)));
    }

    @Override
    public int getAuraColor() {
        return 0xE62020;
    }

    /** 狂暴仆从投掷更频繁（2 秒），珍珠伤害同样取自身普攻 14 点的一半 = 7 点。 */
    @Override
    protected int getPearlCooldown() {
        return 40;
    }

    /** 非玩家、非和平生物、非玩家宠物、非玩家召唤物的其余单位。 */
    protected boolean isFrenziedEnemy(LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive()) return false;
        if (candidate instanceof Player) return false;
        if (candidate instanceof EndermanServantEntity) return false;
        MobCategory category = candidate.getType().getCategory();
        if (category == MobCategory.CREATURE || category == MobCategory.AMBIENT
            || category == MobCategory.WATER_CREATURE || category == MobCategory.WATER_AMBIENT
            || category == MobCategory.AXOLOTLS || category == MobCategory.UNDERGROUND_WATER_CREATURE) return false;
        if (candidate instanceof Npc) return false;
        if (candidate instanceof TamableAnimal tame && tame.isTame()) return false;
        if (candidate instanceof OwnableEntity owned && owned.getOwner() != null) return false;
        return true;
    }
}
