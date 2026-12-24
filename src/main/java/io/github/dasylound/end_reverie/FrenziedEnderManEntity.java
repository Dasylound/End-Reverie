package io.github.dasylound.end_reverie;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 狂暴末影人：外观沿用原版末影人骨架与身体贴图，
 * 仅把眼睛换成红色、并让嘴永远不闭合（由 {@link FrenziedEnderManRenderer}
 * 强制渲染状态 isCreepy = true 实现，不改动实体逻辑与音效）。
 *
 * 行为：伤害比原版 +2、移速略快、额外 4 点护甲；检索周围玩家，
 * 玩家未戴南瓜头 / 空灵南瓜头（gaze_disguise_equipment 标签）时主动攻击。
 * 不复用原版的「被注视时冻结」目标，改为常驻搜索玩家。
 */
public class FrenziedEnderManEntity extends EnderMan {

    public FrenziedEnderManEntity(EntityType<? extends EnderMan> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return EnderMan.createAttributes()
            .add(Attributes.ATTACK_DAMAGE, 9.0)   // 原版 7 → +2
            .add(Attributes.MOVEMENT_SPEED, 0.35) // 原版 0.3 → 略快
            .add(Attributes.ARMOR, 4.0);         // 额外 4 点护甲
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0, 0.0F));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
            (living, level) -> living instanceof Player player
                && !player.getItemBySlot(EquipmentSlot.HEAD).is(ItemTags.GAZE_DISGUISE_EQUIPMENT)));
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }
}
