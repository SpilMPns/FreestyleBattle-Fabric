package com.freestyle.mod.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import com.freestyle.mod.network.BeatPlaybackPayload;
import com.freestyle.mod.network.BattleUiPayload;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Client-side controls and lightweight battle HUD. */
public final class FreestyleClient implements ClientModInitializer {
    private static KeyBinding toggleBeat;
    private static KeyBinding toggleMic;
    private static KeyBinding openMusic;

    private static String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        String message = cause.getMessage();
        return message == null ? cause.getClass().getSimpleName() : message;
    }

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(BeatPlaybackPayload.ID, (payload, context) -> {
            if (payload.action().equals("start")) BeatTrackPlayer.start(payload.beatId(), payload.startAtMillis());
            else if (payload.action().equals("stop")) BeatTrackPlayer.stop();
        });
        ClientPlayNetworking.registerGlobalReceiver(BattleUiPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                JsonObject data = JsonParser.parseString(payload.json()).getAsJsonObject();
                String action = data.has("action") ? data.get("action").getAsString() : "update";
                if ("close".equals(action)) {
                    if (context.client().currentScreen instanceof MobBattleScreen) {
                        context.client().setScreen(null);
                    }
                    return;
                }
                MobBattleScreen screen;
                if (context.client().currentScreen instanceof MobBattleScreen current) {
                    screen = current;
                } else {
                    screen = new MobBattleScreen();
                    context.client().setScreen(screen);
                }
                screen.apply(payload.json());
            });
        });

        toggleBeat = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.freestyle.toggle_beat",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_N,
            "category.freestyle.controls"
        ));

        toggleMic = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.freestyle.toggle_mic",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "category.freestyle.controls"
        ));

        openMusic = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.freestyle.open_music",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_M,
            "category.freestyle.controls"
        ));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("freestylebeat")
                .then(ClientCommandManager.literal("stop").executes(context -> {
                    BeatPlayer.stop();
                    context.getSource().sendFeedback(Text.literal("§7Метроном остановлен."));
                    return 1;
                }))
                .then(ClientCommandManager.argument("tier", IntegerArgumentType.integer(1, 5))
                    .executes(context -> {
                        int tier = IntegerArgumentType.getInteger(context, "tier");
                        BeatCatalog.Beat beat = BeatPlayer.startRandom(tier);
                        context.getSource().sendFeedback(Text.literal(
                            "§6Бит " + beat.id() + " §7— " + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm()) + " BPM"
                        ));
                        return 1;
                    }))
                .executes(context -> {
                    BeatCatalog.Beat beat = BeatPlayer.startRandom(1);
                    context.getSource().sendFeedback(Text.literal(
                        "§6Бит " + beat.id() + " §7— " + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm()) + " BPM"
                    ));
                    return 1;
                }))
        );

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("freestylemic")
                .then(ClientCommandManager.literal("start").executes(context -> {
                    boolean started = MicRecorder.start(MinecraftClient.getInstance().runDirectory.toPath());
                    context.getSource().sendFeedback(Text.literal(started
                        ? "§cЗапись микрофона началась. Нажми stop для сохранения."
                        : "§e" + MicRecorder.status()));
                    return started ? 1 : 0;
                }))
                .then(ClientCommandManager.literal("stop").executes(context -> {
                    boolean stopped = MicRecorder.stop();
                    context.getSource().sendFeedback(Text.literal(stopped
                        ? "§7Останавливаю и сохраняю WAV…"
                        : "§eСейчас запись не идёт."));
                    return stopped ? 1 : 0;
                }))
                .then(ClientCommandManager.literal("status").executes(context -> {
                    context.getSource().sendFeedback(Text.literal("§7" + MicRecorder.status()));
                    return 1;
                }))
                .executes(context -> {
                    context.getSource().sendFeedback(Text.literal("§7Использование: /freestylemic start|stop|status"));
                    return 1;
                }))
        );


        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("freestylevoice")
                .then(ClientCommandManager.literal("status").executes(context -> {
                    context.getSource().sendFeedback(Text.literal("§7" + VoskVoiceService.status()));
                    return 1;
                }))
                .then(ClientCommandManager.literal("submit").executes(context -> {
                    String transcript = VoskVoiceService.lastTranscript();
                    if (transcript == null || transcript.isBlank()) {
                        context.getSource().sendFeedback(Text.literal("§eСначала выполни /freestylevoice recognize ru|en."));
                        return 0;
                    }
                    if (transcript.length() > 1000) {
                        context.getSource().sendFeedback(Text.literal("§cТекст слишком длинный для отправки на сервер."));
                        return 0;
                    }
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.player == null || client.player.networkHandler == null) {
                        context.getSource().sendFeedback(Text.literal("§cНет подключения к серверу."));
                        return 0;
                    }
                    client.player.networkHandler.sendChatCommand("freestyle battle transcript " + transcript);
                    context.getSource().sendFeedback(Text.literal("§aОтправлен только распознанный текст; WAV-файл остаётся на устройстве."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("model")
                    .then(ClientCommandManager.argument("language", StringArgumentType.word())
                        .suggests((context, builder) -> {
                            builder.suggest("ru");
                            builder.suggest("en");
                            return builder.buildFuture();
                        })
                        .executes(context -> {
                            String language = StringArgumentType.getString(context, "language");
                            MinecraftClient client = MinecraftClient.getInstance();
                            context.getSource().sendFeedback(Text.literal("§eЗагружаю/проверяю Vosk-модель " + language + "…"));
                            VoskVoiceService.loadModel(client.runDirectory.toPath(), language)
                                .whenComplete((message, error) -> client.execute(() -> {
                                    if (client.player != null) client.player.sendMessage(Text.literal(
                                        error == null ? "§a" + message : "§c" + rootMessage(error)
                                    ), false);
                                }));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("recognize")
                    .then(ClientCommandManager.argument("language", StringArgumentType.word())
                        .suggests((context, builder) -> {
                            builder.suggest("ru");
                            builder.suggest("en");
                            return builder.buildFuture();
                        })
                        .executes(context -> {
                            String language = StringArgumentType.getString(context, "language");
                            MinecraftClient client = MinecraftClient.getInstance();
                            context.getSource().sendFeedback(Text.literal("§eРаспознаю последнюю WAV-запись…"));
                            VoskVoiceService.recognizeLatest(client.runDirectory.toPath(), language)
                                .whenComplete((message, error) -> client.execute(() -> {
                                    if (client.player != null) client.player.sendMessage(Text.literal(
                                        error == null ? "§a" + message : "§c" + rootMessage(error)
                                    ), false);
                                }));
                            return 1;
                        })))
                .executes(context -> {
                    context.getSource().sendFeedback(Text.literal("§7Использование: /freestylevoice model ru|en, recognize ru|en, status, submit"));
                    return 1;
                }))
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            BeatPlayer.tick(client);
            BeatTrackPlayer.tick(client);
            while (openMusic.wasPressed()) {
                if (client.player != null) {
                    client.setScreen(new BattleMusicScreen());
                }
            }
            while (toggleBeat.wasPressed()) {
                if (BeatPlayer.isPlaying()) {
                    BeatPlayer.stop();
                    if (client.player != null) client.player.sendMessage(Text.literal("§7Метроном остановлен."), true);
                } else {
                    BeatCatalog.Beat beat = BeatPlayer.startRandom(1);
                    if (client.player != null) client.player.sendMessage(Text.literal(
                        "§6Бит " + beat.id() + " §7— " + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm()) + " BPM"
                    ), true);
                }
            }
            while (toggleMic.wasPressed()) {
                if (MicRecorder.isRecording()) {
                    MicRecorder.stop();
                    if (client.player != null) client.player.sendMessage(Text.literal("§7Останавливаю и сохраняю WAV…"), true);
                } else {
                    boolean started = MicRecorder.start(client.runDirectory.toPath());
                    if (client.player != null) client.player.sendMessage(Text.literal(
                        started ? "§cЗапись микрофона началась — R остановит её." : "§e" + MicRecorder.status()
                    ), true);
                }
            }
        });

    }
}
