package com.freestyle.mod.battle;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reciprocal-hit PvP challenge flow from the original mod.
 * A first hit sends a challenge; the target accepts by hitting back
 * before the ten-second deadline. Player-vs-player damage is cancelled.
 */
public final class PvpChallengeManager {
    private static final long CHALLENGE_WINDOW_MS = 10_000L;
    private static final double MAX_DISTANCE_SQUARED = 16.0 * 16.0;
    private static final Map<UUID, Challenge> CHALLENGES = new ConcurrentHashMap<>();

    private PvpChallengeManager() {}

    public static void register() {
        AttackEntityCallback.EVENT.register((player, world, hand, target, hitResult) -> {
            if (!(target instanceof PlayerEntity)) return ActionResult.PASS;
            if (world.isClient) return ActionResult.FAIL;

            if (player instanceof ServerPlayerEntity attacker
                && target instanceof ServerPlayerEntity defender) {
                handleHit(attacker, defender);
            }
            return ActionResult.FAIL;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = System.currentTimeMillis();
            CHALLENGES.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now);
        });
    }

    private static void handleHit(ServerPlayerEntity attacker, ServerPlayerEntity defender) {
        if (!attacker.isAlive() || !defender.isAlive()) return;
        if (attacker.getServer() != defender.getServer()) return;

        if (BattleManager.get(attacker) != null || BattleManager.get(defender) != null) {
            attacker.sendMessage(Text.literal("Один из игроков уже участвует в баттле."), true);
            return;
        }

        if (attacker.squaredDistanceTo(defender) > MAX_DISTANCE_SQUARED) {
            attacker.sendMessage(Text.literal("Слишком далеко для вызова на баттл (максимум 16 блоков)."), true);
            return;
        }

        long now = System.currentTimeMillis();
        Challenge reverse = CHALLENGES.get(defender.getUuid());

        // The challenged player accepts by hitting the challenger back.
        if (reverse != null
            && reverse.targetId().equals(attacker.getUuid())
            && reverse.expiresAt() >= now) {
            CHALLENGES.remove(defender.getUuid(), reverse);
            CHALLENGES.remove(attacker.getUuid());
            attacker.sendMessage(Text.literal("Вызов принят! Баттл начинается."), true);
            defender.sendMessage(Text.literal("Ты принял вызов! Баттл начинается."), true);
            BattleManager.start(attacker, defender);
            return;
        }

        Challenge current = CHALLENGES.get(attacker.getUuid());
        if (current != null && current.targetId().equals(defender.getUuid())
            && current.expiresAt() >= now) {
            attacker.sendMessage(Text.literal("Вызов уже отправлен. Жди ответного удара."), true);
            return;
        }

        CHALLENGES.put(attacker.getUuid(),
            new Challenge(defender.getUuid(), now + CHALLENGE_WINDOW_MS));
        defender.sendMessage(Text.literal("§6[FreestyleBattle] §f" + attacker.getGameProfile().getName()
            + " вызывает тебя на баттл! Ударь в ответ в течение 10 секунд, чтобы принять вызов."), false);
        attacker.sendMessage(Text.literal("§6[FreestyleBattle] §fВызов отправлен игроку "
            + defender.getGameProfile().getName() + ". Жди ответного удара (10 секунд)."), true);
    }

    public static void onDisconnect(ServerPlayerEntity player) {
        CHALLENGES.remove(player.getUuid());
        CHALLENGES.entrySet().removeIf(entry -> entry.getValue().targetId().equals(player.getUuid()));
    }

    private record Challenge(UUID targetId, long expiresAt) {}
}
