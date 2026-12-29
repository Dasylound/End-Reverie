package io.github.dasylound.end_reverie;

import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 末影能量波光束实体：白色光线直接照抄原版末影龙复活时的
 * {@code EnderDragonRenderer.submitCrystalBeams}。服务端只负责计时与定位，
 * 牵引伤害与位移由 EndermanStaffEvents 统一处理。
 */
public class EndermanStaffBeamEntity extends Entity {

    private static final String OWNER_KEY = "end_reverie_staff_beam_owner";
    private static final EntityDataAccessor<Integer> DATA_OWNER_ENTITY_ID =
        SynchedEntityData.defineId(EndermanStaffBeamEntity.class, EntityDataSerializers.INT);
    /** 超长保险：正常收束由「松手 / 心跳超时」驱动，这里只防实体泄漏。 */
    public static final int MAX_LIFE = 1200;

    private UUID ownerId;
    private int age;

    public EndermanStaffBeamEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    public EndermanStaffBeamEntity(Level level, UUID ownerId, int ownerEntityId) {
        super(EndReverie.ENDERMAN_STAFF_BEAM.get(), level);
        this.ownerId = ownerId;
        this.entityData.set(DATA_OWNER_ENTITY_ID, ownerEntityId);
    }

    public UUID getOwnerId() {
        return this.ownerId;
    }

    /** 同步到客户端的主人实体 ID，用于只给持有者渲染白色光束。 */
    public int getOwnerEntityId() {
        return this.entityData.get(DATA_OWNER_ENTITY_ID);
    }

    public int getAge() {
        return this.age;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER_ENTITY_ID, -1);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        String raw = input.getStringOr(OWNER_KEY, "");
        if (raw.isEmpty()) {
            this.ownerId = null;
        } else {
            try {
                this.ownerId = UUID.fromString(raw);
            } catch (IllegalArgumentException ignored) {
                this.ownerId = null;
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        if (this.ownerId != null) output.putString(OWNER_KEY, this.ownerId.toString());
    }

    @Override
    public void tick() {
        super.tick();
        this.age++;
        if (!this.level().isClientSide() && this.age >= MAX_LIFE) {
            this.discard();
        }
    }
}
