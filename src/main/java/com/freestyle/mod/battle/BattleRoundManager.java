package com.freestyle.mod.battle;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import com.freestyle.mod.client.BeatCatalog;
import com.freestyle.mod.network.BeatNetwork;
import com.freestyle.mod.network.BattleUiNetwork;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative timed two-performer rounds for an active duel. */
public final class BattleRoundManager {
    private static final Map<UUID, RoundState> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, SeriesState> SERIES = new ConcurrentHashMap<>();
    private static final Map<UUID, MusicSettings> MUSIC = new ConcurrentHashMap<>();
    private static final Map<UUID, PendingRound> PENDING_SERIES_ROUNDS = new ConcurrentHashMap<>();
    private static final int TICKS_PER_SECOND = 20;
    private static final int SERIES_BREAK_TICKS = 5 * TICKS_PER_SECOND;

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
        PENDING_SERIES_ROUNDS.remove(key);
        MusicSettings music = MUSIC.getOrDefault(key, MusicSettings.DEFAULT);
        boolean musicEnabled = !music.mode().equals("off");
        BeatCatalog.Beat beat = null;
        if (musicEnabled) {
            beat = music.mode().equals("fixed")
                ? BeatCatalog.byId(music.beatId())
                : BeatCatalog.randomForTier(music.tier(), music.beatId());
            if (beat == null) beat = BeatCatalog.randomForTier(music.tier(), "");
            if (music.mode().equals("random")) {
                MUSIC.put(key, new MusicSettings(music.mode(), music.tier(), beat.id()));
            }
        }
        RoundState state = new RoundState(session, cleanTheme, seconds, 0, seconds * TICKS_PER_SECOND,
            BattleScoreManager.score(session.firstId()), BattleScoreManager.score(session.secondId()),
            musicEnabled ? beat.id() : "OFF", musicEnabled ? beat.bpm() : 0.0,
            musicEnabled ? 1 : 0, 0);
        ACTIVE.put(key, state);
        sendBeatPlayback(moderator.getServer(), session, musicEnabled ? beat.id() : null);
        sendUi(moderator.getServer(), state);
        announce(moderator.getServer(), "§6[Раунд] §fТема: §e" + cleanTheme
            + "§f. Выступает §b" + session.firstName() + "§f — " + seconds + " сек. Бит §d"
            + (musicEnabled ? beat.id() + "§f (" + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm())
                + " BPM), метроном синхронизирован для участников." : "музыка отключена для этого раунда."));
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
        PENDING_SERIES_ROUNDS.remove(session.firstId());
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
        sendBeatPlayback(moderator.getServer(), removed.session(), null);
        closeUi(moderator.getServer(), removed.session());
        announce(moderator.getServer(), "§6[Раунд] §fРаунд остановлен модератором.");
        return true;
    }

    public static boolean configureMusic(ServerPlayerEntity player, String mode, int tier, String beatId) {
        BattleManager.BattleSession session = BattleManager.get(player);
        if (session == null) {
            player.sendMessage(Text.literal("Сначала начни баттл."), false);
            return false;
        }
        MusicSettings current = MUSIC.getOrDefault(session.firstId(), MusicSettings.DEFAULT);
        String selectedMode = mode == null ? current.mode() : mode;
        int selectedTier = tier < 1 ? current.tier() : tier;
        String cleanId = beatId == null ? current.beatId() : beatId.toLowerCase(java.util.Locale.ROOT);
        if (!selectedMode.equals("random") && !selectedMode.equals("fixed") && !selectedMode.equals("off")) {
            player.sendMessage(Text.literal("Режим: random, fixed или off."), false);
            return false;
        }
        if (selectedTier < 1 || selectedTier > 5) {
            player.sendMessage(Text.literal("Уровень бита должен быть от 1 до 5."), false);
            return false;
        }
        BeatCatalog.Beat selected = BeatCatalog.byId(cleanId);
        if (selected == null) {
            player.sendMessage(Text.literal("Неизвестный бит. Используй ID от 01 до 50 и варианты с b."), false);
            return false;
        }
        MUSIC.put(session.firstId(), new MusicSettings(selectedMode, selectedTier, cleanId));
        player.sendMessage(Text.literal("Музыка баттла: режим " + selectedMode + ", уровень " + selectedTier
            + ", бит " + cleanId + ". Настройка применится к следующему раунду."), false);
        return true;
    }

    public static String musicStatus(ServerPlayerEntity player) {
        BattleManager.BattleSession session = BattleManager.get(player);
        if (session == null) return "Нет активного баттла.";
        MusicSettings settings = MUSIC.getOrDefault(session.firstId(), MusicSettings.DEFAULT);
        return "Режим: " + settings.mode() + "; уровень: " + settings.tier()
            + "; выбранный бит: " + settings.beatId() + ".";
    }

    public static void onServerTick(MinecraftServer server) {
        for (Map.Entry<UUID, PendingRound> entry : PENDING_SERIES_ROUNDS.entrySet()) {
            PendingRound pending = entry.getValue();
            int remaining = pending.ticksRemaining() - 1;
            if (remaining > 0) {
                PENDING_SERIES_ROUNDS.replace(entry.getKey(), pending, pending.withTicks(remaining));
                continue;
            }
            if (!PENDING_SERIES_ROUNDS.remove(entry.getKey(), pending)) continue;
            ServerPlayerEntity moderator = server.getPlayerManager().getPlayer(pending.session().firstId());
            if (moderator != null && BattleManager.getById(entry.getKey()) != null
                && SERIES.containsKey(entry.getKey())) {
                start(moderator, pending.seconds(), pending.theme());
            } else {
                SERIES.remove(entry.getKey());
                announce(server, "§6[Серия] §fАвтопродолжение отменено: участник вышел или баттл завершён.");
            }
        }

        for (Map.Entry<UUID, RoundState> entry : ACTIVE.entrySet()) {
            RoundState state = entry.getValue();
            if (!state.session().equals(BattleManager.getById(entry.getKey()))) {
                ACTIVE.remove(entry.getKey(), state);
                continue;
            }
            int remaining = state.ticksRemaining() - 1;
            int beatCountdown = state.beatTicksRemaining();
            if (state.bpm() > 0.0) {
                beatCountdown--;
                if (beatCountdown <= 0) {
                    beatCountdown = Math.max(1, (int) Math.round(1200.0 / state.bpm()));
                }
            }
            if (remaining > 0) {
                RoundState updated = state.withClock(remaining, beatCountdown,
                    state.beatIndex() + (state.bpm() > 0.0 && state.beatTicksRemaining() <= 1 ? 1 : 0));
                if (ACTIVE.replace(entry.getKey(), state, updated) && remaining % TICKS_PER_SECOND == 0) {
                    sendUi(server, updated);
                }
                continue;
            }
            if (state.turn() == 0) {
                RoundState next = new RoundState(state.session(), state.theme(), state.seconds(),
                    1, state.seconds() * TICKS_PER_SECOND, state.firstScoreBefore(), state.secondScoreBefore(),
                    state.beatId(), state.bpm(),
                    state.bpm() > 0.0 ? 1 : 0, 0);
                if (ACTIVE.replace(entry.getKey(), state, next)) {
                    sendUi(server, next);
                    announce(server, "§6[Раунд] §fВремя! Теперь выступает §c"
                        + state.session().secondName() + "§f — " + state.seconds() + " сек. Тема: §e" + state.theme());
                }
            } else if (ACTIVE.remove(entry.getKey(), state)) {
                sendBeatPlayback(server, state.session(), null);
                closeUi(server, state.session());
                int firstDelta = BattleScoreManager.score(state.session().firstId()) - state.firstScoreBefore();
                int secondDelta = BattleScoreManager.score(state.session().secondId()) - state.secondScoreBefore();
                String roundWinner = firstDelta > secondDelta ? state.session().firstName()
                    : secondDelta > firstDelta ? state.session().secondName() : "ничья";
                updateSeries(server, state.session(), firstDelta, secondDelta);
                if (SERIES.containsKey(entry.getKey())) {
                    PENDING_SERIES_ROUNDS.put(entry.getKey(), new PendingRound(
                        state.session(), state.theme(), state.seconds(), SERIES_BREAK_TICKS));
                    announce(server, "§6[Серия] §fСледующий раунд начнётся автоматически через 5 секунд.");
                }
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
        String music = state.bpm() > 0.0
            ? "Бит " + state.beatId() + " (" + String.format(java.util.Locale.ROOT, "%.1f", state.bpm()) + " BPM)"
            : "Музыка выключена";
        return "Тема: " + state.theme() + "; выступает: " + performer + "; осталось: "
            + secondsLeft + " сек.; " + music + ".";
    }

    private static void sendUi(MinecraftServer server, RoundState state) {
        if (server == null || state == null) return;
        BattleManager.BattleSession session = state.session();
        ServerPlayerEntity first = server.getPlayerManager().getPlayer(session.firstId());
        ServerPlayerEntity second = server.getPlayerManager().getPlayer(session.secondId());
        String performer = state.turn() == 0 ? session.firstName() : session.secondName();
        int secondsLeft = (state.ticksRemaining() + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND;
        int firstScore = BattleScoreManager.score(session.firstId());
        int secondScore = BattleScoreManager.score(session.secondId());
        if (first != null) {
            BattleUiNetwork.sendPvp(first, state.theme(), performer, session.firstName(),
                session.secondName(), state.turn(), firstScore, secondScore, secondsLeft, state.turn() == 0);
        }
        if (second != null) {
            BattleUiNetwork.sendPvp(second, state.theme(), performer, session.secondName(),
                session.firstName(), state.turn(), secondScore, firstScore, secondsLeft, state.turn() == 1);
        }
    }

    private static void closeUi(MinecraftServer server, BattleManager.BattleSession session) {
        if (server == null || session == null) return;
        BattleUiNetwork.close(server.getPlayerManager().getPlayer(session.firstId()));
        BattleUiNetwork.close(server.getPlayerManager().getPlayer(session.secondId()));
    }

    private static void sendBeatPlayback(MinecraftServer server, BattleManager.BattleSession session, String beatId) {
        if (server == null || session == null) return;
        ServerPlayerEntity first = server.getPlayerManager().getPlayer(session.firstId());
        ServerPlayerEntity second = server.getPlayerManager().getPlayer(session.secondId());
        if (beatId == null) {
            BeatNetwork.stop(first);
            BeatNetwork.stop(second);
        } else {
            // One absolute target is shared by both clients to reduce packet-arrival skew.
            long startAtMillis = System.currentTimeMillis() + 1_500L;
            BeatNetwork.start(first, beatId, startAtMillis);
            BeatNetwork.start(second, beatId, startAtMillis);
        }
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
    public static void clear(BattleManager.BattleSession session, MinecraftServer server) {
        if (session != null) {
            sendBeatPlayback(server, session, null);
            closeUi(server, session);
            ACTIVE.remove(session.firstId());
            SERIES.remove(session.firstId());
            PENDING_SERIES_ROUNDS.remove(session.firstId());
            MUSIC.remove(session.firstId());
        }
    }

    private record MusicSettings(String mode, int tier, String beatId) {
        private static final MusicSettings DEFAULT = new MusicSettings("random", 1, "01");
    }

    private record SeriesState(BattleManager.BattleSession session, int bestOf,
                               int firstWins, int secondWins, int completedRounds) {}

    private record PendingRound(BattleManager.BattleSession session, String theme,
                                int seconds, int ticksRemaining) {
        PendingRound withTicks(int ticks) {
            return new PendingRound(session, theme, seconds, ticks);
        }
    }

    private record RoundState(BattleManager.BattleSession session, String theme,
                              int seconds, int turn, int ticksRemaining,
                              int firstScoreBefore, int secondScoreBefore,
                              String beatId, double bpm, int beatTicksRemaining, long beatIndex) {
        RoundState withClock(int ticks, int beatTicks, long nextBeatIndex) {
            return new RoundState(session, theme, seconds, turn, ticks,
                firstScoreBefore, secondScoreBefore, beatId, bpm, beatTicks, nextBeatIndex);
        }
    }
}
