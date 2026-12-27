package com.freestyle.mod.command;

import com.freestyle.mod.battle.BattleManager;
import com.freestyle.mod.battle.BattleRoundManager;
import com.freestyle.mod.battle.BattleManager.BattleSession;
import com.freestyle.mod.config.FreestyleConfig;
import com.freestyle.mod.judge.GeminiAiJudge;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.EntityArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.freestyle.mod.battle.BattleScoreManager;
import com.freestyle.mod.battle.WordRoundManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Commands for diagnostics and the first playable server-side battle flow. */
public final class FreestyleCommands {
    private FreestyleCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            registerCommands(dispatcher));
    }

    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(literal("freestyle")
            .then(literal("ai")
                .requires(source -> source.hasPermissionLevel(2))
                .then(literal("test").executes(context -> {
                    ServerCommandSource source = context.getSource();
                    if (FreestyleConfig.geminiApiKey.isBlank()) {
                        source.sendFeedback(() -> Text.literal("Gemini API key не задан. Укажи geminiApiKey в config/freestyle.properties."), false);
                        return 0;
                    }
                    source.sendFeedback(() -> Text.literal("Проверяю подключение к Gemini AI..."), false);
                    GeminiAiJudge.testConnection().whenComplete((answer, error) ->
                        source.getServer().execute(() -> {
                            if (error == null) {
                                source.sendFeedback(() -> Text.literal("Gemini доступен (" + answer.model()
                                    + "): " + answer.text()), false);
                            } else {
                                Throwable cause = error.getCause() != null ? error.getCause() : error;
                                source.sendFeedback(() -> Text.literal("Gemini test failed: "
                                    + cause.getClass().getSimpleName() + ": " + cause.getMessage()), false);
                            }
                        }));
                    return 1;
                })))
            .then(literal("status").executes(context -> {
                ServerCommandSource source = context.getSource();
                ServerPlayerEntity player = source.getPlayerOrThrow();
                BattleSession session = BattleManager.get(player);
                source.sendFeedback(() -> Text.literal("FreestyleBattle Fabric активен."), false);
                source.sendFeedback(() -> Text.literal("peacefulCombat=" + FreestyleConfig.peacefulCombat
                    + ", autoChallenge=" + FreestyleConfig.autoChallenge
                    + ", loyalty=" + FreestyleConfig.loyaltyEnabled), false);
                if (session == null) {
                    source.sendFeedback(() -> Text.literal("Сейчас ты не участвуешь в баттле."), false);
                } else {
                    source.sendFeedback(() -> Text.literal("Текущий баттл: " + session.firstName()
                        + " против " + session.secondName()), false);
                    source.sendFeedback(() -> Text.literal("Счёт: " + BattleScoreManager.score(session.firstId())
                        + " : " + BattleScoreManager.score(session.secondId())), false);
                }
                return 1;
            }))
            .then(literal("battle")
                .then(literal("start")
                    .then(argument("opponent", EntityArgumentType.player())
                        .executes(context -> {
                            ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                            ServerPlayerEntity opponent = EntityArgumentType.getPlayer(context, "opponent");
                            return BattleManager.start(player, opponent) ? 1 : 0;
                        })))
                .then(literal("series").requires(source -> source.hasPermissionLevel(2))
                    .then(literal("start")
                        .then(argument("bestOf", IntegerArgumentType.integer(3, 7))
                            .executes(context -> BattleRoundManager.startSeries(
                                context.getSource().getPlayerOrThrow(),
                                IntegerArgumentType.getInteger(context, "bestOf")) ? 1 : 0)))
                    .then(literal("status").executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                        context.getSource().sendFeedback(() -> Text.literal(BattleRoundManager.seriesStatus(player)), false);
                        return 1;
                    }))
                    .then(literal("stop").executes(context ->
                        BattleRoundManager.stopSeries(context.getSource().getPlayerOrThrow()) ? 1 : 0)))
                .then(literal("music").requires(source -> source.hasPermissionLevel(2))
                    .then(literal("mode")
                        .then(argument("mode", com.mojang.brigadier.arguments.StringArgumentType.word())
                            .suggests((context, builder) -> {
                                builder.suggest("random"); builder.suggest("fixed"); builder.suggest("off");
                                return builder.buildFuture();
                            })
                            .executes(context -> BattleRoundManager.configureMusic(
                                context.getSource().getPlayerOrThrow(),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "mode"),
                                0, null) ? 1 : 0)))
                    .then(literal("tier")
                        .then(argument("tier", IntegerArgumentType.integer(1, 5))
                            .executes(context -> BattleRoundManager.configureMusic(
                                context.getSource().getPlayerOrThrow(), null,
                                IntegerArgumentType.getInteger(context, "tier"), null) ? 1 : 0)))
                    .then(literal("beat")
                        .then(argument("beatId", com.mojang.brigadier.arguments.StringArgumentType.word())
                            .suggests((context, builder) -> {
                                for (int i = 1; i <= 50; i++) {
                                    String id = String.format(java.util.Locale.ROOT, "%02d", i);
                                    builder.suggest(id); builder.suggest(id + "b");
                                }
                                return builder.buildFuture();
                            })
                            .executes(context -> BattleRoundManager.configureMusic(
                                context.getSource().getPlayerOrThrow(), "fixed", 0,
                                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "beatId")) ? 1 : 0)))
                    .then(literal("status").executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                        context.getSource().sendFeedback(() -> Text.literal(BattleRoundManager.musicStatus(player)), false);
                        return 1;
                    }))
                    .then(literal("mode")
                        .then(argument("mode", com.mojang.brigadier.arguments.StringArgumentType.word())
                            .suggests((context, builder) -> {
                                builder.suggest("random");
                                builder.suggest("fixed");
                                builder.suggest("off");
                                return builder.buildFuture();
                            })
                            .executes(context -> BattleRoundManager.configureMusic(
                                context.getSource().getPlayerOrThrow(),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "mode"), 0, null) ? 1 : 0)))
                    .then(literal("tier")
                        .then(argument("tier", IntegerArgumentType.integer(1, 5))
                            .executes(context -> BattleRoundManager.configureMusic(
                                context.getSource().getPlayerOrThrow(), null,
                                IntegerArgumentType.getInteger(context, "tier"), null) ? 1 : 0)))
                    .then(literal("beat")
                        .then(argument("id", com.mojang.brigadier.arguments.StringArgumentType.word())
                            .suggests((context, builder) -> {
                                com.freestyle.mod.client.BeatCatalog.all().forEach(beat -> builder.suggest(beat.id()));
                                return builder.buildFuture();
                            })
                            .executes(context -> BattleRoundManager.configureMusic(
                                context.getSource().getPlayerOrThrow(), "fixed", 0,
                                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "id")) ? 1 : 0))))
                .then(literal("round").requires(source -> source.hasPermissionLevel(2))
                    .then(literal("start")
                        .then(argument("seconds", IntegerArgumentType.integer(10, 180))
                            .then(argument("theme", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(context -> BattleRoundManager.start(
                                    context.getSource().getPlayerOrThrow(),
                                    IntegerArgumentType.getInteger(context, "seconds"),
                                    com.mojang.brigadier.arguments.StringArgumentType.getString(context, "theme")) ? 1 : 0))))
                    .then(literal("stop").executes(context ->
                        BattleRoundManager.stop(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                    .then(literal("status").executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                        context.getSource().sendFeedback(() -> Text.literal(BattleRoundManager.status(player)), false);
                        return 1;
                    })))
                .then(literal("music").requires(source -> source.hasPermissionLevel(2))
                    .then(literal("status").executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                        context.getSource().sendFeedback(() -> Text.literal(BattleRoundManager.musicStatus(player)), false);
                        return 1;
                    }))
                    .then(literal("off").executes(context ->
                        BattleRoundManager.configureMusic(context.getSource().getPlayerOrThrow(), "off", 1, "01") ? 1 : 0))
                    .then(literal("random")
                        .then(argument("tier", IntegerArgumentType.integer(1, 5))
                            .executes(context -> BattleRoundManager.configureMusic(
                                context.getSource().getPlayerOrThrow(), "random",
                                IntegerArgumentType.getInteger(context, "tier"), "01") ? 1 : 0)))
                    .then(literal("fixed")
                        .then(argument("beat", com.mojang.brigadier.arguments.StringArgumentType.word())
                            .suggests((context, builder) -> {
                                com.freestyle.mod.client.BeatCatalog.all().forEach(beat -> builder.suggest(beat.id()));
                                return builder.buildFuture();
                            })
                            .executes(context -> BattleRoundManager.configureMusic(
                                context.getSource().getPlayerOrThrow(), "fixed", 1,
                                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "beat")) ? 1 : 0))))
                .then(literal("beat").requires(source -> source.hasPermissionLevel(2))
                    .then(argument("id", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((context, builder) -> {
                            com.freestyle.mod.client.BeatCatalog.all().forEach(beat -> builder.suggest(beat.id()));
                            return builder.buildFuture();
                        })
                        .executes(context -> BattleRoundManager.configureMusic(
                            context.getSource().getPlayerOrThrow(), "fixed", 1,
                            com.mojang.brigadier.arguments.StringArgumentType.getString(context, "id")) ? 1 : 0)))
                .then(literal("stop").executes(context ->
                    BattleManager.end(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                .then(literal("score").requires(source -> source.hasPermissionLevel(2))
                    .then(argument("points", IntegerArgumentType.integer(0, 10))
                        .executes(context -> BattleScoreManager.submit(
                            context.getSource().getPlayerOrThrow(),
                            IntegerArgumentType.getInteger(context, "points")) ? 1 : 0)))
                 .then(literal("target").requires(source -> source.hasPermissionLevel(2))
                    .then(argument("player", EntityArgumentType.player())
                        .then(argument("words", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                            .executes(context -> WordRoundManager.setTarget(
                                EntityArgumentType.getPlayer(context, "player"),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "words")) ? 1 : 0))))
                .then(literal("ai-judge").requires(source -> source.hasPermissionLevel(2))
                    .then(argument("text", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                        .executes(context -> BattleScoreManager.judgeTranscript(
                            context.getSource().getPlayerOrThrow(),
                            com.mojang.brigadier.arguments.StringArgumentType.getString(context, "text")) ? 1 : 0)))
                .then(literal("transcript")
                    .then(argument("text", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                        .executes(context -> BattleScoreManager.submitTranscript(
                            context.getSource().getPlayerOrThrow(),
                            com.mojang.brigadier.arguments.StringArgumentType.getString(context, "text")) ? 1 : 0)))
                .then(literal("judge").requires(source -> source.hasPermissionLevel(2))
                    .then(argument("player", EntityArgumentType.player())
                        .then(argument("points", IntegerArgumentType.integer(0, 10))
                            .executes(context -> BattleScoreManager.judge(
                                EntityArgumentType.getPlayer(context, "player"),
                                IntegerArgumentType.getInteger(context, "points")) ? 1 : 0)))))
            .then(literal("reload").requires(source -> source.hasPermissionLevel(2)).executes(context -> {
                FreestyleConfig.load();
                context.getSource().sendFeedback(() -> Text.literal("FreestyleBattle config reloaded."), true);
                return 1;
            }))
        );
    }
}
