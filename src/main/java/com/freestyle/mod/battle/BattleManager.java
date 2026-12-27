package com.freestyle.mod.battle;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative first implementation of battle sessions.
 * A session is keyed by both participants, so neither player can enter two
 * battles at once. All mutations are expected to run on the server thread.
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

        BattleSession session = new BattleSession(first.getUuid(), second.getUuid(),
            first.getGameProfile().getName(), second.getGameProfile().getName(), System.currentTimeMillis());
        BY_PLAYER.put(first.getUuid(), session);
        BY_PLAYER.put(second.getUuid(), session);

        Text announcement = Text.literal("§6[FreestyleBattle] §fБаттл начался: §b"
            + session.firstName() + " §fпротив §c" + session.secondName() + "§f!");
        first.getServer().getPlayerManager().broadcast(announcement, false);
        return true;
    }

    public static boolean end(ServerPlayerEntity requester) {
        BattleSession session = BY_PLAYER.remove(requester.getUuid());
        if (session == null) {
            requester.sendMessage(Text.literal("Ты сейчас не участвуешь в баттле."), false);
            return false;
        }
        BY_PLAYER.remove(session.firstId());
        BY_PLAYER.remove(session.secondId());

        if (requester.getServer() != null) {
            requester.getServer().getPlayerManager().broadcast(
                Text.literal("§6[FreestyleBattle] §fБаттл §b" + session.firstName()
                    + " §fпротив §c" + session.secondName() + " §fзавершён."), false);
        }
        return true;
    }

    public static BattleSession get(ServerPlayerEntity player) {
        return BY_PLAYER.get(player.getUuid());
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
