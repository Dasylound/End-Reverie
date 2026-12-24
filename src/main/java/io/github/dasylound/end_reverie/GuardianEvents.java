package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** 末影守门人 / 狂暴末影人的世界交互逻辑（全部走 Forge 事件，不用 mixin）。 */
public final class GuardianEvents {

    /** 0 → 30 级所需经验 */
    private static final int BOSS_XP = 1395;
    /** 攻击固定穿透的护甲值（护甲减免后追加等量真实伤害） */
    private static final float ARMOR_PIERCE = 5.0F;

    private GuardianEvents() {}

    /**
     * 激活末地传送门时先锁住：临时点亮当前框架来判定是否凑齐 12 眼，
     * 若完整则取消原版 useOn，手动完成放眼（不生成传送门方块），
     * 改在门中央召出末影守门人。返回 true 表示取消本次右键。
     */
    public static boolean onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (!(level instanceof ServerLevel serverLevel) || !event.getItemStack().is(Items.ENDER_EYE)) {
            return false;
        }
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.END_PORTAL_FRAME) || state.getValue(EndPortalFrameBlock.HAS_EYE)) {
            return false;
        }

        BlockState lit = state.setValue(EndPortalFrameBlock.HAS_EYE, true);
        level.setBlock(pos, lit, 2);
        BlockPattern.BlockPatternMatch match = EndPortalFrameBlock.getOrCreatePortalShape().find(level, pos);
        if (match == null) {
            level.setBlock(pos, state, 2);
            return false; // 尚未凑齐，交给原版正常放眼
        }

        // 完整传送门：锁门 + 召 Boss
        BlockPos corner = match.getFrontTopLeft().offset(-3, 0, -3);
        Block.pushEntitiesUp(state, lit, level, pos);
        level.setBlock(pos, lit, 2);
        level.updateNeighbourForOutputSignal(pos, Blocks.END_PORTAL_FRAME);
        Player player = event.getEntity();
        if (!player.isCreative()) {
            event.getItemStack().shrink(1);
        }
        level.levelEvent(1503, pos, 0);

        AABB near = new AABB(corner).inflate(16.0D);
        if (serverLevel.getEntitiesOfClass(EndPortalGuardianEntity.class, near).isEmpty()) {
            EndPortalGuardianEntity boss =
                new EndPortalGuardianEntity(EndReverie.END_PORTAL_GUARDIAN.get(), serverLevel);
            BlockPos center = corner.offset(1, 0, 1);
            boss.setPos(center.getX() + 0.5D, center.getY(), center.getZ() + 0.5D);
            boss.setPortalCorner(corner);
            serverLevel.addFreshEntity(boss);
            serverLevel.globalLevelEvent(1038, center, 0);
        }
        return true;
    }

    /** 击败 Boss：开门 + 掉落红色末影之眼 + 0→30 级经验 */
    public static void onBossDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof EndPortalGuardianEntity boss)) {
            return;
        }
        if (!(boss.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockPos corner = boss.getPortalCorner();
        if (corner != null) {
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    BlockPos p = corner.offset(i, 0, j);
                    serverLevel.destroyBlock(p, true, null);
                    serverLevel.setBlock(p, Blocks.END_PORTAL.defaultBlockState(), 2);
                }
            }
            serverLevel.globalLevelEvent(1038, corner.offset(1, 0, 1), 0);
        }
        boss.spawnAtLocation(serverLevel, new ItemStack(EndReverie.RED_ENDER_EYE.get()));
        ExperienceOrb.award(serverLevel, boss.position(), BOSS_XP);
    }

    /** Boss 攻击固定无视 5 点护甲：护甲减免后追加 5 点不可减免伤害 */
    public static void onLivingDamage(LivingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof EndPortalGuardianEntity) {
            event.setAmount(event.getAmount() + ARMOR_PIERCE);
        }
    }

    /** 末地维度里原版末影人 50% 换成狂暴末影人（对半数量生成） */
    public static boolean onEntityJoin(EntityJoinLevelEvent event) {
        Level level = event.getLevel();
        Entity entity = event.getEntity();
        if (level.isClientSide() || event.loadedFromDisk()
            || level.dimension() != Level.END || entity.getType() != EntityType.ENDERMAN) {
            return false;
        }
        if (!level.getRandom().nextBoolean()) {
            return false;
        }
        FrenziedEnderManEntity frenzied =
            new FrenziedEnderManEntity(EndReverie.FRENZIED_ENDERMAN.get(), level);
        frenzied.setPos(entity.getX(), entity.getY(), entity.getZ());
        frenzied.setYRot(entity.getYRot());
        frenzied.setXRot(entity.getXRot());
        level.addFreshEntity(frenzied);
        return true;
    }
}
