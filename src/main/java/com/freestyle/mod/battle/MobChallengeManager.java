package com.freestyle.mod.battle;

import com.freestyle.mod.config.FreestyleConfig;
import com.freestyle.mod.judge.GeminiAiJudge;
import com.freestyle.mod.network.BattleUiNetwork;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative three-round freestyle battle against a mob. */
public final class MobChallengeManager {
    private static final Map<UUID, MobChallenge> ACTIVE = new ConcurrentHashMap<>();
    private static final int MAX_DURATION_TICKS = 20 * 180;
    private static final double MAX_DISTANCE_SQUARED = 24.0 * 24.0;
    private static final int TOTAL_ROUNDS = 3;

    private MobChallengeManager() {}

    public static boolean challenge(ServerPlayerEntity player, MobEntity mob) {
        if (player == null || mob == null || !mob.isAlive()) return false;
        if (BattleManager.get(player) != null) {
            player.sendMessage(Text.literal("Сначала заверши текущий баттл с игроком."), false);
            return false;
        }
        MobChallenge existing = ACTIVE.get(player.getUuid());
        if (existing != null) {
            if (existing.mobId.equals(mob.getUuid())) {
                player.sendMessage(Text.literal("Этот моб уже вызван на баттл."), true);
                return true;
            }
            player.sendMessage(Text.literal("У тебя уже есть активный вызов мобу."), false);
            return true;
        }
        for (MobChallenge active : ACTIVE.values()) {
            if (active.mobId.equals(mob.getUuid())) {
                player.sendMessage(Text.literal("Этот моб уже участвует в другом вызове."), false);
                return true;
            }
        }

        MobChallenge session = new MobChallenge(player.getUuid(), mob, player.getServer().getTicks());
        ACTIVE.put(player.getUuid(), session);
        mob.getLookControl().lookAt(player, 30.0F, 30.0F);
        startMobTurn(player.getServer(), session);
        return true;
    }

    private static void startMobTurn(MinecraftServer server, MobChallenge session) {
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.playerId);
        if (player == null || ACTIVE.get(session.playerId) != session) return;
        session.awaitingPlayer = false;
        session.judging = false;
        sendUi(player, session, "");

        String fallback = fallbackVerse(session.mobName, session.round);
        if (FreestyleConfig.geminiApiKey == null || FreestyleConfig.geminiApiKey.isBlank()) {
            deliverMobVerse(server, session, fallback);
            return;
        }
        GeminiAiJudge.generateMobVerse(session.mobName, player.getGameProfile().getName(), session.round)
            .whenComplete((verse, error) -> server.execute(() -> {
                if (ACTIVE.get(session.playerId) != session) return;
                deliverMobVerse(server, session, error == null && verse != null && !verse.isBlank()
                    ? verse : fallback);
                if (error != null) {
                    ServerPlayerEntity live = server.getPlayerManager().getPlayer(session.playerId);
                    if (live != null) live.sendMessage(Text.literal("§7Gemini недоступен: использован встроенный куплет."), false);
                }
            }));
    }

    private static void deliverMobVerse(MinecraftServer server, MobChallenge session, String verse) {
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.playerId);
        if (player == null || ACTIVE.get(session.playerId) != session) return;
        session.mobVerse = verse.length() > 700 ? verse.substring(0, 700) : verse;
        session.awaitingPlayer = true;
        sendUi(player, session, session.feedback);
    }

    /** Submit one player verse; Gemini evaluates it against the current mob verse. */
    public static boolean submit(ServerPlayerEntity player, String transcript) {
        if (player == null) return false;
        MobChallenge session = ACTIVE.get(player.getUuid());
        if (session == null || !session.awaitingPlayer || session.judging) {
            player.sendMessage(Text.literal("Сейчас нет раунда, ожидающего твой куплет."), false);
            return false;
        }
        if (transcript == null || transcript.isBlank() || transcript.length() > 1000) {
            player.sendMessage(Text.literal("Куплет должен содержать от 1 до 1000 символов."), false);
            return false;
        }
        MinecraftServer server = player.getServer();
        if (server == null) return false;
        session.awaitingPlayer = false;
        session.judging = true;
        sendUi(player, session, "Судья оценивает твой куплет...");
        String brief = "Раунд " + session.round + ". Куплет моба: " + session.mobVerse
            + ". Оцени рифмы, связность и уместность ответа. Не оценивай аудио.";
        GeminiAiJudge.judgeTranscript(transcript, "русский", player.getGameProfile().getName(),
            session.mobName, brief).whenComplete((verdict, error) -> server.execute(() -> {
                if (ACTIVE.get(session.playerId) != session) return;
                ServerPlayerEntity live = server.getPlayerManager().getPlayer(session.playerId);
                if (live == null) return;
                session.judging = false;
                int points;
                String comment;
                if (error != null) {
                    points = offlineScore(transcript);
                    comment = "Офлайн-оценка по объёму и разнообразию слов (Gemini недоступен).";
                } else {
                    points = Math.max(0, Math.min(10, Math.round(verdict.score() / 10.0f)));
                    comment = verdict.comment().replaceAll("[\\r\\n]+", " ");
                    if (comment.length() > 160) comment = comment.substring(0, 160);
                }
                session.playerScore += points;
                session.mobScore += 5; // Neutral baseline for generated NPC performance.
                session.feedback = "Оценка: " + points + "/10 — " + comment;
                sendUi(live, session, session.feedback);
                if (session.round >= TOTAL_ROUNDS) {
                    finish(server, session);
                } else {
                    session.round++;
                    startMobTurn(server, session);
                }
            }));
        return true;
    }

    private static void finish(MinecraftServer server, MobChallenge session) {
        if (!ACTIVE.remove(session.playerId, session)) return;
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.playerId);
        if (player == null) return;
        BattleUiNetwork.close(player);
        String result = session.playerScore > session.mobScore ? "Ты победил!" :
            session.playerScore < session.mobScore ? "В этот раз победил моб." : "Ничья!";
        player.sendMessage(Text.literal("§6[FreestyleBattle] §fБаттл завершён. " + result
            + " Итоговый счёт: §b" + session.playerScore + " §f: §c" + session.mobScore), false);
    }

    private static int offlineScore(String transcript) {
        String[] words = transcript.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}\\p{N}]+");
        java.util.Set<String> unique = new java.util.HashSet<>();
        for (String word : words) if (word.length() > 2) unique.add(word);
        if (unique.isEmpty()) return 0;
        return Math.min(10, 2 + unique.size() / 3);
    }

    private static String fallbackVerse(String mobName, int round) {
        return switch ((round - 1) % 3) {
            case 0 -> mobName + " вышел на бит, мой ритм как динамит,\n"
                + "Ты строишь свой куплет, а мой уже звучит,\n"
                + "В Minecraft каждый блок сегодня в такт летит,\n"
                + "Покажи, на что способен — микрофон открыт!";
            case 1 -> "Я слышал твой ответ — теперь мой новый ход,\n"
                + "Пускай качает бит и собирает народ,\n"
                + "Четыре строки — и снова поворот,\n"
                + "Кто точнее держит ритм, тот раунд заберёт!";
            default -> "Финальный раунд, решается исход,\n"
                + "Пусть рифма попадёт и мысль вперёд ведёт,\n"
                + "Без злости и обид — сегодня честный спорт,\n"
                + "Ответь последним словом, покажи свой ход!";
        };
    }

    public static void onServerTick(MinecraftServer server) {
        int now = server.getTicks();
        if (now % 20 != 0) return;
        for (Map.Entry<UUID, MobChallenge> entry : ACTIVE.entrySet()) {
            MobChallenge session = entry.getValue();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.playerId);
            MobEntity mob = session.mob;
            String reason = null;
            if (player == null) reason = "Игрок вышел с сервера.";
            else if (!mob.isAlive() || mob.isRemoved()) reason = "Моб больше не может продолжать баттл.";
            else if (player.getWorld() != mob.getWorld()
                || player.squaredDistanceTo(mob) > MAX_DISTANCE_SQUARED) reason = "Баттл отменён: моб слишком далеко.";
            else if (now - session.startedAtTick >= MAX_DURATION_TICKS) reason = "Время баттла истекло.";
            if (reason != null && ACTIVE.remove(entry.getKey(), session)) {
                if (player != null) {
                    BattleUiNetwork.close(player);
                    player.sendMessage(Text.literal("§6[FreestyleBattle] §7" + reason), false);
                }
            } else if (player != null && mob.isAlive()) {
                mob.getLookControl().lookAt(player, 30.0F, 30.0F);
                sendUi(player, session, session.feedback);
            }
        }
    }

    public static boolean stop(ServerPlayerEntity player) {
        if (player == null) return false;
        MobChallenge removed = ACTIVE.remove(player.getUuid());
        if (removed == null) {
            player.sendMessage(Text.literal("У тебя нет активного баттла с мобом."), false);
            return false;
        }
        BattleUiNetwork.close(player);
        return true;
    }

    public static String status(ServerPlayerEntity player) {
        if (player == null) return "Нет активного баттла с мобом.";
        MobChallenge session = ACTIVE.get(player.getUuid());
        if (session == null) return "Нет активного баттла с мобом.";
        int elapsed = Math.max(0, player.getServer().getTicks() - session.startedAtTick);
        int remaining = Math.max(0, (MAX_DURATION_TICKS - elapsed + 19) / 20);
        return "Раунд " + session.round + "/" + TOTAL_ROUNDS + ", " + session.mobName
            + "; счёт " + session.playerScore + ":" + session.mobScore
            + "; осталось секунд: " + remaining + ".";
    }

    public static void onDisconnect(ServerPlayerEntity player) {
        if (player != null) ACTIVE.remove(player.getUuid());
    }

    private static void sendUi(ServerPlayerEntity player, MobChallenge session, String feedback) {
        int elapsed = Math.max(0, player.getServer().getTicks() - session.startedAtTick);
        int remaining = Math.max(0, (MAX_DURATION_TICKS - elapsed + 19) / 20);
        BattleUiNetwork.send(player, "update", session.mobName, session.mobVerse,
            session.round, session.playerScore, session.mobScore, remaining,
            session.awaitingPlayer, session.judging, feedback);
    }

    public static boolean isActive(ServerPlayerEntity player) {
        return player != null && ACTIVE.containsKey(player.getUuid());
    }

    private static final class MobChallenge {
        final UUID playerId;
        final UUID mobId;
        final MobEntity mob;
        final String mobName;
        final int startedAtTick;
        int round = 1;
        int playerScore;
        int mobScore;
        boolean awaitingPlayer;
        boolean judging;
        String mobVerse = "";
        String feedback = "";

        MobChallenge(UUID playerId, MobEntity mob, int startedAtTick) {
            this.playerId = playerId;
            this.mob = mob;
            this.mobId = mob.getUuid();
            this.mobName = mob.getName().getString();
            this.startedAtTick = startedAtTick;
        }
    }
}