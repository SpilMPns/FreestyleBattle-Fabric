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
        RoundState state = new RoundState(session, cleanTheme, seconds, 0, seconds * TICKS_PER_SECOND);
        ACTIVE.put(key, state);
        announce(moderator.getServer(), "§6[Раунд] §fТема: §e" + cleanTheme
            + "§f. Выступает §b" + session.firstName() + "§f — " + seconds + " сек.");
        return true;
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
                    1, state.seconds() * TICKS_PER_SECOND);
                if (ACTIVE.replace(entry.getKey(), state, next)) {
                    announce(server, "§6[Раунд] §fВремя! Теперь выступает §c"
                        + state.session().secondName() + "§f — " + state.seconds() + " сек. Тема: §e" + state.theme());
                }
            } else if (ACTIVE.remove(entry.getKey(), state)) {
                announce(server, "§6[Раунд] §fОба выступления завершены. Тема: §e"
                    + state.theme() + "§f. Оцените выступления командами /freestyle battle judge или /freestyle battle ai-judge.");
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

    private static void announce(MinecraftServer server, String message) {
        if (server != null) server.getPlayerManager().broadcast(Text.literal(message), false);
    }

    private record RoundState(BattleManager.BattleSession session, String theme,
                              int seconds, int turn, int ticksRemaining) {
        RoundState withTicks(int ticks) {
            return new RoundState(session, theme, seconds, turn, ticks);
        }
    }
}
