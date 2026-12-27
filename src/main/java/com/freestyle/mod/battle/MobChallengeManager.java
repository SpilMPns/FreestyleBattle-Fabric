package com.freestyle.mod.battle;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative mob challenge sessions.
 * The original verse generation and AI judging are separate migration work;
 * this class owns challenge lifetime and prevents stale/orphaned sessions.
 */
public final class MobChallengeManager {
    private static final Map<UUID, MobChallenge> ACTIVE = new ConcurrentHashMap<>();
    private static final int MAX_DURATION_TICKS = 20 * 90;
    private static final double MAX_DISTANCE_SQUARED = 24.0 * 24.0;

    private MobChallengeManager() {}

    public static boolean challenge(ServerPlayerEntity player, MobEntity mob) {
        if (player == null || mob == null || !mob.isAlive()) return false;
        if (BattleManager.get(player) != null) {
            player.sendMessage(Text.literal("Сначала заверши текущий баттл с игроком."), false);
            return false;
        }

        MobChallenge existing = ACTIVE.get(player.getUuid());
        if (existing != null) {
            if (existing.mobId().equals(mob.getUuid())) {
                player.sendMessage(Text.literal("Этот моб уже вызван на баттл."), true);
                return true;
            }
            player.sendMessage(Text.literal("У тебя уже есть активный вызов мобу."), false);
            return true;
        }
        for (MobChallenge active : ACTIVE.values()) {
            if (active.mobId().equals(mob.getUuid())) {
                player.sendMessage(Text.literal("Этот моб уже участвует в другом вызове."), false);
                return true;
            }
        }

        String mobType = Registries.ENTITY_TYPE.getId(mob.getType()).toString();
        String mobName = mob.getName().getString();
        ACTIVE.put(player.getUuid(), new MobChallenge(player.getUuid(), mob.getUuid(),
            mobType, mobName, player.getServer().getTicks(), mob));

        mob.getLookControl().lookAt(player, 30.0F, 30.0F);
        player.sendMessage(Text.literal("§6[FreestyleBattle] §fТы вызвал §e" + mobName
            + " §fна рэп-баттл!"), false);
        player.sendMessage(Text.literal("§7Вызов активен 90 секунд. Полный цикл куплетов и судейства моба ещё переносится."), false);
        return true;
    }

    /** Expires sessions when the mob/player leaves, dies, or moves too far away. */
    public static void onServerTick(MinecraftServer server) {
        int now = server.getTicks();
        for (Map.Entry<UUID, MobChallenge> entry : ACTIVE.entrySet()) {
            MobChallenge challenge = entry.getValue();
            if (now % 20 != 0) continue;

            ServerPlayerEntity player = server.getPlayerManager().getPlayer(challenge.playerId());
            MobEntity mob = challenge.mob();
            String reason = null;
            if (player == null) reason = "Игрок вышел с сервера.";
            else if (!mob.isAlive() || mob.isRemoved()) reason = "Моб больше не может продолжать баттл.";
            else if (player.getWorld() != mob.getWorld()
                || player.squaredDistanceTo(mob) > MAX_DISTANCE_SQUARED) {
                reason = "Баттл отменён: моб слишком далеко.";
            } else if (now - challenge.startedAtTick() >= MAX_DURATION_TICKS) {
                reason = "Время вызова истекло.";
            }

            if (reason != null && ACTIVE.remove(entry.getKey(), challenge) && player != null) {
                player.sendMessage(Text.literal("§6[FreestyleBattle] §7" + reason), false);
            } else if (player != null && mob.isAlive()) {
                mob.getLookControl().lookAt(player, 30.0F, 30.0F);
            }
        }
    }

    public static boolean stop(ServerPlayerEntity player) {
        if (player == null) return false;
        MobChallenge removed = ACTIVE.remove(player.getUuid());
        if (removed == null) {
            player.sendMessage(Text.literal("У тебя нет активного вызова мобу."), false);
            return false;
        }
        player.sendMessage(Text.literal("§6[FreestyleBattle] §fВызов мобу отменён."), false);
        return true;
    }

    public static String status(ServerPlayerEntity player) {
        if (player == null) return "Нет активного вызова мобу.";
        MobChallenge challenge = ACTIVE.get(player.getUuid());
        if (challenge == null) return "Нет активного вызова мобу.";
        int elapsed = Math.max(0, player.getServer().getTicks() - challenge.startedAtTick());
        int remaining = Math.max(0, (MAX_DURATION_TICKS - elapsed + 19) / 20);
        return "Активный вызов: " + challenge.mobName() + " (" + challenge.mobType()
            + "); осталось секунд: " + remaining + ".";
    }

    public static void onDisconnect(ServerPlayerEntity player) {
        if (player != null) ACTIVE.remove(player.getUuid());
    }

    public static boolean isActive(ServerPlayerEntity player) {
        return player != null && ACTIVE.containsKey(player.getUuid());
    }

    private record MobChallenge(UUID playerId, UUID mobId, String mobType,
                                String mobName, int startedAtTick, MobEntity mob) {}
}