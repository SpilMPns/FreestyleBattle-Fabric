package com.freestyle.mod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Dedicated in-game UI for mob and player freestyle rounds. */
public final class MobBattleScreen extends Screen {
    private String opponent = "Соперник";
    private String battleType = "mob";
    private String theme = "";
    private String performer = "";
    private String verse = "";
    private int round = 1;
    private int playerScore;
    private int mobScore;
    private int secondsLeft = 180;
    private boolean awaitingPlayer;
    private boolean judging;
    private String feedback = "";
    private boolean finished;
    private int finishedTicks;
    private TextFieldWidget answer;

    public MobBattleScreen() {
        super(Text.literal("Freestyle Battle"));
    }

    public void apply(String json) {
        JsonObject data = JsonParser.parseString(json).getAsJsonObject();
        finished = data.has("action") && "finish".equals(data.get("action").getAsString());
        opponent = string(data, "opponent", opponent);
        battleType = string(data, "battleType", battleType);
        theme = string(data, "theme", theme);
        performer = string(data, "performer", performer);
        verse = string(data, "verse", verse);
        round = number(data, "round", round);
        playerScore = number(data, "playerScore", playerScore);
        mobScore = number(data, "mobScore", mobScore);
        secondsLeft = number(data, "secondsLeft", secondsLeft);
        awaitingPlayer = data.has("awaitingPlayer") && data.get("awaitingPlayer").getAsBoolean();
        judging = data.has("judging") && data.get("judging").getAsBoolean();
        feedback = string(data, "feedback", feedback);
    }

    private static String string(JsonObject o, String key, String fallback) {
        return o.has(key) ? o.get(key).getAsString() : fallback;
    }

    private static int number(JsonObject o, String key, int fallback) {
        return o.has(key) ? o.get(key).getAsInt() : fallback;
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(420, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(24, this.height / 2 - 112);
        answer = new TextFieldWidget(this.textRenderer, left + 18, top + 154, panelWidth - 36, 20,
            Text.literal("Твой куплет"));
        answer.setMaxLength(1000);
        answer.setEditable(true);
        this.addDrawableChild(answer);
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Отправить куплет"), button -> submit())
            .dimensions(left + 18, top + 184, panelWidth - 36, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Сдаться / закрыть баттл"), button -> {
            if (this.client != null && this.client.player != null) {
                this.client.player.networkHandler.sendChatCommand("freestyle mob".equals(battleType) ? "freestyle mob stop" : "freestyle battle stop");
            }
        }).dimensions(left + 18, top + 210, panelWidth - 36, 20).build());
    }

    private void submit() {
        if (!awaitingPlayer || judging || answer == null || this.client == null || this.client.player == null) return;
        String text = answer.getText().replaceAll("[\\r\\n]+", " ").replaceAll("\\p{Cntrl}", " ").trim();
        if (text.isEmpty()) return;
        this.client.player.networkHandler.sendChatCommand(("pvp".equals(battleType)
            ? "freestyle battle transcript " : "freestyle mob submit ") + text);
        awaitingPlayer = false;
        judging = true;
        answer.setEditable(false);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context, mouseX, mouseY, delta);
        int panelWidth = Math.min(420, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(24, this.height / 2 - 136);
        context.fill(left, top, left + panelWidth, top + 246, 0xE5101420);
        context.fill(left, top, left + panelWidth, top + 3, 0xFFFFB52E);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("FREESTYLE BATTLE"), this.width / 2, top + 12, 0xFFFFC45C);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Соперник: " + opponent), this.width / 2, top + 30, 0xFFFFFFFF);
        String roundLabel = "pvp".equals(battleType) ? "Ход " + round + "/2" : "Раунд " + round + "/3";
        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.literal(roundLabel + "     Счёт " + playerScore + " : " + mobScore
                + "     " + secondsLeft + " сек."), this.width / 2, top + 47, 0xFFB8DFFF);
        context.fill(left + 14, top + 66, left + panelWidth - 14, top + 145, 0xAA080B12);
        if ("pvp".equals(battleType)) {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("ТЕМА: " + theme), this.width / 2, top + 82, 0xFFFFFFFF);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Сейчас выступает: " + performer), this.width / 2, top + 108, 0xFFB8DFFF);
        } else {
            String[] lines = verse.split("\\n");
            int y = top + 75;
            for (int i = 0; i < Math.min(lines.length, 4); i++) {
                context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(lines[i]), this.width / 2, y, 0xFFFFFFFF);
                y += 14;
            }
        }
        String state = finished ? "БАТТЛ ЗАВЕРШЁН" : judging ? "Судья оценивает ответ..." :
            awaitingPlayer ? "ТВОЙ ХОД — введи куплет ниже" : "Сейчас выступает соперник...";
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(state), this.width / 2, top + 148, 0xFFFFD36B);
        if (!feedback.isBlank()) context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(feedback), this.width / 2, top + 170, 0xFFB8DFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void tick() {
        super.tick();
        if (answer != null) answer.setEditable(awaitingPlayer && !judging && !finished);
        if (finished && ++finishedTicks >= 100 && this.client != null) this.client.setScreen(null);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
