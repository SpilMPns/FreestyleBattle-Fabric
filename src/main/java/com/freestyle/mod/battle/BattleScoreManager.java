package com.freestyle.mod.battle;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import com.freestyle.mod.judge.GeminiAiJudge;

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


    /** Starts an explicit operator-requested Gemini transcript review. */
    public static boolean judgeTranscript(ServerPlayerEntity performer, String transcript) {
        if (transcript == null || transcript.isBlank() || transcript.length() > 1000) {
            performer.sendMessage(Text.literal("Текст должен содержать от 1 до 1000 символов."), false);
            return false;
        }
        BattleManager.BattleSession session = BattleManager.get(performer);
        if (session == null) {
            performer.sendMessage(Text.literal("Игрок не участвует в активном баттле."), false);
            return false;
        }
        MinecraftServer server = performer.getServer();
        if (server == null) return false;
        UUID performerId = performer.getUuid();
        UUID opponentId = session.opponentOf(performerId);
        ServerPlayerEntity opponent = server.getPlayerManager().getPlayer(opponentId);
        String opponentName = opponent == null ? "соперник" : opponent.getGameProfile().getName();
        performer.sendMessage(Text.literal("Отправляю только текст выступления Gemini-судье..."), false);
        GeminiAiJudge.judgeTranscript(transcript, "определи по тексту",
            performer.getGameProfile().getName(), opponentName, "Свободный текстовый раунд")
            .whenComplete((verdict, error) -> server.execute(() -> {
                ServerPlayerEntity livePerformer = server.getPlayerManager().getPlayer(performerId);
                if (livePerformer == null) return;
                if (error != null) {
                    Throwable cause = error.getCause() != null ? error.getCause() : error;
                    livePerformer.sendMessage(Text.literal("Gemini-судья не смог оценить текст: "
                        + cause.getClass().getSimpleName() + ": " + cause.getMessage()), false);
                    return;
                }
                if (!session.equals(BattleManager.get(livePerformer))) {
                    livePerformer.sendMessage(Text.literal("Баттл завершился до получения оценки; баллы не начислены."), false);
                    return;
                }
                int points = Math.max(0, Math.min(10, Math.round(verdict.score() / 10.0f)));
                SCORES.merge(performerId, points, Integer::sum);
                int own = SCORES.getOrDefault(performerId, 0);
                int rival = SCORES.getOrDefault(opponentId, 0);
                String comment = verdict.comment().replaceAll("[\\r\\n]+", " ");
                if (comment.length() > 180) comment = comment.substring(0, 180);
                server.getPlayerManager().broadcast(Text.literal(
                    "§6[Gemini-судья] §f" + livePerformer.getGameProfile().getName()
                    + ": §e" + points + "/10 §7(рифмы " + verdict.rhymes()
                    + ", связность " + verdict.coherence() + ", структура " + verdict.rhythm()
                    + "). §f" + comment + " §7| Счёт: §b" + own + " §f: §c" + rival), false);
            }));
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
