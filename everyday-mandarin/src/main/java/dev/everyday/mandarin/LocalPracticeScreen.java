package dev.everyday.mandarin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.concurrent.ThreadLocalRandom;

final class LocalPracticeScreen extends Screen {
    private static final int PAPER = 0xfff4f0e2;
    private static final int JADE = 0xff8adfb9;
    private static final int GOLD = 0xfff1cd83;
    private static final int MUTED = 0xffbacbc4;
    private static final int RULE = 0xff425b51;
    private static final int HEIGHT = 228;
    private static final int PAD = 14;

    private final Screen parent;
    private final LocalPractice practice;
    private final ClientWorld sourceWorld;
    private final TutorLanguage language;
    private final LocalPractice.Round round = new LocalPractice.Round();
    private TutorVoice coach;
    private boolean opened;
    private int panelWidth;
    private int left;
    private int top;

    static void openWorld(Screen parent, MinecraftClient client) {
        WorldEvent event = Immersion.recentEvent();
        if (client.world != null && event != null) {
            WorldCard card = Immersion.recentPrompt();
            if (card == null) card = Immersion.deck().next(event, System.currentTimeMillis());
            if (card != null) {
                client.setScreen(new LocalPracticeScreen(parent, LocalPractice.world(card, ThreadLocalRandom.current()),
                        client.world, TutorLanguage.CHINESE_ONLY));
            }
        }
    }

    LocalPracticeScreen(Screen parent, LocalPractice practice, ClientWorld sourceWorld, TutorLanguage language) {
        super(Text.literal("离线练习  Offline practice"));
        this.parent = parent;
        this.practice = practice;
        this.sourceWorld = sourceWorld;
        this.language = language;
    }

    private void question(boolean replay) {
        if (sourceWorld != null || language == TutorLanguage.CHINESE_ONLY || replay) {
            if (coach != null) coach.stop();
            if (sourceWorld != null || Immersion.enabled() || replay) MandarinAudio.play(practice.question(), false);
        } else if (Immersion.enabled()) {
            MandarinAudio.stop();
            if (coach == null) coach = new TutorVoice();
            coach.play(TutorSpeech.offline(language, practice), false);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(384, width - 12);
        left = (width - panelWidth) / 2;
        top = (height - HEIGHT) / 2;
        if (!opened) {
            opened = true;
            question(false);
        }

        int cell = round.selection() == null ? (contentWidth() - 8) / 3 : (contentWidth() - 12) / 4;
        button(PAD, 193, cell, "返回  Back", this::close);
        button(PAD + cell + 4, 193, cell, "重听  Replay", () -> {
            round.replay();
            question(true);
        }).setTooltip(Tooltip.of(Text.literal("Replay the question")));
        button(PAD + 2 * (cell + 4), 193, cell, round.meaning() ? "隐藏  Hide" : "提示  Help", () -> {
            round.toggleHelp();
            clearAndInit();
        });
        if (round.selection() == null) {
            for (int i = 0; i < practice.choices().size(); i++) {
                LocalPractice.Choice choice = practice.choices().get(i);
                button(PAD, 115 + i * 23, contentWidth(), choice.chinese(), () -> choose(choice));
            }
        } else {
            button(PAD + 3 * (cell + 4), 193, cell, "示范  Play", () -> MandarinAudio.play(practice.model(), false));
            button(panelWidth - PAD - 78, 10, 78, "再练  Again", () -> {
                round.again();
                clearAndInit();
                question(false);
            });
        }
    }

    private void choose(LocalPractice.Choice choice) {
        if (round.choose(choice)) {
            if (coach != null) coach.stop();
            clearAndInit();
            MandarinAudio.play(practice.model(), false);
        }
    }

    @Override
    public void tick() {
        if (sourceWorld != null && (client.world != sourceWorld || Immersion.pace() == Immersion.Pace.OFF)) {
            close();
            return;
        }
        if (coach != null && coach.unavailable()) {
            coach.stop();
            MandarinAudio.play(practice.question(), false);
        }
        round.tick(client.isWindowFocused() && client.getOverlay() == null && (coach == null || !coach.busy()),
                Immersion.guidance());
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void removed() {
        if (coach != null) coach.close();
        MandarinAudio.stop();
        super.removed();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0x6806100f, 0xbd040909);
        box(ctx, 3, 3, panelWidth, HEIGHT, 0x76000000);
        box(ctx, 0, 0, panelWidth, HEIGHT, RULE);
        ctx.fillGradient(left + 1, top + 1, left + panelWidth - 1, top + HEIGHT - 1, 0xff20362e, 0xff131e1c);
        box(ctx, 1, 1, panelWidth - 2, 2, JADE);
        box(ctx, 1, 39, panelWidth - 2, 1, RULE);
        box(ctx, 1, 188, panelWidth - 2, HEIGHT - 189, 0xff101b19);
        line(ctx, "离线练习  /  OFFLINE PRACTICE", PAD, 8, 11, JADE, 1);
        line(ctx, practice.title(), PAD, 21, 17, PAPER, 1.25f);

        card(ctx, 45, 65);
        boolean englishTask = language == TutorLanguage.ENGLISH || language == TutorLanguage.BILINGUAL;
        String instruction = round.hintVisible() && practice.hint() != null
                ? "提示 · " + practice.hint() : englishTask ? practice.englishGoal() : "听一听  Listen and choose";
        line(ctx, instruction, PAD + 9, 51, 11, JADE, 1);
        line(ctx, practice.question().zh(), PAD + 9, 65, 16, PAPER, 1.22f);
        if (round.meaning()) {
            line(ctx, practice.question().py(), PAD + 9, 82, 11, GOLD, 0.9f);
            line(ctx, practice.question().en(), PAD + 9, 94, 12, MUTED, 1);
        } else if (englishTask) {
            line(ctx, language == TutorLanguage.ENGLISH ? practice.question().en() : practice.question().py(),
                    PAD + 9, 84, 23, MUTED, 1);
        } else if (!practice.goal().isEmpty()) {
            line(ctx, practice.goal(), PAD + 9, 84, 23, MUTED, 1);
        } else if (client.options.getSoundVolume(SoundCategory.MASTER) == 0) {
            line(ctx, "Minecraft sound is muted.", PAD + 9, 84, 12, GOLD, 1);
        }

        LocalPractice.Choice selection = round.selection();
        if (selection != null) {
            line(ctx, selection.fits() ? "答对了！  That fits." : "可以这样说  A fitting reply",
                    PAD, 116, 14, selection.fits() ? JADE : GOLD, 1);
            card(ctx, 132, 47);
            line(ctx, practice.model().zh(), PAD + 9, 138, 14, PAPER, 1.2f);
            if (round.meaning() || englishTask || !Immersion.enabled()) {
                line(ctx, practice.model().py(), PAD + 9, 151, 11, GOLD, 0.9f);
                line(ctx, practice.model().en(), PAD + 9, 163, 13, MUTED, 1);
            } else {
                line(ctx, "听一遍，再自己说一遍。", PAD + 9, 159, 13, JADE, 1);
            }
        }
        super.render(ctx, mouseX, mouseY, delta);
    }

    private int contentWidth() {
        return panelWidth - 2 * PAD;
    }

    private void card(DrawContext ctx, int y, int h) {
        box(ctx, PAD, y, contentWidth(), h, RULE);
        box(ctx, PAD + 1, y + 1, contentWidth() - 2, h - 2, 0xff152823);
        box(ctx, PAD, y, 2, h, JADE);
    }

    private void box(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(left + x, top + y, left + x + w, top + y + h, color);
    }

    private void line(DrawContext ctx, String words, int x, int y, int h, int color, float scale) {
        int bottom = y + h;
        int available = panelWidth - PAD - x - 5;
        int stride = (int) Math.ceil(textRenderer.fontHeight * scale);
        for (OrderedText part : textRenderer.wrapLines(Text.literal(words), (int) (available / scale))) {
            if (y + stride > bottom) break;
            var matrices = ctx.getMatrices();
            matrices.push();
            matrices.translate(left + x, top + y, 0);
            matrices.scale(scale, scale, 1);
            ctx.drawText(textRenderer, part, 0, 0, color, false);
            matrices.pop();
            y += stride + 1;
        }
    }

    private ButtonWidget button(int x, int y, int w, String words, Runnable action) {
        return addDrawableChild(ButtonWidget.builder(Text.literal(words), b -> action.run())
                .dimensions(left + x, top + y, w, 20).build());
    }
}
