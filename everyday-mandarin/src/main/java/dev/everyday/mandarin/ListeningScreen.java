package dev.everyday.mandarin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

final class ListeningScreen extends Screen {
    private static final int PAPER = 0xfff4f0e2;
    private static final int JADE = 0xff8adfb9;
    private static final int GOLD = 0xfff1cd83;
    private static final int MUTED = 0xffbacbc4;
    private static final int RULE = 0xff425b51;
    private static final int ROSE = 0xfff3a899;
    private static final int PANEL_HEIGHT = 225;
    private static final int PAD = 14;
    private static final int GAP = 5;
    private static final int ROUND_COUNT = 5;

    private enum Help { NONE, TRANSCRIPT, ENGLISH }

    private enum Result { INDEPENDENT, HELPED, INCORRECT, SKIPPED }

    private enum Capture { IDLE, IN_PROGRESS, COMPLETE }

    private record Choice(int original, EarCard.Pick pick, ItemStack icon) {
        Text narration() {
            if (icon.isEmpty()) {
                return Text.literal(pick.label());
            }
            Text name = icon.getName();
            return pick.label().isEmpty() ? name : Text.literal(pick.label() + " ").append(name);
        }
    }

    private record Round(EarCard card, List<Choice> choices) {}

    private sealed interface Stage permits Boundary, Prompt, Feedback, Shadow {}

    private enum Boundary implements Stage { READY, COMPLETE }

    private record Prompt(Help help, boolean slowed, boolean heard) implements Stage {
        boolean usedAid(boolean heardNow) {
            return slowed || help != Help.NONE || !(heard || heardNow);
        }
    }

    private record Feedback(Result result, int chosen) implements Stage {}

    private record Shadow(Feedback feedback, Capture capture) implements Stage {}

    private final Screen parent;
    private final String group;
    private final PracticeLog log = Immersion.log();
    private final List<Round> rounds;
    private final SpeakingPractice microphone = new SpeakingPractice();
    private final EnumMap<Result, Integer> results = new EnumMap<>(Result.class);
    private Stage stage = Boundary.READY;
    private int roundIndex;
    private int left;
    private int top;
    private int panelWidth;
    private ButtonWidget helpButton;
    private ButtonWidget modelButton;
    private ButtonWidget slowModelButton;
    private ButtonWidget recordButton;

    ListeningScreen(Screen parent, String group) {
        super(Text.literal("听力练习  Listening"));
        this.parent = parent;
        this.group = group;
        Map<String, EarCard> cards = new LinkedHashMap<>();
        for (EarCard card : EarCard.load()) {
            if (group.equals("daily") || group.equals(card.group())) {
                cards.put(card.id(), card);
            }
        }
        Random random = new Random();
        List<String> ids = log.select(List.copyOf(cards.keySet()), ROUND_COUNT, System.currentTimeMillis(), random);
        List<Round> selected = new ArrayList<>();
        for (String id : ids) {
            EarCard card = cards.get(id);
            List<Choice> choices = new ArrayList<>();
            for (int i = 0; i < card.options().size(); i++) {
                EarCard.Pick pick = card.options().get(i);
                Identifier item = pick.item().isEmpty() ? null : Identifier.tryParse(pick.item());
                ItemStack icon = item == null ? ItemStack.EMPTY : Registries.ITEM.get(item).getDefaultStack();
                choices.add(new Choice(i, pick, icon));
            }
            Collections.shuffle(choices, random);
            selected.add(new Round(card, List.copyOf(choices)));
        }
        rounds = List.copyOf(selected);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(374, width - 12);
        left = (width - panelWidth) / 2;
        top = (height - PANEL_HEIGHT) / 2;

        if (stage == Boundary.READY) {
            if (rounds.isEmpty()) {
                stage = Boundary.COMPLETE;
            } else {
                startPrompt();
            }
        }
        if (stage instanceof Prompt prompt) {
            rowButton(0, 117, "重听  Replay", true, () -> replayPrompt(false));
            rowButton(1, 117, "慢速  Slow", false, () -> replayPrompt(true));
            helpButton = rowButton(2, 117, helpLabel(prompt.help()), false, this::reveal);
            helpButton.active = prompt.help() != Help.ENGLISH;
            addChoices(140, 45, null);
            footer("返回  Back", this::close, "跳过  Skip", () -> answer(-1), false);
        } else if (stage instanceof Feedback feedback) {
            addChoices(64, 34, feedback);
            rowButton(0, 162, "示范  Model", false, () -> playModel(false));
            rowButton(1, 162, "慢速  Slow", false, () -> playModel(true));
            rowButton(2, 162, "跟读  Shadow", false, () -> {
                stage = new Shadow(feedback, Capture.IDLE);
                clearAndInit();
            });
            footer("返回  Back", this::close, nextLabel(), this::next, true);
            button((panelWidth - 80) / 2, 193, 80, 20, "原句  Prompt", false,
                    () -> MandarinAudio.play(round().card().line(), false))
                    .setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(Text.literal(
                            round().card().line().py() + "\n" + round().card().line().en()
                            + "\n" + round().card().reply().en())));
        } else if (stage instanceof Shadow shadow) {
            modelButton = rowButton(0, 162, "示范  Model", false, () -> playModel(false));
            slowModelButton = rowButton(1, 162, "慢速  Slow", false, () -> playModel(true));
            recordButton = rowButton(2, 162, "录音  Record", true, this::record);
            refreshRecordingControls();
            footer("答案  Answer", () -> {
                stopPractice();
                stage = shadow.feedback();
                clearAndInit();
            }, nextLabel(), this::next, true);
        } else {
            button(panelWidth - PAD - 86, 193, 86, 20, "完成  Done", true, this::close);
        }
    }

    private Round round() {
        return rounds.get(roundIndex);
    }

    private void startPrompt() {
        stage = new Prompt(Help.NONE, false, false);
        MandarinAudio.play(round().card().line(), false);
    }

    private void replayPrompt(boolean slow) {
        if (stage instanceof Prompt prompt) {
            stage = new Prompt(prompt.help(), prompt.slowed() || slow, prompt.heard() || MandarinAudio.heard());
            MandarinAudio.play(round().card().line(), slow);
        }
    }

    private void reveal() {
        if (stage instanceof Prompt prompt && prompt.help() != Help.ENGLISH) {
            Help next = prompt.help() == Help.NONE ? Help.TRANSCRIPT : Help.ENGLISH;
            stage = new Prompt(next, prompt.slowed(), prompt.heard());
            helpButton.setMessage(Text.literal(helpLabel(next)));
            helpButton.active = next != Help.ENGLISH;
        }
    }

    private static String helpLabel(Help help) {
        return switch (help) {
            case NONE -> "原文  Transcript";
            case TRANSCRIPT -> "英文  English";
            case ENGLISH -> "已显示  Shown";
        };
    }

    private void answer(int original) {
        if (!(stage instanceof Prompt prompt)) {
            return;
        }
        Result result = Result.SKIPPED;
        EarCard card = round().card();
        if (original >= 0) {
            boolean correct = original == card.correct();
            boolean helped = prompt.usedAid(MandarinAudio.heard());
            result = !correct ? Result.INCORRECT : helped ? Result.HELPED : Result.INDEPENDENT;
        }
        log.record(PracticeLog.Skill.LISTEN, card.id(), original == card.correct(),
                result != Result.INDEPENDENT, System.currentTimeMillis());
        results.merge(result, 1, Integer::sum);
        stage = new Feedback(result, original);
        clearAndInit();
        playModel(false);
    }

    private void playModel(boolean slow) {
        MandarinAudio.play(round().card().reply(), slow);
    }

    private String nextLabel() {
        return roundIndex + 1 == rounds.size() ? "结果  Results" : "下一题  Next";
    }

    private void next() {
        stopPractice();
        if (++roundIndex == rounds.size()) {
            stage = Boundary.COMPLETE;
        } else {
            startPrompt();
        }
        clearAndInit();
    }

    private void record() {
        if (stage instanceof Shadow shadow) {
            if (microphone.recording()) {
                microphone.finish();
            } else if (!microphone.busy() && client.isWindowFocused()) {
                MandarinAudio.stop();
                microphone.start();
                stage = new Shadow(shadow.feedback(), Capture.IN_PROGRESS);
            }
            refreshRecordingControls();
        }
    }

    @Override
    public void tick() {
        if (!(stage instanceof Shadow shadow)) {
            return;
        }
        if (shadow.capture() == Capture.IN_PROGRESS) {
            if (!client.isWindowFocused()) {
                microphone.cancel();
                stage = new Shadow(shadow.feedback(), Capture.IDLE);
            } else if (!microphone.busy()) {
                if (!microphone.transcript().isEmpty()) {
                    log.record(PracticeLog.Skill.SPEAK, round().card().id(), true, true, System.currentTimeMillis());
                }
                stage = new Shadow(shadow.feedback(), Capture.COMPLETE);
            }
        }
        refreshRecordingControls();
    }

    private void refreshRecordingControls() {
        boolean recording = microphone.recording();
        boolean busy = microphone.busy();
        boolean completed = stage instanceof Shadow shadow && shadow.capture() == Capture.COMPLETE;
        String label = recording ? "结束  Finish" : busy ? "处理中  Working" : completed ? "重录  Retake" : "录音  Record";
        if (!recordButton.getMessage().getString().equals(label)) {
            recordButton.setMessage(Text.literal(label));
        }
        recordButton.active = recording || !busy && client.isWindowFocused();
        modelButton.active = !busy;
        slowModelButton.active = !busy;
    }

    private void stopPractice() {
        microphone.cancel();
        MandarinAudio.stop();
    }

    @Override
    public void close() {
        stopPractice();
        client.setScreen(parent);
    }

    @Override
    public void removed() {
        stopPractice();
        super.removed();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0x6806100f, 0xbd040909);
        box(ctx, 3, 3, panelWidth, PANEL_HEIGHT, 0x76000000);
        box(ctx, 0, 0, panelWidth, PANEL_HEIGHT, RULE);
        ctx.fillGradient(left + 1, top + 1, left + panelWidth - 1, top + PANEL_HEIGHT - 1,
                0xff20362e, 0xff131e1c);
        box(ctx, 1, 1, panelWidth - 2, 2, JADE);
        box(ctx, 1, 39, panelWidth - 2, 1, RULE);
        box(ctx, 1, 189, panelWidth - 2, PANEL_HEIGHT - 190, 0xff101b19);
        paragraph(ctx, "听力练习  LISTENING", PAD, 8, contentWidth(), 18, JADE, 1);
        paragraph(ctx, groupTitle(), PAD, 21, contentWidth(), 38, PAPER, 1.15f);
        if (stage != Boundary.COMPLETE) {
            drawProgress(ctx);
        }
        if (stage instanceof Prompt prompt) {
            drawPrompt(ctx, prompt);
        } else if (stage instanceof Feedback feedback) {
            drawFeedback(ctx, feedback);
        } else if (stage instanceof Shadow) {
            drawShadow(ctx);
        } else {
            drawResults(ctx);
        }
        String error = log.error();
        if (error != null && !error.isEmpty()) {
            paragraph(ctx, error, PAD, 214, contentWidth(), 224, GOLD, 0.9f);
        }
        super.render(ctx, mouseX, mouseY, delta);
    }

    private String groupTitle() {
        return switch (group) {
            case "objects" -> "物品  Objects";
            case "numbers" -> "数字  Numbers";
            case "time" -> "时间  Time";
            case "tones" -> "声调  Tones";
            default -> "日常  Daily mix";
        };
    }

    private void drawProgress(DrawContext ctx) {
        String counter = (roundIndex + 1) + " / " + rounds.size();
        int right = panelWidth - PAD;
        paragraph(ctx, counter, right - textRenderer.getWidth(counter), 8, textRenderer.getWidth(counter),
                18, GOLD, 1);
        int x = right - rounds.size() * 12 + 3;
        for (int i = 0; i < rounds.size(); i++) {
            box(ctx, x + i * 12, 26, 9, 3, i <= roundIndex ? JADE : RULE);
        }
    }

    private void drawPrompt(DrawContext ctx, Prompt prompt) {
        card(ctx, 45, 67);
        int x = PAD + 9;
        int w = contentWidth() - 18;
        if (prompt.help() == Help.NONE) {
            paragraph(ctx, "听一听", x, 57, w, 75, PAPER, 1.35f);
            paragraph(ctx, round().card().group().equals("tones")
                    ? "Pick the tone of the last syllable." : "Pick what you hear.", x, 78, w, 90, MUTED, 1);
            if (client.options.getSoundVolume(SoundCategory.MASTER) == 0) {
                paragraph(ctx, "Minecraft sound is muted.", x, 94, w, 106, GOLD, 1);
            }
        } else {
            Lesson.Line line = round().card().line();
            int y = paragraph(ctx, line.zh(), x, 52, w, 77, PAPER, 1.15f);
            y = paragraph(ctx, line.py(), x, y + 1, w, 99, GOLD, 1);
            if (prompt.help() == Help.ENGLISH) {
                paragraph(ctx, line.en(), x, y + 1, w, 109, MUTED, 1);
            }
        }
    }

    private void drawFeedback(DrawContext ctx, Feedback feedback) {
        String message = switch (feedback.result()) {
            case INDEPENDENT -> "答对了！  Correct";
            case HELPED -> "答对了！  Correct with help";
            case INCORRECT -> "正确答案  See the correct choice";
            case SKIPPED -> "已跳过  Skipped";
        };
        int color = feedback.result() == Result.INCORRECT ? GOLD : JADE;
        paragraph(ctx, message, PAD, 49, contentWidth(), 62, color, 1.05f);
        drawModel(ctx, 105);
    }

    private void drawModel(DrawContext ctx, int y) {
        card(ctx, y, 52);
        int x = PAD + 9;
        int w = contentWidth() - 18;
        Lesson.Line reply = round().card().reply();
        String header = stage instanceof Feedback ? "听到  " + round().card().line().zh()
                : "示范  Model";
        paragraph(ctx, header, x, y + 5, w, y + 16, JADE, 1);
        int next = paragraph(ctx, reply.zh(), x, y + 18, w, y + 47, PAPER, 1.15f);
        paragraph(ctx, reply.py(), x, next + 1, w, y + 49, GOLD, 1);
    }

    private void drawShadow(DrawContext ctx) {
        drawModel(ctx, 45);
        String heard = microphone.transcript();
        String status = microphone.status();
        paragraph(ctx, "跟着说一遍  Say the model aloud.", PAD, 103, contentWidth(), 115, PAPER, 1);
        if (!heard.isEmpty()) {
            int next = paragraph(ctx, "识别文字  Recognized text", PAD, 119, contentWidth(), 130, JADE, 1);
            paragraph(ctx, heard, PAD, next + 1, contentWidth(), 156, PAPER, 1);
        } else {
            paragraph(ctx, status.isEmpty() ? "Record to see a local transcript." : status, PAD, 124,
                    contentWidth(), 156, status.isEmpty() ? MUTED : GOLD, 1);
        }
    }

    private void drawResults(DrawContext ctx) {
        if (rounds.isEmpty()) {
            paragraph(ctx, "No listening cards are available.", PAD, 58, contentWidth(), 86, GOLD, 1);
            return;
        }
        paragraph(ctx, "本轮结果  This round", PAD, 48, contentWidth(), 65, PAPER, 1.18f);
        drawResult(ctx, Result.INDEPENDENT, "Correct without help", 68, JADE);
        drawResult(ctx, Result.HELPED, "Correct with help", 96, GOLD);
        drawResult(ctx, Result.INCORRECT, "Incorrect", 124, ROSE);
        drawResult(ctx, Result.SKIPPED, "Skipped", 152, MUTED);
    }

    private void drawResult(DrawContext ctx, Result result, String label, int y, int color) {
        card(ctx, y, 24);
        paragraph(ctx, label, PAD + 9, y + 8, contentWidth() - 35, y + 21, PAPER, 1);
        String count = Integer.toString(results.getOrDefault(result, 0));
        int w = textRenderer.getWidth(count);
        paragraph(ctx, count, panelWidth - PAD - 9 - w, y + 7, w, y + 21, color, 1);
    }

    private int contentWidth() {
        return panelWidth - 2 * PAD;
    }

    private void card(DrawContext ctx, int y, int h) {
        box(ctx, PAD, y, contentWidth(), h, RULE);
        box(ctx, PAD + 1, y + 1, contentWidth() - 2, h - 2, 0xff192a24);
    }

    private void box(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(left + x, top + y, left + x + w, top + y + h, color);
    }

    private int paragraph(DrawContext ctx, String value, int x, int y, int w, int bottom, int color, float scale) {
        int stride = (int) Math.ceil(textRenderer.fontHeight * scale);
        for (OrderedText line : textRenderer.wrapLines(Text.literal(value), (int) (w / scale))) {
            if (y + stride > bottom) {
                break;
            }
            drawScaled(ctx, line, left + x, top + y, color, scale);
            y += stride + 1;
        }
        return y;
    }

    private void drawScaled(DrawContext ctx, OrderedText line, int x, int y, int color, float scale) {
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(x, y, 0);
        matrices.scale(scale, scale, 1);
        ctx.drawText(textRenderer, line, 0, 0, color, false);
        matrices.pop();
    }

    private void footer(String back, Runnable onBack, String next, Runnable onNext, boolean primary) {
        button(PAD, 193, 86, 20, back, false, onBack);
        button(panelWidth - PAD - 92, 193, 92, 20, next, primary, onNext);
    }

    private ButtonWidget rowButton(int i, int y, String label, boolean primary, Runnable action) {
        return button(cellX(i, 3), y, cellX(i + 1, 3) - cellX(i, 3) - GAP, 19, label, primary, action);
    }

    private int cellX(int i, int count) {
        return PAD + i * (contentWidth() + GAP) / count;
    }

    private ButtonWidget button(int x, int y, int w, int h, String label, boolean primary, Runnable action) {
        return addDrawableChild(new EarButton(x, y, w, h, Text.literal(label), primary, null, 0, action));
    }

    private void addChoices(int y, int h, Feedback feedback) {
        List<Choice> choices = round().choices();
        for (int i = 0; i < choices.size(); i++) {
            Choice choice = choices.get(i);
            int x = cellX(i, choices.size());
            int w = cellX(i + 1, choices.size()) - x - GAP;
            int mark = 0;
            if (feedback != null) {
                if (choice.original() == round().card().correct()) {
                    mark = JADE;
                } else if (choice.original() == feedback.chosen()) {
                    mark = ROSE;
                }
            }
            ButtonWidget widget = addDrawableChild(new EarButton(x, y, w, h, choice.narration(), false,
                    choice, mark, () -> answer(choice.original())));
            widget.active = feedback == null;
        }
    }

    private final class EarButton extends ButtonWidget {
        private final boolean primary;
        private final Choice choice;
        private final int mark;

        private EarButton(int x, int y, int w, int h, Text label, boolean primary, Choice choice, int mark,
                          Runnable action) {
            super(left + x, top + y, w, h, label, b -> action.run(), DEFAULT_NARRATION_SUPPLIER);
            this.primary = primary;
            this.choice = choice;
            this.mark = mark;
        }

        @Override
        protected void renderButton(DrawContext ctx, int mouseX, int mouseY, float delta) {
            int x = getX();
            int y = getY();
            boolean highlight = active && (isHovered() || isFocused());
            int border = highlight ? PAPER : mark != 0 ? mark : primary && active ? JADE : RULE;
            int fill = highlight ? 0xff355146 : 0xff253a32;
            int ink = PAPER;
            if (primary && active) {
                fill = highlight ? 0xffb7f4d8 : JADE;
                ink = 0xff10231b;
            } else if (!active && mark == 0) {
                fill = 0xff1a2924;
                ink = MUTED;
            }
            ctx.fill(x, y, x + width, y + height, border);
            ctx.fill(x + 1, y + 1, x + width - 1, y + height - 1, fill);
            if (choice == null) {
                centered(ctx, getMessage(), x + width / 2, y + (height - textRenderer.fontHeight) / 2 + 1,
                        ink, 1);
            } else {
                drawChoice(ctx, x, y, ink);
            }
        }

        private void drawChoice(DrawContext ctx, int x, int y, int ink) {
            int center = x + width / 2;
            String label = choice.pick().label();
            boolean hasIcon = !choice.icon().isEmpty();
            if (hasIcon) {
                int labelWidth = label.isEmpty() ? 0 : textRenderer.getWidth(label) + 4;
                int iconX = center - (16 + labelWidth) / 2;
                ctx.drawItem(choice.icon(), iconX, y + (height - 16) / 2);
                center = iconX + 20 + textRenderer.getWidth(label) / 2;
            }
            if (!label.isEmpty()) {
                float scale = hasIcon ? 1f : 1.3f;
                centered(ctx, Text.literal(label), center, y + (height - (int) (textRenderer.fontHeight * scale)) / 2 + 1,
                        ink, scale);
            }
            if (mark != 0) {
                ctx.drawText(textRenderer, mark == JADE ? "✓" : "×", x + 4, y + 4, mark, false);
            }
        }

        private void centered(DrawContext ctx, Text text, int center, int y, int color, float scale) {
            int x = center - (int) (textRenderer.getWidth(text) * scale) / 2;
            drawScaled(ctx, text.asOrderedText(), x, y, color, scale);
        }
    }
}
