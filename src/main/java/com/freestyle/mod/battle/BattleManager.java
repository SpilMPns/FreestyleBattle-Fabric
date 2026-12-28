package com.freestyle.mod.battle;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative battle sessions. This is the foundation for the
 * original mob/player battle rules that are being migrated in later stages.
 */
public final class BattleManager {
    private static final Map<UUID, BattleSession> BY_PLAYER = new ConcurrentHashMap<>();

    private BattleManager() {}

    public static boolean start(ServerPlayerEntity first, ServerPlayerEntity second) {
        if (first.getUuid().equals(second.getUuid())) {
            first.sendMessage(Text.literal("Нельзя начать баттл с самим собой."), false);
            return false;
        }
        if (BY_PLAYER.containsKey(first.getUuid()) || BY_PLAYER.containsKey(second.getUuid())) {
            first.sendMessage(Text.literal("Один из игроков уже участвует в баттле."), false);
            return false;
        }

        if (MobChallengeManager.isActive(first) || MobChallengeManager.isActive(second)) {
            first.sendMessage(Text.literal("Сначала завершите активный баттл с мобом."), false);
            return false;
        }

        BattleSession session = new BattleSession(first.getUuid(), second.getUuid(),
            first.getGameProfile().getName(), second.getGameProfile().getName(), System.currentTimeMillis());
        BY_PLAYER.put(first.getUuid(), session);
        BY_PLAYER.put(second.getUuid(), session);

        broadcast(first.getServer(), Text.literal("§6[FreestyleBattle] §fБаттл начался: §b"
            + session.firstName() + " §fпротив §c" + session.secondName() + "§f!"));
        return true;
    }

    public static boolean end(ServerPlayerEntity requester) {
        BattleSession session = BY_PLAYER.get(requester.getUuid());
        if (session == null) {
            requester.sendMessage(Text.literal("Ты сейчас не участвуешь в баттле."), false);
            return false;
        }
        int firstScore = BattleScoreManager.score(session.firstId());
        int secondScore = BattleScoreManager.score(session.secondId());
        String verdict;
        if (firstScore > secondScore) {
            verdict = "Победитель: " + session.firstName();
        } else if (secondScore > firstScore) {
            verdict = "Победитель: " + session.secondName();
        } else {
            verdict = "Ничья";
        }
        remove(session, requester.getServer());
        broadcast(requester.getServer(), Text.literal("§6[FreestyleBattle] §fБаттл §b"
            + session.firstName() + " §fпротив §c" + session.secondName()
            + " §fзавершён. Счёт: §e" + firstScore + " : " + secondScore
            + "§f. §a" + verdict + "§f."));
        return true;
    }

    /** Called by Fabric's disconnect lifecycle event. */
    public static void onDisconnect(ServerPlayerEntity player) {
        BattleSession session = BY_PLAYER.get(player.getUuid());
        if (session == null) return;

        MinecraftServer server = player.getServer();
        remove(session, server);
        broadcast(server, Text.literal("§6[FreestyleBattle] §fБаттл завершён: один из участников вышел."));
    }

    private static void remove(BattleSession session, MinecraftServer server) {
        BattleRoundManager.clear(session, server);
        BattleScoreManager.clear(session);
        WordRoundManager.clear(session.firstId());
        WordRoundManager.clear(session.secondId());
        BY_PLAYER.remove(session.firstId(), session);
        BY_PLAYER.remove(session.secondId(), session);
    }

    private static void broadcast(MinecraftServer server, Text message) {
        if (server != null) server.getPlayerManager().broadcast(message, false);
    }

    public static BattleSession get(ServerPlayerEntity player) {
        return BY_PLAYER.get(player.getUuid());
    }

    /** Internal lookup used by the timed round lifecycle. */
    public static BattleSession getById(UUID playerId) {
        return BY_PLAYER.get(playerId);
    }

    public record BattleSession(UUID firstId, UUID secondId, String firstName,
                                String secondName, long startedAt) {
        public UUID opponentOf(UUID playerId) {
            if (firstId.equals(playerId)) return secondId;
            if (secondId.equals(playerId)) return firstId;
            return null;
        }
    }
}
