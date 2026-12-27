package com.freestyle.mod.battle;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Per-participant target words and deterministic transcript scoring. */
public final class WordRoundManager {
    private static final Map<UUID, Set<String>> TARGETS = new ConcurrentHashMap<>();
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");

    private WordRoundManager() {}

    public static boolean setTarget(ServerPlayerEntity player, String rawWords) {
        if (BattleManager.get(player) == null) {
            player.sendMessage(Text.literal("Игрок должен участвовать в активном баттле."), false);
            return false;
        }
        if (rawWords == null || rawWords.length() > 120) {
            player.sendMessage(Text.literal("Список слов слишком длинный (максимум 120 символов)."), false);
            return false;
        }
        Set<String> words = tokenize(rawWords);
        if (words.isEmpty() || words.size() > 12) {
            player.sendMessage(Text.literal("Укажи от 1 до 12 разных целевых слов."), false);
            return false;
        }
        TARGETS.put(player.getUuid(), Set.copyOf(words));
        player.sendMessage(Text.literal("Целевые слова раунда установлены: " + String.join(", ", words)), false);
        return true;
    }

    public static Evaluation evaluate(ServerPlayerEntity player, String transcript) {
        Set<String> targets = TARGETS.get(player.getUuid());
        if (targets == null || targets.isEmpty()) {
            throw new IllegalStateException("Судья ещё не задал целевые слова: /freestyle battle target <игрок> <слова>");
        }
        Set<String> spoken = tokenize(transcript == null ? "" : transcript);
        Set<String> matched = new LinkedHashSet<>(targets);
        matched.retainAll(spoken);
        int points = Math.round(10.0f * matched.size() / targets.size());
        return new Evaluation(points, matched.size(), targets.size(), String.join(", ", matched));
    }

    public static void clear(UUID playerId) {
        TARGETS.remove(playerId);
    }

    private static Set<String> tokenize(String text) {
        String normalized = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFKC);
        return Arrays.stream(SEPARATORS.split(normalized))
            .filter(token -> !token.isBlank())
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    public record Evaluation(int points, int matched, int total, String matchedWords) {}
}
