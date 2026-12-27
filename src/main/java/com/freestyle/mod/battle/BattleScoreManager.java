package com.freestyle.mod.battle;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Round scores for the active freestyle duel. Scores are kept server-side. */
public final class BattleScoreManager {
    private static final Map<UUID, Integer> SCORES = new ConcurrentHashMap<>();

    private BattleScoreManager() {}

    public static boolean submit(ServerPlayerEntity player, int points) {
        if (points < 0 || points > 10) {
            player.sendMessage(Text.literal("Оценка должна быть от 0 до 10."), false);
            return false;
        }
        BattleManager.BattleSession session = BattleManager.get(player);
        if (session == null) {
            player.sendMessage(Text.literal("Сначала начни баттл: /freestyle battle start <игрок>"), false);
            return false;
        }
        SCORES.merge(player.getUuid(), points, Integer::sum);
        UUID opponentId = session.opponentOf(player.getUuid());
        int own = SCORES.getOrDefault(player.getUuid(), 0);
        int opponent = SCORES.getOrDefault(opponentId, 0);
        MinecraftServer server = player.getServer();
        if (server != null) {
            server.getPlayerManager().broadcast(Text.literal("§6[Судья] §f" + player.getGameProfile().getName()
                + " получил §e" + points + " §fбаллов за раунд. Счёт: §b" + own + " §f: §c" + opponent), false);
        }
        return true;
    }


    /** Moderator-assigned score while the target is an active participant. */
    public static boolean judge(ServerPlayerEntity target, int points) {
        if (points < 0 || points > 10) {
            target.sendMessage(Text.literal("Оценка должна быть от 0 до 10."), false);
            return false;
        }
        BattleManager.BattleSession session = BattleManager.get(target);
        if (session == null) {
            target.sendMessage(Text.literal("Игрок сейчас не участвует в баттле."), false);
            return false;
        }
        SCORES.merge(target.getUuid(), points, Integer::sum);
        UUID opponentId = session.opponentOf(target.getUuid());
        int own = SCORES.getOrDefault(target.getUuid(), 0);
        int opponent = SCORES.getOrDefault(opponentId, 0);
        MinecraftServer server = target.getServer();
        if (server != null) {
            server.getPlayerManager().broadcast(Text.literal("§6[Судья] §f"
                + target.getGameProfile().getName() + " получил §e" + points
                + " §fбаллов. Счёт: §b" + own + " §f: §c" + opponent), false);
        }
        return true;
    }

    /** Scores a locally recognized transcript only after the player explicitly submits it. */
    public static boolean submitTranscript(ServerPlayerEntity player, String transcript) {
        if (transcript == null || transcript.isBlank() || transcript.length() > 1000) {
            player.sendMessage(Text.literal("Распознанный текст пуст или слишком длинный."), false);
            return false;
        }
        if (BattleManager.get(player) == null) {
            player.sendMessage(Text.literal("Сначала начни баттл."), false);
            return false;
        }
        final WordRoundManager.Evaluation evaluation;
        try {
            evaluation = WordRoundManager.evaluate(player, transcript);
        } catch (IllegalStateException error) {
            player.sendMessage(Text.literal(error.getMessage()), false);
            return false;
        }
        SCORES.merge(player.getUuid(), evaluation.points(), Integer::sum);
        UUID opponentId = BattleManager.get(player).opponentOf(player.getUuid());
        int own = SCORES.getOrDefault(player.getUuid(), 0);
        int opponent = SCORES.getOrDefault(opponentId, 0);
        String matched = evaluation.matchedWords().isBlank() ? "нет" : evaluation.matchedWords();
        MinecraftServer server = player.getServer();
        if (server != null) server.getPlayerManager().broadcast(Text.literal(
            "§6[FreestyleBattle] §f" + player.getGameProfile().getName() + " совпадения: §a"
                + evaluation.matched() + "/" + evaluation.total() + " §7(" + matched + ") §f— начислено §e"
                + evaluation.points() + " §fбаллов. Счёт: §b" + own + " §f: §c" + opponent), false);
        return true;
    }

    public static int score(UUID playerId) {
        return SCORES.getOrDefault(playerId, 0);
    }

    public static void clear(BattleManager.BattleSession session) {
        SCORES.remove(session.firstId());
        SCORES.remove(session.secondId());
    }
}
