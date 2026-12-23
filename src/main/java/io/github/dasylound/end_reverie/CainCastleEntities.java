package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.event.TickEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 该隐族城堡模板实体（6 只高级吸血鬼 + 26 只石像鬼）的幂等、常驻生成。
 *
 * 原版 StructureTemplate.placeEntities 在结构多阶段 postProcess 中会重复放置实体，
 * 且自定义高级吸血鬼没有 PersistenceRequired 时会在玩家远离后自然消失。
 * 这里改为：模板方块仍由 TemplateStructurePiece 放置（ignoreEntities=true），
 * 实体由本类逐区块、按模板坐标去重后生成，并强制 PersistenceRequired=1。
 */
public final class CainCastleEntities {

    private static final String ADVANCED_VAMPIRE_ID = "end_reverie:advanced_vampire";
    private static volatile ListTag cachedEntities;
    private static final Set<BlockPos> REPAIRED_CASTLES = new HashSet<>();

    private CainCastleEntities() {}

    /** 首次访问时从 StructureTemplate 取出 entities 列表缓存，避免每区块重复序列化整座模板 */
    private static ListTag entities(ServerLevel level) {
        ListTag cached = cachedEntities;
        if (cached != null) return cached;
        synchronized (CainCastleEntities.class) {
            if (cachedEntities == null) {
                var template = level.getStructureManager().get(CainCastlePiece.TEMPLATE_ID).orElse(null);
                cachedEntities = template == null
                    ? new ListTag()
                    : template.save(new CompoundTag()).getListOrEmpty("entities");
            }
            return cachedEntities;
        }
    }

    /** 在指定区块生成模板实体；chunkBox 为 null 时不限区块（用于旧存档补刷） */
    public static void spawnFromTemplate(ServerLevel level, BoundingBox chunkBox,
                                         BlockPos origin, String onlyId) {
        for (Tag tag : entities(level)) {
            if (!(tag instanceof CompoundTag entry)) continue;
            CompoundTag nbt = entry.getCompound("nbt").orElse(new CompoundTag());
            String id = nbt.getStringOr("id", "");
            if (onlyId != null && !onlyId.equals(id)) continue;
            ListTag posList = entry.getListOrEmpty("pos");
            ListTag bpList = entry.getListOrEmpty("blockPos");
            if (posList.size() < 3 || bpList.size() < 3) continue;

            double px = origin.getX() + posList.getDoubleOr(0, 0.0);
            double py = origin.getY() + posList.getDoubleOr(1, 0.0);
            double pz = origin.getZ() + posList.getDoubleOr(2, 0.0);
            BlockPos blockPos = origin.offset(
                bpList.getIntOr(0, 0), bpList.getIntOr(1, 0), bpList.getIntOr(2, 0));
            if (chunkBox != null && !chunkBox.isInside(blockPos)) continue;
            if (!level.hasChunk(blockPos.getX() >> 4, blockPos.getZ() >> 4)) continue;

            CompoundTag copy = nbt.copy();
            copy.remove("UUID");
            ListTag pos = new ListTag();
            pos.add(DoubleTag.valueOf(px));
            pos.add(DoubleTag.valueOf(py));
            pos.add(DoubleTag.valueOf(pz));
            copy.put("Pos", pos);
            copy.putByte("PersistenceRequired", (byte) 1);

            Entity entity = EntityType.loadEntityRecursive(
                copy, level, EntitySpawnReason.STRUCTURE, EntityProcessor.NOP);
            if (entity == null) continue;

            var near = new net.minecraft.world.phys.AABB(blockPos).inflate(2.0);
            if (!level.getEntitiesOfClass(Entity.class, near,
                e -> e.getType() == entity.getType()).isEmpty()) {
                continue;
            }

            float yaw = nbt.getListOrEmpty("Rotation").getFloatOr(0, 0.0F);
            entity.setYRot(yaw);
            entity.setYBodyRot(yaw);
            entity.setYHeadRot(yaw);
            level.addFreshEntityWithPassengers(entity);
        }
    }

    /** 旧存档修复：服务器启动后检查已登记城堡，补回六间房里缺失的高级吸血鬼 */
    public static void ensureCastleVampires(TickEvent.ServerTickEvent.Post event) {
        ServerLevel level = event.server().overworld();
        if (level.getGameTime() % 100L != 0L) return;
        List<BlockPos> castles = CainCastleRegistry.get(level).getCastles();
        if (castles.isEmpty()) return;
        if (entities(level).isEmpty()) return;

        for (BlockPos center : castles) {
            if (REPAIRED_CASTLES.contains(center)) continue;
            BlockPos origin = center.offset(-CainCastleStructure.SIZE_X / 2, 0, -CainCastleStructure.SIZE_Z / 2);
            int before = countAdvancedVampires(level, origin);
            spawnFromTemplate(level, null, origin, ADVANCED_VAMPIRE_ID);
            int after = countAdvancedVampires(level, origin);
            if (after >= 6) {
                REPAIRED_CASTLES.add(center.immutable());
                org.slf4j.LoggerFactory.getLogger(CainCastleEntities.class)
                    .info("[End-Reverie] 城堡六间房高级吸血鬼校验完成 @ {}（补回 {} 只）",
                    origin, after - before);
            }
        }
    }

    private static int countAdvancedVampires(ServerLevel level, BlockPos origin) {
        var box = new net.minecraft.world.phys.AABB(
            origin.getX(), origin.getY(), origin.getZ(),
            origin.getX() + CainCastleStructure.SIZE_X,
            origin.getY() + CainCastleStructure.SIZE_Y,
            origin.getZ() + CainCastleStructure.SIZE_Z);
        return level.getEntitiesOfClass(Entity.class, box,
            e -> ADVANCED_VAMPIRE_ID.equals(
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString())).size();
    }
}
