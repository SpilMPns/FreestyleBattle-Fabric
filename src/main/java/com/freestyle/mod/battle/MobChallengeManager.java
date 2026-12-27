package com.freestyle.mod.battle;

import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.text.Text;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * First-stage mob challenge registry.
 * The original mob-versus-player round, verse generation and judging flow
 * is still being ported; this class makes the interaction server-authoritative.
 */
public final class MobChallengeManager {
    private static final Map<UUID, MobChallenge> ACTIVE = new ConcurrentHashMap<>();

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

        String mobType = Registries.ENTITY_TYPE.getId(mob.getType()).toString();
        String mobName = mob.getName().getString();
        ACTIVE.put(player.getUuid(), new MobChallenge(player.getUuid(), mob.getUuid(),
            mobType, mobName, player.getServer().getTicks()));

        mob.getLookControl().lookAt(player, 30.0F, 30.0F);
        player.sendMessage(Text.literal("§6[FreestyleBattle] §fТы вызвал §e" + mobName
            + " §fна рэп-баттл!"), false);
        player.sendMessage(Text.literal("§7Вызов зарегистрирован. Полный цикл куплетов и судейства моба ещё переносится."), false);
        return true;
    }

    public static void onDisconnect(ServerPlayerEntity player) {
        if (player != null) ACTIVE.remove(player.getUuid());
    }

    public static boolean isActive(ServerPlayerEntity player) {
        return player != null && ACTIVE.containsKey(player.getUuid());
    }

    private record MobChallenge(UUID playerId, UUID mobId, String mobType,
                                String mobName, int startedAtTick) {}
}
