package dev.everyday.mandarin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

public final class MandarinScreen extends Screen {
    private enum Page { MENU, LISTEN, TURN, HINTS, REPLY, PRACTICE, EXAMPLE, SPEAK_REPLY, SPEAK_EXAMPLE }

    private static final int PAPER = 0xfff4f0e2;
    private static final int JADE = 0xff8adfb9;
    private static final int GOLD = 0xfff1cd83;
    private static final int MUTED = 0xffbacbc4;
    private static final int RULE = 0xff425b51;
    private static final int PANEL_HEIGHT = 228;

    private final List<Lesson> lessons;
    private final ReviewBook progress;
    private final SpeakingPractice microphone = new SpeakingPractice();
    private final List<Integer> choiceOrder = new ArrayList<>();
    private Page page = Page.MENU;
    private List<ReviewBook.Card> reviewQueue = List.of();
    private int reviewIndex;
    private int scene;
    private int turn;
    private int reply = -1;
    private int hintLevel;
    private boolean finishedReview;
    private boolean assisted;
    private boolean heard;
    private boolean translation;
    private boolean awaitingTranscript;
    private ButtonWidget reviewButton;
    private int dueCount;
    private long nextDueCheck;
    private ButtonWidget recordButton;
    private WorldEvent recentEvent;
    private int suggested = -1;
    private int left;
    private int top;
    private int panelWidth;

    public MandarinScreen(List<Lesson> lessons, ReviewBook progress) {
        super(Text.literal("Everyday Mandarin"));
        this.lessons = List.copyOf(lessons);
        this.progress = progress;
        this.translation = !Immersion.enabled();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(384, width - 12);
        left = (width - panelWidth) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        switch (page) {
            case MENU -> {
                recentEvent = Immersion.recentEvent();
                suggested = suggestedLesson(recentEvent);
                button(panelWidth - 114, 9, 100, 23, "听力  Immersion", () ->
                        client.setScreen(new ImmersionScreen(this)));
                if (recentEvent != null) {
                    button(14, 44, panelWidth - 28, 20, "刚才 · " + recentEvent.title() + "  /  Practice this moment",
                            () -> LocalPracticeScreen.openWorld(this, client))
                            .setTooltip(Tooltip.of(Text.literal("Practice a Mandarin question about what just happened.")));
                }
                int cell = (panelWidth - 32) / 2;
                for (int i = 0; i < lessons.size(); i++) {
                    int index = i;
                    Lesson lesson = lessons.get(i);
                    ButtonWidget entry = button(14 + (i % 2) * (cell + 4) + 22,
                            69 + (i / 2) * 26, cell - 22, 23, title(lesson), () -> startScene(index));
                    String nearby = i == suggested ? "\nSuggested by your recent activity" : "";
                    entry.setTooltip(Tooltip.of(Text.literal(lesson.title() + nearby + "\n"
                            + progress.learned(lesson) + " / " + lesson.turns().size() + " turns learned")));
                }
                int tutorWidth = (panelWidth - 106) / 2;
                button(14, 181, tutorWidth, 22, "中文  AI tutor", () -> tutor(-1))
                        .setTooltip(Tooltip.of(Text.literal("The tutor picks a task and adjusts how much English you hear.")));
                reviewButton = button(18 + tutorWidth, 181, panelWidth - 102 - tutorWidth, 22,
                        "Review due", this::startReview);
                refreshDueCount();
                button(panelWidth - 80, 181, 66, 22, "Close", this::close);
            }
            case LISTEN -> {
                audioButtons(currentTurn().speaker(), panelWidth - 97, 44);
                button(14, 147, panelWidth - 28, 23, "回答  Show replies", () -> show(Page.TURN));
                button(14, 176, panelWidth - 28, 20, "提示  Show words & meaning", this::hints);
            }
            case TURN -> {
                audioButtons(currentTurn().speaker(), panelWidth - 180, 44);
                button(panelWidth - 92, 44, 78, 17, "Reveal hints", this::hints);
                for (int i = 0; i < choiceOrder.size(); i++) {
                    int original = choiceOrder.get(i);
                    Lesson.Line line = currentTurn().choices().get(original);
                    ButtonWidget choice = button(14, 138 + i * 23, panelWidth - 28, 21,
                            choiceLetter(i) + "   " + line.zh(), () -> choose(original));
                    if (hintLevel < 2) {
                        String hint = hintLevel == 0 ? line.py() + "\n" + line.en() : line.py();
                        choice.setTooltip(Tooltip.of(Text.literal(hint)));
                    }
                }
            }
            case HINTS -> button(14, 185, panelWidth - 28, 18, "Back to choices", () -> show(Page.TURN));
            case REPLY -> {
                practiceButtons(selectedLine(), Page.SPEAK_REPLY);
                if (Immersion.enabled()) {
                    button(192, 162, panelWidth - 206, 17, translation ? "中文" : "Explain", () -> {
                        translation = !translation;
                        clearAndInit();
                    });
                }
                button(14, 185, 98, 18, "Conversations", () -> show(Page.MENU));
                String next = "Try again";
                if (correct()) {
                    if (!reviewQueue.isEmpty()) {
                        next = reviewIndex + 1 == reviewQueue.size() ? "Finish review" : "Next review";
                    } else {
                        next = turn + 1 == lesson().turns().size() ? "Free practice" : "Next turn";
                    }
                }
                button(panelWidth - 120, 185, 106, 18, next, this::advance);
            }
            case PRACTICE, EXAMPLE -> {
                if (page == Page.PRACTICE) {
                    int half = (panelWidth - 32) / 2;
                    button(14, 158, half, 20, "Show an example", () -> show(Page.EXAMPLE));
                    button(18 + half, 158, half, 20, "Try with AI tutor", () -> tutor(scene));
                    if (Immersion.enabled()) {
                        button(14, 130, panelWidth - 28, 18, translation ? "中文" : "Explain", () -> {
                            translation = !translation;
                            clearAndInit();
                        });
                    }
                } else {
                    practiceButtons(lesson().example(), Page.SPEAK_EXAMPLE);
                    button(192, 162, panelWidth - 206, 17, "AI tutor", () -> tutor(scene));
                }
                button(14, 185, 83, 18, "Replay scene", () -> startScene(scene));
                if (page == Page.EXAMPLE) {
                    int center = (panelWidth - 84) / 2;
                    button(center, 185, 84, 18, "Hide example", () -> show(Page.PRACTICE));
                }
                button(panelWidth - 104, 185, 90, 18, "Conversations", () -> show(Page.MENU));
            }
            case SPEAK_REPLY, SPEAK_EXAMPLE -> {
                recordButton = button(14, 185, panelWidth - 120, 18, "Start recording", () -> {
                    if (microphone.recording()) {
                        microphone.finish();
                    } else if (!microphone.busy() && client.isWindowFocused()) {
                        MandarinAudio.stop();
                        microphone.start();
                        awaitingTranscript = true;
                    }
                    refreshRecordButton();
                });
                refreshRecordButton();
                button(panelWidth - 100, 185, 86, 18, "Back",
                        () -> show(page == Page.SPEAK_REPLY ? Page.REPLY : Page.EXAMPLE));
            }
        }
    }

    private ButtonWidget button(int x, int y, int w, int h, String label, Runnable action) {
        return addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                .dimensions(left + x, top + y, w, h).build());
    }

    private void audioButtons(Lesson.Line line, int x, int y) {
        button(x, y, 40, 17, "Play", () -> {
            heard |= MandarinAudio.heard();
            MandarinAudio.play(line, false);
        });
        button(x + 43, y, 40, 17, "Slow", () -> {
            assisted = true;
            MandarinAudio.play(line, true);
        });
    }

    private void practiceButtons(Lesson.Line line, Page speakingPage) {
        audioButtons(line, 14, 162);
        button(103, 162, 85, 17, "Speak", () -> show(speakingPage));
    }

    private void tutor(int preferred) {
        client.setScreen(new TutorScreen(this, lessons, preferred, progress));
    }

    private int suggestedLesson(WorldEvent event) {
        for (int i = 0; event != null && i < lessons.size(); i++) {
            if (lessons.get(i).id().equals(event.scene())) return i;
        }
        return -1;
    }

    int lessonCount() { return lessons.size(); }

    void challenge(int index) {
        scene = index;
        reviewQueue = List.of();
        translation = !Immersion.enabled();
        page = Page.PRACTICE;
        client.setScreen(this);
    }

    private String title(Lesson lesson) {
        return Immersion.enabled() ? Immersion.scene(lesson.id()).name() : lesson.title();
    }

    private void hints() {
        assisted = true;
        hintLevel = 0;
        show(Page.HINTS);
    }

    private void startScene(int index) {
        reviewQueue = List.of();
        finishedReview = false;
        scene = index;
        turn = 0;
        beginTurn();
    }

    private void refreshDueCount() {
        long now = System.currentTimeMillis();
        dueCount = progress.due(lessons, now).size();
        reviewButton.setMessage(Text.literal("Review due (" + dueCount + ")"));
        reviewButton.active = dueCount > 0;
        nextDueCheck = now + 1000;
    }

    private void startReview() {
        reviewQueue = List.copyOf(progress.due(lessons, System.currentTimeMillis()));
        if (reviewQueue.isEmpty()) {
            refreshDueCount();
            return;
        }
        finishedReview = false;
        reviewIndex = 0;
        beginReviewCard();
    }

    private void beginReviewCard() {
        ReviewBook.Card card = reviewQueue.get(reviewIndex);
        scene = lessons.indexOf(card.lesson());
        turn = card.turnIndex();
        beginTurn();
    }

    private void beginTurn() {
        reply = -1;
        hintLevel = Immersion.enabled() ? 2 : progress.level(lesson(), turn);
        assisted = hintLevel < 2;
        heard = false;
        translation = !Immersion.enabled();
        choiceOrder.clear();
        for (int i = 0; i < currentTurn().choices().size(); i++) {
            choiceOrder.add(i);
        }
        Collections.shuffle(choiceOrder);
        if (Immersion.enabled()) {
            show(Page.LISTEN);
            MandarinAudio.play(currentTurn().speaker(), false);
        } else {
            show(Page.TURN);
        }
    }

    private void choose(int index) {
        if (reply == -1) {
            boolean correct = index == currentTurn().correct();
            long now = System.currentTimeMillis();
            boolean usedHelp = assisted || (Immersion.enabled() && !heard && !MandarinAudio.heard());
            Immersion.log().record(PracticeLog.Skill.READ, "offline." + lesson().id() + "." + turn,
                    correct, usedHelp, now);
            progress.answer(lesson(), turn, correct, now, Immersion.enabled() && usedHelp);
        }
        reply = index;
        show(Page.REPLY);
    }

    private void advance() {
        if (!correct()) {
            show(Page.TURN);
        } else if (!reviewQueue.isEmpty()) {
            if (++reviewIndex < reviewQueue.size()) {
                beginReviewCard();
            } else {
                reviewQueue = List.of();
                finishedReview = true;
                show(Page.MENU);
            }
        } else if (turn + 1 < lesson().turns().size()) {
            turn++;
            beginTurn();
        } else {
            translation = !Immersion.enabled();
            show(Page.PRACTICE);
        }
    }

    private void show(Page next) {
        microphone.cancel();
        awaitingTranscript = false;
        if (page != Page.LISTEN || next != Page.TURN) MandarinAudio.stop();
        page = next;
        clearAndInit();
    }

    private Lesson lesson() {
        return lessons.get(scene);
    }

    private Lesson.Turn currentTurn() {
        return lesson().turns().get(turn);
    }

    private Lesson.Line selectedLine() {
        return currentTurn().choices().get(reply);
    }

    private boolean correct() {
        return reply == currentTurn().correct();
    }

    private static String choiceLetter(int position) {
        return Character.toString('A' + position);
    }

    @Override
    public void tick() {
        if (page == Page.MENU) {
            if (recentEvent != Immersion.recentEvent()) {
                clearAndInit();
            } else if (System.currentTimeMillis() >= nextDueCheck) {
                refreshDueCount();
            }
        }
        if (page == Page.SPEAK_REPLY || page == Page.SPEAK_EXAMPLE) {
            if (!client.isWindowFocused() && (microphone.recording() || microphone.busy())) {
                microphone.cancel();
                awaitingTranscript = false;
            }
            if (awaitingTranscript && !microphone.busy()) {
                awaitingTranscript = false;
                if (!microphone.transcript().isEmpty()) {
                    String target = page == Page.SPEAK_EXAMPLE ? "example" : String.valueOf(turn);
                    Immersion.log().record(PracticeLog.Skill.SPEAK, "offline." + lesson().id() + "." + target,
                            true, true, System.currentTimeMillis());
                }
            }
            refreshRecordButton();
        }
    }

    private void refreshRecordButton() {
        boolean recording = microphone.recording();
        boolean busy = microphone.busy();
        String label = recording ? "Stop recording" : busy ? "Please wait" : "Start recording";
        if (!recordButton.getMessage().getString().equals(label)) {
            recordButton.setMessage(Text.literal(label));
        }
        recordButton.active = recording || !busy;
    }

    @Override
    public void close() {
        microphone.cancel();
        MandarinAudio.stop();
        super.close();
    }

    @Override
    public void removed() {
        microphone.cancel();
        MandarinAudio.stop();
        super.removed();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0x6806100f, 0xb0040909);
        int right = left + panelWidth;
        int bottom = top + PANEL_HEIGHT;
        ctx.fill(left + 3, top + 3, right + 3, bottom + 3, 0x65000000);
        ctx.fill(left, top, right, bottom, RULE);
        ctx.fillGradient(left + 1, top + 1, right - 1, bottom - 1, 0xff1a302b, 0xff141e1d);
        ctx.fill(left + 1, top + 1, right - 1, top + 3, JADE);
        ctx.fill(left + 1, top + 39, right - 1, top + 40, RULE);
        ctx.fill(left + 1, bottom - 20, right - 1, bottom - 1, 0xff101b19);
        text(ctx, "EVERYDAY MANDARIN", 14, 8, JADE);
        paragraph(ctx, page == Page.MENU ? "Choose a conversation" : title(lesson()),
                14, 21, panelWidth - (page == Page.MENU ? 132 : 28), 15, PAPER, 1.25f);

        if (page == Page.LISTEN || page == Page.TURN || page == Page.REPLY || page == Page.HINTS || page == Page.SPEAK_REPLY) {
            String counter = reviewQueue.isEmpty() ? "Turn " + (turn + 1) + " / " + lesson().turns().size()
                    : "Review " + (reviewIndex + 1) + " / " + reviewQueue.size();
            text(ctx, counter, panelWidth - 14 - textRenderer.getWidth(counter), 8, GOLD);
        }
        switch (page) {
            case MENU -> drawMenu(ctx);
            case LISTEN -> {
                text(ctx, "先听一听  /  LISTEN", 14, 48, JADE);
                ctx.fill(left + 14, top + 71, right - 14, top + 135, 0xff10241e);
                ctx.drawItem(icon(lesson()).getDefaultStack(), left + 24, top + 83);
                paragraph(ctx, Immersion.scene(lesson().id()).goals().get(turn), 50, 84,
                        panelWidth - 72, 20, PAPER, 1.35f);
                boolean muted = client.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER) <= 0;
                paragraph(ctx, muted ? "Sound muted. Show the words or turn up Minecraft." : "Say your reply before looking at the choices.",
                        24, 111, panelWidth - 48, 20, muted ? GOLD : MUTED, 1);
            }
            case TURN -> {
                paragraph(ctx, speakerName(), 14, 48, panelWidth - 198, 10, JADE, 1);
                if (Immersion.enabled() && hintLevel == 2) {
                    paragraph(ctx, Immersion.scene(lesson().id()).goals().get(turn),
                            14, 87, panelWidth - 28, 26, GOLD, 1.3f);
                } else {
                    line(ctx, currentTurn().speaker(), 64, 46, hintLevel);
                    paragraph(ctx, currentTurn().goal(), 14, 113, panelWidth - 28, 21, GOLD, 1);
                }
            }
            case HINTS -> {
                hintRow(ctx, "Heard", currentTurn().speaker(), 45);
                for (int i = 0; i < choiceOrder.size(); i++) {
                    hintRow(ctx, choiceLetter(i), currentTurn().choices().get(choiceOrder.get(i)), 80 + i * 34);
                }
            }
            case REPLY -> {
                text(ctx, speakerName(), 14, 44, JADE);
                line(ctx, currentTurn().speaker(), 55, 33, translation ? 0 : 2);
                text(ctx, "YOU SAID", 14, 90, JADE);
                line(ctx, selectedLine(), 101, 33, translation ? 0 : 2);
                String feedback = !translation ? (correct() ? "说得好！" : "再试一次。")
                        : correct() ? "That fits! " + currentTurn().tip()
                        : "Try another reply. " + currentTurn().goal();
                paragraph(ctx, feedback, 14, 137, panelWidth - 28, 22, GOLD, 1);
            }
            case PRACTICE -> {
                ctx.drawItem(icon(lesson()).getDefaultStack(), right - 34, top + 48);
                text(ctx, "SCENE COMPLETE", 14, 51, JADE);
                paragraph(ctx, "Say it out loud", 14, 72, panelWidth - 28, 18, PAPER, 1.25f);
                paragraph(ctx, translation ? lesson().practice() : Immersion.scene(lesson().id()).challenge(),
                        14, 96, panelWidth - 28, Immersion.enabled() ? 31 : 53, PAPER, 1);
            }
            case EXAMPLE -> {
                text(ctx, "ONE WAY TO SAY IT", 14, 51, JADE);
                line(ctx, lesson().example(), 72, 81, 0);
            }
            case SPEAK_REPLY, SPEAK_EXAMPLE -> drawSpeaking(ctx);
        }
        String footer = progress.error();
        if (footer == null) {
            footer = page == Page.TURN && hintLevel < 2 ? "Hover or focus a reply for hints" : "World stays live";
        }
        paragraph(ctx, footer, 14, 214, panelWidth - 110, 10, MUTED, 1);
        String esc = "Esc to close";
        text(ctx, esc, panelWidth - 14 - textRenderer.getWidth(esc), 214, MUTED);
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void drawMenu(DrawContext ctx) {
        if (recentEvent == null) {
            String instruction = finishedReview ? "Review complete." : Immersion.enabled()
                    ? "先听，再说。  Listen first, then speak." : "Say your reply aloud before you choose it.";
            paragraph(ctx, instruction, 14, 50, panelWidth - 28, 16, finishedReview ? GOLD : MUTED, 1);
        }
        int cell = (panelWidth - 32) / 2;
        for (int i = 0; i < lessons.size(); i++) {
            int x = left + 14 + (i % 2) * (cell + 4);
            int y = top + 69 + (i / 2) * 26;
            ctx.fill(x, y, x + 20, y + 23, 0xff31443b);
            if (i == suggested) {
                ctx.fill(x, y, x + 2, y + 23, GOLD);
            }
            ctx.drawItem(icon(lessons.get(i)).getDefaultStack(), x + 3, y + 3);
        }
    }

    private void hintRow(DrawContext ctx, String label, Lesson.Line phrase, int y) {
        text(ctx, label, 14, y, JADE);
        String content = phrase.zh() + "   " + phrase.py() + "\n" + phrase.en();
        paragraph(ctx, content, 45, y, panelWidth - 59, 31, PAPER, 1);
        ctx.fill(left + 14, top + y + 32, left + panelWidth - 14, top + y + 33, RULE);
    }

    private void drawSpeaking(DrawContext ctx) {
        Lesson.Line target = page == Page.SPEAK_REPLY ? selectedLine() : lesson().example();
        text(ctx, "TARGET", 14, 46, JADE);
        paragraph(ctx, target.zh(), 14, 60, panelWidth - 28, 26, PAPER, 1.25f);
        ctx.fill(left + 14, top + 89, left + panelWidth - 14, top + 90, RULE);
        text(ctx, "WHAT THE MICROPHONE HEARD", 14, 96, JADE);
        String heard = microphone.transcript();
        paragraph(ctx, heard.isEmpty() ? "Your transcript will appear here." : heard,
                14, 111, panelWidth - 28, 32, heard.isEmpty() ? MUTED : PAPER, 1);
        paragraph(ctx, "Local only. Up to 8 seconds. No audio saved.", 14, 148, panelWidth - 28, 13, MUTED, 1);
        String status = microphone.status();
        paragraph(ctx, status, 14, 165, panelWidth - 28, 17, GOLD, 1);
    }

    private void line(DrawContext ctx, Lesson.Line line, int y, int h, int level) {
        int maxWidth = panelWidth - 38;
        int zhHeight = h <= 46 ? 12 : 23;
        paragraph(ctx, line.zh(), 19, y, maxWidth, zhHeight, PAPER, h <= 33 ? 1 : 1.2f);
        int next = y + zhHeight;
        if (level <= 1) {
            int pyHeight = level == 0 ? (h - zhHeight) / 2 : h - zhHeight;
            paragraph(ctx, line.py(), 19, next, maxWidth, pyHeight, GOLD, 1);
            next += pyHeight;
        }
        if (level == 0) {
            paragraph(ctx, line.en(), 19, next, maxWidth, y + h - next, MUTED, 1);
        }
        ctx.fill(left + 12, top + y, left + 14, top + (level == 2 ? y + zhHeight : y + h), RULE);
    }

    private String speakerName() {
        return switch (lesson().id()) {
            case "market" -> "FRUIT SELLER";
            case "cafe" -> "COUNTER STAFF";
            case "directions" -> "PASSERBY";
            case "farm" -> "FARMER";
            case "kitchen" -> "FRIEND";
            case "animals" -> "CAT OWNER";
            case "furniture" -> "SHOP ASSISTANT";
            case "building" -> "REPAIR SERVICE";
            default -> "SPEAKER";
        };
    }

    private static Item icon(Lesson lesson) {
        return switch (lesson.id()) {
            case "market" -> Items.APPLE;
            case "cafe" -> Items.BOWL;
            case "directions" -> Items.COMPASS;
            case "farm" -> Items.WHEAT;
            case "kitchen" -> Items.BREAD;
            case "animals" -> Items.COD;
            case "furniture" -> Items.OAK_STAIRS;
            case "building" -> Items.BRICKS;
            default -> Items.BOOK;
        };
    }

    private void text(DrawContext ctx, String value, int x, int y, int color) {
        ctx.drawText(textRenderer, value, left + x, top + y, color, false);
    }

    private void paragraph(DrawContext ctx, String value, int x, int y, int w, int h, int color, float scale) {
        List<OrderedText> lines = textRenderer.wrapLines(Text.literal(value), (int) (w / scale));
        while (lines.size() * textRenderer.fontHeight * scale > h && scale > 0.55f) {
            scale -= 0.05f;
            lines = textRenderer.wrapLines(Text.literal(value), (int) (w / scale));
        }
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(left + x, top + y, 0);
        matrices.scale(scale, scale, 1);
        int dy = 0;
        for (OrderedText wrapped : lines) {
            ctx.drawText(textRenderer, wrapped, 0, dy, color, false);
            dy += textRenderer.fontHeight;
        }
        matrices.pop();
    }
}
