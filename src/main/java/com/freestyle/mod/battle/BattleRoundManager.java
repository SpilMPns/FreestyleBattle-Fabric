package com.freestyle.mod.battle;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative timed two-performer rounds for an active duel. */
public final class BattleRoundManager {
    private static final Map<UUID, RoundState> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, SeriesState> SERIES = new ConcurrentHashMap<>();
    private static final int TICKS_PER_SECOND = 20;

    private BattleRoundManager() {}

    public static boolean start(ServerPlayerEntity moderator, int seconds, String theme) {
        BattleManager.BattleSession session = BattleManager.get(moderator);
        if (session == null) {
            moderator.sendMessage(Text.literal("Сначала начни баттл."), false);
            return false;
        }
        if (seconds < 10 || seconds > 180) {
            moderator.sendMessage(Text.literal("Длительность раунда должна быть от 10 до 180 секунд."), false);
            return false;
        }
        String cleanTheme = theme == null ? "" : theme.strip();
        if (cleanTheme.isEmpty() || cleanTheme.length() > 80) {
            moderator.sendMessage(Text.literal("Тема должна содержать от 1 до 80 символов."), false);
            return false;
        }
        UUID key = session.firstId();
        if (ACTIVE.containsKey(key)) {
            moderator.sendMessage(Text.literal("Раунд уже идёт. Сначала заверши его."), false);
            return false;
        }
        RoundState state = new RoundState(session, cleanTheme, seconds, 0, seconds * TICKS_PER_SECOND,
            BattleScoreManager.score(session.firstId()), BattleScoreManager.score(session.secondId()));
        ACTIVE.put(key, state);
        announce(moderator.getServer(), "§6[Раунд] §fТема: §e" + cleanTheme
            + "§f. Выступает §b" + session.firstName() + "§f — " + seconds + " сек.");
        return true;
    }

    public static boolean startSeries(ServerPlayerEntity moderator, int bestOf) {
        BattleManager.BattleSession session = BattleManager.get(moderator);
        if (session == null) {
            moderator.sendMessage(Text.literal("Сначала начни баттл."), false);
            return false;
        }
        if (bestOf != 3 && bestOf != 5 && bestOf != 7) {
            moderator.sendMessage(Text.literal("Формат серии: best-of 3, 5 или 7."), false);
            return false;
        }
        UUID key = session.firstId();
        if (SERIES.containsKey(key)) {
            moderator.sendMessage(Text.literal("Серия уже запущена."), false);
            return false;
        }
        SERIES.put(key, new SeriesState(session, bestOf, 0, 0, 0));
        announce(moderator.getServer(), "§6[Серия] §fЗапущен формат best-of-" + bestOf
            + ". Для победы нужно " + (bestOf / 2 + 1) + " раунда.");
        return true;
    }

    public static boolean stopSeries(ServerPlayerEntity moderator) {
        BattleManager.BattleSession session = BattleManager.get(moderator);
        if (session == null || SERIES.remove(session.firstId()) == null) {
            moderator.sendMessage(Text.literal("Активной серии нет."), false);
            return false;
        }
        announce(moderator.getServer(), "§6[Серия] §fСерия остановлена.");
        return true;
    }

    public static String seriesStatus(ServerPlayerEntity player) {
        BattleManager.BattleSession session = BattleManager.get(player);
        if (session == null) return "Нет активного баттла.";
        SeriesState state = SERIES.get(session.firstId());
        if (state == null) return "Серия не запущена.";
        return "best-of-" + state.bestOf() + "; раундов завершено: " + state.completedRounds()
            + "; " + session.firstName() + ": " + state.firstWins()
            + " — " + session.secondName() + ": " + state.secondWins()
            + "; до победы нужно " + (state.bestOf() / 2 + 1) + ".";
    }

    public static boolean stop(ServerPlayerEntity moderator) {
        BattleManager.BattleSession session = BattleManager.get(moderator);
        if (session == null) {
            moderator.sendMessage(Text.literal("Ты не участвуешь в баттле."), false);
            return false;
        }
        RoundState removed = ACTIVE.remove(session.firstId());
        if (removed == null) {
            moderator.sendMessage(Text.literal("Активного раунда нет."), false);
            return false;
        }
        announce(moderator.getServer(), "§6[Раунд] §fРаунд остановлен модератором.");
        return true;
    }

    public static void onServerTick(MinecraftServer server) {
        for (Map.Entry<UUID, RoundState> entry : ACTIVE.entrySet()) {
            RoundState state = entry.getValue();
            if (!state.session().equals(BattleManager.getById(entry.getKey()))) {
                ACTIVE.remove(entry.getKey(), state);
                continue;
            }
            int remaining = state.ticksRemaining() - 1;
            if (remaining > 0) {
                ACTIVE.replace(entry.getKey(), state, state.withTicks(remaining));
                continue;
            }
            if (state.turn() == 0) {
                RoundState next = new RoundState(state.session(), state.theme(), state.seconds(),
                    1, state.seconds() * TICKS_PER_SECOND, state.firstScoreBefore(), state.secondScoreBefore());
                if (ACTIVE.replace(entry.getKey(), state, next)) {
                    announce(server, "§6[Раунд] §fВремя! Теперь выступает §c"
                        + state.session().secondName() + "§f — " + state.seconds() + " сек. Тема: §e" + state.theme());
                }
            } else if (ACTIVE.remove(entry.getKey(), state)) {
                int firstDelta = BattleScoreManager.score(state.session().firstId()) - state.firstScoreBefore();
                int secondDelta = BattleScoreManager.score(state.session().secondId()) - state.secondScoreBefore();
                String roundWinner = firstDelta > secondDelta ? state.session().firstName()
                    : secondDelta > firstDelta ? state.session().secondName() : "ничья";
                updateSeries(server, state.session(), firstDelta, secondDelta);
                announce(server, "§6[Раунд завершён] §fТема: §e" + state.theme()
                    + "§f. Баллы за раунд: §b" + state.session().firstName() + " +" + firstDelta
                    + " §f: §c" + state.session().secondName() + " +" + secondDelta
                    + "§f. Результат раунда: §a" + roundWinner
                    + "§f. Общий счёт: §b" + BattleScoreManager.score(state.session().firstId())
                    + " §f: §c" + BattleScoreManager.score(state.session().secondId())
                    + "§f. Для следующего раунда запусти /freestyle battle round start.");
            }
        }
    }

    public static String status(ServerPlayerEntity player) {
        BattleManager.BattleSession session = BattleManager.get(player);
        if (session == null) return "Нет активного баттла.";
        RoundState state = ACTIVE.get(session.firstId());
        if (state == null) return "Раунд не запущен.";
        String performer = state.turn() == 0 ? session.firstName() : session.secondName();
        int secondsLeft = (state.ticksRemaining() + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND;
        return "Тема: " + state.theme() + "; выступает: " + performer + "; осталось: " + secondsLeft + " сек.";
    }

    private static void updateSeries(MinecraftServer server, BattleManager.BattleSession session,
                                     int firstDelta, int secondDelta) {
        UUID key = session.firstId();
        SeriesState state = SERIES.get(key);
        if (state == null) return;
        int firstWins = state.firstWins() + (firstDelta > secondDelta ? 1 : 0);
        int secondWins = state.secondWins() + (secondDelta > firstDelta ? 1 : 0);
        int completed = state.completedRounds() + 1;
        int needed = state.bestOf() / 2 + 1;
        if (firstWins >= needed || secondWins >= needed) {
            SERIES.remove(key, state);
            String winner = firstWins > secondWins ? session.firstName() : session.secondName();
            announce(server, "§6[Серия завершена] §fПобедитель: §a" + winner
                + "§f. Итог по раундам: §b" + firstWins + " : " + secondWins + "§f.");
        } else {
            SERIES.replace(key, state, new SeriesState(session, state.bestOf(),
                firstWins, secondWins, completed));
            announce(server, "§6[Серия] §fПромежуточный результат: §b" + firstWins
                + " : " + secondWins + "§f. До победы нужно " + needed + " раунда.");
        }
    }

    private static void announce(MinecraftServer server, String message) {
        if (server != null) server.getPlayerManager().broadcast(Text.literal(message), false);
    }

    /** Remove timer state when the underlying duel ends. */
    public static void clear(BattleManager.BattleSession session) {
        if (session != null) {
            ACTIVE.remove(session.firstId());
            SERIES.remove(session.firstId());
        }
    }

    private record SeriesState(BattleManager.BattleSession session, int bestOf,
                               int firstWins, int secondWins, int completedRounds) {}

    private record RoundState(BattleManager.BattleSession session, String theme,
                              int seconds, int turn, int ticksRemaining,
                              int firstScoreBefore, int secondScoreBefore) {
        RoundState withTicks(int ticks) {
            return new RoundState(session, theme, seconds, turn, ticks,
                firstScoreBefore, secondScoreBefore);
        }
    }
}
