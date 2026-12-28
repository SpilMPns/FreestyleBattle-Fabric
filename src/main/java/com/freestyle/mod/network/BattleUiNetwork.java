package com.freestyle.mod.network;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

/** Sends authoritative battle state to the participant's dedicated GUI. */
public final class BattleUiNetwork {
    private BattleUiNetwork() {}

    public static void send(ServerPlayerEntity player, String action, String opponent, String verse,
                            int round, int playerScore, int mobScore, int secondsLeft,
                            boolean awaitingPlayer, boolean judging, String feedback) {
        if (player == null || !ServerPlayNetworking.canSend(player, BattleUiPayload.ID)) return;
        JsonObject data = new JsonObject();
        data.addProperty("action", action);
        data.addProperty("opponent", opponent == null ? "" : opponent);
        data.addProperty("verse", verse == null ? "" : verse);
        data.addProperty("round", round);
        data.addProperty("playerScore", playerScore);
        data.addProperty("mobScore", mobScore);
        data.addProperty("secondsLeft", secondsLeft);
        data.addProperty("awaitingPlayer", awaitingPlayer);
        data.addProperty("judging", judging);
        data.addProperty("feedback", feedback == null ? "" : feedback);
        ServerPlayNetworking.send(player, new BattleUiPayload(data.toString()));
    }

    public static void sendPvp(ServerPlayerEntity player, String theme, String performer,
                                String firstName, String secondName, int turn,
                                int firstScore, int secondScore, int secondsLeft,
                                boolean playerTurn) {
        if (player == null || !ServerPlayNetworking.canSend(player, BattleUiPayload.ID)) return;
        JsonObject data = new JsonObject();
        data.addProperty("action", "update");
        data.addProperty("battleType", "pvp");
        data.addProperty("theme", theme == null ? "" : theme);
        data.addProperty("performer", performer == null ? "" : performer);
        data.addProperty("firstName", firstName == null ? "" : firstName);
        data.addProperty("secondName", secondName == null ? "" : secondName);
        data.addProperty("round", turn + 1);
        data.addProperty("playerScore", firstScore);
        data.addProperty("mobScore", secondScore);
        data.addProperty("secondsLeft", secondsLeft);
        data.addProperty("awaitingPlayer", playerTurn);
        data.addProperty("judging", false);
        data.addProperty("feedback", "");
        data.addProperty("opponent", secondName == null ? "" : secondName);
        data.addProperty("verse", "");
        ServerPlayNetworking.send(player, new BattleUiPayload(data.toString()));
    }

    public static void finishPvp(ServerPlayerEntity player, String theme, String opponent,
                                  int ownScore, int opponentScore, String result) {
        if (player == null || !ServerPlayNetworking.canSend(player, BattleUiPayload.ID)) return;
        JsonObject data = new JsonObject();
        data.addProperty("action", "finish");
        data.addProperty("battleType", "pvp");
        data.addProperty("theme", theme == null ? "" : theme);
        data.addProperty("opponent", opponent == null ? "" : opponent);
        data.addProperty("round", 2);
        data.addProperty("playerScore", ownScore);
        data.addProperty("mobScore", opponentScore);
        data.addProperty("secondsLeft", 0);
        data.addProperty("awaitingPlayer", false);
        data.addProperty("judging", false);
        data.addProperty("feedback", result == null ? "" : result);
        data.addProperty("performer", "");
        data.addProperty("verse", "");
        ServerPlayNetworking.send(player, new BattleUiPayload(data.toString()));
    }

    public static void close(ServerPlayerEntity player) {
        send(player, "close", "", "", 0, 0, 0, 0, false, false, "");
    }
}
