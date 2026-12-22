package io.github.dasylound.end_reverie;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.CommandEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 聊天栏指令：/stop @ <高级吸血鬼名称> <其他玩家名称>
 *
 * <p>未命名的高级吸血鬼用 {@code advanced vampire} 指代，命名后使用命名牌上的名字（可含空格）。
 * 只有与该高级吸血鬼缔结契约的玩家才能下此指令；执行后，目标玩家被该玩家契约的
 * 匹配高级吸血鬼（及其召唤物）视为友方单位，不会被攻击、吸血、失明或技能误伤。
 * 实现方式是拦截 CommandEvent 并取消原命令，因此不会触发原版关服的 /stop。
 */
public final class VampireStopCommand {

    private static final Pattern PREFIX = Pattern.compile("^/?stop\\s+@(.*)$", Pattern.CASE_INSENSITIVE);
    private static final AABB WORLD_BOX = new AABB(-3.0E7D, -3.0E7D, -3.0E7D, 3.0E7D, 3.0E7D, 3.0E7D);

    /** 返回 true 表示取消原命令 */
    public static boolean onCommand(CommandEvent event) {
        String raw = event.getParseResults().getReader().getString();
        Matcher matcher = PREFIX.matcher(raw.trim());
        if (!matcher.matches()) return false;

        CommandSourceStack source = event.getParseResults().getContext().getSource();
        // 即使来源不是玩家也取消原命令，避免误触原版 /stop 关服
        if (!(source.getEntity() instanceof ServerPlayer owner)) return true;

        String[] parts = matcher.group(1).trim().split("\\s+");
        if (parts.length < 2 || parts[0].isEmpty()) {
            owner.displayClientMessage(Component.translatable("chat.end_reverie.stop_usage"), false);
            return true;
        }
        String targetName = parts[parts.length - 1];
        String vampireName = String.join(" ", List.of(parts).subList(0, parts.length - 1)).trim();

        MinecraftServer server = owner.level().getServer();
        ServerPlayer target = null;
        for (ServerPlayer candidate : server.getPlayerList().getPlayers()) {
            if (candidate.getScoreboardName().equalsIgnoreCase(targetName)) {
                target = candidate;
                break;
            }
        }
        if (target == null) {
            owner.displayClientMessage(
                Component.translatable("chat.end_reverie.stop_no_player", targetName), false);
            return true;
        }

        List<AdvancedVampireEntity> matched = new ArrayList<>();
        boolean hasAnyContract = false;
        for (ServerLevel level : server.getAllLevels()) {
            for (AdvancedVampireEntity vampire : level.getEntitiesOfClass(AdvancedVampireEntity.class, WORLD_BOX)) {
                if (!vampire.isBoundTo(owner)) continue;
                hasAnyContract = true;
                if (vampire.matchesStopName(vampireName)) matched.add(vampire);
            }
        }
        if (matched.isEmpty()) {
            owner.displayClientMessage(Component.translatable(
                hasAnyContract ? "chat.end_reverie.stop_no_match" : "chat.end_reverie.stop_no_vampire",
                vampireName), false);
            return true;
        }

        for (AdvancedVampireEntity vampire : matched) {
            vampire.addFriendlyPlayer(target.getUUID());
            if (vampire.level() instanceof ServerLevel level) {
                for (LowerVampireEntity minion : level.getEntitiesOfClass(LowerVampireEntity.class, WORLD_BOX)) {
                    if (minion.isBoundPlayer(owner)) {
                        minion.setFriendlyPlayers(vampire.getFriendlyPlayers());
                    }
                }
                for (BloodthirstyBatEntity bat : level.getEntitiesOfClass(BloodthirstyBatEntity.class, WORLD_BOX)) {
                    if (bat.isBoundPlayer(owner)) {
                        bat.setFriendlyPlayers(vampire.getFriendlyPlayers());
                    }
                }
            }
        }

        owner.displayClientMessage(Component.translatable(
            "chat.end_reverie.stop_marked", target.getScoreboardName(), vampireName), false);
        target.displayClientMessage(Component.translatable(
            "chat.end_reverie.stop_notified", owner.getScoreboardName()), false);
        return true;
    }

    private VampireStopCommand() {}
}
